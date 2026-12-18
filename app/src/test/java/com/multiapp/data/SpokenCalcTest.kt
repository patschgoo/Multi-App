package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpokenCalcTest {
    private fun e(s: String) = SpokenCalc.toExpression(s)

    @Test fun ownerExample() {
        assertEquals("12,5×4+18,9", e("zwölf Komma fünf mal vier plus achtzehn Komma neun"))
        assertEquals("12,5×4+18,9", e("Zwölf Komma fünf mal vier plus achtzehn Komma neun"))
    }

    @Test fun digitsAsTheRecogniserWritesThem() {
        assertEquals("12,5×4+18,9", e("12,5 mal 4 plus 18,9"))
        assertEquals("12,5×4+18,9", e("12,5 x 4 + 18,9"))
        assertEquals("12,5×4", e("12.5 * 4"))
        assertEquals("1000÷8", e("1.000 geteilt durch 8"))
        assertEquals("12+5", e("12 Komma plus 5"))
        assertEquals("12,5", e("12 Komma 5"))
    }

    @Test fun numberWords() {
        assertEquals(21L, SpokenCalc.wordValue("einundzwanzig"))
        assertEquals(345L, SpokenCalc.wordValue("dreihundertfünfundvierzig"))
        assertEquals(2400L, SpokenCalc.wordValue("zweitausendvierhundert"))
        assertEquals(1321L, SpokenCalc.wordValue("eintausenddreihunderteinundzwanzig"))
        assertEquals(100L, SpokenCalc.wordValue("hundert"))
        assertEquals(1000L, SpokenCalc.wordValue("tausend"))
        assertEquals(99L, SpokenCalc.wordValue("neunundneunzig"))
        assertNull(SpokenCalc.wordValue("zahnarzt"))
        assertNull(SpokenCalc.wordValue("und"))
    }

    @Test fun separatedParts() {
        assertEquals("150+3", e("hundert fünfzig plus drei"))
        assertEquals("2300000", e("zwei Millionen dreihunderttausend"))
        assertEquals("0,25×8", e("null Komma zwei fünf mal acht"))
        assertEquals("0,25×8", e("null Komma fünfundzwanzig mal acht"))
    }

    @Test fun operators() {
        assertEquals("7−2", e("sieben minus zwei"))
        assertEquals("−3+4", e("minus drei plus vier"))
        assertEquals("9÷3", e("neun geteilt durch drei"))
        assertEquals("9÷3", e("neun durch drei"))
        assertEquals("2^10", e("zwei hoch zehn"))
        assertEquals("5^2", e("fünf zum Quadrat"))
        assertEquals("√16", e("Wurzel aus sechzehn"))
        assertEquals("(2+3)×4", e("Klammer auf zwei plus drei Klammer zu mal vier"))
        assertEquals("200×15%", e("200 mal 15 Prozent"))
        assertEquals("3+4", e("drei und vier"))
        assertEquals("1,5×2", e("eineinhalb mal zwei"))
        assertEquals("7×8", e("was ist sieben mal acht"))
        assertEquals("4+5", e("vier plus fünf gleich"))
    }

    @Test fun nothingUseful() {
        assertNull(e("Hallo du"))
        assertNull(e(""))
        assertNull(e("plus mal"))
    }

    @Test fun resultEvaluates() {
        // the expression works with the Rechner's own parser
        assertEquals(68.9, Calc.eval(e("zwölf Komma fünf mal vier plus achtzehn Komma neun")!!)!!, 1e-9)
    }
}
