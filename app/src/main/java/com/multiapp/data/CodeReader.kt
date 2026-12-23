package com.multiapp.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.TimeUnit
import zxingcpp.BarcodeReader

/**
 * Reads QR and barcodes on the phone with zxing-cpp (native, offline, all common formats: QR, Micro QR, Aztec,
 * DataMatrix, PDF417, EAN/UPC, Code 39/93/128, Codabar, ITF, DataBar). When it finds nothing: a second look at twice the
 * size, then ML Kit's reader (in the APK too, offline), which is better with far, blurry and dark product codes (quality 4 A+B).
 * All calls wait for the result, so never on the main thread.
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

    /** camera frames in a row without a code: the slower tries take turns, so the picture stays smooth */
    @Volatile private var empty = 0

    /** A camera frame (YUV_420_888, CameraX's default for analysis). Does not close [img]. */
    fun read(reader: BarcodeReader, img: ImageProxy): List<Code> {
        val first = reader.read(img).codes()
        if (first.isNotEmpty()) { empty = 0; return first }
        val more = when (empty++ % 3) {
            1 -> runCatching { val b = img.toBitmap(); try { bigger(reader, b) } finally { b.recycle() } }.getOrDefault(emptyList())
            2 -> runCatching { val b = img.toBitmap(); try { second(b) } finally { b.recycle() } }.getOrDefault(emptyList())
            else -> emptyList()
        }
        if (more.isNotEmpty()) empty = 0
        return more
    }

    /** The same picture at twice the size: thin lines of small codes get room. Only for pictures up to [SMALL] px. */
    private fun bigger(reader: BarcodeReader, b: Bitmap): List<Code> {
        if (maxOf(b.width, b.height) > SMALL) return emptyList()
        val x2 = Bitmap.createScaledBitmap(b, b.width * 2, b.height * 2, true)
        return try { reader.read(x2).codes() } finally { if (x2 !== b) x2.recycle() }
    }
    private const val SMALL = 1300

    private val mlKit by lazy { BarcodeScanning.getClient() }

    /** ML Kit's reader; product codes are written the way zxing-cpp does (13 digits). */
    private fun second(b: Bitmap): List<Code> = Tasks.await(mlKit.process(InputImage.fromBitmap(b, 0)), 5, TimeUnit.SECONDS).mapNotNull { c ->
        val raw = c.rawValue?.takeIf { it.isNotEmpty() } ?: c.rawBytes?.takeIf { it.isNotEmpty() }?.let { String(it, Charsets.ISO_8859_1) } ?: return@mapNotNull null
        when (c.format) {
            Barcode.FORMAT_UPC_A -> Code(ProductCodes.long(raw), "UPC_A")
            Barcode.FORMAT_UPC_E -> Code(ProductCodes.long(raw), "UPC_E")
            else -> Code(raw, FORMATS[c.format] ?: "")
        }
    }
    private val FORMATS = mapOf(Barcode.FORMAT_QR_CODE to "QR_CODE", Barcode.FORMAT_AZTEC to "AZTEC", Barcode.FORMAT_DATA_MATRIX to "DATA_MATRIX", Barcode.FORMAT_PDF417 to "PDF_417",
        Barcode.FORMAT_EAN_13 to "EAN_13", Barcode.FORMAT_EAN_8 to "EAN_8", Barcode.FORMAT_CODE_39 to "CODE_39", Barcode.FORMAT_CODE_93 to "CODE_93",
        Barcode.FORMAT_CODE_128 to "CODE_128", Barcode.FORMAT_CODABAR to "CODABAR", Barcode.FORMAT_ITF to "ITF")

    /** A picture; it must be a software bitmap (not HARDWARE), ARGB_8888 is used when it isn't one already. */
    fun read(reader: BarcodeReader, b: Bitmap): List<Code> {
        val argb = if (b.config == Bitmap.Config.ARGB_8888) b else b.copy(Bitmap.Config.ARGB_8888, false) ?: return emptyList()
        try {
            return reader.read(argb).codes()
                .ifEmpty { runCatching { bigger(reader, argb) }.getOrDefault(emptyList()) }
                .ifEmpty { runCatching { second(argb) }.getOrDefault(emptyList()) }
        } finally { if (argb !== b) argb.recycle() }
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
