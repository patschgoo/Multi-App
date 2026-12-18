package com.multiapp.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import java.io.File
import java.io.OutputStream

/** PDF tools (offline, PdfBox): merge, split, page order/rotation/deletion, signature, forms. */
object PdfOps {
    @Volatile private var ready = false

    fun init(ctx: Context) {
        if (ready) return
        PDFBoxResourceLoader.init(ctx.applicationContext)
        ready = true
    }

    class Protected : Exception("Diese PDF ist mit einem Passwort geschützt")

    private fun load(ctx: Context, f: File, pw: String? = null): PDDocument {
        init(ctx)
        return try { if (pw.isNullOrEmpty()) PDDocument.load(f) else PDDocument.load(f, pw) }
        catch (e: com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException) { throw Protected() }
    }

    private fun PDDocument.saveTo(out: OutputStream) {
        if (isEncrypted) isAllSecurityToBeRemoved = true
        save(out)
    }

    fun pageCount(ctx: Context, f: File): Int = load(ctx, f).use { it.numberOfPages }

    /** Small pictures of all pages (Android's own renderer; fast). [width] in pixels. */
    fun thumbs(f: File, width: Int, max: Int = 400): List<Bitmap> {
        val out = mutableListOf<Bitmap>()
        ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { r ->
                for (i in 0 until minOf(r.pageCount, max)) r.openPage(i).use { p ->
                    val h = (width * p.height.toFloat() / p.width).toInt().coerceAtLeast(1)
                    val bm = Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888)
                    bm.eraseColor(Color.WHITE)
                    p.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    out.add(bm)
                }
            }
        }
        return out
    }

    /** One page as a picture (for placing the signature). */
    fun render(f: File, page: Int, width: Int): Bitmap? = runCatching {
        ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { r ->
                r.openPage(page).use { p ->
                    val h = (width * p.height.toFloat() / p.width).toInt().coerceAtLeast(1)
                    Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888).also { bm ->
                        bm.eraseColor(Color.WHITE)
                        p.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
        }
    }.getOrNull()

    /** All [files] one after the other into [out]. */
    fun merge(ctx: Context, files: List<File>, out: OutputStream) {
        init(ctx)
        PDDocument().use { dest ->
            val opened = mutableListOf<PDDocument>()
            try {
                files.forEach { f ->
                    val d = load(ctx, f)
                    opened += d
                    for (p in d.pages) dest.importPage(p).rotation = p.rotation
                }
                dest.saveTo(out)
            } finally { opened.forEach { runCatching { it.close() } } }
        }
    }

    /**
     * Parses "1-3, 5, 8-" into page groups (0-based); every group becomes one file.
     * [each] = every page on its own. Throws IllegalArgumentException with a readable message.
     */
    fun ranges(text: String, count: Int, each: Boolean): List<List<Int>> {
        if (each) return (0 until count).map { listOf(it) }
        val groups = text.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.map { part ->
            val m = Regex("""^(\d*)\s*[-–]\s*(\d*)$""").find(part)
            val (a, b) = if (m != null) {
                (m.groupValues[1].toIntOrNull() ?: 1) to (m.groupValues[2].toIntOrNull() ?: count)
            } else (part.toIntOrNull() ?: throw IllegalArgumentException("„$part“ ist keine Seitenzahl")).let { it to it }
            if (a < 1 || b > count || a > b) throw IllegalArgumentException("Seiten $part gibt es nicht (1–$count)")
            (a - 1 until b).toList()
        }
        if (groups.isEmpty()) throw IllegalArgumentException("Bitte Seiten angeben, z. B. 1-3, 5")
        return groups
    }

    /** Writes the pages of [group] (0-based) of [f] into [out]. */
    fun extract(ctx: Context, f: File, group: List<Int>, out: OutputStream) {
        load(ctx, f).use { src ->
            PDDocument().use { dest ->
                group.forEach { i -> val p = src.getPage(i); dest.importPage(p).rotation = p.rotation }
                dest.saveTo(out)
            }
        }
    }

    /**
     * New order of pages: [order] holds the original page numbers (0-based) to keep, in the new order;
     * [turn] the extra rotation per original page (0/90/180/270).
     */
    fun rearrange(ctx: Context, f: File, order: List<Int>, turn: Map<Int, Int>, out: OutputStream) {
        load(ctx, f).use { d ->
            val pages = d.pages.toList()
            val tree = d.pages
            pages.forEach { tree.remove(it) }
            order.forEach { i ->
                val p = pages[i]
                turn[i]?.let { t -> if (t % 360 != 0) p.rotation = ((p.rotation + t) % 360 + 360) % 360 }
                tree.add(p)
            }
            d.saveTo(out)
        }
    }

    /**
     * Puts the signature picture on page [page]; [x], [y], [w] are fractions of the visible page (from the top left,
     * as seen on screen).
     */
    fun sign(ctx: Context, f: File, page: Int, sig: Bitmap, x: Float, y: Float, w: Float, out: OutputStream) {
        load(ctx, f).use { d ->
            val p = d.getPage(page)
            val box = p.cropBox
            val img = LosslessFactory.createFromImage(d, sig)
            val rot = ((p.rotation % 360) + 360) % 360
            // the page as seen on screen is the box turned by [rot]
            val vw = if (rot == 90 || rot == 270) box.height else box.width
            val vh = if (rot == 90 || rot == 270) box.width else box.height
            val iw = w * vw
            val ih = iw * sig.height / sig.width
            val sx = x * vw; val sy = y * vh // top-left on screen, in points
            PDPageContentStream(d, p, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                when (rot) {
                    90 -> { // screen x runs along page y, screen y along page x
                        cs.transform(com.tom_roush.pdfbox.util.Matrix(0f, 1f, -1f, 0f, box.lowerLeftX + sy + ih, box.lowerLeftY + sx))
                        cs.drawImage(img, 0f, 0f, iw, ih)
                    }
                    180 -> {
                        cs.transform(com.tom_roush.pdfbox.util.Matrix(-1f, 0f, 0f, -1f, box.lowerLeftX + box.width - sx, box.lowerLeftY + sy + ih))
                        cs.drawImage(img, 0f, 0f, iw, ih)
                    }
                    270 -> {
                        cs.transform(com.tom_roush.pdfbox.util.Matrix(0f, -1f, 1f, 0f, box.lowerLeftX + box.width - sy - ih, box.lowerLeftY + box.height - sx))
                        cs.drawImage(img, 0f, 0f, iw, ih)
                    }
                    else -> cs.drawImage(img, box.lowerLeftX + sx, box.lowerLeftY + vh - sy - ih, iw, ih)
                }
            }
            d.saveTo(out)
        }
    }

    // ---------- forms ----------
    enum class Kind { TEXT, CHECK, CHOICE, RADIO }

    /** A form field: [options] for choices and radio buttons; [value] "true"/"false" for check boxes. */
    data class Field(val name: String, val label: String, val kind: Kind, val value: String, val options: List<String> = emptyList(), val multiline: Boolean = false)

    fun fields(ctx: Context, f: File): List<Field> = load(ctx, f).use { d ->
        val form = d.documentCatalog.acroForm ?: return@use emptyList()
        form.fieldTree.mapNotNull { fl ->
            val label = (fl.alternateFieldName ?: "").ifBlank { fl.partialName ?: fl.fullyQualifiedName }
            when (fl) {
                is PDTextField -> Field(fl.fullyQualifiedName, label, Kind.TEXT, fl.value ?: "", multiline = fl.isMultiline)
                is PDCheckBox -> Field(fl.fullyQualifiedName, label, Kind.CHECK, fl.isChecked.toString())
                is PDRadioButton -> Field(fl.fullyQualifiedName, label, Kind.RADIO, fl.value ?: "", fl.onValues.toList())
                is PDChoice -> Field(fl.fullyQualifiedName, label, Kind.CHOICE, fl.value.firstOrNull() ?: "",
                    fl.optionsDisplayValues.ifEmpty { fl.optionsExportValues })
                else -> null
            }
        }
    }

    /** Fills the fields; [flatten] turns them into normal text that can't be changed any more. Returns fields that failed. */
    fun fill(ctx: Context, f: File, values: Map<String, String>, flatten: Boolean, out: OutputStream): Int {
        var failed = 0
        load(ctx, f).use { d ->
            val form = d.documentCatalog.acroForm ?: throw IllegalStateException("Diese PDF hat keine Formularfelder")
            form.needAppearances = true
            values.forEach { (name, v) ->
                val fl = form.getField(name) ?: return@forEach
                runCatching {
                    when (fl) {
                        is PDCheckBox -> if (v == "true") fl.check() else fl.unCheck()
                        is PDRadioButton -> if (v.isNotEmpty()) fl.setValue(v)
                        is PDChoice -> if (v.isNotEmpty()) {
                            // shown text -> export value when they differ
                            val i = fl.optionsDisplayValues.indexOf(v)
                            fl.setValue(if (i >= 0 && fl.optionsExportValues.size > i) fl.optionsExportValues[i] else v)
                        }
                        is PDTextField -> fl.setValue(v)
                        else -> {}
                    }
                }.onFailure { failed++ }
            }
            if (flatten) runCatching { form.flatten() }.onFailure { failed++ }
            d.saveTo(out)
        }
        return failed
    }
}
