package com.multiapp.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import kotlin.math.abs

/** Old path to new path, for files and whole folders (everything below a folder goes along). */
class PathMap(pairs: Map<String, String>) {
    private val exact = pairs.filter { (a, b) -> a != b && a.isNotEmpty() }
    // the longest folder first, so a folder inside a moved folder that was itself renamed wins
    private val folders = exact.keys.sortedByDescending { it.length }

    fun isEmpty() = exact.isEmpty()
    operator fun invoke(p: String): String {
        exact[p]?.let { return it }
        for (f in folders) if (p.length > f.length && p.startsWith(f) && p[f.length] == '/') return exact.getValue(f) + p.substring(f.length)
        return p
    }
    fun touches(p: String) = invoke(p) != p
    fun set(s: Set<String>): Set<String> = s.mapTo(LinkedHashSet()) { invoke(it) }
    fun list(l: List<String>): List<String> = l.map { invoke(it) }.distinct()
    /** The moved entry wins over one that was already there under the new path. */
    fun <V> keys(m: Map<String, V>): Map<String, V> {
        if (m.keys.none { touches(it) }) return m
        val out = LinkedHashMap<String, V>()
        m.forEach { (k, v) -> if (!touches(k)) out[k] = v }
        m.forEach { (k, v) -> if (touches(k)) out[invoke(k)] = v }
        return out
    }
}

/**
 * Everything the app remembers about a file hangs on its path: reading place, bookmarks, markings, playlists, favourites,
 * links, tags. [apply] carries all of it over when a file or folder is renamed or moved in Multi-App (second check 5A);
 * [look] notices files renamed or moved by other apps and offers the same (5B).
 */
object Moved {
    private val main = Handler(Looper.getMainLooper())

    /** Any thread; the change itself happens on the main thread. */
    fun apply(ctx: Context, pairs: List<Pair<File, File>>) {
        val m = PathMap(pairs.associate { it.first.absolutePath to it.second.absolutePath })
        if (m.isEmpty()) return
        val app = ctx.applicationContext
        main.post {
            runCatching { Reading.moved(m) }
            runCatching { Library.moved(app, m) }
            runCatching { AudioLib.moved(app, m) }
            runCatching { Docs.moved(app, m) }
            runCatching { Opened.moved(app, m) }
            runCatching { Music.moved(m) }
            runCatching { OwnDates.moved(app, m) }
            pairs.forEach { (a, b) -> runCatching { Links.moved(app, a, b) } }
            runCatching {
                val p = Store.prefs
                val n = p.copy(galFav = m.set(p.galFav), galHidden = m.set(p.galHidden), galPins = m.list(p.galPins),
                    gridCols = p.gridCols.mapKeys { (k, _) -> if (k.startsWith("album:")) "album:" + m(k.removePrefix("album:")) else k }, bookmarks = m.list(p.bookmarks))
                var save = n != p
                if (save) Store.prefs = n
                Store.backupJobs.forEachIndexed { i, j ->
                    if (j.folders.any { m.touches(it) }) {
                        Store.backupJobs[i] = j.copy(folders = m.list(j.folders), names = m.keys(j.names)); save = true
                    }
                }
                Store.archives.forEachIndexed { i, a -> if (m.touches(a.path)) { Store.archives[i] = a.copy(path = m(a.path)); save = true } }
                if (save) Store.save()
            }
        }
    }

    // ------------------------------------------------------------------ 5B: renamed in another app

    /** Files that seem to have a new name or place, waiting for the person's answer. */
    var found by mutableStateOf<List<Pair<File, File>>>(emptyList())
        private set

    /** The storage [f] was on is there (an SD card that is out is not "renamed"). */
    private fun present(f: File): Boolean {
        val p = f.absolutePath.split('/')
        if (p.size < 4 || p[1] != "storage") return false
        return File(if (p[2] == "emulated") "/storage/emulated/${p[3]}" else "/storage/${p[2]}").list() != null
    }

    private fun store(ctx: Context) = File(ctx.filesDir, "fileids.json")

    /** Every path something is remembered for. */
    private fun known(): Set<String> = buildSet {
        addAll(Reading.keptPaths())
        AudioLib.user.let { u -> addAll(u.fav); addAll(u.marks.keys); addAll(u.pos.keys); u.playlists.forEach { addAll(it.paths) } }
        addAll(Library.user.assign.keys)
        Docs.user.let { u -> addAll(u.fav); addAll(u.tags.keys) }
        addAll(Store.prefs.galFav)
        addAll(Links.filePaths())
    }.filterTo(HashSet()) { it.startsWith("/") }

    /**
     * Remembers size and date of every such file, and looks for the ones that are gone: a file with exactly the same
     * size, date and ending somewhere else is the same one. Only offline, one question to Android's file list. Background thread.
     */
    @Synchronized
    fun look(ctx: Context) {
        if (!FileOps.hasAccess()) return
        AudioLib.load(ctx); Library.load(ctx); Docs.load(ctx); Links.load(ctx); Reading.load(ctx)
        val f = store(ctx)
        val o = runCatching { JSONObject(f.readText()) }.getOrDefault(JSONObject())
        val ids = o.optJSONObject("ids") ?: JSONObject()
        val no = o.optJSONObject("no") ?: JSONObject()
        val next = JSONObject()
        val gone = HashMap<String, Pair<Long, Long>>()
        for (p in known()) {
            val x = File(p)
            if (x.isFile) { next.put(p, "${x.length()}:${x.lastModified()}"); continue }
            val id = ids.optString(p).ifEmpty { null } ?: continue
            next.put(p, id)
            // storage not there right now (SD card out): not renamed, only away
            if (!present(x) || no.has(p)) continue
            val size = id.substringBefore(':').toLongOrNull() ?: continue
            val time = id.substringAfter(':').toLongOrNull() ?: continue
            if (size > 0) gone[p] = size to time
        }
        runCatching { SafeFile.write(f, JSONObject().put("ids", next).put("no", no).toString().toByteArray()) }
        if (gone.isEmpty()) return
        val hits = HashMap<String, MutableList<File>>()
        val sizes = gone.values.map { it.first }.distinct()
        sizes.chunked(200).forEach { part ->
            ctx.contentResolver.query(MediaStore.Files.getContentUri("external"),
                @Suppress("DEPRECATION") arrayOf(MediaStore.MediaColumns.DATA), "${MediaStore.MediaColumns.SIZE} IN (${part.joinToString(",")})", null, null)?.use { c ->
                while (c.moveToNext()) {
                    val x = File(c.getString(0) ?: continue)
                    if (x.path.contains("/.Papierkorb") || !x.isFile) continue
                    gone.forEach { (p, id) ->
                        if (x.length() == id.first && abs(x.lastModified() - id.second) < 2000 && x.extension.equals(File(p).extension, true))
                            hits.getOrPut(p) { mutableListOf() } += x
                    }
                }
            }
        }
        val have = next.keys().asSequence().toHashSet()
        // only when there is no doubt: one place, and not one that already has its own memory
        val sure = hits.mapNotNull { (p, l) -> l.distinctBy { it.path }.singleOrNull()?.takeIf { it.path !in have }?.let { File(p) to it } }
            .groupBy { it.second.path }.values.mapNotNull { it.singleOrNull() }
        if (sure.isNotEmpty()) main.post { found = sure }
    }

    /** Closed without an answer: asked again at the next start. */
    fun later() { found = emptyList() }

    /** The answer: carry over, or never ask about these again. */
    fun answer(ctx: Context, yes: Boolean) {
        val l = found; found = emptyList()
        if (l.isEmpty()) return
        val app = ctx.applicationContext
        if (yes) apply(app, l)
        else Thread {
            synchronized(this) {
                runCatching {
                    val f = store(app); val o = JSONObject(f.readText())
                    val no = o.optJSONObject("no") ?: JSONObject().also { o.put("no", it) }
                    l.forEach { no.put(it.first.absolutePath, 1) }
                    SafeFile.write(f, o.toString().toByteArray())
                }
            }
        }.start()
    }
}
