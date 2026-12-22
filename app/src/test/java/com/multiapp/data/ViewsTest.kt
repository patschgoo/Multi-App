package com.multiapp.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewsTest {
    @Test fun untouchedIsAsBefore() {
        val v = Views()
        RowArea.entries.forEach { assertEquals(RowSize.NORMAL, v.row(it)) }
        ShelfArea.entries.forEach { assertEquals(RowSize.NORMAL, v.shelf(it)) }
        assertEquals(1f, RowSize.icon(RowSize.NORMAL)); assertEquals(1f, RowSize.pad(RowSize.NORMAL)); assertEquals(1f, RowSize.shelf(RowSize.NORMAL))
        assertEquals(v, Views.fromJson(null)); assertEquals(v, Views.fromJson(JSONObject()))
    }

    @Test fun anAreasOwnHeightWins() {
        val v = Views(rowSize = RowSize.COMPACT, rows = mapOf(RowArea.MUSIC.key to RowSize.BIG))
        assertEquals(RowSize.BIG, v.row(RowArea.MUSIC)); assertEquals(RowSize.COMPACT, v.row(RowArea.FILES))
    }

    @Test fun twoFingersStepAndStopAtTheEnds() {
        // together (1) = smaller rows, apart (-1) = bigger ones
        assertEquals(RowSize.COMPACT, RowSize.step(RowSize.NORMAL, 1)); assertEquals(RowSize.BIG, RowSize.step(RowSize.NORMAL, -1))
        assertNull(RowSize.step(RowSize.COMPACT, 1)); assertNull(RowSize.step(RowSize.BIG, -1))
    }

    @Test fun survivesTheBackup() {
        val v = Views(RowSize.BIG, mapOf("files" to 0), mapOf("books" to 2), setOf("books", "music"), true, true, 2, true, true, true, true)
        assertEquals(v, Views.fromJson(JSONObject(v.toJson().toString())))
    }

    @Test fun brokenValuesAreLeftOut() {
        val v = Views.fromJson(JSONObject("""{"rowSize":9,"rows":{"files":7,"music":2},"apps":-4}"""))
        assertEquals(RowSize.BIG, v.rowSize); assertEquals(mapOf("music" to 2), v.rows); assertEquals(0, v.apps)
    }

    @Test fun newGridsStartAsBefore() {
        fun cols(a: GridArea) = GridCols.columns(a, 411, 411, null)
        assertEquals(3, cols(GridArea.SHOTS)); assertEquals(3, cols(GridArea.PICKER)); assertEquals(3, cols(GridArea.BIN))
        assertEquals(6, GridCols.columns(GridArea.SHOTS, 411, 411, 6)); assertTrue(GridArea.APPS.min == 3 && GridArea.APPS.max == 5)
    }
}
