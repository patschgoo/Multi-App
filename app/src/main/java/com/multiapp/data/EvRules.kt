package com.multiapp.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

/**
 * Own repeat rules of appointments (picked 4A+B): turns a [RepeatRule] into the RRULE text every calendar understands and
 * back, and says it in words. „Am 2. Dienstag“ is a monthly rule with one day in [RepeatRule.days] and [RepeatRule.nth]. Pure JVM.
 */
object EvRules {
    const val WORKDAYS = "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR"
    private val CODES = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")
    private val WEEK = setOf(1, 2, 3, 4, 5)

    fun parts(rule: String): Map<String, String> = rule.trim().removePrefix("RRULE:").split(';').filter { it.isNotBlank() }
        .associate { it.substringBefore('=').trim().uppercase() to it.substringAfter('=', "").trim().uppercase() }

    /** The RRULE for a series that starts on [date]; the plain choices keep the text they always had. */
    fun toRule(r: RepeatRule, date: LocalDate, allDay: Boolean, zone: ZoneId = ZoneId.systemDefault()): String {
        val s = StringBuilder()
        if (r.unit == 'w' && r.days == WEEK && r.every == 1) s.append(WORKDAYS)
        else {
            s.append("FREQ=").append(when (r.unit) { 'w' -> "WEEKLY"; 'm' -> "MONTHLY"; 'y' -> "YEARLY"; else -> "DAILY" })
            if (r.every > 1) s.append(";INTERVAL=").append(r.every)
            if (r.unit == 'w' && r.days.isNotEmpty() && r.days != setOf(date.dayOfWeek.value))
                s.append(";BYDAY=").append(r.days.sorted().joinToString(",") { CODES[it - 1] })
            if (r.unit == 'm' && r.nth != null && r.days.size == 1) s.append(";BYDAY=").append(r.nth).append(CODES[r.days.first() - 1])
        }
        if (r.count != null) s.append(";COUNT=").append(r.count)
        else if (r.until != null) {
            val d = LocalDate.ofEpochDay(r.until)
            s.append(";UNTIL=").append(if (allDay) d.format(DateTimeFormatter.BASIC_ISO_DATE)
                // calendars want the end of a timed series in UTC: the last second of that day
                else DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").format(d.atTime(23, 59, 59).atZone(zone).withZoneSameInstant(ZoneOffset.UTC)))
        }
        return s.toString()
    }

    /** The repeat of a task ([Task.repeat]) as a rule for an appointment on [date]. */
    fun fromTask(key: String?, date: LocalDate, allDay: Boolean): String? = RepeatRule.of(key)?.let { toRule(it, date, allDay) }

    /** [rule] of a series that starts on [date], or null when it says more than a [RepeatRule] can. */
    fun fromRule(rule: String, date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): RepeatRule? {
        val p = parts(rule)
        if (p.keys.any { it !in setOf("FREQ", "INTERVAL", "WKST", "BYDAY", "BYMONTHDAY", "BYMONTH", "COUNT", "UNTIL") }) return null
        val every = (p["INTERVAL"] ?: "1").toIntOrNull()?.takeIf { it >= 1 } ?: return null
        val until = p["UNTIL"]?.let { untilDay(it, zone) ?: return null }
        val count = p["COUNT"]?.let { it.toIntOrNull() ?: return null }
        val by = p["BYDAY"]?.split(',')?.map { it.trim() }
        if (p["BYMONTHDAY"] != null && (p["BYMONTHDAY"] != date.dayOfMonth.toString() || by != null)) return null
        if (p["BYMONTH"] != null && (p["BYMONTH"] != date.monthValue.toString() || p["FREQ"] != "YEARLY" || by != null)) return null
        val end = RepeatRule(every, until = until?.toEpochDay(), count = count)
        return when (p["FREQ"]) {
            "DAILY" -> if (by == null) end.copy(unit = 'd') else if (every == 1 && days(by) == WEEK) end.copy(unit = 'w', days = WEEK) else null
            "WEEKLY" -> end.copy(unit = 'w', days = if (by == null) setOf(date.dayOfWeek.value) else days(by) ?: return null)
            "MONTHLY" -> if (by == null) end.copy(unit = 'm') else {
                val one = by.singleOrNull() ?: return null
                val n = one.dropLast(2).toIntOrNull()?.takeIf { it in 1..5 || it == -1 } ?: return null
                end.copy(unit = 'm', nth = n, days = days(listOf(one.takeLast(2))) ?: return null)
            }
            "YEARLY" -> if (by == null) end.copy(unit = 'y') else null
            else -> null
        }
    }

    private fun days(l: List<String>): Set<Int>? = l.map { CODES.indexOf(it) + 1 }.toSet().takeIf { 0 !in it && it.isNotEmpty() }

    private fun untilDay(v: String, zone: ZoneId): LocalDate? = runCatching {
        val d = LocalDate.parse(v.take(8), DateTimeFormatter.BASIC_ISO_DATE)
        if (v.length < 15) d
        else {
            val t = d.atTime(v.substring(9, 11).toInt(), v.substring(11, 13).toInt(), v.substring(13, 15).toInt())
            if (v.endsWith("Z")) t.atZone(ZoneOffset.UTC).withZoneSameInstant(zone).toLocalDate() else d
        }
    }.getOrNull()

    /** Which „n. Dienstag“ of its month [d] is (1 to 5). */
    fun nthOf(d: LocalDate): Int = (d.dayOfMonth - 1) / 7 + 1

    /** The [n]-th [dow] of the month of [d] (-1 = the last), or null when that month has none. */
    fun nthDay(d: LocalDate, n: Int, dow: Int): LocalDate? {
        val w = DayOfWeek.of(dow)
        return if (n < 0) d.with(TemporalAdjusters.lastInMonth(w))
        else d.with(TemporalAdjusters.dayOfWeekInMonth(n, w)).takeIf { it.month == d.month }
    }

    /** The first day from [d] on that [r] really falls on, so a series starts on one of its own days. */
    fun firstOn(r: RepeatRule, d: LocalDate): LocalDate = when {
        r.unit == 'w' && r.days.isNotEmpty() -> (0L..6L).map { d.plusDays(it) }.first { it.dayOfWeek.value in r.days }
        r.unit == 'm' && r.nth != null && r.days.size == 1 -> (0L..12L).firstNotNullOfOrNull { m ->
            nthDay(d.withDayOfMonth(1).plusMonths(m), r.nth, r.days.first())?.takeIf { !it.isBefore(d) }
        } ?: d
        else -> d
    }

    /** [rule] after its series moved from [old] to [new]: the weekdays in it move along („Werktags“ stays). */
    fun moved(rule: String?, old: LocalDate, new: LocalDate): String? {
        if (rule == null || old == new || !rule.contains("BYDAY=") || rule.startsWith(WORKDAYS)) return rule
        val r = fromRule(rule, old) ?: return rule
        val by = Math.floorMod(new.toEpochDay() - old.toEpochDay(), 7L).toInt()
        val n = if (r.nth != null) r.copy(nth = if (r.nth < 0) -1 else nthOf(new), days = setOf(new.dayOfWeek.value))
            else r.copy(days = r.days.map { (it - 1 + by) % 7 + 1 }.toSet())
        // only the day part is new; end and everything else stay as they are written
        val day = if (n.nth != null) "${n.nth}${CODES[n.days.first() - 1]}" else n.days.sorted().joinToString(",") { CODES[it - 1] }
        return rule.removePrefix("RRULE:").split(';').filter { it.isNotBlank() }
            .map { if (it.trim().uppercase().startsWith("BYDAY=")) "BYDAY=$day" else it }.joinToString(";")
    }

    /** „1. Dienstag“ / „letzten Dienstag“ */
    fun nthText(n: Int, dow: Int): String {
        val day = NAMES[dow - 1]
        if (Tr.en) return "the " + listOf("last", "first", "second", "third", "fourth", "fifth")[n.coerceIn(0, 5)] + " " + DayOfWeek.of(dow).name.lowercase().replaceFirstChar { it.uppercase() }
        return if (n < 0) "letzten $day" else "$n. $day"
    }
    private val NAMES = listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")

    /** Any rule in words; a rule this can't read at all is „Besondere Wiederholung“. */
    fun label(rule: String, date: LocalDate? = null): String {
        CalendarRepo.repeats.firstOrNull { it.first == rule }?.let { return it.second }
        val d = date ?: LocalDate.now()
        val r = fromRule(rule, d) ?: fromRule(parts(rule).filterKeys { it != "BYMONTHDAY" && it != "BYMONTH" }.entries.joinToString(";") { it.key + "=" + it.value }, d)
            ?: return "Besondere Wiederholung"
        // without its start date the weekday of „alle 2 Wochen“ is not known
        val plain = r.copy(days = if (r.unit == 'w' && !rule.uppercase().contains("BYDAY=")) emptySet() else r.days)
        val none = plain.copy(until = null, count = null)
        val head = when {
            none == RepeatRule(1, 'd') -> "Täglich"
            none == RepeatRule(1, 'w') -> "Wöchentlich"
            none == RepeatRule(1, 'w', WEEK) -> "Werktags"
            none == RepeatRule(1, 'm') -> "Monatlich"
            none == RepeatRule(1, 'y') -> "Jährlich"
            else -> none.label
        }
        return head + (r.until?.let { ", bis " + LocalDate.ofEpochDay(it).format(DateTimeFormatter.ofPattern("dd.MM.yyyy")) } ?: r.count?.let { ", $it-mal" } ?: "")
    }

    /** Local day of [ms] (all-day events are kept in UTC). */
    fun dayOf(ms: Long, allDay: Boolean, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), if (allDay) ZoneOffset.UTC else zone).toLocalDate()
}
