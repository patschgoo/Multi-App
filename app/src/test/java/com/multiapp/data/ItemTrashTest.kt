package com.multiapp.data

import com.multiapp.data.cut.Sticker
import com.multiapp.data.cut.StickerPack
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

    private fun item(k: ItemTrash.Kind, o: JSONObject) = again(ItemTrash.Item(1, k, o, 5, 0))

    @Test fun expenseAndCard() {
        val e = Expense(5, 4218, "EUR", "Supermarkt", Receipt.FOOD, 20_455, "mit Pfand", read = true, fix = 9)
        assertEquals(e, ItemTrash.expense(item(ItemTrash.Kind.EXPENSE, e.json())))
        val c = Card(6, "Büchereikarte", "12345", "EAN_13", 2, "Zweigstelle", used = 77)
        assertEquals(c, ItemTrash.card(item(ItemTrash.Kind.CARD, c.json())))
    }

    @Test fun stickerAndPack() {
        val s = Sticker("a1", emoji = "x"); val p = StickerPack("p1", "Hunde", stickers = listOf(s, Sticker("a2", moving = true)))
        val one = item(ItemTrash.Kind.STICKER, ItemTrash.stickerJson(s, p, 84_000))
        assertNull(ItemTrash.pack(one)); assertEquals(listOf(s), ItemTrash.stickers(one)); assertEquals("Hunde", one.data.optString("pn"))
        val all = item(ItemTrash.Kind.STICKER, JSONObject().put("pack", p.json()))
        assertEquals(p, ItemTrash.pack(all)); assertEquals(2, ItemTrash.stickers(all).size)
    }

    @Test fun podcastKeepsWhatWasHeard() {
        val u = "https://example.org/feed"
        val s = Podcasts.Show(Podcasts.idOf(u), u, "Wissen", last = 9, tag = "etag", heard = mapOf("g1" to 3L), kept = setOf("g2"),
            eps = listOf(PodFeed.Ep("g1", "Eins", "https://example.org/1.mp3", 7, 60, "langer Text", 10, "mp3")))
        val b = ItemTrash.show(item(ItemTrash.Kind.PODCAST, ItemTrash.showJson(s)))
        // asked again in full, so nothing is missing; the heard ones stay heard
        assertEquals("", b.tag); assertEquals(0L, b.last); assertEquals(s.heard, b.heard); assertEquals(s.kept, b.kept); assertEquals("", b.eps[0].text)
    }
}
