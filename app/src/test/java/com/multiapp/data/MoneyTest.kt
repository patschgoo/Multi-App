package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class MoneyTest {
    @Test fun parseDotAndComma() {
        assertEquals(12.5, Money.parse("12.50")!!, 0.0)
        assertEquals(12.5, Money.parse("12,50")!!, 0.0)
        assertEquals(0.5, Money.parse("0.5")!!, 0.0)
        assertEquals(1.5, Money.parse("1.5")!!, 0.0)
        assertEquals(1234.0, Money.parse("1.234")!!, 0.0)
        assertEquals(1234567.0, Money.parse("1.234.567")!!, 0.0)
        assertEquals(1234.56, Money.parse("1.234,56")!!, 0.0)
        assertEquals(-3.25, Money.parse("-3.25")!!, 0.0)
        assertEquals(100.0, Money.parse(" 100 ")!!, 0.0)
        assertNull(Money.parse(""))
        assertNull(Money.parse("abc"))
        // decimal point setting ".": dot is the decimal point, comma groups thousands
        assertEquals(1.234, Money.parse("1.234", pointDecimal = true)!!, 0.0)
        assertEquals(1234.5, Money.parse("1,234.5", pointDecimal = true)!!, 0.0)
    }

    @Test fun cashRegisterRounding() {
        assertEquals("1,01", Money.format(1.005))
        assertEquals("0,29", Money.format(0.285))
        assertEquals("2,68", Money.format(2.675))
        assertEquals("1.234,50", Money.format(1234.5))
        assertEquals("0,00", Money.format(0.0))
    }

    @Test fun vatLinesAddUp() {
        for (rate in listOf(19.0, 7.0, 20.0, 8.1, 25.5)) {
            var c = 1
            while (c <= 20000) {
                val a = c / 100.0
                for (gross in listOf(true, false)) {
                    val v = Money.vat(a, rate, gross)
                    assertEquals("$a $rate $gross", v.gross, v.net + v.vat)
                    assertEquals(Money.cents(a), if (gross) v.gross else v.net)
                }
                c += 7
            }
        }
        val v = Money.vat(10.05, 20.0, true)
        assertEquals(BigDecimal("8.38"), v.net)
        assertEquals(BigDecimal("1.67"), v.vat)
        val n = Money.vat(11.50, 19.0, false)
        assertEquals(BigDecimal("2.19"), n.vat)
        assertEquals(BigDecimal("13.69"), n.gross)
    }

    @Test fun splitAddsUp() {
        val s = Money.split(BigDecimal("100.00"), 3)
        assertEquals(BigDecimal("33.33"), s.each)
        assertEquals(1, s.extraCentPeople)
        val e = Money.split(BigDecimal("90.00"), 3)
        assertEquals(BigDecimal("30.00"), e.each)
        assertEquals(0, e.extraCentPeople)
    }
}
