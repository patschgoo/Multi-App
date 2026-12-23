package com.multiapp.data.cut

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Background eraser, erasing things and stickers (picked 2026-12-23): the arithmetic without Android. */
class CutTest {
    private fun rect(w: Int, h: Int, l: Int, t: Int, r: Int, b: Int) = Mask(w, h).also { for (y in t until b) for (x in l until r) it.a[y * w + x] = -1 }
    private fun gray(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    @Test
    fun masksComeBackFromUndo() {
        val m = rect(200, 90, 20, 10, 120, 70)
        val z = m.pack()
        assertTrue(z.size < m.a.size / 10)
        assertArrayEquals(m.a, Mask.unpack(200, 90, z).a)
    }

    @Test
    fun brushErasesAndRestores() {
        val m = Mask.full(100, 100)
        MaskOps.brush(m, 20f, 50f, 80f, 50f, 10f, .7f, true)
        assertEquals(0, m[50, 50]); assertEquals(255, m[50, 80])
        MaskOps.brush(m, 20f, 50f, 80f, 50f, 14f, 1f, false)
        assertEquals(255, m[50, 50])
    }

    @Test
    fun colourTapStopsAtOtherColours() {
        val px = IntArray(100 * 40) { if (it % 100 < 50) gray(240) else gray(30) }
        val m = Mask.full(100, 40)
        MaskOps.flood(px, m, 5, 5, 25)
        assertEquals(0, m[10, 30]); assertEquals(255, m[90, 30])
    }

    @Test
    fun crumbsGoAndSmallHolesClose() {
        val m = rect(200, 200, 40, 40, 160, 160)
        m.a[3 * 200 + 3] = -1; m.a[100 * 200 + 100] = 0
        MaskOps.clean(m)
        assertEquals(0, m[3, 3]); assertEquals(255, m[100, 100])
        assertArrayEquals(intArrayOf(40, 40, 160, 160), MaskOps.bounds(m))
    }

    @Test
    fun lassoKeepsInsideOrOutside() {
        val area = MaskOps.polygon(100, 100, floatArrayOf(20f, 20f, 80f, 20f, 80f, 80f, 20f, 80f))
        val keep = Mask.full(100, 100).also { MaskOps.clip(it, area, true) }
        val hole = Mask.full(100, 100).also { MaskOps.clip(it, area, false) }
        assertEquals(255, keep[50, 50]); assertEquals(0, keep[5, 5])
        assertEquals(0, hole[50, 50]); assertEquals(255, hole[5, 5])
    }

    @Test
    fun smallSpotsAreFilledFromTheirSurroundings() {
        val w = 160
        val px = IntArray(w * w) { gray(120 + (it % w) / 4) }
        val m = rect(w, w, 70, 70, 82, 82)
        for (y in 70 until 82) for (x in 70 until 82) px[y * w + x] = gray(0)
        val r = MaskOps.regions(m).second.single()
        assertTrue(Heal.small(m, r))
        assertTrue(Heal.fill(px, m, r))
        assertTrue((px[76 * w + 76] and 255) in 125..152)
    }

    // ---- „Genauer antippen“ ----

    private fun answers(vararg sides: Int) = FloatArray(3 * 65536) { -6f }.also { v ->
        sides.forEachIndexed { p, s -> for (y in 128 - s until 128 + s) for (x in 128 - s until 128 + s) v[p * 65536 + y * 256 + x] = 6f }
    }

    @Test
    fun theLargestSureAnswerWins() {
        val v = answers(10, 40, 90)
        assertEquals(1, TapPick.best(v, floatArrayOf(.95f, .9f, .6f), 128, 128))
        assertEquals(2, TapPick.best(v, floatArrayOf(.95f, .9f, .89f), 128, 128))
        // sure of none: the surest one
        assertEquals(0, TapPick.best(v, floatArrayOf(.7f, .5f, .6f), 128, 128))
        // the finger is not on the large one
        assertEquals(0, TapPick.best(FloatArray(3 * 65536) { if (it < 65536) 6f else -6f }, floatArrayOf(.9f, .99f, .99f), 1, 1))
        assertNull(TapPick.best(FloatArray(3 * 65536) { -1f }, floatArrayOf(1f, 1f, 1f), 1, 1))
    }

    @Test
    fun hazeCrumbsAndUnsureHolesGo() {
        val w = 100
        val g = FloatArray(w * w) { -.6f }
        for (y in 20 until 80) for (x in 20 until 80) g[y * w + x] = 1f
        for (y in 25 until 35) for (x in 25 until 35) g[y * w + x] = -.5f // unsure: closes
        for (y in 50 until 70) for (x in 50 until 70) g[y * w + x] = -9f // a real opening
        g[5 * w + 5] = 3f
        TapPick.tidy(g, w, w, 40, 40)
        assertTrue(g[5 * w + 5] <= -4f); assertTrue(g[90 * w + 90] <= -4f)
        assertTrue(g[30 * w + 30] >= 4f); assertTrue(g[45 * w + 45] >= 4f)
        assertTrue(g[60 * w + 60] < 0f)
    }

    // ---- signature from paper ----

    @Test
    fun writingComesOffShadedPaper() {
        val w = 400; val h = 200
        // paper that gets darker to the right, a blue line and a speck on it
        val px = IntArray(w * h) { gray(235 - (it % w) / 4) }
        for (x in 60 until 340) for (y in 98 until 103) px[y * w + x] = 0xFF1A2B70.toInt()
        px[20 * w + 20] = gray(20)
        val i = PaperInk.lift(px, w, h)!!
        assertTrue(i.w in 280..296); assertTrue(i.h in 5..20)
        val mid = i.px[i.h / 2 * i.w + i.w / 2]
        assertTrue((mid ushr 24) > 230); assertTrue((mid and 255) > (mid shr 16 and 255))
        assertEquals(0, i.px[0] ushr 24)
    }

    @Test
    fun emptyPaperHasNoSignature() = assertNull(PaperInk.lift(IntArray(300 * 200) { gray(220 - it % 300 / 5) }, 300, 200))

    // ---- files ----

    private fun le(vararg v: Any): ByteArray {
        val b = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN)
        v.forEach { when (it) { is Int -> b.putInt(it); is Byte -> b.put(it); is Float -> b.putFloat(it); is ByteArray -> b.put(it); is Short -> b.putShort(it) } }
        return b.array().copyOf(b.position())
    }

    @Test
    fun packedModelsUnpackAndDamagedOnesDoNot() {
        // "AB", 2 × 2 numbers in 8 bit, "C", 1 × 2 half floats, "D"
        val f = le("MAPK2".toByteArray(), 2 + 16 + 1 + 8 + 1, 2,
            2, "AB".toByteArray(), 8.toByte(), 2, 2, .5f, 2f, 1.toByte(), (-2).toByte(), 3.toByte(), 4.toByte(),
            1, "C".toByteArray(), 16.toByte(), 1, 2, 0x3C00.toShort(), 0xC000.toShort(), "D".toByteArray())
        val out = ByteArrayOutputStream()
        assertEquals(28, PackedModel.unpack(ByteArrayInputStream(f), out))
        assertArrayEquals(le("AB".toByteArray(), .5f, -1f, 6f, 8f, "C".toByteArray(), 1f, -2f, "D".toByteArray()), out.toByteArray())
        assertTrue(runCatching { PackedModel.unpack(ByteArrayInputStream(f.copyOf(f.size - 3)), ByteArrayOutputStream()) }.isFailure)
        assertTrue(runCatching { PackedModel.unpack(ByteArrayInputStream(ByteArray(50)), ByteArrayOutputStream()) }.isFailure)
        // two in one file, one after the other („Genauer antippen“)
        val two = ByteArrayInputStream(f + f)
        PackedModel.unpack(two, ByteArrayOutputStream()); assertEquals(28, PackedModel.unpack(two, ByteArrayOutputStream()))
    }

    @Test
    fun halfFloats() {
        assertEquals(0f, PackedModel.half(0), 0f)
        assertEquals(.333252f, PackedModel.half(0x3555), 1e-6f)
        assertEquals(65504f, PackedModel.half(0x7BFF), 0f)
        assertEquals(5.9604645e-8f, PackedModel.half(1), 1e-12f)
    }
}
