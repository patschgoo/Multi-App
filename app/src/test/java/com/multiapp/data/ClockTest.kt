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

    // features 12: other repeat types through Clock.next (skip, holidays, Urlaub, summer time)
    @Test fun repeatTypes() {
        val noAway: (LocalDate) -> Boolean = { false }
        val start = LocalDate.of(2026, 12, 14).toEpochDay() // Monday, the week before
        // Mo every 2 weeks from the week of 14.12. → not 21.12., but 28.12.
        val w = a(6, 0, setOf(1)).copy(repeat = AlarmRepeat.WEEKS, every = 2, from = start)
        assertEquals(LocalDateTime.of(2026, 12, 28, 6, 0), Clock.next(w, now, noHol, noAway))
        // skip 28.12. → 11.01.
        assertEquals(LocalDateTime.of(2027, 1, 11, 6, 0),
            Clock.next(w.copy(skip = LocalDate.of(2026, 12, 28).toEpochDay()), now, noHol, noAway))
        // every 3 days from Mon 14.12.: 17.12. 20:00 has passed (now is 20:00) → 20.12.
        val d3 = a(20, 0).copy(repeat = AlarmRepeat.DAYS, every = 3, from = start)
        assertEquals(LocalDateTime.of(2026, 12, 20, 20, 0), Clock.next(d3, now, noHol, noAway))
        // Urlaub on 20.12. → 23.12.
        assertEquals(LocalDateTime.of(2026, 12, 23, 20, 0),
            Clock.next(d3.copy(noVacation = true), now, noHol) { it == LocalDate.of(2026, 12, 20) })
        // shifts 2 Früh (5:00) · 2 Spät (13:00) · 1 frei from Mon 14.12.: 17.12. Spät (passed at 20:00), 18.12. frei, 19.12. Früh
        val sh = a(6, 0).copy(repeat = AlarmRepeat.SHIFTS, from = start, shifts = listOf(
            AlarmRepeat.Shift("Früh", 2, 5 * 60), AlarmRepeat.Shift("Spät", 2, 13 * 60), AlarmRepeat.Shift("frei", 1, off = true)))
        assertEquals(LocalDateTime.of(2026, 12, 19, 5, 0), Clock.next(sh, now, noHol, noAway))
        assertEquals(LocalDateTime.of(2026, 12, 17, 13, 0), Clock.next(sh, LocalDateTime.of(2026, 12, 17, 6, 0), noHol, noAway))
        // holiday on 19.12. → 20.12. Früh
        assertEquals(LocalDateTime.of(2026, 12, 20, 5, 0),
            Clock.next(sh.copy(noHolidays = true), now, { it == LocalDate.of(2026, 12, 19) }, noAway))
        // all free: never; a repeating type never counts as once
        assertNull(Clock.next(sh.copy(shifts = listOf(AlarmRepeat.Shift("frei", 3, off = true))), now, noHol, noAway))
        assertEquals(false, d3.once)
        assertEquals(true, a(7, 0).once)
        // a stored date is ignored by other repeat types
        assertEquals(LocalDateTime.of(2026, 12, 20, 20, 0), Clock.next(d3.copy(date = LocalDate.of(2027, 5, 1).toEpochDay()), now, noHol, noAway))
    }

    @Test fun summerTime() {
        val berlin = java.time.ZoneId.of("Europe/Berlin")
        // every 2 days from Fri 26.03.2027; Sun 28.03. 02:30 does not exist → rings 03:30 summer time (01:30 UTC)
        val x = a(2, 30).copy(repeat = AlarmRepeat.DAYS, every = 2, from = LocalDate.of(2027, 3, 26).toEpochDay())
        val ms = Clock.nextMillis(x, LocalDateTime.of(2027, 3, 27, 12, 0), berlin)
        assertEquals(java.time.Instant.parse("2027-03-28T01:30:00Z").toEpochMilli(), ms)
        // the local time stays 05:30 across the change for a weekly-type alarm
        val y = a(5, 30, setOf(1)).copy(repeat = AlarmRepeat.WEEKS, every = 1, from = LocalDate.of(2027, 3, 22).toEpochDay())
        assertEquals(java.time.Instant.parse("2027-03-29T03:30:00Z").toEpochMilli(), Clock.nextMillis(y, LocalDateTime.of(2027, 3, 26, 12, 0), berlin))
    }

    @Test fun repeatJsonRoundTripAndOldFiles() {
        val sh = Alarm(5, 6, 0, repeat = AlarmRepeat.SHIFTS, from = LocalDate.of(2026, 12, 14).toEpochDay(),
            shifts = listOf(AlarmRepeat.Shift("Früh", 3, 330), AlarmRepeat.Shift("frei", 2, off = true)))
        assertEquals(sh, Alarm.fromJson(org.json.JSONObject(sh.toJson().toString())))
        val w = Alarm(6, 6, 0, setOf(1, 3), repeat = AlarmRepeat.WEEKS, every = 3, from = 20000L)
        assertEquals(w, Alarm.fromJson(org.json.JSONObject(w.toJson().toString())))
        // an alarm saved by an older version has none of the new keys
        val old = Alarm.fromJson(org.json.JSONObject("""{"id":7,"hour":7,"minute":15,"days":[1,2]}"""))!!
        assertEquals(AlarmRepeat.WEEKDAYS, old.repeat)
        assertEquals(setOf(1, 2), old.days)
        assertEquals(false, old.toJson().has("repeat"))
    }
}
