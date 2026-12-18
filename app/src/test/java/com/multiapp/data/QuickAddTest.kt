package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class QuickAddTest {
    private val today = LocalDate.of(2026, 12, 17)   // a Thursday
    private fun g(s: String, mode: Int = 1) = QuickAdd.guess(s, mode, emptyList(), today)

    @Test fun timeMakesTermin() {
        val r = g("Morgen 9 Uhr Zahnarzt")
        assertEquals(QuickAdd.Kind.TERMIN, r.kind)
        assertEquals("Zahnarzt", r.parsed.title)
        assertEquals(today.plusDays(1), r.parsed.date)
        assertEquals(LocalTime.of(9, 0), r.parsed.time)
    }

    @Test fun withoutTimeAufgabe() {
        val r = g("Freitag Kita-Beitrag überweisen")
        assertEquals(QuickAdd.Kind.AUFGABE, r.kind)
        assertEquals("Kita-Beitrag überweisen", r.parsed.title)
        assertEquals(LocalDate.of(2026, 12, 18), r.parsed.date)
        assertNull(r.parsed.time)
        assertEquals(QuickAdd.Kind.AUFGABE, g("Milch kaufen").kind)
    }

    @Test fun spokenWordsForTimes() {
        assertEquals(LocalTime.of(9, 0), g("morgen um neun Uhr Zahnarzt").parsed.time)
        assertEquals(LocalTime.of(9, 30), g("morgen halb zehn Friseur").parsed.time)
        assertEquals(LocalTime.of(8, 15), g("morgen viertel nach acht Bus").parsed.time)
        assertEquals(LocalTime.of(8, 45), g("morgen viertel vor neun Bus").parsed.time)
        assertEquals(LocalTime.of(14, 30), g("morgen vierzehn Uhr dreißig Elternabend").parsed.time)
        assertEquals(LocalTime.of(14, 30), g("morgen 14 Uhr 30 Elternabend").parsed.time)
        assertEquals("Elternabend", g("morgen 14 Uhr 30 Elternabend").parsed.title)
        assertEquals(LocalDate.of(2026, 12, 24), g("am vierundzwanzigsten Dezember Bescherung").parsed.date)
        assertEquals(LocalDate.of(2027, 1, 1), g("am ersten Januar Neujahr").parsed.date)
    }

    @Test fun saidKindWins() {
        val n = g("Notiz Ausflug im Januar 8 Euro pro Kind morgen 9 Uhr")
        assertEquals(QuickAdd.Kind.NOTIZ, n.kind)
        assertTrue(n.said)
        assertEquals("Ausflug im Januar 8 Euro pro Kind morgen 9 Uhr", n.text)
        assertFalse(n.parsed.found)
        assertEquals(QuickAdd.Kind.NOTIZ, g("Notiere mir: Schuhgröße 31").kind)
        assertEquals("Schuhgröße 31", g("Notiere mir: Schuhgröße 31").text)
        assertEquals(QuickAdd.Kind.TERMIN, g("Termin Freitag Elternabend").kind)
        assertEquals("Elternabend", g("Termin Freitag Elternabend").parsed.title)
        assertEquals(QuickAdd.Kind.AUFGABE, g("Aufgabe morgen 9 Uhr Müll rausbringen").kind)
        assertEquals(QuickAdd.Kind.AUFGABE, g("Erinnere mich morgen an den Müll").kind)
        // a word that only starts like a keyword stays
        assertEquals(QuickAdd.Kind.AUFGABE, g("Notizbuch kaufen").kind)
        assertEquals("Notizbuch kaufen", g("Notizbuch kaufen").text)
    }

    @Test fun recognitionOff() {
        val r = g("Morgen 9 Uhr Zahnarzt", mode = 0)
        assertEquals(QuickAdd.Kind.AUFGABE, r.kind)
        assertFalse(r.parsed.found)
        assertEquals("Morgen 9 Uhr Zahnarzt", r.parsed.title)
    }
}
