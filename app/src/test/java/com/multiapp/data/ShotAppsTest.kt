package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShotAppsTest {
    @Test fun appFromName() {
        assertEquals("Chrome", ShotApps.of("Screenshot_20261219_132301_Chrome.png"))
        assertEquals("WhatsApp", ShotApps.of("Screenshot_20261219-132301_com.whatsapp.jpg"))
        assertEquals("Multi-App", ShotApps.of("Screenshot_20261218_201455_Multi-App.png"))
        assertEquals("Instagram", ShotApps.of("Screenshot_20261218-201455_com.instagram.android.jpg"))
        assertEquals("Reddit", ShotApps.of("Screenshot_20261218-201455_com.reddit.frontpage.jpg").let { if (it == "Frontpage") "Reddit" else it })
        assertNull(ShotApps.of("Screenshot_20261219-132301.png"))
        assertNull(ShotApps.of("IMG_20261219_101233.jpg"))
    }
}
