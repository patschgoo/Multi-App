package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnIntentsTest {
    private val canon: (String) -> String? = { p -> java.io.File(p).normalize().path }

    @Test fun ownIntentsKeepTheirAction() {
        assertEquals("extract:/x.zip", OwnIntents.allowedAction("extract:/x.zip", own = true, canonical = canon))
        assertEquals("open:12", OwnIntents.allowedAction("open:12", own = true, canonical = canon))
    }

    @Test fun otherAppsGetNoCommands() {
        assertNull(OwnIntents.allowedAction("extract:/storage/emulated/0/Download/bomb.zip", own = false, canonical = canon))
        assertNull(OwnIntents.allowedAction("text:spam", own = false, canonical = canon))
        assertNull(OwnIntents.allowedAction("new", own = false, canonical = canon))
        assertNull(OwnIntents.allowedAction(null, own = false, canonical = canon))
    }

    @Test fun oldFolderShortcutsOnlyInSharedStorage() {
        assertEquals("dir:/storage/emulated/0/DCIM", OwnIntents.allowedAction("dir:/storage/emulated/0/DCIM", own = false, canonical = canon))
        assertNull(OwnIntents.allowedAction("dir:/data/user/0/com.multiapp/files", own = false, canonical = canon))
        assertNull(OwnIntents.allowedAction("dir:/storage/emulated/0/../../../data/user/0/com.multiapp", own = false, canonical = canon))
    }

    @Test fun icsNeverFromTheAppsOwnFiles() {
        val dirs = listOf("/data/user/0/com.multiapp", "/data/data/com.multiapp")
        assertTrue(OwnIntents.icsAllowed("content", "com.mail.provider", "/att/1", "com.multiapp", dirs, canon))
        assertFalse(OwnIntents.icsAllowed("content", "com.multiapp.files", "/files/data.json", "com.multiapp", dirs, canon))
        assertTrue(OwnIntents.icsAllowed("file", null, "/storage/emulated/0/Download/a.ics", "com.multiapp", dirs, canon))
        assertFalse(OwnIntents.icsAllowed("file", null, "/data/user/0/com.multiapp/files/data.json", "com.multiapp", dirs, canon))
        assertFalse(OwnIntents.icsAllowed("file", null, "/storage/emulated/0/x/../../../data/data/com.multiapp/shared_prefs/lock.xml", "com.multiapp", dirs, canon))
        assertFalse(OwnIntents.icsAllowed("http", "evil", "/a.ics", "com.multiapp", dirs, canon))
    }
}
