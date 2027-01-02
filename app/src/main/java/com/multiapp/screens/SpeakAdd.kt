package com.multiapp.screens

import android.content.Context
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.Repeat
import com.multiapp.data.CalendarRepo
import com.multiapp.data.DateParse
import com.multiapp.data.EventDraft
import com.multiapp.data.LocalCal
import com.multiapp.data.Note
import com.multiapp.data.QuickAdd
import com.multiapp.data.Reminders
import com.multiapp.data.Store
import com.multiapp.data.Task
import com.multiapp.ui.Mod
import com.multiapp.ui.Nav
import com.multiapp.ui.de
import com.multiapp.ui.relDay
import com.multiapp.ui.rememberSpeech
import com.multiapp.ui.toast
import java.time.LocalDate
import java.time.ZoneId
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState

/** Set by the quick-settings tile „Sprechen“ (via MainActivity): the start page opens [SpeakAddSheet]. */
object SpeakRequest {
    var open by mutableStateOf(false)
}

private fun lists() = listOf(Task.DEFAULT_LIST) + Store.taskLists

/** Creates an Aufgabe from a recognised sentence. Returns its id. */
internal fun addTask(ctx: Context, title: String, date: LocalDate?, time: java.time.LocalTime?, repeat: String? = null): Long {
    val rem = time?.let { (date ?: LocalDate.now()).atTime(it).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }
    val t = Task(title = title.trim(), due = date?.toEpochDay(), reminder = rem, repeat = repeat)
    Store.upsertTask(t)
    if (rem != null) Reminders.schedule(ctx, t)
    return t.id
}

internal fun addNote(text: String): Long {
    val n = Note(body = text.trim())
    Store.upsertNote(n)
    return n.id
}

/** "morgen 09:00 Zahnarzt" for the messages */
private fun when_(date: LocalDate?, time: java.time.LocalTime?): String =
    listOfNotNull(date?.let { relDay(it).replaceFirstChar { c -> c.lowercaseChar() } }, time?.de()).joinToString(" ")

/**
 * Hold + and speak: the app decides by itself (a time makes a Termin, otherwise an Aufgabe; „Notiz …“ a Notiz).
 * Returns the message for the snackbar and how to undo it, or null when it was handed to the Termin dialog instead.
 */
fun quickCreate(ctx: Context, nav: Nav, spoken: String): Pair<String, () -> Unit>? {
    val g = QuickAdd.guess(spoken, if (Store.prefs.dateParse == 0) 0 else 1, lists())
    val p = g.parsed
    return when (g.kind) {
        QuickAdd.Kind.NOTIZ -> {
            val id = addNote(g.text)
            "Notiz angelegt: ${g.text}" to { Store.deleteNote(id, forGood = true); Unit }
        }
        QuickAdd.Kind.AUFGABE -> {
            val id = addTask(ctx, p.title, p.date, p.time, p.repeat)
            val w = when_(p.date, p.time)
            "Aufgabe angelegt: ${if (w.isNotEmpty()) "$w " else ""}${p.title}" to {
                Store.deleteTask(id); Store.taskTrash.removeAll { it.first.id == id }; Store.save()
            }
        }
        QuickAdd.Kind.TERMIN -> {
            val prefs = Store.prefs
            val date = p.date ?: LocalDate.now()
            val rule = com.multiapp.data.EvRules.fromTask(p.repeat, date, p.time == null)
            val draft = EventDraft(title = p.title, rrule = rule, date = date, start = p.time, end = p.time?.plusMinutes(prefs.evDuration.toLong()), allDay = p.time == null)
            val cals = runCatching { CalendarRepo.writableCalendars(ctx) }.getOrDefault(emptyList())
            val calId = CalendarRepo.newEventCal(cals, prefs.evCalendar)
            val canSave = calId != null && (calId == LocalCal.ID || CalendarRepo.canWrite(ctx))
            var newId: Long? = null
            val err = if (!canSave) "no" else {
                val s = p.time?.let { date.atTime(it) }
                CalendarRepo.insert(ctx, p.title.trim(), "", date, s, s?.plusMinutes(prefs.evDuration.toLong()), p.time == null, "", date,
                    calId = calId, reminders = if (p.time == null) listOfNotNull(prefs.allDayRem.takeIf { it >= 0 }) else prefs.evReminders, rrule = rule,
                    onId = { newId = it })
            }
            val id = newId
            if (err != null || id == null) {
                // not possible without asking (calendar permission …): the Termin dialog takes over
                EventDraft.pending = draft
                nav.open(Mod.KALENDER, "draft")
                return null
            }
            "Termin angelegt: ${when_(date, p.time)} ${p.title}" to { CalendarRepo.delete(ctx, id); Unit }
        }
    }
}

/**
 * „Sprechen“: listens to one sentence, then shows it to check and pick Aufgabe, Termin or Notiz (the likely one is
 * highlighted). Opened from the + menu on the start page and from the quick-settings tile.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeakAddSheet(nav: Nav, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf("") }
    var keepWords by remember { mutableStateOf(false) }
    var accepted by remember { mutableStateOf(false) }
    val mode = Store.prefs.dateParse
    val sp = rememberSpeech(onFinal = { t -> text = t; keepWords = false; accepted = false })
    LaunchedEffect(Unit) { sp.start() }
    val g = remember(text, mode) { QuickAdd.guess(text, mode, lists()) }
    LaunchedEffect(text) { if (!g.parsed.found) { keepWords = false; accepted = false } }
    val use = g.parsed.found && !keepWords && (mode == 1 || (mode == 2 && accepted))
    val title = if (use) g.parsed.title else g.text
    val date = if (use) g.parsed.date else null
    val time = if (use) g.parsed.time else null
    val repeat = if (use) g.parsed.repeat else null
    // with the date recognition on, a time suggests a Termin; the kind said out loud always wins
    val suggested = when {
        g.said -> g.kind
        time != null -> QuickAdd.Kind.TERMIN
        else -> QuickAdd.Kind.AUFGABE
    }
    fun pick(k: QuickAdd.Kind) {
        if (title.isBlank()) return
        sp.cancel()
        when (k) {
            QuickAdd.Kind.AUFGABE -> { addTask(ctx, title, date, time, repeat); toast(ctx, "Aufgabe angelegt") }
            QuickAdd.Kind.NOTIZ -> { addNote(g.text); toast(ctx, "Notiz angelegt") }
            QuickAdd.Kind.TERMIN -> {
                val d = date ?: LocalDate.now()
                EventDraft.pending = EventDraft(title = title, date = d, start = time, end = time?.plusMinutes(Store.prefs.evDuration.toLong()),
                    rrule = com.multiapp.data.EvRules.fromTask(repeat, d, time == null))
                nav.open(Mod.KALENDER, "draft")
            }
        }
        onDismiss()
    }
    com.multiapp.ui.AppSheet(onDismissRequest = { sp.cancel(); onDismiss() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 24.dp).imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (sp.listening) "Ich höre zu …" else if (text.isBlank()) "Sprechen" else "Stimmt das so?",
                    style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                com.multiapp.ui.MicIcon(sp.listening, sp.level) { if (sp.listening) sp.stop() else sp.start() }
            }
            if (sp.listening || text.isBlank()) {
                Text(sp.partial.ifEmpty { if (sp.listening) "Zum Beispiel: „Morgen 9 Uhr Zahnarzt“" else "Tippe auf das Mikrofon und sprich einen Satz." },
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (sp.partial.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 12.dp))
            } else {
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Erkannt") })
                if (g.parsed.found && mode != 0) {
                    Row(Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (mode == 2 && !accepted && !keepWords) {
                            val what = listOfNotNull(g.parsed.date?.let { relDay(it) }, g.parsed.time?.de(), com.multiapp.data.RepeatRule.labelOf(g.parsed.repeat)).joinToString(" · ")
                            AssistChip({ accepted = true }, label = { Text("${what.ifBlank { "Erkannt" }} übernehmen?") },
                                leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(18.dp)) })
                        } else if (use) {
                            date?.let { InputChip(true, { keepWords = true }, label = { Text(relDay(it)) },
                                leadingIcon = { Icon(Icons.Rounded.Event, null, Modifier.size(16.dp)) },
                                trailingIcon = { Icon(Icons.Rounded.Close, "Als Text lassen", Modifier.size(16.dp)) }) }
                            time?.let { InputChip(true, { keepWords = true }, label = { Text(it.de()) },
                                leadingIcon = { Icon(Icons.Rounded.Notifications, null, Modifier.size(16.dp)) },
                                trailingIcon = { Icon(Icons.Rounded.Close, "Als Text lassen", Modifier.size(16.dp)) }) }
                            com.multiapp.data.RepeatRule.labelOf(repeat)?.let { InputChip(true, { keepWords = true }, label = { Text(it) },
                                leadingIcon = { Icon(Icons.Rounded.Repeat, null, Modifier.size(16.dp)) },
                                trailingIcon = { Icon(Icons.Rounded.Close, "Als Text lassen", Modifier.size(16.dp)) }) }
                        }
                    }
                }
                Text("Anlegen als", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Triple(QuickAdd.Kind.AUFGABE, Icons.Rounded.TaskAlt, Mod.AUFGABEN.color),
                        Triple(QuickAdd.Kind.TERMIN, Icons.Rounded.Event, Mod.KALENDER.color),
                        Triple(QuickAdd.Kind.NOTIZ, Icons.Rounded.StickyNote2, Mod.NOTIZEN.color),
                    ).forEach { (k, icon, color) ->
                        val content: @Composable () -> Unit = {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(icon, null, Modifier.size(20.dp), tint = if (k == suggested) MaterialTheme.colorScheme.onPrimary else color)
                                Text(k.label, maxLines = 1, textAlign = TextAlign.Center)
                            }
                        }
                        if (k == suggested) Button({ pick(k) }, Modifier.weight(1f).heightIn(min = 64.dp), enabled = title.isNotBlank()) { content() }
                        else OutlinedButton({ pick(k) }, Modifier.weight(1f).heightIn(min = 64.dp), enabled = title.isNotBlank()) { content() }
                    }
                }
            }
        }
    }
}

/**
 * The + button of the start page with „hold and speak“ ([com.multiapp.data.Voice.holdPlus]): a tap opens the menu as
 * before; holding listens, letting go hands the sentence to [onSpoken].
 */
@Composable
fun HoldToSpeakFab(open: Boolean, onClick: () -> Unit, onSpoken: (String) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val click by rememberUpdatedState(onClick)
    val spoken by rememberUpdatedState(onSpoken)
    var holding by remember { mutableStateOf(false) }
    val sp = rememberSpeech(startAfterGrant = false, onFinal = { t -> spoken(t) })
    Column(horizontalAlignment = Alignment.End) {
        if (sp.listening || holding) {
            Surface(shape = com.multiapp.ui.rs(18), color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface, modifier = Modifier.padding(bottom = 12.dp).widthIn(max = 280.dp)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text("Ich höre zu … (loslassen = fertig)", style = MaterialTheme.typography.labelMedium)
                    if (sp.partial.isNotEmpty()) Text("„${sp.partial}“", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        val listening = sp.listening || holding
        Surface(
            shape = FloatingActionButtonDefaults.shape,
            color = if (open || listening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
            contentColor = if (open || listening) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
            shadowElevation = 6.dp,
            modifier = Modifier.size(56.dp)
                .semantics {
                    role = Role.Button
                    contentDescription = if (open) "Schließen" else "Hinzufügen (halten und sprechen)"
                    onClick { click(); true }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            tryAwaitRelease()
                            if (holding) { holding = false; sp.stop() }
                        },
                        onLongPress = {
                            holding = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            sp.start()
                        },
                        onTap = { click() },
                    )
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(when { listening -> Icons.Rounded.Mic; open -> Icons.Rounded.Close; else -> Icons.Rounded.Add }, null)
            }
        }
    }
}
