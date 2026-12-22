package com.multiapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/**
 * „Verknüpfen“ (Zusammenspiel 14A): a note, a task, a task list, an event, a file or a folder can be linked with any other
 * of them. A link is only a reference (no copy), both sides show it, and the search finds the other side too.
 * Kept in filesDir/links.json, part of the Sicherung (merged on restore like the other side files).
 *
 * Refs: note and task = their id, list = the list's name, event = the event id ([End.at] = the start of the linked
 * occurrence, to open it), file and folder = the absolute path (or a content:// address when Multi-App has no
 * access to all files).
 */
object Links {
    const val FILE = "links.json"
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "links").apply { isDaemon = true } }

    enum class Kind(val key: String, val label: String) {
        NOTE("note", "Notiz"), TASK("task", "Aufgabe"), LIST("list", "Liste"), EVENT("event", "Termin"),
        FILE("file", "Datei"), FOLDER("folder", "Ordner");
        companion object { fun of(k: String?) = entries.firstOrNull { it.key == k } }
    }

    /** One side of a link; [label] is the name it had when it was linked (notes, tasks and lists show their current one). */
    data class End(val kind: Kind, val ref: String, val label: String, val at: Long = 0L) {
        val key get() = kind.key + ":" + ref
        fun toJson(): JSONObject = JSONObject().put("k", kind.key).put("r", ref).put("l", label).apply { if (at != 0L) put("t", at) }
        companion object {
            fun fromJson(o: JSONObject?): End? {
                o ?: return null
                val k = Kind.of(o.optString("k")) ?: return null
                val r = o.optString("r").takeIf { it.isNotEmpty() } ?: return null
                return End(k, r, o.optString("l"), o.optLong("t", 0L))
            }
            fun note(n: Note) = End(Kind.NOTE, n.id.toString(), n.displayTitle)
            fun task(t: Task) = End(Kind.TASK, t.id.toString(), t.title)
            fun list(name: String) = End(Kind.LIST, name, name)
            fun event(e: Ev) = End(Kind.EVENT, e.id.toString(), e.title.ifBlank { "Termin" }, e.begin)
            fun file(f: File) = End(if (f.isDirectory) Kind.FOLDER else Kind.FILE, f.absolutePath, f.name)
        }
    }

    data class Link(val a: End, val b: End) {
        /** the same for both directions, so a link is never there twice */
        val id get() = listOf(a.key, b.key).sorted().joinToString("|")
        fun other(key: String): End? = when (key) { a.key -> b; b.key -> a; else -> null }
        fun toJson(): JSONObject = JSONObject().put("id", id).put("a", a.toJson()).put("b", b.toJson())
    }

    var all by mutableStateOf<List<Link>>(emptyList())
        private set
    private var file: File? = null

    @Synchronized
    fun load(ctx: Context) {
        if (file != null) return
        val f = File(ctx.filesDir, FILE)
        file = f
        val arr = SideFiles.readObject(f, "Verknüpfungen", ctx)?.optJSONArray("links") ?: return
        all = parse(arr)
    }

    internal fun parse(arr: JSONArray): List<Link> {
        val out = LinkedHashMap<String, Link>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val a = End.fromJson(o.optJSONObject("a")) ?: continue
            val b = End.fromJson(o.optJSONObject("b")) ?: continue
            if (a.key == b.key) continue
            Link(a, b).let { out.putIfAbsent(it.id, it) }
        }
        return out.values.toList()
    }

    /** Reads links.json again (after a Sicherung was merged into it). */
    fun reload(ctx: Context) { synchronized(this) { file = null }; load(ctx) }

    private fun save() {
        val f = file ?: return
        val text = JSONObject().put("links", JSONArray().apply { all.forEach { put(it.toJson()) } }).toString()
        io.execute { SideFiles.write(f, text) }
    }

    /** Everything linked with [key] (see [End.key]). */
    fun of(key: String): List<End> = all.mapNotNull { it.other(key) }

    fun count(key: String): Int = all.count { it.a.key == key || it.b.key == key }

    /** Links [a] with [b]; false when it is the same thing or they are linked already. */
    fun add(ctx: Context, a: End, b: End): Boolean {
        load(ctx)
        if (a.key == b.key) return false
        val l = Link(a, b)
        if (all.any { it.id == l.id }) return false
        all = all + l
        save()
        return true
    }

    /** Removes the link between [a] and [b]; returns it for „Rückgängig“. */
    fun remove(ctx: Context, a: String, b: String): Link? {
        load(ctx)
        val l = all.firstOrNull { (it.a.key == a && it.b.key == b) || (it.a.key == b && it.b.key == a) } ?: return null
        all = all - l
        save()
        return l
    }

    fun restore(ctx: Context, l: Link) {
        load(ctx)
        if (all.none { it.id == l.id }) { all = all + l; save() }
    }

    /** Something got a new ref or name (an event saved under a new id or title, a renamed list): its links follow. */
    fun rekey(ctx: Context, kind: Kind, from: String, to: String, label: String? = null) {
        load(ctx)
        val old = kind.key + ":" + from
        var changed = false
        fun fix(e: End) = if (e.key == old && (from != to || (label != null && label != e.label))) { changed = true; e.copy(ref = to, label = label ?: e.label) } else e
        val next = all.map { Link(fix(it.a), fix(it.b)) }.filter { it.a.key != it.b.key }.distinctBy { it.id }
        if (changed) { all = next; save() }
    }

    /** Every linked file ([Moved] looks after them). */
    fun filePaths(): List<String> = all.flatMap { listOf(it.a, it.b) }.filter { it.kind == Kind.FILE }.map { it.ref }

    /** A file or folder moved or renamed in Dateien: links to it (and to files inside a folder) go along. */
    fun moved(ctx: Context, from: File, to: File) {
        load(ctx)
        val f = from.absolutePath; val t = to.absolutePath
        var changed = false
        fun fix(e: End): End {
            if (e.kind != Kind.FILE && e.kind != Kind.FOLDER) return e
            return when {
                e.ref == f -> { changed = true; e.copy(ref = t, label = to.name) }
                e.ref.startsWith("$f/") -> { changed = true; e.copy(ref = t + e.ref.removePrefix(f)) }
                else -> e
            }
        }
        if (all.none { it.a.ref.startsWith(f) || it.b.ref.startsWith(f) }) return
        val next = all.map { Link(fix(it.a), fix(it.b)) }.distinctBy { it.id }
        if (changed) { all = next; save() }
    }

    /** The name shown for [e]: notes, tasks and lists by their current name; null when the note or task is gone for good. */
    fun labelOf(e: End): String? = when (e.kind) {
        Kind.NOTE -> e.ref.toLongOrNull()?.let { id -> Store.notes.firstOrNull { it.id == id } }?.displayTitle
        Kind.TASK -> e.ref.toLongOrNull()?.let { id -> Store.tasks.firstOrNull { it.id == id } }?.title
        Kind.LIST -> if (e.ref in Store.taskLists || e.ref == Task.DEFAULT_LIST) e.ref else null
        else -> e.label
    }

    /** A file or folder that is not there any more (content:// addresses are taken as there). */
    fun missing(e: End): Boolean = (e.kind == Kind.FILE || e.kind == Kind.FOLDER) && e.ref.startsWith("/") && !File(e.ref).exists()
}
