package com.multiapp.data

import com.multiapp.data.BackupLook.State
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupLookTest {
    private val backup = JSONObject("""{"v":2,
        "notes":[{"id":1,"title":"Rezept Lasagne","body":"Nudeln","folder":"Küche","photos":["/data/user/0/com.multiapp/files/images/a.jpg"],"modified":5},
                 {"id":2,"title":"Packliste","body":"Zelt","folder":null,"modified":5},
                 {"id":3,"title":"","body":"WLAN Gäste\ngeheim","modified":5,"pinned":false}],
        "tasks":[{"id":7,"title":"Milch","list":"Einkauf","done":true}],
        "habits":[{"id":9,"name":"Lesen"}],
        "settings":{"black":true,"tileUse":{"UHR":[1]}},"prefs":{},"look":{}}""")
    private val phone = JSONObject("""{"v":2,
        "notes":[{"id":3,"title":"","body":"WLAN Gäste\ngeheim","modified":99,"fs":0},{"id":2,"title":"Packliste","body":"Zelt, Lampe","modified":9},{"id":4,"title":"Neu","body":""}],
        "tasks":[],"taskLists":[],"folders":["Privat"],
        "taskTrash":[{"t":{"id":7,"title":"Milch"},"at":1},{"t":{"id":8,"title":"Brot"},"at":1}],
        "settings":{"black":true,"tileUse":{"UHR":[1,2,3]}},"prefs":{},"look":{}}""")

    private fun item(title: String) = BackupLook.items(phone, backup).first { it.title == title }

    @Test fun states() {
        assertEquals(State.MISSING, item("Rezept Lasagne").state)
        assertEquals(State.OTHER, item("Packliste").state)
        assertEquals(State.SAME, item("WLAN Gäste").state)
        assertEquals("Einkauf · erledigt", item("Milch").sub)
        // how often a tile was opened is not a changed setting
        assertEquals(State.SAME, item("Einstellungen und Aussehen").state)
        assertEquals(State.MISSING, BackupLook.items(phone, backup).first().state)
    }

    @Test fun onlyThePickedThingsComeBack() {
        val out = BackupLook.merge(phone, backup, listOf(item("Rezept Lasagne"), item("Milch")))
        val notes = (0 until out.getJSONArray("notes").length()).map { out.getJSONArray("notes").getJSONObject(it) }
        assertEquals(listOf(3L, 2L, 4L, 1L), notes.map { it.getLong("id") })
        assertEquals("Zelt, Lampe", notes[1].getString("body"))
        assertEquals("""["Privat","Küche"]""", out.getJSONArray("folders").toString())
        assertEquals("""["Einkauf"]""", out.getJSONArray("taskLists").toString())
        assertEquals("Milch", out.getJSONArray("tasks").getJSONObject(0).getString("title"))
        // it is no longer in the Papierkorb, the other one still is
        assertEquals(1, out.getJSONArray("taskTrash").length())
        assertTrue(!out.has("habits"))
    }

    @Test fun aChangedThingIsReplaced() {
        val out = BackupLook.merge(phone, backup, listOf(item("Packliste")))
        assertEquals("Zelt", out.getJSONArray("notes").getJSONObject(1).getString("body"))
        assertEquals(3, out.getJSONArray("notes").length())
    }

    @Test fun filesOfThePicks() {
        val all = listOf("a.jpg", "b.jpg", "att_t7_123_plan.pdf", "att_t77_1_x.pdf")
        assertEquals(listOf("a.jpg", "att_t7_123_plan.pdf"), BackupLook.files(backup, listOf(item("Rezept Lasagne"), item("Milch")), all))
    }
}
