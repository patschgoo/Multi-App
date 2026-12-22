package com.multiapp.data

import com.multiapp.data.net.Opds
import com.multiapp.data.net.XmlRead
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class OpdsTest {
    private val nav = """<?xml version="1.0" encoding="UTF-8"?><feed xmlns="http://www.w3.org/2005/Atom"><title>Komga OPDS catalog</title>
        <link type="application/opensearchdescription+xml" rel="search" href="/opds/v1.2/search"/>
        <entry><title>Alle Serien</title><id>allSeries</id><content type="text">Browse by series</content>
        <link type="application/atom+xml;profile=opds-catalog;kind=navigation" rel="subsection" href="/opds/v1.2/series"/></entry></feed>"""

    private val books = """<?xml version="1.0"?><feed xmlns="http://www.w3.org/2005/Atom" xmlns:dc="http://purl.org/dc/terms/"><title>Neu &amp; gut</title>
        <link rel="next" type="application/atom+xml" href="?page=2"/>
        <entry><title>Band 1</title><id>b1</id><author><name>A. Autor</name></author><author><name>B. Zeichner</name></author><summary>&lt;p&gt;Ein &amp;amp; Zwei&lt;/p&gt;</summary>
          <link type="image/jpeg" rel="http://opds-spec.org/image/thumbnail" href="/books/1/thumb"/>
          <link type="application/x-mobipocket-ebook" rel="http://opds-spec.org/acquisition" href="/get/mobi/1"/>
          <link type="application/pdf" rel="http://opds-spec.org/acquisition" href="/get/pdf/1"/>
          <link type="application/epub+zip" rel="http://opds-spec.org/acquisition/open-access" length="1234" href="/get/epub/1 a"/></entry>
        <entry><title>Nur Kindle</title><id>b2</id><link type="application/x-mobipocket-ebook" rel="http://opds-spec.org/acquisition" href="/get/mobi/2"/></entry>
        <entry><title>Comic</title><id>b3</id><link type="application/octet-stream" rel="http://opds-spec.org/acquisition" href="/f/Comic%203.cbz?x=1"/></entry></feed>"""

    @Test fun foldersAndSearch() {
        val p = Opds.parse(nav.toByteArray(), "https://heim.example/opds/v1.2/catalog")
        assertEquals("https://heim.example/opds/v1.2/series", p.entries.single().href)
        assertTrue(!p.entries.single().isBook)
        assertEquals("https://heim.example/opds/v1.2/search", p.search)
        val d = """<OpenSearchDescription xmlns="http://a9.com/-/spec/opensearch/1.1/"><Url type="text/html" template="/x"/><Url type="application/atom+xml" template="/opds/v1.2/series?search={searchTerms}&amp;n={count?}"/></OpenSearchDescription>"""
        assertEquals("https://heim.example/opds/v1.2/series?search=zwei%20%26&n=", Opds.searchUrl(p.search!!, d.toByteArray(), p.search!!, "zwei &"))
        assertNull(Opds.searchUrl("https://x/y", null, "https://x", "a"))
    }

    @Test fun booksInTheBestForm() {
        val p = Opds.parse(books.toByteArray(), "http://192.168.1.5:8080/opds/new?page=1")
        assertEquals("Neu & gut", p.title); assertEquals("http://192.168.1.5:8080/opds/new?page=2", p.next)
        assertEquals(listOf("Band 1", "Comic"), p.entries.map { it.title })
        val b = p.entries[0]
        assertEquals("epub", b.ext); assertEquals("http://192.168.1.5:8080/get/epub/1%20a", b.file); assertEquals(1234L, b.size)
        assertEquals("A. Autor, B. Zeichner", b.author); assertEquals("Ein & Zwei", b.text); assertEquals("http://192.168.1.5:8080/books/1/thumb", b.cover)
        assertEquals("cbz", p.entries[1].ext)
    }

    @Test fun addresses() {
        assertEquals("http://192.168.1.5:25600/opds/v1.2/catalog", Opds.start(Opds.Kind.KOMGA, "192.168.1.5:25600/"))
        assertEquals("https://buch.example/opds", Opds.start(Opds.Kind.CALIBRE, "buch.example"))
        assertEquals("https://k.example/api/opds/abc", Opds.start(Opds.Kind.KAVITA, "https://k.example/api/opds/abc"))
    }

    @Test fun digestFromTheStandard() {
        // example of RFC 2617, 3.5
        val h = "Digest realm=\"testrealm@host.com\", qop=\"auth,auth-int\", nonce=\"dcd98b7102dd2f0e8b11d0f600bfb0c093\", opaque=\"5ccc069c403ebaf9f0171e9517f40e41\""
        val a = Opds.digest(h, "Mufasa", "Circle Of Life", "GET", "/dir/index.html", "0a4f113b")!!
        assertTrue(a.contains("response=\"6629fae49393a05397450978507c4ef1\""))
    }

    @Test fun nothingStrangeIsRead() {
        assertThrows(java.io.IOException::class.java) { XmlRead.parse("<!DOCTYPE a [<!ENTITY x \"y\">]><a>&x;</a>".toByteArray()) }
        assertThrows(java.io.IOException::class.java) { Opds.parse("<html><body/></html>".toByteArray(), "https://x") }
        assertEquals(3, XmlRead.parse(("<r>" + "<item/>".repeat(9) + "</r>").toByteArray(), keep = 3).kids.size)
    }
}
