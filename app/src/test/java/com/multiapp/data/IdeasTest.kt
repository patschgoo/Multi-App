package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class IdeasTest {
    private val today = LocalDate.of(2026, 12, 17) // Thursday

    @Test fun dateParseGerman() {
        val r = DateParse.parse("Zahnarzt morgen 9 Uhr !", today = today)
        assertEquals(today.plusDays(1), r.date)
        assertEquals(LocalTime.of(9, 0), r.time)
        assertTrue(r.important)
        assertEquals("Zahnarzt", r.title)
    }

    @Test fun dateParseWeekdayAndList() {
        val r = DateParse.parse("Müll rausbringen Montag #Haushalt", lists = listOf("Haushalt"), today = today)
        assertEquals(LocalDate.of(2026, 12, 21), r.date)
        assertEquals("Haushalt", r.list)
        assertEquals("Müll rausbringen", r.title)
    }

    @Test fun dateParseNumeric() {
        val r = DateParse.parse("Geschenk kaufen 24.12.", today = today)
        assertEquals(LocalDate.of(2026, 12, 24), r.date)
    }

    @Test fun dateParseNothing() {
        val r = DateParse.parse("Milch kaufen", today = today)
        assertNull(r.date); assertNull(r.time)
        assertEquals("Milch kaufen", r.title)
    }

    @Test fun repeatEveryTwoWeeksOnDays() {
        val rule = RepeatRule(2, 'w', setOf(1, 5))
        val mon = LocalDate.of(2026, 12, 14)
        val fri = rule.next(mon)
        assertEquals(LocalDate.of(2026, 12, 18), fri)
        assertEquals(LocalDate.of(2026, 12, 28), rule.next(fri))
    }

    @Test fun repeatCountEnds() {
        val rule = RepeatRule(1, 'd', count = 2)
        val (n, key) = rule.after(today, today)!!
        assertEquals(today.plusDays(1), n)
        assertNull(RepeatRule.of(key)!!.after(n, n))
    }

    @Test fun repeatCountSkippedDatesCount() {
        // 5 times daily (count includes the current date, see repeatCountEnds), ticked off 2 days late:
        // the missed date yesterday counts, so today, tomorrow and the day after are left
        val rule = RepeatRule(1, 'd', count = 5)
        val (n, key) = rule.after(today.minusDays(2), today)!!
        assertEquals(today, n)
        assertEquals(3, RepeatRule.of(key)!!.count)
    }

    @Test fun repeatKeyRoundTrip() {
        val r = RepeatRule(3, 'm', until = today.plusYears(1).toEpochDay(), fromDone = true)
        assertEquals(r, RepeatRule.of(r.key()))
        assertEquals(RepeatRule(1, 'w', setOf(1, 2, 3, 4, 5)), RepeatRule.of("weekdays"))
    }

    @Test fun repeatMonthlyStaysAtMonthEnd() {
        val rule = RepeatRule(1, 'm')
        val (feb, k1) = rule.after(LocalDate.of(2027, 1, 31), LocalDate.of(2027, 1, 31))!!
        assertEquals(LocalDate.of(2027, 2, 28), feb)
        val (mar, _) = RepeatRule.of(k1)!!.after(feb, feb)!!
        assertEquals(LocalDate.of(2027, 3, 31), mar)
    }

    @Test fun repeatOverdueCatchesUp() {
        val (n, _) = RepeatRule(1, 'w').after(today.minusWeeks(3), today)!!
        assertTrue(!n.isBefore(today))
        assertEquals(today, n)
    }

    @Test fun easter() {
        assertEquals(LocalDate.of(2026, 4, 5), Holidays.easter(2026))
        assertEquals(LocalDate.of(2027, 3, 28), Holidays.easter(2027))
        assertEquals(LocalDate.of(2026, 4, 12), Holidays.orthodoxEaster(2026))
        assertEquals(LocalDate.of(2027, 5, 2), Holidays.orthodoxEaster(2027))
    }
}
