package com.multiapp.data.formats

import java.io.File
import java.io.RandomAccessFile

/**
 * Chapters of audiobooks (features 9A), read straight from the file, no library:
 *  - m4b / m4a / mp4: Nero chapters (moov › udta › chpl) or a QuickTime chapter track (a text track that
 *    another track names in tref › chap; each text sample is one chapter name, its time is where it starts);
 *  - mp3: ID3v2.3 / 2.4 CHAP frames (start time in ms, the name in an inner TIT2 frame).
 * Pure Kotlin on bytes, so it is unit tested (ChaptersTest).
 */
object Chapters {
    data class Chapter(val startMs: Long, val title: String)

    /** Random access to the file's bytes (a whole file is never read: the audio of a book can be 1 GB). */
    interface Source {
        val size: Long
        /** up to [len] bytes from [pos] (fewer at the end of the file) */
        fun read(pos: Long, len: Int): ByteArray
    }

    class BytesSource(private val b: ByteArray) : Source {
        override val size: Long get() = b.size.toLong()
        override fun read(pos: Long, len: Int): ByteArray {
            if (pos < 0 || pos >= b.size) return ByteArray(0)
            val end = minOf(b.size.toLong(), pos + len).toInt()
            return b.copyOfRange(pos.toInt(), end)
        }
    }

    private class FileSource(private val r: RandomAccessFile) : Source {
        override val size: Long = r.length()
        override fun read(pos: Long, len: Int): ByteArray {
            if (pos < 0 || pos >= size) return ByteArray(0)
            val n = minOf(len.toLong(), size - pos).toInt()
            val out = ByteArray(n)
            r.seek(pos); r.readFully(out)
            return out
        }
    }

    /** Chapters of [f] by its extension; empty when it has none or can't be read. Sorted by start, names never blank. */
    fun of(f: File): List<Chapter> = runCatching {
        RandomAccessFile(f, "r").use { r ->
            val src = FileSource(r)
            when (f.extension.lowercase()) {
                "mp3" -> id3(src)
                "m4b", "m4a", "mp4", "aac", "m4v", "mov" -> mp4(src)
                else -> if (String(src.read(0, 3), Charsets.ISO_8859_1) == "ID3") id3(src) else mp4(src)
            }
        }
    }.getOrDefault(emptyList())

    private fun tidy(l: List<Chapter>): List<Chapter> {
        val s = l.filter { it.startMs >= 0 }.sortedBy { it.startMs }.distinctBy { it.startMs }
        return s.mapIndexed { i, c -> if (c.title.isBlank()) c.copy(title = "Kapitel ${i + 1}") else c.copy(title = c.title.trim()) }
            // one "chapter" at 0 is no chapter list
            .takeIf { it.size >= 2 } ?: emptyList()
    }

    // ============================================================================================ MP4

    private class Box(val type: String, val start: Long, val headerLen: Int, val size: Long) {
        val body: Long get() = start + headerLen
        val bodyLen: Long get() = size - headerLen
        val end: Long get() = start + size
    }

    private fun u32(b: ByteArray, o: Int): Long = ((b[o].toLong() and 0xFF) shl 24) or ((b[o + 1].toLong() and 0xFF) shl 16) or
        ((b[o + 2].toLong() and 0xFF) shl 8) or (b[o + 3].toLong() and 0xFF)
    private fun u64(b: ByteArray, o: Int): Long = (u32(b, o) shl 32) or u32(b, o + 4)
    private fun u16(b: ByteArray, o: Int): Int = ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)

    /** The boxes directly inside [from]..[to] of [src]. */
    private fun boxes(src: Source, from: Long, to: Long): List<Box> {
        val out = ArrayList<Box>()
        var p = from
        while (p + 8 <= to && out.size < 10_000) {
            val h = src.read(p, 16)
            if (h.size < 8) break
            var size = u32(h, 0)
            val type = String(h, 4, 4, Charsets.ISO_8859_1)
            var hl = 8
            if (size == 1L) { if (h.size < 16) break; size = u64(h, 8); hl = 16 }
            else if (size == 0L) size = to - p
            if (size < hl || p + size > to) break
            out += Box(type, p, hl, size)
            p += size
        }
        return out
    }

    private fun child(src: Source, b: Box, type: String) = boxes(src, b.body, b.end).firstOrNull { it.type == type }
    private fun path(src: Source, b: Box, vararg types: String): Box? {
        var cur = b
        for (t in types) cur = child(src, cur, t) ?: return null
        return cur
    }
    private fun bytes(src: Source, b: Box, max: Int = 16 shl 20): ByteArray? = if (b.bodyLen in 0..max.toLong()) src.read(b.body, b.bodyLen.toInt()) else null

    fun mp4(src: Source): List<Chapter> {
        val moov = boxes(src, 0, src.size).firstOrNull { it.type == "moov" } ?: return emptyList()
        // Nero chapters (most m4b tools write both; these have the names in one place)
        path(src, moov, "udta", "chpl")?.let { b -> bytes(src, b)?.let { chpl(it) }?.let(::tidy)?.takeIf { it.isNotEmpty() }?.let { return it } }
        return tidy(chapterTrack(src, moov))
    }

    /** chpl: version, flags, (v1: 4 bytes), count, then per chapter 8 bytes start in 100 ns and a length-prefixed UTF-8 name. */
    internal fun chpl(b: ByteArray): List<Chapter> {
        if (b.size < 5) return emptyList()
        var o = 4
        if (b[0].toInt() != 0) o += 4
        if (o >= b.size) return emptyList()
        val n = b[o].toInt() and 0xFF; o++
        val out = ArrayList<Chapter>()
        repeat(n) {
            if (o + 9 > b.size) return out
            val start = u64(b, o); o += 8
            val len = b[o].toInt() and 0xFF; o++
            if (o + len > b.size) return out
            out += Chapter(start / 10_000, String(b, o, len, Charsets.UTF_8)); o += len
        }
        return out
    }

    private fun trackId(src: Source, trak: Box): Long? = child(src, trak, "tkhd")?.let { bytes(src, it) }?.let { h ->
        // version 0: 4 flags, 4 created, 4 modified, 4 id; version 1: 4 flags, 8, 8, 4 id
        val o = if (h.isNotEmpty() && h[0].toInt() == 1) 20 else 12
        if (h.size >= o + 4) u32(h, o) else null
    }

    private fun chapterTrack(src: Source, moov: Box): List<Chapter> {
        val traks = boxes(src, moov.body, moov.end).filter { it.type == "trak" }
        // the track id named by a "chap" reference
        val ids = traks.mapNotNull { t -> path(src, t, "tref", "chap")?.let { bytes(src, it) } }
            .flatMap { b -> (0 until b.size / 4).map { u32(b, it * 4) } }.toSet()
        if (ids.isEmpty()) return emptyList()
        val trak = traks.firstOrNull { trackId(src, it) in ids } ?: return emptyList()
        val mdia = child(src, trak, "mdia") ?: return emptyList()
        val mdhd = child(src, mdia, "mdhd")?.let { bytes(src, it) } ?: return emptyList()
        val timescale = if (mdhd.isNotEmpty() && mdhd[0].toInt() == 1) u32(mdhd, 20) else u32(mdhd, 12)
        if (timescale <= 0) return emptyList()
        val stbl = path(src, mdia, "minf", "stbl") ?: return emptyList()
        // sample times (stts: count + delta pairs)
        val stts = child(src, stbl, "stts")?.let { bytes(src, it) } ?: return emptyList()
        val starts = ArrayList<Long>()
        var t = 0L
        for (e in 0 until u32(stts, 4).toInt().coerceAtMost((stts.size - 8) / 8)) {
            val count = u32(stts, 8 + e * 8); val delta = u32(stts, 12 + e * 8)
            for (k in 0 until count.coerceAtMost(10_000)) { starts += t; t += delta }
        }
        // sample sizes (stsz: one size for all, or a table)
        val stsz = child(src, stbl, "stsz")?.let { bytes(src, it) } ?: return emptyList()
        val fixed = u32(stsz, 4); val nSz = u32(stsz, 8).toInt()
        val sizes = (0 until minOf(nSz, starts.size)).map { i -> if (fixed != 0L) fixed else if (12 + i * 4 + 4 <= stsz.size) u32(stsz, 12 + i * 4) else 0L }
        // chunk offsets (stco 32 bit or co64) and samples per chunk (stsc)
        val offsets: List<Long> = child(src, stbl, "stco")?.let { bytes(src, it) }?.let { b -> (0 until u32(b, 4).toInt().coerceAtMost((b.size - 8) / 4)).map { u32(b, 8 + it * 4) } }
            ?: child(src, stbl, "co64")?.let { bytes(src, it) }?.let { b -> (0 until u32(b, 4).toInt().coerceAtMost((b.size - 8) / 8)).map { u64(b, 8 + it * 8) } }
            ?: return emptyList()
        val stsc = child(src, stbl, "stsc")?.let { bytes(src, it) } ?: return emptyList()
        val runs = (0 until u32(stsc, 4).toInt().coerceAtMost((stsc.size - 8) / 12)).map { u32(stsc, 8 + it * 12) to u32(stsc, 12 + it * 12) }
        // where each sample is in the file
        val where = ArrayList<Long>()
        var sample = 0
        for (c in offsets.indices) {
            val chunkNo = c + 1L
            val per = runs.lastOrNull { it.first <= chunkNo }?.second ?: 1L
            var p = offsets[c]
            for (k in 0 until per) {
                if (sample >= sizes.size) break
                where += p; p += sizes[sample]; sample++
            }
            if (sample >= sizes.size) break
        }
        return where.indices.map { i ->
            val raw = src.read(where[i], sizes[i].toInt().coerceIn(0, 4096))
            Chapter(starts[i] * 1000 / timescale, textSample(raw))
        }
    }

    /** A QuickTime text sample: 2 bytes length, then the text (UTF-8, or UTF-16 with a byte order mark). */
    private fun textSample(b: ByteArray): String {
        if (b.size < 2) return ""
        val n = u16(b, 0).coerceAtMost(b.size - 2)
        if (n >= 2 && (b[2].toInt() and 0xFF) == 0xFE && (b[3].toInt() and 0xFF) == 0xFF) return String(b, 4, n - 2, Charsets.UTF_16BE)
        if (n >= 2 && (b[2].toInt() and 0xFF) == 0xFF && (b[3].toInt() and 0xFF) == 0xFE) return String(b, 4, n - 2, Charsets.UTF_16LE)
        return String(b, 2, n, Charsets.UTF_8)
    }

    // ============================================================================================ ID3 (mp3)

    private fun syncsafe(b: ByteArray, o: Int): Int = ((b[o].toInt() and 0x7F) shl 21) or ((b[o + 1].toInt() and 0x7F) shl 14) or
        ((b[o + 2].toInt() and 0x7F) shl 7) or (b[o + 3].toInt() and 0x7F)

    /** Takes out the 0x00 after each 0xFF ("unsynchronisation" of ID3v2.3). */
    private fun unsync(b: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream(b.size)
        var i = 0
        while (i < b.size) {
            out.write(b[i].toInt())
            if ((b[i].toInt() and 0xFF) == 0xFF && i + 1 < b.size && b[i + 1].toInt() == 0) i++
            i++
        }
        return out.toByteArray()
    }

    fun id3(src: Source): List<Chapter> {
        val h = src.read(0, 10)
        if (h.size < 10 || String(h, 0, 3, Charsets.ISO_8859_1) != "ID3") return emptyList()
        val ver = h[3].toInt()
        if (ver != 3 && ver != 4) return emptyList()
        val flags = h[5].toInt() and 0xFF
        val size = syncsafe(h, 6)
        if (size <= 0 || size > (64 shl 20)) return emptyList()
        var tag = src.read(10, size)
        if (ver == 3 && flags and 0x80 != 0) tag = unsync(tag)
        var o = 0
        if (flags and 0x40 != 0 && tag.size >= 4) o = if (ver == 4) syncsafe(tag, 0) else 4 + u32(tag, 0).toInt()
        return tidy(frames(tag, o, tag.size, ver).filter { it.first == "CHAP" }.mapNotNull { chap(it.second, ver) })
    }

    /** id → body of the frames in [from]..[to]. */
    private fun frames(b: ByteArray, from: Int, to: Int, ver: Int): List<Pair<String, ByteArray>> {
        val out = ArrayList<Pair<String, ByteArray>>()
        var o = from
        while (o + 10 <= to) {
            if (b[o].toInt() == 0) break // padding
            val id = String(b, o, 4, Charsets.ISO_8859_1)
            val len = if (ver == 4) syncsafe(b, o + 4) else u32(b, o + 4).toInt()
            if (len < 0 || o + 10 + len > to) break
            out += id to b.copyOfRange(o + 10, o + 10 + len)
            o += 10 + len
        }
        return out
    }

    /** CHAP: element id (ends with 0), start ms, end ms, start byte, end byte, then frames (TIT2 = the name). */
    private fun chap(b: ByteArray, ver: Int): Chapter? {
        var o = 0
        while (o < b.size && b[o].toInt() != 0) o++
        o++
        if (o + 16 > b.size) return null
        val start = u32(b, o)
        val title = frames(b, o + 16, b.size, ver).firstOrNull { it.first == "TIT2" }?.second?.let(::text).orEmpty()
        return Chapter(start, title)
    }

    /** An ID3 text frame: encoding byte, then the text (0 Latin-1, 1 UTF-16 with BOM, 2 UTF-16BE, 3 UTF-8). */
    private fun text(b: ByteArray): String {
        if (b.isEmpty()) return ""
        val cs = when (b[0].toInt()) { 1 -> Charsets.UTF_16; 2 -> Charsets.UTF_16BE; 3 -> Charsets.UTF_8; else -> Charsets.ISO_8859_1 }
        return String(b, 1, b.size - 1, cs).trimEnd('\u0000').substringBefore('\u0000')
    }
}
