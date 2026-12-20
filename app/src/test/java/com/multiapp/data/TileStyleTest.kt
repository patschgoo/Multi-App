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

    @Test fun changeMarksOwnAndResetGoesBack() {
        val s = TileStyle.preset("Luftig").change { copy(live = LiveContent.TWO) }
        assertTrue(s.own)
        assertEquals("Luftig", s.preset)
        assertEquals("Eigene (Luftig)", s.shownName)
        assertEquals(TileStyle.preset("Luftig"), s.reset())
        assertFalse(s.reset().own)
    }

    @Test fun jsonRoundTrip() {
        val own = TileStyle.preset("Bunt").change { copy(spacing = TileSpacing.AIRY, start = StartArrangement.D) }
        assertEquals(own, TileStyle.from(own.toJson()))
        TileStyle.PRESETS.forEach { assertEquals(it, TileStyle.from(it.toJson())) }
        assertEquals(TileStyle(), TileStyle.from(null))
        // unknown values fall back to the preset's
        val o = own.toJson().put("shape", "WAVY")
        assertEquals(TileShape.HEADER, TileStyle.from(o).shape)
    }

    @Test fun spacingCorners() {
        assertEquals(22, TileSpacing.COMPACT.corner(22))
        assertEquals(13, TileSpacing.TIGHT.corner(22))
        assertEquals(26, TileSpacing.AIRY.corner(22))
    }
}
