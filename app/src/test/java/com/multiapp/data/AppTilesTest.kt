package com.multiapp.data

import com.multiapp.ui.Mod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The 1 × 1 app widgets, and small rules of the second check. */
class AppTilesTest {
    @Test
    fun everyAppHasOneWidget() {
        assertEquals(Mod.entries.toSet(), AppTiles.mods.values.toSet())
        assertEquals(Mod.entries.size + ToolTiles.classes.size, AppTiles.classes.size)
    }

    @Test
    fun everyToolHasOneWidget() {
        val keys = ToolTiles.all.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
        assertEquals(emptySet<String>(), com.multiapp.screens.ToolPart.entries.map { it.key }.toSet() - keys.toSet())
        assertEquals("pdf", ToolTiles.tool(OneToolTile::class.java, "pdf").key)
        assertEquals(ToolTiles.all.first(), ToolTiles.tool(OneToolTile::class.java, "weg"))
        assertEquals("sticker", ToolTiles.tool(StickerToolTile::class.java, "pdf").key)
    }

    @Test
    fun tapKeysAreUnique() = Mod.entries.forEach { m ->
        val k = AppTiles.taps(m).map { it.key }
        assertEquals("$m", k.size, k.toSet().size)
    }

    @Test
    fun symbolReadsOnItsTile() {
        val tints = listOf(0xFF3F51B5, 0xFFF9A825, 0xFF000000, 0xFFFFFFFF, 0xFF9E9E9E, 0xFFFFEB3B, 0xFFE53935).map { it.toInt() }
        for (t in tints) for (dark in listOf(false, true)) for (round in listOf(false, true)) {
            val (bg, fg) = AppTiles.colors(t, dark, round)
            assertTrue("${Integer.toHexString(t)} dark=$dark round=$round", ColorMath.contrast(bg, fg) >= 4.4)
        }
    }

    @Test
    fun namesSortLikeADictionary() {
        val l = listOf("Zebra", "Äpfel", "apfel", "Birne", "Öl", "Oma", "Über")
        assertEquals(listOf("apfel", "Äpfel", "Birne", "Öl", "Oma", "Über", "Zebra"), l.sortedWith(ByName.order))
        assertEquals(l.sortedWith(ByName.order), ByName.sort(l) { it })
    }

    @Test
    fun deleteQuestion() {
        val a = com.multiapp.ui.DeleteAsk
        assertEquals(listOf(false, false, false), listOf(1, 10, 500).map { a.needed(it, 0) })
        assertEquals(listOf(false, true, true), listOf(9, 10, 500).map { a.needed(it, 1) })
        assertTrue(a.needed(1, 2))
    }
}
