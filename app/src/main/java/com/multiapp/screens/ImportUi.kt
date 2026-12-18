package com.multiapp.screens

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
        title = { Text(if (events.size == 1) "1 Termin importieren" else "${events.size} Termine importieren") },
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
                        add(if (r.added == 1) "1 Termin importiert" else "${r.added} Termine importiert")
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
fun TaskImportDialog(initial: String, defaultList: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf(initial) }
    var list by remember { mutableStateOf(defaultList) }
    val items = Importers.parseTasks(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Aufgaben importieren") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Eine Aufgabe pro Zeile. Aufzählungszeichen werden entfernt, „[x]“ zählt als erledigt. In Microsoft To Do: Liste öffnen › Teilen › als Text kopieren.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 260.dp), placeholder = { Text("Milch kaufen\nZahnarzt anrufen\n…") })
                Text("In Liste", style = MaterialTheme.typography.titleSmall)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (listOf(Task.DEFAULT_LIST) + Store.taskLists).forEach { l ->
                        FilterChip(list == l, { list = l }, label = { Text(l) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = items.isNotEmpty(), onClick = {
                val n = Importers.addTasks(items, list)
                toast(ctx, "$n Aufgaben importiert")
                onDone(list)
            }) { Text(if (items.isEmpty()) "Importieren" else "${items.size} importieren") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
