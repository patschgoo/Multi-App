package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GridColsTest {
    private fun cols(a: GridArea, w: Int = 411, narrow: Int = 411, own: Int? = null, size: Int = GridCols.NORMAL) = GridCols.columns(a, w, narrow, own, size)

    @Test fun untouchedIsAsBefore() {
        assertEquals(2, cols(GridArea.ALBUMS)); assertEquals(4, cols(GridArea.PHOTOS)); assertEquals(3, cols(GridArea.BOOKS))
        assertEquals(2, cols(GridArea.MUSIC)); assertEquals(2, cols(GridArea.NOTES)); assertEquals(3, cols(GridArea.FILES))
        assertEquals(3, cols(GridArea.DOCS)); assertEquals(2, cols(GridArea.SCANS)); assertEquals(3, cols(GridArea.SAFE))
        assertEquals(4, cols(GridArea.CHAPTERS))
    }

    @Test fun ownNumberWinsOverTheSize() {
        for (s in 0..2) assertEquals(3, cols(GridArea.ALBUMS, own = 3, size = s))
        assertEquals(4, cols(GridArea.ALBUMS, own = 9)); assertEquals(1, cols(GridArea.ALBUMS, own = 0))
    }

    @Test fun oneSizeMovesEveryGrid() = GridArea.entries.forEach { a ->
        for (w in listOf(320, 360, 411, 600)) {
            val n = cols(a, w, w)
            assertTrue("$a $w big", cols(a, w, w, size = GridCols.BIG) <= n)
            assertTrue("$a $w small", cols(a, w, w, size = GridCols.SMALL) > n)
            if (n > 1) assertTrue("$a $w big < normal", cols(a, w, w, size = GridCols.BIG) < n)
        }
    }

    @Test fun sidewaysFitsMore() {
        assertEquals(7, cols(GridArea.ALBUMS, 891, 411, own = 3)); assertEquals(3, cols(GridArea.ALBUMS, 411, 411, own = 3))
        // half a screen never gets fewer than chosen
        assertEquals(3, cols(GridArea.ALBUMS, 200, 411, own = 3))
    }

    @Test fun stepsStopAtTheEnds() {
        assertEquals(5, GridCols.step(GridArea.PHOTOS, 4, 1)); assertNull(GridCols.step(GridArea.PHOTOS, 6, 1))
        assertEquals(1, GridCols.step(GridArea.ALBUMS, 2, -1)); assertNull(GridCols.step(GridArea.ALBUMS, 1, -1))
    }

    @Test fun wholePhotosFillTheirRows() {
        val r = listOf(1.5f, .75f, 1.33f, 1.78f, .56f, 3f, .75f, 1f, 1.33f, .75f, Float.NaN, 1.5f, .4f)
        for (n in 2..6) {
            val f = GridCols.justify(r, 400f, n)
            assertEquals(r.size, f.size)
            // walk the rows as the grid does: a new one starts when a photo no longer fits
            var used = 0; var rows = 1; val full = ArrayList<Int>()
            f.forEach { if (used + it.span > GridCols.TRACKS) { full += used; rows++; used = 0 }; used += it.span }
            assertTrue("$n: $full", full.all { it == GridCols.TRACKS })
            assertTrue(used <= GridCols.TRACKS)
            assertTrue(f.all { it.height in 20f..(400f / n * 1.2f) })
        }
        assertTrue(GridCols.justify(emptyList(), 400f, 3).isEmpty())
    }
}
