package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SecondCheckTest {
    @Test fun coverPathsComeToThisPhone() {
        val esc = "{\"cover\":{\"one\":\"\\/data\\/user\\/10\\/com.multiapp\\/files\\/libcovers\\/1.jpg\",\"b\":\"x\"}}"
        val o = org.json.JSONObject(Backup.herePaths(esc, "/data/user/0/com.multiapp/files"))
        assertEquals("/data/user/0/com.multiapp/files/libcovers/1.jpg", o.getJSONObject("cover").getString("one"))
        val plain = org.json.JSONObject(Backup.herePaths("{\"c\":\"/a/files/audiocovers/2.png\"}", "/f"))
        assertEquals("/f/audiocovers/2.png", plain.getString("c"))
    }

    @Test fun snoozesKeep() {
        val l = listOf(Snoozes.Item("task", 5, 100, "Milch \"heute\""), Snoozes.Item("note", 6, 200, ""))
        assertEquals(l, Snoozes.parse(Snoozes.text(l)))
        assertTrue(Snoozes.parse("kaputt").isEmpty())
    }

    @Test fun skippedHabitRingsTomorrow() {
        val d = LocalDate.of(2026, 12, 22)
        val h = Habit(id = 1, name = "Lesen", remind = 20 * 60, created = d.minusDays(9).toEpochDay())
        val now = d.atTime(9, 0)
        assertEquals(d.atTime(20, 0), Habits.nextRing(h, now))
        val s = HabitMath.setSkipped(h, d, true)
        assertEquals(d.plusDays(1).atTime(20, 0), Habits.nextRing(s, now))
        assertFalse(s.counts(d)); assertFalse(s.openOn(d)); assertTrue(h.counts(d))
    }

    /** „1× pro Monat“, ticked early: the next reminder is weeks away, not never. */
    @Test fun monthlyHabitRingsNextMonth() {
        val d = LocalDate.of(2026, 12, 2)
        val h = Habit(id = 1, name = "Filter", remind = 20 * 60, created = d.minusDays(90).toEpochDay(), per = 2, times = 1, done = setOf(d.toEpochDay()))
        val at = Habits.nextRing(h, d.atTime(21, 0))
        assertTrue("$at", at != null && at.toLocalDate() > d.plusDays(14))
        val p = Habit(id = 2, name = "Laufen", remind = 20 * 60, created = d.minusDays(9).toEpochDay(), pauses = listOf(d.toEpochDay() to d.plusDays(30).toEpochDay()))
        assertEquals(d.plusDays(31).atTime(20, 0), Habits.nextRing(p, d.atTime(9, 0)))
    }
}
