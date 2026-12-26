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
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/** What to do when a file with the same name already exists in the target folder. */
enum class Conflict(val label: String) {
    SKIP("Überspringen"), REPLACE("Ersetzen"), KEEP_BOTH("Beide behalten"), REPLACE_IF_NEWER("Nur ersetzen, wenn neuer"),
    /** Folders: add the new content to the existing folder; files with the same name are replaced (old one into the Papierkorb). */
    MERGE("Zusammenführen");

    companion object {
        /** Choices for a folder (folders are never replaced as a whole) and for a file. */
        val forFolder = listOf(MERGE, KEEP_BOTH, SKIP)
        val forFile = listOf(SKIP, REPLACE, KEEP_BOTH, REPLACE_IF_NEWER)
    }
}

/**
 * Copying / moving in the background with progress, pause and cancel. A notification shows it while it runs
 * (foreground service, so it keeps going when the app is closed).
 */
object CopyJob {
    var running by mutableStateOf(false)
        private set
    var paused by mutableStateOf(false)
    var title by mutableStateOf("")
    var current by mutableStateOf("")
    var progress by mutableFloatStateOf(0f)
        private set
    var done by mutableIntStateOf(0)
        private set
    var failed by mutableIntStateOf(0)
        private set
    var secondsLeft by mutableStateOf<Long?>(null)
        private set
    /** bumped when a job ends, so file lists reload */
    var finished by mutableIntStateOf(0)
        private set
    @Volatile private var cancel = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Names in [dir] that clash with [files]. */
    fun conflicts(files: List<File>, dir: File): List<File> = files.filter { File(dir, it.name).exists() && it.parentFile?.canonicalPath != dir.canonicalPath }

    /** Jobs started while another one runs: they wait and run one after the other. */
    private class Waiting(val files: List<File>, val dir: File, val move: Boolean, val decide: (File) -> Conflict)
    private val queue = java.util.concurrent.ConcurrentLinkedQueue<Waiting>()
    /** start() and the end of a job hand over under this lock, so a job started in that moment is never lost */
    private val gate = Any()
    /** how many jobs wait after the running one */
    var queued by mutableIntStateOf(0)
        private set

    fun start(ctx: Context, files: List<File>, dir: File, move: Boolean, decide: (File) -> Conflict) {
        val app = ctx.applicationContext
        // a second copy/move while one runs is queued instead of dropped
        synchronized(gate) {
            if (running) { queue.add(Waiting(files, dir, move, decide)); queued = queue.size; return }
            running = true
        }
        runJob(app, files, dir, move, decide)
    }

    private fun runJob(app: Context, files: List<File>, dir: File, move: Boolean, decide: (File) -> Conflict) {
        running = true; paused = false; cancel = false; progress = 0f; done = 0; failed = 0; secondsLeft = null
        title = "${if (files.size == 1) "1 Element" else "${files.size} Elemente"} ${if (move) "verschieben" else "kopieren"} nach ${dir.name}"
        runCatching { app.startForegroundService(Intent(app, CopyService::class.java)) }
        scope.launch {
            val total = files.sumOf { FileOps.folderSize(it) }.coerceAtLeast(1)
            var bytes = 0L
            val t0 = System.currentTimeMillis()
            fun tick(n: Long) {
                bytes += n
                progress = (bytes.toFloat() / total).coerceIn(0f, 1f)
                val el = (System.currentTimeMillis() - t0) / 1000.0
                secondsLeft = if (el > 2 && bytes > 0) ((total - bytes) / (bytes / el)).toLong() else null
            }
            for (f in files) {
                if (cancel) break
                if (dir.canonicalPath == f.canonicalPath || dir.canonicalPath.startsWith(f.canonicalPath + File.separator)) { failed++; continue } // not into itself
                var dest = File(dir, f.name)
                var rule = Conflict.REPLACE
                if (dest.exists() && dest.canonicalPath != f.canonicalPath) {
                    rule = decide(f)
                    when (rule) {
                        Conflict.SKIP -> { tick(FileOps.folderSize(f)); continue }
                        Conflict.KEEP_BOTH -> dest = ArchiveOps.uniqueFile(dir, f.name)
                        Conflict.REPLACE_IF_NEWER -> if (f.isFile && dest.isFile && f.lastModified() <= dest.lastModified()) { tick(FileOps.folderSize(f)); continue }
                        // Folders are merged, files replaced safely (see transfer)
                        Conflict.REPLACE, Conflict.MERGE -> {}
                    }
                } else if (dest.canonicalPath == f.canonicalPath) {
                    // moving into the folder it is already in: nothing to do (no "(2)" copy); copying there makes a copy
                    if (move) { done++; tick(FileOps.folderSize(f)); continue }
                    dest = ArchiveOps.uniqueFile(dir, f.name)
                }
                current = f.name
                went.clear()
                val ok = transfer(app, f, dest, move, rule, ::tick)
                if (went.isNotEmpty()) {
                    Moved.apply(app, went.toList())
                    // Android's file list: the old names are free, the files are at their new place
                    FileIndex.changed(app, went.flatMap { (a, b) -> FileIndex.pathsBefore(b, a.absolutePath) + FileIndex.pathsOf(b) })
                }
                if (ok) done++ else failed++
            }
            val wasCancelled = cancel
            val nm = app.getSystemService(NotificationManager::class.java)
            if (wasCancelled) nm.cancel(CopyService.ID)
            else nm.notify(CopyService.ID + 1, NotificationCompat.Builder(app, CopyService.CH).look(com.multiapp.data.NotifLook.Kind.COPY)
                .setContentTitle(if (failed == 0) "Fertig: ${com.multiapp.ui.anz(done, "Element")}" else "Fertig: ${com.multiapp.ui.anz(done, "Element")}, $failed fehlgeschlagen").setContentText(dir.absolutePath)
                .setAutoCancel(true).build())
            finished++
            // the next waiting job (cancelling stops only the running one)
            // taken and "not running any more" in one step: a job started right now is either taken here or runs itself
            val next = synchronized(gate) { queue.poll().also { if (it == null) running = false } }
            queued = queue.size
            if (next != null) { runJob(app, next.files, next.dir, next.move, next.decide); return@launch }
            paused = false; current = ""
            // CopyService ends itself; stopping it here could come before it has shown its notification (Android ends the app then)
        }
    }

    fun cancel() { cancel = true; paused = false }

    /** Cancels the running job and every waiting one. */
    fun cancelAll() { queue.clear(); queued = 0; cancel() }

    /** What the running job really moved, for [Moved] (only used by the job's own thread). */
    private val went = ArrayList<Pair<File, File>>()

    /** Hidden name next to [dest] that a copy is written to first; only a finished copy gets the real name. */
    private fun partFile(dest: File) = File(dest.parentFile, ".${dest.name}.multiapp-part")

    /**
     * Copies or moves [src] to [dest]. When [dest] exists, folders are merged and files replaced: the new file is
     * copied next to it first, then the old one goes to the Papierkorb and the copy takes its name. Cancelling or
     * an error leaves the existing files as they were.
     */
    private fun transfer(app: Context, src: File, dest: File, move: Boolean, rule: Conflict, tick: (Long) -> Unit): Boolean {
        if (cancel) return false
        if (!dest.exists()) {
            if (move && src.renameTo(dest)) { went += src to dest; tick(FileOps.folderSize(dest)); return true }
            val part = partFile(dest)
            part.deleteRecursively()
            if (copyTree(src, part, tick) && part.renameTo(dest)) { if (move) went += src to dest; return !move || src.deleteRecursively() }
            // the original is untouched here (only copied), so the half copy can go
            part.deleteRecursively()
            return false
        }
        if (src.isDirectory && dest.isDirectory) {
            var ok = true
            for (c in src.listFiles() ?: emptyArray()) {
                if (cancel) return false
                if (!transfer(app, c, File(dest, c.name), move, rule, tick)) ok = false
            }
            if (move && ok) src.delete()
            return ok
        }
        if (src.isFile && dest.isFile) {
            if (rule == Conflict.REPLACE_IF_NEWER && src.lastModified() <= dest.lastModified()) { tick(src.length()); return true }
            return replaceFile(app, src, dest, move, tick)
        }
        // A file and a folder with the same name: keep both
        return transfer(app, src, ArchiveOps.uniqueFile(dest.parentFile ?: return false, src.name), move, rule, tick)
    }

    private fun replaceFile(app: Context, src: File, dest: File, move: Boolean, tick: (Long) -> Unit): Boolean {
        val part = partFile(dest)
        part.delete()
        val renamed = move && src.renameTo(part)
        if (renamed) tick(part.length())
        else if (!copyTree(src, part, tick)) { part.delete(); return false }
        if (cancel) { if (renamed) part.renameTo(src) else part.delete(); return false }
        // The replaced file goes to the Papierkorb; when that isn't possible nothing is changed
        if (!FileOps.moveToTrash(app, dest)) { if (renamed) part.renameTo(src) else part.delete(); return false }
        if (!part.renameTo(dest) && !(FileOps.copyRec(part, dest) && part.delete())) {
            // nothing may get lost in a hidden part file: a moved file goes back to where it was (the replaced one is in the Papierkorb)
            if (dest.exists() && part.exists()) dest.delete()
            if (renamed && part.exists() && !part.renameTo(src)) part.renameTo(ArchiveOps.uniqueFile(dest.parentFile ?: src.parentFile!!, src.name))
            else if (!renamed) part.delete()
            return false
        }
        if (move) went += src to dest
        if (move && !renamed) src.delete()
        return true
    }

    private fun copyTree(src: File, dest: File, tick: (Long) -> Unit): Boolean {
        if (cancel) return false
        if (src.isDirectory) {
            if (!dest.exists() && !dest.mkdirs()) return false
            return (src.listFiles() ?: emptyArray()).all { copyTree(it, File(dest, it.name), tick) }
        }
        return runCatching {
            src.inputStream().use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        while (paused && !cancel) Thread.sleep(200)
                        if (cancel) error("abgebrochen")
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n); tick(n.toLong())
                    }
                }
            }
            dest.setLastModified(src.lastModified())
            true
        }.getOrElse { dest.delete(); false }
    }

    fun timeLeft(): String = secondsLeft?.let { s -> if (s >= 60) "noch ${s / 60} Min." else "noch $s Sek." } ?: ""
}

class CopyService : Service() {
    companion object { const val ID = 0x60C; const val CH = "copy" }
    /** Android 15 limits dataSync services to 6 hours a day. */
    override fun onTimeout(startId: Int, fgsType: Int) { CopyJob.cancel(); stopSelf() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "pause" -> CopyJob.paused = !CopyJob.paused
            "cancel" -> CopyJob.cancel()
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "Kopieren", NotificationManager.IMPORTANCE_LOW))
        startForeground(ID, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        if (!CopyJob.running) { stopSelf(); return START_NOT_STICKY }
        // the processor stays awake while copying, also with the screen off (released when done)
        if (awake == null) awake = getSystemService(android.os.PowerManager::class.java)
            ?.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "multiapp:copy")?.apply { setReferenceCounted(false); runCatching { acquire(6 * 3_600_000L) } }
        if (intent?.action == null) scope.launch {
            while (CopyJob.running) { nm.notify(ID, note()); delay(1000) }
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private var awake: android.os.PowerManager.WakeLock? = null

    override fun onDestroy() {
        runCatching { if (awake?.isHeld == true) awake?.release() }; awake = null
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel(); super.onDestroy()
    }

    private fun pi(action: String, code: Int) = PendingIntent.getService(this, code, Intent(this, CopyService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun note(): Notification {
        val open = PendingIntent.getActivity(this, 0x60D, AreaWin.intent(this, "DATEIEN"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CH)
            .look(com.multiapp.data.NotifLook.Kind.COPY)
            .setContentTitle(CopyJob.title.ifBlank { "Kopieren" })
            .setContentText(listOf(if (CopyJob.paused) "Pausiert" else CopyJob.current, CopyJob.timeLeft()).filter { it.isNotBlank() }.joinToString(" · "))
            .setProgress(100, (CopyJob.progress * 100).toInt(), false)
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open)
            .addAction(0, if (CopyJob.paused) "Fortsetzen" else "Pause", pi("pause", 1))
            .addAction(0, "Abbrechen", pi("cancel", 2))
            .build()
    }
}
