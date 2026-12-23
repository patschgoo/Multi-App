package com.multiapp.data

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Repairs after the app got smaller: product codes, TAR with umlauts, things in photos, faces read again. */
class QualityTest {
    // ---- 5A: one code, several spellings
    @Test fun sameProductCode() {
        assertTrue(ProductCodes.same("0012345678905", "012345678905"))
        assertTrue(ProductCodes.same("012345678905", "0012345678905"))
        assertTrue(ProductCodes.same("01234565", "0012345000065")) // UPC-E, short and long
        assertTrue(ProductCodes.same("01234565", "012345000065"))
        assertTrue(ProductCodes.same("4006381333931", "4006381333931"))
        assertTrue(ProductCodes.same("https://a.b", "https://a.b"))
        assertFalse(ProductCodes.same("4006381333931", "0012345678905"))
        assertFalse(ProductCodes.same("Bad 012345678905", "012345678905"))
        assertFalse(ProductCodes.same("", "012345678905"))
        assertFalse(ProductCodes.same("", " "))
        assertEquals("96385074", ProductCodes.long("96385074")) // EAN-8
        assertEquals("01234566", ProductCodes.long("01234566")) // wrong check digit: no UPC-E
        assertEquals("0012345678905", ProductCodes.long("012345678905"))
    }

    // ---- 7A: TAR with pax headers
    private fun tar(f: File, long: Int, files: List<Pair<String, ByteArray?>>) = TarArchiveOutputStream(f.outputStream(), "UTF-8").use { t ->
        t.setLongFileMode(long); t.setAddPaxHeadersForNonAsciiNames(long == TarArchiveOutputStream.LONGFILE_POSIX)
        files.forEach { (n, b) ->
            t.putArchiveEntry(TarArchiveEntry(n).apply { size = b?.size?.toLong() ?: 0 })
            if (b != null) t.write(b)
            t.closeArchiveEntry()
        }
    }

    @Test fun tarWithUmlauts() {
        val dir = Files.createTempDirectory("tar").toFile()
        try {
            val big = ByteArray(200_000) { it.toByte() }
            val long = "Ordner/" + "Überlänge".repeat(20) + ".txt"
            val f = File(dir, "a.tar")
            tar(f, TarArchiveOutputStream.LONGFILE_POSIX, listOf("Ordner/" to null, "Ordner/Größe.txt" to "äöü".toByteArray(), "Ordner/b.bin" to big, long to ByteArray(0), "../weg.txt" to byteArrayOf(1)))
            assertTrue(TarFiles.pax(f))
            assertEquals(listOf("Ordner", "Ordner/Größe.txt", "Ordner/b.bin", long, "../weg.txt"), TarFiles.open(f) { t -> t.entries.map { TarFiles.path(it) } })
            val out = File(dir, "out").apply { mkdirs() }
            TarFiles.extract(f, out)
            assertEquals("äöü", File(out, "Ordner/Größe.txt").readText())
            assertArrayEquals(big, File(out, "Ordner/b.bin").readBytes())
            assertTrue(File(out, long).isFile)
            assertFalse("outside the folder", File(dir, "weg.txt").exists())
            assertEquals(4, TarFiles.extract(f, null)) // „Testen“ reads all four files
            // only one entry, without the folder in front
            val one = File(dir, "one").apply { mkdirs() }
            TarFiles.extract(f, one, setOf(1), "Ordner/")
            assertEquals(listOf("Größe.txt"), one.list()!!.toList())
            // cut off in the middle: an error, not a short file
            val cut = File(dir, "cut.tar").apply { writeBytes(f.readBytes().copyOf(20_000)) }
            assertTrue(runCatching { TarFiles.extract(cut, null) }.isFailure)
        } finally { dir.deleteRecursively() }
    }

    @Test fun plainTarStaysWith7Zip() {
        val dir = Files.createTempDirectory("tar").toFile()
        try {
            val f = File(dir, "b.tar")
            tar(f, TarArchiveOutputStream.LONGFILE_GNU, listOf("a.txt" to ByteArray(1000), "b.txt" to ByteArray(3)))
            assertFalse(TarFiles.pax(f))
            assertFalse(TarFiles.pax(File(dir, "c.tar").apply { writeText("kein tar") }))
            assertFalse(TarFiles.pax(File(dir, "fehlt.tar")))
        } finally { dir.deleteRecursively() }
    }

    // ---- 3A: ML Kit's words in German, only when sure
    @Test fun thingsFromBothParts() {
        assertEquals(447, MlLabels.de.size)
        assertEquals(listOf("Himmel" to 0.95f, "Hund" to 0.9f), MlLabels.words(listOf("Dog" to 0.9f, "Sky" to 0.95f, "Fun" to 0.99f, "Cake" to 0.79f, "Boxer" to 0.85f)))
        assertEquals(listOf("Hund" to 0.5f, "Himmel" to 0.9f), MlLabels.join(listOf("Hund" to 0.5f), listOf("Himmel" to 0.9f, "Hund" to 0.8f)))
        assertEquals(PhotoMore.Group.ANIMALS, PhotoMore.labelGroup("Pinguin"))
        assertEquals(PhotoMore.Group.ANIMALS, PhotoMore.labelGroup("Wasservogel"))
        assertEquals(PhotoMore.Group.PEOPLE, PhotoMore.labelGroup("Bräutigam"))
        assertEquals(PhotoMore.Group.THINGS, PhotoMore.labelGroup("Himmel"))
        MlLabels.people.forEach { assertTrue(it, it in MlLabels.de.values) }
        MlLabels.animals.forEach { assertTrue(it, it in MlLabels.de.values) }
        assertEquals("Fog", PhotoMore.labelEn("Nebel"))
    }

    // ---- 1A, 2B: faces
    private fun v(vararg x: Float): FloatArray { val l = kotlin.math.sqrt(x.sumOf { (it * it).toDouble() }).toFloat(); return FloatArray(x.size) { x[it] / l } }
    private fun g(id: Int, count: Int, c: FloatArray, name: String = "") = Faces.Group(id, name, c, count)

    @Test fun turnIsMeasuredAlongTheEyes() {
        assertEquals(0f, Faces.turn(100f, 100f, 140f, 100f, 120f, 120f), 1e-4f)
        assertEquals(0.5f, Faces.turn(100f, 100f, 140f, 100f, 140f, 120f), 1e-4f)
        assertEquals(0f, Faces.turn(100f, 100f, 100f, 140f, 80f, 120f), 1e-4f) // lying head
        assertTrue(Faces.turn(5f, 5f, 5f, 5f, 0f, 0f) > 100f)
    }

    @Test fun oldGroupsAreCarriedOver() {
        val a = Faces.Found(v(1f, 0f, 0f), 0f); val b = Faces.Found(v(0f, 1f, 0f), 0f); val side = Faces.Found(v(0f, 0f, 1f), 0.45f)
        val none = FloatArray(3)
        // one face, one group: no question, even when the group has no picture yet or looks different
        assertArrayEquals(intArrayOf(0), Faces.plan(listOf(a), listOf(g(7, 0, none)), 0))
        // two groups with pictures: each face to its own
        assertArrayEquals(intArrayOf(1, 0), Faces.plan(listOf(a, b), listOf(g(1, 3, v(0f, 1f, .1f)), g(2, 3, v(1f, .1f, 0f))), 0))
        // a turned face the app did not see before does not take the place of the one from the front
        assertArrayEquals(intArrayOf(Faces.NEW, 0), Faces.plan(listOf(side, a), listOf(g(1, 0, none)), 0))
        // both could be it: nothing is guessed
        assertArrayEquals(intArrayOf(Faces.NEW, Faces.NEW), Faces.plan(listOf(a, b), listOf(g(1, 0, none)), 0))
        // taken out by hand stays out, the other one keeps its group
        assertArrayEquals(intArrayOf(Faces.OUT), Faces.plan(listOf(a), emptyList(), 1))
        assertArrayEquals(intArrayOf(Faces.OUT, 0), Faces.plan(listOf(a, b), listOf(g(1, 3, v(0f, 1f, .1f))), 1))
        assertArrayEquals(IntArray(0), Faces.plan(emptyList(), listOf(g(1, 3, a.v)), 0))
    }

    @Test fun groupsOnlySeenTogetherFindTheirPerson() {
        fun f(photo: Long, group: Int) = Faces.Face(photo, 1L, group)
        val none = FloatArray(3); val x = v(1f, 0f, 0f); val y = v(0f, 1f, 0f); val z = v(0f, 0f, 1f)
        // Lea is in three photos, each time with somebody else: the new group 11 is in all three
        val groups = listOf(g(1, 0, none, "Lea"), g(11, 3, x), g(12, 1, y), g(13, 1, z))
        val faces = listOf(f(1, 1), f(2, 1), f(3, 1), f(1, 11), f(2, 11), f(3, 11), f(1, 12), f(2, 13))
        assertEquals(listOf(11 to 1), Faces.homes(groups, faces))
        // always the same two: a name is not guessed, groups without names take one each
        val two = listOf(f(1, 1), f(1, 2), f(1, 11), f(1, 12))
        assertEquals(emptyList<Pair<Int, Int>>(), Faces.homes(listOf(g(1, 0, none, "Lea"), g(2, 0, none, "Tom"), g(11, 1, x), g(12, 1, y)), two))
        assertEquals(listOf(11 to 1, 12 to 2), Faces.homes(listOf(g(1, 0, none), g(2, 0, none), g(11, 1, x), g(12, 1, y)), two))
    }

    @Test fun doublesJoinTheNamedGroup() {
        val lea = g(1, 5, v(1f, 0f, 0f), "Lea"); val tom = g(2, 5, v(1f, .05f, 0f), "Tom")
        val again = g(9, 30, v(1f, 0f, .1f)); val other = g(10, 4, v(0f, 0f, 1f)); val empty = g(11, 0, FloatArray(3))
        assertEquals(listOf(9 to 1), Faces.doubles(listOf(again, other, lea, tom, empty)))
    }
}
