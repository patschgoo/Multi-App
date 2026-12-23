package com.multiapp.data.cut

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The simple filling for small spots (pick 10B): a fitting place nearby is copied over the spot and its brightness and
 * colour are pulled to what is round the spot, so no border shows. Needs no model. Big areas go to [Cutter.fill].
 */
object Heal {
    /** Up to this side length (share of the picture's long side) a marked spot counts as small. */
    const val SMALL = .07f

    fun small(m: Mask, r: MaskOps.Region) = max(r.r - r.l, r.b - r.t) <= max(24f, max(m.w, m.h) * SMALL)

    /** Fills the pixels of [px] (w × h) where [m] is marked, only inside [r]. False when nothing nearby fits (the picture stays as it was). */
    fun fill(px: IntArray, m: Mask, r: MaskOps.Region): Boolean {
        val w = m.w; val h = m.h; val ring = 5
        val l = max(0, r.l - ring); val t = max(0, r.t - ring); val rr = min(w, r.r + ring); val b = min(h, r.b + ring)
        val bw = rr - l; val bh = b - t
        fun marked(x: Int, y: Int) = (m.a[y * w + x].toInt() and 0xFF) > 0
        // the known pixels round the spot, compared with the same places of every candidate
        val rim = ArrayList<Int>()
        val step = max(1, bw * bh / 3000)
        var c = 0
        for (y in t until b) for (x in l until rr) if (!marked(x, y) && c++ % step == 0) rim += y * w + x
        if (rim.size < 8) return false
        val reach = max(bw, bh) * 3 + 12
        var best = Long.MAX_VALUE; var bx = 0; var by = 0
        fun tryAt(dx: Int, dy: Int) {
            if (l + dx < 0 || t + dy < 0 || rr + dx > w || b + dy > h) return
            // the source may not touch any marked place
            if (dx > -bw && dx < bw && dy > -bh && dy < bh) return
            var s = (dx.toLong() * dx + dy.toLong() * dy) / 60
            for (i in rim) {
                val o = i + dy * w + dx
                if ((m.a[o].toInt() and 0xFF) > 0) return
                val p = px[i]; val q = px[o]
                val e = (p shr 16 and 255) - (q shr 16 and 255); val f = (p shr 8 and 255) - (q shr 8 and 255); val g = (p and 255) - (q and 255)
                s += e * e + f * f + g * g
                if (s >= best) return
            }
            best = s; bx = dx; by = dy
        }
        val grid = max(2, min(bw, bh) / 6)
        var dy = -reach
        while (dy <= reach) { var dx = -reach; while (dx <= reach) { tryAt(dx, dy); dx += grid }; dy += grid }
        if (best == Long.MAX_VALUE) return false
        val cx = bx; val cy = by
        for (yy in cy - grid..cy + grid) for (xx in cx - grid..cx + grid) tryAt(xx, yy)
        // the source must be free of marked places inside as well
        for (y in t until b) for (x in l until rr) if (marked(x, y) && marked(x + bx, y + by)) return false
        // difference picture: known at the rim, evened out over the spot
        val diff = Array(3) { FloatArray(bw * bh) }
        val hole = BooleanArray(bw * bh)
        val mean = FloatArray(3); var n = 0
        for (y in 0 until bh) for (x in 0 until bw) {
            val i = (t + y) * w + l + x
            hole[y * bw + x] = marked(l + x, t + y)
            if (!hole[y * bw + x]) {
                val o = i + by * w + bx
                for (k in 0..2) { val s = 16 - 8 * k; val v = ((px[i] shr s and 255) - (px[o] shr s and 255)).toFloat(); diff[k][y * bw + x] = v; mean[k] += v }
                n++
            }
        }
        for (d in 0..2) { val v = mean[d] / max(1, n); for (i in hole.indices) if (hole[i]) diff[d][i] = v }
        repeat(min(400, max(bw, bh) * 5)) { round ->
            for (d in diff) for (y in 0 until bh) for (x in 0 until bw) {
                if ((x + y + round) and 1 == 1 || !hole[y * bw + x]) continue
                val i = y * bw + x; var s = 0f; var k = 0
                if (x > 0) { s += d[i - 1]; k++ }; if (x < bw - 1) { s += d[i + 1]; k++ }
                if (y > 0) { s += d[i - bw]; k++ }; if (y < bh - 1) { s += d[i + bw]; k++ }
                d[i] = s / k
            }
        }
        // the copy reads outside the spot only, so it can be written straight into the picture
        for (y in 0 until bh) for (x in 0 until bw) if (hole[y * bw + x]) {
            val i = (t + y) * w + l + x; val o = i + by * w + bx
            var v = 0xFF shl 24
            for (k in 0..2) { val s = 16 - 8 * k; v = v or (((px[o] shr s and 255) + diff[k][y * bw + x]).roundToInt().coerceIn(0, 255) shl s) }
            px[i] = v
        }
        return true
    }
}
