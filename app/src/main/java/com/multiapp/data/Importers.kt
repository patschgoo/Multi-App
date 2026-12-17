package com.multiapp.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.CalendarContract
import android.provider.DocumentsContract
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Text file picked or found in a folder. */
data class TextDoc(val name: String, val text: String, val modified: Long)

/** One VEVENT from an .ics file. Times are epoch millis; all-day events use UTC midnight like CalendarContract. */
data class IcsEvent(
    val title: String, val location: String, val description: String,
    val start: Long, val end: Long, val allDay: Boolean, val tz: String, val rrule: String?,
)

data class WritableCal(val id: Long, val name: String, val account: String, val primary: Boolean)

/**
 * Imports from other apps' export files and shared text. Other apps' data can't be read
 * directly without root, so everything comes in as files or text.
 */
object Importers {
    private val TEXT_EXT = setOf("txt", "md", "text", "csv", "log")

    // ---------- Notizen ----------

    fun readText(ctx: Context, uri: Uri): String =
        ctx.contentResolver.openInputStream(uri)?.use { ins ->
            val bytes = ins.readBytes()
            // Simple Notepad and Windows editors may write UTF-16 or a UTF-8 BOM.
            when {
                bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> String(bytes, Charsets.UTF_16LE).drop(1)
                bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> String(bytes, Charsets.UTF_16BE).drop(1)
                else -> String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
            }
        } ?: ""

    fun docsFromFiles(ctx: Context, uris: List<Uri>): List<TextDoc> = uris.mapNotNull { u ->
        runCatching {
            val name = ArchiveOps.displayName(ctx, u) ?: "Notiz"
            TextDoc(name, readText(ctx, u), System.currentTimeMillis())
        }.getOrNull()
    }

    /** All text files in a picked folder and its subfolders. */
    fun docsFromTree(ctx: Context, tree: Uri): List<TextDoc> {
        val out = mutableListOf<TextDoc>()
        fun walk(docId: String, depth: Int) {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
            val proj = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )
            ctx.contentResolver.query(children, proj, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0); val name = c.getString(1) ?: continue; val mime = c.getString(2)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) { if (depth < 4) walk(id, depth + 1); continue }
                    if (name.substringAfterLast('.', "").lowercase() !in TEXT_EXT && mime?.startsWith("text/") != true) continue
                    val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
                    runCatching { out += TextDoc(name, readText(ctx, uri), c.getLong(3).takeIf { it > 0 } ?: System.currentTimeMillis()) }
                }
            }
        }
        walk(DocumentsContract.getTreeDocumentId(tree), 0)
        return out
    }

    fun folderName(tree: Uri): String =
        DocumentsContract.getTreeDocumentId(tree).substringAfterLast(':').substringAfterLast('/').ifBlank { "Import" }

    /** One note per file; "[ ]"/"☐" lines make a checklist. Must run on the main thread. */
    fun addNotes(docs: List<TextDoc>, folder: String?): Int {
        docs.forEach { d ->
            val title = d.name.substringBeforeLast('.').trim()
            val lines = d.text.lines().filter { it.isNotBlank() }
            val boxes = lines.mapNotNull { checkLine(it) }
            val n = if (lines.isNotEmpty() && boxes.size == lines.size)
                Note(title = title, checklist = true, items = boxes.map { Step(it.first, it.second) }, folder = folder, modified = d.modified)
            else Note(title = title, body = d.text.trimEnd(), folder = folder, modified = d.modified)
            Store.notes.add(n)
        }
        if (folder != null && folder !in Store.folders) Store.folders.add(folder)
        Store.save()
        return docs.size
    }

    private val CHECK = Regex("""^\s*(?:[-*•]\s*)?(\[( |x|X)]|☐|☑|✓|✔)\s*(.*)$""")

    /** "[x] Milch" → ("Milch", true); null if the line has no checkbox. */
    fun checkLine(line: String): Pair<String, Boolean>? {
        val m = CHECK.find(line) ?: return null
        val mark = m.groupValues[1]
        return m.groupValues[3].trim() to (mark.contains('x', true) || mark in setOf("☑", "✓", "✔"))
    }

    // ---------- Aufgaben ----------

    private val BULLET = Regex("""^\s*(?:[-*•–]|\d+[.)])\s+""")

    /** One task per non-empty line; bullets and numbers are removed, "[x]" marks a task as done. */
    fun parseTasks(text: String): List<Pair<String, Boolean>> = text.lines().mapNotNull { raw ->
        val line = raw.trim()
        if (line.isEmpty()) return@mapNotNull null
        checkLine(line)?.takeIf { it.first.isNotEmpty() } ?: line.replace(BULLET, "").trim().takeIf { it.isNotEmpty() }?.let { it to false }
    }

    /** Must run on the main thread. */
    fun addTasks(items: List<Pair<String, Boolean>>, list: String): Int {
        val now = System.currentTimeMillis()
        items.forEachIndexed { i, (title, done) ->
            Store.tasks.add(Task(id = System.nanoTime() + i, title = title, list = list, done = done, doneAt = if (done) now else null, created = now + i))
        }
        if (list != Task.DEFAULT_LIST && list !in Store.taskLists) Store.taskLists.add(list)
        Store.save()
        return items.size
    }

    // ---------- Kalender (.ics) ----------

    fun parseIcs(text: String): List<IcsEvent> {
        // Unfold continuation lines (RFC 5545: CRLF followed by space or tab).
        val lines = text.replace("\r\n", "\n").replace("\r", "\n").replace(Regex("\n[ \t]"), "").lines()
        val out = mutableListOf<IcsEvent>()
        var cur: MutableMap<String, Pair<Map<String, String>, String>>? = null
        for (l in lines) {
            when {
                l.equals("BEGIN:VEVENT", true) -> cur = mutableMapOf()
                l.equals("END:VEVENT", true) -> { cur?.let { toEvent(it)?.let(out::add) }; cur = null }
                cur != null && ':' in l -> {
                    val head = l.substringBefore(':'); val value = l.substringAfter(':')
                    val parts = head.split(';')
                    val params = parts.drop(1).associate { it.substringBefore('=').uppercase() to it.substringAfter('=').trim('"') }
                    val key = parts[0].uppercase()
                    if (key !in cur) cur[key] = params to value
                }
            }
        }
        return out
    }

    private fun unescape(s: String) = s.replace("\\n", "\n").replace("\\N", "\n").replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\")

    private fun toEvent(p: Map<String, Pair<Map<String, String>, String>>): IcsEvent? {
        val (sp, sv) = p["DTSTART"] ?: return null
        val allDay = sp["VALUE"] == "DATE" || sv.length == 8
        val start = parseTime(sp, sv) ?: return null
        val endMs = p["DTEND"]?.let { (ep, ev) -> parseTime(ep, ev)?.second }
            ?: p["DURATION"]?.second?.let { start.second + durationMs(it) }
        val end = endMs?.takeIf { it > start.second } ?: (start.second + if (allDay) 86_400_000L else 3_600_000L)
        return IcsEvent(
            title = unescape(p["SUMMARY"]?.second ?: "").ifBlank { "Termin" },
            location = unescape(p["LOCATION"]?.second ?: ""),
            description = unescape(p["DESCRIPTION"]?.second ?: ""),
            start = start.second, end = end, allDay = allDay, tz = start.third, rrule = p["RRULE"]?.second,
        )
    }

    /** "PT1H30M", "P1D", "P2W" → millis (0 if unreadable). */
    private fun durationMs(d: String): Long = runCatching {
        val w = Regex("""P(\d+)W""").find(d)
        if (w != null) w.groupValues[1].toLong() * 7 * 86_400_000L else Duration.parse(d).toMillis()
    }.getOrDefault(0L)

    /** Returns (unused, epoch millis, time zone id). */
    private fun parseTime(params: Map<String, String>, v: String): Triple<Unit, Long, String>? = runCatching {
        if (params["VALUE"] == "DATE" || v.length == 8) {
            val d = LocalDate.parse(v.take(8), DateTimeFormatter.BASIC_ISO_DATE)
            Triple(Unit, d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), "UTC")
        } else {
            val t = LocalDateTime.parse(v.take(15), DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
            val zone = when {
                v.endsWith("Z") -> ZoneOffset.UTC
                params["TZID"] != null -> runCatching { ZoneId.of(params["TZID"]) }.getOrDefault(ZoneId.systemDefault())
                else -> ZoneId.systemDefault()
            }
            Triple(Unit, t.atZone(zone).toInstant().toEpochMilli(), if (zone == ZoneOffset.UTC) "UTC" else zone.id)
        }
    }.getOrNull()

    fun writableCalendars(ctx: Context): List<WritableCal> {
        if (!CalendarRepo.canWrite(ctx)) return emptyList()
        val proj = arrayOf(
            CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME, CalendarContract.Calendars.IS_PRIMARY,
        )
        val sel = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ${CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR} AND ${CalendarContract.Calendars.VISIBLE} = 1"
        val out = mutableListOf<WritableCal>()
        runCatching {
            ctx.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, proj, sel, null, null)?.use { c ->
                while (c.moveToNext()) out += WritableCal(c.getLong(0), c.getString(1) ?: "Kalender", c.getString(2) ?: "", c.getInt(3) == 1)
            }
        }
        return out.sortedByDescending { it.primary }
    }

    /** Inserts the events; returns how many were saved. */
    fun insertEvents(ctx: Context, cal: Long, events: List<IcsEvent>): Int {
        var n = 0
        events.forEach { e ->
            val v = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, cal)
                put(CalendarContract.Events.TITLE, e.title)
                put(CalendarContract.Events.EVENT_LOCATION, e.location)
                put(CalendarContract.Events.DESCRIPTION, e.description)
                put(CalendarContract.Events.DTSTART, e.start)
                put(CalendarContract.Events.EVENT_TIMEZONE, e.tz)
                if (e.allDay) put(CalendarContract.Events.ALL_DAY, 1)
                if (e.rrule != null) {
                    // Repeating events need DURATION instead of DTEND.
                    put(CalendarContract.Events.RRULE, e.rrule)
                    val mins = (e.end - e.start) / 60_000
                    put(CalendarContract.Events.DURATION, if (e.allDay) "P${maxOf(1, mins / 1440)}D" else "PT${maxOf(1, mins)}M")
                } else put(CalendarContract.Events.DTEND, e.end)
            }
            if (runCatching { ctx.contentResolver.insert(CalendarContract.Events.CONTENT_URI, v) }.getOrNull() != null) n++
        }
        Store.calVersion++
        return n
    }
}
