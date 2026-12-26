package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FreeNameTest {
    @Test fun numberGoesEndingStays() {
        assertEquals("AudioVoice.apk", FreeName.plain("AudioVoice (2).apk"))
        assertEquals("Rechnung.pdf", FreeName.plain("Rechnung(1).pdf"))
        assertEquals("Fotos.tar.gz", FreeName.plain("Fotos (3).tar.gz"))
        listOf("AudioVoice.apk", "Bericht (2025).pdf", "(1).pdf", "Notiz (2)", "Film (1).mp4.crdownload", "Film (1).part", "Teil (2) Ende.pdf")
            .forEach { assertNull(it, FreeName.plain(it)) }
    }

    @Test fun onlyFreeNamesAreOffered() {
        assertEquals(listOf("AudioVoice (2).apk" to "AudioVoice.apk"), FreeName.offers(listOf("AudioVoice (2).apk", "apps.zip")))
        assertEquals(emptyList<Pair<String, String>>(), FreeName.offers(listOf("AudioVoice (2).apk", "audiovoice.apk")))
        assertEquals(emptyList<Pair<String, String>>(), FreeName.offers(listOf("Bild (1).jpg", "Bild (2).jpg")))
    }

    @Test fun disguisedNamesDifferAndComeBack() {
        val n = TrashIndex.disguise("AudioVoice.apk", 1_798_000_000_000L)
        assertTrue(n != "AudioVoice.apk" && n.endsWith("AudioVoice.apk") && TrashIndex.isDisguised(n))
        assertEquals("AudioVoice.apk", TrashIndex.realName(n))
        assertFalse(TrashIndex.isDisguised("AudioVoice.apk"))
        assertFalse(TrashIndex.isDisguised("~\$Brief.docx"))
        assertEquals("AudioVoice.apk", TrashItem(File("/t"), n, "", 0).title)
        assertEquals("Alt.apk", TrashItem(File("/t"), n, "/d/Alt.apk", 0).title)
    }

    @Test fun longNamesStillFit() {
        val long = "ü😀".repeat(42) + ".pdf" // 256 bytes
        val n = TrashIndex.disguise(long, Long.MAX_VALUE)
        assertTrue(n.toByteArray().size <= 255)
        assertTrue(n.endsWith(".pdf"))
        assertFalse(n.contains('\uFFFD') || Regex("[\\uD800-\\uDBFF](?![\\uDC00-\\uDFFF])").containsMatchIn(n))
    }

    @Test fun oldPathsOfAMovedFolder() {
        val d = java.nio.file.Files.createTempDirectory("fi").toFile()
        val now = File(d, "~x~Ordner").apply { mkdirs() }
        File(now, "a.apk").writeText("1")
        assertEquals(setOf("/s/Ordner", "/s/Ordner/a.apk"), FileIndex.pathsBefore(now, "/s/Ordner").toSet())
        d.deleteRecursively()
    }
}
