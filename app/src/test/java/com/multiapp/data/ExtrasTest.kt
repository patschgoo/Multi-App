package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/** Page-3 picks: converter areas (10A) and renaming many files (7A). */
class ExtrasTest {
    private fun conv(cat: String, v: Double, from: String, to: String): Double {
        val c = Units.categories.first { it.name == cat }
        val a = c.units.first { it.symbol == from }
        val b = c.units.first { it.symbol == to }
        return b.fromBase(a.toBase(v))
    }

    @Test fun frequency() {
        assertEquals(2400.0, conv("Frequenz", 2.4, "GHz", "MHz"), 1e-9)
        assertEquals(1.0, conv("Frequenz", 60.0, "U/min", "Hz"), 1e-9)
    }

    @Test fun dataRate() {
        assertEquals(12.5, conv("Datenrate", 100.0, "Mbit/s", "MB/s"), 1e-9)
        assertEquals(8.0, conv("Datenrate", 1.0, "MB/s", "Mbit/s"), 1e-9)
        assertEquals(8.388608, conv("Datenrate", 1.0, "MiB/s", "Mbit/s"), 1e-9)
    }

    @Test fun numberingKeepsEndings() {
        val r = BatchRename.plan(listOf("IMG_1.jpg", "IMG_2.png", "notes"), BatchRename.Mode.NUMBER, "Urlaub_###", "", "")
        assertEquals(listOf("Urlaub_001.jpg", "Urlaub_002.png", "Urlaub_003"), r)
        assertEquals(listOf("Foto_1.jpg"), BatchRename.plan(listOf("a.jpg"), BatchRename.Mode.NUMBER, "Foto", "", ""))
    }

    @Test fun replaceOnlyInName() {
        val r = BatchRename.plan(listOf("Scan jpg.jpg", "SCAN 2.pdf"), BatchRename.Mode.REPLACE, "", "scan", "Rechnung")
        assertEquals(listOf("Rechnung jpg.jpg", "Rechnung 2.pdf"), r)
    }

    @Test fun folderNamesKeepDots() {
        val r = BatchRename.plan(listOf("v1.2"), BatchRename.Mode.NUMBER, "Ordner_#", "", "", isDir = { true })
        assertEquals(listOf("Ordner_1"), r)
    }

    @Test fun problems() {
        val dir = File("/tmp/x")
        val files = listOf(File(dir, "a.jpg"), File(dir, "b.jpg"))
        assertNotNull(BatchRename.problem(files, listOf("c.jpg", "C.jpg")) { _, _ -> false })
        assertNotNull(BatchRename.problem(files, listOf("c.jpg", "d.jpg")) { _, n -> n == "d.jpg" })
        // swapping names inside the selection is fine
        assertNull(BatchRename.problem(files, listOf("b.jpg", "a.jpg")) { _, _ -> true })
        assertNotNull(BatchRename.problem(files, listOf("x/y.jpg", "d.jpg")) { _, _ -> false })
        // the same new name in two different folders is fine
        val two = listOf(File("/tmp/x", "a.jpg"), File("/tmp/y", "a.jpg"))
        assertNull(BatchRename.problem(two, listOf("IMG_1.jpg", "IMG_1.jpg")) { _, _ -> false })
    }
}
