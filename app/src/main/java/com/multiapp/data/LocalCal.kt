package com.multiapp.data

import android.content.Context
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** An event of the offline calendar: stored in Multi-App itself, needs no calendar app or account. */
data class LocalEvent(
    val id: Long = System.nanoTime(),
    val title: String,
    val location: String = "",
    val description: String = "",
    /** epoch ms; all-day events at UTC midnight like Android's calendar */
    val begin: Long,
    val end: Long,
    val allDay: Boolean = false,
    val rrule: String? = null,
    val color: Int? = null,
    /** minutes before (all-day: before midnight of the day), empty = none */
    val reminders: List<Int> = emptyList(),
    /** UID of an imported .ics event, so a second import updates it */
    val uid: String? = null,
    /** time zone of a timed event (null = the phone's) */
    val tz: String? = null,
    /**
     * starts of single occurrences that were deleted or moved away („Nur dieser Termin“). Epoch ms; for a floating
     * event (timed, no own [tz]) counted in local wall time from [begin], so it stays right in any time zone and
     * across summer time (see [LocalCal.key]).
     */
    val ex: List<Long> = emptyList(),
    /** the series stops before this start („Dieser und folgende“; same form as [ex]), null = runs on */
    val until: Long? = null,
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("t", title).put("l", location).put("d", description).put("b", begin).put("e", end)
        .put("a", allDay).put("r", rrule ?: JSONObject.NULL).put("c", color ?: JSONObject.NULL).put("m", reminders.firstOrNull() ?: JSONObject.NULL)
        .put("ms", org.json.JSONArray(reminders)).apply {
            if (uid != null) put("u", uid); if (tz != null) put("z", tz)
            if (ex.isNotEmpty()) put("x", org.json.JSONArray(ex)); if (until != null) put("un", until)
            if (!allDay && tz == null) put("xf", true)   // ex/until counted in wall time (LocalCal.key)
        }

    companion object {
        fun from(o: JSONObject): LocalEvent = parse(o).let { e ->
            // older versions kept ex/until of floating events as epoch ms: turn them into local wall times once,
            // read in the zone the phone has now (the one they were most likely made in)
            if (e.allDay || e.tz != null || o.optBoolean("xf")) e
            else e.copy(ex = e.ex.map { LocalCal.key(e, it) }, until = e.until?.let { LocalCal.key(e, it) })
        }

        private fun parse(o: JSONObject) = LocalEvent(
            o.getLong("id"), o.optString("t"), o.optString("l"), o.optString("d"), o.getLong("b"), o.getLong("e"), o.optBoolean("a"),
            if (o.isNull("r")) null else o.optString("r"), if (o.isNull("c")) null else o.optInt("c"),
            o.optJSONArray("ms")?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: (if (o.isNull("m")) emptyList() else listOf(o.optInt("m"))),
            if (o.has("u")) o.optString("u") else null,
            if (o.has("z")) o.optString("z") else null,
            o.optJSONArray("x")?.let { a -> (0 until a.length()).map { a.getLong(it) } } ?: emptyList(),
            if (o.has("un")) o.optLong("un") else null,
        )
    }
}

object LocalCal {
    /** calendar id used in the event dialog for the offline calendar */
    const val ID = -100L
    const val NAME = "Multi-App (nur auf diesem Handy)"
    val COLOR = 0xFF3F8F3A.toInt()

    fun find(id: Long) = Store.localEvents.firstOrNull { it.id == id }

    const val UNSUPPORTED = "Diese Wiederholung kann der Offline-Kalender nicht"

    /**
     * The rule in the form the offline calendar repeats (one of the dialog's choices), or null if it can't
     * do it (interval, count, end date, other weekdays …). Parts that only repeat the start date
     * ("FREQ=WEEKLY;BYDAY=TU" for a Tuesday, INTERVAL=1, WKST) are accepted.
     */
    fun normalizeRule(rule: String, begin: Long, allDay: Boolean): String? {
        val parts = rule.trim().removePrefix("RRULE:").split(';').filter { it.isNotBlank() }
            .associate { it.substringBefore('=').trim().uppercase() to it.substringAfter('=', "").trim().uppercase() }
        val freq = parts["FREQ"] ?: return null
        val d = Instant.ofEpochMilli(begin).atZone(if (allDay) ZoneOffset.UTC else ZoneId.systemDefault()).toLocalDate()
        val dayCode = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")[d.dayOfWeek.value - 1]
        for ((k, v) in parts) when (k) {
            "FREQ", "WKST" -> {}
            "INTERVAL" -> if (v != "1") return null
            "BYDAY", "BYMONTHDAY", "BYMONTH" -> {}
            else -> return null
        }
        val byDay = parts["BYDAY"]?.split(',')?.map { it.trim() }?.toSet()
        if (byDay != null && byDay == setOf("MO", "TU", "WE", "TH", "FR") && (freq == "WEEKLY" || freq == "DAILY") &&
            parts["BYMONTHDAY"] == null && parts["BYMONTH"] == null) return "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR"
        if (byDay != null && !(freq == "WEEKLY" && byDay == setOf(dayCode))) return null
        if (parts["BYMONTHDAY"] != null && !((freq == "MONTHLY" || freq == "YEARLY") && parts["BYMONTHDAY"] == d.dayOfMonth.toString())) return null
        if (parts["BYMONTH"] != null && !(freq == "YEARLY" && parts["BYMONTH"] == d.monthValue.toString())) return null
        return when (freq) { "DAILY", "WEEKLY", "MONTHLY", "YEARLY" -> "FREQ=$freq"; else -> null }
    }

    private fun zone(e: LocalEvent): ZoneId = if (e.allDay) ZoneOffset.UTC
        else e.tz?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()

    /** Start times (epoch ms) of all occurrences that overlap [from, to). Supports the dialog's repeat choices. */
    fun occurrences(e: LocalEvent, from: Long, to: Long): List<Long> {
        val until = e.until
        val all = allOccurrences(e, from, minOf(to, untilMs(e) ?: Long.MAX_VALUE))
        if (e.ex.isEmpty() && until == null) return all
        return all.filter { val k = key(e, it); k !in e.ex && (until == null || k < until) }
    }

    /** Floating = timed and without its own time zone: it keeps its wall time when the phone's zone changes. */
    fun floating(e: LocalEvent) = !e.allDay && e.tz == null

    /** Local wall time of [ms] in the phone's zone, written as epoch ms as if it were UTC. */
    private fun wallKey(ms: Long): Long {
        val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())
        return t.toEpochSecond(ZoneOffset.UTC) * 1000 + t.nano / 1_000_000
    }

    private fun fromWallKey(k: Long): Long =
        LocalDateTime.ofEpochSecond(Math.floorDiv(k, 1000L), Math.floorMod(k, 1000L).toInt() * 1_000_000, ZoneOffset.UTC)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /**
     * The form an occurrence start [ms] is kept in [LocalEvent.ex]/[LocalEvent.until] of [e]: for a floating event
     * the start plus the local wall-time distance from it, so the same occurrence (n-th day/week … at the series'
     * time) gives the same value whatever zone the phone is in; otherwise [ms] itself.
     */
    fun key(e: LocalEvent, ms: Long): Long = if (floating(e)) e.begin + wallKey(ms) - wallKey(e.begin) else ms

    private fun unkey(e: LocalEvent, k: Long): Long = if (floating(e)) fromWallKey(wallKey(e.begin) + (k - e.begin)) else k

    /** [LocalEvent.ex] of [e] as epoch ms (in the phone's zone of now for floating events). */
    fun exMs(e: LocalEvent): List<Long> = e.ex.map { unkey(e, it) }

    /** [LocalEvent.until] of [e] as epoch ms. */
    fun untilMs(e: LocalEvent): Long? = e.until?.let { unkey(e, it) }

    /** [e] with exceptions and end given as epoch ms, converted into the form [e] keeps them in. */
    fun withEx(e: LocalEvent, exMs: List<Long>, untilMs: Long?): LocalEvent =
        e.copy(ex = exMs.map { key(e, it) }.distinct(), until = untilMs?.let { key(e, it) })

    private fun allOccurrences(e: LocalEvent, from: Long, to: Long): List<Long> {
        val dur = e.end - e.begin
        val rule = e.rrule ?: return if (e.begin < to && e.end > from) listOf(e.begin) else emptyList()
        val z = zone(e)
        val base = LocalDateTime.ofInstant(Instant.ofEpochMilli(e.begin), z)
        val workdays = rule.contains("BYDAY=MO,TU,WE,TH,FR")
        // n-th occurrence counted from the start, so the 31st stays the 31st (or the month's last day)
        val step: (Long) -> LocalDateTime = when {
            rule.startsWith("FREQ=DAILY") || workdays -> { k -> base.plusDays(k) }
            rule.startsWith("FREQ=WEEKLY") -> { k -> base.plusWeeks(k) }
            rule.startsWith("FREQ=MONTHLY") -> { k -> base.plusMonths(k) }
            rule.startsWith("FREQ=YEARLY") -> { k -> base.plusYears(k) }
            else -> return if (e.begin < to && e.end > from) listOf(e.begin) else emptyList()
        }
        // jump close to [from] instead of walking from an old start date
        val approxDays = when {
            workdays -> 1.0   // stepped day by day, so jump by days (else series begun long ago vanish)
            rule.startsWith("FREQ=WEEKLY") -> 7.0; rule.startsWith("FREQ=MONTHLY") -> 31.0; rule.startsWith("FREQ=YEARLY") -> 366.0; else -> 1.0
        }
        var k = maxOf(0L, ((from - dur - e.begin) / (approxDays * 86_400_000L)).toLong() - 1)
        val out = mutableListOf<Long>()
        var i = 0
        while (i++ < 5000) {
            val t = step(k++)
            val ms = t.atZone(z).toInstant().toEpochMilli()
            if (ms >= to) break
            if (workdays && t.dayOfWeek.value >= 6) continue
            if (ms + dur > from) out += ms
        }
        return out
    }

    fun events(from: Long, to: Long): List<Ev> = Store.localEvents.flatMap { e ->
        occurrences(e, from, to).map { b -> Ev(e.id, e.title, b, b + (e.end - e.begin), e.allDay, e.location, e.color ?: COLOR, ID) }
    }

    fun save(ctx: Context, e: LocalEvent) {
        val i = Store.localEvents.indexOfFirst { it.id == e.id }
        if (i >= 0) Store.localEvents[i] = e else Store.localEvents.add(e)
        Store.save(); Store.calVersion++
        scheduleNext(ctx, e)
    }

    fun delete(ctx: Context, id: Long): Boolean {
        val e = find(id) ?: return false
        Reminders.cancelEvent(ctx, e)
        Reminders.dropSnooze(ctx, "event", id)
        Store.localEvents.removeAll { it.id == id }
        Store.save(); Store.calVersion++
        return true
    }

    /** Alarm for the next occurrence that still has its reminder ahead. */
    fun scheduleNext(ctx: Context, e: LocalEvent) {
        if (e.reminders.isEmpty()) return Reminders.cancelEvent(ctx, e)
        val now = System.currentTimeMillis()
        // the earliest alarm still ahead over all reminders of the event; the next one is set when it fires
        val next = e.reminders.mapNotNull { m ->
            occurrences(e, now - 86_400_000L, now + 400L * 86_400_000L + m * 60_000L).map { alarmAt(e, it, m) }.firstOrNull { it > now }
        }.minOrNull()
        Reminders.scheduleEvent(ctx, e, next)
    }

    /**
     * When the reminder [minutes] before an occurrence starting at [occurrence] rings. All-day events are stored at
     * UTC midnight; their reminders count from local midnight of that day ("Am Vortag um 18:00" rings at 18:00 here).
     */
    fun alarmAt(e: LocalEvent, occurrence: Long, minutes: Int): Long =
        if (!e.allDay) occurrence - minutes * 60_000L
        else Instant.ofEpochMilli(occurrence).atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay(ZoneId.systemDefault())
            .minusMinutes(minutes.toLong()).toInstant().toEpochMilli()

    fun rescheduleAll(ctx: Context) = Store.localEvents.forEach { scheduleNext(ctx, it) }
}
