package com.multiapp.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.camera.core.ImageProxy
import zxingcpp.BarcodeReader

/**
 * Reads QR and barcodes on the phone with zxing-cpp (native, offline, all common formats: QR, Micro QR, Aztec,
 * DataMatrix, PDF417, EAN/UPC, Code 39/93/128, Codabar, ITF, DataBar). Replaces ML Kit's barcode model.
 * A reader is not shared between threads at the same time; each user keeps its own.
 */
object CodeReader {
    /** The code's text as written (GS1 with its separators, not "(01)…"), like ML Kit's rawValue, so saved wake-up codes still match. */
    private val PLAIN = BarcodeReader.TextMode.PLAIN

    /** For camera frames: every format (empty set = all), turned and inverted codes too. */
    fun camera(): BarcodeReader = BarcodeReader(BarcodeReader.Options(tryHarder = true, tryRotate = true, tryInvert = true, textMode = PLAIN))

    /** For still pictures (screenshots, a picked image): also tries smaller copies of big pictures. */
    fun still(): BarcodeReader = BarcodeReader(BarcodeReader.Options(tryHarder = true, tryRotate = true, tryInvert = true, tryDownscale = true, textMode = PLAIN))

    private fun List<BarcodeReader.Result>.codes(): List<Code> = mapNotNull { r ->
        val raw = r.text?.takeIf { it.isNotEmpty() } ?: r.bytes?.takeIf { it.isNotEmpty() }?.let { String(it, Charsets.ISO_8859_1) }
        raw?.let { Code(it, r.format.name) }
    }

    /** A camera frame (YUV_420_888, CameraX's default for analysis). Does not close [img]. */
    fun read(reader: BarcodeReader, img: ImageProxy): List<Code> = reader.read(img).codes()

    /** A picture; it must be a software bitmap (not HARDWARE), ARGB_8888 is used when it isn't one already. */
    fun read(reader: BarcodeReader, b: Bitmap): List<Code> {
        val argb = if (b.config == Bitmap.Config.ARGB_8888) b else b.copy(Bitmap.Config.ARGB_8888, false) ?: return emptyList()
        try { return reader.read(argb).codes() } finally { if (argb !== b) argb.recycle() }
    }

    /** Loads a picked picture as a software bitmap (long side at most [max] px). Background thread. */
    fun load(ctx: Context, u: Uri, max: Int = 3000): Bitmap? = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, u)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val long = maxOf(info.size.width, info.size.height)
            var sample = 1
            while (long / sample > max) sample *= 2
            if (sample > 1) d.setTargetSampleSize(sample)
        }
    }.getOrNull()
}
