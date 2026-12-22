package com.multiapp.data

import com.multiapp.ui.Mod
import com.multiapp.ui.Nav
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AreaWinTest {
    private fun window(m: Mod, left: () -> Unit = {}) = Nav().apply { base = m; current = m; leave = left }

    @Test fun backOnTheFirstPageLeaves() {
        var left = 0
        val n = window(Mod.GALERIE) { left++ }
        assertTrue(n.atBase)
        n.back()
        assertEquals(1, left); assertEquals(Mod.GALERIE, n.current)
    }

    @Test fun afterChangingTheAreaBackReturnsFirst() {
        var left = 0
        val n = window(Mod.GALERIE) { left++ }
        n.open(Mod.NOTIZEN); n.open(Mod.UHR)
        assertFalse(n.atBase)
        n.back()
        assertEquals(Mod.GALERIE, n.current); assertEquals(0, left)
        n.back()
        assertEquals(1, left)
    }

    @Test fun aJumpGoesBackStepByStep() {
        val n = window(Mod.KALENDER)
        n.open(Mod.AUFGABEN); n.jump(Mod.KALENDER)
        assertFalse(n.atBase)
        n.back(); assertEquals(Mod.AUFGABEN, n.current)
        n.back(); assertEquals(Mod.KALENDER, n.current); assertTrue(n.atBase)
    }

    @Test fun theStartPageOpensInMultiApp() {
        var words: String? = "-"
        val n = window(Mod.NOTIZEN)
        n.toStart = { words = it }
        n.home()
        assertNull(words); assertEquals(Mod.NOTIZEN, n.current)
        // Multi-App itself is as before
        val m = Nav().apply { open(Mod.NOTIZEN) }
        assertFalse(m.atBase)
        m.back(); assertNull(m.current)
    }

    @Test fun whatIsOpenedStaysInItsWindow() {
        val a = Any(); val b = Any(); val help = Any()
        Windows.created(a); Windows.active = a
        assertTrue(Windows.shows("help", help, a))
        assertFalse(Windows.created(b)); Windows.active = b
        assertFalse(Windows.shows("help", help, b)); assertTrue(Windows.shows("help", help, a))
        // opened again in the other window: it belongs there now
        val again = Any()
        assertFalse(Windows.shows("help", again, a)); assertTrue(Windows.shows("help", again, b)); assertFalse(Windows.shows("help", again, a))
        // its window is gone: the other one takes it over
        Windows.destroyed(b)
        assertTrue(Windows.shows("help", again, a))
        assertTrue(Windows.shows("help", null, a))
        Windows.destroyed(a)
    }

    @Test fun goingFromWindowToWindowIsNotLeavingTheApp() {
        assertTrue(Windows.started()); assertFalse(Windows.started())
        assertFalse(Windows.stopped()); assertTrue(Windows.stopped())
    }
}
