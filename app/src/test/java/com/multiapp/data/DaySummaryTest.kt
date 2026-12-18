package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DaySummaryTest {
    private val fri = LocalDate.of(2026, 12, 18)

    @Test fun readsTheCardInItsOrder() {
        val t = DaySummary.text(DaySummary.Input(
            date = fri, order = listOf("ev", "tk", "cd", "nt"),
            events = listOf(DaySummary.Event("Zahnarzt", false, 9, 30), DaySummary.Event("Urlaub", true), DaySummary.Event("Essen", false, 19, 0)),
            tasks = listOf("Einkaufen", "Steuer machen!"),
            countdown = listOf(DaySummary.Count("Weihnachten", "noch 6 Tage")),
        ))
        assertEquals(listOf(
            "Dein Tag am Freitag, 18. Dezember.",
            "Heute 3 Termine.", "Um 9 Uhr 30: Zahnarzt.", "Ganztägig: Urlaub.", "Um 19 Uhr: Essen.",
            "2 Aufgaben für heute.", "Einkaufen.", "Steuer machen!",
            "Weihnachten: noch 6 Tage.",
        ), t.lines())
    }

    @Test fun emptyPartsSayNothingPlanned() {
        val t = DaySummary.text(DaySummary.Input(date = fri))
        assertTrue(t.contains("Heute keine Termine."))
        assertTrue(t.contains("Keine Aufgaben für heute."))
        assertFalse(t.contains("Countdown"))
    }

    @Test fun onlyPartsThatAreOn() {
        val t = DaySummary.text(DaySummary.Input(date = fri, showEvents = false, showCountdown = false,
            events = listOf(DaySummary.Event("Geheim", false, 8, 0)), tasks = listOf("Eine")))
        assertFalse(t.contains("Geheim"))
        assertTrue(t.contains("Eine Aufgabe für heute.\nEine."))
        val none = DaySummary.text(DaySummary.Input(date = fri, showEvents = false, showTasks = false, showCountdown = false))
        assertTrue(none.endsWith("nichts zum Vorlesen eingeschaltet."))
    }

    @Test fun calendarNotConnectedIsSkipped() {
        val t = DaySummary.text(DaySummary.Input(date = fri, calendarMissing = true))
        assertFalse(t.contains("Termine"))
    }

    @Test fun shortLabelsInFullWords() {
        assertEquals("in einer Stunde", DaySummary.label("in 1 Std."))
        assertEquals("in 3 Stunden", DaySummary.label("in 3 Std."))
        assertEquals("in 12 Minuten", DaySummary.label("in 12 Min."))
        assertEquals("morgen", DaySummary.label("morgen"))
        assertEquals("9 Uhr", DaySummary.time(9, 0))
        assertEquals("14 Uhr 5", DaySummary.time(14, 5))
    }

    @Test fun spokenTextSplitsIntoTheSameSentences() {
        val t = DaySummary.text(DaySummary.Input(date = fri, events = listOf(DaySummary.Event("Zahnarzt", false, 9, 30))))
        val s = ReadText.split(t).map { t.substring(it.start, it.end) }
        assertEquals("Dein Tag am Freitag, 18. Dezember.", s[0])
        assertEquals(t.lines().size, s.size)
    }
}
