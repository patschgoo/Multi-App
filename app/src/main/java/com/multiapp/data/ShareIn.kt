package com.multiapp.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/**
 * Photos and files shared INTO Multi-App (picked together 1A): one „Multi-App“ entry in the share list, then a sheet
 * with In Notiz, In den Tresor, In Dateien speichern, An Aufgabe anhängen, Als PDF and Wie Scan verbessern.
 * The shared items are first copied into the cache, so the other app's permission may end at once.
 */
object ShareIn {
    data class Item(val file: File, val name: String, val mime: String) {
        val image get() = mime.startsWith("image/") && !mime.contains("svg")
    }

    /** What waits in the sheet; empty = no sheet. */
    var items by mutableStateOf<List<Item>>(emptyList())
    /** Text that came along (a caption, a link). */
    var text by mutableStateOf("")
    /** Copying is still running (many or big files). */
    var busy by mutableStateOf(false)

    private const val MAX_ITEMS = 100

    fun dir(ctx: Context) = File(ctx.cacheDir, "share-in")

    /** The streams of a SEND / SEND_MULTIPLE intent, as given (no reading yet). */
    fun uris(i: Intent): List<Uri> {
        val out = LinkedHashSet<Uri>()
        if (i.action == Intent.ACTION_SEND_MULTIPLE)
            androidx.core.content.IntentCompat.getParcelableArrayListExtra(i, Intent.EXTRA_STREAM, Uri::class.java)?.let { out += it }
        else androidx.core.content.IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)?.let { out += it }
        i.clipData?.let { c -> for (k in 0 until c.itemCount) c.getItemAt(k).uri?.let { out += it } }
        return out.toList().take(MAX_ITEMS)
    }

    /**
     * Only content from other apps: never a file path, and never one of Multi-App's own providers (another app could
     * otherwise make Multi-App copy its private files somewhere readable).
     */
    fun allowed(ctx: Context, u: Uri): Boolean {
        if (u.scheme?.lowercase() != "content") return false
        val auth = u.authority ?: return false
        if (auth.startsWith(ctx.packageName)) return false
        val owner = runCatching { ctx.packageManager.resolveContentProvider(auth, 0)?.packageName }.getOrNull()
        return owner != ctx.packageName
    }

    fun isIcs(name: String, mime: String?) = name.endsWith(".ics", true) || name.endsWith(".ical", true) || mime == "text/calendar"
    fun isIcs(ctx: Context, u: Uri, type: String?): Boolean =
        type == "text/calendar" || runCatching { isIcs(ToolFiles.displayName(ctx, u), ctx.contentResolver.getType(u)) }.getOrDefault(false)

    /** All shared calendar files as one, for one question. Background thread. */
    fun oneIcs(ctx: Context, list: List<Item>): File {
        val f = File(File(ctx.cacheDir, "to-files/" + System.nanoTime()).apply { mkdirs() }, "Termine.ics")
        f.bufferedWriter().use { w -> list.forEach { w.write(TextCodec.decode(it.file.readBytes()).text.trimEnd()); w.write("\r\n") } }
        return f
    }

    /** Copies the shared streams into the cache. Background thread. Returns how many could not be read. */
    fun receive(ctx: Context, list: List<Uri>): Pair<List<Item>, Int> {
        // leftovers of earlier shares (a sheet closed by the system, a target that never ran)
        val old = System.currentTimeMillis() - 86_400_000L
        listOf("share-in", "to-safe", "to-scan", "to-files", "to-cut").forEach { n ->
            File(ctx.cacheDir, n).listFiles()?.filter { it.lastModified() < old }?.forEach { runCatching { it.deleteRecursively() } }
        }
        val base = File(dir(ctx), System.nanoTime().toString()).apply { mkdirs() }
        var failed = 0
        val got = list.mapIndexedNotNull { k, u ->
            if (!allowed(ctx, u)) { failed++; return@mapIndexedNotNull null }
            runCatching {
                val name = ToolFiles.displayName(ctx, u)
                val mime = ToolFiles.mime(ctx, u, name)
                val d = File(base, k.toString()).apply { mkdirs() }
                val f = File(d, name)
                (ctx.contentResolver.openInputStream(u) ?: error("nicht lesbar")).use { i -> f.outputStream().use { i.copyTo(it) } }
                Item(f, name, mime)
            }.getOrNull() ?: run { failed++; null }
        }
        return got to failed
    }

    /** Sheet closed: the cache copies go (the targets made their own copies). */
    fun clear(ctx: Context) {
        items = emptyList(); text = ""
        runCatching { dir(ctx).deleteRecursively() }
    }

    /** Photos as one PDF, one page per photo (A4 width), saved into Dokumente/Multi-App. Background thread. */
    fun pdf(ctx: Context, photos: List<Item>): ToolFiles.Saved? = runCatching {
        val doc = android.graphics.pdf.PdfDocument()
        try {
            photos.forEachIndexed { i, p ->
                val b = NotePhotos.decode(p.file.readBytes(), 2000) ?: return@forEachIndexed
                val w = 595; val h = (w * b.height.toFloat() / b.width).toInt().coerceIn(1, 14400)
                val page = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(w, h, i + 1).create())
                page.canvas.drawBitmap(b, null, android.graphics.Rect(0, 0, w, h), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                doc.finishPage(page)
                b.recycle()
            }
            ToolFiles.save(ctx, false, "", "Fotos-${java.time.LocalDate.now()}.pdf", "application/pdf") { doc.writeTo(it) }
        } finally { doc.close() }
    }.getOrNull()

    /** Without „Alle Dateien“: the files go to Dokumente/Multi-App/Geteilt (photos to Bilder/Multi-App/Geteilt). */
    fun saveSimple(ctx: Context, list: List<Item>): Int = list.count { it2 ->
        runCatching { ToolFiles.save(ctx, it2.image, "Geteilt", it2.name, it2.mime) { o -> it2.file.inputStream().use { i -> i.copyTo(o) } } }.isSuccess
    }

    fun uriOf(f: File): Uri = Uri.fromFile(f)
}
