package com.multiapp.data

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Zusammenspiel 14A (Verknüpfen) and 17A (Aufräum-Regeln): the parts without Android. */
class LinksTidyTest {
    private val note = Links.End(Links.Kind.NOTE, "1", "Packliste")
    private val event = Links.End(Links.Kind.EVENT, "77", "Urlaub Kroatien", 1_800_000_000_000L)

    @Test fun linkIdIsTheSameBothWays() {
        assertEquals(Links.Link(note, event).id, Links.Link(event, note).id)
    }

    @Test fun parseDropsDoublesAndSelfLinks() {
        val arr = JSONArray()
            .put(Links.Link(note, event).toJson())
            .put(Links.Link(event, note).toJson())
            .put(Links.Link(note, note).toJson())
        val l = Links.parse(arr)
        assertEquals(1, l.size)
        assertEquals("Urlaub Kroatien", l[0].other(note.key)?.label)
        assertEquals(1_800_000_000_000L, l[0].other(note.key)?.at)
    }

    @Test fun endSurvivesJson() {
        val e = Links.End(Links.Kind.FOLDER, "/storage/emulated/0/Pictures/Kroatien", "Kroatien")
        assertEquals(e, Links.End.fromJson(e.toJson()))
        assertNull(Links.End.fromJson(org.json.JSONObject().put("k", "unknown").put("r", "x")))
    }

    @Test fun downloadsGoIntoFoldersByType() {
        assertEquals("PDFs", Tidy.sortFolder("Rechnung.PDF"))
        assertEquals("Bilder", Tidy.sortFolder("IMG_1.jpg"))
        assertEquals("Archive", Tidy.sortFolder("fotos.zip"))
        assertEquals("Apps", Tidy.sortFolder("app.apk"))
        assertEquals("Dokumente", Tidy.sortFolder("Liste.xlsx"))
        // unfinished downloads and unknown types stay where they are
        assertNull(Tidy.sortFolder("film.mp4.crdownload"))
        assertNull(Tidy.sortFolder("README"))
        assertNull(Tidy.sortFolder("daten.xyz"))
    }

    @Test fun rulesStartOff() {
        val r = Tidy.Rules.fromJson(null)
        assertEquals(false, r.any || r.weekly)
        assertEquals(30, r.shotDays)
        assertEquals(r, Tidy.Rules.fromJson(r.toJson()))
    }
}
