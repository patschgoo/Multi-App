package com.multiapp.data

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.multiapp.data.NotifLook.look

/**
 * Videos outside their screen (features 7C): picture-in-picture when Home is pressed while a video plays
 * (switch in Einstellungen › Dateien, on by default), and „Nur Ton weiterspielen“: the sound goes on in the
 * background with a media notification ([VideoAudioService]). Also „Bild speichern“ (features 6A).
 * There is one video player at a time ([player]), the Dateien player or the Galerie's.
 */
object VideoBg {
    private const val PREFS = "video"
    /** extra on the intent that brings the video's screen back (the activities ignore it otherwise) */
    const val SHOW = "com.multiapp.showVideo"

    fun pipOn(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("pip", true)
    fun setPip(ctx: Context, on: Boolean) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("pip", on).apply() }

    /** the video player on screen now (one at a time) */
    var player: ExoPlayer? = null
        private set
    var title: String = ""
    /** „Nur Ton weiterspielen“ is on: leaving the screen does not pause, the notification has the controls */
    var audioOnly by mutableStateOf(false)
        private set
    /** the activity is a small picture-in-picture window: only the picture is drawn */
    var inPip by mutableStateOf(false)
    internal var back: Intent? = null
    private var listener: Player.Listener? = null

    /** A video that only plays its sound while the app lock covers the app; [shown] once its screen is back (second check 21). */
    class Kept(val player: ExoPlayer, val name: String) { var shown = false }
    var kept by mutableStateOf<Kept?>(null)
        private set

    /** The screen of [p] closes: true = only the app lock covers it and the sound goes on, so the player must live on. */
    fun keep(p: ExoPlayer, name: String): Boolean {
        if (player !== p || !audioOnly || !AppLock.blocks(notes = false)) return false
        kept = Kept(p, name)
        return true
    }

    /** The kept video's screen was closed by hand; its player is released with the screen. */
    fun forgetKept() { kept = null }

    /** Nobody shows the kept video (still locked): its player goes. */
    private fun dropKept() {
        val k = kept?.takeIf { !it.shown } ?: return
        kept = null
        if (player === k.player) player = null
        k.player.release()
    }

    fun register(p: ExoPlayer, name: String) {
        if (kept?.player !== p) dropKept()
        if (player !== p) player?.let { old -> listener?.let { old.removeListener(it) } }
        player = p; title = name
    }

    /** The video's screen closes: its player goes, and the sound in the background with it. */
    fun release(ctx: Context, p: ExoPlayer) {
        if (player !== p) return
        if (audioOnly) stopAudioOnly(ctx)
        player = null
    }

    fun startAudioOnly(act: Activity) {
        val p = player ?: return
        audioOnly = true
        back = Intent(act, act.javaClass).putExtra(SHOW, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        val app = act.applicationContext
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { VideoAudioService.update(app) }
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                mediaItem?.mediaId?.takeIf { it.startsWith("/") }?.let { title = java.io.File(it).name }
                VideoAudioService.update(app)
            }
        }
        listener?.let { p.removeListener(it) }
        p.addListener(l); listener = l
        if (!p.playWhenReady) p.play()
        runCatching { ContextCompat.startForegroundService(act, Intent(act, VideoAudioService::class.java)) }
    }

    fun stopAudioOnly(ctx: Context) {
        audioOnly = false
        player?.let { p -> listener?.let { p.removeListener(it) } }
        listener = null
        dropKept()
        runCatching { ctx.stopService(Intent(ctx, VideoAudioService::class.java)) }
    }

    /**
     * „Bild speichern“: the frame at [posMs] as a JPEG in Bilder/Multi-App (MediaStore, no extra permission).
     * Read again from the file at full size (the screen only has a scaled picture). Call off the main thread.
     */
    fun saveFrame(ctx: Context, uri: Uri, posMs: Long, name: String): ToolFiles.Saved? {
        val r = MediaMetadataRetriever()
        var frame: Bitmap? = null
        try {
            if (uri.scheme == com.multiapp.data.net.RemoteFiles.SCHEME) r.setDataSource(com.multiapp.data.net.RemoteFiles.Media(uri.path!!))
            else if (uri.scheme == "file") r.setDataSource(uri.path) else r.setDataSource(ctx, uri)
            frame = r.getFrameAtTime(posMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: r.getFrameAtTime(posMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } catch (_: Throwable) {
        } finally { runCatching { r.release() } }
        val bmp = frame ?: return null
        val s = posMs / 1000
        val stamp = "%d-%02d-%02d".format(s / 3600, (s / 60) % 60, s % 60)
        return try {
            ToolFiles.save(ctx, true, "", "${name.substringBeforeLast('.').ifBlank { "Video" }}_$stamp.jpg", "image/jpeg") { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
        } finally { bmp.recycle() }
    }
}

/** The notification while a video's sound plays on in the background („Nur Ton weiterspielen“). */
class VideoAudioService : Service() {
    companion object {
        const val ID = 0x3A7
        const val CH = "video_audio"
        private var session: MediaSessionCompat? = null

        /** Shows the current state (title, play/pause) in the notification. */
        fun update(ctx: Context) {
            if (!VideoBg.audioOnly) return
            runCatching { ctx.getSystemService(NotificationManager::class.java).notify(ID, note(ctx)) }
        }

        private fun pi(ctx: Context, action: String, code: Int) = PendingIntent.getService(ctx, code,
            Intent(ctx, VideoAudioService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        private fun ensureSession(ctx: Context): MediaSessionCompat = session ?: MediaSessionCompat(ctx.applicationContext, "Multi-App Video").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() { VideoBg.player?.play() }
                override fun onPause() { VideoBg.player?.pause() }
                override fun onStop() { VideoBg.player?.pause(); VideoBg.stopAudioOnly(ctx.applicationContext) }
            })
            isActive = true
        }.also { session = it }

        internal fun note(ctx: Context): Notification {
            val p = VideoBg.player
            val playing = p?.isPlaying == true || p?.playWhenReady == true
            val pos = p?.currentPosition ?: 0L
            val dur = p?.duration?.takeIf { it > 0 } ?: 0L
            val s = ensureSession(ctx)
            runCatching {
                s.setMetadata(MediaMetadataCompat.Builder().putString(MediaMetadataCompat.METADATA_KEY_TITLE, VideoBg.title)
                    .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, dur).build())
                s.setPlaybackState(PlaybackStateCompat.Builder()
                    .setActions(PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or PlaybackStateCompat.ACTION_PLAY_PAUSE or PlaybackStateCompat.ACTION_STOP)
                    .setState(if (playing) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED, pos, if (playing) 1f else 0f).build())
            }
            val show = VideoBg.back?.let { PendingIntent.getActivity(ctx, 0x3A8, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
            fun t(ms: Long) = (ms / 1000).let { if (it >= 3600) "%d:%02d:%02d".format(it / 3600, (it / 60) % 60, it % 60) else "%d:%02d".format(it / 60, it % 60) }
            return NotificationCompat.Builder(ctx, CH)
                .look(NotifLook.Kind.MUSIC)
                .setContentTitle(VideoBg.title.ifBlank { "Video" })
                .setContentText("Nur Ton · ${t(pos)}" + if (dur > 0) " / ${t(dur)}" else "")
                .setOngoing(playing).setOnlyAlertOnce(true).setSilent(true)
                .setContentIntent(show)
                .addAction(if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play, if (playing) "Pause" else "Abspielen", pi(ctx, "toggle", 1))
                .also { b -> if (show != null) b.addAction(0, "Video zeigen", show) }
                .addAction(0, "Stopp", pi(ctx, "stop", 2))
                .setStyle(androidx.media.app.NotificationCompat.MediaStyle().setShowActionsInCompactView(0).setMediaSession(s.sessionToken))
                .build()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CH, "Video-Ton im Hintergrund", NotificationManager.IMPORTANCE_LOW))
        startForeground(ID, note(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        val p = VideoBg.player
        when (intent?.action) {
            "toggle" -> p?.let { if (it.playWhenReady) it.pause() else it.play() }
            "stop" -> { p?.pause(); VideoBg.stopAudioOnly(this); return START_NOT_STICKY }
        }
        if (p == null || !VideoBg.audioOnly) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY }
        VideoAudioService.update(this)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        session?.let { runCatching { it.isActive = false; it.release() } }; session = null
        super.onDestroy()
    }
}
