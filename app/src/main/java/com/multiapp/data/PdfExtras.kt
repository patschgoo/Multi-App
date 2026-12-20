package com.multiapp.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.OutputStream

/**
 * More PDF tools (picked 12A, all offline): make smaller, password on/off, page numbers and watermark,
 * PDF → pictures, pictures → PDF, take out the text.
 */
object PdfExtras {
    class NeedsPassword : Exception("Diese PDF ist mit einem Passwort geschützt")
    class WrongPassword : Exception("Das Passwort stimmt nicht")

    private fun open(ctx: Context, f: File, pw: String? = null): PDDocument {
        PdfOps.init(ctx)
        return try { if (pw.isNullOrEmpty()) PDDocument.load(f) else PDDocument.load(f, pw) }
        catch (e: InvalidPasswordException) { throw if (pw.isNullOrEmpty()) NeedsPassword() else WrongPassword() }
    }

    private fun PDDocument.plainSave(out: OutputStream) {
        if (isEncrypted) isAllSecurityToBeRemoved = true
        save(out)
    }

    /** true when the PDF needs a password to open. */
    fun locked(ctx: Context, f: File): Boolean = try { open(ctx, f).close(); false } catch (e: NeedsPassword) { true }

    /** true when the PDF has any protection (also only an owner password). */
    fun protected(ctx: Context, f: File): Boolean = try { open(ctx, f).use { it.isEncrypted } } catch (e: NeedsPassword) { true }

    // ---------- make smaller ----------
    /** [level] 0 light, 1 medium, 2 strong. */
    class Squeeze(val quality: Float, val maxSide: Int, val dpi: Int)
    val LEVELS = listOf(Squeeze(.8f, 2200, 200), Squeeze(.65f, 1600, 150), Squeeze(.45f, 1100, 110))

    /**
     * Pictures inside the PDF are stored again as smaller JPGs (text stays text). [asPictures] = every page becomes
     * one picture (smallest, but text can't be marked any more). [onPage] gets 0..1.
     */
    fun compress(ctx: Context, f: File, level: Int, asPictures: Boolean, out: OutputStream, onPage: (Float) -> Unit = {}) {
        val s = LEVELS[level.coerceIn(0, 2)]
        if (asPictures) { pagesAsPictures(ctx, f, s, out, onPage); return }
        open(ctx, f).use { d ->
            val n = d.numberOfPages.coerceAtLeast(1)
            val done = HashSet<Any>()
            d.pages.forEachIndexed { i, p ->
                p.resources?.let { squeezeImages(d, it, s, done, 0) }
                onPage((i + 1f) / n)
            }
            d.plainSave(out)
        }
    }

    private fun squeezeImages(d: PDDocument, res: PDResources, s: Squeeze, done: HashSet<Any>, depth: Int) {
        if (depth > 4) return
        for (name in res.xObjectNames.toList()) {
            val x = runCatching { res.getXObject(name) }.getOrNull() ?: continue
            if (x is PDFormXObject) { x.resources?.let { squeezeImages(d, it, s, done, depth + 1) }; continue }
            if (x !is PDImageXObject) continue
            if (!done.add(x.cosObject)) continue
            // masks and transparency would turn black as JPG: leave them
            if (x.isStencil || x.softMask != null || x.cosObject.containsKey(COSName.MASK) || x.cosObject.containsKey(COSName.SMASK)) continue
            val before = x.cosObject.length
            val bm = runCatching { x.image }.getOrNull() ?: continue
            val scaled = shrink(bm, s.maxSide)
            val img = runCatching { JPEGFactory.createFromImage(d, scaled, s.quality) }.getOrNull()
            if (scaled !== bm) scaled.recycle()
            bm.recycle()
            img ?: continue
            if (img.cosObject.length in 1 until before) res.put(name, img)
        }
    }

    private fun shrink(bm: Bitmap, maxSide: Int): Bitmap {
        val m = maxOf(bm.width, bm.height)
        if (m <= maxSide) return bm
        val k = maxSide.toFloat() / m
        return Bitmap.createScaledBitmap(bm, (bm.width * k).toInt().coerceAtLeast(1), (bm.height * k).toInt().coerceAtLeast(1), true)
    }

    private fun pagesAsPictures(ctx: Context, f: File, s: Squeeze, out: OutputStream, onPage: (Float) -> Unit) {
        PdfOps.init(ctx)
        ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { r ->
                PDDocument().use { d ->
                    for (i in 0 until r.pageCount) {
                        r.openPage(i).use { p ->
                            val bm = renderPage(p, s.dpi)
                            val page = PDPage(PDRectangle(p.width.toFloat(), p.height.toFloat()))
                            d.addPage(page)
                            val img = JPEGFactory.createFromImage(d, bm, s.quality)
                            PDPageContentStream(d, page).use { it.drawImage(img, 0f, 0f, p.width.toFloat(), p.height.toFloat()) }
                            bm.recycle()
                        }
                        onPage((i + 1f) / r.pageCount)
                    }
                    d.save(out)
                }
            }
        }
    }

    /** One page at [dpi] (Android's renderer; page sizes are in points = 1/72 inch). */
    private fun renderPage(p: PdfRenderer.Page, dpi: Int): Bitmap {
        var w = (p.width * dpi / 72f).toInt().coerceAtLeast(1)
        var h = (p.height * dpi / 72f).toInt().coerceAtLeast(1)
        // never more than ~25 MP for one page
        while (w.toLong() * h > 25_000_000L) { w = w * 3 / 4; h = h * 3 / 4 }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            it.eraseColor(Color.WHITE)
            p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
        }
    }

    // ---------- password ----------
    /** Sets [newPw] (AES-256), or removes the protection when [newPw] is null. [oldPw] opens a protected PDF. */
    fun password(ctx: Context, f: File, oldPw: String?, newPw: String?, out: OutputStream) {
        open(ctx, f, oldPw).use { d ->
            if (newPw.isNullOrEmpty()) { d.plainSave(out); return }
            if (d.isEncrypted) d.isAllSecurityToBeRemoved = true
            val policy = StandardProtectionPolicy(newPw, newPw, AccessPermission())
            policy.encryptionKeyLength = 256
            d.protect(policy)
            d.save(out)
        }
    }

    // ---------- page numbers and watermark ----------
    enum class NumPos(val label: String) { BOTTOM_CENTER("Unten Mitte"), BOTTOM_RIGHT("Unten rechts"), TOP_RIGHT("Oben rechts") }
    enum class NumStyle(val label: String) { PLAIN("1"), OF("1 / 9"), PAGE("Seite 1 von 9") }

    class Stamp(
        val numbers: Boolean = true,
        val pos: NumPos = NumPos.BOTTOM_CENTER,
        val style: NumStyle = NumStyle.PLAIN,
        val startAt: Int = 1,
        val skipFirst: Boolean = false,
        val mark: String = "",
        val markAlpha: Float = .18f,
        val markDiagonal: Boolean = true,
    )

    /** Only characters the built-in font can draw (Latin-1, so umlauts and ß work). */
    private fun safe(t: String) = t.map { c -> if (c.code in 32..255 && c.code !in 127..159) c else if (c == '€') 'E' else '?' }.joinToString("")

    fun stamp(ctx: Context, f: File, s: Stamp, out: OutputStream, onPage: (Float) -> Unit = {}) {
        open(ctx, f).use { d ->
            val font = PDType1Font.HELVETICA
            val bold = PDType1Font.HELVETICA_BOLD
            val n = d.numberOfPages
            val mark = safe(s.mark.trim())
            d.pages.forEachIndexed { i, p ->
                val box = p.cropBox
                PDPageContentStream(d, p, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    if (mark.isNotEmpty()) {
                        val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = s.markAlpha }
                        cs.saveGraphicsState()
                        cs.setGraphicsStateParameters(gs)
                        cs.setNonStrokingColor(0.55f, 0.55f, 0.55f)
                        val diag = Math.hypot(box.width.toDouble(), box.height.toDouble()).toFloat()
                        val unit = bold.getStringWidth(mark) / 1000f
                        val size = ((if (s.markDiagonal) diag * .7f else box.width * .8f) / unit.coerceAtLeast(.01f)).coerceIn(10f, 160f)
                        val w = unit * size
                        val cx = box.lowerLeftX + box.width / 2; val cy = box.lowerLeftY + box.height / 2
                        val ang = if (s.markDiagonal) Math.atan2(box.height.toDouble(), box.width.toDouble()) else 0.0
                        cs.beginText()
                        cs.setFont(bold, size)
                        val m = Matrix.getRotateInstance(ang, cx, cy)
                        m.translate(-w / 2, -size * .35f)
                        cs.setTextMatrix(m)
                        cs.showText(mark)
                        cs.endText()
                        cs.restoreGraphicsState()
                    }
                    if (s.numbers && !(s.skipFirst && i == 0)) {
                        val no = i + s.startAt - (if (s.skipFirst) 1 else 0)
                        val total = n + s.startAt - 1 - (if (s.skipFirst) 1 else 0)
                        val text = safe(when (s.style) { NumStyle.PLAIN -> "$no"; NumStyle.OF -> "$no / $total"; NumStyle.PAGE -> "Seite $no von $total" })
                        val size = 10f
                        val w = font.getStringWidth(text) / 1000f * size
                        val margin = 22f
                        val x = when (s.pos) {
                            NumPos.BOTTOM_CENTER -> box.lowerLeftX + (box.width - w) / 2
                            else -> box.upperRightX - margin - w
                        }
                        val y = if (s.pos == NumPos.TOP_RIGHT) box.upperRightY - margin else box.lowerLeftY + margin - size / 2
                        cs.beginText()
                        cs.setFont(font, size)
                        cs.setNonStrokingColor(0.2f, 0.2f, 0.2f)
                        cs.newLineAtOffset(x, y)
                        cs.showText(text)
                        cs.endText()
                    }
                }
                onPage((i + 1f) / n)
            }
            d.plainSave(out)
        }
    }

    // ---------- PDF → pictures ----------
    /** Calls [each] with every page as a picture at [dpi]. Password PDFs can't be shown by Android's renderer. */
    fun eachPage(f: File, dpi: Int, each: (index: Int, count: Int, Bitmap) -> Unit) {
        ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            val r = try { PdfRenderer(pfd) } catch (e: SecurityException) { throw NeedsPassword() }
            r.use {
                for (i in 0 until it.pageCount) it.openPage(i).use { p ->
                    val bm = renderPage(p, dpi)
                    try { each(i, it.pageCount, bm) } finally { bm.recycle() }
                }
            }
        }
    }

    // ---------- pictures → PDF ----------
    enum class Paper(val label: String) { A4("A4"), LETTER("Letter"), FIT("Wie das Bild") }

    /** Every picture on its own page; A4/Letter turn to landscape for wide pictures, with a small margin. */
    fun fromPictures(ctx: Context, files: List<File>, paper: Paper, margin: Boolean, out: OutputStream, onPage: (Float) -> Unit = {}) {
        PdfOps.init(ctx)
        PDDocument().use { d ->
            files.forEachIndexed { i, f ->
                val bm = ImageOps.decode(f, 2400)
                val wide = bm.width > bm.height
                val rect = when (paper) {
                    Paper.A4 -> if (wide) PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width) else PDRectangle.A4
                    Paper.LETTER -> if (wide) PDRectangle(PDRectangle.LETTER.height, PDRectangle.LETTER.width) else PDRectangle.LETTER
                    // 150 dpi
                    Paper.FIT -> PDRectangle(bm.width * 72f / 150f, bm.height * 72f / 150f)
                }
                val page = PDPage(rect)
                d.addPage(page)
                val img = JPEGFactory.createFromImage(d, bm, .88f)
                val m = if (margin && paper != Paper.FIT) 28f else 0f
                val k = minOf((rect.width - 2 * m) / bm.width, (rect.height - 2 * m) / bm.height)
                val w = bm.width * k; val h = bm.height * k
                PDPageContentStream(d, page).use { it.drawImage(img, (rect.width - w) / 2, (rect.height - h) / 2, w, h) }
                bm.recycle()
                onPage((i + 1f) / files.size)
            }
            d.save(out)
        }
    }

    // ---------- text ----------
    /** The text layer of the PDF; empty when it is only pictures (then [ocr] can read the pages). */
    fun text(ctx: Context, f: File, pw: String? = null): String = open(ctx, f, pw).use { d ->
        PDFTextStripper().apply { sortByPosition = true }.getText(d).trim()
    }

    /** Reads every page with the on-device text recognition. */
    fun ocr(f: File, onPage: (Float) -> Unit = {}): String {
        val sb = StringBuilder()
        eachPage(f, 200) { i, n, bm ->
            val t = runCatching { com.multiapp.data.scan.Ocr.read(bm).text }.getOrDefault("")
            if (sb.isNotEmpty()) sb.append("\n\n")
            if (n > 1) sb.append("— Seite ${i + 1} —\n")
            sb.append(t.trim())
            onPage((i + 1f) / n)
        }
        return sb.toString().trim()
    }
}
