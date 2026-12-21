package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Templates with dates (picked together 16C) and own Urlaub days (8A). */
class TogetherTest {
    @Test fun dueDatesCountFromTheKeyDate() {
        val t = TaskTpl("Umzug", listOf(TplItem("Halteverbot", -30), TplItem("Kartons", -1), TplItem("Ohne Datum")))
        val d = ListTemplates.dueDates(t, LocalDate.of(2027, 3, 1))
        assertEquals(LocalDate.of(2027, 1, 30), d[0].second)
        assertEquals(LocalDate.of(2027, 2, 28), d[1].second)
        assertEquals(null, d[2].second)
        assertTrue(ListTemplates.dueDates(t, null).all { it.second == null })
    }

    @Test fun listBecomesTemplateWithOffsets() {
        val key = LocalDate.of(2027, 7, 10)
        val t = ListTemplates.fromTasks("Urlaub", listOf("Pass" to key.minusDays(30), "Packen" to key.minusDays(1), "Irgendwann" to null), key)
        assertEquals(listOf(-30, -1, null), t.items.map { it.offset })
        assertEquals(listOf<Int?>(null), ListTemplates.fromTasks("x", listOf("a" to key), null).items.map { it.offset })
    }

    @Test fun templatesSurviveJson() {
        val tasks = listOf(TaskTpl("Feier", listOf(TplItem("Einladen", -21), TplItem("Spülen")), "Feier"))
        val events = listOf(EventTpl("Yoga", "Yoga im Park", 90, false, listOf(30, 10), 0xFF33B679.toInt(), "Park", "FREQ=WEEKLY"))
        val (t, e) = ListTemplates.parse(ListTemplates.toJson(tasks, events))
        assertEquals(tasks, t)
        assertEquals(events, e)
        assertEquals(emptyList<TaskTpl>(), ListTemplates.parse("").first)
        assertEquals(emptyList<EventTpl>(), ListTemplates.parse("kaputt").second)
    }

    @Test fun offsetTexts() {
        assertEquals("30 Tage vorher", ListTemplates.offsetText(-30))
        assertEquals("am Stichtag", ListTemplates.offsetText(0))
        assertEquals("2 Tage danach", ListTemplates.offsetText(2))
    }

    @Test fun awayDaysFromPeriodsAndEvents() {
        assertTrue(Away.isAwayName("Urlaub Kroatien"))
        assertTrue(Away.isAwayName("Betriebsferien"))
        assertFalse(Away.isAwayName("Semester"))
        val from = LocalDate.of(2027, 7, 10).toEpochDay()
        val days = Away.daysOf(
            listOf(Triple("Urlaub", from, from + 2), Triple("Semester", from + 10, from + 20)),
            listOf(Triple("Urlaub Kroatien", LocalDate.of(2027, 8, 1), LocalDate.of(2027, 8, 2)), Triple("Zahnarzt", LocalDate.of(2027, 8, 5), LocalDate.of(2027, 8, 5))),
        )
        assertEquals(setOf(from, from + 1, from + 2, LocalDate.of(2027, 8, 1).toEpochDay(), LocalDate.of(2027, 8, 2).toEpochDay()), days)
    }

    @Test fun awayWordsInSeveralLanguagesAndOwnSwitch() {
        assertTrue(Away.isAwayName("Sommerferien"))
        assertTrue(Away.isAwayName("Holiday Spain"))
        assertTrue(Away.isAwayName("Vacances à Nice"))
        assertTrue(Away.isAwayName("Kesä loma"))
        assertTrue(Away.isAwayName("Отпуск"))
        // short words only at the start of a word
        assertFalse(Away.isAwayName("Paloma Geburtstag"))
        // an own list replaces the built-in one
        assertTrue(Away.isAwayName("Auszeit Harz", listOf("Auszeit")))
        assertFalse(Away.isAwayName("Urlaub", listOf("Auszeit")))
        // the period's switch wins over its name
        val from = LocalDate.of(2027, 7, 10).toEpochDay()
        val days = Away.daysOf(listOf(Triple("Auszeit", from, from), Triple("Urlaub", from + 5, from + 5)), emptyList()) { i -> i == 0 }
        assertEquals(setOf(from), days)
    }

    @Test fun alarmSkipsUrlaubDays() {
        val a = Alarm(1L, 6, 30, days = (1..7).toSet(), noVacation = true)
        val now = LocalDate.of(2027, 7, 9).atTime(20, 0)
        val away = setOf(LocalDate.of(2027, 7, 10), LocalDate.of(2027, 7, 11))
        val next = Clock.next(a, now, isHoliday = { false }, isAway = { it in away })
        assertEquals(LocalDate.of(2027, 7, 12).atTime(6, 30), next)
        assertEquals(LocalDate.of(2027, 7, 10).atTime(6, 30), Clock.next(a.copy(noVacation = false), now, isHoliday = { false }, isAway = { it in away }))
    }
}
