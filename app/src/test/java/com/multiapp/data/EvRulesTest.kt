package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Own repeat rules of appointments: every n weeks, by weekday, with an end. */
class EvRulesTest {
    private val tue = LocalDate.of(2027, 1, 5)
    private val berlin = ZoneId.of("Europe/Berlin")
    private fun ms(d: LocalDate) = d.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    private fun days(start: LocalDate, rule: String, to: LocalDate, from: LocalDate = start): List<String> {
        val e = LocalEvent(title = "x", begin = ms(start), end = ms(start.plusDays(1)), allDay = true, rrule = rule)
        return LocalCal.occurrences(e, ms(from), ms(to)).map { LocalDateTime.ofEpochSecond(it / 1000, 0, ZoneOffset.UTC).toLocalDate().toString().drop(5) }
    }

    @Test fun rulesAndBack() {
        for (r in listOf(RepeatRule(1, 'd'), RepeatRule(3, 'd', count = 4), RepeatRule(2, 'w', setOf(2)), RepeatRule(1, 'w', setOf(1, 3)),
            RepeatRule(1, 'w', setOf(1, 2, 3, 4, 5), until = tue.plusDays(40).toEpochDay()), RepeatRule(1, 'm'), RepeatRule(2, 'm', setOf(2), nth = 1),
            RepeatRule(1, 'm', setOf(2), nth = -1), RepeatRule(1, 'y', until = tue.plusYears(3).toEpochDay()))) for (allDay in listOf(true, false)) {
            val s = EvRules.toRule(r, tue, allDay, berlin)
            assertEquals(s, r, EvRules.fromRule(s, tue, berlin))
            assertEquals(s, LocalCal.normalizeRule(s, ms(tue), true))
        }
        assertEquals("FREQ=WEEKLY", EvRules.toRule(RepeatRule(1, 'w', setOf(2)), tue, true))
        assertEquals("FREQ=MONTHLY;BYDAY=-1TU", EvRules.toRule(RepeatRule(1, 'm', setOf(2), nth = -1), tue, true))
        assertEquals("FREQ=DAILY;UNTIL=20270110T225959Z", EvRules.toRule(RepeatRule(1, 'd', until = LocalDate.of(2027, 1, 10).toEpochDay()), tue, false, berlin))
        assertNull(EvRules.fromRule("FREQ=MONTHLY;BYDAY=MO,TU;BYSETPOS=1", tue))
    }

    @Test fun words() {
        assertEquals("Wöchentlich", EvRules.label("FREQ=WEEKLY", tue))
        assertEquals("Alle 2 Wochen", EvRules.label("FREQ=WEEKLY;INTERVAL=2", tue))
        assertEquals("Jede Woche am Mo., Mi.", EvRules.label("FREQ=WEEKLY;BYDAY=MO,WE", tue))
        assertEquals("Jeden Monat am 1. Dienstag", EvRules.label("FREQ=MONTHLY;BYDAY=1TU", tue))
        assertEquals("Jeden Monat am letzten Freitag", EvRules.label("FREQ=MONTHLY;BYDAY=-1FR", tue))
        assertEquals("Täglich, 10-mal", EvRules.label("FREQ=DAILY;COUNT=10", tue))
        assertEquals("Werktags, bis 31.01.2027", EvRules.label("FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR;UNTIL=20270131", tue))
        assertEquals("Besondere Wiederholung", EvRules.label("FREQ=HOURLY", tue))
    }

    @Test fun offlineCalendarRepeatsThem() {
        val end = LocalDate.of(2027, 3, 1)
        assertEquals(listOf("01-05", "01-19", "02-02", "02-16"), days(tue, "FREQ=WEEKLY;INTERVAL=2", end))
        assertEquals(listOf("02-16"), days(tue, "FREQ=WEEKLY;INTERVAL=2", end, LocalDate.of(2027, 2, 10)))
        assertEquals(listOf("01-05", "01-07", "01-12"), days(tue, "FREQ=WEEKLY;BYDAY=TU,TH;COUNT=3", end))
        assertEquals(listOf("01-05", "02-02"), days(tue, "FREQ=MONTHLY;BYDAY=1TU", end))
        assertEquals(listOf("01-26", "02-23"), days(LocalDate.of(2027, 1, 26), "FREQ=MONTHLY;BYDAY=-1TU", end))
        assertEquals(listOf("01-05", "01-08", "01-11"), days(tue, "FREQ=DAILY;INTERVAL=3;UNTIL=20270111", end))
        // the last workday of the month
        assertEquals(listOf("01-29", "02-26"), days(LocalDate.of(2027, 1, 29), "FREQ=MONTHLY;BYDAY=MO,TU,WE,TH,FR;BYSETPOS=-1", end))
        // weeks begin on Sunday: Sunday 17 and Tuesday 19 belong together
        assertEquals(listOf("01-05", "01-17", "01-19", "01-31", "02-02"), days(tue, "FREQ=WEEKLY;INTERVAL=2;BYDAY=TU,SU;WKST=SU", LocalDate.of(2027, 2, 10)))
        // every 2 months on the 31st keeps the month's last day, like the plain monthly rule
        assertEquals(listOf("01-31", "03-31", "05-31", "07-31", "09-30"), days(LocalDate.of(2027, 1, 31), "FREQ=MONTHLY;INTERVAL=2", LocalDate.of(2027, 10, 31)))
    }

    @Test fun startsOnItsOwnDay() {
        assertEquals(LocalDate.of(2027, 1, 26), EvRules.firstOn(RepeatRule(1, 'm', setOf(2), nth = -1), tue))
        assertEquals(tue, EvRules.firstOn(RepeatRule(1, 'm', setOf(2), nth = 1), tue))
        assertEquals(LocalDate.of(2027, 2, 2), EvRules.firstOn(RepeatRule(1, 'm', setOf(2), nth = 1), tue.plusDays(1)))
        assertEquals(LocalDate.of(2027, 1, 6), EvRules.firstOn(RepeatRule(1, 'w', setOf(1, 3)), tue))
        // a fifth Tuesday only comes in some months
        assertEquals(LocalDate.of(2027, 3, 30), EvRules.firstOn(RepeatRule(1, 'm', setOf(2), nth = 5), tue))
    }

    @Test fun movedSeriesTakesItsWeekdaysAlong() {
        assertEquals("FREQ=WEEKLY;BYDAY=WE,FR;COUNT=6", EvRules.moved("FREQ=WEEKLY;BYDAY=TU,TH;COUNT=6", tue, tue.plusDays(1)))
        assertEquals("FREQ=MONTHLY;BYDAY=2TU", EvRules.moved("FREQ=MONTHLY;BYDAY=1TU", tue, tue.plusDays(7)))
        assertEquals("FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR", EvRules.moved("FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR", tue, tue.plusDays(1)))
        assertEquals("FREQ=DAILY", EvRules.moved("FREQ=DAILY", tue, tue.plusDays(1)))
    }

    @Test fun countsWhatIsBefore() {
        val e = LocalEvent(title = "x", begin = ms(tue), end = ms(tue.plusDays(1)), allDay = true, rrule = "FREQ=WEEKLY;COUNT=5")
        assertEquals(0, LocalCal.countBefore(e, ms(tue)))
        assertEquals(2, LocalCal.countBefore(e, ms(tue.plusWeeks(2))))
    }
}
