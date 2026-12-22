package com.multiapp.data

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test

class TileFoldersTest {
    private val order = listOf("A", "B", "C", "D", "E")
    private fun show(f: List<TileFolder>, on: Boolean = true, o: List<String> = order) = TileFolders.cells(o, f, on).map { it.members }

    @Test fun offShowsEveryTile() = assertEquals(order.map { listOf(it) }, show(listOf(TileFolder("x", listOf("A", "B"))), on = false))

    @Test fun folderStandsAtItsFirstTile() {
        val f = TileFolders.put(emptyList(), "D", "B", "Bee")
        assertEquals(listOf(TileFolder("Bee", listOf("B", "D"))), f)
        assertEquals(listOf(listOf("A"), listOf("B", "D"), listOf("C"), listOf("E")), show(f))
    }

    @Test fun nothingGetsLostWhenTilesAreHidden() {
        val f = listOf(TileFolder("x", listOf("B", "D", "E")))
        assertEquals(listOf(listOf("A"), listOf("C"), listOf("D", "E")), show(f, o = order - "B"))
        assertEquals(listOf(listOf("A"), listOf("C"), listOf("E")), show(f, o = listOf("A", "C", "E")))
    }

    @Test fun mergingAndTakingOut() {
        var f = TileFolders.put(emptyList(), "B", "A", "1")
        f = TileFolders.put(f, "D", "C", "2")
        f = TileFolders.put(f, "C", "A", "?")
        assertEquals(listOf(TileFolder("1", listOf("A", "B", "C", "D"))), f)
        f = TileFolders.remove(TileFolders.remove(f, "A"), "B")
        assertEquals(listOf(TileFolder("1", listOf("C", "D"))), f)
        assertEquals(emptyList<TileFolder>(), TileFolders.remove(f, "C"))
    }

    @Test fun everyTileShowsExactlyOnce() {
        var f = emptyList<TileFolder>()
        listOf("E" to "A", "B" to "C", "A" to "D", "C" to "E").forEach { (a, b) ->
            f = TileFolders.put(f, a, b, "x")
            assertEquals(order.sorted(), show(f).flatten().sorted())
        }
    }

    @Test fun savedAndRead() {
        val f = listOf(TileFolder("Dateien", listOf("DATEIEN", "ARCHIVE")))
        assertEquals(f, TileFolders.from(JSONArray(TileFolders.toJson(f).toString())))
    }
}
