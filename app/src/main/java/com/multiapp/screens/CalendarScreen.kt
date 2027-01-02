package com.multiapp.screens

import androidx.compose.material.icons.rounded.GridView
import androidx.compose.ui.graphics.toArgb
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Celebration
import com.multiapp.ui.thingOuter
import com.multiapp.ui.anz

import androidx.compose.foundation.combinedClickable

import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.NotificationsActive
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
import com.multiapp.ui.appear
import com.multiapp.ui.listMove
import com.multiapp.ui.rowActions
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.multiapp.data.Attachments
import com.multiapp.data.LocalCal
import androidx.compose.material.icons.rounded.EventAvailable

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
    var rowSheet by remember { mutableStateOf(false) }
    if (rowSheet) RowSheet(com.multiapp.data.RowArea.EVENTS) { rowSheet = false }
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
    var taskMenu by remember { mutableStateOf<Long?>(null) }
    // tap and long-press on an event open the same sheet (picked 3A)
    var moveEv by remember { mutableStateOf<Ev?>(null) }
    var delEv by remember { mutableStateOf<Ev?>(null) }
    var calQ by remember { mutableStateOf<String?>(null) }
    androidx.activity.compose.BackHandler(calQ != null) { calQ = null }
    var calsOpen by remember { mutableStateOf(false) }
    var exportOpen by remember { mutableStateOf(false) }
    var trashView by remember { mutableStateOf(false) }
    // features 15A: ⋮ › Drucken / als PDF
    var printAsk by remember { mutableStateOf(false) }
    var tplPick by remember { mutableStateOf(false) }
    var tplNew by remember { mutableStateOf<com.multiapp.data.EventTpl?>(null) }
    var bdayRemind by remember { mutableStateOf(false) }
    // calendars whose events may be dragged (offline calendar, writable phone calendars)
    val writable by produceState(setOf(LocalCal.ID), Store.calVersion) {
        value = withContext(Dispatchers.IO) {
            if (CalendarRepo.canWrite(ctx)) runCatching { CalendarRepo.writableCalendars(ctx).map { it.id }.toSet() }.getOrDefault(setOf(LocalCal.ID)) else setOf(LocalCal.ID)
        }
    }
    // subscribed calendars (features 14B) open a read-only sheet; birthdays only say where they come from
    var subSheet by remember { mutableStateOf<Ev?>(null) }
    fun negTap(e: Ev) { if (com.multiapp.data.CalSubs.isSub(e.id)) subSheet = e else toast(ctx, "Geburtstag aus deinen Kontakten") }
    fun longEv(e: Ev) { if (e.id < 0) negTap(e) else evMenu = e }
    // asks for the notification permission when an offline-calendar reminder is saved (Android 13+)
    val askNotif = com.multiapp.ui.rememberNotificationAsk()
    LaunchedEffect(nav.pending) {
        val a = nav.takeFor(Mod.KALENDER) ?: return@LaunchedEffect
        if (a == "new") showNew = true
        if (a == "draft") EventDraft.pending?.let { EventDraft.pending = null; selected = it.date; month = YearMonth.from(it.date); draft = it }
        if (a?.startsWith("ics:") == true) openIcs(Uri.parse(a.removePrefix("ics:")))
        // from the search on the start page: show the day, and the event's menu for an offline-calendar event
        if (a?.startsWith("day:") == true) a.removePrefix("day:").toLongOrNull()?.let { LocalDate.ofEpochDay(it) }?.let { d -> selected = d; month = YearMonth.from(d) }
        // „open:<id>“ from a reminder of an offline-calendar event: the time it is about, as its notification says
        val event = if (a.startsWith("open:")) a.removePrefix("open:").toLongOrNull()?.let { com.multiapp.data.LocalCal.find(it) }?.let { o ->
            val now = System.currentTimeMillis()
            "${o.id}:${com.multiapp.data.LocalCal.occurrences(o, now - 3_600_000L, now + 8 * 86_400_000L).firstOrNull() ?: o.begin}"
        } else if (a.startsWith("event:")) a.removePrefix("event:") else null
        // in the screen's scope: taking the action restarts this effect, which would stop it while it still reads
        if (event != null) scope.launch {
            val parts = event.split(':')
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
    var monthGrid by remember { mutableStateOf(Store.prefs.monthGrid) }
    fun setMonthGrid(v: Int) { monthGrid = v; setPrefs(Store.prefs.copy(monthGrid = v)) }
    var daySheet by remember { mutableStateOf(false) }
    fun setView(v: Int) { Store.settings = Store.settings.copy(calView = v); Store.save() }
    val prefs = Store.prefs
    val ws = prefs.weekStart.coerceIn(1, 7)
    fun startOfWeek(d: LocalDate) = d.minusDays(((d.dayOfWeek.value - ws + 7) % 7).toLong())
    val first = month.atDay(1)
    val gridStart = startOfWeek(first)
    val weeks = (java.time.temporal.ChronoUnit.DAYS.between(gridStart, first).toInt() + month.lengthOfMonth() + 6) / 7
    val gridEnd = gridStart.plusDays(weeks * 7L)
    val weekStart = startOfWeek(selected)
    // views (picked 1A): 0 Monat, 1 Woche, 2 Liste, 3 „3 Tage“, 4 Tag, 5 Jahr (numbers kept, so the saved choice stays valid)
    val (from, to) = when (view) {
        5 -> LocalDate.of(selected.year, 1, 1) to LocalDate.of(selected.year + 1, 1, 1)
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
    // TalkBack actions on event rows (picked look 16A)
    val evActions = remember { EvActions(edit = { editing = it }, move = { moveEv = it }, delete = { delEv = it }) }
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

    if (trashView) { AllBin(BinKind.EVENTS) { trashView = false }; return }
    Scaffold(
        topBar = {
            val head = when (view) {
                // the ISO week of the Thursday in the shown week (right also when weeks start on Sunday)
                1 -> "KW ${(0..6).map { weekStart.plusDays(it.toLong()) }.first { it.dayOfWeek == DayOfWeek.THURSDAY }.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR)} · " + weekStart.format(shortMonthFmt)
                2 -> "Demnächst"
                3 -> selected.deShort() + " – " + selected.plusDays(2).deShort()
                4 -> selected.format(dayHeadFmt)
                5 -> "${selected.year}"
                else -> month.atDay(1).format(monthFmt).replaceFirstChar { it.uppercase() }
            }
            // „Jan. 2027“ where „Januar 2027“ has no room (picked 3A)
            ModuleTopBar(head, nav, short = if (view == 0) month.atDay(1).format(shortMonthFmt) else null) {
                IconButton(onClick = { calQ = "" }) { Icon(Icons.Rounded.Search, "Im Kalender suchen") }
                // „Heute“ as a small chip with today's day number (picked 3A)
                com.multiapp.ui.TodayChip { month = YearMonth.now(); selected = LocalDate.now() }
                IconButton(onClick = { importMenu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                DropdownMenu(importMenu, { importMenu = false }) {
                    com.multiapp.ui.MenuLine("Zeilenhöhe …", Icons.Rounded.GridView) { importMenu = false; rowSheet = true }
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.FileOpen, null) }, text = { Text(".ics-Datei importieren") }, onClick = {
                        importMenu = false; pickIcs.launch(arrayOf("text/calendar", "text/x-vcalendar", "application/ics", "application/octet-stream", "text/plain"))
                    })
                    // picked together 11A / 16C / 9A
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.IosShare, null) }, text = { Text("Exportieren (.ics)") }, onClick = { importMenu = false; exportOpen = true })
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Print, null) }, text = { Text("Drucken / als PDF") }, onClick = { importMenu = false; printAsk = true })
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Bookmarks, null) }, text = { Text("Termin aus Vorlage …") }, onClick = { importMenu = false; tplPick = true })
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
                    key(bdayTick) {
                        if (Birthdays.enabled(ctx) && Birthdays.allowed(ctx))
                            DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.NotificationsActive, null) }, text = { Text("Geburtstags-Erinnerungen …") }, onClick = { importMenu = false; bdayRemind = true })
                    }
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Visibility, null) }, text = { Text("Kalender auswählen …") }, onClick = { importMenu = false; calsOpen = true })
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Delete, null) }, text = { Text(binLabel(BinKind.EVENTS)) }, onClick = { importMenu = false; trashView = true })
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Settings, null) }, text = { Text("Kalender-Einstellungen") }, onClick = { importMenu = false; SettingsNav.page = "cal"; nav.jump(Mod.EINSTELLUNGEN) })
                    HelpMenuItem(Mod.KALENDER) { importMenu = false }
                }
            }
        },
        floatingActionButton = {
            com.multiapp.ui.AddFab("Termin", { showNew = true })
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
            calQ?.let { q ->
                com.multiapp.ui.SearchField(q, { calQ = it }, "Im Kalender suchen", onClose = { calQ = null })
                CalendarSearchResults(q) { e -> calQ = null; selected = e.startDate; month = YearMonth.from(e.startDate); evMenu = e }
                return@Column
            }
            fun step(n: Long) {
                when (view) {
                    1 -> { selected = selected.plusWeeks(n); month = YearMonth.from(selected) }
                    2 -> { selected = selected.plusDays(30 * n); month = YearMonth.from(selected) }
                    3 -> { selected = selected.plusDays(3 * n); month = YearMonth.from(selected) }
                    4 -> { selected = selected.plusDays(n); month = YearMonth.from(selected) }
                    5 -> { selected = selected.plusYears(n); month = YearMonth.from(selected) }
                    else -> month = month.plusMonths(n)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { step(-1) }, modifier = Modifier.size(36.dp)) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Zurück") }
                val order = listOf(0 to "Monat", 1 to "Woche", 3 to "3 Tage", 4 to "Tag", 2 to "Liste", 5 to "Jahr")
                com.multiapp.ui.FitSegments(order.map { it.second }, order.indexOfFirst { it.first == view }, Modifier.weight(1f)) { setView(order[it].first) }
                IconButton(onClick = { step(1) }, modifier = Modifier.size(36.dp)) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Weiter") }
            }
            // swipe left/right = the arrows, in every view (picked 1A)
            Column(Modifier.weight(1f).fillMaxWidth().swipeSteps { step(it) }) {
            if (view == 1 || view == 3 || view == 4) {
                // Tagesnotiz on top of Tag (picked together 20A)
                if (view == 4) DayNoteCard(selected, nav)
                val days = when (view) { 1 -> (0..6).map { weekStart.plusDays(it.toLong()) }; 3 -> (0..2).map { selected.plusDays(it.toLong()) }; else -> listOf(selected) }
                WeekView(days, selected, events, hol,
                    onDay = { if (view == 1) selected = it },
                    onHeader = { d -> selected = d; if (view == 3) setView(4) },
                    onNew = { d, hr -> if (view == 1) selected = d; draft = EventDraft(date = d, start = LocalTime.of(hr, 0)) },
                    onEventLong = { longEv(it) },
                    canDrag = { canDragEvent(it, writable) },
                    onDrop = { e, days0, mins, resize -> moveEventAsk(ctx, e, days0, mins, resize) },
                    onTask = { t -> taskMenu = t.id }) { e ->
                    if (e.id < 0) negTap(e) else evMenu = e
                }
            } else if (view == 5) {
                YearView(selected.year, prefs.yearLayout, events, hol, { d -> bands(d).isNotEmpty() }, ws) { m ->
                    month = m; selected = if (YearMonth.from(LocalDate.now()) == m) LocalDate.now() else m.atDay(1); setView(0)
                }
            } else if (view == 2) {
                // Tagesnotiz on top of Liste (picked together 20A)
                DayNoteCard(selected, nav)
                AgendaView(selected, events, hol, nav, onEventLong = { longEv(it) }, onNew = { showNew = true }, actions = evActions) { e ->
                    if (e.id < 0) negTap(e) else evMenu = e
                }
            } else {
            // sideways (picked 12B): month grid left, the day list right, both always visible
            val conf = androidx.compose.ui.platform.LocalConfiguration.current
            val sideways = conf.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE || conf.screenWidthDp >= 600
            // every day opens at its top: the appointments load a moment after the tasks and would slip in above the edge.
            // A new place per day, kept at the top until the person scrolls
            val dayList = key(selected) { androidx.compose.foundation.lazy.rememberLazyListState() }
            var dayMoved by remember(selected) { mutableStateOf(false) }
            LaunchedEffect(dayList) { androidx.compose.runtime.snapshotFlow { dayList.isScrollInProgress }.collect { if (it) dayMoved = true } }
            LaunchedEffect(dayList, dayEvents.size, dayHols.size, dayBands.size) { if (!dayMoved) dayList.scrollToItem(0) }
            @Composable
            fun DayItems(modifier: Modifier) {
                PinchRows(com.multiapp.data.RowArea.EVENTS, modifier) {
                LazyColumn(Modifier.fillMaxWidth(), dayList) {
                    items(dayHols, key = { "h" + it.key }) { HolidayRow(it) }
                    items(dayBands) { BandRow(it.first, it.second) }
                    items(dayEvents, key = { "e${it.id}-${it.begin}" }) { e -> EventRow(e, onLong = { longEv(e) }, actions = evActions.takeIf { e.id >= 0 }) {
                        if (e.id < 0) { negTap(e); return@EventRow }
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
            @Composable
            fun DayHead() {
                WeatherWatch()
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 6.dp)) {
                    Text(selected.deShort(), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                    DayWeather(selected, Modifier.padding(start = 10.dp))
                    Spacer(Modifier.weight(1f))
                    Text("${anz(dayEvents.size, "Termin")} · ${anz(dayTasks.size, "Aufgabe")}", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            @Composable
            fun androidx.compose.foundation.layout.ColumnScope.MonthCells(mg: Int, side: Boolean) {
                val grow = com.multiapp.ui.textGrow()
                val kwW = 22.dp * grow
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                    if (prefs.showKw) Text("KW", Modifier.width(kwW), maxLines = 1, softWrap = false, textAlign = TextAlign.Center, fontSize = 9.sp, color = MaterialTheme.colorScheme.outline)
                    val wd = listOf("M", "D", "M", "D", "F", "S", "S")
                    (0..6).map { wd[(ws - 1 + it) % 7] }.forEach {
                        Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                // grid size (picked 2B): 0 normal, 1 only this week, 2 big grid that fills the screen; the handle below changes it
                val selWeek = if (selected.isBefore(gridStart) || !selected.isBefore(gridEnd)) 0
                    else (java.time.temporal.ChronoUnit.DAYS.between(gridStart, selected) / 7).toInt()
                val shownWeeks = if (mg == 1) listOf(selWeek) else (0 until weeks).toList()
                // normal size: the grid grows (with event labels) when the selected day is empty
                val bigCells = mg == 2 || (mg == 0 && empty)
                val cellH = when (mg) { 2 -> androidx.compose.ui.unit.Dp.Unspecified; 1 -> 52.dp * grow; else -> (if (empty) 78.dp else 46.dp) * grow }
                Column(
                    Modifier.padding(horizontal = 8.dp).animateContentSize()
                        .then(when {
                            mg == 2 -> Modifier.weight(1f)
                            mg == 0 && empty -> Modifier.weight(1f).verticalScroll(rememberScrollState())
                            else -> Modifier
                        }),
                ) {
                    for (w in shownWeeks) {
                        Row(Modifier.fillMaxWidth().then(if (mg == 2) Modifier.weight(1f) else Modifier)) {
                            if (prefs.showKw) {
                                val thu = (0..6).map { gridStart.plusDays(w * 7L + it) }.first { it.dayOfWeek == DayOfWeek.THURSDAY }
                                Text("${thu.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR)}", Modifier.width(kwW).padding(top = 9.dp),
                                    textAlign = TextAlign.Center, fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
                            }
                            for (d in 0 until 7) {
                                val day = gridStart.plusDays(w * 7L + d)
                                val evs = events.filter { it.on(day) }
                                val hasTask = Store.tasks.any { it.dueDate == day && !it.done }
                                DayCell(day, month, day == selected, cellH, bigCells, evs, hasTask, Modifier.weight(1f), hol[day].orEmpty(), bands(day).map { it.first },
                                    onLong = { selected = day; showNew = true }) {
                                    selected = day
                                    if (YearMonth.from(day) != month) month = YearMonth.from(day)
                                    if (mg == 2 && !side) daySheet = true
                                }
                            }
                        }
                    }
                }
            }
            if (sideways) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    Column(Modifier.weight(1.15f).fillMaxHeight()) { MonthCells(2, true) }
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        DayHead()
                        if (empty) {
                            dayHols.forEach { HolidayRow(it) }
                            dayBands.forEach { BandRow(it.first, it.second) }
                            NoEventsDay(selected) { showNew = true }
                        } else DayItems(Modifier.weight(1f))
                    }
                }
            } else {
            val mg = monthGrid
            MonthCells(mg, false)
            // drag handle: up = smaller (normal → only this week), down = bigger (week → normal → big grid); tap cycles
            var dragY by remember { mutableStateOf(0f) }
            Box(Modifier.fillMaxWidth().height(22.dp)
                .pointerInput(mg) {
                    detectVerticalDragGestures(
                        onDragStart = { dragY = 0f },
                        onDragEnd = {
                            val lim = 24.dp.toPx()
                            if (dragY < -lim) setMonthGrid(when (mg) { 2 -> 0; else -> 1 })
                            else if (dragY > lim) setMonthGrid(when (mg) { 1 -> 0; else -> 2 })
                            dragY = 0f
                        },
                    ) { ch, dy -> ch.consume(); dragY += dy }
                }
                .clickable(onClickLabel = "Raster größer oder kleiner") { setMonthGrid(when (mg) { 0 -> 2; 2 -> 1; else -> 0 }) },
                contentAlignment = Alignment.Center) {
                Box(Modifier.width(32.dp).height(4.dp).clip(rs(2)).background(MaterialTheme.colorScheme.outlineVariant))
            }
            if (mg == 2) {
                if (daySheet) DaySheet({ daySheet = false }) {
                    DayHead()
                    if (empty) NoEventsDay(selected) { showNew = true }
                    else DayItems(Modifier.fillMaxWidth().heightIn(max = 480.dp))
                }
            } else if (empty) {
                Column(Modifier.padding(top = 2.dp)) {
                    dayHols.forEach { HolidayRow(it) }
                    dayBands.forEach { BandRow(it.first, it.second) }
                }
                NoEventsDay(selected) { showNew = true }
                if (mg == 0) Spacer(Modifier.height(72.dp))
            } else {
                DayHead()
                DayItems(Modifier.weight(1f))
            }
            }
            }
            }
        }
    }


    if (calsOpen) CalendarsDialog { calsOpen = false }
    if (exportOpen) IcsExportDialog { exportOpen = false }
    if (printAsk) {
        val kw = weekStart.get(java.time.temporal.WeekFields.ISO.weekOfWeekBasedYear())
        val shownMonth = if (view == 0) month else YearMonth.from(selected)
        com.multiapp.ui.ChoiceSheet("Drucken / als PDF", listOf(
            com.multiapp.ui.Choice(1, "Woche $kw", Icons.Rounded.ViewWeek, weekStart.deShort() + " – " + weekStart.plusDays(6).deShort()),
            com.multiapp.ui.Choice(0, shownMonth.atDay(1).format(java.time.format.DateTimeFormatter.ofPattern("LLLL yyyy", DE)), Icons.Rounded.CalendarMonth,
                "Ganzer Monat auf einer Seite"),
        ), if (view == 0) 0 else 1, onDismiss = { printAsk = false }) { which ->
            scope.launch {
                val job = withContext(Dispatchers.IO) {
                    if (which == 1) com.multiapp.data.PrintPages.calendar(ctx, weekStart, weekStart.plusDays(7))
                    else com.multiapp.data.PrintPages.calendar(ctx, startOfWeekOf(shownMonth.atDay(1), ws), shownMonth.atEndOfMonth().plusDays(1), shownMonth)
                }
                if (!com.multiapp.data.PrintPages.print(ctx, job)) toast(ctx, "Drucken ist auf diesem Gerät nicht möglich")
            }
        }
    }
    if (bdayRemind) BirthdayRemindDialog { bdayRemind = false }
    if (tplPick) EventTemplatePicker(onDismiss = { tplPick = false }) { t -> tplPick = false; tplNew = t }
    tplNew?.let { t -> key(t) { EventDialog(selected, tpl = t, onReminderSaved = askNotif, onDismiss = { tplNew = null }) } }
    icsEvents?.let { IcsImportDialog(it, onOfflineImported = askNotif) { icsEvents = null } }
    if (showNew) EventDialog(selected, onReminderSaved = askNotif, onDismiss = { showNew = false })
    // one sheet for tap and long-press (picked 3A)
    subSheet?.let { e -> SubEventSheet(e) { subSheet = null } }
    // a task in Woche, 3 Tage or Tag (second check 19A): „Erledigt“ first, then open it
    taskMenu?.let { id ->
        val t = Store.tasks.firstOrNull { it.id == id }
        if (t == null) taskMenu = null
        else com.multiapp.ui.ChoiceSheet(t.plainTitle.ifBlank { t.title }, listOf(
            com.multiapp.ui.Choice(0, if (t.done) "Wieder offen" else "Erledigt", Icons.Rounded.TaskAlt),
            com.multiapp.ui.Choice(1, "Öffnen", Icons.Rounded.OpenInNew),
        ) + if (t.done) emptyList() else listOf(com.multiapp.ui.Choice(2, "Einen Tag später", Icons.Rounded.Event)), null, onDismiss = { taskMenu = null }) { k ->
            fun put(n: com.multiapp.data.Task, said: String) {
                Store.upsertTask(n); com.multiapp.data.Reminders.schedule(ctx, n)
                com.multiapp.ui.Undo.show(said) { Store.upsertTask(t); com.multiapp.data.Reminders.schedule(ctx, t) }
            }
            when (k) {
                0 -> put(t.copy(done = !t.done, doneAt = System.currentTimeMillis()), if (t.done) "Wieder offen" else "Erledigt")
                1 -> nav.jump(Mod.AUFGABEN, "open:${t.id}")
                else -> put(t.copy(due = (t.due ?: LocalDate.now().toEpochDay()) + 1), "Einen Tag später")
            }
        }
    }
    evMenu?.let { e ->
        EventSheet(e, nav, onDismiss = { evMenu = null },
            onEdit = { f -> evMenu = null; editing = f },
            onDraft = { d -> evMenu = null; draft = d },
            onMove = { evMenu = null; moveEv = e },
            onDelete = { evMenu = null; delEv = e })
    }
    moveEv?.let { e ->
        DatePick(e.startDate, onDismiss = { moveEv = null }) { d ->
            moveEv = null
            moveEventToDay(ctx, e, d) { err ->
                if (err != null) toast(ctx, err) else { selected = d; month = YearMonth.from(d); Store.calVersion++ }
            }
        }
    }
    delEv?.let { e -> LaunchedEffect(e) { delEv = null; deleteEventAsk(ctx, e) } }
    SeriesAskHost()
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
        mod.then(if (h == androidx.compose.ui.unit.Dp.Unspecified) Modifier.fillMaxHeight() else Modifier.height(h)).clip(rs(10)).combinedClickable(onClick = onClick, onLongClick = onLong)
            .then(if (sel && !today) Modifier.background(MaterialTheme.colorScheme.secondaryContainer)
                else if (look.weekendTint && weekend && inMonth) Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = .6f)) else Modifier)
            .then(if (look.dimPast && day < LocalDate.now() && !sel) Modifier.alpha(.45f) else Modifier)
            .padding(top = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(minOf(28.dp * com.multiapp.ui.textGrow(), 44.dp)).clip(CircleShape).then(if (today) Modifier.background(MaterialTheme.colorScheme.primary) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "${day.dayOfMonth}", fontSize = 13.sp, maxLines = 1, softWrap = false,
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
            // big grid (picked 2B): up to 3 coloured bars with the name, then "+n"
            val tall = h == androidx.compose.ui.unit.Dp.Unspecified
            val limit = (if (tall) 3 else 2) - (if (hols.isEmpty()) 0 else 1)
            evs.take(limit).forEach { e ->
                Text(
                    e.title, fontSize = if (tall) 10.sp else 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = evText(e.color),
                    modifier = Modifier.padding(horizontal = 1.dp, vertical = 1.dp).fillMaxWidth()
                        .clip(rs(3)).background(Color(e.color or 0xFF000000.toInt())).padding(horizontal = 2.dp),
                )
            }
            if (tall && evs.size > limit) Text("+${evs.size - limit}", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 2.dp).fillMaxWidth())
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
private fun EventRow(e: Ev, onLong: () -> Unit = {}, modifier: Modifier = Modifier, actions: EvActions? = null, onClick: () -> Unit) {
    val ctx = LocalContext.current
    Box(modifier.fillMaxWidth().thingOuter()) {
    // TalkBack (picked look 16A): the whole row at once, with Bearbeiten, Verschieben and Löschen in the actions menu
    val row = rowLook(com.multiapp.data.RowArea.EVENTS)
    com.multiapp.ui.ThingSurface(false, min = row.min(56), modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLong).rowActions(
        "Bearbeiten" to actions?.let { a -> { CalendarRepo.load(ctx, e.id)?.let { a.edit(it) } ?: toast(ctx, "Termin nicht gefunden") } },
        "Verschieben …" to actions?.move?.let { m -> { m(e) } },
        "Löschen" to actions?.delete?.let { d -> { d(e) } },
    )) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = row.pad(12)), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(52.dp)) {
                if (e.allDay) Text("Ganzt.", style = MaterialTheme.typography.bodySmall)
                else {
                    Text(millisToTime(e.begin).de(), fontWeight = FontWeight.Medium)
                    if (!row.compact) Text(millisToTime(e.end).de(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Box(Modifier.width(4.dp).height(row.icon(36)).clip(rs(2)).background(Color(e.color or 0xFF000000.toInt())))
            Column(Modifier.padding(start = 12.dp)) {
                Text(e.title, style = row.title, fontWeight = FontWeight.Medium, maxLines = if (row.compact) 1 else 2, overflow = TextOverflow.Ellipsis)
                if (e.location.isNotBlank() && !row.compact) Text(e.location, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    }
}

/** A day without events under the month grid (picked look 8A): a small empty card with „+ Termin“. */
@Composable
private fun NoEventsDay(day: LocalDate, onNew: () -> Unit) =
    com.multiapp.ui.EmptyState(androidx.compose.material.icons.Icons.Rounded.EventAvailable, MaterialTheme.colorScheme.primary, "Keine Termine", day.deLong(),
        size = com.multiapp.ui.EmptySize.SECTION, action = "+ Termin", onAction = onNew)

/** What TalkBack offers on an event row (only for the app's own events, not for birthdays or subscriptions). */
private class EvActions(val edit: (CalendarRepo.Full) -> Unit, val move: (Ev) -> Unit, val delete: (Ev) -> Unit)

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
    return when (days) { 1 -> "Am Vortag um ${time.de()}"; 7 -> "1 Woche vorher um ${time.de()}"; else -> "${anz(days, "Tag")} vorher um ${time.de()}" }
}

val reminderChoices = listOf(null to "Keine", 0 to "Zur Startzeit", 5 to "5 Min. vorher", 10 to "10 Min. vorher",
    15 to "15 Min. vorher", 30 to "30 Min. vorher", 60 to "1 Std. vorher", 120 to "2 Std. vorher", 1440 to "1 Tag vorher", 10080 to "1 Woche vorher")

/** New event, event from another app/booking ([prefill]) or editing an existing one ([edit]). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun EventDialog(initial: LocalDate, prefill: EventDraft? = null, edit: CalendarRepo.Full? = null, onReminderSaved: () -> Unit = {},
                /** start from this event template (Kalender ⋮ › Termin aus Vorlage, picked together 16C) */
                tpl: com.multiapp.data.EventTpl? = null,
                onDismiss: (saved: Boolean) -> Unit) {
    val ctx = LocalContext.current
    val z = java.time.ZoneId.systemDefault()
    // times of an event with its own time zone are shown and edited in that zone (picked 4C)
    val ez0 = edit?.tz?.let { runCatching { java.time.ZoneId.of(it) }.getOrNull() } ?: z
    fun day(ms: Long, allDay: Boolean) = java.time.Instant.ofEpochMilli(ms).atZone(if (allDay) java.time.ZoneOffset.UTC else ez0).toLocalDate()
    fun time(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(ez0).toLocalTime()
    var tz by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(edit?.tz ?: prefill?.tz) }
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
    var rrule by remember { mutableStateOf(edit?.rrule ?: prefill?.rrule) }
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
    var ownRule by remember { mutableStateOf(false) }
    fun ruleZone(): java.time.ZoneId = tz?.let { runCatching { java.time.ZoneId.of(it) }.getOrNull() } ?: java.time.ZoneId.systemDefault()
    /** Takes [r] and lets the series start on the first of its own days (the end moves along). */
    fun useRule(r: com.multiapp.data.RepeatRule) {
        val d = com.multiapp.data.EvRules.firstOn(r, date)
        endDate = (if (endDate.isBefore(date)) date else endDate).plusDays(d.toEpochDay() - date.toEpochDay())
        date = d
        rrule = com.multiapp.data.EvRules.toRule(r, d, allDay, ruleZone())
    }
    if (ownRule) CustomRepeatDialog(rrule?.let { com.multiapp.data.EvRules.fromRule(it, date) }?.takeIf { rrule !in CalendarRepo.repeats.map { r -> r.first } }, date, event = true,
        onDismiss = { ownRule = false }) { ownRule = false; useRule(it) }
    // an event template: title, length, reminders, colour, repeat (picked together 16C)
    fun applyTpl(t: com.multiapp.data.EventTpl) {
        title = t.title
        if (t.location.isNotBlank()) location = t.location
        allDay = t.allDay
        if (!t.allDay) end = start.plusMinutes(t.minutes.toLong().coerceAtLeast(5))
        reminders = t.reminders; remTouched = true
        // a template „am 2. Dienstag“ starts on the next one
        rrule = t.rrule
        t.rrule?.takeIf { it.contains("BYDAY=") }?.let { com.multiapp.data.EvRules.fromRule(it, date, ruleZone()) }?.let { useRule(it) }
        colorIdx = t.color?.let { c -> colors.indexOfFirst { it.color == c } } ?: -1
    }
    LaunchedEffect(tpl) { if (tpl != null && edit == null) applyTpl(tpl) }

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
            // the end of a rule is written differently for all-day events; an untouched rule stays word for word
            val rule = if (edit != null && rrule == edit.rrule && allDay == edit.allDay) rrule
                else rrule?.let { s -> com.multiapp.data.EvRules.fromRule(s, date, ruleZone())?.let { com.multiapp.data.EvRules.toRule(it, date, allDay, ruleZone()) } ?: s }
            val L = com.multiapp.data.LocalCal.ID
            // moving an event between the offline calendar and an account calendar: create new, remove old
            val moved = edit != null && ((edit.calId == L) != (calId == L) || (calId != L && edit.calId != calId))
            var newId: Long? = null
            val err = CalendarRepo.insert(ctx, title.trim(), location.trim(), date, date.atTime(start), ed.atTime(end), allDay, notes.trim(), ed,
                calId = calId, reminders = reminders, rrule = rule, color = col?.takeIf { it.key == null }?.color, colorKey = col?.key,
                editId = if (moved) null else edit?.id, tz = if (allDay) null else tz, onId = { newId = it })
            val nid = newId
            if (err == null && nid != null) {
                // attachments follow an event that got a new id; files picked for a new event are copied now
                if (edit != null && nid != edit.id) Attachments.rekey(ctx, Attachments.eventKey(edit.id), Attachments.eventKey(nid))
                // links (Zusammenspiel 14A) follow too, with the new title
                if (edit != null) com.multiapp.data.Links.rekey(ctx, com.multiapp.data.Links.Kind.EVENT, edit.id.toString(), nid.toString(), title.trim().ifBlank { "Termin" })
                val att = pendingAtt
                if (att.isNotEmpty()) { val app = ctx.applicationContext; Thread { att.forEach { Attachments.add(app, Attachments.eventKey(nid), it) } }.start() }
                // Duplizieren: the copy gets the attachments of the original too
                prefill?.attFrom?.takeIf { edit == null }?.let { src -> val app = ctx.applicationContext; Thread { Attachments.copy(app, Attachments.eventKey(src), Attachments.eventKey(nid)) }.start() }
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
            // picked look 15A: slides in from the right like the other detail pages
            modifier = Modifier.fillMaxWidth().systemBarsPadding().imePadding().padding(horizontal = 14.dp, vertical = 16.dp).appear()) {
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
                    if (edit == null && prefill?.external != true) EventTemplateRow(canSave = title.isNotBlank(), current = {
                        val mins = if (allDay) 60 else java.time.Duration.between(date.atTime(start), (if (endDate.isBefore(date)) date else endDate).atTime(end)).toMinutes().toInt().coerceIn(5, 24 * 60)
                        com.multiapp.data.EventTpl(title.trim(), title.trim(), mins, allDay, reminders, colors.getOrNull(colorIdx)?.color, location.trim(), rrule)
                    }) { applyTpl(it) }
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
                            Text(if (rrule == "FREQ=MONTHLY") "Jeden Monat am ${date.dayOfMonth}." else repeatLabelOf(rrule, date) ?: "Nie",
                                Modifier.fillMaxWidth().clip(rs(8)).clickable { menu = "rep" }.padding(vertical = 10.dp))
                            DropdownMenu(menu == "rep", { menu = "" }) {
                                val dow = date.dayOfWeek.value
                                val n = com.multiapp.data.EvRules.nthOf(date)
                                CalendarRepo.repeats.forEach { (r, l) ->
                                    DropdownMenuItem(text = { Text(if (r == "FREQ=MONTHLY") "Jeden Monat am ${date.dayOfMonth}." else l) }, onClick = { rrule = r; menu = "" })
                                    // „am 1. Dienstag“, „am letzten Dienstag“ (picked 4B)
                                    if (r == "FREQ=MONTHLY") (listOfNotNull(n.takeIf { it < 5 }) + -1).forEach { k ->
                                        DropdownMenuItem(text = { Text("Jeden Monat am " + com.multiapp.data.EvRules.nthText(k, dow)) },
                                            onClick = { useRule(com.multiapp.data.RepeatRule(1, 'm', setOf(dow), nth = k)); menu = "" })
                                    }
                                }
                                DropdownMenuItem(text = { Text("Eigene Regel …") }, onClick = { menu = ""; ownRule = true })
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
                        // „Wie ein Wecker erinnern“ (features 13A): offline events in Multi-App, once saved
                        if (edit != null && edit.calId == com.multiapp.data.LocalCal.ID && reminders.isNotEmpty()) {
                            var ring by remember(edit.id) { mutableStateOf(com.multiapp.data.TaskMore.rings("event", edit.id)) }
                            Row(Modifier.fillMaxWidth().clip(rs(8)).clickable { ring = !ring; com.multiapp.data.TaskMore.setRing("event", edit.id, ring) }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text("Wie ein Wecker erinnern", Modifier.weight(1f))
                                Switch(ring, { ring = it; com.multiapp.data.TaskMore.setRing("event", edit.id, it) })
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
            com.multiapp.ui.DialogButtons(
                com.multiapp.ui.Act("Speichern", enabled = title.isNotBlank()) { askDiscard = false; save() },
                com.multiapp.ui.Act("Verwerfen") { askDiscard = false; onDismiss(false) },
                com.multiapp.ui.Act("Abbrechen") { askDiscard = false })
        },
    )
    when (pick) {
        "date" -> DatePick(date, { pick = "" }) { val shift = java.time.temporal.ChronoUnit.DAYS.between(date, endDate); 
            // a rule with weekdays follows the new day, unless the day is already one of its own
            val r = rrule?.let { s -> com.multiapp.data.EvRules.fromRule(s, date, ruleZone()) }
            if (r != null && (r.nth != null || it.dayOfWeek.value !in r.days)) rrule = com.multiapp.data.EvRules.moved(rrule, date, it)
            date = it; endDate = it.plusDays(maxOf(0, shift)) }
        "endDate" -> DatePick(endDate, { pick = "" }) { endDate = if (it.isBefore(date)) date else it }
        "start" -> TimePick(start, { pick = "" }) { start = it; if (endDate == date && !end.isAfter(it)) end = it.plusHours(1) }
        "end" -> TimePick(end, { pick = "" }) { end = it }
        "tz" -> TimeZonePick(tz, { pick = "" }) { tz = it; pick = "" }
    }
}


/** Drag state of an event in the day columns: which occurrence, length or position, and the distance so far. */
private data class EvDrag(val id: Long, val begin: Long, val resize: Boolean, val off: Offset = Offset.Zero)

/** Start of the week [d] is in, for week start [ws] (1 = Monday). */
private fun startOfWeekOf(d: LocalDate, ws: Int): LocalDate = d.minusDays(((d.dayOfWeek.value - ws + 7) % 7).toLong())

/** The colour [c] as small text on [bg]: made darker or lighter until it can be read (4.5 : 1). */
private fun readableOn(c: Int, bg: Color): Color {
    val b = bg.copy(alpha = 1f).toArgb()
    val light = com.multiapp.data.ColorMath.contrast(0xFF000000.toInt(), b) > 10
    return if (com.multiapp.data.ColorMath.contrast(c, b) >= 4.5) Color(c or 0xFF000000.toInt())
    else Color(com.multiapp.data.ColorMath.readableTone(c, if (light) .45f else .6f, b, darker = light))
}

/** Features 11A: one task in the all-day strip of Woche / 3 Tage / Tag. A tap opens it like an event (second check 19A). */
@Composable
private fun WeekTaskChip(t: com.multiapp.data.Task, onOpen: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Text((if (t.done) "✓ " else "○ ") + t.plainTitle.ifBlank { t.title }, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        color = if (t.done) cs.onSurfaceVariant else cs.onSecondaryContainer,
        textDecoration = if (t.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
        modifier = Modifier.padding(vertical = 1.dp).fillMaxWidth().clip(rs(3))
            .background(if (t.done) cs.surfaceContainerHigh else cs.secondaryContainer)
            .semantics { contentDescription = "Aufgabe ${t.title}, " + (if (t.done) "erledigt" else "offen") }
            .clickable(onClick = onOpen)
            .padding(horizontal = 2.dp))
}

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
                     /** features 11A: tap a task in the all-day strip */
                     onTask: (com.multiapp.data.Task) -> Unit = {},
                     onEvent: (Ev) -> Unit) {
    // hour height from the setting (Klein 40 / Normal 56 / Groß 72), pinch with two fingers changes it (picked 4C)
    var hourDp by remember { mutableStateOf(Store.prefs.hourH.toFloat()) }
    val hourH = hourDp.dp
    // sideways (picked 12B): when each day column is wide enough, the week shows the full blocks (title, time, place) like 3 Tage
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    val wide = days.size <= 3 || (conf.screenWidthDp - 34) / days.size >= 110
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
                    Box(Modifier.size(minOf(28.dp * com.multiapp.ui.textGrow(), 44.dp)).clip(CircleShape).then(if (today) Modifier.background(cs.primary) else Modifier), contentAlignment = Alignment.Center) {
                        Text("${d.dayOfMonth}", fontSize = 13.sp, color = if (today) cs.onPrimary else if (hol[d].orEmpty().any { it.dayOff }) cs.error else cs.onSurface, fontWeight = if (d == selected) FontWeight.Bold else FontWeight.Normal)
                    }
                    // Tag view: the weather of the day (long-run 18B)
                    if (days.size == 1) { WeatherWatch(); DayWeather(d) }
                }
            }
        }
        val allDay = events.filter { it.allDay }
        // „+2“: the whole day in a sheet
        var full by remember { mutableStateOf<LocalDate?>(null) }
        full?.let { d ->
            val rows = hol[d].orEmpty().map { h -> com.multiapp.ui.Choice<() -> Unit>({}, h.name, Icons.Rounded.Celebration) } +
                allDay.filter { it.on(d) }.map { e -> com.multiapp.ui.Choice<() -> Unit>({ onEvent(e) }, e.title, Icons.Rounded.Event) } +
                Store.tasks.filter { it.dueDate == d }.map { t -> com.multiapp.ui.Choice<() -> Unit>({ onTask(t) }, (if (t.done) "✓ " else "") + t.plainTitle, Icons.Rounded.TaskAlt) }
            com.multiapp.ui.ChoiceSheet(d.deLong(), rows, null, onDismiss = { full = null }) { it() }
        }
        // features 11A: tasks due on each day as small rows in the all-day strip (open ones first)
        val dayTasks = days.associateWith { d -> Store.tasks.filter { it.dueDate == d }.sortedBy { it.done } }
        if (allDay.isNotEmpty() || days.any { hol[it] != null } || dayTasks.values.any { it.isNotEmpty() }) Row(Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 4.dp)) {
            Spacer(Modifier.width(gutter))
            days.forEach { d ->
                Column(Modifier.weight(1f).padding(horizontal = 1.dp)) {
                    // everything (default) or three and „+2“ (second check 13)
                    val all = Store.prefs.allDayAll
                    val hols = hol[d].orEmpty()
                    val maxH = if (all) hols.size else 2
                    hols.take(maxH).forEach { hd ->
                        Text(hd.name, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium,
                            color = readableOn(Holidays.KIND_COLORS[hd.kind] ?: 0xFF888888.toInt(), cs.background), modifier = Modifier.fillMaxWidth().clickable { onDay(d) })
                    }
                    val evs = allDay.filter { it.on(d) }
                    val maxE = if (all) evs.size else 3
                    evs.take(maxE).forEach { e ->
                        Text(e.title, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = evText(e.color),
                            modifier = Modifier.padding(vertical = 1.dp).fillMaxWidth().clip(rs(3))
                                .background(Color(e.color or 0xFF000000.toInt())).combinedClickable(onClick = { onEvent(e) }, onLongClick = { onEventLong(e) }).padding(horizontal = 2.dp))
                    }
                    val ts = dayTasks[d].orEmpty()
                    val maxT = if (all) ts.size else if (days.size == 1) 6 else 3
                    ts.take(maxT).forEach { t -> WeekTaskChip(t, onOpen = { onTask(t) }) }
                    val more = (hols.size - maxH).coerceAtLeast(0) + (evs.size - maxE).coerceAtLeast(0) + (ts.size - maxT).coerceAtLeast(0)
                    if (more > 0) Text("+$more", fontSize = 11.sp, color = cs.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().clickable { full = d }.padding(horizontal = 2.dp))
                }
            }
        }
        val scroll = rememberScrollState()
        val density = androidx.compose.ui.platform.LocalDensity.current
        LaunchedEffect(days.first(), days.size) { scroll.scrollTo(with(density) { (hourH * 7).roundToPx() }) }
        val hourHpx = with(density) { hourH.toPx() }
        val edgePx = with(density) { 14.dp.toPx() }
        Row(Modifier.fillMaxWidth().weight(1f)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var zoomed = false
                    do {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        if (ev.changes.count { it.pressed } >= 2) {
                            val z = ev.calculateZoom()
                            if (z != 1f) { hourDp = (hourDp * z).coerceIn(32f, 96f); zoomed = true; ev.changes.forEach { it.consume() } }
                        }
                    } while (ev.changes.any { it.pressed })
                    if (zoomed) {
                        val v = kotlin.math.round(hourDp).toInt()
                        if (v != Store.prefs.hourH) setPrefs(Store.prefs.copy(hourH = v))
                    }
                }
            }
            .verticalScroll(scroll).padding(end = 4.dp)) {
            Column(Modifier.width(gutter)) {
                (0..23).forEach { h ->
                    Text(if (h == 0) "" else "%02d".format(h), Modifier.height(hourH).padding(end = 4.dp).fillMaxWidth(), textAlign = TextAlign.End,
                        style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
            }
            days.forEach { d ->
                val dragHere = drag?.let { g -> events.any { it.id == g.id && it.begin == g.begin && !it.allDay && it.startDate == d } } == true
                val isToday = d == LocalDate.now()
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).height(hourH * 24).zIndex(if (dragHere) 1f else 0f)
                    .then(if (isToday && days.size > 1) Modifier.background(cs.primary.copy(alpha = .04f)) else Modifier)) {
                    val colW = maxWidth
                    val colWpx = with(density) { colW.toPx() }
                    // long-press an hour = new event starting then
                    Column { (0..23).forEach { hr -> Box(Modifier.fillMaxWidth().height(hourH)
                        // thin hour lines only, no boxes (picked 4C)
                        .drawBehind { drawLine(cs.outlineVariant.copy(alpha = .4f), androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(size.width, 0f), 1.dp.toPx()) }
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
                        // what fits: title, then "09:00 – 10:30 · Ort" (Tag, 3 Tage) or the start time above the title (Woche)
                        val fg = evText(e.color)
                        val timeTxt = millisToTime(e.begin).de() + " – " + millisToTime(e.end).de() + if (e.location.isNotBlank()) " · " + e.location else ""
                        Box(Modifier.offset(x = colW / n * lane, y = hourH * s).width(colW / n).height(blockH)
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
                                .padding(1.dp).clip(rs(if (wide) 8 else 6)).background(Color(e.color or 0xFF000000.toInt()))
                                .then(if (g != null) Modifier.border(1.5.dp, MaterialTheme.colorScheme.onSurface, rs(if (wide) 8 else 6)) else Modifier)) {
                            Row(Modifier.fillMaxSize()) {
                                if (wide) Box(Modifier.width(3.dp).fillMaxHeight().background(androidx.compose.ui.graphics.lerp(Color(e.color or 0xFF000000.toInt()), Color.Black, .35f)))
                                Column(Modifier.weight(1f).padding(horizontal = if (wide) 6.dp else 2.dp, vertical = if (wide) 4.dp else 2.dp)) {
                                    if (!wide && blockH >= 36.dp) Text(millisToTime(e.begin).de(), fontSize = 10.sp, lineHeight = 11.sp, color = fg.copy(alpha = .85f), maxLines = 1)
                                    val titleLines = if (wide) (((blockH - 8.dp - (if (blockH >= 40.dp) 14.dp else 0.dp)) / with(density) { 16.sp.toDp() }).toInt()).coerceAtLeast(1) else lines
                                    Text(e.title, fontSize = if (wide) 14.sp else 11.5.sp, lineHeight = if (wide) 16.sp else 13.5.sp, color = fg,
                                        fontWeight = if (wide) FontWeight.Medium else FontWeight.Normal, maxLines = titleLines, overflow = TextOverflow.Ellipsis)
                                    if (wide && blockH >= 40.dp) Text(timeTxt, fontSize = 12.sp, lineHeight = 14.sp, color = fg.copy(alpha = .85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    if (d == LocalDate.now()) {
                        val nowH = hourOf(System.currentTimeMillis())
                        Box(Modifier.offset(y = hourH * nowH - 1.dp).fillMaxWidth().height(2.dp).background(cs.error))
                        Box(Modifier.offset(x = (-4).dp, y = hourH * nowH - 4.dp).size(8.dp).clip(CircleShape).background(cs.error))
                    }
                }
            }
        }
    }
}

/** Upcoming events and due tasks grouped by day. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AgendaView(from: LocalDate, events: List<Ev>, hol: Map<LocalDate, List<Holiday>>, nav: Nav, onEventLong: (Ev) -> Unit = {},
                       onNew: (() -> Unit)? = null, actions: EvActions? = null, onEvent: (Ev) -> Unit) {
    val days = (0 until 90).map { from.plusDays(it.toLong()) }
    val rows = days.mapNotNull { d ->
        val evs = events.filter { it.on(d) }
        val ts = Store.tasks.filter { it.dueDate == d && !it.done }
        if (evs.isEmpty() && ts.isEmpty() && hol[d].isNullOrEmpty()) null else Triple(d, evs, ts)
    }
    if (rows.isEmpty()) {
        com.multiapp.ui.EmptyState(androidx.compose.material.icons.Icons.Rounded.EventAvailable, MaterialTheme.colorScheme.primary, "Keine Termine", "In den nächsten 90 Tagen ist nichts geplant.",
            action = "+ Termin", onAction = onNew)
        return
    }
    WeatherWatch()
    PinchRows(com.multiapp.data.RowArea.EVENTS, Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize()) {
        rows.forEach { (d, evs, ts) ->
            item(key = "h$d") {
                val today = d == LocalDate.now()
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text((if (today) "Heute · " else if (d == LocalDate.now().plusDays(1)) "Morgen · " else "") + d.format(dayHeadFmt), Modifier.weight(1f),
                        color = if (today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                    DayWeather(d)
                }
            }
            items(hol[d].orEmpty(), key = { "h${it.key}-$d" }) { HolidayRow(it) }
            // picked look 15A: event rows glide into place in the Liste view
            items(evs, key = { "e${it.id}-${it.begin}-$d" }) { e -> EventRow(e, onLong = { onEventLong(e) }, modifier = Modifier.listMove(this), actions = actions.takeIf { e.id >= 0 }) { onEvent(e) } }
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
                com.multiapp.ui.copyText(ctx, place, "Adresse", msg = "Adresse kopiert")
            }, label = { Text("Kopieren") }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp)) })
        }
    }
}


/** Text on an event colour: dark on light colours (yellow, light green), white on dark ones. */
internal fun evText(argb: Int): Color {
    val c = Color(argb or 0xFF000000.toInt())
    return if (c.luminance() > 0.5f) Color(0xFF1A1B21) else Color.White
}
