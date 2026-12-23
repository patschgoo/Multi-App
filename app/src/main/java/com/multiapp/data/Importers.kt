package com.multiapp.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.CalendarContract
import android.provider.DocumentsContract

/** Text file picked or found in a folder. */
data class TextDoc(val name: String, val text: String, val modified: Long)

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

    private val CHECK = Regex("""^\s*(?:[-*•]\s*)?(\[( |x|X)]|☐|❏|❑|☑|✓|✔)\s*(.*)$""")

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

    /** A list copied from Microsoft To Do: steps, stars, days and done come along; tasks of a „Mein Tag“ copy go into their own lists. Main thread. */
    fun addToDo(copy: ToDoText.Copy, list: String): Int {
        val now = System.currentTimeMillis()
        copy.items.forEachIndexed { i, t ->
            val l = t.list ?: list
            Store.tasks.add(Task(id = System.nanoTime() + i, title = t.title, list = l, important = t.important, due = t.due?.toEpochDay(), steps = t.steps,
                done = t.done, doneAt = if (t.done) now else null, created = now + i))
            if (l != Task.DEFAULT_LIST && l !in Store.taskLists) Store.taskLists.add(l)
        }
        Store.save()
        return copy.items.size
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

    fun parseIcs(text: String): List<IcsEvent> = Ics.parse(text)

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

    /** Result of an import: new, updated (same UID imported before) and refused events. */
    data class ImportResult(val added: Int, val updated: Int, val refused: Int)

    /**
     * Inserts the events into a phone calendar, or into the offline calendar ([LocalCal.ID]).
     * An event whose UID was imported before is updated instead of added again. The offline calendar
     * refuses repeat rules it can't show.
     */
    fun insertEvents(ctx: Context, cal: Long, events: List<IcsEvent>): ImportResult =
        if (cal == LocalCal.ID) insertLocal(ctx, events) else insertSystem(ctx, cal, events)

    private fun insertLocal(ctx: Context, events: List<IcsEvent>): ImportResult {
        var added = 0; var updated = 0; var refused = 0
        val p = Store.prefs
        for (e in events) {
            val rule = e.rrule?.let { LocalCal.normalizeRule(it, e.start, e.allDay) }
            if (e.rrule != null && rule == null) { refused++; continue }
            val old = e.uid?.let { u -> Store.localEvents.firstOrNull { it.uid == u } }
            val rem = old?.reminders ?: e.alarms.ifEmpty { null } ?: if (e.allDay) listOfNotNull(p.allDayRem.takeIf { it >= 0 }) else p.evReminders
            val one = LocalEvent(old?.id ?: System.nanoTime(), e.title, e.location, e.description, e.start, e.end, e.allDay, rule,
                old?.color ?: e.color, rem, e.uid)
            // left-out dates of a series
            val le = if (rule != null && e.exdates.isNotEmpty()) LocalCal.withEx(one, e.exdates, null) else one
            val i = Store.localEvents.indexOfFirst { it.id == le.id }
            if (i >= 0) { Store.localEvents[i] = le; updated++ } else { Store.localEvents.add(le); added++ }
            LocalCal.scheduleNext(ctx, le)
        }
        Store.save(); Store.calVersion++
        return ImportResult(added, updated, refused)
    }

    private fun existing(ctx: Context, cal: Long, uid: String): Long? = runCatching {
        ctx.contentResolver.query(CalendarContract.Events.CONTENT_URI, arrayOf(CalendarContract.Events._ID),
            "${CalendarContract.Events.CALENDAR_ID} = ? AND ${CalendarContract.Events.UID_2445} = ? AND ${CalendarContract.Events.DELETED} = 0",
            arrayOf(cal.toString(), uid), null)?.use { c -> if (c.moveToFirst()) c.getLong(0) else null }
    }.getOrNull()

    private fun insertSystem(ctx: Context, cal: Long, events: List<IcsEvent>): ImportResult {
        var added = 0; var updated = 0
        events.forEach { e ->
            val v = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, cal)
                put(CalendarContract.Events.TITLE, e.title)
                put(CalendarContract.Events.EVENT_LOCATION, e.location)
                put(CalendarContract.Events.DESCRIPTION, e.description)
                put(CalendarContract.Events.DTSTART, e.start)
                put(CalendarContract.Events.EVENT_TIMEZONE, e.tz)
                put(CalendarContract.Events.ALL_DAY, if (e.allDay) 1 else 0)
                if (e.uid != null) put(CalendarContract.Events.UID_2445, e.uid)
                if (e.color != null) put(CalendarContract.Events.EVENT_COLOR, e.color)
                if (e.rrule != null) {
                    // Repeating events need DURATION instead of DTEND.
                    put(CalendarContract.Events.RRULE, e.rrule)
                    val mins = (e.end - e.start) / 60_000
                    put(CalendarContract.Events.DURATION, if (e.allDay) "P${maxOf(1, mins / 1440)}D" else "PT${maxOf(1, mins)}M")
                    putNull(CalendarContract.Events.DTEND)
                    val ex = Ics.exdateValue(e)
                    if (ex != null) put(CalendarContract.Events.EXDATE, ex) else putNull(CalendarContract.Events.EXDATE)
                } else {
                    put(CalendarContract.Events.DTEND, e.end)
                    putNull(CalendarContract.Events.RRULE); putNull(CalendarContract.Events.DURATION)
                }
            }
            val old = e.uid?.let { existing(ctx, cal, it) }
            if (old != null) {
                if (runCatching { ctx.contentResolver.update(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, old), v, null, null) }.getOrDefault(0) > 0) updated++
            } else {
                // some calendar apps don't take the UID column from other apps: then insert without it
                val uri = runCatching { ctx.contentResolver.insert(CalendarContract.Events.CONTENT_URI, v) }.getOrNull()
                    ?: if (e.uid != null || e.color != null) runCatching { v.remove(CalendarContract.Events.UID_2445); v.remove(CalendarContract.Events.EVENT_COLOR); ctx.contentResolver.insert(CalendarContract.Events.CONTENT_URI, v) }.getOrNull() else null
                if (uri != null) {
                    added++
                    // reminders only come from the copy in a Sicherung; .ics files are read without them
                    e.alarms.forEach { m -> runCatching {
                        ctx.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, ContentValues().apply {
                            put(CalendarContract.Reminders.EVENT_ID, ContentUris.parseId(uri)); put(CalendarContract.Reminders.MINUTES, m)
                            put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                        })
                    } }
                }
            }
        }
        Store.calVersion++
        return ImportResult(added, updated, 0)
    }
}
