package com.multiapp.screens

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.multiapp.data.Convert
import com.multiapp.data.FileOps
import com.multiapp.data.Music
import com.multiapp.data.Note
import com.multiapp.data.RecText
import com.multiapp.data.RecTexts
import com.multiapp.data.Recordings
import com.multiapp.data.SpeechIn
import com.multiapp.data.Store
import com.multiapp.data.Task
import com.multiapp.ui.Act
import com.multiapp.ui.MenuLine
import com.multiapp.ui.Mod
import com.multiapp.ui.Nav
import com.multiapp.ui.SymbolRow
import com.multiapp.ui.anz
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.delay

/** One recording with its words (picked 11A): the player on top, below what was said; tapping a sentence plays from there. */
@Composable
fun RecordingPage(r: Recordings.Rec, nav: Nav, startAt: Long?, onBack: () -> Unit) {
    val ctx = LocalContext.current
    BackHandler { onBack() }
    val here = Music.current == r.file
    var pos by remember { mutableLongStateOf(startAt ?: 0L) }
    var drag by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(here, Music.playing) { while (Music.current == r.file) { pos = Music.position().first.toLong(); delay(if (Music.playing) 200 else 600) } }
    fun play(at: Long) {
        if (Music.current != r.file) Music.playQueue(ctx, listOf(r.file), 0) else if (!Music.playing) Music.toggle()
        Music.seek(at.toInt()); pos = at
    }
    fun skip(ms: Long) { val to = (pos + ms).coerceIn(0, (r.dur - 500).coerceAtLeast(0)); if (here) Music.seek(to.toInt()); pos = to }
    val text = remember(RecTexts.version, r.file) { RecTexts.of(ctx, r.file) }
    val busy = RecTexts.working == r.file.name
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) RecTexts.make(ctx, listOf(r.file)) else toast(ctx, "Android braucht dafür die Mikrofon-Erlaubnis, auch wenn nur die Datei gelesen wird.")
    }
    fun make() { if (SpeechIn.hasPermission(ctx)) RecTexts.make(ctx, listOf(r.file)) else ask.launch(Manifest.permission.RECORD_AUDIO) }
    var menu by remember { mutableStateOf(false) }
    var tasks by remember { mutableStateOf<List<Pair<Long, String>>?>(null) }

    Scaffold(topBar = {
        ToolBar(r.title, nav, onBack) {
            IconButton(onClick = { FileOps.share(ctx, listOf(r.file)) }) { Icon(Icons.Rounded.Share, "Teilen") }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                DropdownMenu(menu, { menu = false }) {
                    MenuLine("Marke hier setzen", Icons.Rounded.BookmarkAdd) { menu = false; Recordings.setMarks(ctx, r.file, r.marks + pos); toast(ctx, "Marke bei ${Recordings.clock(pos)}") }
                    if (text?.done == true && RecTexts.possible(ctx)) MenuLine("Text neu erstellen", Icons.Rounded.Refresh) { menu = false; RecTexts.set(ctx, r.file, null); make() }
                }
            }
        }
    }, bottomBar = {
        if (text != null && text.parts.isNotEmpty()) Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            SymbolRow(listOf(
                Act("Als Notiz", Icons.Rounded.StickyNote2) {
                    val n = Note(title = r.title, body = text.withTimes(Recordings::clock))
                    Store.upsertNote(n); nav.open(Mod.NOTIZEN, "open:${n.id}"); toast(ctx, "Notiz angelegt")
                },
                Act("Aufgaben finden", Icons.Rounded.AddTask) { val t = RecText.tasks(text.parts); if (t.isEmpty()) toast(ctx, "Keine Aufgaben gefunden (Sätze mit „muss“, „bitte“, „nicht vergessen“ …)") else tasks = t },
                Act("Kopieren", Icons.Rounded.ContentCopy) { com.multiapp.ui.copyText(ctx, text.plain, r.title) },
            ), Modifier.navigationBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp))
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                val now = drag ?: pos.toFloat()
                Text(Recordings.clock(now.toLong()), style = MaterialTheme.typography.bodySmall)
                Slider(now.coerceIn(0f, r.dur.coerceAtLeast(1).toFloat()), { drag = it }, Modifier.weight(1f).padding(horizontal = 10.dp), valueRange = 0f..r.dur.coerceAtLeast(1).toFloat(),
                    onValueChangeFinished = { drag?.let { pos = it.toLong(); if (here) Music.seek(it.toInt()) }; drag = null })
                Text(Recordings.clock(r.dur), style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { skip(-10_000) }) { Icon(Icons.Rounded.Replay10, "10 Sekunden zurück", Modifier.size(30.dp)) }
                IconButton(onClick = { if (here && Music.playing) Music.toggle() else play(pos) }, Modifier.size(60.dp)) {
                    val on = here && Music.playing
                    Icon(if (on) Icons.Rounded.PauseCircle else Icons.Rounded.PlayCircle, if (on) "Pause" else "Abspielen", Modifier.size(54.dp), tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = { skip(10_000) }) { Icon(Icons.Rounded.Forward10, "10 Sekunden vor", Modifier.size(30.dp)) }
            }
            if (r.marks.isNotEmpty()) LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(r.marks) { m -> AssistChip(onClick = { play(m) }, label = { Text(Recordings.clock(m)) }, leadingIcon = { Icon(Icons.Rounded.Bookmark, null, Modifier.size(16.dp)) }) }
            }
            if (busy) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Wird zu Text · ${(RecTexts.progress * 100).toInt()} %", style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(progress = { RecTexts.progress }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                }
                TextButton(onClick = { RecTexts.cancel() }) { Text("Anhalten") }
            }
            if (text != null && text.parts.isNotEmpty()) {
                val list = rememberLazyListState(startAt?.let { text.indexAt(it) }?.coerceAtLeast(0) ?: 0)
                val now = if (here || startAt != null) text.indexAt(pos) else -1
                // the sentence being said stays in view
                LaunchedEffect(now) {
                    if (now >= 0 && Music.playing && !list.isScrollInProgress && list.layoutInfo.visibleItemsInfo.none { it.index == now }) list.animateScrollToItem(now)
                }
                Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    LazyColumn(state = list, contentPadding = PaddingValues(vertical = 8.dp)) {
                        itemsIndexed(text.parts) { i, (ms, t) ->
                            Row(Modifier.fillMaxWidth().clickable { play(ms) }.padding(horizontal = 14.dp, vertical = 6.dp)) {
                                Text(Recordings.clock(ms), Modifier.width(if (r.dur >= 3_600_000) 62.dp else 46.dp).padding(top = 2.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(t, Modifier.weight(1f), color = if (i == now) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                        if (!text.done && !busy) item { TextButton(onClick = { make() }, modifier = Modifier.padding(start = 8.dp)) { Text("Weiter ab ${Recordings.clock(text.upTo ?: 0)}") } }
                    }
                }
            } else if (!busy) Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                val why = RecTexts.problem?.takeIf { it.first == r.file.name }?.second
                Text(when {
                    why != null -> why
                    text?.done == true -> "In dieser Aufnahme wurde nichts verstanden."
                    !RecTexts.possible(ctx) -> if (android.os.Build.VERSION.SDK_INT < 33) "Aufnahmen in Text umwandeln kann das Handy erst ab Android 13." else SpeechIn.unusableText(ctx)
                    RecTexts.waiting(r.file) -> "Kommt gleich dran."
                    else -> "Das Handy schreibt die Aufnahme mit, ohne Internet. Danach: Satz antippen und dorthin springen, als Notiz sichern, Aufgaben finden."
                }, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                if (RecTexts.possible(ctx) && !RecTexts.waiting(r.file)) Button(onClick = { RecTexts.set(ctx, r.file, null); make() }, modifier = Modifier.padding(top = 14.dp)) {
                    Text(if (why != null || text?.done == true) "Noch einmal versuchen" else "In Text umwandeln")
                }
            } else Box(Modifier.weight(1f))
        }
    }
    tasks?.let { found -> RecTasksSheet(r, found) { tasks = null } }
}

/** What sounded like something to do: tick what becomes an Aufgabe. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecTasksSheet(r: Recordings.Rec, found: List<Pair<Long, String>>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val on = remember { mutableStateListOf<Int>().also { it.addAll(found.indices) } }
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss) {
        Text("Klingt nach Aufgaben", Modifier.padding(horizontal = 20.dp).padding(bottom = 6.dp), style = MaterialTheme.typography.titleLarge)
        LazyColumn(Modifier.weight(1f, fill = false)) {
            itemsIndexed(found) { i, (ms, t) ->
                Row(Modifier.fillMaxWidth().clickable { if (i in on) on.remove(i) else on.add(i) }.padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(i in on, { if (i in on) on.remove(i) else on.add(i) })
                    Column(Modifier.weight(1f)) {
                        Text(t)
                        Text("bei ${Recordings.clock(ms)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Button(enabled = on.isNotEmpty(), modifier = Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), onClick = {
            val made = on.sorted().flatMap { i -> Convert.tasksFromLines(found[i].second, Task.DEFAULT_LIST).map { it.copy(note = "Aus der Aufnahme „${r.title}“, ${Recordings.clock(found[i].first)}") } }
            made.forEach { Store.upsertTask(it); if (it.reminder != null) com.multiapp.data.Reminders.schedule(ctx, it) }
            toast(ctx, "${anz(made.size, "Aufgabe")} angelegt")
            onDismiss()
        }) { Text(if (on.size == 1) "1 Aufgabe anlegen" else "${on.size} Aufgaben anlegen", fontWeight = FontWeight.Medium) }
    }
}
