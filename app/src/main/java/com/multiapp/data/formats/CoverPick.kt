package com.multiapp.data.formats

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Finds a good cover inside the pages of a comic, manga or webtoon chapter. Pure picture maths on small pixel copies,
 * so it runs (and is tested) without Android.
 *
 * - Note pages (scanlators' credits, "read at our site", Discord, QR codes) are recognised because the same picture
 *   shows up at the start or end of several chapters, or because they are flat black/white with lots of text.
 * - Webtoon chapters are one long strip cut into many files: the pieces are joined again ([Strip]) and split at the
 *   real white or black gaps into single pictures ([panels]); the biggest colourful one wins, wherever it is.
 * - Normal pages: the most cover-like page among the first ones; a double page uses its better half.
 */
object CoverPick {
    /** ARGB pixels, row by row. */
    class Px(val w: Int, val h: Int, val p: IntArray) {
        fun lum(x: Int, y: Int): Int { val c = p[y * w + x]; return ((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000 }
    }

    data class Rect(val x: Int, val y: Int, val w: Int, val h: Int)

    /**
     * How a part of a picture looks. All 0…1 except [colour] (0 grey … ~100 very colourful).
     * [skin]: share of skin-coloured pixels (people, faces). [lines]: how much the edges all run one way
     * (speed lines, big sound-effect lettering); a normal drawing has edges in every direction (~0.3).
     */
    data class Stats(val colour: Double, val flat: Double, val edge: Double, val binary: Double, val dark: Double,
                     val skin: Double = 0.0, val lines: Double = 0.3)

    /** Skin tones of drawn and photographed people: warm, light, not too colourful. */
    fun isSkin(r: Int, g: Int, b: Int): Boolean =
        r in 150..255 && g in 95..235 && b in 70..215 && r > g && g >= b - 6 && r - b in 25..125 && r - g in 8..75 && (r + g + b) / 3 > 115

    /** width all pages are scaled to before they are looked at */
    const val W = 96

    // ------------------------------------------------------------------------------------------ measuring

    fun stats(px: Px, r: Rect = Rect(0, 0, px.w, px.h)): Stats {
        val x1 = min(px.w, r.x + r.w); val y1 = min(px.h, r.y + r.h)
        var n = 0; var sRg = 0.0; var sYb = 0.0; var qRg = 0.0; var qYb = 0.0
        var edges = 0; var bin = 0; var dark = 0; var skin = 0
        // edge directions: horizontal, vertical, the two diagonals
        val dir = IntArray(4)
        var y = r.y
        while (y < y1) {
            var x = r.x
            while (x < x1) {
                val c = px.p[y * px.w + x]
                val R = c shr 16 and 255; val G = c shr 8 and 255; val B = c and 255
                val rg = (R - G).toDouble(); val yb = (R + G) / 2.0 - B
                sRg += rg; sYb += yb; qRg += rg * rg; qYb += yb * yb
                val l = (R * 299 + G * 587 + B * 114) / 1000
                if (l < 40 || l > 215) bin++
                if (l < 40) dark++
                if (isSkin(R, G, B)) skin++
                if (x + 1 < x1 && y + 1 < y1) {
                    val gx = px.lum(x + 1, y) - l; val gy = px.lum(x, y + 1) - l
                    if (abs(gx) + abs(gy) > 48) {
                        edges++
                        dir[when { abs(gx) > 2 * abs(gy) -> 0; abs(gy) > 2 * abs(gx) -> 1; (gx > 0) == (gy > 0) -> 2; else -> 3 }]++
                    }
                }
                n++
                x += 2
            }
            y += 2
        }
        if (n == 0) return Stats(0.0, 1.0, 0.0, 1.0, 0.0)
        val mRg = sRg / n; val mYb = sYb / n
        val colour = sqrt(max(0.0, qRg / n - mRg * mRg) + max(0.0, qYb / n - mYb * mYb)) + 0.3 * sqrt(mRg * mRg + mYb * mYb)
        // flat: share of 4×4 blocks that are empty white or black (backgrounds, gutters); smooth colour like a sky doesn't count
        var blocks = 0; var flat = 0
        var by = r.y
        while (by + 4 <= y1) {
            var bx = r.x
            while (bx + 4 <= x1) {
                var lo = 255; var hi = 0
                for (yy in by until by + 4) for (xx in bx until bx + 4) { val l = px.lum(xx, yy); if (l < lo) lo = l; if (l > hi) hi = l }
                if (hi - lo < 12 && (lo > 222 || hi < 34)) flat++
                blocks++
                bx += 4
            }
            by += 4
        }
        val lines = if (edges < 24) 0.3 else dir.max().toDouble() / edges
        return Stats(colour, if (blocks == 0) 1.0 else flat.toDouble() / blocks, edges.toDouble() / n, bin.toDouble() / n, dark.toDouble() / n,
            skin.toDouble() / n, lines)
    }

    /** Looks like text on a plain background (notes, ads, "read at …") rather than a drawing. */
    fun noteLike(s: Stats): Boolean =
        (s.flat > 0.6 && s.colour < 22) || (s.binary > 0.9 && s.colour < 14 && s.flat > 0.4) || (s.flat > 0.8 && s.colour < 40) ||
            (s.flat > 0.65 && s.dark > 0.6 && s.binary > 0.8)

    /** A drawing worth putting on a cover: colourful, detailed, not much empty space. */
    fun artLike(s: Stats): Boolean = s.colour > 30 && s.flat < 0.35 && s.edge > 0.04

    /** How good this part would look as a cover. Bigger is better; only compared with other parts. */
    fun score(s: Stats): Double {
        val filled = (1 - s.flat).coerceIn(0.0, 1.0)
        val detail = sqrt(s.edge.coerceIn(0.0, 0.15) + 0.01)
        val text = if (s.binary > 0.85 && s.colour < 14) 0.5 else 1.0
        // very loud colour (sound effects, explosions) no longer wins on colour alone
        val colour = min(s.colour, 70.0) + 8
        // people and faces make covers; a part that is mostly skin (a close-up of a hand) gets no extra
        val person = 1 + 3.5 * min(s.skin, 0.22) - if (s.skin > 0.6) 0.4 else 0.0
        // speed lines and big lettering: edges that all run one way
        val oneWay = if (s.lines > 0.5) max(0.4, 1 - (s.lines - 0.5) * 1.8) else 1.0
        return filled.pow(1.5) * colour * detail * text * person * oneWay
    }

    /** Difference hash of the whole picture (64 bits); near-equal pictures differ in only a few bits. */
    fun dhash(px: Px): Long {
        var h = 0L
        for (y in 0 until 8) for (x in 0 until 8) {
            val a = avg(px, x, y); val b = avg(px, x + 1, y)
            h = (h shl 1) or (if (a > b) 1L else 0L)
        }
        return h
    }

    private fun avg(px: Px, gx: Int, gy: Int): Int {
        val x0 = gx * px.w / 9; val x1 = max(x0 + 1, (gx + 1) * px.w / 9)
        val y0 = gy * px.h / 8; val y1 = max(y0 + 1, (gy + 1) * px.h / 8)
        var s = 0L; var n = 0
        val sx = max(1, (x1 - x0) / 6); val sy = max(1, (y1 - y0) / 6)
        var y = y0
        while (y < min(y1, px.h)) { var x = x0; while (x < min(x1, px.w)) { s += px.lum(x, y); n++; x += sx }; y += sy }
        return if (n == 0) 0 else (s / n).toInt()
    }

    fun same(a: Long, b: Long): Boolean = java.lang.Long.bitCount(a xor b) <= 6

    // ------------------------------------------------------------------------------------------ strips

    /** Webtoon chapters: pages much taller than wide (sizes as width to height). */
    fun isStrip(sizes: List<Pair<Int, Int>>): Boolean {
        if (sizes.isEmpty()) return false
        val r = sizes.map { it.second.toDouble() / max(1, it.first) }.sorted()
        return r[r.size / 2] > 1.75
    }

    /** One page of a joined strip: where it sits in the strip (all at width [W]). */
    data class Piece(val page: Int, val y: Int, val h: Int)

    /** Pages joined top to bottom, every one scaled to the same width. */
    class Strip(val px: Px, val pieces: List<Piece>) {
        companion object {
            fun join(pages: List<Pair<Int, Px>>): Strip {
                val w = pages.firstOrNull()?.second?.w ?: W
                val total = pages.sumOf { it.second.h }
                val out = IntArray(w * total)
                val pieces = ArrayList<Piece>()
                var y = 0
                for ((i, p) in pages) {
                    for (row in 0 until p.h) System.arraycopy(p.p, row * p.w, out, (y + row) * w, min(w, p.w))
                    pieces += Piece(i, y, p.h)
                    y += p.h
                }
                return Strip(Px(w, total, out), pieces)
            }
        }
    }

    /** Rows that are plain white or black (gaps between pictures); an even sky in a drawing doesn't count. */
    fun evenRows(px: Px): BooleanArray = BooleanArray(px.h) { y ->
        var lo = 255; var hi = 0; var x = 0
        while (x < px.w) { val l = px.lum(x, y); if (l < lo) lo = l; if (l > hi) hi = l; x += 2 }
        hi - lo < 16 && (lo > 215 || hi < 40)
    }

    /** Single pictures of a strip: runs of rows between even gaps, at least [minH] tall. Gaps under 4 rows don't split. */
    fun panels(px: Px, minH: Int = px.w * 35 / 100): List<IntRange> {
        val even = evenRows(px)
        val out = ArrayList<IntRange>()
        var start = -1; var gap = 0
        for (y in 0..px.h) {
            val e = y == px.h || even[y]
            if (!e) { if (start < 0) start = y; gap = 0 }
            else if (start >= 0) {
                gap++
                if (gap >= 4 || y == px.h) { val end = y - gap; if (end - start + 1 >= minH) out += start..end; start = -1; gap = 0 }
            }
        }
        return out
    }

    /** The best 2:3 window (width:height) inside rows [y0]…[y1] of [px]. [halves] limits a wide page to its left or right half. */
    fun bestWindow(px: Px, y0: Int, y1: Int, halves: Boolean = false): Pair<Rect, Double> {
        val bandH = y1 - y0 + 1
        var best = Rect(0, y0, px.w, bandH); var bestS = -1.0
        if (bandH >= px.w * 3 / 2) {
            val h = px.w * 3 / 2
            val step = max(2, px.w / 8)
            var y = y0
            while (true) {
                val yy = min(y, y1 + 1 - h)
                val r = Rect(0, yy, px.w, h)
                val s = score(stats(px, r))
                if (s > bestS) { bestS = s; best = r }
                if (yy >= y1 + 1 - h) break
                y += step
            }
        } else {
            val w = min(px.w, max(4, bandH * 2 / 3))
            val xs = if (halves) listOf(0, px.w - w) else (0..(px.w - w) step max(2, px.w / 12)).toList() + (px.w - w)
            for (x in xs.distinct()) {
                val r = Rect(x, y0, w, bandH)
                val s = score(stats(px, r))
                if (s > bestS) { bestS = s; best = r }
            }
        }
        return best to bestS
    }

    /** A place for the cover: in strip or page coordinates (at width [W]) and how good it is. */
    data class Pick(val rect: Rect, val score: Double)

    /** The best picture of a joined strip. Big pictures count more than small ones. */
    fun pickInStrip(px: Px): Pick? {
        val ps = panels(px)
        val cands = (ps.ifEmpty { listOf(0 until px.h) }).map { r ->
            val (rect, s) = bestWindow(px, r.first, r.last)
            val size = min(1.0, (r.last - r.first + 1).toDouble() / (px.w * 1.5)).pow(0.75)
            Pick(rect, s * size)
        }
        return cands.maxByOrNull { it.score }
    }

    /** The best part of a single page; a double page (wider than tall) only uses one half. */
    fun pickInPage(px: Px): Pick {
        val wide = px.w > px.h * 115 / 100
        val (r, s) = bestWindow(px, 0, px.h - 1, halves = wide)
        return Pick(r, s)
    }

    /**
     * Which pages of a chapter are notes. [hashes] are the pages' [dhash]es, [known] note hashes seen before,
     * [stats] each page's look. Only the first 4 and last 3 pages can be notes. A repeated page that is clearly a
     * drawing (e.g. the series' title page in every chapter) is kept.
     */
    fun notes(hashes: List<Long>, stats: List<Stats>, known: (Long) -> Boolean, total: Int = hashes.size): Set<Int> {
        val out = HashSet<Int>()
        for (i in hashes.indices) {
            val edge = i < 4 || i >= total - 3
            if (!edge) continue
            val s = stats[i]
            if (noteLike(s) || (known(hashes[i]) && !artLike(s))) out += i
        }
        // b/w manga pages can look like notes; if nearly everything counts as a note, only trust repeats
        if (out.size >= hashes.size - 1 && hashes.size > 2) return hashes.indices.filter { known(hashes[it]) && !artLike(stats[it]) }.toSet()
        return out
    }
}
