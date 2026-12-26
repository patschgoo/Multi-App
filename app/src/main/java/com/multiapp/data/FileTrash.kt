package com.multiapp.data

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import java.io.File

/** One item in a Papierkorb folder, stored as [name] (see [TrashIndex.disguise]). [orig] is empty when the original place is unknown (found in the folder without a list entry). */
data class TrashItem(val dir: File, val name: String, val orig: String, val time: Long) {
    val file get() = File(dir, name)
    val key get() = file.path
    /** The name to show and to restore under ([name] is the disguised one in the folder). */
    val title get() = if (orig.isNotEmpty()) File(orig).name else TrashIndex.realName(name)
}

/**
 * The list of a Papierkorb folder, kept in the folder itself (".index" file) so it survives reinstalling the app
 * or restoring an older Sicherung. One line per item: name, time, original path, separated by tabs. Pure JVM.
 */
object TrashIndex {
    const val FILE = ".index"

    data class Entry(val name: String, val time: Long, val orig: String)

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r")
    private fun unesc(s: String): String {
        val b = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) { 't' -> b.append('\t'); 'n' -> b.append('\n'); 'r' -> b.append('\r'); else -> b.append(s[i + 1]) }
                i += 2
            } else { b.append(c); i++ }
        }
        return b.toString()
    }

    fun encode(entries: List<Entry>): String = entries.joinToString("") { "${esc(it.name)}\t${it.time}\t${esc(it.orig)}\n" }

    fun decode(text: String): List<Entry> = text.split('\n').mapNotNull { line ->
        val p = line.split('\t')
        if (p.size < 3) return@mapNotNull null
        val t = p[1].toLongOrNull() ?: return@mapNotNull null
        Entry(unesc(p[0]), t, unesc(p.drop(2).joinToString("\t")))
    }

    /**
     * Brings the list in line with the folder: entries whose file is gone are dropped, files without an entry get
     * one (original place unknown, counted from [now] so they are not purged at once). [names] are the files in the folder.
     */
    fun reconcile(entries: List<Entry>, names: Collection<String>, now: Long): List<Entry> {
        val present = names.filter { it != FILE && it != "$FILE.tmp" && it != ".nomedia" }.toSet()
        val kept = entries.filter { it.name in present }.distinctBy { it.name }
        val known = kept.map { it.name }.toSet()
        return kept + present.filter { it !in known }.sorted().map { Entry(it, now, "") }
    }

    private val DISGUISE = Regex("^~[0-9a-z]+~(?=.)")
    /** What a file name may be long, in bytes (Android's storage). */
    private const val MAX_NAME = 255

    /**
     * The name [name] has inside the Papierkorb folder: „~k3x9~AudioVoice.apk“. No other app that looks for a file by its
     * name finds the deleted one there, so a new download keeps its own name. The ending stays (previews go by it).
     */
    fun disguise(name: String, id: Long): String {
        val pre = "~" + id.toString(36) + "~"
        val room = MAX_NAME - pre.length
        if (name.toByteArray().size <= room) return pre + name
        val ext = name.substringAfterLast('.', "").let { if (it.isEmpty() || it.length > 12) "" else ".$it" }
        var base = name.removeSuffix(ext)
        while (base.isNotEmpty() && (base + ext).toByteArray().size > room) base = base.dropLast(if (base.last().isLowSurrogate()) 2 else 1)
        return pre + base + ext
    }

    fun isDisguised(name: String) = DISGUISE.containsMatchIn(name)

    /** The name without the disguise. */
    fun realName(name: String): String = name.replaceFirst(DISGUISE, "")

    /** Entries older than [days] days. */
    fun expired(entries: List<Entry>, now: Long, days: Int): List<Entry> = entries.filter { it.time < now - days * 86_400_000L }
}

/**
 * Papierkorb for files: one hidden folder ".Papierkorb-MultiApp" on each storage (internal, SD card, USB stick),
 * so deleting is an instant rename on the same storage. Disk work runs off the main thread; [items] is for the screen.
 */
object FileTrash {
    const val DIR = ".Papierkorb-MultiApp"

    /** What the Papierkorb screen shows (changed on the main thread only). */
    val items = mutableStateListOf<TrashItem>()

    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val lock = Any()

    /** The storage [f] is on (longest matching root), internal storage when none matches. */
    fun volumeRoot(ctx: Context, f: File): File {
        val path = runCatching { f.canonicalPath }.getOrDefault(f.absolutePath)
        val roots = runCatching { Volumes.all(ctx).map { it.root } }.getOrDefault(emptyList()) + FileOps.root
        return roots.filter { r ->
            val rp = runCatching { r.canonicalPath }.getOrDefault(r.absolutePath)
            path == rp || path.startsWith(rp + File.separator)
        }.maxByOrNull { it.absolutePath.length } ?: FileOps.root
    }

    private fun trashIn(root: File): File? {
        val dir = File(root, DIR)
        if (!dir.exists() && !dir.mkdirs()) return null
        runCatching { File(dir, ".nomedia").let { if (!it.exists()) it.createNewFile() } }
        return dir.takeIf { it.isDirectory && it.canWrite() }
    }

    /** All Papierkorb folders that exist now (on mounted storages). */
    private fun allDirs(ctx: Context): List<File> {
        val roots = (runCatching { Volumes.all(ctx).map { it.root } }.getOrDefault(emptyList()) + FileOps.root).distinctBy { it.absolutePath }
        return roots.map { File(it, DIR) }.filter { it.isDirectory }
    }

    private fun read(dir: File): List<TrashIndex.Entry> =
        runCatching { TrashIndex.decode(File(dir, TrashIndex.FILE).readText()) }.getOrDefault(emptyList())

    private fun write(dir: File, entries: List<TrashIndex.Entry>) {
        val tmp = File(dir, TrashIndex.FILE + ".tmp")
        runCatching {
            tmp.writeText(TrashIndex.encode(entries))
            if (!tmp.renameTo(File(dir, TrashIndex.FILE))) { File(dir, TrashIndex.FILE).writeText(TrashIndex.encode(entries)); tmp.delete() }
        }
    }

    /** A place in [dir] for something called [name], under a disguised name that isn't taken. */
    private fun placeFor(dir: File, name: String): File {
        var id = System.currentTimeMillis()
        while (true) { val f = File(dir, TrashIndex.disguise(name, id)); if (!f.exists()) return f; id++ }
    }

    /**
     * Files put into the Papierkorb by versions before the disguise get their hidden name too, and Android forgets where
     * they were. The new name is listed before the rename, so nothing loses its old place when the app is ended in between.
     */
    private fun disguiseOld(ctx: Context, dir: File) {
        val list = TrashIndex.reconcile(read(dir), names(dir), System.currentTimeMillis())
        val old = list.filter { !TrashIndex.isDisguised(it.name) }
        if (old.isEmpty()) return
        val to = HashMap<String, String>()
        var id = System.currentTimeMillis()
        old.forEach { e ->
            var n = TrashIndex.disguise(e.name, id++)
            while (File(dir, n).exists()) n = TrashIndex.disguise(e.name, id++)
            to[e.name] = n
        }
        write(dir, list + old.map { it.copy(name = to.getValue(it.name)) })
        val left = ArrayList<String>()
        old.forEach { e ->
            val f = File(dir, to.getValue(e.name))
            if (File(dir, e.name).renameTo(f) && e.orig.isNotEmpty()) left += FileIndex.pathsBefore(f, e.orig)
        }
        write(dir, TrashIndex.reconcile(read(dir), names(dir), System.currentTimeMillis()))
        FileIndex.changed(ctx, left)
    }

    private fun names(dir: File) = dir.list()?.toList() ?: emptyList()

    /**
     * Puts a copy of [input] (e.g. a photo before it is replaced by an edited version) into the Papierkorb of the storage
     * [origPath] is on, listed with that original place. Call off the main thread.
     */
    fun keepCopy(ctx: Context, input: java.io.InputStream, origPath: String): Boolean {
        val orig = File(origPath)
        val dir = trashIn(volumeRoot(ctx, orig)) ?: trashIn(FileOps.root) ?: return false
        synchronized(lock) {
            val dest = placeFor(dir, orig.name)
            val ok = runCatching { dest.outputStream().use { input.copyTo(it) }; true }.getOrElse { dest.delete(); false }
            if (ok) {
                val e = TrashIndex.Entry(dest.name, System.currentTimeMillis(), orig.absolutePath)
                write(dir, TrashIndex.reconcile(read(dir), names(dir), System.currentTimeMillis()).filter { it.name != dest.name } + e)
            }
            post(ctx)
            return ok
        }
    }

    /**
     * Moves [f] into the Papierkorb of its own storage (instant rename). Falls back to a copy only when the rename fails.
     * Call off the main thread.
     */
    fun moveToTrash(ctx: Context, f: File): Boolean {
        val dir = trashIn(volumeRoot(ctx, f)) ?: trashIn(FileOps.root) ?: return false
        synchronized(lock) {
            val dest = placeFor(dir, f.name)
            val left = FileIndex.pathsOf(f)
            val ok = f.renameTo(dest) || (FileOps.copyRec(f, dest) && f.deleteRecursively())
            // the name is free again right away, for every kind of file (picked 1A)
            if (ok) FileIndex.changed(ctx, left)
            // A copy that is there (also when deleting the original failed half-way) is listed, so it is shown and purged
            if (dest.exists()) {
                val e = TrashIndex.Entry(dest.name, System.currentTimeMillis(), f.absolutePath)
                write(dir, TrashIndex.reconcile(read(dir), names(dir), System.currentTimeMillis()).filter { it.name != dest.name } + e)
            }
            post(ctx)
            return ok
        }
    }

    /**
     * Reads every Papierkorb folder, takes over entries from older versions (list in the app data, folder inside the
     * app folder), removes items older than [FileOps.TRASH_DAYS] days and updates [items]. Call off the main thread.
     */
    fun refresh(ctx: Context, purge: Boolean = false) {
        synchronized(lock) {
            migrateOld(ctx)
            val now = System.currentTimeMillis()
            for (dir in allDirs(ctx)) {
                disguiseOld(ctx, dir)
                var list = TrashIndex.reconcile(read(dir), names(dir), now)
                if (purge) {
                    val old = TrashIndex.expired(list, now, FileOps.TRASH_DAYS)
                    old.forEach { File(dir, it.name).deleteRecursively() }
                    list = list.filter { e -> old.none { it.name == e.name } || File(dir, e.name).exists() }
                }
                write(dir, list)
            }
        }
        post(ctx)
    }

    /** Lists from versions before the per-storage Papierkorb: Store.trash (in data.json) and the old app-folder trash. */
    private fun migrateOld(ctx: Context) {
        val internal = File(FileOps.root, DIR)
        File(ctx.getExternalFilesDir(null), "Papierkorb").listFiles()?.forEach { old ->
            trashIn(FileOps.root)?.let { d ->
                val dest = File(d, old.name)
                if (!old.renameTo(dest)) { FileOps.copyRec(old, dest); old.deleteRecursively() }
            }
        }
        val legacy = Store.trash.toList()
        if (legacy.isEmpty() || !internal.isDirectory) return
        val times = HashMap(Store.trashTime)
        val list = read(internal).toMutableList()
        legacy.forEach { (n, p) ->
            if (File(internal, n).exists() && list.none { it.name == n }) list += TrashIndex.Entry(n, times[n] ?: System.currentTimeMillis(), p)
            else if (list.any { it.name == n && it.orig.isEmpty() }) {
                val i = list.indexOfFirst { it.name == n }
                list[i] = list[i].copy(orig = p, time = times[n] ?: list[i].time)
            }
        }
        write(internal, list)
        main.post {
            Store.trash.removeAll { it in legacy }
            legacy.forEach { Store.trashTime.remove(it.first) }
            Store.save()
        }
    }

    private fun post(ctx: Context) {
        val all = allDirs(ctx).flatMap { d -> read(d).map { TrashItem(d, it.name, it.orig, it.time) } }.sortedByDescending { it.time }
        main.post { items.clear(); items.addAll(all) }
    }

    /** Puts the newest trashed copy of each of [paths] back (the "Rückgängig" after a delete). Returns how many came back. Call off the main thread. */
    fun restorePaths(ctx: Context, paths: Collection<String>): Int {
        val want = paths.toSet()
        val found = synchronized(lock) { allDirs(ctx).flatMap { d -> read(d).map { TrashItem(d, it.name, it.orig, it.time) } } }
            .filter { it.orig in want }.groupBy { it.orig }.mapNotNull { (_, l) -> l.maxByOrNull { it.time } }
        return found.count { runCatching { restore(ctx, it) }.getOrDefault(false) }
    }

    /** Where [item] goes back to: its old place, or the Download folder when that is unknown. */
    fun targetOf(item: TrashItem): File = if (item.orig.isNotEmpty()) File(item.orig) else File(ArchiveOps.downloads, item.title)

    /** True when something with the same name is already at [item]'s old place (then the screen asks, picked 7A). */
    fun clashes(item: TrashItem): Boolean = targetOf(item).exists()

    /**
     * Puts [item] back where it was (Download folder when unknown); a missing folder is made again.
     * When the name is taken there: [replace] true puts the file that is there into the Papierkorb first, false keeps
     * both („Name (2)“). Call off the main thread.
     */
    fun restore(ctx: Context, item: TrashItem, replace: Boolean = false): Boolean {
        synchronized(lock) {
            val src = item.file
            if (!src.exists()) { forget(item); post(ctx); return false }
            val target = targetOf(item)
            val parent = target.parentFile ?: FileOps.root
            parent.mkdirs()
            if (replace && target.exists()) moveToTrash(ctx, target)
            val dest = if (replace && !target.exists()) target else ArchiveOps.uniqueFile(parent, target.name)
            val ok = src.renameTo(dest) || (FileOps.copyRec(src, dest) && src.deleteRecursively())
            if (ok) { forget(item); FileIndex.changed(ctx, FileIndex.pathsOf(dest)) }
            post(ctx)
            return ok
        }
    }

    /** Deletes [item] for good. Call off the main thread. */
    fun deleteForever(ctx: Context, item: TrashItem) {
        synchronized(lock) {
            item.file.deleteRecursively()
            forget(item)
            post(ctx)
        }
    }

    private fun forget(item: TrashItem) {
        write(item.dir, read(item.dir).filter { it.name != item.name })
    }
}
