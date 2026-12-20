package com.multiapp.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface

/** More picture tools (picked 13A, offline): text/watermark, pixelate areas, two pictures side by side. */
object ImageExtras {
    /** 0..8 = 3×3 grid (top left … bottom right), 9 = repeated over the whole picture. */
    const val TILE = 9

    class Mark(val text: String, val pos: Int = 8, val sizePct: Float = 5f, val white: Boolean = true, val alpha: Float = .7f, val shadow: Boolean = true)

    private fun mutable(bm: Bitmap): Bitmap = if (bm.isMutable && bm.config == Bitmap.Config.ARGB_8888) bm
    else bm.copy(Bitmap.Config.ARGB_8888, true).also { if (it !== bm) bm.recycle() }

    /** Writes [m] onto the picture (returns a new or the same, now mutable, bitmap). */
    fun text(src: Bitmap, m: Mark): Bitmap {
        val bm = mutable(src)
        val t = m.text.trim()
        if (t.isEmpty()) return bm
        val c = Canvas(bm)
        val side = maxOf(bm.width, bm.height)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (m.white) Color.WHITE else Color.BLACK
            alpha = (m.alpha * 255).toInt().coerceIn(10, 255)
            textSize = side * m.sizePct / 100f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            if (m.shadow) setShadowLayer(textSize / 12f, 0f, textSize / 20f, if (m.white) 0x99000000.toInt() else 0x66FFFFFF)
        }
        val w = p.measureText(t)
        val fm = p.fontMetrics
        val h = fm.descent - fm.ascent
        val pad = side * .025f
        if (m.pos == TILE) {
            c.save()
            c.rotate(-30f, bm.width / 2f, bm.height / 2f)
            val stepX = w + p.textSize * 2; val stepY = h * 3
            var y = -bm.height.toFloat()
            var row = 0
            while (y < bm.height * 2f) {
                var x = -bm.width.toFloat() + (row % 2) * stepX / 2
                while (x < bm.width * 2f) { c.drawText(t, x, y, p); x += stepX }
                y += stepY; row++
            }
            c.restore()
            return bm
        }
        val col = m.pos % 3; val row = m.pos / 3
        val x = when (col) { 0 -> pad; 1 -> (bm.width - w) / 2; else -> bm.width - pad - w }
        val top = when (row) { 0 -> pad; 1 -> (bm.height - h) / 2; else -> bm.height - pad - h }
        c.drawText(t, x, top - fm.ascent, p)
        return bm
    }

    /** Areas as fractions (left, top, right, bottom); [blockPct] = size of one block in % of the longer side. */
    fun pixelate(src: Bitmap, areas: List<FloatArray>, blockPct: Float): Bitmap {
        val bm = mutable(src)
        if (areas.isEmpty()) return bm
        val block = (maxOf(bm.width, bm.height) * blockPct / 100f).toInt().coerceAtLeast(4)
        val c = Canvas(bm)
        val paint = Paint().apply { isFilterBitmap = false }
        areas.forEach { a ->
            val l = (a[0] * bm.width).toInt().coerceIn(0, bm.width - 1)
            val t = (a[1] * bm.height).toInt().coerceIn(0, bm.height - 1)
            val r = (a[2] * bm.width).toInt().coerceIn(l + 1, bm.width)
            val b = (a[3] * bm.height).toInt().coerceIn(t + 1, bm.height)
            val part = Bitmap.createBitmap(bm, l, t, r - l, b - t)
            val small = Bitmap.createScaledBitmap(part, ((r - l) / block).coerceAtLeast(1), ((b - t) / block).coerceAtLeast(1), true)
            c.drawBitmap(small, Rect(0, 0, small.width, small.height), Rect(l, t, r, b), paint)
            small.recycle(); if (part !== bm) part.recycle()
        }
        return bm
    }

    /** Both pictures in one: same height side by side, or same width one under the other. */
    fun combine(a: Bitmap, b: Bitmap, vertical: Boolean, gapPct: Float, white: Boolean, maxSide: Int = 4096): Bitmap {
        val (wa, ha, wb, hb) = if (!vertical) {
            val h = minOf(maxOf(a.height, b.height), maxSide)
            listOf(a.width * h / a.height, h, b.width * h / b.height, h)
        } else {
            val w = minOf(maxOf(a.width, b.width), maxSide)
            listOf(w, a.height * w / a.width, w, b.height * w / b.width)
        }
        val gap = (maxOf(wa + wb, ha + hb) * gapPct / 100f).toInt()
        val outW = if (vertical) wa + 2 * gap else wa + wb + 3 * gap
        val outH = if (vertical) ha + hb + 3 * gap else ha + 2 * gap
        var k = 1f
        if (maxOf(outW, outH) > maxSide) k = maxSide.toFloat() / maxOf(outW, outH)
        val out = Bitmap.createBitmap((outW * k).toInt().coerceAtLeast(1), (outH * k).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(if (white) Color.WHITE else Color.BLACK)
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val g = gap * k
        if (!vertical) {
            c.drawBitmap(a, null, RectF(g, g, g + wa * k, g + ha * k), p)
            c.drawBitmap(b, null, RectF(2 * g + wa * k, g, 2 * g + (wa + wb) * k, g + hb * k), p)
        } else {
            c.drawBitmap(a, null, RectF(g, g, g + wa * k, g + ha * k), p)
            c.drawBitmap(b, null, RectF(g, 2 * g + ha * k, g + wb * k, 2 * g + (ha + hb) * k), p)
        }
        return out
    }
}
