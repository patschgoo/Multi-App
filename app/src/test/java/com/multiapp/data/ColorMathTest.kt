package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorMathTest {
    private val white = 0xFFFFFFFF.toInt()
    private val accents = listOf(0xFF3755C3, 0xFF00838F, 0xFF2E7D32, 0xFFB08A00, 0xFFE65100, 0xFFC62828, 0xFFC2185B, 0xFF6A3FB5).map { it.toInt() }
    private val styles = floatArrayOf(1f, .55f, .18f, 0f)

    private fun withSat(c: Int, mul: Float): Int { val h = ColorMath.toHsl(c); h[1] = (h[1] * mul).coerceIn(0f, 1f); return ColorMath.fromHsl(h) }

    @Test fun hslRoundTrip() {
        for (c in accents) {
            val back = ColorMath.fromHsl(ColorMath.toHsl(c))
            for (sh in intArrayOf(16, 8, 0)) assertTrue(kotlin.math.abs((c shr sh and 0xFF) - (back shr sh and 0xFF)) <= 1)
        }
    }

    @Test fun contrastKnownValues() {
        assertEquals(21.0, ColorMath.contrast(white, 0xFF000000.toInt()), .01)
        assertEquals(1.0, ColorMath.contrast(white, white), .001)
    }

    @Test fun lightPrimaryReadableForEveryAccentAndStyle() {
        for (a in accents) for (st in styles) {
            val p = ColorMath.readableTone(withSat(a, st), .45f, white)
            assertTrue("accent ${a.toUInt().toString(16)} style $st", ColorMath.contrast(white, p) >= 4.5)
        }
    }

    @Test fun alreadyReadableAccentUnchanged() {
        val lila = withSat(0xFF6A3FB5.toInt(), 1f)
        assertEquals(ColorMath.tone(lila, .45f), ColorMath.readableTone(lila, .45f, white))
    }

    @Test fun darkOnPrimaryReadable() {
        for (a in accents) for (st in styles) {
            val seed = withSat(a, st)
            val primary = ColorMath.tone(seed, .82f)
            val on = ColorMath.readableTone(seed, .2f, primary)
            assertTrue(ColorMath.contrast(on, primary) >= 4.5)
        }
    }

    @Test fun customBrightYellowGetsDeeper() {
        val p = ColorMath.readableTone(0xFFFFFF00.toInt(), .45f, white)
        assertTrue(ColorMath.contrast(white, p) >= 4.5)
        assertTrue(ColorMath.toHsl(p)[2] < .45f)
    }
}
