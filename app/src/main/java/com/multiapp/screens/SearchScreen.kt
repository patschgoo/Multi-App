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
private val SHORT_SECTIONS = setOf("Im Inhalt von Dateien", "In Screenshots", "Musik", "Bibliothek", "Hilfe")

/** One search over notes, tasks, events and files, opened from the start page. */
@Composable
fun SearchScreen(nav: Nav, start: String = "", onClose: () -> Unit) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf(start) }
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
    val searching = q.trim().length >= 2 && found.first != q.trim()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background.copy(alpha = 1f)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") }
                // the app's one search field (picked 7A); „Suchen“ on the keyboard just closes it, results come while typing
                val keys = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                com.multiapp.ui.SearchBox(q, { q = it }, "Überall suchen", Modifier.weight(1f).focusRequester(focus),
                    onSearch = { keys?.hide() }, outer = PaddingValues(start = 0.dp, end = 8.dp, top = 4.dp, bottom = 4.dp))
            }
            if (searching) androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            else if (q.trim().length >= 2 && hits.isEmpty()) com.multiapp.ui.EmptyState(androidx.compose.material.icons.Icons.Rounded.SearchOff, MaterialTheme.colorScheme.primary,
                "Nichts gefunden für „${q.trim()}“", "Anders schreiben oder ein kürzeres Wort versuchen.", size = com.multiapp.ui.EmptySize.SEARCH)
            var opened by remember { mutableStateOf(setOf<String>()) }
            LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
                hits.groupBy { it.section ?: it.mod.title }.forEach { (head, all) ->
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
            }
        }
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
        FileOps.search(ctx, q, 25).forEach { f: File ->
            out += Hit(Mod.DATEIEN, f.name, f.parent ?: "") {
                // the app's own viewers first (books, PDFs, pictures …), else another app, else the folder
                if (com.multiapp.screens.viewers.Viewers.kind(f) != null) go(Mod.DATEIEN, "open:${f.absolutePath}")
                else if (!FileOps.open(ctx, f)) go(Mod.DATEIEN, "dir:${f.parent}")
            }
        }
    }
    // picked 5A: inside files, text in screenshots, music, the Bibliothek and the help; never the Tresor
    val more = mutableListOf<Hit>()
    val hidden = listOf(java.io.File(ctx.filesDir, "tresor").absolutePath, java.io.File(ctx.cacheDir, "tresor-open").absolutePath)
    fun allowed(f: File) = !hidden.any { f.absolutePath.startsWith(it) }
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
