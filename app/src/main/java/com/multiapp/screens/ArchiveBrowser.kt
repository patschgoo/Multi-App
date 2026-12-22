package com.multiapp.screens

import com.multiapp.ui.anz

import com.multiapp.ui.rs
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.ArchiveJob
import com.multiapp.data.ArchiveOps
import com.multiapp.data.FileOps
import com.multiapp.data.NeedsPassword
import com.multiapp.data.WrongPassword
import com.multiapp.screens.viewers.ViewerHost
import com.multiapp.screens.viewers.Viewers
import com.multiapp.ui.fmtSize
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.material.icons.rounded.FolderZip

/** One row in the browser: a file, or a folder made up of the entries below it. */
private data class Item(val name: String, val path: String, val isDir: Boolean, val size: Long, val entry: ArchiveOps.Entry?)

/**
 * Looks inside an archive (ZIP, RAR, 7z, TAR, GZ, ISO, APK, …) without unpacking it:
 * walk through its folders, open single files, or unpack only what is selected.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ArchiveBrowser(start: File, onClose: () -> Unit, onExtracted: (File) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // Archives opened from inside other archives stack up; Back returns to the outer one.
    var stack by remember { mutableStateOf(listOf(start)) }
    val file = stack.last()
    var password by remember(file) { mutableStateOf<String?>(null) }
    var askPw by remember(file) { mutableStateOf(false) }
    var pwWrong by remember(file) { mutableStateOf(false) }
    var entries by remember(file) { mutableStateOf<List<ArchiveOps.Entry>?>(null) }
    var error by remember(file) { mutableStateOf<String?>(null) }
    var prefix by remember(file) { mutableStateOf("") }
    var selected by remember(file) { mutableStateOf(setOf<String>()) }
    var reload by remember { mutableIntStateOf(0) }
    // result of „Testen“: true = in Ordnung, false = beschädigt, with the text
    var tested by remember(file) { mutableStateOf<Pair<Boolean, String>?>(null) }
    var testing by remember(file) { mutableStateOf(false) }
    var viewing by remember(file) { mutableStateOf<Pair<com.multiapp.screens.viewers.VK, File>?>(null) }
    var menu by remember { mutableStateOf(false) }
    // picked 8A/9B: change ZIP/7z in place, turn anything into ZIP/7z, rescue damaged ZIPs (only the real file, not one opened from inside)
    val arch = rememberArchiveActions()
    val editable = stack.size == 1 && ArchiveOps.canEdit(file)
    val isZip = stack.size == 1 && file.extension.equals("zip", true)
    val addPicker = rememberFilePicker("Zum Archiv hinzufügen") { uris ->
        if (uris.isEmpty()) return@rememberFilePicker
        scope.launch {
            val copies = withContext(Dispatchers.IO) {
                val dir = File(ctx.cacheDir, "archive-add/" + System.nanoTime()).apply { mkdirs() }
                uris.mapIndexedNotNull { i, u ->
                    runCatching {
                        val f = ArchiveOps.uniqueFile(dir, com.multiapp.data.SafeName.of(ArchiveOps.displayName(ctx, u), "datei_$i"))
                        ctx.contentResolver.openInputStream(u)?.use { ins -> f.outputStream().use { ins.copyTo(it) } }
                        f
                    }.getOrNull()
                }
            }
            arch.edit(file, password, copies, prefix, emptyList(), entries.orEmpty()) { copies.firstOrNull()?.parentFile?.deleteRecursively(); reload++ }
        }
    }

    LaunchedEffect(file, reload) {
        entries = null; error = null
        val r = withContext(Dispatchers.IO) { runCatching { ArchiveOps.list(file, password) } }
        r.onSuccess { entries = it }.onFailure { e ->
            when (e) {
                is NeedsPassword -> askPw = true
                is WrongPassword -> { pwWrong = true; askPw = true }
                else -> error = com.multiapp.data.ErrorText.of(e).takeIf { it != com.multiapp.data.ErrorText.UNKNOWN } ?: "Archiv kann nicht gelesen werden"
            }
        }
    }

    val all = entries.orEmpty()
    // Children of the current folder; folders that only exist as paths are added too.
    val items = remember(all, prefix) {
        val map = linkedMapOf<String, Item>()
        all.forEach { e ->
            if (!e.path.startsWith(prefix) || e.path == prefix.trimEnd('/')) return@forEach
            val rest = e.path.removePrefix(prefix)
            val first = rest.substringBefore('/')
            if (first.isEmpty()) return@forEach
            val isDir = rest.contains('/') || e.isDir
            val key = prefix + first
            val old = map[key]
            map[key] = if (isDir) Item(first, key, true, (old?.size ?: 0L) + e.size.coerceAtLeast(0), old?.entry ?: e.takeIf { it.isDir && it.path == key })
            else Item(first, key, false, e.size, e)
        }
        map.values.sortedWith(compareByDescending<Item> { it.isDir }.thenBy { it.name.lowercase() })
    }

    // a file from the archive in Multi-App's own viewer, over the archive
    viewing?.let { (k, f) -> ViewerHost(f, k, onClose = { viewing = null }); return }

    fun back() {
        when {
            selected.isNotEmpty() -> selected = emptySet()
            prefix.isNotEmpty() -> prefix = prefix.trimEnd('/').substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
            stack.size > 1 -> stack = stack.dropLast(1)
            else -> onClose()
        }
    }
    BackHandler { back() }

    /** The entries behind the chosen rows (a folder stands for everything below it). */
    fun chosen(paths: Set<String>): List<ArchiveOps.Entry> = paths.flatMap { p ->
        val exact = all.filter { it.path == p }
        if (exact.isNotEmpty() && exact.none { it.isDir }) exact
        else exact + all.filter { it.path.startsWith("$p/") }
    }.distinctBy { it.index }

    fun extract(paths: Set<String>?) {
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    if (paths == null) ArchiveOps.extract(file, password)
                    else {
                        val dest = ArchiveOps.uniqueDir(file.parentFile?.takeIf { it.canWrite() } ?: ArchiveOps.downloads, ArchiveOps.baseName(file))
                        ArchiveOps.extractEntries(file, password, all, chosen(paths), prefix, dest)
                        dest
                    }
                }
            }
            r.onSuccess { toast(ctx, "Entpackt nach ${it.name}"); selected = emptySet(); onExtracted(it) }
                .onFailure { e ->
                    when (e) {
                        is NeedsPassword -> askPw = true
                        is WrongPassword -> { pwWrong = true; askPw = true }
                        else -> toast(ctx, "Fehler: " + com.multiapp.data.ErrorText.of(e))
                    }
                }
        }
    }

    fun test() {
        testing = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { ArchiveOps.test(file, password) } }
            testing = false
            r.onSuccess { tested = true to it.removePrefix("Getestet · ") }.onFailure { e ->
                when (e) {
                    is NeedsPassword -> askPw = true
                    is WrongPassword -> { pwWrong = true; askPw = true }
                    else -> tested = false to com.multiapp.data.ErrorText.of(e)
                }
            }
        }
    }

    fun openItem(it: Item) {
        if (it.isDir) { prefix = it.path + "/"; return }
        val e = it.entry ?: return
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { ArchiveOps.extractToCache(ctx, file, password, all, e) } }
            r.onSuccess { f ->
                val own = Viewers.kind(f)
                if (ArchiveOps.canBrowse(f) && f.extension.lowercase() != "apk") stack = stack + f
                else if (own != null) { com.multiapp.data.EditBack.nowhere(f); viewing = own to f }
                else if (!FileOps.open(ctx, f)) toast(ctx, "Keine App zum Öffnen von .${f.extension} gefunden")
            }.onFailure { ex ->
                when (ex) {
                    is NeedsPassword -> askPw = true
                    is WrongPassword -> { pwWrong = true; askPw = true }
                    else -> toast(ctx, "Fehler: " + com.multiapp.data.ErrorText.of(ex))
                }
            }
        }
    }

    Scaffold(
        topBar = {
            if (selected.isNotEmpty()) com.multiapp.ui.SelTopBar(
                selected.size, onClose = { selected = emptySet() },
                onSelectAll = { selected = items.map { it.path }.toSet() },
                onRange = { selected = com.multiapp.ui.fillRange(items.map { it.path }, selected) },
                onInvert = { selected = items.map { it.path }.toSet() - selected },
            ) else TopAppBar(
                navigationIcon = { IconButton(onClick = { back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") } },
                title = {
                    Column {
                        Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (prefix.isEmpty()) "Inhalt" else "/" + prefix.trimEnd('/'), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                actions = {
                    if (file.extension.lowercase() == "apk" && stack.size == 1) IconButton(onClick = { FileOps.open(ctx, file) }) {
                        Icon(Icons.Rounded.InstallMobile, "Installieren")
                    }
                    IconButton(enabled = entries != null && !testing, onClick = { test() }) { Icon(Icons.Rounded.FactCheck, "Testen") }
                    TextButton(enabled = entries != null, onClick = { extract(null) }) { Text("Alles entpacken") }
                    if (stack.size == 1) Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                        androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
                            if (editable) androidx.compose.material3.DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Add, null) },
                                text = { Text(if (prefix.isEmpty()) "Dateien hinzufügen …" else "Dateien hier hinzufügen …") },
                                enabled = entries != null && !ArchiveJob.running,
                                onClick = { menu = false; addPicker() })
                            androidx.compose.material3.DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Transform, null) }, text = { Text("Umwandeln in ZIP oder 7z …") },
                                onClick = { menu = false; arch.askConvert = file to password })
                            if (isZip) androidx.compose.material3.DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Healing, null) }, text = { Text("Reparieren") },
                                onClick = { menu = false; arch.repair(file, password) { onExtracted(it) } })
                        }
                    }
                },
            )
        },
        bottomBar = {
            // the main action for picked entries sits below, like in Dateien
            if (selected.isNotEmpty()) com.multiapp.ui.SelBar(listOf(
                com.multiapp.ui.SelAction(Icons.Rounded.Unarchive, "Entpacken", key = "extract") { extract(selected) },
            ) + if (editable) listOf(
                com.multiapp.ui.SelAction(Icons.Rounded.Delete, "Aus dem Archiv entfernen", key = "remove") {
                    val gone = chosen(selected); selected = emptySet()
                    arch.edit(file, password, emptyList(), prefix, gone, all) { reload++ }
                },
            ) else emptyList(), title = selected.singleOrNull()?.substringAfterLast('/') ?: "${anz(selected.size, "Eintrag")}", kind = "archive")
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            ArchiveProgress()
            tested?.let { (ok, text) ->
                Surface(shape = com.multiapp.ui.rs(16), color = if (ok) com.multiapp.ui.Status.GUT.bg() else MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Row(Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (ok) Icons.Rounded.Verified else Icons.Rounded.Error, null, tint = if (ok) com.multiapp.ui.Status.GUT.fg() else MaterialTheme.colorScheme.onErrorContainer)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(if (ok) "Archiv ist in Ordnung" else "Archiv ist beschädigt", fontWeight = FontWeight.Medium,
                                color = if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onErrorContainer)
                            Text(text, style = MaterialTheme.typography.bodySmall, color = if (ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onErrorContainer)
                        }
                        IconButton(onClick = { tested = null }) { Icon(Icons.Rounded.Close, "Schließen", tint = if (ok) Color.White else MaterialTheme.colorScheme.onErrorContainer) }
                    }
                }
            }
            when {
                error != null -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error!!, color = MaterialTheme.colorScheme.error)
                    Button(onClick = { extract(null) }, modifier = Modifier.padding(top = 12.dp)) { Text("Trotzdem entpacken") }
                    if (isZip) TextButton(onClick = { arch.repair(file, password) { onExtracted(it) } }, modifier = Modifier.padding(top = 4.dp)) { Text("Reparieren") }
                }
                entries == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { if (!askPw) CircularProgressIndicator() }
                items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { com.multiapp.ui.EmptyState(androidx.compose.material.icons.Icons.Rounded.FolderZip, MaterialTheme.colorScheme.primary, "Leer", "In diesem Ordner des Archivs liegt nichts.") }
                else -> {
                    val files = all.count { !it.isDir }
                    Text("$files ${if (files == 1) "Datei" else "Dateien"} · ${fmtSize(all.sumOf { it.size.coerceAtLeast(0) })} entpackt · Lange drücken zum Auswählen",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                        items(items, key = { it.path }) { it ->
                            val sel = it.path in selected
                            Row(
                                Modifier.fillMaxWidth()
                                    .background(if (sel) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface)
                                    .combinedClickable(
                                        onClick = { if (selected.isNotEmpty()) selected = if (sel) selected - it.path else selected + it.path else openItem(it) },
                                        onLongClick = { selected = if (sel) selected - it.path else selected + it.path },
                                    )
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val (icon, color) = if (it.isDir) Icons.Rounded.Folder to MaterialTheme.colorScheme.primary
                                else kindIcon(FileOps.kind(File(it.name)))
                                Box(Modifier.size(40.dp).clip(rs(10)).background(color.copy(alpha = .15f)), contentAlignment = Alignment.Center) {
                                    Icon(icon, null, tint = color)
                                }
                                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                    Text(it.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(if (it.isDir) "Ordner" + (if (it.size > 0) " · " + fmtSize(it.size) else "") else if (it.size >= 0) fmtSize(it.size) else "",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (selected.isNotEmpty()) com.multiapp.ui.SelCircle(sel)
                            }
                        }
                    }
                }
            }
        }
    }

    ArchiveDialogs(arch) { onExtracted(it) }
    if (askPw) {
        var pw by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { askPw = false; if (entries == null) back() },
            title = { Text("Passwort") },
            text = { OutlinedTextField(pw, { pw = it; pwWrong = false }, label = { Text("Passwort für ${file.name}") }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                isError = pwWrong, supportingText = if (pwWrong) ({ Text("Falsches Passwort. Bitte noch einmal.") }) else null) },
            confirmButton = { TextButton(onClick = { askPw = false; pwWrong = false; password = pw; if (entries == null) reload++ }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { askPw = false; pwWrong = false; if (entries == null) back() }) { Text("Abbrechen") } },
        )
    }
}
