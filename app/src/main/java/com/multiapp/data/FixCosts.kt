package com.multiapp.data

import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

/**
 * Something paid again and again (rent, phone, a subscription): set once, entered by itself on its day.
 * [start] is the first day it is paid, [every] the months between two payments. [till] = the last month that was
 * entered, as year * 12 + month (0 = none yet): a payment deleted by hand does not come back.
 */
data class FixCost(
    val id: Long, val cents: Long, val cur: String, val name: String, val cat: String, val start: Long, val every: Int = 1,
    val note: String = "", val till: Int = 0,
) {
    val first: LocalDate get() = LocalDate.ofEpochDay(start)

    fun json(): JSONObject = JSONObject().put("id", id).put("c", cents).put("cur", cur).put("s", name).put("k", Tr.store(cat)).put("d", start)
        .put("ev", every).put("n", note).put("t", till)

    companion object {
        fun from(o: JSONObject) = FixCost(o.getLong("id"), o.getLong("c"), o.optString("cur", "EUR"), o.optString("s"), Tr.load(o.optString("k", Receipt.OTHER)),
            o.getLong("d"), o.optInt("ev", 1).coerceIn(1, 120), o.optString("n"), o.optInt("t"))
    }
}

object FixCosts {
    /** never more than this at once, whatever start day was typed */
    private const val MOST = 600

    fun no(m: YearMonth) = m.year * 12 + m.monthValue - 1

    /** Every payment that is due up to [today] and not entered yet, oldest first. The 31st becomes the last day of a shorter month. */
    fun due(f: FixCost, today: LocalDate): List<LocalDate> {
        val out = ArrayList<LocalDate>()
        var n = if (f.till <= 0) 0L else ((f.till - no(YearMonth.from(f.first))) / f.every).coerceAtLeast(0).toLong()
        while (out.size < MOST) {
            val d = f.first.plusMonths(n++ * f.every)
            if (d > today) break
            if (no(YearMonth.from(d)) > f.till) out += d
        }
        return out
    }

    /** The next payment after [today]. */
    fun next(f: FixCost, today: LocalDate): LocalDate {
        if (f.first > today) return f.first
        var n = ((no(YearMonth.from(today)) - no(YearMonth.from(f.first))) / f.every).toLong()
        while (true) { val d = f.first.plusMonths(n++ * f.every); if (d > today && no(YearMonth.from(d)) > f.till) return d }
    }

    /** „jeden 1.“ */
    fun label(f: FixCost): String {
        val d = f.first.dayOfMonth
        return when (f.every) {
            1 -> "jeden $d."
            12 -> "jedes Jahr am $d. " + f.first.format(java.time.format.DateTimeFormatter.ofPattern("MMMM", java.util.Locale.GERMANY))
            else -> "alle ${f.every} Monate am $d."
        }
    }

    /** What all of them cost in an average month, per currency. */
    fun perMonth(l: List<FixCost>): Map<String, Long> = l.groupBy { it.cur }.mapValues { (_, x) -> Math.round(x.sumOf { it.cents.toDouble() / it.every }) }
}

/** How much of a budget is used (7B): yellow from 80 %, red above it. */
enum class BudgetState { OK, NEAR, OVER;
    companion object { fun of(spent: Long, budget: Long) = if (spent > budget) OVER else if (spent * 10 >= budget * 8) NEAR else OK } }
