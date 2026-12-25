package com.multiapp.data

import com.multiapp.ui.Mod
import org.json.JSONArray
import org.json.JSONObject

/** What an old app holds, sorted by what Multi-App does with it (picked 2026-12-25, 2C). */
enum class OldArea(val title: String, val mod: Mod) {
    NOTES("Notizen", Mod.NOTIZEN), TASKS("Aufgaben", Mod.AUFGABEN), CAL("Kalender", Mod.KALENDER), ALARMS("Wecker", Mod.UHR),
    FILES("Dateien und Fotos", Mod.DATEIEN)
}

/** The way its things come over. */
enum class OldWay {
    /** a backup or export file */
    FILE,
    /** Microsoft To Do: one list after the other through „Kopie senden“ */
    COPY,
    /** the phone's calendar, which Multi-App reads anyway */
    CALENDAR,
    /** the alarm reader */
    READ,
    /** nothing to move: the app only showed what is on the phone */
    NOTHING,
}

/** An app the guide knows. [steps]: what to do there; [file]: what its backup file is called; [web]: the export is made on this page. */
class OldApp(
    val pkg: String, val name: String, val area: OldArea, val way: OldWay, val what: String, val lost: String = "",
    val time: String = "2 Minuten", val steps: List<String> = emptyList(), val file: Regex? = null, val web: String? = null,
    /** stays on the tidy-up page's „Bitte behalten“, with this reason */
    val keep: String? = null,
)

object OldApps {
    const val NOTEPAD = "org.mightyfrog.android.simplenotepad"
    const val TODO = "com.microsoft.todos"
    const val CALENDAR = "com.google.android.calendar"
    const val FILE_MANAGER = "com.alphainventor.filemanager"
    private const val TAKEOUT = "https://takeout.google.com"
    private val TAKEOUT_ZIP = Regex("""(?i)takeout-.*\.zip""")

    val all = listOf(
        OldApp(NOTEPAD, "Simple Notepad", OldArea.NOTES, OldWay.FILE, "Notizen, Checklisten, Ordner, Farben und Erinnerungen kommen mit.",
            "Mit Passwort gesperrte Notizen", steps = listOf("Simple Notepad öffnen", "Dort: Menü › Einstellungen › Sichern › „Sicherung erstellen“", "Zurück zu Multi-App"),
            file = Regex("""(?i).*\.snz""")),
        OldApp("com.google.android.keep", "Google Keep", OldArea.NOTES, OldWay.FILE, "Notizen, Checklisten, Labels als Ordner, Farben und Angeheftetes kommen mit.",
            "Bilder", "Der Export braucht etwas", listOf("Im Browser takeout.google.com öffnen", "Nur „Notizen“ (Keep) auswählen, dann „Export“", "Die ZIP-Datei herunterladen"), TAKEOUT_ZIP, TAKEOUT),
        OldApp("com.evernote", "Evernote", OldArea.NOTES, OldWay.FILE, "Notizen und Checkboxen kommen mit, das Notizbuch wird ein Ordner.", "Bilder und Anhänge",
            "Du brauchst den Computer", listOf("Evernote am Computer öffnen", "Notizbuch › „Notizbuch exportieren“ als .enex", "Die Datei aufs Handy kopieren"), Regex("""(?i).*\.enex""")),
        OldApp("com.socialnmobile.dictapps.notepad.color.note", "ColorNote", OldArea.NOTES, OldWay.FILE, "Notizen, Checklisten und Farben kommen mit.",
            steps = listOf("ColorNote öffnen", "Dort: Einstellungen › Sichern › „Notizen auf Gerät sichern“", "Zurück zu Multi-App"), file = Regex("""(?i)colornote.*""")),
        OldApp("com.samsung.android.app.notes", "Samsung Notes", OldArea.NOTES, OldWay.FILE, "Der Text kommt mit, eine Notiz nach der anderen.", "Bilder und Handschrift",
            "1 Minute je Notiz", listOf("Samsung Notes öffnen", "Notiz › Teilen › Textdatei, auf dem Handy speichern", "Zurück zu Multi-App, die Datei wählen")),
        OldApp("notion.id", "Notion", OldArea.NOTES, OldWay.FILE, "Seiten kommen als Notizen mit.", "Datenbank-Ansichten und Bilder", "5 Minuten",
            listOf("Notion im Browser öffnen", "Dort: Einstellungen › Export als „Markdown & CSV“", "Die ZIP-Datei herunterladen")),
        OldApp("md.obsidian", "Obsidian", OldArea.NOTES, OldWay.FILE, "Alle Notizen aus deinem Tresor-Ordner kommen mit.", "Bilder", "2 Minuten",
            listOf("Den Tresor-Ordner in Dateien als ZIP packen", "Die ZIP-Datei hier wählen")),
        OldApp(TODO, "Microsoft To Do", OldArea.TASKS, OldWay.COPY, "Aufgaben, Schritte, Sterne, Fälligkeit und Erledigt kommen mit.", "Geteilte Listen, Anhänge", "1 Minute je Liste",
            listOf("To Do öffnen, eine Liste antippen", "Dort: ⋮ › „Kopie senden“ › Multi-App", "Das für jede Liste wiederholen")),
        OldApp("com.google.android.apps.tasks", "Google Tasks", OldArea.TASKS, OldWay.FILE, "Listen, Unteraufgaben, Fälligkeit und Erledigt kommen mit.", "Wiederholungen",
            "Der Export braucht etwas", listOf("Im Browser takeout.google.com öffnen", "Nur „Tasks“ auswählen, dann „Export“", "Die ZIP-Datei herunterladen"), TAKEOUT_ZIP, TAKEOUT),
        OldApp("com.todoist", "Todoist", OldArea.TASKS, OldWay.FILE, "Jedes Projekt wird eine Liste.", "Kommentare und Anhänge", "1 Minute je Projekt",
            listOf("Todoist im Browser öffnen", "Projekt › … › „Als Vorlage exportieren“ › CSV", "Die CSV-Datei hier wählen")),
        OldApp("com.ticktick.task", "TickTick", OldArea.TASKS, OldWay.FILE, "Listen, Checklisten, Priorität und Erledigt kommen mit.", "Anhänge", "5 Minuten",
            listOf("TickTick öffnen", "Dort: Einstellungen › Konto › „Backup erstellen“ (CSV)", "Zurück zu Multi-App"), Regex("""(?i)ticktick.*\.csv""")),
        OldApp("com.anydo", "Any.do", OldArea.TASKS, OldWay.FILE, "Eine CSV-Datei mit deinen Aufgaben lässt sich übernehmen.", "Anhänge", "5 Minuten",
            listOf("Any.do öffnen und die Aufgaben als CSV exportieren", "Die CSV-Datei hier wählen")),
        OldApp(CALENDAR, "Google Kalender", OldArea.CAL, OldWay.CALENDAR, "Deine Termine liegen auf dem Handy, Multi-App zeigt sie schon.", time = "1 Minute"),
        OldApp(FILE_MANAGER, "Dateimanager+", OldArea.FILES, OldWay.NOTHING, "Dateien und Ordner sind schon da"),
        OldApp("com.google.android.apps.photosgo", "Google Galerie", OldArea.FILES, OldWay.NOTHING, "Alle Fotos und Alben sind schon da"),
        OldApp("com.google.android.apps.photos", "Google Fotos", OldArea.FILES, OldWay.NOTHING, "Fotos auf dem Handy sind schon da. Was nur in der Cloud liegt, dort erst herunterladen.",
            keep = "Fotos können noch in der Cloud liegen"),
        OldApp("com.google.android.apps.nbu.files", "Google Files", OldArea.FILES, OldWay.NOTHING, "Dateien und Ordner sind schon da"),
        OldApp("com.rarlab.rar", "RAR", OldArea.FILES, OldWay.NOTHING, "Archive liegen in deinen Ordnern"),
        OldApp("com.vadhod.apkextractor", "APK Extractor", OldArea.FILES, OldWay.NOTHING, "Gesicherte APKs liegen in deinen Ordnern"),
        OldApp("com.google.android.calculator", "Google Rechner", OldArea.FILES, OldWay.NOTHING, "Nur der Verlauf bleibt zurück"),
    )

    fun clock(pkg: String, name: String) = OldApp(pkg, name, OldArea.ALARMS, OldWay.READ, "Uhrzeit, Tage und Name jedes Weckers kommen mit.", "Klingelton, Timer, Weltuhr", "1 Minute")

    /** The app a file came from, by the names in [Haul.sources]. */
    fun bySource(names: Collection<String>): List<OldApp> = all.filter { it.name in names }
}

/** One take-over from an old app: what was in it, what arrived, and what of it can be taken back. */
data class Move(
    val id: Long, val pkg: String, val name: String, val file: String = "",
    val rows: List<Row> = emptyList(), val missing: List<Miss> = emptyList(), val twice: Int = 0,
    /** what was added: its number and a print of its content then, so later changes by hand are noticed */
    val notes: Map<Long, Int> = emptyMap(), val tasks: Map<Long, Int> = emptyMap(),
    val events: Map<Long, Int> = emptyMap(), val alarms: Map<Long, Int> = emptyMap(),
    val folders: List<String> = emptyList(), val lists: List<String> = emptyList(),
    val cal: CalBefore? = null, val undone: Boolean = false,
) {
    /** [inFile] null = the old app gives no total */
    data class Row(val label: String, val inFile: Int?, val here: Int)
    data class Miss(val title: String, val why: String)
    /** Calendars hidden by the copy, and the calendar settings before it. */
    data class CalBefore(val hidden: List<Long>, val mode: Int, val newEvents: Long)

    val added get() = notes.size + tasks.size + events.size + alarms.size
    /** Everything arrived, as far as the file says. */
    val complete get() = missing.isEmpty() && rows.all { it.inFile == null || it.here >= it.inFile }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("p", pkg).put("n", name).put("f", file).put("tw", twice).put("u", undone)
        .put("r", JSONArray(rows.map { JSONObject().put("l", it.label).put("f", it.inFile ?: -1).put("h", it.here) }))
        .put("m", JSONArray(missing.map { JSONObject().put("t", it.title).put("w", it.why) }))
        .put("no", ids(notes)).put("ta", ids(tasks)).put("ev", ids(events)).put("al", ids(alarms))
        .put("fo", JSONArray(folders)).put("li", JSONArray(lists))
        .apply { cal?.let { put("c", JSONObject().put("h", JSONArray(it.hidden)).put("m", it.mode).put("e", it.newEvents)) } }

    companion object {
        private fun ids(m: Map<Long, Int>) = JSONObject().apply { m.forEach { (k, v) -> put(k.toString(), v) } }
        private fun ids(o: JSONObject?): Map<Long, Int> = o?.keys()?.asSequence()?.mapNotNull { k -> k.toLongOrNull()?.let { it to o.optInt(k) } }?.toMap().orEmpty()
        private fun <T : Any> list(a: JSONArray?, f: (JSONArray, Int) -> T): List<T> = (0 until (a?.length() ?: 0)).map { f(a!!, it) }

        fun from(o: JSONObject) = Move(o.getLong("id"), o.optString("p"), o.optString("n"), o.optString("f"),
            list(o.optJSONArray("r")) { a, i -> a.getJSONObject(i).let { r -> Row(r.optString("l"), r.optInt("f", -1).takeIf { it >= 0 }, r.optInt("h")) } },
            list(o.optJSONArray("m")) { a, i -> a.getJSONObject(i).let { m -> Miss(m.optString("t"), m.optString("w")) } }, o.optInt("tw"),
            ids(o.optJSONObject("no")), ids(o.optJSONObject("ta")), ids(o.optJSONObject("ev")), ids(o.optJSONObject("al")),
            list(o.optJSONArray("fo")) { a, i -> a.getString(i) }, list(o.optJSONArray("li")) { a, i -> a.getString(i) },
            o.optJSONObject("c")?.let { c -> CalBefore(list(c.optJSONArray("h")) { a, i -> a.getLong(i) }, c.optInt("m", -1), c.optLong("e", -1)) }, o.optBoolean("u"))

        // Only what a person can change by hand counts; words the app saves in German are compared in German.
        private fun steps(l: List<Step>) = l.map { listOf(it.title, it.done) }
        fun print(n: Note): Int = listOf(n.title, n.body, steps(n.items), n.checklist, n.folder?.let { Tr.store(it) }, n.color, n.photos, n.cipher, n.memo).toString().hashCode()
        fun print(t: Task): Int = listOf(t.title, t.note, steps(t.steps), t.done, t.due, t.reminder, t.important, Tr.store(t.list)).toString().hashCode()
        fun print(e: LocalEvent): Int = listOf(e.title, e.location, e.description, e.begin, e.end, e.allDay, e.rrule, e.ex, e.until, e.color, e.reminders).toString().hashCode()
        fun print(a: Alarm): Int = listOf(a.hour, a.minute, a.days.sorted(), a.date, a.label, a.on, a.sound).toString().hashCode()

        /** Splits what a move added into (unchanged: goes back, changed or gone: stays). */
        fun <T> split(there: List<T>, added: Map<Long, Int>, id: (T) -> Long, print: (T) -> Int): Pair<List<T>, List<T>> =
            there.filter { id(it) in added }.partition { added[id(it)] == print(it) }
    }
}

/** Everything the guide remembers (filesDir/switch.json; not in the Sicherung, it is about the apps on this phone). */
data class SwitchState(
    /** when the guide was started first, 0 = never */
    val started: Long = 0,
    /** ✕ on the start page's card */
    val cardOff: Boolean = false,
    val status: Map<String, Status> = emptyMap(),
    /** when an app was finished */
    val since: Map<String, Long> = emptyMap(),
    val moves: List<Move> = emptyList(),
    /** reminder about old apps nobody opens any more, and when it may come next */
    val remind: Boolean = false, val remindNext: Long = 0,
    /** the old app that was opened from the guide, to go on there when Android closed Multi-App meanwhile */
    val wait: String? = null, val waitAt: Long = 0,
) {
    enum class Status { OPEN, DONE, SKIPPED }

    fun of(pkg: String) = status[pkg] ?: Status.OPEN
    /** The newest take-over from [pkg] that still counts. */
    fun move(pkg: String) = moves.firstOrNull { it.pkg == pkg && !it.undone }

    fun with(pkg: String, s: Status, now: Long) = copy(status = status + (pkg to s), since = if (s == Status.DONE) since + (pkg to now) else since - pkg)
    /** Newest first; an older one of the same number is replaced. */
    fun with(m: Move) = copy(moves = (listOf(m) + moves.filter { it.id != m.id }).sortedByDescending { it.id }.take(MOVES))

    fun toJson(): JSONObject = JSONObject().put("v", 1).put("started", started).put("cardOff", cardOff)
        .put("status", JSONObject().apply { status.forEach { (k, v) -> put(k, v.name) } })
        .put("since", JSONObject().apply { since.forEach { (k, v) -> put(k, v) } })
        .put("moves", JSONArray(moves.map { it.toJson() })).put("remind", remind).put("next", remindNext)
        .apply { if (wait != null) put("wait", wait).put("waitAt", waitAt) }

    companion object {
        const val MOVES = 20
        const val DAYS = 14
        private const val DAY = 86_400_000L

        fun from(o: JSONObject): SwitchState {
            val st = o.optJSONObject("status"); val si = o.optJSONObject("since"); val mo = o.optJSONArray("moves")
            return SwitchState(o.optLong("started"), o.optBoolean("cardOff"),
                st?.keys()?.asSequence()?.mapNotNull { k -> Status.entries.firstOrNull { it.name == st.optString(k) }?.let { k to it } }?.toMap().orEmpty(),
                si?.keys()?.asSequence()?.associateWith { si.optLong(it) }.orEmpty(),
                (0 until (mo?.length() ?: 0)).mapNotNull { i -> runCatching { Move.from(mo!!.getJSONObject(i)) }.getOrNull() },
                o.optBoolean("remind"), o.optLong("next"), if (o.has("wait")) o.optString("wait") else null, o.optLong("waitAt"))
        }

        /** Whether an old app that was finished at [since] and used last at [used] (0 = not known to be used) is worth a reminder. */
        fun unused(since: Long, used: Long, now: Long) = since > 0 && since <= now - DAYS * DAY && used <= now - DAYS * DAY
    }
}

/** The extra state kept right before a take-over (picked 7B): „Vor Simple Notepad“ in Frühere Stände. */
object MoveCopies {
    const val KEEP = 5
    private val NAME = Regex("""move-(\d{10,16})-(.*)\.json""")

    data class Copy(val file: java.io.File, val time: Long, val app: String)

    fun fileName(time: Long, app: String) = "move-$time-${java.net.URLEncoder.encode(app, "UTF-8").take(120)}.json"

    fun list(dir: java.io.File): List<Copy> = dir.listFiles().orEmpty().mapNotNull { f ->
        val m = NAME.matchEntire(f.name) ?: return@mapNotNull null
        Copy(f, m.groupValues[1].toLongOrNull() ?: return@mapNotNull null, runCatching { java.net.URLDecoder.decode(m.groupValues[2], "UTF-8") }.getOrDefault(m.groupValues[2]))
    }.sortedByDescending { it.time }

    fun keep(dir: java.io.File, app: String, json: String, now: Long = System.currentTimeMillis(), keep: Int = KEEP) {
        SafeFile.write(java.io.File(dir, fileName(now, app)), json.toByteArray())
        list(dir).drop(keep).forEach { it.file.delete() }
    }
}
