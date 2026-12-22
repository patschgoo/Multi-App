@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.multiapp.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material.icons.rounded.WorkHistory
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.Alarm
import com.multiapp.data.AlarmRepeat
import com.multiapp.data.Clock
import com.multiapp.ui.Choice
import com.multiapp.ui.ChoiceSheet
import com.multiapp.ui.DatePick
import com.multiapp.ui.TimePick
import com.multiapp.ui.rs
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val fRepDay = DateTimeFormatter.ofPattern("EE, d. MMM", Locale.GERMANY)

/** Name of an alarm's repeat type, for the chooser row. */
internal fun repeatTypeName(r: Int, every: Int): String = when (r) {
    AlarmRepeat.WEEKS -> if (every == 1) "Jede Woche" else "Alle $every Wochen"
    AlarmRepeat.SHIFTS -> "Schichtplan"
    AlarmRepeat.DAYS -> if (every == 1) "Jeden Tag" else "Alle $every Tage"
    else -> "Wochentage"
}

/**
 * Features 12: the „Wiederholen“ part of the alarm editor. A row opens a chooser (Wochentage, Alle paar Wochen,
 * Schichtplan, Alle paar Tage); [weekdays] draws the old day circles + chips for the first type and the day circles for N weeks.
 */
@Composable
internal fun AlarmRepeatEditor(a: Alarm, color: Color, onChange: (Alarm) -> Unit, weekdays: @Composable (showChips: Boolean) -> Unit) {
    var choose by remember { mutableStateOf(false) }
    var pickFrom by remember { mutableStateOf(false) }
    val from = a.from?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now()
    Row(Modifier.fillMaxWidth().clip(rs(12)).clickable { choose = true }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Repeat, null, tint = color)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Wiederholen", style = MaterialTheme.typography.titleSmall)
            Text(repeatTypeName(a.repeat, a.every), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = { choose = true }) { Text("Ändern") }
    }
    when (a.repeat) {
        AlarmRepeat.WEEKS -> {
            weekdays(false)
            Stepper("Alle", a.every, if (a.every == 1) "Woche" else "Wochen", 1..12) { onChange(a.copy(every = it)) }
            FromRow("Ab Woche vom " + AlarmRepeat.monday(from).format(fRepDay)) { pickFrom = true }
        }
        AlarmRepeat.DAYS -> {
            Stepper("Alle", a.every, if (a.every == 1) "Tag" else "Tage", 1..60) { onChange(a.copy(every = it)) }
            FromRow("Ab " + from.format(fRepDay)) { pickFrom = true }
        }
        AlarmRepeat.SHIFTS -> {
            ShiftEditor(a, color, onChange)
            FromRow("Erster Tag des Musters: " + from.format(fRepDay)) { pickFrom = true }
        }
        else -> weekdays(true)
    }
    if (choose) ChoiceSheet("Wiederholen", listOf(
        Choice(AlarmRepeat.WEEKDAYS, "Wochentage", Icons.Rounded.CalendarMonth, "Jede Woche an den gewählten Tagen, oder einmal"),
        Choice(AlarmRepeat.WEEKS, "Alle paar Wochen", Icons.Rounded.ViewWeek, "Z. B. alle 2 Wochen Mo und Mi, ab einer Startwoche"),
        Choice(AlarmRepeat.SHIFTS, "Schichtplan", Icons.Rounded.WorkHistory, "Z. B. 3 Früh · 3 Spät · 2 frei, mit eigener Zeit je Schicht"),
        Choice(AlarmRepeat.DAYS, "Alle paar Tage", Icons.Rounded.Event, "Z. B. alle 3 Tage ab einem Datum"),
    ), a.repeat, onDismiss = { choose = false }) { r ->
        val start = a.from ?: LocalDate.now().toEpochDay()
        onChange(when (r) {
            AlarmRepeat.WEEKS -> a.copy(repeat = r, date = null, from = start, every = a.every.coerceIn(2, 12),
                days = a.days.ifEmpty { setOf(LocalDate.ofEpochDay(start).dayOfWeek.value) })
            AlarmRepeat.DAYS -> a.copy(repeat = r, date = null, from = start, every = a.every.coerceIn(2, 60))
            AlarmRepeat.SHIFTS -> a.copy(repeat = r, date = null, from = start, shifts = a.shifts.ifEmpty {
                AlarmRepeat.DEFAULT_SHIFTS.map { s -> if (s.off) s else s.copy(time = if (s.label == "Spät") 12 * 60 + 30 else a.hour * 60 + a.minute) }
            })
            else -> a.copy(repeat = AlarmRepeat.WEEKDAYS)
        })
    }
    if (pickFrom) DatePick(from, onDismiss = { pickFrom = false }) { d -> onChange(a.copy(from = d.toEpochDay(), skip = null)) }
}

/** The grey line under the repeat part: what it does and the next rings. */
internal fun repeatHint(a: Alarm): String {
    if (a.repeat == AlarmRepeat.WEEKDAYS) return when {
        a.date != null -> "Klingelt einmal an diesem Tag."
        a.days.isEmpty() -> "Ohne Tage klingelt er einmal und schaltet sich dann aus."
        else -> "Klingelt " + Clock.daysLabel(a.copy(on = true)) + "."
    }
    if (!AlarmRepeat.canRing(a.repeat, a.shifts)) return "Im Muster ist kein Tag zum Wecken."
    // the next three rings by the rule (skip, holidays and Urlaub as set below)
    val out = mutableListOf<String>()
    var t = java.time.LocalDateTime.now()
    repeat(3) {
        val n = runCatching { Clock.next(a.copy(on = true, snoozeUntil = null), t) }.getOrNull() ?: return@repeat
        out += n.format(fRepDay) + " " + n.toLocalTime().toString().take(5) +
            (if (a.repeat == AlarmRepeat.SHIFTS) AlarmRepeat.shiftOn(a.from?.let { LocalDate.ofEpochDay(it) }, a.shifts, n.toLocalDate())?.label?.let { " ($it)" } ?: "" else "")
        t = n
    }
    return if (out.isEmpty()) "Klingelt in den nächsten zwei Jahren nicht." else "Nächste: " + out.joinToString(" · ")
}

@Composable
private fun FromRow(text: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(rs(12)).clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Event, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text("Ändern", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun Stepper(before: String, value: Int, after: String, range: IntRange, onValue: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(before, style = MaterialTheme.typography.bodyLarge)
        IconButton(onClick = { onValue((value - 1).coerceIn(range)) }, enabled = value > range.first) { Icon(Icons.Rounded.Remove, "Weniger") }
        Text("$value", style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { onValue((value + 1).coerceIn(range)) }, enabled = value < range.last) { Icon(Icons.Rounded.Add, "Mehr") }
        Text(after, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Blocks of the shift pattern: name, number of days, own time or „frei“; a strip shows two cycles. */
@Composable
private fun ShiftEditor(a: Alarm, color: Color, onChange: (Alarm) -> Unit) {
    var timeFor by remember { mutableStateOf<Int?>(null) }
    val list = a.shifts
    fun set(i: Int, s: AlarmRepeat.Shift) = onChange(a.copy(shifts = list.toMutableList().also { it[i] = s }))
    // preview: the next 14 days from the start, one cell per day
    val from = a.from?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now()
    val today = LocalDate.now().let { if (it.isBefore(from)) from else it }
    val alt = MaterialTheme.colorScheme.tertiary
    val workBlocks = list.filter { !it.off }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        (0 until 14).forEach { k ->
            val d = today.plusDays(k.toLong())
            val s = AlarmRepeat.shiftOn(a.from?.let { LocalDate.ofEpochDay(it) }, list, d)
            val c = when {
                s == null || s.off -> MaterialTheme.colorScheme.surfaceContainerHighest
                workBlocks.indexOf(s) % 2 == 0 -> color
                else -> alt
            }
            Box(Modifier.weight(1f).height(22.dp).clip(rs(4)).background(c)
                .semantics { contentDescription = d.format(fRepDay) + ": " + (s?.label ?: "–") })
        }
    }
    list.forEachIndexed { i, s ->
        Surface(shape = rs(14), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
            Column(Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(s.label, { set(i, s.copy(label = it.take(30))) }, label = { Text("Schicht") }, singleLine = true,
                        modifier = Modifier.weight(1f))
                    IconButton(onClick = { onChange(a.copy(shifts = list.filterIndexed { j, _ -> j != i })) }, enabled = list.size > 1) {
                        Icon(Icons.Rounded.Close, "Block entfernen")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { set(i, s.copy(days = (s.days - 1).coerceAtLeast(1))) }, enabled = s.days > 1) { Icon(Icons.Rounded.Remove, "Ein Tag weniger") }
                    Text("${s.days} ${if (s.days == 1) "Tag" else "Tage"}", style = MaterialTheme.typography.bodyLarge)
                    IconButton(onClick = { set(i, s.copy(days = (s.days + 1).coerceAtMost(60))) }, enabled = s.days < 60) { Icon(Icons.Rounded.Add, "Ein Tag mehr") }
                    Spacer(Modifier.weight(1f))
                    Row(Modifier.clip(rs(12)).clickable { set(i, s.copy(off = !s.off)) }.padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(s.off, { set(i, s.copy(off = it)) })
                        Text("frei")
                    }
                }
                if (!s.off) Row(Modifier.fillMaxWidth().clip(rs(12)).clickable { timeFor = i }.padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Schedule, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text(s.time?.let { "Weckt um %02d:%02d".format(it / 60, it % 60) } ?: "Weckt um ${a.time} (Weckzeit oben)",
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (s.time != null) TextButton(onClick = { set(i, s.copy(time = null)) }) { Text("Wie oben") }
                }
            }
        }
    }
    if (list.size < 20) TextButton(onClick = { onChange(a.copy(shifts = list + AlarmRepeat.Shift("Schicht", 1, a.hour * 60 + a.minute))) }) {
        Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("Block hinzufügen")
    }
    timeFor?.let { i ->
        val s = list.getOrNull(i)
        if (s == null) timeFor = null
        else TimePick(s.time?.let { LocalTime.of(it / 60, it % 60) } ?: LocalTime.of(a.hour, a.minute), onDismiss = { timeFor = null }) { t ->
            set(i, s.copy(time = t.hour * 60 + t.minute))
        }
    }
}
