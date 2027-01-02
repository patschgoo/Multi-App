package com.multiapp.data

import com.multiapp.data.NotifLook.look
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import java.io.File

/**
 * The music player for Dateien › Audio: a queue (album, playlist or folder), shuffle and repeat, speed, sleep timer,
 * „Klang“ (equalizer, Bass, Lauter; [SoundFx]), and for audiobooks and podcasts the place where you stopped, chapters and
 * bookmarks. Keeps playing in the background. Plays on one ExoPlayer with the queue as its playlist: no gap between titles.
 */
@androidx.annotation.OptIn(UnstableApi::class)
object Music {
    var queue by mutableStateOf<List<File>>(emptyList())
        private set
    var index by mutableIntStateOf(0)
        private set
    var playing by mutableStateOf(false)
        private set
    val current: File? get() = queue.getOrNull(index)
    /** the big player is open */
    var fullOpen by mutableStateOf(false)
    var shuffle by mutableStateOf(false)
        private set
    /** 0 off, 1 whole queue, 2 this title */
    var repeat by mutableIntStateOf(0)
        private set
    var speed by mutableStateOf(1f)
        private set
    /** sleep timer: end time in ms, or -1 = at the end of this title, 0 = off */
    var sleepAt by mutableStateOf(0L)
        private set
    /** queue order before shuffling, to go back */
    private var plain: List<File> = emptyList()

    /**
     * One ExoPlayer with the whole queue as its playlist (features 8A): the next title is already loaded when one
     * ends, so live albums and mixes play without a gap. [queue] and the playlist always have the same order.
     */
    private var exo: ExoPlayer? = null
    private lateinit var app: Context
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    /** place to start from when there is no player yet (after a restart), in ms */
    private var pendingAt = -1
    /** length of the remembered title, shown before the player is made again */
    private var pendingDur = 0
    /** last known place and length, for callers off the main thread (the player may only be asked on it) */
    @Volatile private var lastPos = 0 to 0
    /** titles in a row that could not be played: after one round of the queue it stops instead of trying for ever */
    private var fails = 0
    /** Android's own player, for what ExoPlayer can't read (MIDI): plays the current title while [exo] waits */
    private var alt: MediaPlayer? = null
    private var altFocus: AudioFocusRequest? = null
    /** [alt] waits for a short sound of another app (a navigation prompt) and goes on by itself afterwards (check 0102, 12D) */
    private var altHeld = false

    // ---- playing nicely with the phone: ExoPlayer takes audio focus (calls, navigation prompts duck or pause it)
    // and pauses when headphones are unplugged or Bluetooth is gone; lock screen and headset buttons via the session
    private val attrs = androidx.media3.common.AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
    var session: MediaSessionCompat? = null
        private set

    private fun ensureSession(): MediaSessionCompat = session ?: MediaSessionCompat(app, "Multi-App Musik").apply {
        setCallback(object : MediaSessionCompat.Callback() {
            override fun onPlay() { resume() }
            override fun onPause() { pause() }
            override fun onSkipToNext() { next() }
            override fun onSkipToPrevious() { prev() }
            override fun onStop() { stop() }
            override fun onSeekTo(pos: Long) { seek(pos.toInt()) }
            // Android Auto (features 5A): a playlist, album or title picked in the car
            override fun onPlayFromMediaId(mediaId: String?, extras: android.os.Bundle?) { if (mediaId != null) MusicAuto.play(app, mediaId) }
        })
        isActive = true
    }.also { session = it }

    /** set while Android Auto is connected ([MusicBrowserService]) */
    @Volatile var keepSession = false

    /** The media session for Android Auto (made when the car asks, before anything plays). */
    fun sessionFor(ctx: Context): MediaSessionCompat {
        if (!::app.isInitialized) app = ctx.applicationContext
        return ensureSession()
    }

    /** Title and artist from the tags (file name if there are none). */
    fun titleOf(f: File?): String = f?.let { AudioLib.trackOrGuess(it).title } ?: "Musik"
    fun artistOf(f: File?): String = f?.let { t -> AudioLib.trackOrGuess(t).let { tr -> listOf(tr.artist, tr.album).filter { it.isNotBlank() }.joinToString(" · ") } }.orEmpty()

    private fun updateSession() {
        val s = session ?: return
        val (pos, dur) = position()
        val t = current?.let { AudioLib.trackOrGuess(it) }
        s.setMetadata(MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, t?.title ?: "Musik")
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, t?.artist ?: "")
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, t?.album ?: "")
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, dur.toLong()).build())
        s.setPlaybackState(PlaybackStateCompat.Builder()
            .setActions(PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or PlaybackStateCompat.ACTION_PLAY_PAUSE or
                PlaybackStateCompat.ACTION_SKIP_TO_NEXT or PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or PlaybackStateCompat.ACTION_STOP or
                PlaybackStateCompat.ACTION_SEEK_TO)
            .setState(if (playing) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED, pos.toLong(), if (playing) speed else 0f).build())
    }

    /** audiobooks and podcasts: remember the place every few seconds; sleep timer */
    private val tick = object : Runnable {
        override fun run() {
            savePlace(); persist()
            if (sleepAt > 0 && System.currentTimeMillis() >= sleepAt) { sleepAt = 0; pause() }
            if (playing) handler.postDelayed(this, 5000)
        }
    }

    private fun savePlace() {
        val f = current ?: return
        val p = exo ?: return
        if (!AudioLib.isBook(f) || p.playbackState == Player.STATE_ENDED) return
        if (p.currentMediaItemIndex != index) return
        val ms = runCatching { p.currentPosition }.getOrNull() ?: return
        if (ms > 3000) AudioLib.savePosition(f, ms)
    }

    private fun itemOf(f: File): MediaItem = MediaItem.Builder().setUri(Podcasts.uriOf(f) ?: com.multiapp.data.net.RemoteFiles.uri(f)).setMediaId(f.absolutePath).build()

    /** Where an audiobook or podcast goes on (0 for music and finished books). */
    private fun placeOf(f: File): Long =
        if (AudioLib.isBook(f) && f.absolutePath !in AudioLib.user.done) AudioLib.user.pos[f.absolutePath] ?: 0L else 0L

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val p = exo ?: return
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) return
            val auto = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
            // the title that just ended: an audiobook counts as heard
            if (auto) current?.let { if (AudioLib.isBook(it)) AudioLib.finished(it) }
            index = p.currentMediaItemIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
            val f = current ?: return
            pendingDur = 0
            if (auto) placeOf(f).takeIf { it > 3000 }?.let { runCatching { p.seekTo(it) } }
            titleStarted(f)
        }
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            // „Am Ende des Titels“ of the sleep timer: the player stopped at the end of the title
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM && sleepAt == -1L) {
                sleepAt = 0; exo?.setPauseAtEndOfMediaItems(false)
            }
            syncPlaying()
        }
        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) { syncPlaying() }
        override fun onPlaybackStateChanged(playbackState: Int) {
            val p = exo ?: return
            if (playbackState == Player.STATE_READY) fails = 0
            if (playbackState == Player.STATE_READY) pendingDur = p.duration.takeIf { it != C.TIME_UNSET }?.toInt() ?: pendingDur
            if (playbackState == Player.STATE_ENDED) current?.let { if (AudioLib.isBook(it)) AudioLib.finished(it) }
            syncPlaying()
            updateSession()
        }
        override fun onPlayerError(error: PlaybackException) {
            val p = exo ?: return
            // MIDI and the like: Android's own player can do it
            if (current?.let { Podcasts.uriOf(it) } == null && playAlt()) return
            com.multiapp.ui.toast(app, if (current?.let { Podcasts.uriOf(it) } != null) "„${titleOf(current)}“ ist gerade nicht erreichbar" else "Kann ${current?.name ?: "den Titel"} nicht abspielen")
            fails++
            // a broken file is skipped, the rest of the queue plays on; when nothing works, it stops after one round
            if (fails < queue.size && p.hasNextMediaItem()) { p.seekToNextMediaItem(); p.prepare() }
            else { fails = 0; playing = false; handler.removeCallbacks(tick); refresh() }
        }
    }

    /** Plays the current title with Android's MediaPlayer; false when that can't read it either. */
    private fun playAlt(): Boolean {
        val f = current ?: return false
        dropAlt()
        val m = MediaPlayer()
        val ok = runCatching {
            m.setAudioAttributes(altAttrs)
            m.setWakeMode(app, android.os.PowerManager.PARTIAL_WAKE_LOCK)
            m.setDataSource(f.absolutePath)
            m.prepare()
            m.setOnCompletionListener { altEnded() }
            m.setOnErrorListener { _, _, _ -> altEnded(); true }
        }.isSuccess
        if (!ok) { runCatching { m.release() }; return false }
        alt = m
        fails = 0
        pendingDur = m.duration.coerceAtLeast(0)
        altPlay(true)
        return true
    }

    private val altAttrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { if (alt != null) altPlay(false) }
    }
    private var unpluggedOn = false

    /** Starts or pauses [alt] and takes care of the audio focus (ExoPlayer does that itself for its titles). */
    private fun altPlay(on: Boolean) {
        val m = alt ?: return
        altHeld = false
        val am = app.getSystemService(AudioManager::class.java)
        if (on) {
            val r = altFocus ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(altAttrs)
                .setOnAudioFocusChangeListener({ c -> when (c) {
                    AudioManager.AUDIOFOCUS_LOSS -> altPlay(false)
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> if (playing) { altPlay(false); altHeld = true }
                    AudioManager.AUDIOFOCUS_GAIN -> if (altHeld) altPlay(true)
                } }, handler).build().also { altFocus = it }
            if (am.requestAudioFocus(r) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { playing = false; refresh(); return }
            if (!unpluggedOn) { app.registerReceiver(unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)); unpluggedOn = true }
            runCatching { m.start() }
        } else runCatching { if (m.isPlaying) m.pause() }
        playing = on
        handler.removeCallbacks(tick); if (on) handler.postDelayed(tick, 5000)
        refresh(); persist()
    }

    private fun altEnded() {
        when {
            sleepAt == -1L -> { sleepAt = 0; exo?.setPauseAtEndOfMediaItems(false); altPlay(false) }
            repeat == 2 -> { runCatching { alt?.seekTo(0) }; altPlay(true) }
            index < queue.lastIndex -> goTo(index + 1)
            repeat == 1 && queue.size > 1 -> goTo(0)
            repeat == 1 -> { runCatching { alt?.seekTo(0) }; altPlay(true) }
            else -> altPlay(false)
        }
    }

    private fun dropAlt() {
        alt?.let { m -> runCatching { m.setOnCompletionListener(null); m.release() } }; alt = null
        altFocus?.let { r -> runCatching { app.getSystemService(AudioManager::class.java).abandonAudioFocusRequest(r) } }; altFocus = null
        if (unpluggedOn) { runCatching { app.unregisterReceiver(unplugged) }; unpluggedOn = false }
    }

    /** [playing] follows the player: paused by us, by a call (focus) or at the end of the queue. */
    private fun syncPlaying() {
        val p = exo ?: return
        if (alt != null) return
        val now = p.playWhenReady && p.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE && p.playbackState != Player.STATE_ENDED && p.playbackState != Player.STATE_IDLE
        if (now == playing) return
        if (!now) savePlace()
        playing = now
        handler.removeCallbacks(tick); if (now) handler.postDelayed(tick, 5000)
        refresh(); persist()
    }

    /** A new title is playing (by itself, or skipped to): speed of its kind, counted as played, shown everywhere. */
    private fun titleStarted(f: File) {
        speed = if (AudioLib.isBook(f)) AudioLib.user.bookSpeed else AudioLib.user.speed
        exo?.setPlaybackSpeed(speed)
        val remote = com.multiapp.data.net.RemoteFiles.isRemote(f)
        // from a server the Wi-Fi must stay awake with the screen off
        exo?.setWakeMode(if (remote) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL)
        if (!remote) AudioLib.played(f)
        refresh(); persist()
    }

    private fun ensurePlayer(): ExoPlayer = exo ?: ExoPlayer.Builder(app)
        // AAC and AMR files without an index can be wound too
        .setMediaSourceFactory(DefaultMediaSourceFactory(com.multiapp.data.net.RemoteSource.factory(app), DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)))
        .setAudioAttributes(attrs, true)
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .build().also { p ->
            // an own audio session, known before the first sound: „Klang“ (features 17A) sits on it
            val id = SoundFx.newSession(app)
            if (id != 0) p.setAudioSessionId(id)
            p.addListener(listener)
            exo = p
            SoundFx.attach(p.audioSessionId)
        }

    private fun repeatMode() = when (repeat) { 1 -> Player.REPEAT_MODE_ALL; 2 -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF }

    private fun pause() {
        val p = exo ?: return
        if (alt != null) { altPlay(false); return }
        savePlace()
        p.pause()
        playing = false; handler.removeCallbacks(tick); refresh(); persist()
    }

    private fun resume() {
        // a sleep timer that ran out while paused is over, it must not stop the music again at once
        if (sleepAt in 1..System.currentTimeMillis()) sleepAt = 0
        val p = exo
        if (alt != null) { altPlay(true); return }
        if (p == null) { if (current != null && ::app.isInitialized) start(); return }
        when (p.playbackState) {
            Player.STATE_IDLE -> p.prepare()
            // the queue played to its end: ⏯ plays the last title again
            Player.STATE_ENDED -> p.seekTo(p.currentMediaItemIndex, 0L)
        }
        p.play()
        playing = true; handler.removeCallbacks(tick); handler.postDelayed(tick, 5000); refresh()
    }

    fun play(ctx: Context, file: File) {
        app = ctx.applicationContext
        AudioLib.load(ctx)
        val list = file.parentFile?.listFiles()?.filter { it.isFile && FileOps.kind(it) == Kind.AUDIO }?.let { l ->
            val tracks = l.map { AudioLib.trackOrGuess(it) }
            tracks.sortedWith(compareBy<AudioLib.Track>({ it.disc }, { if (it.track == 0) Int.MAX_VALUE else it.track }, { it.file.name.lowercase() })).map { it.file }
        } ?: listOf(file)
        playQueue(ctx, list, list.indexOf(file).coerceAtLeast(0))
    }

    /** Plays exactly these files in this order (an album, a playlist). */
    fun playQueue(ctx: Context, files: List<File>, start: Int, shuffled: Boolean = false) {
        if (files.isEmpty()) return
        app = ctx.applicationContext
        AudioLib.load(ctx)
        savePlace()
        plain = files
        shuffle = shuffled
        if (shuffled) {
            val first = files[start.coerceIn(0, files.lastIndex)]
            queue = listOf(first) + (files - first).shuffled()
            index = 0
        } else {
            queue = files
            index = start.coerceIn(0, files.lastIndex)
        }
        pendingAt = -1; pendingDur = 0; fails = 0
        start()
    }

    /** Gives the whole queue to the player and plays from [index] (at the remembered place). */
    private fun start() {
        val f = current ?: return stop()
        dropAlt()
        if (sleepAt in 1..System.currentTimeMillis()) sleepAt = 0
        val p = ensurePlayer()
        // from the internet the Wi-Fi has to stay awake too
        p.setWakeMode(if (queue.any { Podcasts.uriOf(it) != null }) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL)
        // a place remembered over a restart wins; audiobooks and podcasts otherwise go on where they stopped
        val from = pendingAt.takeIf { it > 0 }?.toLong() ?: placeOf(f)
        pendingAt = -1
        p.setMediaItems(queue.map(::itemOf), index, from)
        p.repeatMode = repeatMode()
        p.setPauseAtEndOfMediaItems(sleepAt == -1L)
        p.prepare()
        p.playWhenReady = true
        playing = true
        titleStarted(f)
        handler.removeCallbacks(tick); handler.postDelayed(tick, 5000)
        ensureSession(); updateSession()
        runCatching { app.startForegroundService(Intent(app, MusicService::class.java)) }
        persist()
    }

    /** Skips to title [i] of the queue; the player keeps its playlist (no gap, nothing loaded twice). */
    private fun goTo(i: Int) {
        if (i !in queue.indices) return
        savePlace()
        index = i; pendingAt = -1; pendingDur = 0
        dropAlt()
        val p = exo
        if (p == null || p.mediaItemCount != queue.size) { start(); return }
        val same = p.currentMediaItemIndex == i
        p.seekTo(i, placeOf(queue[i]))
        if (p.playbackState == Player.STATE_IDLE) p.prepare()
        p.playWhenReady = true
        // the player only reports a change of title, not the same one from the start
        if (same) titleStarted(queue[i])
    }

    /**
     * After a change of the queue around the current title: the player's playlist gets the same order.
     * The playing title stays in the player, only the titles before and after it are exchanged.
     */
    private fun syncPlaylist() {
        val p = exo ?: return
        if (queue.isEmpty()) return
        val cur = p.currentMediaItemIndex
        val n = p.mediaItemCount
        if (n == 0 || cur !in 0 until n || p.getMediaItemAt(cur).mediaId != current?.absolutePath) { start(); return }
        if (cur + 1 < n) p.removeMediaItems(cur + 1, n)
        if (cur > 0) p.removeMediaItems(0, cur)
        if (index > 0) p.addMediaItems(0, queue.subList(0, index).map(::itemOf))
        if (index < queue.lastIndex) p.addMediaItems(queue.subList(index + 1, queue.size).map(::itemOf))
    }

    fun toggle() {
        val p = exo
        // after a restart there is no player yet: tapping play opens the remembered title at the remembered place
        if (p == null) { if (current != null && ::app.isInitialized) start(); return }
        if (playing) pause() else resume()
    }

    fun next() {
        savePlace()
        // the place remembered over a restart belongs to the old title: the next one starts at its beginning
        pendingAt = -1
        when {
            index < queue.lastIndex -> goTo(index + 1)
            repeat == 1 && queue.isNotEmpty() -> goTo(0)
            else -> stop()
        }
    }
    fun prev() {
        val p = exo
        if (p == null && pendingAt > 3000) { pendingAt = 0; persist(); return }
        val pos = p?.currentPosition ?: 0L
        if (alt != null) { if (index > 0 && position().first <= 3000) goTo(index - 1) else seek(0); return }
        if (p != null && pos > 3000 && !(current?.let { AudioLib.isBook(it) } ?: false)) { p.seekTo(0L); return }
        savePlace()
        if (index > 0) goTo(index - 1) else p?.seekTo(0L)
    }

    fun position(): Pair<Int, Int> {
        // the player may only be asked on the main thread; widgets may ask from elsewhere
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) return lastPos
        val p = exo ?: return (pendingAt.coerceAtLeast(0) to pendingDur).also { lastPos = it }
        alt?.let { m -> return (runCatching { m.currentPosition }.getOrDefault(0) to pendingDur).also { lastPos = it } }
        val d = p.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.toInt() ?: pendingDur
        return (p.currentPosition.toInt().coerceAtLeast(0) to d).also { lastPos = it }
    }
    fun seek(ms: Int) {
        val p = exo
        if (p == null) { pendingAt = ms; persist(); return }
        alt?.let { m -> runCatching { m.seekTo(ms.coerceAtLeast(0)) }; updateSession(); persist(); return }
        p.seekTo(ms.toLong().coerceAtLeast(0)); savePlace(); updateSession(); persist()
    }
    fun seekBy(ms: Int) { val (p, d) = position(); seek((p + ms).coerceIn(0, (d - 500).coerceAtLeast(0))) }
    fun jumpTo(i: Int) { if (i in queue.indices) goTo(i) }

    fun toggleShuffle() {
        val cur = current ?: return
        if (!shuffle) {
            plain = queue
            queue = listOf(cur) + (queue - cur).shuffled(); index = 0; shuffle = true
        } else {
            val base = plain.ifEmpty { queue }
            queue = base; index = base.indexOf(cur).coerceAtLeast(0); shuffle = false
        }
        syncPlaylist()
        persist()
    }
    fun cycleRepeat() { repeat = (repeat + 1) % 3; exo?.repeatMode = repeatMode(); persist() }

    fun changeSpeed(v: Float) {
        speed = v
        val book = current?.let { AudioLib.isBook(it) } ?: false
        AudioLib.changeQuiet { u -> if (book) u.copy(bookSpeed = v) else u.copy(speed = v) }
        exo?.setPlaybackSpeed(v)
        if (playing) alt?.let { m -> runCatching { m.playbackParams = m.playbackParams.setSpeed(v) } }
        updateSession()
    }

    /** minutes > 0: stop after that long; -1: at the end of this title; 0: off */
    fun sleep(minutes: Int) {
        sleepAt = when { minutes > 0 -> System.currentTimeMillis() + minutes * 60_000L; minutes < 0 -> -1L; else -> 0L }
        exo?.setPauseAtEndOfMediaItems(sleepAt == -1L)
    }

    /** Chapter marks of the current audiobook, read once per file (features 9A). */
    private val chapterCache = java.util.Collections.synchronizedMap(HashMap<String, List<com.multiapp.data.formats.Chapters.Chapter>>())
    /** Chapters of [f] (reads the file the first time: call off the main thread). */
    fun chapters(f: File): List<com.multiapp.data.formats.Chapters.Chapter> =
        chapterCache.getOrPut(f.absolutePath + ":" + f.lastModified()) { com.multiapp.data.formats.Chapters.of(f) }

    // ---- the queue ("Warteschlange")
    fun playNext(ctx: Context, files: List<File>) {
        if (current == null) { playQueue(ctx, files, 0); return }
        val cur = current
        queue = queue.toMutableList().apply { addAll(index + 1, files) }
        // the order without shuffle gets them too, else they are gone when shuffle is switched off
        if (shuffle) plain = plain.toMutableList().apply { addAll(plain.indexOf(cur) + 1, files) }
        syncPlaylist(); persist()
    }
    fun enqueue(ctx: Context, files: List<File>) {
        if (current == null) { playQueue(ctx, files, 0); return }
        queue = queue + files
        if (shuffle) plain = plain + files
        syncPlaylist(); persist()
    }
    fun removeAt(i: Int) {
        if (i !in queue.indices) return
        if (shuffle) plain = plain - queue[i]
        if (i == index) {
            if (queue.size == 1) { stop(); return }
            dropAlt(); pendingDur = 0
            queue = queue.toMutableList().apply { removeAt(i) }; if (index > queue.lastIndex) index = queue.lastIndex
            val p = exo
            if (p != null && i < p.mediaItemCount) {
                // the player goes on with the title that moved up; nothing else is loaded again
                p.removeMediaItem(i)
                index = p.currentMediaItemIndex.coerceIn(0, queue.lastIndex)
                if (p.playbackState == Player.STATE_ENDED || p.playbackState == Player.STATE_IDLE) { p.seekTo(index, placeOf(queue[index])); p.prepare() }
                p.playWhenReady = true
                current?.let { titleStarted(it) }
            } else start()
            persist(); return
        }
        queue = queue.toMutableList().apply { removeAt(i) }
        if (i < index) index--
        exo?.let { p -> if (i < p.mediaItemCount) p.removeMediaItem(i) }
        persist()
    }
    fun move(from: Int, to: Int) {
        if (from !in queue.indices || to !in queue.indices || from == to) return
        val cur = current
        queue = queue.toMutableList().apply { add(to, removeAt(from)) }
        index = queue.indexOf(cur).coerceAtLeast(0)
        exo?.let { p -> if (from < p.mediaItemCount && to < p.mediaItemCount) p.moveMediaItem(from, to) }
        persist()
    }

    /** Files or folders got a new path ([Moved]): the queue goes along, the playing title plays on. */
    fun moved(m: PathMap) {
        val old = queue
        if (old.isEmpty()) return
        fun n(f: File) = if (m.touches(f.absolutePath)) File(m(f.absolutePath)) else f
        val now = old.map(::n)
        plain = plain.map(::n)
        if (now == old) return
        queue = now
        val p = exo
        if (p != null && p.mediaItemCount == now.size) {
            if (now[index] != old[index] && alt == null) {
                val pos = p.currentPosition; val idle = p.playbackState == Player.STATE_IDLE
                p.setMediaItems(now.map(::itemOf), index, pos)
                if (!idle) p.prepare()
            } else now.forEachIndexed { i, f -> if (f != old[i] && i != index) p.replaceMediaItem(i, itemOf(f)) }
        }
        persist()
    }

    fun stop() {
        savePlace()
        dropAlt(); fails = 0
        pendingAt = -1; pendingDur = 0
        exo?.let { p -> runCatching { p.removeListener(listener); p.release() } }; exo = null
        SoundFx.release()
        playing = false; queue = emptyList(); index = 0; fullOpen = false; sleepAt = 0; lastPos = 0 to 0
        handler.removeCallbacks(tick)
        if (::app.isInitialized) {
            // the car (Android Auto) keeps its connection to the session: only stopped, not thrown away
            if (keepSession) session?.let { runCatching { updateSession() } }
            else { session?.let { runCatching { it.isActive = false; it.release() } }; session = null }
            app.stopService(Intent(app, MusicService::class.java))
            // stopped on purpose: nothing to bring back next time
            runCatching { lastFile(app).delete() }
            runCatching { MoreWidgets.musicChanged(app) }
        }
    }

    private fun refresh() {
        updateSession()
        // the player widget (features 5A)
        if (::app.isInitialized) runCatching { MoreWidgets.musicChanged(app) }
        if (::app.isInitialized && exo != null) runCatching { app.startForegroundService(Intent(app, MusicService::class.java)) }
    }

    // ---- remembering the queue, the title and the place over a restart (picked 17B)
    /** still there; a file on a server is only asked for when it plays */
    private fun there(f: File) = f.isFile || com.multiapp.data.net.RemoteFiles.isRemote(f) || Podcasts.find(f) != null
    private fun lastFile(c: Context) = File(c.filesDir, "music_last.json")
    private val saver = java.util.concurrent.Executors.newSingleThreadExecutor()

    /** Writes queue, title, place, shuffle and repeat (small; on a background thread). */
    private fun persist() {
        if (!::app.isInitialized) return
        val q = queue.map { it.absolutePath }
        if (q.isEmpty()) return
        val pl = plain.map { it.absolutePath }
        val (pos, dur) = position()
        val i = index; val sh = shuffle; val rp = repeat
        val target = lastFile(app)
        runCatching {
            saver.execute {
                runCatching {
                    val o = org.json.JSONObject()
                        .put("queue", org.json.JSONArray(q)).put("plain", org.json.JSONArray(pl))
                        .put("index", i).put("pos", pos).put("dur", dur).put("shuffle", sh).put("repeat", rp)
                    SideFiles.write(target, o.toString())
                }
            }
        }
    }

    /**
     * At app start: brings back the last queue, title and place, paused, so the mini player is there again.
     * Nothing plays until play is tapped. Does nothing while music is already loaded.
     */
    fun restore(ctx: Context) {
        if (queue.isNotEmpty() || exo != null) return
        val c = ctx.applicationContext
        val o = runCatching { org.json.JSONObject(lastFile(c).readText()) }.getOrNull() ?: return
        fun list(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { File(a.getString(it)) } }.orEmpty()
        val all = list("queue")
        val cur = all.getOrNull(o.optInt("index", 0))
        val q = all.filter(::there)
        if (q.isEmpty()) return
        app = c
        AudioLib.load(c)
        plain = list("plain").filter(::there)
        queue = q
        val same = cur != null && there(cur)
        index = if (same) q.indexOf(cur).coerceAtLeast(0) else 0
        pendingAt = if (same) o.optInt("pos", 0) else 0
        pendingDur = if (same) o.optInt("dur", 0) else 0
        lastPos = pendingAt.coerceAtLeast(0) to pendingDur
        shuffle = o.optBoolean("shuffle", false)
        repeat = o.optInt("repeat", 0).coerceIn(0, 2)
        playing = false
    }

}

class MusicService : Service() {
    companion object { const val ID = 0x3A1; const val CH = "music" }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") { Music.stop(); stopSelf(); return START_NOT_STICKY }
        // from the player widget after a restart: the remembered queue first
        if (Music.current == null) runCatching { Music.restore(this) }
        // Android needs startForeground soon after startForegroundService, even when nothing is left to play.
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CH, "Musik", NotificationManager.IMPORTANCE_LOW))
        startForeground(ID, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        when (intent?.action) {
            "toggle" -> Music.toggle()
            "next" -> Music.next()
            "prev" -> Music.prev()
        }
        if (Music.current == null) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY }
        startForeground(ID, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        return START_NOT_STICKY
    }

    private fun pi(action: String, code: Int) = PendingIntent.getService(this, code, Intent(this, MusicService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun note(): Notification {
        val open = PendingIntent.getActivity(this, 0x3A2, AreaWin.intent(this, "MUSIK"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CH)
            .look(com.multiapp.data.NotifLook.Kind.MUSIC)
            .setContentTitle(Music.titleOf(Music.current))
            .setContentText(Music.artistOf(Music.current).ifBlank { "${Music.index + 1} von ${Music.queue.size}" })
            .setOngoing(Music.playing).setOnlyAlertOnce(true).setContentIntent(open).setSilent(true)
            .addAction(android.R.drawable.ic_media_previous, "Zurück", pi("prev", 1))
            .addAction(if (Music.playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play, if (Music.playing) "Pause" else "Abspielen", pi("toggle", 2))
            .addAction(android.R.drawable.ic_media_next, "Weiter", pi("next", 3))
            .addAction(0, "Stopp", pi("stop", 4))
            .setStyle(androidx.media.app.NotificationCompat.MediaStyle().setShowActionsInCompactView(0, 1, 2)
                .also { st -> Music.session?.sessionToken?.let { st.setMediaSession(it) } })
            .build()
    }
}
