package com.multiapp.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import java.io.File

/**
 * Takes notes, tasks and appointments over from other apps' export and backup files (see [ForeignFormats]).
 * Works offline. Notes and tasks that are already there (same title and text) are not added twice,
 * so the same file can be imported again safely.
 */
object ForeignImport {
    private const val MAX_FILE = 300L * 1024 * 1024

    /** Reads the picked file. Runs on a background thread. */
    fun read(ctx: Context, uri: Uri, password: String? = null): Haul {
        val name = ArchiveOps.displayName(ctx, uri) ?: "Import"
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { ins ->
            val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(64 * 1024); var n = 0L
            while (true) { val r = ins.read(buf); if (r < 0) break; n += r; if (n > MAX_FILE) error("Die Datei ist größer als 300 MB."); out.write(buf, 0, r) }
            out.toByteArray()
        } ?: error("Die Datei lässt sich nicht öffnen.")
        val h = ForeignFormats.parse(name, bytes, password)
        h.sqlite?.let { db -> runCatching { simpleNotepad(ctx, db, h) }.onFailure { h.skipped += "Simple Notepad: Datenbank nicht lesbar" } }
        return h
    }

    /** Simple Notepad keeps everything in simple_notepad.db (inside the .snz backup ZIP). */
    private fun simpleNotepad(ctx: Context, data: ByteArray, h: Haul) {
        val f = File(ctx.cacheDir, "import-${System.nanoTime()}.db")
        try {
            f.writeBytes(data)
            SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                fun tables() = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
                val have = tables()
                if ("NOTES" !in have) { h.skipped += "Simple Notepad: keine Notizen in der Datei"; return }
                val folders = if ("FOLDERS" in have) db.rawQuery("SELECT _id, folder FROM FOLDERS", null).use { c ->
                    buildMap { while (c.moveToNext()) put(c.getLong(0), c.getString(1)) }
                } else emptyMap()
                val checks = if ("CHECKLISTS" in have) db.rawQuery("SELECT _id, item, state, striked FROM CHECKLISTS ORDER BY _id, pos", null).use { c ->
                    val m = mutableMapOf<Long, MutableList<Pair<String, Boolean>>>()
                    while (c.moveToNext()) m.getOrPut(c.getLong(0)) { mutableListOf() } += (c.getString(1) ?: "").trim() to (c.getInt(2) == 1 || c.getInt(3) == 1)
                    m
                } else emptyMap()
                val cols = db.rawQuery("PRAGMA table_info(NOTES)", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(1)) } }
                fun pick(name: String) = if (name in cols) name else "NULL"
                db.rawQuery("SELECT _id, title, body, lastModified, ${pick("color")}, ${pick("folderId")}, ${pick("reminder")}, ${pick("type")}, " +
                    "${pick("locked")}, ${pick("protected")} IS NOT NULL FROM NOTES", null).use { c ->
                    while (c.moveToNext()) {
                        val id = c.getLong(0); val title = (c.getString(1) ?: "").trim()
                        if (c.getInt(8) != 0 || c.getInt(9) != 0) { h.locked += title; continue }
                        val folder = folders[c.getLong(5)]?.takeIf { c.getLong(5) != 1L && it.isNotBlank() }
                        val modified = c.getDouble(3).toLong()
                        val color = if (c.isNull(4)) 0 else ForeignFormats.nearestColor(c.getInt(4))
                        val reminder = c.getLong(6).takeIf { it > System.currentTimeMillis() }
                        val items = checks[id]
                        val n = if (!items.isNullOrEmpty())
                            InNote(title, checklist = true, items = items.orEmpty(), folder = folder, color = color, created = modified, modified = modified)
                        else ForeignFormats.textNote(title, c.getString(2) ?: "", folder, color, modified, modified)
                        h.notes += n.copy(reminder = reminder)
                    }
                }
            }
        } finally { f.delete(); File(f.path + "-journal").delete() }
    }

    data class Result(val notes: Int, val tasks: Int, val twice: Int, val folders: List<String>, val lists: List<String>,
        val noteIds: Set<Long> = emptySet(), val taskIds: Set<Long> = emptySet())

    /** „Alles angekommen?“ (6A): what the file has, and how much of it really is in the app now. After [apply], on the main thread. */
    fun rows(h: Haul): List<Move.Row> {
        val notes = Store.notes.filter { !it.locked }.groupBy { noteKey(it.title, it.body, it.items.map { s -> s.title to s.done }) }
        val tasks = Store.tasks.map { it.list + "\u0000" + it.title.trim().lowercase() }.toSet()
        fun note(n: InNote) = notes[noteKey(n.title, n.body, n.items)]
        val (checks, plain) = h.notes.partition { it.checklist }
        val folders = h.notes.mapNotNull { it.folder?.trim()?.take(60) }.distinct()
        val lists = h.tasks.map { listName(it) }.distinct()
        val rem = h.notes.filter { it.reminder != null }
        return listOf(
            Move.Row("Notizen", plain.size + h.locked.size, plain.count { note(it) != null }),
            Move.Row("Checklisten", checks.size, checks.count { note(it) != null }),
            Move.Row("Ordner", folders.size, folders.count { it in Store.folders }),
            Move.Row("Erinnerungen", rem.size, rem.count { n -> note(n)?.any { it.reminder == n.reminder } == true }),
            Move.Row("Aufgaben", h.tasks.size, h.tasks.count { listName(it) + "\u0000" + it.title.trim().lowercase() in tasks }),
            Move.Row("Listen", lists.size, lists.count { it == Task.DEFAULT_LIST || it in Store.taskLists }),
        ).filter { it.inFile != 0 }
    }

    private fun listName(t: InTask): String = t.list?.trim()?.take(60)?.ifEmpty { null } ?: Task.DEFAULT_LIST

    private fun noteKey(title: String, body: String, items: List<Pair<String, Boolean>>) =
        title.trim().lowercase() + "\u0000" + body.trim().lowercase() + "\u0000" + items.joinToString("\u0001") { it.first.trim().lowercase() }

    /** Adds the notes and tasks to the app. Must run on the main thread (Store lists). */
    fun apply(ctx: Context, h: Haul): Result {
        val haveNotes = Store.notes.filter { !it.locked }.map { noteKey(it.title, it.body, it.items.map { s -> s.title to s.done }) }.toMutableSet()
        val haveTasks = Store.tasks.map { it.list + "\u0000" + it.title.trim().lowercase() }.toMutableSet()
        var twice = 0; var notes = 0; var tasks = 0
        val noteIds = mutableSetOf<Long>(); val taskIds = mutableSetOf<Long>()
        val newFolders = linkedSetOf<String>(); val newLists = linkedSetOf<String>()
        val now = System.currentTimeMillis()
        h.notes.forEachIndexed { i, n ->
            if (!haveNotes.add(noteKey(n.title, n.body, n.items))) { twice++; return@forEachIndexed }
            val mod = n.modified.takeIf { it > 0 } ?: now
            val note = Note(id = System.nanoTime() + i, title = n.title, body = n.body, folder = n.folder?.trim()?.take(60), color = n.color.coerceIn(0, 7),
                pinned = n.pinned, checklist = n.checklist, items = n.items.map { Step(it.first, it.second) }, modified = mod,
                created = n.created.takeIf { it > 0 } ?: mod, reminder = n.reminder)
            Store.notes.add(note); notes++; noteIds += note.id
            note.folder?.let { if (it !in Store.folders) { Store.folders.add(it); newFolders += it } }
            if (note.reminder != null) Reminders.schedule(ctx, note)
        }
        h.tasks.forEachIndexed { i, t ->
            val list = listName(t)
            if (!haveTasks.add(list + "\u0000" + t.title.trim().lowercase())) { twice++; return@forEachIndexed }
            val id = System.nanoTime() + i
            Store.tasks.add(Task(id = id, title = t.title, list = list, important = t.important, due = t.due, done = t.done,
                doneAt = t.doneAt, steps = t.steps.map { Step(it.first, it.second) }, note = t.note, created = t.created.takeIf { it > 0 } ?: (now + i)))
            tasks++; taskIds += id
            if (list != Task.DEFAULT_LIST && list !in Store.taskLists) { Store.taskLists.add(list); newLists += list }
        }
        Store.save()
        return Result(notes, tasks, twice, newFolders.toList(), newLists.toList(), noteIds, taskIds)
    }
}
