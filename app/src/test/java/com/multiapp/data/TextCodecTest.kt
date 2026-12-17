package com.multiapp.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.charset.Charset

class TextCodecTest {
    private val cp1252 = Charset.forName("windows-1252")

    @Test fun windows1252StaysWindows1252() {
        val bytes = "Müller;Grüße;Straße".toByteArray(cp1252)
        val d = TextCodec.decode(bytes)
        assertEquals("Müller;Grüße;Straße", d.text)
        assertEquals(cp1252, d.charset)
        val (out, cs) = TextCodec.encode(d.text + " ", d)
        assertEquals(cp1252, cs)
        assertArrayEquals("Müller;Grüße;Straße ".toByteArray(cp1252), out)
    }

    @Test fun utf8AndBoms() {
        val u = TextCodec.decode("Grüße 😀".toByteArray(Charsets.UTF_8))
        assertEquals("Grüße 😀", u.text)
        assertEquals(Charsets.UTF_8, u.charset)
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "ä".toByteArray(Charsets.UTF_8)
        val b = TextCodec.decode(bom)
        assertEquals("ä", b.text)
        assertArrayEquals(bom, TextCodec.encode("ä", b).first)
        val le = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "ö".toByteArray(Charsets.UTF_16LE)
        val l = TextCodec.decode(le)
        assertEquals("ö", l.text)
        assertArrayEquals(le, TextCodec.encode("ö", l).first)
    }

    @Test fun characterThatDoesNotFitFallsBackToUtf8() {
        val d = TextCodec.decode("Müller".toByteArray(cp1252))
        val (out, cs) = TextCodec.encode("Müller 😀", d)
        assertEquals(Charsets.UTF_8, cs)
        assertEquals("Müller 😀", String(out, Charsets.UTF_8))
    }

    @Test fun atomicWrite() {
        val dir = java.nio.file.Files.createTempDirectory("tc").toFile()
        val f = File(dir, "a.txt").apply { writeText("alt") }
        TextCodec.writeAtomically(f, "neu".toByteArray())
        assertEquals("neu", f.readText())
        assertEquals(listOf("a.txt"), dir.list()!!.toList())
        dir.deleteRecursively()
    }
}
