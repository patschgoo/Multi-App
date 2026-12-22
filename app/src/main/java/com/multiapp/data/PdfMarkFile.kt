package com.multiapp.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.graphics.blend.BlendMode
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import com.tom_roush.pdfbox.util.Matrix
import java.io.Closeable
import java.io.File

/**
 * A PDF opened for writing into it. The marks become part of the page, so every PDF app, a printer and a mail show
 * them. The untouched page is kept inside the file together with the marks, so they can still be changed or taken
 * out here later. All calls block.
 */
class PdfMarkFile(ctx: Context, val file: File) : Closeable {
    private val doc: PDDocument
    val pages: Int
    /** the marks the file already had, by page */
    val marks: Map<Int, List<PdfMark>>

    init {
        PdfOps.init(ctx)
        doc = PDDocument.load(file, com.tom_roush.pdfbox.io.MemoryUsageSetting.setupMixed(60L * 1024 * 1024).setTempDir(ctx.cacheDir))
        pages = doc.numberOfPages
        val m = HashMap<Int, List<PdfMark>>()
        doc.pages.forEachIndexed { i, p -> PdfMarks.fromJson(p.cosObject.getString(MARKS)).takeIf { it.isNotEmpty() }?.let { m[i] = it } }
        marks = m
    }

    /** The words of a page in reading order; none on a scan. */
    fun words(page: Int): List<PdfWord> = synchronized(this) {
        val out = ArrayList<PdfWord>()
        val strip = object : PDFTextStripper() {
            var line = 0
            override fun writeString(text: String, positions: MutableList<TextPosition>) {
                // a whole line can come in one piece: cut at its spaces
                var from = 0
                for (i in 0..positions.size) if (i == positions.size || positions[i].unicode.isNullOrBlank()) { word(positions.subList(from, i)); from = i + 1 }
            }
            private fun word(p: List<TextPosition>) {
                if (p.isEmpty()) return
                val h = p.maxOf { it.height }
                val base = p.maxOf { it.y }
                out += PdfWord(p.minOf { it.x }, base - h * 1.35f, p.maxOf { it.x + it.width }, base + h * .4f, line)
            }
            override fun writeLineSeparator() { line++; super.writeLineSeparator() }
        }
        strip.startPage = page + 1; strip.endPage = page + 1
        strip.getText(doc)
        out
    }

    /** The PDF as it was before anything was written into it (for the page pictures while writing). */
    fun saveClean(out: File) = synchronized(this) {
        for (i in marks.keys) clean(doc.getPage(i))
        save(out)
    }

    /** Writes [all] marks (by page) into the PDF and saves it as [out] (not the open file itself). */
    fun saveMarked(all: Map<Int, List<PdfMark>>, out: File) = synchronized(this) {
        for (i in marks.keys + all.keys) {
            val p = doc.getPage(i)
            clean(p)
            all[i]?.takeIf { it.isNotEmpty() }?.let { write(p, it) }
        }
        save(out)
    }

    private fun save(out: File) {
        if (doc.isEncrypted) doc.isAllSecurityToBeRemoved = true
        doc.save(out)
    }

    private fun copy(c: COSBase?): COSArray = COSArray().also { a ->
        when (c) { is COSArray -> for (i in 0 until c.size()) a.add(c.get(i)); null -> Unit; else -> a.add(c) }
    }

    /** Takes out what [write] put in: the kept original page content comes back. */
    private fun clean(p: PDPage) {
        val o = p.cosObject
        val orig = o.getDictionaryObject(ORIG) as? COSArray ?: return
        o.setItem(COSName.CONTENTS, copy(orig))
        (o.getDictionaryObject(ADDED) as? COSArray)?.let { a ->
            for (i in 0 until a.size()) (a.getObject(i) as? COSName)?.let { n ->
                for (kind in KINDS) (p.resources?.cosObject?.getDictionaryObject(kind) as? com.tom_roush.pdfbox.cos.COSDictionary)?.removeItem(n)
            }
        }
        o.removeItem(ORIG); o.removeItem(ADDED); o.removeItem(MARKS)
    }

    private fun names(p: PDPage): Set<COSName> = KINDS.flatMap { (p.resources?.cosObject?.getDictionaryObject(it) as? com.tom_roush.pdfbox.cos.COSDictionary)?.keySet() ?: emptySet() }.toSet()

    private fun write(p: PDPage, list: List<PdfMark>) {
        val o = p.cosObject
        val before = names(p)
        val content = o.getItem(COSName.CONTENTS)
        val orig = copy(if (content is COSArray) content else o.getDictionaryObject(COSName.CONTENTS).let { if (it is COSArray) it else content })
        o.setItem(COSName.CONTENTS, copy(orig))
        val box = p.cropBox
        val m = PdfMarks.matrix(p.rotation, box.lowerLeftX, box.lowerLeftY, box.width, box.height)
        PDPageContentStream(doc, p, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            cs.transform(Matrix(m[0], m[1], m[2], m[3], m[4], m[5]))
            cs.setLineCapStyle(1); cs.setLineJoinStyle(1)
            // highlighter first, so the pen and the notes stay on top
            for (k in list.sortedBy { when (it.kind) { PdfMark.TEXT, PdfMark.MARKER -> 0; PdfMark.PEN -> 1; else -> 2 } }) {
                val r = (k.color shr 16 and 255) / 255f; val g = (k.color shr 8 and 255) / 255f; val b = (k.color and 255) / 255f
                cs.saveGraphicsState()
                when (k.kind) {
                    PdfMark.TEXT, PdfMark.MARKER -> {
                        cs.setGraphicsStateParameters(PDExtendedGraphicsState().apply { blendMode = BlendMode.MULTIPLY })
                        if (k.kind == PdfMark.TEXT) {
                            cs.setNonStrokingColor(r, g, b)
                            k.pts.chunked(4).filter { it.size == 4 }.forEach { cs.addRect(it[0], it[1], it[2] - it[0], it[3] - it[1]); cs.fill() }
                        } else { cs.setStrokingColor(r, g, b); line(cs, k) }
                    }
                    PdfMark.PEN -> { cs.setStrokingColor(r, g, b); line(cs, k) }
                    else -> {
                        val bm = noteBitmap(k, 4f)
                        val h = k.width * bm.height / bm.width
                        val img = LosslessFactory.createFromImage(doc, bm)
                        // the picture stands upright although the places run downwards
                        cs.drawImage(img, Matrix(k.width, 0f, 0f, -h, k.pts[0], k.pts[1] + h))
                        bm.recycle()
                    }
                }
                cs.restoreGraphicsState()
            }
        }
        o.setItem(ORIG, orig)
        o.setString(MARKS, PdfMarks.toJson(list))
        o.setItem(ADDED, COSArray().also { a -> (names(p) - before).forEach { a.add(it) } })
    }

    private fun line(cs: PDPageContentStream, k: PdfMark) {
        if (k.pts.size < 2) return
        cs.setLineWidth(k.width)
        cs.moveTo(k.pts[0], k.pts[1])
        if (k.pts.size < 4) cs.lineTo(k.pts[0] + .01f, k.pts[1])
        for (i in 2 until k.pts.size - 1 step 2) cs.lineTo(k.pts[i], k.pts[i + 1])
        cs.stroke()
    }

    override fun close() = synchronized(this) { doc.close() }

    companion object {
        private val MARKS = COSName.getPDFName("MultiAppMarks")
        private val ORIG = COSName.getPDFName("MultiAppOriginal")
        private val ADDED = COSName.getPDFName("MultiAppAdded")
        private val KINDS = listOf(COSName.XOBJECT, COSName.EXT_G_STATE)

        private fun layout(m: PdfMark, k: Float): StaticLayout {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF222222.toInt(); textSize = m.width * k / 13f }
            val inner = (m.width * k * .88f).toInt().coerceAtLeast(1)
            return StaticLayout.Builder.obtain(m.text, 0, m.text.length, paint, inner).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.1f).build()
        }

        /** How tall a note is, in points. */
        fun noteHeight(m: PdfMark): Float = layout(m, 4f).height / 4f + m.width * .12f

        /** The sticky note as a picture, [k] pixels per point. */
        fun noteBitmap(m: PdfMark, k: Float): Bitmap {
            val l = layout(m, k)
            val pad = m.width * k * .06f
            val bm = Bitmap.createBitmap((m.width * k).toInt().coerceAtLeast(1), (l.height + pad * 2).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            val c = Canvas(bm)
            val r = m.width * k * .025f
            c.drawRoundRect(RectF(0f, 0f, bm.width.toFloat(), bm.height.toFloat()), r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = m.color })
            c.translate(pad, pad)
            l.draw(c)
            return bm
        }

        /** Where the marked PDF goes: the same file when it was marked here before, else a copy beside it (the original stays). */
        fun target(ctx: Context, f: File, had: Boolean): File {
            val own = listOfNotNull(ctx.cacheDir, ctx.filesDir, ctx.externalCacheDir).any { f.absolutePath.startsWith(it.absolutePath + "/") }
            if (had && !own && f.canWrite()) return f
            val dir = f.parentFile?.takeIf { !own && it.canWrite() }
                ?: File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOCUMENTS), "Multi-App/PDF").apply { mkdirs() }
            return ArchiveOps.uniqueFile(dir, if (had) f.name else PdfMarks.markedName(f.name))
        }

        /** Saves through a side file, so a full disk or a crash never damages the PDF. Returns the saved file. */
        fun store(ctx: Context, pdf: PdfMarkFile, all: Map<Int, List<PdfMark>>, had: Boolean, name: File = pdf.file): File {
            val to = target(ctx, name, had)
            val tmp = File(to.parentFile, ".${to.name}.neu")
            try {
                pdf.saveMarked(all, tmp)
                if (!tmp.renameTo(to)) { tmp.copyTo(to, overwrite = true) }
            } finally { tmp.delete() }
            runCatching { android.media.MediaScannerConnection.scanFile(ctx, arrayOf(to.absolutePath), null, null) }
            return to
        }
    }
}
