package com.multiapp.data.scan

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.multiapp.data.FileOps
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/** Everything that leaves the scanner except the plain PDF save: JPG, PNG, Word, text, share, print, gallery, own folder. Ported from Docs+. */
object ScanExport {
    private fun outDir(ctx: Context) = File(ctx.cacheDir, "exports").apply { mkdirs() }

    /** The text of each page: corrected by hand, else read now. Background thread. */
    fun texts(pages: List<ScanPage>): List<String> = pages.map { p ->
        p.text ?: runCatching { val b = Pipeline.render(p, 2200); Ocr.read(b).text.also { b.recycle() } }.getOrDefault("")
    }

    /** The page as it goes on paper: on A4/Letter … with a white margin, or as it is for "Wie gescannt". */
    private fun onPaper(img: Bitmap, paper: PaperSize, longSide: Int): Bitmap {
        if (paper == PaperSize.FIT) return img
        val (pw, ph, d) = Pipeline.place(img.width, img.height, paper)
        val s = longSide / maxOf(pw, ph)
        val out = Bitmap.createBitmap((pw * s).toInt(), (ph * s).toInt(), Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(Color.WHITE)
            drawBitmap(img, null, RectF(d.left * s, d.top * s, d.right * s, d.bottom * s), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return out
    }

    /** Builds the files in the app's cache. Background thread. */
    fun build(ctx: Context, name: String, pages: List<ScanPage>, paper: PaperSize, f: ScanFormat, searchable: Boolean, quality: Int): List<File> {
        val dir = outDir(ctx)
        dir.listFiles()?.forEach { it.delete() }
        val base = Pipeline.safeName(name)
        val (side, jpeg) = ScanSet.QUALITY[quality.coerceIn(0, 2)]
        return when (f) {
            ScanFormat.PDF -> listOf(File(dir, "$base.pdf").also { out -> FileOutputStream(out).use { Pipeline.writePdf(pages, paper, it, searchable, side, jpeg) } })
            ScanFormat.JPG, ScanFormat.PNG -> pages.mapIndexed { i, p ->
                val b = Pipeline.render(p, side)
                val c = onPaper(b, paper, side)
                val out = File(dir, if (pages.size == 1) "$base.${f.ext}" else "$base ${i + 1}.${f.ext}")
                FileOutputStream(out).use { c.compress(if (f == ScanFormat.PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, jpeg + 8, it) }
                if (c !== b) c.recycle()
                b.recycle()
                out
            }
            ScanFormat.WORD -> {
                val t = texts(pages)
                val content = pages.mapIndexed { i, _ ->
                    Docx.PageContent(null, t[i].split(Regex("\n\\s*\n")).map { it.trim() }.filter { it.isNotEmpty() })
                }
                listOf(File(dir, "$base.docx").also { Docx.write(it, name, content) })
            }
            ScanFormat.TEXT -> listOf(File(dir, "$base.txt").also { it.writeText(texts(pages).filter { t -> t.isNotBlank() }.joinToString("\n\n")) })
        }
    }

    /** Word with each page's picture above its text (for "Ordner wählen" and sharing it is the same file). */
    fun wordWithPictures(ctx: Context, name: String, pages: List<ScanPage>): File {
        val t = texts(pages)
        val content = pages.mapIndexed { i, p ->
            val b = Pipeline.render(p, 1600)
            val bos = ByteArrayOutputStream()
            b.compress(Bitmap.CompressFormat.JPEG, 85, bos)
            Docx.PageContent(Docx.Img(bos.toByteArray(), b.width, b.height).also { b.recycle() },
                t[i].split(Regex("\n\\s*\n")).map { it.trim() }.filter { it.isNotEmpty() })
        }
        return File(outDir(ctx), Pipeline.safeName(name) + ".docx").also { Docx.write(it, name, content) }
    }

    /**
     * "Speichern": into the folder from the scanner settings, else Dokumente/Scans.
     * Returns the saved files that are plain files (empty when saved through Android's folder access or MediaStore).
     */
    fun save(ctx: Context, files: List<File>, f: ScanFormat, set: ScanSet, hasAccess: Boolean): List<File> {
        if (set.dir.isNotEmpty()) { saveToTree(ctx, Uri.parse(set.dir), files, f.mime); return emptyList() }
        if (hasAccess) {
            val dir = Pipeline.scansDir.apply { mkdirs() }
            return files.map { src ->
                Pipeline.freeFile(dir, src.nameWithoutExtension, src.extension).also { src.copyTo(it); android.media.MediaScannerConnection.scanFile(ctx, arrayOf(it.path), arrayOf(f.mime), null) }
            }
        }
        files.forEach { src ->
            val v = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, src.name)
                put(MediaStore.MediaColumns.MIME_TYPE, f.mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOCUMENTS + "/Scans")
            }
            val u = ctx.contentResolver.insert(MediaStore.Files.getContentUri("external"), v) ?: return@forEach
            ctx.contentResolver.openOutputStream(u)?.use { out -> src.inputStream().use { it.copyTo(out) } }
        }
        return emptyList()
    }

    /** What "Automatisch speichern" wrote for the scan open now, so a second run (pages changed) replaces it instead of adding copies. */
    class AutoResult(val key: Int, val files: List<File>, val uris: List<Uri>, val id: String?, val where: String)

    /**
     * "Automatisch speichern" (p6 item 8): the finished scan in the format and folder from the scanner settings.
     * A PDF in Dokumente/Scans stays editable ("Scan bearbeiten"). [prev] is replaced. Background thread.
     */
    fun autoSave(ctx: Context, name: String, pages: List<ScanPage>, paper: PaperSize, set: ScanSet, hasAccess: Boolean, key: Int, prev: AutoResult?): AutoResult {
        val fmt = set.autoFmt()
        val (side, jpeg) = ScanSet.QUALITY[set.quality.coerceIn(0, 2)]
        val where = if (set.autoDir.isEmpty()) "Dokumente/Scans" else set.autoDirName.ifBlank { "eigener Ordner" }
        // the earlier copy goes, unless it is the PDF that is written over below
        prev?.uris?.forEach { u -> runCatching { android.provider.DocumentsContract.deleteDocument(ctx.contentResolver, u) } }
        val keepPdf = prev?.files?.firstOrNull()?.takeIf { fmt.format == ScanFormat.PDF && set.autoDir.isEmpty() && it.extension == "pdf" && it.exists() }
        prev?.files?.forEach { if (it != keepPdf) it.delete() }
        if (fmt.format == ScanFormat.PDF && set.autoDir.isEmpty()) {
            val f = Pipeline.savePdf(ctx, name, pages, paper, hasAccess, fmt.searchable, keepPdf, side, jpeg)
            val id = f?.let { runCatching { ScanStore.save(ctx, prev?.id, name, it, paper, pages) }.getOrNull() }
            f?.let { ScanStore.markLast(ctx, it.absolutePath) }
            return AutoResult(key, listOfNotNull(f), emptyList(), id, where)
        }
        val built = build(ctx, name, pages, paper, fmt.format, fmt.searchable, set.quality)
        if (set.autoDir.isNotEmpty()) {
            val uris = saveToTreeUris(ctx, Uri.parse(set.autoDir), built, fmt.format.mime)
            uris.firstOrNull()?.let { ScanStore.markLast(ctx, it.toString()) }
            return AutoResult(key, emptyList(), uris, null, where)
        }
        val files = save(ctx, built, fmt.format, set.copy(dir = ""), hasAccess)
        files.firstOrNull()?.let { ScanStore.markLast(ctx, it.absolutePath) }
        return AutoResult(key, files, emptyList(), null, where)
    }

    /** Like [saveToTree], but returns the new documents so they can be replaced later. */
    fun saveToTreeUris(ctx: Context, tree: Uri, files: List<File>, mime: String): List<Uri> {
        val dir = DocumentFile.fromTreeUri(ctx, tree) ?: return emptyList()
        return files.mapNotNull { f ->
            val name = generateSequence(1) { it + 1 }.map { if (it == 1) f.name else "${f.nameWithoutExtension} ($it).${f.extension}" }
                .first { dir.findFile(it) == null }
            val d = dir.createFile(mime, name) ?: return@mapNotNull null
            ctx.contentResolver.openOutputStream(d.uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
            d.uri
        }
    }

    /** Into a folder the person picked with Android's folder picker. Returns how many files were written. */
    fun saveToTree(ctx: Context, tree: Uri, files: List<File>, mime: String): Int {
        val dir = DocumentFile.fromTreeUri(ctx, tree) ?: return 0
        var n = 0
        for (f in files) {
            val name = generateSequence(1) { it + 1 }.map { if (it == 1) f.name else "${f.nameWithoutExtension} ($it).${f.extension}" }
                .first { dir.findFile(it) == null }
            val d = dir.createFile(mime, name) ?: continue
            ctx.contentResolver.openOutputStream(d.uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
            n++
        }
        return n
    }

    /** Pictures/Scans, so the pages show up in Galerie and every gallery app. */
    fun toGallery(ctx: Context, files: List<File>, mime: String): Int {
        var n = 0
        files.forEach { src ->
            val v = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, src.name)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Scans")
            }
            val u = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: return@forEach
            ctx.contentResolver.openOutputStream(u)?.use { out -> src.inputStream().use { it.copyTo(out) } }
            n++
        }
        return n
    }

    fun share(ctx: Context, files: List<File>, mime: String, subject: String, email: Boolean = false) {
        val uris = ArrayList(files.map { FileOps.uri(ctx, it) })
        if (uris.isEmpty()) return
        val i = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        i.type = mime
        i.putExtra(Intent.EXTRA_SUBJECT, subject)
        if (email) i.selector = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
        i.clipData = ClipData.newRawUri("", uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { ctx.startActivity(Intent.createChooser(i, if (email) "Per E-Mail senden" else "Teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun copyText(ctx: Context, text: String) {
        ctx.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Scan", text))
    }

    /** Android's print dialog for a finished PDF (printer or "Als PDF speichern"). */
    fun print(ctx: Context, pdf: File, name: String) {
        val pm = ctx.getSystemService(PrintManager::class.java) ?: return
        pm.print(name, object : PrintDocumentAdapter() {
            override fun onLayout(old: PrintAttributes?, new: PrintAttributes?, cancel: CancellationSignal?, cb: LayoutResultCallback, extras: Bundle?) {
                if (cancel?.isCanceled == true) { cb.onLayoutCancelled(); return }
                cb.onLayoutFinished(PrintDocumentInfo.Builder(pdf.name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), true)
            }
            override fun onWrite(pages: Array<out PageRange>?, dest: ParcelFileDescriptor, cancel: CancellationSignal?, cb: WriteResultCallback) {
                runCatching { FileOutputStream(dest.fileDescriptor).use { out -> pdf.inputStream().use { it.copyTo(out) } } }
                    .onSuccess { cb.onWriteFinished(arrayOf(PageRange.ALL_PAGES)) }.onFailure { cb.onWriteFailed(it.message) }
            }
        }, null)
    }
}
