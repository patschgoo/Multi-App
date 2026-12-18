package com.multiapp.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/** One earlier state of a note: the last text it had on that day. */
data class NoteVersion(val time: Long, val note: Note)

/**
 * Earlier versions of notes ("Frühere Versionen"): for every day a note changed, the last state of that day is kept,
 * up to 30 per note. Stored apart from data.json in versions.json and part of the Sicherung. Locked notes are never kept here.
 * Changes are kept in memory and written a few seconds later in the background (temp file, then renamed).
 */
object NoteVersions {
    private const val MAX = 30
    private const val WRITE_DELAY = 3L
    private var cache: MutableMap<Long, MutableList<NoteVersion>>? = null
    private var ctx: Context? = null
    private val io = Executors.newSingleThreadScheduledExecutor()
    private var pending: ScheduledFuture<*>? = null
    private fun file(ctx: Context) = File(ctx.filesDir, "versions.json")

    @Synchronized
    private fun all(ctx: Context): MutableMap<Long, MutableList<NoteVersion>> {
        cache?.let { return it }
        this.ctx = ctx.applicationContext
        val f = file(ctx)
        val m = mutableMapOf<Long, MutableList<NoteVersion>>()
        if (f.exists()) {
            val text = runCatching { f.readText() }.getOrNull()
            val o = text?.let { runCatching { JSONObject(it) }.getOrNull() }
            // A damaged file is kept aside instead of being overwritten with an empty history.
            if (o == null) SafeFile.keepBroken(f) else fill(m, o)
        }
        cache = m
        return m
    }

    /** Reads every note's list and every version on its own; damaged ones are skipped. */
    private fun fill(m: MutableMap<Long, MutableList<NoteVersion>>, o: JSONObject) {
        o.keys().forEach { k ->
            runCatching {
                val a = o.getJSONArray(k)
                val l = mutableListOf<NoteVersion>()
                for (i in 0 until a.length()) runCatching {
                    val v = a.getJSONObject(i)
                    l.add(NoteVersion(v.getLong("t"), Store.noteFrom(v.getJSONObject("n"))))
                }
                if (l.isNotEmpty()) m[k.toLong()] = l
            }
        }
    }

    @Synchronized
    private fun text(m: Map<Long, List<NoteVersion>>): String {
        val o = JSONObject()
        m.forEach { (k, l) ->
            if (l.isNotEmpty() && l.none { it.note.locked })
                o.put(k.toString(), JSONArray(l.map { JSONObject().put("t", it.time).put("n", Store.noteTo(it.note)) }))
        }
        return o.toString()
    }

    /** Writes a few seconds after the last change, off the main thread. */
    @Synchronized
    private fun writeLater() {
        pending?.cancel(false)
        pending = io.schedule(Runnable { writeNow() }, WRITE_DELAY, TimeUnit.SECONDS)
    }

    private fun writeNow() {
        val c = ctx ?: return
        val t = synchronized(this) { pending = null; cache?.let { text(it) } } ?: return
        runCatching { SafeFile.write(file(c), t.toByteArray()) }
    }

    /** Writes waiting changes now (in the background). */
    @Synchronized
    fun flush() {
        if (pending == null) return
        pending?.cancel(false)
        pending = io.schedule(Runnable { writeNow() }, 0, TimeUnit.SECONDS)
    }

    private fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

    /** Called with the note as it was before a change. */
    @Synchronized
    fun keep(ctx: Context, old: Note) {
        if (old.locked) return
        val l = all(ctx).getOrPut(old.id) { mutableListOf() }
        val d = day(old.modified)
        l.removeAll { day(it.time) == d }
        l.add(NoteVersion(old.modified, old))
        l.sortByDescending { it.time }
        while (l.size > MAX) l.removeAt(l.lastIndex)
        writeLater()
    }

    /** Earlier versions, newest first, without the ones from today (today is the note itself). */
    @Synchronized
    fun of(ctx: Context, id: Long): List<NoteVersion> {
        val today = day(System.currentTimeMillis())
        return all(ctx)[id].orEmpty().filter { day(it.time) != today }
    }

    @Synchronized
    fun drop(id: Long) {
        runCatching { val m = all(Store.app); if (m.remove(id) != null) writeLater() }
    }

    /** Removes the history of all these notes (locked notes keep none). */
    @Synchronized
    fun dropAll(ctx: Context, ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val m = all(ctx)
        var changed = false
        ids.forEach { if (m.remove(it) != null) changed = true }
        if (changed) writeLater()
    }

    /** The whole history as JSON text, for the Sicherung (never with locked notes). */
    @Synchronized
    fun backupText(ctx: Context): String {
        val locked = Store.notes.filter { it.locked }.map { it.id }.toSet()
        return text(all(ctx).filterKeys { it !in locked })
    }

    /** Replaces the history with the one from a Sicherung and writes it. */
    @Synchronized
    fun restore(ctx: Context, text: String) {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return
        val m = mutableMapOf<Long, MutableList<NoteVersion>>()
        fill(m, o)
        this.ctx = ctx.applicationContext
        cache = m
        writeLater()
        flush()
    }

    /** Removes the versions of notes that no longer exist (neither in Notizen nor in Zuletzt gelöscht). */
    @Synchronized
    fun retainOnly(ctx: Context, ids: Set<Long>) {
        runCatching { val m = all(ctx); if (m.keys.removeAll { it !in ids }) writeLater() }
    }
}
