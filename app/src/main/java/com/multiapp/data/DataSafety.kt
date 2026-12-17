package com.multiapp.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

/** Crash-safe writing: temp file, flushed to the disk, then renamed over the old file. Pure java.io (unit-tested). */
object SafeFile {
    /** Writes [bytes] to [f]. On any error [f] keeps its old content and an IOException is thrown. */
    fun write(f: File, bytes: ByteArray) {
        val dir = f.absoluteFile.parentFile ?: throw IOException("Kein Ordner für ${f.name}")
        dir.mkdirs()
        val tmp = File(dir, f.name + ".tmp")
        FileOutputStream(tmp).use { o -> o.write(bytes); o.flush(); o.fd.sync() }
        if (!tmp.renameTo(f)) {
            tmp.delete()
            throw IOException("${f.name} konnte nicht ersetzt werden")
        }
    }

    /** Copies [src] to [dst] the same safe way and keeps the modification time. */
    fun copy(src: File, dst: File) {
        val dir = dst.absoluteFile.parentFile ?: throw IOException("Kein Ordner für ${dst.name}")
        dir.mkdirs()
        val tmp = File(dir, dst.name + ".tmp")
        src.inputStream().use { i -> FileOutputStream(tmp).use { o -> i.copyTo(o); o.flush(); o.fd.sync() } }
        tmp.setLastModified(src.lastModified())
        if (!tmp.renameTo(dst)) {
            tmp.delete()
            throw IOException("${dst.name} konnte nicht angelegt werden")
        }
    }

    /** Keeps a damaged file next to it as "<name>.broken-<time>" (at most [keep] of them). Returns the copy, or null. */
    fun keepBroken(f: File, now: Long = System.currentTimeMillis(), keep: Int = 3): File? {
        if (!f.exists()) return null
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date(now))
        val dst = File(f.absoluteFile.parentFile, "${f.name}.broken-$stamp")
        val ok = runCatching { copy(f, dst) }.isSuccess
        f.absoluteFile.parentFile?.listFiles()?.filter { it.name.startsWith("${f.name}.broken-") }
            ?.sortedByDescending { it.name }?.drop(keep)?.forEach { it.delete() }
        return dst.takeIf { ok }
    }
}

/**
 * The daily safety copies of data.json ("Frühere Stände"): before data.json is replaced for the first time on a day,
 * the file as it was is copied to filesDir/snapshots/data-YYYY-MM-DD.json. The newest [KEEP] stay. Offline only.
 */
object DailyCopies {
    const val KEEP = 7
    private val NAME = Regex("""data-(\d{4}-\d{2}-\d{2})\.json""")
    /** The data as it was right before the last restore (kept apart from the daily copies). */
    const val BEFORE_RESTORE = "data-vorher.json"

    /** One safety copy; [time] is when its content was saved. */
    data class Copy(val file: File, val day: LocalDate, val time: Long)

    fun dir(filesDir: File) = File(filesDir, "snapshots")

    /** Makes today's copy of [data] unless there already is one. Returns true when a copy was made. */
    fun maybeKeep(data: File, dir: File, today: LocalDate = LocalDate.now(), keep: Int = KEEP): Boolean {
        if (!data.exists() || data.length() == 0L) return false
        val target = File(dir, "data-$today.json")
        if (target.exists()) return false
        SafeFile.copy(data, target)
        prune(dir, keep)
        return true
    }

    /** Newest first. */
    fun list(dir: File): List<Copy> = dir.listFiles().orEmpty().mapNotNull { f ->
        val m = NAME.matchEntire(f.name) ?: return@mapNotNull null
        runCatching { Copy(f, LocalDate.parse(m.groupValues[1]), f.lastModified()) }.getOrNull()
    }.sortedByDescending { it.day }

    fun prune(dir: File, keep: Int = KEEP) { list(dir).drop(keep).forEach { it.file.delete() } }

    /** Keeps [data] as [BEFORE_RESTORE] (replacing an older one). */
    fun keepBeforeRestore(data: File, dir: File): Boolean {
        if (!data.exists() || data.length() == 0L) return false
        return runCatching { SafeFile.copy(data, File(dir, BEFORE_RESTORE)) }.isSuccess
    }

    fun beforeRestore(dir: File): File? = File(dir, BEFORE_RESTORE).takeIf { it.exists() }
}

/** What went wrong while reading data.json; shown once as a dialog. */
data class LoadProblem(
    /** true = nothing could be read; false = some entries were skipped */
    val whole: Boolean,
    /** entries that could not be read */
    val skipped: Int,
    /** name of the copy of the damaged file, e.g. data.json.broken-20261217-101500 */
    val keptAs: String?,
)

/** "Erledigte Aufgaben nach 90 Tagen löschen" (pure, unit-tested). */
object TaskCleanup {
    const val DAYS = 90

    /** Done tasks finished more than [days] days before [now]. Tasks without a finish time are left alone. */
    fun oldDone(tasks: List<Task>, now: Long, days: Int = DAYS): List<Task> {
        val cut = now - days * 86_400_000L
        return tasks.filter { it.done && it.doneAt != null && it.doneAt < cut }
    }
}
