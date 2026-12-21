package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class CalcExtraTest {
    @Test fun fractions() {
        assertEquals("½", Frac.show(BigDecimal("0.5")))
        assertEquals("⅓", Frac.show(BigDecimal.ONE.divide(BigDecimal(3), java.math.MathContext(34))))
        assertEquals("1 ¾", Frac.show(BigDecimal("1.75")))
        assertEquals("−³⁄₇", Frac.show(BigDecimal(-3).divide(BigDecimal(7), java.math.MathContext(34))))
        assertNull(Frac.show(BigDecimal("2")))
        assertNull(Frac.show(BigDecimal("3.14159265358979")))
    }

    @Test fun programmer() {
        assertEquals(ProgCalc.Out.Ok(15), ProgCalc.calc("FF AND 0F", 16))
        assertEquals(ProgCalc.Out.Ok(16), ProgCalc.calc("1 << 4", 10))
        assertEquals(ProgCalc.Out.Ok(14), ProgCalc.calc("( 3 + 4 ) × 2", 10))
        assertEquals(ProgCalc.Out.Ok(-1), ProgCalc.calc("NOT 0", 2))
        assertTrue(ProgCalc.calc("7 ÷ 0", 10) is ProgCalc.Out.Bad)
        assertEquals(ProgCalc.Out.Open, ProgCalc.calc("FF AND", 16))
        assertEquals("FFFF FFFF FFFF FFFF", ProgCalc.show(-1, 16))
        assertEquals("255 AND 15", ProgCalc.convert("FF AND F", 16, 10))
    }
}
