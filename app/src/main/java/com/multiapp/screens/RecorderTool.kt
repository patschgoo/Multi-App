package com.multiapp.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.multiapp.data.Music
import com.multiapp.data.Recordings
import com.multiapp.ui.EmptyState
import com.multiapp.ui.Nav
import com.multiapp.ui.SearchField
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

/**
 * Werkzeuge › Aufnahmen (picked features 23A): record, pause, set marks; the list below with search.
 * Playing uses the music player, so it goes on in the background and a mark jumps to its place.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecorderTool(nav: Nav, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    fun begin() { if (!Recordings.start(ctx)) toast(ctx, "Das Mikrofon lässt sich gerade nicht benutzen") }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (ok) begin() else toast(ctx, "Ohne Mikrofon kann Multi-App nicht aufnehmen")
    }
    fun record() { if (granted) begin() else ask.launch(Manifest.permission.RECORD_AUDIO) }
    // „Aufnahme“ from the + menu on the start page starts right away
    LaunchedEffect(Unit) { if (Recordings.autoStart) { Recordings.autoStart = false; if (!Recordings.active) record() } }

    var query by remember { mutableStateOf<String?>(null) }
    val list by produceState(emptyList<Recordings.Rec>(), Recordings.version) {
        value = withContext(Dispatchers.IO) { runCatching { Recordings.list(ctx) }.getOrDefault(emptyList()) }
    }
    var renameFor by remember { mutableStateOf<File?>(null) }
    // one recording with its words (picked 11A); from the search with the time it was said at
    var page by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var pageAt by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Recordings.openName) { Recordings.openName?.let { (n, ms) -> page = n; pageAt = ms; Recordings.openName = null } }
    LaunchedEffect(Unit) { delay(1500); com.multiapp.data.RecTexts.auto(ctx) }
    list.firstOrNull { it.file.name == page }?.let { r -> RecordingPage(r, nav, pageAt) { page = null; pageAt = null }; return }
    // long-press selects, like every list (re-check 13A)
    val sel = remember { mutableStateListOf<String>() }
    val q0 = query.orEmpty().trim().lowercase()
    // found by name or by what was said (picked 11B)
    val said = remember(q0, com.multiapp.data.RecTexts.version, list) { if (q0.length < 2) emptyMap() else list.mapNotNull { r -> com.multiapp.data.RecTexts.of(ctx, r.file)?.find(q0)?.let { r.file.name to it } }.toMap() }
    val shownNow = if (q0.isEmpty()) list else list.filter { it.title.lowercase().contains(q0) || it.file.name in said }
    LaunchedEffect(list) { sel.retainAll(list.map { it.file.absolutePath }.toSet()) }
    androidx.activity.compose.BackHandler(enabled = sel.isNotEmpty()) { sel.clear() }
    androidx.activity.compose.BackHandler(enabled = sel.isEmpty() && query != null) { query = null }
    val picked = list.filter { it.file.absolutePath in sel }

    Scaffold(topBar = {
        if (sel.isNotEmpty()) com.multiapp.ui.SelTopBar(sel.size, onClose = { sel.clear() },
            onSelectAll = { sel.clear(); sel.addAll(shownNow.map { it.file.absolutePath }) },
            onInvert = { val inv = shownNow.map { it.file.absolutePath }.filterNot { it in sel }; sel.clear(); sel.addAll(inv) })
        else ToolBar("Aufnahmen", nav, onBack) {
            IconButton(onClick = { query = if (query == null) "" else null }) { Icon(Icons.Rounded.Search, "Suchen") }
            var more by remember { mutableStateOf(false) }
            if (com.multiapp.data.RecTexts.possible(ctx)) Box {
                IconButton(onClick = { more = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                DropdownMenu(more, { more = false }) {
                    val p = com.multiapp.data.Store.prefs
                    com.multiapp.ui.MenuCheck("Von selbst in Text umwandeln", p.recText) { setPrefs(p.copy(recText = !p.recText)); more = false }
                }
            }
        }
    }, bottomBar = {
        if (sel.isNotEmpty()) {
            val one = picked.singleOrNull()
            com.multiapp.ui.SelBar(listOf(
                com.multiapp.ui.SelAction(Icons.Rounded.Share, "Teilen") { com.multiapp.data.FileOps.share(ctx, picked.map { it.file }); sel.clear() },
                com.multiapp.ui.SelAction(Icons.Rounded.DriveFileRenameOutline, "Umbenennen", enabled = one != null) { one?.let { renameFor = it.file }; sel.clear() },
                com.multiapp.ui.SelAction(Icons.Rounded.Delete, "Papierkorb") {
                    if (picked.any { Music.current == it.file }) Music.stop()
                    com.multiapp.ui.trashWithUndo(ctx, picked.map { it.file }) { Recordings.changed() }
                    sel.clear()
                },
                com.multiapp.ui.SelAction(Icons.Rounded.BookmarkAdd, "Marke hier setzen", enabled = one != null && Music.current == one.file) {
                    one?.let { Recordings.setMarks(ctx, it.file, it.marks + Music.position().first.toLong()) }; sel.clear()
                },
                com.multiapp.ui.SelAction(Icons.Rounded.Close, "Marken löschen", enabled = picked.any { it.marks.isNotEmpty() }) {
                    picked.filter { it.marks.isNotEmpty() }.forEach { Recordings.setMarks(ctx, it.file, emptyList()) }; sel.clear()
                },
            ), title = one?.title ?: "${sel.size} Aufnahmen", kind = "recordings")
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            query?.let { q -> SearchField(q, { query = it }, "Aufnahmen durchsuchen", onClose = { query = null }, modifier = Modifier.padding(horizontal = 12.dp)) }
            RecordCard(onRecord = { record() })
            val q = query.orEmpty().trim().lowercase()
            val shown = shownNow
            if (shown.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    // picked look 8A: a button in the empty page; a search without hits offers „Überall suchen“
                    if (q.isEmpty()) EmptyState(Icons.Rounded.Mic, Color(0xFFE53935), "Noch keine Aufnahmen", "Pause und Marken gehen auch mit ausgeschaltetem Bildschirm über die Benachrichtigung.",
                        action = "Aufnehmen", onAction = { record() })
                    else EmptyState(Icons.Rounded.Search, MaterialTheme.colorScheme.outline, "Nichts gefunden", "Keine Aufnahme heißt so, und gesagt wurde es auch in keiner, die schon Text hat.",
                        size = com.multiapp.ui.EmptySize.SEARCH, onSearchAll = com.multiapp.ui.searchAllFor(query))
                }
            } else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(shown, key = { it.file.absolutePath }) { r ->
                    val k = r.file.absolutePath
                    RecRow(r, selecting = sel.isNotEmpty(), selected = k in sel, said = said[r.file.name], onOpen = { pageAt = said[r.file.name]?.first; page = r.file.name }) { if (k in sel) sel.remove(k) else sel.add(k) }
                }
            }
        }
    }
    renameFor?.let { f ->
        NameDialog("Umbenennen", f.nameWithoutExtension) { name ->
            renameFor = null
            if (name != null && name != f.nameWithoutExtension && !Recordings.rename(ctx, f, name)) toast(ctx, "Diesen Namen gibt es schon")
        }
    }
}

/** The big card on top: time, level, pause / record, mark, stop. */
@Composable
private fun RecordCard(onRecord: () -> Unit) {
    val ctx = LocalContext.current
    var ms by remember { mutableLongStateOf(0L) }
    val levels = remember { mutableStateListOf<Float>() }
    var askDiscard by remember { mutableStateOf(false) }
    LaunchedEffect(Recordings.active) { if (!Recordings.active) askDiscard = false }
    LaunchedEffect(Recordings.active, Recordings.paused) {
        if (!Recordings.active) { levels.clear(); ms = 0L; return@LaunchedEffect }
        while (true) {
            ms = Recordings.elapsed()
            if (!Recordings.paused) { levels.add(Recordings.level()); if (levels.size > 60) levels.removeAt(0) }
            delay(100)
        }
    }
    val cs = MaterialTheme.colorScheme
    Surface(shape = rs(22), color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(12.dp)) {
        Column(Modifier.padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(Recordings.clock(ms), fontSize = 44.sp, fontWeight = FontWeight.Light)
            if (Recordings.active) {
                val bar = if (Recordings.paused) cs.outline else Color(0xFFE53935)
                Canvas(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 24.dp)) {
                    val n = 60
                    val step = size.width / n
                    levels.forEachIndexed { i, v ->
                        val h = (v.coerceAtLeast(.04f)) * size.height
                        val x = (n - levels.size + i) * step + step / 2
                        drawLine(bar, Offset(x, size.height / 2 - h / 2), Offset(x, size.height / 2 + h / 2), step * .6f)
                    }
                }
                Text(if (Recordings.paused) "Pausiert" else if (Recordings.marks.isEmpty()) "Aufnahme läuft" else "Aufnahme läuft · ${com.multiapp.ui.anz(Recordings.marks.size, "Marke")}",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            } else Text("Bereit", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp))
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = { Recordings.mark(ctx); toast(ctx, "Marke bei ${Recordings.clock(Recordings.elapsed())}") }, enabled = Recordings.active) {
                    Icon(Icons.Rounded.BookmarkAdd, "Marke setzen")
                }
                Box(Modifier.size(68.dp).clip(CircleShape).background(Color(0xFFE53935)).clickable {
                    when {
                        !Recordings.active -> onRecord()
                        Recordings.paused -> Recordings.resume(ctx)
                        else -> Recordings.pause(ctx)
                    }
                }, contentAlignment = Alignment.Center) {
                    Icon(when { !Recordings.active -> Icons.Rounded.FiberManualRecord; Recordings.paused -> Icons.Rounded.FiberManualRecord; else -> Icons.Rounded.Pause },
                        when { !Recordings.active -> "Aufnehmen"; Recordings.paused -> "Weiter aufnehmen"; else -> "Pause" }, tint = Color.White, modifier = Modifier.size(34.dp))
                }
                FilledTonalIconButton(onClick = {
                    val f = Recordings.stop(ctx)
                    toast(ctx, if (f != null) "Gespeichert: ${f.nameWithoutExtension}" else "Nichts aufgenommen")
                }, enabled = Recordings.active) { Icon(Icons.Rounded.Stop, "Stopp und speichern") }
            }
            if (Recordings.active) TextButton(onClick = { askDiscard = true }) { Text("Verwerfen") }
        }
    }
    // ask first (bugs 2A), then „Aufnahme verworfen · Rückgängig“ for 6 s (2B)
    if (askDiscard && Recordings.active) {
        val len = Recordings.clock(ms)
        com.multiapp.ui.ConfirmDialog("Aufnahme verwerfen?", "$len Min. Aufnahme gehen verloren.", "Verwerfen", onDismiss = { askDiscard = false }) {
            val keep = Recordings.cancel(ctx)
            if (keep != null) com.multiapp.ui.Undo.show("Aufnahme verworfen ($len)") {
                keep()
                toast(ctx, "Aufnahme wiederhergestellt")
            } else toast(ctx, "Aufnahme verworfen")
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun RecRow(r: Recordings.Rec, selecting: Boolean, selected: Boolean, said: Pair<Long, String>?, onOpen: () -> Unit, onToggle: () -> Unit) {
    val ctx = LocalContext.current
    val now = Music.current == r.file
    fun play(at: Long = 0) {
        if (!now) Music.playQueue(ctx, listOf(r.file), 0)
        else if (!Music.playing) Music.toggle()
        if (at > 0) Music.seek(at.toInt())
    }
    // no buttons on rows: long-press selects, the bars hold rename, share and delete (re-check 13A)
    Surface(shape = rs(14), color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp)) {
        Column(Modifier.combinedClickable(onLongClick = onToggle) { if (selecting) onToggle() else onOpen() }
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // the symbol plays, the row opens the recording with its words
                Icon(if (now && Music.playing) Icons.Rounded.Pause else Icons.Rounded.PlayCircle, if (now && Music.playing) "Pause" else "Abspielen",
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.clip(CircleShape).clickable { if (selecting) onToggle() else if (now && Music.playing) Music.toggle() else play() }.padding(6.dp).size(32.dp))
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(r.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (now) FontWeight.Medium else FontWeight.Normal)
                    val sub = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(r.file.lastModified())) +
                        if (r.marks.isNotEmpty()) " · ${com.multiapp.ui.anz(r.marks.size, "Marke")}" else ""
                    val hasText = remember(com.multiapp.data.RecTexts.version, r.file) { com.multiapp.data.RecTexts.of(ctx, r.file)?.parts?.isNotEmpty() == true }
                    val more = when { com.multiapp.data.RecTexts.working == r.file.name -> " · wird zu Text"; hasText -> " · mit Text"; else -> "" }
                    Text(sub + more, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (said != null) Text("bei ${Recordings.clock(said.first)} · „${said.second}“", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                Text(Recordings.clock(r.dur), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (selecting) com.multiapp.ui.SelCircle(selected, Modifier.padding(start = 10.dp))
            }
            // marks: tap jumps there
            if (r.marks.isNotEmpty()) LazyRow(Modifier.padding(start = 40.dp, top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(r.marks) { m ->
                    AssistChip(onClick = { play(m) }, label = { Text(Recordings.clock(m)) },
                        leadingIcon = { Icon(Icons.Rounded.Bookmark, null, Modifier.size(16.dp)) })
                }
            }
        }
    }
}
