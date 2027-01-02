package com.multiapp.screens

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.DarkMode
import com.multiapp.data.Alarm
import com.multiapp.data.Clock
import com.multiapp.data.ClockAlarms
import com.multiapp.data.ClockTimer
import com.multiapp.data.EventDraft
import com.multiapp.data.SearchActs
import com.multiapp.data.Task
import com.multiapp.ui.de
import com.multiapp.ui.deDate
import com.multiapp.ui.relDay
import java.time.LocalDate
import java.time.LocalTime
import com.multiapp.data.AppLock
import com.multiapp.data.Birthdays
import com.multiapp.data.CalendarRepo
import com.multiapp.data.FileOps
import com.multiapp.data.LocalCal
import com.multiapp.data.Store
import com.multiapp.ui.IconTile
import com.multiapp.ui.Mod
import com.multiapp.ui.Nav
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.layout.statusBarsPadding
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private data class Hit(val mod: Mod, val title: String, val sub: String, val section: String? = null, val open: () -> Unit)

/** The sections added with picked 5A: they show 3 hits, the rest behind „Alle zeigen“. */
private val SHORT_SECTIONS = setOf("Im Inhalt von Dateien", "In Screenshots", "Musik", "Bibliothek", "Aufnahmen", "Hilfe")

/** The chips under the search field; kept while a hit is open, so coming back finds the same list. */
private val searchChips = FileSearchOpts()
/** file hits shown before „Alle zeigen“, while other hits stand below them */
private const val FILES_FIRST = 8

/** One search over notes, tasks, events and files, opened from the start page. */
@Composable
fun SearchScreen(nav: Nav, start: String = "", onClose: () -> Unit) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf(start.trim()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BackHandler { onClose() }
    // The hits together with the words they were found for, so "Nichts gefunden" only shows once the search is done
    val found by produceState<Pair<String, List<Hit>>>("" to emptyList(), q) {
        val s = q.trim()
        if (s.length < 2) { value = s to emptyList(); return@produceState }
        delay(250) // wait until typing pauses
        value = s to search(ctx, nav, s, onClose)
    }
    val hits = found.second
    val chips = searchChips
    // opened anew: no chips, and the phone's files are read again; coming back from a hit keeps both
    remember { if (start.isEmpty()) { chips.reset(); com.multiapp.data.PhoneFiles.forget() }; true }
    val ending = com.multiapp.data.Endings.typed(q)
    val filesOnly = chips.filtered
    // files of the whole phone (picked 1B); they come in while the walk through the folders goes on. null: nothing to look for
    val files by produceState<FileHits?>(null, q, chips.type, chips.size, chips.date) {
        val s = q.trim()
        value = null
        if (s.length < 2 && !chips.filtered) return@produceState
        delay(250)
        value = FileHits(done = false)
        searchFiles(ctx, s, chips, { f -> !inSafe(ctx, f) }) { value = it }
    }
    fun openFile(f: File) {
        // the app's own viewers first (books, PDFs, pictures …) and archives, else another app, else the folder
        val a = if (com.multiapp.screens.viewers.Viewers.kind(f) != null || com.multiapp.data.ArchiveOps.isArchive(f)) "open:${f.absolutePath}"
            else if (FileOps.open(ctx, f)) return else "dir:${f.parent}"
        // a blank search with chips on comes back too
        onClose(); nav.fromSearch(Mod.DATEIEN, a, q.ifBlank { " " })
    }
    val searching = q.trim().length >= 2 && found.first != q.trim() && !filesOnly
    // what can be done at once with the typed words (picked 9A): timer, alarm, sums, units, Termin …
    val acts = remember(q, Store.rates) { SearchActs.of(q, rates = Store.rates, lists = listOf(Task.DEFAULT_LIST) + Store.taskLists) }
    fun run(a: SearchActs.Act) = runAct(ctx, nav, a, onClose)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background.copy(alpha = 1f)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") }
                // the app's one search field (picked 7A); „Suchen“ on the keyboard closes it and does the first action, results come while typing
                val keys = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                com.multiapp.ui.SearchBox(q, { q = it }, "Überall suchen", Modifier.weight(1f).focusRequester(focus),
                    onSearch = { keys?.hide(); acts.firstOrNull()?.let { run(it) } }, outer = PaddingValues(start = 0.dp, end = 8.dp, top = 4.dp, bottom = 4.dp))
            }
            AllSearchChips(chips)
            val none = files?.let { it.done && it.files.isEmpty() } == true && (filesOnly || !searching && hits.isEmpty() && acts.isEmpty())
            if (searching || files?.done == false) androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            else if (none) com.multiapp.ui.EmptyState(androidx.compose.material.icons.Icons.Rounded.SearchOff, MaterialTheme.colorScheme.primary,
                if (q.isBlank()) "Nichts gefunden" else "Nichts gefunden für „${q.trim()}“", if (filesOnly) "Kein Chip und kein Wort passt zu einer Datei auf diesem Handy." else "Anders schreiben oder ein kürzeres Wort versuchen.", size = com.multiapp.ui.EmptySize.SEARCH)
            var opened by remember { mutableStateOf(setOf<String>()) }
            LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
                if (q.isBlank() && !filesOnly) {
                    item(key = "examples") {
                        Text("Hier kannst du auch gleich loslegen, zum Beispiel:", Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp),
                            color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                    }
                    items(SearchActs.examples) { e ->
                        val a = remember(e) { SearchActs.of(e).firstOrNull() }
                        if (a != null) ActRow(a, e, hint = true) { q = e }
                    }
                    item(key = "ending") { EndingExample { q = ".jar" } }
                }
                if (!filesOnly) items(acts) { a -> ActRow(a, null, first = a == acts.first()) { run(a) } }
                fun fileBlock() {
                    val fh = files ?: return
                    if (fh.files.isEmpty() && fh.done) return
                    val short = !filesOnly && ending == null && "files" !in opened && fh.files.size > FILES_FIRST
                    item(key = "files") {
                        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp)) {
                            Text(if (ending != null) "Dateien mit der Endung $ending" else "Dateien", Modifier.weight(1f), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                            Text("${fh.files.size}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    items(if (short) fh.files.take(FILES_FIRST) else fh.files, key = { "f" + it.absolutePath }) { f -> FileHitRow(f) { openFile(f) } }
                    if (short) item(key = "filesmore") {
                        androidx.compose.material3.TextButton(onClick = { opened = opened + "files" }, modifier = Modifier.padding(start = 62.dp)) { Text("Alle zeigen (${fh.files.size})") }
                    }
                    if (!fh.done || fh.capped) item(key = "filesgo") {
                        Text(if (!fh.done) "Sucht in allen Ordnern … ${"%,d".format(Locale.GERMANY, fh.seen)}" else "Die ersten ${fh.files.size} Treffer · Suche genauer eingrenzen",
                            Modifier.padding(horizontal = 20.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                // files stand first for an ending or a chip, else after notes, tasks and dates and before the hits inside files
                if (filesOnly || ending != null) fileBlock()
                val (more, main) = (if (filesOnly) emptyList() else hits).partition { it.section != null }
                fun blocks(l: List<Hit>) = l.groupBy { it.section ?: it.mod.title }.forEach { (head, all) ->
                    val short = head in SHORT_SECTIONS && head !in opened && all.size > 3
                    val list = if (short) all.take(3) else all
                    item(key = "h$head") {
                        Text(head, Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                    }
                    items(list) { h ->
                        val mod = h.mod
                        Row(Modifier.fillMaxWidth().clickable { h.open() }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconTile(mod.icon, mod.color, 36.dp)
                            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                Text(h.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (h.sub.isNotBlank()) Text(h.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = if (h.section != null) 2 else 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    if (short) item(key = "m$head") {
                        androidx.compose.material3.TextButton(onClick = { opened = opened + head }, modifier = Modifier.padding(start = 62.dp)) {
                            Text("Alle zeigen (${all.size})")
                        }
                    }
                }
                blocks(main)
                if (!filesOnly && ending == null) fileBlock()
                blocks(more)
            }
        }
    }
}

/** A file of the search: its preview or symbol, size and where it lies. */
@Composable
private fun FileHitRow(f: File, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val origin = com.multiapp.data.ChatFiles.origin(f.absolutePath)
    val where = remember(f) { if (origin != null) "" else com.multiapp.data.NameSearch.relPath((com.multiapp.data.Volumes.of(ctx, f)?.root ?: FileOps.root).absolutePath, f.parent) }
    val size = remember(f) { com.multiapp.ui.fmtSize(f.length()) }
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Thumb(f, 36.dp)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            OriginText(if (where.isEmpty()) size else "$size · $where", origin)
        }
    }
}

/** „.jar“ as one of the examples of the empty search (picked 4A). */
@Composable
private fun EndingExample(onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(Mod.DATEIEN.icon, Mod.DATEIEN.color, 36.dp)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(".jar")
            Text("Alle Dateien mit dieser Endung", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Never shown in a search: the Tresor's own files. */
private fun inSafe(ctx: Context, f: File) =
    listOf(File(ctx.filesDir, "tresor"), File(ctx.cacheDir, "tresor-open")).any { f.absolutePath.startsWith(it.absolutePath) }

private fun iconOf(a: SearchActs.Act): ImageVector = when (a) {
    is SearchActs.Act.Timer -> Icons.Rounded.Timer
    is SearchActs.Act.Wake -> Icons.Rounded.Alarm
    is SearchActs.Act.Result -> if (a.convert) Icons.Rounded.Straighten else Icons.Rounded.Calculate
    is SearchActs.Act.Event -> Icons.Rounded.Event
    is SearchActs.Act.ToDo -> Icons.Rounded.CheckCircle
    is SearchActs.Act.Memo -> Icons.Rounded.StickyNote2
    is SearchActs.Act.Theme, is SearchActs.Act.Black -> Icons.Rounded.DarkMode
}

private fun whenText(d: LocalDate?, t: LocalTime?, repeat: String?) = listOfNotNull(d?.let { relDay(it) }, t?.de(), com.multiapp.data.RepeatRule.labelOf(repeat)).joinToString(" · ")

/** What happens, what it is about, and the word on the button. */
private fun textOf(a: SearchActs.Act): Triple<String, String, String> = when (a) {
    is SearchActs.Act.Timer -> Triple("Timer ${Clock.fmtDuration(a.ms)} starten", a.label, "Start")
    is SearchActs.Act.Wake -> Triple("Wecker ${a.time.de()} stellen", listOfNotNull(a.date?.let { relDay(it) }, if (a.days.isEmpty()) null else Clock.daysLabel(Alarm(0, a.time.hour, a.time.minute, days = a.days)), a.label.ifBlank { null }).joinToString(" · "), "Stellen")
    is SearchActs.Act.Result -> Triple("= ${a.answer}", a.question, "Kopieren")
    is SearchActs.Act.Event -> Triple(a.title, listOf("Neuer Termin", whenText(a.date, a.time, a.repeat)).filter { it.isNotBlank() }.joinToString(" · "), "Termin")
    is SearchActs.Act.ToDo -> Triple(a.title, listOf("Neue Aufgabe", whenText(a.date, a.time, a.repeat)).filter { it.isNotBlank() }.joinToString(" · "), "Aufgabe")
    is SearchActs.Act.Memo -> Triple(a.text, "Neue Notiz", "Notiz")
    is SearchActs.Act.Theme -> Triple(if (a.mode == 2) "Dunkel einschalten" else "Hell einschalten", "Aussehen der App", "Umschalten")
    is SearchActs.Act.Black -> Triple(if (a.on) "Tiefschwarz einschalten" else "Tiefschwarz ausschalten", "Aussehen der App", "Umschalten")
}

/** One action; [example] is the text to type for it, shown instead while nothing is typed ([hint]). */
@Composable
private fun ActRow(a: SearchActs.Act, example: String?, first: Boolean = false, hint: Boolean = false, onClick: () -> Unit) {
    val (title, sub, button) = textOf(a)
    val card = if (first) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp).clip(RoundedCornerShape(16.dp)).background(if (hint) Color.Transparent else card)
        .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(iconOf(a), null, tint = if (first) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            val ink = if (first) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            Text(example ?: title, color = ink, fontWeight = if (hint) FontWeight.Normal else FontWeight.Medium)
            val below = if (hint) title else sub
            if (below.isNotBlank()) Text(below, style = MaterialTheme.typography.bodySmall, color = if (first) ink else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!hint) Text(button, color = if (first) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/** Does it; the area then shows what was made. Sums are copied and the search stays open. */
private fun runAct(ctx: Context, nav: Nav, a: SearchActs.Act, close: () -> Unit) {
    fun show(m: Mod, action: String) { close(); nav.open(m, action) }
    when (a) {
        is SearchActs.Act.Timer -> {
            Clock.load(ctx)
            ClockAlarms.startTimer(ctx, ClockTimer(Clock.newId(), a.label, a.ms))
            show(Mod.UHR, "tab:2")
            toast(ctx, "Timer ${Clock.fmtDuration(a.ms)} läuft")
        }
        is SearchActs.Act.Wake -> {
            Clock.load(ctx)
            val day = a.date?.toEpochDay()
            if (a.date != null && !a.date.atTime(a.time).isAfter(java.time.LocalDateTime.now())) { toast(ctx, "Diese Zeit ist schon vorbei"); return }
            // the same alarm again: switched on instead of a second one
            val same = Clock.alarms.firstOrNull { it.hour == a.time.hour && it.minute == a.time.minute && it.days == a.days && it.date == day && it.label == a.label }
            val w = same?.copy(on = true, snoozeUntil = null, skip = null) ?: Alarm(Clock.newId(), a.time.hour, a.time.minute, days = a.days, date = day, label = a.label)
            Clock.upsert(ctx, w)
            show(Mod.UHR, "tab:0")
            toast(ctx, Clock.nextMillis(w)?.let { "Wecker ${w.time} · klingelt " + Clock.inText(it - System.currentTimeMillis()) } ?: "Wecker ${w.time} gestellt")
        }
        is SearchActs.Act.Result -> com.multiapp.ui.copyText(ctx, a.answer, "Ergebnis", msg = "${a.answer} kopiert")
        is SearchActs.Act.Event -> {
            EventDraft.pending = EventDraft(title = a.title, date = a.date ?: LocalDate.now(), start = a.time, end = a.time?.plusMinutes(Store.prefs.evDuration.toLong()),
                rrule = com.multiapp.data.EvRules.fromTask(a.repeat, a.date ?: LocalDate.now(), a.time == null))
            show(Mod.KALENDER, "draft")
        }
        is SearchActs.Act.ToDo -> {
            val id = addTask(ctx, a.title, a.date, a.time, a.repeat)
            show(Mod.AUFGABEN, "open:$id")
            toast(ctx, "Aufgabe angelegt")
        }
        is SearchActs.Act.Memo -> {
            val id = addNote(a.text)
            show(Mod.NOTIZEN, "open:$id")
            toast(ctx, "Notiz angelegt")
        }
        is SearchActs.Act.Theme -> { Store.settings = Store.settings.copy(themeMode = a.mode); Store.save(); toast(ctx, if (a.mode == 2) "Dunkel eingeschaltet" else "Hell eingeschaltet") }
        is SearchActs.Act.Black -> { Store.settings = Store.settings.copy(black = a.on); Store.save(); toast(ctx, if (a.on) "Tiefschwarz eingeschaltet" else "Tiefschwarz ausgeschaltet") }
    }
}

private fun startOfToday(): Long = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

private suspend fun search(ctx: Context, nav: Nav, q: String, close: () -> Unit): List<Hit> {
    val l = q.lowercase()
    val out = mutableListOf<Hit>()
    fun go(m: Mod, a: String) { close(); nav.fromSearch(m, a, q) }
    // Notes (locked notes only by title; none while the notes lock is active)
    if (!(AppLock.scope == AppLock.Scope.NOTES && AppLock.locked)) {
        runCatching { com.multiapp.data.NoteExtras.load(ctx) }
        Store.notes.filter { n ->
            n.title.lowercase().contains(l) || (!n.locked && (n.body.lowercase().contains(l) || n.items.any { it.title.lowercase().contains(l) }
                || com.multiapp.data.NoteExtras.textOf(n).lowercase().contains(l)))
        }.sortedByDescending { it.modified }.take(20).forEach { n ->
            val photo = com.multiapp.data.NoteExtras.textOf(n).replace('\n', ' ')
            val text = if (n.locked) "Gesperrt" else if (n.checklist) n.items.joinToString(", ") { it.title }
                else if (!n.body.lowercase().contains(l) && photo.lowercase().contains(l)) "Im Foto: $photo" else com.multiapp.data.NoteMarkup.preview(n.body).replace('\n', ' ')
            val i = text.lowercase().indexOf(l)
            out += Hit(Mod.NOTIZEN, n.displayTitle, if (i > 30) "…" + text.substring(i - 20) else text) { go(Mod.NOTIZEN, "open:${n.id}") }
        }
    }
    // Tasks
    Store.tasks.filter { t -> t.title.lowercase().contains(l) || t.note.lowercase().contains(l) || t.steps.any { it.title.lowercase().contains(l) } }
        .sortedBy { it.done }.take(20).forEach { t ->
            out += Hit(Mod.AUFGABEN, t.title, (if (t.done) "Erledigt · " else "") + t.list) { go(Mod.AUFGABEN, "open:${t.id}") }
        }
    val calAt = out.size
    // Gewohnheiten, Wecker, Timer, Countdowns, Rechner-Verlauf and Einstellungen (picked 15A); shown after the calendar
    val extra = mutableListOf<Hit>()
    // a kind's name ("Wecker", "Timer" …) lists all of that kind, from the third letter on
    fun kind(w: String) = l.length >= 3 && w.startsWith(l)
    Store.habits.filter { it.name.lowercase().contains(l) || kind("gewohnheit") }.take(10).forEach { h ->
        extra += Hit(Mod.AUFGABEN, (h.emoji.takeIf { it.isNotBlank() }?.let { "$it " } ?: "") + h.name,
            "Gewohnheit" + (if (h.paused) " · pausiert" else "")) { go(Mod.AUFGABEN, "habits") }
    }
    runCatching { com.multiapp.data.Clock.load(ctx) }
    com.multiapp.data.Clock.alarms.filter { a ->
        a.label.lowercase().contains(l) || "%d:%02d".format(a.hour, a.minute).contains(l) || "%02d:%02d".format(a.hour, a.minute).contains(l) || kind("wecker")
    }.take(10).forEach { a ->
        extra += Hit(Mod.UHR, a.label.ifBlank { "Wecker" }, "Wecker · %02d:%02d".format(a.hour, a.minute) + (if (a.on) "" else " · aus")) { go(Mod.UHR, "alarm:${a.id}") }
    }
    com.multiapp.data.Clock.timers.filter { t -> t.label.lowercase().contains(l) || kind("timer") }.take(10).forEach { t ->
        extra += Hit(Mod.UHR, t.label.ifBlank { "Timer" }, "Timer · " + com.multiapp.data.Clock.fmtDuration(t.total) + (if (t.running) " · läuft" else "")) { go(Mod.UHR, "tab:2") }
    }
    // the start page's countdowns (trips, holidays, picked events)
    withContext(Dispatchers.IO) {
        runCatching { com.multiapp.data.Countdown.items(ctx, Store.settings.countdownIds, 20) }.getOrDefault(emptyList())
            .filter { it.ev.title.lowercase().contains(l) || kind("countdown") }.forEach { c ->
                extra += Hit(Mod.KALENDER, "⏳ " + c.ev.title, "Countdown · " + c.label) { go(Mod.KALENDER, "event:${c.ev.id}:${c.ev.begin}") }
            }
    }
    // Rechner-Verlauf: newest first; tapping opens the Rechner
    Store.calcHistory.asReversed().filter { it.lowercase().contains(l) || com.multiapp.data.Calc.show(it).lowercase().contains(l) }.take(10).forEach { e ->
        extra += Hit(Mod.RECHNER, com.multiapp.data.Calc.show(e).replace('\n', ' '), "Rechner-Verlauf") { go(Mod.RECHNER, "") }
    }
    // Einstellungen by name, search word or help text; opens the matching page
    settingsHits(q).take(10).forEach { (key, term, title) ->
        extra += Hit(Mod.EINSTELLUNGEN, term, if (term == title) "Einstellungen" else "Einstellungen › $title") {
            close(); SettingsNav.page = key; nav.fromSearch(Mod.EINSTELLUNGEN, null, q)
        }
    }
    // Calendar hits (offline calendar, birthdays, the phone's calendar) are put in one list, nearest first:
    // from now on forward, then the past going back (picked 15A)
    val cal = mutableListOf<Pair<Long, Hit>>()
    // Offline calendar (Multi-App, nur auf diesem Handy): next date of each matching event, else the last one
    val now0 = System.currentTimeMillis(); val year0 = 365L * 86_400_000L
    val dayFmt = DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.GERMANY).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
    val timeFmt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.GERMANY)
    // calendars switched off in „Kalender auswählen“ stay out of the search too
    val hiddenCals = Store.prefs.calHidden
    Store.localEvents.filter { LocalCal.ID !in hiddenCals }.filter { e -> e.title.lowercase().contains(l) || e.location.lowercase().contains(l) || e.description.lowercase().contains(l) }
        .take(20).forEach { e ->
            val occ = LocalCal.occurrences(e, now0 - year0, now0 + year0)
            val b = occ.firstOrNull { it + (e.end - e.begin) > now0 } ?: occ.lastOrNull() ?: e.begin
            val sub = (if (e.allDay) dayFmt.format(Date(b)) else timeFmt.format(Date(b))) + (e.location.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")
            cal += b to Hit(Mod.KALENDER, e.title.ifBlank { "Termin" }, sub) { go(Mod.KALENDER, "event:${e.id}:$b") }
        }
    // Events and files need the content resolver
    withContext(Dispatchers.IO) {
        // Birthdays from the contacts (when shown in the calendar)
        Birthdays.search(ctx, q).take(10).forEach { (name, d) ->
            val at = d.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            cal += at to Hit(Mod.KALENDER, "🎂 $name", "Geburtstag · " + d.format(java.time.format.DateTimeFormatter.ofPattern("d. MMMM yyyy", Locale.GERMAN))) {
                go(Mod.KALENDER, "day:${d.toEpochDay()}")
            }
        }
        // subscribed calendars: each event once, its next date, else its last one
        runCatching {
            com.multiapp.data.CalSubs.events(ctx, now0 - year0, now0 + year0)
                .filter { e -> e.title.lowercase().contains(l) || e.location.lowercase().contains(l) }
                .groupBy { Triple(it.calId, it.title, it.location) }.values.take(20).forEach { g ->
                    val e = g.sortedBy { it.begin }.let { s -> s.firstOrNull { it.end > now0 } ?: s.last() }
                    val sub = (if (e.allDay) dayFmt.format(Date(e.begin)) else timeFmt.format(Date(e.begin))) + (e.location.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")
                    cal += e.begin to Hit(Mod.KALENDER, e.title.ifBlank { "Termin" }, sub) { go(Mod.KALENDER, "day:${e.startDate.toEpochDay()}") }
                }
        }
        if (CalendarRepo.canRead(ctx) && !CalendarRepo.offlineOnly(ctx)) runCatching {
            val now = System.currentTimeMillis(); val year = 365L * 86_400_000L
            val uri = CalendarContract.Instances.CONTENT_SEARCH_URI.buildUpon().also {
                ContentUris.appendId(it, now - year); ContentUris.appendId(it, now + year); it.appendPath(q)
            }.build()
            val fmt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.GERMANY)
            // each event once, at its occurrence nearest to now (the next one, else the last one)
            val best = LinkedHashMap<Long, Pair<Triple<String, Long, String?>, Long>>()
            ctx.contentResolver.query(uri, arrayOf(CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN, CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.END,
                CalendarContract.Instances.CALENDAR_ID), "${CalendarContract.Instances.VISIBLE} = 1", null,
                "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                var rows = 0
                while (c.moveToNext() && rows < 500) {
                    rows++
                    if (c.getLong(5) in hiddenCals) continue
                    val id = c.getLong(0); val old = best[id]
                    // in time order: a past occurrence gives way to a later one, the first one not over yet stays
                    if (old == null || old.second <= now) best[id] = Triple(c.getString(1) ?: "Termin", c.getLong(2), c.getString(3)) to c.getLong(4)
                }
            }
            best.forEach { (id, v) ->
                val (title, b, loc) = v.first
                cal += b to Hit(Mod.KALENDER, title, fmt.format(Date(b)) + (loc?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")) {
                    // inside the app: the day in the calendar with the event's menu
                    go(Mod.KALENDER, "event:$id:$b")
                }
            }
        }
    }
    // picked 5A: inside files, text in screenshots, music, the Bibliothek and the help; never the Tresor
    val more = mutableListOf<Hit>()
    fun allowed(f: File) = !inSafe(ctx, f)
    fun openFile(f: File) {
        if (com.multiapp.screens.viewers.Viewers.kind(f) != null) go(Mod.DATEIEN, "open:${f.absolutePath}")
        else if (!FileOps.open(ctx, f)) go(Mod.DATEIEN, "dir:${f.parent}")
    }
    runCatching { com.multiapp.data.ShotIndex.load(ctx) }
    runCatching { com.multiapp.data.AudioLib.load(ctx) }
    val shots = com.multiapp.data.ShotIndex.texts
    val tracks = com.multiapp.data.AudioLib.visible()
    withContext(Dispatchers.IO) {
        runCatching { com.multiapp.data.DocIndex.search(ctx, q, 60) }.getOrDefault(emptyList())
            .filter { allowed(it.file) }.distinctBy { it.file.absolutePath }.take(30).forEach { h ->
                more += Hit(Mod.DATEIEN, h.file.name, h.where + " · " + h.snippet.replace('\n', ' '), "Im Inhalt von Dateien") { close(); openFile(h.file) }
            }
        shots.entries.filter { (p, t) -> t.text.lowercase().contains(l) && allowed(File(p)) }.sortedByDescending { it.value.mtime }.take(30).forEach { (p, t) ->
            val f = File(p)
            if (!f.isFile) return@forEach
            val text = t.text.replace('\n', ' ')
            val i = text.lowercase().indexOf(l)
            more += Hit(Mod.GALERIE, f.name, if (i > 30) "…" + text.substring(i - 20) else text, "In Screenshots") { close(); go(Mod.DATEIEN, "open:$p") }
        }
        tracks.filter { t -> (t.title.lowercase().contains(l) || t.artist.lowercase().contains(l) || t.album.lowercase().contains(l)) && allowed(t.file) }
            .take(30).forEach { t ->
                more += Hit(Mod.MUSIK, t.title, listOf(t.artist, t.album).filter { it.isNotBlank() }.joinToString(" · "), "Musik") {
                    com.multiapp.data.Music.play(ctx, t.file); go(Mod.MUSIK, "")
                }
            }
        runCatching { com.multiapp.data.Library.visible }.getOrDefault(emptyList())
            .filter { s -> s.title.lowercase().contains(l) || s.author.lowercase().contains(l) || s.items.any { it.name.lowercase().contains(l) } }
            .take(30).forEach { s ->
                more += Hit(Mod.BIBLIOTHEK, s.title, listOf(if (s.comic) "Comic" else "Buch", s.author, if (s.items.size > 1) "${s.items.size} Bände" else "")
                    .filter { it.isNotBlank() }.joinToString(" · "), "Bibliothek") { go(Mod.BIBLIOTHEK, "series:${s.key}") }
            }
    }
    // cards and expenses (long-run 15A, 16A)
    runCatching {
        com.multiapp.data.Cards.load(ctx); com.multiapp.data.Expenses.load(ctx)
        com.multiapp.data.Cards.list.filter { it.name.lowercase().contains(l) || it.note.lowercase().contains(l) }.forEach { c ->
            more += Hit(Mod.WERKZEUGE, c.name, com.multiapp.data.Cards.kindName(c.format), "Karten") { go(Mod.WERKZEUGE, "karten:${c.id}") }
        }
        com.multiapp.data.Expenses.list.filter { it.shop.lowercase().contains(l) || it.note.lowercase().contains(l) }.sortedByDescending { it.day }.take(20).forEach { e ->
            more += Hit(Mod.WERKZEUGE, "${e.shop.ifBlank { e.cat }} · ${com.multiapp.data.Expenses.money(e.cents, e.cur)}", "${e.date.deDate()} · ${e.cat}", "Ausgaben") {
                com.multiapp.data.Expenses.draft = e; go(Mod.WERKZEUGE, "ausgaben")
            }
        }
    }
    // recordings by name and by what was said in them (picked 11B)
    withContext(Dispatchers.IO) {
        runCatching { com.multiapp.data.Recordings.list(ctx) }.getOrDefault(emptyList()).forEach { r ->
            val said = com.multiapp.data.RecTexts.of(ctx, r.file)?.find(q)
            if (said != null || r.title.lowercase().contains(l)) more += Hit(Mod.WERKZEUGE, r.title,
                if (said != null) "bei ${com.multiapp.data.Recordings.clock(said.first)} · „${said.second}“" else com.multiapp.data.Recordings.clock(r.dur), "Aufnahmen") {
                go(Mod.WERKZEUGE, "aufnahmen:open:${said?.first ?: ""}:${r.file.name}")
            }
        }
    }
    com.multiapp.data.Help.topics.forEach { t ->
        t.tips.filter { (title, text) -> title.lowercase().contains(l) || com.multiapp.data.Help.plain(text).lowercase().contains(l) }.forEach { (title, text) ->
            more += Hit(Mod.EINSTELLUNGEN, title, t.title + " · " + com.multiapp.data.Help.plain(text), "Hilfe") { close(); com.multiapp.data.Help.open(t.key) }
        }
    }
    // calendar hits after the tasks: coming ones by time, then past ones, newest first
    val (coming, past) = cal.partition { it.first >= startOfToday() }
    val calHits = (coming.sortedBy { it.first } + past.sortedByDescending { it.first }).map { it.second }.take(30)
    // what is linked with a hit is found too (Zusammenspiel 14A): „Kroatien“ finds the Packliste linked with „Urlaub Kroatien“
    val linked = mutableListOf<Hit>()
    runCatching { com.multiapp.data.Links.load(ctx) }
    val notesHidden = AppLock.scope == AppLock.Scope.NOTES && AppLock.locked
    val seen = HashSet<String>()
    com.multiapp.data.Links.all.flatMap { lk -> listOf(lk.a to lk.b, lk.b to lk.a) }.forEach { (hit, other) ->
        val name = com.multiapp.data.Links.labelOf(hit) ?: return@forEach
        if (!name.lowercase().contains(l) || com.multiapp.data.Links.labelOf(other) == null) return@forEach
        if (notesHidden && (hit.kind == com.multiapp.data.Links.Kind.NOTE || other.kind == com.multiapp.data.Links.Kind.NOTE)) return@forEach
        if (!seen.add(other.key)) return@forEach
        linked += Hit(linkMod(other.kind), linkText(other), "Verknüpft mit „$name“") { openLinked(ctx, nav, other) { m, a -> go(m, a) } }
    }
    return out.subList(0, calAt) + calHits + extra + out.subList(calAt, out.size) + more + linked.take(20)
}
