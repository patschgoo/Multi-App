package com.multiapp.data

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

/** Simple music player for audio files in Dateien: the folder is the playlist; keeps playing in the background. */
object Music {
    var queue by mutableStateOf<List<File>>(emptyList())
        private set
    var index by mutableIntStateOf(0)
        private set
    var playing by mutableStateOf(false)
        private set
    val current: File? get() = queue.getOrNull(index)
    private var mp: MediaPlayer? = null
    private lateinit var app: Context

    // ---- playing nicely with the phone: calls, navigation prompts, headphones, lock screen and headset buttons ----
    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private var focus: AudioFocusRequest? = null
    /** paused because of a call or a short interruption: play on when it is over */
    private var resumeOnGain = false
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        val m = mp ?: return@OnAudioFocusChangeListener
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
        override fun onReceive(c: Context, i: Intent) { if (i.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && mp?.isPlaying == true) pause() }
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
        })
        isActive = true
    }.also { session = it }

    private fun updateSession() {
        val s = session ?: return
        val (pos, dur) = position()
        s.setMetadata(MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, current?.nameWithoutExtension ?: "Musik")
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, current?.parentFile?.name ?: "")
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, dur.toLong()).build())
        s.setPlaybackState(PlaybackStateCompat.Builder()
            .setActions(PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or PlaybackStateCompat.ACTION_PLAY_PAUSE or
                PlaybackStateCompat.ACTION_SKIP_TO_NEXT or PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or PlaybackStateCompat.ACTION_STOP or
                PlaybackStateCompat.ACTION_SEEK_TO)
            .setState(if (playing) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED, pos.toLong(), 1f).build())
    }

    private fun pause() {
        val m = mp ?: return
        runCatching { m.pause() }; playing = false; setNoisy(false); refresh()
    }

    private fun resume() {
        val m = mp ?: return
        if (!requestFocus()) return
        runCatching { m.start() }; playing = true; setNoisy(true); refresh()
    }

    fun play(ctx: Context, file: File) {
        app = ctx.applicationContext
        val list = file.parentFile?.listFiles()?.filter { it.isFile && FileOps.kind(it) == Kind.AUDIO }?.sortedBy { it.name.lowercase() } ?: listOf(file)
        queue = list
        index = list.indexOf(file).coerceAtLeast(0)
        start()
    }

    /** Plays exactly these files in this order (a playlist). */
    fun playQueue(ctx: Context, files: List<File>, start: Int) {
        if (files.isEmpty()) return
        app = ctx.applicationContext
        queue = files
        index = start.coerceIn(0, files.lastIndex)
        start()
    }

    private fun start() {
        val f = current ?: return stop()
        mp?.release()
        val focused = requestFocus()
        mp = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(f.absolutePath)
                setOnCompletionListener { next() }
                prepare(); if (focused) start()
            }
        }.getOrNull()
        playing = mp != null && focused
        if (mp == null) { com.multiapp.ui.toast(app, "Kann ${f.name} nicht abspielen"); return }
        setNoisy(playing)
        ensureSession(); updateSession()
        runCatching { app.startForegroundService(Intent(app, MusicService::class.java)) }
    }

    fun toggle() {
        val m = mp ?: return
        resumeOnGain = false
        if (m.isPlaying) pause() else resume()
    }

    fun next() { if (index < queue.lastIndex) { index++; start() } else stop() }
    fun prev() { val m = mp; if (m != null && m.currentPosition > 3000) { m.seekTo(0); return }; if (index > 0) { index--; start() } }

    fun position(): Pair<Int, Int> = mp?.let { runCatching { it.currentPosition to it.duration }.getOrNull() } ?: (0 to 0)
    fun seek(ms: Int) { mp?.seekTo(ms); updateSession() }

    fun stop() {
        mp?.release(); mp = null; playing = false; queue = emptyList(); index = 0; resumeOnGain = false
        if (::app.isInitialized) {
            setNoisy(false); abandonFocus()
            session?.let { runCatching { it.isActive = false; it.release() } }; session = null
            app.stopService(Intent(app, MusicService::class.java))
        }
    }

    private fun refresh() {
        updateSession()
        if (::app.isInitialized && mp != null) runCatching { app.startForegroundService(Intent(app, MusicService::class.java)) }
    }

}

class MusicService : Service() {
    companion object { const val ID = 0x3A1; const val CH = "music" }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") { Music.stop(); stopSelf(); return START_NOT_STICKY }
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
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(Music.current?.nameWithoutExtension ?: "Musik")
            .setContentText("${Music.index + 1} von ${Music.queue.size} · ${Music.current?.parentFile?.name ?: ""}")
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
