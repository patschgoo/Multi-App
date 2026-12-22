package com.multiapp.data

import com.multiapp.data.AlarmText.Piece
import com.multiapp.data.AlarmText.Toggle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AlarmTextTest {
    private val week = (1..5).toSet()

    /** Google's clock as in the person's picture: the days stand above the time. */
    private fun google(vararg rows: Triple<String, String, Boolean?>): Pair<List<Piece>, List<Toggle>> {
        val p = arrayListOf(Piece("11:25", 60, 40, 170, 80), Piece("Wecker", 60, 150, 300, 210))
        val t = ArrayList<Toggle>()
        rows.forEachIndexed { i, (time, days, on) ->
            val y = 300 + i * 260
            p += Piece(days, 90, y, 260, y + 38)
            p += Piece(time, 90, y + 60, 360, y + 160)
            t += Toggle(y + 110, on)
        }
        return p to t
    }

    @Test fun googleClock() {
        val (p, t) = google(Triple("05:20", "Mo.–Fr.", false), Triple("05:25", "Mo.-Fr.", false), Triple("O5:3O", "Mo, Di, Sa", true), Triple("08:30", "Morgen", true))
        assertTrue(AlarmText.isClock(p))
        val f = AlarmText.clock(p, t)
        assertEquals(listOf(5 to 20, 5 to 25, 5 to 30, 8 to 30), f.map { it.hour to it.minute })
        assertEquals(listOf(week, week, setOf(1, 2, 6), emptySet<Int>()), f.map { it.days.toSet() })
        assertEquals(listOf(false, false, true, true), f.map { it.on })
        assertTrue(f.all { it.doubt == null && it.label.isEmpty() })
    }

    @Test fun samsungWithNameAndPm() {
        val p = listOf(Piece("Arbeit", 60, 300, 200, 335), Piece("6:45", 60, 345, 250, 430), Piece("AM", 260, 390, 310, 425), Piece("Mo Di Mi Do Fr", 600, 370, 820, 400),
            Piece("9:10", 60, 645, 250, 730), Piece("PM", 260, 690, 310, 725), Piece("Every weekend", 600, 670, 820, 700))
        val f = AlarmText.clock(p)
        assertEquals(listOf(6 to 45, 21 to 10), f.map { it.hour to it.minute })
        assertEquals("Arbeit", f[0].label)
        assertEquals(week, f[0].days.toSet())
        assertEquals(setOf(6, 7), f[1].days.toSet())
        assertNotNull(f[0].doubt)
    }

    @Test fun coveredTimeIsNotTicked() {
        val (p, t) = google(Triple("05:0", "Mo.–Fr.", false), Triple("05:20", "Mo.–Fr.", false))
        val f = AlarmText.clock(p, t)
        assertTrue(f[0].partial); assertFalse(f[0].pick); assertTrue(f[1].pick)
        // a second picture shows it whole
        val (p2, t2) = google(Triple("05:05", "Mo.–Fr.", false), Triple("05:20", "Mo.–Fr.", false))
        val m = AlarmText.merge(f + AlarmText.clock(p2, t2))
        assertEquals(listOf(5 to 5, 5 to 20), m.map { it.hour to it.minute })
        assertTrue(m.none { it.partial })
    }

    @Test fun sameTimeOnOtherDaysStays() {
        val a = AlarmText.Found(6, 0, week, on = true); val b = AlarmText.Found(6, 0, setOf(6), on = false)
        assertEquals(2, AlarmText.merge(listOf(a, b, a)).size)
    }

    @Test fun shiftPlan() {
        val rows = listOf("Schichtplan KW 53", "Mo  06:00 – 14:00", "Di  06:00 – 14:00", "Mi  frei", "Do  14:00 – 22:00")
        val f = AlarmText.plan(rows)
        assertEquals(listOf(Triple(6, setOf(1, 2), true), Triple(14, setOf(4), true), Triple(14, setOf(1, 2), false), Triple(22, setOf(4), false)),
            f.map { Triple(it.hour, it.days.toSet(), it.pick) })
    }

    @Test fun planWithDatesAndHours() {
        val today = LocalDate.of(2026, 12, 22)
        val f = AlarmText.plan(listOf("23.12.  Früh 6.30 Uhr", "2.1. 8 – 16 Uhr", "20.12.2026 07:15"), today)
        assertEquals(listOf(LocalDate.of(2026, 12, 23), LocalDate.of(2027, 1, 2)), f.filter { it.pick }.map { LocalDate.ofEpochDay(it.date!!) })
        assertEquals(6 to 30, f[0].let { it.hour to it.minute })
        assertEquals("Früh", f[0].label)
        assertEquals("Das Datum ist vorbei", f.first { it.hour == 7 }.doubt)
    }

    @Test fun ordinaryWordsAreNoDays() {
        val f = AlarmText.plan(listOf("so um 18:00 mit Anna essen, do it"))
        assertEquals(1, f.size); assertTrue(f[0].days.isEmpty()); assertEquals("Kein Tag erkannt", f[0].doubt)
    }

    @Test fun rowsJoinColumns() = assertEquals(listOf("Mo  06:00", "Di  07:00"),
        AlarmText.rows(listOf(Piece("06:00", 300, 10, 400, 40), Piece("Di", 10, 60, 50, 90), Piece("Mo", 10, 12, 50, 42), Piece("07:00", 300, 58, 400, 88))))

    /** A drawn switch: [fill] = track colour, or null for an outline. */
    private fun switch(bg: Int, fill: Int?, line: Int): Boolean? {
        val w = 270; val h = 200
        return AlarmText.switchOn(w, h, 1080) { x, y ->
            val inX = x - 60; val inY = y - 60 // a pill of 130 × 80 at 60, 60
            val cx = inX.coerceIn(40, 90); val d2 = (inX - cx) * (inX - cx) + (inY - 40) * (inY - 40)
            fun thumb(at: Int, r: Int) = (inX - at) * (inX - at) + (inY - 40) * (inY - 40) < r * r
            if (d2 > 1600) bg
            else if (fill != null) { if (thumb(90, 30)) bg else fill }
            else if (d2 > 35 * 35 || thumb(40, 20)) line else bg
        }
    }

    @Test fun switches() {
        assertEquals(true, switch(0x261a20, 0xFFB0CA, 0))
        assertEquals(false, switch(0x261a20, null, 0xc9a3b3))
        assertEquals(true, switch(0xF3EDF7, 0x6750A4, 0))
        assertEquals(false, switch(0xFFFFFF, null, 0x79747E))
        assertNull(switch(0xFFFFFF, 0xA0A0A0, 0))
        assertNull(AlarmText.switchOn(200, 200, 1080) { _, _ -> 0x101010 })
    }
}
