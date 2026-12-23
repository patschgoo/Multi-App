package com.multiapp.data.cut

import kotlin.math.max
import kotlin.math.min

/**
 * Takes writing off a photographed sheet (pick 19A, the signature for PDFs): what is clearly darker than the paper
 * round it stays, in its own colour, the paper and its shadows go. No Android in here, tested on the computer.
 */
object PaperInk {
    class Ink(val w: Int, val h: Int, val px: IntArray)

    /** [px] = the photo, [w] × [h]. Null when there is no writing on it. */
    fun lift(px: IntArray, w: Int, h: Int): Ink? {
        val light = FloatArray(px.size) { lum(px[it]) }
        val paper = paper(light, w, h)
        val m = Mask(w, h)
        for (i in px.indices) {
            // a pen line is at least a fifth darker than its paper; half as dark = fully there
            val dark = 1f - light[i] / max(1f, paper[i])
            m.a[i] = (((dark - .16f) / .26f).coerceIn(0f, 1f) * 255).toInt().toByte()
        }
        // dust goes; so does what runs along the edge (the table beside the sheet)
        val (id, parts) = MaskOps.regions(m, 90)
        val least = max(12, w * h / 25_000)
        val keep = parts.filter { it.area >= least && !((it.l == 0 || it.t == 0 || it.r == w || it.b == h) && (it.r - it.l > w * .9f || it.b - it.t > h * .9f)) }
        if (keep.isEmpty()) return null
        val ids = keep.map { it.id }.toHashSet()
        // the soft edge next to a kept line stays with it
        val near = BooleanArray(px.size)
        for (y in 0 until h) for (x in 0 until w) if (id[y * w + x] in ids)
            for (b in max(0, y - 2)..min(h - 1, y + 2)) for (a in max(0, x - 2)..min(w - 1, x + 2)) near[b * w + a] = true
        val g = 4
        val l = max(0, keep.minOf { it.l } - g); val t = max(0, keep.minOf { it.t } - g)
        val r = min(w, keep.maxOf { it.r } + g); val b = min(h, keep.maxOf { it.b } + g)
        // one colour for all of it: the middle of its darkest parts, or the paper shines through at the thin strokes
        var cr = 0L; var cg = 0L; var cb = 0L; var n = 0L
        for (i in px.indices) if (id[i] in ids && (m.a[i].toInt() and 255) > 220) { val c = px[i]; cr += c shr 16 and 255; cg += c shr 8 and 255; cb += c and 255; n++ }
        if (n == 0L) return null
        val c = ((cr / n * .8f).toInt() shl 16) or ((cg / n * .8f).toInt() shl 8) or (cb / n * .8f).toInt()
        val out = IntArray((r - l) * (b - t))
        for (y in t until b) for (x in l until r) { val i = y * w + x; if (near[i]) out[(y - t) * (r - l) + x - l] = ((m.a[i].toInt() and 255) shl 24) or c }
        return Ink(r - l, b - t, out)
    }

    private fun lum(c: Int) = .3f * (c shr 16 and 255) + .59f * (c shr 8 and 255) + .11f * (c and 255)

    /** How light the paper is at every point: the lightest quarter of each tile, evened out between the tiles. */
    private fun paper(v: FloatArray, w: Int, h: Int): FloatArray {
        val s = max(8, max(w, h) / 16); val cw = (w + s - 1) / s; val ch = (h + s - 1) / s
        val g = FloatArray(cw * ch)
        for (cy in 0 until ch) for (cx in 0 until cw) {
            val hist = IntArray(256); var n = 0
            for (y in cy * s until min(h, (cy + 1) * s)) for (x in cx * s until min(w, (cx + 1) * s)) { hist[v[y * w + x].toInt().coerceIn(0, 255)]++; n++ }
            var left = n / 4; var k = 255
            while (k > 0) { left -= hist[k]; if (left < 0) break; k-- }
            g[cy * cw + cx] = k.toFloat()
        }
        // a tile full of ink takes the light of its neighbours
        val f = FloatArray(g.size) { i -> val cx = i % cw; val cy = i / cw; var m = 0f
            for (y in max(0, cy - 1)..min(ch - 1, cy + 1)) for (x in max(0, cx - 1)..min(cw - 1, cx + 1)) m = max(m, g[y * cw + x])
            max(g[i], m * .82f) }
        return FloatArray(w * h) { i ->
            val fx = ((i % w + .5f) / s - .5f).coerceIn(0f, cw - 1f); val fy = ((i / w + .5f) / s - .5f).coerceIn(0f, ch - 1f)
            val x0 = fx.toInt(); val y0 = fy.toInt(); val x1 = min(cw - 1, x0 + 1); val y1 = min(ch - 1, y0 + 1); val a = fx - x0; val b = fy - y0
            (f[y0 * cw + x0] * (1 - a) + f[y0 * cw + x1] * a) * (1 - b) + (f[y1 * cw + x0] * (1 - a) + f[y1 * cw + x1] * a) * b
        }
    }
}
