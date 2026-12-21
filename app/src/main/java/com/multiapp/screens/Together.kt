package com.multiapp.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.multiapp.data.Birthdays
import com.multiapp.data.CalendarRepo
import com.multiapp.data.Ev
import com.multiapp.data.EventPhotos
import com.multiapp.data.EventTpl
import com.multiapp.data.FileOps
import com.multiapp.data.Gallery
import com.multiapp.data.Ics
import com.multiapp.data.IcsEvent
import com.multiapp.data.ListTemplates
import com.multiapp.data.LocalCal
import com.multiapp.data.Media
import com.multiapp.data.Note
import com.multiapp.data.Store
import com.multiapp.data.TaskTpl
import com.multiapp.ui.DatePick
import com.multiapp.ui.Mod
import com.multiapp.ui.Nav
import com.multiapp.ui.TimePick
import com.multiapp.ui.anz
import com.multiapp.ui.deLong
import com.multiapp.ui.deShort
import com.multiapp.ui.millisToDate
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// Bereiche zusammen (picked together 9, 11, 15, 16C, 20): small pieces shared by Kalender, Galerie and Aufgaben.

// ------------------------------------------------------------------------------------------------ photos (15A)

/** A row of photo thumbnails; a tap opens them full screen. */
@Composable
fun PhotoStrip(photos: List<Media>, modifier: Modifier = Modifier, max: Int = 12) {
    var open by remember { mutableStateOf<Int?>(null) }
    LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(photos.take(max), key = { _, m -> m.id }) { i, m ->
            Thumb(m, 256, Modifier.size(64.dp).clip(rs(8)).clickable { open = i })
        }
    }
    open?.let { i ->
        Dialog(onDismissRequest = { open = null }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            Box(Modifier.fillMaxSize()) { GalleryViewer(photos, i) { open = null } }
        }
    }
}

/** „Fotos von diesem Termin · 86“ in the event sheet, for events that have begun (picked together 15A). */
@Composable
fun EventPhotosRow(e: Ev) {
    val ctx = LocalContext.current
    val photos by produceState<List<Media>>(emptyList(), e.id, e.begin) {
        value = if (!Store.prefs.evPhotos || e.id < 0 || e.begin > System.currentTimeMillis()) emptyList()
            else withContext(Dispatchers.IO) { runCatching { EventPhotos.load(ctx, e) }.getOrDefault(emptyList()) }
    }
    if (photos.isEmpty()) return
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 6.dp)) {
        Icon(Icons.Rounded.PhotoLibrary, null, Modifier.padding(top = 2.dp).size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text("Fotos von diesem Termin · ${photos.size}", style = MaterialTheme.typography.bodyLarge)
            PhotoStrip(photos, Modifier.padding(top = 6.dp))
        }
    }
}

// ------------------------------------------------------------------------------------------------ Tagesnotiz (20A)

const val DIARY_FOLDER = "Tagebuch"
private val diaryFmt = DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy", Locale.GERMANY)
fun diaryTitle(d: LocalDate): String = diaryFmt.format(d)
fun diaryNote(d: LocalDate): Note? = Store.notes.firstOrNull { it.folder == DIARY_FOLDER && it.title == diaryTitle(d) }

/** A small diary in the calendar: the day's note (folder „Tagebuch“) with that day's photos, on top of Tag and Liste. */
@Composable
fun DayNoteCard(day: LocalDate, nav: Nav) {
    if (!Store.prefs.dayNote) return
    val ctx = LocalContext.current
    val note = diaryNote(day)
    val photos by produceState<List<Media>>(emptyList(), day, Gallery.version) {
        value = if (day.isAfter(LocalDate.now()) || !Store.prefs.evPhotos) emptyList() else withContext(Dispatchers.IO) {
            if (!Gallery.hasPermission(ctx)) emptyList()
            else Gallery.cache.ifEmpty { runCatching { Gallery.load(ctx) }.getOrDefault(emptyList()) }
                .filter { millisToDate(it.time) == day && !Gallery.isScreenshot(it) }.sortedBy { it.time }
        }
    }
    // a future day without a note shows nothing: the diary is for days that happened
    if (note == null && day.isAfter(LocalDate.now())) return
    fun open() {
        val n = note ?: Note(title = diaryTitle(day), folder = DIARY_FOLDER).also {
            if (DIARY_FOLDER !in Store.folders) Store.folders.add(DIARY_FOLDER)
            Store.upsertNote(it)
        }
        nav.jump(Mod.NOTIZEN, "open:${n.id}")
    }
    Surface(onClick = { open() }, shape = rs(16), color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoStories, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Text("Tagesnotiz", Modifier.padding(start = 10.dp).weight(1f), fontWeight = FontWeight.Medium)
                Text("Ordner „$DIARY_FOLDER“", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val preview = when {
                note == null -> "Wie war dein Tag? Tippen zum Schreiben."
                note.locked -> null
                else -> note.body.ifBlank { note.items.joinToString(" · ") { it.title } }.ifBlank { "Noch leer" }
            }
            if (preview == null) Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Gesperrt", Modifier.padding(start = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else Text(preview, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (photos.isNotEmpty()) PhotoStrip(photos, Modifier.padding(top = 8.dp))
        }
    }
}

// ------------------------------------------------------------------------------------------------ .ics (11A)

/** Writes [events] to a file in the cache's share folder and hands it on as text/calendar. */
fun shareIcs(ctx: android.content.Context, events: List<IcsEvent>, name: String) {
    val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
    val f = File(dir, Ics.fileName(name))
    f.writeText(Ics.write(events), Charsets.UTF_8)
    val i = Intent(Intent.ACTION_SEND).setType("text/calendar").putExtra(Intent.EXTRA_STREAM, FileOps.uri(ctx, f))
        .putExtra(Intent.EXTRA_SUBJECT, name).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(i, "Termin teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** „Termin teilen“: as text (as before) or as a calendar file (.ics) other calendar apps can open. */
@Composable
fun EventShareDialog(e: Ev, text: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var ics by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Termin teilen") },
        text = {
            Column {
                Row(Modifier.fillMaxWidth().selectable(!ics) { ics = false }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(!ics, null); Text("Als Text", Modifier.padding(start = 8.dp))
                }
                Row(Modifier.fillMaxWidth().selectable(ics) { ics = true }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(ics, null); Text("Als Kalenderdatei (.ics)", Modifier.padding(start = 8.dp))
                }
                Text("Andere Kalender-Apps können die Datei öffnen.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (!ics) {
                    runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Termin teilen")) }
                    onDismiss()
                } else scope.launch {
                    // this one appointment (also when it belongs to a series), with its note and reminders
                    val ev = withContext(Dispatchers.IO) {
                        val f = CalendarRepo.toIcs(ctx, e.id)
                        val fu = f?.uid
                        val uid = if (fu == null) null else if (f?.rrule != null) "$fu-${e.begin}" else fu
                        IcsEvent(e.title, e.location, f?.description ?: "", e.begin, e.end, e.allDay, f?.tz ?: "UTC", null,
                            uid = uid, alarms = f?.alarms ?: emptyList())
                    }
                    runCatching { shareIcs(ctx, listOf(ev), e.title) }.onFailure { toast(ctx, "Teilen nicht möglich") }
                    onDismiss()
                }
            }) { Text("Teilen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
}

/** Kalender ⋮ › Exportieren (.ics): chosen calendars and a date range into one file. */
@Composable
fun IcsExportDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cals by produceState<List<CalendarRepo.Cal>?>(null) {
        value = withContext(Dispatchers.IO) {
            val local = CalendarRepo.Cal(LocalCal.ID, LocalCal.NAME, "", "local", LocalCal.COLOR, false)
            if (CalendarRepo.offlineOnly(ctx) || !CalendarRepo.canRead(ctx)) listOf(local)
            else runCatching { CalendarRepo.allCalendars(ctx) }.getOrDefault(listOf(local))
        }
    }
    var chosen by remember { mutableStateOf<Set<Long>?>(null) }
    LaunchedEffect(cals) {
        val l = cals
        if (chosen == null && l != null) chosen = l.map { it.id }.filter { it !in Store.prefs.calHidden }.toSet().ifEmpty { l.map { it.id }.toSet() }
    }
    val ranges = listOf("Alles", "Ab heute", "Dieses Jahr", "Letztes Jahr")
    var range by remember { mutableIntStateOf(0) }
    val today = LocalDate.now()
    fun bounds(): Pair<LocalDate?, LocalDate?> = when (range) {
        1 -> today to null
        2 -> LocalDate.of(today.year, 1, 1) to LocalDate.of(today.year, 12, 31)
        3 -> LocalDate.of(today.year - 1, 1, 1) to LocalDate.of(today.year - 1, 12, 31)
        else -> null to null
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/calendar")) { u: Uri? ->
        if (u == null) return@rememberLauncherForActivityResult
        val ids = chosen.orEmpty()
        val (from, to) = bounds()
        val names = cals.orEmpty().filter { it.id in ids }.joinToString(", ") { it.name }
        scope.launch {
            val n = withContext(Dispatchers.IO) {
                runCatching {
                    val list = CalendarRepo.exportEvents(ctx, ids, from, to)
                    ctx.contentResolver.openOutputStream(u, "wt")!!.use { it.write(Ics.write(list, name = names).toByteArray(Charsets.UTF_8)) }
                    list.size
                }.getOrNull()
            }
            toast(ctx, if (n == null) "Export fehlgeschlagen" else "${anz(n, "Termin")} exportiert")
            onDismiss()
        }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Exportieren (.ics)") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Kalender", style = MaterialTheme.typography.titleSmall)
                val list = cals
                if (list == null) Text("…") else list.forEach { c ->
                    val on = c.id in chosen.orEmpty()
                    Row(Modifier.fillMaxWidth().clickable { chosen = if (on) chosen.orEmpty() - c.id else chosen.orEmpty() + c.id },
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(on, null)
                        Column(Modifier.padding(start = 6.dp)) {
                            Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (c.account.isNotBlank() && c.account != c.name) Text(c.account, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Text("Zeitraum", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp))
                ranges.forEachIndexed { i, l ->
                    Row(Modifier.fillMaxWidth().selectable(range == i) { range = i }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(range == i, null); Text(l, Modifier.padding(start = 8.dp))
                    }
                }
                Text("Serien werden mit ihrer Regel gespeichert. Alles bleibt auf dem Gerät, bis du die Datei weitergibst.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = !chosen.isNullOrEmpty(), onClick = {
                val base = if (chosen.orEmpty().size == 1) cals.orEmpty().firstOrNull { it.id in chosen.orEmpty() }?.name ?: "Kalender" else "Kalender"
                runCatching { save.launch(Ics.fileName(base + (if (range == 2) " ${today.year}" else if (range == 3) " ${today.year - 1}" else ""))) }
            }) { Text("Exportieren") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
}

// ------------------------------------------------------------------------------------------------ birthdays (9A)

/** Kalender ⋮ › Geburtstags-Erinnerungen: on/off, how many days before, what time. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun BirthdayRemindDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(Birthdays.remindOn(ctx)) }
    var days by remember { mutableIntStateOf(Birthdays.remindDays(ctx)) }
    var time by remember { mutableIntStateOf(Birthdays.remindTime(ctx)) }
    var pickTime by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Geburtstage") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Erinnern", Modifier.weight(1f)); Switch(on, { on = it }) }
                if (on) {
                    Text("Wann", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "Am Tag", 1 to "1 Tag vorher", 2 to "2 Tage", 3 to "3 Tage", 7 to "1 Woche").forEach { (d, l) ->
                            FilterChip(days == d, { days = d }, { Text(l) })
                        }
                    }
                    Row(Modifier.fillMaxWidth().clip(rs(8)).clickable { pickTime = true }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Uhrzeit", Modifier.weight(1f)); Text("%d:%02d".format(time / 60, time % 60), color = MaterialTheme.colorScheme.primary)
                    }
                    Text("Mit „Gratulieren“ (öffnet den Kontakt) und „Geschenk-Aufgabe“, fällig am Tag davor.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = { Birthdays.setRemind(ctx, on, days, time); onDismiss() }) { Text("Fertig") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
    if (pickTime) TimePick(LocalTime.of(time / 60, time % 60), onDismiss = { pickTime = false }) { t -> time = t.hour * 60 + t.minute }
}

// ------------------------------------------------------------------------------------------------ templates (16C)

/** Event templates as chips over a new event; the last chip saves the event as a template. */
@Composable
fun EventTemplateRow(canSave: Boolean, current: () -> EventTpl, onPick: (EventTpl) -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var naming by remember { mutableStateOf<EventTpl?>(null) }
    val list = remember(tick, Store.prefs.tplJson) { ListTemplates.allEvents() }
    LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(list.size) { i ->
            val t = list[i]
            AssistChip(onClick = { onPick(t) }, label = { Text(t.name, maxLines = 1) })
        }
        if (canSave) item {
            AssistChip(onClick = { naming = current() }, label = { Text("Als Vorlage") }, leadingIcon = { Icon(Icons.Rounded.BookmarkAdd, null, Modifier.size(18.dp)) })
        }
    }
    naming?.let { t ->
        var name by remember(t) { mutableStateOf(t.name) }
        AlertDialog(onDismissRequest = { naming = null }, title = { Text("Als Vorlage speichern") },
            text = {
                Column {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    Text(buildList {
                        add(if (t.allDay) "ganztägig" else "${t.minutes} Min.")
                        if (t.reminders.isNotEmpty()) add("Erinnerung")
                        if (t.rrule != null) add("wiederholt")
                        if (t.color != null) add("eigene Farbe")
                    }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    ListTemplates.saveEvent(t.copy(name = name.trim())); tick++; naming = null; toast(ctx, "Vorlage „${name.trim()}“ gespeichert")
                }) { Text("Speichern") }
            },
            dismissButton = { TextButton(onClick = { naming = null }) { Text("Abbrechen") } })
    }
}

/** Kalender ⋮ › Termin aus Vorlage: pick a template, then the event dialog opens with it. */
@Composable
fun EventTemplatePicker(onDismiss: () -> Unit, onPick: (EventTpl) -> Unit) {
    val list = remember { ListTemplates.allEvents() }
    com.multiapp.ui.ChoiceSheet("Termin aus Vorlage", list.mapIndexed { i, t ->
        com.multiapp.ui.Choice(i, t.name, sub = buildList {
            add(if (t.allDay) "ganztägig" else if (t.minutes % 60 == 0) "${t.minutes / 60} Std." else "${t.minutes} Min.")
            t.reminders.minOrNull()?.let { add(if (it >= 1440) "Erinnerung ${it / 1440} Tag vorher" else "$it Min. vorher") }
            if (t.rrule != null) add(CalendarRepo.repeats.firstOrNull { it.first == t.rrule }?.second ?: "wiederholt")
        }.joinToString(" · "))
    }, null, onDismiss = onDismiss) { onPick(list[it]) }
}

/** Aufgaben › + › „Liste aus Vorlage“: a template, its key date and the new list's name; due dates are counted back. */
@Composable
fun ListFromTemplateDialog(onDismiss: () -> Unit, onCreated: (String) -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val all = remember(tick) { ListTemplates.allTasks() }
    var tpl by remember { mutableStateOf<TaskTpl?>(null) }
    var key by remember { mutableStateOf<LocalDate?>(null) }
    var name by remember { mutableStateOf("") }
    var pickDate by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf<TaskTpl?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(tpl?.let { "Liste aus Vorlage: ${it.name}" } ?: "Liste aus Vorlage") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val t = tpl
                if (t == null) {
                    all.forEach { x ->
                        Row(Modifier.fillMaxWidth().clip(rs(10)).clickable {
                            tpl = x; name = x.name; key = if (x.dated) LocalDate.now().plusDays(30) else null
                        }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(x.name)
                                Text(anz(x.items.size, "Aufgabe") + if (x.dated) " · mit Daten" else "", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (!x.builtin) TextButton(onClick = { askDelete = x }) { Text("Löschen") }
                        }
                    }
                    Text("Eigene Vorlagen: lange auf eine Liste drücken › „Als Vorlage speichern“.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                } else {
                    OutlinedTextField(name, { name = it }, label = { Text("Name der Liste") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (t.dated) Row(Modifier.fillMaxWidth().clip(rs(8)).clickable { pickDate = true }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(t.keyLabel, Modifier.weight(1f)); Text(key?.deLong() ?: "ohne Daten", color = MaterialTheme.colorScheme.primary)
                    }
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Text("Wird angelegt", style = MaterialTheme.typography.titleSmall)
                    ListTemplates.dueDates(t, key).forEachIndexed { i, (title, due) ->
                        Column(Modifier.padding(vertical = 4.dp)) {
                            Text(title)
                            if (due != null) Text("fällig ${due.deShort()} · " + ListTemplates.offsetText(t.items[i].offset), style = MaterialTheme.typography.bodySmall,
                                color = if (due.isBefore(LocalDate.now())) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            val t = tpl
            if (t != null) TextButton(enabled = name.isNotBlank(), onClick = {
                val n = ListTemplates.create(t, key, name)
                toast(ctx, "Liste „${name.trim()}“ mit ${anz(n, "Aufgabe")} angelegt")
                onCreated(name.trim()); onDismiss()
            }) { Text("Liste anlegen") }
        },
        dismissButton = { TextButton(onClick = { if (tpl != null) tpl = null else onDismiss() }) { Text(if (tpl != null) "Zurück" else "Abbrechen") } })
    if (pickDate) DatePick(key ?: LocalDate.now(), onDismiss = { pickDate = false }) { key = it }
    askDelete?.let { x ->
        AlertDialog(onDismissRequest = { askDelete = null }, title = { Text("Vorlage „${x.name}“ löschen?") },
            confirmButton = { TextButton(onClick = { ListTemplates.deleteTask(x.name); tick++; askDelete = null }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { askDelete = null }) { Text("Abbrechen") } })
    }
}

/** A list's menu › „Als Vorlage speichern“: with a key date, the due dates are kept as „N Tage vorher“. */
@Composable
fun SaveListTemplateDialog(list: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val tasks = remember(list) { Store.tasks.filter { it.list == list }.sortedWith(compareBy({ it.due ?: Long.MAX_VALUE }, { it.created })) }
    val dated = tasks.any { it.due != null }
    var name by remember { mutableStateOf(list) }
    var keyLabel by remember { mutableStateOf("Stichtag") }
    var key by remember { mutableStateOf(tasks.mapNotNull { it.due }.maxOrNull()?.let { LocalDate.ofEpochDay(it) }) }
    var pickDate by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Als Vorlage speichern") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text(anz(tasks.size, "Aufgabe"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp))
                if (dated) {
                    OutlinedTextField(keyLabel, { keyLabel = it }, label = { Text("Name des Stichtags, z. B. Umzugstag") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    Row(Modifier.fillMaxWidth().clip(rs(8)).clickable { pickDate = true }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Stichtag dieser Liste", Modifier.weight(1f)); Text(key?.deLong() ?: "ohne Daten", color = MaterialTheme.colorScheme.primary)
                    }
                    Text("Fälligkeiten werden als „N Tage vorher“ gespeichert und beim nächsten Mal vom neuen Stichtag aus gezählt.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && tasks.isNotEmpty(), onClick = {
                ListTemplates.saveTask(ListTemplates.fromTasks(name.trim(), tasks.map { it.title to it.dueDate }, key, keyLabel.trim().ifBlank { "Stichtag" }))
                toast(ctx, "Vorlage „${name.trim()}“ gespeichert"); onDismiss()
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
    if (pickDate) DatePick(key ?: LocalDate.now(), onDismiss = { pickDate = false }) { key = it }
}

/** Kalender-Einstellungen: the switches of the „Bereiche zusammen“ features. */
@Composable
fun TogetherCalendarPrefs(onChanged: () -> Unit = {}) {
    val ctx = LocalContext.current
    val p = Store.prefs
    fun set(x: com.multiapp.data.Prefs) { Store.prefs = x; Store.save(); onChanged() }
    PrefSwitch("Gewohnheiten im Urlaub pausieren", "Eigene Zeiträume und Termine namens „Urlaub“: die Serie bleibt, keine Erinnerung",
        p.habitsPauseAway, def = com.multiapp.data.Prefs().habitsPauseAway) {
        set(p.copy(habitsPauseAway = it)); com.multiapp.data.Away.refresh(ctx, force = true); com.multiapp.data.Habits.scheduleAll(ctx)
    }
    PrefSwitch("Tagesnotiz", "Oben in Tag und Liste, im Notizen-Ordner „$DIARY_FOLDER“", p.dayNote, def = com.multiapp.data.Prefs().dayNote) { set(p.copy(dayNote = it)) }
    PrefSwitch("Fotos zu Terminen", "Fotos aus der Zeit eines Termins im Termin, als Name über den Tagen der Galerie und nach einer Reise", p.evPhotos,
        def = com.multiapp.data.Prefs().evPhotos) { set(p.copy(evPhotos = it)) }
}
