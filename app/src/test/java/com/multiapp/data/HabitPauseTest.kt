package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class HabitPauseTest {
    private val today = LocalDate.of(2026, 12, 20)
    private fun days(vararg back: Int) = back.map { today.minusDays(it.toLong()).toEpochDay() }.toSet()

    @Test fun pauseKeepsTheStreak() {
        // done 10..8 days ago, holiday 7..1 days ago, done today again
        val h = Habit(name = "Laufen", created = today.minusDays(20).toEpochDay(), done = days(10, 9, 8, 0),
            pauses = listOf(today.minusDays(7).toEpochDay() to today.minusDays(1).toEpochDay()))
        assertEquals(4, HabitMath.streak(h, today))
        assertEquals(4, HabitMath.best(h, today))
    }

    @Test fun withoutPauseTheStreakBreaks() {
        val h = Habit(name = "Laufen", created = today.minusDays(20).toEpochDay(), done = days(10, 9, 8, 0))
        assertEquals(1, HabitMath.streak(h, today))
    }

    @Test fun switchingThePause() {
        val h = Habit(name = "Lesen", created = today.minusDays(30).toEpochDay(), done = days(5))
        val on = h.withPause(true, today.minusDays(4))
        val off = on.withPause(false, today)
        assertEquals(listOf(today.minusDays(4).toEpochDay() to today.minusDays(1).toEpochDay()), off.pauses)
        assertEquals(true, off.pausedOn(today.minusDays(2)))
        assertEquals(false, off.pausedOn(today))
    }
}
