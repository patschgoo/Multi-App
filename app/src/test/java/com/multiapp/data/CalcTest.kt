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
}
