package com.multiapp.data

import com.multiapp.data.formats.Bencode
import com.multiapp.data.formats.Eml
import com.multiapp.data.formats.Fb2
import com.multiapp.data.formats.Geo
import com.multiapp.data.formats.Markdown
import com.multiapp.data.formats.Models
import com.multiapp.data.formats.Rtf
import com.multiapp.data.formats.Sheets
import com.multiapp.data.formats.TextBook
import com.multiapp.data.formats.VCard
import com.multiapp.data.formats.naturalOrder
import com.multiapp.data.formats.resolvePath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatsTest {
    @Test fun csvWithQuotesAndSemicolons() {
        val rows = Sheets.csv("Name;Ort;Notiz\n\"Müller, Anna\";Köln;\"sagt \"\"Hallo\"\"\nzweite Zeile\"\nBob;Bonn;\n")
        assertEquals(3, rows.size)
        assertEquals(listOf("Müller, Anna", "Köln", "sagt \"Hallo\"\nzweite Zeile"), rows[1])
        assertEquals(listOf("Bob", "Bonn", ""), rows[2])
        assertEquals('\t', Sheets.separator("a\tb\tc\n1\t2\t3"))
    }

    @Test fun spreadsheetColumnsAndDates() {
        assertEquals(0, Sheets.colIndex("A12"))
        assertEquals(27, Sheets.colIndex("AB3"))
        assertEquals("AB", Sheets.colName(27))
        assertEquals("Z", Sheets.colName(25))
        assertEquals("01.01.2024", Sheets.excelDate("45292"))
        assertEquals("3", Sheets.num("3.0"))
        assertEquals("0.1", Sheets.num("0.1"))
    }

    @Test fun torrentInfoHashAndFiles() {
        val info = "d6:lengthi12345e4:name8:film.mkv12:piece lengthi16384e6:pieces0:e"
        val t = Bencode.torrent("d8:announce21:udp://tracker.test:807:comment5:Hallo4:info${info}e".toByteArray())
        assertEquals("film.mkv", t.name)
        assertEquals(12345L, t.total)
        assertEquals(listOf("udp://tracker.test:80"), t.trackers)
        val sha = java.security.MessageDigest.getInstance("SHA-1").digest(info.toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals(sha, t.infoHash)
        assertTrue(t.magnet.startsWith("magnet:?xt=urn:btih:$sha"))
    }

    @Test fun vcardFoldedAndQuotedPrintable() {
        val v = """
            BEGIN:VCARD
            VERSION:2.1
            N;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:M=C3=BCller;J=C3=BCrgen;;;
            TEL;CELL:+49 170 1234567
            EMAIL;HOME:juergen@example.org
            NOTE:Eine lange Notiz, die
             weitergeht
            END:VCARD
            BEGIN:VCARD
            VERSION:3.0
            FN:Anna Beispiel
            ORG:Firma GmbH;Einkauf
            BDAY:1990-05-17
            END:VCARD
        """.trimIndent()
        val c = VCard.parse(v)
        assertEquals(2, c.size)
        assertEquals("Jürgen Müller", c[0].name)
        assertEquals("Mobil" to "+49 170 1234567", c[0].phones[0])
        assertEquals("Eine lange Notiz, dieweitergeht", c[0].note)
        assertEquals("Anna Beispiel", c[1].name)
        assertEquals("Firma GmbH, Einkauf", c[1].org)
    }

    @Test fun emlMultipartWithEncodedWords() {
        val mail = """
            From: =?UTF-8?Q?J=C3=BCrgen?= <j@example.org>
            To: anna@example.org
            Subject: =?UTF-8?B?R3LDvMOfZQ==?=
            Date: Tue, 17 Dec 2024 10:00:00 +0100
            MIME-Version: 1.0
            Content-Type: multipart/mixed; boundary="XYZ"

            --XYZ
            Content-Type: text/plain; charset=utf-8
            Content-Transfer-Encoding: quoted-printable

            Hallo, sch=C3=B6ne Gr=C3=BC=C3=9Fe!
            --XYZ
            Content-Type: application/pdf; name="Rechnung.pdf"
            Content-Disposition: attachment; filename="Rechnung.pdf"
            Content-Transfer-Encoding: base64

            JVBERi0xLjQ=
            --XYZ--
        """.trimIndent().replace("\n", "\r\n")
        val m = Eml.parse(mail.toByteArray())
        assertEquals("Grüße", m.subject)
        assertEquals("Jürgen <j@example.org>", m.from)
        assertEquals("Hallo, schöne Grüße!", m.text?.trim())
        assertEquals(1, m.attachments.size)
        assertEquals("Rechnung.pdf", m.attachments[0].name)
        assertEquals("%PDF-1.4", String(m.attachments[0].bytes))
    }

    @Test fun gpxDistanceAndClimb() {
        val gpx = """<?xml version="1.0"?><gpx version="1.1" xmlns="http://www.topografix.com/GPX/1/1"><trk><name>Runde</name><trkseg>
            <trkpt lat="50.0" lon="7.0"><ele>100</ele><time>2024-05-01T10:00:00Z</time></trkpt>
            <trkpt lat="50.01" lon="7.0"><ele>150</ele><time>2024-05-01T10:10:00Z</time></trkpt>
            </trkseg></trk></gpx>""".toByteArray()
        val t = Geo.gpx(gpx, "x")
        assertEquals("Runde", t.name)
        assertEquals(1112.0, t.distance, 5.0)
        assertEquals(50.0, t.climb.first, 0.1)
        assertEquals(600_000L, t.durationMs)
    }

    @Test fun kmlLineString() {
        val kml = """<kml xmlns="http://www.opengis.net/kml/2.2"><Document><name>Weg</name><Placemark><LineString><coordinates>
            7.0,50.0,100 7.0,50.01,110</coordinates></LineString></Placemark></Document></kml>""".toByteArray()
        val t = Geo.kml(kml, "x")
        assertEquals("Weg", t.name)
        assertEquals(2, t.points.size)
        assertEquals(50.01, t.points[1].lat, 1e-9)
    }

    @Test fun rtfToHtml() {
        val html = Rtf.toHtml("{\\rtf1\\ansi\\ansicpg1252{\\fonttbl{\\f0 Arial;}}\\f0 Hallo {\\b fett} \\'fcber\\par Zweite \\u8364? Zeile\\par}".toByteArray(Charsets.ISO_8859_1))
        assertTrue(html, html.contains("Hallo <b>fett</b> über"))
        assertTrue(html, html.contains("Zweite € Zeile"))
        assertTrue(html, !html.contains("Arial"))
    }

    @Test fun fb2Chapters() {
        val fb2 = """<?xml version="1.0" encoding="utf-8"?>
            <FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:l="http://www.w3.org/1999/xlink">
            <description><title-info><author><first-name>Anna</first-name><last-name>Autor</last-name></author><book-title>Mein Buch</book-title></title-info></description>
            <body><section><title><p>Erstes Kapitel</p></title><p>Text <emphasis>eins</emphasis><a l:href="#n1">1</a></p></section>
            <section><title><p>Zweites</p></title><p>Text zwei</p></section></body>
            <body name="notes"><section id="n1"><p>Anmerkung</p></section></body></FictionBook>""".toByteArray()
        val b = Fb2.parse(fb2, "x")
        assertEquals("Mein Buch", b.title)
        assertEquals("Anna Autor", b.author)
        assertEquals(listOf("Erstes Kapitel", "Zweites", "Anmerkungen"), b.chapters.map { it.title })
        val ch0 = String(b.resource(b.chapters[0].path)!!)
        assertTrue(ch0, ch0.contains("<em>eins</em>") && ch0.contains("href=\"ch2.html#n1\""))
    }

    @Test fun textBookFindsChapters() {
        val parts = TextBook.split("Vorwort\n\nKapitel 1\n\n" + "Text. ".repeat(500) + "\n\nKapitel 2\n\nMehr Text.")
        assertTrue(parts.size >= 2)
        assertEquals("Kapitel 2", parts.last().first)
    }

    @Test fun markdownHeadingsGetIds() {
        val h = Markdown.toHtml("# Titel\n\nText mit **fett**\n\n| a | b |\n|---|---|\n| 1 | 2 |\n\n<script>x</script>")
        assertTrue(h, h.contains("<h1 id=\"md0\">Titel</h1>"))
        assertTrue(h, h.contains("<table>"))
        assertTrue(h, !h.contains("<script>"))
    }

    @Test fun pathsAndNaturalOrder() {
        assertEquals("OEBPS/img/a.jpg", resolvePath("OEBPS/text/ch1.xhtml", "../img/a.jpg"))
        assertEquals("OEBPS/text/ch2.xhtml", resolvePath("OEBPS/text/ch1.xhtml", "ch2.xhtml#x"))
        assertEquals(listOf("Seite 2.jpg", "Seite 10.jpg", "seite 11.jpg"), listOf("Seite 10.jpg", "seite 11.jpg", "Seite 2.jpg").sortedWith(naturalOrder))
    }

    @Test fun stlAsciiAndObj() {
        val stl = "solid t\nfacet normal 0 0 1\nouter loop\nvertex 0 0 0\nvertex 1 0 0\nvertex 0 1 0\nendloop\nendfacet\nendsolid t"
        assertEquals(1, Models.stl(stl.toByteArray(), "t").count)
        val obj = "v 0 0 0\nv 1 0 0\nv 1 1 0\nv 0 1 0\nf 1 2 3 4\n"
        assertEquals(2, Models.obj(obj, "q").count)
    }
}
