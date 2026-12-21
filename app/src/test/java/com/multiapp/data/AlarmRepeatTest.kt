package com.multiapp.data

import com.multiapp.data.AlarmRepeat.Shift
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** Features 12: next-occurrence rules of alarms besides plain weekdays (pure function). */
class AlarmRepeatTest {
    private val mon = LocalDate.of(2026, 12, 21) // a Monday
    private fun first(repeat: Int, days: Set<Int> = emptySet(), every: Int = 2, from: LocalDate? = mon, shifts: List<Shift> = emptyList(),
                      after: LocalDate = mon, h: Int = 5, m: Int = 30): Pair<LocalDate, LocalTime>? {
        var d = after
        repeat(800) {
            AlarmRepeat.ringTime(repeat, days, every, from, shifts, h, m, d)?.let { return d to it }
            d = d.plusDays(1)
        }
        return null
    }
    private fun all(repeat: Int, days: Set<Int> = emptySet(), every: Int = 2, from: LocalDate? = mon, shifts: List<Shift> = emptyList(), n: Int = 28) =
        (0 until n).map { mon.plusDays(it.toLong()) }.filter { AlarmRepeat.ringTime(repeat, days, every, from, shifts, 5, 30, it) != null }

    @Test fun weekdaysAsBefore() {
        assertEquals(LocalTime.of(5, 30), AlarmRepeat.ringTime(0, setOf(1), 2, null, emptyList(), 5, 30, mon))
        assertNull(AlarmRepeat.ringTime(0, setOf(2), 2, null, emptyList(), 5, 30, mon))
        // no days: any day (rings once)
        assertEquals(LocalTime.of(5, 30), AlarmRepeat.ringTime(0, emptySet(), 2, null, emptyList(), 5, 30, mon))
    }

    @Test fun everyTwoWeeks() {
        // Mo + Mi every 2 weeks from the week of 21.12. (start date mid-week still counts the whole week)
        val r = all(AlarmRepeat.WEEKS, setOf(1, 3), 2, from = LocalDate.of(2026, 12, 23))
        assertEquals(listOf(mon, mon.plusDays(2), mon.plusDays(14), mon.plusDays(16)), r)
        // every 3 weeks, Friday, started two weeks ago: next is in a week
        assertEquals(LocalDate.of(2026, 12, 25),
            first(AlarmRepeat.WEEKS, setOf(5), 3, from = LocalDate.of(2026, 12, 4))?.first)
        assertEquals(LocalDate.of(2027, 1, 1),
            first(AlarmRepeat.WEEKS, setOf(5), 3, from = LocalDate.of(2026, 12, 11))?.first)
        // nothing before the start week
        assertEquals(LocalDate.of(2027, 1, 4), first(AlarmRepeat.WEEKS, setOf(1), 2, from = LocalDate.of(2027, 1, 6))?.first)
        // no days ticked: the start date's weekday
        assertEquals(listOf(mon.plusDays(3), mon.plusDays(17)), all(AlarmRepeat.WEEKS, emptySet(), 2, from = mon.plusDays(3)))
        // across the new year (week 53 / week 1)
        assertEquals(LocalDate.of(2027, 1, 4), first(AlarmRepeat.WEEKS, setOf(1), 2, after = mon.plusDays(1))?.first)
    }

    @Test fun everyNDays() {
        assertEquals(listOf(mon, mon.plusDays(3), mon.plusDays(6), mon.plusDays(9)), all(AlarmRepeat.DAYS, every = 3, n = 10))
        // started earlier: keeps the rhythm
        assertEquals(mon.plusDays(1), first(AlarmRepeat.DAYS, every = 3, from = mon.minusDays(2))?.first)
        // not before the start
        assertEquals(mon.plusDays(5), first(AlarmRepeat.DAYS, every = 3, from = mon.plusDays(5))?.first)
    }

    @Test fun shiftPattern() {
        val p = listOf(Shift("Früh", 3, 5 * 60 + 30), Shift("Spät", 3, 12 * 60 + 30), Shift("frei", 2, off = true))
        val r = (0 until 16).map { mon.plusDays(it.toLong()) }.map { AlarmRepeat.ringTime(AlarmRepeat.SHIFTS, emptySet(), 1, mon, p, 6, 0, it) }
        val e = LocalTime.of(5, 30); val l = LocalTime.of(12, 30)
        assertEquals(listOf(e, e, e, l, l, l, null, null, e, e, e, l, l, l, null, null), r)
        // a block without its own time rings at the alarm's time
        val q = listOf(Shift("Tag", 1), Shift("frei", 1, off = true))
        assertEquals(LocalTime.of(6, 0), AlarmRepeat.ringTime(AlarmRepeat.SHIFTS, emptySet(), 1, mon, q, 6, 0, mon.plusDays(2)))
        assertNull(AlarmRepeat.ringTime(AlarmRepeat.SHIFTS, emptySet(), 1, mon, q, 6, 0, mon.plusDays(3)))
        // before the start, without a start, all free: never
        assertNull(AlarmRepeat.ringTime(AlarmRepeat.SHIFTS, emptySet(), 1, mon, p, 6, 0, mon.minusDays(1)))
        assertNull(AlarmRepeat.ringTime(AlarmRepeat.SHIFTS, emptySet(), 1, null, p, 6, 0, mon))
        assertFalse(AlarmRepeat.canRing(AlarmRepeat.SHIFTS, listOf(Shift("frei", 2, off = true))))
        assertTrue(AlarmRepeat.canRing(AlarmRepeat.SHIFTS, p))
        // a year later still in step: 365 % 8 = 5 → day 6 of the cycle = frei
        assertNull(AlarmRepeat.ringTime(AlarmRepeat.SHIFTS, emptySet(), 1, mon, p, 6, 0, mon.plusDays(366)))
        assertEquals("Spät", AlarmRepeat.shiftOn(mon, p, mon.plusDays(365))?.label)
        assertEquals("3 Früh · 3 Spät · 2 frei", AlarmRepeat.shiftsText(p))
    }
}
