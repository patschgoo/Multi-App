package com.multiapp.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.multiapp.MainActivity
import com.multiapp.data.NotifLook.look
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * The words of the recordings under Werkzeuge › Aufnahmen (picked 11A + 11B): recognised on the phone (Android 13+),
 * never sent anywhere. Kept in [FILE] by file name like the marks, and in the backup.
 */
object RecTexts {
    const val FILE = "recordings-text.json"
    /** short enough to be written out right after recording; longer ones wait for the charger */
    const val SHORT_MS = 5 * 60_000L
    private const val KEEP_GONE = 40L * 86_400_000L

    /** bumped when a text was added or grew */
    var version by mutableStateOf(0)
        private set
    /** name of the recording being written out, and how far (0..1) */
    var working by mutableStateOf<String?>(null)
        internal set
    var progress by mutableStateOf(0f)
        internal set
    /** why the last try stopped, for the page of that recording */
    var problem by mutableStateOf<Pair<String, String>?>(null)
        internal set

    private var all: HashMap<String, RecText>? = null

    /** Android can recognise sound from a file since version 13. */
    fun possible(ctx: Context) = Build.VERSION.SDK_INT >= 33 && SpeechIn.offlineAvailable(ctx)

    private fun store(ctx: Context) = File(ctx.filesDir, FILE)

    @Synchronized
    private fun load(ctx: Context): HashMap<String, RecText> = all ?: HashMap<String, RecText>().also { m ->
        SideFiles.readObject(store(ctx), "Texte der Aufnahmen", ctx)?.let { o ->
            for (k in o.keys()) runCatching {
                val e = o.getJSONObject(k); val p = e.getJSONArray("p")
                m[k] = RecText((0 until p.length()).map { i -> p.getJSONArray(i).let { it.getLong(0) to it.getString(1) } }, if (e.has("to")) e.getLong("to") else null, e.optLong("at"))
            }
        }
        all = m
    }

    @Synchronized
    private fun save(ctx: Context) {
        val o = JSONObject()
        load(ctx).forEach { (k, v) ->
            o.put(k, JSONObject().put("p", JSONArray(v.parts.map { JSONArray().put(it.first).put(it.second) })).put("at", v.at).also { e -> v.upTo?.let { e.put("to", it) } })
        }
        SideFiles.write(store(ctx), o.toString())
    }

    /** After a restored backup: read again. */
    @Synchronized fun reload() { all = null; bump() }

    @Synchronized fun of(ctx: Context, f: File): RecText? = load(ctx)[f.name]

    @Synchronized
    fun set(ctx: Context, f: File, t: RecText?) { if (t == null) load(ctx).remove(f.name) else load(ctx)[f.name] = t; save(ctx); bump() }

    @Synchronized
    fun renamed(ctx: Context, from: File, to: File) { load(ctx).remove(from.name)?.let { load(ctx)[to.name] = it; save(ctx) }; bump() }

    private val main by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
    private fun bump() { main.post { version++ } }

    /** Texts of recordings deleted for good go after a while (a recording in the Papierkorb can still come back with its text). */
    @Synchronized
    fun tidy(ctx: Context, files: List<File>) {
        val names = files.map { it.name }.toSet(); val now = System.currentTimeMillis()
        val m = load(ctx)
        var changed = false
        for ((k, v) in m.toMap()) {
            if (k in names) { if (v.at < 0) { m[k] = v.copy(at = -v.at); changed = true } } // it came back
            else if (v.at >= 0) { m[k] = v.copy(at = -now); changed = true } // gone since now
            else if (now + v.at > KEEP_GONE) { m.remove(k); changed = true }
        }
        if (changed) save(ctx)
    }

    // ---------------------------------------------------------------- making them

    private val queue = java.util.concurrent.LinkedBlockingDeque<File>()
    @Volatile var running = false
        internal set
    @Volatile var stopNow = false

    /** Writes these out one after another; must be called while the app is on screen (Android allows it only then). */
    fun make(ctx: Context, files: List<File>) {
        val new = files.filter { it !in queue && it.name != working }
        if (new.isEmpty()) return
        problem = null
        queue.addAll(new)
        stopNow = false
        if (!running) runCatching { ContextCompat.startForegroundService(ctx.applicationContext, Intent(ctx.applicationContext, RecTextService::class.java)) }
    }

    internal fun next(): File? = queue.poll()
    fun waiting(f: File) = f in queue
    fun cancel() { queue.clear(); stopNow = true }

    fun charging(ctx: Context) = ctx.getSystemService(BatteryManager::class.java)?.isCharging == true

    /** On its own (switch „Aufnahmen von selbst in Text“): short ones at once, long ones while charging. */
    fun auto(ctx: Context) {
        if (!Store.prefs.recText || !possible(ctx) || !SpeechIn.hasPermission(ctx) || Recordings.active) return
        val app = ctx.applicationContext
        Thread {
            val files = runCatching { Recordings.list(app) }.getOrDefault(emptyList())
            runCatching { tidy(app, files.map { it.file }) }
            val plugged = charging(app)
            val todo = files.filter { r -> of(app, r.file)?.done != true && r.dur > 0 && (plugged || r.dur <= SHORT_MS) }.map { it.file }
            if (todo.isNotEmpty()) main.post { make(app, todo) }
        }.apply { priority = Thread.MIN_PRIORITY }.start()
    }

    private class Piece(val at: Long, val pcm: ShortArray?)
    /** Stop for all: the phone can't, or the language is missing. */
    class Cannot(msg: String) : Exception(msg)

    /** Writes [f] out, going on where it stopped last time. Background thread. */
    internal fun write(ctx: Context, f: File, onProgress: (Float) -> Unit) {
        val dur = VoiceMemo.durationMs(f.absolutePath).coerceAtLeast(1)
        val old = of(ctx, f)?.takeIf { !it.done }
        val parts = ArrayList(old?.parts ?: emptyList())
        val from = old?.upTo ?: 0L
        val pieces = ArrayBlockingQueue<Piece>(3)
        var broken: Throwable? = null
        var alive = true
        // one thread cuts the sound into pieces, this one has them recognised
        val reader = Thread {
            try {
                var cut: SpeechCut? = null
                SpeechIn.decode(f, from) { pcm, n, rate, ch, atMs ->
                    val c = cut ?: SpeechCut(rate, ch, atMs) { at, p -> while (alive && !pieces.offer(Piece(at, p), 200, TimeUnit.MILLISECONDS)) Unit }.also { cut = it }
                    c.feed(pcm, n)
                    alive
                }
                cut?.end()
            } catch (e: Throwable) { broken = e }
            while (alive && !pieces.offer(Piece(0, null), 200, TimeUnit.MILLISECONDS)) Unit
        }.apply { start() }
        var unsaved = 0
        try {
            while (true) {
                val p = pieces.take()
                if (p.pcm == null) break
                if (stopNow) { set(ctx, f, RecText(parts.toList(), p.at, System.currentTimeMillis())); return }
                onProgress(p.at.toFloat() / dur)
                val t = SpeechIn.recognisePiece(ctx, p.pcm)
                if (!t.isNullOrBlank()) { parts += p.at to t; unsaved++ }
                // seen while it grows, and nothing is lost when the phone goes off
                if (unsaved >= 5) { unsaved = 0; set(ctx, f, RecText(parts.toList(), p.at + p.pcm.size / 16, System.currentTimeMillis())) }
            }
            broken?.let { if (parts.isEmpty()) throw IllegalStateException("Diese Aufnahme lässt sich nicht lesen.") }
            set(ctx, f, RecText(parts.toList(), null, System.currentTimeMillis()))
        } finally { alive = false; reader.join(1000) }
    }
}

/** Writes recordings out with the screen off; the notification shows how far it is and stops it. */
class RecTextService : Service() {
    companion object {
        private const val ID = 0x3B5
        private const val CH = "recorder-text"
    }

    private fun note(name: String, p: Float): Notification {
        val open = PendingIntent.getActivity(this, 0x3B6, OwnIntents.sign(this, Intent(this, MainActivity::class.java).putExtra("open", "WERKZEUGE")
            .putExtra("action", "aufnahmen").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 0x3B7, Intent(this, RecTextService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CH).look(NotifLook.Kind.MUSIC).setContentTitle("Aufnahme wird zu Text").setContentText(name)
            .setProgress(100, (p * 100).toInt(), p <= 0f).setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setContentIntent(open).addAction(0, "Anhalten", stop).build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(NotificationChannel(CH, "Aufnahmen in Text", NotificationManager.IMPORTANCE_LOW))
        if (intent?.action == "stop") { RecTexts.cancel(); if (!RecTexts.running) stopSelf(); return START_NOT_STICKY }
        val shown = runCatching {
            if (Build.VERSION.SDK_INT >= 30) startForeground(ID, note("", 0f), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(ID, note("", 0f))
        }.isSuccess
        if (RecTexts.running) return START_NOT_STICKY
        if (!shown) { RecTexts.cancel(); stopSelf(); return START_NOT_STICKY }
        RecTexts.running = true
        Thread {
            while (true) {
                val f = RecTexts.next() ?: break
                if (!f.isFile) continue
                RecTexts.working = f.name; RecTexts.progress = 0f
                try {
                    RecTexts.write(this, f) { p ->
                        RecTexts.progress = p
                        runCatching { nm?.notify(ID, note(f.nameWithoutExtension, p)) }
                    }
                } catch (e: RecTexts.Cannot) { RecTexts.problem = f.name to e.message.orEmpty(); RecTexts.cancel() }
                catch (e: Throwable) { RecTexts.problem = f.name to (e.message ?: "Das hat nicht geklappt.") }
                RecTexts.working = null
            }
            RecTexts.running = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }.start()
        return START_NOT_STICKY
    }

    override fun onDestroy() { if (RecTexts.running) RecTexts.cancel(); super.onDestroy() }
}
