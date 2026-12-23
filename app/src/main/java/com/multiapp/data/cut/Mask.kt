package com.multiapp.data.cut

import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.Inflater
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** What stays of a picture, one byte per pixel, row by row: 255 = stays, 0 = gone, between = see-through edge. */
class Mask(val w: Int, val h: Int, val a: ByteArray = ByteArray(w * h)) {
    init { require(a.size == w * h) }
    operator fun get(x: Int, y: Int) = a[y * w + x].toInt() and 0xFF
    fun copy() = Mask(w, h, a.copyOf())
    fun fill(v: Int) = apply { a.fill(v.toByte()) }
    /** share of the picture that stays, 0..1 */
    fun share(): Float { var s = 0L; for (v in a) s += v.toInt() and 0xFF; return (s / 255.0 / a.size).toFloat() }

    /** Small enough to keep many of them for „Rückgängig“ (most masks are large even areas). */
    fun pack(): ByteArray {
        val d = Deflater(Deflater.BEST_SPEED)
        d.setInput(a); d.finish()
        val out = ByteArrayOutputStream(a.size / 40 + 64); val buf = ByteArray(16_384)
        while (!d.finished()) out.write(buf, 0, d.deflate(buf))
        d.end()
        return out.toByteArray()
    }

    companion object {
        fun full(w: Int, h: Int) = Mask(w, h).fill(255)
        fun unpack(w: Int, h: Int, z: ByteArray): Mask {
            val i = Inflater(); i.setInput(z)
            val m = Mask(w, h); var o = 0
            while (o < m.a.size) { val n = i.inflate(m.a, o, m.a.size - o); if (n <= 0) break; o += n }
            i.end()
            require(o == m.a.size) { "Maske beschädigt" }
            return m
        }
    }
}

/** The seven tools' arithmetic (pick 4B) and the edges (7B). No Android in here, so it is tested on the computer. */
object MaskOps {
    private fun Byte.u() = toInt() and 0xFF

    // ---- Radieren and Ergänzen ----

    /**
     * One piece of a brush stroke from ([x0],[y0]) to ([x1],[y1]) with radius [r]; [hard] 0..1 is the full middle.
     * Going over the same place twice does not harden a soft edge.
     */
    fun brush(m: Mask, x0: Float, y0: Float, x1: Float, y1: Float, r: Float, hard: Float, erase: Boolean) {
        val inner = r * hard.coerceIn(0f, 1f)
        val soft = max(r - inner, 1f)
        val l = max(0, floor(min(x0, x1) - r - 1).toInt()); val rr = min(m.w - 1, ceil(max(x0, x1) + r + 1).toInt())
        val t = max(0, floor(min(y0, y1) - r - 1).toInt()); val b = min(m.h - 1, ceil(max(y0, y1) + r + 1).toInt())
        val dx = x1 - x0; val dy = y1 - y0; val len = dx * dx + dy * dy
        for (y in t..b) {
            var i = y * m.w + l
            for (x in l..rr) {
                val px = x + .5f - x0; val py = y + .5f - y0
                val k = if (len <= 0f) 0f else ((px * dx + py * dy) / len).coerceIn(0f, 1f)
                val ex = px - dx * k; val ey = py - dy * k
                val d = sqrt(ex * ex + ey * ey)
                if (d < inner + soft) {
                    val c = if (d <= inner) 1f else { val q = 1f - (d - inner) / soft; q * q * (3 - 2 * q) }
                    val v = (255 * c).roundToInt()
                    val old = m.a[i].u()
                    m.a[i] = (if (erase) min(old, 255 - v) else max(old, v)).toByte()
                }
                i++
            }
        }
    }

    // ---- Farbe and Zauber ----

    /** Difference of two colours, 0..~765, a little closer to what the eye sees than plain RGB. */
    private fun diff(a: Int, b: Int): Int {
        val r = (a shr 16 and 255) - (b shr 16 and 255); val g = (a shr 8 and 255) - (b shr 8 and 255); val bl = (a and 255) - (b and 255)
        val mean = ((a shr 16 and 255) + (b shr 16 and 255)) / 2
        return sqrt((((512 + mean) * r * r) shr 8).toDouble() + 4.0 * g * g + (((767 - mean) * bl * bl) shr 8)).toInt()
    }

    /** „Ähnlichkeit“ 0..100 as a colour difference. */
    fun tolerance(p: Int) = (6 + (p / 100f).pow(1.35f) * 330).roundToInt()

    /** Farbe: everything connected to ([x],[y]) with a similar colour in [px] goes. Returns how many pixels. */
    fun flood(px: IntArray, m: Mask, x: Int, y: Int, similar: Int): Int {
        val w = m.w; val h = m.h
        if (x !in 0 until w || y !in 0 until h) return 0
        // the colour under the finger: the middle of 3 × 3 pixels, so one odd pixel does not decide
        val near = buildList { for (yy in y - 1..y + 1) for (xx in x - 1..x + 1) if (xx in 0 until w && yy in 0 until h) add(px[yy * w + xx]) }
        val seed = (0xFF shl 24) or (near.map { it shr 16 and 255 }.sorted()[near.size / 2] shl 16) or
            (near.map { it shr 8 and 255 }.sorted()[near.size / 2] shl 8) or near.map { it and 255 }.sorted()[near.size / 2]
        val tol = tolerance(similar)
        val seen = BooleanArray(w * h)
        var stack = IntArray(4096); var n = 0
        fun push(i: Int) { if (!seen[i] && diff(px[i], seed) <= tol) { seen[i] = true; if (n == stack.size) stack = stack.copyOf(n * 2); stack[n++] = i } }
        seen[y * w + x] = true; stack[n++] = y * w + x
        var hits = 0
        while (n > 0) {
            val i = stack[--n]; val cx = i % w
            hits++; m.a[i] = 0
            if (cx > 0) push(i - 1); if (cx < w - 1) push(i + 1)
            if (i >= w) push(i - w); if (i < w * (h - 1)) push(i + w)
        }
        // half see-through where it stops, so the edge is not a staircase
        for (i in 0 until w * h) if (seen[i]) {
            val cx = i % w
            if (cx > 0 && !seen[i - 1]) half(m, i - 1); if (cx < w - 1 && !seen[i + 1]) half(m, i + 1)
            if (i >= w && !seen[i - w]) half(m, i - w); if (i < w * (h - 1) && !seen[i + w]) half(m, i + w)
        }
        return hits
    }

    private fun half(m: Mask, i: Int) { if (m.a[i].u() > 150) m.a[i] = 150.toByte() }

    /** The background colours one Zauber stroke has seen so far. */
    class Magic {
        internal val seen = IntArray(160); internal var n = 0; internal var at = 0
        internal fun add(c: Int) {
            for (i in 0 until n) if (diff(seen[i], c) < 9) return
            seen[at] = c; at = (at + 1) % seen.size; if (n < seen.size) n++
        }
    }

    /**
     * Zauber: removes, inside the brush at ([x],[y]), what looks like the colours under its middle, so it stops where the
     * picture changes. The middle itself always goes.
     */
    fun magic(px: IntArray, m: Mask, x: Float, y: Float, r: Float, s: Magic) {
        val w = m.w; val h = m.h
        val core = max(1.5f, r * .22f)
        val step = max(1, (core / 4).toInt())
        var yy = (y - core).toInt()
        while (yy <= y + core) {
            var xx = (x - core).toInt()
            while (xx <= x + core) {
                if (xx in 0 until w && yy in 0 until h && (xx - x) * (xx - x) + (yy - y) * (yy - y) <= core * core) s.add(px[yy * w + xx])
                xx += step
            }
            yy += step
        }
        val l = max(0, (x - r).toInt()); val rr = min(w - 1, (x + r).toInt()); val t = max(0, (y - r).toInt()); val b = min(h - 1, (y + r).toInt())
        if (l > rr || t > b) return
        val bw = rr - l + 1; val bh = b - t + 1
        val hit = BooleanArray(bw * bh)
        for (py in t..b) for (qx in l..rr) {
            val d2 = (qx - x) * (qx - x) + (py - y) * (py - y)
            if (d2 > r * r) continue
            val c = px[py * w + qx]
            hit[(py - t) * bw + qx - l] = d2 <= core * core || run { var ok = false; for (i in 0 until s.n) if (diff(s.seen[i], c) <= MAGIC_TOL) { ok = true; break }; ok }
        }
        // single leftover dots inside the removed part go too, single hits inside the subject do not count
        for (j in 0 until bh) for (i in 0 until bw) {
            var c = 0; var all = 0
            for (v in max(0, j - 2)..min(bh - 1, j + 2)) for (u in max(0, i - 2)..min(bw - 1, i + 2)) { all++; if (hit[v * bw + u]) c++ }
            val gx = l + i - x; val gy = t + j - y
            if (gx * gx + gy * gy > r * r) continue
            val k = c.toFloat() / all
            if (k > .5f) { val at = (t + j) * w + l + i; m.a[at] = min(m.a[at].u(), (255 * (1 - (k - .5f) * 4).coerceIn(0f, 1f)).toInt()).toByte() }
        }
    }
    private const val MAGIC_TOL = 46

    // ---- Lasso and Form ----

    enum class Form { KREIS, QUADRAT, HERZ, STERN, SECHSECK, FUENFECK }

    /** The outline of [f] with the middle ([cx],[cy]) and half its size [r], as x, y, x, y … */
    fun outline(f: Form, cx: Float, cy: Float, r: Float): FloatArray {
        fun poly(n: Int, start: Double, rad: (Int) -> Float = { r }) = FloatArray(n * 2) { i ->
            val a = start + 2 * PI * (i / 2) / n
            if (i % 2 == 0) cx + rad(i / 2) * cos(a).toFloat() else cy + rad(i / 2) * sin(a).toFloat()
        }
        return when (f) {
            Form.KREIS -> poly(120, 0.0)
            Form.QUADRAT -> floatArrayOf(cx - r, cy - r, cx + r, cy - r, cx + r, cy + r, cx - r, cy + r)
            Form.SECHSECK -> poly(6, 0.0)
            Form.FUENFECK -> poly(5, -PI / 2)
            Form.STERN -> poly(10, -PI / 2) { if (it % 2 == 0) r else r * .45f }
            Form.HERZ -> FloatArray(240) { i ->
                val t = 2 * PI * (i / 2) / 120
                if (i % 2 == 0) cx + r * (sin(t).pow(3)).toFloat()
                else cy - r * ((13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t)) / 16 + .08).toFloat()
            }
        }
    }

    /** How much of each pixel lies inside the closed line [p] (x, y, x, y …), with smooth edges. */
    fun polygon(w: Int, h: Int, p: FloatArray): Mask {
        val out = Mask(w, h); val n = p.size / 2
        if (n < 3) return out
        val sub = 4
        val cov = FloatArray(w + 1)
        val xs = FloatArray(n + 2)
        var top = Float.MAX_VALUE; var bottom = -Float.MAX_VALUE
        for (i in 0 until n) { top = min(top, p[2 * i + 1]); bottom = max(bottom, p[2 * i + 1]) }
        for (y in max(0, top.toInt())..min(h - 1, ceil(bottom).toInt())) {
            cov.fill(0f)
            for (s in 0 until sub) {
                val sy = y + (s + .5f) / sub
                var k = 0
                for (i in 0 until n) {
                    val j = (i + 1) % n
                    val y0 = p[2 * i + 1]; val y1 = p[2 * j + 1]
                    if ((y0 <= sy) != (y1 <= sy)) xs[k++] = p[2 * i] + (sy - y0) / (y1 - y0) * (p[2 * j] - p[2 * i])
                }
                java.util.Arrays.sort(xs, 0, k)
                var i = 0
                while (i + 1 < k) {
                    val a = xs[i].coerceIn(0f, w.toFloat()); val b = xs[i + 1].coerceIn(0f, w.toFloat())
                    if (b > a) {
                        val ia = a.toInt(); val ib = b.toInt()
                        if (ia == ib) cov[ia] += b - a
                        else { cov[ia] += ia + 1 - a; for (x in ia + 1 until ib) cov[x] += 1f; cov[ib] += b - ib }
                    }
                    i += 2
                }
            }
            for (x in 0 until w) out.a[y * w + x] = (cov[x] / sub * 255).roundToInt().coerceIn(0, 255).toByte()
        }
        return out
    }

    /** Removes what is outside [area] ([outside]) or inside it. */
    fun clip(m: Mask, area: Mask, outside: Boolean) {
        for (i in m.a.indices) { val c = area.a[i].u(); m.a[i] = min(m.a[i].u(), if (outside) c else 255 - c).toByte() }
    }

    /** Adds [b] to [m] (both stay), or takes it away again. */
    fun add(m: Mask, b: Mask) { for (i in m.a.indices) m.a[i] = max(m.a[i].u(), b.a[i].u()).toByte() }
    fun sub(m: Mask, b: Mask) { for (i in m.a.indices) m.a[i] = min(m.a[i].u(), 255 - b.a[i].u()).toByte() }

    // ---- areas ----

    /** left, top, right, bottom (exclusive) of what stays, or null when nothing does. */
    fun bounds(m: Mask, over: Int = 12): IntArray? {
        var l = m.w; var t = -1; var r = -1; var b = -1
        for (y in 0 until m.h) for (x in 0 until m.w) if (m.a[y * m.w + x].u() > over) {
            if (t < 0) t = y; b = y; if (x < l) l = x; if (x > r) r = x
        }
        return if (t < 0) null else intArrayOf(l, t, r + 1, b + 1)
    }

    class Region(val id: Int, val area: Int, val l: Int, val t: Int, val r: Int, val b: Int)

    /** Connected parts with a value over [over]; the array names the part of every pixel (0 = none). */
    fun regions(m: Mask, over: Int = 127): Pair<IntArray, List<Region>> {
        val w = m.w; val h = m.h
        val id = IntArray(w * h); val out = ArrayList<Region>()
        var q = IntArray(1024)
        for (s in id.indices) if (id[s] == 0 && m.a[s].u() > over) {
            val no = out.size + 1; var head = 0; var tail = 0
            id[s] = no; q[tail++] = s
            var l = w; var t = h; var r = 0; var b = 0
            while (head < tail) {
                val i = q[head++]; val x = i % w; val y = i / w
                l = min(l, x); r = max(r, x); t = min(t, y); b = max(b, y)
                fun go(j: Int) { if (id[j] == 0 && m.a[j].u() > over) { id[j] = no; if (tail == q.size) q = q.copyOf(tail * 2); q[tail++] = j } }
                if (x > 0) go(i - 1); if (x < w - 1) go(i + 1); if (y > 0) go(i - w); if (y < h - 1) go(i + w)
            }
            out += Region(no, tail, l, t, r + 1, b + 1)
        }
        return id to out
    }

    /** Small crumbs next to the subject go (the app's „small spikes“), and small holes in it close. */
    fun clean(m: Mask) {
        val least = max(40, m.a.size / 2500)
        val (id, parts) = regions(m, 40)
        val biggest = parts.maxOfOrNull { it.area } ?: return
        val drop = parts.filter { it.area < least && it.area < biggest }.map { it.id }.toHashSet()
        if (drop.isNotEmpty()) for (i in id.indices) if (id[i] in drop) m.a[i] = 0
        val inv = Mask(m.w, m.h, ByteArray(m.a.size) { (255 - m.a[it].u()).toByte() })
        val (hid, holes) = regions(inv, 40)
        val shut = holes.filter { it.area < least / 2 && it.l > 0 && it.t > 0 && it.r < m.w && it.b < m.h }.map { it.id }.toHashSet()
        if (shut.isNotEmpty()) for (i in hid.indices) if (hid[i] in shut) m.a[i] = 255.toByte()
    }

    fun resize(m: Mask, w: Int, h: Int): Mask {
        if (w == m.w && h == m.h) return m.copy()
        val out = Mask(w, h)
        val fx = m.w.toFloat() / w; val fy = m.h.toFloat() / h
        // much smaller: average of the area, else between the four neighbours
        if (fx > 2f || fy > 2f) {
            for (y in 0 until h) {
                val t = (y * fy).toInt(); val b = max(t + 1, min(m.h, ((y + 1) * fy).toInt()))
                for (x in 0 until w) {
                    val l = (x * fx).toInt(); val r = max(l + 1, min(m.w, ((x + 1) * fx).toInt()))
                    var s = 0; for (v in t until b) for (u in l until r) s += m.a[v * m.w + u].u()
                    out.a[y * w + x] = (s / ((b - t) * (r - l))).toByte()
                }
            }
            return out
        }
        for (y in 0 until h) {
            val sy = ((y + .5f) * fy - .5f).coerceIn(0f, m.h - 1f); val y0 = sy.toInt(); val y1 = min(y0 + 1, m.h - 1); val ky = sy - y0
            for (x in 0 until w) {
                val sx = ((x + .5f) * fx - .5f).coerceIn(0f, m.w - 1f); val x0 = sx.toInt(); val x1 = min(x0 + 1, m.w - 1); val kx = sx - x0
                val a = m.a[y0 * m.w + x0].u() * (1 - kx) + m.a[y0 * m.w + x1].u() * kx
                val b = m.a[y1 * m.w + x0].u() * (1 - kx) + m.a[y1 * m.w + x1].u() * kx
                out.a[y * w + x] = (a * (1 - ky) + b * ky).roundToInt().toByte()
            }
        }
        return out
    }

    // ---- edges (pick 7B) ----

    /**
     * The edge as chosen: [soft] 0..100, [grow] -100 (narrower) .. 100 (wider). Sizes follow the picture, so the same
     * setting looks the same on a small and a large one. A soft edge fades inwards: no strip of background comes back.
     */
    fun edges(m: Mask, soft: Int, grow: Int): Mask {
        val unit = max(m.w, m.h) / 1000f
        var out = m
        val g = grow / 100f * 14f * unit
        if (abs(g) > .2f) {
            val d = distance(m)
            out = Mask(m.w, m.h)
            for (i in d.indices) {
                val v = ((d[i] + g + .5f) * 255).coerceIn(0f, 255f).toInt()
                out.a[i] = (if (g < 0) min(m.a[i].u(), v) else max(m.a[i].u(), v)).toByte()
            }
        }
        val s = soft / 100f * 12f * unit
        if (s > .3f) {
            val b = blur(out, s)
            val r = Mask(m.w, m.h)
            for (i in b.a.indices) r.a[i] = min(out.a[i].u(), (b.a[i].u() * 2 - 255).coerceIn(0, 255)).toByte()
            return r
        }
        return if (out === m) m.copy() else out
    }

    /** Distance of every pixel to the edge in pixels, positive inside (exact, Felzenszwalb). */
    fun distance(m: Mask): FloatArray {
        val n = m.a.size
        fun one(inside: Boolean): FloatArray {
            val f = FloatArray(n) { if ((m.a[it].u() > 127) == inside) FAR else 0f }
            val len = max(m.w, m.h)
            val col = FloatArray(len); val res = FloatArray(len); val v = IntArray(len); val z = FloatArray(len + 1)
            for (x in 0 until m.w) { for (y in 0 until m.h) col[y] = f[y * m.w + x]; dt(col, m.h, res, v, z); for (y in 0 until m.h) f[y * m.w + x] = res[y] }
            for (y in 0 until m.h) { System.arraycopy(f, y * m.w, col, 0, m.w); dt(col, m.w, res, v, z); System.arraycopy(res, 0, f, y * m.w, m.w) }
            return f
        }
        val a = one(true); val b = one(false)
        for (i in 0 until n) a[i] = sqrt(a[i]) - sqrt(b[i]) + (if (a[i] > 0f) -.5f else .5f)
        return a
    }
    private const val FAR = 1e10f

    private fun dt(f: FloatArray, n: Int, d: FloatArray, v: IntArray, z: FloatArray) {
        var k = 0; v[0] = 0; z[0] = -FAR * 10; z[1] = FAR * 10
        for (q in 1 until n) {
            var s: Float
            while (true) {
                val p = v[k]
                s = ((f[q].toDouble() + q.toDouble() * q - (f[p].toDouble() + p.toDouble() * p)) / (2.0 * q - 2.0 * p)).toFloat()
                if (s <= z[k] && k > 0) k-- else break
            }
            if (s <= z[k]) { v[k] = q; z[k + 1] = FAR * 10; continue }
            k++; v[k] = q; z[k] = s; z[k + 1] = FAR * 10
        }
        k = 0
        for (q in 0 until n) { while (z[k + 1] < q) k++; val e = (q - v[k]).toFloat(); d[q] = e * e + f[v[k]] }
    }

    /** Soft blur (three box blurs), [s] about the radius in pixels. */
    fun blur(m: Mask, s: Float): Mask {
        val r = max(1, (s * .6f).roundToInt())
        var a = m.a.copyOf(); var b = ByteArray(a.size)
        repeat(3) { box(a, b, m.w, m.h, r, true); box(b, a, m.w, m.h, r, false) }
        return Mask(m.w, m.h, a)
    }

    private fun box(src: ByteArray, dst: ByteArray, w: Int, h: Int, r: Int, across: Boolean) {
        val lines = if (across) h else w; val n = if (across) w else h; val step = if (across) 1 else w
        val size = 2 * r + 1
        for (l in 0 until lines) {
            val o = if (across) l * w else l
            var s = 0
            for (i in -r..r) s += src[o + i.coerceIn(0, n - 1) * step].u()
            for (i in 0 until n) {
                dst[o + i * step] = ((s + r) / size).toByte()
                s += src[o + min(n - 1, i + r + 1) * step].u() - src[o + max(0, i - r) * step].u()
            }
        }
    }

    /**
     * „Farbsaum entfernen“: the see-through edge gets the colour of the subject next to it instead of the old
     * background's (green rim after a lawn). Changes [px] in place; the alpha of [px] is not used.
     */
    fun defringe(px: IntArray, m: Mask, strength: Float = 1f) {
        val w = m.w; val h = m.h
        val reach = max(2f, max(w, h) / 260f) * strength
        val d = distance(m)
        // the sure inside: far enough from the edge that no background shines through
        val sums = arrayOf(FloatArray(w * h), FloatArray(w * h), FloatArray(w * h), FloatArray(w * h))
        for (i in px.indices) if (d[i] > reach) { sums[0][i] = (px[i] shr 16 and 255).toFloat(); sums[1][i] = (px[i] shr 8 and 255).toFloat(); sums[2][i] = (px[i] and 255).toFloat(); sums[3][i] = 1f }
        val r = max(2, (reach * 1.6f).roundToInt())
        val tmp = FloatArray(w * h)
        for (s in sums) repeat(2) { boxF(s, tmp, w, h, r, true); boxF(tmp, s, w, h, r, false) }
        for (i in px.indices) {
            if (d[i] > reach || m.a[i].u() == 0 || sums[3][i] < 1e-4f) continue
            // close to the edge fully the inner colour, further in less and less
            val k = ((reach - d[i]) / reach * 1.5f).coerceIn(0f, 1f)
            fun mix(ch: Int, s: Int) = ((px[i] shr s and 255) * (1 - k) + sums[ch][i] / sums[3][i] * k).roundToInt().coerceIn(0, 255) shl s
            px[i] = (px[i] and (0xFF shl 24)) or mix(0, 16) or mix(1, 8) or mix(2, 0)
        }
    }

    private fun boxF(src: FloatArray, dst: FloatArray, w: Int, h: Int, r: Int, across: Boolean) {
        val lines = if (across) h else w; val n = if (across) w else h; val step = if (across) 1 else w
        for (l in 0 until lines) {
            val o = if (across) l * w else l
            var s = 0.0
            for (i in 0..min(r, n - 1)) s += src[o + i * step]
            for (i in 0 until n) {
                dst[o + i * step] = (s / (2 * r + 1)).toFloat()
                if (i + r + 1 < n) s += src[o + (i + r + 1) * step]
                if (i - r >= 0) s -= src[o + (i - r) * step]
            }
        }
    }
}
