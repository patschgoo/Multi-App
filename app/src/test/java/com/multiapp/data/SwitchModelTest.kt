package com.multiapp.data

import com.multiapp.data.SwitchState.Status
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** „Umzug von alten Apps“: what the guide remembers, what an undo takes back, the state kept before a take-over. */
class SwitchModelTest {
    private val dir: File = Files.createTempDirectory("switch").toFile()

    @After fun cleanUp() { dir.deleteRecursively() }

    private val move = Move(1_800_000_000_000L, OldApps.NOTEPAD, "Simple Notepad", "simplenotepad_backup.snz",
        listOf(Move.Row("Notizen", 21, 19), Move.Row("Einkauf", null, 12)), listOf(Move.Miss("PIN-Liste", "gesperrt")), 2,
        notes = mapOf(5L to -7), tasks = mapOf(6L to 8), events = mapOf(9L to 1), alarms = mapOf(10L to 2),
        folders = listOf("Arbeit"), lists = listOf("Einkauf"), cal = Move.CalBefore(listOf(3L, 4L), 0, -1))

    @Test fun moveSurvivesSaving() = assertEquals(move, Move.from(org.json.JSONObject(move.toJson().toString())))

    @Test fun stateSurvivesSaving() {
        val s = SwitchState(started = 5, cardOff = true, remind = true, remindNext = 9, wait = OldApps.TODO, waitAt = 7)
            .with(move).with(OldApps.NOTEPAD, Status.DONE, 11).with(OldApps.TODO, Status.SKIPPED, 12)
        assertEquals(s, SwitchState.from(org.json.JSONObject(s.toJson().toString())))
        assertEquals(SwitchState(), SwitchState.from(org.json.JSONObject()))
    }

    @Test fun undoneMoveNoLongerCounts() {
        val s = SwitchState().with(move)
        assertEquals(move, s.move(OldApps.NOTEPAD))
        assertNull(s.with(move.copy(undone = true)).move(OldApps.NOTEPAD))
        assertEquals(1, s.with(move.copy(undone = true)).moves.size)
    }

    @Test fun openAgainForgetsWhenItWasDone() {
        val s = SwitchState().with(OldApps.TODO, Status.DONE, 11)
        assertEquals(11L, s.since[OldApps.TODO])
        assertNull(s.with(OldApps.TODO, Status.OPEN, 12).since[OldApps.TODO])
    }

    @Test fun undoKeepsWhatWasChangedOrWrittenSince() {
        val a = Note(id = 1, title = "Einkauf", body = "Milch"); val b = Note(id = 2, title = "Ideen", items = listOf(Step("x")), checklist = true)
        val own = Note(id = 3, title = "Eigene")
        val added = listOf(a, b).associate { it.id to Move.print(it) }
        val now = listOf(a.copy(modified = 99), b.copy(items = listOf(Step("x", true))), own)
        val (back, kept) = Move.split(now, added, { it.id }, { Move.print(it) })
        assertEquals(listOf(1L), back.map { it.id })
        assertEquals(listOf(2L), kept.map { it.id })
    }

    @Test fun printSeesChangesOfTasks() {
        val t = Task(id = 1, title = "Müll", steps = listOf(Step("Tonne")))
        assertEquals(Move.print(t), Move.print(t.copy(created = 5)))
        assertNotEquals(Move.print(t), Move.print(t.copy(done = true)))
        assertNotEquals(Move.print(t), Move.print(t.copy(list = "Haushalt")))
    }

    @Test fun completeOnlyWhenNothingIsMissing() {
        assertFalse(move.complete)
        assertFalse(move.copy(missing = emptyList()).complete)
        assertTrue(Move(1, "", "To Do", rows = listOf(Move.Row("Einkauf", null, 3))).complete)
    }

    @Test fun reminderOnlyAfterFourteenDays() {
        val day = 86_400_000L; val now = 100 * day
        assertTrue(SwitchState.unused(now - 15 * day, now - 20 * day, now))
        assertFalse(SwitchState.unused(now - 15 * day, now - 2 * day, now))
        assertFalse(SwitchState.unused(now - 3 * day, 0, now))
        assertFalse(SwitchState.unused(0, 0, now))
    }

    @Test fun statesBeforeMovesKeepTheirNameAndOnlyFive() {
        repeat(7) { MoveCopies.keep(dir, "App/Nr. $it ü", "{}", now = 1_800_000_000_000L + it) }
        val l = MoveCopies.list(dir)
        assertEquals(MoveCopies.KEEP, l.size)
        assertEquals("App/Nr. 6 ü", l.first().app)
        assertEquals(1_800_000_000_006L, l.first().time)
        // the daily copies don't mix with them
        assertTrue(DailyCopies.list(dir).isEmpty())
    }

    @Test fun backupNamesAreRecognised() {
        fun hit(pkg: String, name: String) = OldApps.all.first { it.pkg == pkg }.file!!.matches(name)
        assertTrue(hit(OldApps.NOTEPAD, "simplenotepad_backup.snz"))
        assertFalse(hit(OldApps.NOTEPAD, "simplenotepad_backup.snz.tmp"))
        assertTrue(hit("com.google.android.keep", "takeout-20261225T101010Z-001.zip"))
        assertFalse(hit("com.google.android.keep", "urlaub.zip"))
    }

    @Test fun appsAreFoundByTheirSourceAndOnlyOnce() {
        assertEquals(listOf(OldApps.NOTEPAD), OldApps.bySource(listOf("Simple Notepad", "Markdown")).map { it.pkg })
        assertEquals(OldApps.all.size, OldApps.all.map { it.pkg }.toSet().size)
    }
}
