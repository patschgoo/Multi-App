package com.multiapp.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.ErrorText
import com.multiapp.data.net.BookServers
import com.multiapp.data.net.Opds
import com.multiapp.data.net.Secret
import com.multiapp.ui.Act
import com.multiapp.ui.DialogButtons
import com.multiapp.ui.EmptyState
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** „Auf dem Handy | Komga | Calibre | +“ on top of the Bibliothek (long-run 19A); only there once a server exists. */
@Composable
fun BookServerChips(selected: Long?, onPick: (Long?) -> Unit) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf<Long?>(null) }
    var edit by remember { mutableStateOf<BookServers.Server?>(null) }
    var remove by remember { mutableStateOf<BookServers.Server?>(null) }
    var add by remember { mutableStateOf(false) }
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { com.multiapp.ui.LongChip(selected == null, "Auf dem Handy") { onPick(null) } }
        items(BookServers.list.toList(), key = { it.id }) { s ->
            com.multiapp.ui.LongChip(selected == s.id, s.name, onLong = { menu = s.id }, menu = {
                DropdownMenu(menu == s.id, { menu = null }) {
                    com.multiapp.ui.MenuLine("Bearbeiten", Icons.Rounded.Edit) { menu = null; edit = s }
                    com.multiapp.ui.MenuLine("Server entfernen", Icons.Rounded.Delete) { menu = null; remove = s }
                }
            }) { onPick(s.id) }
        }
        item { com.multiapp.ui.LongChip(false, "Server", leading = Icons.Rounded.Add) { add = true } }
    }
    if (add) BookServerDialog(null, { add = false }) { add = false; onPick(it.id) }
    edit?.let { s -> BookServerDialog(s, { edit = null }) { edit = null; onPick(null); onPick(it.id) } }
    remove?.let { s -> com.multiapp.ui.ConfirmDialog("„${s.name}“ entfernen?", "Behaltene Bücher bleiben auf dem Handy, auf dem Server ändert sich nichts.", "Entfernen", { remove = null }) { onPick(null); BookServers.remove(ctx, s) } }
}

/** New server or changing one: the first page is read before it is saved. */
@Composable
fun BookServerDialog(old: BookServers.Server?, onDismiss: () -> Unit, onSaved: (BookServers.Server) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf(old?.kind ?: Opds.Kind.KOMGA) }
    var name by remember { mutableStateOf(old?.name.orEmpty()) }
    var address by remember { mutableStateOf(old?.let { Secret.open(it.address) }.orEmpty()) }
    var user by remember { mutableStateOf(old?.user.orEmpty()) }
    var pw by remember { mutableStateOf(old?.let { Secret.open(it.pass) }.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun save() {
        if (busy || address.isBlank()) return
        busy = true; error = null
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { BookServers.check(kind, address, user, pw) } }
                .onSuccess { (s, _) ->
                    val n = s.copy(id = old?.id ?: s.id, name = name.trim().ifEmpty { if (kind == Opds.Kind.OTHER) "Bücher-Server" else kind.label })
                    BookServers.put(ctx, n); onSaved(n)
                }.onFailure { error = ErrorText.of(it).let { e -> if (e == ErrorText.UNKNOWN) "Keine Verbindung. Stimmt die Adresse?" else e } }
            busy = false
        }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (old == null) "Bücher-Server" else "Server bearbeiten") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            com.multiapp.ui.FitSegments(Opds.Kind.entries.map { it.label }, kind.ordinal) { kind = Opds.Kind.entries[it] }
            Text(kind.hint, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Adresse") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri, imeAction = ImeAction.Next))
            OutlinedTextField(user, { user = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Benutzer") }, singleLine = true)
            OutlinedTextField(pw, { pw = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Passwort") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Name (leer = ${if (kind == Opds.Kind.OTHER) "Bücher-Server" else kind.label})") }, singleLine = true)
            if (busy) BusyRow("Server wird gefragt …")
            error?.let { Text(it, Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = { DialogButtons(Act("Speichern", enabled = !busy && address.isNotBlank()) { save() }, Act("Abbrechen") { onDismiss() }) })
}

private class BookStep(val title: String, val url: String?, val words: String? = null)

/** The catalogue of one server: folders as rows, books with their covers. Tap reads, ⤓ keeps the book on the phone. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookServerPane(id: Long, onLeave: () -> Unit, onOpen: (File) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = BookServers.list.firstOrNull { it.id == id } ?: run { LaunchedEffect(id) { onLeave() }; return }
    val mem = remember(id) { BookPaneMemory.of(id) }
    var steps by mem.steps
    var search by remember(id) { mutableStateOf("") }
    var entries by remember(id) { mutableStateOf<List<Opds.Entry>?>(null) }
    var next by remember(id) { mutableStateOf<String?>(null) }
    var error by remember(id) { mutableStateOf<String?>(null) }
    var more by remember(id) { mutableStateOf(false) }
    var info by remember(id) { mutableStateOf<Opds.Entry?>(null) }
    var again by remember(id) { mutableStateOf(0) }
    val step = steps.last()
    LaunchedEffect(id, step, again, s) {
        entries = null; error = null; next = null
        withContext(Dispatchers.IO) { runCatching { if (step.words != null) BookServers.search(s, step.url!!, step.words) else BookServers.page(s, step.url) } }
            .onSuccess { p -> entries = p.entries; next = p.next; if (p.search != null) mem.search = p.search }
            .onFailure { error = ErrorText.of(it).let { e -> if (e == ErrorText.UNKNOWN) "Der Server antwortet nicht" else e } }
    }
    BackHandler { if (steps.size > 1) steps = steps.dropLast(1) else onLeave() }
    fun read(e: Opds.Entry) { scope.launch { BookServers.open(ctx, s, e).onSuccess { onOpen(it) }.onFailure { toast(ctx, ErrorText.of(it)) } } }
    fun keep(e: Opds.Entry) { scope.launch { BookServers.keep(ctx, s, e).onSuccess { toast(ctx, "Bleibt offline auf dem Handy") }.onFailure { toast(ctx, ErrorText.of(it)) } } }
    fun find() { val l = mem.search; if (search.isNotBlank() && l != null) { steps = steps.filter { it.words == null } + BookStep("„${search.trim()}“", l, search.trim()) } }

    Column(Modifier.fillMaxSize()) {
        if (mem.search != null) OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), placeholder = { Text("Auf ${s.name} suchen") }, singleLine = true,
            shape = rs(50), leadingIcon = { Icon(Icons.Rounded.Search, null) }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { find() }))
        if (steps.size > 1) Text(steps.drop(1).joinToString(" › ") { it.title }, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
        val l = entries
        when {
            error != null -> EmptyState(Icons.Rounded.CloudOff, MaterialTheme.colorScheme.primary, "Keine Bücher von ${s.name}", error!!, action = "Noch einmal", onAction = { again++ })
            l == null -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            l.isEmpty() -> EmptyState(Icons.AutoMirrored.Rounded.MenuBook, MaterialTheme.colorScheme.primary, "Hier ist nichts", if (step.words != null) "Kein Buch mit diesem Wort auf dem Server." else "Dieser Bereich ist auf dem Server leer.")
            else -> PinchGrid(com.multiapp.data.GridArea.BOOKS, Modifier.fillMaxSize()) {
            LazyVerticalGrid(GridCells.Fixed(gridCols(com.multiapp.data.GridArea.BOOKS)), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                items(l.size, span = { i -> if (l[i].isBook || l[i].cover != null) GridItemSpan(1) else GridItemSpan(maxLineSpan) }) { i ->
                    val e = l[i]
                    fun go() { if (e.isBook) read(e) else steps = steps + BookStep(e.title, e.href) }
                    if (e.isBook || e.cover != null) BookCard(s, e, ::go, { if (e.isBook) info = e }) { keep(e) }
                    else Row(Modifier.fillMaxWidth().clip(rs(14)).background(MaterialTheme.colorScheme.surfaceContainerLow).clickable { go() }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(e.title)
                            if (e.text.isNotEmpty()) Text(e.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                next?.let { n -> item(span = { GridItemSpan(maxLineSpan) }) {
                    // the next page loads when its place comes into view
                    LaunchedEffect(n) {
                        if (more) return@LaunchedEffect
                        more = true
                        try {
                            withContext(Dispatchers.IO) { runCatching { BookServers.page(s, n) } }.onSuccess { p -> entries = entries.orEmpty() + p.entries; next = p.next.takeIf { it != n } }.onFailure { next = null; toast(ctx, ErrorText.of(it)) }
                        } finally { more = false }
                    }
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp)) }
                } }
                item(span = { GridItemSpan(maxLineSpan) }) { Text("Von deinem Server · Antippen liest, der Pfeil behält das Buch offline", Modifier.padding(6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            }
        }
    }
    info?.let { e ->
        val kept = remember(e, BookServers.version) { BookServers.keptOf(ctx, s, e).isFile }
        AlertDialog(onDismissRequest = { info = null }, title = { Text(e.title) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (e.author.isNotEmpty()) Text(e.author, fontWeight = FontWeight.Medium)
                Text(listOfNotNull(e.ext.uppercase(), if (e.size > 0) android.text.format.Formatter.formatShortFileSize(ctx, e.size) else null, if (kept) "auf dem Handy" else null).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                if (e.text.isNotEmpty()) Text(e.text, style = MaterialTheme.typography.bodyMedium)
            }
        }, confirmButton = { DialogButtons(*listOfNotNull(Act("Lesen") { info = null; read(e) }, if (!kept) Act("Offline behalten") { info = null; keep(e) } else null, Act("Schließen") { info = null }).toTypedArray()) })
    }
}

/** Where the person was on each server while the app runs. */
private class BookPaneMemory { val steps = mutableStateOf(listOf(BookStep("", null))); var search by mutableStateOf<String?>(null)
    companion object { private val all = HashMap<Long, BookPaneMemory>(); fun of(id: Long) = all.getOrPut(id) { BookPaneMemory() } } }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookCard(s: BookServers.Server, e: Opds.Entry, onTap: () -> Unit, onLong: () -> Unit, onKeep: () -> Unit) {
    val ctx = LocalContext.current
    val pic by produceState<ImageBitmap?>(null, e.cover) { value = e.cover?.let { u -> withContext(Dispatchers.IO) { BookServers.cover(ctx, s, u)?.asImageBitmap() } } }
    val load = e.file?.let { BookServers.loading[it] }
    val kept by produceState(false, e, BookServers.version) { value = e.isBook && withContext(Dispatchers.IO) { BookServers.keptOf(ctx, s, e).isFile } }
    Column(Modifier.fillMaxWidth().clip(rs(10)).combinedClickable(onClick = onTap, onLongClick = onLong)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(rs(10)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            pic?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                ?: Icon(if (e.isBook) Icons.AutoMirrored.Rounded.MenuBook else Icons.Rounded.Folder, null, Modifier.size(36.dp).align(Alignment.Center), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            if (load != null) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f)), contentAlignment = Alignment.Center) {
                if (load < 0f) CircularProgressIndicator(color = Color.White) else CircularProgressIndicator(progress = { load }, color = Color.White)
            } else if (e.isBook) IconButton(onClick = { if (!kept) onKeep() else toast(ctx, "Ist schon auf dem Handy") }, Modifier.align(Alignment.BottomEnd).padding(4.dp).size(36.dp).clip(CircleShape).background(Color.Black.copy(alpha = .55f))) {
                Icon(if (kept) Icons.Rounded.DownloadDone else Icons.Rounded.Download, if (kept) "Auf dem Handy" else "Offline behalten", Modifier.size(20.dp), tint = Color.White)
            }
        }
        Text(e.title, Modifier.padding(top = 5.dp), style = MaterialTheme.typography.bodySmall, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
        if (e.author.isNotEmpty()) Text(e.author, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
