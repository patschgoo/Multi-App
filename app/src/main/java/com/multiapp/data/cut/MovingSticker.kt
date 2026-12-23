package com.multiapp.data.cut

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A short clip as a moving sticker (pick 14A+B): 512 × 512 WebP, under WhatsApp's 500 kB and 10 seconds. */
object MovingSticker {
    private class Stop : RuntimeException()

    /** Pictures per second: longer clips get fewer, or they would not fit. */
    fun fps(ms: Long) = when { ms <= 3500 -> 12; ms <= 6500 -> 9; else -> 6 }

    /**
     * [place] 0..1 = where the square sits along the longer side; [cut] = without the background, the subject fills the
     * sticker. Null when stopped or not readable. Background thread.
     */
    fun make(ctx: Context, uri: Uri, from: Long, to: Long, cut: Boolean, place: Float, stop: () -> Boolean, progress: (Float) -> Unit): ByteArray? {
        val r = MediaMetadataRetriever()
        val pics = ArrayList<Bitmap>()
        try {
            r.setDataSource(ctx, uri)
            val ms = (to - from).coerceIn(200, Stickers.MOVING_MS.toLong()); val fps = fps(ms); val step = 1000 / fps
            val n = (ms / step).toInt().coerceAtLeast(2)
            val raw = ArrayList<Bitmap>(); val box = intArrayOf(Int.MAX_VALUE, Int.MAX_VALUE, 0, 0)
            for (i in 0 until n) {
                if (stop()) throw Stop()
                val b = r.getScaledFrameAtTime((from + i * step) * 1000, MediaMetadataRetriever.OPTION_CLOSEST, 720, 720) ?: continue
                if (!cut) { pics += square(b, place); b.recycle() }
                else {
                    val f = if (b.config == Bitmap.Config.ARGB_8888) b else b.copy(Bitmap.Config.ARGB_8888, false)
                    val m = Cutter.subject(ctx, f).also { MaskOps.clean(it) }
                    MaskOps.bounds(m, 60)?.let { box[0] = min(box[0], it[0]); box[1] = min(box[1], it[1]); box[2] = max(box[2], it[2]); box[3] = max(box[3], it[3]) }
                    raw += CutBitmaps.cut(f, MaskOps.edges(m, 15, 0)); f.recycle()
                }
                progress((i + 1f) / n * if (cut) .7f else .6f)
            }
            if (cut) {
                if (box[2] <= box[0]) return null
                // one square for all pictures, so the subject moves in it as it did in the clip
                val side = Stickers.SIDE; val air = 14f; val k = min((side - 2 * air) / (box[2] - box[0]), (side - 2 * air) / (box[3] - box[1]))
                raw.forEach { b ->
                    if (stop()) throw Stop()
                    val o = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
                    val dx = side / 2f - (box[0] + box[2]) / 2f * k; val dy = side / 2f - (box[1] + box[3]) / 2f * k
                    Canvas(o).drawBitmap(b, null, RectF(dx, dy, dx + b.width * k, dy + b.height * k), Paint(Paint.FILTER_BITMAP_FLAG))
                    b.recycle(); pics += StickerArt.around(o, 6f, -1, 0f)
                }
                progress(.8f)
            }
            if (pics.size < 2) return null
            return pack(pics, step, stop)
        } catch (e: Stop) { return null } catch (e: Exception) { return null } finally { runCatching { r.release() }; pics.forEach { it.recycle() } }
    }

    /** The best quality that stays under the limit; when even a low one is too big, every other picture goes. */
    private fun pack(pics: List<Bitmap>, step: Int, stop: () -> Boolean): ByteArray? {
        var every = 1
        while (every <= 4) {
            val some = pics.filterIndexed { i, _ -> i % every == 0 }
            var q = 78
            while (q >= 18) {
                if (stop()) throw Stop()
                val out = WebpAnim.join(Stickers.SIDE, Stickers.SIDE, some.map { WebpAnim.Frame(Stickers.webpAt(it, q), step * every) })
                if (out.size <= Stickers.MOVING_MAX) return out
                q -= if (out.size > Stickers.MOVING_MAX * 1.8f) 25 else 12
            }
            every *= 2
        }
        return null
    }

    /** A square of [b] with round corners. */
    private fun square(b: Bitmap, place: Float): Bitmap {
        val side = Stickers.SIDE; val s = min(b.width, b.height)
        val x = ((b.width - s) * place).roundToInt(); val y = ((b.height - s) * place).roundToInt()
        val o = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        Canvas(o).apply {
            clipPath(Path().apply { addRoundRect(RectF(0f, 0f, side.toFloat(), side.toFloat()), 44f, 44f, Path.Direction.CW) })
            drawBitmap(b, android.graphics.Rect(x, y, x + s, y + s), RectF(0f, 0f, side.toFloat(), side.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return o
    }
}
