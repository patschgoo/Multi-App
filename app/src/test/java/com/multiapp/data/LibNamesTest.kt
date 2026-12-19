package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibNamesTest {
    @Test fun cleansSiteAndHash() {
        assertEquals("Chapter 87", LibNames.clean("www.mangagoku.com_Chapter 87_f05a2b.cbz"))
        assertEquals("Chapter 11-1", LibNames.clean("Chapter 11-1_79b7c6.cbz"))
        assertEquals("Der Schwarm", LibNames.clean("Der Schwarm.epub"))
    }

    @Test fun chapterNumbers() {
        assertEquals(87.0, LibNames.chapterNo("www.mangagoku.com_Chapter 87_f05a2b.cbz")!!, 0.0)
        assertEquals(11.1, LibNames.chapterNo("Chapter 11-1_79b7c6.cbz")!!, 1e-9)
        assertEquals(142.0, LibNames.chapterNo("www.mangagoku.com_Chapter 142_3807e9.cbz")!!, 0.0)
        assertEquals(12.0, LibNames.chapterNo("One Piece - Kap. 012.cbr")!!, 0.0)
        assertEquals(5.0, LibNames.chapterNo("Solo Leveling 5.cbz")!!, 0.0)
        assertNull(LibNames.chapterNo("Qualityland.epub"))
    }

    @Test fun seriesFromName() {
        assertNull(LibNames.seriesFromName("www.mangagoku.com_Chapter 87_f05a2b.cbz"))
        assertEquals("One Piece", LibNames.seriesFromName("One Piece - Chapter 12.cbz"))
        assertEquals("Solo Leveling", LibNames.seriesFromName("Solo Leveling 5.cbz"))
        assertEquals("Berserk", LibNames.seriesFromName("Berserk_Vol.03.cbr"))
    }

    @Test fun genericFolders() {
        assertTrue(LibNames.isGenericFolder("Download"))
        assertTrue(LibNames.isGenericFolder("0"))
        assertTrue(LibNames.isGenericFolder("1A2B-3C4D"))
        assertEquals(false, LibNames.isGenericFolder("Zeikin de Katta Hon"))
    }

    @Test fun keysMatch() {
        assertEquals(LibNames.key("The Joseon Prince"), LibNames.key(" the joseon  prince"))
    }

    @Test fun comicInfo() {
        val i = LibNames.comicInfo("""<?xml version="1.0"?><ComicInfo><Title>Der Hafen</Title><Series>The Joseon Prince Went to America</Series><Number>87</Number><Volume>9</Volume><Writer>A &amp; B</Writer></ComicInfo>""")
        assertEquals("The Joseon Prince Went to America", i.series)
        assertEquals(87.0, i.number!!, 0.0)
        assertEquals("Der Hafen", i.title)
        assertEquals(9, i.volume)
        assertEquals("A & B", i.author)
    }

    @Test fun epubSeries() {
        val calibre = """<package><metadata><dc:title>Band Zwei</dc:title><dc:creator>X</dc:creator><meta name="calibre:series" content="Die Reihe"/><meta name="calibre:series_index" content="2.0"/></metadata></package>"""
        LibNames.epubInfo(calibre).let { assertEquals("Die Reihe", it.series); assertEquals(2.0, it.number!!, 0.0); assertEquals("Band Zwei", it.title) }
        val epub3 = """<metadata><dc:title>T</dc:title><meta property="belongs-to-collection" id="c01">Saga</meta><meta refines="#c01" property="group-position">3</meta></metadata>"""
        LibNames.epubInfo(epub3).let { assertEquals("Saga", it.series); assertEquals(3.0, it.number!!, 0.0) }
    }

    @Test fun fb2Series() {
        val x = """<FictionBook><description><title-info><author><first-name>Lew</first-name><last-name>Tolstoi</last-name></author><book-title>Krieg</book-title><sequence name="Romane" number="4"/></title-info></description></FictionBook>"""
        LibNames.fb2Info(x).let { assertEquals("Romane", it.series); assertEquals(4.0, it.number!!, 0.0); assertEquals("Krieg", it.title); assertEquals("Lew Tolstoi", it.author) }
    }

    @Test fun fmt() {
        assertEquals("87", LibNames.fmt(87.0))
        assertEquals("11.1", LibNames.fmt(11.1))
    }
}
