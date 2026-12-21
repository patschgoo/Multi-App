package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TileStyleTest {
    @Test fun tenPresetsRuhigIsDefault() {
        assertEquals(listOf("Ruhig", "Bunt", "Kompakt", "Klassisch", "Dunkel", "Luftig", "Akzent", "Live", "Leicht", "Raster"),
            TileStyle.PRESETS.map { it.preset })
        assertEquals(TileStyle(), TileStyle.preset("Ruhig"))
        assertEquals(StartArrangement.B, TileStyle().start)
        assertEquals(SwitcherArrangement.C_DARK, TileStyle().switcher)
        assertEquals(AlbumsArrangement.TODAY, TileStyle().albums)
        assertEquals(TileStyle.PRESETS.size, TileStyle.SUBTITLES.size)
    }

    @Test fun lookAndLayoutAreSeparate() {
        val leicht = TileStyle.preset("Leicht")
        val bunt = TileStyle.preset("Bunt")
        // „Nur Aussehen“: the look of Bunt, the page layouts of Leicht
        val onlyLook = bunt.withLayout(leicht)
        assertTrue(onlyLook.sameLook(bunt))
        assertTrue(onlyLook.sameLayout(leicht))
        assertFalse(onlyLook.sameLayout(bunt))
        assertEquals(StartArrangement.C, onlyLook.start)
        assertEquals(TileShape.HEADER, onlyLook.shape)
    }

    @Test fun ownStyleName() {
        val s = TileStyle.preset("Luftig").copy(own = true, name = "Mein Abend", live = LiveContent.TWO)
        assertEquals("Mein Abend", s.shownName)
        assertEquals("Luftig", TileStyle.preset("Luftig").shownName)
    }

    @Test fun jsonRoundTrip() {
        val own = TileStyle.preset("Bunt").copy(own = true, name = "Eigene 1", spacing = TileSpacing.AIRY, start = StartArrangement.D)
        assertEquals(own, TileStyle.from(own.toJson()))
        TileStyle.PRESETS.forEach { assertEquals(it, TileStyle.from(it.toJson())) }
        assertEquals(TileStyle(), TileStyle.from(null))
        // unknown values fall back to the preset's
        val o = own.toJson().put("shape", "WAVY")
        assertEquals(TileShape.HEADER, TileStyle.from(o).shape)
        // a preset used with other page layouts keeps them
        val mixed = TileStyle.preset("Bunt").withLayout(TileStyle.preset("Leicht"))
        assertEquals(mixed, TileStyle.from(mixed.toJson()))
        // saved before own styles had names
        val old = org.json.JSONObject().put("preset", "Dunkel").put("own", true).put("symbol", "CIRCLE")
        assertEquals("Eigene", TileStyle.from(old).shownName)
        assertEquals(SymbolStyle.CIRCLE, TileStyle.from(old).symbol)
        // an unchanged preset from before keeps following the preset
        assertEquals(TileStyle.preset("Raster"), TileStyle.from(org.json.JSONObject().put("preset", "Raster").put("own", false)))
    }

    @Test fun spacingCorners() {
        assertEquals(22, TileSpacing.COMPACT.corner(22))
        assertEquals(13, TileSpacing.TIGHT.corner(22))
        assertEquals(26, TileSpacing.AIRY.corner(22))
    }
}
