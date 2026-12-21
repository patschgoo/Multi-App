package com.multiapp.data.scan

// Page clean-up from Docs+ (github.com/patschgoo/docs-), by the same author.

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.os.Environment
import android.provider.MediaStore
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfFloat
import org.opencv.core.MatOfInt
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

/** A corner point in the original photo, as a fraction of its width and height (0..1). */
data class Pt(val x: Float, val y: Float)

enum class Preset(val label: String) { ORIGINAL("Original"), AUTO("Auto"), GRAY("Graustufen"), BW("Schwarzweiß"), COLOR("Farbe+") }

/** Paper the pages are placed on. FIT = the page's own size ("Wie gescannt"). */
enum class PaperSize(val label: String, val widthMm: Float, val heightMm: Float) {
    A4("A4", 210f, 297f), LETTER("Letter", 215.9f, 279.4f), LEGAL("Legal", 215.9f, 355.6f), A5("A5", 148f, 210f), FIT("Wie gescannt", 0f, 0f);
    companion object {
        /** Letter in the USA, Canada, Mexico and a few more; A4 everywhere else. */
        fun forCountry(c: String) = if (c.uppercase() in setOf("US", "CA", "MX", "PH", "CL", "CO", "VE", "GT", "PR", "DO", "CR", "PA", "SV", "NI", "HN")) LETTER else A4
    }
}

/** What the camera is set up for. Book splits an open book into two pages, ID card puts front and back on one page. */
enum class ScanMode(val label: String) { DOC("Dokument"), BOOK("Buch"), ID("Ausweis"), BOARD("Whiteboard"), CARD("Visitenkarte") }

/** How one page is cleaned up (the "Verbessern" sheet). */
data class Enhance(
    val preset: Preset = Preset.AUTO,
    /** paper white, writing darker */
    val magic: Boolean = true,
    val shadows: Boolean = true,
    val wrinkles: Boolean = false,
    val fingers: Boolean = false,
    /** -50..50 */
    val brightness: Int = 0,
    /** -50..50 */
    val contrast: Int = 0,
    /** 0..100 */
    val sharpness: Int = 0,
) {
    /** The same look with another preset; Original switches the paper fixes off, the others on. */
    fun withPreset(p: Preset) = copy(preset = p, magic = p != Preset.ORIGINAL, shadows = p != Preset.ORIGINAL)
    fun toJson(): org.json.JSONObject = org.json.JSONObject().put("p", preset.name).put("m", magic).put("s", shadows).put("w", wrinkles)
        .put("f", fingers).put("b", brightness).put("c", contrast).put("sh", sharpness)
    companion object {
        fun of(p: Preset) = Enhance().withPreset(p)
        fun from(o: org.json.JSONObject?): Enhance = if (o == null) Enhance() else Enhance(
            preset = runCatching { Preset.valueOf(o.optString("p")) }.getOrDefault(Preset.AUTO),
            magic = o.optBoolean("m", true), shadows = o.optBoolean("s", true), wrinkles = o.optBoolean("w"), fingers = o.optBoolean("f"),
            brightness = o.optInt("b").coerceIn(-50, 50), contrast = o.optInt("c").coerceIn(-50, 50), sharpness = o.optInt("sh").coerceIn(0, 100),
        )
    }
}

/**
 * One photographed page: the original photo on disk plus how to cut, turn and clean it.
 * [text] is the recognised text after the person corrected it (null = as recognised).
 * [card] marks an ID card side: two card sides share one sheet in the PDF.
 */
data class ScanPage(
    val id: Long, val original: File, val corners: List<Pt>?, val rotation: Int = 0,
    val enhance: Enhance = Enhance(), val text: String? = null, val card: Boolean = false,
)

object Pipeline {
    @Volatile private var cvReady = false

    fun ensureCv(): Boolean {
        if (!cvReady) cvReady = runCatching { OpenCVLoader.initLocal() }.getOrDefault(false)
        return cvReady
    }

    val FULL = listOf(Pt(0f, 0f), Pt(1f, 0f), Pt(1f, 1f), Pt(0f, 1f))

    fun decode(file: File, maxSide: Int): Bitmap {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, o)
        var sample = 1
        while (max(o.outWidth, o.outHeight) / sample > maxSide) sample *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** Cut out, flattened, turned and cleaned up. */
    fun render(page: ScanPage, maxSide: Int): Bitmap {
        ensureCv()
        val bmp = decode(page.original, maxSide)
        val rgba = Mat()
        Utils.bitmapToMat(bmp, rgba)
        bmp.recycle()
        val rgb = Mat()
        Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
        rgba.release()
        val c = page.corners
        var m = if (c != null && Detector.isQuadSane(c)) Detector.warp(rgb, c).also { rgb.release() } else rgb
        when (page.rotation) {
            90 -> Mat().also { Core.rotate(m, it, Core.ROTATE_90_CLOCKWISE); m.release(); m = it }
            180 -> Mat().also { Core.rotate(m, it, Core.ROTATE_180); m.release(); m = it }
            270 -> Mat().also { Core.rotate(m, it, Core.ROTATE_90_COUNTERCLOCKWISE); m.release(); m = it }
        }
        val out = enhance(m, page.enhance)
        m.release()
        val res = Bitmap.createBitmap(out.cols(), out.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(out, res)
        out.release()
        return res
    }

    /** Applies the clean-up to an RGB image and returns a new RGB image. */
    fun enhance(src: Mat, e: Enhance): Mat {
        var m = src.clone()
        if (e.fingers) removeFingers(m)
        if (e.shadows || e.magic) { val r = flattenLight(m); m.release(); m = r }
        if (e.magic) { val w = whitenPaper(m); m.release(); m = w }
        if (e.wrinkles) { val f = Mat(); Imgproc.bilateralFilter(m, f, 7, 40.0, 40.0); m.release(); m = f }
        when (e.preset) {
            Preset.ORIGINAL, Preset.AUTO -> Unit
            Preset.GRAY -> {
                val g = Mat()
                Imgproc.cvtColor(m, g, Imgproc.COLOR_RGB2GRAY)
                Imgproc.cvtColor(g, m, Imgproc.COLOR_GRAY2RGB)
                g.release()
            }
            Preset.BW -> {
                val g = Mat()
                Imgproc.cvtColor(m, g, Imgproc.COLOR_RGB2GRAY)
                val block = (max(m.cols(), m.rows()) / 60).let { if (it % 2 == 0) it + 1 else it }.coerceIn(15, 61)
                Imgproc.adaptiveThreshold(g, g, 255.0, Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY, block, 12.0)
                Imgproc.cvtColor(g, m, Imgproc.COLOR_GRAY2RGB)
                g.release()
            }
            Preset.COLOR -> {
                val hsv = Mat()
                Imgproc.cvtColor(m, hsv, Imgproc.COLOR_RGB2HSV)
                val ch = ArrayList<Mat>()
                Core.split(hsv, ch)
                ch[1].convertTo(ch[1], -1, 1.55, 0.0)
                ch[2].convertTo(ch[2], -1, 1.1, -8.0)
                Core.merge(ch, hsv)
                Imgproc.cvtColor(hsv, m, Imgproc.COLOR_HSV2RGB)
                ch.forEach { it.release() }; hsv.release()
            }
        }
        if (e.brightness != 0 || e.contrast != 0) {
            val a = 1.0 + e.contrast / 100.0
            val b = e.brightness * 2.0 + (1 - a) * 128
            m.convertTo(m, -1, a, b)
        }
        if (e.sharpness > 0) {
            val blur = Mat()
            Imgproc.GaussianBlur(m, blur, Size(0.0, 0.0), 2.5)
            val amt = e.sharpness / 60.0
            Core.addWeighted(m, 1 + amt, blur, -amt, 0.0, m)
            blur.release()
        }
        return m
    }

    /** Paints skin-coloured blobs that touch the image border white (fingers holding the page). From Docs+. */
    private fun removeFingers(m: Mat) {
        val ycc = Mat()
        Imgproc.cvtColor(m, ycc, Imgproc.COLOR_RGB2YCrCb)
        val mask = Mat()
        Core.inRange(ycc, Scalar(40.0, 138.0, 77.0), Scalar(255.0, 178.0, 127.0), mask)
        ycc.release()
        Imgproc.morphologyEx(mask, mask, Imgproc.MORPH_OPEN, Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(7.0, 7.0)))
        val labels = Mat(); val stats = Mat(); val cents = Mat()
        val n = Imgproc.connectedComponentsWithStats(mask, labels, stats, cents)
        val w = m.cols(); val h = m.rows()
        val keep = Mat.zeros(mask.size(), CvType.CV_8UC1)
        for (i in 1 until n) {
            val x = stats.get(i, Imgproc.CC_STAT_LEFT)[0].toInt()
            val y = stats.get(i, Imgproc.CC_STAT_TOP)[0].toInt()
            val bw = stats.get(i, Imgproc.CC_STAT_WIDTH)[0].toInt()
            val bh = stats.get(i, Imgproc.CC_STAT_HEIGHT)[0].toInt()
            val area = stats.get(i, Imgproc.CC_STAT_AREA)[0]
            val touches = x <= 2 || y <= 2 || x + bw >= w - 2 || y + bh >= h - 2
            if (touches && area > w * h * 0.002 && area < w * h * 0.15) {
                val one = Mat()
                Core.compare(labels, Scalar(i.toDouble()), one, Core.CMP_EQ)
                Core.bitwise_or(keep, one, keep)
                one.release()
            }
        }
        Imgproc.dilate(keep, keep, Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(15.0, 15.0)))
        m.setTo(Scalar(255.0, 255.0, 255.0), keep)
        listOf(mask, labels, stats, cents, keep).forEach { it.release() }
    }

    /**
     * Evens out uneven light and shadows. The light is estimated once, on brightness only and at low
     * resolution, and every colour channel gets the same gain: colours keep their balance (no fringes)
     * and the gain is capped so dark areas don't turn into noise.
     */
    private fun flattenLight(src: Mat): Mat {
        val gray = Mat()
        Imgproc.cvtColor(src, gray, Imgproc.COLOR_RGB2GRAY)
        val big = max(src.cols(), src.rows())
        val f = (400.0 / big).coerceAtMost(1.0)
        val small = Mat()
        Imgproc.resize(gray, small, Size(), f, f, Imgproc.INTER_AREA)
        gray.release()
        // Background = paper: a max filter removes the ink, a blur removes what is left of it.
        val k = (max(small.cols(), small.rows()) / 25).let { if (it % 2 == 0) it + 1 else it }.coerceAtLeast(5)
        Imgproc.dilate(small, small, Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(k.toDouble(), k.toDouble())))
        Imgproc.medianBlur(small, small, (k * 2 + 1).coerceAtMost(255))
        Imgproc.GaussianBlur(small, small, Size(0.0, 0.0), k.toDouble())
        val paper = percentile(small, 0.95).coerceAtLeast(1.0)
        val bg = Mat()
        small.convertTo(bg, CvType.CV_32F)
        small.release()
        // gain = paper level / local light, at most 2x brighter and never darker than 0.85x.
        Core.max(bg, Scalar(paper / 2.0), bg)
        val gainSmall = Mat()
        Core.divide(paper, bg, gainSmall)
        bg.release()
        Core.min(gainSmall, Scalar(2.0), gainSmall)
        Core.max(gainSmall, Scalar(0.85), gainSmall)
        val gain = Mat()
        Imgproc.resize(gainSmall, gain, src.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
        gainSmall.release()
        val gain3 = Mat()
        Core.merge(listOf(gain, gain, gain), gain3)
        gain.release()
        val fsrc = Mat()
        src.convertTo(fsrc, CvType.CV_32FC3)
        Core.multiply(fsrc, gain3, fsrc)
        gain3.release()
        val out = Mat()
        fsrc.convertTo(out, CvType.CV_8UC3)
        fsrc.release()
        return out
    }

    /**
     * Makes paper white and ink dark with a gentle curve picked from the image itself
     * (no fixed clipping, so pale print and photos keep their detail).
     */
    private fun whitenPaper(src: Mat): Mat {
        val gray = Mat()
        Imgproc.cvtColor(src, gray, Imgproc.COLOR_RGB2GRAY)
        val black = percentile(gray, 0.01).coerceAtMost(50.0)
        val white = percentile(gray, 0.90).coerceIn(140.0, 250.0)
        gray.release()
        if (white - black < 40) return src.clone()
        val lut = Mat(1, 256, CvType.CV_8UC1)
        val bytes = ByteArray(256)
        for (i in 0 until 256) {
            val t = ((i - black) / (white - black)).coerceIn(0.0, 1.0)
            // Soft shoulder near white instead of a hard clip.
            val y = if (t < 0.8) Math.pow(t / 0.8, 1.4) * 0.95 else 0.95 + (1 - (1 - (t - 0.8) / 0.2).let { it * it }) * 0.05
            bytes[i] = (y * 255).toInt().coerceIn(0, 255).toByte()
        }
        lut.put(0, 0, bytes)
        val out = Mat()
        Core.LUT(src, lut, out)
        lut.release()
        return out
    }

    /** Grey level below which the given share of pixels lies (single-channel 8-bit image). */
    private fun percentile(gray: Mat, q: Double): Double {
        val hist = Mat()
        Imgproc.calcHist(listOf(gray), MatOfInt(0), Mat(), hist, MatOfInt(256), MatOfFloat(0f, 256f))
        val total = gray.total().toDouble()
        var acc = 0.0
        var res = 255.0
        for (i in 0 until 256) {
            acc += hist.get(i, 0)[0]
            if (acc >= total * q) { res = i.toDouble(); break }
        }
        hist.release()
        return res
    }


    fun rotate(b: Bitmap, deg: Int): Bitmap {
        if (deg % 360 == 0) return b
        return Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(deg.toFloat()) }, true)
    }

    // ---------- PDF ----------

    private const val MM = 72f / 25.4f

    /** Page size in PDF points and where the image goes. Paper sizes keep a 10 mm margin; FIT is the page's own shape. */
    fun place(w: Int, h: Int, paper: PaperSize): Triple<Float, Float, RectF> {
        if (paper == PaperSize.FIT) {
            val s = 842f / max(w, h)
            return Triple(w * s, h * s, RectF(0f, 0f, w * s, h * s))
        }
        var pw = paper.widthMm * MM; var ph = paper.heightMm * MM
        if (w > h) { val t = pw; pw = ph; ph = t }
        val margin = 10f * MM
        val s = min((pw - 2 * margin) / w, (ph - 2 * margin) / h)
        val dw = w * s; val dh = h * s
        val x = (pw - dw) / 2; val y = (ph - dh) / 2
        return Triple(pw, ph, RectF(x, y, x + dw, y + dh))
    }

    /** Groups pages into PDF sheets: two ID card sides that follow each other share one sheet. */
    fun sheets(pages: List<ScanPage>): List<List<ScanPage>> {
        val out = mutableListOf<List<ScanPage>>()
        var i = 0
        while (i < pages.size) {
            val p = pages[i]
            if (p.card && i + 1 < pages.size && pages[i + 1].card) { out += listOf(p, pages[i + 1]); i += 2 } else { out += listOf(p); i++ }
        }
        return out
    }

    /** Text lines for the invisible layer: the corrected text replaces the recognised lines one by one when the count still fits. */
    private fun textLines(p: ScanPage, ocr: Ocr.Page?): List<Ocr.Line> {
        val lines = ocr?.lines ?: return emptyList()
        val t = p.text ?: return lines
        val own = t.lines().filter { it.isNotBlank() }
        return if (own.size == lines.size) lines.mapIndexed { i, l -> l.copy(text = own[i]) } else lines
    }

    /**
     * [searchable]: recognised text is put invisibly under the picture, so the PDF can be searched and copied.
     * [longSide] and [jpeg] set the quality (Klein, Mittel, Hoch).
     */
    fun writePdf(pages: List<ScanPage>, paper: PaperSize, out: java.io.OutputStream, searchable: Boolean = true, longSide: Int = 2200, jpeg: Int = 82) {
        val pdf = PdfDocument()
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; alpha = 1 }
        sheets(pages).forEachIndexed { i, sheet ->
            // A sheet with ID card sides: real card size (85.6 × 54 mm), front on top, back below, on A4 or the chosen paper
            val cards = sheet.first().card
            val sheetPaper = if (cards && paper == PaperSize.FIT) PaperSize.A4 else paper
            val pw: Float; val ph: Float
            if (cards) { pw = sheetPaper.widthMm * MM; ph = sheetPaper.heightMm * MM } else { pw = 0f; ph = 0f }
            var pageDoc: PdfDocument.Page? = null
            sheet.forEachIndexed { k, p ->
                val b = render(p, longSide)
                val ocr = if (searchable) runCatching { Ocr.read(b) }.getOrNull() else null
                val bw = b.width.toFloat()
                // A JPEG round trip keeps the PDF small (PdfDocument stores what it is given).
                val bos = java.io.ByteArrayOutputStream()
                b.compress(Bitmap.CompressFormat.JPEG, jpeg, bos)
                b.recycle()
                val j = BitmapFactory.decodeByteArray(bos.toByteArray(), 0, bos.size())
                val dest: RectF
                if (cards) {
                    if (pageDoc == null) pageDoc = pdf.startPage(PdfDocument.PageInfo.Builder(pw.toInt(), ph.toInt(), i + 1).create()).also { it.canvas.drawColor(Color.WHITE) }
                    var cw = 85.6f * MM; var ch = 54f * MM
                    if (j.height > j.width) { val t = cw; cw = ch; ch = t }
                    val cy = if (k == 0) ph * 0.28f else ph * 0.68f
                    dest = RectF((pw - cw) / 2, cy - ch / 2, (pw + cw) / 2, cy + ch / 2)
                } else {
                    val (w, h, d) = place(j.width, j.height, paper)
                    pageDoc = pdf.startPage(PdfDocument.PageInfo.Builder(w.toInt(), h.toInt(), i + 1).create()).also { it.canvas.drawColor(Color.WHITE) }
                    dest = d
                }
                val c = pageDoc!!.canvas
                textLines(p, ocr).forEach { l ->
                    val kk = dest.width() / bw
                    val r = RectF(dest.left + l.box.left * kk, dest.top + l.box.top * kk, dest.left + l.box.right * kk, dest.top + l.box.bottom * kk)
                    ink.textSize = r.height() * 0.85f
                    ink.textScaleX = 1f
                    val w = ink.measureText(l.text)
                    if (w > 0) ink.textScaleX = r.width() / w
                    c.drawText(l.text, r.left, r.bottom - r.height() * 0.15f, ink)
                }
                c.drawBitmap(j, null, dest, paint)
                j.recycle()
            }
            pageDoc?.let { pdf.finishPage(it) }
        }
        pdf.writeTo(out)
        pdf.close()
    }

    fun safeName(s: String) = s.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "Scan" }.take(80)

    /** Folder the scans go to: Dokumente/Scans. */
    val scansDir: File get() = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Scans")

    /** A free name in [dir]: "Name.pdf", else "Name (2).pdf" … */
    fun freeFile(dir: File, base: String, ext: String): File {
        var f = File(dir, "$base.$ext")
        var n = 2
        while (f.exists()) f = File(dir, "$base ($n).$ext").also { n++ }
        return f
    }

    /**
     * Saves the PDF in Dokumente/Scans (or [target], which is overwritten: editing a scan saves over it).
     * With "all files" access it is a plain file, otherwise it goes through MediaStore (works without any permission).
     * Returns the file, or null when it was saved through MediaStore only.
     */
    fun savePdf(ctx: Context, name: String, pages: List<ScanPage>, paper: PaperSize, hasAccess: Boolean, searchable: Boolean = true,
                target: File? = null, longSide: Int = 2200, jpeg: Int = 82): File? {
        val base = safeName(name)
        if (target != null && (hasAccess || target.canWrite())) {
            val tmp = File(target.parentFile, ".${target.name}.tmp")
            FileOutputStream(tmp).use { writePdf(pages, paper, it, searchable, longSide, jpeg) }
            if (!tmp.renameTo(target)) { tmp.copyTo(target, overwrite = true); tmp.delete() }
            android.media.MediaScannerConnection.scanFile(ctx, arrayOf(target.path), arrayOf("application/pdf"), null)
            return target
        }
        if (hasAccess) {
            val f = freeFile(scansDir.apply { mkdirs() }, base, "pdf")
            FileOutputStream(f).use { writePdf(pages, paper, it, searchable, longSide, jpeg) }
            android.media.MediaScannerConnection.scanFile(ctx, arrayOf(f.path), arrayOf("application/pdf"), null)
            return f
        }
        val v = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$base.pdf")
            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOCUMENTS + "/Scans")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Files.getContentUri("external"), v) ?: error("Speichern nicht möglich")
        ctx.contentResolver.openOutputStream(uri)!!.use { writePdf(pages, paper, it, searchable, longSide, jpeg) }
        return null
    }
}
