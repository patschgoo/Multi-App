package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Features 10C (tags, views) and 11C (habit goals per week, amounts, skipped days). */
class FeaturesW19Test {
    private fun d(m: Int, day: Int) = LocalDate.of(2026, m, day)

    @Test fun tagsFromTitle() {
        assertEquals(listOf("büro", "einkaufen"), TaskTags.of("Druckerpapier @büro morgen @Einkaufen"))
        assertEquals("Druckerpapier morgen", TaskTags.strip("Druckerpapier @büro morgen"))
        // an e-mail address is no tag
        assertTrue(TaskTags.of("Mail an a@b.de").isEmpty())
        assertEquals("@büro", TaskTags.strip("@büro"))
    }

    @Test fun viewMatches() {
        val t = Task(title = "Bericht @büro", due = 100, prio = 2)
        assertTrue(TaskView("Büro", "tag", "büro").matches(t, 100))
        assertTrue(TaskView("Heute", "due", "heute").matches(t, 100))
        assertFalse(TaskView("Überfällig", "due", "ueberfaellig").matches(t, 100))
        assertTrue(TaskView("Wichtig+", "prio", "2").matches(t, 100))
        assertFalse(TaskView("Hoch", "prio", "3").matches(t, 100))
    }

    @Test fun threeTimesAWeek() {
        val done = setOf(d(12, 1), d(12, 2), d(12, 3), d(12, 7), d(12, 9), d(12, 11), d(12, 14)).map { it.toEpochDay() }.toSet()
        val h = Habit(name = "Sport", created = d(11, 30).toEpochDay(), done = done, per = 1, times = 3)
        val today = d(12, 16)
        // this week only once so far: still open, and it doesn't break the streak
        assertTrue(h.due(today))
        assertEquals(2, HabitMath.streak(h, today))
        // a week with the goal reached: the other days are free
        assertFalse(h.due(d(12, 8)))
        assertEquals(2, HabitMath.best(h, today))
    }

    @Test fun measurableAndSkipped() {
        val today = d(12, 16)
        var h = Habit(name = "Wasser", created = d(12, 10).toEpochDay(), measurable = true, goal = 2.0, unit = "l")
        h = HabitMath.setAmount(h, today, 1.5)
        assertFalse(h.doneOn(today))
        h = HabitMath.setAmount(h, today, 2.0)
        assertTrue(h.doneOn(today))
        // yesterday skipped: the streak goes on over it
        h = HabitMath.setAmount(h, today.minusDays(2), 2.5)
        h = HabitMath.setSkipped(h, today.minusDays(1), true)
        assertTrue(h.pausedOn(today.minusDays(1)))
        assertEquals(2, HabitMath.streak(h, today))
        val back = Habit.from(h.toJson())
        assertEquals(h.amounts, back.amounts)
        assertEquals(h.skipped, back.skipped)
        assertEquals("l", back.unit)
    }
}
