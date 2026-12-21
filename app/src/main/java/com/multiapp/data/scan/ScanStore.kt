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

    /**
     * The scan behind this PDF, or null when it wasn't made by Multi-App's scanner (or the photos are gone).
     * A PDF that was renamed or moved (in Dateien or elsewhere) is found again by its size and a fingerprint of its
     * content, and the link then follows it (p6 item 11).
     */
    fun idFor(ctx: Context, pdf: File): String? {
        val idx = index(ctx)
        val direct = idx.optJSONObject(pdf.absolutePath)?.optString("id")?.takeIf { it.isNotEmpty() }
        val id = direct ?: relink(ctx, idx, pdf) ?: return null
        return id.takeIf { File(root(ctx), "$it/scan.json").isFile }
    }

    /** Looks for a scan whose PDF is gone from its old place and has the same size and fingerprint as [pdf]. */
    @Synchronized
    private fun relink(ctx: Context, idx: JSONObject, pdf: File): String? {
        if (!pdf.isFile) return null
        val len = pdf.length()
        var fp: String? = null
        for (k in idx.keys().asSequence().toList()) {
            val e = idx.optJSONObject(k) ?: continue
            if (e.optLong("len", -1L) != len || File(k).exists()) continue
            if (fp == null) fp = fingerprint(pdf) ?: return null
            if (e.optString("fp") != fp) continue
            idx.remove(k)
            e.remove("gone")
            idx.put(pdf.absolutePath, e)
            writeIndex(ctx, idx)
            val id = e.optString("id")
            // scan.json keeps the path too (opened again with "Scan bearbeiten" it saves over the right file)
            runCatching {
                val sf = File(root(ctx), "$id/scan.json")
                val o = JSONObject(sf.readText()).put("pdf", pdf.absolutePath)
                sf.writeText(o.toString())
            }
            return id
        }
        return null
    }

    /** SHA-256 over the first and last 64 KB: enough to tell scans apart, cheap even for big PDFs. */
    fun fingerprint(f: File): String? = runCatching {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        java.io.RandomAccessFile(f, "r").use { r ->
            val n = 64 * 1024
            val head = ByteArray(minOf(n.toLong(), r.length()).toInt()); r.readFully(head); md.update(head)
            if (r.length() > n) {
                val tailLen = minOf(n.toLong(), r.length() - n).toInt()
                r.seek(r.length() - tailLen); val tail = ByteArray(tailLen); r.readFully(tail); md.update(tail)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    /** "Letzter Scan" (shortcut and widget): the last saved scan, a file path or a content URI. */
    fun markLast(ctx: Context, where: String) {
        runCatching { File(root(ctx), "last.txt").writeText(where) }
        // the Scanner widget shows the last scan
        com.multiapp.data.Widgets.requestUpdate(ctx, setOf(com.multiapp.data.Widgets.Kind.SCAN))
    }
    fun last(ctx: Context): String? = runCatching { File(root(ctx), "last.txt").readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() }

    /** The scan pages go into the backup ZIP under this folder. */
    const val ZIP = "scans/"

    /** Writes every kept scan (photos, settings, index) into the backup. Uses the app context from Store. */
    fun toZip(z: java.util.zip.ZipOutputStream) {
        val ctx = runCatching { com.multiapp.data.Store.app }.getOrNull() ?: return
        val r = root(ctx)
        r.walkTopDown().filter { it.isFile && !it.name.endsWith(".tmp") }.forEach { f ->
            z.putNextEntry(java.util.zip.ZipEntry(ZIP + f.relativeTo(r).invariantSeparatorsPath))
            f.inputStream().use { it.copyTo(z) }
            z.closeEntry()
        }
    }

    /** One entry of a backup being read: unpacked into [stage]/scans. */
    fun fromZip(z: java.io.InputStream, name: String, stage: File) {
        val rel = name.removePrefix(ZIP)
        if (rel.isEmpty() || rel.split('/').any { it.isEmpty() || it == "." || it == ".." }) return
        val out = File(File(stage, "scans"), rel)
        out.parentFile?.mkdirs()
        FileOutputStream(out).use { z.copyTo(it) }
    }

    /** Puts restored scans in place: scans already on the phone stay, links from the backup are added. */
    @Synchronized
    fun restore(ctx: Context, stage: File) {
        val from = File(stage, "scans").takeIf { it.isDirectory } ?: return
        val r = root(ctx)
        from.listFiles()?.filter { it.isDirectory }?.forEach { d ->
            val to = File(r, d.name)
            if (!to.exists()) d.copyRecursively(to, overwrite = false)
        }
        val got = runCatching { JSONObject(File(from, "index.json").readText()) }.getOrNull()
        if (got != null) {
            val idx = index(ctx)
            got.keys().forEach { k -> if (!idx.has(k)) idx.put(k, got.get(k)) }
            writeIndex(ctx, idx)
        }
        if (last(ctx) == null) runCatching { File(from, "last.txt").takeIf { it.isFile }?.copyTo(File(r, "last.txt")) }
        from.deleteRecursively()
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
        idx.put(pdf.absolutePath, JSONObject().put("id", sid).put("len", pdf.length()).also { e -> fingerprint(pdf)?.let { e.put("fp", it) } })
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
            // renamed in the same folder: follow it right away
            val len = e.optLong("len", -1L)
            val moved = if (len < 0) null else File(path).parentFile?.listFiles()?.firstOrNull { f ->
                f.isFile && f.length() == len && f.extension.equals("pdf", true) && !idx.has(f.absolutePath) && fingerprint(f) == e.optString("fp")
            }
            if (moved != null) {
                idx.remove(path); e.remove("gone"); idx.put(moved.absolutePath, e); changed = true
                runCatching {
                    val sf = File(root(ctx), e.optString("id") + "/scan.json")
                    sf.writeText(JSONObject(sf.readText()).put("pdf", moved.absolutePath).toString())
                }
                return@forEach
            }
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
