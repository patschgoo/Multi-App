package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfMarksTest {
    // two lines of three words, 10 points tall
    private val words = (0..1).flatMap { l -> (0..2).map { w -> PdfWord(w * 50f, l * 20f, w * 50f + 40, l * 20f + 10, l) } }

    @Test fun oneLine() = assertEquals(listOf(50f, 0f, 140f, 10f), PdfMarks.pick(words, 60f, 5f, 130f, 6f, 20f))
    @Test fun backwards() = assertEquals(listOf(50f, 0f, 140f, 10f), PdfMarks.pick(words, 130f, 6f, 60f, 5f, 20f))
    @Test fun overTwoLines() = assertEquals(listOf(100f, 0f, 140f, 10f, 0f, 20f, 40f, 30f), PdfMarks.pick(words, 110f, 5f, 10f, 25f, 20f))
    @Test fun nothingNear() = assertTrue(PdfMarks.pick(words, 100f, 300f, 120f, 300f, 20f).isEmpty())
    @Test fun noWords() = assertTrue(PdfMarks.pick(emptyList(), 1f, 1f, 2f, 2f, 20f).isEmpty())

    @Test fun jsonBothWays() {
        val m = listOf(PdfMark(PdfMark.NOTE, 0xFFFFE08A.toInt(), 130f, listOf(12.5f, 30f), "Mit Lea\nbesprechen ✓"), PdfMark(PdfMark.PEN, -65536, 2f, listOf(1f, 2f, 3f, 4f)))
        assertEquals(m, PdfMarks.fromJson(PdfMarks.toJson(m)))
        assertEquals(emptyList<PdfMark>(), PdfMarks.fromJson(null))
        assertEquals(emptyList<PdfMark>(), PdfMarks.fromJson("kaputt"))
    }

    @Test fun eraser() {
        val line = PdfMark(PdfMark.PEN, 0, 2f, listOf(0f, 0f, 100f, 0f))
        assertTrue(PdfMarks.hit(line, 50f, 4f, 5f) { 0f })
        assertFalse(PdfMarks.hit(line, 50f, 20f, 5f) { 0f })
        val note = PdfMark(PdfMark.NOTE, 0, 100f, listOf(10f, 10f), "x")
        assertTrue(PdfMarks.hit(note, 60f, 40f, 0f) { 50f })
        assertFalse(PdfMarks.hit(note, 60f, 70f, 0f) { 50f })
        assertTrue(PdfMarks.hit(PdfMark(PdfMark.PEN, 0, 2f, listOf(5f, 5f)), 6f, 6f, 5f) { 0f })
    }

    @Test fun thinKeepsEnds() = assertEquals(listOf(0f, 0f, 3f, 0f, 3.5f, 0f), PdfMarks.thin(listOf(0f, 0f, 1f, 0f, 3f, 0f, 3.2f, 0f, 3.5f, 0f), 2f))

    /** A turned page: the corner seen top left is the right one in the file. Page 200 wide, 300 tall, box starting at 10, 20. */
    @Test fun turned() {
        fun at(rot: Int, x: Float, y: Float) = PdfMarks.matrix(rot, 10f, 20f, 200f, 300f).let { m -> m[0] * x + m[2] * y + m[4] to m[1] * x + m[3] * y + m[5] }
        assertEquals(10f to 320f, at(0, 0f, 0f))
        assertEquals(10f to 20f, at(90, 0f, 0f)); assertEquals(210f to 320f, at(90, 300f, 200f))
        assertEquals(210f to 20f, at(180, 0f, 0f))
        assertEquals(210f to 320f, at(270, 0f, 0f)); assertEquals(210f to 20f, at(270, 300f, 0f))
    }

    @Test fun name() = assertEquals("Vertrag (markiert).pdf", PdfMarks.markedName("Vertrag.pdf"))
}
