package com.multiapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/** A place in a book, comic, PDF or video: [pos] is a page, chapter or millisecond, [frac] the part of it already read. */
data class ReadMark(val pos: Int, val frac: Float = 0f, val label: String = "", val time: Long = System.currentTimeMillis())

/**
 * A marked passage in a book (reader 4A): [chapter] and the place in that chapter's text ([start] until [end], counted
 * in the reader's own text of the chapter), the marked [text] (to find it again if the book changes, and for the export),
 * one of four [color]s and an optional [note].
 */
data class Highlight(
    val id: Long = System.currentTimeMillis(),
    val chapter: Int,
    val start: Int,
    val end: Int,
    val text: String,
    /** 0 yellow, 1 green, 2 blue, 3 pink */
    val color: Int = 0,
    val note: String = "",
    val time: Long = System.currentTimeMillis(),
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("c", chapter).put("s", start).put("e", end).put("t", text)
        .put("col", color).put("n", note).put("tm", time)

    companion object {
        fun from(o: JSONObject) = Highlight(o.optLong("id"), o.optInt("c"), o.optInt("s"), o.optInt("e"), o.optString("t"),
            o.optInt("col").coerceIn(0, 3), o.optString("n"), o.optLong("tm"))
    }
}

/** Where reading stopped in one file, plus its bookmarks. */
data class ReadState(
    val path: String,
    val title: String,
    /** comic, book, pdf, djvu, video */
    val kind: String,
    val pos: Int = 0,
    val frac: Float = 0f,
    val total: Int = 0,
    /** comics: pages, manga, webtoon ("" = the series' or the default mode) */
    val mode: String = "",
    val time: Long = System.currentTimeMillis(),
    val marks: List<ReadMark> = emptyList(),
    /** books: marked passages with notes */
    val highlights: List<Highlight> = emptyList(),
) {
    /** 0…1 through the whole file */
    val progress: Float get() = if (total <= 0) 0f else ((pos + frac) / total).coerceIn(0f, 1f)
    val finished: Boolean get() = total > 0 && progress >= .985f
}

/** Reader settings that apply to every book. */
data class ReaderPrefs(
    /** book text size in percent */
    val fontSize: Int = 110,
    /** 0 day, 1 sepia, 2 night */
    val theme: Int = 0,
    /** serif or sans */
    val serif: Boolean = true,
    val lineHeight: Float = 1.5f,
    val margin: Int = 16,
    /** comics: pages, manga, webtoon */
    val comicMode: String = "pages",
    /** webtoon auto-scroll speed, pixels per second */
    val scrollSpeed: Int = 120,
    /** tap on the left/right edge turns pages */
    val tapZones: Boolean = true,
    val keepScreenOn: Boolean = true,
    /** the Heute card shows "Weiterlesen" */
    val onToday: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject().put("fs", fontSize).put("th", theme).put("serif", serif).put("lh", lineHeight.toDouble())
        .put("mg", margin).put("cm", comicMode).put("ss", scrollSpeed).put("tap", tapZones).put("on", keepScreenOn).put("today", onToday)

    companion object {
        fun from(o: JSONObject?): ReaderPrefs {
            val d = ReaderPrefs()
            o ?: return d
            return ReaderPrefs(o.optInt("fs", d.fontSize), o.optInt("th", d.theme), o.optBoolean("serif", d.serif),
                o.optDouble("lh", d.lineHeight.toDouble()).toFloat(), o.optInt("mg", d.margin), o.optString("cm", d.comicMode),
                o.optInt("ss", d.scrollSpeed), o.optBoolean("tap", d.tapZones), o.optBoolean("on", d.keepScreenOn), o.optBoolean("today", d.onToday))
        }
    }
}

/**
 * Reading progress, bookmarks and the comic mode per series. Kept in its own file (reading.json) so the main data file
 * is not rewritten on every page turn; written in the background a moment after the last change.
 */
object Reading {
    @Volatile private var file: File? = null
    private val states = LinkedHashMap<String, ReadState>()
    /** series folder → comic mode */
    private val series = HashMap<String, String>()
    private var prefsState by mutableStateOf(ReaderPrefs())
    var prefs: ReaderPrefs
        get() { ensure(); return prefsState }
        private set(v) { prefsState = v }
    /** bumps on every change, so screens that show progress recompose */
    var version by mutableStateOf(0)
        private set
    private val io = Executors.newSingleThreadExecutor()
    private var cacheDir: File? = null

    /** reading.json is read the first time something needs it (not at app start), or by the preload after the first frame. */
    private fun ensure() { if (file == null) runCatching { load(Store.app) } }

    @Synchronized
    fun load(ctx: Context) {
        if (file != null) return
        cacheDir = ctx.cacheDir
        val f = File(ctx.filesDir, "reading.json").also { file = it }
        val o = SideFiles.readObject(f, "Lese-Positionen", ctx) ?: return
        prefs = ReaderPrefs.from(o.optJSONObject("prefs"))
        o.optJSONObject("series")?.let { s -> s.keys().forEach { k -> series[k] = s.optString(k) } }
        o.optJSONArray("items")?.let { a ->
            for (i in 0 until a.length()) runCatching {
                val x = a.getJSONObject(i)
                val marks = x.optJSONArray("marks")?.let { m ->
                    (0 until m.length()).map { j -> m.getJSONObject(j).let { ReadMark(it.optInt("p"), it.optDouble("f", 0.0).toFloat(), it.optString("l"), it.optLong("t")) } }
                } ?: emptyList()
                val hls = x.optJSONArray("hl")?.let { h -> (0 until h.length()).mapNotNull { j -> h.optJSONObject(j)?.let { Highlight.from(it) } } } ?: emptyList()
                val st = ReadState(x.getString("path"), x.optString("title"), x.optString("kind"), x.optInt("pos"), x.optDouble("frac", 0.0).toFloat(),
                    x.optInt("total"), x.optString("mode"), x.optLong("time"), marks, hls)
                states[st.path] = st
            }
        }
    }

    /** The key a file is remembered under. Files opened from other apps are copies in the cache: name and size then. */
    fun key(f: File): String {
        val c = cacheDir
        return if (c != null && f.absolutePath.startsWith(c.absolutePath)) "ext:${f.name}:${f.length()}" else f.absolutePath
    }

    @Synchronized
    fun get(f: File): ReadState? { ensure(); return states[key(f)] }

    @Synchronized
    fun update(f: File, kind: String, title: String = f.nameWithoutExtension, change: (ReadState) -> ReadState) {
        ensure()
        val k = key(f)
        val old = states[k] ?: ReadState(k, title, kind)
        val n = change(old).copy(path = k, kind = kind, time = System.currentTimeMillis())
        states.remove(k)
        states[k] = n
        // keep the 400 most recent files
        while (states.size > 400) states.remove(states.keys.first())
        changed()
    }

    fun savePos(f: File, kind: String, pos: Int, frac: Float, total: Int, title: String = f.nameWithoutExtension) =
        update(f, kind, title) { it.copy(pos = pos, frac = frac, total = total, title = title) }

    fun toggleMark(f: File, kind: String, m: ReadMark): Boolean {
        var added = false
        update(f, kind) { st ->
            val same = st.marks.firstOrNull { it.pos == m.pos && kotlin.math.abs(it.frac - m.frac) < .02f }
            added = same == null
            st.copy(marks = if (same != null) st.marks - same else (st.marks + m).sortedWith(compareBy({ it.pos }, { it.frac })))
        }
        return added
    }

    fun removeMark(f: File, kind: String, m: ReadMark) = update(f, kind) { it.copy(marks = it.marks - m) }

    /** Adds or replaces (same id) a marked passage of a book. */
    fun putHighlight(f: File, h: Highlight, title: String = f.nameWithoutExtension) = update(f, "book", title) { st ->
        st.copy(title = st.title.ifBlank { title }, highlights = (st.highlights.filter { it.id != h.id } + h).sortedWith(compareBy({ it.chapter }, { it.start })))
    }

    fun removeHighlight(f: File, id: Long) = update(f, "book") { st -> st.copy(highlights = st.highlights.filter { it.id != id }) }

    /** Files or folders got a new path ([Moved]): place, bookmarks, markings and the comic mode of a series go along. */
    @Synchronized
    fun moved(m: PathMap) {
        ensure()
        if (states.keys.none { m.touches(it) } && series.keys.none { m.touches(it) }) return
        val s = m.keys(states).mapValues { (k, v) -> if (v.path != k) v.copy(path = k) else v }
        states.clear(); states.putAll(s)
        val r = m.keys(series); series.clear(); series.putAll(r)
        changed()
    }

    /** Files with something worth keeping: begun, or with bookmarks or markings. */
    @Synchronized
    fun keptPaths(): List<String> { ensure(); return states.values.filter { it.pos > 0 || it.frac > 0f || it.marks.isNotEmpty() || it.highlights.isNotEmpty() }.map { it.path } }

    @Synchronized
    fun forget(f: File) { ensure(); states.remove(key(f)); changed() }

    /** Comic mode: the file's own, else its series' (= folder), else the default. */
    @Synchronized
    fun comicMode(f: File): String = run { ensure(); states[key(f)] }?.mode?.ifBlank { null } ?: series[f.parentFile?.absolutePath ?: ""] ?: prefs.comicMode

    @Synchronized
    fun setComicMode(f: File, mode: String, wholeSeries: Boolean) {
        if (wholeSeries) f.parentFile?.absolutePath?.let { series[it] = mode }
        update(f, "comic") { it.copy(mode = if (wholeSeries) "" else mode) }
    }

    /** Reading mode for a whole series: every folder its chapters are in, and no chapter keeps its own mode. "" = the default again. */
    @Synchronized
    fun setSeriesMode(files: List<File>, mode: String) {
        ensure()
        files.mapNotNull { it.parentFile?.absolutePath }.distinct().forEach { if (mode.isBlank()) series.remove(it) else series[it] = mode }
        files.forEach { f -> states[key(f)]?.let { st -> if (st.mode.isNotBlank()) states[key(f)] = st.copy(mode = "") } }
        changed()
    }

    /** The series' mode when all its chapters share one, else null. */
    fun seriesMode(files: List<File>): String? = files.map { comicMode(it) }.distinct().singleOrNull()

    fun changePrefs(p: ReaderPrefs) { ensure(); prefs = p; changed() }

    /** Files read lately that are not finished, newest first (for "Weiterlesen"). */
    @Synchronized
    fun recent(limit: Int = 3, days: Int = 30): List<ReadState> {
        ensure()
        val since = System.currentTimeMillis() - days * 86_400_000L
        return states.values.filter { it.time >= since && !it.finished && it.kind != "video" && !it.path.startsWith("ext:") && File(it.path).isFile }
            .sortedByDescending { it.time }.take(limit)
    }

    @Synchronized
    fun progress(path: String): Float? = run { ensure(); states[path] }?.takeIf { it.total > 0 }?.progress

    private fun changed() {
        version++
        val f = file ?: return
        val json = snapshot()
        io.execute { SideFiles.write(f, json) }
    }

    /** Reads reading.json again (after a Sicherung was merged into it). */
    @Synchronized
    fun reload(ctx: Context) {
        file = null
        states.clear()
        series.clear()
        prefs = ReaderPrefs()
        load(ctx)
        version++
    }

    @Synchronized
    private fun snapshot(): String = JSONObject()
        .put("prefs", prefs.toJson())
        .put("series", JSONObject(series as Map<*, *>))
        .put("items", JSONArray(states.values.map { s ->
            JSONObject().put("path", s.path).put("title", s.title).put("kind", s.kind).put("pos", s.pos).put("frac", s.frac.toDouble())
                .put("total", s.total).put("mode", s.mode).put("time", s.time)
                .put("marks", JSONArray(s.marks.map { JSONObject().put("p", it.pos).put("f", it.frac.toDouble()).put("l", it.label).put("t", it.time) }))
                .also { o -> if (s.highlights.isNotEmpty()) o.put("hl", JSONArray(s.highlights.map { it.toJson() })) }
        })).toString()
}
