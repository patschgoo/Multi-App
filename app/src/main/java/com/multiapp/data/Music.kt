package com.multiapp.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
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

    fun play(ctx: Context, file: File) {
        app = ctx.applicationContext
        val list = file.parentFile?.listFiles()?.filter { it.isFile && FileOps.kind(it) == Kind.AUDIO }?.sortedBy { it.name.lowercase() } ?: listOf(file)
        queue = list
        index = list.indexOf(file).coerceAtLeast(0)
        start()
    }

    private fun start() {
        val f = current ?: return stop()
        mp?.release()
        mp = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                setDataSource(f.absolutePath)
                setOnCompletionListener { next() }
                prepare(); start()
            }
        }.getOrNull()
        playing = mp != null
        if (mp == null) { com.multiapp.ui.toast(app, "Kann ${f.name} nicht abspielen"); return }
        runCatching { app.startForegroundService(Intent(app, MusicService::class.java)) }
    }

    fun toggle() {
        val m = mp ?: return
        if (m.isPlaying) { m.pause(); playing = false } else { m.start(); playing = true }
        refresh()
    }

    fun next() { if (index < queue.lastIndex) { index++; start() } else stop() }
    fun prev() { val m = mp; if (m != null && m.currentPosition > 3000) { m.seekTo(0); return }; if (index > 0) { index--; start() } }

    fun position(): Pair<Int, Int> = mp?.let { runCatching { it.currentPosition to it.duration }.getOrNull() } ?: (0 to 0)
    fun seek(ms: Int) { mp?.seekTo(ms) }

    fun stop() {
        mp?.release(); mp = null; playing = false; queue = emptyList(); index = 0
        if (::app.isInitialized) app.stopService(Intent(app, MusicService::class.java))
    }

    private fun refresh() { if (::app.isInitialized && mp != null) runCatching { app.startForegroundService(Intent(app, MusicService::class.java)) } }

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
            .setStyle(androidx.media.app.NotificationCompat.MediaStyle().setShowActionsInCompactView(0, 1, 2))
            .build()
    }
}
