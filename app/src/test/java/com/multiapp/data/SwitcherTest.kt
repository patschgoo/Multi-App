package com.multiapp.data

import com.multiapp.ui.Mod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwitcherTest {
    private val tiles = listOf(Mod.AUFGABEN, Mod.NOTIZEN, Mod.GEWOHNHEITEN, Mod.EINSTELLUNGEN)
    private val hidden = setOf("GEWOHNHEITEN")

    @Test fun startsLikeTheStartPage() =
        assertEquals(listOf(Mod.AUFGABEN, Mod.NOTIZEN, Mod.EINSTELLUNGEN), Switcher.shown(tiles, hidden, Prefs()))

    @Test fun allListsHiddenOnesToo() = assertEquals(tiles, Switcher.shown(tiles, hidden, Prefs(switchMode = Switcher.ALL)))

    @Test fun hiddenEinstellungenStayUnlessSwitchedOff() {
        val h = setOf("EINSTELLUNGEN")
        assertTrue(Mod.EINSTELLUNGEN in Switcher.shown(tiles, h, Prefs()))
        assertFalse(Mod.EINSTELLUNGEN in Switcher.shown(tiles, h, Prefs(switchSettings = false)))
    }

    @Test fun firstOwnSelectionStartsWithWhatIsListed() {
        val p = Switcher.mode(tiles, hidden, Prefs(), Switcher.OWN)
        assertEquals(Switcher.shown(tiles, hidden, Prefs()), Switcher.shown(tiles, hidden, p))
        // the start page no longer matters
        assertEquals(Switcher.shown(tiles, hidden, p), Switcher.shown(tiles, emptySet(), p))
    }

    @Test fun ownSelectionSurvivesTryingAnotherKind() {
        val own = Switcher.toggle(tiles, hidden, Switcher.mode(tiles, hidden, Prefs(), Switcher.OWN), Mod.NOTIZEN)
        val back = Switcher.mode(tiles, hidden, Switcher.mode(tiles, hidden, own, Switcher.ALL), Switcher.OWN)
        assertEquals(listOf(Mod.AUFGABEN, Mod.EINSTELLUNGEN), Switcher.shown(tiles, hidden, back))
    }

    @Test fun toggleInTheSheetStartsAnOwnSelection() {
        val p = Switcher.toggle(tiles, hidden, Prefs(), Mod.GEWOHNHEITEN)
        assertEquals(Switcher.OWN, p.switchMode)
        assertEquals(tiles, Switcher.shown(tiles, hidden, p))
        assertEquals(p, Switcher.toggle(tiles, hidden, p, Mod.EINSTELLUNGEN))
    }

    @Test fun ownOrderAndNewAreas() {
        val p = Switcher.move(tiles, Switcher.mode(tiles, hidden, Prefs(), Switcher.OWN), 1, 0)
        assertEquals(listOf(Mod.NOTIZEN, Mod.AUFGABEN, Mod.EINSTELLUNGEN), Switcher.shown(tiles, hidden, p))
        val more = listOf(Mod.AUFGABEN, Mod.NOTIZEN, Mod.UHR, Mod.GEWOHNHEITEN, Mod.EINSTELLUNGEN)
        assertEquals(listOf(Mod.NOTIZEN, Mod.AUFGABEN, Mod.UHR, Mod.EINSTELLUNGEN), Switcher.shown(more, hidden, p))
        assertEquals(p, Switcher.move(tiles, p, 0, 9))
    }

    @Test fun withoutTickAtTheEndOrInPlace() {
        assertEquals(listOf(Mod.AUFGABEN, Mod.NOTIZEN, Mod.EINSTELLUNGEN, Mod.GEWOHNHEITEN), Switcher.choose(tiles, hidden, Prefs()))
        assertEquals(tiles, Switcher.choose(tiles, hidden, Prefs(switchOffLast = false)))
    }

    @Test fun aTickJoinsTheEndOfTheTicked() {
        val h = setOf("AUFGABEN")
        val p = Switcher.toggle(tiles, h, Prefs(), Mod.AUFGABEN)
        assertEquals(listOf(Mod.NOTIZEN, Mod.GEWOHNHEITEN, Mod.AUFGABEN, Mod.EINSTELLUNGEN), Switcher.shown(tiles, h, p))
        val q = Switcher.toggle(tiles, h, Prefs(switchOffLast = false), Mod.AUFGABEN)
        assertEquals(tiles, Switcher.shown(tiles, h, q))
    }

    @Test fun droppingStartsAnOwnOrderAndKeepsTheRest() {
        val seen = listOf(Mod.NOTIZEN, Mod.AUFGABEN, Mod.EINSTELLUNGEN, Mod.GEWOHNHEITEN)
        val p = Switcher.drop(tiles, hidden, Prefs(), Mod.NOTIZEN, seen)
        assertEquals(Switcher.OWN, p.switchMode)
        assertEquals(seen, Switcher.choose(tiles, hidden, p))
        assertEquals(listOf("NOTIZEN", "AUFGABEN", "GEWOHNHEITEN", "EINSTELLUNGEN"), p.switchOrder)
    }

    @Test fun settlePutsItNextToTheSameNeighbour() {
        val all = listOf(Mod.AUFGABEN, Mod.GEWOHNHEITEN, Mod.NOTIZEN, Mod.UHR)
        assertEquals(listOf(Mod.AUFGABEN, Mod.UHR, Mod.GEWOHNHEITEN, Mod.NOTIZEN), Switcher.settle(all, Mod.UHR, listOf(Mod.AUFGABEN, Mod.UHR, Mod.NOTIZEN)))
        assertEquals(listOf(Mod.UHR, Mod.AUFGABEN, Mod.GEWOHNHEITEN, Mod.NOTIZEN), Switcher.settle(all, Mod.UHR, listOf(Mod.UHR, Mod.AUFGABEN, Mod.NOTIZEN)))
    }

    @Test fun sameOrderFollowsTheStartPage() {
        val p = Prefs(switchMode = Switcher.OWN, switchOrder = listOf("NOTIZEN", "AUFGABEN"), switchSame = true)
        assertEquals(tiles, Switcher.shown(tiles, hidden, p))
    }
}
