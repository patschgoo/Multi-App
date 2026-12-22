package com.multiapp.data

import com.multiapp.data.formats.Mobi
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/** Kindle books (MOBI/AZW3) without Android: synthetic records and a whole small MOBI file built here. */
class MobiTest {
    @Test fun palmDocLiteralsRunsSpacesAndBackReferences() {
        // "abc", back reference 3 back × 6 = "abcabc", " h" as one byte (0xC0 range), a run of 2 raw bytes (0x00 0x01)
        val src = byteArrayOf('a'.code.toByte(), 'b'.code.toByte(), 'c'.code.toByte(), 0x80.toByte(), 0x1B, 0xE8.toByte(), 0x02, 0x00, 0x01)
        val out = Mobi.palmDoc(src)
        assertArrayEquals("abcabcabc h".toByteArray() + byteArrayOf(0x00, 0x01), out)
    }

    @Test fun trailingEntriesAreRemoved() {
        // text, multibyte byte (0 → 1 byte), one extra entry of 3 bytes (size counted backwards, top bit ends it)
        val rec = "Hallo".toByteArray() + byteArrayOf(0x00, 0x41, 0x42, 0x83.toByte())
        assertEquals("Hallo", String(Mobi.trimTrailing(rec, 0x3)))
        assertEquals("Hallo", String(Mobi.trimTrailing("Hallo".toByteArray(), 0)))
    }

    @Test fun base32Numbers() {
        assertEquals(1, Mobi.base32("0001"))
        assertEquals(32, Mobi.base32("0010"))
        assertEquals(31, Mobi.base32("000V"))
    }

    @Test fun wholeMobiFile() {
        val head = "<html><head><guide><reference type=\"toc\" filepos=0000000000 /></guide></head><body><h1>Eins</h1><p>Hallo Welt</p><p><a filepos=@@@@@@@@@@>Weiter</a></p><mbp:pagebreak/>"
        val tail = "<h2>Zwei</h2><p>Grüße aus Köln</p><img recindex=\"00001\"></body></html>"
        val target = head.toByteArray().size
        val text = (head.replace("@@@@@@@@@@", "%010d".format(target)) + tail).toByteArray()
        val m = Mobi(build(text, compression = 1, encryption = 0), "datei")
        assertEquals("Mein Buch", m.title)
        assertEquals("Anna Autor", m.author)
        assertEquals(2, m.chapters.size)
        assertEquals("Eins", m.chapters[0].title)
        assertEquals("Zwei", m.chapters[1].title)
        val c0 = String(m.resource(m.chapters[0].path)!!)
        assertTrue(c0, c0.contains("href=\"part1.html#fp$target\""))
        val c1 = String(m.resource(m.chapters[1].path)!!)
        assertTrue(c1, c1.contains("Grüße aus Köln"))
        assertTrue(c1, c1.contains("id=\"fp$target\""))
        assertTrue(c1, c1.contains("src=\"img/2.jpg\""))
        assertNotNull(m.resource("img/2.jpg"))
        assertArrayEquals(JPEG, m.listedCover())
    }

    @Test fun compressedTextGivesTheSameBook() {
        // PalmDOC with only literal bytes (< 0x80 and runs) decodes to itself
        val text = "<html><body><p>Ein kurzer Text</p></body></html>".toByteArray()
        val m = Mobi(build(text, compression = 2, encryption = 0), "datei")
        assertTrue(String(m.resource(m.chapters[0].path)!!).contains("Ein kurzer Text"))
    }

    @Test fun infoReadsOnlyTheFirstRecord() {
        val f = java.io.File.createTempFile("buch", ".mobi")
        try {
            f.writeBytes(build("<p>x</p>".toByteArray(), compression = 1, encryption = 0))
            assertEquals("Mein Buch" to "Anna Autor", Mobi.info(f))
            assertArrayEquals(JPEG, Mobi.cover(f))
        } finally { f.delete() }
    }

    @Test fun drmIsRefusedWithAClearMessage() {
        val e = runCatching { Mobi(build("<p>x</p>".toByteArray(), compression = 1, encryption = 2), "datei") }.exceptionOrNull()
        assertEquals(Mobi.DRM, e?.message)
    }

    @Test fun selfClosedTagsAreOpened() {
        assertEquals("<a id=\"p1\"></a>Text<br/><img src=\"a/b.jpg\" /><title></title>", Mobi.openTags("<a id=\"p1\"/>Text<br/><img src=\"a/b.jpg\" /><title/>"))
        assertEquals("<a href=\"x/\">y</a>", Mobi.openTags("<a href=\"x/\">y</a>"))
    }

    @Test fun kf8LinksGoToTheirPlace() {
        val sk0 = "<html><head></head><body><div aid=\"0\"></div></body></html>"
        val fr0 = "<h1>Eins</h1><p>Text<a href=\"kindle:pos:fid:0001:off:000000000B\">1</a></p>"
        val fr1 = "<p>Note</p><p>Fuss</p>"
        val at0 = sk0.indexOf("</div>")
        val skel = indx(listOf(intArrayOf(1, 1, 0x01, 0), intArrayOf(6, 2, 0x02, 0), intArrayOf(0, 0, 0, 1)), 0, listOf("SKEL0000000" to listOf(0x03, 2, 0, sk0.length)))
        val fragTagx = listOf(intArrayOf(2, 1, 0x01, 0), intArrayOf(3, 1, 0x02, 0), intArrayOf(4, 1, 0x04, 0), intArrayOf(6, 2, 0x08, 0), intArrayOf(0, 0, 0, 1))
        val frag = indx(fragTagx, 1, listOf("$at0" to listOf(0x0F, 0, 0, 0, 0, fr0.length), "${at0 + fr0.length}" to listOf(0x0F, 0, 0, 1, 0, fr1.length)))
        val sel = "P-//*[@aid='0']".toByteArray()
        val ctoc = byteArrayOf((0x80 or sel.size).toByte()) + sel + ByteArray(4)
        val m = Mobi(build((sk0 + fr0 + fr1).toByteArray(), compression = 1, encryption = 0, version = 8,
            fields = mapOf(0x6C to 7L, 0xFC to 2L, 0xF8 to 4L, 0xC0 to 0xFFFFFFFFL, 0xF4 to 0xFFFFFFFFL), extra = skel + frag + listOf(ctoc, JPEG)), "datei")
        val c = String(m.resource("part0.html")!!)
        assertTrue(c, c.contains("href=\"part0.html#kp1_11\"") && c.contains("<p>Note</p><a id=\"kp1_11\"></a><p>Fuss</p>"))
    }

    @Test fun kf8PartsAreRebuiltFromSkeletonsAndFragments() {
        val sk0 = "<?xml version=\"1.0\"?><html><head></head><body><div aid=\"0\"></div></body></html>"
        val fr0 = "<h1>Erstes</h1><p>Hallo KF8</p>"
        val sk1 = "<html><head></head><body><div aid=\"1\"></div></body></html>"
        val fr1 = "<p><img src=\"kindle:embed:0001?mime=image/jpeg\"/><a href=\"kindle:pos:fid:0000:off:0000000000\">zurück</a></p>"
        val text = sk0 + fr0 + sk1 + fr1
        val at0 = sk0.indexOf("<div aid=\"0\">") + "<div aid=\"0\">".length
        val sk1Pos = sk0.length + fr0.length
        val at1 = sk1Pos + sk1.indexOf("<div aid=\"1\">") + "<div aid=\"1\">".length
        // skeletons: tag 1 = fragment count, tag 6 = start and length
        val skelTagx = listOf(intArrayOf(1, 1, 0x01, 0), intArrayOf(6, 2, 0x02, 0), intArrayOf(0, 0, 0, 1))
        val skel = indx(skelTagx, 0, listOf("SKEL0000000" to listOf(0x03, 1, 0, sk0.length), "SKEL0000001" to listOf(0x03, 1, sk1Pos, sk1.length)))
        // fragments: tag 2 = selector (CTOC), 3 = file, 4 = sequence, 6 = start and length
        val fragTagx = listOf(intArrayOf(2, 1, 0x01, 0), intArrayOf(3, 1, 0x02, 0), intArrayOf(4, 1, 0x04, 0), intArrayOf(6, 2, 0x08, 0), intArrayOf(0, 0, 0, 1))
        val frag = indx(fragTagx, 1, listOf("$at0" to listOf(0x0F, 0, 0, 0, 0, fr0.length), "$at1" to listOf(0x0F, 0, 1, 1, 0, fr1.length)))
        val sel = "P-//*[@aid='0']".toByteArray()
        val ctoc = byteArrayOf((0x80 or sel.size).toByte()) + sel + ByteArray(4)
        // records: 0 header, 1 text, 2-3 skeleton index, 4-5 fragment index, 6 CTOC, 7 picture
        val book = build(text.toByteArray(), compression = 1, encryption = 0, version = 8,
            fields = mapOf(0x6C to 7L, 0xFC to 2L, 0xF8 to 4L, 0xC0 to 0xFFFFFFFFL, 0xF4 to 0xFFFFFFFFL), extra = skel + frag + listOf(ctoc, JPEG))
        val m = Mobi(book, "datei")
        assertEquals(2, m.chapters.size)
        assertEquals("Erstes", m.chapters[0].title)
        val c0 = String(m.resource("part0.html")!!)
        assertTrue(c0, c0.startsWith("<html>") && c0.contains("<div aid=\"0\"><h1>Erstes</h1><p>Hallo KF8</p></div>"))
        val c1 = String(m.resource("part1.html")!!)
        assertTrue(c1, c1.contains("<img src=\"img/7.jpg\"/>") && c1.contains("href=\"part0.html\""))
        assertArrayEquals(JPEG, m.resource("img/7.jpg"))
    }

    /** An INDX table: the main record (with TAGX) and one record with [entries] (name to control byte + values). */
    private fun indx(tagx: List<IntArray>, nctoc: Int, entries: List<Pair<String, List<Int>>>): List<ByteArray> {
        fun p32(b: ByteArray, o: Int, v: Int) { for (k in 0 until 4) b[o + k] = (v shr (24 - 8 * k)).toByte() }
        val mainHead = ByteArray(0xC0); "INDX".toByteArray().copyInto(mainHead); p32(mainHead, 4, 0xC0); p32(mainHead, 24, 1); p32(mainHead, 52, nctoc)
        val tg = ByteArray(12 + 4 * tagx.size); "TAGX".toByteArray().copyInto(tg); p32(tg, 4, tg.size); p32(tg, 8, 1)
        tagx.forEachIndexed { i, t -> for (k in 0 until 4) tg[12 + 4 * i + k] = t[k].toByte() }
        val body = ByteArrayOutputStream()
        val pos = ArrayList<Int>()
        for ((name, v) in entries) {
            pos += 0xC0 + body.size()
            body.write(name.length); body.write(name.toByteArray()); body.write(v[0])
            // forward variable-width numbers: the last byte has the top bit
            for (x in v.drop(1)) {
                val bytes = ArrayList<Int>(); var y = x
                do { bytes.add(0, y and 0x7F); y = y shr 7 } while (y > 0)
                bytes[bytes.lastIndex] = bytes.last() or 0x80
                bytes.forEach { body.write(it) }
            }
        }
        val idxt = 0xC0 + body.size()
        val sub = ByteArray(0xC0); "INDX".toByteArray().copyInto(sub); p32(sub, 4, 0xC0); p32(sub, 20, idxt); p32(sub, 24, entries.size)
        val t = ByteArray(4 + 2 * pos.size); "IDXT".toByteArray().copyInto(t)
        pos.forEachIndexed { i, p -> t[4 + 2 * i] = (p shr 8).toByte(); t[5 + 2 * i] = p.toByte() }
        return listOf(mainHead + tg, sub + body.toByteArray() + t)
    }

    private val JPEG = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(3000) { 1 }

    /** A MOBI with record 0 (PalmDOC + MOBI header + EXTH + name), one text record and one picture. */
    private fun build(text: ByteArray, compression: Int, encryption: Int, version: Int = 6, fields: Map<Int, Long> = mapOf(0x6C to 2L),
                      extra: List<ByteArray> = listOf(JPEG)): ByteArray {
        val textRec = text + byteArrayOf(0x00, 0x41, 0x42, 0x83.toByte())
        val r0 = ByteArray(16 + 0x108) { 0xFF.toByte() }
        fun p16(o: Int, v: Int) { r0[o] = (v shr 8).toByte(); r0[o + 1] = v.toByte() }
        fun p32(b: ByteArray, o: Int, v: Long) { for (k in 0 until 4) b[o + k] = (v shr (24 - 8 * k)).toByte() }
        p16(0, compression); p16(2, 0); p32(r0, 4, text.size.toLong()); p16(8, 1); p16(10, 4096); p16(12, encryption); p16(14, 0)
        "MOBI".toByteArray().copyInto(r0, 16)
        p32(r0, 20, 0x108); p32(r0, 24, 2); p32(r0, 28, 65001); p32(r0, 0x24, version.toLong())
        p32(r0, 0x50, 2); p32(r0, 0x70, 0); p32(r0, 0x74, 0); p32(r0, 0x80, 0x40)
        fields.forEach { (o, v) -> p32(r0, o, v) }
        p16(0xF2, 0x3)
        val exth = ByteArrayOutputStream()
        fun rec(t: Int, d: ByteArray) { val b = ByteArray(8); p32(b, 0, t.toLong()); p32(b, 4, 8L + d.size); exth.write(b); exth.write(d) }
        rec(100, "Anna Autor".toByteArray())
        rec(201, ByteArray(4))
        val body = exth.toByteArray()
        val eh = ByteArray(12); "EXTH".toByteArray().copyInto(eh); p32(eh, 4, 12L + body.size); p32(eh, 8, 2)
        val name = "Mein Buch".toByteArray()
        val rec0 = r0 + eh + body
        p32(rec0, 0x54, rec0.size.toLong()); p32(rec0, 0x58, name.size.toLong())
        val record0 = rec0 + name + ByteArray(4)
        val records = listOf(record0, textRec) + extra
        val hdr = ByteArray(78 + records.size * 8 + 2)
        "Mein_Buch".toByteArray().copyInto(hdr)
        "BOOKMOBI".toByteArray().copyInto(hdr, 60)
        hdr[76] = 0; hdr[77] = records.size.toByte()
        var off = hdr.size
        records.forEachIndexed { i, r -> p32(hdr, 78 + i * 8, off.toLong()); off += r.size }
        return records.fold(hdr) { a, r -> a + r }
    }
}
