package com.multiapp.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** One task of a list template: [offset] days from the key date (negative = before), null = no due date. */
data class TplItem(val title: String, val offset: Int? = null)

/** A task list template („Umzug“ with the moving day as key date). */
data class TaskTpl(val name: String, val items: List<TplItem>, val keyLabel: String = "Stichtag", val builtin: Boolean = false) {
    val dated: Boolean get() = items.any { it.offset != null }
}

/** An event template: title, length, reminders, colour, repeat (picked together 16C). */
data class EventTpl(
    val name: String, val title: String = name, val minutes: Int = 60, val allDay: Boolean = false,
    val reminders: List<Int> = emptyList(), val color: Int? = null, val location: String = "", val rrule: String? = null,
    val builtin: Boolean = false,
)

/**
 * Templates for task lists with dates counted from a key date, and for events (picked together 16C).
 * Own templates are kept in [Prefs.tplJson], so they are part of the backup.
 */
object ListTemplates {
    val builtinTasks = listOf(
        TaskTpl("Umzug", listOf(
            TplItem("Wohnung kündigen", -90), TplItem("Umzugshelfer oder Firma organisieren", -42), TplItem("Urlaub für den Umzug nehmen", -42),
            TplItem("Halteverbot beantragen", -30), TplItem("Kartons besorgen", -21), TplItem("Nachsendeauftrag stellen", -7),
            TplItem("Strom, Gas und Internet ummelden", -7), TplItem("Kartons packen", -1), TplItem("Zählerstände notieren", 0),
            TplItem("Wohnungsübergabe", 1), TplItem("Beim Bürgeramt ummelden", 14),
        ), "Umzugstag", builtin = true),
        TaskTpl("Reise", listOf(
            TplItem("Reisepass und Ausweis prüfen", -30), TplItem("Reiseversicherung prüfen", -14), TplItem("Haustier- oder Blumensitter fragen", -14),
            TplItem("Geld und Karten für unterwegs", -7), TplItem("Packliste durchgehen", -2), TplItem("Online einchecken", -1),
            TplItem("Fenster zu, Müll raus", 0),
        ), "Abreise", builtin = true),
        TaskTpl("Feier", listOf(
            TplItem("Gäste einladen", -21), TplItem("Essen und Getränke planen", -10), TplItem("Einkaufen", -2), TplItem("Dekorieren", -1),
            TplItem("Aufräumen", 1),
        ), "Feier", builtin = true),
    )

    val builtinEvents = listOf(
        EventTpl("Zahnarzt-Kontrolle", minutes = 30, reminders = listOf(1440), color = 0xFFD50000.toInt(), builtin = true),
        EventTpl("Training", minutes = 60, color = 0xFF0B8043.toInt(), rrule = "FREQ=WEEKLY", builtin = true),
        EventTpl("Besprechung", minutes = 60, reminders = listOf(15), builtin = true),
    )

    // ---------------------------------------------------------------- pure (unit-tested)

    /** The tasks of [t] with their due dates for the key date [key] (null = no dates). */
    fun dueDates(t: TaskTpl, key: LocalDate?): List<Pair<String, LocalDate?>> =
        t.items.map { it.title to if (key != null && it.offset != null) key.plusDays(it.offset.toLong()) else null }

    /** A template from a list's tasks: with a key date the due dates become offsets, else none. */
    fun fromTasks(name: String, tasks: List<Pair<String, LocalDate?>>, key: LocalDate?, keyLabel: String = "Stichtag"): TaskTpl =
        TaskTpl(name, tasks.map { (title, due) ->
            TplItem(title, if (key != null && due != null) java.time.temporal.ChronoUnit.DAYS.between(key, due).toInt() else null)
        }, keyLabel)

    /** „30 Tage vorher“, „am Stichtag“, „2 Tage danach“ */
    fun offsetText(o: Int?): String = when {
        o == null -> ""
        o == 0 -> "am Stichtag"
        o == -1 -> "1 Tag vorher"
        o < 0 -> "${-o} Tage vorher"
        o == 1 -> "1 Tag danach"
        else -> "$o Tage danach"
    }

    fun toJson(tasks: List<TaskTpl>, events: List<EventTpl>): String = JSONObject()
        .put("lists", JSONArray(tasks.map { t ->
            JSONObject().put("n", t.name).put("k", t.keyLabel).put("i", JSONArray(t.items.map { i ->
                JSONObject().put("t", i.title).apply { if (i.offset != null) put("o", i.offset) }
            }))
        }))
        .put("events", JSONArray(events.map { e ->
            JSONObject().put("n", e.name).put("t", e.title).put("m", e.minutes).put("a", e.allDay).put("r", JSONArray(e.reminders))
                .put("l", e.location).apply { if (e.color != null) put("c", e.color); if (e.rrule != null) put("rr", e.rrule) }
        }))
        .toString()

    fun parse(json: String): Pair<List<TaskTpl>, List<EventTpl>> = runCatching {
        if (json.isBlank()) return emptyList<TaskTpl>() to emptyList()
        val o = JSONObject(json)
        val lists = o.optJSONArray("lists")?.let { a ->
            (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { t ->
                TaskTpl(t.optString("n"), t.optJSONArray("i")?.let { ia ->
                    (0 until ia.length()).mapNotNull { ia.optJSONObject(it) }.map { i -> TplItem(i.optString("t"), if (i.has("o")) i.optInt("o") else null) }
                } ?: emptyList(), t.optString("k", "Stichtag"))
            }
        } ?: emptyList()
        val events = o.optJSONArray("events")?.let { a ->
            (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { e ->
                EventTpl(e.optString("n"), e.optString("t", e.optString("n")), e.optInt("m", 60), e.optBoolean("a"),
                    e.optJSONArray("r")?.let { r -> (0 until r.length()).map { r.optInt(it) } } ?: emptyList(),
                    if (e.has("c")) e.optInt("c") else null, e.optString("l"), if (e.has("rr")) e.optString("rr") else null)
            }
        } ?: emptyList()
        lists.filter { it.name.isNotBlank() } to events.filter { it.name.isNotBlank() }
    }.getOrDefault(emptyList<TaskTpl>() to emptyList())

    // ---------------------------------------------------------------- stored

    fun ownTasks(): List<TaskTpl> = parse(Store.prefs.tplJson).first
    fun ownEvents(): List<EventTpl> = parse(Store.prefs.tplJson).second
    fun allTasks(): List<TaskTpl> = ownTasks() + builtinTasks.filter { b -> ownTasks().none { it.name == b.name } }
    fun allEvents(): List<EventTpl> = ownEvents() + builtinEvents.filter { b -> ownEvents().none { it.name == b.name } }

    private fun store(tasks: List<TaskTpl>, events: List<EventTpl>) {
        Store.prefs = Store.prefs.copy(tplJson = toJson(tasks, events)); Store.save()
    }

    fun saveTask(t: TaskTpl) = store(ownTasks().filter { it.name != t.name } + t.copy(builtin = false), ownEvents())
    fun deleteTask(name: String) = store(ownTasks().filter { it.name != name }, ownEvents())
    fun saveEvent(e: EventTpl) = store(ownTasks(), ownEvents().filter { it.name != e.name } + e.copy(builtin = false))
    fun deleteEvent(name: String) = store(ownTasks(), ownEvents().filter { it.name != name })

    /** Makes the list [listName] with the tasks of [t]; returns how many were made. */
    fun create(t: TaskTpl, key: LocalDate?, listName: String): Int {
        val name = listName.trim().ifBlank { t.name }
        if (name != Task.DEFAULT_LIST && name !in Store.taskLists) Store.taskLists.add(name)
        val list = dueDates(t, key)
        val now = System.currentTimeMillis()
        list.forEachIndexed { i, (title, due) ->
            Store.upsertTask(Task(id = System.nanoTime() + i, title = title, list = name, due = due?.toEpochDay(), created = now + i))
        }
        Store.save()
        return list.size
    }
}
