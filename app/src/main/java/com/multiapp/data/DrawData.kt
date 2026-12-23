package com.multiapp.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Drawing in notes (features 9A „Zeichnung“ note, 9B draw on a note photo). Points are kept relative to the width
 * of the drawing area (x and y both divided by the width), so a drawing looks the same on every screen and can be
 * edited again later. Pure android.graphics, so the screen and the saved picture use the same drawing code.
 */
object DrawData {
    enum class Tool(val key: Int, val label: String) {
        PEN(0, "Stift"), MARKER(1, "Marker"), ERASER(2, "Radierer"), CIRCLE(3, "Kreis"), ARROW(4, "Pfeil"), TEXT(5, "Text"), STICKER(6, "Sticker");
        companion object { fun of(k: Int) = entries.firstOrNull { it.key == k } ?: PEN }
    }

    /**
     * [w] = line width relative to the width of the area (for [Tool.TEXT] the letter height); [pts] = x0, y0, x1, y1 …
     * relative to the width; [text] only for [Tool.TEXT] (written at the first point, photo editor „Markieren“).
     * [Tool.STICKER]: [pts] = its middle, [w] = its side, [text] = the picture itself ([packSticker]), so the drawing
     * stays whole when the sticker is deleted or the drawing moves to another phone.
     */
    data class Stroke(val tool: Tool, val color: Int, val w: Float, val pts: FloatArray, val text: String? = null)

    /** a drawing: its strokes, the height relative to the width, and the paper colour */
    data class Drawing(val strokes: List<Stroke>, val ratio: Float = 4f / 3f, val paper: Int = 0xFFFFFFFF.toInt())

    /** The 8 colours of the drawing tools. */
    val Colors = listOf(0xFF1A1B21, 0xFFD32F2F, 0xFFF57C00, 0xFFFBC02D, 0xFF388E3C, 0xFF1976D2, 0xFF7B1FA2, 0xFFFFFFFF).map { it.toInt() }

    fun toJson(d: Drawing): String = JSONObject().put("v", 1).put("r", d.ratio.toDouble()).put("bg", d.paper)
        .put("s", JSONArray().apply {
            d.strokes.forEach { s ->
                put(JSONObject().put("t", s.tool.key).put("c", s.color).put("w", s.w.toDouble())
                    .put("p", JSONArray().apply { s.pts.forEach { put(Math.round(it * 10000) / 10000.0) } })
                    .apply { if (s.text != null) put("x", s.text) })
            }
        }).toString()

    fun fromJson(text: String?): Drawing {
        val o = runCatching { JSONObject(text ?: "") }.getOrNull() ?: return Drawing(emptyList())
        val arr = o.optJSONArray("s") ?: JSONArray()
        val list = (0 until arr.length()).mapNotNull { i ->
            val s = arr.optJSONObject(i) ?: return@mapNotNull null
            val p = s.optJSONArray("p") ?: return@mapNotNull null
            Stroke(Tool.of(s.optInt("t")), s.optInt("c", Colors[0]), s.optDouble("w", .01).toFloat(), FloatArray(p.length()) { p.optDouble(it).toFloat() },
                s.optString("x", "").takeIf { it.isNotEmpty() })
        }
        return Drawing(list, o.optDouble("r", 4.0 / 3.0).toFloat().coerceIn(.2f, 5f), o.optInt("bg", 0xFFFFFFFF.toInt()))
    }

    /** Draws [strokes] onto [c]; [width] = the width of the area in pixels. The eraser removes whole strokes (see [erase]). */
    fun paint(c: Canvas, strokes: List<Stroke>, width: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        strokes.forEach { s ->
            if (s.pts.size < 2 || s.tool == Tool.ERASER) return@forEach
            p.color = s.color
            p.strokeWidth = (s.w * width).coerceAtLeast(1f)
            p.alpha = if (s.tool == Tool.MARKER) 100 else 255
            val n = s.pts.size / 2
            fun x(i: Int) = s.pts[i * 2] * width
            fun y(i: Int) = s.pts[i * 2 + 1] * width
            when (s.tool) {
                Tool.TEXT -> drawText(c, s, width)
                Tool.STICKER -> stickerOf(s.text)?.let { b -> val r = s.w * width / 2; c.drawBitmap(b, null, RectF(x(0) - r, y(0) - r, x(0) + r, y(0) + r), Paint(Paint.FILTER_BITMAP_FLAG)) }
                Tool.CIRCLE -> {
                    val r = RectF(minOf(x(0), x(n - 1)), minOf(y(0), y(n - 1)), maxOf(x(0), x(n - 1)), maxOf(y(0), y(n - 1)))
                    c.drawOval(r, p)
                }
                Tool.ARROW -> {
                    val x0 = x(0); val y0 = y(0); val x1 = x(n - 1); val y1 = y(n - 1)
                    c.drawLine(x0, y0, x1, y1, p)
                    val a = atan2((y1 - y0).toDouble(), (x1 - x0).toDouble())
                    val head = (p.strokeWidth * 4f).coerceAtLeast(18f)
                    for (d in listOf(-0.5, 0.5)) {
                        c.drawLine(x1, y1, (x1 - head * cos(a + d)).toFloat(), (y1 - head * sin(a + d)).toFloat(), p)
                    }
                }
                else -> {
                    if (n == 1) { c.drawPoint(x(0), y(0), p); return@forEach }
                    val path = Path().apply {
                        moveTo(x(0), y(0))
                        for (i in 1 until n) {
                            // smooth: a curve through the middle points
                            val mx = (x(i - 1) + x(i)) / 2f; val my = (y(i - 1) + y(i)) / 2f
                            quadTo(x(i - 1), y(i - 1), mx, my)
                        }
                        lineTo(x(n - 1), y(n - 1))
                    }
                    c.drawPath(path, p)
                }
            }
        }
    }

    private val stickers = android.util.LruCache<String, Bitmap>(16)
    private fun stickerOf(t: String?): Bitmap? {
        t ?: return null
        stickers.get(t)?.let { return it }
        val b = runCatching { android.util.Base64.decode(t, android.util.Base64.NO_WRAP).let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) } }.getOrNull() ?: return null
        stickers.put(t, b)
        return b
    }

    /** The sticker file [f] small enough to lie inside a drawing (320 px, about 20 KB). Not on the main thread. */
    fun packSticker(f: java.io.File): String? = runCatching {
        val b = android.graphics.BitmapFactory.decodeFile(f.path) ?: return null
        val out = java.io.ByteArrayOutputStream()
        @Suppress("DEPRECATION")
        Bitmap.createScaledBitmap(b, 320, 320, true).compress(Bitmap.CompressFormat.WEBP, 85, out)
        android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
    }.getOrNull()

    /** The topmost sticker at (x, y), relative to the width; -1 = none. */
    fun stickerAt(strokes: List<Stroke>, x: Float, y: Float): Int = strokes.indexOfLast { s ->
        s.tool == Tool.STICKER && s.pts.size >= 2 && kotlin.math.abs(s.pts[0] - x) <= s.w / 2 && kotlin.math.abs(s.pts[1] - y) <= s.w / 2
    }

    /** A text mark: the letters in its colour with a thin light or dark rim, so it reads on any photo. */
    private fun drawText(c: Canvas, s: Stroke, width: Float) {
        val t = s.text?.takeIf { it.isNotBlank() } ?: return
        val size = (s.w * width).coerceAtLeast(8f)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = s.color; textSize = size; typeface = android.graphics.Typeface.DEFAULT_BOLD; style = Paint.Style.FILL
        }
        val lum = (android.graphics.Color.red(s.color) * 299 + android.graphics.Color.green(s.color) * 587 + android.graphics.Color.blue(s.color) * 114) / 1000
        val rim = Paint(fill).apply {
            color = if (lum > 140) 0xFF000000.toInt() else 0xFFFFFFFF.toInt(); style = Paint.Style.STROKE
            strokeWidth = size / 7f; strokeJoin = Paint.Join.ROUND
        }
        var y = s.pts[1] * width
        t.lines().forEach { line ->
            c.drawText(line, s.pts[0] * width, y, rim)
            c.drawText(line, s.pts[0] * width, y, fill)
            y += size * 1.2f
        }
    }

    /** The strokes without those that pass near (x, y) (relative to the width). */
    fun erase(strokes: List<Stroke>, x: Float, y: Float, radius: Float = .025f): List<Stroke> = strokes.filterNot { s ->
        val n = s.pts.size / 2
        when (s.tool) {
            Tool.STICKER -> stickerAt(listOf(s), x, y) == 0
            Tool.TEXT -> n >= 1 && x >= s.pts[0] - radius && x <= s.pts[0] + s.w * .6f * (s.text?.lines()?.maxOfOrNull { it.length } ?: 1) + radius &&
                y <= s.pts[1] + radius + s.w * ((s.text?.lines()?.size ?: 1) - 1) * 1.2f && y >= s.pts[1] - s.w - radius
            Tool.CIRCLE, Tool.ARROW -> n >= 2 && near(s.pts[0], s.pts[1], s.pts[(n - 1) * 2], s.pts[(n - 1) * 2 + 1], x, y, radius + s.w)
            else -> (0 until n).any { i -> hypot(s.pts[i * 2] - x, s.pts[i * 2 + 1] - y) < radius + s.w }
        }
    }

    private fun near(ax: Float, ay: Float, bx: Float, by: Float, x: Float, y: Float, r: Float): Boolean {
        val dx = bx - ax; val dy = by - ay
        val len = dx * dx + dy * dy
        val t = if (len == 0f) 0f else (((x - ax) * dx + (y - ay) * dy) / len).coerceIn(0f, 1f)
        return hypot(ax + t * dx - x, ay + t * dy - y) < r
    }

    /** A picture of a drawing (for the note card and sharing), [px] wide. */
    fun render(d: Drawing, px: Int = 1200): Bitmap {
        val h = (px * d.ratio).toInt().coerceAtLeast(1)
        val b = Bitmap.createBitmap(px, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(d.paper)
        paint(c, d.strokes, px.toFloat())
        return b
    }

    /** [photo] with the strokes drawn on it (9B). The strokes are relative to the photo's width. */
    fun onPhoto(photo: Bitmap, strokes: List<Stroke>): Bitmap {
        val b = if (photo.hasAlpha()) Bitmap.createBitmap(photo.width, photo.height, Bitmap.Config.ARGB_8888).also { Canvas(it).apply { drawColor(-1); drawBitmap(photo, 0f, 0f, null) } }
            else photo.copy(Bitmap.Config.ARGB_8888, true)
        paint(Canvas(b), strokes, b.width.toFloat())
        return b
    }
}
