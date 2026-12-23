package com.multiapp.screens

import android.content.ContentUris
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Attachment
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.Attachments
import com.multiapp.data.CalendarRepo
import com.multiapp.data.Ev
import com.multiapp.data.EventDraft
import com.multiapp.data.Holiday
import com.multiapp.data.LocalCal
import com.multiapp.data.Store
import com.multiapp.ui.DE
import com.multiapp.ui.Mod
import com.multiapp.ui.Nav
import com.multiapp.ui.Status
import com.multiapp.ui.de
import com.multiapp.ui.deLong
import com.multiapp.ui.millisToTime
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** "Täglich", "Wöchentlich" … for an RRULE; null = no repeat. */
internal fun repeatLabelOf(rule: String?): String? {
    if (rule.isNullOrBlank()) return null
    CalendarRepo.repeats.firstOrNull { it.first == rule }?.let { return it.second }
    val r = rule.uppercase()
    return when {
        r.contains("FREQ=WEEKLY") && r.contains("BYDAY=MO,TU,WE,TH,FR") -> "Werktags"
        r.contains("FREQ=DAILY") -> "Täglich"
        r.contains("FREQ=WEEKLY") -> "Wöchentlich"
        r.contains("FREQ=MONTHLY") -> "Monatlich"
        r.contains("FREQ=YEARLY") -> "Jährlich"
        else -> "Wiederholt sich"
    }
}

/** A copy of [f] to change: same title, place, notes and times (Duplizieren). */
internal fun draftOf(f: CalendarRepo.Full): EventDraft {
    val z = if (f.allDay) java.time.ZoneOffset.UTC else java.time.ZoneId.systemDefault()
    val b = java.time.Instant.ofEpochMilli(f.begin).atZone(z)
    val en = java.time.Instant.ofEpochMilli(maxOf(f.begin, f.end - if (f.allDay) 1 else 0)).atZone(z)
    return EventDraft(title = f.title, location = f.location, description = f.description,
        date = b.toLocalDate(), endDate = en.toLocalDate(), start = if (f.allDay) null else b.toLocalTime(),
        end = if (f.allDay) null else en.toLocalTime(), allDay = f.allDay, attFrom = f.id)
}

internal fun eventTimeText(e: Ev): String =
    if (e.allDay) e.startDate.deLong() + (if (e.endDate != e.startDate) " – " + e.endDate.deLong() else "") + " · ganztägig"
    else e.startDate.deLong() + ", " + millisToTime(e.begin).de() + " – " + millisToTime(e.end).de()

/**
 * One sheet for an appointment, for tap and long-press alike (picked 3A): colour bar, title, time and calendar,
 * rows for place, reminders, repeat, note, attachments and the countdown, and five actions at the bottom.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EventSheet(
    e: Ev, nav: Nav, onDismiss: () -> Unit,
    onEdit: (CalendarRepo.Full) -> Unit, onDraft: (EventDraft) -> Unit, onMove: () -> Unit, onDelete: () -> Unit,
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val full by produceState<CalendarRepo.Full?>(null, e.id) { value = withContext(Dispatchers.IO) { CalendarRepo.load(ctx, e.id) } }
    val calName by produceState("", e.calId) {
        value = if (e.calId == LocalCal.ID || LocalCal.find(e.id) != null) LocalCal.NAME
        else withContext(Dispatchers.IO) { runCatching { CalendarRepo.allCalendars(ctx).firstOrNull { it.id == e.calId }?.name }.getOrNull() ?: "" }
    }
    val color = Color(e.color or 0xFF000000.toInt())
    var more by remember { mutableStateOf(false) }
    var shareAsk by remember { mutableStateOf(false) }
    if (shareAsk) EventShareDialog(e, e.title + "\n" + eventTimeText(e) + (if (e.location.isNotBlank()) "\n" + e.location else "")) { shareAsk = false }
    val pinned = e.id in Store.settings.countdownIds
    val auto = com.multiapp.data.Countdown.isAuto(e)
    val isLocal = LocalCal.find(e.id) != null
    fun withFull(f: (CalendarRepo.Full) -> Unit) {
        val x = full ?: CalendarRepo.load(ctx, e.id)
        if (x == null) toast(ctx, "Termin nicht gefunden") else f(x)
    }
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
        Column(Modifier.navigationBarsPadding()) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                // header: colour bar, title, time, calendar
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 8.dp)) {
                    Box(Modifier.width(6.dp).heightIn(min = 64.dp).height(72.dp).clip(rs(3)).background(color))
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(e.title.ifBlank { "(Ohne Titel)" }, style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text(eventTimeText(e), style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                        if (calName.isNotBlank()) Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                            Text(calName, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        }
                    }
                    Box {
                        IconButton(onClick = { more = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                        DropdownMenu(more, { more = false }) {
                            if (auto) DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Luggage, null) }, text = { Text("Packliste für diese Reise anlegen") }, onClick = {
                                more = false
                                val t = com.multiapp.data.Templates.builtins.first()
                                val n = t.toNote(null).copy(title = "Packliste: " + e.title.trim())
                                Store.upsertNote(n)
                                com.multiapp.data.Links.add(ctx, com.multiapp.data.Links.End.event(e), com.multiapp.data.Links.End.note(n))
                                onDismiss()
                                nav.jump(Mod.NOTIZEN, "open:${n.id}")
                            })
                            // picked together 2A: the Besprechung template with this event's title, day and place
                            DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.EditNote, null) }, text = { Text("Besprechungsnotiz") }, onClick = {
                                more = false
                                val n = com.multiapp.data.Convert.meetingNote(e)
                                Store.upsertNote(n)
                                onDismiss()
                                nav.jump(Mod.NOTIZEN, "open:${n.id}")
                            })
                            if (!isLocal) DropdownMenuItem(leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) }, text = { Text("In der Kalender-App öffnen") }, onClick = {
                                more = false; onDismiss()
                                runCatching {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id)))
                                }.onFailure { toast(ctx, "Keine Kalender-App zum Öffnen gefunden") }
                            })
                        }
                    }
                }
                if (e.location.isNotBlank()) SheetRow(Icons.Rounded.Place) {
                    Column { Text(e.location, style = MaterialTheme.typography.bodyLarge); LocationActions(e.location) }
                }
                full?.let { f ->
                    if (f.reminders.isNotEmpty()) SheetRow(Icons.Rounded.Alarm) {
                        Text(f.reminders.sorted().joinToString(", ") { reminderLabel(it, f.allDay) }, style = MaterialTheme.typography.bodyLarge)
                    }
                    repeatLabelOf(f.rrule)?.let { r -> SheetRow(Icons.Rounded.Repeat) { Text(r, style = MaterialTheme.typography.bodyLarge) } }
                    if (f.description.isNotBlank()) SheetRow(Icons.AutoMirrored.Rounded.Notes) {
                        Text(f.description, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
                // attachments (picked 4C): only in Multi-App, the phone's calendar app doesn't see them
                SheetRow(Icons.Rounded.Attachment) { AttachmentList(Attachments.eventKey(e.id)) }
                // photos taken during the event (picked together 15A)
                EventPhotosRow(e)
                // „Verknüpft mit“ (Zusammenspiel 14A): Packliste, Liste, Buchung.pdf, Fotos-Ordner … ; both sides show it
                SheetRow(Icons.Rounded.Link) { LinkedWith(com.multiapp.data.Links.End.event(e), nav, title = false, onOpen = onDismiss) }
                SheetRow(Icons.Rounded.HourglassBottom) {
                    Column(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Countdown auf der Startseite", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Switch(pinned || auto, enabled = !auto, onCheckedChange = { on ->
                                val ids = Store.settings.countdownIds
                                Store.settings = Store.settings.copy(countdownIds = if (on) ids + e.id else ids - e.id); Store.save()
                            })
                        }
                        if (auto) Text("Reisen und Urlaub zählen automatisch herunter.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            // five actions, evenly spread, symbol over the word
            val fit = com.multiapp.ui.rememberFitGroup()
            Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp)) {
                SheetAction(Icons.Rounded.Edit, "Bearbeiten", cs.onSurface, fit, Modifier.weight(1f)) { withFull { onEdit(it) } }
                SheetAction(Icons.Rounded.ContentCopy, "Duplizieren", cs.onSurface, fit, Modifier.weight(1f)) { withFull { onDraft(draftOf(it)) } }
                SheetAction(Icons.Rounded.EditCalendar, "Verschieben", cs.onSurface, fit, Modifier.weight(1f)) { onMove() }
                // Teilen asks: as text or as a calendar file (picked together 11A)
                SheetAction(Icons.Rounded.Share, "Teilen", cs.onSurface, fit, Modifier.weight(1f)) { shareAsk = true }
                SheetAction(Icons.Rounded.Delete, "Löschen", cs.error, fit, Modifier.weight(1f)) { onDelete() }
            }
        }
    }
}

@Composable
private fun SheetRow(icon: ImageVector, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.weight(1f).padding(start = 16.dp)) { content() }
    }
}

@Composable
private fun SheetAction(icon: ImageVector, label: String, tint: Color, fit: com.multiapp.ui.FitGroup, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.fillMaxHeight().clip(rs(14)).clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, null, Modifier.size(24.dp), tint = tint)
        // all words of the row shrink together until the longest one fits (picked 2026-12-23, 6A)
        com.multiapp.ui.FitText(label, Modifier.fillMaxWidth().padding(horizontal = 1.dp).padding(top = 4.dp), style = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 12.sp, letterSpacing = 0.sp), color = tint, group = fit)
    }
}

/** Day list for the big month grid: opens from below when a day is tapped (picked 2B, big grid). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DaySheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
        Column(Modifier.navigationBarsPadding().heightIn(min = 200.dp)) { content() }
    }
}

/**
 * The whole year (picked 5 A+B): [layout] 0 = all twelve small months on one screen, 1 = bigger months, two per row, scrolling.
 * Holidays green, Ferien and own periods blue, days with appointments shaded. Tapping a month opens it.
 */
@Composable
internal fun YearView(year: Int, layout: Int, events: List<Ev>, hol: Map<LocalDate, List<Holiday>>, hasBand: (LocalDate) -> Boolean,
                      weekStart: Int, onMonth: (YearMonth) -> Unit) {
    val evDays = remember(events, year) {
        val s = HashSet<LocalDate>()
        events.forEach { e ->
            var d = e.startDate; var n = 0
            while (!d.isAfter(e.endDate) && n < 400) { if (d.year == year) s.add(d); d = d.plusDays(1); n++ }
        }
        s
    }
    val green = Status.GUT.fg()
    val blue = Color(0xFF4A86E8)
    val months = (1..12).map { YearMonth.of(year, it) }
    if (layout == 0) {
        // 3 columns × 4 rows, all on one screen
        Column(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp)) {
            months.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    row.forEach { m ->
                        MiniMonth(m, small = true, evDays, hol, hasBand, weekStart, green, blue, Modifier.weight(1f).fillMaxHeight()) { onMonth(m) }
                    }
                }
            }
        }
    } else {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp)) {
            months.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { m ->
                        MiniMonth(m, small = false, evDays, hol, hasBand, weekStart, green, blue, Modifier.weight(1f)) { onMonth(m) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Legend(green, "Feiertag"); Legend(blue, "Ferien, Urlaub"); Legend(MaterialTheme.colorScheme.primary.copy(alpha = .25f), "Termine")
            }
            Spacer(Modifier.height(80.dp))
        }
    }
}

@Composable
private fun Legend(c: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(c))
        Text(label, Modifier.padding(start = 5.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MiniMonth(m: YearMonth, small: Boolean, evDays: Set<LocalDate>, hol: Map<LocalDate, List<Holiday>>, hasBand: (LocalDate) -> Boolean,
                      weekStart: Int, green: Color, blue: Color, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val today = LocalDate.now()
    val first = m.atDay(1)
    val lead = (first.dayOfWeek.value - weekStart + 7) % 7
    val cells = lead + m.lengthOfMonth()
    val rows = (cells + 6) / 7
    val fs = if (small) 8.sp else 11.sp
    Column(modifier.padding(3.dp).clip(rs(12)).clickable(onClick = onClick)
        .then(if (YearMonth.from(today) == m) Modifier.background(cs.secondaryContainer.copy(alpha = .45f)) else Modifier)
        .padding(horizontal = 3.dp, vertical = 4.dp)) {
        Text(m.month.getDisplayName(java.time.format.TextStyle.FULL, DE), fontSize = if (small) 11.sp else 14.sp, fontWeight = FontWeight.Medium,
            color = if (YearMonth.from(today) == m) cs.primary else cs.onSurface, modifier = Modifier.padding(start = 3.dp, bottom = 2.dp))
        if (!small) Row(Modifier.fillMaxWidth()) {
            val wd = listOf("M", "D", "M", "D", "F", "S", "S")
            (0..6).forEach { i -> Text(wd[(weekStart - 1 + i) % 7], Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 9.sp, color = cs.outline) }
        }
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth().then(if (small) Modifier.weight(1f) else Modifier)) {
                for (c in 0 until 7) {
                    val i = r * 7 + c - lead
                    Box(Modifier.weight(1f).then(if (small) Modifier.fillMaxHeight() else Modifier.aspectRatio(1f)).padding(0.5.dp), contentAlignment = Alignment.Center) {
                        if (i in 0 until m.lengthOfMonth()) {
                            val d = m.atDay(i + 1)
                            val h = hol[d].orEmpty().isNotEmpty()
                            val band = hasBand(d)
                            val ev = d in evDays
                            val bg = when {
                                d == today -> cs.primary
                                h -> green.copy(alpha = .28f)
                                band -> blue.copy(alpha = .24f)
                                ev -> cs.primary.copy(alpha = .16f)
                                else -> Color.Transparent
                            }
                            Box(Modifier.fillMaxSize().clip(rs(if (small) 3 else 6)).background(bg), contentAlignment = Alignment.Center) {
                                Text("${d.dayOfMonth}", fontSize = fs, maxLines = 1,
                                    fontWeight = if (ev || d == today) FontWeight.Bold else FontWeight.Normal,
                                    color = when {
                                        d == today -> cs.onPrimary
                                        h -> green
                                        d.dayOfWeek == DayOfWeek.SUNDAY -> cs.error
                                        else -> cs.onSurface
                                    })
                            }
                        }
                    }
                }
            }
        }
    }
}
