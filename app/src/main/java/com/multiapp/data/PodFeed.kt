package com.multiapp.data

import com.multiapp.data.net.Opds
import com.multiapp.data.net.XmlNode
import com.multiapp.data.net.XmlRead
import java.io.IOException
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

/** Reads the feed of a podcast (long-run 19B). Pure, unit-tested. */
object PodFeed {
    data class Ep(val guid: String, val title: String, val url: String, val date: Long, val seconds: Int, val text: String, val size: Long, val ext: String)
    data class Feed(val title: String, val author: String, val text: String, val image: String, val eps: List<Ep>)

    /** What tells a server „only go on when it is still this file“ (If-Range): a strong ETag, else the date; empty = can't tell. */
    fun sameMark(etag: String?, modified: String?): String = etag?.trim()?.takeIf { it.startsWith("\"") } ?: modified?.trim().orEmpty()
    /** Where a part answer begins: „bytes 100-999/1000“ → 100; -1 when it doesn't say. */
    fun rangeStart(h: String?): Long = Regex("bytes\\s+(\\d+)-", RegexOption.IGNORE_CASE).find(h.orEmpty())?.groupValues?.get(1)?.toLongOrNull() ?: -1L

    private val AUDIO = mapOf("audio/mpeg" to "mp3", "audio/mp3" to "mp3", "audio/mp4" to "m4a", "audio/x-m4a" to "m4a", "audio/m4a" to "m4a", "audio/aac" to "aac", "audio/ogg" to "ogg", "audio/opus" to "opus", "audio/flac" to "flac", "audio/wav" to "wav")

    fun extOf(type: String, url: String): String? {
        AUDIO[type.substringBefore(';').trim().lowercase()]?.let { return it }
        val e = url.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase()
        if (e in AUDIO.values) return e
        return if (type.startsWith("audio/")) "mp3" else null
    }

    /** „1:24:10“, „52:03“ or seconds. */
    fun seconds(s: String): Int {
        val p = s.trim().split(':').map { it.trim().toDoubleOrNull() ?: return 0 }
        return if (p.size > 3) 0 else p.fold(0.0) { a, b -> a * 60 + b }.toInt().coerceIn(0, 360_000)
    }

    private val RFC = DateTimeFormatterBuilder().parseCaseInsensitive().parseLenient().appendPattern("d MMM yyyy H:mm[:ss]").toFormatter(Locale.ENGLISH)
    private val ZONES = mapOf("GMT" to 0, "UT" to 0, "UTC" to 0, "Z" to 0, "EST" to -300, "EDT" to -240, "CST" to -360, "CDT" to -300, "MST" to -420, "MDT" to -360, "PST" to -480, "PDT" to -420, "CET" to 60, "CEST" to 120, "MEZ" to 60, "MESZ" to 120)

    /** The date of an episode in ms, 0 when it can't be read. */
    fun date(s: String): Long {
        val t = s.trim().substringAfter(',').trim().replace(Regex("\\s+"), " ")
        if (t.isEmpty()) return 0
        runCatching { return OffsetDateTime.parse(s.trim(), DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant().toEpochMilli() }
        val zone = t.substringAfterLast(' ')
        val off = ZONES[zone.uppercase()] ?: Regex("([+-])(\\d{2}):?(\\d{2})").matchEntire(zone)?.let { m -> (m.groupValues[2].toInt() * 60 + m.groupValues[3].toInt()) * (if (m.groupValues[1] == "-") -1 else 1) }
        val body = if (off != null) t.substringBeforeLast(' ') else t
        return runCatching { LocalDateTime.parse(body, RFC).toInstant(ZoneOffset.UTC).toEpochMilli() - (off ?: 0) * 60_000L }.getOrDefault(0)
    }

    fun parse(data: ByteArray, base: String): Feed {
        val r = XmlRead.parse(data, keep = 300)
        val c = r.first("channel") ?: throw IOException("Unter dieser Adresse liegt kein Podcast")
        fun XmlNode.it(n: String) = first(n, "itunes.com")
        val img = c.it("image")?.attrs?.get("href") ?: c.kids.firstOrNull { it.name == "image" && it.first("url") != null }?.str("url") ?: ""
        val eps = c.all("item").mapNotNull { i ->
            val e = i.first("enclosure") ?: return@mapNotNull null
            val url = e.attrs["url"]?.trim()?.takeIf { it.isNotEmpty() }?.let { Opds.abs(base, it) } ?: return@mapNotNull null
            if (!url.startsWith("http://") && !url.startsWith("https://")) return@mapNotNull null
            val ext = extOf(e.attrs["type"].orEmpty(), url) ?: return@mapNotNull null
            Ep(i.str("guid").ifEmpty { url }, XmlRead.plain(i.first("title", "itunes.com")?.text?.takeIf { i.str("title").isEmpty() } ?: i.str("title")).ifEmpty { "Folge" }, url, date(i.str("pubDate")),
                seconds(i.it("duration")?.text.orEmpty()), XmlRead.plain(i.str("encoded").ifEmpty { i.str("description") }.ifEmpty { i.it("summary")?.text.orEmpty() }).take(1500), e.attrs["length"]?.toLongOrNull() ?: 0L, ext)
        }.distinctBy { it.guid }.let { l -> if (l.all { it.date > 0 }) l.sortedByDescending { it.date } else l }
        return Feed(XmlRead.plain(c.str("title")).ifEmpty { "Podcast" }, c.it("author")?.text.orEmpty(), XmlRead.plain(c.str("description")).take(2000), if (img.isEmpty()) "" else Opds.abs(base, img), eps)
    }

    /**
     * What to do with the files of one podcast. [eps] newest first, [on] = files on the phone with the time they were loaded.
     * [auto] newest episodes are loaded by themselves (0 = none), only those that came out after the person subscribed ([since]),
     * except the newest one. Heard ones go after [heardDays] (-1 = never), others after [oldDays] (0 = never); [kept] always stay.
     */
    class Plan(val load: List<Ep>, val drop: List<Ep>)
    fun plan(eps: List<Ep>, on: Map<String, Long>, heard: Map<String, Long>, kept: Set<String>, gone: Set<String>, auto: Int, heardDays: Int, oldDays: Int, since: Long, now: Long): Plan {
        val day = 86_400_000L
        val load = eps.take(auto).filterIndexed { i, e -> e.guid !in on && e.guid !in heard && e.guid !in gone && (i == 0 || e.date >= since) && (oldDays == 0 || e.date == 0L || i == 0 || now - e.date < oldDays * day) }
        val drop = eps.filter { e ->
            val at = on[e.guid] ?: return@filter false
            if (e.guid in kept) return@filter false
            val h = heard[e.guid]
            if (h != null) heardDays >= 0 && now - h >= heardDays * day else oldDays > 0 && now - at >= oldDays * day
        }
        return Plan(load, drop)
    }
}
