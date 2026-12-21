package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class NameSearchTest {
    @Test fun plainWordAnywhere() {
        val m = NameSearch.matcher("rechnung")
        assertTrue(m("Rechnung_Strom.pdf"))
        assertTrue(m("alte_RECHNUNG.jpg"))
        assertFalse(m("Brief.pdf"))
        assertTrue(NameSearch.matcher("  ")("egal.txt"))
    }

    @Test fun wildcards() {
        val pdf = NameSearch.matcher("*.pdf")
        assertTrue(pdf("Rechnung.PDF"))
        assertFalse(pdf("Rechnung.pdf.txt"))
        val q = NameSearch.matcher("IMG_2024??.jpg")
        assertTrue(q("IMG_202405.jpg"))
        assertFalse(q("IMG_2024051.jpg"))
        // regex characters in the name are plain letters
        assertTrue(NameSearch.matcher("a+b (1)*")("a+b (1) Kopie.txt"))
        assertFalse(NameSearch.matcher("a.c*")("abc.txt"))
    }

    @Test fun sizes() {
        assertTrue(NameSearch.sizeOk("Leer", 0))
        assertTrue(NameSearch.sizeOk("Unter 1 MB", 999_999))
        assertTrue(NameSearch.sizeOk("1 bis 10 MB", 5_000_000))
        assertFalse(NameSearch.sizeOk("Über 100 MB", 100_000_000))
        assertTrue(NameSearch.sizeOk("Über 1 GB", 2_000_000_000))
        assertTrue(NameSearch.sizeOk("Alle", 123))
    }

    @Test fun dates() {
        val z = ZoneOffset.UTC
        val now = LocalDateTime.of(2026, 12, 21, 10, 0).toInstant(z).toEpochMilli()
        val day = 86_400_000L
        assertTrue(NameSearch.dateOk("Heute", now - 3_600_000, now, z))
        assertFalse(NameSearch.dateOk("Heute", now - day, now, z))
        assertTrue(NameSearch.dateOk("Letzte 7 Tage", now - 6 * day, now, z))
        assertFalse(NameSearch.dateOk("Letzte 7 Tage", now - 8 * day, now, z))
        assertTrue(NameSearch.dateOk("Dieses Jahr", LocalDateTime.of(2026, 1, 1, 0, 1).toInstant(z).toEpochMilli(), now, z))
        assertTrue(NameSearch.dateOk("Älter als 1 Jahr", now - 400 * day, now, z))
    }

    @Test fun relPath() {
        assertEquals("Documents › 2025 › Telefon", NameSearch.relPath("/storage/emulated/0", "/storage/emulated/0/Documents/2025/Telefon"))
        assertEquals("", NameSearch.relPath("/storage/emulated/0/", "/storage/emulated/0"))
    }
}
