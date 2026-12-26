package com.multiapp.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** How photos and videos are split by headings; [NONE] = one continuous flow. [key] is what gets saved. */
enum class PhotoSplit(val key: String, val label: String) {
    DAYS("days", "Tage"), WEEKS("weeks", "Wochen"), MONTHS("months", "Monate"), YEARS("years", "Jahre"), NONE("none", "Ohne");

    /** The first day of the part [d] belongs to: photos with the same one share a heading. Weeks start on Monday. */
    fun start(d: LocalDate): LocalDate = when (this) {
        DAYS, NONE -> d
        WEEKS -> d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        MONTHS -> d.withDayOfMonth(1)
        YEARS -> d.withDayOfYear(1)
    }

    /** The heading of the part that starts at [start]; days have their own in each area, so here only their date. */
    fun title(start: LocalDate, today: LocalDate): String = when (this) {
        DAYS, NONE -> start.format(DateTimeFormatter.ofPattern("d. MMM yyyy", Locale.GERMANY))
        WEEKS -> when (ChronoUnit.WEEKS.between(start, WEEKS.start(today))) {
            0L -> "Diese Woche"
            1L -> "Letzte Woche · " + week(start, today)
            else -> week(start, today)
        }
        MONTHS -> start.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.GERMANY))
        YEARS -> "${start.year}"
    }

    companion object {
        fun of(key: String?): PhotoSplit? = entries.firstOrNull { it.key == key }

        /** „7.–13. Dez.“, over two months „28. Nov. – 4. Dez.“, with the year when it isn't this one. */
        private fun week(from: LocalDate, today: LocalDate): String {
            val to = from.plusDays(6)
            val text = if (from.month == to.month) {
                val a = from.dayOfMonth; val b = to.dayOfMonth
                val m = to.format(DateTimeFormatter.ofPattern("MMM", Locale.GERMANY))
                "$a.–$b. $m"
            } else {
                val f = DateTimeFormatter.ofPattern("d. MMM", Locale.GERMANY)
                from.format(f) + " – " + to.format(f)
            }
            return if (to.year == today.year) text else "$text ${to.year}"
        }

        /** The month as it stands on a photo: „Dez. 2026“. */
        fun shortMonth(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.GERMANY))

        /** The places in a list of [days] where another month begins, the first photo included. */
        fun monthStarts(days: List<LocalDate>): Set<Int> = days.indices.filterTo(HashSet()) { i ->
            i == 0 || days[i].year != days[i - 1].year || days[i].month != days[i - 1].month
        }

        /** Newest first (or oldest first) all the way: only then a month next to the scrolling makes sense. */
        fun inOrder(times: List<Long>): Boolean = times.zipWithNext().let { p -> p.all { it.first >= it.second } || p.all { it.first <= it.second } }
    }
}
