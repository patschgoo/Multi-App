package com.multiapp.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

/** Safe writing, damaged-file copies, the daily safety copies ("Frühere Stände") and the 90-day clean-up. */
class DataSafetyTest {
    private val dir: File = Files.createTempDirectory("safety").toFile()

    @After fun cleanUp() { dir.deleteRecursively() }

    @Test fun safeWriteReplacesAndLeavesNoTempFile() {
        val f = File(dir, "data.json")
        SafeFile.write(f, "eins".toByteArray())
        SafeFile.write(f, "zwei".toByteArray())
        assertEquals("zwei", f.readText())
        assertFalse(File(dir, "data.json.tmp").exists())
    }

    @Test fun safeWriteFailureKeepsOldFile() {
        val f = File(dir, "data.json")
        SafeFile.write(f, "gut".toByteArray())
        // the temp file can't be created (a folder is in the way): the old content must stay
        File(dir, "data.json.tmp").mkdirs()
        File(dir, "data.json.tmp/x").writeText("x")
        val failed = runCatching { SafeFile.write(f, "neu".toByteArray()) }.isFailure
        assertTrue(failed)
        assertEquals("gut", f.readText())
    }

    @Test fun keepBrokenCopiesAndKeepsAtMostThree() {
        val f = File(dir, "data.json").apply { writeText("{kaputt") }
        val copies = (0 until 5).mapNotNull { SafeFile.keepBroken(f, now = 1_700_000_000_000L + it * 1000L) }
        assertEquals(5, copies.size)
        assertEquals("{kaputt", copies.last().readText())
        assertEquals("{kaputt", f.readText())
        val left = dir.listFiles()!!.filter { it.name.startsWith("data.json.broken-") }
        assertEquals(3, left.size)
        assertTrue(left.any { it.name == copies.last().name })
    }

    @Test fun dailyCopyOncePerDayAndOnlySeven() {
        val data = File(dir, "data.json")
        val snaps = DailyCopies.dir(dir)
        val start = LocalDate.of(2026, 12, 1)
        for (d in 0 until 10) {
            data.writeText("""{"tag":$d}""")
            assertTrue(DailyCopies.maybeKeep(data, snaps, start.plusDays(d.toLong())))
            data.writeText("""{"tag":$d,"später":true}""")
            // second save the same day: no new copy, the first one stays
            assertFalse(DailyCopies.maybeKeep(data, snaps, start.plusDays(d.toLong())))
        }
        val list = DailyCopies.list(snaps)
        assertEquals(DailyCopies.KEEP, list.size)
        assertEquals(start.plusDays(9), list.first().day)
        assertEquals(start.plusDays(3), list.last().day)
        assertEquals("""{"tag":9}""", list.first().file.readText())
    }

    @Test fun noCopyOfMissingOrEmptyFile() {
        val data = File(dir, "data.json")
        assertFalse(DailyCopies.maybeKeep(data, DailyCopies.dir(dir), LocalDate.of(2026, 1, 1)))
        data.writeText("")
        assertFalse(DailyCopies.maybeKeep(data, DailyCopies.dir(dir), LocalDate.of(2026, 1, 1)))
        assertTrue(DailyCopies.list(DailyCopies.dir(dir)).isEmpty())
    }

    @Test fun beforeRestoreCopyIsNotADailyCopy() {
        val data = File(dir, "data.json").apply { writeText("{}") }
        val snaps = DailyCopies.dir(dir)
        assertTrue(DailyCopies.keepBeforeRestore(data, snaps))
        assertNotNull(DailyCopies.beforeRestore(snaps))
        assertTrue(DailyCopies.list(snaps).isEmpty())
    }

    @Test fun oldDoneTasksAfter90Days() {
        val day = 86_400_000L
        val now = 1_800_000_000_000L
        val tasks = listOf(
            Task(id = 1, title = "alt erledigt", done = true, doneAt = now - 91 * day),
            Task(id = 2, title = "neu erledigt", done = true, doneAt = now - 10 * day),
            Task(id = 3, title = "alt offen", done = false, doneAt = null, created = now - 400 * day),
            Task(id = 4, title = "erledigt ohne Zeit", done = true, doneAt = null),
        )
        assertEquals(listOf(1L), TaskCleanup.oldDone(tasks, now).map { it.id })
    }
}
