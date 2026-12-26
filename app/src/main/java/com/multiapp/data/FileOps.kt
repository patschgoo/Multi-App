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

    /** Access to all files: "all files" on Android 11+, the classic storage permission on Android 10. */
    fun hasAccess(): Boolean =
        if (android.os.Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else runCatching {
            androidx.core.content.ContextCompat.checkSelfPermission(Store.app, android.Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

    /** Asks for that access: the system page on Android 11+, else [askLegacy] (a permission request from the screen). */
    fun askAccess(ctx: Context, askLegacy: () -> Unit) {
        if (android.os.Build.VERSION.SDK_INT < 30) { askLegacy(); return }
        runCatching {
            ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}")))
        }.onFailure { runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } }
    }

    /** The permissions [askAccess] asks for on Android 10. */
    val LEGACY_PERMS = arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE, android.Manifest.permission.WRITE_EXTERNAL_STORAGE)

    fun kind(f: File): Kind = when (f.extension.lowercase()) {
        "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "avif", "bmp", "svg", "ico" -> Kind.IMAGE
        in com.multiapp.data.formats.Images.RAW -> Kind.IMAGE
        "mp4", "mkv", "webm", "3gp", "mov", "avi", "m4v", "ogv", "flv" -> Kind.VIDEO
        "mp3", "m4a", "m4b", "aac", "ogg", "oga", "wav", "flac", "opus", "amr", "mid", "midi", "xmf", "mka", "3ga" -> Kind.AUDIO
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "odt", "ods", "odp", "csv", "rtf", "md", "epub", "mobi", "azw3", "fb2",
        "djvu", "djv", "cbz", "cbr", "cb7", "cbt", "eml", "msg" -> Kind.DOC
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

    /** „Öffnen mit …“ (picked 7A): always shows Android's app chooser, also when a default app is set. */
    fun openWith(ctx: Context, f: File): Boolean = try {
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri(ctx, f), mime(f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, "Öffnen mit").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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
    /** Sorts a folder listing. Reads from the disk: call off the main thread. */
    fun sorted(files: List<File>, by: Int, desc: Boolean): List<File> {
        // Each value is read once per file (every read is a disk access), not again for every comparison.
        val isDir = files.associateWith { it.isDirectory }
        val num: Map<File, Long> = when (by) {
            1 -> files.associateWith { it.lastModified() }
            2 -> files.associateWith { if (isDir[it] == true) (it.list()?.size ?: 0).toLong() else it.length() }
            else -> emptyMap()
        }
        val c: Comparator<File> = when (by) {
            1, 2 -> compareBy { num[it] ?: 0L }
            3 -> compareBy<File> { it.extension.lowercase() }.then(ByName.by { it.name })
            else -> ByName.by { it.name }
        }
        return files.sortedWith(compareBy<File> { isDir[it] != true }.then(if (desc) c.reversed() else c))
    }

    const val TRASH_DAYS = 30

    /** Moves [f] into the Papierkorb on its own storage (see [FileTrash]). Call off the main thread. */
    fun moveToTrash(ctx: Context, f: File): Boolean = FileTrash.moveToTrash(ctx, f)

    /** Deletes Papierkorb items older than [TRASH_DAYS] days and old temporary copies. Runs in the background at app start. */
    fun purgeTrash(ctx: Context) {
        if (hasAccess()) runCatching { FileTrash.refresh(ctx, purge = true) }
        if (hasAccess()) runCatching { FileIndex.freeDownloads(ctx) }
        runCatching { cleanCache(ctx) }
        runCatching { cleanNoteLeftovers(ctx) }
        runCatching { Attachments.cleanOrphans(ctx) }
    }

    /**
     * Note photos and earlier versions that belong to no note any more (neither in Notizen nor in Zuletzt gelöscht).
     * Photos younger than a day are left alone, so a note that is being created right now keeps its picture.
     */
    fun cleanNoteLeftovers(ctx: Context) {
        // The save file could not be read this time or a few days ago: notes may still come back from a backup or „Frühere Stände“,
        // so their pictures and versions stay (second check 8)
        val mark = File(ctx.filesDir, "load_problem_at")
        if (Store.loadProblem != null) { runCatching { mark.writeText("") }; return }
        if (mark.exists()) { if (System.currentTimeMillis() - mark.lastModified() < 14 * 86_400_000L) return else mark.delete() }
        val (ids, images) = java.util.concurrent.FutureTask(java.util.concurrent.Callable {
            val all = Store.notes.toList() + Store.noteTrash.map { it.first }
            all.map { it.id }.toSet() to all.flatMap { n -> n.files.map { File(it).name } }.toSet()
        }).also { android.os.Handler(android.os.Looper.getMainLooper()).post(it) }.get(10, java.util.concurrent.TimeUnit.SECONDS)
        // Nothing loaded (new install or unreadable save file): don't guess, keep everything
        if (ids.isEmpty()) return
        val limit = System.currentTimeMillis() - 86_400_000L
        File(ctx.filesDir, "images").listFiles()?.forEach { f -> if (f.isFile && f.name !in images && !f.name.startsWith(Attachments.PREFIX) && f.lastModified() < limit) f.delete() }
        NoteVersions.retainOnly(ctx, ids)
    }

    /**
     * Temporary copies (files opened from archives, picked archives, shared app bundles) are removed after a day,
     * so they don't pile up in the app's storage.
     */
    fun cleanCache(ctx: Context, maxAgeMs: Long = 86_400_000L) {
        val limit = System.currentTimeMillis() - maxAgeMs
        listOf("archive-view", "picked", "share").forEach { sub ->
            File(ctx.cacheDir, sub).listFiles()?.forEach { f ->
                if (f.lastModified() < limit) runCatching { f.deleteRecursively() }
            }
        }
    }

    fun copyRec(src: File, dest: File): Boolean = runCatching { src.copyRecursively(dest, overwrite = false); true }.getOrDefault(false)

    fun folderSize(f: File): Long = if (f.isFile) f.length() else f.walkTopDown().filter { it.isFile }.sumOf { it.length() }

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
