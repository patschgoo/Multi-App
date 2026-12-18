package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class HolidaysWorkdayTest {
    @Test fun weekendPerCountry() {
        assertEquals(setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), Holidays.weekend("DE"))
        assertEquals(setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY), Holidays.weekend("IL"))
    }

    @Test fun addWorkdaysIsCappedAndFast() {
        val start = LocalDate.of(2026, 12, 17)
        val t = System.currentTimeMillis()
        val r = Holidays.addWorkdays(start, 10_000_000, "DE", "")
        assertTrue(System.currentTimeMillis() - t < 5_000)
        assertTrue(r.year in 2150..2200)
        assertEquals(LocalDate.of(2026, 12, 18), Holidays.addWorkdays(start, 1, "DE", ""))
    }
}
