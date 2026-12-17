package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SafeNameTest {
    @Test fun pathPartsAreDropped() {
        assertEquals("data.json", SafeName.of("../../files/data.json"))
        assertEquals("lock.xml", SafeName.of("..\\..\\shared_prefs\\lock.xml"))
        assertEquals("Urlaub 2025.zip", SafeName.of("Urlaub 2025.zip"))
    }

    @Test fun dotsAndEmptyNamesGetTheFallback() {
        assertEquals("Datei", SafeName.of(".."))
        assertEquals("Datei", SafeName.of("."))
        assertEquals("archiv.zip", SafeName.of("", "archiv.zip"))
        assertEquals("archiv.zip", SafeName.of(null, "archiv.zip"))
        assertEquals("Datei", SafeName.of("a/.."))
    }

    @Test fun oddCharactersAreReplaced() {
        assertEquals("a_b_.txt", SafeName.of("a:b?.txt"))
    }

    @Test fun insideChecksTheRealPath() {
        val dir = File(System.getProperty("java.io.tmpdir"), "safename-test").apply { mkdirs() }
        assertTrue(SafeName.inside(dir, File(dir, "Android/obb/pkg/main.obb")))
        assertFalse(SafeName.inside(dir, File(dir, "Android/obb/../../../x.jpg")))
        assertFalse(SafeName.inside(dir, dir))
    }
}
