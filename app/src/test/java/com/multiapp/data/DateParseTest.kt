package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class DateParseTest {
    private val today = LocalDate.of(2026, 12, 17)   // a Thursday
    private fun p(s: String) = DateParse.parse(s, today = today)

    @Test fun pricesAndNumbersStayPlain() {
        for (s in listOf("Brot 2.50", "Brot 2.50 kaufen", "Kapitel 3.10 lesen", "Version 1.20 testen", "Zahnarzt 14.30")) {
            val r = p(s)
            assertNull(s, r.time)
            assertFalse(s, r.found)
            assertEquals(s, s, r.title)
        }
    }

    @Test fun timesWithMarkers() {
        assertEquals(LocalTime.of(14, 30), p("Zahnarzt 14:30").time)
        assertEquals(LocalTime.of(14, 30), p("Zahnarzt um 14.30").time)
        assertEquals(LocalTime.of(14, 30), p("Zahnarzt 14.30 Uhr").time)
        assertEquals(LocalTime.of(14, 0), p("Zahnarzt 14 Uhr").time)
        assertEquals(LocalTime.of(14, 0), p("Zahnarzt 14h").time)
        assertEquals(LocalTime.of(9, 0), p("Anrufen um 9").time)
        assertEquals("Zahnarzt", p("Zahnarzt um 14.30").title)
        assertEquals("Brot 2.50 kaufen", p("Brot 2.50 kaufen um 18:00").title)
        assertEquals(LocalTime.of(18, 0), p("Brot 2.50 kaufen um 18:00").time)
    }

    @Test fun datesStillWork() {
        val r = p("Zahnarzt anrufen morgen 9 Uhr !")
        assertEquals("Zahnarzt anrufen", r.title)
        assertEquals(today.plusDays(1), r.date)
        assertEquals(LocalTime.of(9, 0), r.time)
        assertEquals(true, r.important)
        assertEquals(LocalDate.of(2026, 12, 24), p("Geschenke 24.12.").date)
        assertNull(p("Geschenke 24.12.").time)
    }

    @Test fun germanAmIsNoTime() {
        val r = p("Paket 2 am Bahnhof")
        assertNull(r.time)
        assertEquals("Paket 2 am Bahnhof", r.title)
        assertEquals(LocalTime.of(9, 30), p("Arzt um 9:30 am Montag").time)
        assertEquals(LocalTime.of(9, 0), p("Call 9am").time)
        assertEquals(LocalTime.of(21, 0), p("Call 9 pm").time)
        assertEquals(LocalTime.of(9, 0), p("Call 9 am").time)
    }
}
