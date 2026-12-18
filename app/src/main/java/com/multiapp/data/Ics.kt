package com.multiapp.data

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** One VEVENT from an .ics file. Times are epoch millis; all-day events use UTC midnight like CalendarContract. */
data class IcsEvent(
    val title: String, val location: String, val description: String,
    val start: Long, val end: Long, val allDay: Boolean, val tz: String, val rrule: String?,
    /** UID from the file (a moved occurrence gets "<UID>#<time>"), so a second import updates instead of adding again */
    val uid: String? = null,
    /** start times of cancelled or moved occurrences of a series (EXDATE / RECURRENCE-ID) */
    val exdates: List<Long> = emptyList(),
)

/**
 * Reads .ics files (RFC 5545). Pure JVM (unit-tested). Understands EXDATE, STATUS:CANCELLED and moved
 * occurrences (a second VEVENT with the same UID and a RECURRENCE-ID): the series leaves that date out
 * and the moved one is imported as a single event.
 */
object Ics {
    private class Prop(val params: Map<String, String>, val value: String)

    fun parse(text: String): List<IcsEvent> {
        // Unfold continuation lines (RFC 5545: CRLF followed by space or tab).
        val lines = text.replace("\r\n", "\n").replace("\r", "\n").replace(Regex("\n[ \t]"), "").lines()
        val raw = mutableListOf<Map<String, List<Prop>>>()
        var cur: MutableMap<String, MutableList<Prop>>? = null
        var depth = 0   // VALARM etc. inside a VEVENT
        for (l in lines) {
            when {
                l.equals("BEGIN:VEVENT", true) -> { cur = mutableMapOf(); depth = 0 }
                l.equals("END:VEVENT", true) -> { cur?.let { raw += it }; cur = null }
                cur != null && l.startsWith("BEGIN:", true) -> depth++
                cur != null && l.startsWith("END:", true) -> depth = maxOf(0, depth - 1)
                cur != null && depth == 0 && ':' in l -> {
                    val head = l.substringBefore(':'); val value = l.substringAfter(':')
                    val parts = head.split(';')
                    val params = parts.drop(1).associate { it.substringBefore('=').uppercase() to it.substringAfter('=').trim('"') }
                    cur.getOrPut(parts[0].uppercase()) { mutableListOf() } += Prop(params, value)
                }
            }
        }
        class Parsed(val ev: IcsEvent, val uid: String?, val recurrenceId: Long?, val cancelled: Boolean)
        val parsed = raw.mapNotNull { p ->
            val ev = toEvent(p) ?: return@mapNotNull null
            val uid = p["UID"]?.firstOrNull()?.value?.trim()?.takeIf { it.isNotEmpty() }
            val rid = p["RECURRENCE-ID"]?.firstOrNull()?.let { parseTime(it.params, it.value)?.first }
            Parsed(ev, uid, rid, p["STATUS"]?.firstOrNull()?.value?.trim().equals("CANCELLED", true))
        }
        // moved or cancelled single occurrences: leave them out of their series
        val extraEx = parsed.filter { it.uid != null && it.recurrenceId != null }.groupBy({ it.uid!! }, { it.recurrenceId!! })
        return parsed.filter { !it.cancelled }.map { x ->
            if (x.recurrenceId != null) x.ev.copy(rrule = null, uid = x.uid?.let { "$it#${x.recurrenceId}" }, exdates = emptyList())
            else x.ev.copy(uid = x.uid, exdates = (x.ev.exdates + (x.uid?.let { extraEx[it] } ?: emptyList())).distinct().sorted())
        }
    }

    private fun unescape(s: String) = s.replace("\\n", "\n").replace("\\N", "\n").replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\")

    private fun toEvent(p: Map<String, List<Prop>>): IcsEvent? {
        fun first(k: String) = p[k]?.firstOrNull()
        val sp = first("DTSTART") ?: return null
        val allDay = sp.params["VALUE"] == "DATE" || sp.value.length == 8
        val (startMs, tz) = parseTime(sp.params, sp.value) ?: return null
        val endMs = first("DTEND")?.let { parseTime(it.params, it.value)?.first }
            ?: first("DURATION")?.value?.let { startMs + durationMs(it) }
        val end = endMs?.takeIf { it > startMs } ?: (startMs + if (allDay) 86_400_000L else 3_600_000L)
        val ex = p["EXDATE"].orEmpty().flatMap { e -> e.value.split(',').mapNotNull { v -> parseTime(e.params, v.trim())?.first } }
        return IcsEvent(
            title = unescape(first("SUMMARY")?.value ?: "").ifBlank { "Termin" },
            location = unescape(first("LOCATION")?.value ?: ""),
            description = unescape(first("DESCRIPTION")?.value ?: ""),
            start = startMs, end = end, allDay = allDay, tz = tz, rrule = first("RRULE")?.value?.trim()?.takeIf { it.isNotEmpty() },
            exdates = ex,
        )
    }

    /** "PT1H30M", "P1D", "P2W" → millis (0 if unreadable). */
    private fun durationMs(d: String): Long = runCatching {
        val w = Regex("""P(\d+)W""").find(d)
        if (w != null) w.groupValues[1].toLong() * 7 * 86_400_000L else Duration.parse(d).toMillis()
    }.getOrDefault(0L)

    /** Returns (epoch millis, time zone id). */
    private fun parseTime(params: Map<String, String>, v: String): Pair<Long, String>? = runCatching {
        if (params["VALUE"] == "DATE" || v.length == 8) {
            val d = LocalDate.parse(v.take(8), DateTimeFormatter.BASIC_ISO_DATE)
            d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() to "UTC"
        } else {
            val t = LocalDateTime.parse(v.take(15), DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
            val zone = when {
                v.endsWith("Z") -> ZoneOffset.UTC
                params["TZID"] != null -> runCatching { ZoneId.of(params["TZID"]) }.getOrDefault(ZoneId.systemDefault())
                else -> ZoneId.systemDefault()
            }
            t.atZone(zone).toInstant().toEpochMilli() to (if (zone == ZoneOffset.UTC) "UTC" else zone.id)
        }
    }.getOrNull()

    private val exFmt = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)

    /** EXDATE value for Android's calendar: UTC times, comma separated (null if none). */
    fun exdateValue(e: IcsEvent): String? = e.exdates.takeIf { it.isNotEmpty() }?.joinToString(",") { exFmt.format(java.time.Instant.ofEpochMilli(it)) }
}
