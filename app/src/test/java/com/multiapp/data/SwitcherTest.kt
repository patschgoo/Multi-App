package com.multiapp.data

import com.multiapp.ui.Mod
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwitcherTest {
    private val tiles = listOf(Mod.AUFGABEN, Mod.NOTIZEN, Mod.GEWOHNHEITEN, Mod.EINSTELLUNGEN)
    private val hidden = setOf("GEWOHNHEITEN")
    /** „Wie Startseite“, and never chosen an own selection. */
    private val start = Prefs(switchMode = Switcher.START, switchOrder = emptyList(), switchOff = emptySet())

    @Test fun standardAfterAFreshInstall() {
        assertEquals(Mod.entries.toSet(), Switcher.STANDARD.toSet())
        assertEquals(Mod.entries.size, Switcher.STANDARD.size)
        val s = Settings()
        assertEquals(setOf("GEWOHNHEITEN"), s.hiddenTiles)
        assertFalse(s.tilesByUse || s.foldersOn)
        assertEquals(listOf(Mod.AUFGABEN, Mod.NOTIZEN, Mod.KALENDER, Mod.UHR, Mod.RECHNER, Mod.DATEIEN, Mod.GALERIE, Mod.MUSIK, Mod.APPS, Mod.EINSTELLUNGEN),
            Switcher.shown(Switcher.STANDARD, s.hiddenTiles, Prefs()))
        // looking at another kind and going back keeps the standard selection
        val back = Switcher.mode(Switcher.STANDARD, s.hiddenTiles, Prefs(switchMode = Switcher.ALL), Switcher.OWN)
        assertEquals(Prefs(), back)
    }

    @Test fun savedSettingsStayAsTheyWere() {
        val old = Prefs.from(JSONObject()) // from before these settings existed
        assertEquals(listOf(Mod.AUFGABEN, Mod.NOTIZEN, Mod.EINSTELLUNGEN), Switcher.shown(tiles, hidden, old))
        val same = Prefs.from(start.toJson())
        assertEquals(Switcher.START, same.switchMode)
        assertEquals(emptyList<String>(), same.switchOrder)
        val fresh = Prefs.from(Prefs().toJson())
        assertEquals(Switcher.OWN, fresh.switchMode)
        assertEquals(Prefs().switchOrder, fresh.switchOrder)
        assertEquals(Prefs().switchOff, fresh.switchOff)
    }

    @Test fun tileSetsOfTheFirstStart() {
        assertEquals(TileSet.STANDARD, TileSet.of(Settings().hiddenTiles))
        assertEquals(listOf(14, 7, 7, 1), TileSet.entries.map { it.shown.size })
        TileSet.entries.forEach { assertEquals(it, TileSet.of(it.hidden)); assertTrue(Mod.EINSTELLUNGEN in it.shown) }
        assertEquals(null, TileSet.of(setOf("UHR")))
    }

    @Test fun answersOfTheFirstStart() {
        val all = Switcher.STANDARD; val h = Settings().hiddenTiles
        assertFalse(Switcher.custom(Prefs()))
        // the same as the start page, then own ticks: they start with what is listed
        val same = Prefs().copy(switchMode = Switcher.START)
        val own = Switcher.ownAgain(all, h, same, null)
        assertEquals(Switcher.OWN, own.switchMode)
        assertEquals(Switcher.shown(all, h, same), Switcher.shown(all, h, own))
        assertTrue(Switcher.custom(own))
        // the suggestion takes them back, and the ones made by hand can return
        val std = Switcher.standard(own)
        assertEquals(Prefs(), std)
        assertEquals(own, Switcher.ownAgain(all, h, std, own))
    }

    @Test fun startsLikeTheStartPage() =
        assertEquals(listOf(Mod.AUFGABEN, Mod.NOTIZEN, Mod.EINSTELLUNGEN), Switcher.shown(tiles, hidden, start))

    @Test fun allListsHiddenOnesToo() = assertEquals(tiles, Switcher.shown(tiles, hidden, Prefs(switchMode = Switcher.ALL)))

    @Test fun hiddenEinstellungenStayUnlessSwitchedOff() {
        val h = setOf("EINSTELLUNGEN")
        assertTrue(Mod.EINSTELLUNGEN in Switcher.shown(tiles, h, start))
        assertFalse(Mod.EINSTELLUNGEN in Switcher.shown(tiles, h, start.copy(switchSettings = false)))
    }

    @Test fun firstOwnSelectionStartsWithWhatIsListed() {
        val p = Switcher.mode(tiles, hidden, start, Switcher.OWN)
        assertEquals(Switcher.shown(tiles, hidden, start), Switcher.shown(tiles, hidden, p))
        // the start page no longer matters
        assertEquals(Switcher.shown(tiles, hidden, p), Switcher.shown(tiles, emptySet(), p))
    }

    @Test fun ownSelectionSurvivesTryingAnotherKind() {
        val own = Switcher.toggle(tiles, hidden, Switcher.mode(tiles, hidden, start, Switcher.OWN), Mod.NOTIZEN)
        val back = Switcher.mode(tiles, hidden, Switcher.mode(tiles, hidden, own, Switcher.ALL), Switcher.OWN)
        assertEquals(listOf(Mod.AUFGABEN, Mod.EINSTELLUNGEN), Switcher.shown(tiles, hidden, back))
    }

    @Test fun toggleInTheSheetStartsAnOwnSelection() {
        val p = Switcher.toggle(tiles, hidden, start, Mod.GEWOHNHEITEN)
        assertEquals(Switcher.OWN, p.switchMode)
        assertEquals(tiles, Switcher.shown(tiles, hidden, p))
        assertEquals(p, Switcher.toggle(tiles, hidden, p, Mod.EINSTELLUNGEN))
    }

    @Test fun ownOrderAndNewAreas() {
        val p = Switcher.move(tiles, Switcher.mode(tiles, hidden, start, Switcher.OWN), 1, 0)
        assertEquals(listOf(Mod.NOTIZEN, Mod.AUFGABEN, Mod.EINSTELLUNGEN), Switcher.shown(tiles, hidden, p))
        val more = listOf(Mod.AUFGABEN, Mod.NOTIZEN, Mod.UHR, Mod.GEWOHNHEITEN, Mod.EINSTELLUNGEN)
        assertEquals(listOf(Mod.NOTIZEN, Mod.AUFGABEN, Mod.UHR, Mod.EINSTELLUNGEN), Switcher.shown(more, hidden, p))
        assertEquals(p, Switcher.move(tiles, p, 0, 9))
    }

    @Test fun withoutTickAtTheEndOrInPlace() {
        assertEquals(listOf(Mod.AUFGABEN, Mod.NOTIZEN, Mod.EINSTELLUNGEN, Mod.GEWOHNHEITEN), Switcher.choose(tiles, hidden, start))
        assertEquals(tiles, Switcher.choose(tiles, hidden, start.copy(switchOffLast = false)))
    }

    @Test fun aTickJoinsTheEndOfTheTicked() {
        val h = setOf("AUFGABEN")
        val p = Switcher.toggle(tiles, h, start, Mod.AUFGABEN)
        assertEquals(listOf(Mod.NOTIZEN, Mod.GEWOHNHEITEN, Mod.AUFGABEN, Mod.EINSTELLUNGEN), Switcher.shown(tiles, h, p))
        val q = Switcher.toggle(tiles, h, start.copy(switchOffLast = false), Mod.AUFGABEN)
        assertEquals(tiles, Switcher.shown(tiles, h, q))
    }

    @Test fun droppingStartsAnOwnOrderAndKeepsTheRest() {
        val seen = listOf(Mod.NOTIZEN, Mod.AUFGABEN, Mod.EINSTELLUNGEN, Mod.GEWOHNHEITEN)
        val p = Switcher.drop(tiles, hidden, start, Mod.NOTIZEN, seen)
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
        val p = start.copy(switchMode = Switcher.OWN, switchOrder = listOf("NOTIZEN", "AUFGABEN"), switchSame = true)
        assertEquals(tiles, Switcher.shown(tiles, hidden, p))
    }
}
