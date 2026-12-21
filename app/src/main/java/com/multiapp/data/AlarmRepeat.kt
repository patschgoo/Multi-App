package com.multiapp.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/**
 * Features 12: how an alarm repeats besides plain weekdays. Pure (no Android), so the next-ring logic is unit-tested.
 *
 *  - [WEEKDAYS] (0, as before): on the ticked weekdays every week; no days = once.
 *  - [WEEKS] (1, 12A): on the ticked weekdays every [Alarm.every] weeks, counted from the week of [Alarm.from].
 *  - [SHIFTS] (2, 12B): a shift pattern from [Alarm.from], e.g. 3 Früh · 3 Spät · 2 frei, each block with its own time.
 *  - [DAYS] (3, 12C): every [Alarm.every] days from [Alarm.from].
 */
object AlarmRepeat {
    const val WEEKDAYS = 0
    const val WEEKS = 1
    const val SHIFTS = 2
    const val DAYS = 3

    /** One block of a shift pattern: [days] days in a row of [label], ringing at [time] (minutes after midnight, null = the alarm's time), or not at all when [off]. */
    data class Shift(val label: String, val days: Int, val time: Int? = null, val off: Boolean = false)

    val DEFAULT_SHIFTS = listOf(Shift("Früh", 3), Shift("Spät", 3), Shift("frei", 2, off = true))

    /** Monday of the week [d] is in. */
    fun monday(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /**
     * The time the alarm rings on day [d] by its repeat rule alone (no skip, holidays or Urlaub), or null when it doesn't.
     * For [WEEKDAYS] with no days this is every day (the caller takes the first one and switches it off afterwards).
     */
    fun ringTime(repeat: Int, days: Set<Int>, every: Int, from: LocalDate?, shifts: List<Shift>, hour: Int, minute: Int, d: LocalDate): LocalTime? {
        val base = LocalTime.of(hour, minute)
        val n = every.coerceAtLeast(1).toLong()
        return when (repeat) {
            WEEKS -> {
                val start = monday(from ?: d)
                val week = java.time.temporal.ChronoUnit.WEEKS.between(start, monday(d))
                // no ticked days: the weekday of the start date
                val on = days.ifEmpty { setOf((from ?: d).dayOfWeek.value) }
                if (!d.isBefore(start) && week % n == 0L && d.dayOfWeek.value in on) base else null
            }
            DAYS -> {
                val start = from ?: d
                val k = d.toEpochDay() - start.toEpochDay()
                if (k >= 0 && k % n == 0L) base else null
            }
            SHIFTS -> {
                val start = from ?: return null
                val blocks = shifts.filter { it.days > 0 }
                val cycle = blocks.sumOf { it.days }
                if (cycle <= 0) return null
                val k = d.toEpochDay() - start.toEpochDay()
                if (k < 0) return null
                val b = blockAt(blocks, (k % cycle).toInt()) ?: return null
                if (b.off) null else b.time?.let { LocalTime.of((it / 60).coerceIn(0, 23), (it % 60).coerceIn(0, 59)) } ?: base
            }
            else -> if (days.isEmpty() || d.dayOfWeek.value in days) base else null
        }
    }

    /** The shift block on day [d] (null before the start or without a pattern), e.g. for „Früh“ in the alarm list. */
    fun shiftOn(from: LocalDate?, shifts: List<Shift>, d: LocalDate): Shift? {
        val start = from ?: return null
        val blocks = shifts.filter { it.days > 0 }
        val cycle = blocks.sumOf { it.days }
        val k = d.toEpochDay() - start.toEpochDay()
        if (cycle <= 0 || k < 0) return null
        return blockAt(blocks, (k % cycle).toInt())
    }

    private fun blockAt(blocks: List<Shift>, pos: Int): Shift? {
        var p = pos
        for (b in blocks) { if (p < b.days) return b; p -= b.days }
        return null
    }

    /** „3 Früh · 3 Spät · 2 frei“ */
    fun shiftsText(shifts: List<Shift>): String = shifts.filter { it.days > 0 }.joinToString(" · ") { "${it.days} ${it.label.ifBlank { if (it.off) "frei" else "Schicht" }}" }

    /** A ring rule that can ring at all (e.g. a shift pattern that is not all „frei“). */
    fun canRing(repeat: Int, shifts: List<Shift>): Boolean = repeat != SHIFTS || shifts.any { it.days > 0 && !it.off }
}
