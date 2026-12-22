package com.multiapp.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * The Papierkorb for habits and events (long run 5A). Tasks and notes have their own lists in [Store]; screens/AllBin
 * shows all of them on one page. Everything stays [Store.TASK_TRASH_DAYS] days.
 */
object ItemTrash {
    enum class Kind { HABIT, EVENT }

    /**
     * One deleted thing. [data] is the habit, the event of the offline calendar, or the copy of a phone-calendar event.
     * [src] is the number it had (its attachments are kept under it).
     */
    data class Item(val id: Long, val kind: Kind, val data: JSONObject, val at: Long, val src: Long) {
        fun toJson(): JSONObject = JSONObject().put("id", id).put("k", kind.name).put("d", data).put("t", at).put("s", src)
    }

    fun from(o: JSONObject) = Item(o.getLong("id"), Kind.valueOf(o.getString("k")), o.getJSONObject("d"), o.getLong("t"), o.optLong("s"))

    private fun add(kind: Kind, data: JSONObject, src: Long): Long {
        val id = System.nanoTime()
        Store.itemTrash.add(0, Item(id, kind, data, System.currentTimeMillis(), src))
        Store.save()
        return id
    }

    fun put(h: Habit): Long = add(Kind.HABIT, h.toJson(), h.id)
    fun put(e: LocalEvent): Long = add(Kind.EVENT, e.toJson().put("local", true), e.id)
    fun put(f: CalendarRepo.Full): Long = add(Kind.EVENT, fullJson(f), f.id)

    fun find(id: Long) = Store.itemTrash.firstOrNull { it.id == id }
    fun drop(id: Long) { if (Store.itemTrash.removeAll { it.id == id }) Store.save() }

    /** Gone for good, with the attachments of events. */
    fun purge(ctx: Context, ids: List<Long>) {
        val gone = Store.itemTrash.filter { it.id in ids }
        Store.itemTrash.removeAll { it.id in ids }
        Store.save()
        // only when no event uses the number any more (a single occurrence shares it with its series)
        val keys = gone.filter { it.kind == Kind.EVENT && it.src != 0L && LocalCal.find(it.src) == null && Store.itemTrash.none { o -> o.src == it.src } }.map { it.src }
        if (keys.isNotEmpty()) { val app = ctx.applicationContext; Thread { keys.forEach { Attachments.removeAll(app, Attachments.eventKey(it)) } }.start() }
    }

    fun habit(i: Item): Habit = Habit.from(i.data)
    fun isLocal(i: Item) = i.data.optBoolean("local")
    fun localEvent(i: Item): LocalEvent = LocalEvent.from(i.data)

    /** The event for showing it, whichever calendar it was in. */
    fun event(i: Item): CalendarRepo.Full = if (isLocal(i)) localEvent(i).let { e ->
        CalendarRepo.Full(e.id, LocalCal.ID, e.title, e.location, e.description, e.begin, e.end, e.allDay, e.rrule, e.color, null, e.reminders, e.tz)
    } else fullFrom(i.data)

    /** Puts a habit or an event of the offline calendar back; a phone-calendar event is saved by the screen (it needs the calendar). */
    fun restore(ctx: Context, i: Item) {
        when {
            i.kind == Kind.HABIT -> habit(i).let { h ->
                // the days in the bin count like a pause: they never break the streak
                val gone = java.time.Instant.ofEpochMilli(i.at).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay() + 1
                val until = java.time.LocalDate.now().toEpochDay() - 1
                Habits.upsert(ctx, if (h.paused || until < gone) h else h.copy(pauses = h.pauses + (gone to until)))
            }
            isLocal(i) -> localEvent(i).let { e -> LocalCal.save(ctx, if (LocalCal.find(e.id) == null) e else e.copy(id = System.nanoTime(), uid = null)) }
        }
        drop(i.id)
    }

    internal fun fullJson(f: CalendarRepo.Full): JSONObject = JSONObject().put("id", f.id).put("cal", f.calId).put("t", f.title).put("l", f.location)
        .put("n", f.description).put("b", f.begin).put("e", f.end).put("a", f.allDay).put("m", JSONArray(f.reminders)).apply {
            f.rrule?.let { put("r", it) }; f.color?.let { put("c", it) }; f.colorKey?.let { put("ck", it) }; f.tz?.let { put("z", it) }
        }

    internal fun fullFrom(o: JSONObject) = CalendarRepo.Full(o.optLong("id"), o.getLong("cal"), o.optString("t"), o.optString("l"), o.optString("n"),
        o.getLong("b"), o.getLong("e"), o.optBoolean("a"), if (o.has("r")) o.getString("r") else null, if (o.has("c")) o.getInt("c") else null,
        if (o.has("ck")) o.getString("ck") else null, o.optJSONArray("m")?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: emptyList(),
        if (o.has("z")) o.getString("z") else null)
}
