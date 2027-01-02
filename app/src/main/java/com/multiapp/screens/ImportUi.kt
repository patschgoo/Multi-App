package com.multiapp.screens

import com.multiapp.ui.anz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.CalendarRepo
import com.multiapp.data.IcsEvent
import com.multiapp.data.Importers
import com.multiapp.data.LocalCal
import com.multiapp.data.Store
import com.multiapp.data.Task
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Shows what an .ics file holds and imports it into a calendar you pick. */
@Composable
fun IcsImportDialog(events: List<IcsEvent>, onOfflineImported: () -> Unit = {}, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // phone calendars and the offline calendar (Multi-App, nur auf diesem Handy)
    val cals by produceState<List<CalendarRepo.Cal>?>(null) {
        value = withContext(Dispatchers.IO) { CalendarRepo.writableCalendars(ctx).filter { it.id == LocalCal.ID || CalendarRepo.canWrite(ctx) } }
    }
    val preferred = cals?.let { l -> l.firstOrNull { it.id == Store.prefs.evCalendar }?.id ?: l.firstOrNull()?.id }
    var chosen by remember { mutableStateOf<Long?>(null) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (events.size == 1) "1 Termin importieren" else "${anz(events.size, "Termin")} importieren") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                events.take(6).forEach { e ->
                    val f = if (e.allDay) DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.GERMANY).apply { timeZone = TimeZone.getTimeZone("UTC") }
                        else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.GERMANY)
                    Text("${f.format(Date(e.start))} · ${e.title}", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                }
                if (events.size > 6) Text("+ ${events.size - 6} weitere", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("In Kalender", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp))
                when {
                    cals == null -> Text("Lade Kalender …")
                    cals!!.isEmpty() -> Text("Kein beschreibbarer Kalender gefunden. Erlaube den Kalender-Zugriff und richte ein Konto ein.", color = MaterialTheme.colorScheme.error)
                    else -> cals!!.forEach { c ->
                        val sel = (chosen ?: preferred) == c.id
                        Row(Modifier.fillMaxWidth().selectable(sel) { chosen = c.id }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(sel, { chosen = c.id })
                            Column {
                                Text(c.name)
                                if (c.account.isNotBlank() && c.account != c.name) Text(c.account, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && !cals.isNullOrEmpty(), onClick = {
                val cal = chosen ?: preferred ?: return@TextButton
                busy = true
                scope.launch {
                    val r = if (cal == LocalCal.ID) Importers.insertEvents(ctx, cal, events)   // offline calendar: main thread (Store lists)
                        else withContext(Dispatchers.IO) { Importers.insertEvents(ctx, cal, events) }
                    toast(ctx, buildList {
                        add(if (r.added == 1) "1 Termin importiert" else "${anz(r.added, "Termin")} importiert")
                        if (r.updated > 0) add("${r.updated} aktualisiert")
                        if (r.refused > 0) add("${r.refused} nicht übernommen: ${LocalCal.UNSUPPORTED}")
                    }.joinToString(", "))
                    if (cal == LocalCal.ID && r.added + r.updated > 0) onOfflineImported()   // their reminders need notifications
                    onDismiss()
                }
            }) { Text("Importieren") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Abbrechen") } },
    )
}

/** Paste or share a list; one task per line. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TaskImportDialog(initial: String, defaultList: String, dates: Boolean = false, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf(initial) }
    // copied from Microsoft To Do: tasks with their steps, stars and days
    val todo = remember(text) { com.multiapp.data.ToDoText.parse(text) }
    // its list name becomes the list, when it is not one of the ready-made ones („Mein Tag“ …)
    val named = todo?.name?.takeIf { n -> n.length <= 40 && todo.items.all { it.list == null } && n !in listOf("Mein Tag", "Wichtig", "Geplant", "Alle", "Erledigt", "My Day", "Important", "Planned", "All", "Completed", "Tasks") }
    var list by remember { mutableStateOf(if (defaultList == Task.DEFAULT_LIST) named ?: defaultList else defaultList) }
    val old = remember(todo, list) { todo?.let { com.multiapp.data.ToDoText.leftovers(Store.tasks.toList(), it) }.orEmpty() }
    var tidy by remember { mutableStateOf(true) }
    val items = if (todo != null) todo.items.map { it.title to it.done } else Importers.parseTasks(text)
    // from a note or a photo (picked together 2A): „morgen“, „am 3.2.“ in a line become its due date
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    // the guide „Umzug von alten Apps“ waits behind this window
    androidx.compose.runtime.DisposableEffect(Unit) { com.multiapp.data.Switching.hold++; onDispose { com.multiapp.data.Switching.hold-- } }
    val dated = if (dates) remember(text, list) { com.multiapp.data.Convert.tasksFromLines(text, list) } else emptyList()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (dates) "Als Aufgaben" else "Aufgaben importieren") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (todo != null) "Aus Microsoft To Do erkannt: " + listOfNotNull(anz(todo.items.size, "Aufgabe"),
                        todo.items.sumOf { it.steps.size }.takeIf { it > 0 }?.let { if (it == 1) "1 Schritt" else "$it Schritte" },
                        todo.items.count { it.important }.takeIf { it > 0 }?.let { "$it wichtig" }, todo.items.count { it.due != null }.takeIf { it > 0 }?.let { "$it mit Datum" }).joinToString(", ") + "."
                    else if (dates) "Eine Aufgabe pro Zeile. Ein Datum in der Zeile („morgen“, „am 3.2.“) wird das Fälligkeitsdatum." + dated.count { it.due != null }.let { n -> if (n > 0) " Mit Datum: $n." else "" }
                    else "Eine Aufgabe pro Zeile. Aufzählungszeichen werden entfernt, „[x]“ zählt als erledigt. In Microsoft To Do: Liste öffnen › ⋮ › „Kopie senden“ › Multi-App; Schritte, Sterne und Fälligkeit kommen mit.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 260.dp), placeholder = { Text("Milch kaufen\nZahnarzt anrufen\n…") })
                Text("In Liste", style = MaterialTheme.typography.titleSmall)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (listOf(Task.DEFAULT_LIST) + Store.taskLists + listOfNotNull(named)).distinct().forEach { l ->
                        FilterChip(list == l, { list = l }, label = { Text(l) })
                    }
                }
                if (old.isNotEmpty()) Row(Modifier.fillMaxWidth().selectable(tidy) { tidy = !tidy }, verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(tidy, { tidy = it })
                    Text((if (old.size == 1) "Die Aufgabe" else "Die ${old.size} Aufgaben") + " vom früheren Import dieser Liste (mit ❏ im Namen) in den Papierkorb legen", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = items.isNotEmpty() && !busy, onClick = {
                if (todo != null) {
                    busy = true
                    scope.launch {
                        runCatching { com.multiapp.data.Switching.takeToDo(ctx, todo, list, if (tidy) old else emptyList()) }
                            .onSuccess { toast(ctx, "${anz(it, "Aufgabe")} importiert"); onDone(list) }
                            .onFailure { toast(ctx, "Übernehmen fehlgeschlagen: ${com.multiapp.data.ErrorText.of(it)}") }
                        busy = false
                    }
                    return@TextButton
                }
                val n = if (dates) {
                    dated.forEach { Store.tasks.add(it); if (it.reminder != null) com.multiapp.data.Reminders.schedule(ctx, it) }
                    if (list != Task.DEFAULT_LIST && list !in Store.taskLists) Store.taskLists.add(list)
                    Store.save(); dated.size
                } else Importers.addTasks(items, list)
                toast(ctx, "${anz(n, "Aufgabe")} importiert")
                onDone(list)
            }) { Text(if (items.isEmpty()) "Importieren" else "${items.size} importieren") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

/** How to get the export file out of each app; shown in the "Aus anderer App übernehmen" window. */
internal val FOREIGN_HOWTO = listOf(
    "Simple Notepad" to "Simple Notepad › Menü › Einstellungen › Sichern › „Sicherung erstellen“. Die .snz-Datei hier wählen (Notizen, Checklisten, Ordner, Farben, Erinnerungen).",
    "Google Tasks" to "takeout.google.com › nur „Tasks“ auswählen › Export. Die ZIP-Datei (oder Tasks.json daraus) hier wählen. Listen, Unteraufgaben, Fälligkeit und Erledigt kommen mit.",
    "Google Keep" to "takeout.google.com › nur „Notizen“ (Keep) › Export. Die ZIP-Datei hier wählen. Labels werden Ordner, Farben und Anheften bleiben; Bilder nicht.",
    "Google Kalender" to "takeout.google.com › „Kalender“ › Export. Die ZIP-Datei hier wählen, danach den Ziel-Kalender aussuchen.",
    "Microsoft To Do" to "To Do hat keine Export-Datei. Liste öffnen › ⋮ › „Kopie senden“ › Multi-App „Als Aufgaben“. Aufgaben, Schritte, Sterne, Fälligkeit und Erledigt kommen mit; je Liste einmal. Oder über Outlook als CSV exportieren und die CSV hier wählen.",
    "Evernote" to "Evernote am Computer › Notizbuch › „Notizbuch exportieren“ als .enex. Das Notizbuch wird ein Ordner, Checkboxen bleiben.",
    "ColorNote" to "ColorNote › Einstellungen › Sichern › „Notizen auf Gerät sichern“. Die Sicherungsdatei hier wählen; ohne eigenes Passwort ist es 0000.",
    "Todoist" to "Todoist im Browser › Projekt › … › „Als Vorlage exportieren“ › CSV. Jedes Projekt wird eine Liste.",
    "TickTick" to "TickTick › Einstellungen › Konto › „Backup erstellen“ (CSV). Listen, Checklisten, Priorität und Erledigt kommen mit.",
    "Any.do und andere" to "Jede CSV-Datei mit einer Spalte wie Title/Titel/Aufgabe geht. Erkannt werden auch Liste, Fällig, Erledigt, Notiz und Priorität.",
    "Obsidian, Notion, Markdown" to "Obsidian: Tresor-Ordner unter Notizen › „Ganzen Ordner importieren“ oder als ZIP hier. Notion: Export als „Markdown & CSV“, die ZIP hier wählen.",
    "Samsung Notes" to "Kann nur als PDF, Bild oder Text teilen. Notiz › Teilen › Textdatei, dann unter Notizen › „Textdateien importieren“.",
)

/** Einstellungen, Notizen and Aufgaben: pick another app's export file, see what is in it, take it over. */
@Composable
fun ForeignImportDialog(onDismiss: () -> Unit, onDone: () -> Unit = {}, start: android.net.Uri? = null, pkg: String? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var uri by remember { mutableStateOf<android.net.Uri?>(null) }
    var haul by remember { mutableStateOf<com.multiapp.data.Haul?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var password by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<String?>(null) }
    var events by remember { mutableStateOf<List<IcsEvent>?>(null) }
    fun load(u: android.net.Uri, pw: String?) {
        busy = true; error = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { com.multiapp.data.ForeignImport.read(ctx, u, pw) } }
            busy = false
            r.onSuccess { haul = it }.onFailure { error = com.multiapp.data.ErrorText.of(it).takeIf { t -> t != com.multiapp.data.ErrorText.UNKNOWN } ?: "Die Datei ließ sich nicht lesen." }
        }
    }
    val pick = rememberFilePicker("Export-Datei wählen", multiple = false) { l ->
        val u = l.firstOrNull()
        if (u != null) { uri = u; haul = null; password = ""; load(u, null) }
    }
    androidx.compose.runtime.LaunchedEffect(start) { if (start != null) { uri = start; load(start, null) } }
    // what was taken over; its page „Alles angekommen?“ opens at the end
    var taken by remember { mutableStateOf<com.multiapp.data.Move?>(null) }
    fun end() { onDone(); onDismiss(); taken?.let { com.multiapp.data.Switching.push(com.multiapp.data.Switching.Page.Arrived(it.id)) } }
    events?.let { evs -> IcsImportDialog(evs, onDismiss = { events = null; end() }); return }
    val h = haul
    val evs = remember(h) { h?.ics?.flatMap { Importers.parseIcs(it) }.orEmpty() }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Aus anderer App übernehmen") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                when {
                    busy -> Text("Lese Datei …")
                    h == null -> {
                        Text("Wähle die Export- oder Sicherungsdatei der anderen App. Alles bleibt auf dem Handy, nichts geht ins Internet. Doppelte Einträge werden übersprungen.",
                            style = MaterialTheme.typography.bodyMedium)
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        Text("So bekommst du die Datei", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                        FOREIGN_HOWTO.forEach { (app, how) ->
                            Column(Modifier.fillMaxWidth().selectable(open == app) { open = if (open == app) null else app }.padding(vertical = 4.dp)) {
                                Text((if (open == app) "▾ " else "▸ ") + app, style = MaterialTheme.typography.bodyMedium)
                                if (open == app) Text(how, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    h.needsPassword -> {
                        Text("Die ColorNote-Sicherung hat ein eigenes Passwort. Gib das Passwort ein, das du in ColorNote beim Sichern gesetzt hast.")
                        OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Passwort") },
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                    }
                    else -> {
                        Text("Gefunden in ${h.sources.joinToString(", ").ifEmpty { "der Datei" }}:", style = MaterialTheme.typography.titleSmall)
                        val folders = h.notes.mapNotNull { it.folder }.distinct()
                        val lists = h.tasks.map { it.list ?: Task.DEFAULT_LIST }.distinct()
                        val nEvents = evs.size
                        if (h.notes.isNotEmpty()) Text("• ${anz(h.notes.size, "Notiz")}" + (if (h.notes.any { it.checklist }) " (davon ${h.notes.count { it.checklist }} Checklisten)" else "") +
                            (if (folders.isNotEmpty()) " in ${folders.size} Ordnern: ${folders.take(4).joinToString(", ")}${if (folders.size > 4) " …" else ""}" else ""))
                        if (h.tasks.isNotEmpty()) Text("• ${anz(h.tasks.size, "Aufgabe")} in ${lists.size} ${if (lists.size == 1) "Liste" else "Listen"}: ${lists.take(4).joinToString(", ")}${if (lists.size > 4) " …" else ""}")
                        if (nEvents > 0) Text("• ${anz(nEvents, "Termin")} (Kalender wählst du danach)")
                        if (h.notes.isEmpty() && h.tasks.isEmpty() && nEvents == 0) Text("Nichts gefunden, das sich übernehmen lässt.", color = MaterialTheme.colorScheme.error)
                        h.notes.take(5).forEach { Text("  ${if (it.checklist) "☑" else "📝"} ${it.title.ifEmpty { it.body.lineSequence().firstOrNull().orEmpty() }.take(50)}",
                            style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        h.tasks.take(5).forEach { Text("  ${if (it.done) "✔" else "○"} ${it.title}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        if (h.locked.isNotEmpty()) Text("Dort mit Passwort gesperrt und nicht dabei: ${anz(h.locked.size, "Notiz")}", color = com.multiapp.ui.Status.ACHTUNG.fg())
                        if (h.skipped.isNotEmpty()) {
                            Text("Nicht übernommen", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                            h.skipped.take(8).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            if (h.skipped.size > 8) Text("+ ${h.skipped.size - 8} weitere", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            fun take(h: com.multiapp.data.Haul) {
                if (h.notes.isEmpty() && h.tasks.isEmpty()) { events = evs; return }
                busy = true
                scope.launch {
                    val file = uri?.let { com.multiapp.data.ArchiveOps.displayName(ctx, it) }.orEmpty()
                    runCatching { com.multiapp.data.Switching.takeFile(ctx, h, pkg, file) }
                        .onSuccess { taken = it; if (evs.isNotEmpty()) events = evs else end() }
                        .onFailure { haul = null; error = com.multiapp.data.ErrorText.of(it) }
                    busy = false
                }
            }
            if (!busy) com.multiapp.ui.DialogButtons(*listOfNotNull(
                when {
                    h == null -> com.multiapp.ui.Act("Datei wählen") { pick() }
                    h.needsPassword -> com.multiapp.ui.Act("Öffnen", enabled = password.isNotEmpty()) { uri?.let { load(it, password) } }
                    else -> com.multiapp.ui.Act("Übernehmen", enabled = h.notes.isNotEmpty() || h.tasks.isNotEmpty() || evs.isNotEmpty()) { take(h) }
                },
                if (h != null) com.multiapp.ui.Act("Andere Datei") { haul = null; error = null } else null,
                com.multiapp.ui.Act("Abbrechen") { onDismiss() }).toTypedArray())
        },
    )
}
