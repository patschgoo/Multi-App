package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PathMapTest {
    @Test fun fileAndFolder() {
        val m = PathMap(mapOf("/s/A" to "/s/B", "/s/x.epub" to "/s/y.epub"))
        assertEquals("/s/B/1/buch.epub", m("/s/A/1/buch.epub"))
        assertEquals("/s/B", m("/s/A"))
        assertEquals("/s/y.epub", m("/s/x.epub"))
        assertEquals("/s/AB/1.mp3", m("/s/AB/1.mp3"))
        assertFalse(m.touches("/s/x.epub.bak"))
    }

    @Test fun longestFolderWins() {
        val m = PathMap(mapOf("/s/A" to "/s/B", "/s/A/in" to "/t/in2"))
        assertEquals("/t/in2/a", m("/s/A/in/a"))
        assertEquals("/s/B/b", m("/s/A/b"))
    }

    @Test fun keysMovedEntryWins() {
        val m = PathMap(mapOf("/a" to "/b"))
        assertEquals(mapOf("/b" to 1, "/c" to 3), m.keys(mapOf("/a" to 1, "/b" to 2, "/c" to 3)))
        assertEquals(setOf("/b"), m.set(setOf("/a", "/b")))
        assertTrue(PathMap(mapOf("/a" to "/a")).isEmpty())
    }
}
