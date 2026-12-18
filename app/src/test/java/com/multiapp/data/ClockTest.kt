package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class ClockTest {
    // Thursday, 17 Dec 2026, 20:00
    private val now = LocalDateTime.of(2026, 12, 17, 20, 0)
    private val noHol: (LocalDate) -> Boolean = { false }
    private fun a(h: Int, m: Int, days: Set<Int> = emptySet()) = Alarm(1, h, m, days)

    @Test fun oneTimeRingsTodayOrTomorrow() {
        assertEquals(LocalDateTime.of(2026, 12, 17, 21, 0), Clock.next(a(21, 0), now, noHol))
        assertEquals(LocalDateTime.of(2026, 12, 18, 7, 0), Clock.next(a(7, 0), now, noHol))
        // the same minute counts as passed
        assertEquals(LocalDateTime.of(2026, 12, 18, 20, 0), Clock.next(a(20, 0), now, noHol))
    }

    @Test fun weekdays() {
        // Fri 18 → Mon 21 for a Monday-only alarm
        assertEquals(LocalDateTime.of(2026, 12, 21, 6, 30), Clock.next(a(6, 30, setOf(1)), now, noHol))
        // Werktags on a Thursday evening → Friday
        assertEquals(LocalDateTime.of(2026, 12, 18, 6, 30), Clock.next(a(6, 30, setOf(1, 2, 3, 4, 5)), now, noHol))
        // Wochenende → Saturday
        assertEquals(LocalDateTime.of(2026, 12, 19, 9, 0), Clock.next(a(9, 0, setOf(6, 7)), now, noHol))
    }

    @Test fun offSkipDateAndHolidays() {
        assertNull(Clock.next(a(7, 0).copy(on = false), now, noHol))
        val wd = a(6, 30, setOf(1, 2, 3, 4, 5))
        // skipping Friday → Monday
        assertEquals(LocalDateTime.of(2026, 12, 21, 6, 30), Clock.next(wd.copy(skip = LocalDate.of(2026, 12, 18).toEpochDay()), now, noHol))
        // on a date
        assertEquals(LocalDateTime.of(2027, 1, 5, 8, 0), Clock.next(a(8, 0).copy(date = LocalDate.of(2027, 1, 5).toEpochDay()), now, noHol))
        assertNull(Clock.next(a(8, 0).copy(date = LocalDate.of(2026, 12, 1).toEpochDay()), now, noHol))
        // not on holidays: 25 + 26 Dec off → Sun 27 Dec for a daily 7:00 from Thu 24 evening
        val xmas: (LocalDate) -> Boolean = { it == LocalDate.of(2026, 12, 25) || it == LocalDate.of(2026, 12, 26) }
        assertEquals(LocalDateTime.of(2026, 12, 27, 7, 0),
            Clock.next(a(7, 0, (1..7).toSet()).copy(noHolidays = true), LocalDateTime.of(2026, 12, 24, 20, 0), xmas))
    }

    @Test fun bedtime() {
        assertEquals(LocalDateTime.of(2026, 12, 17, 22, 30), ClockAlarms.nextBed(now, 22 * 60 + 30, (1..7).toSet()))
        // only Sunday → 20 Dec
        assertEquals(LocalDateTime.of(2026, 12, 20, 22, 30), ClockAlarms.nextBed(now, 22 * 60 + 30, setOf(7)))
        assertNull(ClockAlarms.nextBed(now, 22 * 60 + 30, emptySet()))
    }

    @Test fun texts() {
        assertEquals("01:30", Clock.fmtDuration(90_000))
        assertEquals("1:00:05", Clock.fmtDuration(3_605_000))
        assertEquals("00:01,5", Clock.fmtDuration(1_500, tenths = true))
        assertEquals("in 1 Std. 30 Min.", Clock.inText(90 * 60_000L))
        assertEquals("in 1 Tag 2 Std.", Clock.inText((26 * 60) * 60_000L))
        assertEquals("Werktags", Clock.daysLabel(a(7, 0, setOf(1, 2, 3, 4, 5))))
        assertEquals("Mo, Mi", Clock.daysLabel(a(7, 0, setOf(1, 3))))
    }
}
