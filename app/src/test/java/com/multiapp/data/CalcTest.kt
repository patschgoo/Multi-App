package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalcTest {
    private fun ev(s: String, deg: Boolean = true) = Calc.eval(s, deg)!!

    @Test fun basics() {
        assertEquals(14.0, ev("2+3×4"), 1e-12)
        assertEquals(20.0, ev("(2+3)×4"), 1e-12)
        assertEquals(2.5, ev("5÷2"), 1e-12)
        assertEquals(1024.0, ev("2^10"), 1e-12)
        assertEquals(120.0, ev("5!"), 1e-12)
        assertEquals(3.5, ev("3,5"), 1e-12)
        assertEquals(1234.5, ev("1.234,5"), 1e-9)
    }

    @Test fun percent() {
        assertEquals(220.0, ev("200+10%"), 1e-9)
        assertEquals(180.0, ev("200−10%"), 1e-9)
        assertEquals(0.5, ev("50%"), 1e-12)
        assertEquals(20.0, ev("200×10%"), 1e-9)
    }

    @Test fun functions() {
        assertEquals(1.0, ev("sin(90)"), 1e-12)
        assertEquals(0.0, ev("cos(90)"), 1e-12)
        assertEquals(1.0, ev("tan(45)"), 1e-12)
        assertEquals(1.0, ev("sin(π÷2)", deg = false), 1e-12)
        assertEquals(30.0, ev("asin(0,5)"), 1e-9)
        assertEquals(2.0, ev("log(100)"), 1e-12)
        assertEquals(1.0, ev("ln(e)"), 1e-12)
        assertEquals(6.0, ev("2sin(90)×3"), 1e-12)
        assertNull(Calc.eval("tan(90)"))
    }

    @Test fun formatRoundTrip() {
        val big = 123456789.0 * 987654321.0 * 1000
        val s = Calc.format(big)
        assertEquals(true, s.contains("E"))
        assertEquals(big, ev(s), big * 1e-8)
        val tiny = 1.5e-12
        assertEquals(tiny, ev(Calc.format(tiny)), 1e-20)
        assertEquals("0,3", Calc.format(0.1 + 0.2))
        assertEquals("1.000.000", Calc.format(1e6))
    }

    @Test fun invalid() {
        assertNull(Calc.eval(""))
        assertNull(Calc.eval("1÷0"))
        assertNull(Calc.eval("2+"))
    }

    private fun plain(s: String) = (Calc.calc(s) as Calc.Out.Ok).v.let { Calc.plain(it) }

    @Test fun fixedMistakes() {
        assertEquals(-4.0, ev("−2^2"), 1e-12)
        assertEquals(4.0, ev("(−2)^2"), 1e-12)
        assertEquals(2 * Math.E, ev("2e"), 1e-12)
        assertEquals(6.0, ev("(2)3"), 1e-12)
        assertEquals(6.0, ev("√4√9"), 1e-12)
        assertEquals(512.0, ev("2^3^2"), 1e-12)
        assertEquals(0.5, ev("2^−1"), 1e-12)
    }

    @Test fun exact() {
        assertEquals("100000000000000000", plain("99999999999999999+1"))
        assertEquals("1", plain("1÷3×3"))
        assertEquals("0,3", plain("0,1+0,2"))
        assertEquals("5560", plain("83400000÷15000"))
        assertEquals("3E25", plain("1,5E25×2"))
    }

    @Test fun newKeys() {
        assertEquals("25", plain("5²"))
        assertEquals("0,2", plain("5⁻¹"))
        assertEquals("2", plain("3ʸ√8"))
        assertEquals("−3", plain("∛−27"))
        assertEquals("3", plain("abs(−3)"))
        assertEquals("10", plain("5C2"))
        assertEquals("20", plain("5P2"))
        assertEquals("1000", plain("10^(3)"))
    }

    @Test fun reasons() {
        assertEquals(Calc.Out.Bad("Durch 0 teilen geht nicht"), Calc.calc("12÷0"))
        assertEquals(true, Calc.calc("√−1") is Calc.Out.Bad)
        assertEquals(true, Calc.calc("171,5!") is Calc.Out.Bad)
        assertEquals(Calc.Out.Open, Calc.calc("12+"))
    }

    @Test fun grouping() {
        assertEquals("83.400.000÷15.000×1,19+250", Calc.group("83400000÷15000×1,19+250"))
        assertEquals("1,5E25+1.234,5678", Calc.group("1,5E25+1234,5678"))
        val (g, map) = Calc.groupMap("1234")
        assertEquals("1.234", g)
        assertEquals(2, map[1])
        assertEquals(listOf(0, 4, 5, 6, 7), Calc.stops("sin(30)"))
    }

    @Test fun paste() {
        assertEquals("1234,56", Calc.fromPaste("1.234,56"))
        assertEquals("1234,56", Calc.fromPaste("1,234.56"))
        assertEquals("2×(3−1)", Calc.fromPaste("2 * (3 - 1)"))
        assertEquals("3,5", Calc.fromPaste("3.5"))
        assertNull(Calc.fromPaste("hallo"))
    }

    @Test fun pastedScientificNotation() {
        assertEquals("1E5", Calc.fromPaste("1e5"))
        assertEquals(0, (Calc.calc(Calc.fromPaste("2.5e-3")!!) as Calc.Out.Ok).v.compareTo(java.math.BigDecimal("0.0025")))
        // Euler's e without a number after it stays e
        assertEquals("3e", Calc.fromPaste("3e"))
    }
}
