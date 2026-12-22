package com.multiapp.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.multiapp.data.Habit
import com.multiapp.data.HabitMath
import com.multiapp.data.Habits
import com.multiapp.ui.anz
import com.multiapp.ui.rs
import com.multiapp.ui.appear
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MonthFmt = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.GERMAN)
private val DayFmt = DateTimeFormatter.ofPattern("d. MMM", Locale.GERMAN)

/**
 * One habit on its own page (picked 7). [full] = A: numbers, strength curve, month calendar, half-year heatmap;
 * otherwise B: month calendar and the best streaks. Past days can be ticked in the calendar.
 */
@Composable
fun HabitDetail(h: Habit, full: Boolean, onEdit: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val today = LocalDate.now()
    val c = Color(h.color)
    // features 11C: a day's amount, note and „Übersprungen“
    var sheetDay by remember { mutableStateOf<LocalDate?>(null) }
    sheetDay?.let { d -> HabitDaySheet(h, d) { sheetDay = null } }
    BackHandler { onClose() }
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // picked look 15A: the page slides in from the right like the other detail pages
        Surface(Modifier.fillMaxSize().appear(), color = com.multiapp.ui.overPage(MaterialTheme.colorScheme.surface)) {
            Column(Modifier.systemBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") }
                    Column(Modifier.weight(1f)) {
                        Text((if (h.emoji.isNotBlank()) h.emoji + " " else "") + h.name, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                        if (h.goalText.isNotBlank()) Text(h.goalText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, "Bearbeiten") }
                }
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (full) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Num(Modifier.weight(1f), "${HabitMath.streak(h, today)}", if (h.per == 0) "Serie" else "Serie (${com.multiapp.ui.plural(2, HabitMath.streakUnit(h))})", c)
                            Num(Modifier.weight(1f), "${HabitMath.best(h, today)}", "Rekord", c)
                            Num(Modifier.weight(1f), "${(HabitMath.strength(h, today) * 100).toInt()} %", "Stärke", c)
                        }
                        Card("Stärke, letzte 90 Tage") { StrengthCurve(HabitMath.strengthSeries(h, today.minusDays(89), today), c) }
                    }
                    Card("Kalender") { MonthGrid(h, c, today, onLong = { sheetDay = it }) { d -> if (h.measurable) sheetDay = d else Habits.toggleToday(ctx, h.id, d) } }
                    // notes of the last days (features 11C)
                    val notes = h.dayNotes.entries.sortedByDescending { it.key }.take(5)
                    if (notes.isNotEmpty()) Card("Notizen") {
                        notes.forEach { (e, t) ->
                            Row(Modifier.fillMaxWidth().clickable { sheetDay = LocalDate.ofEpochDay(e) }.padding(vertical = 5.dp)) {
                                Text(LocalDate.ofEpochDay(e).format(DayFmt), Modifier.width(64.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(t, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    if (full) Card("Letztes halbes Jahr") { Heatmap(h, c, today) }
                    else Card("Längste Serien") {
                        val runs = HabitMath.bestRuns(h, today)
                        if (runs.isEmpty()) Text("Noch keine Serie", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        runs.forEachIndexed { i, r ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("${i + 1}.", Modifier.width(28.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(anz(r.first, HabitMath.streakUnit(h)), Modifier.weight(1f), fontWeight = FontWeight.Medium)
                                Text("${r.second.format(DayFmt)} – ${r.third.format(DayFmt)}", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Text(if (h.measurable) "Tippe auf einen Tag für die Menge, die Notiz oder „Übersprungen“." else "Tippe auf einen Tag, um ihn abzuhaken oder den Haken wegzunehmen. Lange drücken: Notiz zum Tag oder „Übersprungen“.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun Num(m: Modifier, value: String, label: String, c: Color) {
    Column(m.clip(rs(16)).background(c.copy(alpha = .14f)).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(rs(18)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(14.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 8.dp))
        content()
    }
}

@Composable
private fun StrengthCurve(values: List<Float>, c: Color) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.fillMaxWidth().height(110.dp)) {
        val w = size.width; val hgt = size.height
        listOf(0f, .5f, 1f).forEach { y -> drawLine(grid.copy(alpha = .5f), Offset(0f, hgt * (1 - y)), Offset(w, hgt * (1 - y)), 1f) }
        if (values.size < 2) return@Canvas
        val step = w / (values.size - 1)
        val line = Path(); val fill = Path()
        values.forEachIndexed { i, v ->
            val x = i * step; val y = hgt * (1 - v.coerceIn(0f, 1f))
            if (i == 0) { line.moveTo(x, y); fill.moveTo(x, hgt); fill.lineTo(x, y) } else { line.lineTo(x, y); fill.lineTo(x, y) }
        }
        fill.lineTo(w, hgt); fill.close()
        drawPath(fill, c.copy(alpha = .15f))
        drawPath(line, c, style = Stroke(width = 3.dp.toPx()))
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MonthGrid(h: Habit, c: Color, today: LocalDate, onLong: (LocalDate) -> Unit = {}, onToggle: (LocalDate) -> Unit) {
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    val first = LocalDate.ofEpochDay(minOf(h.created, h.done.minOrNull() ?: h.created))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { month = month.minusMonths(1) }, enabled = month.atEndOfMonth() >= first) { Icon(Icons.Rounded.ChevronLeft, "Voriger Monat") }
        Text(month.format(MonthFmt).replaceFirstChar { it.uppercase() }, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Medium)
        IconButton(onClick = { month = month.plusMonths(1) }, enabled = month < YearMonth.from(today)) { Icon(Icons.Rounded.ChevronRight, "Nächster Monat") }
    }
    Row(Modifier.fillMaxWidth()) {
        listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So").forEach {
            Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    val lead = month.atDay(1).dayOfWeek.value - 1
    val cells = lead + month.lengthOfMonth()
    for (row in 0 until (cells + 6) / 7) {
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            for (col in 0 until 7) {
                val i = row * 7 + col - lead
                Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp), contentAlignment = Alignment.Center) {
                    if (i in 0 until month.lengthOfMonth()) {
                        val d = month.atDay(i + 1)
                        val done = h.doneOn(d)
                        val future = d.isAfter(today)
                        val paused = h.pausedOn(d) && !done
                        val due = h.due(d) && !paused
                        Box(Modifier.fillMaxSize().clip(CircleShape)
                            .then(when {
                                done -> Modifier.background(c)
                                paused -> Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                due && !future -> Modifier.border(1.5.dp, c.copy(alpha = .5f), CircleShape)
                                else -> Modifier
                            })
                            .then(if (future) Modifier else Modifier.combinedClickable(onClick = { onToggle(d) }, onLongClick = { onLong(d) })),
                            contentAlignment = Alignment.Center) {
                            // a small dot: there is a note for the day
                            if (h.noteOn(d) != null) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(5.dp).clip(CircleShape)
                                .background(if (done) onColor(c) else c))
                            Text("${d.dayOfMonth}", style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal,
                                color = when {
                                    done -> onColor(c)
                                    future || paused -> MaterialTheme.colorScheme.outline
                                    else -> MaterialTheme.colorScheme.onSurface
                                })
                        }
                    }
                }
            }
        }
    }
}

/** 26 weeks × 7 days, newest on the right; darker = done. */
@Composable
private fun Heatmap(h: Habit, c: Color, today: LocalDate) {
    val end = today.plusDays((7 - today.dayOfWeek.value).toLong())
    val start = end.minusWeeks(26).plusDays(1)
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (w in 0 until 26) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (dow in 0 until 7) {
                    val d = start.plusDays((w * 7 + dow).toLong())
                    val col = when {
                        d.isAfter(today) -> Color.Transparent
                        h.doneOn(d) -> c
                        h.pausedOn(d) -> empty.copy(alpha = .5f)
                        h.due(d) -> empty
                        else -> empty.copy(alpha = .35f)
                    }
                    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(rs(2)).background(col))
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text(start.format(DayFmt), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("heute", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
