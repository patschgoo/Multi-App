package com.multiapp.screens

import android.Manifest
import android.net.Uri
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import com.multiapp.data.Birthdays
import com.multiapp.data.EventDraft
import com.multiapp.data.IcsEvent
import com.multiapp.data.Importers
import kotlinx.coroutines.launch

import android.content.ContentUris
import android.content.Intent
import android.provider.CalendarContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.CalendarRepo
import com.multiapp.data.Ev
import com.multiapp.data.Store
import com.multiapp.ui.DE
import com.multiapp.ui.DatePick
import com.multiapp.ui.Mod
import com.multiapp.ui.ModuleTopBar
import com.multiapp.ui.Nav
import com.multiapp.ui.RoundCheck
import com.multiapp.ui.TimePick
import com.multiapp.ui.de
import com.multiapp.ui.deLong
import com.multiapp.ui.deShort
import com.multiapp.ui.millisToTime
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", DE)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(nav: Nav) {
    val ctx = LocalContext.current
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selected by remember { mutableStateOf(LocalDate.now()) }
    var showNew by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var icsEvents by remember { mutableStateOf<List<IcsEvent>?>(null) }
    var importMenu by remember { mutableStateOf(false) }
    var bdayTick by remember { mutableStateOf(0) }
    fun openIcs(u: Uri) {
        scope.launch {
            val evs = withContext(Dispatchers.IO) { runCatching { Importers.parseIcs(Importers.readText(ctx, u)) }.getOrDefault(emptyList()) }
            if (evs.isEmpty()) toast(ctx, "Keine Termine in dieser Datei gefunden") else icsEvents = evs
        }
    }
    val pickIcs = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) openIcs(u) }
    val contactsPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) { Birthdays.setEnabled(ctx, true); toast(ctx, "Geburtstage werden angezeigt") }
        bdayTick++
    }
    var draft by remember { mutableStateOf<EventDraft?>(null) }
    var evMenu by remember { mutableStateOf<Ev?>(null) }
    LaunchedEffect(nav.pending) {
        val a = nav.take() ?: return@LaunchedEffect
        if (a == "new") showNew = true
        if (a == "draft") EventDraft.pending?.let { EventDraft.pending = null; selected = it.date; month = YearMonth.from(it.date); draft = it }
        if (a?.startsWith("ics:") == true) openIcs(Uri.parse(a.removePrefix("ics:")))
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { Store.calVersion++ }

    val first = month.atDay(1)
    val gridStart = first.minusDays((first.dayOfWeek.value - 1).toLong())
    val weeks = ((first.dayOfWeek.value - 1 + month.lengthOfMonth()) + 6) / 7
    val gridEnd = gridStart.plusDays(weeks * 7L)
    val events by produceState(emptyList<Ev>(), month, Store.calVersion) {
        value = withContext(Dispatchers.IO) { CalendarRepo.events(ctx, gridStart, gridEnd) }
    }
    val dayEvents = events.filter { it.on(selected) }
    val dayTasks = Store.tasks.filter { it.dueDate == selected }
    val empty = dayEvents.isEmpty() && dayTasks.isEmpty()

    Scaffold(
        topBar = {
            ModuleTopBar(month.atDay(1).format(monthFmt).replaceFirstChar { it.uppercase() }, nav) {
                IconButton(onClick = { month = YearMonth.now(); selected = LocalDate.now() }) { Icon(Icons.Rounded.Today, "Heute") }
                IconButton(onClick = { importMenu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                DropdownMenu(importMenu, { importMenu = false }) {
                    DropdownMenuItem(text = { Text(".ics-Datei importieren") }, onClick = {
                        importMenu = false; pickIcs.launch(arrayOf("text/calendar", "text/x-vcalendar", "application/ics", "application/octet-stream", "text/plain"))
                    })
                    key(bdayTick) {
                        val on = Birthdays.enabled(ctx) && Birthdays.allowed(ctx)
                        DropdownMenuItem(text = { Text(if (on) "Geburtstage ausblenden" else "Geburtstage aus Kontakten anzeigen") }, onClick = {
                            importMenu = false
                            when {
                                on -> { Birthdays.setEnabled(ctx, false); bdayTick++ }
                                Birthdays.allowed(ctx) -> { Birthdays.setEnabled(ctx, true); bdayTick++ }
                                else -> contactsPerm.launch(Manifest.permission.READ_CONTACTS)
                            }
                        })
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showNew = true }) { Icon(Icons.Rounded.Add, "Neuer Termin") }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (!CalendarRepo.canRead(ctx)) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Damit deine Termine aus Google Kalender hier erscheinen, braucht die App Zugriff auf den Kalender.")
                        Button(onClick = { perm.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)) },
                            modifier = Modifier.padding(top = 8.dp)) { Text("Kalender verbinden") }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Vorheriger Monat") }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Nächster Monat") }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                listOf("M", "D", "M", "D", "F", "S", "S").forEach {
                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            // The grid grows (with event labels) when the selected day is empty.
            val cellH = if (empty) 78.dp else 46.dp
            Column(
                Modifier.padding(horizontal = 8.dp).animateContentSize()
                    .then(if (empty) Modifier.weight(1f).verticalScroll(rememberScrollState()) else Modifier),
            ) {
                for (w in 0 until weeks) {
                    Row(Modifier.fillMaxWidth()) {
                        for (d in 0 until 7) {
                            val day = gridStart.plusDays(w * 7L + d)
                            val evs = events.filter { it.on(day) }
                            val hasTask = Store.tasks.any { it.dueDate == day && !it.done }
                            DayCell(day, month, day == selected, cellH, empty, evs, hasTask, Modifier.weight(1f)) {
                                selected = day
                                if (YearMonth.from(day) != month) month = YearMonth.from(day)
                            }
                        }
                    }
                }
            }
            if (empty) {
                Text("${selected.deLong()}: keine Termine. Tippe auf +, um einen anzulegen.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                Spacer(Modifier.height(72.dp))
            } else {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 6.dp)) {
                    Text(selected.deShort(), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                    Text("${dayEvents.size} Termine · ${dayTasks.size} Aufgaben", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                }
                LazyColumn(Modifier.weight(1f)) {
                    items(dayEvents, key = { "e${it.id}-${it.begin}" }) { e -> EventRow(e) {
                        if (e.id < 0) { toast(ctx, "Geburtstag aus deinen Kontakten"); return@EventRow }
                        evMenu = e
                    } }
                    items(dayTasks, key = { "t${it.id}" }) { t ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RoundCheck(t.done) { Store.upsertTask(t.copy(done = !t.done, doneAt = System.currentTimeMillis())) }
                            Text(t.title, Modifier.weight(1f).clickable { nav.open(Mod.AUFGABEN, "open:${t.id}") })
                        }
                    }
                    item { Spacer(Modifier.height(88.dp)) }
                }
            }
        }
    }

    icsEvents?.let { IcsImportDialog(it) { icsEvents = null } }
    if (showNew) EventDialog(selected, onDismiss = { showNew = false })
    evMenu?.let { e ->
        val pinned = e.id in Store.settings.countdownIds
        val auto = com.multiapp.data.Countdown.isAuto(e)
        var confirmDelete by remember(e) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { evMenu = null },
            title = { Text(e.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (e.allDay) e.startDate.deLong() else e.startDate.deLong() + ", " + millisToTime(e.begin).de() + " – " + millisToTime(e.end).de(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (e.location.isNotBlank()) Text(e.location, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Countdown auf der Startseite", Modifier.weight(1f))
                        Switch(pinned || auto, enabled = !auto, onCheckedChange = { on ->
                            val ids = Store.settings.countdownIds
                            Store.settings = Store.settings.copy(countdownIds = if (on) ids + e.id else ids - e.id); Store.save()
                        })
                    }
                    if (auto) Text("Reisen und Urlaub zählen automatisch herunter.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (auto) TextButton(onClick = {
                        val t = com.multiapp.data.Templates.builtins.first()
                        val n = t.toNote(null).copy(title = "Packliste: " + e.title.trim())
                        Store.upsertNote(n)
                        evMenu = null
                        nav.open(Mod.NOTIZEN, "open:${n.id}")
                    }) { Text("Packliste für diese Reise anlegen") }
                    if (confirmDelete) TextButton(onClick = {
                        if (CalendarRepo.delete(ctx, e.id)) toast(ctx, "Termin gelöscht") else toast(ctx, "Löschen nicht möglich")
                        evMenu = null
                    }) { Text("Wirklich löschen (alle Wiederholungen)", color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    evMenu = null
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id)))
                    }.onFailure { toast(ctx, "Keine Kalender-App zum Öffnen gefunden") }
                }) { Text("Im Kalender öffnen") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = true }) { Text("Löschen") } },
        )
    }
    draft?.let { d ->
        key(d) {
            EventDialog(d.date, d, onDismiss = { saved ->
                draft = null
                if (d.external) (ctx as? android.app.Activity)?.run {
                    setResult(if (saved) android.app.Activity.RESULT_OK else android.app.Activity.RESULT_CANCELED)
                    finish()
                }
            })
        }
    }
}

@Composable
private fun DayCell(day: LocalDate, month: YearMonth, sel: Boolean, h: androidx.compose.ui.unit.Dp, big: Boolean, evs: List<Ev>, task: Boolean, mod: Modifier, onClick: () -> Unit) {
    val inMonth = YearMonth.from(day) == month
    val today = day == LocalDate.now()
    val weekend = day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY
    Column(
        mod.height(h).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick)
            .then(if (sel && !today) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
            .padding(top = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).then(if (today) Modifier.background(MaterialTheme.colorScheme.primary) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "${day.dayOfMonth}", fontSize = 13.sp,
                fontWeight = if (today || sel) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    today -> MaterialTheme.colorScheme.onPrimary
                    !inMonth -> MaterialTheme.colorScheme.outline
                    weekend -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
        }
        if (big) {
            evs.take(2).forEach { e ->
                Text(
                    e.title, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Clip, color = Color.White,
                    modifier = Modifier.padding(horizontal = 1.dp, vertical = 1.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(3.dp)).background(Color(e.color or 0xFF000000.toInt())).padding(horizontal = 2.dp),
                )
            }
        } else {
            Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                evs.take(3).forEach { e -> Box(Modifier.size(5.dp).clip(CircleShape).background(Color(e.color or 0xFF000000.toInt()))) }
                if (task) Box(Modifier.size(5.dp).clip(CircleShape).background(Mod.AUFGABEN.color))
            }
        }
    }
}

@Composable
private fun EventRow(e: Ev, onClick: () -> Unit) {
    Surface(
        onClick = onClick, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(52.dp)) {
                if (e.allDay) Text("Ganzt.", style = MaterialTheme.typography.bodySmall)
                else {
                    Text(millisToTime(e.begin).de(), fontWeight = FontWeight.Medium)
                    Text(millisToTime(e.end).de(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Box(Modifier.width(4.dp).height(36.dp).clip(RoundedCornerShape(2.dp)).background(Color(e.color or 0xFF000000.toInt())))
            Column(Modifier.padding(start = 12.dp)) {
                Text(e.title, fontWeight = FontWeight.Medium, maxLines = 2)
                if (e.location.isNotBlank()) Text(e.location, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun EventDialog(initial: LocalDate, prefill: EventDraft? = null, onDismiss: (saved: Boolean) -> Unit) {
    val ctx = LocalContext.current
    var title by remember { mutableStateOf(prefill?.title.orEmpty()) }
    var location by remember { mutableStateOf(prefill?.location.orEmpty()) }
    var notes by remember { mutableStateOf(prefill?.description.orEmpty()) }
    var date by remember { mutableStateOf(prefill?.date ?: initial) }
    var endDate by remember { mutableStateOf(prefill?.endDate ?: prefill?.date ?: initial) }
    var allDay by remember { mutableStateOf(prefill?.allDay ?: false) }
    var start by remember { mutableStateOf(prefill?.start ?: LocalTime.now().plusHours(1).withMinute(0)) }
    var end by remember { mutableStateOf(prefill?.end ?: start.plusHours(1)) }
    var pick by remember { mutableStateOf("") }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.all { it }) toast(ctx, "Kalender verbunden. Tippe noch einmal auf Speichern.")
    }

    AlertDialog(
        onDismissRequest = { onDismiss(false) },
        title = { Text(if (prefill != null) "Termin übernehmen" else "Neuer Termin") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Titel") }, singleLine = true)
                OutlinedTextField(location, { location = it }, label = { Text("Ort") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Ganztägig", Modifier.weight(1f))
                    Switch(allDay, { allDay = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Beginn", Modifier.width(56.dp))
                    TextButton(onClick = { pick = "date" }) { Text(date.deLong()) }
                    if (!allDay) TextButton(onClick = { pick = "start" }) { Text(start.de()) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Ende", Modifier.width(56.dp))
                    TextButton(onClick = { pick = "endDate" }) { Text(endDate.deLong()) }
                    if (!allDay) TextButton(onClick = { pick = "end" }) { Text(end.de()) }
                }
                if (prefill != null || notes.isNotEmpty()) OutlinedTextField(notes, { notes = it }, label = { Text("Notizen") }, minLines = 2, maxLines = 6)
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = {
                if (!CalendarRepo.canWrite(ctx)) {
                    perm.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
                } else {
                    var ed = if (endDate.isBefore(date)) date else endDate
                    if (!allDay && ed == date && !end.isAfter(start)) ed = date.plusDays(1)
                    val err = CalendarRepo.insert(ctx, title.trim(), location.trim(), date, date.atTime(start), ed.atTime(end), allDay, notes.trim(), ed)
                    if (err == null) { toast(ctx, "Termin gespeichert"); onDismiss(true) } else toast(ctx, err)
                }
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = { onDismiss(false) }) { Text("Abbrechen") } },
    )
    when (pick) {
        "date" -> DatePick(date, { pick = "" }) { val shift = java.time.temporal.ChronoUnit.DAYS.between(date, endDate); date = it; endDate = it.plusDays(maxOf(0, shift)) }
        "endDate" -> DatePick(endDate, { pick = "" }) { endDate = if (it.isBefore(date)) date else it }
        "start" -> TimePick(start, { pick = "" }) { start = it; if (endDate == date && !end.isAfter(it)) end = it.plusHours(1) }
        "end" -> TimePick(end, { pick = "" }) { end = it }
    }
}
