package com.multiapp.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import java.io.ByteArrayOutputStream
import java.io.OutputStream

/**
 * Animated GIFs made on the phone: a part of a video, or several photos as a slide show.
 * One shared palette of 256 colours (most used colours of all frames), LZW as GIF wants it. No internet, no library.
 */
object GifMaker {
    /** Widths for Klein, Mittel, Groß. */
    val WIDTHS = listOf(240, 360, 480)
    const val MAX_FRAMES = 300

    /** Thrown inside when [cancelled] says stop; the result is then null. */
    private class Stop : RuntimeException()

    /**
     * Frames of [uri] from [fromMs] to [toMs]; [fps] frames per second of the GIF, [speed] 0.5 / 1 / 2.
     * Only one frame is held at a time: the colours come from up to [SAMPLES] frames first, then each frame is
     * taken, written and dropped. [cancelled] stops it (null comes back).
     */
    fun fromVideo(ctx: Context, uri: Uri, fromMs: Long, toMs: Long, width: Int, fps: Int, speed: Float,
                  cancelled: () -> Boolean = { false }, progress: (Float) -> Unit = {}): ByteArray? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, uri)
            val vw = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val vh = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val (sw, sh) = if (rot == 90 || rot == 270) vh to vw else vw to vh
            val w = minOf(width, sw.coerceAtLeast(16)); val h = if (sw > 0) (w.toLong() * sh / sw).toInt().coerceAtLeast(16) else w
            val stepMs = 1000f / fps * speed
            val n = ((toMs - fromMs) / stepMs).toInt().coerceIn(1, MAX_FRAMES)
            fun frame(i: Int): Bitmap? {
                if (cancelled()) throw Stop()
                val t = ((fromMs + i * stepMs) * 1000).toLong()
                val b = r.getScaledFrameAtTime(t, MediaMetadataRetriever.OPTION_CLOSEST, w, h) ?: r.getFrameAtTime(t, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                return b?.let { fit(it, w, h) }
            }
            // colours from a few frames spread over the part
            val sampleIdx = if (n <= SAMPLES) (0 until n).toList() else (0 until SAMPLES).map { it * (n - 1) / (SAMPLES - 1) }.distinct()
            val hist = IntArray(4096)
            val px = IntArray(w * h)
            sampleIdx.forEachIndexed { k, i ->
                frame(i)?.let { b -> count(b, px, hist); b.recycle() }
                progress((k + 1f) / sampleIdx.size * .15f)
            }
            val (pal, map) = palette(hist)
            val out = ByteArrayOutputStream()
            header(out, w, h, pal)
            val idx = ByteArray(w * h)
            var wrote = 0
            for (i in 0 until n) {
                val b = frame(i) ?: continue
                try { writeFrame(out, b, map, delayAt(wrote, fps), px, idx) } finally { b.recycle() }
                wrote++
                progress(.15f + (i + 1f) / n * .85f)
            }
            if (wrote == 0) return null
            out.write(0x3B)
            out.toByteArray()
        } catch (e: Stop) { null } catch (e: Throwable) { null } finally { runCatching { r.release() } }
    }

    /** Frames for the palette. */
    private const val SAMPLES = 24

    /**
     * Delay of frame [i] in 1/100 s: GIF only knows whole hundredths, so 15 frames per second alternate 7 and 6
     * and play at the right speed on average.
     */
    fun delayAt(i: Int, fps: Int): Int = (Math.round((i + 1) * 100.0 / fps) - Math.round(i * 100.0 / fps)).toInt()

    /** Photos as a slide show, [secPerPhoto] seconds each; all fitted into the first photo's shape. */
    fun fromPhotos(ctx: Context, uris: List<Uri>, width: Int, secPerPhoto: Float,
                   cancelled: () -> Boolean = { false }, progress: (Float) -> Unit = {}): ByteArray? = runCatching {
        val list = uris.take(MAX_FRAMES)
        val first = decode(ctx, list.firstOrNull() ?: return null, width * 2) ?: return null
        val w = minOf(width, first.width); val h = (w.toLong() * first.height / first.width).toInt().coerceAtLeast(16)
        first.recycle()
        fun photo(u: Uri): Bitmap? { if (cancelled()) throw Stop(); return decode(ctx, u, width * 2)?.let { fit(it, w, h) } }
        // colours from all photos (one at a time), then each photo again to write it
        val hist = IntArray(4096); val px = IntArray(w * h)
        list.forEachIndexed { i, u -> photo(u)?.let { b -> count(b, px, hist); b.recycle() }; progress((i + 1f) / list.size * .4f) }
        val (pal, map) = palette(hist)
        val out = ByteArrayOutputStream()
        header(out, w, h, pal)
        val idx = ByteArray(w * h); var wrote = 0
        list.forEachIndexed { i, u ->
            photo(u)?.let { b -> try { writeFrame(out, b, map, (secPerPhoto * 100).toInt(), px, idx) } finally { b.recycle() }; wrote++ }
            progress(.4f + (i + 1f) / list.size * .6f)
        }
        if (wrote == 0) return null
        out.write(0x3B)
        out.toByteArray()
    }.getOrNull()

    /** Saves the GIF to Bilder/GIFs; returns its uri. */
    fun save(ctx: Context, bytes: ByteArray, name: String): Uri? {
        val uri = Gallery.insert(ctx, name, "image/gif", Environment.DIRECTORY_PICTURES + "/GIFs/", false) ?: return null
        return runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }; Gallery.publish(ctx, uri); uri }
            .getOrElse { runCatching { ctx.contentResolver.delete(uri, null, null) }; null }
    }

    /** About how big the GIF gets (for the hint under the settings). */
    fun estimate(frames: Int, w: Int, h: Int): Long = (frames.toLong() * w * h * 45 / 100).coerceAtLeast(1024)

    private fun decode(ctx: Context, uri: Uri, max: Int): Bitmap? = runCatching {
        val src = android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri)
        android.graphics.ImageDecoder.decodeBitmap(src) { d, info, _ ->
            val s = maxOf(info.size.width, info.size.height)
            if (s > max) d.setTargetSize(info.size.width * max / s, info.size.height * max / s)
            d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }.getOrNull()

    /** [b] centred into a w×h frame on black (and [b] recycled). */
    private fun fit(b: Bitmap, w: Int, h: Int): Bitmap {
        if (b.width == w && b.height == h && b.config == Bitmap.Config.ARGB_8888) return b
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out); c.drawColor(Color.BLACK)
        val s = minOf(w.toFloat() / b.width, h.toFloat() / b.height)
        val dw = (b.width * s).toInt(); val dh = (b.height * s).toInt()
        c.drawBitmap(b, null, Rect((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
        b.recycle()
        return out
    }

    /** Adds the colours of [f] (every third pixel, 4 bits per channel) to [hist]. */
    private fun count(f: Bitmap, px: IntArray, hist: IntArray) {
        val w = f.width; val h = f.height
        f.getPixels(px, 0, w, 0, 0, w, h)
        var i = 0
        while (i < w * h) { val c = px[i]; hist[((c shr 12) and 0xF00) or ((c shr 8) and 0xF0) or ((c shr 4) and 0xF)]++; i += 3 }
    }

    /** The 256 most used colours, and every 4-bit colour to its nearest palette entry. */
    private fun palette(hist: IntArray): Pair<IntArray, ByteArray> {
        val used = (0 until 4096).filter { hist[it] > 0 }.sortedByDescending { hist[it] }.take(256)
        val pal = IntArray(256)
        used.forEachIndexed { i, k -> pal[i] = (((k shr 8) and 0xF) * 17 shl 16) or (((k shr 4) and 0xF) * 17 shl 8) or ((k and 0xF) * 17) }
        val n = used.size.coerceAtLeast(1)
        val map = ByteArray(4096)
        for (k in 0 until 4096) {
            val r = ((k shr 8) and 0xF) * 17; val g = ((k shr 4) and 0xF) * 17; val b = (k and 0xF) * 17
            var best = 0; var bd = Int.MAX_VALUE
            for (p in 0 until n) {
                val dr = r - ((pal[p] shr 16) and 0xFF); val dg = g - ((pal[p] shr 8) and 0xFF); val db = b - (pal[p] and 0xFF)
                val d = 3 * dr * dr + 4 * dg * dg + 2 * db * db
                if (d < bd) { bd = d; best = p }
            }
            map[k] = best.toByte()
        }
        return pal to map
    }

    private fun header(out: OutputStream, w: Int, h: Int, pal: IntArray) {
        out.write("GIF89a".toByteArray())
        short(out, w); short(out, h)
        out.write(0xF7); out.write(0); out.write(0)
        for (c in pal) { out.write((c shr 16) and 0xFF); out.write((c shr 8) and 0xFF); out.write(c and 0xFF) }
        // loop for ever
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 0x0B)); out.write("NETSCAPE2.0".toByteArray()); out.write(byteArrayOf(3, 1, 0, 0, 0))
    }

    private fun writeFrame(out: OutputStream, f: Bitmap, map: ByteArray, delayCs: Int, px: IntArray, idx: ByteArray) {
        val w = f.width; val h = f.height
        f.getPixels(px, 0, w, 0, 0, w, h)
        for (i in 0 until w * h) { val c = px[i]; idx[i] = map[((c shr 12) and 0xF00) or ((c shr 8) and 0xF0) or ((c shr 4) and 0xF)] }
        out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, 0x04)); short(out, delayCs.coerceAtLeast(2)); out.write(0); out.write(0)
        out.write(0x2C); short(out, 0); short(out, 0); short(out, w); short(out, h); out.write(0)
        out.write(8)
        lzw(if (idx.size == w * h) idx else idx.copyOf(w * h), out)
    }

    /** All frames the same size; [delayCs] in 1/100 s. */
    fun encode(frames: List<Bitmap>, delayCs: Int, progress: (Float) -> Unit = {}): ByteArray {
        val w = frames[0].width; val h = frames[0].height
        val px = IntArray(w * h)
        val hist = IntArray(4096)
        frames.forEach { count(it, px, hist) }
        val (pal, map) = palette(hist)
        val out = ByteArrayOutputStream()
        header(out, w, h, pal)
        val idx = ByteArray(w * h)
        frames.forEachIndexed { fi, f -> writeFrame(out, f, map, delayCs, px, idx); progress((fi + 1f) / frames.size) }
        out.write(0x3B)
        return out.toByteArray()
    }

    private fun short(o: OutputStream, v: Int) { o.write(v and 0xFF); o.write((v shr 8) and 0xFF) }

    /** GIF LZW with 8-bit pixels (like the classic compress: clear code 256, end 257, up to 12-bit codes). */
    private fun lzw(data: ByteArray, o: OutputStream) {
        val clear = 256; val eoi = 257
        var bits = 9; var free = 258; var clearFlag = false
        val dict = HashMap<Int, Int>(8192)
        val block = ByteArray(255); var bl = 0
        var acc = 0L; var nacc = 0
        fun flushBlock() { if (bl > 0) { o.write(bl); o.write(block, 0, bl); bl = 0 } }
        fun put(b: Int) { block[bl++] = b.toByte(); if (bl == 255) flushBlock() }
        fun output(code: Int) {
            acc = acc or (code.toLong() shl nacc); nacc += bits
            while (nacc >= 8) { put((acc and 0xFF).toInt()); acc = acc ushr 8; nacc -= 8 }
            if (clearFlag) { bits = 9; clearFlag = false }
            else if (free > (1 shl bits) - 1 && bits < 12) bits++
        }
        output(clear)
        if (data.isEmpty()) { output(eoi); if (nacc > 0) put((acc and 0xFF).toInt()); flushBlock(); o.write(0); return }
        var ent = data[0].toInt() and 0xFF
        for (i in 1 until data.size) {
            val c = data[i].toInt() and 0xFF
            val key = (ent shl 8) or c
            val hit = dict[key]
            if (hit != null) { ent = hit; continue }
            output(ent); ent = c
            if (free < 4096) dict[key] = free++
            else { dict.clear(); free = 258; clearFlag = true; output(clear) }
        }
        output(ent); output(eoi)
        if (nacc > 0) put((acc and 0xFF).toInt())
        flushBlock(); o.write(0)
    }
}
