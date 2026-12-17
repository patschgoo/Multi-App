package com.multiapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate
import java.util.concurrent.Executors

data class Step(val title: String, val done: Boolean = false)

data class Task(
    val id: Long = System.nanoTime(),
    val title: String,
    val list: String = DEFAULT_LIST,
    val important: Boolean = false,
    /** epochDay of the day it was added to "Mein Tag". */
    val myDay: Long? = null,
    /** due date as epochDay */
    val due: Long? = null,
    val reminder: Long? = null,
    /** [Repeat] key; when a repeating task is done, the next one is created. */
    val repeat: String? = null,
    val done: Boolean = false,
    val doneAt: Long? = null,
    val steps: List<Step> = emptyList(),
    val note: String = "",
    val created: Long = System.currentTimeMillis(),
) {
    val dueDate: LocalDate? get() = due?.let { LocalDate.ofEpochDay(it) }
    val inMyDay: Boolean get() = myDay == LocalDate.now().toEpochDay()
    val overdue: Boolean get() = !done && due != null && due < LocalDate.now().toEpochDay()
    /** Shown on the start page and in "Mein Tag" logic: due today/overdue or in My Day. */
    val forToday: Boolean get() = !done && (inMyDay || (due != null && due <= LocalDate.now().toEpochDay()))

    companion object { const val DEFAULT_LIST = "Aufgaben" }
}

data class Note(
    val id: Long = System.nanoTime(),
    val title: String = "",
    val body: String = "",
    val folder: String? = null,
    val color: Int = 0,
    val pinned: Boolean = false,
    val passHash: String? = null,
    val checklist: Boolean = false,
    val items: List<Step> = emptyList(),
    val image: String? = null,
    val modified: Long = System.currentTimeMillis(),
    val reminder: Long? = null,
    /** encrypted text + checklist of a locked note (see NoteVault) */
    val cipher: String? = null,
    /** when the note was made (older notes: their first saved time) */
    val created: Long = modified,
) {
    val locked get() = passHash != null
    val displayTitle get() = title.ifBlank { (if (checklist) items.firstOrNull()?.title else body.lineSequence().firstOrNull()) ?: "" }.ifBlank { "Ohne Titel" }
}

data class ArchiveEntry(val name: String, val info: String, val kind: String, val time: Long = System.currentTimeMillis())

data class Settings(
    val showCard: Boolean = true,
    val cardEvents: Boolean = true,
    val cardTasks: Boolean = true,
    val cardNote: Boolean = true,
    val tileOrder: List<String> = emptyList(),
    val hiddenTiles: Set<String> = emptySet(),
    val cardCountdown: Boolean = true,
    /** Calendar event ids picked by hand for the countdown. */
    val countdownIds: Set<Long> = emptySet(),
    /** 0 = like the system, 1 = light, 2 = dark */
    val themeMode: Int = 0,
    /** true black backgrounds in dark mode (OLED) */
    val black: Boolean = false,
    /** index into ui.Accents; ui.Accents.size = own colour [customAccent] */
    val accent: Int = 0,
    /** own accent colour (ARGB) picked in Settings */
    val customAccent: Int = 0xFF3755C3.toInt(),
    /** password-protect backups (asked each time a backup is made) */
    val backupPw: Boolean = false,
    /** calendar view: 0 Monat, 1 Woche, 2 Liste */
    val calView: Int = 0,
    /** Dateien: sort 0 Name, 1 Datum, 2 Größe, 3 Typ */
    val fileSort: Int = 0,
    val fileDesc: Boolean = false,
    val showHidden: Boolean = false,
    val fileGrid: Boolean = false,
    /** calendar id last used for a new event (LocalCal.ID = offline calendar) */
    val lastCal: Long? = null,
    /** load currency rates from the ECB by itself (online, off by default) */
    val ratesAuto: Boolean = false,
)

/** All app data, kept in memory as Compose state and written as one JSON file. */
object Store {
    private lateinit var file: File
    private val io = Executors.newSingleThreadExecutor()
    private var loaded = false

    val tasks = mutableStateListOf<Task>()
    val taskLists = mutableStateListOf<String>()
    val notes = mutableStateListOf<Note>()
    val folders = mutableStateListOf<String>()
    val templates = mutableStateListOf<NoteTemplate>()
    val calcHistory = mutableStateListOf<String>()
    val archives = mutableStateListOf<ArchiveEntry>()
    /** trash file name -> original absolute path */
    val trash = mutableStateListOf<Pair<String, String>>()
    /** offline calendar (LocalCal) */
    val localEvents = mutableStateListOf<LocalEvent>()
    /** backup jobs (CloudBackup) */
    val backupJobs = mutableStateListOf<BackupJob>()
    /** saved network servers (passwords sealed with the Android Keystore) */
    val servers = mutableStateListOf<com.multiapp.data.net.ServerConf>()
    /** trash file name -> when it was deleted */
    val trashTime = java.util.concurrent.ConcurrentHashMap<String, Long>()
    var settings by mutableStateOf(Settings())
    /** settings of the second idea batch (see Prefs) */
    var prefs by mutableStateOf(Prefs())
    var look by mutableStateOf(Look())
    /** deleted notes, kept 30 days: note -> when it was deleted */
    val noteTrash = mutableStateListOf<Pair<Note, Long>>()
    /** Deleted tasks with the time they were deleted; kept 7 days ("Zuletzt gelöscht"). */
    val taskTrash = mutableStateListOf<Pair<Task, Long>>()
    var rates by mutableStateOf<Map<String, Double>>(emptyMap())
    var ratesDate by mutableStateOf("")
    var ratesFetched by mutableStateOf(0L)
    /** bumped when calendar data changed so screens reload */
    var calVersion by mutableIntStateOf(0)

    lateinit var app: Context

    @Synchronized
    fun load(ctx: Context) {
        app = ctx.applicationContext
        if (onChanged == null) onChanged = { Widgets.requestUpdate(app) }
        if (loaded) return
        file = File(ctx.filesDir, "data.json")
        loaded = true
        if (!file.exists()) {
            folders.addAll(listOf("Privat", "Arbeit"))
            return
        }
        runCatching {
            val o = JSONObject(file.readText())
            o.optJSONArray("tasks")?.forEachObj { tasks.add(taskFrom(it)) }
            o.optJSONArray("taskLists")?.forEachStr { taskLists.add(it) }
            o.optJSONArray("notes")?.forEachObj { notes.add(noteFrom(it)) }
            o.optJSONArray("folders")?.forEachStr { folders.add(it) }
            o.optJSONArray("templates")?.forEachObj {
                templates.add(NoteTemplate(it.optString("n"), it.optBoolean("c"), it.optString("b"), it.optJSONArray("i")?.toStrList() ?: emptyList()))
            }
            o.optJSONArray("calc")?.forEachStr { calcHistory.add(it) }
            o.optJSONArray("archives")?.forEachObj {
                archives.add(ArchiveEntry(it.getString("name"), it.optString("info"), it.optString("kind"), it.optLong("time")))
            }
            o.optJSONArray("localEvents")?.forEachObj { runCatching { localEvents.add(LocalEvent.from(it)) } }
            o.optJSONArray("backupJobs")?.forEachObj { runCatching { backupJobs.add(BackupJob.from(it)) } }
            o.optJSONArray("servers")?.forEachObj { runCatching { servers.add(com.multiapp.data.net.ServerConf.from(it)) } }
            o.optJSONArray("trash")?.forEachObj {
                trash.add(it.getString("n") to it.getString("p"))
                if (it.has("t")) trashTime[it.getString("n")] = it.getLong("t")
            }
            o.optJSONObject("settings")?.let { s ->
                settings = Settings(
                    s.optBoolean("showCard", true), s.optBoolean("cardEvents", true), s.optBoolean("cardTasks", true),
                    s.optBoolean("cardNote", true),
                    s.optJSONArray("tileOrder")?.toStrList() ?: emptyList(),
                    s.optJSONArray("hidden")?.toStrList()?.toSet() ?: emptySet(),
                    s.optBoolean("cardCd", true),
                    s.optJSONArray("cdIds")?.toStrList()?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet(),
                    s.optInt("theme"), s.optBoolean("black"), s.optInt("accent"), s.optInt("customAccent", 0xFF3755C3.toInt()), s.optBoolean("backupPw"), s.optInt("calView"),
                    s.optInt("fileSort"), s.optBoolean("fileDesc"), s.optBoolean("showHidden"), s.optBoolean("fileGrid"),
                    if (s.has("lastCal") && !s.isNull("lastCal")) s.optLong("lastCal") else null,
                    s.optBoolean("ratesAuto", false),
                )
            }
            prefs = Prefs.from(o.optJSONObject("prefs"))
            look = Look.from(o.optJSONObject("look"))
            o.optJSONArray("noteTrash")?.forEachObj { noteTrash.add(noteFrom(it.getJSONObject("n")) to it.optLong("t")) }
            o.optJSONArray("taskTrash")?.forEachObj { taskTrash.add(taskFrom(it.getJSONObject("t")) to it.optLong("at")) }
            taskTrash.removeAll { it.second < System.currentTimeMillis() - TASK_TRASH_DAYS * 86_400_000L }
            val cut = System.currentTimeMillis() - 30L * 86_400_000L
            noteTrash.removeAll { it.second < cut }
            o.optJSONObject("rates")?.let { r -> rates = r.keys().asSequence().associateWith { r.getDouble(it) } }
            ratesDate = o.optString("ratesDate")
            ratesFetched = o.optLong("ratesFetched")
        }
    }

    fun save() {
        if (!loaded) return
        val text = json()
        val f = file
        io.execute {
            val tmp = File(f.parentFile, "data.json.tmp")
            tmp.writeText(text)
            tmp.renameTo(f)
        }
        changed()
    }

    /** Everything as one JSON text (also used for backups). */
    fun json(): String {
        val o = JSONObject()
        o.put("tasks", JSONArray(tasks.map { taskTo(it) }))
        o.put("taskLists", JSONArray(taskLists.toList()))
        o.put("notes", JSONArray(notes.map { noteTo(it) }))
        o.put("folders", JSONArray(folders.toList()))
        o.put("templates", JSONArray(templates.map { JSONObject().put("n", it.name).put("c", it.checklist).put("b", it.body).put("i", JSONArray(it.items)) }))
        o.put("calc", JSONArray(calcHistory.takeLast(200)))
        o.put("archives", JSONArray(archives.takeLast(50).map {
            JSONObject().put("name", it.name).put("info", it.info).put("kind", it.kind).put("time", it.time)
        }))
        o.put("servers", JSONArray(servers.map { it.toJson() }))
        o.put("localEvents", JSONArray(localEvents.map { it.toJson() }))
        o.put("backupJobs", JSONArray(backupJobs.map { it.toJson() }))
        o.put("trash", JSONArray(trash.map { JSONObject().put("n", it.first).put("p", it.second).put("t", trashTime[it.first] ?: System.currentTimeMillis()) }))
        val s = settings
        o.put("settings", JSONObject().put("showCard", s.showCard).put("cardEvents", s.cardEvents)
            .put("cardTasks", s.cardTasks).put("cardNote", s.cardNote)
            .put("tileOrder", JSONArray(s.tileOrder)).put("hidden", JSONArray(s.hiddenTiles.toList()))
            .put("cardCd", s.cardCountdown).put("cdIds", JSONArray(s.countdownIds.map { it.toString() }))
            .put("theme", s.themeMode).put("black", s.black).put("accent", s.accent).put("customAccent", s.customAccent).put("backupPw", s.backupPw).put("calView", s.calView)
            .put("fileSort", s.fileSort).put("fileDesc", s.fileDesc).put("showHidden", s.showHidden).put("fileGrid", s.fileGrid).put("lastCal", s.lastCal ?: JSONObject.NULL).put("ratesAuto", s.ratesAuto))
        o.put("prefs", prefs.toJson())
        o.put("look", look.toJson())
        o.put("noteTrash", JSONArray(noteTrash.map { JSONObject().put("n", noteTo(it.first)).put("t", it.second) }))
        o.put("taskTrash", JSONArray(taskTrash.map { JSONObject().put("t", taskTo(it.first)).put("at", it.second) }))
        o.put("rates", JSONObject().also { r -> rates.forEach { (k, v) -> r.put(k, v) } })
        o.put("ratesDate", ratesDate)
        o.put("ratesFetched", ratesFetched)
        return o.toString()
    }

    /** Replaces all data with [text] (a backup) and saves it. */
    fun restore(text: String) {
        JSONObject(text) // throws if it is not a backup
        // alarms of the items being replaced must not ring (the restored ones are set again afterwards)
        if (::app.isInitialized) Reminders.cancelAll(app)
        file.writeText(text)
        tasks.clear(); taskLists.clear(); notes.clear(); folders.clear(); templates.clear(); calcHistory.clear(); archives.clear(); trash.clear(); trashTime.clear(); servers.clear(); localEvents.clear(); backupJobs.clear(); noteTrash.clear(); taskTrash.clear()
        settings = Settings(); prefs = Prefs(); look = Look()
        loaded = false
        load(app)
        changed()
    }

    // ---------- tasks ----------
    fun upsertTask(t: Task) {
        val i = tasks.indexOfFirst { it.id == t.id }
        val wasDone = i >= 0 && tasks[i].done
        if (i >= 0) tasks[i] = t else tasks.add(t)
        // Completing a repeating task creates the next one, like Microsoft To Do.
        val rule = RepeatRule.of(t.repeat)
        val plan = if (rule != null && t.done && !wasDone) rule.after(t.dueDate ?: LocalDate.now(), LocalDate.now()) else null
        if (rule != null && plan != null) {
            val (nextDue, nextRule) = plan
            val base = t.dueDate ?: LocalDate.now()
            val shift = java.time.temporal.ChronoUnit.DAYS.between(base, nextDue) * 86_400_000L
            val next = t.copy(id = System.nanoTime(), done = false, doneAt = null, due = nextDue.toEpochDay(), repeat = nextRule,
                reminder = t.reminder?.plus(shift), myDay = null, steps = t.steps.map { it.copy(done = false) }, created = System.currentTimeMillis())
            tasks.add(next)
            if (::app.isInitialized) Reminders.schedule(app, next)
        }
        // ticked anywhere (start page, calendar, notification …): its alarm goes; changed time: set again
        if (::app.isInitialized) Reminders.schedule(app, t)
        save()
    }

    fun setNoteReminder(n: Note, at: Long?) {
        val i = notes.indexOfFirst { it.id == n.id }
        if (i < 0) return
        notes[i] = notes[i].copy(reminder = at)
        save()
        if (::app.isInitialized) Reminders.schedule(app, notes[i])
    }

    /** Lets home screen widgets refresh after data changes. */
    var onChanged: (() -> Unit)? = null
    private fun changed() { onChanged?.invoke() }

    /** Deletes a task; it stays under "Zuletzt gelöscht" for [TASK_TRASH_DAYS] days. */
    fun deleteTask(id: Long) {
        tasks.firstOrNull { it.id == id }?.let { taskTrash.add(0, it to System.currentTimeMillis()); if (::app.isInitialized) Reminders.cancel(app, it) }
        tasks.removeAll { it.id == id }; save()
    }

    fun restoreTask(id: Long) {
        val e = taskTrash.firstOrNull { it.first.id == id } ?: return
        taskTrash.remove(e)
        if (e.first.list != Task.DEFAULT_LIST && e.first.list !in taskLists) taskLists.add(e.first.list)
        tasks.add(e.first); save()
        if (::app.isInitialized) Reminders.schedule(app, e.first)
    }

    const val TASK_TRASH_DAYS = 7

    // ---------- notes ----------
    fun upsertNote(n: Note) {
        val i = notes.indexOfFirst { it.id == n.id }
        val m = n.copy(modified = System.currentTimeMillis())
        if (i >= 0) {
            val old = notes[i]
            if (prefs.noteVersions && ::app.isInitialized && old.cipher == null && !old.locked && (old.body != m.body || old.title != m.title || old.items != m.items))
                NoteVersions.keep(app, old)
            notes[i] = m
        } else notes.add(m)
        save()
    }

    /** Deletes a note: into the note Papierkorb when that is on, else for good. Returns true if it can be restored. */
    fun deleteNote(id: Long, forGood: Boolean = false): Boolean {
        val n = notes.firstOrNull { it.id == id } ?: return false
        if (::app.isInitialized) Reminders.cancel(app, n)
        notes.removeAll { it.id == id }
        val keep = prefs.noteTrash && !forGood
        if (keep) noteTrash.add(0, n to System.currentTimeMillis()) else { n.image?.let { File(it).delete() }; NoteVersions.drop(n.id) }
        save()
        return keep
    }

    fun restoreNote(id: Long) {
        val e = noteTrash.firstOrNull { it.first.id == id } ?: return
        noteTrash.remove(e); notes.add(e.first); save()
        if (::app.isInitialized && e.first.reminder != null) Reminders.schedule(app, e.first)
    }

    fun purgeNote(id: Long) {
        val e = noteTrash.firstOrNull { it.first.id == id } ?: return
        noteTrash.remove(e); e.first.image?.let { File(it).delete() }; NoteVersions.drop(id); save()
    }

    fun addCalc(entry: String) { calcHistory.add(entry); save() }
    fun addArchive(e: ArchiveEntry) { archives.add(e); save() }

    fun hash(pw: String): String =
        MessageDigest.getInstance("SHA-256").digest(("multiapp:" + pw).toByteArray()).joinToString("") { "%02x".format(it) }

    // ---------- json helpers ----------
    private fun stepsTo(l: List<Step>) = JSONArray(l.map { JSONObject().put("t", it.title).put("d", it.done) })
    private fun stepsFrom(a: JSONArray?): List<Step> {
        val r = mutableListOf<Step>()
        a?.forEachObj { r.add(Step(it.getString("t"), it.optBoolean("d"))) }
        return r
    }

    private fun taskTo(t: Task) = JSONObject().put("id", t.id).put("title", t.title).put("list", t.list)
        .put("imp", t.important).put("myDay", t.myDay ?: JSONObject.NULL).put("due", t.due ?: JSONObject.NULL)
        .put("rem", t.reminder ?: JSONObject.NULL).put("done", t.done).put("doneAt", t.doneAt ?: JSONObject.NULL)
        .put("steps", stepsTo(t.steps)).put("note", t.note).put("created", t.created).put("rep", t.repeat ?: JSONObject.NULL)

    private fun taskFrom(o: JSONObject) = Task(
        id = o.getLong("id"), title = o.getString("title"), list = o.optString("list", Task.DEFAULT_LIST),
        important = o.optBoolean("imp"), myDay = o.optLongOrNull("myDay"), due = o.optLongOrNull("due"),
        reminder = o.optLongOrNull("rem"), done = o.optBoolean("done"), doneAt = o.optLongOrNull("doneAt"),
        steps = stepsFrom(o.optJSONArray("steps")), note = o.optString("note"), created = o.optLong("created"),
        repeat = o.optStringOrNull("rep"),
    )

    fun noteTo(n: Note) = JSONObject().put("id", n.id).put("title", n.title).put("body", n.body)
        .put("folder", n.folder ?: JSONObject.NULL).put("color", n.color).put("pinned", n.pinned)
        .put("pass", n.passHash ?: JSONObject.NULL).put("check", n.checklist).put("items", stepsTo(n.items))
        .put("image", n.image ?: JSONObject.NULL).put("modified", n.modified).put("rem", n.reminder ?: JSONObject.NULL)
        .put("enc", n.cipher ?: JSONObject.NULL).put("created", n.created)

    fun noteFrom(o: JSONObject) = Note(
        id = o.getLong("id"), title = o.optString("title"), body = o.optString("body"),
        folder = o.optStringOrNull("folder"), color = o.optInt("color"), pinned = o.optBoolean("pinned"),
        passHash = o.optStringOrNull("pass"), checklist = o.optBoolean("check"), items = stepsFrom(o.optJSONArray("items")),
        image = o.optStringOrNull("image"), modified = o.optLong("modified"), reminder = o.optLongOrNull("rem"),
        cipher = o.optStringOrNull("enc"), created = o.optLong("created", o.optLong("modified")),
    )
}

private fun JSONArray.forEachObj(f: (JSONObject) -> Unit) { for (i in 0 until length()) f(getJSONObject(i)) }
private fun JSONArray.forEachStr(f: (String) -> Unit) { for (i in 0 until length()) f(getString(i)) }
private fun JSONArray.toStrList(): List<String> = (0 until length()).map { getString(it) }
private fun JSONObject.optLongOrNull(k: String): Long? = if (isNull(k) || !has(k)) null else optLong(k)
private fun JSONObject.optStringOrNull(k: String): String? = if (isNull(k) || !has(k)) null else optString(k)
