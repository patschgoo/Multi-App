package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** Times as people say them, „in 20 Minuten“ and „jeden Montag“. */
class TimeWordsTest {
    private val thu = LocalDate.of(2026, 12, 17)   // a Thursday
    private fun p(s: String, now: LocalTime = LocalTime.of(9, 41)) = DateParse.parse(s, today = thu, now = now)
    private fun check(s: String, title: String, date: LocalDate?, time: LocalTime?, repeat: String? = null) {
        val r = p(s)
        assertEquals("$s: title", title, r.title); assertEquals("$s: date", date, r.date)
        assertEquals("$s: time", time, r.time); assertEquals("$s: repeat", repeat, r.repeat)
    }
    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)

    @Test fun timesAsPeopleSayThem() {
        val fri = thu.plusDays(1)
        check("Anrufen morgen halb eins", "Anrufen", fri, t(12, 30))
        check("Anrufen morgen viertel vor eins", "Anrufen", fri, t(12, 45))
        check("Anrufen morgen halb 9", "Anrufen", fri, t(8, 30))
        check("Anrufen morgen um halb drei", "Anrufen", fri, t(14, 30))
        check("Bus morgen dreiviertel neun", "Bus", fri, t(8, 45))
        check("Bus morgen um zehn vor acht", "Bus", fri, t(7, 50))
        check("Bus morgen um fünf nach halb neun", "Bus", fri, t(8, 35))
        check("Kino 8 Uhr abends", "Kino", thu, t(20))
        check("Kino um halb 9 abends", "Kino", thu, t(20, 30))
        check("Kino heute Abend", "Kino", thu, t(19))
        check("Kino heute Abend um 8", "Kino", thu, t(20))
        check("Essen morgen Mittag", "Essen", fri, t(12))
        check("Essen morgen Mittag um eins", "Essen", fri, t(13))
        check("Sport Freitag Nachmittag", "Sport", fri, t(15))
        check("Sport am Freitagabend", "Sport", fri, t(19))
        check("Sport Montagmorgen", "Sport", thu.plusDays(4), t(8))
        check("Sport morgen früh", "Sport", fri, t(8))
        check("Arzt morgen 9 Uhr", "Arzt", fri, t(9))
        check("Arzt morgen um acht", "Arzt", fri, t(8))
        check("Arzt morgen neun Uhr dreißig", "Arzt", fri, t(9, 30))
        check("Arzt morgen neun Uhr Zähne", "Arzt Zähne", fri, t(9))
        check("Zug morgen 3 Uhr nachts", "Zug", fri, t(3))
    }

    @Test fun wordsThatAreNoTimes() {
        for (s in listOf("Elternabend planen", "Halb leere Flaschen wegbringen", "Abendessen kochen", "Mittagessen mit Tom", "Kapitel acht lesen", "Nachtisch kaufen", "Alle Fenster putzen",
            "Jeden fragen", "In zwei Teilen lesen", "Abend mit Tom planen")) {
            val r = p(s)
            assertFalse("$s ${r.date} ${r.time} ${r.repeat}", r.found); assertEquals(s, r.title)
        }
    }

    @Test fun fromNowOn() {
        check("Wäsche in 20 Minuten", "Wäsche", thu, t(10, 1))
        check("Wäsche in 2 Stunden", "Wäsche", thu, t(11, 41))
        check("Wäsche in einer halben Stunde", "Wäsche", thu, t(10, 11))
        check("Wäsche in einer Stunde", "Wäsche", thu, t(10, 41))
        check("Wäsche in einer Viertelstunde", "Wäsche", thu, t(9, 56))
        check("Wäsche in anderthalb Stunden", "Wäsche", thu, t(11, 11))
        check("Wäsche in 1,5 Stunden", "Wäsche", thu, t(11, 11))
        check("Laundry in 20 min", "Laundry", thu, t(10, 1))
        val late = p("Wäsche in 2 Stunden", t(23, 30))
        assertEquals(thu.plusDays(1), late.date); assertEquals(t(1, 30), late.time)
        // never in the past: the seconds count too
        assertEquals(t(9, 43), p("Tee in 1 Minute", LocalTime.of(9, 41, 50)).time)
        check("Abgeben in 2 Wochen", "Abgeben", thu.plusWeeks(2), null)
    }

    @Test fun repeats() {
        check("Müll rausbringen jeden Montag", "Müll rausbringen", thu.plusDays(4), null, "weekly")
        check("Müll montags 18 Uhr", "Müll", thu.plusDays(4), t(18), "weekly")
        check("Müll jeden Donnerstag", "Müll", thu, null, "weekly")
        check("Müll jeden Donnerstag 8 Uhr", "Müll", thu.plusWeeks(1), t(8), "weekly")
        check("Sport jeden Freitagabend", "Sport", thu.plusDays(1), t(19), "weekly")
        check("Training jeden Montag und Mittwoch 18:30", "Training", thu.plusDays(4), t(18, 30), RepeatRule(1, 'w', setOf(1, 3)).key())
        check("Putzen alle 2 Wochen", "Putzen", thu, null, RepeatRule(2, 'w').key())
        check("Putzen alle zwei Wochen am Montag", "Putzen", thu.plusDays(4), null, RepeatRule(2, 'w').key())
        check("Gießen jeden zweiten Tag", "Gießen", thu, null, RepeatRule(2, 'd').key())
        check("Miete jeden 1.", "Miete", LocalDate.of(2027, 1, 1), null, "monthly")
        check("Miete jeden 31. 9 Uhr", "Miete", LocalDate.of(2026, 12, 31), t(9), "monthly")
        check("Tabletten jeden Morgen", "Tabletten", thu.plusDays(1), t(8), "daily")
        check("Tabletten täglich um 20 Uhr", "Tabletten", thu, t(20), "daily")
        check("Stand-up werktags 9:30", "Stand-up", thu.plusDays(1), t(9, 30), "weekdays")
        check("Steuer jedes Jahr", "Steuer", thu, null, "yearly")
        check("Üben jeden Tag bis 24.12.", "Üben", thu, null, RepeatRule(1, 'd', until = LocalDate.of(2026, 12, 24).toEpochDay()).key())
        assertNull(p("Jedes Kind anrufen").repeat)
    }

    @Test fun tonightWhenItIsLate() {
        assertEquals(t(22), p("Kino heute Abend", t(21, 10)).time)
    }

    @Test fun english() {
        try {
            Tr.test(true)
            check("Trash every Monday", "Trash", thu.plusDays(4), null, "weekly")
            check("Call Tom in half an hour", "Call Tom", thu, t(10, 11))
            check("Water plants every other day", "Water plants", thu, null, RepeatRule(2, 'd').key())
            check("Cinema at 8 in the evening", "Cinema", thu, t(20))
            check("Cinema tonight", "Cinema", thu, t(19))
        } finally { Tr.test(false) }
    }
}
