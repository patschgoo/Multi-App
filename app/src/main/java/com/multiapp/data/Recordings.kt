package com.multiapp.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.multiapp.data.NotifLook.look
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Werkzeuge › Aufnahmen (picked features 23A): a voice recorder with pause and marks. Recordings are ordinary .m4a files
 * in Recordings/Multi-App (other apps and the PC see them); the marks are kept in recordings.json (in the backup).
 * Recording goes on with the screen off: a small foreground service holds the microphone.
 */
object Recordings {
    data class Rec(val file: File, val dur: Long, val marks: List<Long>) {
        val title: String get() = file.nameWithoutExtension
    }

    const val FILE = "recordings.json"

    var active by mutableStateOf(false)
        private set
    var paused by mutableStateOf(false)
        private set
    /** marks of the recording that is running, in ms from its start */
    var marks by mutableStateOf<List<Long>>(emptyList())
        private set
    var current: File? = null
        private set
    /** bumped when the list on disk changes */
    var version by mutableStateOf(0)
        private set
    /** the + menu asked to start right away */
    @Volatile var autoStart = false
    /** the search wants this one opened (file name, time in ms) */
    var openName by mutableStateOf<Pair<String, Long?>?>(null)

    private var rec: MediaRecorder? = null
    /** what is written while recording, see [RawRec] */
    private var raw: File? = null
    private var runningSince = 0L
    private var before = 0L

    fun dir(ctx: Context): File {
        val pub = File(Environment.getExternalStorageDirectory(), "Recordings/Multi-App")
        val d = if (FileOps.hasAccess()) pub else (ctx.getExternalFilesDir("Aufnahmen") ?: File(ctx.filesDir, "aufnahmen"))
        d.mkdirs()
        return d
    }

    /** ms recorded so far (pauses not counted) */
    fun elapsed(): Long = before + if (active && !paused) SystemClock.elapsedRealtime() - runningSince else 0L

    /** loudness 0..1 */
    fun level(): Float = if (!active || paused) 0f else runCatching { ((rec?.maxAmplitude ?: 0) / 20_000f).coerceIn(0f, 1f) }.getOrDefault(0f)

    private fun newFile(ctx: Context): File {
        val base = "Aufnahme " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm-ss"))
        return File(dir(ctx), "$base.m4a")
    }

    /** Starts recording (needs the microphone permission); false when the microphone could not be used. */
    fun start(ctx: Context): Boolean {
        if (active) return true
        val app = ctx.applicationContext
        val f = newFile(app)
        val out = RawRec.rawOf(f)
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(app) else @Suppress("DEPRECATION") MediaRecorder()
        val ok = runCatching {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.AAC_ADTS)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(44_100)
            r.setAudioEncodingBitRate(96_000)
            r.setOutputFile(out.absolutePath)
            r.prepare()
            r.start()
            true
        }.getOrElse { false }
        if (!ok) { runCatching { r.release() }; out.delete(); return false }
        rec = r; current = f; raw = out
        before = 0L; runningSince = SystemClock.elapsedRealtime()
        marks = emptyList(); paused = false; active = true
        runCatching { ContextCompat.startForegroundService(app, Intent(app, RecorderService::class.java)) }
        return true
    }

    fun pause(ctx: Context) {
        val r = rec ?: return
        if (paused) return
        if (runCatching { r.pause(); true }.getOrDefault(false)) {
            before += SystemClock.elapsedRealtime() - runningSince; paused = true
            RecorderService.refresh(ctx)
        }
    }

    fun resume(ctx: Context) {
        val r = rec ?: return
        if (!paused) return
        if (runCatching { r.resume(); true }.getOrDefault(false)) {
            runningSince = SystemClock.elapsedRealtime(); paused = false
            RecorderService.refresh(ctx)
        }
    }

    fun mark(ctx: Context) {
        if (!active) return
        marks = marks + elapsed()
        // kept right away, so a rescued recording has them too
        current?.let { f -> runCatching { putMarks(ctx, f, marks) } }
    }

    /** Recordings being turned into their .m4a right now */
    private val finishing = java.util.Collections.synchronizedSet(mutableSetOf<File>())

    private fun finish(app: Context, raw: File, target: File, m: List<Long>, then: (File?) -> Unit = {}) {
        finishing += raw
        Thread {
            val f = runCatching { RawRec.finish(raw, target) }.getOrNull()
            finishing -= raw
            runCatching {
                if (f == null || f.name != target.name || m.isEmpty()) putMarks(app, target, emptyList())
                if (f != null && m.isNotEmpty()) putMarks(app, f, m)
                // other apps (and the music library) see the new file
                if (f != null) android.media.MediaScannerConnection.scanFile(app, arrayOf(f.absolutePath), null, null)
            }
            main.post { version++; then(f); if (f != null) RecTexts.auto(app) }
        }.start()
    }

    /** After a crash or an empty battery: what was recorded until then becomes a normal recording (second check 4B). */
    fun rescue(ctx: Context) {
        val app = ctx.applicationContext
        if (active) return
        val left = RawRec.leftovers(dir(app)).filter { it !in finishing && it != raw }
        left.forEach { r ->
            val to = RawRec.targetOf(r) ?: return@forEach
            finish(app, r, to, marksOf(app, to)) { f ->
                if (f != null) com.multiapp.ui.toast(app, "Unterbrochene Aufnahme gerettet: ${f.nameWithoutExtension}")
            }
        }
    }

    /** Stops; returns the file when something usable was recorded. */
    fun stop(ctx: Context): File? {
        val r = rec ?: return null
        val f = current
        val m = marks
        val out = raw
        runCatching { r.stop() }
        runCatching { r.release() }
        rec = null; current = null; raw = null; active = false; paused = false; marks = emptyList()
        RecorderService.end(ctx)
        if (f == null || out == null || out.length() == 0L) { out?.delete(); return null }
        finish(ctx.applicationContext, out, f, m)
        return f
    }

    /** A discarded recording waiting out its „Rückgängig“ (bugs 2B); hidden from the list meanwhile. */
    @Volatile private var discarded: File? = null
    private val main by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }

    /**
     * Stops and throws the recording away. The file stays for [keepMs] (the message bar's „Rückgängig“);
     * the returned function keeps it as a normal recording, null when nothing usable was recorded.
     */
    fun cancel(ctx: Context, keepMs: Long = 7000L): (() -> Unit)? {
        val r = rec ?: return null
        val f = current
        val m = marks
        val out = raw
        runCatching { r.stop() }
        runCatching { r.release() }
        rec = null; current = null; raw = null; active = false; paused = false; marks = emptyList()
        RecorderService.end(ctx)
        val app = ctx.applicationContext
        if (f != null) runCatching { putMarks(app, f, emptyList()) }
        if (f == null || out == null || out.length() == 0L) { out?.delete(); return null }
        // an earlier one still waiting goes now
        discarded?.delete()
        val gone = RawRec.thrown(out).takeIf { out.renameTo(it) } ?: out
        discarded = gone
        main.postDelayed({ if (discarded == gone) { discarded = null; gone.delete() } }, keepMs)
        return {
            if (discarded == gone && gone.exists()) {
                discarded = null
                val back = if (gone == out || gone.renameTo(out)) out else gone
                finish(app, back, f, m)
            }
        }
    }

    // ---------------------------------------------------------------- list and marks

    private fun store(ctx: Context) = File(ctx.filesDir, FILE)

    private fun readMarks(ctx: Context): JSONObject = SideFiles.readObject(store(ctx), "Aufnahmen", ctx) ?: JSONObject()

    @Synchronized
    private fun writeMarks(ctx: Context, o: JSONObject) = SideFiles.write(store(ctx), o.toString())

    fun marksOf(ctx: Context, f: File): List<Long> = readMarks(ctx).optJSONArray(f.name)?.let { a -> (0 until a.length()).map { a.optLong(it) } } ?: emptyList()

    @Synchronized
    private fun putMarks(ctx: Context, f: File, m: List<Long>) {
        val o = readMarks(ctx)
        if (m.isEmpty() && !o.has(f.name)) return
        if (m.isEmpty()) o.remove(f.name) else o.put(f.name, JSONArray(m.sorted()))
        writeMarks(ctx, o)
    }

    fun setMarks(ctx: Context, f: File, m: List<Long>) { putMarks(ctx, f, m); version++ }

    /** The sound files themselves, in no order. */
    fun files(ctx: Context): List<File> = dir(ctx).listFiles()?.filter { it.isFile && isSound(it.name) }.orEmpty()
    fun isSound(name: String) = !name.startsWith(".") && name.substringAfterLast('.', "").lowercase() in setOf("m4a", "mp3", "aac", "ogg", "wav", "3gp", "amr", "opus")

    /** Puts recordings from a Sicherung back; what is on the phone stays. Returns how many came. */
    fun putBack(ctx: Context, from: List<File>): Int {
        val d = dir(ctx); val done = mutableListOf<String>()
        from.forEach { f ->
            var to = File(d, f.name)
            if (to.exists() && to.length() == f.length()) return@forEach
            var n = 2
            while (to.exists()) to = File(d, "${f.nameWithoutExtension} (${n++}).${f.extension}")
            val at = f.lastModified()
            if (runCatching { SafeFile.copy(f, to) }.isSuccess) { to.setLastModified(at); done += to.path } else to.delete()
        }
        if (done.isNotEmpty()) { android.media.MediaScannerConnection.scanFile(ctx, done.toTypedArray(), null, null); main.post { version++ } }
        return done.size
    }

    /** All recordings, newest first (reads lengths: call off the main thread). */
    fun list(ctx: Context): List<Rec> {
        val o = readMarks(ctx)
        return files(ctx).sortedByDescending { it.lastModified() }.map { f ->
            Rec(f, VoiceMemo.durationMs(f.absolutePath), o.optJSONArray(f.name)?.let { a -> (0 until a.length()).map { a.optLong(it) } } ?: emptyList())
        }
    }

    /** Renames a recording (its marks go along); false when the name is taken or not allowed. */
    fun rename(ctx: Context, f: File, name: String): Boolean {
        val clean = name.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
        if (clean.isEmpty()) return false
        val to = File(f.parentFile, clean + "." + f.extension)
        if (to.exists() || !f.renameTo(to)) return false
        val o = readMarks(ctx)
        o.optJSONArray(f.name)?.let { o.remove(f.name); o.put(to.name, it) }
        writeMarks(ctx, o)
        RecTexts.renamed(ctx, f, to)
        Moved.apply(ctx, listOf(f to to))
        runCatching { android.media.MediaScannerConnection.scanFile(ctx.applicationContext, arrayOf(f.absolutePath, to.absolutePath), null, null) }
        version++
        return true
    }

    fun changed() { version++ }

    fun clock(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
    }
}

/** Keeps the microphone while recording with the screen off; the notification has Pause/Weiter, Marke and Stopp. */
class RecorderService : Service() {
    companion object {
        const val ID = 0x3B1
        const val CH = "recorder"
        fun refresh(ctx: Context) {
            if (!Recordings.active) return
            runCatching { ctx.getSystemService(NotificationManager::class.java).notify(ID, note(ctx.applicationContext)) }
        }
        /** As a command after the start command, not stopService: stopped before it showed its notification, Android would end the whole app. */
        fun end(ctx: Context) {
            val app = ctx.applicationContext
            val i = Intent(app, RecorderService::class.java)
            runCatching { app.startService(i.setAction("end")) }.onFailure { runCatching { app.stopService(i) } }
        }

        private fun pi(ctx: Context, action: String, code: Int) = PendingIntent.getService(ctx, code, Intent(ctx, RecorderService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        fun note(ctx: Context): Notification {
            val open = PendingIntent.getActivity(ctx, 0x3B2, AreaWin.intent(ctx, "WERKZEUGE", "aufnahmen"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val paused = Recordings.paused
            return NotificationCompat.Builder(ctx, CH)
                .look(NotifLook.Kind.MUSIC)
                .setContentTitle(if (paused) "Aufnahme pausiert" else "Aufnahme läuft")
                .setContentText(Recordings.current?.nameWithoutExtension ?: "Aufnahmen")
                .setUsesChronometer(!paused)
                .setWhen(System.currentTimeMillis() - Recordings.elapsed())
                .setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setContentIntent(open)
                .addAction(0, if (paused) "Weiter" else "Pause", pi(ctx, "toggle", 1))
                .addAction(0, "Marke", pi(ctx, "mark", 2))
                .addAction(0, "Stopp", pi(ctx, "stop", 3))
                .build()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CH, "Aufnahmen", NotificationManager.IMPORTANCE_LOW))
        if (intent?.action == "end") {
            if (!Recordings.active) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
            return START_NOT_STICKY
        }
        val n = note(this)
        if (Build.VERSION.SDK_INT >= 30) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(ID, n)
        when (intent?.action) {
            "toggle" -> if (Recordings.paused) Recordings.resume(this) else Recordings.pause(this)
            "mark" -> { Recordings.mark(this); com.multiapp.ui.toast(this, "Marke gesetzt") }
            "stop" -> {
                val f = Recordings.stop(this)
                com.multiapp.ui.toast(this, if (f != null) "Aufnahme gespeichert" else "Nichts aufgenommen")
            }
        }
        if (!Recordings.active) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        // swiped away from the recent apps while recording: keep what was recorded
        if (Recordings.active) Recordings.stop(this)
        super.onDestroy()
    }
}
