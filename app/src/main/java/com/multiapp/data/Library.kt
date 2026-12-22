package com.multiapp.data

import com.multiapp.ui.anz

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.multiapp.data.formats.Comic
import com.multiapp.data.formats.SevenZipOpen
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.Executors

/**
 * The e-book and comic library: every book and comic in Dateien › E-Books, grouped into series.
 * Series come from the files' own data (ComicInfo.xml, EPUB series, FB2 sequence), else the folder, else the file name.
 * What was read from each file and what the person changed by hand (names, merges, covers, shelves) is kept in library.json.
 * Everything stays on the phone.
 */
object Library {
    /** What was read from one file. [num] and [title] are the file's own (ComicInfo Number/Title, EPUB series index/title). */
    data class Meta(
        val path: String, val size: Long, val mtime: Long, val comic: Boolean,
        val series: String = "", val num: Double? = null, val title: String = "", val volume: Int? = null, val author: String = "",
    )

    data class Item(val file: File, val meta: Meta, val number: Double?, val name: String)

    data class Series(val key: String, val title: String, val comic: Boolean, val author: String, val items: List<Item>) {
        /** a single book without a series opens straight away */
        val single: Boolean get() = !comic && items.size == 1
        val newest: Long get() = items.maxOf { it.meta.mtime }
    }

    data class Shelf(val name: String, val keys: List<String>)

    /** What the person changed. Keys are series keys (see [LibNames.key]). */
    data class User(
        val rename: Map<String, String> = emptyMap(),
        /** series key → the series it was merged into */
        val merge: Map<String, String> = emptyMap(),
        /** file path → series key (taken out of a series, or put into another) */
        val assign: Map<String, String> = emptyMap(),
        /** series key → own cover picture (in filesDir/libcovers) */
        val cover: Map<String, String> = emptyMap(),
        val fav: Set<String> = emptySet(),
        val shelves: List<Shelf> = emptyList(),
        /** series page: chapter grid instead of the list */
        val grid: Boolean = false,
        /** storage filter: "Alle", "Intern" or a volume name */
        val storage: String = "Alle",
        /** 0 last read, 1 newest added, 2 name */
        val sort: Int = 0,
        /** Dateien › E-Books shows the plain file list */
        val asFiles: Boolean = false,
        /** series hidden from the library (files stay where they are) */
        val hidden: Set<String> = emptySet(),
        /** the "Dokumente" part (chip) in the library */
        val docs: Boolean = true,
        /** Dokumente as a list instead of a grid of first pages */
        val docsList: Boolean = false,
        /** a Dokumente row on "Alle" and documents in "Weiterlesen" */
        val docsOnAll: Boolean = false,
    )

    @Volatile private var file: File? = null
    private val metas = HashMap<String, Meta>()
    private var userState by mutableStateOf(User())
    var user: User
        get() { ensure(); return userState }
        private set(v) { userState = v }
    private var seriesState by mutableStateOf<List<Series>>(emptyList())
    var series: List<Series>
        get() { ensure(); return seriesState }
        private set(v) { seriesState = v }
    var scanning by mutableStateOf(false)
        private set
    var scanDone by mutableStateOf(0)
        private set
    var scanTotal by mutableStateOf(0)
        private set
    /** files found by the last scan (null = not scanned yet in this run) */
    private var lastFiles: List<File>? = null
    private val io = Executors.newSingleThreadExecutor()

    /** library.json is read the first time something needs it (not at app start), or by the preload after the first frame. */
    private fun ensure() { if (file == null) runCatching { load(Store.app) } }

    @Synchronized
    fun load(ctx: Context) {
        if (file != null) return
        val f = File(ctx.filesDir, "library.json").also { file = it }
        val o = SideFiles.readObject(f, "Bibliothek", ctx) ?: return
        o.optJSONArray("meta")?.let { a ->
            for (i in 0 until a.length()) runCatching {
                val x = a.getJSONObject(i)
                val m = Meta(x.getString("p"), x.optLong("s"), x.optLong("m"), x.optBoolean("c"), x.optString("se"),
                    if (x.has("n")) x.optDouble("n") else null, x.optString("t"), if (x.has("v")) x.optInt("v") else null, x.optString("a"))
                metas[m.path] = m
            }
        }
        o.optJSONObject("user")?.let { u ->
            fun map(k: String) = u.optJSONObject(k)?.let { j -> j.keys().asSequence().associateWith { j.optString(it) } } ?: emptyMap()
            user = User(
                rename = map("rename"), merge = map("merge"), assign = map("assign"), cover = map("cover"),
                fav = u.optJSONArray("fav")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: emptySet(),
                shelves = u.optJSONArray("shelves")?.let { a -> (0 until a.length()).mapNotNull { i ->
                    a.optJSONObject(i)?.let { s -> Shelf(s.optString("name"), s.optJSONArray("keys")?.let { k -> (0 until k.length()).map { k.optString(it) } } ?: emptyList()) }
                } } ?: emptyList(),
                grid = u.optBoolean("grid"), storage = Tr.load(u.optString("storage", "Alle")), sort = u.optInt("sort"), asFiles = u.optBoolean("asFiles"),
                hidden = u.optJSONArray("hidden")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: emptySet(),
                docs = u.optBoolean("docs", true), docsList = u.optBoolean("docsList"), docsOnAll = u.optBoolean("docsOnAll"),
            )
        }
        // series from what is known, before the first scan
        val known = metas.values.map { File(it.path) }.filter { it.isFile }
        series = build(known)
    }

    /** Files or folders got a new path ([Moved]): the series they were put into by hand stay. */
    fun moved(ctx: Context, m: PathMap) {
        load(ctx)
        val u = user
        val a = m.keys(u.assign).mapValues { (_, v) -> if (v.startsWith("x:")) "x:" + m(v.removePrefix("x:")) else v }
        lastFiles = lastFiles?.map { f -> if (m.touches(f.absolutePath)) File(m(f.absolutePath)) else f }
        if (a != u.assign) changeUser(ctx, u.copy(assign = a))
    }

    fun changeUser(ctx: Context, u: User) {
        load(ctx)
        user = u
        lastFiles?.let { series = build(it) } ?: run { series = build(metas.values.map { File(it.path) }.filter { it.isFile }) }
        save()
    }

    /** Looks for books and comics and reads what is new or changed. Blocking; call off the main thread. */
    fun scan(ctx: Context) {
        load(ctx)
        if (scanning) return
        scanning = true
        try {
            val files = CatQuery.files(ctx, Cat.EBOOKS, limit = Int.MAX_VALUE)
            val todo = files.filter { f -> metas[f.absolutePath].let { it == null || it.size != f.length() || it.mtime != f.lastModified() } }
            scanTotal = todo.size; scanDone = 0
            todo.forEachIndexed { i, f ->
                val m = runCatching { read(f) }.getOrElse { Meta(f.absolutePath, f.length(), f.lastModified(), isComic(f)) }
                synchronized(this) { metas[f.absolutePath] = m }
                scanDone = i + 1
                // show the first results early on a big first scan
                if ((i + 1) % 40 == 0) series = build(files.filter { metas.containsKey(it.absolutePath) })
            }
            // forget files that are gone
            val paths = files.map { it.absolutePath }.toSet()
            synchronized(this) { metas.keys.retainAll { it in paths || File(it).isFile } }
            lastFiles = files
            series = build(files)
            save()
        } finally { scanning = false }
    }

    fun isComic(f: File) = f.extension.lowercase() in Comic.EXT

    // ------------------------------------------------------------------------------------------ reading the files

    private fun read(f: File): Meta {
        val base = Meta(f.absolutePath, f.length(), f.lastModified(), isComic(f))
        val e = f.extension.lowercase()
        val info = when {
            base.comic -> comicInfoXml(f)?.let { LibNames.comicInfo(it) }
            e == "epub" -> java.util.zip.ZipFile(f).use { z ->
                val c = z.getEntry("META-INF/container.xml")?.let { en -> z.getInputStream(en).use { String(it.readBytes()) } } ?: return base
                val opf = Regex("full-path\\s*=\\s*\"([^\"]+)\"").find(c)?.groupValues?.get(1) ?: return base
                z.getEntry(opf)?.let { en -> z.getInputStream(en).use { LibNames.epubInfo(String(it.readBytes())) } }
            }
            e in com.multiapp.data.formats.Mobi.EXT -> com.multiapp.data.formats.Mobi.info(f)?.let { (t, a) -> LibNames.Info(title = t, author = a) }
            e == "fb2" -> LibNames.fb2Info(TextCodec.decode(f.inputStream().use { head(it) }).text)
            e == "fbz" || f.name.lowercase().endsWith(".fb2.zip") -> java.util.zip.ZipFile(f).use { z ->
                z.entries().asSequence().firstOrNull { it.name.lowercase().endsWith(".fb2") }?.let { en ->
                    z.getInputStream(en).use { LibNames.fb2Info(TextCodec.decode(head(it)).text) }
                }
            }
            else -> null
        } ?: return base
        return base.copy(series = info.series, num = info.number, title = info.title, volume = info.volume, author = info.author)
    }

    /** The first 256 KB (the FB2 title-info is near the start). */
    private fun head(ins: java.io.InputStream): ByteArray {
        val buf = ByteArray(256 * 1024)
        var n = 0
        while (n < buf.size) { val r = ins.read(buf, n, buf.size - n); if (r < 0) break; n += r }
        return buf.copyOf(n)
    }

    /** ComicInfo.xml from a CBZ/CBR/CB7/CBT, without unpacking the pictures. */
    private fun comicInfoXml(f: File): String? {
        val zipLike = runCatching { RandomAccessFile(f, "r").use { it.readInt() == 0x504B0304 } }.getOrDefault(false)
        if (zipLike) {
            val z = net.lingala.zip4j.ZipFile(f)
            val h = z.fileHeaders.firstOrNull { !it.isDirectory && it.fileName.substringAfterLast('/').equals("ComicInfo.xml", true) } ?: return null
            if (h.uncompressedSize > 2_000_000) return null
            return z.getInputStream(h).use { String(it.readBytes()) }
        }
        return RandomAccessFile(f, "r").use { raf ->
            val a = SevenZipOpen.open(raf) ?: return null
            try {
                val idx = (0 until a.numberOfItems).firstOrNull { i ->
                    a.getStringProperty(i, net.sf.sevenzipjbinding.PropID.PATH)?.replace('\\', '/')?.substringAfterLast('/')?.equals("ComicInfo.xml", true) == true
                } ?: return null
                val out = java.io.ByteArrayOutputStream()
                a.extractSlow(idx) { data -> if (out.size() < 2_000_000) out.write(data); data.size }
                String(out.toByteArray())
            } finally { runCatching { a.close() } }
        }
    }

    // ------------------------------------------------------------------------------------------ series

    /** The series key and title a file gets on its own (before the person's changes). */
    private fun auto(f: File, m: Meta): Pair<String, String> {
        if (m.series.isNotBlank()) return LibNames.key(m.series) to m.series
        val folder = f.parentFile?.name ?: ""
        if (!m.comic) return "b:${f.absolutePath}" to (m.title.ifBlank { LibNames.clean(f.name) })
        if (!LibNames.isGenericFolder(folder)) return LibNames.key(folder) to folder
        LibNames.seriesFromName(f.name)?.let { return LibNames.key(it) to it }
        return LibNames.key(folder) to folder
    }

    private fun itemName(f: File, m: Meta, n: Double?, inSeries: Boolean): String {
        val t = m.title.takeIf { it.isNotBlank() && !it.equals(m.series, true) }
        return when {
            m.comic && n != null -> "Kapitel ${LibNames.fmt(n)}" + (t?.let { " · $it" } ?: "")
            m.comic -> t ?: LibNames.clean(f.name)
            inSeries && n != null -> "Band ${LibNames.fmt(n)}" + " · " + (t ?: LibNames.clean(f.name))
            else -> t ?: LibNames.clean(f.name)
        }
    }

    private fun resolve(k: String): String {
        var key = k
        var guard = 0
        while (guard++ < 20) key = user.merge[key] ?: break
        return key
    }

    @Synchronized
    private fun build(files: List<File>): List<Series> {
        val u = user
        val groups = LinkedHashMap<String, MutableList<Item>>()
        val titles = HashMap<String, String>()
        val authors = HashMap<String, String>()
        for (f in files) {
            val m = metas[f.absolutePath] ?: Meta(f.absolutePath, f.length(), f.lastModified(), isComic(f))
            val (ak, at) = auto(f, m)
            titles.putIfAbsent(ak, at)
            val key = resolve(u.assign[f.absolutePath] ?: ak)
            if (key.startsWith("x:")) titles.putIfAbsent(key, LibNames.clean(f.name))
            if (m.author.isNotBlank()) authors.putIfAbsent(key, m.author)
            val n = m.num ?: if (m.comic || m.series.isNotBlank()) LibNames.chapterNo(f.name) else null
            groups.getOrPut(key) { mutableListOf() } += Item(f, m, n, "")
        }
        val numberOrder = compareBy<Item, Double?>(nullsLast()) { it.number }.thenBy(com.multiapp.data.formats.naturalOrder) { it.file.name }
        return groups.map { (k, list) ->
            val sorted = list.sortedWith(numberOrder)
            val inSeries = sorted.size > 1 || !k.startsWith("b:")
            Series(k, u.rename[k] ?: titles[k] ?: k.substringAfter(':'), sorted.any { it.meta.comic }, authors[k] ?: "",
                sorted.map { it.copy(name = itemName(it.file, it.meta, it.number, inSeries)) })
        }
    }

    private fun save() {
        val f = file ?: return
        val json = synchronized(this) {
            val u = user
            JSONObject()
                .put("meta", JSONArray(metas.values.map { m ->
                    JSONObject().put("p", m.path).put("s", m.size).put("m", m.mtime).put("c", m.comic).put("se", m.series)
                        .apply { m.num?.let { put("n", it) }; m.volume?.let { put("v", it) } }.put("t", m.title).put("a", m.author)
                }))
                .put("user", JSONObject()
                    .put("rename", JSONObject(u.rename as Map<*, *>)).put("merge", JSONObject(u.merge as Map<*, *>))
                    .put("assign", JSONObject(u.assign as Map<*, *>)).put("cover", JSONObject(u.cover as Map<*, *>))
                    .put("fav", JSONArray(u.fav.toList()))
                    .put("shelves", JSONArray(u.shelves.map { JSONObject().put("name", it.name).put("keys", JSONArray(it.keys)) }))
                    .put("grid", u.grid).put("storage", Tr.store(u.storage)).put("sort", u.sort).put("asFiles", u.asFiles)
                    .put("hidden", JSONArray(u.hidden.toList())).put("docs", u.docs).put("docsList", u.docsList).put("docsOnAll", u.docsOnAll))
                .toString()
        }
        io.execute { SideFiles.write(f, json) }
    }

    /** Reads library.json again (after a Sicherung was merged into it). */
    @Synchronized
    fun reload(ctx: Context) {
        file = null
        metas.clear()
        lastFiles = null
        user = User()
        load(ctx)
    }

    // ------------------------------------------------------------------------------------------ reading state

    data class Stats(val read: Int, val total: Int, val newCount: Int, val started: Boolean, val lastRead: Long, val next: Item?) {
        val done: Boolean get() = total > 0 && read >= total
        val frac: Float get() = if (total == 0) 0f else read.toFloat() / total
    }

    fun stats(s: Series): Stats {
        var read = 0; var last = 0L; var maxRead: Double? = null; var maxReadIdx = -1
        var open: Pair<Item, Long>? = null
        s.items.forEachIndexed { i, it ->
            val st = Reading.get(it.file) ?: return@forEachIndexed
            last = maxOf(last, st.time)
            if (st.finished) { read++; if (it.number != null && (maxRead == null || it.number > maxRead!!)) maxRead = it.number; maxReadIdx = maxOf(maxReadIdx, i) }
            else if (open == null || st.time > open!!.second) open = it to st.time
        }
        val started = last > 0
        val newCount = s.items.count { Reading.get(it.file) == null && (!started || maxRead == null || (it.number ?: Double.MAX_VALUE) > maxRead!!) }
        val next = open?.first ?: s.items.getOrNull(maxReadIdx + 1) ?: s.items.firstOrNull { Reading.get(it.file)?.finished != true }
        return Stats(read, s.items.size, newCount, started, last, next)
    }

    /** The series a file belongs to. */
    /** Without the ones hidden by hand: for search, the start tile and „Weiterlesen“ (second check 25). */
    val visible: List<Series> get() = series.filter { it.key !in user.hidden }

    /** [f] belongs to a series hidden by hand. */
    fun isHidden(f: File): Boolean { ensure(); return user.hidden.isNotEmpty() && seriesOf(f)?.let { it.key in user.hidden } == true }

    fun seriesOf(f: File): Series? = series.firstOrNull { s -> s.items.any { it.file.absolutePath == f.absolutePath } }

    /** The chapter after [f] in its series; for files the library doesn't know yet, the next comic in the same folder. */
    fun next(ctx: Context, f: File): Item? {
        load(ctx)
        seriesOf(f)?.let { s ->
            val i = s.items.indexOfFirst { it.file.absolutePath == f.absolutePath }
            return s.items.getOrNull(i + 1)
        }
        val dir = f.parentFile ?: return null
        if (LibNames.isGenericFolder(dir.name) && LibNames.seriesFromName(f.name) == null) return null
        val own = LibNames.seriesFromName(f.name)?.let { LibNames.key(it) }
        val sibs = dir.listFiles { x -> x.isFile && isComic(x) && (own == null || LibNames.seriesFromName(x.name)?.let { LibNames.key(it) } == own) }
            ?.sortedWith(compareBy<File, Double?>(nullsLast()) { LibNames.chapterNo(it.name) }.thenBy(com.multiapp.data.formats.naturalOrder) { it.name })
            ?: return null
        val i = sibs.indexOfFirst { it.absolutePath == f.absolutePath }
        val n = sibs.getOrNull(i + 1) ?: return null
        val m = Meta(n.absolutePath, n.length(), n.lastModified(), true)
        val num = LibNames.chapterNo(n.name)
        return Item(n, m, num, itemName(n, m, num, true))
    }

    /** The chapter name for a file the reader shows. */
    fun nameOf(f: File): String = seriesOf(f)?.items?.firstOrNull { it.file.absolutePath == f.absolutePath }?.name
        ?: LibNames.chapterNo(f.name)?.takeIf { isComic(f) }?.let { "Kapitel ${LibNames.fmt(it)}" } ?: f.nameWithoutExtension

    /** Text for the optional start tile. */
    fun tileText(): String {
        val series = visible
        val s = series.map { it to stats(it) }.filter { it.second.started && !it.second.done }.maxByOrNull { it.second.lastRead }
            ?: return if (series.isEmpty()) "Bücher und Comics" else "${anz(series.size, "Serie")} und Bücher"
        val n = series.sumOf { x -> stats(x).let { if (it.started) it.newCount else 0 } }
        val next = s.second.next?.name?.substringBefore(" · ")?.replace("Kapitel", "Kap.") ?: s.first.title
        return next + if (n > 0) " · $n neue Kapitel" else ""
    }

    // ------------------------------------------------------------------------------------------ changes by hand

    fun rename(ctx: Context, s: Series, title: String) = changeUser(ctx, user.copy(rename = user.rename + (s.key to title.trim())))

    /** Puts every chapter of [from] into [into]. */
    fun merge(ctx: Context, from: Series, into: Series) {
        if (from.key == into.key) return
        val u = user
        changeUser(ctx, u.copy(merge = u.merge + (from.key to into.key),
            assign = u.assign + from.items.filter { u.assign.containsKey(it.file.absolutePath) }.associate { it.file.absolutePath to into.key },
            fav = if (from.key in u.fav) u.fav - from.key + into.key else u.fav))
    }

    /** Takes one file out of its series; it becomes its own entry. */
    fun takeOut(ctx: Context, item: Item) = changeUser(ctx, user.copy(assign = user.assign + (item.file.absolutePath to "x:${item.file.absolutePath}")))

    /** Undoes every change by hand for this series (name, merges, cover; chapters taken out come back). */
    fun reset(ctx: Context, s: Series) {
        val u = user
        val paths = s.items.map { it.file.absolutePath }.toSet()
        changeUser(ctx, u.copy(rename = u.rename - s.key, merge = u.merge.filterValues { it != s.key } - s.key,
            assign = u.assign.filterKeys { it !in paths }.filterValues { it != s.key }, cover = u.cover - s.key))
    }

    fun toggleFav(ctx: Context, s: Series) = changeUser(ctx, user.copy(fav = if (s.key in user.fav) user.fav - s.key else user.fav + s.key))

    fun setShelves(ctx: Context, s: Series, names: Set<String>) = changeUser(ctx, user.copy(shelves = user.shelves.map { sh ->
        if (sh.name in names) sh.copy(keys = (sh.keys + s.key).distinct()) else sh.copy(keys = sh.keys - s.key)
    }))

    fun addShelf(ctx: Context, name: String) {
        val n = name.trim()
        if (n.isEmpty() || user.shelves.any { it.name.equals(n, true) }) return
        changeUser(ctx, user.copy(shelves = user.shelves + Shelf(n, emptyList())))
    }

    fun removeShelf(ctx: Context, name: String) = changeUser(ctx, user.copy(shelves = user.shelves.filter { it.name != name }))

    /** Saves [bmp] as the series' own cover. */
    fun setCover(ctx: Context, s: Series, bmp: Bitmap) {
        val dir = File(ctx.filesDir, "libcovers").apply { mkdirs() }
        val f = File(dir, "${s.key.hashCode().toUInt()}-${System.currentTimeMillis()}.jpg")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        user.cover[s.key]?.let { File(it).delete() }
        changeUser(ctx, user.copy(cover = user.cover + (s.key to f.absolutePath)))
        coverVersion++
    }

    fun autoCover(ctx: Context, s: Series) {
        user.cover[s.key]?.let { File(it).delete() }
        changeUser(ctx, user.copy(cover = user.cover - s.key))
        coverVersion++
    }

    /** bumps when a cover changes, so pictures reload */
    var coverVersion by mutableStateOf(0)
        private set
}
