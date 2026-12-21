package com.multiapp.data.formats

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/** Decoding of every picture format the app shows: the phone's own decoders plus SVG and camera RAW previews. */
object Images {
    val RAW = setOf("dng", "cr2", "cr3", "nef", "nrw", "arw", "srf", "sr2", "orf", "rw2", "raf", "pef", "srw", "x3f", "3fr", "erf", "kdc", "mrw", "raw", "rwl", "iiq")
    val OWN = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif", "svg", "ico", "wbmp") + RAW

    fun isImage(f: File) = f.extension.lowercase() in OWN

    /**
     * A still picture no larger than [max] pixels on its longer side. [software] = a normal bitmap that can be
     * saved or drawn on (hardware bitmaps use less memory but can only be shown). Blocking.
     */
    fun decode(f: File, max: Int = 2048, software: Boolean = false): Bitmap? {
        val e = f.extension.lowercase()
        if (e == "svg") return svg(f, max)
        if (e in RAW && e != "dng") rawPreview(f, max)?.let { return it }
        runCatching {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { d, info, _ ->
                val s = info.size
                var sample = 1
                while (s.width / sample > max || s.height / sample > max) sample *= 2
                d.setTargetSampleSize(sample)
                if (software) d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                d.setOnPartialImageListener { true }
            }
        }
        if (e in RAW) rawPreview(f, max)?.let { return it }
        return runCatching {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, o)
            var s = 1
            while (o.outWidth / s > max || o.outHeight / s > max) s *= 2
            BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = s })
        }.getOrNull()
    }

    /** An animated GIF/WebP/AVIF, or null for a still picture. */
    fun animated(f: File): AnimatedImageDrawable? {
        val e = f.extension.lowercase()
        if (e != "gif" && e != "webp" && e != "avif" && e != "heic" && e != "heif") return null
        return runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(f)) as? AnimatedImageDrawable }.getOrNull()
    }

    /** Width and height without decoding the picture. */
    fun size(f: File): Pair<Int, Int>? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.absolutePath, o)
        if (o.outWidth > 0) return o.outWidth to o.outHeight
        return runCatching {
            var r: Pair<Int, Int>? = null
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { d, info, _ -> r = info.size.width to info.size.height; d.setTargetSampleSize(64) }
            r
        }.getOrNull()
    }

    fun svg(f: File, max: Int): Bitmap? = runCatching {
        val svg = com.caverock.androidsvg.SVG.getFromInputStream(f.inputStream().buffered())
        var w = svg.documentWidth.takeIf { it > 0 } ?: svg.documentViewBox?.width() ?: 512f
        var h = svg.documentHeight.takeIf { it > 0 } ?: svg.documentViewBox?.height() ?: 512f
        val scale = max / maxOf(w, h)
        w *= scale; h *= scale
        if (svg.documentViewBox == null) svg.setDocumentViewBox(0f, 0f, svg.documentWidth.takeIf { it > 0 } ?: 512f, svg.documentHeight.takeIf { it > 0 } ?: 512f)
        svg.setDocumentWidth(w); svg.setDocumentHeight(h)
        val bmp = Bitmap.createBitmap(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        svg.renderToCanvas(android.graphics.Canvas(bmp))
        bmp
    }.getOrNull()

    /**
     * Camera RAW files carry a full-size JPEG preview. The largest JPEG inside the file is found by its start marker
     * and decoded; the raw sensor data itself is not developed.
     */
    fun rawPreview(f: File, max: Int): Bitmap? = runCatching {
        RandomAccessFile(f, "r").use { raf ->
            val len = raf.length()
            val starts = ArrayList<Long>()
            val buf = ByteArray(1 shl 16)
            var pos = 0L
            while (pos < len && starts.size < 24) {
                raf.seek(pos)
                val n = raf.read(buf)
                if (n <= 0) break
                for (i in 0 until n - 3) {
                    if (buf[i] == 0xFF.toByte() && buf[i + 1] == 0xD8.toByte() && buf[i + 2] == 0xFF.toByte()) {
                        val m = buf[i + 3].toInt() and 0xff
                        if (m == 0xE0 || m == 0xE1 || m == 0xDB || m == 0xC4 || m == 0xC0) starts += pos + i
                    }
                }
                pos += n - 3
            }
            class In(val off: Long) : java.io.InputStream() {
                var p = off
                override fun read(): Int { if (p >= len) return -1; raf.seek(p++); return raf.read() }
                override fun read(b: ByteArray, o: Int, l: Int): Int { if (p >= len) return -1; raf.seek(p); val k = raf.read(b, o, l); if (k > 0) p += k; return k }
            }
            val best = starts.mapNotNull { s ->
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeStream(In(s).buffered(1 shl 14), null, o)
                if (o.outWidth > 0) Triple(s, o.outWidth, o.outHeight) else null
            }.maxByOrNull { it.second.toLong() * it.third } ?: return null
            var sample = 1
            while (best.second / sample > max || best.third / sample > max) sample *= 2
            val bmp = BitmapFactory.decodeStream(In(best.first).buffered(1 shl 16), null, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
            // turn it like the camera was held
            val rot = runCatching {
                when (android.media.ExifInterface(f.absolutePath).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) { 6 -> 90; 3 -> 180; 8 -> 270; else -> 0 }
            }.getOrDefault(0)
            if (rot != 0) Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, android.graphics.Matrix().apply { postRotate(rot.toFloat()) }, true) else bmp
        }
    }.getOrNull()
}

/** Small cover pictures for lists: books, comics, PDFs, pictures the system can't preview, app installers. Cached on disk. */
object Covers {
    private val BOOKS = setOf("epub", "fb2", "fbz", "pdf", "djvu", "djv", "pkpass", "apk", "xapk", "apkm", "apks") + Comic.EXT + Mobi.EXT
    private val IMGS = setOf("svg", "avif", "heic", "heif") + Images.RAW

    fun supports(f: File): Boolean = f.extension.lowercase().let { it in BOOKS || it in IMGS } || f.name.lowercase().endsWith(".fb2.zip")

    fun load(ctx: Context, f: File, px: Int = 256): Bitmap? {
        // comics: note pages skipped, the best picture cut out (own cache)
        if (f.extension.lowercase() in Comic.EXT) return com.multiapp.data.CoverFinder.chapter(ctx, f, px)
        val key = MessageDigest.getInstance("SHA-1").digest("${f.absolutePath}:${f.length()}:${f.lastModified()}:$px".toByteArray()).take(10).joinToString("") { "%02x".format(it) }
        val dir = File(ctx.cacheDir, "covers").apply { mkdirs() }
        val cached = File(dir, "$key.webp")
        val none = File(dir, "$key.none")
        if (cached.exists()) BitmapFactory.decodeFile(cached.path)?.let { return it }
        if (none.exists()) return null
        val bmp = runCatching { make(ctx, f, px) }.getOrNull()
        if (bmp == null) { runCatching { none.createNewFile() }; return null }
        runCatching {
            @Suppress("DEPRECATION")
            cached.outputStream().use { bmp.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 82, it) }
        }
        return bmp
    }

    private fun scaled(b: Bitmap?, px: Int): Bitmap? {
        b ?: return null
        val s = px.toFloat() / maxOf(b.width, b.height)
        if (s >= 1f) return b.copy(Bitmap.Config.ARGB_8888, false)
        return Bitmap.createScaledBitmap(b.copy(Bitmap.Config.ARGB_8888, false), (b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1), true)
    }

    private fun fromBytes(b: ByteArray?, px: Int): Bitmap? {
        b ?: return null
        return runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(b))) { d, info, _ ->
                var s = 1
                while (info.size.width / s > px * 2 || info.size.height / s > px * 2) s *= 2
                d.setTargetSampleSize(s); d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.getOrNull()?.let { scaled(it, px) }
    }

    private fun make(ctx: Context, f: File, px: Int): Bitmap? {
        val e = f.extension.lowercase()
        return when {
            e in IMGS -> scaled(Images.decode(f, px * 2, software = true), px)
            e in Mobi.EXT -> fromBytes(Mobi.cover(f), px)
            e == "epub" || e == "fb2" || e == "fbz" || f.name.lowercase().endsWith(".fb2.zip") -> Book.open(f).use { fromBytes(it.cover(), px) }
            e == "pdf" -> android.graphics.pdf.PdfRenderer(android.os.ParcelFileDescriptor.open(f, android.os.ParcelFileDescriptor.MODE_READ_ONLY)).use { r ->
                if (r.pageCount == 0) return null
                r.openPage(0).use { p ->
                    val s = px.toFloat() / maxOf(p.width, p.height)
                    val bmp = Bitmap.createBitmap((p.width * s).toInt().coerceAtLeast(1), (p.height * s).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    p.render(bmp, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
            e == "cbz" || (e in Comic.EXT && runCatching { RandomAccessFile(f, "r").use { it.readInt() == 0x504B0304 } }.getOrDefault(false)) -> {
                val z = net.lingala.zip4j.ZipFile(f)
                val h = z.fileHeaders.filter { !it.isDirectory && it.fileName.substringAfterLast('.').lowercase() in Comic.IMG && !it.fileName.contains("__MACOSX") }
                    .minWithOrNull { a, b -> naturalOrder.compare(a.fileName, b.fileName) } ?: return null
                fromBytes(z.getInputStream(h).use { it.readBytes() }, px)
            }
            e in Comic.EXT -> firstImage7z(f)?.let { fromBytes(it, px) }
            e == "pkpass" -> runCatching { PkPass.open(f) }.getOrNull()?.let { fromBytes(it.thumbnail ?: it.logo, px) }
            e in setOf("apk", "xapk", "apkm", "apks") -> apkIcon(ctx, f, px)
            else -> null
        }
    }

    /** First page of a RAR/7z/TAR comic, without unpacking the rest (unless the archive is solid). */
    private fun firstImage7z(f: File): ByteArray? = RandomAccessFile(f, "r").use { raf ->
        val a = SevenZipOpen.open(raf) ?: return null
        try {
            val idx = (0 until a.numberOfItems).mapNotNull { i ->
                val p = a.getStringProperty(i, net.sf.sevenzipjbinding.PropID.PATH)?.replace('\\', '/') ?: return@mapNotNull null
                if (a.getProperty(i, net.sf.sevenzipjbinding.PropID.IS_FOLDER) == true || p.substringAfterLast('.').lowercase() !in Comic.IMG) null else i to p
            }.minWithOrNull { x, y -> naturalOrder.compare(x.second, y.second) }?.first ?: return null
            val out = java.io.ByteArrayOutputStream()
            a.extractSlow(idx) { data -> if (out.size() < 40_000_000) out.write(data); data.size }
            out.toByteArray()
        } finally { runCatching { a.close() } }
    }

    private fun apkIcon(ctx: Context, f: File, px: Int): Bitmap? {
        val pm = ctx.packageManager
        var apk = f
        var tmp: File? = null
        if (!f.extension.equals("apk", true)) {
            java.util.zip.ZipFile(f).use { z ->
                val e = z.getEntry("base.apk") ?: z.entries().asSequence().firstOrNull { it.name.endsWith(".apk") && !it.name.contains("split", true) } ?: return null
                tmp = File(ctx.cacheDir, "cover-${System.nanoTime()}.apk")
                z.getInputStream(e).use { i -> tmp!!.outputStream().use { i.copyTo(it) } }
                apk = tmp!!
            }
        }
        try {
            val info = pm.getPackageArchiveInfo(apk.path, 0)?.applicationInfo ?: return null
            info.sourceDir = apk.path; info.publicSourceDir = apk.path
            val d: Drawable = info.loadIcon(pm)
            val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, px, px); d.draw(android.graphics.Canvas(bmp))
            return bmp
        } finally { tmp?.delete() }
    }
}

/** Opens any archive 7-Zip knows from a file. */
object SevenZipOpen {
    fun open(raf: RandomAccessFile): net.sf.sevenzipjbinding.IInArchive? =
        runCatching { net.sf.sevenzipjbinding.SevenZip.openInArchive(null, net.sf.sevenzipjbinding.impl.RandomAccessFileInStream(raf)) }.getOrNull()
}
