package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class ForeignFormatsTest {
    private fun zip(vararg files: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z -> files.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
        return out.toByteArray()
    }

    @Test fun googleTasksTakeout() {
        val json = """{"kind":"tasks#taskLists","items":[{"kind":"tasks#taskList","id":"L1","title":"Einkauf","items":[
            {"kind":"tasks#task","id":"a","title":"Milch","status":"needsAction","due":"2027-01-05T00:00:00.000Z","notes":"fettarm","position":"1"},
            {"kind":"tasks#task","id":"b","title":"Brot","status":"completed","completed":"2026-12-01T10:00:00.000Z","position":"2"},
            {"kind":"tasks#task","id":"c","title":"Vollkorn","status":"completed","parent":"b","position":"1"},
            {"kind":"tasks#task","id":"d","title":"weg","deleted":true}]}]}"""
        val h = ForeignFormats.parse("takeout.zip", zip("Takeout/Tasks/Tasks.json" to json.toByteArray()))
        assertEquals(listOf("Google Tasks"), h.sources.toList())
        assertEquals(2, h.tasks.size)
        val milk = h.tasks[0]
        assertEquals("Einkauf", milk.list); assertEquals(LocalDate.of(2027, 1, 5).toEpochDay(), milk.due); assertEquals("fettarm", milk.note)
        assertTrue(h.tasks[1].done); assertEquals(listOf("Vollkorn" to true), h.tasks[1].steps)
    }

    @Test fun keepTakeout() {
        val list = """{"color":"YELLOW","isTrashed":false,"isPinned":true,"isArchived":false,"title":"Packliste","userEditedTimestampUsec":1700000000000000,
            "listContent":[{"text":"Pass","isChecked":true},{"text":"Socken","isChecked":false}],"labels":[{"name":"Urlaub"}]}"""
        val text = """{"color":"DEFAULT","isTrashed":false,"isPinned":false,"isArchived":true,"title":"Idee","textContent":"Hallo\nWelt","userEditedTimestampUsec":1700000000000000}"""
        val trash = """{"isTrashed":true,"title":"alt","textContent":"x"}"""
        val h = ForeignFormats.parse("takeout.zip", zip("Takeout/Keep/a.json" to list.toByteArray(), "Takeout/Keep/a.html" to "<html/>".toByteArray(),
            "Takeout/Keep/b.json" to text.toByteArray(), "Takeout/Keep/c.json" to trash.toByteArray()))
        assertEquals(2, h.notes.size)
        val p = h.notes[0]
        assertTrue(p.checklist); assertTrue(p.pinned); assertEquals(1, p.color); assertEquals("Urlaub", p.folder)
        assertEquals(listOf("Pass" to true, "Socken" to false), p.items); assertEquals(1700000000000L, p.modified)
        assertEquals("Keep-Archiv", h.notes[1].folder); assertEquals("Hallo\nWelt", h.notes[1].body)
        assertEquals(1, h.skipped.size)
    }

    @Test fun evernote() {
        val enex = """<?xml version="1.0" encoding="UTF-8"?><en-export><note><title>Einkauf &amp; mehr</title><content><![CDATA[<?xml version="1.0"?><!DOCTYPE en-note SYSTEM "x"><en-note><div><en-todo checked="true"/>Milch</div><div><en-todo/>Eier</div></en-note>]]></content><created>20240102T101500Z</created><tag>a</tag></note>
            <note><title>Text</title><content><![CDATA[<en-note><div>Zeile 1</div><div>Zeile&nbsp;2 &lt;b&gt;</div><ul><li>Punkt</li></ul></en-note>]]></content></note></en-export>"""
        val h = ForeignFormats.parse("Privat.enex", enex.toByteArray())
        assertEquals(2, h.notes.size)
        assertEquals("Einkauf & mehr", h.notes[0].title); assertTrue(h.notes[0].checklist)
        assertEquals(listOf("Milch" to true, "Eier" to false), h.notes[0].items); assertEquals("Privat", h.notes[0].folder)
        assertEquals(1704190500000L, h.notes[0].created)
        assertEquals("Zeile 1\nZeile 2 <b>\n\n• Punkt", h.notes[1].body)
    }

    @Test fun todoistCsv() {
        val csv = "TYPE,CONTENT,DESCRIPTION,PRIORITY,INDENT,AUTHOR,RESPONSIBLE,DATE,DATE_LANG,TIMEZONE\n" +
            "section,Abschnitt,,,,,,,,\n" +
            "task,Steuer machen,\"Belege, Quittungen\",1,1,,,2027-03-01,en,\n" +
            "task,Belege sortieren,,4,2,,,,,\n" +
            "note,Kommentar,,,,,,,,\n" +
            "task,Joggen,,4,1,,,every day,en,\n"
        val h = ForeignFormats.parse("Haushalt.csv", csv.toByteArray())
        assertEquals(listOf("Todoist"), h.sources.toList())
        assertEquals(2, h.tasks.size)
        val t = h.tasks[0]
        assertEquals("Haushalt", t.list); assertTrue(t.important); assertEquals(LocalDate.of(2027, 3, 1).toEpochDay(), t.due)
        assertEquals(listOf("Belege sortieren" to false), t.steps); assertEquals("Belege, Quittungen\nKommentar", t.note)
        assertEquals("Fällig: every day", h.tasks[1].note)
    }

    @Test fun tickTickCsv() {
        val csv = "\"Date: 2026-12-18+0000\"\n\"Version: 7.1\"\n\"Status: \n0 Normal\n1 Completed\"\n" +
            "\"Folder Name\",\"List Name\",\"Title\",\"Kind\",\"Tags\",\"Content\",\"Is Check list\",\"Start Date\",\"Due Date\",\"Reminder\",\"Repeat\",\"Priority\",\"Status\",\"Created Time\",\"Completed Time\"\n" +
            "\"\",\"Arbeit\",\"Bericht\",\"TEXT\",\"\",\"Entwurf\",\"N\",\"\",\"2027-02-03T09:00:00+0000\",\"\",\"\",\"5\",\"0\",\"2026-12-01T08:00:00+0000\",\"\"\n" +
            "\"\",\"Privat\",\"Reise\",\"CHECKLIST\",\"\",\"▪Pass\n▫Ticket\",\"Y\",\"\",\"\",\"\",\"\",\"0\",\"2\",\"\",\"2026-12-02T08:00:00+0000\"\n"
        val h = ForeignFormats.parse("TickTick-backup.csv", csv.toByteArray())
        assertEquals(listOf("TickTick"), h.sources.toList())
        assertEquals(2, h.tasks.size)
        assertEquals("Arbeit", h.tasks[0].list); assertTrue(h.tasks[0].important); assertEquals(LocalDate.of(2027, 2, 3).toEpochDay(), h.tasks[0].due)
        assertTrue(h.tasks[1].done); assertEquals(listOf("Pass" to true, "Ticket" to false), h.tasks[1].steps)
    }

    @Test fun genericGermanCsv() {
        val csv = "Titel;Liste;Fällig;Erledigt;Notiz\nZahnarzt;Termine;05.01.2027;nein;Kontrolle\nMüll;;1.2.2027;ja;\n"
        val h = ForeignFormats.parse("export.csv", csv.toByteArray())
        assertEquals(2, h.tasks.size)
        assertEquals("Termine", h.tasks[0].list); assertEquals(LocalDate.of(2027, 1, 5).toEpochDay(), h.tasks[0].due); assertFalse(h.tasks[0].done)
        assertEquals("export", h.tasks[1].list); assertTrue(h.tasks[1].done)
    }

    @Test fun notionMarkdownZip() {
        val md = "---\ntags: x\n---\n- [ ] Eins\n- [x] Zwei\n"
        val h = ForeignFormats.parse("Export.zip", zip(
            "Projekte 0123456789abcdef0123456789abcdef/Aufgaben 0123456789abcdef0123456789abcdef.md" to md.toByteArray(),
            "Notizen.txt" to "Hallo".toByteArray()))
        assertEquals(2, h.notes.size)
        val n = h.notes[0]
        assertEquals("Aufgaben", n.title); assertEquals("Projekte", n.folder); assertTrue(n.checklist)
        assertEquals(listOf("Eins" to false, "Zwei" to true), n.items)
        assertEquals("Hallo", h.notes[1].body)
    }

    @Test fun simpleNotepadBackupIsRecognised() {
        val db = "SQLite format 3\u0000".toByteArray() + ByteArray(100)
        val h = ForeignFormats.parse("simplenotepad_backup.snz", zip("prefs.json" to "{\"version\":1,\"data\":[]}".toByteArray(), "simple_notepad.db" to db))
        assertNotNull(h.sqlite); assertEquals(listOf("Simple Notepad"), h.sources.toList()); assertTrue(h.skipped.isEmpty())
    }

    private fun colorNoteEncrypt(plain: String, pw: String, offset: Int): ByteArray {
        val salt = "ColorNote Fixed Salt".toByteArray(); val md = MessageDigest.getInstance("MD5")
        val d1 = md.digest(pw.toByteArray() + salt); val d2 = md.digest(d1 + pw.toByteArray() + salt)
        val c = Cipher.getInstance("AES/CBC/PKCS5Padding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(d1, "AES"), IvParameterSpec(d2))
        return ByteArray(offset) { 1 } + c.doFinal(plain.toByteArray())
    }

    @Test fun colorNoteBackup() {
        val plain = "\u0000\u0001{\"_id\":1,\"title\":\"Liste\",\"note\":\"[V] Brot\\n[ ] Käse\",\"type\":16,\"color_index\":3,\"created_date\":1700000000000,\"modified_date\":1700000001000}" +
            "\u0000\u0002{\"_id\":2,\"title\":\"Text\",\"note\":\"Hallo {Welt}\",\"type\":0,\"color_index\":5}" +
            "\u0000{\"_id\":3,\"title\":\"Weg\",\"note\":\"x\",\"active_state\":32}"
        val file = colorNoteEncrypt(plain, "0000", 28)
        val h = ForeignFormats.parse("colornote-20261218.backup", file)
        assertEquals(2, h.notes.size)
        assertTrue(h.notes[0].checklist); assertEquals(listOf("Brot" to true, "Käse" to false), h.notes[0].items); assertEquals(1, h.notes[0].color)
        assertEquals("Hallo {Welt}", h.notes[1].body); assertEquals(2, h.notes[1].color)
        // own password: asked for, then opened
        val locked = colorNoteEncrypt(plain, "geheim", 28)
        assertTrue(ForeignFormats.parse("backup.dat", locked).needsPassword)
        assertEquals(2, ForeignFormats.parse("backup.dat", locked, "geheim").notes.size)
    }

    @Test fun simpleNotepadColours() {
        assertEquals(0, ForeignFormats.nearestColor(-1))
        assertEquals(1, ForeignFormats.nearestColor(0xFFFFEB3B.toInt()))
        assertEquals(2, ForeignFormats.nearestColor(0xFF2196F3.toInt()))
        assertEquals(4, ForeignFormats.nearestColor(0xFF4CAF50.toInt()))
        assertEquals(7, ForeignFormats.nearestColor(0xFF9E9E9E.toInt()))
    }
}
