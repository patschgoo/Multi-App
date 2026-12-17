package com.multiapp.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File

enum class Kind { IMAGE, VIDEO, AUDIO, DOC, ARCHIVE, APK, OTHER }

object FileOps {
    val root: File get() = Environment.getExternalStorageDirectory()

    private val ARCHIVE_EXT get() = ArchiveOps.EXTENSIONS - setOf("img", "jar", "001")
    private val ARCHIVE_SCAN = listOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "iso", "cab", "apks")

    fun hasAccess() = Environment.isExternalStorageManager()

    fun kind(f: File): Kind = when (f.extension.lowercase()) {
        "jpg", "jpeg", "png", "gif", "webp", "heic", "bmp" -> Kind.IMAGE
        "mp4", "mkv", "webm", "3gp", "mov", "avi" -> Kind.VIDEO
        "mp3", "m4a", "aac", "ogg", "wav", "flac", "opus", "amr" -> Kind.AUDIO
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "odt", "ods", "odp", "csv", "rtf", "md", "epub", "mobi", "azw3", "fb2" -> Kind.DOC
        "apk", "xapk", "apks", "apkm" -> Kind.APK
        in ARCHIVE_EXT -> Kind.ARCHIVE
        else -> Kind.OTHER
    }

    fun mime(f: File): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase())
            ?: if (f.extension.equals("apk", true)) "application/vnd.android.package-archive" else "*/*"

    fun uri(ctx: Context, f: File): Uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)

    fun open(ctx: Context, f: File): Boolean = try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri(ctx, f), mime(f))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) { false }

    fun share(ctx: Context, files: List<File>) {
        val uris = ArrayList(files.map { uri(ctx, it) })
        val i = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0]).setType(mime(files[0]))
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris).setType("*/*")
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, "Teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun list(dir: File, hidden: Boolean = false): List<File> = (dir.listFiles()?.toList() ?: emptyList())
        .filter { hidden || !it.name.startsWith(".") }
        .sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))

    /** Folders first, then by [by]: 0 Name, 1 Datum, 2 Größe, 3 Typ. */
    fun sorted(files: List<File>, by: Int, desc: Boolean): List<File> {
        val c: Comparator<File> = when (by) {
            1 -> compareBy { it.lastModified() }
            2 -> compareBy { if (it.isDirectory) (it.list()?.size ?: 0).toLong() else it.length() }
            3 -> compareBy<File> { it.extension.lowercase() }.thenBy { it.name.lowercase() }
            else -> compareBy { it.name.lowercase() }
        }
        return files.sortedWith(compareBy<File> { !it.isDirectory }.then(if (desc) c.reversed() else c))
    }

    /**
     * Hidden folder on the storage itself, so the trash survives reinstalling the app and moving
     * into it is an instant rename. Items older than [TRASH_DAYS] days are removed by [purgeTrash].
     */
    fun trashDir(ctx: Context): File {
        val dir = File(root, ".Papierkorb-MultiApp")
        if (!dir.exists()) {
            dir.mkdirs()
            runCatching { File(dir, ".nomedia").createNewFile() }
            // move items from the old place inside the app folder
            File(ctx.getExternalFilesDir(null), "Papierkorb").listFiles()?.forEach { old ->
                val d = File(dir, old.name)
                if (!old.renameTo(d)) { copyRec(old, d); old.deleteRecursively() }
            }
        }
        return dir
    }

    const val TRASH_DAYS = 30

    fun moveToTrash(ctx: Context, f: File): Boolean {
        val dest = ArchiveOps.uniqueFile(trashDir(ctx), f.name)
        val ok = f.renameTo(dest) || (copyRec(f, dest) && f.deleteRecursively())
        if (ok) { Store.trash.add(dest.name to f.absolutePath); Store.trashTime[dest.name] = System.currentTimeMillis(); Store.save() }
        return ok
    }

    /** Deletes trash items older than [TRASH_DAYS] days. Runs in the background at app start. */
    fun purgeTrash(ctx: Context) {
        if (!hasAccess() || Store.trash.isEmpty()) return
        val limit = System.currentTimeMillis() - TRASH_DAYS * 86_400_000L
        val now = System.currentTimeMillis()
        val old = Store.trash.filter { (n, _) -> (Store.trashTime[n] ?: now.also { Store.trashTime[n] = it }) < limit }
        if (old.isEmpty()) return
        val dir = trashDir(ctx)
        old.forEach { (n, _) -> File(dir, n).deleteRecursively(); Store.trashTime.remove(n) }
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            Store.trash.removeAll { p -> old.any { it.first == p.first } }
            Store.save()
        }
    }

    fun restore(ctx: Context, name: String): Boolean {
        val orig = Store.trash.firstOrNull { it.first == name }?.second ?: return false
        val src = File(trashDir(ctx), name)
        val dest = ArchiveOps.uniqueFile(File(orig).parentFile ?: root, File(orig).name)
        dest.parentFile?.mkdirs()
        val ok = src.renameTo(dest) || (copyRec(src, dest) && src.deleteRecursively())
        if (ok) { Store.trash.removeAll { it.first == name }; Store.trashTime.remove(name); Store.save() }
        return ok
    }

    fun deleteForever(ctx: Context, name: String) {
        File(trashDir(ctx), name).deleteRecursively()
        Store.trash.removeAll { it.first == name }
        Store.trashTime.remove(name)
        Store.save()
    }

    fun copyRec(src: File, dest: File): Boolean = runCatching { src.copyRecursively(dest, overwrite = false); true }.getOrDefault(false)

    fun paste(files: List<File>, dir: File, move: Boolean): Int {
        var n = 0
        files.forEach { f ->
            if (dir.canonicalPath.startsWith(f.canonicalPath)) return@forEach // no copy into itself
            val dest = ArchiveOps.uniqueFile(dir, f.name)
            val ok = if (move) f.renameTo(dest) || (copyRec(f, dest) && f.deleteRecursively()) else copyRec(f, dest)
            if (ok) n++
        }
        return n
    }

    fun folderSize(f: File): Long = if (f.isFile) f.length() else f.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /** Files of one kind across the whole storage via MediaStore, newest first. */
    fun byKind(ctx: Context, k: Kind, limit: Int = 500): List<File> {
        val uri = MediaStore.Files.getContentUri("external")
        @Suppress("DEPRECATION") val data = MediaStore.Files.FileColumns.DATA
        val (sel, args) = when (k) {
            Kind.IMAGE -> "${MediaStore.Files.FileColumns.MEDIA_TYPE}=?" to arrayOf("${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}")
            Kind.VIDEO -> "${MediaStore.Files.FileColumns.MEDIA_TYPE}=?" to arrayOf("${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO}")
            Kind.AUDIO -> "${MediaStore.Files.FileColumns.MEDIA_TYPE}=?" to arrayOf("${MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO}")
            Kind.DOC -> listOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "odt", "csv", "epub")
                .joinToString(" OR ") { "$data LIKE ?" } to listOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "odt", "csv", "epub").map { "%.$it" }.toTypedArray()
            Kind.ARCHIVE -> ARCHIVE_SCAN.joinToString(" OR ") { "$data LIKE ?" } to ARCHIVE_SCAN.map { "%.$it" }.toTypedArray()
            Kind.APK -> "$data LIKE ?" to arrayOf("%.apk")
            Kind.OTHER -> null to null
        }
        return query(ctx, uri, data, sel, args, limit)
    }

    fun recent(ctx: Context, limit: Int = 8): List<File> = query(ctx, MediaStore.Files.getContentUri("external"),
        MediaStore.Files.FileColumns.DATA,
        "${MediaStore.Files.FileColumns.MIME_TYPE} IS NOT NULL", null, limit * 3)
        .filter { !it.absolutePath.contains("/Android/") && !it.name.startsWith(".") }.take(limit)

    /** Files whose name contains [q] (from the media index). */
    fun search(ctx: Context, q: String, limit: Int = 30): List<File> = query(ctx, MediaStore.Files.getContentUri("external"),
        MediaStore.Files.FileColumns.DATA, "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?", arrayOf("%$q%"), limit * 2)
        .filter { !it.absolutePath.contains("/Android/") }.take(limit)

    /** The biggest files on the phone. */
    fun largest(ctx: Context, limit: Int = 40): List<Pair<File, Long>> {
        val out = mutableListOf<Pair<File, Long>>()
        runCatching {
            ctx.contentResolver.query(MediaStore.Files.getContentUri("external"),
                arrayOf(MediaStore.Files.FileColumns.DATA, MediaStore.Files.FileColumns.SIZE),
                "${MediaStore.Files.FileColumns.SIZE} > ?", arrayOf("${10L * 1024 * 1024}"),
                "${MediaStore.Files.FileColumns.SIZE} DESC")?.use { c ->
                while (c.moveToNext() && out.size < limit) {
                    val f = File(c.getString(0) ?: continue)
                    if (f.isFile) out += f to c.getLong(1)
                }
            }
        }
        return out
    }

    /** Groups of identical files (same size, then same content hash). Biggest waste first. */
    fun duplicates(ctx: Context, maxGroups: Int = 40): List<List<File>> {
        val bySize = mutableMapOf<Long, MutableList<File>>()
        runCatching {
            ctx.contentResolver.query(MediaStore.Files.getContentUri("external"),
                arrayOf(MediaStore.Files.FileColumns.DATA, MediaStore.Files.FileColumns.SIZE),
                "${MediaStore.Files.FileColumns.SIZE} > ?", arrayOf("${100L * 1024}"), null)?.use { c ->
                while (c.moveToNext()) {
                    val path = c.getString(0) ?: continue
                    if (path.contains("/Android/")) continue
                    bySize.getOrPut(c.getLong(1)) { mutableListOf() }.add(File(path))
                }
            }
        }
        val groups = mutableListOf<List<File>>()
        bySize.entries.filter { it.value.size > 1 }.sortedByDescending { it.key }.forEach { (_, files) ->
            if (groups.size >= maxGroups) return@forEach
            files.filter { it.isFile }.groupBy { runCatching { hash(it) }.getOrNull() }
                .filter { it.key != null && it.value.size > 1 }.values.forEach { groups += it }
        }
        return groups.sortedByDescending { g -> g.first().length() * (g.size - 1) }.take(maxGroups)
    }

    /** SHA-256 of the first and last MB plus the size: fast and good enough to find copies. */
    private fun hash(f: File): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(1 shl 20)
        java.io.RandomAccessFile(f, "r").use { r ->
            var n = r.read(buf); if (n > 0) md.update(buf, 0, n)
            if (r.length() > buf.size * 2L) { r.seek(r.length() - buf.size); n = r.read(buf); if (n > 0) md.update(buf, 0, n) }
        }
        md.update(f.length().toString().toByteArray())
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun query(ctx: Context, uri: Uri, data: String, sel: String?, args: Array<String>?, limit: Int): List<File> {
        val out = mutableListOf<File>()
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(data), sel, args, "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC")?.use { c ->
                while (c.moveToNext() && out.size < limit) {
                    c.getString(0)?.let { File(it) }?.takeIf { it.isFile }?.let { out.add(it) }
                }
            }
        }
        return out
    }

    /** Bytes per media type from MediaStore. */
    fun usage(ctx: Context): Map<Kind, Long> {
        val m = mutableMapOf<Kind, Long>()
        runCatching {
            @Suppress("DEPRECATION") val data = MediaStore.Files.FileColumns.DATA
            ctx.contentResolver.query(MediaStore.Files.getContentUri("external"),
                arrayOf(MediaStore.Files.FileColumns.SIZE, MediaStore.Files.FileColumns.MEDIA_TYPE, data), null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val size = c.getLong(0)
                    val k = when (c.getInt(1)) {
                        MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE -> Kind.IMAGE
                        MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO -> Kind.VIDEO
                        MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO -> Kind.AUDIO
                        else -> kind(File(c.getString(2) ?: ""))
                    }
                    m[k] = (m[k] ?: 0L) + size
                }
            }
        }
        return m
    }
}
