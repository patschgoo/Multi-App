package com.multiapp.data

import android.content.Context
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Lyrics in the big player (picked features 22A and 22C): from an .lrc file next to the song, from the song's own tags,
 * and only when switched on (Einstellungen › Online-Funktionen, off at the start) from lrclib.net. Timed lyrics
 * ([01:23.45] lines) scroll along with the song. What came from the internet is kept in lyrics.json, so it is asked only once.
 */
object Lyrics {
    const val FILE = "lyrics.json"

    data class Line(val ms: Long, val text: String)
    data class Lyr(val lines: List<Line>, val synced: Boolean, val source: String)

    private val TIME = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")
    private val OFFSET = Regex("\\[offset:\\s*([+-]?\\d+)]", RegexOption.IGNORE_CASE)
    private val META = Regex("^\\[(ar|ti|al|au|by|length|re|ve|tool|#):.*]$", RegexOption.IGNORE_CASE)

    /** LRC (timed) or plain text; null when there is no text. */
    fun parse(text: String, source: String): Lyr? {
        if (text.isBlank()) return null
        val offset = OFFSET.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val timed = mutableListOf<Line>()
        val plain = mutableListOf<String>()
        text.lines().forEach { raw ->
            val l = raw.trim()
            if (META.matches(l) || OFFSET.matches(l)) return@forEach
            val times = TIME.findAll(l).toList()
            if (times.isEmpty()) { plain += l; return@forEach }
            val words = l.replace(TIME, "").replace(Regex("<\\d{1,3}:\\d{1,2}(?:[.:]\\d{1,3})?>"), "").trim()
            times.forEach { m ->
                val min = m.groupValues[1].toLong(); val sec = m.groupValues[2].toLong()
                val frac = m.groupValues[3]
                val ms = when (frac.length) { 0 -> 0L; 1 -> frac.toLong() * 100; 2 -> frac.toLong() * 10; else -> frac.take(3).toLong() }
                timed += Line((min * 60_000 + sec * 1000 + ms - offset).coerceAtLeast(0), words)
            }
        }
        if (timed.size >= 2) return Lyr(timed.sortedBy { it.ms }, true, source)
        val lines = plain.dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }
        if (lines.isEmpty()) return null
        return Lyr(lines.map { Line(-1, it) }, false, source)
    }

    /** Index of the line being sung at [pos] (−1 before the first). */
    fun lineAt(l: Lyr, pos: Long): Int {
        if (!l.synced) return -1
        var i = -1
        for ((n, line) in l.lines.withIndex()) { if (line.ms <= pos + 250) i = n else break }
        return i
    }

    // ------------------------------------------------------------------ finding them

    /** .lrc next to the song, also „Song.mp3.lrc“ and in a „Lyrics“ folder beside it. */
    fun lrcFile(f: File): File? {
        val dir = f.parentFile ?: return null
        val base = f.nameWithoutExtension
        val names = setOf("$base.lrc", "${f.name}.lrc")
        dir.listFiles()?.firstOrNull { it.isFile && it.name.lowercase() in names.map { n -> n.lowercase() } }?.let { return it }
        listOf("Lyrics", "lyrics", "Liedtexte").forEach { sub ->
            File(dir, sub).listFiles()?.firstOrNull { it.isFile && it.name.equals("$base.lrc", true) }?.let { return it }
        }
        return null
    }

    /** Offline: .lrc, the song's own tags, or what lrclib.net sent earlier. Blocking. */
    fun local(ctx: Context, f: File): Lyr? {
        lrcFile(f)?.let { lf -> runCatching { parse(TextCodec.decode(lf.readBytes()).text, "Aus ${lf.name}") }.getOrNull()?.let { return it } }
        parse(TagEdit.lyrics(f), "Aus der Musikdatei")?.let { return it }
        cached(ctx, f)?.let { return parse(it, "Von lrclib.net") }
        return null
    }

    /** [local], else lrclib.net when that is switched on (and on Wi-Fi if wanted). Blocking. */
    fun find(ctx: Context, f: File): Lyr? {
        local(ctx, f)?.let { return it }
        val p = Store.prefs
        if (!p.lyricsWeb) return null
        if (p.lyricsWifi && !CloudBackup.onWifi(ctx)) return null
        if (askedBefore(ctx, f)) return null
        val text = fetch(f)
        remember(ctx, f, text)
        return text?.let { parse(it, "Von lrclib.net") }
    }

    // ------------------------------------------------------------------ lrclib.net

    private val http by lazy { OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build() }
    private const val UA = "Multi-App (Android)"

    /** Only title, artist, album and length are sent. */
    private fun fetch(f: File): String? = runCatching {
        val t = AudioLib.trackOrGuess(f)
        if (t.artist.isBlank() || t.title.isBlank()) return null
        val get = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("artist_name", t.artist).addQueryParameter("track_name", t.title)
            .apply { if (t.album.isNotBlank()) addQueryParameter("album_name", t.album); if (t.duration > 0) addQueryParameter("duration", (t.duration / 1000).toString()) }
            .build()
        val one = http.newCall(Request.Builder().url(get).header("User-Agent", UA).build()).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
        one?.let { o -> pick(JSONObject(o)) }?.let { return it }
        val search = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("artist_name", t.artist).addQueryParameter("track_name", t.title).build()
        val list = http.newCall(Request.Builder().url(search).header("User-Agent", UA).build()).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
            ?: return null
        val a = JSONArray(list)
        (0 until a.length()).mapNotNull { a.optJSONObject(it) }.firstNotNullOfOrNull { pick(it) }
    }.getOrNull()

    private fun pick(o: JSONObject): String? =
        o.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" } ?: o.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }

    // ------------------------------------------------------------------ lyrics.json: path → text ("" = nothing found)

    private var mem: JSONObject? = null

    @Synchronized
    private fun all(ctx: Context): JSONObject = mem ?: (SideFiles.readObject(File(ctx.filesDir, FILE), "Liedtexte", ctx) ?: JSONObject()).also { mem = it }

    private fun cached(ctx: Context, f: File): String? = all(ctx).optJSONObject(f.absolutePath)?.optString("t")?.takeIf { it.isNotBlank() }

    /** nothing found earlier: ask again after 30 days at the soonest */
    private fun askedBefore(ctx: Context, f: File): Boolean =
        all(ctx).optJSONObject(f.absolutePath)?.let { System.currentTimeMillis() - it.optLong("at") < 30L * 86_400_000 } ?: false

    @Synchronized
    private fun remember(ctx: Context, f: File, text: String?) {
        val o = all(ctx)
        o.put(f.absolutePath, JSONObject().put("t", text.orEmpty()).put("at", System.currentTimeMillis()))
        SideFiles.write(File(ctx.filesDir, FILE), o.toString())
    }

    /** Switching lrclib.net off forgets what came from there. */
    @Synchronized
    fun clearOnline(ctx: Context) {
        mem = JSONObject()
        File(ctx.filesDir, FILE).delete()
    }
}
