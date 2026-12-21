package com.multiapp.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.multiapp.data.CalendarRepo
import com.multiapp.data.Ev
import com.multiapp.data.LocalCal
import com.multiapp.data.Store
import com.multiapp.ui.de
import com.multiapp.ui.deDate
import com.multiapp.ui.deShort
import com.multiapp.ui.millisToTime
import com.multiapp.ui.rs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.material.icons.rounded.SearchOff

// ------------------------------------------------------------------------------------------------ swipe (picked 1A)

/** Swiping left/right over a calendar view moves it by its step (month, week, 3 days, day). */
fun Modifier.swipeSteps(onStep: (Long) -> Unit): Modifier = composed {
    val cb by rememberUpdatedState(onStep)
    val limit = with(LocalDensity.current) { 72.dp.toPx() }
    pointerInput(Unit) {
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onDragEnd = { if (abs(total) > limit) cb(if (total < 0) 1L else -1L); total = 0f },
            onDragCancel = { total = 0f },
        ) { ch, d -> total += d; ch.consume() }
    }
}

// ------------------------------------------------------------------------------------------------ drag events (picked 2A)

/**
 * Tap = [onTap]. Hold: when [draggable], moving afterwards drags the event ([onMove] with the distance so far; the
 * bottom edge of [edgePx] changes the length instead), releasing calls [onDrop]; holding without moving calls [onLong]
 * (the event's menu). Not draggable: holding calls [onLong]. Moving before the hold is reached leaves the gesture to
 * scrolling and swiping.
 */
fun Modifier.eventGesture(
    key: Any, draggable: Boolean, edgePx: Float,
    onTap: () -> Unit, onLong: () -> Unit, onStart: (resize: Boolean) -> Unit,
    onMove: (Offset) -> Unit, onDrop: () -> Unit, onCancel: () -> Unit,
): Modifier = composed {
    val tap by rememberUpdatedState(onTap)
    val long by rememberUpdatedState(onLong)
    val start by rememberUpdatedState(onStart)
    val move by rememberUpdatedState(onMove)
    val drop by rememberUpdatedState(onDrop)
    val cancel by rememberUpdatedState(onCancel)
    pointerInput(key, draggable) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val slop = viewConfiguration.touchSlop
            // 0 = still held when the hold time is over, 1 = lifted (tap), 2 = moved or taken by scrolling
            var outcome = 0
            withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val ev = awaitPointerEvent()
                    val c = ev.changes.firstOrNull { it.id == down.id }
                    if (c == null) { outcome = 2; break }
                    if (!c.pressed) { outcome = 1; c.consume(); break }
                    if (c.isConsumed || (c.position - down.position).getDistance() > slop) { outcome = 2; break }
                }
            }
            when (outcome) {
                1 -> tap()
                0 -> if (!draggable) long() else {
                    val resize = down.position.y > size.height - edgePx
                    start(resize)
                    var total = Offset.Zero
                    var lifted = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) { c.consume(); lifted = true; break }
                        total += c.positionChange()
                        c.consume()
                        move(total)
                    }
                    when {
                        !lifted -> cancel()
                        total.getDistance() < slop -> { cancel(); long() }
                        else -> drop()
                    }
                }
            }
        }
    }
}

/** The time zone an event's times are kept in. */
fun zoneOf(f: CalendarRepo.Full): ZoneId = if (f.allDay) ZoneOffset.UTC
    else f.tz?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()

/** Saves [f] again as it was ([editId] = the event to overwrite, null = as a new event). Null = done, else an error text. */
fun saveFull(ctx: Context, f: CalendarRepo.Full, editId: Long?, onId: (Long) -> Unit = {}): String? {
    val z = zoneOf(f)
    val b = Instant.ofEpochMilli(f.begin).atZone(z)
    val en = Instant.ofEpochMilli(maxOf(f.begin, f.end - if (f.allDay) 1 else 0)).atZone(z)
    return CalendarRepo.insert(ctx, f.title, f.location, b.toLocalDate(),
        if (f.allDay) null else b.toLocalDateTime(), if (f.allDay) null else Instant.ofEpochMilli(f.end).atZone(z).toLocalDateTime(),
        f.allDay, f.description, en.toLocalDate(), f.calId, f.reminders, f.rrule, f.color, f.colorKey, editId = editId, tz = f.tz, onId = onId)
}

/**
 * Moves a timed event (a series as a whole) by [days] and [minutes], or with [resize] only its end by [minutes]
 * (at least 15 minutes long). Null = done, else an error text.
 */
fun shiftEvent(ctx: Context, f: CalendarRepo.Full, days: Long, minutes: Long, resize: Boolean): String? {
    val z = zoneOf(f)
    val b = Instant.ofEpochMilli(f.begin).atZone(z).toLocalDateTime()
    val e = Instant.ofEpochMilli(f.end).atZone(z).toLocalDateTime()
    val ns: LocalDateTime
    val ne: LocalDateTime
    if (resize) {
        ns = b
        ne = maxOf(e.plusMinutes(minutes), b.plusMinutes(15))
    } else {
        ns = b.plusDays(days).plusMinutes(minutes)
        ne = e.plusDays(days).plusMinutes(minutes)
    }
    return CalendarRepo.insert(ctx, f.title, f.location, ns.toLocalDate(), ns, ne, false, f.description, ne.toLocalDate(), f.calId,
        f.reminders, f.rrule, f.color, f.colorKey, editId = f.id, tz = f.tz)
}

// ------------------------------------------------------------------------------------------------ calendars (picked 3A)

/** Show or hide each calendar in Multi-App (views, widgets, search). The phone's calendar app is not changed. */
@Composable
fun CalendarsDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val cals by produceState<List<CalendarRepo.Cal>?>(null) { value = withContext(Dispatchers.IO) { CalendarRepo.allCalendars(ctx) } }
    val hidden = Store.prefs.calHidden
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kalender auswählen") },
        text = {
            Column {
                Text("Ausgeblendete Kalender fehlen nur in Multi-App (Ansichten, Widgets, Suche). In der Kalender-App bleibt alles, wie es ist.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                val l = cals
                if (l == null) Text("Wird geladen …")
                else LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(l, key = { it.id }) { c ->
                        val on = c.id !in hidden
                        Row(Modifier.fillMaxWidth().clip(rs(10)).clickable { toggleCal(c.id, !on) }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(14.dp).clip(CircleShape).background(Color(c.color or 0xFF000000.toInt())))
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (c.account.isNotBlank() && c.account != c.name) Text(c.account, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Switch(on, { toggleCal(c.id, it) })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } },
    )
}

private fun toggleCal(id: Long, show: Boolean) {
    val p = Store.prefs
    setPrefs(p.copy(calHidden = if (show) p.calHidden - id else p.calHidden + id))
    Store.calVersion++
}

// ------------------------------------------------------------------------------------------------ search (picked 4C)

/** Search in the calendar: one hit per event (its next date, else the last one), upcoming first, then the past. */
@Composable
fun CalendarSearchDialog(onDismiss: () -> Unit, onPick: (Ev) -> Unit) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    val all by produceState<List<Ev>?>(null, Store.calVersion) {
        value = withContext(Dispatchers.IO) {
            val t = LocalDate.now()
            val now = System.currentTimeMillis()
            runCatching { CalendarRepo.events(ctx, t.minusYears(1), t.plusYears(2)) }.getOrDefault(emptyList())
                .filter { it.id >= 0 }
                .groupBy { it.id }.values.map { occ -> occ.filter { it.end >= now }.minByOrNull { it.begin } ?: occ.maxBy { it.begin } }
        }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.systemBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") }
                    TextField(q, { q = it }, Modifier.weight(1f).focusRequester(focus), placeholder = { Text("Im Kalender suchen") }, singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent))
                }
                HorizontalDivider()
                val l = all
                val now = System.currentTimeMillis()
                val hits = remember(l, q) {
                    val s = q.trim()
                    if (l == null || s.isEmpty()) emptyList()
                    else l.filter { it.title.contains(s, true) || it.location.contains(s, true) }
                        .sortedWith(compareBy<Ev>({ it.end < now }, { if (it.end < now) -it.begin else it.begin }))
                }
                when {
                    l == null -> Text("Termine werden geladen …", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    q.isBlank() -> Text("Titel oder Ort eingeben. Gesucht wird ein Jahr zurück und zwei Jahre voraus.", Modifier.padding(20.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    hits.isEmpty() -> com.multiapp.ui.EmptyState(androidx.compose.material.icons.Icons.Rounded.SearchOff, MaterialTheme.colorScheme.primary, "Nichts gefunden für „${q.trim()}“", "Gesucht wird in Titel und Ort, ein Jahr zurück und zwei Jahre voraus.", size = com.multiapp.ui.EmptySize.SEARCH)
                    else -> LazyColumn(Modifier.fillMaxSize()) {
                        val firstPast = hits.indexOfFirst { it.end < now }
                        hits.forEachIndexed { i, e ->
                            if (i == 0 && firstPast != 0) item(key = "hu") { SearchHead("Demnächst") }
                            if (i == firstPast) item(key = "hp") { SearchHead("Vergangen") }
                            item(key = "e${e.id}") { SearchHit(e) { onPick(e) } }
                        }
                        item { Spacer(Modifier.height(24.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchHead(t: String) {
    Text(t, Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
}

@Composable
private fun SearchHit(e: Ev, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(4.dp).height(36.dp).clip(rs(2)).background(Color(e.color or 0xFF000000.toInt())))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(e.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val d = e.startDate
            val time = if (e.allDay) "ganztägig" else millisToTime(e.begin).de()
            Text((if (d.year == LocalDate.now().year) d.deShort() else d.deDate()) + " · " + time + (if (e.location.isNotBlank()) " · " + e.location else ""),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ------------------------------------------------------------------------------------------------ time zone (picked 4C)

/** Pick a time zone; null = „Wie das Handy“. */
@Composable
fun TimeZonePick(current: String?, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
    var q by remember { mutableStateOf("") }
    val zones = remember { ZoneId.getAvailableZoneIds().filter { '/' in it && !it.startsWith("Etc/") && !it.startsWith("SystemV/") }.sorted() }
    val now = remember { Instant.now() }
    fun label(id: String): String {
        val off = runCatching { ZoneId.of(id).rules.getOffset(now).id.replace("Z", "+00:00") }.getOrDefault("")
        return "${id.replace('_', ' ')}  (UTC$off)"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Zeitzone") },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), placeholder = { Text("Stadt oder Region suchen") }, singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, null) })
                LazyColumn(Modifier.heightIn(max = 380.dp).padding(top = 6.dp)) {
                    if (q.isBlank()) item {
                        ZoneRow("Wie das Handy (${ZoneId.systemDefault().id.replace('_', ' ')})", current == null) { onPick(null) }
                    }
                    val s = q.trim().replace(' ', '_')
                    items(zones.filter { s.isEmpty() || it.contains(s, true) }, key = { it }) { id ->
                        ZoneRow(label(id), id == current) { onPick(id) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@Composable
private fun ZoneRow(text: String, on: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(rs(8)).clickable(onClick = onClick).padding(vertical = 9.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (on) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
    }
}

/** Short label for the event dialog: "Wie das Handy" or the zone with its offset. */
fun zoneLabel(id: String?): String = if (id == null) "Wie das Handy" else
    id.substringAfterLast('/').replace('_', ' ') + " (UTC" + runCatching { ZoneId.of(id).rules.getOffset(Instant.now()).id.replace("Z", "+00:00") }.getOrDefault("") + ")"

/** Drop target of a dragged event in the day columns, snapped to 15 minutes and whole days. */
fun snapDrop(off: Offset, colWpx: Float, hourHpx: Float, resize: Boolean): Pair<Long, Long> {
    val days = if (resize || colWpx <= 0f) 0L else (off.x / colWpx).roundToInt().toLong()
    val mins = ((off.y / hourHpx * 60f) / 15f).roundToInt() * 15L
    return days to mins
}

/** Is the event in a calendar Multi-App may change (offline calendar, or a writable phone calendar)? */
fun canDragEvent(e: Ev, writable: Set<Long>): Boolean = e.id >= 0 && !e.allDay && (e.calId == LocalCal.ID || e.calId in writable)
