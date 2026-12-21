package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Writing .ics (picked together 11A): what is written reads back the same. */
class IcsWriteTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private fun ms(y: Int, m: Int, d: Int, h: Int, mi: Int = 0, z: ZoneId = berlin) = LocalDateTime.of(y, m, d, h, mi).atZone(z).toInstant().toEpochMilli()
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test fun timedEventRoundTrip() {
        val e = IcsEvent("Zahnarzt; Kontrolle, kurz", "Praxis Dr. Lang\nHauptstr. 1", "Mit \\ Rückfragen", ms(2027, 3, 4, 7, 30), ms(2027, 3, 4, 8, 0),
            false, "Europe/Berlin", null, uid = "abc@x", alarms = listOf(60, 15))
        val text = Ics.write(listOf(e), now = 0L)
        assertTrue(text.contains("BEGIN:VALARM"))
        assertTrue(text.contains("TRIGGER:-PT15M"))
        val back = Ics.parse(text).single()
        assertEquals(e.title, back.title)
        assertEquals(e.location, back.location)
        assertEquals(e.description, back.description)
        assertEquals(e.start, back.start)
        assertEquals(e.end, back.end)
        assertEquals(false, back.allDay)
        assertEquals("abc@x", back.uid)
    }

    @Test fun allDayEvent() {
        val e = IcsEvent("Urlaub Kroatien", "", "", day(2027, 7, 10), day(2027, 7, 24), true, "UTC", null)
        val text = Ics.write(listOf(e), now = 0L)
        assertTrue(text.contains("DTSTART;VALUE=DATE:20270710"))
        assertTrue(text.contains("DTEND;VALUE=DATE:20270724"))
        val back = Ics.parse(text).single()
        assertEquals(e.start, back.start)
        assertEquals(e.end, back.end)
        assertEquals(true, back.allDay)
    }

    @Test fun seriesKeepsTimeZoneAndExdates() {
        val ex = listOf(ms(2027, 1, 12, 18), ms(2027, 1, 19, 18))
        val e = IcsEvent("Chor", "", "", ms(2027, 1, 5, 18), ms(2027, 1, 5, 19), false, "Europe/Berlin", "FREQ=WEEKLY;BYDAY=TU", exdates = ex)
        val text = Ics.write(listOf(e), now = 0L)
        assertTrue(text.contains("DTSTART;TZID=Europe/Berlin:20270105T180000"))
        val back = Ics.parse(text).single()
        assertEquals("FREQ=WEEKLY;BYDAY=TU", back.rrule)
        assertEquals("Europe/Berlin", back.tz)
        assertEquals(ex, back.exdates)
        assertEquals(e.start, back.start)
    }

    @Test fun longLinesAreFoldedAndReadBack() {
        val long = "Ä".repeat(100) + " Ende"
        val e = IcsEvent(long, "", "", ms(2027, 5, 1, 9), ms(2027, 5, 1, 10), false, "UTC", null)
        val text = Ics.write(listOf(e), now = 0L)
        text.split("\r\n").forEach { assertTrue("line too long: $it", it.toByteArray(Charsets.UTF_8).size <= 75) }
        assertEquals(long, Ics.parse(text).single().title)
    }

    @Test fun severalEvents() {
        val list = (1..3).map { IcsEvent("T$it", "", "", ms(2027, 2, it, 10), ms(2027, 2, it, 11), false, "UTC", null) }
        assertEquals(listOf("T1", "T2", "T3"), Ics.parse(Ics.write(list, now = 0L)).map { it.title })
    }
}
