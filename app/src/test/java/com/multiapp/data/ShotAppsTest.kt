package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShotAppsTest {
    @Test fun appFromName() {
        assertEquals("Chrome", ShotApps.of("Screenshot_20261219_132301_Chrome.png"))
        assertEquals("WhatsApp", ShotApps.of("Screenshot_20261219-132301_com.whatsapp.jpg"))
        assertEquals("Multi-App", ShotApps.of("Screenshot_20261218_201455_Multi-App.png"))
        assertEquals("Instagram", ShotApps.of("Screenshot_20261218-201455_com.instagram.android.jpg"))
        assertEquals("Reddit", ShotApps.of("Screenshot_20261218-201455_com.reddit.frontpage.jpg"))
        assertNull(ShotApps.of("Screenshot_20261219-132301.png"))
        assertNull(ShotApps.of("IMG_20261219_101233.jpg"))
    }

    @Test fun otherBrands() {
        // Xiaomi
        assertEquals("WhatsApp", ShotApps.of("Screenshot_2026-12-19-18-48-12-345_com.whatsapp.jpg"))
        // OnePlus / Oppo / realme: a code, matched against the installed apps
        val code = ShotApps.md5("com.whatsapp")
        assertEquals(code, ShotApps.key("Screenshot_2026-12-19-18-48-12-34_$code.jpg"))
        assertTrue(ShotApps.isCode(code))
        assertNull(ShotApps.of("Screenshot_2026-12-19-18-48-12-34_$code.jpg"))
        // with milliseconds glued to the time, and copies
        assertEquals("Chrome", ShotApps.of("Screenshot_20261219_132301123_Chrome.jpg"))
        assertEquals("Chrome", ShotApps.of("Screenshot_20261219_132301_Chrome (1).jpg"))
        assertNull(ShotApps.key("Screenshot_2026-12-19-18-48-12.png"))
    }

    @Test fun md5() {
        assertEquals("6012fa4d4ddec268fc5c7112cbb265e7", ShotApps.md5("com.whatsapp"))
    }

    @Test fun kinds() {
        assertTrue("Chat" in ShotApps.kinds("", "WhatsApp", false))
        assertTrue("Webseite" in ShotApps.kinds("Suche auf www.example.de", null, false))
        assertTrue("Beleg" in ShotApps.kinds("Gesamt 12,99 €", null, false))
        assertTrue("QR-Code" in ShotApps.kinds("", null, true))
        assertTrue("Karte" in ShotApps.kinds("Route 12 km 18 min", null, false))
        assertTrue("Fotos" in ShotApps.kinds("", null, false))
    }
}
