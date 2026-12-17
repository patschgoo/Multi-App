package com.multiapp.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneId

/** One earlier state of a note: the last text it had on that day. */
data class NoteVersion(val time: Long, val note: Note)

/**
 * Earlier versions of notes ("Frühere Versionen"): for every day a note changed, the last state of that day is kept,
 * up to 30 per note. Stored apart from data.json in versions.json. Locked notes are never kept here.
 */
object NoteVersions {
    private const val MAX = 30
    private var cache: MutableMap<Long, MutableList<NoteVersion>>? = null
    private fun file(ctx: Context) = File(ctx.filesDir, "versions.json")

    @Synchronized
    private fun all(ctx: Context): MutableMap<Long, MutableList<NoteVersion>> {
        cache?.let { return it }
        val m = mutableMapOf<Long, MutableList<NoteVersion>>()
        runCatching {
            val o = JSONObject(file(ctx).readText())
            o.keys().forEach { k ->
                val a = o.getJSONArray(k)
                m[k.toLong()] = (0 until a.length()).map { a.getJSONObject(it) }
                    .map { NoteVersion(it.getLong("t"), Store.noteFrom(it.getJSONObject("n"))) }.toMutableList()
            }
        }
        cache = m
        return m
    }

    @Synchronized
    private fun write(ctx: Context) {
        val m = cache ?: return
        val o = JSONObject()
        m.forEach { (k, l) -> if (l.isNotEmpty()) o.put(k.toString(), JSONArray(l.map { JSONObject().put("t", it.time).put("n", Store.noteTo(it.note)) })) }
        runCatching { file(ctx).writeText(o.toString()) }
    }

    private fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

    /** Called with the note as it was before a change. */
    @Synchronized
    fun keep(ctx: Context, old: Note) {
        val l = all(ctx).getOrPut(old.id) { mutableListOf() }
        val d = day(old.modified)
        l.removeAll { day(it.time) == d }
        l.add(NoteVersion(old.modified, old))
        l.sortByDescending { it.time }
        while (l.size > MAX) l.removeAt(l.lastIndex)
        write(ctx)
    }

    /** Earlier versions, newest first, without the ones from today (today is the note itself). */
    @Synchronized
    fun of(ctx: Context, id: Long): List<NoteVersion> {
        val today = day(System.currentTimeMillis())
        return all(ctx)[id].orEmpty().filter { day(it.time) != today }
    }

    @Synchronized
    fun drop(id: Long) {
        runCatching { val m = all(Store.app); if (m.remove(id) != null) write(Store.app) }
    }

    /** Removes the versions of notes that no longer exist (neither in Notizen nor in Zuletzt gelöscht). */
    @Synchronized
    fun retainOnly(ctx: Context, ids: Set<Long>) {
        runCatching { val m = all(ctx); if (m.keys.removeAll { it !in ids }) write(ctx) }
    }
}
