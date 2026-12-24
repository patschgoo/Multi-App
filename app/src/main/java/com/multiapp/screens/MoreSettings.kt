package com.multiapp.screens

import com.multiapp.ui.anz

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.multiapp.data.Prefs
import com.multiapp.data.Reminders
import com.multiapp.data.Store
import com.multiapp.ui.TimePick
import com.multiapp.ui.de
import java.time.LocalTime

fun setPrefs(p: Prefs) { Store.prefs = p; Store.save() }

/**
 * Long-press on a setting: „Auf Standard zurücksetzen“ (when [reset] is given and the value differs) and
 * „Was macht das?“ (opens the help, searching for the setting's name).
 */
@Composable
fun PrefMenu(title: String, open: Boolean, onClose: () -> Unit, reset: (() -> Unit)?, defLabel: String?) {
    DropdownMenu(open, onClose) {
        if (reset != null) DropdownMenuItem(text = { Text("Auf Standard zurücksetzen" + (defLabel?.let { " ($it)" } ?: "")) },
            leadingIcon = { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.RestartAlt, null) },
            onClick = { onClose(); reset() })
        DropdownMenuItem(text = { Text("Was macht das?") },
            leadingIcon = { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.HelpOutline, null) },
            onClick = { onClose(); com.multiapp.data.Help.open(); com.multiapp.data.Help.query = title })
    }
}

/** On/off setting. [def] = the value a fresh install has, for „Auf Standard zurücksetzen“ on long-press. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PrefSwitch(title: String, sub: String?, on: Boolean, def: Boolean? = null, onChange: (Boolean) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().combinedClickable(onClick = { onChange(!on) }, onLongClick = { menu = true }).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title)
                if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(on, onChange)
        }
        PrefMenu(title, menu, { menu = false }, if (def != null && def != on) ({ onChange(def) }) else null, def?.let { if (it) "an" else "aus" })
    }
}

/** The chosen value on the right of a row: at most 45 % wide, so that a long one doesn't squeeze the title until its words split. */
@Composable
private fun PrefShown(value: String) = Text(value, Modifier.layout { m, c ->
    val p = m.measure(if (c.hasBoundedWidth) c.copy(minWidth = 0, maxWidth = c.maxWidth * 45 / 100) else c)
    layout(p.width, p.height) { p.place(0, 0) }
}, color = MaterialTheme.colorScheme.primary, textAlign = androidx.compose.ui.text.style.TextAlign.End)

/** A row that shows the current value and opens a menu of [options]. Long-press: [PrefMenu]. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PrefChoice(title: String, sub: String?, options: List<String>, selected: Int, def: Int? = null, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    Box {
        PrefMenu(title, menu, { menu = false }, if (def != null && def != selected) ({ onPick(def) }) else null, def?.let { options.getOrNull(it) })
        Row(Modifier.fillMaxWidth().combinedClickable(onClick = { open = true }, onLongClick = { menu = true }).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title)
                if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            PrefShown(options.getOrElse(selected) { "" })
        }
        DropdownMenu(open, { open = false }) {
            options.forEachIndexed { i, o -> DropdownMenuItem(text = { Text(o) }, onClick = { open = false; onPick(i) }) }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PrefValue(title: String, value: String, sub: String? = null, onClick: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = { menu = true }).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title)
                if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            PrefShown(value)
        }
        PrefMenu(title, menu, { menu = false }, null, null)
    }
}

/** The morning notification „Plane deinen Tag“ and its time; also on the „Einfach“ page of Erinnerungen. */
@Composable
internal fun PlanPref() {
    val ctx = LocalContext.current
    val p = Store.prefs
    var pickTime by remember { mutableStateOf(false) }
    val askNotif = com.multiapp.ui.rememberNotificationAsk()
    PrefSwitch("Morgens „Plane deinen Tag“", "Benachrichtigung mit Aufgaben von gestern, überfälligen und heute fälligen", p.planNotif, def = com.multiapp.data.Prefs().planNotif) {
        setPrefs(p.copy(planNotif = it)); Reminders.schedulePlan(ctx)
        if (it) askNotif()
    }
    if (p.planNotif) PrefValue("Uhrzeit", LocalTime.of(p.planTime / 60, p.planTime % 60).de()) { pickTime = true }
    if (pickTime) TimePick(LocalTime.of(p.planTime / 60, p.planTime % 60), { pickTime = false }) { t ->
        setPrefs(Store.prefs.copy(planTime = t.hour * 60 + t.minute)); Reminders.schedulePlan(ctx)
    }
}

@Composable
fun TasksPrefs() {
    val ctx = LocalContext.current
    val p = Store.prefs
    PrefChoice("Datum im Titel erkennen", "„Zahnarzt morgen 9 Uhr !“ → Datum, Erinnerung, Wichtig; „#Liste“ wählt die Liste",
        listOf("Aus", "Automatisch", "Nur vorschlagen"), p.dateParse) { setPrefs(p.copy(dateParse = it)) }
    PlanPref()
    PrefChoice("Gewohnheiten in Aufgaben", "Als zweiter Reiter oben oder als Chip bei den Listen. Eine eigene Kachel gibt es unter Einstellungen › Startseite.",
        listOf("Reiter oben", "Chip"), if (p.habitTabs) 0 else 1, def = 0) { setPrefs(p.copy(habitTabs = it == 0)) }
    PrefSwitch("Erledigte Aufgaben nach 90 Tagen löschen", "Sie kommen zuerst in den Papierkorb der Aufgaben und lassen sich dort noch ${anz(Store.TASK_TRASH_DAYS, "Tag")} zurückholen", p.purgeDone, def = com.multiapp.data.Prefs().purgeDone) {
        setPrefs(p.copy(purgeDone = it))
        if (it) Store.purgeOldDone().let { n -> if (n > 0) com.multiapp.ui.toast(ctx, "$n erledigte Aufgaben in den Papierkorb gelegt") }
    }
    // swiping a task row, each direction on its own (picked 11C)
    val keys = SWIPE_ACTIONS.map { it.first }
    val names = SWIPE_ACTIONS.map { it.second }
    val d = com.multiapp.data.Prefs()
    PrefChoice("Nach rechts wischen", "Auf einer Aufgabe in der Liste", names, keys.indexOf(p.taskSwipeRight).coerceAtLeast(0), def = keys.indexOf(d.taskSwipeRight)) {
        setPrefs(Store.prefs.copy(taskSwipeRight = keys[it]))
    }
    PrefChoice("Nach links wischen", "Auf einer Aufgabe in der Liste", names, keys.indexOf(p.taskSwipeLeft).coerceAtLeast(0), def = keys.indexOf(d.taskSwipeLeft)) {
        setPrefs(Store.prefs.copy(taskSwipeLeft = keys[it]))
    }
    // Gewohnheiten: what tapping a habit opens (picked 7: today is the default, both pages selectable)
    PrefChoice("Gewohnheit antippen öffnet", "In Aufgaben › Gewohnheiten", listOf("Nichts Neues", "Ausführliche Seite", "Einfache Seite"),
        Store.look.habitTap, def = com.multiapp.data.Look().habitTap) { setLook(Store.look.copy(habitTap = it)) }
    // features 10C and 13A: @tag chips, snooze buttons
    TaskExtrasPrefs()
}

@Composable
fun NotesPrefs() {
    val p = Store.prefs
    PrefSwitch("Papierkorb für Notizen", "Gelöschte Notizen bleiben 30 Tage und lassen sich wiederherstellen", p.noteTrash, def = com.multiapp.data.Prefs().noteTrash) { setPrefs(p.copy(noteTrash = it)) }
    PrefSwitch("Frühere Versionen", "Den Stand jedes Tages aufheben (bis 30 je Notiz, nicht bei gesperrten Notizen)", p.noteVersions, def = com.multiapp.data.Prefs().noteVersions) { setPrefs(p.copy(noteVersions = it)) }
    // features 6 and 8
    val ctx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.multiapp.data.NoteExtras.load(ctx) } }
    Label("Formatierung")
    ChoiceRow(listOf("Beim Schreiben", "Volle Formatierung"), com.multiapp.data.NoteExtras.format) { com.multiapp.data.NoteExtras.setFormat(ctx, it) }
    Text(if (com.multiapp.data.NoteExtras.format == 0) "Fett, kursiv, Überschriften, Listen und Häkchen über der Tastatur. Gespeichert als Markdown, Export bleibt reiner Text."
        else "Dazu unterstrichen, Farben und Größen. Beim Teilen und als .txt fallen diese weg.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    PrefSwitch("Text in Fotos lesen", "Text in Notizfotos auf dem Handy erkennen, damit die Suche ihn findet (nicht bei gesperrten Notizen)",
        com.multiapp.data.NoteExtras.photoText, def = true) { com.multiapp.data.NoteExtras.setPhotoText(ctx, it) }
    val l = Store.look
    Label("Ansicht")
    ChoiceRow(listOf("Kacheln", "Liste", "Groß"), l.notesView) { setLook(l.copy(notesView = it)) }
    Label("Vorschau")
    ChoiceRow(listOf("1 Zeile", "3 Zeilen", "Alles"), l.notePreview) { setLook(l.copy(notePreview = it)) }
    PrefSwitch("Farben der Notizen", "Aus: alle Karten in der neutralen Farbe", l.noteColors, def = com.multiapp.data.Look().noteColors) { setLook(l.copy(noteColors = it)) }
    if (l.noteColors) {
        Label("Notizfarben im Dunkeln")
        ChoiceRow(com.multiapp.ui.NoteDarkNames, l.noteDark) { setLook(Store.look.copy(noteDark = it)) }
        Text(when (l.noteDark) {
            0 -> "Helle Pastellfarben wie im hellen Modus"
            1 -> "Dunkle Töne derselben Farben mit dünnem Rand"
            2 -> "Karte bleibt dunkel, die Farbe als Streifen links"
            else -> "Zarter Farbton mit Rand und Farbpunkt vor dem Datum"
        }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Label("Sortieren")
    ChoiceRow(listOf("Geändert", "Erstellt", "A–Z"), l.noteSort) { setLook(l.copy(noteSort = it)) }
}

@Composable
fun FilesPrefs() {
    val p = Store.prefs
    // the look of the overview and its own tile look, also in Dateien › ⋮ › Ansicht (picked 2B + 2C)
    FilesLookPicker()
    FilesLayoutPref()
    PrefChoice("Vor dem Löschen fragen", "Gilt überall, wo etwas in den Papierkorb geht. „Endgültig löschen“ fragt immer", listOf("Nie, „Rückgängig“ reicht", "Ab 10 Dateien", "Immer"), p.askDelete, def = 0) {
        setPrefs(p.copy(askDelete = it))
    }
    PrefSwitch("Eigene Betrachter verwenden", "Bilder, Textdateien und Musik direkt in der App öffnen (aus = mit anderen Apps)", p.ownViewers, def = com.multiapp.data.Prefs().ownViewers) {
        setPrefs(p.copy(ownViewers = it))
    }
    // features 7C: Home while a video plays (Dateien or Galerie) keeps it going in a small window
    val pipCtx = androidx.compose.ui.platform.LocalContext.current
    var pipOn by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.multiapp.data.VideoBg.pipOn(pipCtx)) }
    PrefSwitch("Bild im Bild", "Home drücken, während ein Video läuft: es spielt in einem kleinen Fenster weiter", pipOn, def = true) {
        com.multiapp.data.VideoBg.setPip(pipCtx, it); pipOn = it
    }
    // features 19A: tabs above the folder path, each remembers its folder
    val tabCtx = androidx.compose.ui.platform.LocalContext.current
    var tabsOn by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.multiapp.data.FileTabs.isOn(tabCtx)) }
    PrefSwitch("Tabs in Ordnern", "Mehrere Ordner offen halten, jeder Tab merkt sich seinen Ordner; „In Tab kopieren/verschieben“ in der Auswahl", tabsOn, def = true) {
        com.multiapp.data.FileTabs.setOn(tabCtx, it); tabsOn = it
    }
    if (p.bookmarks.isNotEmpty()) PrefValue("Lesezeichen", "${p.bookmarks.size} · alle entfernen") { setPrefs(p.copy(bookmarks = emptyList())) }
    PrefSwitch("Passwort- und Schlüsseldateien normal zeigen", "Aus: Dateien, die nach Passwörtern oder Schlüsseln aussehen, zeigen ein Schloss statt ihres Textes", p.showSensitive, def = com.multiapp.data.Prefs().showSensitive) {
        setPrefs(p.copy(showSensitive = it))
    }
    PrefSwitch("Downloads: alle Dateien nach Tagen", "Auch die aus Unterordnern, in einer Liste. Aus: der normale Ordner", p.downloadsDays, def = com.multiapp.data.Prefs().downloadsDays) {
        setPrefs(FilesLayout.withDownloadsDays(p, it))
    }
    if (!p.downloadsDays) PrefSwitch("Alte Installer im Download-Ordner", "Eine Karte am Ende des Ordners zum Aufräumen, wenn Apps daraus schon installiert sind", p.downloadsCard, def = com.multiapp.data.Prefs().downloadsCard) {
        setPrefs(p.copy(downloadsCard = it))
    }
    PrefSwitch("Groß als Blöcke nach Art", "Archive, Videos, Musik, Installer: je größer der Block, desto mehr Platz. Aus: Liste mit Größen-Balken", p.largeBlocks, def = com.multiapp.data.Prefs().largeBlocks) {
        setPrefs(p.copy(largeBlocks = it))
    }
    PrefSwitch("Cloud-Ordner in Dateien (online)", "Ordner von OneDrive, Dropbox, Nextcloud … über Androids Auswahl öffnen, aufs Handy kopieren und hochladen. Aus, bis du es einschaltest. Die Cloud-Sicherung bleibt davon unberührt.", p.cloudOn, def = com.multiapp.data.Prefs().cloudOn) {
        setPrefs(p.copy(cloudOn = it))
    }
    PrefSwitch("Papierkorb als Raster", "Vorschauen mit den restlichen Tagen. Aus: Liste nach Löschdatum", p.trashGrid, def = com.multiapp.data.Prefs().trashGrid) {
        setPrefs(p.copy(trashGrid = it))
    }
    PrefSwitch("Screenshots nach App filtern", "Eine Reihe App-Chips über den Screenshots, in Dateien und in der Galerie", p.shotApps, def = com.multiapp.data.Prefs().shotApps) {
        setPrefs(p.copy(shotApps = it))
    }
    if (p.shotApps) {
        val ctx = LocalContext.current
        PrefSwitch("App-Symbol auf jeder Vorschau", "Kleines Symbol der App in der Ecke jedes Screenshots", p.shotIcon, def = com.multiapp.data.Prefs().shotIcon) { setPrefs(p.copy(shotIcon = it)) }
        // read again when coming back from Android's settings
        var allowed by remember { mutableStateOf(com.multiapp.data.ShotIndex.usageAllowed(ctx)) }
        val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
        androidx.compose.runtime.DisposableEffect(owner) {
            val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) allowed = com.multiapp.data.ShotIndex.usageAllowed(ctx) }
            owner.lifecycle.addObserver(obs)
            onDispose { owner.lifecycle.removeObserver(obs) }
        }
        PrefSwitch("Geöffnete App merken",
            "Für Handys, die keine App in den Namen schreiben: welche App bei der Aufnahme offen war. Braucht „Nutzungszugriff“, bleibt auf dem Handy, wirkt für neue Screenshots und die letzten Tage." +
                if (p.shotSeen && !allowed) " Noch nicht erlaubt: tippen zum Erlauben." else "", p.shotSeen) {
            setPrefs(p.copy(shotSeen = it))
            if (it && !allowed) com.multiapp.data.ShotIndex.usageSettings(ctx)
        }
        if (p.shotSeen && !allowed) PrefValue("Nutzungszugriff erlauben", "Öffnen") { com.multiapp.data.ShotIndex.usageSettings(ctx) }
    }
    PrefSwitch("Text in Screenshots lesen", "Für die Suche nach Wörtern im Bild und den Filter „Inhalt“. Liest auf dem Handy, ohne Internet, nach und nach und beim Aufladen", p.shotRead, def = com.multiapp.data.Prefs().shotRead) {
        setPrefs(p.copy(shotRead = it))
    }
    PrefSwitch("Alte Screenshots aufräumen", "Karte oben in Screenshots, um alte zu prüfen und zu löschen", p.shotClean, def = com.multiapp.data.Prefs().shotClean) {
        setPrefs(p.copy(shotClean = it))
    }
    if (p.shotClean) {
        val days = listOf(7, 14, 30, 90, 180, 365)
        PrefChoice("Alt heißt älter als", null, days.map { ageText(it) }, days.indexOf(p.shotOldDays).coerceAtLeast(0)) { setPrefs(p.copy(shotOldDays = days[it])) }
    }
}
