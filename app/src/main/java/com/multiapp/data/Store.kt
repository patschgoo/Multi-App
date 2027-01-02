package com.multiapp.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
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
    /** fields written by a newer app version, kept as they were (JSON object text) */
    val extra: String? = null,
    /** place in „Eigene Reihenfolge“ (dragged by hand); null = after the ordered ones, by creation */
    val order: Long? = null,
    /** priority (features 10C): 0 none, 1 niedrig (blue), 2 mittel (orange), 3 hoch (red) */
    val prio: Int = 0,
) {
    /** @tags typed into the title (features 10C), e.g. „Druckerpapier @büro“ -> [büro], lower case */
    val tags: List<String> get() = TaskTags.of(title)
    /** the title without its @tags (they show as small chips) */
    val plainTitle: String get() = TaskTags.strip(title)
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
    /** photos (files/images, JPEG; encrypted on disk while the note is locked, see NoteVault) */
    val photos: List<String> = emptyList(),
    val modified: Long = System.currentTimeMillis(),
    val reminder: Long? = null,
    /** encrypted text + checklist of a locked note (see NoteVault) */
    val cipher: String? = null,
    /** when the note was made (older notes: their first saved time) */
    val created: Long = modified,
    /** fields written by a newer app version, kept as they were (JSON object text) */
    val extra: String? = null,
    /** voice memo (.m4a next to the photos in files/images), see VoiceMemo */
    val memo: String? = null,
    /** font: 0 Standard, 1 Serif, 2 Mono, 3 Hand; text size: 0 normal, -1 small, 1 large, 2 very large */
    val font: Int = 0,
    val textSize: Int = 0,
    /** in the Archiv: kept forever, not shown in "Alle" or the folders */
    val archived: Boolean = false,
    /** a „Zeichnung“ note (features 9A): the strokes as JSON (see DrawData); photos[0] is its picture */
    val drawing: String? = null,
    /** the sum line (long-run 15B): 0 when prices are found, 1 always, 2 never */
    val sum: Int = 0,
) {
    val locked get() = passHash != null
    /** The first photo (list cover). */
    val image get() = photos.firstOrNull()
    /** Photos and voice memo: the files that belong to this note. */
    val files get() = photos + listOfNotNull(memo)
    /** Deletes the note's photos and voice memo. */
    fun deleteFiles() { files.forEach { File(it).delete() } }
    val displayTitle get() = if (locked && title.isBlank()) "Gesperrte Notiz" else title.ifBlank { (if (checklist) items.firstOrNull()?.title else body.lineSequence().firstOrNull()) ?: "" }.ifBlank { "Ohne Titel" }
}

/** One thing done with an archive: [kind] extract / test / pack; [path] of the archive (empty in old entries); [result] of a test: ok, bad or pw. */
data class ArchiveEntry(val name: String, val info: String, val kind: String, val time: Long = System.currentTimeMillis(), val path: String = "", val result: String = "")

data class Settings(
    val showCard: Boolean = true,
    val cardEvents: Boolean = true,
    val cardTasks: Boolean = true,
    val cardNote: Boolean = true,
    val tileOrder: List<String> = emptyList(),
    /** GEWOHNHEITEN starts hidden: habits are the second tab of Aufgaben, the tile is an extra */
    val hiddenTiles: Set<String> = setOf("GEWOHNHEITEN"),
    /** sort start page tiles by how often they were opened in the last 4 weeks (off by default) */
    val tilesByUse: Boolean = false,
    /** opens per area: area name -> epoch days of the opens in the last 28 days */
    val tileUse: Map<String, List<Int>> = emptyMap(),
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
    /** + menu on the start page: own order of entry keys, hidden keys (null = defaults), sort by use (off by default) */
    val plusOrder: List<String> = emptyList(),
    val plusHidden: Set<String>? = null,
    val plusByUse: Boolean = false,
    val plusUse: Map<String, Int> = emptyMap(),
    /** start page: drag a tile onto another and hold makes a folder (off by default), and the folders made */
    val foldersOn: Boolean = false,
    val folders: List<TileFolder> = emptyList(),
)

/** All app data, kept in memory as Compose state and written as one JSON file. */
object Store {
    private lateinit var file: File
    /** The only thread that writes data.json (one write after the other, newest last). */
    private val io = Executors.newSingleThreadExecutor()
    @Volatile private var loaded = false
    /** True once data.json was read (false while the phone is still locked after a restart). */
    val isLoaded get() = loaded

    /** Version of the data.json format (key "v"); files without it are version 1. */
    const val FORMAT = 2
    /** Wait this long after the last change before writing (many quick changes = one write). */
    private const val SAVE_DELAY = 400L
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val flushTask = Runnable { flush() }
    /** Changes not yet written. */
    @Volatile private var dirty = false
    /** True while data.json could not be read completely and the person has not decided yet: nothing is written. */
    @Volatile private var hold = false
    /** data.json on disk was read without problems (or written by us): only then it becomes a daily safety copy. */
    @Volatile private var diskClean = false
    private var lastSaveError = 0L
    /** Top-level keys of data.json this version does not know (written by a newer version): kept as they are. */
    private var unknownTop = JSONObject()
    /** settings / prefs / look as read, so keys this version does not know survive the next save. */
    private val rawParts = mutableMapOf<String, JSONObject>()

    /** Set when data.json could not be read completely; the start page shows it once. */
    var loadProblem by mutableStateOf<LoadProblem?>(null)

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
    /** habits in Aufgaben (Habits) */
    val habits = mutableStateListOf<Habit>()
    /** trash file name -> when it was deleted */
    val trashTime = java.util.concurrent.ConcurrentHashMap<String, Long>()
    var settings by mutableStateOf(Settings())
    /** settings of the second idea batch (see Prefs) */
    var prefs by mutableStateOf(Prefs())
    var look by mutableStateOf(Look())
    /** deleted notes, kept 30 days: note -> when it was deleted */
    val noteTrash = mutableStateListOf<Pair<Note, Long>>()
    /** Deleted tasks with the time they were deleted; kept 30 days ("Zuletzt gelöscht"). */
    val taskTrash = mutableStateListOf<Pair<Task, Long>>()
    /** deleted habits and events, kept as long as tasks (see ItemTrash) */
    val itemTrash = mutableStateListOf<ItemTrash.Item>()
    var rates by mutableStateOf<Map<String, Double>>(emptyMap())
    var ratesDate by mutableStateOf("")
    var ratesFetched by mutableStateOf(0L)
    /** bumped when calendar data changed so screens reload */
    var calVersion by mutableIntStateOf(0)

    lateinit var app: Context

    @Synchronized
    fun load(ctx: Context) {
        app = ctx.applicationContext
        if (onChanged == null) onChanged = { kinds -> Widgets.requestUpdate(app, kinds) }
        if (loaded) return
        // Before the first unlock after a restart (only an alarm runs then) data.json can't be read yet: wait, never
        // treat that as "no data" (that would put the file aside as damaged)
        if (DirectBoot.locked(ctx)) return
        file = File(ctx.filesDir, "data.json")
        if (!file.exists()) {
            folders.addAll(listOf("Privat", "Arbeit"))
            diskClean = true
            loaded = true
            return
        }
        val o = runCatching { JSONObject(file.readText()) }.getOrNull()
        if (o == null) {
            // Nothing readable (empty, cut off): keep the file aside, start empty and write nothing until the person decided.
            loadProblem = LoadProblem(whole = true, skipped = 0, keptAs = SafeFile.keepBroken(file)?.name)
            hold = true
            folders.addAll(listOf("Privat", "Arbeit"))
        } else {
            val bad = readAll(o)
            if (bad > 0) {
                loadProblem = LoadProblem(whole = false, skipped = bad, keptAs = SafeFile.keepBroken(file)?.name)
                hold = true
            } else diskClean = true
        }
        loaded = true
        afterLoad()
    }

    /** Reads every part and every entry on its own, so one damaged entry does not cost the rest. Returns how many were skipped. */
    private fun readAll(o: JSONObject): Int {
        var bad = 0
        fun part(block: () -> Unit) { runCatching(block).onFailure { bad++ } }
        fun objs(key: String, add: (JSONObject) -> Unit) = part {
            val a = o.optJSONArray(key) ?: return@part
            for (i in 0 until a.length()) runCatching { add(a.getJSONObject(i)) }.onFailure { bad++ }
        }
        fun strs(key: String, add: (String) -> Unit) = part {
            val a = o.optJSONArray(key) ?: return@part
            for (i in 0 until a.length()) runCatching { add(a.getString(i)) }.onFailure { bad++ }
        }
        unknownTop = JSONObject()
        rawParts.clear()
        part { o.keys().forEach { k -> if (k !in KNOWN) unknownTop.put(k, o.get(k)) } }
        objs("tasks") { tasks.add(taskFrom(it)) }
        strs("taskLists") { if (it !in taskLists) taskLists.add(it) }
        objs("notes") { notes.add(noteFrom(it)) }
        strs("folders") { folders.add(Tr.load(it)) }
        objs("templates") {
            templates.add(NoteTemplate(it.optString("n"), it.optBoolean("c"), it.optString("b"), it.optJSONArray("i")?.toStrList() ?: emptyList()))
        }
        strs("calc") { calcHistory.add(it) }
        objs("archives") {
            archives.add(ArchiveEntry(it.getString("name"), it.optString("info"), it.optString("kind"), it.optLong("time"), it.optString("path"), it.optString("result")))
        }
        objs("localEvents") { localEvents.add(LocalEvent.from(it)) }
        objs("backupJobs") { backupJobs.add(BackupJob.from(it)) }
        objs("servers") { servers.add(com.multiapp.data.net.ServerConf.from(it)) }
        objs("habits") { habits.add(Habit.from(it)) }
        objs("trash") {
            val n = it.getString("n")
            trash.add(n to it.getString("p"))
            if (it.has("t")) trashTime[n] = it.getLong("t")
        }
        part {
            o.optJSONObject("settings")?.let { s ->
                rawParts["settings"] = s
                settings = Settings(
                    showCard = s.optBoolean("showCard", true), cardEvents = s.optBoolean("cardEvents", true), cardTasks = s.optBoolean("cardTasks", true),
                    cardNote = s.optBoolean("cardNote", true),
                    tileOrder = s.optJSONArray("tileOrder")?.toStrList() ?: emptyList(),
                    hiddenTiles = (s.optJSONArray("hidden")?.toStrList()?.toSet() ?: emptySet()) + (if (s.has("hidden2")) emptySet() else setOf("BIBLIOTHEK")) + (if (s.has("hidden3")) emptySet() else setOf("MUSIK")) + (if (s.has("hidden4")) emptySet() else setOf("GEWOHNHEITEN")),
                    tilesByUse = s.optBoolean("tilesByUse", false),
                    tileUse = s.optJSONObject("tileUse")?.let { u -> u.keys().asSequence().associateWith { k -> u.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.optInt(it) } } ?: emptyList() } } ?: emptyMap(),
                    cardCountdown = s.optBoolean("cardCd", true),
                    countdownIds = s.optJSONArray("cdIds")?.toStrList()?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet(),
                    themeMode = s.optInt("theme"), black = s.optBoolean("black"), accent = s.optInt("accent"),
                    customAccent = s.optInt("customAccent", 0xFF3755C3.toInt()), backupPw = s.optBoolean("backupPw"), calView = s.optInt("calView"),
                    fileSort = s.optInt("fileSort"), fileDesc = s.optBoolean("fileDesc"), showHidden = s.optBoolean("showHidden"), fileGrid = s.optBoolean("fileGrid"),
                    lastCal = if (s.has("lastCal") && !s.isNull("lastCal")) s.optLong("lastCal") else null,
                    ratesAuto = s.optBoolean("ratesAuto", false),
                    plusOrder = s.optJSONArray("plusOrder")?.toStrList() ?: emptyList(),
                    plusHidden = s.optJSONArray("plusHidden")?.toStrList()?.toSet(),
                    plusByUse = s.optBoolean("plusByUse", false),
                    plusUse = s.optJSONObject("plusUse")?.let { u -> u.keys().asSequence().associateWith { k -> u.optInt(k) } } ?: emptyMap(),
                    foldersOn = s.optBoolean("foldersOn", false), folders = TileFolders.from(s.optJSONArray("folders")),
                )
            }
        }
        part { o.optJSONObject("prefs")?.let { rawParts["prefs"] = it }; prefs = Prefs.from(o.optJSONObject("prefs")) }
        part { o.optJSONObject("look")?.let { rawParts["look"] = it }; look = Look.from(o.optJSONObject("look")) }
        objs("noteTrash") { noteTrash.add(noteFrom(it.getJSONObject("n")) to it.optLong("t")) }
        objs("taskTrash") { taskTrash.add(taskFrom(it.getJSONObject("t")) to it.optLong("at")) }
        objs("itemTrash") { itemTrash.add(ItemTrash.from(it)) }
        itemTrash.filter { it.at < System.currentTimeMillis() - TASK_TRASH_DAYS * 86_400_000L }.takeIf { it.isNotEmpty() }?.let { old ->
            itemTrash.removeAll(old); file.parentFile?.let { ItemTrash.dropFiles(it, old) }
        }
        taskTrash.removeAll { it.second < System.currentTimeMillis() - TASK_TRASH_DAYS * 86_400_000L }
        val cut = System.currentTimeMillis() - 30L * 86_400_000L
        // Expired notes take their photo and earlier versions with them (as "Endgültig löschen" does)
        noteTrash.filter { it.second < cut }.forEach { (n, _) -> n.deleteFiles(); NoteVersions.drop(n.id) }
        noteTrash.removeAll { it.second < cut }
        part { o.optJSONObject("rates")?.let { r -> rates = r.keys().asSequence().associateWith { r.getDouble(it) } } }
        ratesDate = o.optString("ratesDate")
        ratesFetched = o.optLong("ratesFetched")
        return bad
    }

    /** Top-level keys this version writes in [json]. */
    private val KNOWN = setOf("v", "tasks", "taskLists", "notes", "folders", "templates", "calc", "archives", "servers", "localEvents",
        "backupJobs", "habits", "trash", "settings", "prefs", "look", "noteTrash", "taskTrash", "itemTrash", "rates", "ratesDate", "ratesFetched")

    /** Tidying after data was read: no note history for locked notes, old done tasks (when switched on). */
    private fun afterLoad() {
        widgetPrint = widgetState()
        val locked = notes.filter { it.locked }.map { it.id } + noteTrash.filter { it.first.locked }.map { it.first.id }
        val ctx = app
        io.execute { runCatching { NoteVersions.dropAll(ctx, locked) } }
        if (prefs.purgeDone) purgeOldDone()
    }

    /** Saves a moment after the last change, in the background. Can be called from any thread. */
    fun save() {
        if (!loaded) return
        dirty = true
        main.removeCallbacks(flushTask)
        main.postDelayed(flushTask, SAVE_DELAY)
        changed()
    }

    /** Writes waiting changes now (e.g. when the app goes to the background). */
    fun flush() {
        if (Looper.myLooper() != Looper.getMainLooper()) { main.post(flushTask); return }
        main.removeCallbacks(flushTask)
        NoteVersions.flush()
        if (!loaded || hold || !dirty) return
        dirty = false
        // The JSON is built on the writer thread from a read-only snapshot taken now (typing stays smooth);
        // the single writer thread keeps the order of writes.
        if (::app.isInitialized) runCatching { Sync.touched(app) }
        val snap = Snapshot.takeSnapshot()
        write { try { snap.enter { json() } } finally { snap.dispose() } }
    }

    /**
     * For broadcast receivers (a tick in a notification while the app is closed): writes waiting changes and waits
     * until they are on disk (at most 5 s), so Android can't end the process before. Can be called from any thread
     * (widget receivers call it from a background thread): off the main thread the write is started on the main
     * thread and this waits until it has really been handed over and finished.
     */
    fun flushSync() {
        val end = System.nanoTime() + 5_000_000_000L
        if (Looper.myLooper() == Looper.getMainLooper()) flush()
        else {
            val started = java.util.concurrent.CountDownLatch(1)
            main.post { try { flush() } finally { started.countDown() } }
            runCatching { started.await(5, java.util.concurrent.TimeUnit.SECONDS) }
        }
        val left = (end - System.nanoTime()).coerceAtLeast(1L)
        runCatching { io.submit { }.get(left, java.util.concurrent.TimeUnit.NANOSECONDS) }
    }

    /** Hands [text] to the writer thread: temp file, synced, renamed; the first write of a day keeps a safety copy first. */
    private fun write(build: () -> String) {
        val f = file
        val clean = diskClean
        diskClean = true
        io.execute {
            try {
                val text = build()
                if (clean) runCatching { DailyCopies.maybeKeep(f, DailyCopies.dir(f.parentFile ?: f)) }
                SafeFile.write(f, text.toByteArray())
            } catch (e: Exception) {
                main.post {
                    dirty = true
                    val now = System.currentTimeMillis()
                    if (now - lastSaveError > 60_000L && ::app.isInitialized) {
                        lastSaveError = now
                        com.multiapp.ui.toast(app, "Speichern fehlgeschlagen – ist der Speicher voll?")
                    }
                }
            }
        }
    }

    /** Everything as one JSON text (also used for backups). Read the lists on the main thread, or use [jsonForBackup]. */
    fun json(): String {
        val o = JSONObject()
        o.put("v", FORMAT)
        o.put("tasks", JSONArray(tasks.map { taskTo(it) }))
        o.put("taskLists", JSONArray(taskLists.toList()))
        o.put("notes", JSONArray(notes.map { noteTo(it) }))
        o.put("folders", JSONArray(folders.map { Tr.store(it) }))
        o.put("templates", JSONArray(templates.map { JSONObject().put("n", it.name).put("c", it.checklist).put("b", it.body).put("i", JSONArray(it.items)) }))
        o.put("calc", JSONArray(calcHistory.takeLast(200)))
        o.put("archives", JSONArray(archives.takeLast(150).map {
            JSONObject().put("name", it.name).put("info", it.info).put("kind", it.kind).put("time", it.time).put("path", it.path).put("result", it.result)
        }))
        o.put("servers", JSONArray(servers.map { it.toJson() }))
        o.put("localEvents", JSONArray(localEvents.map { it.toJson() }))
        o.put("backupJobs", JSONArray(backupJobs.map { it.toJson() }))
        o.put("habits", JSONArray(habits.map { it.toJson() }))
        o.put("trash", JSONArray(trash.map { JSONObject().put("n", it.first).put("p", it.second).put("t", trashTime[it.first] ?: System.currentTimeMillis()) }))
        val s = settings
        o.put("settings", JSONObject().put("showCard", s.showCard).put("cardEvents", s.cardEvents)
            .put("cardTasks", s.cardTasks).put("cardNote", s.cardNote)
            .put("tileOrder", JSONArray(s.tileOrder)).put("hidden", JSONArray(s.hiddenTiles.toList())).put("hidden2", true).put("hidden3", true).put("hidden4", true)
            .put("tilesByUse", s.tilesByUse).put("tileUse", JSONObject().also { o2 -> s.tileUse.forEach { (k, v) -> o2.put(k, JSONArray(v)) } })
            .put("cardCd", s.cardCountdown).put("cdIds", JSONArray(s.countdownIds.map { it.toString() }))
            .put("theme", s.themeMode).put("black", s.black).put("accent", s.accent).put("customAccent", s.customAccent).put("backupPw", s.backupPw).put("calView", s.calView)
            .put("fileSort", s.fileSort).put("fileDesc", s.fileDesc).put("showHidden", s.showHidden).put("fileGrid", s.fileGrid).put("lastCal", s.lastCal ?: JSONObject.NULL).put("ratesAuto", s.ratesAuto)
            .put("plusOrder", JSONArray(s.plusOrder)).put("plusHidden", s.plusHidden?.let { JSONArray(it.toList()) } ?: JSONObject.NULL)
            .put("plusByUse", s.plusByUse).put("plusUse", JSONObject().also { o2 -> s.plusUse.forEach { (k, v) -> o2.put(k, v) } })
            .put("foldersOn", s.foldersOn).put("folders", TileFolders.toJson(s.folders))
            .keepUnknown("settings"))
        o.put("prefs", prefs.toJson().keepUnknown("prefs"))
        o.put("look", look.toJson().keepUnknown("look"))
        o.put("noteTrash", JSONArray(noteTrash.map { JSONObject().put("n", noteTo(it.first)).put("t", it.second) }))
        o.put("taskTrash", JSONArray(taskTrash.map { JSONObject().put("t", taskTo(it.first)).put("at", it.second) }))
        o.put("itemTrash", JSONArray(itemTrash.map { it.toJson() }))
        o.put("rates", JSONObject().also { r -> rates.forEach { (k, v) -> r.put(k, v) } })
        o.put("ratesDate", ratesDate)
        o.put("ratesFetched", ratesFetched)
        unknownTop.keys().forEach { k -> if (!o.has(k)) o.put(k, unknownTop.get(k)) }
        return o.toString()
    }

    /** Adds the keys of the part as it was read that this version does not write itself. */
    private fun JSONObject.keepUnknown(part: String): JSONObject {
        val raw = rawParts[part] ?: return this
        raw.keys().forEach { k -> if (!has(k)) put(k, raw.get(k)) }
        return this
    }

    /** [json] from any thread: off the main thread it reads one consistent state of all lists. */
    fun jsonForBackup(): String {
        if (Looper.myLooper() == Looper.getMainLooper()) return json()
        val snap = Snapshot.takeSnapshot()
        try { return snap.enter { json() } } finally { snap.dispose() }
    }

    /** The data format version of a data.json / backup text (1 = before versions were written). */
    fun formatOf(text: String): Int = runCatching { JSONObject(text).optInt("v", 1) }.getOrDefault(1)

    /**
     * Replaces all data with [text] (a backup or a safety copy) and writes it at once. Throws if [text] is not readable at all.
     * The data as it was before is kept as "data-vorher.json". Returns how many entries could not be read.
     * [single]: [text] is the present state with single entries put back (they count as changes for the Abgleich).
     */
    fun restore(text: String, single: Boolean = false): Int {
        val o = JSONObject(text) // throws if it is not a backup
        main.removeCallbacks(flushTask)
        // alarms of the items being replaced must not ring (the restored ones are set again afterwards)
        if (::app.isInitialized) Reminders.cancelAll(app)
        val before = file
        if (diskClean) io.execute { DailyCopies.keepBeforeRestore(before, DailyCopies.dir(before.parentFile ?: before)) }
        tasks.clear(); taskLists.clear(); notes.clear(); folders.clear(); templates.clear(); calcHistory.clear(); archives.clear(); trash.clear(); trashTime.clear(); servers.clear(); localEvents.clear(); backupJobs.clear(); habits.clear(); noteTrash.clear(); taskTrash.clear(); itemTrash.clear()
        settings = Settings(); prefs = Prefs(); look = Look()
        val bad = readAll(o)
        loaded = true
        hold = false
        loadProblem = null
        afterLoad()
        dirty = true
        if (!single && ::app.isInitialized) runCatching { Sync.onRestored(app) }
        flush()
        changed(Widgets.EVERYTHING)
        return bad
    }

    /** The person chose "So weitermachen" after a damaged data.json: write again from now on. */
    fun continueAfterProblem() {
        loadProblem = null
        if (!hold) return
        hold = false
        dirty = true
        flush()
    }

    /** Moves done tasks finished more than 90 days ago to the task Papierkorb. Returns how many. */
    fun purgeOldDone(now: Long = System.currentTimeMillis()): Int {
        val old = TaskCleanup.oldDone(tasks.toList(), now)
        if (old.isEmpty()) return 0
        val ids = old.map { it.id }.toSet()
        tasks.removeAll { it.id in ids }
        old.forEach { taskTrash.add(0, it to now) }
        save()
        return old.size
    }

    // ---------- tasks ----------
    /** „Eigene Reihenfolge“: the tasks with these ids get their place in this order (one save). */
    fun setTaskOrder(ids: List<Long>) {
        ids.forEachIndexed { pos, id ->
            val i = tasks.indexOfFirst { it.id == id }
            if (i >= 0 && tasks[i].order != pos.toLong()) tasks[i] = tasks[i].copy(order = pos.toLong())
        }
        save()
    }

    fun upsertTask(t: Task) {
        val i = tasks.indexOfFirst { it.id == t.id }
        val wasDone = i >= 0 && tasks[i].done
        if (i >= 0) tasks[i] = t else tasks.add(t)
        // Completing a repeating task creates the next one, like Microsoft To Do.
        val rule = RepeatRule.of(t.repeat)
        val plan = if (rule != null && t.done && !wasDone) rule.after(t.dueDate ?: LocalDate.now(), LocalDate.now()) else null
        // ticked off, unticked and ticked again: the next one exists already, so no second copy
        val already = plan != null && tasks.any { o ->
            o.id != t.id && !o.done && o.title == t.title && o.list == t.list && o.due == plan.first.toEpochDay() && o.repeat != null
        }
        if (rule != null && plan != null && !already) {
            val (nextDue, nextRule) = plan
            val base = t.dueDate ?: LocalDate.now()
            // the reminder keeps its clock time on the new day (also across a summer/winter time change)
            val zone = java.time.ZoneId.systemDefault()
            val nextReminder = t.reminder?.let { r ->
                val at = java.time.Instant.ofEpochMilli(r).atZone(zone)
                val offset = java.time.temporal.ChronoUnit.DAYS.between(base, at.toLocalDate())
                nextDue.plusDays(offset).atTime(at.toLocalTime()).atZone(zone).toInstant().toEpochMilli()
            }
            // the same number on every device, so ticking it on two of them makes one new task (Abgleich)
            val same = SyncDoc.idOf("${t.id}/${nextDue.toEpochDay()}")
            val next = t.copy(id = if (tasks.none { it.id == same }) same else System.nanoTime(), done = false, doneAt = null, due = nextDue.toEpochDay(), repeat = nextRule,
                reminder = nextReminder, myDay = null, steps = t.steps.map { it.copy(done = false) }, created = System.currentTimeMillis())
            tasks.add(next)
            if (::app.isInitialized) Reminders.schedule(app, next)
            if (::app.isInitialized) runCatching { Triggers.copy(app, t.id, next.id) }
            // the next one keeps the attachments (p6 5A)
            if (::app.isInitialized) { val a = app; Thread { Attachments.copy(a, Attachments.taskKey(t.id), Attachments.taskKey(next.id)) }.start() }
        }
        // ticked anywhere (start page, calendar, notification …): its alarm goes; changed time: set again
        if (::app.isInitialized) Reminders.schedule(app, t)
        if (::app.isInitialized && t.done != wasDone && Triggers.of(t.id).isNotEmpty()) runCatching { Triggers.arm(app) }
        save()
    }

    fun setNoteReminder(n: Note, at: Long?) {
        val i = notes.indexOfFirst { it.id == n.id }
        if (i < 0) return
        notes[i] = notes[i].copy(reminder = at)
        save()
        if (::app.isInitialized) Reminders.schedule(app, notes[i])
    }

    /** Lets home screen widgets refresh after data changes; null = what changed is found out by [widgetKinds]. */
    var onChanged: ((Set<Widgets.Kind>?) -> Unit)? = null
    private fun changed(kinds: Set<Widgets.Kind>? = null) { onChanged?.invoke(kinds) }

    /** What the widgets show, as it was at the last widget update (speed 1C: only widgets whose part changed are drawn again). */
    private class WidgetPrint(val tasks: Long, val notes: Long, val habits: Long, val cal: Long, val settings: Settings, val prefs: Prefs,
        val look: Look)
    @Volatile private var widgetPrint: WidgetPrint? = null

    /** Entries are replaced, never changed in place: their identities tell whether a list changed (cheap, no deep compare). */
    private fun ids(vararg lists: List<Any?>): Long {
        var h = 17L
        lists.forEach { l -> h = h * 31 + l.size; l.forEach { h = h * 31 + System.identityHashCode(it) } }
        return h
    }

    /** Changes when tasks, notes, habits or own events change (for the Abgleich). Main thread. */
    fun contentPrint(): Long = ids(tasks, taskLists, notes, folders, habits, localEvents)

    private fun widgetState() = WidgetPrint(ids(tasks, taskLists), ids(notes, folders), ids(habits), ids(localEvents) * 31 + calVersion,
        // how often areas were opened changes all the time and no widget shows it
        settings.copy(tileUse = emptyMap(), plusUse = emptyMap()), prefs, look)

    /** The kinds of widget content that changed since the last call (called by Widgets on the main thread). */
    fun widgetKinds(): Set<Widgets.Kind> {
        if (!loaded) return Widgets.DATA
        val now = runCatching { widgetState() }.getOrNull() ?: return Widgets.DATA
        val was = widgetPrint
        widgetPrint = now
        if (was == null) return Widgets.DATA
        val k = HashSet<Widgets.Kind>()
        if (now.tasks != was.tasks) k += Widgets.Kind.TASKS
        if (now.notes != was.notes) k += Widgets.Kind.NOTES
        if (now.habits != was.habits) k += Widgets.Kind.HABITS
        if (now.cal != was.cal) k += Widgets.Kind.CALENDAR
        if (now.settings != was.settings || now.prefs != was.prefs) k += Widgets.Kind.SETTINGS
        if (now.settings.countdownIds != was.settings.countdownIds) k += Widgets.Kind.COUNTDOWN
        val s = now.settings; val o = was.settings
        // the widgets' colours follow the app's (theme, black, accent) and Einstellungen › Widgets (look)
        if (now.look != was.look || s.themeMode != o.themeMode || s.black != o.black || s.accent != o.accent || s.customAccent != o.customAccent)
            k += Widgets.Kind.LOOK
        return k
    }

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

    const val TASK_TRASH_DAYS = 30

    // ---------- notes ----------
    fun upsertNote(n: Note) {
        val i = notes.indexOfFirst { it.id == n.id }
        val m = n.copy(modified = System.currentTimeMillis())
        if (i >= 0) {
            val old = notes[i]
            // Locked notes have no history: locking deletes it, so no readable copy of the text stays behind.
            if (m.locked) { if (!old.locked) NoteVersions.drop(m.id) }
            else if (prefs.noteVersions && ::app.isInitialized && old.cipher == null && !old.locked && (old.body != m.body || old.title != m.title || old.items != m.items))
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
        if (keep) noteTrash.add(0, n to System.currentTimeMillis()) else { n.deleteFiles(); NoteVersions.drop(n.id) }
        save()
        return keep
    }

    fun restoreNote(id: Long) {
        val e = noteTrash.firstOrNull { it.first.id == id } ?: return
        noteTrash.remove(e); notes.add(e.first)
        e.first.folder?.let { if (it !in folders) folders.add(it) }
        save()
        if (::app.isInitialized && e.first.reminder != null) Reminders.schedule(app, e.first)
    }

    fun purgeNote(id: Long) {
        val e = noteTrash.firstOrNull { it.first.id == id } ?: return
        noteTrash.remove(e); e.first.deleteFiles(); NoteVersions.drop(id); save()
    }

    fun addCalc(entry: String) { calcHistory.add(entry); save() }
    fun addArchive(e: ArchiveEntry) { archives.add(e); save() }
    /** The last thing done with the archive at [path] (unpacked, tested …), or null. */
    fun lastArchive(path: String): ArchiveEntry? = archives.lastOrNull { it.path == path }
    /** The last test result of the archive at [path] (ok, bad, pw), only if the file didn't change since. */
    fun archiveTest(f: java.io.File): String? = archives.lastOrNull { it.path == f.absolutePath && it.kind == "test" }
        ?.takeIf { it.time >= f.lastModified() }?.result?.ifEmpty { "ok" }

    fun hash(pw: String): String =
        MessageDigest.getInstance("SHA-256").digest(("multiapp:" + pw).toByteArray()).joinToString("") { "%02x".format(it) }

    // ---------- json helpers ----------
    private fun stepsTo(l: List<Step>) = JSONArray(l.map { JSONObject().put("t", it.title).put("d", it.done) })
    private fun stepsFrom(a: JSONArray?): List<Step> {
        val r = mutableListOf<Step>()
        a?.forEachObj { r.add(Step(it.getString("t"), it.optBoolean("d"))) }
        return r
    }

    internal fun taskTo(t: Task) = JSONObject().put("id", t.id).put("title", t.title).put("list", Tr.store(t.list))
        .put("imp", t.important).put("myDay", t.myDay ?: JSONObject.NULL).put("due", t.due ?: JSONObject.NULL)
        .put("rem", t.reminder ?: JSONObject.NULL).put("done", t.done).put("doneAt", t.doneAt ?: JSONObject.NULL)
        .put("steps", stepsTo(t.steps)).put("note", t.note).put("created", t.created).put("rep", t.repeat ?: JSONObject.NULL)
        .put("ord", t.order ?: JSONObject.NULL)
        .apply { if (t.prio != 0) put("pr", t.prio) }
        .withExtra(t.extra)

    internal fun taskFrom(o: JSONObject) = Task(
        id = o.getLong("id"), title = o.getString("title"), list = o.optStringOrNull("list")?.let { Tr.load(it) } ?: Task.DEFAULT_LIST,
        important = o.optBoolean("imp"), myDay = o.optLongOrNull("myDay"), due = o.optLongOrNull("due"),
        reminder = o.optLongOrNull("rem"), done = o.optBoolean("done"), doneAt = o.optLongOrNull("doneAt"),
        steps = stepsFrom(o.optJSONArray("steps")), note = o.optString("note"), created = o.optLong("created"),
        repeat = o.optStringOrNull("rep"), extra = o.extraKeys(TASK_KEYS), order = o.optLongOrNull("ord"),
        prio = o.optInt("pr", 0).coerceIn(0, 3),
    )

    fun noteTo(n: Note) = JSONObject().put("id", n.id).put("title", n.title).put("body", n.body)
        .put("folder", n.folder?.let { Tr.store(it) } ?: JSONObject.NULL).put("color", n.color).put("pinned", n.pinned)
        .put("pass", n.passHash ?: JSONObject.NULL).put("check", n.checklist).put("items", stepsTo(n.items))
        .put("image", n.image ?: JSONObject.NULL).put("photos", JSONArray(n.photos)).put("modified", n.modified).put("rem", n.reminder ?: JSONObject.NULL)
        .put("enc", n.cipher ?: JSONObject.NULL).put("created", n.created)
        .apply { n.memo?.let { put("memo", it) }; if (n.font != 0) put("font", n.font); if (n.textSize != 0) put("fs", n.textSize); if (n.archived) put("arch", true); n.drawing?.let { put("draw", it) }; if (n.sum != 0) put("sum", n.sum) }
        .withExtra(n.extra)

    fun noteFrom(o: JSONObject) = Note(
        id = o.getLong("id"), title = o.optString("title"), body = o.optString("body"),
        folder = o.optStringOrNull("folder")?.let { Tr.load(it) }, color = o.optInt("color"), pinned = o.optBoolean("pinned"),
        passHash = o.optStringOrNull("pass"), checklist = o.optBoolean("check"), items = stepsFrom(o.optJSONArray("items")),
        photos = o.optJSONArray("photos")?.toStrList() ?: listOfNotNull(o.optStringOrNull("image")), modified = o.optLong("modified"), reminder = o.optLongOrNull("rem"),
        cipher = o.optStringOrNull("enc"), created = o.optLong("created", o.optLong("modified")), extra = o.extraKeys(NOTE_KEYS),
        memo = o.optStringOrNull("memo"), font = o.optInt("font"), textSize = o.optInt("fs"), archived = o.optBoolean("arch"),
        drawing = o.optStringOrNull("draw"), sum = o.optInt("sum"),
    )

    private val TASK_KEYS = setOf("id", "title", "list", "imp", "myDay", "due", "rem", "done", "doneAt", "steps", "note", "created", "rep", "ord", "pr")
    private val NOTE_KEYS = setOf("id", "title", "body", "folder", "color", "pinned", "pass", "check", "items", "image", "photos", "modified", "rem", "enc", "created", "memo", "font", "fs", "arch", "draw", "sum")

    /** Keys of [this] not in [known] as JSON text (fields of a newer version), or null. */
    private fun JSONObject.extraKeys(known: Set<String>): String? {
        var x: JSONObject? = null
        keys().forEach { k -> if (k !in known) x = (x ?: JSONObject()).put(k, get(k)) }
        return x?.toString()
    }

    private fun JSONObject.withExtra(extra: String?): JSONObject {
        if (extra != null) runCatching { val e = JSONObject(extra); e.keys().forEach { k -> if (!has(k)) put(k, e.get(k)) } }
        return this
    }
}

private fun JSONArray.forEachObj(f: (JSONObject) -> Unit) { for (i in 0 until length()) f(getJSONObject(i)) }
private fun JSONArray.toStrList(): List<String> = (0 until length()).map { getString(it) }
private fun JSONObject.optLongOrNull(k: String): Long? = if (isNull(k) || !has(k)) null else optLong(k)
private fun JSONObject.optStringOrNull(k: String): String? = if (isNull(k) || !has(k)) null else optString(k)
