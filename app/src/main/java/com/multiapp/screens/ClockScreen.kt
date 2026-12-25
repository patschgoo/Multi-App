@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.multiapp.screens

import com.multiapp.ui.lazyDrag
import com.multiapp.ui.rowColor
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.foundation.layout.wrapContentWidth
import com.multiapp.ui.listMove
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.MoveDown
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.Alarm
import com.multiapp.data.Cities
import com.multiapp.data.Clock
import com.multiapp.data.ClockAlarms
import com.multiapp.data.ClockTimer
import com.multiapp.data.Place
import com.multiapp.data.SleepSound
import com.multiapp.ui.DatePick
import com.multiapp.ui.EmptyState
import com.multiapp.ui.Mod
import com.multiapp.ui.ModuleTopBar
import com.multiapp.ui.Nav
import com.multiapp.ui.TimePick
import com.multiapp.ui.rememberNotificationAsk
import com.multiapp.ui.rs
import com.multiapp.ui.tint
import com.multiapp.ui.toast
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DOW = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
private val fDay = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMANY)
private val fShortDay = DateTimeFormatter.ofPattern("EE", Locale.GERMANY)

/** Live clock: ticks every [ms] milliseconds while shown. */
@Composable
private fun rememberNow(ms: Long): Long {
    return com.multiapp.ui.rememberTicker(ms)
}

/** Like [rememberNow], in [Clock.mono] time (timers, stopwatch: no jumps when the phone's clock changes). */
@Composable
private fun rememberMono(ms: Long): Long {
    val t = com.multiapp.ui.rememberTicker(ms)
    return remember(t) { Clock.mono() }
}

@Composable
fun ClockScreen(nav: Nav) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { Clock.load(ctx) }
    // Opens on the first tab, or on the one used last when "Letzten Tab merken" is on
    var tab by remember { mutableIntStateOf(com.multiapp.data.Store.prefs.let { if (it.lastTabs) it.clockTab else 0 }) }
    var viewSheet by remember { mutableStateOf(false) }
    if (viewSheet) ViewSheet({ viewSheet = false }, "Auch mit zwei Fingern: zusammen für zwei pro Reihe, auseinander für eine.") {
        Label("Orte pro Reihe")
        ChoiceRow(listOf("1", "2"), if (com.multiapp.data.Store.prefs.views.worldTwo) 1 else 0) { n -> setViews { copy(worldTwo = n == 1) } }
    }
    LaunchedEffect(tab) { val p = com.multiapp.data.Store.prefs; if (p.lastTabs && p.clockTab != tab) setPrefs(p.copy(clockTab = tab)) }
    var newAlarm by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Alarm?>(null) }
    var newTimer by remember { mutableStateOf(false) }
    var addPlace by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var night by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var reliable by remember { mutableStateOf(false) }
    // alarms out of screenshots, any plan, or another clock app
    val pictures = rememberAlarmPictures()
    var readOther by remember { mutableStateOf(false) }
    var firstAsk by remember { mutableStateOf(false) }
    val askNotif = rememberNotificationAsk()
    val color = Mod.UHR.tint()
    // long-press on a Wecker selects (as in every list): Ein/Aus and Löschen with „Rückgängig“ (picked 15A)
    var alarmSel by remember { mutableStateOf(setOf<Long>()) }
    LaunchedEffect(tab) { if (tab != 0) alarmSel = emptySet() }
    androidx.activity.compose.BackHandler(alarmSel.isNotEmpty()) { alarmSel = emptySet() }
    val pickedAlarms = Clock.alarms.filter { it.id in alarmSel }

    LaunchedEffect(nav.pending) {
        val a = nav.takeFor(Mod.UHR) ?: return@LaunchedEffect
        when {
            a.startsWith("tab:") -> tab = a.removePrefix("tab:").toIntOrNull()?.coerceIn(0, 5) ?: 0
            a == "newalarm" -> { tab = 0; newAlarm = true }
            a == "newtimer" -> { tab = 2; newTimer = true }
            // app-icon shortcut „Timer“ (Zusammenspiel 10A): the length used last starts right away
            a == "lasttimer" -> { tab = 2; val ms = ClockAlarms.startLastTimer(ctx); toast(ctx, "Timer ${Clock.fmtDuration(ms)} läuft") }
            a.startsWith("alarm:") -> { tab = 0; edit = Clock.alarm(a.removePrefix("alarm:").toLongOrNull() ?: 0) }
        }
    }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(Clock.exportText().toByteArray()) } ?: error("x")
        }.onSuccess { toast(ctx, "${Clock.alarms.size} Wecker gespeichert") }.onFailure { toast(ctx, "Konnte nicht speichern") }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            val text = ctx.contentResolver.openInputStream(uri)?.use { s -> String(s.readNBytesCompat(1_000_000)) } ?: error("x")
            val add = Clock.parseImport(text)
            add.forEach { Clock.upsert(ctx, it) }
            add.size
        }.onSuccess { n -> toast(ctx, if (n == 0) "Keine neuen Wecker in der Datei" else "$n Wecker übernommen") }
            .onFailure { toast(ctx, "Diese Datei enthält keine Wecker") }
    }

    Scaffold(
        bottomBar = {
            if (alarmSel.isNotEmpty()) {
                val allOn = pickedAlarms.isNotEmpty() && pickedAlarms.all { it.on }
                com.multiapp.ui.SelBar(listOf(
                    com.multiapp.ui.SelAction(if (allOn) Icons.Rounded.AlarmOff else Icons.Rounded.Alarm, if (allOn) "Ausschalten" else "Einschalten", key = "onoff") {
                        pickedAlarms.forEach { a -> Clock.upsert(ctx, a.copy(on = !allOn, snoozeUntil = null, skip = null,
                            date = if (!allOn && a.date != null && a.date < LocalDate.now().toEpochDay()) null else a.date)) }
                        alarmSel = emptySet()
                    },
                    com.multiapp.ui.SelAction(Icons.Rounded.Edit, "Bearbeiten", enabled = pickedAlarms.size == 1, key = "edit") {
                        edit = pickedAlarms.firstOrNull(); alarmSel = emptySet()
                    },
                ), title = pickedAlarms.singleOrNull()?.let { it.label.ifBlank { it.time } } ?: "${pickedAlarms.size} Wecker", kind = "alarms")
            }
        },
        topBar = {
            if (alarmSel.isNotEmpty()) com.multiapp.ui.SelTopBar(alarmSel.size, onClose = { alarmSel = emptySet() },
                onSelectAll = { alarmSel = Clock.alarms.map { it.id }.toSet() },
                onDelete = {
                    val gone = pickedAlarms; alarmSel = emptySet()
                    gone.forEach { Clock.delete(ctx, it) }
                    com.multiapp.ui.Undo.show(if (gone.size == 1) "Wecker gelöscht" else "${gone.size} Wecker gelöscht") {
                        gone.forEach { Clock.upsert(ctx, it) }
                    }
                },
                onInvert = { alarmSel = Clock.alarms.map { it.id }.toSet() - alarmSel },
            ) else
            ModuleTopBar("Uhr", nav) {
                IconButton(onClick = { night = true }) { Icon(Icons.Rounded.NightsStay, "Nachtuhr") }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                    DropdownMenu(menu, { menu = false }) {
                        if (tab == 1) com.multiapp.ui.MenuLine("Ansicht …", Icons.Rounded.GridView) { menu = false; viewSheet = true }
                        DropdownMenuItem({ Text("Wecker exportieren") }, leadingIcon = { Icon(Icons.Rounded.Upload, null) }, onClick = {
                            menu = false; export.launch("Multi-App-Wecker-${LocalDate.now()}.json")
                        })
                        DropdownMenuItem({ Text("Wecker importieren") }, leadingIcon = { Icon(Icons.Rounded.Download, null) }, onClick = {
                            menu = false; import.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
                        })
                        DropdownMenuItem({ Text("Wecker aus Bildern …") }, leadingIcon = { Icon(Icons.Rounded.AddPhotoAlternate, null) }, onClick = { menu = false; pictures() })
                        DropdownMenuItem({ Text("Aus anderer Uhr-App …") }, leadingIcon = { Icon(Icons.Rounded.MoveDown, null) }, onClick = { menu = false; readOther = true })
                        DropdownMenuItem({ Text("Umzug von alten Apps") }, leadingIcon = { Icon(Icons.Rounded.MoveDown, null) }, onClick = { menu = false; com.multiapp.data.Switching.start(ctx) })
                        DropdownMenuItem({ Text("Wecker zuverlässig?") }, leadingIcon = { Icon(Icons.Rounded.Alarm, null) }, onClick = { menu = false; reliable = true })
                        DropdownMenuItem({ Text("Uhr-Einstellungen") }, leadingIcon = { Icon(Icons.Rounded.Settings, null) }, onClick = { menu = false; settings = true })
                        DropdownMenuItem({ Text("Hilfe zur Uhr") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.HelpOutline, null) }, onClick = {
                            menu = false; com.multiapp.data.Help.open("uhr")
                        })
                    }
                }
            }
        },
        floatingActionButton = {
            when (tab) {
                0 -> com.multiapp.ui.AddFab("Wecker", { askNotif(); newAlarm = true })
                1 -> com.multiapp.ui.AddFab("Ort", { addPlace = true })
                2 -> if (Clock.timers.isNotEmpty()) com.multiapp.ui.AddFab("Timer", { newTimer = true })
            }
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            // picked look 11A: with large text all six names shrink together until they fit (like Musik), never cut
            com.multiapp.ui.FitTabs(listOf("Wecker", "Weltuhr", "Timer", "Stoppuhr", "Schlaf", "Fokus"), tab, icons = listOf(Icons.Rounded.Alarm,
                Icons.Rounded.Language, Icons.Rounded.Timer, Icons.Rounded.Flag, Icons.Rounded.Bedtime, Icons.Rounded.CenterFocusStrong)) { tab = it }
            when (tab) {
                0 -> AlarmsTab(color, alarmSel, onToggle = { id -> alarmSel = if (id in alarmSel) alarmSel - id else alarmSel + id }, onEdit = { edit = it },
                    onNew = { askNotif(); newAlarm = true })
                1 -> WorldTab(color, onAdd = { addPlace = true },
                    onEvent = { d -> com.multiapp.data.EventDraft.pending = d; nav.jump(Mod.KALENDER, "draft") })
                2 -> TimersTab(color, onAsk = askNotif)
                3 -> StopwatchTab(color, onAsk = askNotif)
                4 -> BedTab(color, onAsk = askNotif)
                // features 12B
                else -> FocusTab(color, onAsk = askNotif)
            }
        }
    }

    if (newAlarm) {
        val n = LocalTime.now().plusHours(1)
        TimePick(LocalTime.of(n.hour, 0), onDismiss = { newAlarm = false }) { t ->
            val a = Alarm(Clock.newId(), t.hour, t.minute)
            Clock.upsert(ctx, a)
            Clock.nextMillis(a)?.let { toast(ctx, "Wecker klingelt " + Clock.inText(it - System.currentTimeMillis())) }
            // once, when something Android-side could keep it from ringing (picked 9C)
            if (AlarmCheck.shouldAsk(ctx)) firstAsk = true
        }
    }
    if (readOther) AlarmReadIntro(onPictures = pictures) { readOther = false }
    AlarmImportHost { tab = 0; askNotif(); if (AlarmCheck.shouldAsk(ctx)) firstAsk = true }
    if (reliable) AlarmReliabilityDialog { reliable = false }
    if (firstAsk) FirstAlarmAsk { firstAsk = false }
    edit?.let { a -> AlarmSheet(a, color) { edit = null } }
    if (newTimer) NewTimerSheet(color, onAsk = askNotif) { newTimer = false }
    if (addPlace) PlacePicker("Ort hinzufügen", onDismiss = { addPlace = false }) { p ->
        if (Clock.places.none { it.zone == p.zone && it.name == p.name }) { Clock.places += p; Clock.save(ctx) }
    }
    if (settings) ClockSettings { settings = false }
    if (night) NightClock { night = false }
}

private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (true) {
        val n = read(buf); if (n < 0) break
        out.write(buf, 0, n)
        if (out.size() > max) throw IllegalStateException("zu groß")
    }
    return out.toByteArray()
}

// ============================================================ Wecker

@Composable
private fun AlarmsTab(color: Color, selected: Set<Long>, onToggle: (Long) -> Unit, onEdit: (Alarm) -> Unit, onNew: () -> Unit = {}) {
    val ctx = LocalContext.current
    val now = rememberNow(30_000)
    val sorted = Clock.alarms.sortedWith(compareBy({ it.hour }, { it.minute }))
    // Listen-Stil: cards with gaps, or flat full-width rows with thin lines (Einstellungen › Aussehen)
    val cards = com.multiapp.ui.listCards()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = if (cards) 14.dp else 0.dp, end = if (cards) 14.dp else 0.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(if (cards) 10.dp else 0.dp)) {
        item { Box(Modifier.padding(horizontal = if (cards) 0.dp else 14.dp)) { PermissionHints() } }
        val look = com.multiapp.data.Store.prefs.alarmView
        val up = Clock.upcoming(LocalDateTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.systemDefault()))
        if (up != null && look == 1) item(key = "next") {
            // picked screens 8A: the next alarm as a tonal card with the time left
            val ms = up.second.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            Surface(shape = rs(16), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth().padding(horizontal = if (cards) 0.dp else 14.dp)) {
                Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.NotificationsActive, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    Text(up.second.format(fShortDay) + ". " + up.second.toLocalTime().toString().take(5) + " · " + Clock.inText(ms - now),
                        Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
        } else if (up != null) item {
            val ms = up.second.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            Text("Nächster Wecker: " + up.second.format(fShortDay) + ". " + up.second.toLocalTime().toString().take(5) + " · " + Clock.inText(ms - now),
                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = if (cards) 4.dp else 18.dp, vertical = if (cards) 0.dp else 6.dp))
        }
        if (sorted.isEmpty()) item {
            EmptyState(Icons.Rounded.Alarm, color, "Keine Wecker", "Stell deinen ersten Wecker. Er klingelt auch im Lautlos-Modus.", action = "+ Wecker", onAction = onNew)
        }
        if (look == 3) items(sorted.chunked(2), key = { it.first().id }) { pair ->
            // picked screens 8C: two per row, days as small dots
            Row(Modifier.fillMaxWidth().padding(horizontal = if (cards) 0.dp else 14.dp, vertical = if (cards) 0.dp else 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { a -> AlarmTile(a, color, a.id in selected, selected.isNotEmpty(), onToggle, onEdit, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        } else items(sorted, key = { it.id }) { a ->
            if (look == 1 || look == 2) {
                Box(Modifier.listMove(this)) {
                    AlarmRowLook(a, look, color, a.id in selected, selected.isNotEmpty(), cards, onToggle, onEdit)
                }
            } else {
            val next = Clock.next(a)
            val (time, shift) = Clock.shown(a)
            val on = a.id in selected
            Box(Modifier.listMove(this)) {
            com.multiapp.ui.ThingSurface(on, color = if (on) MaterialTheme.colorScheme.secondaryContainer else if (cards) MaterialTheme.colorScheme.surfaceContainerLow else androidx.compose.ui.graphics.Color.Transparent,
                modifier = Modifier.combinedClickable(onLongClick = { onToggle(a.id) }) { if (selected.isNotEmpty()) onToggle(a.id) else onEdit(a) }) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(time, fontSize = 44.sp, fontWeight = FontWeight.Light,
                            color = if (a.on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .6f))
                        val sub = buildList {
                            if (a.label.isNotBlank()) add(a.label)
                            shift?.let { add(it) }
                            add(Clock.daysLabel(a))
                            if (a.noHolidays) add("nicht an Feiertagen")
                            if (a.noVacation) add("nicht im Urlaub")
                        }.joinToString(" · ")
                        Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (a.on && a.snoozeUntil != null && a.snoozeUntil > System.currentTimeMillis())
                            Text("Schlummert bis " + Instant.ofEpochMilli(a.snoozeUntil).atZone(ZoneId.systemDefault()).toLocalTime().toString().take(5),
                                style = MaterialTheme.typography.bodySmall, color = color)
                        else if (a.on && next != null && a.skip != null)
                            Text("Übersprungen am " + LocalDate.ofEpochDay(a.skip).format(DateTimeFormatter.ofPattern("EE d.M.", Locale.GERMANY)),
                                style = MaterialTheme.typography.bodySmall, color = color)
                        TwoWeeks(a, color)
                    }
                    if (selected.isNotEmpty()) com.multiapp.ui.SelCircle(on, Modifier.padding(start = 10.dp))
                    else Switch(a.on, onCheckedChange = { on ->
                        val upd = a.copy(on = on, snoozeUntil = null, skip = null, date = if (on && a.date != null && a.date < LocalDate.now().toEpochDay()) null else a.date)
                        Clock.upsert(ctx, upd)
                        if (on) Clock.nextMillis(upd)?.let { toast(ctx, "Wecker klingelt " + Clock.inText(it - System.currentTimeMillis())) }
                    })
                }
            }
            }
            }
        }
    }
}

/** Switching an alarm on or off, as the card's switch does. */
private fun setAlarmOn(ctx: android.content.Context, a: Alarm, on: Boolean) {
    val upd = a.copy(on = on, snoozeUntil = null, skip = null, date = if (on && a.date != null && a.date < LocalDate.now().toEpochDay()) null else a.date)
    Clock.upsert(ctx, upd)
    if (on) Clock.nextMillis(upd)?.let { toast(ctx, "Wecker klingelt " + Clock.inText(it - System.currentTimeMillis())) }
}

private val DAY_LETTERS = listOf("M", "D", "M", "D", "F", "S", "S")

/** Wecker-Ansicht 1 (weekday circles you can tap) and 2 (compact 64 dp rows). */
@Composable
private fun AlarmRowLook(a: Alarm, look: Int, color: Color, on: Boolean, selecting: Boolean, cards: Boolean,
                         onToggle: (Long) -> Unit, onEdit: (Alarm) -> Unit) {
    val ctx = LocalContext.current
    val (time, shift) = Clock.shown(a)
    com.multiapp.ui.ThingSurface(on, color = if (on) MaterialTheme.colorScheme.secondaryContainer else if (cards) MaterialTheme.colorScheme.surfaceContainerLow else Color.Transparent,
        modifier = Modifier.alpha(if (a.on || on) 1f else 0.55f)
            .combinedClickable(onLongClick = { onToggle(a.id) }) { if (selecting) onToggle(a.id) else onEdit(a) }) {
        if (look == 2) Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(time, Modifier.width(86.dp), fontSize = 28.sp, fontWeight = FontWeight.Light)
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                if (a.label.isNotBlank()) Text(a.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(shift, shortDays(a)).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            if (selecting) com.multiapp.ui.SelCircle(on, Modifier.padding(start = 10.dp)) else Switch(a.on, { setAlarmOn(ctx, a, it) })
        } else Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(time, fontSize = 40.sp, fontWeight = FontWeight.Light)
                Text(a.label, Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (selecting) com.multiapp.ui.SelCircle(on, Modifier.padding(start = 10.dp)) else Switch(a.on, { setAlarmOn(ctx, a, it) })
            }
            val other = a.repeat != com.multiapp.data.AlarmRepeat.WEEKDAYS
            if (a.date != null || other || a.noHolidays || a.noVacation) Text(buildList {
                shift?.let { add(it) }
                if (a.date != null || other) add(Clock.daysLabel(a))
                if (a.noHolidays) add("nicht an Feiertagen")
                if (a.noVacation) add("nicht im Urlaub")
            }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TwoWeeks(a, color)
            if (a.date == null && (!other || a.repeat == com.multiapp.data.AlarmRepeat.WEEKS)) Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                DAY_LETTERS.forEachIndexed { i, l ->
                    val d = i + 1
                    val act = d in a.days
                    Box(Modifier.size(28.dp).clip(CircleShape)
                        .background(if (act) color else Color.Transparent)
                        .border(if (act) 0.dp else 1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .clickable(enabled = !selecting) {
                            // tap a day to switch it directly (picked screens 8A)
                            val days = if (act) a.days - d else a.days + d
                            Clock.upsert(ctx, a.copy(days = days, skip = null, snoozeUntil = null))
                        }
                        .semantics { contentDescription = DOW_LONG[i] + if (act) ", an" else ", aus" },
                        contentAlignment = Alignment.Center) {
                        Text(l, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium,
                            color = if (act) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private val DOW_LONG = listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")

/** „Mo–Fr“, „Sa, So“, „Täglich“ … for the compact looks. */
private fun shortDays(a: Alarm): String {
    val n = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
    val d = a.days.sorted()
    return when {
        a.date != null || d.isEmpty() || a.repeat != com.multiapp.data.AlarmRepeat.WEEKDAYS -> Clock.daysLabel(a)
        d.size == 7 -> "Täglich"
        d.size >= 3 && d.last() - d.first() == d.size - 1 -> n[d.first() - 1] + "–" + n[d.last() - 1]
        else -> d.joinToString(", ") { n[it - 1] }
    }
}

/** „Zwei-Wochen-Streifen“ (second check 24B): the next 14 days of an alarm with a pattern, coloured when it rings. */
@Composable
private fun TwoWeeks(a: Alarm, color: Color) {
    if (!com.multiapp.data.Store.prefs.alarmStrip || a.repeat == com.multiapp.data.AlarmRepeat.WEEKDAYS) return
    val today = LocalDate.now()
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(14) { k ->
            val d = today.plusDays(k.toLong())
            val at = a.ringTime(d)
            val c = if (at != null) color else MaterialTheme.colorScheme.surfaceContainerHighest
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = DOW_LONG[d.dayOfWeek.value - 1] + if (at != null) ", $at" else ", klingelt nicht" },
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(20.dp).clip(rs(5)).background(c), contentAlignment = Alignment.Center) {
                    Text(DAY_LETTERS[d.dayOfWeek.value - 1], fontSize = 10.sp, color = if (at != null) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // the time only where it changes, so it stays readable
                val before = if (k == 0) null else a.ringTime(d.minusDays(1))
                Box(Modifier.height(14.dp).wrapContentWidth(Alignment.Start, unbounded = true)) {
                    if (at != null && at != before) Text(at.toString().take(5), fontSize = 9.sp, maxLines = 1, softWrap = false, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Wecker-Ansicht 3: two per row, days as small dots. */
@Composable
private fun AlarmTile(a: Alarm, color: Color, on: Boolean, selecting: Boolean, onToggle: (Long) -> Unit, onEdit: (Alarm) -> Unit, modifier: Modifier) {
    val ctx = LocalContext.current
    Surface(shape = rs(20), color = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.height(110.dp).alpha(if (a.on || on) 1f else 0.55f).clip(rs(20))
            .combinedClickable(onLongClick = { onToggle(a.id) }) { if (selecting) onToggle(a.id) else onEdit(a) }) {
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
            val (time, shift) = Clock.shown(a)
            Text(time, fontSize = 32.sp, fontWeight = FontWeight.Light, maxLines = 1)
            Text(listOfNotNull(a.label.ifBlank { null }, shift ?: shortDays(a).takeIf { a.label.isBlank() || a.repeat != com.multiapp.data.AlarmRepeat.WEEKDAYS }).joinToString(" · "), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    // a pattern: the next seven days instead of weekdays
                    (1..7).forEach { d -> Box(Modifier.size(6.dp).clip(CircleShape).background(if (if (a.repeat == com.multiapp.data.AlarmRepeat.WEEKDAYS) d in a.days else a.ringTime(LocalDate.now().plusDays(d - 1L)) != null) color else MaterialTheme.colorScheme.outlineVariant)) }
                }
                if (selecting) com.multiapp.ui.SelCircle(on) else Switch(a.on, { setAlarmOn(ctx, a, it) }, Modifier.height(28.dp))
            }
        }
    }
}

/** Warnings when Android would keep an alarm from showing. */
@Composable
private fun PermissionHints() {
    val ctx = LocalContext.current
    val notif = com.multiapp.ui.notificationsAllowed(ctx)
    val full = Build.VERSION.SDK_INT < 34 || ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
    if (notif && full) return
    Card(shape = rs(16), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (!notif) "Benachrichtigungen sind aus" else "Wecker-Vollbild ist nicht erlaubt", fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onErrorContainer)
                Text(if (!notif) "Ohne sie kann der Wecker nicht angezeigt werden." else "Der Wecker klingelt, erscheint aber nur als Benachrichtigung statt über dem Sperrbildschirm.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
            }
            TextButton(onClick = {
                if (!notif) com.multiapp.ui.openNotificationSettings(ctx)
                else runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${ctx.packageName}"))) }
            }) { Text("Erlauben") }
        }
    }
}

/** Name of a sound for the editor. */
private fun soundName(ctx: Context, uri: String?): String = when {
    uri == null -> "Standard-Weckton"
    uri == "" -> "Lautlos"
    else -> runCatching { RingtoneManager.getRingtone(ctx, Uri.parse(uri))?.getTitle(ctx) }.getOrNull()
        ?: runCatching { androidx.documentfile.provider.DocumentFile.fromSingleUri(ctx, Uri.parse(uri))?.name }.getOrNull() ?: "Eigener Ton"
}

/** Picks a sound: the phone's tones, an own audio file or silent. Returns null = standard, "" = silent. */
@Composable
private fun rememberSoundPicker(current: () -> String?, onPick: (String?) -> Unit): Pair<() -> Unit, () -> Unit> {
    val ctx = LocalContext.current
    val tones = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode != android.app.Activity.RESULT_OK) return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION")
        val u = r.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        val def = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        onPick(when { u == null -> ""; u == def -> null; else -> u.toString() })
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        u ?: return@rememberLauncherForActivityResult
        runCatching { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        onPick(u.toString())
    }
    val openTones = {
        val cur = current()
        tones.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM or RingtoneManager.TYPE_RINGTONE)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Weckton")
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, when (cur) { null -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM); "" -> null; else -> Uri.parse(cur) }))
    }
    val openFile = { file.launch(arrayOf("audio/*")) }
    return openTones to openFile
}

/** Seven evenly spaced day circles. */
@Composable
private fun DayRow(days: Set<Int>, color: Color, onChange: (Set<Int>) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        (1..7).forEach { d ->
            val on = d in days
            Box(
                Modifier.size(40.dp).clip(CircleShape)
                    .background(if (on) color else MaterialTheme.colorScheme.surfaceContainerHighest)
                    .semantics { contentDescription = DOW[d - 1] + if (on) ", an" else ", aus" }
                    .clickable { onChange(if (on) days - d else days + d) },
                contentAlignment = Alignment.Center,
            ) { Text(DOW[d - 1], color = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium) }
        }
    }
}

@Composable
private fun SwitchRow(title: String, sub: String? = null, on: Boolean, pad: androidx.compose.ui.unit.Dp = 8.dp, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(rs(12)).clickable { onChange(!on) }.padding(vertical = pad), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(on, onCheckedChange = onChange)
    }
}

@Composable
private fun AlarmSheet(start: Alarm, color: Color, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var a by remember { mutableStateOf(start) }
    var pickTime by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    val (tones, file) = rememberSoundPicker({ a.sound }) { a = a.copy(sound = it) }
    fun save() { Clock.upsert(ctx, a.copy(on = true, snoozeUntil = null)); onClose() }
    com.multiapp.ui.AppSheet(onDismissRequest = { save() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(a.time, fontSize = 52.sp, lineHeight = 56.sp, fontWeight = FontWeight.Light, modifier = Modifier.clip(rs(12)).clickable { pickTime = true }.padding(horizontal = 6.dp))
            OutlinedTextField(a.label, { a = a.copy(label = it.take(80)) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            // features 12: Wochentage (as before), alle N Wochen, Schichtplan, alle N Tage
            AlarmRepeatEditor(a, color, { a = it }) { chips ->
                DayRow(a.days, color) { a = a.copy(days = it, date = null) }
                // the four chips share the width, so none is cut off at the edge
                if (chips) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val cm = Modifier.weight(1f)
                    FilterChip(a.days == setOf(1, 2, 3, 4, 5), { a = a.copy(days = setOf(1, 2, 3, 4, 5), date = null) }, { com.multiapp.ui.FitText("Werktags") }, modifier = cm)
                    FilterChip(a.days.size == 7, { a = a.copy(days = (1..7).toSet(), date = null) }, { com.multiapp.ui.FitText("Täglich") }, modifier = cm)
                    FilterChip(a.days == setOf(6, 7), { a = a.copy(days = setOf(6, 7), date = null) }, { com.multiapp.ui.FitText("Wochenende") }, modifier = cm)
                    FilterChip(a.date != null, { pickDate = true }, { com.multiapp.ui.FitText(if (a.date != null) Clock.daysLabel(a) else "Datum …") }, modifier = cm)
                }
            }
            Text(repeatHint(a), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider()
            Row(Modifier.fillMaxWidth().clip(rs(12)).clickable { tones() }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Weckton", style = MaterialTheme.typography.bodyLarge)
                    Text(soundName(ctx, a.sound), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { file() }) { Text("Eigene Datei") }
            }
            SwitchRow("Vibrieren", on = a.vibrate, pad = 0.dp) { a = a.copy(vibrate = it) }
            SwitchRow("Langsam lauter", "Wird in der ersten Minute lauter", a.rise, pad = 0.dp) { a = a.copy(rise = it) }
            SwitchRow("Nicht an Feiertagen", "Land und Region aus Einstellungen › Kalender und Feiertage", a.noHolidays, pad = 0.dp) { a = a.copy(noHolidays = it) }
            SwitchRow("Nicht im Urlaub", "Eigene Zeiträume und ganztägige Termine namens „Urlaub“", a.noVacation, pad = 0.dp) {
                a = a.copy(noVacation = it); if (it) com.multiapp.data.Away.refresh(ctx, force = true)
            }
            if (a.noVacation) {
                val away = com.multiapp.data.Away.days.filter { it >= LocalDate.now().toEpochDay() }.minOrNull()
                Text(away?.let { "Nächster Urlaubstag: " + LocalDate.ofEpochDay(it).format(java.time.format.DateTimeFormatter.ofPattern("EE, d. MMM", java.util.Locale.GERMANY)) }
                    ?: "Kein Urlaub eingetragen", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // features 15A: a task before „Aus“ works, and „Bist du wach?“
            WakeTaskRow(a) { a = it }
            SwitchRow("„Bist du wach?“", "3 Min. nach „Aus“ fragen; ohne Antwort klingelt er noch einmal", a.awake, pad = 0.dp) { a = a.copy(awake = it) }
            ChoiceRow("Nach dem Ausschalten", listOf(0 to "Nichts", 1 to "Meinen Tag zeigen", 2 to "Tag vorlesen"), a.after) { a = a.copy(after = it) }
            Text(when (a.after) {
                1 -> "Nach „Aus“: Termine, Aufgaben und Gewohnheiten von heute, mit Vorlesen und „Plane deinen Tag“."
                2 -> "Nach „Aus“ liest Multi-App deinen Tag vor, auf dem Gerät."
                else -> "Nach „Aus“ passiert nichts weiter."
            }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider()
            val next = Clock.next(a.copy(on = true))
            com.multiapp.ui.ButtonRow(listOfNotNull(
                if (start.on && next != null && !a.once) com.multiapp.ui.Act("Nächsten überspringen", Icons.Rounded.Snooze, com.multiapp.ui.BtnLook.OUTLINED) {
                    a = a.copy(skip = next.toLocalDate().toEpochDay()); save()
                } else null,
                com.multiapp.ui.Act("Löschen", Icons.Rounded.Delete, com.multiapp.ui.BtnLook.OUTLINED) {
                    Clock.delete(ctx, start); onClose()
                    com.multiapp.ui.Undo.show("Wecker gelöscht") { Clock.upsert(ctx, start) }
                }))
            Button(onClick = { save() }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Speichern") }
            Spacer(Modifier.height(4.dp))
        }
    }
    if (pickTime) TimePick(LocalTime.of(a.hour, a.minute), onDismiss = { pickTime = false }) { t -> a = a.copy(hour = t.hour, minute = t.minute) }
    if (pickDate) DatePick(a.date?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now().plusDays(1), onDismiss = { pickDate = false }) { d ->
        a = a.copy(date = d.toEpochDay(), days = emptySet(), repeat = com.multiapp.data.AlarmRepeat.WEEKDAYS)
    }
}

// ============================================================ Weltuhr

@Composable
private fun WorldTab(color: Color, onAdd: () -> Unit = {}, onEvent: (com.multiapp.data.EventDraft) -> Unit = {}) {
    val ctx = LocalContext.current
    val live = rememberNow(if (Clock.seconds || Clock.analog) 1000 else 10_000)
    // features 18A: the time planner's shift in minutes (±24 h, 15-min steps); 0 = live
    var shift by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    var asEvent by remember { mutableStateOf(false) }
    val now = plannedTime(live, shift)
    val zone = ZoneId.systemDefault()
    val here = Instant.ofEpochMilli(live).atZone(zone)
    val home = Clock.homeZone.takeIf { Clock.homeAuto && it.isNotBlank() && runCatching { ZoneId.of(it) }.isSuccess }
        ?.takeIf { z -> ZoneId.of(z).rules.getOffset(here.toInstant()) != zone.rules.getOffset(here.toInstant()) }
    var menuFor by remember { mutableStateOf<Int?>(null) }
    var details by remember { mutableStateOf<Place?>(null) }
    details?.let { p -> PlaceDetails(p, color) { details = null } }
    if (asEvent) PlannerEventSheet(now, home, onDismiss = { asEvent = false }) { d -> asEvent = false; onEvent(d) }
    val two = com.multiapp.data.Store.prefs.views.worldTwo
    @Composable
    fun PlaceMenu(i: Int) {
        val p = Clock.places.getOrNull(i) ?: return
        DropdownMenu(menuFor == i, { menuFor = null }) {
            // one place per row has the ⠿; two per row move here
            if (two && i > 0) DropdownMenuItem({ Text("Nach oben") }, leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null) }, onClick = {
                menuFor = null; val x = Clock.places.removeAt(i); Clock.places.add(i - 1, x); Clock.save(ctx)
            })
            if (two && i < Clock.places.size - 1) DropdownMenuItem({ Text("Nach unten") }, leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null) }, onClick = {
                menuFor = null; val x = Clock.places.removeAt(i); Clock.places.add(i + 1, x); Clock.save(ctx)
            })
            DropdownMenuItem({ Text("Als Heimatzeit") }, leadingIcon = { Icon(Icons.Rounded.Home, null) }, onClick = {
                menuFor = null; Clock.homeZone = p.zone; Clock.save(ctx); toast(ctx, "Heimatzeit: ${p.name}")
            })
            DropdownMenuItem({ Text("Entfernen") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = {
                menuFor = null; val gone = Clock.places.removeAt(i); Clock.save(ctx)
                com.multiapp.ui.Undo.show("${gone.name} entfernt") { Clock.places.add(i.coerceAtMost(Clock.places.size), gone); Clock.save(ctx) }
            })
        }
    }
    PinchBox(Modifier.fillMaxSize(), onStep = { d -> stepTwo(two, d)?.let { n -> setViews { copy(worldTwo = n) }; perRow(if (n) 2 else 1) } }) {
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    // before the places: the clock, the planner and „Zuhause“
    val drag = com.multiapp.ui.rememberLazyDrag(listState, if (home != null) 3 else 2, if (two) 0 else Clock.places.size) { a, b ->
        val x = Clock.places.removeAt(a); Clock.places.add(b, x); Clock.save(ctx)
    }
    LazyColumn(Modifier.fillMaxSize().lazyDrag(drag), state = listState, contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (Clock.analog) AnalogClock(here.toLocalTime(), color, Modifier.size(200.dp))
                // one line always: gets smaller on narrow phones or with big text
                else com.multiapp.ui.FitText(here.toLocalTime().toString().take(if (Clock.seconds) 8 else 5), Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 72.sp, fontWeight = FontWeight.Light))
                Text(here.format(fDay), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Clock.upcoming()?.let { (_, t) ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        Icon(Icons.Rounded.Alarm, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(4.dp))
                        Text(t.format(fShortDay) + ". " + t.toLocalTime().toString().take(5), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (home != null || Clock.places.isNotEmpty()) item(key = "planner") {
            TimePlanner(now, shift, color, onShift = { shift = it }, onEvent = { asEvent = true })
        }
        if (two) {
            // „Zuhause“ first, then the places in their order (-1 = Zuhause: no menu)
            val cells = (if (home != null) listOf(-1 to Place("Zuhause", home)) else emptyList()) + Clock.places.mapIndexed { i, p -> i to p }
            items(cells.chunked(2), key = { "2:" + it.first().first }) { pair ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { (i, p) ->
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            PlaceTile(p, now, color, i < 0, Modifier.fillMaxWidth().fillMaxHeight(), onTap = { details = p }) { if (i >= 0) menuFor = i }
                            if (i >= 0) PlaceMenu(i)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else if (home != null) item { PlaceRow(Place("Zuhause", home), now, color, Icons.Rounded.Home, planning = shift != 0, onTap = { details = Place("Zuhause", home) }) {} }
        if (Clock.places.isEmpty()) item {
            EmptyState(Icons.Rounded.Language, color, "Keine Orte", "Füge Städte hinzu und sieh ihre Uhrzeit – ganz ohne Internet.", action = "+ Ort", onAction = onAdd)
        }
        if (!two) itemsIndexed(drag.view(Clock.places.toList()), key = { i, p -> "$i-${p.zone}-${p.name}" }) { i, p ->
            Box {
                PlaceRow(p, now, color, null, planning = shift != 0, back = drag.rowColor(i, MaterialTheme.colorScheme.surfaceContainerLow),
                    handle = if (Clock.places.size > 1) ({ com.multiapp.ui.LazyHandle(drag, i) }) else null, onTap = { details = p }) { menuFor = i }
                PlaceMenu(i)
            }
        }
    }
    }
}

/** The moment the planner shows: now (live) or, when shifted, the current quarter hour plus [shift] minutes. */
private fun plannedTime(live: Long, shift: Int): Long =
    if (shift == 0) live else live - Math.floorMod(live, 15 * 60_000L) + shift * 60_000L

/** Night there (22–7 Uhr): rows are dimmed and get a moon. */
private fun isNight(t: LocalTime) = t.hour >= 22 || t.hour < 7

/** Features 18A: a slider above the places that shifts all their times, with reset and „Als Termin“. */
@Composable
private fun TimePlanner(at: Long, shift: Int, color: Color, onShift: (Int) -> Unit, onEvent: () -> Unit) {
    val t = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
    Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(buildString {
                        append("Hier: "); append(t.toLocalTime().toString().take(5))
                        if (shift != 0) {
                            append(" · "); append(t.format(fShortDay)); append(".")
                        }
                    }, style = MaterialTheme.typography.titleMedium)
                    Text(if (shift == 0) "Ziehen, um die Zeit überall zu verschieben"
                        else (if (shift > 0) "+" else "−") + plannerOffset(kotlin.math.abs(shift)),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (shift != 0) IconButton(onClick = { onShift(0) }) { Icon(Icons.Rounded.RestartAlt, "Auf jetzt zurücksetzen") }
                TextButton(onClick = onEvent) { Text("Als Termin") }
            }
            Slider(shift.toFloat(), { v -> onShift(((v / 15f).roundToInt() * 15).coerceIn(-1440, 1440)) }, valueRange = -1440f..1440f, steps = 191,
                modifier = Modifier.padding(end = 8.dp).semantics { contentDescription = "Zeit verschieben" })
        }
    }
}

/** „3 Std. 15 Min.“ */
private fun plannerOffset(min: Int): String = buildList {
    if (min >= 60) add("${min / 60} Std.")
    if (min % 60 != 0) add("${min % 60} Min.")
}.joinToString(" ")

/** „Als Termin“: the planned moment as a new event, in the time of here or of one of the places (the event then keeps that time zone). */
@Composable
private fun PlannerEventSheet(at: Long, home: String?, onDismiss: () -> Unit, onPick: (com.multiapp.data.EventDraft) -> Unit) {
    val here = ZoneId.systemDefault()
    val zones = buildList {
        add(Triple<String?, String, ZoneId>(null, "Zeit hier", here))
        if (home != null) add(Triple<String?, String, ZoneId>(home, "Zuhause", ZoneId.of(home)))
        Clock.places.forEach { p -> runCatching { ZoneId.of(p.zone) }.getOrNull()?.let { add(Triple<String?, String, ZoneId>(p.zone, p.name, it)) } }
    }.distinctBy { it.first to it.second }
    com.multiapp.ui.ChoiceSheet("Als Termin – in welcher Zeit?", zones.mapIndexed { i, (_, name, z) ->
        val t = Instant.ofEpochMilli(at).atZone(z)
        com.multiapp.ui.Choice(i, name, Icons.Rounded.Language, t.format(fShortDay) + ". " + t.toLocalTime().toString().take(5) +
            if (i == 0) "" else " · Termin in der Zeitzone ${z.id.substringAfterLast('/').replace('_', ' ')}")
    }, null, onDismiss = onDismiss) { i ->
        val (id, _, z) = zones[i]
        val t = Instant.ofEpochMilli(at).atZone(z).toLocalDateTime()
        val end = t.plusMinutes(com.multiapp.data.Store.prefs.evDuration.toLong().coerceAtLeast(5))
        onPick(com.multiapp.data.EventDraft(date = t.toLocalDate(), endDate = end.toLocalDate(), start = t.toLocalTime(), end = end.toLocalTime(), tz = id))
    }
}

@Composable
private fun PlaceRow(p: Place, now: Long, color: Color, icon: androidx.compose.ui.graphics.vector.ImageVector?, planning: Boolean = false,
                     back: Color = MaterialTheme.colorScheme.surfaceContainerLow, handle: (@Composable () -> Unit)? = null, onTap: () -> Unit, onMenu: () -> Unit) {
    val z = runCatching { ZoneId.of(p.zone) }.getOrDefault(ZoneId.systemDefault())
    val t = Instant.ofEpochMilli(now).atZone(z)
    val hereDate = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
    val day = when (t.toLocalDate().compareTo(hereDate)) { 0 -> "Heute"; in 1..Int.MAX_VALUE -> "Morgen"; else -> "Gestern" }
    val night = planning && isNight(t.toLocalTime())
    Surface(shape = rs(18), color = back, modifier = Modifier.fillMaxWidth()
        .combinedClickable(onLongClick = onMenu, onClick = onTap)) {
        Row(Modifier.padding(start = 16.dp, end = if (handle != null) 4.dp else 16.dp, top = 12.dp, bottom = 12.dp).alpha(if (night) 0.55f else 1f), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, null, tint = color); Spacer(Modifier.width(10.dp)) }
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$day, ${Cities.offsetText(p.zone, Instant.ofEpochMilli(now))}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (night) Icon(Icons.Rounded.NightsStay, "Nacht", Modifier.padding(end = 8.dp).size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            if (Clock.analog) AnalogClock(t.toLocalTime(), color, Modifier.size(52.dp), small = true)
            else Text(t.toLocalTime().toString().take(5), fontSize = 32.sp, fontWeight = FontWeight.Light)
            handle?.invoke()
        }
    }
}

/** 2 per row: light with a sun by day, dark with a moon at night, the same in the light and the dark style. */
@Composable
private fun PlaceTile(p: Place, now: Long, color: Color, home: Boolean, modifier: Modifier, onTap: () -> Unit, onMenu: () -> Unit) {
    val z = runCatching { ZoneId.of(p.zone) }.getOrDefault(ZoneId.systemDefault())
    val t = Instant.ofEpochMilli(now).atZone(z)
    val hereDate = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
    val day = when (t.toLocalDate().compareTo(hereDate)) { 0 -> "Heute"; in 1..Int.MAX_VALUE -> "Morgen"; else -> "Gestern" }
    val night = isNight(t.toLocalTime())
    val ink = if (night) Color(0xFFE6E9FF) else Color(0xFF14213D)
    Surface(shape = rs(18), color = if (night) Color(0xFF1D2745) else Color(0xFFCFE2FF), contentColor = ink,
        modifier = modifier.clip(rs(18)).combinedClickable(onLongClick = onMenu, onClick = onTap)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (home) Icon(Icons.Rounded.Home, null, Modifier.padding(end = 6.dp).size(18.dp))
                Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(if (night) Icons.Rounded.NightsStay else Icons.Rounded.WbSunny, if (night) "Nacht" else "Tag", Modifier.padding(start = 6.dp).size(18.dp),
                    tint = if (night) Color(0xFFB8C4FF) else Color(0xFFB26A00))
            }
            if (Clock.analog) AnalogClock(t.toLocalTime(), color, Modifier.padding(vertical = 6.dp).size(72.dp), small = true)
            else Text(t.toLocalTime().toString().take(5), Modifier.padding(vertical = 4.dp), fontSize = 34.sp, fontWeight = FontWeight.Light, maxLines = 1, softWrap = false)
            Text("$day, ${Cities.offsetText(p.zone, Instant.ofEpochMilli(now))}", style = MaterialTheme.typography.bodySmall, maxLines = 2)
        }
    }
}

/** Tap on a place: its time big, the date there and how far it is from here. */
@Composable
private fun PlaceDetails(p: Place, color: Color, onDismiss: () -> Unit) {
    val now = rememberNow(1000)
    val z = runCatching { ZoneId.of(p.zone) }.getOrDefault(ZoneId.systemDefault())
    val t = Instant.ofEpochMilli(now).atZone(z)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (Clock.analog) AnalogClock(t.toLocalTime(), color, Modifier.size(160.dp))
                else com.multiapp.ui.FitText(t.toLocalTime().toString().take(8), style = MaterialTheme.typography.displayMedium)
                Text(t.format(fDay), style = MaterialTheme.typography.titleMedium)
                Text(Cities.offsetText(p.zone, Instant.ofEpochMilli(now)), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(p.zone.replace('_', ' '), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Schließen") } },
    )
}

/** A round clock face with hands. */
@Composable
fun AnalogClock(t: LocalTime, color: Color, modifier: Modifier, small: Boolean = false) {
    val face = MaterialTheme.colorScheme.surfaceContainerHigh
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.aspectRatio(1f)) {
        val r = size.minDimension / 2
        val c = Offset(size.width / 2, size.height / 2)
        drawCircle(face, r, c)
        if (!small) for (i in 0 until 12) {
            val ang = Math.toRadians(i * 30.0 - 90)
            val o = Offset(c.x + (r * .86f) * kotlin.math.cos(ang).toFloat(), c.y + (r * .86f) * kotlin.math.sin(ang).toFloat())
            drawCircle(ink.copy(alpha = if (i % 3 == 0) .8f else .35f), if (i % 3 == 0) r * .035f else r * .022f, o)
        }
        fun hand(deg: Double, len: Float, w: Float, col: Color) {
            val ang = Math.toRadians(deg - 90)
            drawLine(col, c, Offset(c.x + len * kotlin.math.cos(ang).toFloat(), c.y + len * kotlin.math.sin(ang).toFloat()), w, StrokeCap.Round)
        }
        val h = (t.hour % 12) + t.minute / 60.0
        hand(h * 30, r * .5f, r * .07f, ink)
        hand((t.minute + t.second / 60.0) * 6, r * .72f, r * .045f, ink)
        if (!small) hand(t.second * 6.0, r * .8f, r * .02f, color)
        drawCircle(color, r * .06f, c)
    }
}

/** Picking a place: the one choice sheet from the bottom (picked 5A) with a search field on top. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun PlacePicker(title: String, onDismiss: () -> Unit, onPick: (Place) -> Unit) {
    var q by remember { mutableStateOf("") }
    val list = remember(q) { Cities.search(q).take(200) }
    val now = rememberNow(30_000)
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = rs(28)) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp))
        OutlinedTextField(q, { q = it }, leadingIcon = { Icon(Icons.Rounded.Search, null) }, placeholder = { Text("Stadt oder Zeitzone") },
            singleLine = true, shape = rs(24), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
            items(list, key = { it.name + it.zone }) { p ->
                Row(Modifier.padding(horizontal = 12.dp).fillMaxWidth().heightIn(min = 52.dp).clip(rs(12)).clickable { onPick(p); onDismiss() }
                    .padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.bodyLarge)
                        Text(p.zone.replace('_', ' '), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(Instant.ofEpochMilli(now).atZone(ZoneId.of(p.zone)).toLocalTime().toString().take(5), style = MaterialTheme.typography.titleMedium)
                }
            }
            if (list.isEmpty()) item { com.multiapp.ui.EmptyState(Icons.Rounded.Search, MaterialTheme.colorScheme.primary, "Nichts gefunden für „$q“", "Anders schreiben oder die Zeitzone eingeben, z. B. „Europe“.", size = com.multiapp.ui.EmptySize.SEARCH) }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

// ============================================================ Timer

@Composable
private fun TimersTab(color: Color, onAsk: () -> Unit) {
    val ctx = LocalContext.current
    val running = Clock.timers.any { it.running }
    val now = rememberMono(if (running) 200 else 2000)
    if (Clock.timers.isEmpty()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            TimerKeypad(color, onAsk = onAsk, onDone = {})
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(Clock.timers.toList(), key = { it.id }) { t ->
            val rem = t.remaining(now).coerceAtLeast(0)
            // no ✕ on the card any more (picked 14A): long-press opens its menu, Löschen with „Rückgängig“
            var tMenu by remember { mutableStateOf(false) }
            Box {
            Card(shape = rs(20), colors = CardDefaults.cardColors(containerColor = if (t.done) color.copy(alpha = .18f) else MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.clip(rs(20)).combinedClickable(onLongClick = { tMenu = true }) {}) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t.label.ifBlank { "Timer " + Clock.fmtDuration(t.total) }, style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                            val track = MaterialTheme.colorScheme.surfaceContainerHighest
                            val frac = if (t.total > 0) rem.toFloat() / t.total else 0f
                            Canvas(Modifier.fillMaxSize().padding(4.dp)) {
                                drawArc(track, 0f, 360f, false, style = Stroke(10f, cap = StrokeCap.Round))
                                drawArc(color, -90f, 360f * frac, false, style = Stroke(10f, cap = StrokeCap.Round))
                            }
                            if (t.done) Text("0:00", style = MaterialTheme.typography.titleMedium, color = color)
                        }
                        Spacer(Modifier.width(16.dp))
                        com.multiapp.ui.FitText(if (t.done) "Fertig" else Clock.fmtDuration(rem + 999), Modifier.weight(1f), textAlign = TextAlign.Start,
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = 44.sp, fontWeight = FontWeight.Light, fontFamily = FontFamily.Default))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { ClockAlarms.addMinute(ctx, t) }, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp)) { com.multiapp.ui.FitText("+1 Min.") }
                        OutlinedButton(onClick = { ClockAlarms.resetTimer(ctx, t) }, modifier = Modifier.weight(1f)) { Icon(Icons.Rounded.Refresh, "Zurücksetzen") }
                        Button(onClick = { onAsk(); if (t.running) ClockAlarms.pauseTimer(ctx, t) else ClockAlarms.startTimer(ctx, t) }, modifier = Modifier.weight(1f),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White)) {
                            Icon(if (t.running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (t.running) "Pause" else "Start")
                        }
                    }
                }
            }
            DropdownMenu(tMenu, { tMenu = false }) {
                DropdownMenuItem({ Text("Löschen") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = {
                    tMenu = false
                    val left = t.remaining().coerceAtLeast(0)
                    ClockAlarms.deleteTimer(ctx, t)
                    com.multiapp.ui.Undo.show("Timer gelöscht") {
                        // comes back paused at the time it had left
                        Clock.timers += t.copy(left = if (t.done) t.total else left, endAt = null, done = false); Clock.save(ctx)
                    }
                })
            }
            }
        }
    }
}

@Composable
private fun NewTimerSheet(color: Color, onAsk: () -> Unit, onClose: () -> Unit) {
    com.multiapp.ui.AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding()) {
            TimerKeypad(color, onAsk = onAsk, onDone = onClose)
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** Typing digits like on a microwave: 1, 3, 0 → 1 min 30 s. */
@Composable
private fun TimerKeypad(color: Color, onAsk: () -> Unit, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var digits by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var label by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val d = digits.padStart(6, '0')
    val h = d.substring(0, 2).toInt(); val m = d.substring(2, 4).toInt(); val s = d.substring(4, 6).toInt()
    val ms = ((h * 3600L) + m * 60L + s) * 1000L
    fun start(total: Long) {
        if (total <= 0) return
        onAsk()
        val t = ClockTimer(Clock.newId(), label.trim(), total)
        ClockAlarms.startTimer(ctx, t)
        digits = ""; label = ""
        onDone()
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        val fit = com.multiapp.ui.rememberFitGroup()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.Center) {
            listOf(h to "h", m to "m", s to "s").forEach { (v, u) ->
                // the three numbers shrink together when the row is too narrow (one line always)
                com.multiapp.ui.FitText("%02d".format(v), Modifier.weight(1f, fill = false), group = fit,
                    style = MaterialTheme.typography.displayMedium.copy(fontSize = 52.sp, fontWeight = FontWeight.Light),
                    color = if (digits.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                Text(u, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 2.dp, end = 10.dp, bottom = 10.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Timer-Vorlagen (features 15B, Uhr-Einstellungen): tap starts, long-press removes, „+ Vorlage“ keeps the time typed above
        if (Clock.presetsOn) TimerPresets(digitsMs = ms, onStart = { p -> label = p.name; start(p.ms) })
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 3, 5, 10, 15, 30, 60).forEach { min ->
                FilterChip(false, { start(min * 60_000L) }, { Text(if (min == 60) "1 Std." else "$min Min.") })
            }
        }
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "00", "0", "⌫")
        keys.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { k ->
                    Surface(onClick = {
                        digits = when (k) {
                            "⌫" -> digits.dropLast(1)
                            else -> (digits + k).trimStart('0').take(6)
                        }
                    }, shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.weight(1f).height(56.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            if (k == "⌫") Icon(Icons.Rounded.Backspace, "Löschen") else Text(k, fontSize = 24.sp)
                        }
                    }
                }
            }
        }
        OutlinedTextField(label, { label = it.take(40) }, label = { Text("Name (optional)") }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        Button(onClick = { start(ms) }, enabled = ms > 0, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(56.dp),
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White)) {
            Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(8.dp)); Text("Start", fontSize = 18.sp)
        }
    }
}

// ============================================================ Stoppuhr

@Composable
private fun StopwatchTab(color: Color, onAsk: () -> Unit) {
    val ctx = LocalContext.current
    val running = Clock.swStart != null
    val now = rememberMono(if (running) 50 else 1000)
    val total = Clock.swElapsed(now)
    val laps = Clock.laps.toList()
    val lapTimes = laps.mapIndexed { i, t -> t - (if (i == 0) 0L else laps[i - 1]) }
    val best = if (lapTimes.size >= 2) lapTimes.indexOf(lapTimes.min()) else -1
    val worst = if (lapTimes.size >= 2) lapTimes.indexOf(lapTimes.max()) else -1
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching { ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(lapsCsv(laps).toByteArray()) } }
            .onSuccess { toast(ctx, "Runden gespeichert") }.onFailure { toast(ctx, "Konnte nicht speichern") }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                com.multiapp.ui.FitText(Clock.fmtDuration(total, tenths = true), Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 64.sp, fontWeight = FontWeight.Light))
                if (laps.isNotEmpty()) Text("Runde ${laps.size + 1}: " + Clock.fmtDuration(total - laps.last(), tenths = true),
                    style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        com.multiapp.ui.ButtonRow(listOf(
            com.multiapp.ui.Act(if (running) "Runde" else "Zurücksetzen", if (running) Icons.Rounded.Flag else Icons.Rounded.Refresh, enabled = running || total > 0) {
                if (running) ClockAlarms.swLap(ctx) else {
                    val acc = Clock.swAcc; val old = Clock.laps.toList()
                    ClockAlarms.swReset(ctx)
                    com.multiapp.ui.Undo.show("Stoppuhr zurückgesetzt") {
                        if (Clock.swStart == null && Clock.swAcc == 0L) { Clock.swAcc = acc; Clock.laps.clear(); Clock.laps.addAll(old); Clock.save(ctx); ClockAlarms.updateOngoing(ctx) }
                    }
                }
            },
            com.multiapp.ui.Act(if (running) "Pause" else if (total > 0) "Weiter" else "Start", if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                com.multiapp.ui.BtnLook.FILLED, color = color) { onAsk(); if (running) ClockAlarms.swPause(ctx) else ClockAlarms.swStart(ctx) },
        ), height = 60.dp, gap = 12.dp)
        if (laps.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Runden", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = {
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, lapsText(laps)), "Runden teilen"))
                }) { Icon(Icons.Rounded.Share, "Runden teilen") }
                IconButton(onClick = { csv.launch("Stoppuhr-${LocalDate.now()}.csv") }) { Icon(Icons.Rounded.Download, "Als CSV speichern") }
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(laps.indices.reversed().toList()) { i ->
                    val c = when (i) { best -> com.multiapp.ui.Status.GUT.fg(); worst -> com.multiapp.ui.Status.FEHLER.fg(); else -> MaterialTheme.colorScheme.onSurface }
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 4.dp)) {
                        Text("Runde ${i + 1}", modifier = Modifier.weight(1f), color = c)
                        Text(Clock.fmtDuration(lapTimes[i], tenths = true), modifier = Modifier.weight(1f), textAlign = TextAlign.End, color = c)
                        Text(Clock.fmtDuration(laps[i], tenths = true), modifier = Modifier.weight(1f), textAlign = TextAlign.End,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

private fun lapsText(laps: List<Long>): String = buildString {
    append("Stoppuhr ").append(LocalDate.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))).append('\n')
    laps.forEachIndexed { i, t ->
        append("Runde ${i + 1}: ").append(Clock.fmtDuration(t - (if (i == 0) 0 else laps[i - 1]), true))
            .append("  (gesamt ").append(Clock.fmtDuration(t, true)).append(")\n")
    }
}

private fun lapsCsv(laps: List<Long>): String = buildString {
    append("Runde;Rundenzeit;Gesamt;Rundenzeit (ms);Gesamt (ms)\n")
    laps.forEachIndexed { i, t ->
        val lap = t - (if (i == 0) 0 else laps[i - 1])
        append("${i + 1};${Clock.fmtDuration(lap, true)};${Clock.fmtDuration(t, true)};$lap;$t\n")
    }
}

// ============================================================ Schlafenszeit

@Composable
private fun BedTab(color: Color, onAsk: () -> Unit) {
    val ctx = LocalContext.current
    var pickBed by remember { mutableStateOf(false) }
    var pickWake by remember { mutableStateOf(false) }
    val wake = Clock.alarm(Clock.wakeAlarm)
    val bedT = LocalTime.of(Clock.bedTime / 60, Clock.bedTime % 60)
    fun saveBed() { Clock.save(ctx); ClockAlarms.scheduleBed(ctx) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp).padding(bottom = 80.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(shape = rs(20), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SwitchRow("Schlafenszeit", "Erinnerung vor dem Schlafengehen", Clock.bedOn) { Clock.bedOn = it; if (it) onAsk(); saveBed() }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(onClick = { pickBed = true }, shape = rs(16), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Bedtime, null, Modifier.size(18.dp), tint = color); Spacer(Modifier.width(6.dp)); Text("Schlafen") }
                            Text(bedT.toString(), fontSize = 34.sp, fontWeight = FontWeight.Light)
                        }
                    }
                    Surface(onClick = { pickWake = true }, shape = rs(16), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Alarm, null, Modifier.size(18.dp), tint = color); Spacer(Modifier.width(6.dp)); Text("Aufwachen") }
                            Text(wake?.time ?: "–", fontSize = 34.sp, fontWeight = FontWeight.Light)
                        }
                    }
                }
                if (wake != null) {
                    val mins = ((wake.hour * 60 + wake.minute) - Clock.bedTime + 1440) % 1440
                    Text("Schlafdauer: ${mins / 60} Std. ${mins % 60} Min." + if (!wake.on) " · Wecker ist aus" else "",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DayRow(Clock.bedDays, color) { Clock.bedDays = it; saveBed() }
                Text("Erinnerung", style = MaterialTheme.typography.titleSmall)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 10, 15, 30, 60).forEach { m ->
                        FilterChip(Clock.bedRemind == m, { Clock.bedRemind = m; saveBed() }, { Text(if (m == 0) "Pünktlich" else "$m Min. vorher") })
                    }
                }
                val nm = ctx.getSystemService(NotificationManager::class.java)
                SwitchRow("Nicht stören in der Nacht", "Von der Schlafenszeit bis zum Wecker kommen nur Wecker durch",
                    Clock.bedDnd && nm.isNotificationPolicyAccessGranted) { on ->
                    if (on && !nm.isNotificationPolicyAccessGranted) {
                        toast(ctx, "Bitte Multi-App den Zugriff auf „Nicht stören“ erlauben")
                        runCatching { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
                    }
                    Clock.bedDnd = on; saveBed()
                }
            }
        }
        SleepSoundCard(color)
    }
    if (pickBed) TimePick(bedT, onDismiss = { pickBed = false }) { t -> Clock.bedTime = t.hour * 60 + t.minute; saveBed() }
    if (pickWake) TimePick(wake?.let { LocalTime.of(it.hour, it.minute) } ?: LocalTime.of(6, 30), onDismiss = { pickWake = false }) { t ->
        // the wake-up alarm rings the morning after each bedtime day (or the same day for bedtimes after midnight)
        val shift = Clock.bedTime >= 12 * 60
        val days = Clock.bedDays.map { if (shift) it % 7 + 1 else it }.toSet()
        val a = (wake ?: Alarm(Clock.newId(), t.hour, t.minute, label = "Aufwachen")).copy(hour = t.hour, minute = t.minute, days = days, on = true, repeat = com.multiapp.data.AlarmRepeat.WEEKDAYS, date = null)
        Clock.wakeAlarm = a.id
        Clock.upsert(ctx, a)
        ClockAlarms.scheduleBed(ctx)
    }
}

@Composable
private fun SleepSoundCard(color: Color) {
    val ctx = LocalContext.current
    var kind by remember { mutableIntStateOf(SleepSound.playing ?: 0) }
    var minutes by remember { mutableIntStateOf(30) }
    val now = rememberNow(1000)
    Card(shape = rs(20), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Einschlafgeräusche", style = MaterialTheme.typography.titleMedium)
            Text("Rauschen, das auf dem Handy erzeugt wird – ohne Internet. Wird am Ende leiser.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SleepSound.KINDS.forEachIndexed { i, n ->
                    FilterChip(kind == i, { kind = i; if (SleepSound.playing != null) SleepSound.start(ctx, i, minutes) }, { Text(n) })
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 60, 90, 0).forEach { m -> FilterChip(minutes == m, { minutes = m }, { Text(if (m == 0) "Endlos" else "$m Min.") }) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Lautstärke", modifier = Modifier.width(90.dp))
                Slider(SleepSound.volume, { SleepSound.volume = it }, modifier = Modifier.weight(1f))
            }
            val playing = SleepSound.playing != null
            Button(onClick = { if (playing) SleepSound.stop(ctx) else SleepSound.start(ctx, kind, minutes) }, modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White)) {
                Icon(if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(8.dp))
                Text(if (playing) "Stopp" + (SleepSound.endsAt?.let { " · noch " + Clock.fmtDuration((it - now).coerceAtLeast(0)) } ?: "") else "Abspielen")
            }
        }
    }
}

// ============================================================ Einstellungen und Nachtuhr

@Composable
private fun ChoiceRow(title: String, options: List<Pair<Int, String>>, value: Int, onPick: (Int) -> Unit) {
    Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (v, l) -> FilterChip(value == v, { onPick(v) }, { Text(l) }) }
    }
}

@Composable
private fun ClockSettings(onClose: () -> Unit) {
    com.multiapp.ui.AppSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).navigationBarsPadding()) {
            Text("Uhr-Einstellungen", style = MaterialTheme.typography.titleLarge)
            ClockSettingsContent()
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** The Uhr settings, also in Einstellungen › Uhr (re-check 17A). Doesn't scroll by itself. */
@Composable
fun ClockSettingsContent() {
    val ctx = LocalContext.current
    var homePick by remember { mutableStateOf(false) }
    val (tones, file) = rememberSoundPicker({ Clock.timerSound }) { Clock.timerSound = it; Clock.save(ctx) }
    fun save() { Clock.save(ctx) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ChoiceRow("Wecker-Ansicht", listOf(1 to "Wochentage", 0 to "Karten", 2 to "Kompakt", 3 to "2 pro Reihe"), com.multiapp.data.Store.prefs.alarmView) {
            com.multiapp.data.Store.prefs = com.multiapp.data.Store.prefs.copy(alarmView = it); com.multiapp.data.Store.save()
        }
        ChoiceRow("Orte der Weltuhr", listOf(0 to "1 pro Reihe", 1 to "2 pro Reihe, hell und dunkel"), if (com.multiapp.data.Store.prefs.views.worldTwo) 1 else 0) { n ->
            setViews { copy(worldTwo = n == 1) }
        }
        ChoiceRow("Zwei-Wochen-Streifen", listOf(0 to "Aus", 1 to "Bei Schichten und Rhythmen"), if (com.multiapp.data.Store.prefs.alarmStrip) 1 else 0) {
            com.multiapp.data.Store.prefs = com.multiapp.data.Store.prefs.copy(alarmStrip = it == 1); com.multiapp.data.Store.save()
        }
        ChoiceRow("Schlummern", listOf(5, 10, 15, 20, 30).map { it to "$it Min." }, Clock.snoozeMin) { Clock.snoozeMin = it; save() }
        ChoiceRow("Wecker verstummt nach", listOf(5, 10, 15, 30, 0).map { it to if (it == 0) "Nie" else "$it Min." }, Clock.silenceMin) { Clock.silenceMin = it; save() }
        ChoiceRow("Lautstärketasten beim Klingeln", listOf(0 to "Nichts", 1 to "Schlummern", 2 to "Ausschalten"), Clock.volumeKeys) { Clock.volumeKeys = it; save() }
        // re-check 1B: off = „Mein Tag“ waits for the first unlock after a restart
        SwitchRow("Mein Tag vor dem Entsperren", "Nach einem Neustart, bevor das Handy entsperrt ist: kurze Seite ohne Namen statt Warten aufs Entsperren", Clock.morningLocked) {
            Clock.morningLocked = it; save()
        }
        SwitchRow("Hinweis vor dem Wecker", "2 Stunden vorher, mit „Überspringen“", Clock.preNotify) {
            Clock.preNotify = it; save(); ClockAlarms.rescheduleAll(ctx)
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().clip(rs(12)).clickable { tones() }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Timer-Ton", style = MaterialTheme.typography.bodyLarge)
                Text(soundName(ctx, Clock.timerSound), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { file() }) { Text("Eigene Datei") }
        }
        SwitchRow("Timer vibrieren", on = Clock.timerVibrate) { Clock.timerVibrate = it; save() }
        SwitchRow("Timer-Vorlagen", "Eier 7 Min., Tee 4 Min., Wäsche 1:30 Std. … als Knöpfe über den Zahlen, eigene dazu", Clock.presetsOn) { Clock.presetsOn = it; save() }
        HorizontalDivider()
        SwitchRow("Analoge Uhr", "Zeiger statt Ziffern in der Weltuhr", Clock.analog) { Clock.analog = it; save() }
        SwitchRow("Sekunden zeigen", on = Clock.seconds) { Clock.seconds = it; save() }
        SwitchRow("Heimatzeit auf Reisen", "Zeigt die Uhrzeit zu Hause, wenn das Handy in einer anderen Zeitzone ist", Clock.homeAuto) { Clock.homeAuto = it; save() }
        Row(Modifier.fillMaxWidth().clip(rs(12)).clickable { homePick = true }.padding(vertical = 8.dp)) {
            Column {
                Text("Heimatzeitzone", style = MaterialTheme.typography.bodyLarge)
                Text(Clock.homeZone.replace('_', ' '), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (homePick) PlacePicker("Heimatzeitzone", onDismiss = { homePick = false }) { p -> Clock.homeZone = p.zone; save() }
}

/** Big dim clock for the bedside table; keeps the screen on, tap to close. */
@Composable
private fun NightClock(onClose: () -> Unit) {
    val now = rememberNow(1000)
    val ctx = LocalContext.current
    val t = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        val view = androidx.compose.ui.platform.LocalView.current
        androidx.compose.runtime.DisposableEffect(Unit) {
            view.keepScreenOn = true
            val w = (ctx as? android.app.Activity)?.window
            val before = w?.attributes?.screenBrightness
            w?.let { it.attributes = it.attributes.apply { screenBrightness = 0.05f } }
            onDispose { view.keepScreenOn = false; w?.let { it.attributes = it.attributes.apply { screenBrightness = before ?: -1f } } }
        }
        Box(Modifier.fillMaxSize().background(Color.Black).clickable { onClose() }, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(t.toLocalTime().toString().take(5), color = Color(0xFF8A2A2A), fontSize = 110.sp, fontWeight = FontWeight.Light)
                Text(t.format(fDay), color = Color(0xFF5A1F1F), style = MaterialTheme.typography.titleMedium)
                Clock.upcoming()?.let { (_, n) ->
                    Text("⏰ " + n.format(fShortDay) + ". " + n.toLocalTime().toString().take(5), color = Color(0xFF5A1F1F), modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}
