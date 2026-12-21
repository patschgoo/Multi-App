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

/**
 * The smaller data files next to data.json (Bibliothek, Lese-Positionen, Musik, Dokumente, Zuletzt geöffnet …), p17 3A:
 * written like data.json ([SafeFile.write]: temp file, flushed, renamed), and a file that can't be read is never
 * written over with an empty state: it is kept aside as "<name>.broken-…" and the last good state ("<name>.good",
 * copied each time the file was read fine) is loaded instead.
 */
object SideFiles {
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "sidefiles").apply { isDaemon = true } }

    /** Says once that a file was damaged (on the main thread, as a short message). */
    private fun tell(ctx: android.content.Context?, label: String, recovered: Boolean) {
        val c = ctx?.applicationContext ?: return
        val text = if (recovered) "$label-Daten waren beschädigt. Der letzte gute Stand wurde geladen."
        else "$label-Daten waren beschädigt und wurden beiseitegelegt."
        android.os.Handler(android.os.Looper.getMainLooper()).post { runCatching { android.widget.Toast.makeText(c, text, android.widget.Toast.LENGTH_LONG).show() } }
    }

    fun good(f: File) = File(f.absoluteFile.parentFile, f.name + ".good")

    /** Reads [f] as a JSON object; null when there is no file (or nothing could be recovered). */
    fun readObject(f: File, label: String, ctx: android.content.Context? = null): org.json.JSONObject? = read(f, label, ctx) { org.json.JSONObject(it) }

    /** Reads [f] as a JSON array; null when there is no file (or nothing could be recovered). */
    fun readArray(f: File, label: String, ctx: android.content.Context? = null): org.json.JSONArray? = read(f, label, ctx) { org.json.JSONArray(it) }

    private fun <T> read(f: File, label: String, ctx: android.content.Context?, parse: (String) -> T): T? {
        if (!f.exists()) return null
        runCatching { parse(f.readText()) }.getOrNull()?.let { v ->
            // the copy of a good state is made in the background, it is only needed when the file breaks later
            io.execute { runCatching { SafeFile.copy(f, good(f)) } }
            return v
        }
        SafeFile.keepBroken(f)
        val g = good(f)
        val back = if (g.exists()) runCatching { parse(g.readText()) }.getOrNull() else null
        if (back != null) runCatching { SafeFile.copy(g, f) }
        tell(ctx, label, back != null)
        return back
    }

    /** Writes [text] to [f] crash-safely. Errors leave the old file as it was. */
    fun write(f: File, text: String) { runCatching { SafeFile.write(f, text.toByteArray()) } }
}

/**
 * Merging a file from a Sicherung into the one on the phone (p17 2A): what is on the phone stays, what only the
 * Sicherung has is added. Objects are merged key by key; lists of objects are matched by their id field
 * ([ID_KEYS]), other lists by value. Pure (unit-tested).
 */
object JsonMerge {
    private val ID_KEYS = listOf("u", "p", "path", "name", "id", "r")

    fun merge(phone: Any?, backup: Any?): Any? = when {
        phone == null || phone == org.json.JSONObject.NULL -> backup
        backup == null || backup == org.json.JSONObject.NULL -> phone
        phone is org.json.JSONObject && backup is org.json.JSONObject -> {
            val out = org.json.JSONObject(phone.toString())
            backup.keys().forEach { k -> out.put(k, merge(if (phone.has(k)) phone.get(k) else null, backup.get(k))) }
            out
        }
        phone is org.json.JSONArray && backup is org.json.JSONArray -> mergeArrays(phone, backup)
        else -> phone
    }

    private fun idOf(o: Any?): String? {
        if (o !is org.json.JSONObject) return o?.toString()
        val k = ID_KEYS.firstOrNull { o.has(it) } ?: return o.toString()
        return k + "=" + o.opt(k)
    }

    private fun mergeArrays(phone: org.json.JSONArray, backup: org.json.JSONArray): org.json.JSONArray {
        val out = org.json.JSONArray()
        val seen = HashMap<String, Int>()
        for (i in 0 until phone.length()) { val v = phone.get(i); idOf(v)?.let { seen[it] = out.length() }; out.put(v) }
        for (i in 0 until backup.length()) {
            val v = backup.get(i)
            val id = idOf(v)
            val at = id?.let { seen[it] }
            if (at == null) { id?.let { seen[it] = out.length() }; out.put(v) }
            else if (v is org.json.JSONObject && out.get(at) is org.json.JSONObject) out.put(at, merge(out.get(at), v))
        }
        return out
    }

    /** Merges two JSON texts (object or array); the phone text wins when the backup can't be read. */
    fun mergeText(phone: String?, backup: String): String {
        val b = runCatching { org.json.JSONTokener(backup).nextValue() }.getOrNull() ?: return phone ?: backup
        val p = phone?.let { runCatching { org.json.JSONTokener(it).nextValue() }.getOrNull() }
        return merge(p, b).toString()
    }
}
