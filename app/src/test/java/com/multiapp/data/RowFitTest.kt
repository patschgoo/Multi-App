package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RowFitTest {
    private val pads = listOf(20f, 14f, 8f)

    @Test fun shortWordsKeepTheWideSpace() = assertEquals(RowFit.Plan(20f, 1f, false), RowFit.buttons(listOf(60f, 50f), 0f, 328f, 8f, pads))

    @Test fun lessSpaceComesBeforeSmallerText() {
        // 160 each: 140 fits with 8 at the sides only
        assertEquals(RowFit.Plan(8f, 1f, false), RowFit.buttons(listOf(140f, 60f), 24f, 328f, 8f, pads))
        val p = RowFit.buttons(listOf(150f, 60f), 24f, 328f, 8f, pads)
        assertEquals(8f, p.pad, 0f); assertFalse(p.stacked)
        assertTrue(p.scale < 1f && 24f + (150f - 24f) * p.scale + 16f <= 160.01f)
    }

    @Test fun tooLongGoesBelowEachOther() = assertEquals(RowFit.Plan(20f, 1f, true), RowFit.buttons(listOf(210f, 60f), 24f, 328f, 8f, pads))

    @Test fun oneButtonAndNone() {
        assertFalse(RowFit.buttons(listOf(200f), 0f, 328f, 8f, pads).stacked)
        assertFalse(RowFit.buttons(emptyList(), 0f, 328f, 8f, pads).stacked)
    }

    @Test fun answersOnOneLine() {
        assertTrue(RowFit.oneLine(listOf(60f, 70f), 264f, 4f, 12f))
        assertFalse(RowFit.oneLine(listOf(62f, 75f, 95f), 264f, 4f, 12f))
    }
}
