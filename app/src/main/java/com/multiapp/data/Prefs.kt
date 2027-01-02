package com.multiapp.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * A date range of your own (holidays, company closing) shown in the calendar.
 * [away] is its „Zählt als Urlaub“ switch (bugs 15A/B); null = decided by the name (periods saved before the switch).
 */
data class Period(val name: String, val from: Long, val to: Long, val color: Int = 0xFF6D5E0F.toInt(), val away: Boolean? = null)

/** A saved formula for the calculator's Werkzeuge tab, e.g. "Strecke / 100 * Verbrauch * Preis". */
data class Formula(val name: String, val expr: String)

/**
 * Settings added with the second idea batch. Kept apart from [Settings] (which is read positionally)
 * and stored as its own JSON object "prefs" in data.json.
 */
data class Prefs(
    /** Dates typed into a task title: 0 off, 1 recognise automatically, 2 only suggest */
    val dateParse: Int = 1,
    /** Morning "Plane deinen Tag" notification */
    val planNotif: Boolean = false,
    /** minutes after midnight */
    val planTime: Int = 7 * 60 + 30,
    /** Deleted notes go to a Papierkorb for 30 days */
    val noteTrash: Boolean = true,
    /** Keep the state of each earlier day of a note */
    val noteVersions: Boolean = true,

    // ---- calendar ----
    /** ISO country for public holidays ("" = none) */
    val holCountry: String = Locale.getDefault().country.ifBlank { "DE" },
    /** ISO 3166-2 region, e.g. DE-NW ("" = whole country only) */
    val holRegion: String = "",
    /** kinds of special days shown, see Holidays.KINDS */
    val holKinds: Set<String> = setOf("legal"),
    /** single days hidden by the user ("kind:key") */
    val holHidden: Set<String> = emptySet(),
    /** more countries whose public holidays are shown in their own colour */
    val holExtra: List<String> = emptyList(),
    val showKw: Boolean = true,
    /** 1 = Monday … 7 = Sunday */
    val weekStart: Int = 1,
    val schoolHol: Boolean = false,
    /** download public holidays of countries without offline rules (date.nager.at); off until switched on (D-03) */
    val holOnline: Boolean = false,
    val ownPeriodsOn: Boolean = true,
    val periods: List<Period> = emptyList(),
    /** Urlaubs-Wörter for events and periods without the switch (bugs 15B); null = Away.DEFAULT_WORDS */
    val awayWords: List<String>? = null,
    /** default reminders for new events, minutes before start */
    val evReminders: List<Int> = listOf(30),
    /** all-day events: minutes before midnight of the day (e.g. 360 = 18:00 the day before) */
    val allDayRem: Int = 360,
    val evDuration: Int = 60,
    /** calendar id for new events, -1 = first writable */
    val evCalendar: Long = -1,
    /** Which events: 0 phone calendar, 1 only Multi-App (offline), 2 both; -1 = not chosen yet (see CalendarRepo.mode) */
    val calMode: Int = -1,
    /** calendars hidden in Multi-App (views, widgets, search); the phone's calendar app is not changed */
    val calHidden: Set<Long> = emptySet(),
    /** Monat grid size (picked 2B): 0 normal, 1 only the week (more room for the day list), 2 big grid */
    val monthGrid: Int = 0,
    /** Woche/3 Tage/Tag: height of one hour in dp (Klein 40, Normal 56, Groß 72; pinch changes it in between) */
    val hourH: Int = 56,
    /** Woche, 3 Tage, Tag: every all-day event, holiday and task on top (second check 13B); off = three and „+2“ */
    val allDayAll: Boolean = true,
    /** Vor dem Löschen fragen, wenn es nur in den Papierkorb geht (second check 22): 0 nie, 1 ab 10 Dateien, 2 immer */
    val askDelete: Int = 0,
    /** Jahr view (picked 5 A+B): 0 all 12 months on one screen, 1 bigger months, two per row (default) */
    val yearLayout: Int = 1,

    // ---- calculator ----
    val vatCountry: String = Locale.getDefault().country.ifBlank { "DE" },
    /** own VAT rate remembered per country (bugs 14B), e.g. "US" to 8.875 */
    val vatOwn: Map<String, Double> = emptyMap(),
    val formulas: List<Formula> = listOf(Formula("Spritkosten", "Strecke / 100 * Verbrauch * Preis")),

    // ---- files ----
    val bookmarks: List<String> = emptyList(),
    /** open pictures, text and music inside the app */
    val ownViewers: Boolean = true,

    // ---- tasks ----
    /** Done tasks older than 90 days go to the task Papierkorb by themselves (off by default) */
    val purgeDone: Boolean = false,
    /** Gewohnheiten in Aufgaben: true = second tab on top (long run 4B, ★), false = a chip between the lists */
    val habitTabs: Boolean = true,
    /** task sort per list name: 0 Wichtig+Fällig (default), 1 Fälligkeit, 2 Alphabet, 3 Neueste zuerst, 4 Älteste zuerst */
    val taskSort: Map<String, Int> = emptyMap(),
    /** swiping a task row (picked 11C): "done", "important", "myday", "trash" or "none" for each direction */
    val taskSwipeRight: String = "done",
    val taskSwipeLeft: String = "important",
    /** colour (ARGB) and emoji per task list name */
    val listColor: Map<String, Int> = emptyMap(),
    val listEmoji: Map<String, String> = emptyMap(),
    /** list groups: list name → group name, and the groups in their order */
    val listGroup: Map<String, String> = emptyMap(),
    val taskGroups: List<String> = emptyList(),

    // ---- gallery ----
    /** favourite photos and videos (file paths) */
    val galFav: Set<String> = emptySet(),
    /** folders not shown in Galerie (file paths) */
    val galHidden: Set<String> = emptySet(),
    /** tiles per row chosen by hand: [GridArea.key], or "album:<folder>" for one album; missing = by itself */
    val gridCols: Map<String, Int> = emptyMap(),
    /** size of all grids without an own number: 0 Groß, 1 Normal, 2 Klein */
    val gridSize: Int = GridCols.NORMAL,
    /** row height in lists, sideways rows, and what else „Ansicht …“ offers */
    val views: Views = Views(),
    /** Galerie › Alben: -1 as the Kachel-Stil says, 0 name below, 1 name on the picture, 2 list, 3 one big per row, 4 pictures only */
    val albumLook: Int = -1,
    val albumName: Boolean = true,
    val albumCount: Boolean = true,
    /** Favoriten, Große Dateien and Papierkorb above the albums */
    val albumShortcuts: Boolean = true,
    /** the first album big, the others small around it (from 3 per row) */
    val albumHero: Boolean = false,
    /** albums that always stay on top (folder paths) */
    val galPins: List<String> = emptyList(),
    /** photos in their own shape instead of squares */
    val galWhole: Boolean = false,
    /** Areas with their own symbol in the phone's app list ([AreaIcons]). */
    val areaIcons: Set<String> = emptySet(),
    /** „Wechseln zu“ (see [Switcher]): 0 like the start page, 1 all, 2 own: its order, what is not ticked, and Einstellungen always there. */
    val switchMode: Int = Switcher.OWN,
    val switchOrder: List<String> = Switcher.STANDARD.map { it.name },
    val switchOff: Set<String> = Switcher.STANDARD_OFF.map { it.name }.toSet(),
    val switchSettings: Boolean = true,
    /** Its order is always the start page's; and in „Bereiche wählen“ areas without a tick stand at the end. */
    val switchSame: Boolean = false,
    val switchOffLast: Boolean = true,
    /** album order: 0 zuletzt, 1 A–Z, 2 Z–A, 3 Größe, 4 Anzahl */
    val galSort: Int = 0,
    /** tab shown when Galerie opens: 0 Fotos, 1 Alben, 2 the one used last, 3 Entdecken */
    val galStart: Int = 0,
    /** last Galerie tab (for galStart = 2): 0 Fotos, 1 Alben, 2 Entdecken */
    val galLastTab: Int = 0,
    /** look of the QR scanner frame, see QR_DESIGNS */
    val qrDesign: Int = 1,

    // ---- library covers ----
    /** look for covers online by itself (AniList, MangaDex, Open Library), Wi-Fi only; off until switched on */
    val coverWeb: Boolean = false,
    /** the person agreed once that "Online suchen" may send a title */
    val coverWebOk: Boolean = false,
    /** books without a cover: use the first picture inside the book instead of a designed cover */
    val bookPics: Boolean = false,
    /** chapter pictures: 0 best picture cut out, 1 first real page */
    val chapterPic: Int = 0,

    // ---- behaviour (consistency pass) ----
    /** back from a Dateien category (Audio, Dokumente …) goes straight to the start page instead of the Dateien start */
    val catBackStart: Boolean = false,
    /** sort of the plain file lists in categories and „Zuletzt“ (0 name, 1 date, 2 size, 3 type); folders keep their own */
    val catSort: Int = 1,
    val catDesc: Boolean = true,
    /** Uhr and Rechner open on the tab used last (Audio and Galerie have their own choice) */
    val lastTabs: Boolean = false,
    val clockTab: Int = 0,
    val calcTab: Int = 0,
    /** Rechner memory (MC MR M+ M−), German number text, empty = nothing stored */
    val calcMem: String = "",
    /** show files that look like passwords or keys normally (text preview) instead of a lock */
    val showSensitive: Boolean = false,
    /** no screenshots and a blank „Letzte Apps“ card while Tresor content or an unlocked locked note is on screen */
    val secureShots: Boolean = true,
    /** scanner settings (Einstellungen › Dateien › Scanner) */
    val scan: com.multiapp.data.scan.ScanSet = com.multiapp.data.scan.ScanSet(),
    /** Dateien categories shown as the plain file list instead of their own view (Cat names, "TRASH" for the Papierkorb) */
    val catAsFiles: Set<String> = emptySet(),
    /** Galerie: videos as a row of wide previews above the photos (under „Alle“) */
    val galVideoRow: Boolean = false,
    // screens w9: Wecker-Ansicht 0 Karten (wie bisher), 1 Wochentage (Standard), 2 Kompakt, 3 Zwei pro Reihe
    val alarmView: Int = 1,
    /** Shift and rhythm alarms show their next 14 days as a strip (second check 24B, off by default) */
    val alarmStrip: Boolean = false,
    /** Galerie-Betrachter: 0 Fotostreifen (Standard), 1 nur Positionslinie */
    val viewerStyle: Int = 0,
    /** Werkzeug-Listen (PDF, „Mehr“ in Bilder und Videos): 0 Liste wie bisher, 1 Gruppen 2 pro Reihe, 2 kompakt gruppiert (Standard), 3 drei pro Reihe */
    val toolList: Int = 2,
    /** Werkzeug-Seiten (look 6C): the short description as a second line in each tool tile (off = only on long-press) */
    val toolSubs: Boolean = false,
    /** Einstellungen overview colours (look 5): 0 like the areas (start-tile colours, own ones too), 1 one neutral colour for all */
    val setColors: Int = 0,
    /** Einstellungen starts with the few everyday settings („Einfach“, long run 6A); off = all groups */
    val setSimple: Boolean = false,
    /** zuletzt benutztes Werkzeug je Werkzeug-Seite ("PDF" -> Titel) */
    val toolLast: Map<String, String> = emptyMap(),
    /** Dateien › Groß as blocks by kind instead of size bars */
    val largeBlocks: Boolean = false,
    /** Dateien › Downloads as one list of all files by day; off = the normal folder */
    val downloadsDays: Boolean = false,
    /** the Download folder ends with the card for installers that are already installed */
    val downloadsCard: Boolean = false,
    /** numbered downloads (paths) that keep their number: „Nein“ on the card „Name wieder frei“ */
    val keepNumber: Set<String> = emptySet(),
    /** Dateien › Papierkorb as a grid of previews instead of the list by day */
    val trashGrid: Boolean = false,
    /** Screenshots (Dateien and Galerie): one row of app chips */
    val shotApps: Boolean = true,
    /** Screenshots: small app icon in the corner of each preview */
    val shotIcon: Boolean = false,
    /** Screenshots without an app in the name: remember the app that was open (needs usage access) */
    val shotSeen: Boolean = false,
    /** Screenshots: read the text in them on the phone (search, „Inhalt“ filter) */
    val shotRead: Boolean = true,
    /** Dateien › Screenshots: card to clean up screenshots older than [shotOldDays] days */
    val shotClean: Boolean = false,
    val shotOldDays: Int = 30,
    /** Dateien overview: own order of the parts ("BM", "INT", "VOL:<path>", "CATS", "TOOLS", "RECENT"); empty = standard */
    val filesParts: List<String> = emptyList(),
    /** Dateien overview: own order of the tiles (Cat names, "TRASH", "SCAN", "NET"); empty = standard */
    val filesTiles: List<String> = emptyList(),
    /** Dateien overview: hidden parts and tiles (same keys as above) */
    val filesHidden: Set<String> = emptySet(),
    /** the WhatsApp tile of the Dateien overview; off until switched on */
    val filesWa: Boolean = false,
    val filesPerRow: Int = 4,
    /** Scannen and Netzwerk: 0 two cards, 1 tiles among the categories, 2 icons in the top bar */
    val filesTools: Int = 0,
    /** how many files "Zuletzt" lists */
    val filesRecent: Int = 5,
    val filesCounts: Boolean = true,
    /** internal storage, SD cards and USB sticks in one card */
    val filesCompact: Boolean = false,
    /** places that sort by use (ByUse.FILES, CONV, TOOLS, TPL); off by default */
    val byUse: Set<String> = emptySet(),
    /** how often each entry was used, per place */
    val useCount: Map<String, Map<String, Int>> = emptyMap(),
    /** entries the person moved while sorting by use stays on: key -> place, per place (also start tiles and Plus-Menü) */
    val usePins: Map<String, Map<String, Int>> = emptyMap(),
    /** „Verschieben/Kopieren nach …“: the last targets, newest first */
    val moveTargets: List<String> = emptyList(),
    /** own front actions of the selection bar per area and kind ("files:vid" -> ["gif", "trim", "move"]) */
    val selBars: Map<String, List<String>> = emptyMap(),
    /** Apps sichern: own folder for exported APKs (picked 11A); empty = Download/Apps apks */
    val apkDir: String = "",
    /** Dateien › Cloud (picked 13A): off until turned on (online is opt-in); folders granted through Android's picker (tree uris) */
    val cloudOn: Boolean = false,
    val cloudDirs: List<String> = emptyList(),
    // p6-w1
    /** Sicherung: attachments of events and tasks go into the backup (p6 5A) */
    val backupAtt: Boolean = true,
    /** „Aufnahmen mitsichern“: the sound files of Werkzeuge › Aufnahmen */
    val backupRec: Boolean = false,
    /** Sicherung: a copy of the events in the phone's own calendars (Google …) goes along (picked 2026-12-23, 10A) */
    val backupCal: Boolean = false,
    // p6-w5: Werkzeuge cards, own order and hidden ones (like start tiles and Dateien)
    val toolsOrder: List<String> = emptyList(),
    val toolsHidden: Set<String> = emptySet(),
    // restyle: Kachel-Stil (preset + single values), see TileStyle
    val tileStyle: TileStyle = TileStyle(),
    /** „Meine Stile“: own Kachel-Stile, up to TileStyle.MAX_OWN (picked 4B, 2026-12-21) */
    val ownTileStyles: List<TileStyle> = emptyList(),
    /** „Alle Bereiche gleich“: one Kachel-Stil everywhere (picked 3C); off = [partStyles] */
    val tileAllSame: Boolean = true,
    /** own look per area (TilePart.key -> preset name or "own:<name>"), used while [tileAllSame] is off */
    val partStyles: Map<String, String> = emptyMap(),
    // tog-w15: Bereiche zusammen
    /** habits pause on own Urlaub days ([Away]) */
    val habitsPauseAway: Boolean = true,
    /** Kalender › Tag and Liste: „Tagesnotiz“ card on top (folder „Tagebuch“) */
    val dayNote: Boolean = true,
    /** photos taken during an event: in the event, as day headers in the Galerie and the card after a trip */
    val evPhotos: Boolean = true,
    /** own templates: task lists with relative dates and events (JSON, see ListTemplates) */
    val tplJson: String = "",
    // feat-w22: Musik, Aufnahmen, Rechner
    /** Rechner: results as fractions (½) with the a/b key (picked 24A, off at the start) */
    val calcFrac: Boolean = false,
    /** Rechner: „Programmierer“ tab (picked 24B, off at the start) */
    val calcProg: Boolean = false,
    /** Musik: look up lyrics on lrclib.net when there is no .lrc file and none in the song (online, off) */
    val lyricsWeb: Boolean = false,
    /** Musik: lyrics only over Wi-Fi */
    val lyricsWifi: Boolean = true,
    /** Aufnahmen: written out on their own, short ones at once, long ones while charging (picked 11, on the phone only) */
    val recText: Boolean = true,
    /** weather for one town (long-run 18, online, off): „Name|lat|lon“; also shown per day in the calendar */
    val weather: Boolean = false,
    val weatherTown: String = "",
    val weatherCal: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("dateParse", dateParse).put("planNotif", planNotif).put("planTime", planTime)
        .put("noteTrash", noteTrash).put("noteVersions", noteVersions)
        .put("holCountry", holCountry).put("holRegion", holRegion)
        .put("holKinds", JSONArray(holKinds.toList())).put("holHidden", JSONArray(holHidden.toList()))
        .put("holExtra", JSONArray(holExtra)).put("showKw", showKw).put("monthGrid", monthGrid).put("hourH", hourH).put("allDayAll", allDayAll).put("askDelete", askDelete).put("yearLayout", yearLayout).put("weekStart", weekStart)
        .put("schoolHol", schoolHol).put("holOnline", holOnline).put("ownPeriodsOn", ownPeriodsOn)
        .put("periods", JSONArray(periods.map { JSONObject().put("n", it.name).put("f", it.from).put("t", it.to).put("c", it.color).also { o -> it.away?.let { a -> o.put("a", a) } } }))
        .also { o -> awayWords?.let { o.put("awayWords", JSONArray(it)) } }
        .put("evRem", JSONArray(evReminders)).put("allDayRem", allDayRem).put("evDur", evDuration).put("evCal", evCalendar).put("calMode", calMode)
        .put("calHidden", JSONArray(calHidden.map { it.toString() }))
        .put("vatCountry", vatCountry)
        .put("vatOwn", JSONObject().also { o -> vatOwn.forEach { (k, v) -> o.put(k, v) } })
        .put("formulas", JSONArray(formulas.map { JSONObject().put("n", it.name).put("e", it.expr) }))
        .put("bookmarks", JSONArray(bookmarks)).put("ownViewers", ownViewers)
        .put("purgeDone", purgeDone).put("habitTabs", habitTabs)
        .put("taskSort", JSONObject().also { o -> taskSort.forEach { (k, v) -> o.put(Tr.store(k), v) } })
        .put("taskSwipeRight", taskSwipeRight).put("taskSwipeLeft", taskSwipeLeft)
        .put("listColor", JSONObject().also { o -> listColor.forEach { (k, v) -> o.put(Tr.store(k), v) } })
        .put("listEmoji", JSONObject().also { o -> listEmoji.forEach { (k, v) -> o.put(Tr.store(k), v) } })
        .put("listGroup", JSONObject().also { o -> listGroup.forEach { (k, v) -> o.put(Tr.store(k), v) } })
        .put("taskGroups", JSONArray(taskGroups))
        .put("keepNumber", JSONArray(keepNumber.toList())).put("galFav", JSONArray(galFav.toList())).put("galHidden", JSONArray(galHidden.toList()))
        .put("gridCols", JSONObject().also { o -> gridCols.forEach { (k, v) -> o.put(k, v) } }).put("gridSize", gridSize).put("views", views.toJson())
        .put("albumLook", albumLook).put("albumName", albumName).put("albumCount", albumCount).put("albumShortcuts", albumShortcuts)
        .put("albumHero", albumHero).put("galPins", JSONArray(galPins)).put("galWhole", galWhole).put("areaIcons", JSONArray(areaIcons.toList())).put("switchMode", switchMode).put("switchOrder", JSONArray(switchOrder)).put("switchOff", JSONArray(switchOff.toList())).put("switchSettings", switchSettings).put("switchSame", switchSame).put("switchOffLast", switchOffLast).put("galSort", galSort)
        .put("galStart", galStart).put("galLastTab", galLastTab).put("qrDesign", qrDesign)
        .put("coverWeb", coverWeb).put("coverWebOk", coverWebOk).put("bookPics", bookPics).put("chapterPic", chapterPic)
        .put("catBackStart", catBackStart).put("catSort", catSort).put("catDesc", catDesc).put("lastTabs", lastTabs).put("clockTab", clockTab).put("calcTab", calcTab).put("calcMem", calcMem).put("showSensitive", showSensitive).put("secureShots", secureShots)
        .put("scan", scan.toJson())
        .put("catAsFiles", JSONArray(catAsFiles.toList())).put("galVideoRow", galVideoRow)
        .put("alarmView", alarmView).put("alarmStrip", alarmStrip).put("viewerStyle", viewerStyle).put("toolList", toolList).put("toolSubs", toolSubs).put("setColors", setColors).put("setSimple", setSimple)
        .put("toolLast", JSONObject().also { o -> toolLast.forEach { (k, v) -> o.put(k, v) } }).put("largeBlocks", largeBlocks).put("downloadsDays", downloadsDays).put("downloadsCard", downloadsCard).put("trashGrid", trashGrid)
        .put("shotApps", shotApps).put("shotIcon", shotIcon).put("shotSeen", shotSeen).put("shotRead", shotRead).put("shotClean", shotClean).put("shotOldDays", shotOldDays)
        .put("filesParts", JSONArray(filesParts)).put("filesTiles", JSONArray(filesTiles)).put("filesHidden", JSONArray(filesHidden.toList()))
        .put("filesWa", filesWa).put("filesPerRow", filesPerRow).put("filesTools", filesTools).put("filesRecent", filesRecent).put("filesCounts", filesCounts).put("filesCompact", filesCompact)
        .put("byUse", JSONArray(byUse.toList())).put("moveTargets", JSONArray(moveTargets))
        .put("toolsOrder", JSONArray(toolsOrder)).put("toolsHidden", JSONArray(toolsHidden.toList())) // p6-w5
        .put("apkDir", apkDir).put("cloudOn", cloudOn).put("cloudDirs", JSONArray(cloudDirs))
        .put("selBars", JSONObject().also { o -> selBars.forEach { (k, v) -> o.put(k, JSONArray(v)) } })
        .put("useCount", JSONObject().also { o -> useCount.forEach { (a, m) -> o.put(a, JSONObject().also { x -> m.forEach { (k, v) -> x.put(k, v) } }) } })
        .put("usePins", JSONObject().also { o -> usePins.forEach { (a, m) -> o.put(a, JSONObject().also { x -> m.forEach { (k, v) -> x.put(k, v) } }) } })
        .put("backupAtt", backupAtt).put("backupRec", backupRec).put("backupCal", backupCal) // p6-w1
        .put("tileStyle", tileStyle.toJson()) // restyle
        .put("ownTileStyles", org.json.JSONArray().apply { ownTileStyles.forEach { put(it.toJson()) } }).put("tileAllSame", tileAllSame)
        .put("partStyles", org.json.JSONObject().apply { partStyles.forEach { (k, v) -> put(k, Tr.store(v)) } })
        .put("habitsPauseAway", habitsPauseAway).put("dayNote", dayNote).put("evPhotos", evPhotos).put("tplJson", tplJson) // tog-w15
        .put("calcFrac", calcFrac).put("calcProg", calcProg).put("lyricsWeb", lyricsWeb).put("lyricsWifi", lyricsWifi).put("recText", recText).put("weather", weather).put("weatherTown", weatherTown).put("weatherCal", weatherCal) // feat-w22

    companion object {
        private fun intMaps(o: JSONObject?): Map<String, Map<String, Int>> = o?.let { a ->
            a.keys().asSequence().associateWith { k -> a.optJSONObject(k)?.let { m -> m.keys().asSequence().associateWith { m.optInt(it) } } ?: emptyMap() }
        } ?: emptyMap()

        fun from(o: JSONObject?): Prefs {
            if (o == null) return Prefs()
            val d = Prefs()
            fun strs(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } }
            return Prefs(
                dateParse = o.optInt("dateParse", d.dateParse),
                planNotif = o.optBoolean("planNotif", d.planNotif),
                planTime = o.optInt("planTime", d.planTime),
                noteTrash = o.optBoolean("noteTrash", d.noteTrash),
                noteVersions = o.optBoolean("noteVersions", d.noteVersions),
                holCountry = o.optString("holCountry", d.holCountry),
                holRegion = o.optString("holRegion", d.holRegion),
                holKinds = strs("holKinds")?.toSet() ?: d.holKinds,
                holHidden = strs("holHidden")?.toSet() ?: d.holHidden,
                holExtra = strs("holExtra") ?: d.holExtra,
                showKw = o.optBoolean("showKw", d.showKw),
                monthGrid = o.optInt("monthGrid", d.monthGrid).coerceIn(0, 2),
                hourH = o.optInt("hourH", d.hourH).coerceIn(32, 96),
                yearLayout = o.optInt("yearLayout", d.yearLayout).coerceIn(0, 1),
                weekStart = o.optInt("weekStart", d.weekStart), allDayAll = o.optBoolean("allDayAll", d.allDayAll), askDelete = o.optInt("askDelete", d.askDelete),
                schoolHol = o.optBoolean("schoolHol", d.schoolHol),
                holOnline = o.optBoolean("holOnline", d.holOnline),
                ownPeriodsOn = o.optBoolean("ownPeriodsOn", d.ownPeriodsOn),
                periods = o.optJSONArray("periods")?.let { a ->
                    (0 until a.length()).map { a.getJSONObject(it) }.map { Period(it.optString("n"), it.optLong("f"), it.optLong("t"), it.optInt("c", 0xFF6D5E0F.toInt()), if (it.has("a")) it.optBoolean("a") else null) }
                } ?: d.periods,
                evReminders = o.optJSONArray("evRem")?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: d.evReminders,
                allDayRem = o.optInt("allDayRem", d.allDayRem),
                evDuration = o.optInt("evDur", d.evDuration),
                evCalendar = o.optLong("evCal", d.evCalendar),
                calMode = o.optInt("calMode", d.calMode),
                calHidden = strs("calHidden")?.mapNotNull { it.toLongOrNull() }?.toSet() ?: d.calHidden,
                awayWords = strs("awayWords") ?: d.awayWords,
                vatCountry = o.optString("vatCountry", d.vatCountry),
                vatOwn = o.optJSONObject("vatOwn")?.let { m -> m.keys().asSequence().mapNotNull { k -> m.optDouble(k).takeIf { !it.isNaN() && it >= 0 && it < 100 }?.let { k to it } }.toMap() } ?: d.vatOwn,
                formulas = o.optJSONArray("formulas")?.let { a ->
                    (0 until a.length()).map { a.getJSONObject(it) }.map { Formula(it.optString("n"), it.optString("e")) }
                } ?: d.formulas,
                bookmarks = strs("bookmarks") ?: d.bookmarks,
                ownViewers = o.optBoolean("ownViewers", d.ownViewers),
                purgeDone = o.optBoolean("purgeDone", d.purgeDone), habitTabs = o.optBoolean("habitTabs", d.habitTabs),
                taskSort = o.optJSONObject("taskSort")?.let { t -> t.keys().asSequence().associate { Tr.load(it) to t.optInt(it) } } ?: d.taskSort,
                taskSwipeRight = o.optString("taskSwipeRight", d.taskSwipeRight),
                taskSwipeLeft = o.optString("taskSwipeLeft", d.taskSwipeLeft),
                listColor = o.optJSONObject("listColor")?.let { t -> t.keys().asSequence().associate { Tr.load(it) to t.optInt(it) } } ?: d.listColor,
                listEmoji = o.optJSONObject("listEmoji")?.let { t -> t.keys().asSequence().associate { Tr.load(it) to t.optString(it) } } ?: d.listEmoji,
                listGroup = o.optJSONObject("listGroup")?.let { t -> t.keys().asSequence().associate { Tr.load(it) to t.optString(it) } } ?: d.listGroup,
                taskGroups = strs("taskGroups") ?: d.taskGroups,
                keepNumber = strs("keepNumber")?.toSet() ?: d.keepNumber,
                galFav = strs("galFav")?.toSet() ?: d.galFav,
                galHidden = strs("galHidden")?.toSet() ?: d.galHidden,
                // "galCols" is the photos' number from before every grid had one
                gridCols = o.optJSONObject("gridCols")?.let { m -> m.keys().asSequence().associateWith { m.optInt(it) }.filterValues { it in 1..6 } }
                    ?: o.optInt("galCols", 4).takeIf { it != 4 && it in 2..6 }?.let { mapOf(GridArea.PHOTOS.key to it) } ?: d.gridCols,
                gridSize = o.optInt("gridSize", d.gridSize).coerceIn(0, 2),
                views = Views.fromJson(o.optJSONObject("views")),
                albumLook = o.optInt("albumLook", d.albumLook).coerceIn(-1, 4),
                albumName = o.optBoolean("albumName", d.albumName),
                albumCount = o.optBoolean("albumCount", d.albumCount),
                albumShortcuts = o.optBoolean("albumShortcuts", d.albumShortcuts),
                albumHero = o.optBoolean("albumHero", d.albumHero),
                galPins = strs("galPins") ?: d.galPins,
                galWhole = o.optBoolean("galWhole", d.galWhole),
                areaIcons = o.optJSONArray("areaIcons")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: d.areaIcons,
                // saved before these settings existed: like the start page, as it was then
                switchMode = o.optInt("switchMode", Switcher.START).coerceIn(0, 2),
                switchOrder = o.optJSONArray("switchOrder")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList(),
                switchOff = o.optJSONArray("switchOff")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: emptySet(),
                switchSettings = o.optBoolean("switchSettings", d.switchSettings),
                switchSame = o.optBoolean("switchSame", d.switchSame),
                switchOffLast = o.optBoolean("switchOffLast", d.switchOffLast),
                galSort = o.optInt("galSort", d.galSort),
                galStart = o.optInt("galStart", d.galStart).coerceIn(0, 3),
                galLastTab = o.optInt("galLastTab", d.galLastTab).coerceIn(0, 2),
                qrDesign = o.optInt("qrDesign", d.qrDesign),
                coverWeb = o.optBoolean("coverWeb", d.coverWeb),
                coverWebOk = o.optBoolean("coverWebOk", d.coverWebOk),
                bookPics = o.optBoolean("bookPics", d.bookPics),
                chapterPic = o.optInt("chapterPic", d.chapterPic).coerceIn(0, 1),
                catBackStart = o.optBoolean("catBackStart", d.catBackStart),
                catSort = o.optInt("catSort", d.catSort).coerceIn(0, 3),
                catDesc = o.optBoolean("catDesc", d.catDesc),
                lastTabs = o.optBoolean("lastTabs", d.lastTabs),
                clockTab = o.optInt("clockTab", d.clockTab).coerceIn(0, 5),
                calcTab = o.optInt("calcTab", d.calcTab).coerceIn(0, 4),
                calcMem = o.optString("calcMem", d.calcMem),
                showSensitive = o.optBoolean("showSensitive", d.showSensitive),
                secureShots = o.optBoolean("secureShots", d.secureShots),
                scan = com.multiapp.data.scan.ScanSet.from(o.optJSONObject("scan")),
                catAsFiles = o.optJSONArray("catAsFiles")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: d.catAsFiles,
                galVideoRow = o.optBoolean("galVideoRow", d.galVideoRow),
                alarmStrip = o.optBoolean("alarmStrip", d.alarmStrip), alarmView = o.optInt("alarmView", d.alarmView).coerceIn(0, 3),
                viewerStyle = o.optInt("viewerStyle", d.viewerStyle).coerceIn(0, 1),
                toolList = o.optInt("toolList", d.toolList).coerceIn(0, 3),
                toolSubs = o.optBoolean("toolSubs", d.toolSubs),
                setColors = o.optInt("setColors", d.setColors).coerceIn(0, 1),
                setSimple = o.optBoolean("setSimple", d.setSimple),
                toolLast = o.optJSONObject("toolLast")?.let { a -> a.keys().asSequence().associateWith { a.optString(it) } } ?: d.toolLast,
                largeBlocks = o.optBoolean("largeBlocks", d.largeBlocks),
                downloadsDays = o.optBoolean("downloadsDays", d.downloadsDays),
                downloadsCard = o.optBoolean("downloadsCard", d.downloadsCard),
                trashGrid = o.optBoolean("trashGrid", d.trashGrid),
                shotApps = o.optBoolean("shotApps", d.shotApps),
                shotIcon = o.optBoolean("shotIcon", d.shotIcon),
                shotSeen = o.optBoolean("shotSeen", d.shotSeen),
                shotRead = o.optBoolean("shotRead", d.shotRead),
                shotClean = o.optBoolean("shotClean", d.shotClean),
                shotOldDays = o.optInt("shotOldDays", d.shotOldDays).coerceIn(1, 3650),
                filesParts = strs("filesParts") ?: d.filesParts,
                filesTiles = strs("filesTiles") ?: d.filesTiles,
                filesHidden = strs("filesHidden")?.toSet() ?: d.filesHidden,
                filesWa = o.optBoolean("filesWa", d.filesWa),
                filesPerRow = o.optInt("filesPerRow", d.filesPerRow).coerceIn(3, 5),
                filesTools = o.optInt("filesTools", d.filesTools).coerceIn(0, 2),
                filesRecent = o.optInt("filesRecent", d.filesRecent).coerceIn(0, 20),
                filesCounts = o.optBoolean("filesCounts", d.filesCounts),
                filesCompact = o.optBoolean("filesCompact", d.filesCompact),
                byUse = strs("byUse")?.toSet() ?: d.byUse,
                useCount = intMaps(o.optJSONObject("useCount")),
                usePins = intMaps(o.optJSONObject("usePins")),
                moveTargets = strs("moveTargets") ?: d.moveTargets,
                apkDir = o.optString("apkDir", d.apkDir),
                cloudOn = o.optBoolean("cloudOn", d.cloudOn),
                cloudDirs = strs("cloudDirs") ?: d.cloudDirs,
                toolsOrder = strs("toolsOrder") ?: d.toolsOrder, // p6-w5
                toolsHidden = strs("toolsHidden")?.toSet() ?: d.toolsHidden,
                selBars = o.optJSONObject("selBars")?.let { a -> a.keys().asSequence().associateWith { k -> a.optJSONArray(k)?.let { j -> (0 until j.length()).map { j.optString(it) } } ?: emptyList() } } ?: d.selBars,
                backupRec = o.optBoolean("backupRec", d.backupRec),
                backupAtt = o.optBoolean("backupAtt", d.backupAtt), // p6-w1
                backupCal = o.optBoolean("backupCal", d.backupCal),
                tileStyle = TileStyle.from(o.optJSONObject("tileStyle")), // restyle
                // an own style from before „Meine Stile“ becomes the first entry there
                ownTileStyles = o.optJSONArray("ownTileStyles")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { TileStyle.from(it) }.filter { it.own } }
                    ?: TileStyle.from(o.optJSONObject("tileStyle")).let { t -> if (t.own) listOf(t) else emptyList() },
                // PR 60 had one own look for Dateien only ("filesTileLook"); it becomes the Dateien entry
                tileAllSame = if (o.has("tileAllSame")) o.optBoolean("tileAllSame", d.tileAllSame) else o.optString("filesTileLook").isEmpty(),
                partStyles = o.optJSONObject("partStyles")?.let { j -> j.keys().asSequence().associateWith { Tr.load(j.optString(it)) }.filterValues { it.isNotEmpty() } }
                    ?: o.optString("filesTileLook").takeIf { it.isNotEmpty() }?.let { mapOf("files" to it) } ?: d.partStyles,
                habitsPauseAway = o.optBoolean("habitsPauseAway", d.habitsPauseAway), // tog-w15
                dayNote = o.optBoolean("dayNote", d.dayNote),
                evPhotos = o.optBoolean("evPhotos", d.evPhotos),
                tplJson = o.optString("tplJson", d.tplJson),
                calcFrac = o.optBoolean("calcFrac", d.calcFrac), // feat-w22
                calcProg = o.optBoolean("calcProg", d.calcProg),
                lyricsWeb = o.optBoolean("lyricsWeb", d.lyricsWeb),
                weather = o.optBoolean("weather", d.weather), weatherTown = o.optString("weatherTown", d.weatherTown), weatherCal = o.optBoolean("weatherCal", d.weatherCal),
                lyricsWifi = o.optBoolean("lyricsWifi", d.lyricsWifi),
                recText = o.optBoolean("recText", d.recText),
            )
        }
    }
}
