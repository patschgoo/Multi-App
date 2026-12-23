package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Search by file ending and the chat apps' folders. */
class EndingsTest {
    @Test fun typedEndings() {
        assertEquals(".jar", Endings.typed(".jar"))
        assertEquals(".jar", Endings.typed(" *.JAR "))
        assertNull(Endings.typed("jar"))
        assertNull(Endings.typed("server.jar"))
        assertNull(Endings.typed("."))
        assertNull(Endings.typed(".tar.gz"))
    }

    @Test fun fieldTakesAllSpellings() {
        listOf("jar", ".jar", "*.jar", " Jar ").forEach { assertEquals(".jar", Endings.fromField(it)) }
        assertNull(Endings.fromField(""))
        assertNull(Endings.fromField("mein jar"))
    }

    @Test fun endingOfAName() {
        assertEquals(".jar", Endings.of("b1.7.3.jar"))
        assertEquals(".7z", Endings.of("Sicherung.7Z"))
        assertNull(Endings.of("Foto.2024"))
        assertNull(Endings.of("LIESMICH"))
        assertNull(Endings.of(".nomedia"))
        assertNull(Endings.of("a.b c"))
    }

    @Test fun countsMostFirst() {
        assertEquals(listOf(".jar" to 2, ".apk" to 1, ".pdf" to 1),
            Endings.count(listOf("/x/a.jar", "/x/b.JAR", "/x.y/ohne", "c.pdf", "d.apk")))
    }

    @Test fun foldersLeftOut() {
        assertTrue(ChatFiles.skip("Databases")); assertTrue(ChatFiles.skip(".Statuses")); assertFalse(ChatFiles.skip("Sent"))
        assertTrue(ChatFiles.mediaOnly("WhatsApp Images")); assertTrue(ChatFiles.mediaOnly("WhatsApp Business Video"))
        assertFalse(ChatFiles.mediaOnly("WhatsApp Documents"))
        assertTrue(PhoneFiles.skipDir("/storage/emulated/0/Android/data", "data"))
        assertFalse(PhoneFiles.skipDir("/storage/emulated/0/Android/media", "media"))
        assertTrue(PhoneFiles.skipDir("/storage/emulated/0/.Papierkorb-MultiApp", ".Papierkorb-MultiApp"))
    }

    @Test fun chatOrigin() {
        val wa = "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media"
        assertEquals("WhatsApp · Gesendet", ChatFiles.origin("$wa/WhatsApp Documents/Sent/server.jar"))
        assertEquals("WhatsApp", ChatFiles.origin("$wa/WhatsApp Documents/server.jar"))
        assertEquals("WhatsApp Business", ChatFiles.origin("/storage/emulated/0/Android/media/com.whatsapp.w4b/WhatsApp Business/Media/x.pdf"))
        assertEquals("WhatsApp", ChatFiles.origin("/storage/emulated/0/WhatsApp/Media/WhatsApp Documents/x.pdf"))
        assertNull(ChatFiles.origin("/storage/emulated/0/Download/server.jar"))
        assertNull(ChatFiles.origin("/storage/emulated/0/Android/media/com.beispiel/x.jar"))
    }
}
