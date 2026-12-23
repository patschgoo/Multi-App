package com.multiapp.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

/** Where the Werkzeuge (PDF, Bilder) take their files from and save their results. */
object ToolFiles {
    /** A saved result: [file] when written as a plain file, [uri] for opening and sharing, [where] for the message. */
    class Saved(val file: File?, val uri: Uri, val where: String, val name: String, val mime: String)

    fun workDir(ctx: Context, sub: String) = File(ctx.cacheDir, "tools/$sub").apply { mkdirs() }

    /** The album for every edited picture (picked 2026-12-23): from the picture tools and from the photo editor. */
    const val EDITED = "Bearbeitet"

    /** Removes work copies of earlier sessions. */
    fun clearWork(ctx: Context) { runCatching { File(ctx.cacheDir, "tools").deleteRecursively() } }

    fun displayName(ctx: Context, uri: Uri): String {
        if (uri.scheme == "file") return SafeName.of(uri.lastPathSegment, "Datei")
        val n = runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()
        return SafeName.of(n ?: uri.lastPathSegment, "Datei")
    }

    fun mime(ctx: Context, uri: Uri, name: String): String =
        (if (uri.scheme == "content") ctx.contentResolver.getType(uri) else null)
            ?: android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
            ?: "application/octet-stream"

    /** Copies a picked document into the cache (tools read it many times). */
    fun copyIn(ctx: Context, uri: Uri, sub: String): File {
        val name = displayName(ctx, uri)
        val dir = File(workDir(ctx, sub), System.nanoTime().toString()).apply { mkdirs() }
        val f = File(dir, name)
        (ctx.contentResolver.openInputStream(uri) ?: error("Datei kann nicht gelesen werden")).use { i -> f.outputStream().use { i.copyTo(it) } }
        return f
    }

    /**
     * Saves into Dokumente/Multi-App/<sub> (PDFs) or Bilder/Multi-App (pictures): a plain file with "all files"
     * access, otherwise through MediaStore. Never overwrites: "Name (2).pdf". [album]: into Bilder/<album> instead.
     */
    fun save(ctx: Context, pictures: Boolean, sub: String, name: String, mime: String, album: String? = null, write: (OutputStream) -> Unit): Saved {
        val base = SafeName.of(name, "Datei")
        val top = if (pictures) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_DOCUMENTS
        val place = album?.let { SafeName.of(it, EDITED) } ?: if (sub.isBlank()) "Multi-App" else "Multi-App/$sub"
        val rel = "$top/$place"
        val shown = (if (pictures) "Bilder" else "Dokumente") + "/$place"
        if (FileOps.hasAccess()) {
            val dir = File(Environment.getExternalStorageDirectory(), rel).apply { mkdirs() }
            val stem = base.substringBeforeLast('.'); val ext = base.substringAfterLast('.', "")
            var f = File(dir, base)
            var n = 2
            while (f.exists()) f = File(dir, if (ext.isEmpty()) "$stem ($n)" else "$stem ($n).$ext").also { n++ }
            try { FileOutputStream(f).use { write(it); it.fd.sync() } } catch (e: Throwable) { f.delete(); throw e }
            android.media.MediaScannerConnection.scanFile(ctx, arrayOf(f.path), arrayOf(mime), null)
            return Saved(f, FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f), shown, f.name, mime).also { ToolRecent.add(ctx, it) }
        }
        val v = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, base)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, rel)
        }
        val coll = if (pictures) MediaStore.Images.Media.EXTERNAL_CONTENT_URI else MediaStore.Files.getContentUri("external")
        val uri = ctx.contentResolver.insert(coll, v) ?: error("Speichern nicht möglich")
        try { (ctx.contentResolver.openOutputStream(uri) ?: error("Speichern nicht möglich")).use { write(it) } }
        catch (e: Throwable) { runCatching { ctx.contentResolver.delete(uri, null, null) }; throw e }
        return Saved(null, uri, shown, base, mime).also { ToolRecent.add(ctx, it) }
    }

    fun open(ctx: Context, s: Saved) = runCatching {
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(s.uri, s.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Öffnen mit").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    fun share(ctx: Context, list: List<Saved>) = runCatching {
        if (list.isEmpty()) return@runCatching
        val i = if (list.size == 1) Intent(Intent.ACTION_SEND).setType(list[0].mime).putExtra(Intent.EXTRA_STREAM, list[0].uri)
        else Intent(Intent.ACTION_SEND_MULTIPLE).setType(if (list.all { it.mime == list[0].mime }) list[0].mime else "*/*")
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(list.map { it.uri }))
        ctx.startActivity(Intent.createChooser(i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}
