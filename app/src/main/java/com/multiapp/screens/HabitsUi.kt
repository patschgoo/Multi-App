package com.multiapp.screens

import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import com.multiapp.ui.thingOuter
import com.multiapp.ui.listMove
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.Habit
import com.multiapp.ui.rowActions
import com.multiapp.data.HabitMath
import com.multiapp.data.Habits
import com.multiapp.data.Store
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.EmptyState
import com.multiapp.ui.TimePick
import com.multiapp.ui.choice
import com.multiapp.ui.de
import com.multiapp.ui.rs
import java.time.LocalDate
import java.time.LocalTime
import androidx.compose.ui.graphics.luminance

private val HabitColors = listOf(0xFF2E7D5B, 0xFF3755C3, 0xFFD9622B, 0xFFB07D00, 0xFF7B4FBB, 0xFFC2185B, 0xFF00838F, 0xFF5D5E67).map { it.toInt() }
private val HabitEmojis = listOf("💧", "🏃", "📖", "🧘", "🦷", "💊", "🥗", "😴", "🚭", "✍️", "🎸", "🧹")
private val DayLetters = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

/** Habits picked by long-press (the bars live in Aufgaben's screen). */
object HabitSel {
    var picked by androidx.compose.runtime.mutableStateOf(setOf<Long>())
    val on get() = picked.isNotEmpty()
    fun toggle(id: Long) { picked = if (id in picked) picked - id else picked + id }
}

/** "Gewohnheiten" in Aufgaben: tick today, see the last week, streaks. */
@Composable
fun HabitsPane(modifier: Modifier, onEdit: (Habit) -> Unit) {
    val ctx = LocalContext.current
    val today = LocalDate.now()
    // picked 7: tapping can open a detail page (Einstellungen › Aufgaben › Gewohnheit antippen öffnet)
    var detail by remember { mutableStateOf<Long?>(null) }
    detail?.let { id -> Store.habits.firstOrNull { it.id == id }?.let { h -> HabitDetail(h, full = Store.look.habitTap == 1, onEdit = { detail = null; onEdit(h) }) { detail = null } } }
    val list = Store.habits.sortedWith(compareBy<Habit>({ it.paused }, { !it.openOn(today) }, { it.name.lowercase() }))
    val two = Store.prefs.views.habitsTwo
    fun open(h: Habit) { if (HabitSel.on) HabitSel.toggle(h.id) else if (Store.look.habitTap == 0) onEdit(h) else detail = h.id }
    PinchBox(modifier, onStep = { d -> stepTwo(two, d)?.let { n -> setViews { copy(habitsTwo = n) }; perRow(if (n) 2 else 1) } }) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 6.dp, bottom = 96.dp)) {
        if (list.isEmpty()) item {
            // picked look 8A: the same word as the + button
            EmptyState(Icons.Rounded.LocalFireDepartment, Color(0xFFD9622B), "Noch keine Gewohnheiten",
                "Wasser trinken, lesen, laufen: einmal am Tag abhaken und die Serie wachsen sehen.",
                action = "+ Gewohnheit", onAction = { onEdit(Habit(name = "")) })
        } else item {
            val due = list.count { !it.paused && it.counts(today) }
            val done = list.count { !it.paused && it.counts(today) && it.doneOn(today) }
            com.multiapp.ui.SectionHeader(if (due == 0) "Heute ist nichts fällig" else "Heute $done von $due erledigt")
        }
        if (two) items(list.chunked(2), key = { it.first().id }) { pair ->
            Row(Modifier.listMove(this).fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { h -> HabitTile(h, today, Modifier.weight(1f).fillMaxHeight(), { Habits.toggleToday(ctx, h.id, it) }) { open(h) } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        } else items(list, key = { it.id }) { h -> HabitCard(h, today, Modifier.listMove(this), { Habits.toggleToday(ctx, h.id, it) }) { open(h) } }
    }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HabitCard(h: Habit, today: LocalDate, modifier: Modifier = Modifier, onToggle: (LocalDate) -> Unit, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    val c = Color(h.color)
    val streak = HabitMath.streak(h, today)
    val sel = h.id in HabitSel.picked
    // features 11C: amount of a measurable habit, and the day sheet (Notiz, Übersprungen)
    var amountDay by remember { mutableStateOf<LocalDate?>(null) }
    var sheetDay by remember { mutableStateOf<LocalDate?>(null) }
    amountDay?.let { d -> HabitDaySheet(h, d) { amountDay = null } }
    sheetDay?.let { d -> HabitDaySheet(h, d) { sheetDay = null } }
    fun tap(d: LocalDate) { if (h.measurable) amountDay = d else onToggle(d) }
    Box(modifier.thingOuter()) {
    // TalkBack (picked look 16A): the whole card at once, its actions in the actions menu
    com.multiapp.ui.ThingSurface(sel, modifier = Modifier.combinedClickable(onClick = onOpen, onLongClick = { HabitSel.toggle(h.id) }).rowActions(
        (if (h.doneOn(today)) "Heute nicht erledigt" else "Heute abhaken") to { tap(today) },
        "Notiz zu heute" to { sheetDay = today },
        "Auswählen" to { HabitSel.toggle(h.id) },
    )) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(c.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
                    if (h.emoji.isNotBlank()) Text(h.emoji, style = MaterialTheme.typography.titleMedium)
                    else Icon(Icons.Rounded.LocalFireDepartment, null, tint = c)
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(h.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val parts = buildList {
                        if (h.paused) add("pausiert")
                        if (h.skippedOn(today) && !h.doneOn(today)) add("heute übersprungen")
                        if (h.measurable) add("${HabitMath.num(h.amountOn(today))} von ${HabitMath.num(h.goal)}${if (h.unit.isNotBlank()) " " + h.unit else ""}")
                        if (h.per != 0) add("${h.times}× pro ${if (h.per == 1) "Woche" else "Monat"} · ${if (h.per == 1) "diese Woche" else "diesen Monat"} ${h.countIn(today)} von ${h.times}")
                        add(if (streak > 0) "🔥 ${com.multiapp.ui.anz(streak, HabitMath.streakUnit(h))} in Folge" else "Noch keine Serie")
                        val best = HabitMath.best(h, today)
                        if (best > streak) add("Rekord $best")
                        add("${(HabitMath.rate(h, today) * 100).toInt()} % in 30 Tagen")
                    }
                    Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                }
                HabitRing(h, today, sel, onAmount = { amountDay = today }) { onToggle(today) }
            }
            HabitWeek(h, today, onDay = ::tap) { sheetDay = it }
        }
    }
    }
}

/** The circle for today: ticks it, asks for the amount, or takes a skipped day back; while selecting the usual circle. */
@Composable
private fun HabitRing(h: Habit, today: LocalDate, sel: Boolean, onAmount: () -> Unit, onToggle: () -> Unit) {
    val ctx = LocalContext.current
    val c = Color(h.color)
    val done = h.doneOn(today)
    val skipped = h.skippedOn(today) && !done
    val dueToday = h.due(today) && !skipped
    // while selecting, the circle takes the tick's place (same side as every list)
    if (HabitSel.on) com.multiapp.ui.SelCircle(sel, Modifier.padding(10.dp))
    else Box(Modifier.size(44.dp).clip(CircleShape).then(if (done) Modifier.background(c) else Modifier.border(2.dp, if (dueToday) c else MaterialTheme.colorScheme.outlineVariant, CircleShape))
        .choice(if (skipped) "Heute übersprungen, tippen nimmt es zurück" else if (done) "Heute erledigt" else "Heute abhaken", done) {
            if (skipped) { com.multiapp.data.Habits.upsert(ctx, HabitMath.setSkipped(h, today, false)); return@choice }
            if (h.measurable) { onAmount(); return@choice }
            if (!done) com.multiapp.data.Feel.tick(ctx)
            onToggle()
            if (!done && Store.habits.filter { !it.paused && it.counts(today) }.all { it.id == h.id || it.doneOn(today) }) com.multiapp.data.Feel.celebrate()
        }, contentAlignment = Alignment.Center) {
        if (done) Icon(Icons.Rounded.Check, null, tint = onColor(c))
        else if (h.measurable && h.amountOn(today) > 0) Text(HabitMath.num(h.amountOn(today)), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        else if (skipped) Icon(Icons.Rounded.SkipNext, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        else if (!dueToday) Text("frei", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The last seven days as circles: tap to fix a forgotten day, hold for its note. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HabitWeek(h: Habit, today: LocalDate, onDay: (LocalDate) -> Unit, onHold: (LocalDate) -> Unit) {
    val c = Color(h.color)
    // the last seven days, evenly spaced over the width; tap to fix a forgotten day
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        (6 downTo 0).forEach { back ->
            val d = today.minusDays(back.toLong())
            val done = h.doneOn(d)
            val pausedDay = h.pausedOn(d) && !done
            val due = h.due(d) && !pausedDay
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(DayLetters[d.dayOfWeek.value - 1], style = MaterialTheme.typography.labelSmall,
                    color = if (back == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (back == 0) FontWeight.Bold else FontWeight.Normal)
                Box(Modifier.padding(top = 3.dp).size(26.dp).clip(CircleShape)
                    .then(when {
                        done -> Modifier.background(c)
                        // paused (holiday): grey, doesn't break the streak
                        pausedDay -> Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        due -> Modifier.border(1.5.dp, c.copy(alpha = .5f), CircleShape)
                        else -> Modifier.background(MaterialTheme.colorScheme.surfaceContainer)
                    })
                    .combinedClickable(onClick = { onDay(d) }, onLongClick = { onHold(d) }), contentAlignment = Alignment.Center) {
                    Text("${d.dayOfMonth}", style = MaterialTheme.typography.labelSmall,
                        color = when { done -> onColor(c); pausedDay -> MaterialTheme.colorScheme.outline; else -> MaterialTheme.colorScheme.onSurface })
                }
            }
        }
    }
}

/** Two fingers between one and two per row: together two, apart one. */
internal fun stepTwo(two: Boolean, d: Int): Boolean? = (d > 0).takeIf { it != two }

/** 2 per row: symbol and today's circle on top, name, streak, the week as small bars (a tap on them shows the days). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun HabitTile(h: Habit, today: LocalDate, modifier: Modifier, onToggle: (LocalDate) -> Unit, onOpen: () -> Unit) {
    val c = Color(h.color)
    val sel = h.id in HabitSel.picked
    var amountDay by remember { mutableStateOf<LocalDate?>(null) }
    var sheetDay by remember { mutableStateOf<LocalDate?>(null) }
    var week by remember { mutableStateOf(false) }
    amountDay?.let { d -> HabitDaySheet(h, d) { amountDay = null } }
    sheetDay?.let { d -> HabitDaySheet(h, d) { sheetDay = null } }
    fun tap(d: LocalDate) { if (h.measurable) amountDay = d else onToggle(d) }
    if (week) com.multiapp.ui.AppSheet(onDismissRequest = { week = false }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text(h.name, style = MaterialTheme.typography.titleLarge)
            Text("Einen Tag antippen hakt ihn ab, gedrückt halten öffnet Notiz und Überspringen.", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            HabitWeek(h, today, onDay = ::tap) { sheetDay = it }
        }
    }
    Surface(shape = rs(18), color = if (sel) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = modifier.clip(rs(18)).combinedClickable(onClick = onOpen, onLongClick = { HabitSel.toggle(h.id) }).rowActions(
            (if (h.doneOn(today)) "Heute nicht erledigt" else "Heute abhaken") to { tap(today) },
            "Notiz zu heute" to { sheetDay = today },
            "Die letzten sieben Tage" to { week = true },
            "Auswählen" to { HabitSel.toggle(h.id) },
        )) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(c.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
                    if (h.emoji.isNotBlank()) Text(h.emoji, style = MaterialTheme.typography.titleMedium)
                    else Icon(Icons.Rounded.LocalFireDepartment, null, tint = c)
                }
                HabitRing(h, today, sel, onAmount = { amountDay = today }) { onToggle(today) }
            }
            Text(h.name, Modifier.padding(top = 8.dp), fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val streak = HabitMath.streak(h, today)
            Text(when {
                h.paused -> "pausiert"
                h.measurable -> "${HabitMath.num(h.amountOn(today))} von ${HabitMath.num(h.goal)}${if (h.unit.isNotBlank()) " " + h.unit else ""}"
                streak > 0 -> "🔥 ${com.multiapp.ui.anz(streak, HabitMath.streakUnit(h))} in Folge"
                else -> "Noch keine Serie"
            }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().clip(rs(8)).clickable(onClickLabel = "Die letzten sieben Tage") { week = true }.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (6 downTo 0).forEach { back ->
                    val d = today.minusDays(back.toLong())
                    Box(Modifier.weight(1f).height(7.dp).clip(CircleShape).background(when {
                        h.doneOn(d) -> c
                        h.due(d) && !h.pausedOn(d) -> c.copy(alpha = .28f)
                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                    }))
                }
            }
        }
    }
}

/** New or changed habit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitDialog(start: Habit, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val isNew = Store.habits.none { it.id == start.id }
    var name by remember { mutableStateOf(start.name) }
    var emoji by remember { mutableStateOf(start.emoji) }
    var color by remember { mutableIntStateOf(start.color) }
    var days by remember { mutableStateOf(start.days) }
    var remind by remember { mutableStateOf(start.remind) }
    var paused by remember { mutableStateOf(start.paused) }
    // features 11C: Ja/Nein or Messbar, and how often
    var measurable by remember { mutableStateOf(start.measurable) }
    var goal by remember { mutableStateOf(if (start.measurable) HabitMath.num(start.goal) else "") }
    var unit by remember { mutableStateOf(start.unit) }
    var per by remember { mutableIntStateOf(start.per) }
    var times by remember { mutableIntStateOf(start.times) }
    var pickTime by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val askNotif = com.multiapp.ui.rememberNotificationAsk()
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(if (isNew) "Neue Gewohnheit" else "Gewohnheit") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name, z. B. 2 Liter trinken") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Symbol", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    HabitEmojis.forEach { e ->
                        Box(Modifier.size(38.dp).clip(CircleShape).then(if (emoji == e) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
                            .choice(e, emoji == e) { emoji = if (emoji == e) "" else e }, contentAlignment = Alignment.Center) { Text(e) }
                    }
                }
                Text("Farbe", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    HabitColors.forEach { col ->
                        Box(Modifier.size(28.dp).clip(CircleShape).background(Color(col))
                            .then(if (col == color) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                            .choice("Farbe", col == color) { color = col })
                    }
                }
                Text("Art", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!measurable, { measurable = false }, label = { Text("Ja/Nein") }, modifier = Modifier.weight(1f))
                    FilterChip(measurable, { measurable = true }, label = { Text("Messbar") }, modifier = Modifier.weight(1f))
                }
                if (measurable) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(goal, { v -> goal = v.filter { it.isDigit() || it == ',' || it == '.' }.take(7) }, Modifier.weight(1f),
                        label = { Text("Ziel pro Tag") }, singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                    OutlinedTextField(unit, { unit = it.take(12) }, Modifier.weight(1f), label = { Text("Einheit, z. B. l") }, singleLine = true)
                }
                Text("Wie oft", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "An Tagen", 1 to "Pro Woche", 2 to "Pro Monat").forEach { (k, l) ->
                        FilterChip(per == k, { per = k; if (k == 1) times = times.coerceIn(1, 7) }, label = { com.multiapp.ui.FitText(l) }, modifier = Modifier.weight(1f))
                    }
                }
                if (per != 0) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { times = (times - 1).coerceAtLeast(1) }) { Icon(Icons.Rounded.Remove, "Weniger") }
                    Text("${times}× pro ${if (per == 1) "Woche" else "Monat"}", Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Medium)
                    IconButton(onClick = { times = (times + 1).coerceAtMost(if (per == 1) 7 else 31) }) { Icon(Icons.Rounded.Add, "Mehr") }
                }
                if (per != 0) Text("An welchem Tag ist egal; die Serie zählt ${if (per == 1) "Wochen" else "Monate"}, in denen das Ziel erreicht ist.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (per == 0) Text("An welchen Tagen?", style = MaterialTheme.typography.labelLarge)
                if (per == 0) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    DayLetters.forEachIndexed { i, l ->
                        val on = days.isEmpty() || (i + 1) in days
                        Box(Modifier.size(34.dp).clip(CircleShape).background(if (on) Color(color) else MaterialTheme.colorScheme.surfaceContainer)
                            .choice(l, on) {
                                val all = if (days.isEmpty()) (1..7).toSet() else days
                                val n = if ((i + 1) in all) all - (i + 1) else all + (i + 1)
                                days = if (n.size == 7 || n.isEmpty()) emptySet() else n
                            }, contentAlignment = Alignment.Center) {
                            Text(l, style = MaterialTheme.typography.labelSmall, color = if (on) onColor(Color(color)) else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                if (per == 0) Text(if (days.isEmpty()) "Jeden Tag" else "${days.size}× pro Woche, an den übrigen Tagen ist frei (die Serie reißt nicht)",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Notifications, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text("Erinnerung")
                        Text(remind?.let { "täglich um ${LocalTime.of(it / 60, it % 60).de()}, wenn noch offen" } ?: "aus",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(remind != null, { on -> if (on) pickTime = true else remind = null })
                }
                if (!isNew) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Pausieren")
                        Text("z. B. im Urlaub: keine Erinnerung, die Serie bleibt", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(paused, { paused = it })
                }
                if (!isNew) TextButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error); Spacer(Modifier.width(6.dp))
                    Text("Gewohnheit löschen", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            val goalV = goal.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
            TextButton(enabled = name.isNotBlank() && (!measurable || goalV != null), onClick = {
                val cur = Store.habits.firstOrNull { it.id == start.id } ?: start
                var n = cur.withPause(paused).copy(name = name.trim(), emoji = emoji, color = color, days = days, remind = remind,
                    measurable = measurable, goal = goalV ?: cur.goal, unit = unit.trim(), per = per, times = times)
                // a new goal: the days are done again by their amounts
                if (measurable && cur.measurable && goalV != null && goalV != cur.goal)
                    n = n.copy(done = n.done.filter { e -> n.amounts[e]?.let { it >= goalV } ?: true }.toSet() + n.amounts.filter { it.value >= goalV }.keys)
                Habits.upsert(ctx, n)
                if (remind != null) askNotif()
                onDone()
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Abbrechen") } },
    )
    if (pickTime) TimePick(remind?.let { LocalTime.of(it / 60, it % 60) } ?: LocalTime.of(20, 0), { pickTime = false }) { t -> remind = t.hour * 60 + t.minute }
    if (confirmDelete) ConfirmDialog("In den Papierkorb?", "„${start.name}“ kommt mit allen abgehakten Tagen für 30 Tage in den Papierkorb.", onDismiss = { confirmDelete = false }) {
        deleteHabits(ctx, listOf(Store.habits.firstOrNull { it.id == start.id } ?: start)); onDone()
    }
}

/** Deletes habits with all ticked days; „Rückgängig“ brings them back. */
internal fun deleteHabits(ctx: android.content.Context, gone: List<Habit>) {
    gone.forEach { Habits.delete(ctx, it.id) }
    com.multiapp.ui.Undo.show(if (gone.size == 1) "Gewohnheit gelöscht" else "${com.multiapp.ui.anz(gone.size, "Gewohnheit")} gelöscht") {
        gone.forEach { h -> Store.itemTrash.firstOrNull { it.src == h.id && it.kind == com.multiapp.data.ItemTrash.Kind.HABIT }?.let { com.multiapp.data.ItemTrash.drop(it.id) }; Habits.upsert(ctx, h) }
    }
}

/** Dark text/ticks on light habit colours, white on dark ones. */
internal fun onColor(c: Color): Color = if (c.luminance() > 0.5f) Color(0xFF1A1B21) else Color.White


/**
 * One day of a habit (features 11C): Erledigt or the amount, a note for the day, „Übersprungen“ (doesn't count,
 * doesn't break the streak). Saved when it closes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HabitDaySheet(h0: Habit, day: LocalDate, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val h = Store.habits.firstOrNull { it.id == h0.id } ?: h0
    val c = Color(h.color)
    var amount by remember { mutableStateOf(if (h.measurable) HabitMath.num(h.amountOn(day)) else "") }
    var done by remember { mutableStateOf(h.doneOn(day)) }
    var note by remember { mutableStateOf(h.noteOn(day).orEmpty()) }
    var skip by remember { mutableStateOf(h.skippedOn(day)) }
    fun save() {
        var n = Store.habits.firstOrNull { it.id == h.id } ?: h
        n = HabitMath.setSkipped(n, day, skip)
        if (!skip) n = if (n.measurable) HabitMath.setAmount(n, day, amount.replace(',', '.').toDoubleOrNull() ?: 0.0)
            else if (n.doneOn(day) != done) HabitMath.toggle(n, day) else n
        n = HabitMath.setNote(n, day, note)
        if (n != h) { if (!h.doneOn(day) && n.doneOn(day)) com.multiapp.data.Feel.tick(ctx); Habits.upsert(ctx, n) }
        onClose()
    }
    com.multiapp.ui.AppSheet(onDismissRequest = { save() }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${h.name} · ${day.format(java.time.format.DateTimeFormatter.ofPattern("EE d. MMM", java.util.Locale.GERMANY))}",
                style = MaterialTheme.typography.titleMedium)
            if (h.measurable) {
                Text("Menge (Ziel ${HabitMath.num(h.goal)}${if (h.unit.isNotBlank()) " " + h.unit else ""})", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                val step = if (h.goal <= 5) 0.5 else if (h.goal <= 50) 1.0 else 10.0
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { val v = (amount.replace(',', '.').toDoubleOrNull() ?: 0.0) - step; amount = HabitMath.num(v.coerceAtLeast(0.0)); skip = false }) { Icon(Icons.Rounded.Remove, "Weniger") }
                    OutlinedTextField(amount, { v -> amount = v.filter { it.isDigit() || it == ',' || it == '.' }.take(8); skip = false }, Modifier.weight(1f), singleLine = true,
                        suffix = { if (h.unit.isNotBlank()) Text(h.unit) },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                    IconButton(onClick = { val v = (amount.replace(',', '.').toDoubleOrNull() ?: 0.0) + step; amount = HabitMath.num(v); skip = false }) { Icon(Icons.Rounded.Add, "Mehr") }
                    TextButton(onClick = { amount = HabitMath.num(h.goal); skip = false }) { Text("Ziel") }
                }
            } else Row(Modifier.fillMaxWidth().clip(rs(12)).clickable { done = !done; if (done) skip = false }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, tint = if (done) c else MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Erledigt", Modifier.padding(start = 14.dp).weight(1f))
            }
            OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Notiz zum Tag") },
                placeholder = { Text("z. B. Knie tat weh, nur 20 Min.") }, leadingIcon = { Icon(Icons.Rounded.EditNote, null) })
            Row(Modifier.fillMaxWidth().clip(rs(12)).clickable { skip = !skip; if (skip) done = false }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Block, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text("Übersprungen")
                    Text("Zählt nicht als Lücke, die Serie bleibt", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(skip, { skip = it; if (it) done = false })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { TextButton(onClick = { save() }) { Text("Fertig") } }
        }
    }
}
