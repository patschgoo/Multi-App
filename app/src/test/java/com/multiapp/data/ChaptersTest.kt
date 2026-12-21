package com.multiapp.data

import com.multiapp.data.formats.Chapters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/** Audiobook chapters (features 9A): m4b Nero chapters, QuickTime chapter track, mp3 ID3 CHAP frames. */
class ChaptersTest {

    private fun be32(v: Long) = byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())
    private fun be16(v: Int) = byteArrayOf((v shr 8).toByte(), v.toByte())
    private fun be64(v: Long) = be32(v ushr 32) + be32(v and 0xFFFFFFFFL)
    private fun box(type: String, vararg body: ByteArray): ByteArray {
        val b = body.fold(ByteArray(0)) { a, x -> a + x }
        return be32(8L + b.size) + type.toByteArray(Charsets.ISO_8859_1) + b
    }

    @Test
    fun neroChapters() {
        val names = listOf("Vorwort", "Kapitel 1 · Ein unerwartetes Fest", "Kapitel 2")
        val starts = listOf(0L, 61_500L, 3_600_000L)
        val chpl = ByteArrayOutputStream().apply {
            write(byteArrayOf(1, 0, 0, 0)); write(be32(0)); write(names.size)
            names.forEachIndexed { i, n -> val t = n.toByteArray(); write(be64(starts[i] * 10_000)); write(t.size); write(t) }
        }.toByteArray()
        // the moov is after a (here small) mdat, as in many files
        val file = box("ftyp", "M4B ".toByteArray()) + box("mdat", ByteArray(100)) + box("moov", box("mvhd", ByteArray(100)), box("udta", box("chpl", chpl)))
        val l = Chapters.mp4(Chapters.BytesSource(file))
        assertEquals(3, l.size)
        assertEquals(names, l.map { it.title })
        assertEquals(starts, l.map { it.startMs })
    }

    @Test
    fun quickTimeChapterTrack() {
        // track 1: audio, names track 2 as its chapters; track 2: text samples "Anfang", "Mitte", "Ende"
        val texts = listOf("Anfang", "Mitte", "Ende").map { be16(it.length) + it.toByteArray() }
        val head = box("ftyp", "M4A ".toByteArray())
        val mdatBody = texts.fold(ByteArray(0)) { a, x -> a + x }
        val mdatStart = head.size + 8L
        fun tkhd(id: Long) = box("tkhd", ByteArray(12) + be32(id) + ByteArray(64))
        val audio = box("trak", tkhd(1), box("tref", box("chap", be32(2))))
        val timescale = 1000L
        val stts = box("stts", be32(0), be32(2), be32(1), be32(90_000), be32(2), be32(30_000))
        val stsz = box("stsz", be32(0), be32(0), be32(3), be32(texts[0].size.toLong()), be32(texts[1].size.toLong()), be32(texts[2].size.toLong()))
        val stsc = box("stsc", be32(0), be32(1), be32(1), be32(3), be32(1))
        val stco = box("stco", be32(0), be32(1), be32(mdatStart))
        val mdhd = box("mdhd", ByteArray(12) + be32(timescale) + be32(150_000) + ByteArray(4))
        val text = box("trak", tkhd(2), box("mdia", mdhd, box("minf", box("stbl", stts, stsz, stsc, stco))))
        val file = head + box("mdat", mdatBody) + box("moov", audio, text)
        val l = Chapters.mp4(Chapters.BytesSource(file))
        assertEquals(listOf("Anfang", "Mitte", "Ende"), l.map { it.title })
        assertEquals(listOf(0L, 90_000L, 120_000L), l.map { it.startMs })
    }

    private fun syncsafe(v: Int) = byteArrayOf(((v shr 21) and 0x7F).toByte(), ((v shr 14) and 0x7F).toByte(), ((v shr 7) and 0x7F).toByte(), (v and 0x7F).toByte())
    private fun frame(id: String, body: ByteArray, v4: Boolean) =
        id.toByteArray(Charsets.ISO_8859_1) + (if (v4) syncsafe(body.size) else be32(body.size.toLong())) + byteArrayOf(0, 0) + body

    private fun mp3(v4: Boolean, chapters: List<Pair<Long, String>>, utf16: Boolean = false): ByteArray {
        val frames = chapters.mapIndexed { i, (start, name) ->
            val title = if (utf16) byteArrayOf(1) + name.toByteArray(Charsets.UTF_16) else byteArrayOf(3) + name.toByteArray(Charsets.UTF_8)
            frame("CHAP", "ch$i".toByteArray() + byteArrayOf(0) + be32(start) + be32(start + 1000) + be32(-1L) + be32(-1L) + frame("TIT2", title, v4), v4)
        }.fold(frame("TIT2", byteArrayOf(0) + "Der Hobbit".toByteArray(), v4)) { a, x -> a + x } + ByteArray(20)
        return "ID3".toByteArray() + byteArrayOf(if (v4) 4 else 3, 0, 0) + syncsafe(frames.size) + frames + ByteArray(50) { 0x55 }
    }

    @Test
    fun id3Chapters() {
        val ch = listOf(0L to "Ein unerwartetes Fest", 125_000L to "Hammelbraten", 4_000_000L to "Ein kurzes Ausruhen")
        for (v4 in listOf(false, true)) {
            val l = Chapters.id3(Chapters.BytesSource(mp3(v4, ch)))
            assertEquals(ch.map { it.second }, l.map { it.title })
            assertEquals(ch.map { it.first }, l.map { it.startMs })
        }
        // UTF-16 names, and out of order in the file
        val l = Chapters.id3(Chapters.BytesSource(mp3(false, ch.reversed(), utf16 = true)))
        assertEquals(ch.map { it.second }, l.map { it.title })
    }

    @Test
    fun nothingToFind() {
        assertTrue(Chapters.mp4(Chapters.BytesSource(ByteArray(0))).isEmpty())
        assertTrue(Chapters.mp4(Chapters.BytesSource(box("ftyp", ByteArray(8)) + box("moov", box("mvhd", ByteArray(100))))).isEmpty())
        assertTrue(Chapters.id3(Chapters.BytesSource("ID3".toByteArray() + byteArrayOf(3, 0, 0) + syncsafe(30) + ByteArray(30))).isEmpty())
        assertTrue(Chapters.id3(Chapters.BytesSource(ByteArray(5))).isEmpty())
        // a broken size must not crash
        assertTrue(Chapters.mp4(Chapters.BytesSource(be32(0xFFFFFFF0L) + "moov".toByteArray() + ByteArray(20))).isEmpty())
    }
}
