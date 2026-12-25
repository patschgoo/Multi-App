package com.multiapp.data

import android.content.Context
import android.provider.CalendarContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/**
 * „Handy-Kalender mitsichern“ (picked 2026-12-23, 10A; off at first): a copy of the events in the phone's own calendars
 * (Google, Samsung …) inside the Sicherung. Restoring never writes them by itself: the person picks a calendar, because the
 * account often brings them back anyway.
 */
object PhoneCal {
    /** its place among the extra files of a Sicherung; there is no such file on the phone */
    const val FILE = "phone-calendars.json"

    /** One calendar of the phone the Sicherung was made on. */
    class Source(val name: String, val account: String, val events: List<IcsEvent>,
        /** its number on this phone, -1 in a Sicherung */
        val id: Long = -1)

    /** The copies of a Sicherung that was just restored, until the person has said where they go. */
    var waiting by mutableStateOf<List<Source>?>(null)

    /** The person's own events in the phone calendars, without holidays and subscriptions. Not on the main thread. Throws when Android's calendar doesn't answer. */
    fun copy(ctx: Context): List<Source> {
        val alarms = HashMap<Long, MutableList<Int>>()
        ctx.contentResolver.query(CalendarContract.Reminders.CONTENT_URI, arrayOf(CalendarContract.Reminders.EVENT_ID, CalendarContract.Reminders.MINUTES),
            null, null, null)?.use { c -> while (c.moveToNext()) if (c.getInt(1) >= 0) alarms.getOrPut(c.getLong(0)) { mutableListOf() } += c.getInt(1) }
        return CalendarRepo.ownCalendars(ctx).map { c -> Source(c.name, c.account, CalendarRepo.phoneEvents(ctx, setOf(c.id), alarms = alarms).map { e ->
            // an event without its own UID got one from this phone's numbering, which another phone uses for something else
            if (e.uid?.endsWith("@multi-app") == true && e.uid.startsWith("cal-")) e.copy(uid = "${e.uid.removeSuffix("@multi-app")}-${e.start}-${e.title.hashCode().toUInt()}@multi-app") else e
        }, c.id) }
            .filter { it.events.isNotEmpty() }
    }

    /** How many events a Sicherung takes along now; null = no access to the calendar. */
    fun count(ctx: Context): Int? = if (!CalendarRepo.canRead(ctx)) null else runCatching { copy(ctx).sumOf { it.events.size } }.getOrNull()

    /** The copy for the Sicherung, or null when it is switched off or the calendar can't be read. */
    fun forBackup(ctx: Context): String? =
        if (!Store.prefs.backupCal || !CalendarRepo.canRead(ctx)) null else write(copy(ctx))

    fun write(l: List<Source>): String = JSONObject().put("v", 1).put("cals", JSONArray(l.map { s ->
        JSONObject().put("n", s.name).put("a", s.account).put("e", JSONArray(s.events.map { e ->
            JSONObject().put("t", e.title).put("b", e.start).put("f", e.end).put("z", e.tz).apply {
                if (e.location.isNotEmpty()) put("l", e.location)
                if (e.description.isNotEmpty()) put("d", e.description)
                if (e.allDay) put("all", true)
                e.rrule?.let { put("r", it) }
                e.uid?.let { put("u", it) }
                e.color?.let { put("c", it) }
                if (e.exdates.isNotEmpty()) put("x", JSONArray(e.exdates))
                if (e.alarms.isNotEmpty()) put("m", JSONArray(e.alarms))
            }
        }))
    })).toString()

    /** Reads [write]'s text; an event that can't be read is left out. */
    fun read(text: String): List<Source> = runCatching {
        fun <T : Any> list(a: JSONArray?, f: (JSONArray, Int) -> T): List<T> = (0 until (a?.length() ?: 0)).mapNotNull { i -> runCatching { f(a!!, i) }.getOrNull() }
        fun text(o: JSONObject, k: String) = if (o.has(k)) o.getString(k) else null
        list(JSONObject(text).optJSONArray("cals")) { a, i ->
            val s = a.getJSONObject(i)
            Source(s.optString("n"), s.optString("a"), list(s.optJSONArray("e")) { b, k ->
                val o = b.getJSONObject(k)
                IcsEvent(o.optString("t"), o.optString("l"), o.optString("d"), o.getLong("b"), o.getLong("f"), o.optBoolean("all"), o.optString("z").ifEmpty { "UTC" },
                    text(o, "r"), text(o, "u"), list(o.optJSONArray("x")) { x, n -> x.getLong(n) }, list(o.optJSONArray("m")) { m, n -> m.getInt(n) },
                    if (o.has("c")) o.getInt("c") else null)
            })
        }.filter { it.events.isNotEmpty() }
    }.getOrDefault(emptyList())

    private fun same(title: String, start: Long, allDay: Boolean) = "$start|$allDay|${title.trim()}"

    /** Those of [events] that no calendar on this phone has yet (same name and start), so nothing doubles what the account brought back. */
    fun missing(ctx: Context, events: List<IcsEvent>): List<IcsEvent> {
        val there = HashSet<String>()
        Store.localEvents.toList().forEach { there += same(it.title, it.begin, it.allDay) }
        if (CalendarRepo.canRead(ctx)) runCatching {
            ctx.contentResolver.query(CalendarContract.Events.CONTENT_URI, arrayOf(CalendarContract.Events.TITLE, CalendarContract.Events.DTSTART, CalendarContract.Events.ALL_DAY),
                "${CalendarContract.Events.DELETED} = 0", null, null)?.use { c -> while (c.moveToNext()) there += same(c.getString(0) ?: "", c.getLong(1), c.getInt(2) == 1) }
        }
        return events.filter { same(it.title, it.start, it.allDay) !in there }
    }
}
