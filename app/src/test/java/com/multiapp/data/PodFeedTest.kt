package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class PodFeedTest {
    private val rss = """<?xml version="1.0" encoding="UTF-8"?><rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd" xmlns:content="http://purl.org/rss/1.0/modules/content/">
      <channel><title>Geschichten &amp; mehr</title><itunes:author>Zwei Leute</itunes:author><itunes:image href="https://bild.example/a.jpg"/><image><url>https://bild.example/klein.jpg</url></image>
      <item><title>Alt</title><guid>g1</guid><pubDate>Wed, 02 Dec 2026 05:00:00 GMT</pubDate><itunes:duration>3123</itunes:duration><enclosure url="https://x.example/1.mp3?a=1" type="audio/mpeg" length="100"/></item>
      <item><title>Neu</title><itunes:title>Neu</itunes:title><pubDate>Mon, 21 Dec 2026 06:00:00 +0100</pubDate><itunes:duration>1:24:10</itunes:duration><content:encoded><![CDATA[<p>Eins<br>Zwei</p>]]></content:encoded><enclosure url="/2.m4a" type="audio/x-m4a"/></item>
      <item><title>Film</title><guid>g3</guid><enclosure url="https://x.example/3.mp4" type="video/mp4"/></item>
      <item><title>Nur Text</title></item></channel></rss>"""

    @Test fun feed() {
        val f = PodFeed.parse(rss.toByteArray(), "https://x.example/feed.xml")
        assertEquals("Geschichten & mehr", f.title); assertEquals("Zwei Leute", f.author); assertEquals("https://bild.example/a.jpg", f.image)
        assertEquals(listOf("Neu", "Alt"), f.eps.map { it.title })
        assertEquals("https://x.example/2.m4a", f.eps[0].url); assertEquals("https://x.example/2.m4a", f.eps[0].guid); assertEquals(5050, f.eps[0].seconds)
        assertEquals("Eins\nZwei", f.eps[0].text); assertEquals(3123, f.eps[1].seconds); assertEquals("mp3", f.eps[1].ext)
    }

    @Test fun dates() {
        fun ms(s: String) = Instant.parse(s).toEpochMilli()
        assertEquals(ms("2026-12-21T05:00:00Z"), PodFeed.date("Mon, 21 Dec 2026 06:00:00 +0100"))
        assertEquals(ms("2026-12-01T10:05:00Z"), PodFeed.date("Tue, 1 Dec 2026 05:05 EST"))
        assertEquals(ms("2026-12-01T10:05:00Z"), PodFeed.date("2026-12-01T11:05:00+01:00"))
        assertEquals(0L, PodFeed.date("gestern"))
        assertEquals(0, PodFeed.seconds("lang")); assertEquals(62, PodFeed.seconds("1:02"))
        assertNull(PodFeed.extOf("video/mp4", "https://x/a.mp4"))
    }

    @Test fun loadsNewAndDropsOld() {
        val day = 86_400_000L; val now = 100 * day
        fun ep(g: String, d: Long) = PodFeed.Ep(g, g, "u$g", d * day, 0, "", 0, "mp3")
        val eps = listOf(ep("e", 99), ep("d", 97), ep("c", 80), ep("b", 60), ep("a", 50))
        val p = PodFeed.plan(eps, on = mapOf("d" to 97 * day, "b" to 60 * day, "a" to 50 * day), heard = mapOf("d" to 98 * day), kept = setOf("a"), gone = emptySet(), auto = 3, heardDays = 1, oldDays = 30, since = 90 * day, now = now)
        assertEquals(listOf("e"), p.load.map { it.guid }); assertEquals(listOf("d", "b"), p.drop.map { it.guid })
        // just subscribed: only the newest one, however old; nothing the person deleted comes back
        assertEquals(listOf("e"), PodFeed.plan(eps, emptyMap(), emptyMap(), emptySet(), emptySet(), 3, 1, 30, now, now).load.map { it.guid })
        assertEquals(emptyList<String>(), PodFeed.plan(eps, emptyMap(), emptyMap(), emptySet(), setOf("e"), 3, 1, 30, now, now).load.map { it.guid })
        assertEquals(emptyList<String>(), PodFeed.plan(eps, mapOf("d" to 0L), mapOf("d" to 0L), emptySet(), emptySet(), 0, -1, 0, 0, now).drop.map { it.guid })
    }

    /** A half-loaded episode only goes on when the server says it is still the same file. */
    @Test fun goesOnOnlyWithTheSameFile() {
        assertEquals("\"abc\"", PodFeed.sameMark("\"abc\"", "Mon, 04 Jan 2027 10:00:00 GMT"))
        assertEquals("Mon, 04 Jan 2027 10:00:00 GMT", PodFeed.sameMark("W/\"abc\"", "Mon, 04 Jan 2027 10:00:00 GMT"))
        assertEquals("", PodFeed.sameMark(null, null))
        assertEquals(100L, PodFeed.rangeStart("bytes 100-999/1000")); assertEquals(-1L, PodFeed.rangeStart(null)); assertEquals(-1L, PodFeed.rangeStart("bytes */1000"))
    }
}
