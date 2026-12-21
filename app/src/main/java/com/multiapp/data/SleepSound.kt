package com.multiapp.data

import com.multiapp.data.NotifLook.look
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import com.multiapp.R
import kotlin.math.PI
import kotlin.math.sin

/** Einschlafgeräusche: noise made on the phone (no files, no internet), stops by itself after a while. */
object SleepSound {
    val KINDS = listOf("Rosa Rauschen", "Braunes Rauschen", "Weißes Rauschen", "Meereswellen", "Regen")
    var playing by mutableStateOf<Int?>(null)
    /** when it stops (ms), null = until stopped */
    var endsAt by mutableStateOf<Long?>(null)
    var volume by mutableStateOf(0.6f)

    fun start(ctx: Context, kind: Int, minutes: Int) {
        val i = Intent(ctx, SleepSoundService::class.java).setAction("play").putExtra("kind", kind).putExtra("min", minutes)
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
    }

    fun stop(ctx: Context) { runCatching { ctx.startService(Intent(ctx, SleepSoundService::class.java).setAction("stop")) } }

    /** One block of samples for [kind]; [state] keeps the filters running between blocks. */
    internal class Gen(private val kind: Int, private val rate: Int) {
        private val rnd = java.util.Random()
        private var b0 = 0.0; private var b1 = 0.0; private var b2 = 0.0; private var b3 = 0.0; private var b4 = 0.0; private var b5 = 0.0; private var b6 = 0.0
        private var brown = 0.0
        private var t = 0L
        private var drop = 0.0

        private fun white() = rnd.nextGaussian() * 0.25
        private fun pink(): Double {
            val w = white()
            b0 = 0.99886 * b0 + w * 0.0555179; b1 = 0.99332 * b1 + w * 0.0750759; b2 = 0.96900 * b2 + w * 0.1538520
            b3 = 0.86650 * b3 + w * 0.3104856; b4 = 0.55000 * b4 + w * 0.5329522; b5 = -0.7616 * b5 - w * 0.0168980
            val p = b0 + b1 + b2 + b3 + b4 + b5 + b6 + w * 0.5362; b6 = w * 0.115926
            return p * 0.2
        }
        private fun brownN(): Double { brown = (brown + white() * 0.08) * 0.995; return brown * 3.0 }

        fun fill(buf: ShortArray) {
            for (i in buf.indices) {
                val v = when (kind) {
                    0 -> pink()
                    1 -> brownN()
                    2 -> white() * 0.6
                    3 -> { // slow waves: brown noise that swells every ~9 s
                        val s = 0.55 + 0.45 * sin(2 * PI * t / (rate * 9.0))
                        brownN() * s * s
                    }
                    else -> { // rain: pink noise with a few soft drops
                        if (rnd.nextInt(rate / 30) == 0) drop = 0.5 + rnd.nextDouble() * 0.5
                        drop *= 0.997
                        pink() * 0.8 + white() * drop * 0.5
                    }
                }
                t++
                buf[i] = (v.coerceIn(-1.0, 1.0) * 32767 * volume).toInt().toShort()
            }
        }
    }
}

class SleepSoundService : Service() {
    @Volatile private var run = false
    private var thread: Thread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "play") {
            val kind = intent.getIntExtra("kind", 0).coerceIn(0, SleepSound.KINDS.size - 1)
            val min = intent.getIntExtra("min", 30)
            foreground(kind)
            stopThread()
            SleepSound.playing = kind
            SleepSound.endsAt = if (min > 0) System.currentTimeMillis() + min * 60_000L else null
            play(kind)
        } else {
            stopThread()
            SleepSound.playing = null; SleepSound.endsAt = null
            stopFg(); stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun foreground(kind: Int) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("sleep", "Einschlafgeräusche", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 0x7A50, Intent(this, SleepSoundService::class.java).setAction("stop"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, "sleep")
            .look(com.multiapp.data.NotifLook.Kind.SLEEP)
            .setContentTitle(SleepSound.KINDS[kind])
            .setContentText("Einschlafgeräusch läuft")
            .setContentIntent(ClockAlarms.openPi(this, "tab:4", 0x7A06))
            .setOngoing(true).setSilent(true)
            .addAction(0, "Stopp", stop)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(0x7A51, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(0x7A51, n)
    }

    private fun play(kind: Int) {
        run = true
        thread = Thread {
            val rate = 22050
            val min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(maxOf(min, rate)).setTransferMode(AudioTrack.MODE_STREAM).build()
            val gen = SleepSound.Gen(kind, rate)
            val buf = ShortArray(rate / 10)
            track.play()
            var fade = 1f
            try {
                while (run) {
                    gen.fill(buf)
                    val end = SleepSound.endsAt
                    if (end != null) {
                        val left = end - System.currentTimeMillis()
                        if (left <= 0) break
                        // the last half minute gets quieter
                        fade = (left / 30_000f).coerceIn(0f, 1f)
                        if (fade < 1f) for (i in buf.indices) buf[i] = (buf[i] * fade).toInt().toShort()
                    }
                    track.write(buf, 0, buf.size)
                }
            } finally {
                runCatching { track.stop() }; track.release()
            }
            if (run) { run = false; SleepSound.playing = null; SleepSound.endsAt = null; stopFg(); stopSelf() }
        }.apply { isDaemon = true; start() }
    }

    private fun stopThread() { run = false; thread?.join(500); thread = null }

    @Suppress("DEPRECATION")
    private fun stopFg() { if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else stopForeground(true) }

    override fun onDestroy() { stopThread(); SleepSound.playing = null; SleepSound.endsAt = null; super.onDestroy() }
}
