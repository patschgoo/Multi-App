package com.multiapp.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

/** Typing and speaking with the app in English (long-run 7B). */
class EnglishTest {
    private val today = LocalDate.of(2026, 12, 15) // a Tuesday

    @Before fun on() = Tr.test(true)
    @After fun off() = Tr.test(false)

    private fun check(text: String, title: String, date: LocalDate?, time: LocalTime?) {
        val r = DateParse.parse(text, emptyList(), today)
        assertEquals(text, title, r.title); assertEquals(text, date, r.date); assertEquals(text, time, r.time)
    }

    @Test fun datesAndTimes() {
        val tomorrow = today.plusDays(1)
        check("Dentist tomorrow 9am", "Dentist", tomorrow, LocalTime.of(9, 0))
        check("Dentist 9 am tomorrow", "Dentist", tomorrow, LocalTime.of(9, 0))
        check("9am dentist", "dentist", today, LocalTime.of(9, 0))
        check("Call Tom at 5", "Call Tom", today, LocalTime.of(17, 0))
        check("Call Tom on Friday at 10:30", "Call Tom", LocalDate.of(2026, 12, 18), LocalTime.of(10, 30))
        check("Gym next Fri 6 p.m.", "Gym", LocalDate.of(2026, 12, 18), LocalTime.of(18, 0))
        check("Pay rent by Thu", "Pay rent", LocalDate.of(2026, 12, 17), null)
        check("Party on December 31st at 8pm", "Party", LocalDate.of(2026, 12, 31), LocalTime.of(20, 0))
        check("Holiday 3rd of March 2027", "Holiday", LocalDate.of(2027, 3, 3), null)
        check("Exam Jan 5", "Exam", LocalDate.of(2027, 1, 5), null)
        check("Movie tonight", "Movie", today, LocalTime.of(19, 0))
        check("Movie tonight at 9pm", "Movie", today, LocalTime.of(21, 0))
        check("Trip the day after tomorrow", "Trip", today.plusDays(2), null)
        check("Report in three weeks", "Report", today.plusWeeks(3), null)
        check("Lunch tomorrow at noon", "Lunch", tomorrow, LocalTime.NOON)
        check("Call at nine", "Call at nine", null, null)
        check("Meet at 5 Main Street", "Meet at 5 Main Street", null, null)
        check("Buy 1/2 onion", "Buy 1/2 onion", null, null)
        check("Taxes on 4/12", "Taxes", LocalDate.of(2027, 4, 12), null)
        Tr.test(true, Locale.UK)
        check("Taxes on 4/12", "Taxes", LocalDate.of(2027, 12, 4), null)
        check("Taxes 24/12/2027", "Taxes", LocalDate.of(2027, 12, 24), null)
    }

    @Test fun spokenSentences() {
        fun g(s: String) = QuickAdd.guess(s, 1, emptyList(), today)
        g("remind me to call mum tomorrow at half past nine").let { assertEquals(QuickAdd.Kind.AUFGABE, it.kind); assertEquals("Call mum", it.parsed.title.removeSuffix(" at")); assertEquals(LocalTime.of(9, 30), it.parsed.time) }
        g("dentist tomorrow quarter to nine am").let { assertEquals(QuickAdd.Kind.TERMIN, it.kind); assertEquals(LocalTime.of(8, 45), it.parsed.time) }
        g("meeting on friday at nine").let { assertEquals("Meeting", it.parsed.title); assertEquals(LocalTime.of(9, 0), it.parsed.time) }
        g("nine thirty pm movie").let { assertEquals(LocalTime.of(21, 30), it.parsed.time) }
        g("note the door code is 1234").let { assertEquals(QuickAdd.Kind.NOTIZ, it.kind); assertEquals("The door code is 1234", it.text) }
    }

    @Test fun spokenNumbers() {
        fun e(s: String) = SpokenCalc.toExpression(s)
        assertEquals("12,5×4+18,9", e("twelve point five times four plus eighteen point nine"))
        assertEquals("340÷2", e("three hundred and forty divided by two"))
        assertEquals("1234,5−34", e("1,234.5 minus thirty-four"))
        assertEquals("√144", e("square root of one hundred and forty four"))
        assertEquals("3,14×2", e("three point one four times 2"))
        assertEquals("19%×50", e("what is nineteen percent of fifty"))
        assertEquals("2000000+5000", e("two million plus five thousand"))
        assertNull(e("hello"))
        assertEquals(25L, SpokenCalc.wordValue("twenty-five"))
    }

    @Test fun punctuation() {
        assertEquals("Hello, how are you? Fine.", SpokenText.append("", "hello comma how are you question mark fine period"))
        assertEquals("Milk\nBread", SpokenText.append("Milk", "new line bread"))
    }

    @Test fun numbersAndSums() {
        assertEquals("1,234.5", Tr.num("1.234,5"))
        assertEquals("16.50 €", NoteSum.of(listOf("Bread 4.00 €", "Meat 12.50 €"))?.let { NoteSum.text(it) })
        assertEquals("1,246.50", NoteSum.of(listOf("Rent 1,234.00", "Meat 12.50"))?.let { NoteSum.text(it) })
        assertEquals("2 of 3", trf("{0} von {1}", "{0} of {1}", 2, 3))
        assertEquals("{x} a", trf("{x} {0}", "{x} {0}", "a"))
    }

    @Test fun savedWordsStayGerman() {
        assertEquals("Tasks", Tr.load("Aufgaben")); assertEquals("Aufgaben", Tr.store("Tasks")); assertEquals("Groceries for Tom", Tr.load("Groceries for Tom"))
        Tr.test(false)
        assertEquals("Tasks", Tr.load("Tasks")); assertEquals("Tasks", Tr.store("Tasks")); assertEquals("2 von 3", trf("{0} von {1}", "{0} of {1}", 2, 3))
    }
}
