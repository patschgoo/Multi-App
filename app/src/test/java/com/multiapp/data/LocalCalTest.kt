package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class LocalCalTest {
    private fun ms(y: Int, m: Int, d: Int) = LocalDateTime.of(y, m, d, 0, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private fun day(t: Long) = LocalDateTime.ofEpochSecond(t / 1000, 0, ZoneOffset.UTC).toLocalDate().toString()

    @Test fun monthlyOn31stStaysOnMonthEnd() {
        val e = LocalEvent(title = "Miete", begin = ms(2026, 1, 31), end = ms(2026, 2, 1), allDay = true, rrule = "FREQ=MONTHLY")
        val got = LocalCal.occurrences(e, ms(2026, 1, 1), ms(2026, 6, 1)).map(::day)
        assertEquals(listOf("2026-01-31", "2026-02-28", "2026-03-31", "2026-04-30", "2026-05-31"), got)
    }

    @Test fun dailyFromLongAgoStillShowsToday() {
        val e = LocalEvent(title = "Tabletten", begin = ms(2000, 1, 1), end = ms(2000, 1, 2), allDay = true, rrule = "FREQ=DAILY")
        val got = LocalCal.occurrences(e, ms(2026, 12, 17), ms(2026, 12, 19)).map(::day)
        assertEquals(listOf("2026-12-17", "2026-12-18"), got)
    }

    @Test fun workdaysSkipWeekend() {
        val e = LocalEvent(title = "Arbeit", begin = ms(2026, 12, 18), end = ms(2026, 12, 19), allDay = true, rrule = "FREQ=DAILY;BYDAY=MO,TU,WE,TH,FR")
        val got = LocalCal.occurrences(e, ms(2026, 12, 18), ms(2026, 12, 23)).map(::day)
        assertEquals(listOf("2026-12-18", "2026-12-21", "2026-12-22"), got)
    }

    @Test fun workdaysBegunLongAgoStillShow() {
        // the dialog's "Werktags" rule, begun 2005 (LOGIC-020: such series vanished)
        val e = LocalEvent(title = "Arbeit", begin = ms(2005, 1, 3), end = ms(2005, 1, 4), allDay = true, rrule = "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR")
        val got = LocalCal.occurrences(e, ms(2027, 1, 1), ms(2027, 1, 6)).map(::day)
        assertEquals(listOf("2027-01-01", "2027-01-04", "2027-01-05"), got)
    }

    @Test fun allDayReminderCountsFromLocalMidnight() {
        // "Am Vortag um 18:00" (360 min before the day) for 10.07.2027 rings on 09.07. at 18:00 local time
        val e = LocalEvent(title = "Ausflug", begin = ms(2027, 7, 10), end = ms(2027, 7, 11), allDay = true, reminders = listOf(360))
        val want = java.time.LocalDateTime.of(2027, 7, 9, 18, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(want, LocalCal.alarmAt(e, e.begin, 360))
        val timed = e.copy(allDay = false)
        assertEquals(e.begin - 30 * 60_000L, LocalCal.alarmAt(timed, e.begin, 30))
    }

    @Test fun floatingExceptionStaysInOtherTimeZone() {
        val old = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Berlin"))
            val z = java.time.ZoneId.systemDefault()
            val b = LocalDateTime.of(2026, 3, 20, 9, 0).atZone(z).toInstant().toEpochMilli()
            val e0 = LocalEvent(title = "Sport", begin = b, end = b + 3_600_000L, rrule = "FREQ=DAILY")
            // skip 1 April 09:00 (after the switch to summer time)
            val skip = LocalDateTime.of(2026, 4, 1, 9, 0).atZone(z).toInstant().toEpochMilli()
            val e = e0.copy(ex = listOf(LocalCal.key(e0, skip)))
            // the event survives a JSON round trip unchanged (no second migration)
            assertEquals(e, LocalEvent.from(e.toJson()))
            // in a zone without summer time the occurrence of 1 April is still the one left out
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Tokyo"))
            val tz = java.time.ZoneId.systemDefault()
            val from = LocalDateTime.of(2026, 3, 31, 0, 0).atZone(tz).toInstant().toEpochMilli()
            val to = LocalDateTime.of(2026, 4, 3, 0, 0).atZone(tz).toInstant().toEpochMilli()
            val days = LocalCal.occurrences(e, from, to).map { LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(it), tz).toLocalDate().toString() }
            assertEquals(listOf("2026-03-31", "2026-04-02"), days)
        } finally {
            java.util.TimeZone.setDefault(old)
        }
    }
}
