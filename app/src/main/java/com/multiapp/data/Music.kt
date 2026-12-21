package com.multiapp.data

import com.multiapp.data.NotifLook.look
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.BroadcastReceiver
import android.content.IntentFilter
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
import androidx.core.content.ContextCompat
import com.multiapp.MainActivity
import java.io.File

/**
 * The music player for Dateien › Audio: a queue (album, playlist or folder), shuffle and repeat, speed, sleep timer,
 * an optional equalizer preset, and for audiobooks and podcasts the place where you stopped. Keeps playing in the background.
 */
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
    private var mp: MediaPlayer? = null
    private var eq: android.media.audiofx.Equalizer? = null
    private lateinit var app: Context
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    /** the player is still opening the file (prepareAsync), so it must not be asked anything yet */
    private var preparing = false
    /** which start() the callbacks belong to: an older player that is still preparing is ignored */
    private var gen = 0
    /** place to start from when there is no player yet (after a restart) or while it is preparing, in ms */
    private var pendingAt = -1
    /** length of the remembered title, shown before the player is made again */
    private var pendingDur = 0

    // ---- playing nicely with the phone: calls, navigation prompts, headphones, lock screen and headset buttons ----
    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private var focus: AudioFocusRequest? = null
    /** paused because of a call or a short interruption: play on when it is over */
    private var resumeOnGain = false
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        val m = mp ?: return@OnAudioFocusChangeListener
        if (preparing) { if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) { playing = false; refresh() }; return@OnAudioFocusChangeListener }
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> { resumeOnGain = false; if (m.isPlaying) pause() }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> { if (m.isPlaying) { resumeOnGain = true; pause() } }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> runCatching { m.setVolume(0.2f, 0.2f) }
            AudioManager.AUDIOFOCUS_GAIN -> {
                runCatching { m.setVolume(1f, 1f) }
                if (resumeOnGain) { resumeOnGain = false; resume() }
            }
        }
    }
    /** headphones unplugged or Bluetooth gone: pause instead of playing out loud */
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { if (i.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && playing) pause() }
    }
    private var noisyOn = false
    var session: MediaSessionCompat? = null
        private set

    private fun requestFocus(): Boolean {
        val am = app.getSystemService(AudioManager::class.java) ?: return true
        val r = focus ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener(focusListener).setWillPauseWhenDucked(false).build().also { focus = it }
        return am.requestAudioFocus(r) != AudioManager.AUDIOFOCUS_REQUEST_FAILED
    }

    private fun abandonFocus() {
        focus?.let { f -> app.getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(f) }
    }

    private fun setNoisy(on: Boolean) {
        if (on == noisyOn) return
        noisyOn = on
        runCatching {
            if (on) ContextCompat.registerReceiver(app, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
            else app.unregisterReceiver(noisy)
        }
    }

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
        val m = mp ?: return
        if (preparing) return
        if (!AudioLib.isBook(f)) return
        val p = runCatching { m.currentPosition }.getOrNull() ?: return
        if (p > 3000) AudioLib.savePosition(f, p.toLong())
    }

    private fun pause() {
        val m = mp ?: return
        savePlace()
        if (!preparing) runCatching { m.pause() }
        playing = false; setNoisy(false); handler.removeCallbacks(tick); refresh(); persist()
    }

    private fun resume() {
        val m = mp
        if (m == null) { if (current != null && ::app.isInitialized) start(); return }
        if (!requestFocus()) return
        if (!preparing) runCatching { m.start() }
        playing = true; setNoisy(true); handler.removeCallbacks(tick); handler.postDelayed(tick, 5000); refresh()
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
        pendingAt = -1
        start()
    }

    private fun start() {
        val f = current ?: return stop()
        savePlaceOf(mp)
        mp?.release(); mp = null; preparing = false
        runCatching { eq?.release() }; eq = null
        val focused = requestFocus()
        val book = AudioLib.isBook(f)
        // a place remembered over a restart wins; audiobooks and podcasts otherwise go on where they stopped
        val from = pendingAt.takeIf { it > 0 }
            ?: if (book && f.absolutePath !in AudioLib.user.done) AudioLib.user.pos[f.absolutePath]?.toInt() ?: 0 else 0
        pendingAt = -1
        speed = if (book) AudioLib.user.bookSpeed else AudioLib.user.speed
        val my = ++gen
        // opening the file happens off the main thread (prepareAsync); it plays when it is ready
        val m = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(f.absolutePath)
                setOnCompletionListener { if (my == gen) completed() }
                setOnErrorListener { _, _, _ ->
                    if (my == gen) { preparing = false; playing = false; com.multiapp.ui.toast(app, "Kann ${f.name} nicht abspielen"); refresh() }
                    true
                }
                setOnPreparedListener { p ->
                    if (my != gen) return@setOnPreparedListener
                    preparing = false; pendingDur = runCatching { p.duration }.getOrDefault(0)
                    val at = if (pendingAt > 0) pendingAt else from
                    pendingAt = -1
                    if (at > 0 && at < p.duration - 2000) runCatching { p.seekTo(at) }
                    if (playing) { runCatching { p.start() }; applySpeed(p) }
                    applyEq()
                    updateSession(); persist()
                }
            }
        }.getOrNull()
        if (m == null) { playing = false; com.multiapp.ui.toast(app, "Kann ${f.name} nicht abspielen"); return }
        mp = m; preparing = true
        playing = focused
        if (runCatching { m.prepareAsync() }.isFailure) {
            mp = null; preparing = false; playing = false; runCatching { m.release() }
            com.multiapp.ui.toast(app, "Kann ${f.name} nicht abspielen"); return
        }
        AudioLib.played(f)
        setNoisy(playing)
        handler.removeCallbacks(tick); if (playing) handler.postDelayed(tick, 5000)
        ensureSession(); updateSession()
        runCatching { app.startForegroundService(Intent(app, MusicService::class.java)) }
        persist()
    }

    private fun savePlaceOf(m: MediaPlayer?) { if (m != null) runCatching { savePlace() } }

    private fun completed() {
        current?.let { if (AudioLib.isBook(it)) AudioLib.finished(it) }
        if (sleepAt == -1L) { sleepAt = 0; runCatching { mp?.seekTo(0) }; pause(); return }
        when {
            repeat == 2 -> start()
            index < queue.lastIndex -> { index++; start() }
            repeat == 1 && queue.isNotEmpty() -> { index = 0; start() }
            else -> { playing = false; refresh() }
        }
    }

    private fun applySpeed(m: MediaPlayer) {
        if (speed == 1f && runCatching { m.playbackParams.speed }.getOrDefault(1f) == 1f) return
        runCatching { m.playbackParams = m.playbackParams.setSpeed(speed) }
    }

    fun toggle() {
        resumeOnGain = false
        val m = mp
        // after a restart there is no player yet: tapping play opens the remembered title at the remembered place
        if (m == null) { if (current != null && ::app.isInitialized) start(); return }
        if (preparing) { if (playing) pause() else resume(); return }
        if (m.isPlaying) pause() else { resume(); applySpeed(m) }
    }

    fun next() {
        savePlace()
        // the place remembered over a restart belongs to the old title: the next one starts at its beginning
        pendingAt = -1
        when {
            index < queue.lastIndex -> { index++; start() }
            repeat == 1 && queue.isNotEmpty() -> { index = 0; start() }
            else -> stop()
        }
    }
    fun prev() {
        val m = mp?.takeIf { !preparing }
        if (m == null && mp == null && pendingAt > 3000) { pendingAt = 0; persist(); return }
        if (m != null && m.currentPosition > 3000 && !(current?.let { AudioLib.isBook(it) } ?: false)) { m.seekTo(0); return }
        savePlace()
        if (index > 0) { index--; pendingAt = -1; start() } else m?.seekTo(0)
    }

    fun position(): Pair<Int, Int> {
        val m = mp
        if (m == null || preparing) return pendingAt.coerceAtLeast(0) to pendingDur
        return runCatching { m.currentPosition to m.duration }.getOrNull() ?: (0 to 0)
    }
    fun seek(ms: Int) {
        val m = mp
        if (m == null || preparing) { pendingAt = ms; persist(); return }
        runCatching { m.seekTo(ms) }; savePlace(); updateSession(); persist()
    }
    fun seekBy(ms: Int) { val (p, d) = position(); seek((p + ms).coerceIn(0, (d - 500).coerceAtLeast(0))) }
    fun jumpTo(i: Int) { if (i in queue.indices) { savePlace(); index = i; pendingAt = -1; start() } }

    fun toggleShuffle() {
        val cur = current ?: return
        if (!shuffle) {
            plain = queue
            queue = listOf(cur) + (queue - cur).shuffled(); index = 0; shuffle = true
        } else {
            val base = plain.ifEmpty { queue }
            queue = base; index = base.indexOf(cur).coerceAtLeast(0); shuffle = false
        }
        persist()
    }
    fun cycleRepeat() { repeat = (repeat + 1) % 3; persist() }

    fun changeSpeed(v: Float) {
        speed = v
        val book = current?.let { AudioLib.isBook(it) } ?: false
        AudioLib.changeQuiet { u -> if (book) u.copy(bookSpeed = v) else u.copy(speed = v) }
        mp?.takeIf { !preparing }?.let { m -> runCatching { val was = m.isPlaying; m.playbackParams = m.playbackParams.setSpeed(v); if (!was) m.pause() } }
        updateSession()
    }

    /** minutes > 0: stop after that long; -1: at the end of this title; 0: off */
    fun sleep(minutes: Int) { sleepAt = when { minutes > 0 -> System.currentTimeMillis() + minutes * 60_000L; minutes < 0 -> -1L; else -> 0L } }

    /** Equalizer presets the phone offers (empty if none). */
    fun eqPresets(): List<String> = runCatching {
        val e = eq ?: android.media.audiofx.Equalizer(0, mp?.audioSessionId ?: return emptyList())
        val l = (0 until e.numberOfPresets).map { e.getPresetName(it.toShort()) }
        if (eq == null) e.release()
        l
    }.getOrDefault(emptyList())

    fun setEq(preset: Int) {
        AudioLib.changeQuiet { it.copy(eq = preset) }
        applyEq()
    }

    private fun applyEq() {
        val m = mp ?: return
        val p = AudioLib.user.eq
        if (p < 0) { runCatching { eq?.enabled = false; eq?.release() }; eq = null; return }
        runCatching {
            val e = eq ?: android.media.audiofx.Equalizer(0, m.audioSessionId).also { eq = it }
            if (p < e.numberOfPresets) { e.usePreset(p.toShort()); e.enabled = true }
        }
    }

    // ---- the queue ("Warteschlange")
    fun playNext(ctx: Context, files: List<File>) {
        if (current == null) { playQueue(ctx, files, 0); return }
        queue = queue.toMutableList().apply { addAll(index + 1, files) }; persist()
    }
    fun enqueue(ctx: Context, files: List<File>) {
        if (current == null) { playQueue(ctx, files, 0); return }
        queue = queue + files; persist()
    }
    fun removeAt(i: Int) {
        if (i !in queue.indices) return
        if (i == index) { if (queue.size == 1) { stop(); return }; queue = queue.toMutableList().apply { removeAt(i) }; if (index > queue.lastIndex) index = queue.lastIndex; start(); return }
        queue = queue.toMutableList().apply { removeAt(i) }
        if (i < index) index--
        persist()
    }
    fun move(from: Int, to: Int) {
        if (from !in queue.indices || to !in queue.indices || from == to) return
        val cur = current
        queue = queue.toMutableList().apply { add(to, removeAt(from)) }
        index = queue.indexOf(cur).coerceAtLeast(0)
        persist()
    }

    fun stop() {
        savePlace()
        gen++; preparing = false; pendingAt = -1; pendingDur = 0
        mp?.release(); mp = null; playing = false; queue = emptyList(); index = 0; resumeOnGain = false; fullOpen = false; sleepAt = 0
        runCatching { eq?.release() }; eq = null
        handler.removeCallbacks(tick)
        if (::app.isInitialized) {
            setNoisy(false); abandonFocus()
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
        if (::app.isInitialized && mp != null) runCatching { app.startForegroundService(Intent(app, MusicService::class.java)) }
    }

    // ---- remembering the queue, the title and the place over a restart (picked 17B)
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
        if (queue.isNotEmpty() || mp != null) return
        val c = ctx.applicationContext
        val o = runCatching { org.json.JSONObject(lastFile(c).readText()) }.getOrNull() ?: return
        fun list(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { File(a.getString(it)) } }.orEmpty()
        val all = list("queue")
        val cur = all.getOrNull(o.optInt("index", 0))
        val q = all.filter { it.isFile }
        if (q.isEmpty()) return
        app = c
        AudioLib.load(c)
        plain = list("plain").filter { it.isFile }
        queue = q
        val same = cur != null && cur.isFile
        index = if (same) q.indexOf(cur).coerceAtLeast(0) else 0
        pendingAt = if (same) o.optInt("pos", 0) else 0
        pendingDur = if (same) o.optInt("dur", 0) else 0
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
        val open = PendingIntent.getActivity(this, 0x3A2, OwnIntents.sign(this, Intent(this, MainActivity::class.java).putExtra("open", "DATEIEN")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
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
