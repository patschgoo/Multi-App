package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class IcsTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private fun ms(y: Int, m: Int, d: Int, h: Int, mi: Int = 0, z: ZoneId = berlin) = LocalDateTime.of(y, m, d, h, mi).atZone(z).toInstant().toEpochMilli()

    private val series = """
        BEGIN:VCALENDAR
        BEGIN:VEVENT
        UID:abc@example.com
        DTSTART;TZID=Europe/Berlin:20270105T180000
        DTEND;TZID=Europe/Berlin:20270105T190000
        RRULE:FREQ=WEEKLY;BYDAY=TU
        EXDATE;TZID=Europe/Berlin:20270112T180000,20270119T180000
        EXDATE;TZID=Europe/Berlin:20270126T180000
        SUMMARY:Chor
        BEGIN:VALARM
        DESCRIPTION:Erinnerung
        TRIGGER:-PT15M
        END:VALARM
        END:VEVENT
        BEGIN:VEVENT
        UID:abc@example.com
        RECURRENCE-ID;TZID=Europe/Berlin:20270202T180000
        DTSTART;TZID=Europe/Berlin:20270203T190000
        DTEND;TZID=Europe/Berlin:20270203T200000
        SUMMARY:Chor (verschoben)
        END:VEVENT
        BEGIN:VEVENT
        UID:abc@example.com
        RECURRENCE-ID;TZID=Europe/Berlin:20270209T180000
        DTSTART;TZID=Europe/Berlin:20270209T180000
        STATUS:CANCELLED
        SUMMARY:Chor
        END:VEVENT
        BEGIN:VEVENT
        UID:gone@example.com
        DTSTART:20270301T090000Z
        STATUS:CANCELLED
        SUMMARY:Abgesagt
        END:VEVENT
        END:VCALENDAR
    """.trimIndent()

    @Test fun exceptionsCancelledAndMoved() {
        val evs = Ics.parse(series)
        assertEquals(2, evs.size)
        val master = evs.first { it.rrule != null }
        assertEquals("Chor", master.title)
        assertEquals("abc@example.com", master.uid)
        assertEquals("", master.description)   // the alarm's DESCRIPTION is not the event's
        assertEquals(listOf(ms(2027, 1, 12, 18), ms(2027, 1, 19, 18), ms(2027, 1, 26, 18), ms(2027, 2, 2, 18), ms(2027, 2, 9, 18)), master.exdates)
        val moved = evs.first { it.rrule == null }
        assertEquals("Chor (verschoben)", moved.title)
        assertEquals(ms(2027, 2, 3, 19), moved.start)
        assertEquals("abc@example.com#${ms(2027, 2, 2, 18)}", moved.uid)
        assertEquals(emptyList<Long>(), moved.exdates)
        assertEquals("20270112T170000Z,20270119T170000Z,20270126T170000Z,20270202T170000Z,20270209T170000Z", Ics.exdateValue(master))
    }

    @Test fun simpleEventAndAllDay() {
        val evs = Ics.parse("BEGIN:VEVENT\r\nDTSTART;VALUE=DATE:20271224\r\nSUMMARY:Heilig\r\n abend\r\nEND:VEVENT\r\n")
        assertEquals(1, evs.size)
        assertEquals("Heiligabend", evs[0].title)
        assertEquals(true, evs[0].allDay)
        assertEquals(LocalDateTime.of(2027, 12, 24, 0, 0).toInstant(ZoneOffset.UTC).toEpochMilli(), evs[0].start)
        assertNull(evs[0].uid)
        assertNull(Ics.exdateValue(evs[0]))
    }

    @Test fun offlineCalendarRules() {
        val tue = ms(2027, 1, 5, 18)   // a Tuesday
        assertEquals("FREQ=WEEKLY", LocalCal.normalizeRule("FREQ=WEEKLY;BYDAY=TU", tue, false))
        assertEquals("FREQ=WEEKLY", LocalCal.normalizeRule("FREQ=WEEKLY;INTERVAL=1;WKST=MO", tue, false))
        assertEquals("FREQ=DAILY", LocalCal.normalizeRule("FREQ=DAILY", tue, false))
        assertEquals("FREQ=MONTHLY", LocalCal.normalizeRule("FREQ=MONTHLY;BYMONTHDAY=5", tue, false))
        assertEquals("FREQ=YEARLY", LocalCal.normalizeRule("FREQ=YEARLY;BYMONTH=1;BYMONTHDAY=5", tue, false))
        assertEquals("FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR", LocalCal.normalizeRule("FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR", tue, false))
        assertEquals("FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR", LocalCal.normalizeRule("FREQ=DAILY;BYDAY=MO,TU,WE,TH,FR", tue, false))
        // own rules (every 2 weeks, two weekdays, an end, „first Monday“) are kept
        for (r in listOf("FREQ=WEEKLY;INTERVAL=2", "FREQ=DAILY;COUNT=3", "FREQ=DAILY;UNTIL=20270110T000000Z", "FREQ=WEEKLY;BYDAY=MO,WE",
                "FREQ=MONTHLY;BYDAY=1MO", "FREQ=WEEKLY;BYDAY=WE", "FREQ=MONTHLY;BYMONTHDAY=6", "FREQ=MONTHLY;BYDAY=MO,TU,WE,TH,FR;BYSETPOS=-1")) {
            assertEquals(r, LocalCal.normalizeRule(r, tue, false))
        }
        assertEquals("FREQ=WEEKLY;INTERVAL=2;COUNT=5", LocalCal.normalizeRule("FREQ=WEEKLY;WKST=SU;INTERVAL=2;COUNT=5;BYDAY=TU", tue, false))
        for (r in listOf("FREQ=HOURLY", "FREQ=YEARLY;BYWEEKNO=20", "FREQ=YEARLY;BYDAY=20MO", "FREQ=WEEKLY;BYDAY=XX", "FREQ=DAILY;COUNT=x", "")) {
            assertNull(r, LocalCal.normalizeRule(r, tue, false))
        }
    }
}
