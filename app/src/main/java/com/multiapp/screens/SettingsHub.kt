package com.multiapp.screens

import androidx.compose.material.icons.rounded.SyncAlt
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.multiapp.ui.dragScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.automirrored.rounded.Help
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.launch
import com.multiapp.data.AppLock
import com.multiapp.data.Help
import com.multiapp.data.SettingsTerms
import com.multiapp.data.Setup
import com.multiapp.data.Store
import com.multiapp.data.Updater
import com.multiapp.ui.IconTile
import com.multiapp.ui.ModuleTopBar
import com.multiapp.ui.Nav
import com.multiapp.ui.rs
import com.multiapp.ui.ShrinkText
import com.multiapp.ui.StyleSymbol
import com.multiapp.ui.gap
import com.multiapp.ui.tileBack
import com.multiapp.ui.tileShape
import com.multiapp.ui.tint
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.automirrored.rounded.Undo

/**
 * One group of settings: an entry on the overview with its current state, and its own page.
 * [terms] are the names of the settings inside, for the search field (kept in [SettingsTerms]).
 * [mod]: the area the group belongs to; it then shows in that area's start-tile colour (look 5A), else in its [own] colour.
 * [jumps]: chips on top of a long page that jump to its parts (look 13C): chip label to the part's Section title.
 */
private class SetGroup(
    val key: String, val title: String, val icon: ImageVector, private val own: Color, val help: String,
    val terms: List<String>, val summary: @Composable () -> String, val content: @Composable () -> Unit,
    val mod: com.multiapp.ui.Mod? = null, val jumps: List<Pair<String, String>> = emptyList(),
    /** a page of „Einfach“: the group with everything, linked at its end */
    val full: String? = null,
) {
    /** Colour on the overview: Aussehen › „Farben in Einstellungen“ „Wie die Bereiche“ (also own tile colours) or „Einheitlich“. */
    val color: Color get() = when {
        Store.prefs.setColors == 1 -> SAME_COLOR
        mod != null -> mod.tint()
        else -> own
    }
}

/** The one neutral colour of all groups with „Farben in Einstellungen: Einheitlich“ (look 5B). */
private val SAME_COLOR = Color(0xFF4A4F6B)

private fun onOff(b: Boolean) = if (b) "an" else "aus"

private val groups: List<SetGroup> = listOf(
    SetGroup("look", "Aussehen und Designs", Icons.Rounded.Palette, Color(0xFF6B5B95), "einstellungen",
        SettingsTerms.of("look"),
        summary = {
            val s = Store.settings
            listOf(listOf("System", "Hell", "Dunkel")[s.themeMode.coerceIn(0, 2)],
                com.multiapp.ui.Accents.getOrNull(s.accent)?.first ?: "Eigene Farbe",
                if (s.black) "Tiefschwarz" else null, "Kacheln: " + com.multiapp.data.TileStyle.current.shownName).filterNotNull().joinToString(" · ")
        },
        content = { Section("Kachel-Stil") { TileStyleSection() }; Section("Aussehen") { LookSection() }; Section("Designs") { DesignsSection() }; Section("App-Symbol") { IconSection() }; Section("Eigene Symbole in der App-Liste") { AreaIconSection() } },
        jumps = listOf("Kachel-Stil" to "Kachel-Stil", "Farben" to "Aussehen", "Designs" to "Designs", "Symbol" to "App-Symbol")),
    SetGroup("lang", "Sprache der App", Icons.Rounded.Language, Color(0xFF3F6F8F), "einstellungen",
        SettingsTerms.of("lang"), summary = { languageSummary() }, content = { Section("Sprache der App") { LanguageSection() } }),
    SetGroup("start", "Startseite", Icons.Rounded.Home, Color(0xFF4A6491), "start",
        SettingsTerms.of("start"),
        summary = { "Heute-Karte ${onOff(Store.settings.showCard)} · ${com.multiapp.ui.Mod.entries.size - Store.settings.hiddenTiles.size} Kacheln" },
        content = {
            Section("Startseite") { CustomizeContent(scroll = false) }; Section("Plus-Menü") { PlusMenuEditor() }
            // Zusammenspiel 10A and 12A
            Section("Kurzbefehle am App-Symbol") { IconShortcutsEditor() }; Section("Im Textmenü anderer Apps") { TextMenuSection() }
        }),
    SetGroup("cal", "Kalender und Feiertage", Icons.Rounded.CalendarMonth, Color(0xFF3755C3), "kalender",
        SettingsTerms.of("cal"), mod = com.multiapp.ui.Mod.KALENDER,
        summary = {
            val p = Store.prefs
            listOf(p.holRegion.ifBlank { p.holCountry }.ifBlank { "Keine Feiertage" }, "KW ${onOff(p.showKw)}").joinToString(" · ")
        },
        content = { Section("Kalender") { CalendarPrefs() }; Section("Abonnierte Kalender") { CalSubsSection() } }),
    // re-check 17A: the Uhr settings, also here so the search finds them
    SetGroup("clock", "Uhr", Icons.Rounded.Alarm, Color(0xFF3755C3), "uhr",
        SettingsTerms.of("clock"), mod = com.multiapp.ui.Mod.UHR,
        summary = { "Wecker, Timer und Weltuhr" },
        content = { Section("Uhr") { ClockSettingsContent() } }),
    SetGroup("tasks", "Aufgaben und Notizen", Icons.Rounded.TaskAlt, Color(0xFF2E7D5B), "aufgaben",
        SettingsTerms.of("tasks"), mod = com.multiapp.ui.Mod.AUFGABEN,
        summary = { "Datum im Titel ${onOff(Store.prefs.dateParse != 0)} · Versionen ${onOff(Store.prefs.noteVersions)}" },
        content = { Section("Aufgaben") { TasksPrefs() }; Section("Notizen") { NotesPrefs() } }),
    SetGroup("files", "Dateien", Icons.Rounded.Folder, Color(0xFFD9622B), "dateien",
        SettingsTerms.of("files"), mod = com.multiapp.ui.Mod.DATEIEN,
        summary = { "${if (Store.settings.fileGrid) "Raster" else "Liste"} · versteckte Dateien ${onOff(Store.settings.showHidden)}" },
        content = { Section("Dateien") { FilesPrefs() }; Section("Scanner") { ScannerPrefs() } }),
    // re-check 17A: the Galerie settings, also here so the search finds them
    SetGroup("gallery", "Galerie", Icons.Rounded.PhotoLibrary, Color(0xFFD9622B), "galerie",
        SettingsTerms.of("gallery"), mod = com.multiapp.ui.Mod.GALERIE,
        summary = { "Fotos, Betrachter und Suche" },
        content = { Section("Galerie") { GallerySettingsContent() } }),
    SetGroup("library", "Bibliothek", Icons.Rounded.AutoStories, Color(0xFF8E5BD0), "bibliothek",
        SettingsTerms.of("library"), mod = com.multiapp.ui.Mod.BIBLIOTHEK,
        summary = { val p = Store.prefs; listOf(if (p.chapterPic == 0) "Bestes Bild" else "Erste echte Seite", "online ${onOff(p.coverWeb)}", "Dokumente ${onOff(com.multiapp.data.Library.user.docs)}").joinToString(" · ") },
        content = { Section("Titelbilder und Dokumente") { LibraryPrefs() } }),
    SetGroup("calc", "Rechner", Icons.Rounded.Calculate, Color(0xFF00796B), "rechner",
        SettingsTerms.of("calc"), mod = com.multiapp.ui.Mod.RECHNER,
        summary = { "Tasten, Ton und Nachkommastellen" },
        content = { Section("Rechner") { CalcPrefs() } }),
    SetGroup("tools", "Werkzeuge", Icons.Rounded.Handyman, Color(0xFFC2185B), "werkzeuge",
        SettingsTerms.of("tools"), mod = com.multiapp.ui.Mod.WERKZEUGE,
        summary = { val n = Store.prefs.toolsHidden.size; "${ToolPart.entries.size - n} Karten" + if (n > 0) " · $n ausgeblendet" else "" },
        content = { Section("Werkzeuge") { ToolsLayoutPref(); ByUseSwitch(com.multiapp.data.ByUse.TOOLS, onText = "Meistgenutzte Karten oben."); Spacer(Modifier.height(8.dp)); ToolListLookPicker() } }),
    SetGroup("feel", "Bedienung", Icons.Rounded.TouchApp, Color(0xFF5F6368), "einstellungen",
        SettingsTerms.of("feel"),
        summary = { "Animationen, Vibration und Wischen" },
        content = { Section("Bedienung") { FeelSection() }; Section("Nach Nutzung sortieren") { ByUseSection() } }),
    SetGroup("voice", "Sprache und Vorlesen", Icons.Rounded.RecordVoiceOver, Color(0xFF7E5A8C), "sprache",
        SettingsTerms.of("voice"), summary = { voiceSummary() }, content = { VoiceSettings() }),
    SetGroup("widgets", "Widgets und Schnelleinstellungen", Icons.Rounded.Widgets, Color(0xFF8A7A3E), "widgets",
        SettingsTerms.of("widgets"),
        summary = { "Aussehen der Widgets · Schnell-Kacheln" },
        content = { Section("App-Widgets (1 × 1)") { AppTilesSection() }; Section("Widgets") { WidgetLookSection() }; Section("Schnelleinstellungen") { QuickTilesSection() } }),
    SetGroup("lock", "Sperre und Berechtigungen", Icons.Rounded.Lock, Color(0xFFA04A4A), "einstellungen",
        SettingsTerms.of("lock"),
        summary = { "Sperre: ${AppLock.scope.label}" },
        content = { Section("Sperre") { LockSection() }; Section("Datenschutz") { PrivacySection() }; Section("Berechtigungen") { PermissionsContent() } }),
    SetGroup("backup", "Sicherung", Icons.Rounded.Backup, Color(0xFF4F7A73), "sicherung",
        SettingsTerms.of("backup"),
        summary = { val n = Store.backupJobs.size; if (n == 0) "Keine automatische Sicherung" else "$n ${if (n == 1) "Auftrag" else "Aufträge"}" },
        content = { BackupStatusCard(); Section("Sicherung als Datei") { BackupSection() }; Section("Automatische Sicherung") { CloudBackupSection() }; Section("Erinnern") { BackupRemindPrefs() }; Section("Frühere Stände") { SafetyCopiesSection() }
            Section("Aus anderer App übernehmen") { ForeignImportSection() } },
        jumps = listOf("Datei" to "Sicherung als Datei", "Automatisch" to "Automatische Sicherung", "Erinnern" to "Erinnern",
            "Stände" to "Frühere Stände", "Andere App" to "Aus anderer App übernehmen")),
    SetGroup("sync", "Abgleich", Icons.Rounded.SyncAlt, Color(0xFF3F6F8F), "abgleich",
        SettingsTerms.of("sync"),
        summary = { val o = com.multiapp.data.Sync.own(); val n = com.multiapp.data.Sync.rooms.count { it.list != null }
            listOfNotNull(if (o != null) "Eigene Geräte" else null, if (n > 0) com.multiapp.ui.anz(n, "geteilte Liste") else null).joinToString(" · ").ifEmpty { "Aus" } },
        content = { Section("Abgleich") { SyncSection() } }),
    SetGroup("online", "Online-Funktionen", Icons.Rounded.CloudOff, Color(0xFF6E6A62), "einstellungen",
        SettingsTerms.of("online"),
        summary = {
            val n = listOf(Updater.auto, Store.settings.ratesAuto, Store.prefs.schoolHol, Store.prefs.holOnline, Store.prefs.coverWeb, Store.prefs.lyricsWeb, Store.prefs.weather).count { it } + com.multiapp.data.CalSubs.subs.size
            if (n == 0) "Alles aus" else "$n an"
        },
        content = { Section("Online-Funktionen") { OnlineContent() } }),
    SetGroup("about", "Hilfe und Über", Icons.AutoMirrored.Rounded.Help, Color(0xFF5A7A4E), "start",
        SettingsTerms.of("about"),
        summary = { "Version ${Updater.currentName(LocalContext.current)}" },
        content = {
            HelpAndSetup()
            Section("Dein Jahr") { YearReviewEntry() }
            Section("Fehlerberichte") { CrashReportsSection() }
            Section("Über") {
                UpdateSection()
                AboutText()
            }
            Section(INSTALL_GUIDE) { InstallGuide() }
        }),
)

/** Help and the first questions again. */
@Composable
private fun HelpAndSetup() {
    Section("Hilfe und Einrichtung") {
        Text("Alle Funktionen erklärt, mit Suche. Oder die Fragen vom ersten Start noch einmal durchgehen.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { Help.open() }, modifier = Modifier.weight(1f)) { Text("Hilfe") }
            OutlinedButton(onClick = { Setup.show = true }, modifier = Modifier.weight(1f)) { Text("Einrichtung") }
        }
    }
}

@Composable
private fun AboutText() {
    Text("Kalender, Aufgaben, Notizen, Dateien, Archive, Rechner und App-Sicherung in einer App. Deine Daten bleiben auf dem Gerät. Ins Internet geht die App nur mit den Online-Funktionen, die du selbst einschaltest.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp))
}

/** „Einfach“ (long run 6A): the few everyday settings, about 25. Each page links to its group with everything. */
private val simple: List<SetGroup> = listOf(
    SetGroup("s:look", "Aussehen", Icons.Rounded.Palette, Color(0xFF6B5B95), "einstellungen", emptyList(),
        summary = { settingsSummary("look") }, full = "look",
        content = { Section("Aussehen") { LookSection(extras = false); TextSizePref() }; Section("Designs") { DesignsSection() } }),
    SetGroup("s:lang", "Sprache der App", Icons.Rounded.Language, Color(0xFF3F6F8F), "einstellungen", emptyList(),
        summary = { languageSummary() }, content = { Section("Sprache der App") { LanguageSection() } }),
    SetGroup("s:start", "Startseite", Icons.Rounded.Home, Color(0xFF4A6491), "start", emptyList(),
        summary = { settingsSummary("start") }, full = "start",
        content = {
            Section("Heute-Karte") {
                val s = Store.settings
                ChoiceRow(listOf("Ausführlich", "Kompakt", "Aus"), if (!s.showCard) 2 else Store.look.cardStyle) {
                    Store.settings = s.copy(showCard = it != 2)
                    if (it != 2) Store.look = Store.look.copy(cardStyle = it)
                    Store.save()
                }
            }
            Section("Kacheln") { TilesPickList() }
        }),
    SetGroup("s:remind", "Erinnerungen", Icons.Rounded.Notifications, Color(0xFF2E7D5B), "aufgaben", emptyList(),
        summary = {
            com.multiapp.data.TaskMore.ensure(LocalContext.current)
            "Plane deinen Tag ${onOff(Store.prefs.planNotif)} · Schlummern " + com.multiapp.data.TaskMore.snooze.firstOrNull()?.let { com.multiapp.data.TaskMore.label(it) }.orEmpty()
        }, full = "tasks",
        content = {
            Section("Am Morgen") { PlanPref() }
            Section("Schlummern") { SnoozePrefs() }
            Section("Termine") { AllDayRemPref() }
        }),
    SetGroup("s:lock", "Sperre", Icons.Rounded.Lock, Color(0xFFA04A4A), "einstellungen", emptyList(),
        summary = { settingsSummary("lock") }, full = "lock",
        content = { Section("Sperre") { LockSection() }; Section("Berechtigungen") { PermissionsContent() } }),
    SetGroup("s:backup", "Sicherung", Icons.Rounded.Backup, Color(0xFF4F7A73), "sicherung", emptyList(),
        summary = { settingsSummary("backup") }, full = "backup",
        content = { BackupStatusCard(); Section("Sicherung als Datei") { BackupSection() }; Section("Automatische Sicherung") { CloudBackupSection() } }),
    SetGroup("s:update", "Updates", Icons.Rounded.SystemUpdate, Color(0xFF6E6A62), "einstellungen", emptyList(),
        summary = { if (Updater.auto) "Automatisch, ${Updater.everyLabel(Updater.every)}" else "Von Hand" }, full = "about",
        content = { Section("Automatisch") { AutoUpdatePref() }; Section("Version") { UpdateSection() } }),
    SetGroup("s:about", "Hilfe und Über", Icons.AutoMirrored.Rounded.Help, Color(0xFF5A7A4E), "start", emptyList(),
        summary = { settingsSummary("about") }, full = "about",
        content = { HelpAndSetup(); Section("Über") { AboutText() } }),
)

/** Heading of the guide card; also searchable. */
private const val INSTALL_GUIDE = "Damit Updates weiter gehen"

/** Settings matching [q] for the start page's search (picked 15A): group key, the matching word, the group's title. */
internal fun settingsHits(q: String): List<Triple<String, String, String>> {
    val t = q.trim(); if (t.isEmpty()) return emptyList()
    val byTerm = groups.flatMap { g -> (listOf(g.title) + g.terms).filter { it.contains(t, true) }.map { Triple(g.key, it, g.title) } }
    // help tips that lead to a settings page ("Hinführen"), found by their title or text
    val byHelp = com.multiapp.data.Help.jumps.mapNotNull { (k, v) ->
        val key = v.second.removePrefix("set:").takeIf { v.second.startsWith("set:") } ?: return@mapNotNull null
        val g = groups.firstOrNull { it.key == key } ?: return@mapNotNull null
        val tip = k.substringAfter('/')
        val text = com.multiapp.data.Help.topics.firstOrNull { it.key == k.substringBefore('/') }?.tips?.firstOrNull { it.first == tip }?.second.orEmpty()
        if (tip.contains(t, true) || com.multiapp.data.Help.plain(text).contains(t, true)) Triple(g.key, tip, g.title) else null
    }
    return (byTerm + byHelp).distinctBy { it.first + "|" + it.second.lowercase() }
}

/** Opens a settings group from elsewhere (e.g. a "Zur Einstellung" button in the help). */
object SettingsNav { var page by mutableStateOf<String?>(null) }

/** The one-line state of a settings group, as shown on the overview (also used by the setup's end page). */
@Composable
internal fun settingsSummary(key: String): String = groups.firstOrNull { it.key == key }?.summary?.invoke() ?: ""

/** Einstellungen: overview of groups with their state, search and quick switches; each group has its own page. */
@Composable
fun SettingsScreen(nav: Nav) {
    var q by rememberSaveable { mutableStateOf("") }
    // a notification or tip can open one page directly ("set:<group>")
    androidx.compose.runtime.LaunchedEffect(nav.pending) {
        nav.takeFor(com.multiapp.ui.Mod.EINSTELLUNGEN)?.takeIf { it.startsWith("set:") }?.let { SettingsNav.page = it.removePrefix("set:") }
    }
    val page = (groups + simple).firstOrNull { it.key == SettingsNav.page }
    // 0 Einfach, 1 Alles, 2 Geändert (long run 6A, 6B); the first two are kept
    var changed by rememberSaveable { mutableStateOf(false) }
    // A page opened straight from another area (Kalender › Kalender-Einstellungen, a help link): back returns there
    val direct = remember { if (nav.from != null) SettingsNav.page else null }
    if (page != null) {
        val up: () -> Unit = {
            SettingsNav.page = null
            if (direct != null && page.key == direct && nav.from != null) nav.back()
        }
        BackHandler { up() }
        Scaffold(topBar = {
            ModuleTopBar(page.title, nav, onBack = up) {
                IconButton(onClick = { Help.open(page.help) }) { Icon(Icons.AutoMirrored.Rounded.HelpOutline, "Hilfe") }
            }
        }) { pad ->
            val scroll = rememberScrollState()
            val spots = remember(page.key) { SectionSpots() }
            val drag = remember(scroll) { com.multiapp.ui.DragScroll(scroll) }
            Column(Modifier.padding(pad).fillMaxSize()) {
                // long pages (look 13C): one row of part chips stays on top, a tap jumps to that part
                if (page.jumps.isNotEmpty()) SectionChips(page.jumps, spots, scroll)
                Column(Modifier.weight(1f).fillMaxWidth().dragScroll(drag).verticalScroll(scroll)
                    .onGloballyPositioned { spots.content = it }.padding(horizontal = 12.dp)) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalSectionSpots provides (if (page.jumps.isNotEmpty()) spots else null),
                        com.multiapp.ui.LocalDragScroll provides drag) {
                        page.content()
                    }
                    page.full?.let { k ->
                        OutlinedButton(onClick = { SettingsNav.page = k }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                            Text("Alle Einstellungen: " + (groups.firstOrNull { it.key == k }?.title ?: ""), textAlign = TextAlign.Center)
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
        return
    }
    val gs = if (Store.prefs.setSimple) simple else groups
    val ctx = LocalContext.current
    val mine = changedSettings(ctx)
    val views: @Composable (Modifier) -> Unit = { m ->
        ChoiceRow(listOf("Einfach", "Alles", if (mine.isEmpty()) "Geändert" else "Geändert · ${mine.size}"),
            if (changed) 2 else if (Store.prefs.setSimple) 0 else 1, m) {
            changed = it == 2
            if (it != 2) setPrefs(Store.prefs.copy(setSimple = it == 0))
        }
    }
    if (changed && q.isBlank()) {
        BackHandler { changed = false }
        Scaffold(topBar = { ModuleTopBar("Einstellungen", nav) { PartStyleMenu(com.multiapp.data.TilePart.SETTINGS) } }) { pad ->
            ChangedList(mine, q, { q = it }, views, Modifier.padding(pad))
        }
        return
    }
    val arr = com.multiapp.data.TileStyle.current.settings
    if (arr != com.multiapp.data.SettingsArrangement.TODAY) {
        Scaffold(topBar = { ModuleTopBar("Einstellungen", nav) { PartStyleMenu(com.multiapp.data.TilePart.SETTINGS) } }) { pad -> TiledOverview(arr, gs, q, { q = it }, views, Modifier.padding(pad)) }
        return
    }
    Scaffold(topBar = { ModuleTopBar("Einstellungen", nav) { PartStyleMenu(com.multiapp.data.TilePart.SETTINGS) } }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                // the app's one search field (picked 7A)
                com.multiapp.ui.SearchBox(q, { q = it }, "Einstellungen durchsuchen")
            }
            val t = q.trim()
            if (t.isNotEmpty()) {
                val hits = searchHits(t)
                val help = helpHits(t)
                if (hits.isEmpty() && help.isEmpty()) item {
                    com.multiapp.ui.EmptyState(androidx.compose.material.icons.Icons.Rounded.SearchOff, MaterialTheme.colorScheme.primary, "Nichts gefunden für „$t“", "Keine Einstellung heißt so.", size = com.multiapp.ui.EmptySize.SEARCH,
                        action = "In der Hilfe suchen", onAction = { Help.open(); Help.query = t })
                }
                items(hits) { (term, g) -> GroupRow(g, term, g.title) }
                items(help) { h -> HelpHitRow(h) }
            } else {
                item { views(Modifier.padding(horizontal = 16.dp)) }
                item { QuickSwitches() }
                items(gs, key = { it.key }) { g -> GroupRow(g, g.title, g.summary()) }
            }
        }
    }
}

/**
 * The row of part chips on top of a long settings page (look 13C): one row, equally wide chips that fill the width;
 * the part in view is marked, a tap scrolls to that part.
 */
@Composable
private fun SectionChips(jumps: List<Pair<String, String>>, spots: SectionSpots, scroll: androidx.compose.foundation.ScrollState) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val slack = with(androidx.compose.ui.platform.LocalDensity.current) { 24.dp.roundToPx() }
    // the last part whose heading has reached the top; the last one when the page is scrolled to the end
    val cur by remember(jumps) {
        androidx.compose.runtime.derivedStateOf {
            val v = scroll.value
            if (scroll.maxValue in 1..v) jumps.lastIndex
            else jumps.indexOfLast { (spots.top(it.second) ?: Int.MAX_VALUE) <= v + slack }.coerceAtLeast(0)
        }
    }
    ChoiceRow(jumps.map { it.first }, cur, Modifier.padding(horizontal = 12.dp)) { i ->
        spots.top(jumps[i].second)?.let { y -> scope.launch { scroll.animateScrollTo(y) } }
    }
}

/** Search hits for [t] across all groups: the matching word and its group. */
private fun searchHits(t: String) = groups.flatMap { g ->
    (listOf(g.title) + g.terms).filter { it.contains(t, true) }.map { it to g }
}.distinctBy { it.first + it.second.key }

/** A help tip or chapter found by the settings search (look 4C): its name, the chapter key and the chapter title. */
private class HelpHit(val name: String, val key: String, val chapter: String)

/**
 * Help chapters and tips matching [t] (look 4C), shown under the settings hits: names first,
 * then tips whose text has the word (from 4 letters on, so short words don't list half the help). At most 8.
 */
private fun helpHits(t: String): List<HelpHit> {
    val byName = mutableListOf<HelpHit>()
    val byText = mutableListOf<HelpHit>()
    Help.topics.forEach { top ->
        if (top.title.contains(t, true)) byName += HelpHit(top.title, top.key, top.title)
        top.tips.forEach { (name, text) ->
            when {
                name.contains(t, true) -> byName += HelpHit(name, top.key, top.title)
                t.length >= 4 && Help.plain(text).contains(t, true) -> byText += HelpHit(name, top.key, top.title)
            }
        }
    }
    return (byName + byText).distinctBy { it.key + "|" + it.name.lowercase() }.take(8)
}

/** One help hit: opens that help chapter. */
@Composable
private fun HelpHitRow(h: HelpHit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().clickable { Help.open(h.key) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconTile(Icons.AutoMirrored.Rounded.HelpOutline, SAME_COLOR, 40.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text("Hilfe: ${h.name}", style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Hilfe › ${h.chapter}", style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = muted)
    }
}

/**
 * The overview in the Kachel-Stil arrangements: slim search field, the quick switches as one row of chips,
 * then the groups as tiles (A: 2 per row with their state, "Hilfe und Über" as a slim last row;
 * B: a light list of slim tiles; C: 3 per row, big symbols with names only).
 */
@Composable
private fun TiledOverview(arr: com.multiapp.data.SettingsArrangement, groups: List<SetGroup>, q: String, setQ: (String) -> Unit,
    views: @Composable (Modifier) -> Unit, modifier: Modifier) {
    val st = com.multiapp.ui.tileStyleHere()
    val gap = st.gap
    val side = 8.dp
    Column(modifier.fillMaxSize()) {
        SlimSearch(q, setQ, Modifier.padding(horizontal = side, vertical = 4.dp))
        val t = q.trim()
        if (t.isNotEmpty()) {
            val hits = searchHits(t)
            val help = helpHits(t)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                if (hits.isEmpty() && help.isEmpty()) item {
                    com.multiapp.ui.EmptyState(androidx.compose.material.icons.Icons.Rounded.SearchOff, MaterialTheme.colorScheme.primary, "Nichts gefunden für „$t“", "Keine Einstellung heißt so.", size = com.multiapp.ui.EmptySize.SEARCH,
                        action = "In der Hilfe suchen", onAction = { Help.open(); Help.query = t })
                }
                items(hits) { (term, g) -> GroupRow(g, term, g.title) }
                items(help) { h -> HelpHitRow(h) }
            }
        } else {
            views(Modifier.padding(horizontal = side))
            QuickChips(Modifier.padding(horizontal = side, vertical = 2.dp))
            Spacer(Modifier.height(6.dp))
            when (arr) {
                com.multiapp.data.SettingsArrangement.B -> LazyColumn(
                    Modifier.fillMaxSize(), contentPadding = PaddingValues(start = side, end = side, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(gap * .8f),
                ) {
                    items(groups, key = { it.key }) { g -> SlimTile(g, stacked = true, Modifier.height(50.dp)) }
                }
                else -> androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                    val c = arr == com.multiapp.data.SettingsArrangement.C
                    val cols = if (c) 3 else 2
                    val main = if (c) groups else groups.filter { !it.key.endsWith("about") }
                    val rows = main.chunked(cols)
                    val slim = 46.dp
                    // rows share the screen; on small screens they keep a minimum height and the page scrolls
                    val free = maxHeight - 24.dp - (if (c) 0.dp else slim + gap) - gap * (rows.size - 1)
                    val rowH = (free / rows.size).coerceAtLeast(if (c) 92.dp else 76.dp)
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = side),
                        verticalArrangement = Arrangement.spacedBy(gap)) {
                        rows.forEach { row ->
                            Row(Modifier.fillMaxWidth().height(rowH), horizontalArrangement = Arrangement.spacedBy(gap)) {
                                row.forEach { g ->
                                    if (c) BigSymbolTile(g, Modifier.weight(1f).fillMaxSize())
                                    else com.multiapp.ui.StyledTile(g.icon, g.color, g.title, Modifier.weight(1f).fillMaxSize(),
                                        info = g.summary(), nameSize = 13.5.sp, infoSize = 12.sp, symbolSize = 28.dp, pad = 8.dp,
                                        corner = 18, markSize = 66.dp, nameLines = 2, infoLines = 3) { SettingsNav.page = g.key }
                                }
                                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        if (!c) groups.firstOrNull { it.key.endsWith("about") }?.let { g ->
                            SlimTile(g, stacked = false, Modifier.height(slim))
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

/** A slim full-width tile: symbol, name and state (under the name when [stacked], else beside it), arrow at the end. */
@Composable
private fun SlimTile(g: SetGroup, stacked: Boolean, modifier: Modifier) {
    val st = com.multiapp.ui.tileStyleHere()
    val shape = st.tileShape(16)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier.fillMaxWidth().tileBack(g.color, shape, st).clip(shape).clickable { SettingsNav.page = g.key }
            .padding(start = 9.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StyleSymbol(g.icon, g.color, if (stacked) 30.dp else 28.dp)
        if (stacked) Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(g.title, style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp), fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(g.summary(), style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            Text(g.title, Modifier.padding(start = 9.dp), style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp),
                fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(g.summary(), Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.bodySmall, color = muted,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = muted, modifier = Modifier.size(20.dp))
    }
}

/** Arrangement C: a big symbol in the style's form with the name under it, centred. */
@Composable
private fun BigSymbolTile(g: SetGroup, modifier: Modifier) {
    val st = com.multiapp.ui.tileStyleHere()
    val shape = st.tileShape(20)
    Column(
        modifier.tileBack(g.color, shape, st).clip(shape).clickable { SettingsNav.page = g.key }.padding(horizontal = 7.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        StyleSymbol(g.icon, g.color, 40.dp)
        Spacer(Modifier.height(8.dp))
        ShrinkText(g.title, MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp, textAlign = TextAlign.Center), 2, FontWeight.SemiBold)
    }
}

/** A slimmer search field (42 dp) with a thin outline, for the tiled overviews. */
@Composable
private fun SlimSearch(q: String, setQ: (String) -> Unit, modifier: Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier.fillMaxWidth().height(42.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest, rs(21))
            .border(1.2.dp, MaterialTheme.colorScheme.outline.copy(alpha = .7f), rs(21))
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = muted, modifier = Modifier.size(22.dp))
        Box(Modifier.weight(1f).padding(start = 10.dp), contentAlignment = Alignment.CenterStart) {
            if (q.isEmpty()) Text("Einstellungen durchsuchen", color = muted, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            androidx.compose.foundation.text.BasicTextField(q, setQ, Modifier.fillMaxWidth(), singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary))
        }
        if (q.isNotEmpty()) IconButton(onClick = { setQ("") }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.Close, "Leeren") }
        if (com.multiapp.data.Voice.micFields) com.multiapp.ui.MicButton(q, setQ, replace = true)
    }
}

/** The four quick switches as one row of chips: filled in the accent colour when on, outlined when off. */
@Composable
private fun QuickChips(modifier: Modifier) {
    val ctx = LocalContext.current
    val s = Store.settings
    val dark = s.themeMode == 2 || (s.themeMode == 0 && androidx.compose.foundation.isSystemInDarkTheme())
    val tiles = listOf(
        Triple(Icons.Rounded.DarkMode, "Dunkel", dark) to {
            Store.settings = s.copy(themeMode = if (dark) 1 else 2); Store.save()
        },
        Triple(Icons.Rounded.Lock, "Sperre", AppLock.scope != AppLock.Scope.OFF) to { SettingsNav.page = "lock" },
        Triple(Icons.Rounded.SystemUpdate, "Updates", Updater.auto) to { Updater.setAuto(ctx, !Updater.auto) },
        Triple(Icons.Rounded.Backup, "Sichern", Store.backupJobs.isNotEmpty()) to { SettingsNav.page = "backup" },
    )
    val fit = com.multiapp.ui.rememberFitGroup()
    val cs = MaterialTheme.colorScheme
    val onBg = androidx.compose.ui.graphics.lerp(if (com.multiapp.ui.darkSurface()) Color(0xFF17171E) else Color.White, cs.primary, .62f)
    Row(modifier.fillMaxWidth().height(36.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        tiles.forEach { (t, click) ->
            val (icon, label, on) = t
            val shape = rs(13)
            val fg = if (on) Color.White else cs.onSurfaceVariant
            Row(
                Modifier.weight(1f).fillMaxSize()
                    .then(if (on) Modifier.background(onBg, shape)
                        else Modifier.background(cs.surfaceContainerLowest, shape).border(1.2.dp, cs.outline.copy(alpha = .7f), shape))
                    .clip(shape).clickable(onClick = click).padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null, tint = fg, modifier = Modifier.size(17.dp))
                com.multiapp.ui.FitText(label, Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelLarge,
                    color = fg, fontWeight = FontWeight.SemiBold, group = fit)
            }
        }
    }
}

@Composable
private fun GroupRow(g: SetGroup, title: String, sub: String) {
    Row(Modifier.fillMaxWidth().clickable { SettingsNav.page = g.key }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconTile(g.icon, g.color, 40.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * „Geändert“ (long run 6B): every setting that isn't as after a fresh install, with its value and the standard.
 * A tap opens its group, ↶ sets only this one back.
 */
@Composable
private fun ChangedList(mine: List<ChangedSetting>, q: String, setQ: (String) -> Unit, views: @Composable (Modifier) -> Unit, modifier: Modifier) {
    val ctx = LocalContext.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { com.multiapp.ui.SearchBox(q, setQ, "Einstellungen durchsuchen") }
        item { views(Modifier.padding(horizontal = 16.dp)) }
        if (mine.isEmpty()) item {
            com.multiapp.ui.EmptyState(Icons.Rounded.SettingsBackupRestore, MaterialTheme.colorScheme.primary, "Alles ist auf Standard",
                "Was du änderst, steht dann hier und lässt sich einzeln zurücksetzen.", size = com.multiapp.ui.EmptySize.SEARCH)
        }
        items(mine, key = { it.group + "|" + it.title }) { c ->
            val g = groups.first { it.key == c.group }
            Row(Modifier.fillMaxWidth().clickable { SettingsNav.page = g.key }.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconTile(g.icon, g.color, 40.dp)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(c.title, style = MaterialTheme.typography.bodyLarge)
                    Text("${c.now} · Standard: ${c.def}", style = MaterialTheme.typography.bodySmall, color = muted)
                }
                IconButton(onClick = {
                    val back = c.reset
                    back()
                    com.multiapp.ui.toast(ctx, "„${c.title}“ ist wieder auf Standard: ${c.def}")
                }) { Icon(Icons.AutoMirrored.Rounded.Undo, "${c.title} zurücksetzen", tint = MaterialTheme.colorScheme.primary) }
            }
        }
        if (mine.isNotEmpty()) item {
            Text("↶ setzt nur diese eine zurück. Eigene Farben, Reihenfolgen und Listen stehen hier nicht.", Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodySmall, color = muted)
        }
    }
}

/** Four switches that fill the width: dark mode, lock, updates and backup. */
@Composable
private fun QuickSwitches() {
    val ctx = LocalContext.current
    val s = Store.settings
    val dark = s.themeMode == 2 || (s.themeMode == 0 && androidx.compose.foundation.isSystemInDarkTheme())
    val tiles = listOf(
        Triple(Icons.Rounded.DarkMode, "Dunkel", dark) to {
            Store.settings = s.copy(themeMode = if (dark) 1 else 2); Store.save()
        },
        Triple(Icons.Rounded.Lock, "Sperre", AppLock.scope != AppLock.Scope.OFF) to { SettingsNav.page = "lock" },
        Triple(Icons.Rounded.SystemUpdate, "Updates", Updater.auto) to { Updater.setAuto(ctx, !Updater.auto) },
        Triple(Icons.Rounded.Backup, "Sichern", Store.backupJobs.isNotEmpty()) to { SettingsNav.page = "backup" },
    )
    val tileFit = com.multiapp.ui.rememberFitGroup()
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.forEach { (t, click) ->
            val (icon, label, on) = t
            Surface(onClick = click, shape = rs(16), modifier = Modifier.weight(1f),
                color = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(icon, null, tint = if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                    com.multiapp.ui.FitText(label, style = MaterialTheme.typography.labelMedium,
                        color = if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp), group = tileFit)
                }
            }
        }
    }
}

/** Green card on top of Sicherung: is everything backed up, and when was the last run. */
@Composable
private fun BackupStatusCard() {
    val jobs = Store.backupJobs
    val last = jobs.filter { it.lastRun > 0 }.maxByOrNull { it.lastRun }
    val failed = jobs.any { it.lastRun > 0 && !it.lastOk }
    val (title, sub) = when {
        jobs.isEmpty() -> "Keine automatische Sicherung" to "Sichere unten als Datei oder lege einen Auftrag an."
        failed -> "Eine Sicherung hat nicht geklappt" to (jobs.first { it.lastRun > 0 && !it.lastOk }.let { "${it.name}: ${it.lastResult}" })
        last == null -> "Noch nicht gelaufen" to "${jobs.size} ${if (jobs.size == 1) "Auftrag" else "Aufträge"} angelegt"
        else -> "Alles gesichert" to "Zuletzt ${com.multiapp.ui.relDay(com.multiapp.ui.millisToDate(last.lastRun))} ${com.multiapp.ui.millisToTime(last.lastRun).let { "%02d:%02d".format(it.hour, it.minute) }} · ${last.name}"
    }
    val ok = jobs.isNotEmpty() && !failed && last != null
    // "Alles gesichert" in the app's status green (picked look 9B), light or dark with the app's Hell/Dunkel
    val bg = when { failed -> com.multiapp.ui.Status.FEHLER.bg(); ok -> com.multiapp.ui.Status.GUT.bg(); else -> MaterialTheme.colorScheme.surfaceContainerHigh }
    val fg = when { failed -> com.multiapp.ui.Status.FEHLER.on(); ok -> com.multiapp.ui.Status.GUT.on(); else -> MaterialTheme.colorScheme.onSurface }
    Surface(shape = rs(20), color = bg, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(when { failed -> Icons.Rounded.ErrorOutline; ok -> Icons.Rounded.CheckCircle; else -> Icons.Rounded.CloudQueue }, null,
                Modifier.size(30.dp), tint = if (ok) com.multiapp.ui.Status.GUT.fg() else fg)
            Column(Modifier.padding(start = 12.dp)) {
                Text(title, fontWeight = FontWeight.Medium, color = fg, style = MaterialTheme.typography.titleMedium)
                Text(sub, color = fg.copy(alpha = .85f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
