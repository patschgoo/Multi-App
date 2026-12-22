package com.multiapp.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Deleted events and habits must come back exactly as they were. */
class ItemTrashTest {
    private fun again(i: ItemTrash.Item) = ItemTrash.from(JSONObject(i.toJson().toString()))

    @Test fun phoneEventKeepsEverything() {
        val f = CalendarRepo.Full(42, 7, "Zahnarzt", "Hauptstr. 1", "Karte mitnehmen", 1_800_000_000_000, 1_800_003_600_000, false,
            "FREQ=WEEKLY;COUNT=5", 0xFF112233.toInt(), "3", listOf(10, 60), "Europe/Berlin")
        val i = again(ItemTrash.Item(1, ItemTrash.Kind.EVENT, ItemTrash.fullJson(f), 5, 42))
        assertEquals(f, ItemTrash.event(i))
        assertEquals(42L, i.src)
    }

    @Test fun missingPartsStayMissing() {
        val f = CalendarRepo.Full(1, 7, "x", "", "", 0, 1, true, null, null, null, emptyList())
        val b = ItemTrash.fullFrom(JSONObject(ItemTrash.fullJson(f).toString()))
        assertNull(b.rrule); assertNull(b.color); assertNull(b.colorKey); assertNull(b.tz)
        assertEquals(f, b)
    }

    @Test fun offlineEventKeepsLeftOutDays() {
        val e = LocalEvent(id = 9, title = "Müll", begin = 1000, end = 2000, tz = "Europe/Berlin", rrule = "FREQ=WEEKLY", ex = listOf(5000L), until = 9000L)
        val i = again(ItemTrash.Item(1, ItemTrash.Kind.EVENT, e.toJson().put("local", true), 5, 9))
        assertEquals(true, ItemTrash.isLocal(i))
        assertEquals(e, ItemTrash.localEvent(i))
    }

    @Test fun habitKeepsItsDays() {
        val h = Habit(id = 3, name = "Lesen", done = setOf(20_000L, 20_001L), skipped = setOf(20_002L), created = 19_000)
        assertEquals(h, ItemTrash.habit(again(ItemTrash.Item(1, ItemTrash.Kind.HABIT, h.toJson(), 5, 3))))
    }
}
