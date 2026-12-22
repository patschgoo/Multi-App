package com.multiapp.screens

import com.multiapp.ui.anz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.platform.LocalContext
import com.multiapp.ui.toast
import java.io.File

/**
 * „Umbenennen“ from a selection outside Dateien (Galerie, Dokumente, Audio; picked 13A).
 * Never overwrites: if the name is taken in that folder, it says so and keeps the old name.
 */
@Composable
fun RenameFileDialog(f: File, onDismiss: () -> Unit, onDone: (File) -> Unit) {
    val ctx = LocalContext.current
    FileNameDialog(f, blockTaken = true) { name ->
        onDismiss()
        val n = name?.trim().orEmpty()
        if (n.isEmpty() || n == f.name) return@FileNameDialog
        if (n.contains('/')) { toast(ctx, "Der Name darf kein „/“ enthalten"); return@FileNameDialog }
        val to = File(f.parentFile, n)
        if (to.exists() && !to.path.equals(f.path, ignoreCase = true)) { toast(ctx, "„$n“ gibt es hier schon"); return@FileNameDialog }
        if (f.renameTo(to)) {
            notifyRenamed(ctx, listOf(f to to))
            onDone(to)
        } else toast(ctx, "Umbenennen fehlgeschlagen")
    }
}

/**
 * Rename a file (picked 2A): the keyboard opens, the name without its ending is selected (so typing keeps „.jpg“),
 * and a hint warns when the ending changes, because the file may then not open any more. Folders get the whole name selected.
 */
@Composable
fun FileNameDialog(f: File, title: String = "Umbenennen", blockTaken: Boolean = false, onResult: (String?) -> Unit) {
    val name = f.name
    val dot = if (f.isDirectory) -1 else name.lastIndexOf('.').takeIf { it > 0 } ?: -1
    var v by remember { mutableStateOf(TextFieldValue(name, TextRange(0, if (dot > 0) dot else name.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val oldExt = if (dot > 0) name.substring(dot + 1) else ""
    val t = v.text.trim()
    val newExt = t.lastIndexOf('.').takeIf { it > 0 }?.let { t.substring(it + 1) } ?: ""
    val extChanged = !f.isDirectory && oldExt.isNotEmpty() && !newExt.equals(oldExt, ignoreCase = true)
    // what's wrong with the name, right under the field (picked 6C)
    val err = when {
        t.isEmpty() || t == name -> null
        t.contains('/') -> "Der Name darf kein „/“ enthalten"
        t == "." || t == ".." -> "Dieser Name geht nicht"
        blockTaken && !t.equals(name, ignoreCase = true) && File(f.parentFile, t).exists() -> "„$t“ gibt es hier schon"
        else -> null
    }
    AlertDialog(
        onDismissRequest = { onResult(null) },
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(v, { v = it }, Modifier.focusRequester(focus), singleLine = true,
                    isError = err != null, supportingText = err?.let { e -> { Text(e) } },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (t.isNotEmpty() && err == null) onResult(t) }))
                if (extChanged) Text(
                    if (newExt.isEmpty()) "Die Endung „.$oldExt“ fehlt. Die Datei lässt sich dann vielleicht nicht mehr öffnen."
                    else "Die Endung ändert sich von „.$oldExt“ zu „.$newExt“. Die Datei lässt sich dann vielleicht nicht mehr öffnen.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onResult(t) }, enabled = t.isNotEmpty() && err == null) { Text("OK") } },
        dismissButton = { TextButton(onClick = { onResult(null) }) { Text("Abbrechen") } },
    )
}

/**
 * „Umbenennen“ with several files selected (picked 7A): numbering („Urlaub_###“) or find/replace, with a live preview.
 * Endings stay; it refuses when two files would get the same name or a name is taken. [onDone] gets the (old, new) pairs for Rückgängig.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun BatchRenameDialog(files: List<File>, onDismiss: () -> Unit, onDone: (List<Pair<File, File>>) -> Unit) {
    val ctx = LocalContext.current
    // the folders are read once off the main thread (dates, folder flags, names already there); typing then only compares
    class Info(val sorted: List<File>, val dirs: Set<Int>, val taken: Map<String, Set<String>>)
    val info by androidx.compose.runtime.produceState<Info?>(null, files) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val s = files.map { it to it.lastModified() }.sortedWith(compareBy({ it.second }, { it.first.name.lowercase() })).map { it.first }
            Info(s, s.indices.filter { s[it].isDirectory }.toSet(),
                s.mapNotNull { it.parentFile }.distinct().associate { d -> d.absolutePath to (d.list()?.map { it.lowercase() }?.toSet() ?: emptySet()) })
        }
    }
    val inf = info ?: return
    val sorted = inf.sorted
    var mode by remember { mutableStateOf(com.multiapp.data.BatchRename.Mode.NUMBER) }
    var pattern by remember { mutableStateOf(sorted.first().parentFile?.name?.let { "${it}_###" } ?: "Datei_###") }
    var find by remember { mutableStateOf("") }
    var repl by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val names = com.multiapp.data.BatchRename.plan(sorted.map { it.name }, mode, pattern, find, repl, isDir = { it in inf.dirs })
    val problem = com.multiapp.data.BatchRename.problem(sorted, names) { f, n -> n.lowercase() in inf.taken[f.parentFile?.absolutePath].orEmpty() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("${anz(sorted.size, "Element")} umbenennen") },
        text = {
            Column {
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.FilterChip(mode == com.multiapp.data.BatchRename.Mode.NUMBER, { mode = com.multiapp.data.BatchRename.Mode.NUMBER }, { Text("Nummerieren") })
                    androidx.compose.material3.FilterChip(mode == com.multiapp.data.BatchRename.Mode.REPLACE, { mode = com.multiapp.data.BatchRename.Mode.REPLACE }, { Text("Suchen und ersetzen") })
                }
                if (mode == com.multiapp.data.BatchRename.Mode.NUMBER) {
                    OutlinedTextField(pattern, { pattern = it }, Modifier.padding(top = 8.dp), singleLine = true, label = { Text("Name") },
                        supportingText = { Text("# wird zur Nummer, ### = 001, 002 …") })
                } else {
                    OutlinedTextField(find, { find = it }, Modifier.padding(top = 8.dp), singleLine = true, label = { Text("Suchen") })
                    OutlinedTextField(repl, { repl = it }, Modifier.padding(top = 4.dp), singleLine = true, label = { Text("Ersetzen durch") })
                }
                Text("Vorschau", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 220.dp)) {
                    items(sorted.size) { i ->
                        val changed = names[i] != sorted[i].name
                        Column(Modifier.padding(vertical = 3.dp)) {
                            Text(sorted[i].name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text("→ " + names[i], style = MaterialTheme.typography.bodyMedium,
                                color = if (changed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                }
                if (problem != null) Text(problem, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = problem == null && !busy && names.indices.any { names[it] != sorted[it].name }, onClick = {
                busy = true
                scope.launch {
                    val done = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.multiapp.data.BatchRename.run(sorted, names) }
                    notifyRenamed(ctx, done)
                    if (done.size < names.indices.count { names[it] != sorted[it].name }) toast(ctx, "Nicht alle Dateien konnten umbenannt werden")
                    onDismiss(); onDone(done)
                }
            }) { Text("Umbenennen") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Abbrechen") } },
    )
}

/** Puts batch renames back (Rückgängig). */
fun undoBatchRename(ctx: android.content.Context, done: List<Pair<File, File>>) {
    val back = done.map { it.second } to done.map { it.first.name }
    val r = com.multiapp.data.BatchRename.run(back.first, back.second)
    notifyRenamed(ctx, r)
}

/**
 * After renaming anywhere (Dateien, Galerie, Dokumente, Audio, several at once): Android's media index learns the new
 * names, and Galerie and Musik show them right away instead of the old, now missing files.
 */
fun notifyRenamed(ctx: android.content.Context, done: List<Pair<File, File>>) {
    if (done.isEmpty()) return
    val app = ctx.applicationContext
    val main = android.os.Handler(android.os.Looper.getMainLooper())
    // reading places, bookmarks, playlists, favourites and links go along
    com.multiapp.data.Moved.apply(app, done)
    val paths = done.flatMap { listOf(it.first.absolutePath, it.second.absolutePath) }.toTypedArray()
    var left = paths.size
    runCatching {
        android.media.MediaScannerConnection.scanFile(app, paths, null) { _, _ ->
            main.post { left--; if (left <= 0) com.multiapp.data.Gallery.version++ }
        }
    }
    main.post { com.multiapp.data.Gallery.version++ }
}

/** Files with a reading place, playlist, favourite or link that got a new name in another app: take it all along? (second check 5B) */
@Composable
fun MovedAsk() {
    val l = com.multiapp.data.Moved.found
    if (l.isEmpty()) return
    val ctx = androidx.compose.ui.platform.LocalContext.current
    AlertDialog(
        onDismissRequest = { com.multiapp.data.Moved.later() },
        title = { Text(if (l.size == 1) "Datei wiedergefunden" else "${l.size} Dateien wiedergefunden") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text((if (l.size == 1) "Diese Datei wurde" else "Diese Dateien wurden") + " in einer anderen App umbenannt oder verschoben. Lesestellen, Lesezeichen, Markierungen, Playlists, Favoriten und Verknüpfungen mitnehmen?")
                l.take(30).forEach { (a, b) ->
                    Column {
                        Text(a.name, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("→ " + if (a.name == b.name) (b.parentFile?.name ?: b.path) + "/" + b.name else b.name, fontSize = 14.sp)
                    }
                }
                if (l.size > 30) Text("und ${l.size - 30} weitere", fontSize = 13.sp)
            }
        },
        confirmButton = { TextButton(onClick = { com.multiapp.data.Moved.answer(ctx, true); com.multiapp.ui.toast(ctx, "Mitgenommen") }) { Text("Mitnehmen") } },
        dismissButton = { TextButton(onClick = { com.multiapp.data.Moved.answer(ctx, false) }) { Text("Nein") } },
    )
}
