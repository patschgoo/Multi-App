package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class BookingParserTest {
    @Test fun flight() {
        val d = BookingParser.parse("Ihre Buchung\nFlug LH 1234 von FRA nach BCN\n12.03.2027 07:15 – 09:20")
        assertTrue(d.title, d.title.contains("LH 1234") || d.title.contains("LH1234"))
        assertEquals(LocalDate.of(2027, 3, 12), d.date)
        assertEquals(LocalTime.of(7, 15), d.start)
        assertEquals(LocalTime.of(9, 20), d.end)
    }

    @Test fun hotel() {
        val d = BookingParser.parse("Hotel Adlon Berlin\nCheck-in: 5. Juni 2027\nCheck-out: 8. Juni 2027")
        assertTrue(d.allDay)
        assertEquals(LocalDate.of(2027, 6, 5), d.date)
        assertEquals(LocalDate.of(2027, 6, 8), d.endDate)
    }

    @Test fun plainDate() {
        val d = BookingParser.parse("Zahnarzt am 20.01.2027 um 14:30")
        assertEquals(LocalDate.of(2027, 1, 20), d.date)
        assertEquals(LocalTime.of(14, 30), d.start)
    }
}
