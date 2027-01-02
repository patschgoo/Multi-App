package com.multiapp.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Fixed costs enter themselves once on their day, never twice, and not again after a deletion. */
class FixCostsTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun f(start: String, every: Int = 1, till: String? = null) =
        FixCost(1, 75000, "EUR", "Miete", Receipt.FLAT, d(start).toEpochDay(), every, till = till?.let { FixCosts.no(YearMonth.parse(it)) } ?: 0)

    @Test fun dueOnTheDay() {
        assertEquals(emptyList<LocalDate>(), FixCosts.due(f("2027-01-15"), d("2027-01-14")))
        assertEquals(listOf(d("2027-01-15")), FixCosts.due(f("2027-01-15"), d("2027-01-15")))
        assertEquals(listOf(d("2027-02-01"), d("2027-03-01")), FixCosts.due(f("2026-11-01", till = "2027-01"), d("2027-03-10")))
        assertEquals(emptyList<LocalDate>(), FixCosts.due(f("2026-11-01", till = "2027-03"), d("2027-03-31")))
    }

    @Test fun lastDayOfShortMonths() =
        assertEquals(listOf(d("2027-01-31"), d("2027-02-28"), d("2027-03-31")), FixCosts.due(f("2027-01-31"), d("2027-03-31")))

    @Test fun otherSteps() {
        assertEquals(listOf(d("2026-10-05"), d("2027-01-05")), FixCosts.due(f("2026-07-05", 3, "2026-07"), d("2027-02-01")))
        assertEquals(listOf(d("2027-06-01")), FixCosts.due(f("2026-06-01", 12, "2026-06"), d("2027-06-01")))
        // the day was moved within a month that is already entered: nothing comes twice
        assertEquals(emptyList<LocalDate>(), FixCosts.due(f("2027-01-20", 1, "2027-01"), d("2027-01-25")))
    }

    @Test fun nextDay() {
        assertEquals(d("2027-02-01"), FixCosts.next(f("2026-11-01", till = "2027-01"), d("2027-01-02")))
        assertEquals(d("2027-05-01"), FixCosts.next(f("2027-05-01"), d("2027-01-02")))
        assertEquals(d("2027-06-01"), FixCosts.next(f("2026-06-01", 12, "2026-06"), d("2027-01-02")))
    }

    @Test fun labels() {
        assertEquals("jeden 1.", FixCosts.label(f("2027-01-01")))
        assertEquals("alle 3 Monate am 5.", FixCosts.label(f("2027-01-05", 3)))
        assertEquals("jedes Jahr am 1. Juni", FixCosts.label(f("2027-06-01", 12)))
        assertEquals(mapOf("EUR" to 75000L + 25000), FixCosts.perMonth(listOf(f("2027-01-01"), f("2027-01-01", 3))))
    }

    @Test fun budgetColours() {
        assertEquals(BudgetState.OK, BudgetState.of(79, 100))
        assertEquals(BudgetState.NEAR, BudgetState.of(80, 100))
        assertEquals(BudgetState.NEAR, BudgetState.of(100, 100))
        assertEquals(BudgetState.OVER, BudgetState.of(101, 100))
    }

    @Test fun savedAndRead() {
        val a = f("2027-01-31", 3, "2027-01").copy(note = "x")
        assertEquals(a, FixCost.from(JSONObject(a.json().toString())))
    }
}
