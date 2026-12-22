package com.multiapp.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncDocTest {
    /** a device: its entries and what its Abgleich knows */
    private class Dev(val id: String) {
        val data = HashMap<String, Map<String, String>>()
        var doc = SyncDoc()
        var first = true
        fun scan(now: Long, made: Long = 1) { doc.scan(data, id, now, first) { made }; first = false }
        /** reads the others the way the app does: written and read again */
        fun read(o: Dev): List<SyncDoc.Clash> {
            val c = doc.merge(SyncDoc.from(JSONObject(o.doc.toJson(false).toString())))
            apply(); return c
        }
        fun apply() = doc.todo().forEach { (k, v) -> if (v == null) data.remove(k) else data[k] = v; doc.done(k, v) }
        fun set(k: String, vararg f: Pair<String, String>) { data[k] = data[k].orEmpty() + f }
    }

    private fun pair(): Pair<Dev, Dev> {
        val a = Dev("a"); val b = Dev("b")
        a.set("t:1", "title" to "Milch", "done" to "0")
        a.scan(100); a.doc.sent(); b.scan(100); b.read(a)
        return a to b
    }

    @Test fun newDeviceGetsEverything() {
        val (a, b) = pair()
        assertEquals(a.data, b.data)
        assertTrue(b.doc.todo().isEmpty())
        assertEquals(a.doc.sum(), b.doc.sum())
    }

    @Test fun changesOfDifferentFieldsAreBothKept() {
        val (a, b) = pair()
        a.set("t:1", "done" to "1"); a.scan(200)
        b.set("t:1", "title" to "Milch 2 l"); b.scan(210)
        assertTrue(a.read(b).isEmpty()); assertTrue(b.read(a).isEmpty())
        assertEquals(mapOf("title" to "Milch 2 l", "done" to "1"), a.data["t:1"])
        assertEquals(a.data, b.data)
        assertEquals(a.doc.sum(), b.doc.sum())
    }

    @Test fun sameFieldLaterWinsAndTheOtherIsReported() {
        val (a, b) = pair()
        a.set("t:1", "title" to "A"); a.scan(200)
        b.set("t:1", "title" to "B"); b.scan(210)
        val ca = a.read(b); val cb = b.read(a)
        assertEquals("B", a.data["t:1"]!!["title"]); assertEquals(a.data, b.data)
        assertEquals("A", ca.single().old.v); assertTrue(cb.isEmpty()) // one device tells it, its copy goes to the other
        // known now: no second report
        assertTrue(a.read(b).isEmpty())
        // a change made on top of a known one is no clash
        a.set("t:1", "title" to "C"); a.scan(300)
        assertTrue(b.read(a).isEmpty()); assertEquals("C", b.data["t:1"]!!["title"])
    }

    @Test fun deletedStaysDeletedUnlessChangedLater() {
        val (a, b) = pair()
        a.data.remove("t:1"); a.scan(200)
        b.read(a); assertNull(b.data["t:1"])
        b.scan(210); a.read(b); assertNull(a.data["t:1"])

        val (c, d) = pair()
        c.data.remove("t:1"); c.scan(200)
        d.set("t:1", "done" to "1"); d.scan(220)
        c.read(d); d.read(c)
        assertEquals("1", c.data["t:1"]!!["done"]); assertEquals("Milch", c.data["t:1"]!!["title"]); assertEquals(c.data, d.data)
    }

    @Test fun broughtBackFromTheBin() {
        val (a, b) = pair()
        val keep = a.data["t:1"]!!
        a.data.remove("t:1"); a.scan(200); b.read(a)
        a.data["t:1"] = keep; a.scan(300); b.read(a)
        assertEquals(keep, b.data["t:1"])
    }

    @Test fun anOldBackupNeitherDeletesNorOverwrites() {
        val (a, b) = pair()
        a.set("t:1", "title" to "neu"); a.set("t:2", "title" to "zwei"); a.scan(200); b.read(a)
        // b is set back to an old state and starts afresh
        b.data.clear(); b.set("t:1", "title" to "Milch", "done" to "0"); b.doc = SyncDoc(); b.first = true
        b.scan(300); b.read(a); a.read(b)
        assertEquals("neu", b.data["t:1"]!!["title"]); assertEquals("zwei", b.data["t:2"]!!["title"]); assertEquals(a.data, b.data)
    }

    @Test fun threeDevicesInAnyOrder() {
        val (a, b) = pair(); val c = Dev("c"); c.scan(100); c.read(b)
        a.set("t:1", "done" to "1"); a.scan(200)
        b.set("t:3", "title" to "Brot"); b.scan(201)
        c.data.remove("t:1"); c.scan(202)
        b.read(c); b.read(a); c.read(a); a.read(c); a.read(b); c.read(b); b.read(c)
        assertEquals(a.doc.sum(), b.doc.sum()); assertEquals(a.doc.sum(), c.doc.sum())
        assertEquals(a.data, b.data); assertEquals(a.data, c.data)
        assertNull(a.data["t:1"]); assertEquals("Brot", c.data["t:3"]!!["title"])
    }

    @Test fun removedFieldAndUnchangedEntry() {
        val (a, b) = pair()
        a.data["t:1"] = mapOf("title" to "Milch"); a.scan(200); b.read(a)
        assertFalse("done" in b.data["t:1"]!!)
        val s = b.doc.sum(); b.scan(500); assertEquals(s, b.doc.sum())
    }

    @Test fun localFileKeepsAll() {
        val (a, b) = pair()
        a.set("t:1", "title" to "A"); a.scan(200)
        a.doc = SyncDoc.from(JSONObject(a.doc.toJson(true).toString()))
        a.set("t:1", "title" to "A2"); a.scan(230)
        // still made on what both knew
        assertEquals(100L.coerceAtMost(a.doc.recs["t:1"]!!.f["title"]!!.b), a.doc.recs["t:1"]!!.f["title"]!!.b)
        b.set("t:1", "title" to "B"); b.scan(210)
        assertEquals("B", a.read(b).single().old.v)
    }

    @Test fun habitDaysAreSingleFields() {
        val o = JSONObject().put("n", "Sport").put("x", JSONArray(listOf(5, 6))).put("am", JSONObject().put("5", 2.5)).put("r", JSONObject.NULL)
        val f = SyncDoc.flat(o, sets = setOf("x"), maps = setOf("am"))
        assertEquals(setOf("n", "x/5", "x/6", "am/5"), f.keys)
        val back = SyncDoc.unflat(f, setOf("x"), setOf("am"))
        assertEquals("Sport", back.getString("n")); assertEquals(2, back.getJSONArray("x").length()); assertEquals(2.5, back.getJSONObject("am").getDouble("5"), 0.0)
    }

    @Test fun manyGoneIsNoticed() {
        val (a, _) = pair()
        assertEquals(1, a.doc.gone(emptySet())); assertEquals(0, a.doc.gone(setOf("t:1")))
    }
}
