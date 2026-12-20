package com.multiapp.screens

import androidx.compose.foundation.combinedClickable

import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material3.TextField
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.imePadding
import com.multiapp.ui.rs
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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.draw.alpha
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
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Close
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import com.multiapp.data.Holiday
import com.multiapp.data.Holidays
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import androidx.compose.ui.graphics.luminance
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Public
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.multiapp.data.Attachments
import com.multiapp.data.LocalCal

private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", DE)
private val shortMonthFmt = DateTimeFormatter.ofPattern("MMM yyyy", DE)
private val dayHeadFmt = DateTimeFormatter.ofPattern("EEEE, d. MMMM", DE)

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
    // long-press on an event: its menu (picked 15A); tap still opens the event
    var evLong by remember { mutableStateOf<Ev?>(null) }
    var moveEv by remember { mutableStateOf<Ev?>(null) }
    var delEv by remember { mutableStateOf<Ev?>(null) }
    var searchOpen by remember { mutableStateOf(false) }
    var calsOpen by remember { mutableStateOf(false) }
    // calendars whose events may be dragged (offline calendar, writable phone calendars)
    val writable by produceState(setOf(LocalCal.ID), Store.calVersion) {
        value = withContext(Dispatchers.IO) {
            if (CalendarRepo.canWrite(ctx)) runCatching { CalendarRepo.writableCalendars(ctx).map { it.id }.toSet() }.getOrDefault(setOf(LocalCal.ID)) else setOf(LocalCal.ID)
        }
    }
    fun longEv(e: Ev) { if (e.id < 0) toast(ctx, "Geburtstag aus deinen Kontakten") else evLong = e }
    // asks for the notification permission when an offline-calendar reminder is saved (Android 13+)
    val askNotif = com.multiapp.ui.rememberNotificationAsk()
    LaunchedEffect(nav.pending) {
        val a = nav.takeFor(Mod.KALENDER) ?: return@LaunchedEffect
        if (a == "new") showNew = true
        if (a == "draft") EventDraft.pending?.let { EventDraft.pending = null; selected = it.date; month = YearMonth.from(it.date); draft = it }
        if (a?.startsWith("ics:") == true) openIcs(Uri.parse(a.removePrefix("ics:")))
        // from the search on the start page: show the day, and the event's menu for an offline-calendar event
        if (a?.startsWith("day:") == true) a.removePrefix("day:").toLongOrNull()?.let { LocalDate.ofEpochDay(it) }?.let { d -> selected = d; month = YearMonth.from(d) }
        if (a?.startsWith("event:") == true) {
            val parts = a.removePrefix("event:").split(':')
            val id = parts.getOrNull(0)?.toLongOrNull(); val b = parts.getOrNull(1)?.toLongOrNull()
            if (id != null && b != null) {
                // offline-calendar event first, else the phone's calendar (picked 15A: system hits open here, not in another app)
                val e = com.multiapp.data.LocalCal.events(b, b + 1).firstOrNull { it.id == id }
                    ?: withContext(Dispatchers.IO) {
                        val d = java.time.Instant.ofEpochMilli(b).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                        runCatching { CalendarRepo.events(ctx, d.minusDays(1), d.plusDays(2)) }.getOrDefault(emptyList())
                            .filter { it.id == id }.minByOrNull { kotlin.math.abs(it.begin - b) }
                    }
                if (e != null) { selected = e.startDate; month = YearMonth.from(e.startDate); evMenu = e }
                else java.time.Instant.ofEpochMilli(b).atZone(java.time.ZoneId.systemDefault()).toLocalDate().let { d -> selected = d; month = YearMonth.from(d) }
            }
        }
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { Store.calVersion++ }

    val view = Store.settings.calView
    fun setView(v: Int) { Store.settings = Store.settings.copy(calView = v); Store.save() }
    val prefs = Store.prefs
    val ws = prefs.weekStart.coerceIn(1, 7)
    fun startOfWeek(d: LocalDate) = d.minusDays(((d.dayOfWeek.value - ws + 7) % 7).toLong())
    val first = month.atDay(1)
    val gridStart = startOfWeek(first)
    val weeks = (java.time.temporal.ChronoUnit.DAYS.between(gridStart, first).toInt() + month.lengthOfMonth() + 6) / 7
    val gridEnd = gridStart.plusDays(weeks * 7L)
    val weekStart = startOfWeek(selected)
    // views (picked 1A): 0 Monat, 1 Woche, 2 Liste, 3 „3 Tage“, 4 Tag (numbers kept, so the saved choice stays valid)
    val (from, to) = when (view) {
        1 -> weekStart to weekStart.plusDays(7)
        2 -> selected to selected.plusDays(90)
        3 -> selected to selected.plusDays(3)
        4 -> selected to selected.plusDays(1)
        else -> gridStart to gridEnd
    }
    val events by produceState(emptyList<Ev>(), from, to, Store.calVersion) {
        value = withContext(Dispatchers.IO) { CalendarRepo.events(ctx, from, to) }
    }
    var editing by remember { mutableStateOf<CalendarRepo.Full?>(null) }
    // holidays, school holidays and own periods (all offline except school holidays, which the user switches on)
    LaunchedEffect(from.year, to.year, prefs) { Holidays.ensure(ctx, scope, from.year..to.year) }
    val hol = remember(from, to, prefs, Holidays.version) { Holidays.between(from, to.plusDays(1)) }
    val school = remember(from, to, prefs, Holidays.version) { (from.year..to.year).flatMap { Holidays.school(it) } }
    fun bands(d: LocalDate): List<Pair<Color, String>> =
        school.filter { !d.isBefore(it.first) && !d.isAfter(it.second) }.map { Color(Holidays.KIND_COLORS.getValue("school")) to it.third } +
            (if (prefs.ownPeriodsOn) prefs.periods.filter { d.toEpochDay() in it.from..it.to }.map { Color(it.color) to it.name } else emptyList())
    val dayHols = hol[selected].orEmpty()
    val dayBands = bands(selected)
    val dayEvents = events.filter { it.on(selected) }
    val dayTasks = Store.tasks.filter { it.dueDate == selected }
    val empty = dayEvents.isEmpty() && dayTasks.isEmpty()

    Scaffold(
        topBar = {
            val head = when (view) {
                // the ISO week of the Thursday in the shown week (right also when weeks start on Sunday)
                1 -> "KW ${(0..6).map { weekStart.plusDays(it.toLong()) }.first { it.dayOfWeek == DayOfWeek.THURSDAY }.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR)} · " + weekStart.format(shortMonthFmt)
                2 -> "Demnächst"
                3 -> selected.deShort() + " – " + selected.plusDays(2).deShort()
                4 -> selected.format(dayHeadFmt)
                else -> month.atDay(1).format(monthFmt).replaceFirstChar { it.uppercase() }
            }
            ModuleTopBar(head, nav) {
                IconButton(onClick = { searchOpen = true }) { Icon(Icons.Rounded.Search, "Im Kalender suchen") }
                IconButton(onClick = { month = YearMonth.now(); selected = LocalDate.now() }) { Icon(Icons.Rounded.Today, "Heute") }
                IconButton(onClick = { importMenu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                DropdownMenu(importMenu, { importMenu = false }) {
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.FileOpen, null) }, text = { Text(".ics-Datei importieren") }, onClick = {
                        importMenu = false; pickIcs.launch(arrayOf("text/calendar", "text/x-vcalendar", "application/ics", "application/octet-stream", "text/plain"))
                    })
                    key(bdayTick) {
                        val on = Birthdays.enabled(ctx) && Birthdays.allowed(ctx)
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Cake, null) }, text = { Text(if (on) "Geburtstage ausblenden" else "Geburtstage aus Kontakten anzeigen") }, onClick = {
                            importMenu = false
                            when {
                                on -> { Birthdays.setEnabled(ctx, false); bdayTick++ }
                                Birthdays.allowed(ctx) -> { Birthdays.setEnabled(ctx, true); bdayTick++ }
                                else -> contactsPerm.launch(Manifest.permission.READ_CONTACTS)
                            }
                        })
                    }
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Visibility, null) }, text = { Text("Kalender auswählen …") }, onClick = { importMenu = false; calsOpen = true })
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Settings, null) }, text = { Text("Kalender-Einstellungen") }, onClick = { importMenu = false; SettingsNav.page = "cal"; nav.jump(Mod.EINSTELLUNGEN) })
                    HelpMenuItem(Mod.KALENDER) { importMenu = false }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showNew = true }) { Icon(Icons.Rounded.Add, "Neuer Termin") }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (!CalendarRepo.canRead(ctx) && !CalendarRepo.offlineOnly(ctx)) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = rs(16),
                    modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Damit deine Termine aus Google Kalender hier erscheinen, braucht die App Zugriff auf den Kalender.")
                        Button(onClick = { perm.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)) },
                            modifier = Modifier.padding(top = 8.dp)) { Text("Kalender verbinden") }
                    }
                }
            }
            fun step(n: Long) {
                when (view) {
                    1 -> { selected = selected.plusWeeks(n); month = YearMonth.from(selected) }
                    2 -> { selected = selected.plusDays(30 * n); month = YearMonth.from(selected) }
                    3 -> { selected = selected.plusDays(3 * n); month = YearMonth.from(selected) }
                    4 -> { selected = selected.plusDays(n); month = YearMonth.from(selected) }
                    else -> month = month.plusMonths(n)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { step(-1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Zurück") }
                val viewFit = com.multiapp.ui.rememberFitGroup()
                SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                    val order = listOf(0 to "Monat", 1 to "Woche", 3 to "3 Tage", 4 to "Tag", 2 to "Liste")
                    order.forEachIndexed { i, (v, l) ->
                        SegmentedButton(view == v, { setView(v) }, SegmentedButtonDefaults.itemShape(i, order.size), icon = {}) { com.multiapp.ui.FitText(l, group = viewFit) }
                    }
                }
                IconButton(onClick = { step(1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Weiter") }
            }
            // swipe left/right = the arrows, in every view (picked 1A)
            Column(Modifier.weight(1f).fillMaxWidth().swipeSteps { step(it) }) {
            if (view == 1 || view == 3 || view == 4) {
                val days = when (view) { 1 -> (0..6).map { weekStart.plusDays(it.toLong()) }; 3 -> (0..2).map { selected.plusDays(it.toLong()) }; else -> listOf(selected) }
                WeekView(days, selected, events, hol,
                    onDay = { if (view == 1) selected = it },
                    onHeader = { d -> selected = d; if (view == 3) setView(4) },
                    onNew = { d, hr -> if (view == 1) selected = d; draft = EventDraft(date = d, start = LocalTime.of(hr, 0)) },
                    onEventLong = { longEv(it) },
                    canDrag = { canDragEvent(it, writable) },
                    onDrop = { e, days0, mins, resize -> dropEvent(ctx, e, days0, mins, resize) }) { e ->
                    if (e.id < 0) toast(ctx, "Geburtstag aus deinen Kontakten") else evMenu = e
                }
            } else if (view == 2) {
                AgendaView(selected, events, hol, nav, onEventLong = { longEv(it) }) { e ->
                    if (e.id < 0) toast(ctx, "Geburtstag aus deinen Kontakten") else evMenu = e
                }
            } else {
            val kwW = 22.dp
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                if (prefs.showKw) Text("KW", Modifier.width(kwW), textAlign = TextAlign.Center, fontSize = 9.sp, color = MaterialTheme.colorScheme.outline)
                val wd = listOf("M", "D", "M", "D", "F", "S", "S")
                (0..6).map { wd[(ws - 1 + it) % 7] }.forEach {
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
                        if (prefs.showKw) {
                            val thu = (0..6).map { gridStart.plusDays(w * 7L + it) }.first { it.dayOfWeek == DayOfWeek.THURSDAY }
                            Text("${thu.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR)}", Modifier.width(kwW).padding(top = 9.dp),
                                textAlign = TextAlign.Center, fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
                        }
                        for (d in 0 until 7) {
                            val day = gridStart.plusDays(w * 7L + d)
                            val evs = events.filter { it.on(day) }
                            val hasTask = Store.tasks.any { it.dueDate == day && !it.done }
                            DayCell(day, month, day == selected, cellH, empty, evs, hasTask, Modifier.weight(1f), hol[day].orEmpty(), bands(day).map { it.first },
                                onLong = { selected = day; showNew = true }) {
                                selected = day
                                if (YearMonth.from(day) != month) month = YearMonth.from(day)
                            }
                        }
                    }
                }
            }
            if (empty) {
                Column(Modifier.padding(top = 6.dp)) {
                    dayHols.forEach { HolidayRow(it) }
                    dayBands.forEach { BandRow(it.first, it.second) }
                }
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
                    items(dayHols, key = { "h" + it.key }) { HolidayRow(it) }
                    items(dayBands) { BandRow(it.first, it.second) }
                    items(dayEvents, key = { "e${it.id}-${it.begin}" }) { e -> EventRow(e, onLong = { longEv(e) }) {
                        if (e.id < 0) { toast(ctx, "Geburtstag aus deinen Kontakten"); return@EventRow }
                        evMenu = e
                    } }
                    items(dayTasks, key = { "t${it.id}" }) { t ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RoundCheck(t.done) { Store.upsertTask(t.copy(done = !t.done, doneAt = System.currentTimeMillis())) }
                            Text(t.title, Modifier.weight(1f).clickable { nav.jump(Mod.AUFGABEN, "open:${t.id}") })
                        }
                    }
                    item { Spacer(Modifier.height(88.dp)) }
                }
            }
            }
            }
        }
    }

    if (searchOpen) CalendarSearchDialog(onDismiss = { searchOpen = false }) { e ->
        searchOpen = false; selected = e.startDate; month = YearMonth.from(e.startDate); evMenu = e
    }
    if (calsOpen) CalendarsDialog { calsOpen = false }
    icsEvents?.let { IcsImportDialog(it, onOfflineImported = askNotif) { icsEvents = null } }
    if (showNew) EventDialog(selected, onReminderSaved = askNotif, onDismiss = { showNew = false })
    evMenu?.let { e ->
        val pinned = e.id in Store.settings.countdownIds
        val auto = com.multiapp.data.Countdown.isAuto(e)
        AlertDialog(
            onDismissRequest = { evMenu = null },
            title = { Text(e.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (e.allDay) e.startDate.deLong() else e.startDate.deLong() + ", " + millisToTime(e.begin).de() + " – " + millisToTime(e.end).de(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (e.location.isNotBlank()) LocationActions(e.location)
                    // attachments (picked 4C): only in Multi-App, the phone's calendar app doesn't see them
                    AttachmentList(Attachments.eventKey(e.id))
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
                        nav.jump(Mod.NOTIZEN, "open:${n.id}")
                    }) { Text("Packliste für diese Reise anlegen") }
                    // a copy to change: same title, place, notes and times, saved as a new event
                    TextButton(onClick = {
                        val f = CalendarRepo.load(ctx, e.id)
                        evMenu = null
                        if (f == null) toast(ctx, "Termin nicht gefunden")
                        else {
                            val z = if (f.allDay) java.time.ZoneOffset.UTC else java.time.ZoneId.systemDefault()
                            val b = java.time.Instant.ofEpochMilli(f.begin).atZone(z)
                            val en = java.time.Instant.ofEpochMilli(maxOf(f.begin, f.end - if (f.allDay) 1 else 0)).atZone(z)
                            draft = com.multiapp.data.EventDraft(title = f.title, location = f.location, description = f.description,
                                date = b.toLocalDate(), endDate = en.toLocalDate(), start = if (f.allDay) null else b.toLocalTime(),
                                end = if (f.allDay) null else en.toLocalTime(), allDay = f.allDay)
                        }
                    }) { Text("Duplizieren") }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val f = CalendarRepo.load(ctx, e.id)
                    if (f == null) toast(ctx, "Termin nicht gefunden") else { editing = f; evMenu = null }
                }) { Text("Bearbeiten") }
            },
            dismissButton = { Row {
                TextButton(onClick = { evMenu = null; deleteEventWithUndo(ctx, e.id) }) { Text("Löschen") }
                if (com.multiapp.data.LocalCal.find(e.id) == null) TextButton(onClick = {
                    evMenu = null
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id)))
                    }.onFailure { toast(ctx, "Keine Kalender-App zum Öffnen gefunden") }
                }) { Text("Öffnen") }
            } },
        )
    }
    evLong?.let { e ->
        fun full(): CalendarRepo.Full? = CalendarRepo.load(ctx, e.id).also { if (it == null) toast(ctx, "Termin nicht gefunden") }
        com.multiapp.ui.MoreSheet(e.title, listOf(
            com.multiapp.ui.SelAction(Icons.Rounded.Edit, "Bearbeiten") { full()?.let { editing = it } },
            com.multiapp.ui.SelAction(Icons.Rounded.ContentCopy, "Duplizieren") {
                full()?.let { f ->
                    val z = if (f.allDay) java.time.ZoneOffset.UTC else java.time.ZoneId.systemDefault()
                    val b = java.time.Instant.ofEpochMilli(f.begin).atZone(z)
                    val en = java.time.Instant.ofEpochMilli(maxOf(f.begin, f.end - if (f.allDay) 1 else 0)).atZone(z)
                    draft = com.multiapp.data.EventDraft(title = f.title, location = f.location, description = f.description,
                        date = b.toLocalDate(), endDate = en.toLocalDate(), start = if (f.allDay) null else b.toLocalTime(),
                        end = if (f.allDay) null else en.toLocalTime(), allDay = f.allDay)
                }
            },
            com.multiapp.ui.SelAction(Icons.Rounded.EditCalendar, "Verschieben auf …") { moveEv = e },
            com.multiapp.ui.SelAction(Icons.Rounded.Share, "Teilen") {
                val time = if (e.allDay) e.startDate.deLong() else e.startDate.deLong() + ", " + millisToTime(e.begin).de() + " – " + millisToTime(e.end).de()
                val text = e.title + "\n" + time + (if (e.location.isNotBlank()) "\n" + e.location else "")
                runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Termin teilen")) }
            },
            com.multiapp.ui.SelAction(Icons.Rounded.Delete, "Löschen") { delEv = e },
        )) { evLong = null }
    }
    moveEv?.let { e ->
        DatePick(e.startDate, onDismiss = { moveEv = null }) { d ->
            moveEv = null
            val f = CalendarRepo.load(ctx, e.id)
            val err = if (f == null) "Termin nicht gefunden" else moveEvent(ctx, f, d)
            if (err != null) toast(ctx, err) else { toast(ctx, "Verschoben auf " + d.deLong()); selected = d; month = YearMonth.from(d); Store.calVersion++ }
        }
    }
    delEv?.let { e -> LaunchedEffect(e) { delEv = null; deleteEventWithUndo(ctx, e.id) } }
    editing?.let { f -> key(f.id) { EventDialog(selected, edit = f, onReminderSaved = askNotif, onDismiss = { editing = null }) } }
    draft?.let { d ->
        key(d) {
            EventDialog(d.date, d, onReminderSaved = askNotif, onDismiss = { saved ->
                draft = null
                if (d.external) (ctx as? android.app.Activity)?.run {
                    setResult(if (saved) android.app.Activity.RESULT_OK else android.app.Activity.RESULT_CANCELED)
                    finish()
                }
            })
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun DayCell(day: LocalDate, month: YearMonth, sel: Boolean, h: androidx.compose.ui.unit.Dp, big: Boolean, evs: List<Ev>, task: Boolean, mod: Modifier,
                    hols: List<Holiday> = emptyList(), bands: List<Color> = emptyList(), onLong: () -> Unit = {}, onClick: () -> Unit) {
    val inMonth = YearMonth.from(day) == month
    val today = day == LocalDate.now()
    val weekend = day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY || hols.any { it.dayOff }
    val look = Store.look
    val marks = look.calMarks
    Column(
        // long-press a day = new event on that day
        mod.height(h).clip(rs(10)).combinedClickable(onClick = onClick, onLongClick = onLong)
            .then(if (sel && !today) Modifier.background(MaterialTheme.colorScheme.secondaryContainer)
                else if (look.weekendTint && weekend && inMonth) Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = .6f)) else Modifier)
            .then(if (look.dimPast && day < LocalDate.now() && !sel) Modifier.alpha(.45f) else Modifier)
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
        if (bands.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 1.dp), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
            bands.take(2).forEach { c -> Box(Modifier.weight(1f).height(3.dp).clip(rs(2)).background(c)) }
        }
        if (big || marks == 2) {
            hols.take(1).forEach { hd ->
                Text(hd.name, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Clip, color = Color(Holidays.KIND_COLORS[hd.kind] ?: 0xFF888888.toInt()),
                    fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 1.dp).fillMaxWidth())
            }
            evs.take(if (hols.isEmpty()) 2 else 1).forEach { e ->
                Text(
                    e.title, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = evText(e.color),
                    modifier = Modifier.padding(horizontal = 1.dp, vertical = 1.dp).fillMaxWidth()
                        .clip(rs(3)).background(Color(e.color or 0xFF000000.toInt())).padding(horizontal = 2.dp),
                )
            }
        } else if (marks == 1) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                hols.take(1).forEach { hd -> Box(Modifier.fillMaxWidth().height(3.dp).clip(rs(2)).background(Color(Holidays.KIND_COLORS[hd.kind] ?: 0xFF888888.toInt()))) }
                evs.take(3).forEach { e -> Box(Modifier.fillMaxWidth().height(3.dp).clip(rs(2)).background(Color(e.color or 0xFF000000.toInt()))) }
                if (task) Box(Modifier.fillMaxWidth().height(3.dp).clip(rs(2)).background(Mod.AUFGABEN.color))
            }
        } else {
            Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                hols.take(1).forEach { hd -> Box(Modifier.size(5.dp).clip(CircleShape).background(Color(Holidays.KIND_COLORS[hd.kind] ?: 0xFF888888.toInt()))) }
                evs.take(3).forEach { e -> Box(Modifier.size(5.dp).clip(CircleShape).background(Color(e.color or 0xFF000000.toInt()))) }
                if (task) Box(Modifier.size(5.dp).clip(CircleShape).background(Mod.AUFGABEN.color))
            }
        }
    }
}

/** One event: tap opens it, long-press its menu (Bearbeiten, Duplizieren, Verschieben auf …, Teilen, Löschen). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun EventRow(e: Ev, onLong: () -> Unit = {}, onClick: () -> Unit) {
    Surface(
        shape = rs(14), color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(rs(14)).combinedClickable(onClick = onClick, onLongClick = onLong),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(52.dp)) {
                if (e.allDay) Text("Ganzt.", style = MaterialTheme.typography.bodySmall)
                else {
                    Text(millisToTime(e.begin).de(), fontWeight = FontWeight.Medium)
                    Text(millisToTime(e.end).de(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Box(Modifier.width(4.dp).height(36.dp).clip(rs(2)).background(Color(e.color or 0xFF000000.toInt())))
            Column(Modifier.padding(start = 12.dp)) {
                Text(e.title, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (e.location.isNotBlank()) Text(e.location, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** All-day events: minutes before midnight of the day, e.g. 900 = 9:00 the day before. */
val allDayReminderChoices = listOf(0, 360, 540, 900, 1980, 2340, 9180, 9540)

fun reminderLabel(m: Int, allDay: Boolean): String {
    if (!allDay) return reminderChoices.firstOrNull { it.first == m }?.second ?: when {
        m % 1440 == 0 -> "${m / 1440} Tage vorher"
        m % 60 == 0 -> "${m / 60} Std. vorher"
        else -> "$m Min. vorher"
    }
    if (m <= 0) return "Am Tag um ${LocalTime.MIDNIGHT.minusMinutes(m.toLong()).de()}"
    val days = (m + 1439) / 1440
    val time = LocalTime.MIDNIGHT.plusMinutes((days * 1440L - m) % 1440)
    return when (days) { 1 -> "Am Vortag um ${time.de()}"; 7 -> "1 Woche vorher um ${time.de()}"; else -> "$days Tage vorher um ${time.de()}" }
}

val reminderChoices = listOf(null to "Keine", 0 to "Zur Startzeit", 5 to "5 Min. vorher", 10 to "10 Min. vorher",
    15 to "15 Min. vorher", 30 to "30 Min. vorher", 60 to "1 Std. vorher", 120 to "2 Std. vorher", 1440 to "1 Tag vorher", 10080 to "1 Woche vorher")

/** New event, event from another app/booking ([prefill]) or editing an existing one ([edit]). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun EventDialog(initial: LocalDate, prefill: EventDraft? = null, edit: CalendarRepo.Full? = null, onReminderSaved: () -> Unit = {},
                onDismiss: (saved: Boolean) -> Unit) {
    val ctx = LocalContext.current
    val z = java.time.ZoneId.systemDefault()
    // times of an event with its own time zone are shown and edited in that zone (picked 4C)
    val ez0 = edit?.tz?.let { runCatching { java.time.ZoneId.of(it) }.getOrNull() } ?: z
    fun day(ms: Long, allDay: Boolean) = java.time.Instant.ofEpochMilli(ms).atZone(if (allDay) java.time.ZoneOffset.UTC else ez0).toLocalDate()
    fun time(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(ez0).toLocalTime()
    var tz by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(edit?.tz) }
    var pendingAtt by remember { mutableStateOf(listOf<Uri>()) }
    var title by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(edit?.title ?: prefill?.title.orEmpty()) }
    var location by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(edit?.location ?: prefill?.location.orEmpty()) }
    var notes by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(edit?.description ?: prefill?.description.orEmpty()) }
    var date by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(edit?.let { day(it.begin, it.allDay) } ?: prefill?.date ?: initial) }
    var endDate by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(edit?.let { day(maxOf(it.begin, it.end - 1), it.allDay) } ?: prefill?.endDate ?: prefill?.date ?: initial) }
    var allDay by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(edit?.allDay ?: prefill?.allDay ?: false) }
    var start by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(edit?.let { time(it.begin) } ?: prefill?.start ?: LocalTime.now().plusHours(1).withMinute(0)) }
    val prefs = Store.prefs
    var end by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(edit?.let { time(it.end) } ?: prefill?.end ?: start.plusMinutes(prefs.evDuration.toLong())) }
    // several reminders; new events start with the defaults from the settings (timed and all-day differ)
    var remTouched by remember { mutableStateOf(edit != null) }
    var reminders by remember { mutableStateOf(edit?.reminders ?: if (allDay) listOfNotNull(prefs.allDayRem.takeIf { it >= 0 }) else prefs.evReminders) }
    LaunchedEffect(allDay) { if (!remTouched) reminders = if (allDay) listOfNotNull(prefs.allDayRem.takeIf { it >= 0 }) else prefs.evReminders }
    // a rule written by another app (with end date, interval, …) stays as it is unless a new choice is made
    var rrule by remember { mutableStateOf(edit?.rrule) }
    val cals = remember { CalendarRepo.writableCalendars(ctx) }
    // new events go to the calendar chosen in the settings, else the one used last time (e.g. the offline calendar)
    // a new event never lands in a calendar that is switched off in „Kalender auswählen“ (it would vanish at once)
    var calId by remember { mutableStateOf(edit?.calId ?: CalendarRepo.newEventCal(cals, prefs.evCalendar)) }
    val cal = cals.firstOrNull { it.id == calId }
    val colors = remember(calId) { CalendarRepo.eventColors(ctx, cal) }
    // index into colors, -1 = colour of the calendar
    var colorIdx by remember(calId) {
        mutableStateOf(edit?.let { e -> colors.indexOfFirst { (e.colorKey != null && it.key == e.colorKey) || (e.colorKey == null && e.color != null && it.color == e.color) } } ?: -1)
    }
    var pick by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf("") }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.all { it }) toast(ctx, "Kalender verbunden. Tippe noch einmal auf Speichern.")
    }

    @Composable
    fun Line(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: @Composable () -> Unit, onClick: () -> Unit) {
        Row(Modifier.fillMaxWidth().clip(rs(10)).clickable(onClick = onClick).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(label, Modifier.padding(start = 12.dp).weight(1f))
            value()
        }
    }

    fun save() {
        if (calId != com.multiapp.data.LocalCal.ID && !CalendarRepo.canWrite(ctx)) {
            perm.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
        } else {
            var ed = if (endDate.isBefore(date)) date else endDate
            if (!allDay && ed == date && !end.isAfter(start)) ed = date.plusDays(1)
            val col = colors.getOrNull(colorIdx)
            val L = com.multiapp.data.LocalCal.ID
            // moving an event between the offline calendar and an account calendar: create new, remove old
            val moved = edit != null && ((edit.calId == L) != (calId == L) || (calId != L && edit.calId != calId))
            var newId: Long? = null
            val err = CalendarRepo.insert(ctx, title.trim(), location.trim(), date, date.atTime(start), ed.atTime(end), allDay, notes.trim(), ed,
                calId = calId, reminders = reminders, rrule = rrule, color = col?.takeIf { it.key == null }?.color, colorKey = col?.key,
                editId = if (moved) null else edit?.id, tz = if (allDay) null else tz, onId = { newId = it })
            val nid = newId
            if (err == null && nid != null) {
                // attachments follow an event that got a new id; files picked for a new event are copied now
                if (edit != null && nid != edit.id) Attachments.rekey(ctx, Attachments.eventKey(edit.id), Attachments.eventKey(nid))
                val att = pendingAtt
                if (att.isNotEmpty()) { val app = ctx.applicationContext; Thread { att.forEach { Attachments.add(app, Attachments.eventKey(nid), it) } }.start() }
            }
            if (err == null && moved && edit != null) CalendarRepo.delete(ctx, edit.id)
            if (err == null && edit == null && calId != null) { Store.settings = Store.settings.copy(lastCal = calId); Store.save() }
            // offline-calendar reminders are shown by Multi-App itself: they need the notification permission
            if (err == null && calId == L && reminders.isNotEmpty()) onReminderSaved()
            if (err == null) { toast(ctx, "Termin gespeichert"); onDismiss(true) } else toast(ctx, err)
        }
    }
    // anything changed (also only date, time, reminder, repeat, calendar or colour): tapping outside asks first
    fun snapshot() = listOf<Any?>(title, location, notes, date, endDate, allDay, start, end, reminders, rrule, calId, colorIdx, tz, pendingAtt)
    val initialState = remember { snapshot() }
    val changed = if (edit == null) title.isNotBlank() || location.isNotBlank() || notes.isNotBlank() || pendingAtt.isNotEmpty() else snapshot() != initialState
    var askDiscard by remember { mutableStateOf(false) }
    var noteOpen by remember { mutableStateOf(notes.isNotBlank()) }
    val noteFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(noteOpen) { if (noteOpen && notes.isBlank()) runCatching { noteFocus.requestFocus() } }
    fun leave() { if (changed) askDiscard = true else onDismiss(false) }
    val bare = androidx.compose.material3.TextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent)

    // A large window over the calendar: only as tall as its content, grows with the note up to almost the whole screen.
    androidx.compose.ui.window.Dialog(onDismissRequest = { leave() },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(shape = rs(28), color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth().systemBarsPadding().imePadding().padding(horizontal = 14.dp, vertical = 16.dp)) {
            Column {
                Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 14.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { leave() }) { Icon(Icons.Rounded.Close, "Abbrechen") }
                    Text(when { edit != null -> "Termin bearbeiten"; prefill != null -> "Termin übernehmen"; else -> "Neuer Termin" },
                        Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    androidx.compose.material3.Button(onClick = { save() }, enabled = title.isNotBlank()) { Text("Speichern") }
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    TextField(title, { title = it }, Modifier.fillMaxWidth().padding(start = 40.dp), placeholder = { Text("Titel") }, singleLine = true,
                        textStyle = MaterialTheme.typography.headlineSmall, colors = bare,
                        trailingIcon = if (com.multiapp.data.Voice.micFields) { { com.multiapp.ui.MicButton(title, { title = it }) } } else null)
                    androidx.compose.material3.HorizontalDivider()
                    @Composable fun Sect(icon: androidx.compose.ui.graphics.vector.ImageVector, divider: Boolean = true, content: @Composable () -> Unit) {
                        if (divider) androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
                        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 6.dp)) {
                            Icon(icon, null, Modifier.padding(top = 10.dp).size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Column(Modifier.weight(1f).padding(start = 16.dp)) { content() }
                        }
                    }
                    Sect(Icons.Rounded.Schedule, divider = false) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Text("Ganztägig", Modifier.weight(1f)); Switch(allDay, { allDay = it }) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(date.deLong(), Modifier.weight(1f).clip(rs(8)).clickable { pick = "date" }.padding(vertical = 8.dp))
                            if (!allDay) Text(start.de(), Modifier.clip(rs(8)).clickable { pick = "start" }.padding(8.dp))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(endDate.deLong(), Modifier.weight(1f).clip(rs(8)).clickable { pick = "endDate" }.padding(vertical = 8.dp))
                            if (!allDay) Text(end.de(), Modifier.clip(rs(8)).clickable { pick = "end" }.padding(8.dp))
                        }
                        if (!allDay) Row(Modifier.fillMaxWidth().clip(rs(8)).clickable { pick = "tz" }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Public, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Zeitzone: " + zoneLabel(tz), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium,
                                color = if (tz == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    Sect(Icons.Rounded.Repeat) {
                        Box {
                            Text(CalendarRepo.repeats.firstOrNull { it.first == rrule }?.second ?: "Eigene Regel",
                                Modifier.fillMaxWidth().clip(rs(8)).clickable { menu = "rep" }.padding(vertical = 10.dp))
                            DropdownMenu(menu == "rep", { menu = "" }) {
                                CalendarRepo.repeats.forEach { (r, l) -> DropdownMenuItem(text = { Text(l) }, onClick = { rrule = r; menu = "" }) }
                            }
                        }
                    }
                    Sect(Icons.Rounded.Place) {
                        TextField(location, { location = it }, Modifier.fillMaxWidth().padding(start = 0.dp), placeholder = { Text("Ort hinzufügen") },
                            singleLine = true, colors = bare)
                    }
                    Sect(Icons.Rounded.Notifications) {
                        reminders.forEach { m ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(reminderLabel(m, allDay), Modifier.weight(1f))
                                IconButton(onClick = { reminders = reminders - m; remTouched = true }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Rounded.Close, "Entfernen", Modifier.size(18.dp))
                                }
                            }
                        }
                        if (reminders.size < 4) Box {
                            Text(if (reminders.isEmpty()) "Erinnerung hinzufügen" else "Weitere Erinnerung", color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().clip(rs(8)).clickable { menu = "rem" }.padding(vertical = 10.dp))
                            DropdownMenu(menu == "rem", { menu = "" }) {
                                (if (allDay) allDayReminderChoices else reminderChoices.mapNotNull { (m, _) -> m }).filter { it !in reminders }.forEach { m ->
                                    DropdownMenuItem(text = { Text(reminderLabel(m, allDay)) }, onClick = { reminders = (reminders + m).sorted(); remTouched = true; menu = "" })
                                }
                            }
                        }
                    }
                    Sect(Icons.Rounded.CalendarMonth) {
                        Box {
                            Row(Modifier.fillMaxWidth().clip(rs(8)).clickable { if (cals.isNotEmpty()) menu = "cal" }.padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(Color((cal?.color ?: 0) or 0xFF000000.toInt())))
                                Text(cal?.let { c -> if (c.account.isNotBlank() && c.account != c.name) "${c.name} · ${c.account}" else c.name } ?: "Standard",
                                    Modifier.padding(start = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            DropdownMenu(menu == "cal", { menu = "" }) {
                                cals.forEach { c ->
                                    DropdownMenuItem(
                                        leadingIcon = { Box(Modifier.size(12.dp).clip(CircleShape).background(Color(c.color or 0xFF000000.toInt()))) },
                                        text = { Column { Text(c.name); if (c.account.isNotBlank() && c.account != c.name) Text(c.account, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
                                        onClick = { calId = c.id; menu = "" },
                                    )
                                }
                            }
                        }
                    }
                    Sect(Icons.Rounded.Palette) {
                        // colour circles fill each row evenly: calendar colour first, then the account's event colours
                        val all = listOf(-1) + colors.indices.toList()
                        all.chunked(7).forEach { row ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { i ->
                                    val c = if (i < 0) (cal?.color ?: 0xFF3755C3.toInt()) else colors[i].color
                                    val on = colorIdx == i
                                    Box(Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).background(Color(c or 0xFF000000.toInt()))
                                        .border(if (on) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                        .clickable { colorIdx = i }, contentAlignment = Alignment.Center) {
                                        if (on) Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = Color.White)
                                    }
                                }
                                repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    Sect(AttachIcon) {
                        AttachmentList(edit?.let { Attachments.eventKey(it.id) }, pendingAtt, { pendingAtt = it })
                    }
                    Sect(Icons.AutoMirrored.Rounded.Notes) {
                        // only a line until a note is written; then the field (and the window) grows with the text
                        if (!noteOpen) Text("Notiz hinzufügen", color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().clip(rs(8)).clickable { noteOpen = true }.padding(vertical = 10.dp))
                        else OutlinedTextField(notes, { notes = it }, Modifier.fillMaxWidth().padding(vertical = 4.dp).focusRequester(noteFocus),
                            placeholder = { Text("Notiz") }, minLines = 2)
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
    if (askDiscard) androidx.compose.material3.AlertDialog(
        onDismissRequest = { askDiscard = false },
        title = { Text(if (edit != null) "Änderungen speichern?" else "Termin speichern?") },
        text = { Text(if (edit != null) "Du hast den Termin geändert." else "Der Termin ist noch nicht gespeichert.") },
        confirmButton = {
            Row {
                androidx.compose.material3.TextButton(onClick = { askDiscard = false; onDismiss(false) }) { Text("Verwerfen") }
                androidx.compose.material3.TextButton(onClick = { askDiscard = false; save() }, enabled = title.isNotBlank()) { Text("Speichern") }
            }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { askDiscard = false }) { Text("Abbrechen") } },
    )
    when (pick) {
        "date" -> DatePick(date, { pick = "" }) { val shift = java.time.temporal.ChronoUnit.DAYS.between(date, endDate); date = it; endDate = it.plusDays(maxOf(0, shift)) }
        "endDate" -> DatePick(endDate, { pick = "" }) { endDate = if (it.isBefore(date)) date else it }
        "start" -> TimePick(start, { pick = "" }) { start = it; if (endDate == date && !end.isAfter(it)) end = it.plusHours(1) }
        "end" -> TimePick(end, { pick = "" }) { end = it }
        "tz" -> TimeZonePick(tz, { pick = "" }) { tz = it; pick = "" }
    }
}


/** Drag state of an event in the day columns: which occurrence, length or position, and the distance so far. */
private data class EvDrag(val id: Long, val begin: Long, val resize: Boolean, val off: Offset = Offset.Zero)

/**
 * [days] (a week, 3 days or one day) with hours; events as blocks, all-day events on top. Tap a day header: [onHeader].
 * Events in [canDrag] calendars: hold and drag to move them (15-minute steps, other days too), or drag the bottom edge to
 * change the length (picked 2A); holding without moving still opens the menu.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun WeekView(days: List<LocalDate>, selected: LocalDate, events: List<Ev>, hol: Map<LocalDate, List<Holiday>>, onDay: (LocalDate) -> Unit,
                     onHeader: (LocalDate) -> Unit = onDay,
                     onNew: (LocalDate, Int) -> Unit = { _, _ -> }, onEventLong: (Ev) -> Unit = {},
                     canDrag: (Ev) -> Boolean = { false }, onDrop: (Ev, Long, Long, Boolean) -> Unit = { _, _, _, _ -> },
                     onEvent: (Ev) -> Unit) {
    val hourH = if (days.size == 1) 60.dp else 48.dp
    var drag by remember { mutableStateOf<EvDrag?>(null) }
    val haptic = LocalHapticFeedback.current
    val gutter = 34.dp
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(end = 4.dp)) {
            Spacer(Modifier.width(gutter))
            days.forEach { d ->
                val today = d == LocalDate.now()
                Column(Modifier.weight(1f).clip(rs(10)).clickable { onHeader(d) }
                    .then(if (d == selected && !today && days.size > 1) Modifier.background(cs.secondaryContainer) else Modifier).padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(d.dayOfWeek.getDisplayName(if (days.size == 1) java.time.format.TextStyle.FULL else java.time.format.TextStyle.SHORT, DE).let { if (days.size == 1) it else it.take(2) }, style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant)
                    Box(Modifier.size(28.dp).clip(CircleShape).then(if (today) Modifier.background(cs.primary) else Modifier), contentAlignment = Alignment.Center) {
                        Text("${d.dayOfMonth}", fontSize = 13.sp, color = if (today) cs.onPrimary else if (hol[d].orEmpty().any { it.dayOff }) cs.error else cs.onSurface, fontWeight = if (d == selected) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }
        val allDay = events.filter { it.allDay }
        if (allDay.isNotEmpty() || days.any { hol[it] != null }) Row(Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp)) {
            Spacer(Modifier.width(gutter))
            days.forEach { d ->
                Column(Modifier.weight(1f).padding(horizontal = 1.dp)) {
                    hol[d].orEmpty().take(2).forEach { hd ->
                        Text(hd.name, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium,
                            color = Color(Holidays.KIND_COLORS[hd.kind] ?: 0xFF888888.toInt()), modifier = Modifier.fillMaxWidth().clickable { onDay(d) })
                    }
                    allDay.filter { it.on(d) }.take(3).forEach { e ->
                        Text(e.title, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = evText(e.color),
                            modifier = Modifier.padding(vertical = 1.dp).fillMaxWidth().clip(rs(3))
                                .background(Color(e.color or 0xFF000000.toInt())).combinedClickable(onClick = { onEvent(e) }, onLongClick = { onEventLong(e) }).padding(horizontal = 2.dp))
                    }
                }
            }
        }
        val scroll = rememberScrollState()
        val density = androidx.compose.ui.platform.LocalDensity.current
        LaunchedEffect(days.first(), days.size) { scroll.scrollTo(with(density) { (hourH * 7).roundToPx() }) }
        val hourHpx = with(density) { hourH.toPx() }
        val edgePx = with(density) { 14.dp.toPx() }
        Row(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(end = 4.dp)) {
            Column(Modifier.width(gutter)) {
                (0..23).forEach { h ->
                    Text(if (h == 0) "" else "%02d".format(h), Modifier.height(hourH).padding(end = 4.dp).fillMaxWidth(), textAlign = TextAlign.End,
                        style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
            }
            days.forEach { d ->
                val dragHere = drag?.let { g -> events.any { it.id == g.id && it.begin == g.begin && !it.allDay && it.startDate == d } } == true
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).height(hourH * 24).zIndex(if (dragHere) 1f else 0f)) {
                    val colW = maxWidth
                    val colWpx = with(density) { colW.toPx() }
                    // long-press an hour = new event starting then
                    Column { (0..23).forEach { hr -> Box(Modifier.fillMaxWidth().height(hourH).border(0.5.dp, cs.outlineVariant.copy(alpha = .35f))
                        .combinedClickable(onClick = { onDay(d) }, onLongClick = { onNew(d, hr) })) } }
                    // timed events of this day, side by side when they overlap
                    val z = java.time.ZoneId.systemDefault()
                    val dayStart = d.atStartOfDay(z).toInstant().toEpochMilli()
                    val dayEnd = d.plusDays(1).atStartOfDay(z).toInstant().toEpochMilli()
                    val evs = events.filter { !it.allDay && it.end > dayStart && it.begin < dayEnd }.sortedBy { it.begin }
                    // position by the clock time, not by hours since midnight (23/25-hour days when the clock changes)
                    fun hourOf(t: Long): Float = if (t <= dayStart) 0f else if (t >= dayEnd) 24f else
                        java.time.Instant.ofEpochMilli(t).atZone(z).toLocalTime().let { it.hour + it.minute / 60f + it.second / 3600f }
                    val lanes = mutableListOf<Long>()
                    val laneOf = evs.associateWith { e ->
                        val i = lanes.indexOfFirst { it <= e.begin }
                        if (i >= 0) { lanes[i] = e.end; i } else { lanes.add(e.end); lanes.size - 1 }
                    }
                    val n = maxOf(1, lanes.size)
                    evs.forEach { e ->
                        val s = hourOf(e.begin)
                        val en = hourOf(e.end)
                        val lane = laneOf[e] ?: 0
                        // readable size; as many whole lines as the block holds, the last one ends with "…"
                        val g = drag?.takeIf { it.id == e.id && it.begin == e.begin }
                        // snapped preview of where the event lands
                        val (dDays, dMins) = if (g == null) 0L to 0L else snapDrop(g.off, colWpx, hourHpx, g.resize)
                        val blockH0 = maxOf(hourH * (en - s), 22.dp)
                        val blockH = if (g?.resize == true) maxOf(blockH0 + hourH * (dMins / 60f), hourH / 4) else blockH0
                        val lines = ((blockH - 6.dp) / with(density) { 13.5.sp.toDp() }).toInt().coerceAtLeast(1)
                        val movable = canDrag(e) && e.startDate == d
                        Text(e.title, fontSize = 11.5.sp, lineHeight = 13.5.sp, color = evText(e.color), maxLines = lines, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.offset(x = colW / n * lane, y = hourH * s).width(colW / n).height(blockH)
                                .zIndex(if (g != null) 1f else 0f)
                                .eventGesture(e.id to e.begin, movable, edgePx,
                                    onTap = { onEvent(e) }, onLong = { onEventLong(e) },
                                    onStart = { rs0 -> haptic.performHapticFeedback(HapticFeedbackType.LongPress); drag = EvDrag(e.id, e.begin, rs0) },
                                    onMove = { o -> drag = drag?.copy(off = o) },
                                    onDrop = {
                                        val cur = drag; drag = null
                                        if (cur != null) {
                                            val (dd, mm) = snapDrop(cur.off, colWpx, hourHpx, cur.resize)
                                            if (dd != 0L || mm != 0L) onDrop(e, dd, mm, cur.resize)
                                        }
                                    },
                                    onCancel = { drag = null })
                                .graphicsLayer {
                                    if (g != null && !g.resize) { translationX = dDays * colWpx; translationY = dMins / 60f * hourHpx; shadowElevation = 8f }
                                    alpha = if (g != null) 0.9f else 1f
                                }
                                .padding(1.dp).clip(rs(4)).background(Color(e.color or 0xFF000000.toInt()))
                                .then(if (g != null) Modifier.border(1.5.dp, MaterialTheme.colorScheme.onSurface, rs(4)) else Modifier)
                                .padding(2.dp))
                    }
                    if (d == LocalDate.now()) {
                        val nowH = hourOf(System.currentTimeMillis())
                        Box(Modifier.offset(y = hourH * nowH).fillMaxWidth().height(2.dp).background(cs.error))
                    }
                }
            }
        }
    }
}

/** Upcoming events and due tasks grouped by day. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AgendaView(from: LocalDate, events: List<Ev>, hol: Map<LocalDate, List<Holiday>>, nav: Nav, onEventLong: (Ev) -> Unit = {}, onEvent: (Ev) -> Unit) {
    val days = (0 until 90).map { from.plusDays(it.toLong()) }
    val rows = days.mapNotNull { d ->
        val evs = events.filter { it.on(d) }
        val ts = Store.tasks.filter { it.dueDate == d && !it.done }
        if (evs.isEmpty() && ts.isEmpty() && hol[d].isNullOrEmpty()) null else Triple(d, evs, ts)
    }
    if (rows.isEmpty()) {
        Text("Keine Termine in den nächsten 90 Tagen.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        rows.forEach { (d, evs, ts) ->
            item(key = "h$d") {
                val today = d == LocalDate.now()
                Text((if (today) "Heute · " else if (d == LocalDate.now().plusDays(1)) "Morgen · " else "") + d.format(dayHeadFmt),
                    Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp),
                    color = if (today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
            }
            items(hol[d].orEmpty(), key = { "h${it.key}-$d" }) { HolidayRow(it) }
            items(evs, key = { "e${it.id}-${it.begin}-$d" }) { e -> EventRow(e, onLong = { onEventLong(e) }) { onEvent(e) } }
            items(ts, key = { "t${it.id}" }) { t ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundCheck(t.done) { Store.upsertTask(t.copy(done = !t.done, doneAt = System.currentTimeMillis())) }
                    Text(t.title, Modifier.weight(1f).clickable { nav.jump(Mod.AUFGABEN, "open:${t.id}") })
                }
            }
        }
        item { Spacer(Modifier.height(88.dp)) }
    }
}


/** A holiday or special day in the day list. Tap or long-press: hide this day (every year) or the whole kind. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HolidayRow(h: Holiday) {
    var menu by remember { mutableStateOf(false) }
    val c = Color(Holidays.KIND_COLORS[h.kind] ?: 0xFF888888.toInt())
    Box {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp).clip(rs(12))
            .background(c.copy(alpha = .12f))
            .pointerInput(h) { detectTapGestures(onTap = { menu = true }, onLongPress = { menu = true }) }
            .padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(c))
            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                Text(h.name, fontWeight = FontWeight.Medium)
                Text(Holidays.KINDS.firstOrNull { it.first == h.kind }?.second ?: if (h.kind == "extra") "Feiertag in ${Holidays.countryName(h.country)}" else "",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (h.dayOff) Text("frei", style = MaterialTheme.typography.labelMedium, color = c)
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) }, text = { Text("Diesen Tag ausblenden") }, onClick = {
                menu = false; setPrefs(Store.prefs.copy(holHidden = Store.prefs.holHidden + h.key))
            })
            if (h.kind != "extra") DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) }, text = { Text("Alle „${Holidays.KINDS.firstOrNull { it.first == h.kind }?.second}“ ausblenden") }, onClick = {
                menu = false; setPrefs(Store.prefs.copy(holKinds = Store.prefs.holKinds - h.kind))
            })
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun BandRow(c: Color, name: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp).clip(rs(12)).background(c.copy(alpha = .12f))
        .padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(14.dp).height(4.dp).clip(rs(2)).background(c))
        Text(name, Modifier.padding(start = 10.dp), fontWeight = FontWeight.Medium)
    }
}


/** Address of an event with Route / Karte / Kopieren. Uses whatever map app is installed (offline maps work too). */
@Composable
fun LocationActions(place: String) {
    val ctx = LocalContext.current
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Place, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(place, Modifier.padding(start = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val q = Uri.encode(place)
            fun open(uri: String, fallback: String? = null) {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }.recoverCatching {
                    if (fallback != null) ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fallback))) else throw it
                }.onFailure { toast(ctx, "Keine Karten-App gefunden") }
            }
            androidx.compose.material3.AssistChip({ open("google.navigation:q=$q", "geo:0,0?q=$q") }, label = { Text("Route") },
                leadingIcon = { Icon(Icons.Rounded.Directions, null, Modifier.size(16.dp)) })
            androidx.compose.material3.AssistChip({ open("geo:0,0?q=$q") }, label = { Text("Karte") },
                leadingIcon = { Icon(Icons.Rounded.Map, null, Modifier.size(16.dp)) })
            androidx.compose.material3.AssistChip({
                (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                    .setPrimaryClip(android.content.ClipData.newPlainText("Adresse", place))
                toast(ctx, "Adresse kopiert")
            }, label = { Text("Kopieren") }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp)) })
        }
    }
}


/** Deletes an event (a series: all repeats) at once and offers „Rückgängig“, which saves it again. */
private fun deleteEventWithUndo(ctx: android.content.Context, id: Long) {
    val f = CalendarRepo.load(ctx, id)
    if (!CalendarRepo.delete(ctx, id)) { toast(ctx, "Löschen nicht möglich"); return }
    Store.calVersion++
    if (f == null) { toast(ctx, "Termin gelöscht"); return }
    com.multiapp.ui.Undo.show("Termin gelöscht") {
        // saved again as a new event: its attachments move to the new id
        val err = saveFull(ctx, f, null) { nid -> Attachments.rekey(ctx, Attachments.eventKey(id), Attachments.eventKey(nid)) }
        if (err != null) toast(ctx, err)
        Store.calVersion++
    }
}

/** Moves an event (or a whole series) to another day, same times and length. Null = done, else an error text. */
private fun moveEvent(ctx: android.content.Context, f: CalendarRepo.Full, to: LocalDate): String? {
    val z = zoneOf(f)
    val b = java.time.Instant.ofEpochMilli(f.begin).atZone(z)
    val en = java.time.Instant.ofEpochMilli(maxOf(f.begin, f.end - if (f.allDay) 1 else 0)).atZone(z)
    val days = java.time.temporal.ChronoUnit.DAYS.between(b.toLocalDate(), to)
    return CalendarRepo.insert(ctx, f.title, f.location, to,
        if (f.allDay) null else b.toLocalDateTime().plusDays(days), if (f.allDay) null else java.time.Instant.ofEpochMilli(f.end).atZone(z).toLocalDateTime().plusDays(days),
        f.allDay, f.description, en.toLocalDate().plusDays(days), f.calId, f.reminders, f.rrule, f.color, f.colorKey, editId = f.id, tz = f.tz)
}

/** A dragged event was dropped: move it (or change its length) and offer „Rückgängig“. */
private fun dropEvent(ctx: android.content.Context, e: Ev, days: Long, minutes: Long, resize: Boolean) {
    val f = CalendarRepo.load(ctx, e.id) ?: run { toast(ctx, "Termin nicht gefunden"); return }
    val err = shiftEvent(ctx, f, days, minutes, resize)
    if (err != null) { toast(ctx, err); return }
    Store.calVersion++
    com.multiapp.ui.Undo.show(if (resize) "Dauer geändert" else if (f.rrule != null) "Serie verschoben" else "Termin verschoben") {
        saveFull(ctx, f, f.id)?.let { toast(ctx, it) }
        Store.calVersion++
    }
}

/** Text on an event colour: dark on light colours (yellow, light green), white on dark ones. */
internal fun evText(argb: Int): Color {
    val c = Color(argb or 0xFF000000.toInt())
    return if (c.luminance() > 0.5f) Color(0xFF1A1B21) else Color.White
}
