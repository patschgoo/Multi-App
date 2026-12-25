package com.multiapp.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.zip.ZipInputStream
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** A note read from another app's export. Colour is an index into NoteColors (0 = none). */
data class InNote(
    val title: String, val body: String = "", val checklist: Boolean = false,
    val items: List<Pair<String, Boolean>> = emptyList(), val folder: String? = null, val color: Int = 0,
    val pinned: Boolean = false, val created: Long = 0, val modified: Long = 0, val reminder: Long? = null,
)

/** A task read from another app's export. [due] is an epochDay, [list] null = the default list. */
data class InTask(
    val title: String, val list: String? = null, val done: Boolean = false, val doneAt: Long? = null,
    val due: Long? = null, val note: String = "", val important: Boolean = false, val created: Long = 0,
    val steps: List<Pair<String, Boolean>> = emptyList(),
)

/** Everything found in one picked file. */
class Haul {
    /** the apps the data came from, for the dialog ("Google Keep", "Simple Notepad" …) */
    val sources = linkedSetOf<String>()
    val notes = mutableListOf<InNote>()
    val tasks = mutableListOf<InTask>()
    /** .ics texts (Google Calendar Takeout); imported through the normal calendar import */
    val ics = mutableListOf<String>()
    /** human-readable reasons for things that were left out */
    val skipped = mutableListOf<String>()
    /** titles of notes the other app keeps behind a password; they stay out */
    val locked = mutableListOf<String>()
    /** Simple Notepad database bytes; read on Android with SQLite (see ForeignImport) */
    var sqlite: ByteArray? = null
    /** ColorNote backup that the default password didn't open */
    var needsPassword = false
    val isEmpty get() = notes.isEmpty() && tasks.isEmpty() && ics.isEmpty() && sqlite == null
}

/**
 * Reads export and backup files of other note, task and calendar apps. Pure JVM (unit-tested); everything
 * happens offline on the phone. Supported: Simple Notepad (.snz), Google Keep / Tasks / Calendar Takeout,
 * Evernote (.enex), ColorNote backups, Todoist / TickTick / Any.do and other CSV task lists, Markdown and
 * text files (Obsidian, Notion export ZIP, Joplin/Standard Notes .md).
 */
object ForeignFormats {
    private const val MAX_ENTRY = 30L * 1024 * 1024
    private const val MAX_TOTAL = 300L * 1024 * 1024
    private val NOTE_EXT = setOf("md", "markdown", "txt", "text")

    fun parse(name: String, bytes: ByteArray, password: String? = null): Haul {
        val h = Haul()
        if (isZip(bytes)) readZip(name, bytes, h, password) else readOne(name, bytes, h, password, null)
        return h
    }

    private fun isZip(b: ByteArray) = b.size > 4 && b[0] == 'P'.code.toByte() && b[1] == 'K'.code.toByte() && b[2].toInt() == 3 && b[3].toInt() == 4

    private fun readZip(zipName: String, bytes: ByteArray, h: Haul, password: String?) {
        var total = 0L
        ZipInputStream(ByteArrayInputStream(bytes)).use { zin ->
            while (true) {
                val e = zin.nextEntry ?: break
                if (e.isDirectory) continue
                val path = e.name.replace('\\', '/')
                if (path.split('/').any { it == ".." } || path.startsWith("__MACOSX/")) continue
                val data = readCapped(zin) ?: run { h.skipped += "${path.substringAfterLast('/')}: zu groß"; null } ?: continue
                total += data.size
                if (total > MAX_TOTAL) { h.skipped += "Archiv zu groß, Rest nicht gelesen"; break }
                // nested ZIP (a Takeout inside a ZIP, …): one level deep
                if (isZip(data) && path.substringAfterLast('.').lowercase() == "zip") { readZip(path, data, h, password); continue }
                readOne(path, data, h, password, zipName)
            }
        }
        // Keep's Takeout also has an .html per note; the .json ones were read instead.
    }

    private fun readCapped(zin: ZipInputStream): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        var n = 0L
        while (true) {
            val r = zin.read(buf); if (r < 0) break
            n += r; if (n > MAX_ENTRY) return null
            out.write(buf, 0, r)
        }
        return out.toByteArray()
    }

    private fun readOne(path: String, data: ByteArray, h: Haul, password: String?, inZip: String?) {
        val file = path.substringAfterLast('/')
        val ext = file.substringAfterLast('.', "").lowercase()
        val lowPath = path.lowercase()
        when {
            data.size > 16 && String(data, 0, 15, Charsets.ISO_8859_1) == "SQLite format 3" -> {
                if (file.startsWith("simple_notepad") || inZip?.lowercase()?.endsWith(".snz") == true || ext == "db") { h.sqlite = data; h.sources += "Simple Notepad" }
            }
            ext == "json" -> readJson(path, text(data), h, inZip != null)
            ext == "enex" -> readEnex(file.substringBeforeLast('.'), text(data), h)
            ext == "ics" -> { h.ics += text(data); h.sources += if ("takeout" in lowPath || "calendar" in lowPath || "kalender" in lowPath) "Google Kalender" else "Kalender (.ics)" }
            ext == "csv" || ext == "tsv" -> readCsv(file.substringBeforeLast('.'), text(data), h)
            ext in NOTE_EXT -> {
                // Keep Takeout's HTML/JSON pairs aside, a .txt/.md file is one note; the folder it sits in becomes the note folder.
                val dir = path.substringBeforeLast('/', "").substringAfterLast('/').let(::stripNotionId).takeIf { it.isNotBlank() }
                h.notes += textNote(stripNotionId(file.substringBeforeLast('.')), text(data), dir)
                h.sources += when { Regex("""[0-9a-f]{32}""").containsMatchIn(path) -> "Notion"; ext == "md" || ext == "markdown" -> "Markdown"; else -> "Textdateien" }
            }
            inZip == null && ext in setOf("doc", "dat", "backup", "bak", "") && looksBinary(data) -> readColorNote(data, password, h)
            inZip == null -> h.skipped += "$file: unbekanntes Format"
        }
    }

    private fun looksBinary(b: ByteArray) = b.take(64).count { it.toInt() in 0..8 } > 2

    fun text(b: ByteArray): String = when {
        b.size >= 2 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte() -> String(b, Charsets.UTF_16LE).drop(1)
        b.size >= 2 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte() -> String(b, Charsets.UTF_16BE).drop(1)
        else -> String(b, Charsets.UTF_8).removePrefix("\uFEFF")
    }

    /** "Einkauf 1a2b…(32 hex)" (Notion) → "Einkauf". */
    fun stripNotionId(s: String) = s.replace(Regex("""\s+[0-9a-f]{32}$"""), "").trim()

    // ---------- text / Markdown ----------

    private val CHECK = Regex("""^\s*(?:[-*•+]\s*)?(\[( |x|X|V|v)]|☐|☑|✓|✔|▫|▪)\s*(.*)$""")

    /** "- [x] Milch" → ("Milch", true); null if the line has no checkbox. */
    fun checkLine(line: String): Pair<String, Boolean>? {
        val m = CHECK.find(line) ?: return null
        val mark = m.groupValues[1]
        return m.groupValues[3].trim() to (mark.any { it in "xXvV" } || mark in setOf("☑", "✓", "✔", "▪"))
    }

    /** A text becomes a checklist when every non-empty line has a checkbox. Markdown front matter is removed. */
    fun textNote(title: String, raw: String, folder: String?, color: Int = 0, created: Long = 0, modified: Long = 0, pinned: Boolean = false): InNote {
        val text = raw.replace("\r\n", "\n").let { t ->
            if (t.startsWith("---\n")) t.indexOf("\n---", 4).let { end -> if (end > 0) t.substring(end + 4).trimStart('\n') else t } else t
        }.trimEnd()
        val lines = text.lines().filter { it.isNotBlank() }
        val boxes = lines.mapNotNull { checkLine(it) }
        return if (lines.isNotEmpty() && boxes.size == lines.size)
            InNote(title, checklist = true, items = boxes, folder = folder, color = color, created = created, modified = modified, pinned = pinned)
        else InNote(title, body = text, folder = folder, color = color, created = created, modified = modified, pinned = pinned)
    }

    // ---------- JSON: Google Tasks, Google Keep, ColorNote fragments ----------

    private fun readJson(path: String, s: String, h: Haul, inZip: Boolean) {
        val t = s.trim()
        val v: Any = runCatching { if (t.startsWith("[")) JSONArray(t) else JSONObject(t) }.getOrElse { if (!inZip) h.skipped += "${path.substringAfterLast('/')}: kein gültiges JSON"; return }
        when {
            v is JSONObject && (v.optString("kind") == "tasks#taskLists" || (v.has("items") && v.optJSONArray("items")?.optJSONObject(0)?.has("items") == true)) -> googleTasks(v.optJSONArray("items") ?: JSONArray(), h)
            v is JSONObject && v.optString("kind") == "tasks#taskList" -> googleTasks(JSONArray().put(v), h)
            v is JSONObject && (v.has("textContent") || v.has("listContent")) -> keepNote(v, h)
            v is JSONArray && v.length() > 0 && v.optJSONObject(0)?.has("textContent") == true -> for (i in 0 until v.length()) v.optJSONObject(i)?.let { keepNote(it, h) }
            else -> if (!inZip) h.skipped += "${path.substringAfterLast('/')}: unbekanntes JSON"
        }
    }

    private fun googleTasks(lists: JSONArray, h: Haul) {
        h.sources += "Google Tasks"
        for (i in 0 until lists.length()) {
            val l = lists.optJSONObject(i) ?: continue
            val listName = l.optString("title").trim().ifEmpty { "Google Tasks" }
            val raw = l.optJSONArray("items") ?: JSONArray()
            val all = (0 until raw.length()).mapNotNull { raw.optJSONObject(it) }
                .filter { !it.optBoolean("deleted") && it.optString("title").isNotBlank() }
            val subs = all.filter { it.optString("parent").isNotEmpty() }.groupBy { it.optString("parent") }
            all.filter { it.optString("parent").isEmpty() }.sortedBy { it.optString("position") }.forEach { t ->
                val done = t.optString("status") == "completed"
                h.tasks += InTask(
                    title = t.optString("title").trim(), list = listName, done = done,
                    doneAt = if (done) millis(t.optString("completed")) ?: System.currentTimeMillis() else null,
                    due = t.optString("due").takeIf { it.isNotEmpty() }?.let { runCatching { LocalDate.parse(it.take(10)).toEpochDay() }.getOrNull() },
                    note = t.optString("notes").trim(),
                    created = millis(t.optString("created")) ?: millis(t.optString("updated")) ?: 0,
                    steps = subs[t.optString("id")].orEmpty().sortedBy { it.optString("position") }
                        .map { it.optString("title").trim() to (it.optString("status") == "completed") },
                )
            }
        }
    }

    /** Keep colour names → NoteColors index (yellow, blue, pink, green, purple, orange, grey). */
    private val KEEP_COLORS = mapOf("YELLOW" to 1, "BLUE" to 2, "CERULEAN" to 2, "TEAL" to 2, "PINK" to 3, "RED" to 3,
        "GREEN" to 4, "PURPLE" to 5, "ORANGE" to 6, "BROWN" to 6, "GRAY" to 7, "GREY" to 7)

    private fun keepNote(o: JSONObject, h: Haul) {
        h.sources += "Google Keep"
        val title = o.optString("title").trim()
        if (o.optBoolean("isTrashed")) { h.skipped += "Google Keep: „${title.ifEmpty { "ohne Titel" }}“ lag im Papierkorb"; return }
        val label = o.optJSONArray("labels")?.optJSONObject(0)?.optString("name")?.takeIf { it.isNotBlank() }
        val folder = label ?: if (o.optBoolean("isArchived")) "Keep-Archiv" else null
        val color = KEEP_COLORS[o.optString("color")] ?: 0
        val modified = o.optLong("userEditedTimestampUsec") / 1000
        val created = o.optLong("createdTimestampUsec").takeIf { it > 0 }?.div(1000) ?: modified
        val list = o.optJSONArray("listContent")
        val attachments = o.optJSONArray("attachments")?.length() ?: 0
        if (attachments > 0) h.skipped += "Google Keep: Bilder/Anhänge von „${title.ifEmpty { "ohne Titel" }}“ nicht übernommen"
        if (list != null && list.length() > 0) {
            val items = (0 until list.length()).mapNotNull { list.optJSONObject(it) }.map { it.optString("text").trim() to it.optBoolean("isChecked") }
            h.notes += InNote(title, checklist = true, items = items, folder = folder, color = color, pinned = o.optBoolean("isPinned"), created = created, modified = modified)
        } else {
            val body = o.optString("textContent")
            if (title.isEmpty() && body.isBlank()) return
            h.notes += InNote(title, body = body.trimEnd(), folder = folder, color = color, pinned = o.optBoolean("isPinned"), created = created, modified = modified)
        }
    }

    private fun millis(s: String): Long? = if (s.isBlank()) null else runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }
        .recoverCatching { Instant.parse(s).toEpochMilli() }.getOrNull()

    // ---------- Evernote .enex ----------

    private val NOTE_RX = Regex("""<note>(.*?)</note>""", RegexOption.DOT_MATCHES_ALL)
    private fun tag(xml: String, name: String) = Regex("""<$name(?:\s[^>]*)?>(.*?)</$name>""", RegexOption.DOT_MATCHES_ALL).find(xml)?.groupValues?.get(1)

    fun readEnex(notebook: String, xml: String, h: Haul) {
        h.sources += "Evernote"
        NOTE_RX.findAll(xml).forEach { m ->
            val n = m.groupValues[1]
            val title = unescape(cdata(tag(n, "title") ?: "")).trim()
            val content = cdata(tag(n, "content") ?: "")
            val text = htmlToText(content)
            val created = enexTime(tag(n, "created")); val updated = enexTime(tag(n, "updated")) ?: created
            val res = Regex("<resource>").findAll(n).count()
            if (res > 0) h.skipped += "Evernote: $res Anhang/Anhänge von „${title.ifEmpty { "ohne Titel" }}“ nicht übernommen"
            h.notes += textNote(title, text, notebook.ifBlank { null }, created = created ?: 0, modified = updated ?: 0)
        }
    }

    private fun cdata(s: String) = s.trim().removePrefix("<![CDATA[").removeSuffix("]]>")
    private fun enexTime(s: String?): Long? = s?.trim()?.let { runCatching {
        LocalDateTime.parse(it.removeSuffix("Z"), DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")).toInstant(ZoneOffset.UTC).toEpochMilli()
    }.getOrNull() }

    /** ENML/HTML → plain text; Evernote checkboxes become "[ ]"/"[x]" lines. */
    fun htmlToText(html: String): String {
        var s = html.replace(Regex("""<\?xml.*?\?>|<!DOCTYPE.*?>""", RegexOption.DOT_MATCHES_ALL), "")
        s = s.replace(Regex("""<en-todo[^>]*checked="true"[^>]*/?>""", RegexOption.IGNORE_CASE), "[x] ")
            .replace(Regex("""<en-todo[^>]*/?>""", RegexOption.IGNORE_CASE), "[ ] ")
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""<li[^>]*>""", RegexOption.IGNORE_CASE), "\n• ")
            .replace(Regex("""</(div|p|h[1-6]|li|tr|ul|ol)>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""<[^>]+>"""), "")
        // a checkbox inside a list item: "• [x] …" → "[x] …"
        s = s.replace(Regex("""• (\[[ x]] )"""), "$1")
        return unescape(s).lines().joinToString("\n") { it.trimEnd() }.replace(Regex("\n{3,}"), "\n\n").trim()
    }

    fun unescape(s: String): String = s.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&apos;", "'").replace("&#39;", "'")
        .replace(Regex("""&#(x?)([0-9a-fA-F]+);""")) { m -> runCatching { String(Character.toChars(m.groupValues[2].toInt(if (m.groupValues[1].isEmpty()) 10 else 16))) }.getOrDefault("") }
        .replace("&amp;", "&")

    // ---------- CSV: Todoist, TickTick, Any.do, generic ----------

    /** RFC 4180 CSV with "," ";" or tab as separator; quoted fields may hold line breaks. */
    fun csvRows(text: String): List<List<String>> {
        val t = text.removePrefix("\uFEFF")
        val firstLines = t.lineSequence().take(8).joinToString("\n")
        val sep = listOf(',', ';', '\t').maxBy { c -> firstLines.count { it == c } }
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>(); val f = StringBuilder(); var q = false; var i = 0
        while (i < t.length) {
            val c = t[i]
            if (q) {
                if (c == '"') { if (i + 1 < t.length && t[i + 1] == '"') { f.append('"'); i++ } else q = false } else f.append(c)
            } else when (c) {
                '"' -> q = true
                sep -> { row += f.toString(); f.clear() }
                '\r' -> {}
                '\n' -> { row += f.toString(); f.clear(); rows += row; row = mutableListOf() }
                else -> f.append(c)
            }
            i++
        }
        if (f.isNotEmpty() || row.isNotEmpty()) { row += f.toString(); rows += row }
        return rows.filter { r -> r.any { it.isNotBlank() } }
    }

    private fun col(head: List<String>, vararg names: String): Int =
        names.firstNotNullOfOrNull { n -> head.indexOfFirst { it.trim().lowercase() == n }.takeIf { it >= 0 } } ?: -1

    fun readCsv(fileName: String, text: String, h: Haul) {
        val rows = csvRows(text)
        // TickTick puts a few info lines above the header.
        val hi = rows.indexOfFirst { r -> r.any { it.trim().lowercase() in setOf("title", "content", "task", "name", "titel", "aufgabe", "subject") } }
        if (hi < 0) { h.skipped += "$fileName.csv: keine Spalte „Title“/„Content“/„Aufgabe“ gefunden"; return }
        val head = rows[hi].map { it.trim().lowercase() }
        val body = rows.drop(hi + 1)
        val get = { r: List<String>, i: Int -> if (i in r.indices) r[i].trim() else "" }
        when {
            "type" in head && "content" in head && "indent" in head -> todoist(fileName, head, body, get, h)
            "list name" in head && "title" in head -> tickTick(head, body, get, h)
            else -> genericCsv(fileName, head, body, get, h)
        }
    }

    private fun todoist(project: String, head: List<String>, body: List<List<String>>, get: (List<String>, Int) -> String, h: Haul) {
        h.sources += "Todoist"
        val cType = col(head, "type"); val cContent = col(head, "content"); val cDesc = col(head, "description")
        val cPrio = col(head, "priority"); val cIndent = col(head, "indent"); val cDate = col(head, "date")
        var parent: Int? = null   // index in h.tasks of the last top-level task
        for (r in body) {
            val type = get(r, cType).lowercase(); val content = get(r, cContent)
            if (content.isEmpty()) continue
            when (type) {
                "task" -> {
                    val indent = get(r, cIndent).toIntOrNull() ?: 1
                    if (indent > 1 && parent != null) {
                        val p = h.tasks[parent]; h.tasks[parent] = p.copy(steps = p.steps + (content to false))
                    } else {
                        val dateText = get(r, cDate)
                        val due = parseDay(dateText)
                        val note = listOf(get(r, cDesc), if (due == null && dateText.isNotEmpty()) "Fällig: $dateText" else "").filter { it.isNotEmpty() }.joinToString("\n")
                        h.tasks += InTask(content, list = project, due = due, note = note, important = get(r, cPrio) == "1")
                        parent = h.tasks.lastIndex
                    }
                }
                "note" -> parent?.let { val p = h.tasks[it]; h.tasks[it] = p.copy(note = listOf(p.note, content).filter { s -> s.isNotEmpty() }.joinToString("\n")) }
                else -> {}   // sections: Multi-App lists have none
            }
        }
    }

    private fun tickTick(head: List<String>, body: List<List<String>>, get: (List<String>, Int) -> String, h: Haul) {
        h.sources += "TickTick"
        val cList = col(head, "list name"); val cTitle = col(head, "title"); val cContent = col(head, "content")
        val cCheck = col(head, "is check list"); val cDue = col(head, "due date"); val cPrio = col(head, "priority")
        val cStatus = col(head, "status"); val cCreated = col(head, "created time"); val cDone = col(head, "completed time")
        val cKind = col(head, "kind")
        for (r in body) {
            val title = get(r, cTitle); if (title.isEmpty()) continue
            val content = get(r, cContent)
            val isNote = get(r, cKind).equals("NOTE", true)
            if (isNote) { h.notes += textNote(title, content, get(r, cList).ifEmpty { null }); continue }
            val steps = if (get(r, cCheck).equals("Y", true)) content.lines().mapNotNull { checkLine(it) } else emptyList()
            val done = get(r, cStatus).let { it == "1" || it == "2" }
            h.tasks += InTask(title, list = get(r, cList).ifEmpty { null }, done = done,
                doneAt = if (done) dateTimeMillis(get(r, cDone)) ?: System.currentTimeMillis() else null,
                due = parseDay(get(r, cDue)), note = if (steps.isEmpty()) content else "",
                important = (get(r, cPrio).toIntOrNull() ?: 0) >= 5, created = dateTimeMillis(get(r, cCreated)) ?: 0, steps = steps)
        }
    }

    private fun genericCsv(fileName: String, head: List<String>, body: List<List<String>>, get: (List<String>, Int) -> String, h: Haul) {
        h.sources += "CSV-Liste"
        val cTitle = col(head, "title", "titel", "task", "aufgabe", "name", "subject", "content", "betreff", "todo")
        val cList = col(head, "list", "liste", "folder", "ordner", "project", "projekt", "category", "kategorie", "list name", "category name")
        val cDue = col(head, "due", "due date", "duedate", "fällig", "fälligkeit", "fällig am", "date", "datum", "deadline")
        val cDone = col(head, "done", "completed", "erledigt", "status", "is completed", "is done", "checked")
        val cNote = col(head, "notes", "note", "notiz", "notizen", "description", "beschreibung", "details", "body")
        val cPrio = col(head, "priority", "priorität", "important", "wichtig", "importance", "starred")
        for (r in body) {
            val title = get(r, cTitle); if (title.isEmpty()) continue
            val doneText = get(r, cDone).lowercase()
            val done = doneText in setOf("1", "true", "yes", "ja", "x", "y", "done", "completed", "erledigt", "checked", "abgeschlossen")
            val prio = get(r, cPrio).lowercase()
            h.tasks += InTask(title, list = get(r, cList).ifEmpty { fileName.takeIf { it.isNotBlank() } }, done = done,
                doneAt = if (done) System.currentTimeMillis() else null, due = parseDay(get(r, cDue)), note = get(r, cNote),
                important = prio in setOf("high", "hoch", "1", "true", "yes", "ja", "x", "wichtig", "important"))
        }
    }

    private val DAY_FORMATS = listOf("yyyy-MM-dd", "d.M.yyyy", "d.M.yy", "M/d/yyyy", "yyyy/M/d", "d MMM yyyy", "MMM d yyyy", "MMM d, yyyy")
        .map { DateTimeFormatter.ofPattern(it, java.util.Locale.ENGLISH) }

    /** First date in many common forms ("2024-05-01T…", "1.5.2024", "5/1/2024", "May 1 2024") → epochDay. */
    fun parseDay(s: String): Long? {
        val t = s.trim(); if (t.isEmpty()) return null
        Regex("""^\d{4}-\d{2}-\d{2}""").find(t)?.let { return runCatching { LocalDate.parse(it.value).toEpochDay() }.getOrNull() }
        val first = t.substringBefore(' ').takeIf { Regex("""^\d""").containsMatchIn(it) } ?: t
        for (f in DAY_FORMATS) for (c in listOf(t, first)) runCatching { return LocalDate.parse(c, f).toEpochDay() }
        return null
    }

    private fun dateTimeMillis(s: String): Long? = if (s.isBlank()) null else millis(s)
        ?: runCatching { LocalDateTime.parse(s.trim().replace(' ', 'T').take(19)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrNull()
        ?: parseDay(s)?.let { LocalDate.ofEpochDay(it).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }

    // ---------- ColorNote backup ----------

    /** ColorNote colour_index → NoteColors index. */
    private val COLORNOTE = mapOf(1 to 3, 2 to 6, 3 to 1, 4 to 4, 5 to 2, 6 to 5, 7 to 7, 8 to 7)

    private fun readColorNote(data: ByteArray, password: String?, h: Haul) {
        val pw = password?.takeIf { it.isNotEmpty() } ?: "0000"
        val plain = listOf(28, 0).firstNotNullOfOrNull { off -> colorNoteDecrypt(data, pw, off)?.takeIf { it.contains("\"title\"") || it.contains("\"note\"") } }
        if (plain == null) {
            h.sources += "ColorNote"
            if (password.isNullOrEmpty()) h.needsPassword = true else h.skipped += "ColorNote: Passwort falsch oder Datei nicht lesbar"
            return
        }
        h.sources += "ColorNote"
        colorNoteNotes(plain, h)
    }

    /** OpenSSL key derivation (MD5) as in BouncyCastle's PBEWITHMD5AND128BITAES-CBC-OPENSSL, salt "ColorNote Fixed Salt". */
    fun colorNoteDecrypt(data: ByteArray, password: String, offset: Int): String? = runCatching {
        val salt = "ColorNote Fixed Salt".toByteArray(Charsets.UTF_8)
        val pw = password.toByteArray(Charsets.UTF_8)
        val kiv = ByteArray(32); var prev = ByteArray(0); var got = 0
        val md = MessageDigest.getInstance("MD5")
        while (got < 32) {
            md.reset(); md.update(prev); md.update(pw); md.update(salt); prev = md.digest()
            val n = minOf(prev.size, 32 - got); System.arraycopy(prev, 0, kiv, got, n); got += n
        }
        val c = Cipher.getInstance("AES/CBC/PKCS5Padding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(kiv.copyOfRange(0, 16), "AES"), IvParameterSpec(kiv.copyOfRange(16, 32)))
        String(c.doFinal(data, offset, data.size - offset), Charsets.UTF_8)
    }.getOrNull()

    /** The decrypted backup holds one JSON object per note with some binary glue in between. */
    fun colorNoteNotes(plain: String, h: Haul) {
        var i = 0
        while (true) {
            val start = plain.indexOf('{', i); if (start < 0) break
            val end = matchBrace(plain, start)
            if (end < 0) break
            val o = runCatching { JSONObject(plain.substring(start, end + 1)) }.getOrNull()
            i = if (o != null) end + 1 else start + 1
            if (o == null || !(o.has("note") || o.has("title"))) continue
            val title = o.optString("title").trim()
            val state = o.optInt("active_state", 0); val status = o.optInt("status", 0)
            if (state >= 32 || status < 0) { h.skipped += "ColorNote: „${title.ifEmpty { "ohne Titel" }}“ lag im Papierkorb"; continue }
            val color = COLORNOTE[o.optInt("color_index", 0)] ?: 0
            val created = o.optLong("created_date"); val modified = o.optLong("modified_date").takeIf { it > 0 } ?: created
            val text = o.optString("note")
            val folder = if (state == 16) "ColorNote-Archiv" else null
            val reminder = o.optLong("reminder_date").takeIf { it > System.currentTimeMillis() }
            val n = if (o.optInt("type") == 16) {
                InNote(title, checklist = true, items = text.lines().filter { it.isNotBlank() }.map { l -> checkLine(l) ?: (l.trim() to false) },
                    folder = folder, color = color, created = created, modified = modified)
            } else textNote(title, text, folder, color, created, modified)
            h.notes += n.copy(reminder = reminder)
        }
    }

    private fun matchBrace(s: String, start: Int): Int {
        var depth = 0; var q = false; var i = start
        while (i < s.length) {
            val c = s[i]
            if (q) { if (c == '\\') i++ else if (c == '"') q = false }
            else when (c) { '"' -> q = true; '{' -> depth++; '}' -> { depth--; if (depth == 0) return i } }
            i++
        }
        return -1
    }

    // ---------- Simple Notepad (rows read with Android SQLite) ----------

    /** Simple Notepad stores ARGB colours (-1 = none); nearest pastel NoteColors index by hue. */
    fun nearestColor(argb: Int): Int {
        if (argb == -1 || argb == 0) return 0
        val r = (argb shr 16) and 0xFF; val g = (argb shr 8) and 0xFF; val b = argb and 0xFF
        val max = maxOf(r, g, b); val min = minOf(r, g, b)
        if (max - min < 24) return if (max > 230) 0 else 7
        val hue = hue(r, g, b)
        return when {
            hue < 20 || hue >= 330 -> 3   // red/pink
            hue < 45 -> 6                 // orange
            hue < 70 -> 1                 // yellow
            hue < 170 -> 4                // green
            hue < 250 -> 2                // blue
            else -> 5                     // purple
        }
    }

    private fun hue(r: Int, g: Int, b: Int): Float {
        val rf = r / 255f; val gf = g / 255f; val bf = b / 255f
        val max = maxOf(rf, gf, bf); val min = minOf(rf, gf, bf); val d = max - min
        if (d == 0f) return 0f
        val h = when (max) { rf -> ((gf - bf) / d) % 6; gf -> (bf - rf) / d + 2; else -> (rf - gf) / d + 4 } * 60
        return if (h < 0) h + 360 else h
    }
}
