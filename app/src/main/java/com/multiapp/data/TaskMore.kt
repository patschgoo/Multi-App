package com.multiapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/** @tags in task titles (features 10C): „Druckerpapier @büro morgen“. */
object TaskTags {
    private val RX = Regex("(^|\\s)@([\\p{L}\\p{N}_\\-]{1,40})")

    fun of(title: String): List<String> = RX.findAll(title).map { it.groupValues[2].lowercase() }.distinct().toList()

    fun strip(title: String): String = RX.replace(title, " ").replace(Regex("\\s{2,}"), " ").trim().ifBlank { title.trim() }

    /** Character ranges of the @tags in [text] (for the highlight while typing). */
    fun spans(text: String): List<IntRange> = RX.findAll(text).map { m ->
        val start = m.range.first + m.groupValues[1].length
        start..m.range.last
    }.toList()

    /** All tags in open tasks, most used first. */
    fun all(): List<String> = Store.tasks.filter { !it.done }.flatMap { it.tags }.groupingBy { it }.eachCount()
        .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key }
}

/**
 * An own view in Aufgaben (features 10C): all open tasks that match. [kind]: "tag" (value = tag), "due"
 * (value = heute / woche / ueberfaellig / ohne), "list" (value = list name), "star", "prio" (value = 1..3, at least).
 */
data class TaskView(val name: String, val kind: String, val value: String = "") {
    fun matches(t: Task, today: Long = LocalDate.now().toEpochDay()): Boolean = when (kind) {
        "tag" -> value.lowercase() in t.tags
        "due" -> when (value) {
            "heute" -> t.due != null && t.due <= today
            "woche" -> t.due != null && t.due <= today + 7
            "ueberfaellig" -> t.due != null && t.due < today
            "ohne" -> t.due == null
            else -> t.due != null
        }
        "list" -> t.list == value
        "star" -> t.important
        "prio" -> t.prio >= (value.toIntOrNull() ?: 1)
        else -> false
    }

    fun toJson(): JSONObject = JSONObject().put("n", name).put("k", kind).put("v", value)

    companion object {
        fun from(o: JSONObject): TaskView? {
            val n = o.optString("n").takeIf { it.isNotBlank() } ?: return null
            return TaskView(n, o.optString("k", "tag"), o.optString("v", ""))
        }
    }
}

/**
 * Small extras for tasks and reminders (features 10C and 13A), kept in their own file tasks_more.json
 * (also in the backup): own views, the snooze buttons and which tasks/events remind like an alarm.
 */
object TaskMore {
    const val FILE = "tasks_more.json"
    val DEFAULT_SNOOZE = listOf("m15", "m60", "t540")
    private var loaded = false

    var views by mutableStateOf<List<TaskView>>(emptyList())
        private set
    /** snooze buttons on reminders: "m15" = 15 minutes, "t540" = tomorrow 9:00 (minutes of the day) */
    var snooze by mutableStateOf(DEFAULT_SNOOZE)
        private set
    /** "task:<id>" / "event:<id>": rings full screen like an alarm instead of a plain notification */
    var ring by mutableStateOf<Set<String>>(emptySet())
        private set
    /** Aufgaben: show the @tag chips above the list */
    var tagChips by mutableStateOf(true)
        private set

    /** what can be picked for a snooze button */
    val SNOOZE_CHOICES = listOf("m5", "m10", "m15", "m30", "m60", "m120", "m180", "t420", "t480", "t540", "t600", "t720")

    fun ensure(ctx: Context? = null) {
        if (loaded) return
        val c = ctx ?: runCatching { Store.app }.getOrNull() ?: return
        // before the first unlock the file can't be seen: stay unloaded, so it is read once the phone is unlocked (re-check 2A)
        if (DirectBoot.locked(c)) return
        loaded = true
        val f = File(c.filesDir, FILE)
        val o = SideFiles.readObject(f, "Aufgaben-Extras", c) ?: return
        views = o.optJSONArray("views")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(TaskView::from) } } ?: emptyList()
        snooze = o.optJSONArray("snooze")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it in SNOOZE_CHOICES } }
            ?.takeIf { it.isNotEmpty() }?.take(3) ?: DEFAULT_SNOOZE
        ring = o.optJSONArray("ring")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: emptySet()
        tagChips = o.optBoolean("tagChips", true)
    }

    /** Read again (after a restore). */
    fun reload(ctx: Context) { loaded = false; views = emptyList(); snooze = DEFAULT_SNOOZE; ring = emptySet(); tagChips = true; ensure(ctx) }

    private fun save() {
        val c = runCatching { Store.app }.getOrNull() ?: return
        val o = JSONObject().put("views", JSONArray(views.map { it.toJson() })).put("snooze", JSONArray(snooze))
            .put("ring", JSONArray(ring.toList())).put("tagChips", tagChips)
        SideFiles.write(File(c.filesDir, FILE), o.toString())
    }

    fun addView(v: TaskView) { ensure(); views = views.filter { it.name != v.name } + v; save() }
    fun removeView(name: String) { ensure(); views = views.filter { it.name != name }; save() }
    fun changeSnooze(l: List<String>) { ensure(); snooze = l.filter { it in SNOOZE_CHOICES }.distinct().take(3).ifEmpty { DEFAULT_SNOOZE }; save() }
    fun changeTagChips(on: Boolean) { ensure(); tagChips = on; save() }

    fun rings(kind: String, id: Long): Boolean { ensure(); return "$kind:$id" in ring }
    fun setRing(kind: String, id: Long, on: Boolean) {
        ensure()
        val k = "$kind:$id"
        ring = if (on) ring + k else ring - k
        save()
    }

    /** „15 Min.“, „1 Std.“, „Morgen 9:00“ */
    fun label(key: String): String {
        val n = key.drop(1).toIntOrNull() ?: 10
        return if (key.startsWith("t")) "Morgen %d:%02d".format(n / 60, n % 60)
        else if (n >= 60 && n % 60 == 0) "${n / 60} Std." else "$n Min."
    }

    /** The moment a snooze button means, from [now]. */
    fun at(key: String, now: Long = System.currentTimeMillis()): Long {
        val n = key.drop(1).toIntOrNull() ?: 10
        if (!key.startsWith("t")) return now + n * 60_000L
        val zone = java.time.ZoneId.systemDefault()
        val d = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1)
        return d.atTime(n / 60, n % 60).atZone(zone).toInstant().toEpochMilli()
    }
}
