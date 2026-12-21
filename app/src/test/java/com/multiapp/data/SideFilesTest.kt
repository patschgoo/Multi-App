package com.multiapp.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** p17 2A/3A: merging backup files into the phone's, and side files that never lose their content. */
class SideFilesTest {
    private val dir: File = Files.createTempDirectory("side").toFile()

    @Test fun mergeKeepsPhoneAndAddsBackup() {
        val phone = JSONObject("""{"fav":["a"],"pos":{"x":5},"speed":1.5,"playlists":[{"name":"Lauf","paths":["1"]}]}""")
        val backup = JSONObject("""{"fav":["a","b"],"pos":{"x":9,"y":3},"speed":1.0,"playlists":[{"name":"Lauf","paths":["2"]},{"name":"Auto","paths":["3"]}],"eq":2}""")
        val m = JsonMerge.merge(phone, backup) as JSONObject
        assertEquals(listOf("a", "b"), (0 until m.getJSONArray("fav").length()).map { m.getJSONArray("fav").getString(it) })
        assertEquals(5, m.getJSONObject("pos").getInt("x"))
        assertEquals(3, m.getJSONObject("pos").getInt("y"))
        assertEquals(1.5, m.getDouble("speed"), 0.0)
        assertEquals(2, m.getInt("eq"))
        val pl = m.getJSONArray("playlists")
        assertEquals(2, pl.length())
        // same playlist on both: the phone's stays
        assertEquals("1", pl.getJSONObject(0).getJSONArray("paths").getString(0))
    }

    @Test fun mergeListsById() {
        val phone = JSONArray("""[{"u":"content://1","p":"","n":"a"}]""")
        val backup = JSONArray("""[{"u":"content://1","p":"","n":"alt"},{"u":"content://2","p":"","n":"b"}]""")
        val m = JSONArray(JsonMerge.mergeText(phone.toString(), backup.toString()))
        assertEquals(2, m.length())
        assertEquals("a", m.getJSONObject(0).getString("n"))
    }

    @Test fun mergeIntoNothingTakesBackup() {
        assertEquals("""{"a":1}""", JsonMerge.mergeText(null, """{"a":1}"""))
        // an unreadable backup never replaces what the phone has
        assertEquals("""{"a":2}""", JsonMerge.mergeText("""{"a":2}""", "kaputt{"))
    }

    @Test fun brokenFileLoadsLastGoodState() {
        val f = File(dir, "library.json")
        SideFiles.write(f, """{"user":{"fav":["x"]}}""")
        assertNotNull(SideFiles.readObject(f, "Bibliothek"))
        // the good copy is made in the background
        val good = SideFiles.good(f)
        repeat(50) { if (!good.exists()) Thread.sleep(20) }
        assertTrue(good.exists())
        f.writeText("")
        val back = SideFiles.readObject(f, "Bibliothek")
        assertEquals("x", back!!.getJSONObject("user").getJSONArray("fav").getString(0))
        assertTrue(dir.listFiles()!!.any { it.name.startsWith("library.json.broken-") })
        // and the file itself holds the good state again
        assertEquals("x", JSONObject(f.readText()).getJSONObject("user").getJSONArray("fav").getString(0))
    }

    @Test fun missingFileIsNull() { assertNull(SideFiles.readObject(File(dir, "none.json"), "x")) }
}
