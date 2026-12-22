package com.multiapp.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Looks into a backup or an earlier state without restoring it (long run 8A): what is in it, compared with the phone,
 * and puts single things back while everything else stays as it is. Works on the data as JSON only (unit-tested).
 */
object BackupLook {
    enum class Kind(val label: String) { NOTE("Notizen"), TASK("Aufgaben"), EVENT("Termine"), PIC("Bilder"), MORE("Mehr") }
    enum class State { MISSING, OTHER, SAME }

    /** One thing of the backup. [part]: where it is in data.json; [id] finds it there. */
    data class Item(val kind: Kind, val part: String, val id: String, val title: String, val sub: String, val state: State) {
        val key get() = "$part/$id"
    }

    /** Settings are one thing: they only make sense together. */
    const val SETTINGS = "settings"
    private val SETTING_PARTS = listOf("settings", "prefs", "look")
    /** Not a change of the thing itself. */
    private val IGNORED = setOf("modified", "created", "ord", "image", "v")
    /** Counters and last positions in the settings change all the time without the person changing a setting. */
    private val COUNTERS = setOf("tileUse", "plusUse", "useCount", "toolLast", "galLastTab", "clockTab", "calcTab", "moveTargets", "lastCal", "calcMem")

    private fun JSONObject.list(key: String): List<JSONObject> = optJSONArray(key)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()
    private fun JSONObject.text(key: String) = if (isNull(key)) "" else optString(key)

    /** [v] as text in a fixed order, without empty values, so an older backup format compares equal; photos count by their name. */
    internal fun plain(v: Any?, skip: Set<String> = IGNORED): String = when (v) {
        null, JSONObject.NULL, false, "" -> ""
        is JSONObject -> v.keys().asSequence().filter { it !in skip }.sorted().map { it to plain(v.get(it), skip) }.filter { it.second.isNotEmpty() }
            .joinToString(",") { (k, x) -> "$k:$x" }.let { if (it.isEmpty()) "" else "{$it}" }
        is JSONArray -> (0 until v.length()).joinToString(",") { plain(v.get(it), skip) }.let { if (v.length() == 0) "" else "[$it]" }
        is Number -> v.toDouble().let { if (it == 0.0) "" else if (it == Math.rint(it) && Math.abs(it) < 1e15) v.toLong().toString() else it.toString() }
        else -> v.toString().let { s -> if ("/images/" in s && '\n' !in s) s.substringAfterLast('/') else s }
    }

    private fun first(vararg s: String) = s.firstOrNull { it.isNotBlank() }?.trim()?.lineSequence()?.first()?.take(120) ?: "Ohne Titel"

    private fun steps(o: JSONObject, key: String) = o.list(key).map { it.text("t").ifEmpty { it.text("title") } }

    /** Everything in [backup] with its state on the phone: missing things first, then changed ones. [day] writes a time as a date. */
    fun items(phone: JSONObject, backup: JSONObject, day: (Long) -> String = { "" }): List<Item> {
        val r = mutableListOf<Item>()
        fun part(kind: Kind, part: String, id: String, title: (JSONObject) -> String, sub: (JSONObject) -> String) {
            val here = phone.list(part).associateBy { it.text(id) }
            backup.list(part).forEach { o ->
                val k = o.text(id)
                val h = here[k]
                r += Item(kind, part, k, title(o), sub(o), if (h == null) State.MISSING else if (plain(h) == plain(o)) State.SAME else State.OTHER)
            }
        }
        part(Kind.NOTE, "notes", "id", { o ->
            if (o.text("pass").isNotEmpty() && o.text("title").isBlank()) "Gesperrte Notiz"
            else first(o.text("title"), if (o.optBoolean("check")) steps(o, "items").firstOrNull().orEmpty() else o.text("body"))
        }, { o -> if (o.text("pass").isNotEmpty()) "Gesperrt" else (if (o.optBoolean("check")) steps(o, "items").joinToString(", ") else o.text("body")).replace('\n', ' ').take(80) })
        part(Kind.TASK, "tasks", "id", { first(it.text("title")) }, { o ->
            listOfNotNull(o.text("list").ifEmpty { null }, "erledigt".takeIf { o.optBoolean("done") }).joinToString(" · ") })
        part(Kind.EVENT, "localEvents", "id", { first(it.text("t")) }, { o -> day(o.optLong("b")) + if (o.text("r").isNotEmpty()) " · Serie" else "" })
        part(Kind.MORE, "habits", "id", { first(it.text("name"), it.text("n")) }, { "Gewohnheit" })
        part(Kind.MORE, "templates", "n", { first(it.text("n")) }, { "Notiz-Vorlage" })
        part(Kind.MORE, "servers", "id", { first(it.text("name"), it.text("host")) }, { "Server" })
        if (backup.has("settings") || backup.has("prefs") || backup.has("look")) {
            val same = SETTING_PARTS.all { plain(phone.opt(it), COUNTERS) == plain(backup.opt(it), COUNTERS) }
            r += Item(Kind.MORE, SETTINGS, SETTINGS, "Einstellungen und Aussehen", "alle zusammen", if (same) State.SAME else State.OTHER)
        }
        return r.sortedBy { it.state.ordinal }
    }

    /**
     * The phone's data with [picks] of the backup in it: what is there under the same number is replaced, the rest is added.
     * A thing that comes back leaves the Papierkorb; its list or folder is made again when it is gone.
     */
    fun merge(phone: JSONObject, backup: JSONObject, picks: Collection<Item>): JSONObject {
        val out = JSONObject(phone.toString())
        picks.filter { it.kind != Kind.PIC }.groupBy { it.part }.forEach { (part, l) ->
            if (part == SETTINGS) {
                SETTING_PARTS.forEach { k -> backup.opt(k)?.let { out.put(k, it) } }
                return@forEach
            }
            val idKey = if (part == "templates") "n" else "id"
            val want = l.map { it.id }.toSet()
            val take = backup.list(part).filter { it.text(idKey) in want }.associateBy { it.text(idKey) }
            val now = out.list(part)
            val there = now.map { it.text(idKey) }.toSet()
            out.put(part, JSONArray(now.map { take[it.text(idKey)] ?: it } + take.filterKeys { it !in there }.values))
            fun addNames(key: String, names: List<String>) {
                val a = out.optJSONArray(key) ?: JSONArray()
                val have = (0 until a.length()).map { a.optString(it) }.toMutableSet()
                names.filter { it.isNotBlank() && have.add(it) }.forEach { a.put(it) }
                out.put(key, a)
            }
            when (part) {
                "notes" -> addNames("folders", take.values.map { it.text("folder") })
                "tasks" -> addNames("taskLists", take.values.map { it.text("list") }.filter { Tr.load(it) != Task.DEFAULT_LIST })
            }
            val bin = when (part) { "notes" -> "noteTrash" to "n"; "tasks" -> "taskTrash" to "t"; "localEvents", "habits" -> "itemTrash" to "d"; else -> null }
            if (bin != null) out.put(bin.first, JSONArray(out.list(bin.first).filter { e -> e.optJSONObject(bin.second)?.text("id") !in want }))
        }
        return out
    }

    /** Which files of the backup's images folder belong to [picks]: photos and recordings of notes, attachments of tasks and events. */
    fun files(backup: JSONObject, picks: Collection<Item>, all: Collection<String>): List<String> {
        val want = picks.filter { it.part == "notes" }.map { it.id }.toSet()
        val named = backup.list("notes").filter { it.text("id") in want }.flatMap { o ->
            val a = o.optJSONArray("photos")
            (0 until (a?.length() ?: 0)).map { a!!.optString(it) } + o.text("memo") + o.text("image")
        }.map { it.substringAfterLast('/') }.toSet()
        val starts = picks.mapNotNull { when (it.part) { "tasks" -> "att_t${it.id}_"; "localEvents" -> "att_ev${it.id}_"; else -> null } }
        val pics = picks.filter { it.kind == Kind.PIC }.map { it.id }.toSet()
        return all.filter { n -> n in named || n in pics || starts.any { n.startsWith(it) } }
    }
}
