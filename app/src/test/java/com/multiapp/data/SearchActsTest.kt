package com.multiapp.data

import com.multiapp.data.SearchActs.Act
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class SearchActsTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val now = LocalTime.of(14, 0)
    private fun acts(q: String) = SearchActs.of(q, now, today, mapOf("EUR" to 1.0, "USD" to 1.25))
    private fun first(q: String) = acts(q).firstOrNull()
    private fun min(q: String) = (first(q) as Act.Timer).ms / 1000
    private fun res(q: String) = (first(q) as Act.Result).answer

    @Test fun timers() {
        assertEquals(600, min("timer 10 min"))
        assertEquals(600, min("Timer 10"))
        assertEquals(5400, min("timer 1 h 30"))
        assertEquals(5400, min("timer 1,5 std"))
        assertEquals(90, min("timer 1:30"))
        assertEquals(90, min("timer 90 sek"))
        assertEquals(1800, min("timer halbe stunde"))
        assertEquals(900, min("timer viertelstunde"))
        assertEquals(600, min("timer zehn minuten"))
        assertEquals(300, min("5 min timer"))
        assertEquals(Act.Timer(480_000, "Nudeln"), first("timer 8 min nudeln"))
        assertEquals(Act.Timer(480_000, "Nudeln"), first("timer 8 nudeln"))
        assertEquals(null, first("timer"))
        assertEquals(null, first("timer für sport"))
    }

    @Test fun alarms() {
        assertEquals(Act.Wake(LocalTime.of(6, 30), null, ""), first("Wecker 6:30"))
        assertEquals(Act.Wake(LocalTime.of(6, 30), null, ""), first("wecker 6.30"))
        assertEquals(Act.Wake(LocalTime.of(6, 0), null, ""), first("wecker 6"))
        assertEquals(Act.Wake(LocalTime.of(7, 0), null, ""), first("weck mich um 7 Uhr"))
        assertEquals(Act.Wake(LocalTime.of(6, 30), null, ""), first("wecker halb sieben"))
        assertEquals(Act.Wake(LocalTime.of(6, 30), null, "Sport"), first("wecker 6:30 sport"))
        assertEquals(Act.Wake(LocalTime.of(6, 30), today.plusDays(1), ""), first("wecker morgen 6:30"))
        assertEquals(Act.Wake(LocalTime.of(14, 20), null, ""), first("wecker in 20 min"))
        assertEquals(null, first("wecker ton"))
    }

    @Test fun sums() {
        assertEquals("9,48", res("49,90 · 19 %"))
        assertEquals("9,48", res("19 % von 49,90"))
        assertEquals("15", res("5*3"))
        assertEquals("15", res("5 x 3 ="))
        assertEquals("1.250", res("1000+250"))
        assertEquals("48", res("12 mal 4"))
        for (q in listOf("2024-12-24", "0151-2345678", "9:30", "24.12.2024", "123", "mp3", "030/12345", "Rechnung 12", "+49 151 23")) assertTrue(q, acts(q).none { it is Act.Result })
    }

    @Test fun units() {
        assertEquals("8,047 km", res("5 mi in km"))
        assertEquals("8,047 km", res("5 Meilen in Kilometer"))
        assertEquals("212 °F", res("100 °c in °f"))
        assertEquals("120 min", res("2 Stunden in Minuten"))
        assertEquals("1.000 MB", res("1 gb in mb"))
        assertEquals("10,00 USD", res("8 euro in dollar"))
        assertEquals(null, SearchActs.of("8 euro in dollar", now, today).firstOrNull())
        assertEquals(null, first("5 Tage in Rom"))
    }

    @Test fun plans() {
        assertEquals(listOf(Act.Event("Zahnarzt", today.plusDays(1), LocalTime.of(9, 0)), Act.ToDo("Zahnarzt", today.plusDays(1), LocalTime.of(9, 0))), acts("Zahnarzt morgen 9 Uhr"))
        assertEquals(Act.ToDo("Milch kaufen", today.plusDays(1), null), first("milch kaufen morgen"))
        assertEquals(Act.ToDo("Milch kaufen", null, null), first("Aufgabe Milch kaufen"))
        assertEquals(Act.Memo("Idee für Lea"), first("Notiz idee für Lea"))
        for (q in listOf("Rechnung", "Urlaub Kroatien", "morgen", "Mai", "9 Uhr", "Rechnung 12.3.2024", "notiz")) assertEquals(q, emptyList<Act>(), acts(q))
    }

    @Test fun switches() {
        assertEquals(Act.Theme(2), first("dunkel an"))
        assertEquals(Act.Theme(1), first("dunkelmodus aus"))
        assertEquals(Act.Theme(1), first("hell an"))
        assertEquals(Act.Black(true), first("tiefschwarz an"))
        assertEquals(null, first("dunkel"))
    }

    @Test fun examplesAllWork() = SearchActs.examples.forEach { assertTrue(it, acts(it).isNotEmpty()) }
}
