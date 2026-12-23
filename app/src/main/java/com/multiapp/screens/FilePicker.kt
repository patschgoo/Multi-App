package com.multiapp.screens

import com.multiapp.ui.anz

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.multiapp.data.FileOps
import com.multiapp.data.Kind
import com.multiapp.data.Volumes
import com.multiapp.ui.IconTile
import com.multiapp.ui.LongChip
import com.multiapp.ui.SearchField
import com.multiapp.ui.SelCircle
import com.multiapp.ui.dragSelectList
import com.multiapp.ui.rememberDragSel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Starts the own file chooser (picked 2A), or Android's when Multi-App has no access to all files. [mimes] like
 * Android's (for example "application/pdf" or images, everything). [mediaRow]: a row „Fotos und Videos …“ at the top.
 * Returns uris that Multi-App itself can read (its own file provider, or file uris on SD cards and sticks).
 */
@Composable
fun rememberFilePicker(
    title: String = "Datei wählen", mimes: List<String> = listOf("*/*"), multiple: Boolean = true, mediaRow: Boolean = false,
    onCancel: () -> Unit = {}, onResult: (List<Uri>) -> Unit,
): () -> Unit {
    val cb by rememberUpdatedState(onResult)
    val cancel by rememberUpdatedState(onCancel)
    val key = Pickers.rememberResultKey(onResult)
    val many = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { if (it.isNotEmpty()) cb(it) else cancel() }
    val one = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) cb(listOf(u)) else cancel() }
    return {
        if (FileOps.hasAccess()) {
            Pickers.file = Pickers.FileReq(title, mimes, multiple, mediaRow, { cancel() }) { Pickers.deliver(key, it) }
        } else if (multiple) {
            many.launch(mimes.toTypedArray())
        } else {
            one.launch(mimes.toTypedArray())
        }
    }
}

/** A uri for [f] that Multi-App can open like one from Android's picker. */
fun pickedUri(ctx: android.content.Context, f: File): Uri = runCatching { FileOps.uri(ctx, f) }.getOrElse { Uri.fromFile(f) }

/** The type chips of the file chooser: which ones show depends on the types asked for. */
private enum class FileChip(val label: String, val mime: String?) {
    ALL("Alle", null), IMAGES("Bilder", "image/*"), VIDEOS("Videos", "video/*"), AUDIO("Audio", "audio/*"),
    PDF("PDF", "application/pdf"), DOCS("Dokumente", null), ARCHIVES("Archive", null);

    fun fits(f: File, m: String): Boolean = when (this) {
        ALL -> true
        DOCS -> FileOps.kind(f) == Kind.DOC && m != "application/pdf"
        ARCHIVES -> FileOps.kind(f) == Kind.ARCHIVE
        else -> Pickers.mimeOk(m, listOfNotNull(mime))
    }
}

private class Entry(val file: File, val dir: Boolean, val info: String, val mime: String)

@Composable
internal fun FilePickerScreen(req: Pickers.FileReq) {
    val ctx = LocalContext.current
    val volumes = remember { Volumes.all(ctx) }
    val start = remember {
        Pickers.lastDir?.takeIf { it.isDirectory && it.canRead() }
            ?: File(FileOps.root, android.os.Environment.DIRECTORY_DOWNLOADS).takeIf { it.isDirectory } ?: FileOps.root
    }
    var dir by remember { mutableStateOf<File?>(start) }
    var sel by remember { mutableStateOf(listOf<File>()) }
    var chip by remember { mutableStateOf(FileChip.ALL) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    val close = { Pickers.file = null; req.onCancel() }
    val finish = { l: List<Uri> -> Pickers.file = null; req.onResult(l) }
    val done = { files: List<File> -> dir?.let { Pickers.lastDir = it }; finish(files.map { pickedUri(ctx, it) }) }
    val sysMany = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { if (it.isNotEmpty()) finish(it) }
    val sysOne = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) finish(listOf(u)) }
    val system = { if (req.multiple) sysMany.launch(req.mimes.toTypedArray()) else sysOne.launch(req.mimes.toTypedArray()) }
    val chips = remember(req.mimes) {
        if (req.mimes.any { it == "*/*" }) FileChip.entries.toList()
        else listOf(FileChip.ALL) + FileChip.entries.filter { c -> c.mime != null && req.mimes.any { m -> Pickers.mimeOk(m, listOf(c.mime)) || Pickers.mimeOk(c.mime, listOf(m)) } }
    }
    val vol = dir?.let { d -> volumes.filter { d.path == it.root.path || d.path.startsWith(it.root.path + "/") }.maxByOrNull { it.root.path.length } }
    val atTop = dir == null || (vol != null && dir?.path == vol.root.path && volumes.size < 2)
    val up = {
        val d = dir
        if (d != null) dir = if (vol != null && d.path == vol.root.path) null else d.parentFile
        searching = false; query = ""
    }

    val entries by produceState<List<Entry>?>(null, dir) {
        value = null
        val d = dir ?: return@produceState
        value = withContext(Dispatchers.IO) {
            val fmt = java.text.SimpleDateFormat("dd.MM.yy", java.util.Locale.GERMANY)
            (d.listFiles() ?: emptyArray()).filter { !it.name.startsWith(".") }.map { f ->
                if (f.isDirectory) {
                    val n = f.list()?.count { !it.startsWith(".") } ?: 0
                    Entry(f, true, if (n == 1) "1 Element" else "${anz(n, "Element")}", "")
                } else {
                    Entry(f, false, android.text.format.Formatter.formatShortFileSize(ctx, f.length()) + " · " + fmt.format(java.util.Date(f.lastModified())), FileOps.mime(f))
                }
            }.sortedWith(compareBy<Entry>({ !it.dir }, { it.file.name.lowercase() }))
        }
    }
    val q = query.trim()
    val shown = remember(entries, chip, q, req.mimes) {
        entries.orEmpty().filter { e ->
            (q.isEmpty() || e.file.name.contains(q, true)) &&
                (e.dir || (Pickers.mimeOk(e.mime, req.mimes) && chip.fits(e.file, e.mime)))
        }
    }
    val shownFiles = remember(shown) { shown.map { it.file } }
    val selSet = remember(sel) { sel.toSet() }
    val dirSet = remember(shown) { shown.filter { it.dir }.map { it.file }.toSet() }
    val drag = if (req.multiple) rememberDragSel(shownFiles, selSet) { s -> sel = sel.filter { it in s } + s.filter { it !in dirSet && it !in selSet } } else null
    val toggle = { f: File ->
        when {
            !req.multiple -> { done(listOf(f)) }
            f in selSet -> { sel = sel - f }
            else -> { sel = sel + f }
        }
    }

    Dialog(onDismissRequest = { if (searching) { searching = false; query = "" } else if (!atTop && dir != null) up() else close() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = com.multiapp.ui.overPage()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = close) { Icon(Icons.Rounded.Close, "Schließen") }
                    Text(req.title, Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (dir != null) IconButton(onClick = { searching = !searching; if (!searching) { query = "" } }) { Icon(Icons.Rounded.Search, "In diesem Ordner suchen") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text("Cloud oder andere App …") }, { menu = false; system() })
                            if (req.multiple && shown.any { !it.dir }) DropdownMenuItem({ Text("Alle hier auswählen") }, {
                                menu = false; sel = sel + shown.filter { !it.dir && it.file !in selSet }.map { it.file }
                            })
                            if (sel.isNotEmpty()) DropdownMenuItem({ Text("Alle abwählen") }, { menu = false; sel = emptyList() })
                        }
                    }
                }
                if (searching) SearchField(query, { query = it }, "Name in diesem Ordner", { searching = false; query = "" })
                // path: Speicher › Interner Speicher › Download (each part opens that folder)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    val parts = mutableListOf<Pair<String, File?>>()
                    if (volumes.size > 1 || dir == null) parts += "Speicher" to null
                    val d = dir
                    if (d != null && vol != null) {
                        parts += vol.name to vol.root
                        var f: File = vol.root
                        d.path.removePrefix(vol.root.path).split('/').filter { it.isNotEmpty() }.forEach { seg -> f = File(f, seg); parts += seg to f }
                    } else if (d != null) parts += d.path to d
                    parts.forEachIndexed { i, (name, target) ->
                        if (i > 0) Icon(Icons.Rounded.ChevronRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        val lastPart = i == parts.lastIndex
                        Text(name, Modifier.clip(RoundedCornerShape(6.dp)).clickable(enabled = !lastPart) { dir = target; searching = false; query = "" }
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                            color = if (lastPart) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    }
                }
                if (dir != null && chips.size > 2) LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(chips, key = { it.name }) { c -> LongChip(chip == c, c.label) { chip = c } }
                }
                val listState = rememberLazyListState()
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    val extra = (if (req.mediaRow) 1 else 0) + 1
                    LazyColumn(Modifier.fillMaxSize().dragSelectList(listState, drag) { k -> shown.indexOfFirst { it.file.path == k }.takeIf { it >= 0 } },
                        state = listState, contentPadding = PaddingValues(bottom = 8.dp)) {
                        if (req.mediaRow) item("media") {
                            PickRow(Icons.Rounded.PhotoLibrary, MaterialTheme.colorScheme.primary, "Fotos und Videos …", "Wie in der Galerie") {
                                Pickers.media = Pickers.MediaReq(Pickers.Kind.BOTH, if (req.multiple) 50 else 1) { finish(it) }
                            }
                        }
                        item("cloud") {
                            PickRow(Icons.Rounded.Cloud, Color(0xFF1E88E5), "Cloud oder andere App …", "Androids Auswahl") { system() }
                        }
                        val d = dir
                        if (d == null) items(volumes, key = { "vol:" + it.root.path }) { v ->
                            PickRow(if (v.usb) Icons.Rounded.Usb else if (v.removable) Icons.Rounded.SdCard else Icons.Rounded.PhoneAndroid,
                                Color(0xFF546E7A), v.name, android.text.format.Formatter.formatShortFileSize(ctx, v.free) + " frei") { dir = v.root }
                        } else items(shown, key = { it.file.path }) { e ->
                            val picked = e.file in selSet
                            Row(Modifier.fillMaxWidth().clickable { if (e.dir) { dir = e.file; searching = false; query = "" } else toggle(e.file) }
                                .background(if (picked) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .45f) else Color.Transparent)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                if (e.dir) IconTile(Icons.Rounded.Folder, com.multiapp.ui.FolderYellow, 40.dp) else Thumb(e.file, 40.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(e.file.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                                    Text(e.info, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                }
                                if (e.dir) Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                else if (req.multiple) SelCircle(picked)
                            }
                        }
                    }
                    if (dir != null) {
                        if (entries == null) Box(Modifier.fillMaxSize().padding(top = (extra * 64).dp), contentAlignment = Alignment.TopCenter) { CircularProgressIndicator(Modifier.padding(24.dp)) }
                        else if (shown.isEmpty()) Text(if (q.isNotEmpty()) "Nichts gefunden" else "Hier ist nichts Passendes",
                            Modifier.align(Alignment.TopCenter).padding(top = (extra * 64 + 32).dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (req.multiple) DoneBar(sel.size) { done(sel) }
            }
        }
    }
}

@Composable
private fun PickRow(icon: ImageVector, color: Color, title: String, text: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        IconTile(icon, color, 40.dp)
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
