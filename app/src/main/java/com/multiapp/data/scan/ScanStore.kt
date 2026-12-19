package com.multiapp.data.scan

import android.content.Context
import android.graphics.Bitmap
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Keeps scans editable after saving ("Scan bearbeiten"): the page photos and how each page is cut and cleaned
 * live in the app's own storage (filesDir/scans/<id>), linked to the PDF they made.
 * Only for PDFs saved by Multi-App as a file; when the PDF is gone for 31 days (trash is 30), the photos go too.
 */
object ScanStore {
    data class Saved(val id: String, val name: String, val pdf: File, val paper: PaperSize, val pages: List<ScanPage>)

    private fun root(ctx: Context) = File(ctx.filesDir, "scans").apply { mkdirs() }
    private fun indexFile(ctx: Context) = File(root(ctx), "index.json")

    @Synchronized
    private fun index(ctx: Context): JSONObject = runCatching { JSONObject(indexFile(ctx).readText()) }.getOrDefault(JSONObject())

    @Synchronized
    private fun writeIndex(ctx: Context, o: JSONObject) {
        val f = indexFile(ctx)
        val tmp = File(f.parentFile, "index.json.tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(f)) { f.writeText(o.toString()); tmp.delete() }
    }

    /** The scan behind this PDF, or null when it wasn't made by Multi-App's scanner (or the photos are gone). */
    fun idFor(ctx: Context, pdf: File): String? {
        val id = index(ctx).optJSONObject(pdf.absolutePath)?.optString("id")?.takeIf { it.isNotEmpty() } ?: return null
        return id.takeIf { File(root(ctx), "$it/scan.json").isFile }
    }

    fun load(ctx: Context, id: String): Saved? = runCatching {
        val dir = File(root(ctx), id)
        val o = JSONObject(File(dir, "scan.json").readText())
        val pages = o.getJSONArray("pages").let { a ->
            (0 until a.length()).map { i ->
                val p = a.getJSONObject(i)
                ScanPage(
                    id = p.optLong("id", System.nanoTime() + i), original = File(dir, p.getString("file")),
                    corners = p.optJSONArray("c")?.let { c -> (0 until 4).map { k -> Pt(c.getDouble(k * 2).toFloat(), c.getDouble(k * 2 + 1).toFloat()) } },
                    rotation = p.optInt("r"), enhance = Enhance.from(p.optJSONObject("e")),
                    text = if (p.has("t")) p.optString("t") else null, card = p.optBoolean("card"),
                )
            }.filter { it.original.isFile }
        }
        Saved(id, o.optString("name"), File(o.getString("pdf")),
            runCatching { PaperSize.valueOf(o.optString("paper")) }.getOrDefault(PaperSize.A4), pages)
    }.getOrNull()

    /**
     * Stores the pages of a scan saved as [pdf]. Photos from the camera are copied in (at most 3000 px, about 1–3 MB a page);
     * photos already stored are kept, those no longer used are deleted. Returns the scan's id.
     */
    fun save(ctx: Context, id: String?, name: String, pdf: File, paper: PaperSize, pages: List<ScanPage>): String {
        val sid = id ?: ("s" + System.currentTimeMillis().toString(36))
        val dir = File(root(ctx), sid).apply { mkdirs() }
        val arr = JSONArray()
        val keep = mutableSetOf("scan.json")
        pages.forEachIndexed { i, p ->
            val inside = p.original.parentFile?.absolutePath == dir.absolutePath
            // two pages of a book share one photo, so photos are named after the photo, not the page
            val file = if (inside) p.original else File(dir, "p" + p.original.nameWithoutExtension + ".jpg").also { out ->
                if (!out.exists()) {
                    val b = Pipeline.decode(p.original, 3000)
                    FileOutputStream(out).use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                    b.recycle()
                }
            }
            keep += file.name
            arr.put(JSONObject().put("id", p.id).put("file", file.name).put("r", p.rotation).put("e", p.enhance.toJson()).put("card", p.card).also { o ->
                p.corners?.let { c -> o.put("c", JSONArray(c.flatMap { listOf(it.x.toDouble(), it.y.toDouble()) })) }
                p.text?.let { o.put("t", it) }
            })
        }
        File(dir, "scan.json").writeText(JSONObject().put("name", name).put("pdf", pdf.absolutePath).put("paper", paper.name).put("pages", arr).toString())
        dir.listFiles()?.forEach { if (it.name !in keep) it.delete() }
        val idx = index(ctx)
        // one scan per PDF: drop an older link to the same id under another path
        idx.keys().asSequence().toList().forEach { k -> if (idx.optJSONObject(k)?.optString("id") == sid && k != pdf.absolutePath) idx.remove(k) }
        idx.put(pdf.absolutePath, JSONObject().put("id", sid))
        writeIndex(ctx, idx)
        return sid
    }

    /** Removes the photos of scans whose PDF has been gone for more than 31 days. Cheap; called when the scanner opens. */
    fun purge(ctx: Context) {
        val idx = index(ctx)
        val now = System.currentTimeMillis()
        var changed = false
        idx.keys().asSequence().toList().forEach { path ->
            val e = idx.optJSONObject(path) ?: return@forEach
            if (File(path).exists()) { if (e.has("gone")) { e.remove("gone"); changed = true }; return@forEach }
            val gone = e.optLong("gone", 0L)
            if (gone == 0L) { e.put("gone", now); changed = true }
            else if (now - gone > 31L * 24 * 3600_000) {
                File(root(ctx), e.optString("id")).deleteRecursively(); idx.remove(path); changed = true
            }
        }
        if (changed) writeIndex(ctx, idx)
    }

    /** Space the kept photos take, for the settings. */
    fun bytes(ctx: Context): Long = root(ctx).walkTopDown().filter { it.isFile }.sumOf { it.length() }
    fun count(ctx: Context): Int = index(ctx).length()
}
