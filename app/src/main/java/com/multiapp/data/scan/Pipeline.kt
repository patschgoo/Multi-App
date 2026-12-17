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

/** One photographed page: the original photo on disk plus how to cut and turn it. */
data class ScanPage(val id: Long, val original: File, val corners: List<Pt>?, val rotation: Int = 0)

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
    fun render(page: ScanPage, preset: Preset, maxSide: Int): Bitmap {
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
        val out = enhance(m, preset)
        m.release()
        val res = Bitmap.createBitmap(out.cols(), out.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(out, res)
        out.release()
        return res
    }

    /** Applies a clean-up preset to an RGB image and returns a new RGB image. */
    fun enhance(src: Mat, p: Preset): Mat {
        var m = src.clone()
        if (p != Preset.ORIGINAL) {
            val r = flattenLight(m); m.release(); m = r
            val w = whitenPaper(m); m.release(); m = w
        }
        when (p) {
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
        return m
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

    /** Page size in PDF points and where the image goes. A4 keeps a 10 mm margin. */
    private fun place(w: Int, h: Int, a4: Boolean): Triple<Float, Float, RectF> {
        if (!a4) {
            val s = 842f / max(w, h)
            return Triple(w * s, h * s, RectF(0f, 0f, w * s, h * s))
        }
        var pw = 210f * MM; var ph = 297f * MM
        if (w > h) { val t = pw; pw = ph; ph = t }
        val margin = 10f * MM
        val s = min((pw - 2 * margin) / w, (ph - 2 * margin) / h)
        val dw = w * s; val dh = h * s
        val x = (pw - dw) / 2; val y = (ph - dh) / 2
        return Triple(pw, ph, RectF(x, y, x + dw, y + dh))
    }

    /** [searchable]: recognised text is put invisibly under the picture, so the PDF can be searched and copied. */
    fun writePdf(pages: List<ScanPage>, preset: Preset, a4: Boolean, out: java.io.OutputStream, searchable: Boolean = true) {
        val pdf = PdfDocument()
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; alpha = 1 }
        pages.forEachIndexed { i, p ->
            val b = render(p, preset, 2200)
            val ocr = if (searchable) runCatching { Ocr.read(b) }.getOrNull() else null
            val bw = b.width.toFloat()
            // A JPEG round trip keeps the PDF small (PdfDocument stores what it is given).
            val bos = java.io.ByteArrayOutputStream()
            b.compress(Bitmap.CompressFormat.JPEG, 82, bos)
            b.recycle()
            val j = BitmapFactory.decodeByteArray(bos.toByteArray(), 0, bos.size())
            val (pw, ph, dest) = place(j.width, j.height, a4)
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(pw.toInt(), ph.toInt(), i + 1).create())
            page.canvas.drawColor(Color.WHITE)
            ocr?.lines?.forEach { l ->
                val k = dest.width() / bw
                val r = android.graphics.RectF(dest.left + l.box.left * k, dest.top + l.box.top * k, dest.left + l.box.right * k, dest.top + l.box.bottom * k)
                ink.textSize = r.height() * 0.85f
                ink.textScaleX = 1f
                val w = ink.measureText(l.text)
                if (w > 0) ink.textScaleX = r.width() / w
                page.canvas.drawText(l.text, r.left, r.bottom - r.height() * 0.15f, ink)
            }
            page.canvas.drawBitmap(j, null, dest, paint)
            pdf.finishPage(page)
            j.recycle()
        }
        pdf.writeTo(out)
        pdf.close()
    }

    fun safeName(s: String) = s.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "Scan" }.take(80)

    /** Folder the scans go to: Dokumente/Scans. */
    val scansDir: File get() = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Scans")

    /**
     * Saves the PDF in Dokumente/Scans. With "all files" access it is a plain file,
     * otherwise it goes through MediaStore (works without any permission).
     * Returns the file, or null when it was saved through MediaStore only.
     */
    fun savePdf(ctx: Context, name: String, pages: List<ScanPage>, preset: Preset, a4: Boolean, hasAccess: Boolean, searchable: Boolean = true): File? {
        val base = safeName(name)
        if (hasAccess) {
            val dir = scansDir.apply { mkdirs() }
            var f = File(dir, "$base.pdf")
            var n = 2
            while (f.exists()) f = File(dir, "$base ($n).pdf").also { n++ }
            FileOutputStream(f).use { writePdf(pages, preset, a4, it, searchable) }
            android.media.MediaScannerConnection.scanFile(ctx, arrayOf(f.path), arrayOf("application/pdf"), null)
            return f
        }
        val v = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$base.pdf")
            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOCUMENTS + "/Scans")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Files.getContentUri("external"), v) ?: error("Speichern nicht möglich")
        ctx.contentResolver.openOutputStream(uri)!!.use { writePdf(pages, preset, a4, it, searchable) }
        return null
    }
}
