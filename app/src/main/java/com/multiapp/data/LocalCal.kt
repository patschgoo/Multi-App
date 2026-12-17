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
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("t", title).put("l", location).put("d", description).put("b", begin).put("e", end)
        .put("a", allDay).put("r", rrule ?: JSONObject.NULL).put("c", color ?: JSONObject.NULL).put("m", reminders.firstOrNull() ?: JSONObject.NULL)
        .put("ms", org.json.JSONArray(reminders))

    companion object {
        fun from(o: JSONObject) = LocalEvent(
            o.getLong("id"), o.optString("t"), o.optString("l"), o.optString("d"), o.getLong("b"), o.getLong("e"), o.optBoolean("a"),
            if (o.isNull("r")) null else o.optString("r"), if (o.isNull("c")) null else o.optInt("c"),
            o.optJSONArray("ms")?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: (if (o.isNull("m")) emptyList() else listOf(o.optInt("m"))),
        )
    }
}

object LocalCal {
    /** calendar id used in the event dialog for the offline calendar */
    const val ID = -100L
    const val NAME = "Multi-App (nur auf diesem Handy)"
    val COLOR = 0xFF3F8F3A.toInt()

    fun find(id: Long) = Store.localEvents.firstOrNull { it.id == id }

    private fun zone(e: LocalEvent): ZoneId = if (e.allDay) ZoneOffset.UTC else ZoneId.systemDefault()

    /** Start times (epoch ms) of all occurrences that overlap [from, to). Supports the dialog's repeat choices. */
    fun occurrences(e: LocalEvent, from: Long, to: Long): List<Long> {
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
        occurrences(e, from, to).map { b -> Ev(e.id, e.title, b, b + (e.end - e.begin), e.allDay, e.location, e.color ?: COLOR) }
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
            occurrences(e, now, now + 400L * 86_400_000L + m * 60_000L).map { it - m * 60_000L }.firstOrNull { it > now }
        }.minOrNull()
        Reminders.scheduleEvent(ctx, e, next)
    }

    fun rescheduleAll(ctx: Context) = Store.localEvents.forEach { scheduleNext(ctx, it) }
}
