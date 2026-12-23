package com.multiapp.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/**
 * The music and audiobook library behind Dateien › Audio: titles, artists and albums from the files' own tags
 * (via Android's media index), album covers, playlists, play counts and where an audiobook or podcast was left.
 * Ringtones, notification and alarm sounds are kept apart. Everything stays on the phone (audio.json).
 */
object AudioLib {
    enum class Kind(val label: String) { MUSIC("Musik"), BOOK("Hörbuch"), PODCAST("Podcast") }

    data class Track(
        val file: File, val title: String, val artist: String, val album: String, val albumKey: String,
        val track: Int, val disc: Int, val duration: Long, val added: Long, val tone: Boolean, val bookFlag: Boolean, val podcastFlag: Boolean,
        /** the tags have their own title (not just the file name) */
        val tagged: Boolean,
    ) {
        val path: String get() = file.absolutePath
    }

    data class Album(val key: String, val title: String, val artist: String, val tracks: List<Track>, val folder: File?) {
        val duration: Long get() = tracks.sumOf { it.duration }
        val added: Long get() = tracks.maxOfOrNull { it.added } ?: 0L
    }

    data class Playlist(val name: String, val paths: List<String>)

    /** A bookmark in an audiobook or podcast (features 9A): place in ms, own note, when it was set. */
    data class Mark(val pos: Long, val note: String, val at: Long)

    /** What the person did or chose. */
    data class User(
        /** path → position in ms (audiobooks and podcasts) */
        val pos: Map<String, Long> = emptyMap(),
        val done: Set<String> = emptySet(),
        val plays: Map<String, Int> = emptyMap(),
        val last: Map<String, Long> = emptyMap(),
        val fav: Set<String> = emptySet(),
        val playlists: List<Playlist> = emptyList(),
        /** folder path → "book", "podcast" or "music" */
        val folderKind: Map<String, String> = emptyMap(),
        /** album key → own picture path, or "c:<colour index>" */
        val covers: Map<String, String> = emptyMap(),
        val showTones: Boolean = false,
        /** 0 automatic, 1 every file over [longMin] minutes, 2 only folders marked by hand */
        val bookMode: Int = 0,
        val longMin: Int = 20,
        val speed: Float = 1f,
        val bookSpeed: Float = 1f,
        /** equalizer preset (-1 = off, -2 = own band levels in [eqBands]) */
        val eq: Int = -1,
        /** own equalizer band levels in millibel, one per band (features 17A) */
        val eqBands: List<Int> = emptyList(),
        /** „Bass“ 0..1000 (0 = off) */
        val bass: Int = 0,
        /** „Lauter“: extra gain in millibel 0..1000 (0 = off) */
        val loud: Int = 0,
        /** audiobook and podcast bookmarks: path → marks (features 9A) */
        val marks: Map<String, List<Mark>> = emptyMap(),
        val storage: String = "Alle",
        /** "Alle", "Musik", "Hörbücher" or "Töne" */
        val type: String = "Alle",
        val tab: Int = 0,
        /** Dateien › Audio shows the plain file list */
        val asFiles: Boolean = false,
        /** Favoriten-Symbol in Musik: false = Stern (as everywhere), true = Herz (picked 10 A+B) */
        val favHeart: Boolean = false,
    )

    var user by mutableStateOf(User())
        private set
    var tracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var scanning by mutableStateOf(false)
        private set
    /** bumped when a cover changes */
    var coverVersion by mutableIntStateOf(0)
        private set
    private var file: File? = null
    private lateinit var appCtx: Context
    private val io = Executors.newSingleThreadExecutor()

    // ------------------------------------------------------------------ store

    @Synchronized
    fun load(ctx: Context) {
        if (file != null) return
        appCtx = ctx.applicationContext
        val f = File(ctx.filesDir, "audio.json").also { file = it }
        val o = SideFiles.readObject(f, "Musik", ctx) ?: return
        fun strMap(k: String) = o.optJSONObject(k)?.let { j -> j.keys().asSequence().associateWith { j.optString(it) } } ?: emptyMap()
        fun longMap(k: String) = o.optJSONObject(k)?.let { j -> j.keys().asSequence().associateWith { j.optLong(it) } } ?: emptyMap()
        fun set(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: emptySet()
        user = User(
            pos = longMap("pos"), done = set("done"),
            plays = o.optJSONObject("plays")?.let { j -> j.keys().asSequence().associateWith { j.optInt(it) } } ?: emptyMap(),
            last = longMap("last"), fav = set("fav"),
            playlists = o.optJSONArray("playlists")?.let { a -> (0 until a.length()).mapNotNull { i ->
                a.optJSONObject(i)?.let { p -> Playlist(p.optString("name"), p.optJSONArray("paths")?.let { x -> (0 until x.length()).map { x.optString(it) } } ?: emptyList()) }
            } } ?: emptyList(),
            folderKind = strMap("folderKind"), covers = strMap("covers"),
            showTones = o.optBoolean("showTones"), bookMode = o.optInt("bookMode"), longMin = o.optInt("longMin", 20),
            speed = o.optDouble("speed", 1.0).toFloat(), bookSpeed = o.optDouble("bookSpeed", 1.0).toFloat(), eq = o.optInt("eq", -1),
            storage = Tr.load(o.optString("storage", "Alle")), type = Tr.load(o.optString("type", "Alle")), tab = o.optInt("tab"), asFiles = o.optBoolean("asFiles"),
            favHeart = o.optBoolean("favHeart"),
            eqBands = o.optJSONArray("eqBands")?.let { a -> (0 until a.length()).map { a.optInt(it) } } ?: emptyList(),
            bass = o.optInt("bass").coerceIn(0, 1000), loud = o.optInt("loud").coerceIn(0, 1000),
            marks = o.optJSONObject("marks")?.let { j ->
                j.keys().asSequence().associateWith { k ->
                    j.optJSONArray(k)?.let { a -> (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { m -> Mark(m.optLong("pos"), m.optString("note"), m.optLong("at")) } } }.orEmpty()
                }.filterValues { it.isNotEmpty() }
            } ?: emptyMap(),
        )
    }

    private fun save() {
        val f = file ?: return
        val u = user
        val o = JSONObject()
        o.put("pos", JSONObject(u.pos)); o.put("done", JSONArray(u.done.toList())); o.put("plays", JSONObject(u.plays))
        o.put("last", JSONObject(u.last)); o.put("fav", JSONArray(u.fav.toList()))
        o.put("playlists", JSONArray().apply { u.playlists.forEach { p -> put(JSONObject().put("name", p.name).put("paths", JSONArray(p.paths))) } })
        o.put("folderKind", JSONObject(u.folderKind)); o.put("covers", JSONObject(u.covers))
        o.put("showTones", u.showTones); o.put("bookMode", u.bookMode); o.put("longMin", u.longMin)
        o.put("speed", u.speed.toDouble()); o.put("bookSpeed", u.bookSpeed.toDouble()); o.put("eq", u.eq)
        o.put("storage", Tr.store(u.storage)); o.put("type", Tr.store(u.type)); o.put("tab", u.tab); o.put("asFiles", u.asFiles); o.put("favHeart", u.favHeart)
        o.put("eqBands", JSONArray(u.eqBands)); o.put("bass", u.bass); o.put("loud", u.loud)
        o.put("marks", JSONObject().apply {
            u.marks.forEach { (k, l) -> put(k, JSONArray().apply { l.forEach { m -> put(JSONObject().put("pos", m.pos).put("note", m.note).put("at", m.at)) } }) }
        })
        val text = o.toString()
        io.execute { SideFiles.write(f, text) }
    }

    /** Reads audio.json again (after a Sicherung was merged into it). */
    @Synchronized
    fun reload(ctx: Context) {
        file = null
        user = User()
        load(ctx)
    }

    fun change(ctx: Context, fn: (User) -> User) { load(ctx); user = fn(user); save() }
    /** For the player (no context at hand); does nothing before the library was loaded once. */
    fun changeQuiet(fn: (User) -> User) { if (file == null) return; user = fn(user); save() }

    // ------------------------------------------------------------------ scanning

    private val TONE_DIRS = listOf("/ringtones/", "/notifications/", "/alarms/", "/ui/", "/audio/ui/")
    private val BOOK_WORDS = Regex("(hörbuch|hoerbuch|hörbücher|hoerbuecher|audiobook|audio book|hörspiel|hoerspiel|lesung)", RegexOption.IGNORE_CASE)
    private val PODCAST_WORDS = Regex("podcast", RegexOption.IGNORE_CASE)
    private val LEADING_NUM = Regex("^\\s*(\\d{1,3})\\s*[.\\-_)]?\\s+(.+)$")

    /** Reads every audio file from Android's media index. Blocking; call off the main thread. */
    fun scan(ctx: Context) {
        load(ctx)
        if (scanning) return
        scanning = true
        try {
            val out = mutableListOf<Track>()
            val m = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            @Suppress("DEPRECATION")
            val cols = arrayOf(MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.TRACK, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.IS_RINGTONE,
                MediaStore.Audio.Media.IS_NOTIFICATION, MediaStore.Audio.Media.IS_ALARM, MediaStore.Audio.Media.IS_PODCAST, MediaStore.Audio.Media.IS_AUDIOBOOK)
            ctx.contentResolver.query(m, cols, null, null, null)?.use { c ->
                while (c.moveToNext()) runCatching {
                    val p = c.getString(0) ?: return@runCatching
                    if (p.contains("/Android/data/") || p.contains("/.Papierkorb-MultiApp/")) return@runCatching
                    val f = File(p)
                    if (!f.isFile) return@runCatching
                    val lower = p.lowercase()
                    val tone = c.getInt(7) != 0 || c.getInt(8) != 0 || c.getInt(9) != 0 || TONE_DIRS.any { lower.contains(it) }
                    out += make(f, c.getString(1), c.getString(2), c.getString(3), c.getInt(4), c.getLong(5), c.getLong(6) * 1000, tone,
                        c.getInt(11) != 0, c.getInt(10) != 0)
                }
            }
            tracks = out
        } catch (_: Throwable) {
        } finally { scanning = false }
    }

    /** One track from the index's values: the title without the leading number, track number from the tags or the file name. */
    internal fun make(f: File, rawTitle: String?, rawArtist: String?, rawAlbum: String?, rawTrack: Int, dur: Long, added: Long, tone: Boolean,
                      book: Boolean, podcast: Boolean): Track {
        val base = f.nameWithoutExtension
        var title = rawTitle?.trim().orEmpty().ifBlank { base }
        val tagged = title != base
        var track = rawTrack % 1000
        val disc = rawTrack / 1000
        if (!tagged) LEADING_NUM.find(title)?.let { mt ->
            if (track == 0) track = mt.groupValues[1].toIntOrNull() ?: 0
            title = mt.groupValues[2].trim()
        }
        if (!tagged) title = title.replace('_', ' ').trim()
        val artist = rawArtist?.takeIf { it.isNotBlank() && it != "<unknown>" && !it.equals("unknown", true) }.orEmpty()
        val folder = f.parentFile
        val album = rawAlbum?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: folder?.name.orEmpty()
        val key = "${album.lowercase()}|${folder?.absolutePath.orEmpty()}"
        return Track(f, title, artist, album, key, track, disc, dur, added, tone, book, podcast, tagged)
    }

    // ------------------------------------------------------------------ views on the tracks

    fun visible(): List<Track> = tracks.filter { !it.tone || user.showTones }

    /** Kind of a track: the folder mark, else the chosen way of finding audiobooks. */
    fun kind(t: Track): Kind {
        if (t.albumKey.startsWith("pod|")) return Kind.PODCAST
        var d = t.file.parentFile
        while (d != null) {
            when (user.folderKind[d.absolutePath]) { "book" -> return Kind.BOOK; "podcast" -> return Kind.PODCAST; "music" -> return Kind.MUSIC }
            d = d.parentFile
        }
        val path = t.path
        return when (user.bookMode) {
            1 -> if (t.duration >= user.longMin * 60_000L) (if (PODCAST_WORDS.containsMatchIn(path) || t.podcastFlag) Kind.PODCAST else Kind.BOOK) else Kind.MUSIC
            2 -> Kind.MUSIC
            else -> when {
                t.podcastFlag || PODCAST_WORDS.containsMatchIn(path) -> Kind.PODCAST
                t.bookFlag || t.file.extension.equals("m4b", true) || BOOK_WORDS.containsMatchIn(path) -> Kind.BOOK
                t.duration >= user.longMin * 60_000L -> Kind.BOOK
                else -> Kind.MUSIC
            }
        }
    }

    fun isBook(f: File): Boolean = track(f)?.let { kind(it) != Kind.MUSIC } ?: false

    private val byPath: Map<String, Track> get() = tracksByPath()
    private var cacheList: List<Track>? = null
    private var cacheMap: Map<String, Track> = emptyMap()
    private fun tracksByPath(): Map<String, Track> {
        val l = tracks
        if (cacheList !== l) { cacheMap = l.associateBy { it.path }; cacheList = l }
        return cacheMap
    }

    fun track(f: File): Track? = byPath[f.absolutePath] ?: Podcasts.track(f)

    /** The track for a file that is not in the index (yet): title from the file name. */
    fun trackOrGuess(f: File): Track = track(f) ?: make(f, null, null, null, 0, 0, f.lastModified(), false, false, false)

    fun albums(list: List<Track>): List<Album> = list.groupBy { it.albumKey }.map { (k, l) ->
        val sorted = l.sortedWith(compareBy<Track>({ it.disc }, { if (it.track == 0) Int.MAX_VALUE else it.track }, { it.title.lowercase() }))
        val artists = l.map { it.artist }.filter { it.isNotBlank() }.distinct()
        Album(k, l.first().album, if (artists.size == 1) artists.first() else if (artists.isEmpty()) "" else "Verschiedene", sorted, l.first().file.parentFile)
    }.let { l -> ByName.sort(l) { it.title } }

    /** A folder as an album (own order: track numbers, then names). */
    fun folderAlbum(dir: File, list: List<Track>): Album {
        val l = list.filter { it.file.parentFile == dir }
        val sorted = l.sortedWith(compareBy<Track>({ it.disc }, { if (it.track == 0) Int.MAX_VALUE else it.track }).then(ByName.by { it.file.name }))
        return Album("dir|${dir.absolutePath}", dir.name, l.map { it.artist }.filter { it.isNotBlank() }.distinct().singleOrNull() ?: "", sorted, dir)
    }

    fun position(t: Track): Long = user.pos[t.path] ?: 0L
    fun progress(t: Track): Float = when {
        t.path in user.done -> 1f
        t.duration <= 0 -> 0f
        else -> (position(t).toFloat() / t.duration).coerceIn(0f, 1f)
    }

    // ------------------------------------------------------------------ playback bookkeeping (called by the player)

    fun savePosition(f: File, ms: Long) = changeQuiet { u -> u.copy(pos = u.pos + (f.absolutePath to ms), done = u.done - f.absolutePath) }
    fun finished(f: File) { Podcasts.heard(f); markDone(f) }
    private fun markDone(f: File) = changeQuiet { u -> u.copy(pos = u.pos - f.absolutePath, done = u.done + f.absolutePath) }
    fun played(f: File) = changeQuiet { u ->
        u.copy(plays = u.plays + (f.absolutePath to ((u.plays[f.absolutePath] ?: 0) + 1)), last = u.last + (f.absolutePath to System.currentTimeMillis()))
    }

    fun setDone(ctx: Context, t: Track, done: Boolean) = change(ctx) { u ->
        if (done) u.copy(done = u.done + t.path, pos = u.pos - t.path) else u.copy(done = u.done - t.path, pos = u.pos - t.path)
    }

    // ------------------------------------------------------------------ bookmarks in audiobooks (features 9A)

    fun marks(f: File): List<Mark> = user.marks[f.absolutePath].orEmpty().sortedBy { it.pos }
    fun addMark(ctx: Context, f: File, pos: Long, note: String) = change(ctx) { u ->
        u.copy(marks = u.marks + (f.absolutePath to (u.marks[f.absolutePath].orEmpty() + Mark(pos, note.trim(), System.currentTimeMillis()))))
    }
    fun removeMark(ctx: Context, f: File, m: Mark) = change(ctx) { u ->
        val l = u.marks[f.absolutePath].orEmpty() - m
        u.copy(marks = if (l.isEmpty()) u.marks - f.absolutePath else u.marks + (f.absolutePath to l))
    }

    fun toggleFav(ctx: Context, f: File) = change(ctx) { u -> if (f.absolutePath in u.fav) u.copy(fav = u.fav - f.absolutePath) else u.copy(fav = u.fav + f.absolutePath) }

    // ------------------------------------------------------------------ playlists

    fun addPlaylist(ctx: Context, name: String, paths: List<String> = emptyList()) = change(ctx) { u ->
        val n = name.trim()
        if (n.isBlank()) u else u.copy(playlists = u.playlists.filter { it.name != n } + Playlist(n, paths))
    }
    fun addTo(ctx: Context, name: String, paths: List<String>) = change(ctx) { u ->
        u.copy(playlists = u.playlists.map { if (it.name == name) it.copy(paths = (it.paths + paths).distinct()) else it })
    }
    fun removeFrom(ctx: Context, name: String, path: String) = change(ctx) { u ->
        u.copy(playlists = u.playlists.map { if (it.name == name) it.copy(paths = it.paths - path) else it })
    }
    /** Moves [path] to the place of [target]. By path: files that are gone are not shown, but still in the playlist. */
    fun movePl(ctx: Context, name: String, path: String, target: String) = change(ctx) { u ->
        u.copy(playlists = u.playlists.map { p ->
            val from = p.paths.indexOf(path); val to = p.paths.indexOf(target)
            if (p.name != name || from < 0 || to < 0) p
            else p.copy(paths = p.paths.toMutableList().apply { add(to, removeAt(from)) })
        })
    }
    fun removePlaylist(ctx: Context, name: String) = change(ctx) { u -> u.copy(playlists = u.playlists.filter { it.name != name }) }
    fun renamePlaylist(ctx: Context, old: String, new: String) = change(ctx) { u ->
        u.copy(playlists = u.playlists.map { if (it.name == old) it.copy(name = new.trim()) else it })
    }

    /** Files of an .m3u / .m3u8 / .pls playlist that exist on the phone. */
    fun readM3u(f: File): List<String> {
        val dir = f.parentFile
        val lines = runCatching { f.readLines() }.getOrDefault(emptyList())
        val pls = f.extension.equals("pls", true)
        return lines.mapNotNull { l ->
            val s = l.trim()
            val p = if (pls) s.substringAfter("=", "").takeIf { s.lowercase().startsWith("file") } else s.takeIf { it.isNotEmpty() && !it.startsWith("#") }
            p?.let { raw ->
                val path = raw.removePrefix("file://").let { android.net.Uri.decode(it) }
                val ff = File(path).let { if (it.isAbsolute) it else File(dir, path) }
                ff.takeIf { it.isFile }?.absolutePath
            }
        }
    }

    /** Writes an .m3u8 next to the music in Music/Playlists (or Download) and returns it. */
    fun writeM3u(name: String, paths: List<String>): File {
        val dir = File(FileOps.root, "Music/Playlists").apply { mkdirs() }
        val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "Playlist" }
        val out = File(dir, "$safe.m3u8")
        val sb = StringBuilder("#EXTM3U\n")
        paths.forEach { p ->
            val t = byPath[p]
            sb.append("#EXTINF:").append(((t?.duration ?: 0L) / 1000)).append(',')
                .append(t?.let { if (it.artist.isNotBlank()) "${it.artist} - ${it.title}" else it.title } ?: File(p).nameWithoutExtension).append('\n')
            sb.append(p).append('\n')
        }
        out.writeText(sb.toString())
        return out
    }

    // ------------------------------------------------------------------ covers

    private val coverCache = ImageCache.area("albums")
    private val noCover = HashSet<String>()

    /** The album's picture: own choice, the one inside the file, or cover.jpg/folder.jpg in its folder. Null = draw a coloured tile. */
    fun cover(ctx: Context, a: Album): Bitmap? = coverFor(ctx, a.key, a.tracks.firstOrNull()?.file, a.folder)

    fun coverFor(ctx: Context, key: String, first: File?, folder: File?): Bitmap? {
        val own = user.covers[key]
        val ck = "$key#${own.orEmpty()}#$coverVersion"
        coverCache.get(ck)?.let { return it }
        if (ck in noCover) return null
        val b: Bitmap? = when {
            own != null && own.startsWith("c:") -> null
            own != null -> decode(File(own), 512)
            else -> first?.let { embedded(ctx, it) } ?: folder?.let { d -> folderPicture(d)?.let { decode(it, 512) } }
        }
        if (b != null) coverCache.put(ck, b) else noCover.add(ck)
        return b
    }

    /** Index into the tile colours (own choice or from the name). */
    fun tileColour(key: String): Int = user.covers[key]?.takeIf { it.startsWith("c:") }?.removePrefix("c:")?.toIntOrNull()
        ?: ((key.hashCode() and 0x7fffffff) % 10)

    private fun folderPicture(d: File): File? = d.listFiles()?.firstOrNull { f ->
        val n = f.name.lowercase()
        f.isFile && (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp")) &&
            (n.startsWith("cover") || n.startsWith("folder") || n.startsWith("front") || n.startsWith("albumart"))
    }

    private fun embedded(ctx: Context, f: File): Bitmap? {
        val dir = File(ctx.cacheDir, "audiocovers").apply { mkdirs() }
        val cached = File(dir, "${(f.absolutePath + f.lastModified()).hashCode()}.jpg")
        if (cached.isFile) return decode(cached, 512)
        val bytes = runCatching {
            MediaMetadataRetriever().let { r -> try { r.setDataSource(f.absolutePath); r.embeddedPicture } finally { runCatching { r.release() } } }
        }.getOrNull() ?: return null
        val b = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample(bytes, 512) }) }.getOrNull() ?: return null
        runCatching { cached.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) } }
        return b
    }

    private fun sample(bytes: ByteArray, max: Int): Int {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var s = 1
        while (o.outWidth / (s * 2) >= max && o.outHeight / (s * 2) >= max) s *= 2
        return s
    }

    private fun decode(f: File, max: Int): Bitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.absolutePath, o)
        var s = 1
        while (o.outWidth / (s * 2) >= max && o.outHeight / (s * 2) >= max) s *= 2
        BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = s })
    }.getOrNull()

    /** The files' own tags or pictures were changed („Infos bearbeiten“): draw the covers again. */
    fun tagsChanged() { coverVersion++ }

    /** Own picture (copied into the app) or a colour; null resets to automatic. */
    fun setCover(ctx: Context, key: String, value: String?) {
        change(ctx) { u -> if (value == null) u.copy(covers = u.covers - key) else u.copy(covers = u.covers + (key to value)) }
        coverVersion++
    }

    fun copyCover(ctx: Context, key: String, uri: android.net.Uri): String? = runCatching {
        val dir = File(ctx.filesDir, "audiocovers").apply { mkdirs() }
        val out = File(dir, "${key.hashCode()}_${System.currentTimeMillis()}.jpg")
        ctx.contentResolver.openInputStream(uri)?.use { i -> out.outputStream().use { i.copyTo(it) } }
        out.absolutePath
    }.getOrNull()

    // ------------------------------------------------------------------ rename by tags

    /** New names like "04 - Match Theme.mp3" for the tracks whose tags have a title; old → new. */
    fun renamePlan(a: Album): List<Pair<File, File>> = a.tracks.mapNotNull { t ->
        val clean = t.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        if (clean.isBlank()) return@mapNotNull null
        val num = if (t.track > 0) "%02d - ".format(t.track) else ""
        val n = File(t.file.parentFile, "$num$clean.${t.file.extension}")
        if (n.name == t.file.name || n.exists()) null else t.file to n
    }

    /** Renames and tells the media index; keeps positions, favourites and playlists pointing at the new names. */
    fun rename(ctx: Context, plan: List<Pair<File, File>>): Int {
        val moved = plan.filter { (a, b) -> a.renameTo(b) }
        if (moved.isEmpty()) return 0
        Moved.apply(ctx, moved)
        android.media.MediaScannerConnection.scanFile(ctx, moved.flatMap { listOf(it.first.path, it.second.path) }.toTypedArray(), null, null)
        return moved.size
    }

    /**
     * Files or folders got a new path ([Moved]): positions, bookmarks, favourites, playlists and the track list
     * follow, so Musik shows the new names at once.
     */
    fun moved(ctx: Context, m: PathMap) {
        load(ctx)
        val u = user
        val n = u.copy(pos = m.keys(u.pos), done = m.set(u.done), plays = m.keys(u.plays), last = m.keys(u.last), fav = m.set(u.fav),
            playlists = u.playlists.map { p -> p.copy(paths = p.paths.map { m(it) }) }, folderKind = m.keys(u.folderKind),
            covers = u.covers.mapValues { m(it.value) }, marks = m.keys(u.marks))
        if (n != u) change(ctx) { n }
        if (tracks.any { m.touches(it.path) }) tracks = tracks.map { t -> if (m.touches(t.path)) t.copy(file = File(m(t.path))) else t }
    }
}
