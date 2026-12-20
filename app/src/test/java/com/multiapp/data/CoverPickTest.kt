package com.multiapp.data

import com.multiapp.data.formats.CoverPick
import com.multiapp.data.formats.CoverPick.Px
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Cover finding on drawn test pages: note pages, colourful drawings, webtoon strips cut into pieces. */
class CoverPickTest {
    private val W = CoverPick.W
    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    private fun fill(w: Int, h: Int, c: Int) = Px(w, h, IntArray(w * h) { c })

    /** "Read at our site": white page, black band on top, a few rows of black letters. */
    private fun note(h: Int = 140, black: Boolean = false): Px {
        val bg = if (black) rgb(0, 0, 0) else rgb(255, 255, 255); val ink = if (black) rgb(255, 255, 255) else rgb(0, 0, 0)
        val p = fill(W, h, bg)
        for (y in 0 until h / 6) for (x in 0 until W) p.p[y * W + x] = rgb(17, 17, 17)
        val r = Random(3)
        for (line in 0 until 6) {
            val y0 = h / 3 + line * 9
            var x = 6
            while (x < W - 8) {
                val len = r.nextInt(2, 6)
                for (yy in y0 until y0 + 5) for (xx in x until minOf(W, x + len)) p.p[yy * W + xx] = ink
                x += len + 1 + r.nextInt(0, 3)
            }
        }
        return p
    }

    /** A colourful drawing: soft colour gradient with outlined circles. */
    private fun art(w: Int, h: Int, seed: Int): Px {
        val r = Random(seed)
        val c1 = IntArray(3) { r.nextInt(40, 220) }; val c2 = IntArray(3) { r.nextInt(40, 220) }
        val p = IntArray(w * h) { i -> val t = (i / w).toDouble() / h; rgb((c1[0] * (1 - t) + c2[0] * t).toInt(), (c1[1] * (1 - t) + c2[1] * t).toInt(), (c1[2] * (1 - t) + c2[2] * t).toInt()) }
        repeat(w * h / 600 + 6) {
            val cx = r.nextInt(w); val cy = r.nextInt(h); val rad = r.nextInt(3, maxOf(4, w / 6)); val col = rgb(r.nextInt(256), r.nextInt(256), r.nextInt(256))
            for (y in maxOf(0, cy - rad - 1) until minOf(h, cy + rad + 2)) for (x in maxOf(0, cx - rad - 1) until minOf(w, cx + rad + 2)) {
                val d = Math.hypot((x - cx).toDouble(), (y - cy).toDouble())
                if (d <= rad) p[y * w + x] = if (d > rad - 1.2) rgb(0, 0, 0) else col
            }
        }
        return Px(w, h, p)
    }

    private fun paste(dst: Px, src: Px, x0: Int, y0: Int) {
        for (y in 0 until src.h) for (x in 0 until src.w) if (y + y0 in 0 until dst.h && x + x0 in 0 until dst.w) dst.p[(y + y0) * dst.w + x + x0] = src.p[y * src.w + x]
    }

    private fun cut(p: Px, y0: Int, h: Int) = Px(p.w, h, p.p.copyOfRange(y0 * p.w, (y0 + h) * p.w))

    /** A big sound effect: yellow diagonal strokes over dark red, all running the same way. */
    private fun soundEffect(w: Int, h: Int) = Px(w, h, IntArray(w * h) { i ->
        val x = i % w; val y = i / w
        if ((x + y) % 9 < 4) rgb(245, 200, 40) else rgb(150, 30, 35)
    })

    /** A character: a face (skin, eyes, hair) on a soft blue sky. */
    private fun character(w: Int, h: Int): Px {
        val p = IntArray(w * h) { i -> val t = (i / w).toDouble() / h; rgb((140 + 60 * t).toInt(), (180 + 40 * t).toInt(), 235) }
        val cx = w / 2; val cy = h * 2 / 5; val rx = w / 4; val ry = w * 3 / 10
        for (y in 0 until h) for (x in 0 until w) {
            val d = ((x - cx) * (x - cx)).toDouble() / (rx * rx) + ((y - cy) * (y - cy)).toDouble() / (ry * ry)
            if (d <= 1.0) p[y * w + x] = if (y < cy - ry / 2) rgb(40, 30, 60) else if (d > 0.9) rgb(60, 40, 40) else rgb(240, 200, 170)
        }
        for (ex in listOf(cx - rx / 2, cx + rx / 2)) for (y in cy - 3..cy + 3) for (x in ex - 2..ex + 2) p[y * w + x] = rgb(30, 25, 40)
        for (y in cy + ry until h) for (x in cx - rx - 6 until cx + rx + 6) if (x in 0 until w) p[y * w + x] = rgb(70, 60, 140)
        return Px(w, h, p)
    }

    @Test fun aFaceBeatsASoundEffect() {
        val sfx = CoverPick.stats(soundEffect(W, 144))
        val face = CoverPick.stats(character(W, 144))
        assertTrue("lines ${sfx.lines}", sfx.lines > 0.6)
        assertTrue("skin ${face.skin}", face.skin > 0.08)
        assertTrue("face ${CoverPick.score(face)} sfx ${CoverPick.score(sfx)}", CoverPick.score(face) > CoverPick.score(sfx))
        assertFalse(CoverPick.isSkin(245, 200, 40))
        assertTrue(CoverPick.isSkin(240, 200, 170))
    }

    @Test fun notesAndDrawingsAreToldApart() {
        assertTrue(CoverPick.noteLike(CoverPick.stats(note())))
        assertTrue(CoverPick.noteLike(CoverPick.stats(note(black = true))))
        val a = CoverPick.stats(art(W, 140, 7))
        assertFalse(CoverPick.noteLike(a))
        assertTrue(CoverPick.artLike(a))
        assertTrue(CoverPick.score(a) > 5 * CoverPick.score(CoverPick.stats(note())))
    }

    @Test fun repeatedPagesAreNotesButARepeatedDrawingIsKept() {
        val pages = listOf(art(W, 140, 1), art(W, 140, 2), art(W, 140, 3), art(W, 140, 4), art(W, 140, 5))
        val hashes = pages.map { CoverPick.dhash(it) }
        val stats = pages.map { CoverPick.stats(it) }
        // page 0 was seen in other chapters, but it is a colourful drawing (a title page): kept
        assertEquals(emptySet<Int>(), CoverPick.notes(hashes, stats, { it == hashes[0] }, total = 30))
        // a repeated plain page is a note
        val withNote = listOf(note()) + pages
        val nh = withNote.map { CoverPick.dhash(it) }
        assertEquals(setOf(0), CoverPick.notes(nh, withNote.map { CoverPick.stats(it) }, { CoverPick.same(it, nh[0]) }, total = 30))
        // pages in the middle of a chapter are never notes
        assertEquals(emptySet<Int>(), CoverPick.notes(listOf(nh[1], nh[2], nh[3], nh[4], nh[5], nh[0]), (withNote.drop(1) + withNote.take(1)).map { CoverPick.stats(it) }, { CoverPick.same(it, nh[0]) }, total = 30)
            .filter { it == 5 }.toSet())
    }

    @Test fun sameHashForSamePictureAtAnotherSize() {
        val big = note(280)
        val small = Px(W, 140, IntArray(W * 140) { i -> big.p[(i / W * 2) * W + i % W] })
        assertTrue(CoverPick.same(CoverPick.dhash(big), CoverPick.dhash(small)))
        assertFalse(CoverPick.same(CoverPick.dhash(note()), CoverPick.dhash(art(W, 140, 9))))
    }

    @Test fun webtoonCoverCutAcrossTwoFilesIsFound() {
        // one long strip: credits on top, a small picture, the big cover picture, then white; cut into 4 files of 300 rows
        val strip = fill(W, 1200, rgb(255, 255, 255))
        paste(strip, note(100), 0, 0)
        paste(strip, art(W - 20, 60, 11), 10, 150)
        paste(strip, art(W, 260, 12), 0, 450) // 450…710, crosses the cut at 600
        paste(strip, art(W - 40, 50, 13), 20, 900)
        val pieces = (0 until 4).map { it to cut(strip, it * 300, 300) }
        assertTrue(CoverPick.isStrip(listOf(720 to 2250, 720 to 2250, 720 to 2250)))
        assertFalse(CoverPick.isStrip(listOf(720 to 1040, 720 to 1040)))
        val joined = CoverPick.Strip.join(pieces)
        assertEquals(1200, joined.px.h)
        val pick = CoverPick.pickInStrip(joined.px)!!
        assertTrue("picked ${pick.rect}", pick.rect.y >= 440 && pick.rect.y + pick.rect.h <= 720)
        assertEquals(W * 3 / 2, pick.rect.h)
        // the pick spans pieces 1 and 2
        val touched = joined.pieces.filter { it.y < pick.rect.y + pick.rect.h && it.y + it.h > pick.rect.y }.map { it.page }
        assertEquals(listOf(1, 2), touched)
    }

    @Test fun panelsSplitAtEvenGaps() {
        val p = fill(W, 400, rgb(0, 0, 0))
        paste(p, art(W, 100, 1), 0, 20)
        paste(p, art(W, 120, 2), 0, 200)
        val ps = CoverPick.panels(p)
        assertEquals(2, ps.size)
        assertTrue(ps[0].first in 18..22 && ps[1].first in 198..202)
    }

    @Test fun doublePageUsesOneHalf() {
        val p = fill(2 * W, 140, rgb(255, 255, 255))
        paste(p, note(140), 0, 0)
        paste(p, art(W, 140, 4), W, 0)
        val (r, _) = CoverPick.bestWindow(p, 0, 139, halves = true)
        assertEquals(2 * W - r.w, r.x)
        assertEquals(r.x, CoverPick.pickInPage(p).rect.x)
    }

    @Test fun onlineTitlesMatchOnlyTheSameSeries() {
        assertTrue(LibNames.sameTitle("My Farm by the Palace", "My Farm by the Palace!"))
        assertTrue(LibNames.sameTitle("Noa-senpai wa Tomodachi.", "Noa Senpai wa Tomodachi"))
        assertFalse(LibNames.sameTitle("Solo Leveling", "Solo Leveling: Ragnarok"))
        assertFalse(LibNames.sameTitle("", "Anything"))
    }
}
