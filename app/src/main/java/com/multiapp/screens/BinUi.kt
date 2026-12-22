package com.multiapp.screens

import androidx.compose.material.icons.rounded.GridView
import com.multiapp.ui.fileSelected
import com.multiapp.ui.anz

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.multiapp.data.FileOps
import com.multiapp.data.FileTrash
import com.multiapp.data.Kind
import com.multiapp.data.Media
import com.multiapp.data.TrashItem
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.EmptyState
import com.multiapp.ui.MenuLine
import com.multiapp.ui.SelAction
import com.multiapp.ui.SelBar
import com.multiapp.ui.SelCircle
import com.multiapp.ui.SelShrink
import com.multiapp.ui.SelTopBar
import com.multiapp.ui.TitleText
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/*
 * One Papierkorb for all files (picked 10A), shown the same way everywhere (11A, follow-up mockup 2–8):
 * every area opens it from its ⋮ and sees only its own kind (Galerie: photos and videos, 1C); Dateien shows everything.
 * Long-press selects, the bar below has Wiederherstellen and Endgültig löschen, a tap opens a preview with the same
 * two buttons. Restoring onto a name that is taken asks Ersetzen / Beide behalten / Abbrechen (7A).
 */

/** Which part of the Papierkorb an area shows. */
enum class BinScope(val label: String) {
    ALL("Papierkorb"), GALLERY("Papierkorb der Galerie"), DOCS("Papierkorb: Dokumente"), AUDIO("Papierkorb: Audio"), BOOKS("Papierkorb: Bibliothek");

    fun fits(name: String): Boolean {
        val k = FileOps.kind(File(name))
        return when (this) {
            ALL -> true
            GALLERY -> k == Kind.IMAGE || k == Kind.VIDEO
            DOCS -> k == Kind.DOC
            AUDIO -> k == Kind.AUDIO
            BOOKS -> File(name).extension.lowercase() in BOOK_EXT
        }
    }

    companion object {
        val BOOK_EXT = setOf("epub", "mobi", "azw3", "fb2", "djvu", "djv", "cbz", "cbr", "cb7", "cbt", "pdf")
    }
}

/** A thing in a bin: a file in the app's Papierkorb, or (Galerie only) a photo still in Android's own Papierkorb. */
private class BinEntry(val trash: TrashItem?, val media: Media?) {
    val key: String get() = trash?.key ?: "m:${media!!.id}"
    val name: String get() = trash?.let { if (it.orig.isNotEmpty()) File(it.orig).name else it.name } ?: media!!.name
    val time: Long get() = trash?.time ?: media!!.let { (it.expires - FileOps.TRASH_DAYS * 86_400_000L).coerceAtLeast(0) }
    val from: String get() = trash?.let { if (it.orig.isNotEmpty()) "aus " + (File(it.orig).parentFile?.name ?: "") else "Herkunft unbekannt" }
        ?: ("aus " + media!!.bucket)
    // looked up once when the entry is made (off the main thread), not on every redraw
    val isDir: Boolean = trash?.file?.isDirectory == true
    val kind: Kind = if (media != null) (if (media.video) Kind.VIDEO else Kind.IMAGE) else if (isDir) Kind.OTHER else FileOps.kind(File(name))
    val daysLeft: Int get() = media?.takeIf { it.expires > 0 }?.let { ((it.expires - System.currentTimeMillis()) / 86_400_000L).toInt().coerceAtLeast(0) }
        ?: (FileOps.TRASH_DAYS - ChronoUnit.DAYS.between(day(time), LocalDate.now()).toInt()).coerceAtLeast(0)
}

private fun day(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

private fun groupOf(ms: Long): String {
    val age = ChronoUnit.DAYS.between(day(ms), LocalDate.now())
    return when { age <= 0 -> "Heute gelöscht"; age == 1L -> "Gestern gelöscht"; else -> "Vor $age Tagen gelöscht" }
}

private fun leftText(d: Int) = if (d == 1) "noch 1 Tag" else "noch ${anz(d, "Tag")}"

/** Kind chips of the full bin (Dateien), only the ones that have something. */
private val CHIPS = listOf("Bilder" to setOf(Kind.IMAGE), "Videos" to setOf(Kind.VIDEO), "Dokumente" to setOf(Kind.DOC),
    "Audio" to setOf(Kind.AUDIO), "Archive" to setOf(Kind.ARCHIVE), "Apps" to setOf(Kind.APK), "Sonstiges" to setOf(Kind.OTHER))

/**
 * The bin of an area. [legacy]: Galerie photos still in Android's own Papierkorb, with [onLegacy] to restore (true) or
 * delete them for good (false) through the Galerie's system questions.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FileBin(
    scope: BinScope, onBack: () -> Unit,
    legacy: List<Media> = emptyList(), onLegacy: (List<Media>, Boolean) -> Unit = { _, _ -> },
    grid: Boolean = scope == BinScope.GALLERY,
) {
    val ctx = LocalContext.current
    val co = rememberCoroutineScope()
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { runCatching { FileTrash.refresh(ctx) } } }
    val files = FileTrash.items.toList()
    // built off the main thread: every entry asks the storage whether it is a folder
    val all by produceState(emptyList<BinEntry>(), files, legacy, scope) {
        value = withContext(Dispatchers.IO) {
            (files.map { BinEntry(it, null) }.filter { e -> scope.fits(e.name) && (scope == BinScope.ALL || !e.isDir) } +
                legacy.map { BinEntry(null, it) }).sortedByDescending { it.time }
        }
    }
    var chip by remember { mutableStateOf<String?>(null) }
    val chips = remember(all) { if (scope != BinScope.ALL) emptyList() else CHIPS.filter { (_, ks) -> all.any { it.kind in ks } } }
    val shown = remember(all, chip) { chip?.let { c -> val ks = CHIPS.first { it.first == c }.second; all.filter { it.kind in ks } } ?: all }
    var sel by remember { mutableStateOf(setOf<String>()) }
    LaunchedEffect(shown) { sel = sel.filter { k -> shown.any { it.key == k } }.toSet() }
    var busy by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<BinEntry?>(null) }
    var askForever by remember { mutableStateOf<List<BinEntry>?>(null) }
    var askEmpty by remember { mutableStateOf(false) }
    var clash by remember { mutableStateOf<List<BinEntry>?>(null) }
    var viewSheet by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    BackHandler { when { preview != null -> preview = null; sel.isNotEmpty() -> sel = emptySet(); chip != null -> chip = null; else -> onBack() } }

    fun doRestore(items: List<BinEntry>, replace: Boolean) {
        val tr = items.mapNotNull { it.trash }
        val ms = items.mapNotNull { it.media }
        if (ms.isNotEmpty()) onLegacy(ms, true)
        if (tr.isEmpty()) { sel = emptySet(); preview = null; return }
        busy = true
        co.launch {
            val failed = withContext(Dispatchers.IO) { tr.count { !runCatching { FileTrash.restore(ctx, it, replace) }.getOrDefault(false) } }
            busy = false; sel = emptySet(); preview = null
            com.multiapp.data.Gallery.version++
            toast(ctx, when {
                failed > 0 -> if (tr.size == 1) "Wiederherstellen fehlgeschlagen" else "$failed konnten nicht wiederhergestellt werden"
                tr.size == 1 -> "Wiederhergestellt"
                else -> "${anz(tr.size, "Element")} wiederhergestellt"
            })
        }
    }
    /** Asks first when a name is taken at the old place (picked 7A). */
    fun restore(items: List<BinEntry>) {
        if (busy || items.isEmpty()) return
        co.launch {
            val taken = withContext(Dispatchers.IO) { items.filter { e -> e.trash?.let { runCatching { FileTrash.clashes(it) }.getOrDefault(false) } == true } }
            if (taken.isEmpty()) doRestore(items, false) else clash = items
        }
    }
    fun forever(items: List<BinEntry>) {
        val tr = items.mapNotNull { it.trash }
        val ms = items.mapNotNull { it.media }
        if (ms.isNotEmpty()) onLegacy(ms, false)
        busy = true
        co.launch {
            withContext(Dispatchers.IO) { tr.forEach { runCatching { FileTrash.deleteForever(ctx, it) } } }
            busy = false; sel = emptySet(); preview = null
        }
    }
    val picked = shown.filter { it.key in sel }

    Scaffold(
        topBar = {
            if (sel.isNotEmpty()) SelTopBar(
                count = sel.size, onClose = { sel = emptySet() },
                onSelectAll = { sel = if (sel.size == shown.size) emptySet() else shown.map { it.key }.toSet() },
                onInvert = { sel = shown.map { it.key }.toSet() - sel },
                menu = { close -> MenuLine("Papierkorb leeren", Icons.Rounded.DeleteSweep) { close(); askEmpty = true } },
            ) else TopAppBar(
                colors = com.multiapp.ui.barColors(),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") } },
                title = { TitleText(scope.label) },
                actions = {
                    if (all.isNotEmpty()) Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                        DropdownMenu(menu, { menu = false }) {
                            MenuLine("Ansicht …", Icons.Rounded.GridView) { menu = false; viewSheet = true }
                            MenuLine("Alle wiederherstellen", Icons.Rounded.Restore) { menu = false; restore(shown) }
                            MenuLine("Papierkorb leeren", Icons.Rounded.DeleteSweep) { menu = false; askEmpty = true }
                        }
                    }
                    // ▦ as in every area (picked 3A)
                    com.multiapp.ui.SwitcherButton()
                },
            )
        },
        bottomBar = {
            if (sel.isNotEmpty()) SelBar(listOf(
                SelAction(Icons.Rounded.RestoreFromTrash, "Wiederherstellen", !busy, key = "restore") { restore(picked) },
                SelAction(Icons.Rounded.DeleteForever, "Endgültig löschen", !busy, key = "forever") { askForever = picked },
            ), title = if (picked.size == 1) picked[0].name else "${anz(picked.size, "Element")}", kind = "bin")
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            if (all.isEmpty()) {
                EmptyState(Icons.Rounded.Delete, Color(0xFF757780), "Der Papierkorb ist leer",
                    "Gelöschtes bleibt hier ${anz(FileOps.TRASH_DAYS, "Tag")}, dann wird es endgültig gelöscht.")
                return@Column
            }
            Text("Wird nach ${FileOps.TRASH_DAYS} Tagen endgültig gelöscht", Modifier.padding(horizontal = 18.dp, vertical = 2.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (chips.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(chip == null, { chip = null }, label = { Text("Alle") })
                chips.forEach { (c, _) -> FilterChip(chip == c, { chip = if (chip == c) null else c }, label = { Text(c) }) }
            }
            val groups = shown.groupBy { groupOf(it.time) }
            val click: (BinEntry) -> Unit = { e -> if (sel.isNotEmpty()) sel = if (e.key in sel) sel - e.key else sel + e.key else preview = e }
            val long: (BinEntry) -> Unit = { e -> sel = if (e.key in sel) sel - e.key else sel + e.key }
            if (grid) PinchGrid(com.multiapp.data.GridArea.BIN) { LazyVerticalGrid(GridCells.Fixed(gridCols(com.multiapp.data.GridArea.BIN)), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 3.dp, end = 3.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                groups.forEach { (g, l) ->
                    item(key = "h$g", span = { GridItemSpan(maxLineSpan) }) { BinHead(g, l.size) }
                    items(l.size, key = { l[it].key }) { n ->
                        val e = l[n]
                        BinTile(e, sel.isNotEmpty(), e.key in sel, Modifier.combinedClickable(onLongClick = { long(e) }) { click(e) })
                    }
                }
            } } else PinchRows(com.multiapp.data.RowArea.FILES) { LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                groups.forEach { (g, l) ->
                    item(key = "h$g") { BinHead(g, l.size) }
                    items(l, key = { it.key }) { e -> BinRow(e, sel.isNotEmpty(), e.key in sel, Modifier.combinedClickable(onLongClick = { long(e) }) { click(e) }) }
                }
            } }
        }
    }

    if (viewSheet) { if (grid) GridSheet(com.multiapp.data.GridArea.BIN, "den Papierkorb") { viewSheet = false } else RowSheet(com.multiapp.data.RowArea.FILES) { viewSheet = false } }
    preview?.let { e -> BinPreview(e, busy, onClose = { preview = null }, onRestore = { restore(listOf(e)) }, onDelete = { askForever = listOf(e) }) }
    askForever?.let { l ->
        ConfirmDialog("Endgültig löschen?", if (l.size == 1) "„${l[0].name}“ wird endgültig gelöscht. Das kann nicht rückgängig gemacht werden."
            else "${anz(l.size, "Element")} ${com.multiapp.ui.wird(l.size)} endgültig gelöscht. Das kann nicht rückgängig gemacht werden.", "Löschen", { askForever = null }) { askForever = null; forever(l) }
    }
    if (askEmpty) ConfirmDialog("Papierkorb leeren?", "${anz(all.size, "Element")} ${com.multiapp.ui.wird(all.size)} endgültig gelöscht. Das kann nicht rückgängig gemacht werden.", "Leeren",
        { askEmpty = false }) { askEmpty = false; forever(all) }
    clash?.let { l ->
        val n = l.count { it.trash?.let { t -> FileTrash.clashes(t) } == true }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { clash = null },
            title = { Text(if (n == 1) "Den Namen gibt es dort schon" else "$n Namen gibt es dort schon") },
            text = { Text(if (n == 1) "Am alten Ort liegt schon eine Datei mit diesem Namen. Beim Ersetzen kommt sie in den Papierkorb."
                else "Am alten Ort liegen schon Dateien mit diesen Namen. Beim Ersetzen kommen sie in den Papierkorb.") },
            confirmButton = {
                com.multiapp.ui.DialogButtons(
                    com.multiapp.ui.Act("Beide behalten") { clash = null; doRestore(l, false) },
                    com.multiapp.ui.Act("Ersetzen") { clash = null; doRestore(l, true) },
                    com.multiapp.ui.Act("Abbrechen") { clash = null })
            },
        )
    }
}

@Composable
private fun BinHead(title: String, count: Int) {
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        Text("$count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Video length of a file in the bin (read once, in the background). */
@Composable
private fun videoLength(f: File?): String? {
    val v by produceState<String?>(null, f) {
        if (f != null) value = withContext(Dispatchers.IO) {
            runCatching {
                val r = android.media.MediaMetadataRetriever()
                try { r.setDataSource(f.absolutePath); r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { com.multiapp.data.Gallery.duration(it) } }
                finally { r.release() }
            }.getOrNull()
        }
    }
    return v
}

/** Galerie bin tile: picture, video length bottom left, days left bottom right, circle top right while selecting (2A). */
@Composable
private fun BinTile(e: BinEntry, selecting: Boolean, picked: Boolean, modifier: Modifier) {
    Box(modifier.fillMaxWidth().aspectRatio(1f)) {
        SelShrink(picked, Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                if (e.media != null) Thumb(e.media, 320, Modifier.fillMaxSize())
                else Thumb(e.trash!!.file, 108.dp, fill = true)
            }
            val len = if (e.kind == Kind.VIDEO && e.media == null) videoLength(e.trash?.file) else null
            if (e.kind == Kind.VIDEO && e.media == null) Row(Modifier.align(Alignment.BottomStart).padding(5.dp).background(Color.Black.copy(alpha = .55f), rs(6))
                .padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PlayArrow, "Video", tint = Color.White, modifier = Modifier.size(15.dp))
                if (len != null) Text(len, color = Color.White, fontSize = 11.sp)
            }
            val d = e.daysLeft
            Text("$d T.", Modifier.align(if (e.media != null) Alignment.TopStart else Alignment.BottomEnd).padding(5.dp)
                .background(if (d <= 5) com.multiapp.ui.Status.FEHLER.fg() else Color.Black.copy(alpha = .55f), rs(6)).padding(horizontal = 4.dp),
                color = if (d <= 5) MaterialTheme.colorScheme.onError else Color.White, fontSize = 11.sp)
        }
        if (selecting) SelCircle(picked, Modifier.align(Alignment.TopEnd).padding(6.dp), 22.dp, onDark = true)
    }
}

/** File bin row: preview, name, „aus Documents · noch 29 Tage“, circle at the end while selecting (3A, no row buttons). */
@Composable
private fun BinRow(e: BinEntry, selecting: Boolean, picked: Boolean, modifier: Modifier) {
    val row = rowLook(com.multiapp.data.RowArea.FILES)
    Row(modifier.fillMaxWidth().fileSelected(picked)
        .padding(start = if (picked && com.multiapp.ui.listCards()) 8.dp else 16.dp, end = 14.dp, top = row.pad(7), bottom = row.pad(7)), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(row.icon(42)).background(MaterialTheme.colorScheme.surfaceContainerLowest, rs(10)), contentAlignment = Alignment.Center) {
            when {
                e.media != null -> Thumb(e.media, 160, Modifier.fillMaxSize(), corner = 10)
                e.isDir -> com.multiapp.ui.IconTile(Icons.Rounded.Folder, com.multiapp.ui.FolderYellow, row.icon(42))
                else -> Thumb(e.trash!!.file, row.icon(42), fill = e.kind == Kind.IMAGE || e.kind == Kind.VIDEO)
            }
        }
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
            Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = row.title)
            val d = e.daysLeft
            if (!row.compact) Text("${e.from} · ${leftText(d)}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (d <= 5) com.multiapp.ui.Status.FEHLER.fg() else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (row.compact) RowEnd("${e.daysLeft} T.")
        if (selecting) SelCircle(picked)
    }
}

/** Tap in a bin: a look at the thing with Wiederherstellen and Endgültig löschen below (5A). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BinPreview(e: BinEntry, busy: Boolean, onClose: () -> Unit, onRestore: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color.Black) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White) }
                    Text(e.name, Modifier.weight(1f), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val f = e.trash?.file
                    when {
                        e.media != null -> Thumb(e.media, 1280, Modifier.fillMaxWidth().aspectRatio(1f))
                        f != null && e.kind == Kind.IMAGE -> {
                            val bmp by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, f) {
                                value = withContext(Dispatchers.IO) { com.multiapp.data.Gallery.decode(ctx, android.net.Uri.fromFile(f), 2048)?.asImageBitmap() }
                            }
                            bmp?.let { Image(it, e.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } ?: Thumb(f, 200.dp)
                        }
                        f != null && e.kind == Kind.VIDEO -> Box(contentAlignment = Alignment.Center) {
                            Box(Modifier.fillMaxWidth().aspectRatio(1f)) { Thumb(f, 300.dp, fill = true) }
                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(64.dp))
                        }
                        f != null && f.isFile && f.extension.lowercase() in setOf("txt", "md", "csv", "log", "json", "xml") -> {
                            val text by produceState("", f) { value = withContext(Dispatchers.IO) { runCatching { f.bufferedReader().use { r -> CharArray(6000).let { b -> String(b, 0, r.read(b).coerceAtLeast(0)) } } }.getOrDefault("") } }
                            Surface(Modifier.fillMaxSize().padding(12.dp), shape = rs(12), color = MaterialTheme.colorScheme.surface) {
                                Text(text, Modifier.verticalScroll(rememberScrollState()).padding(14.dp), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        f != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (f.isDirectory) com.multiapp.ui.IconTile(Icons.Rounded.Folder, com.multiapp.ui.FolderYellow, 96.dp) else Thumb(f, 96.dp)
                            Text(e.name, Modifier.padding(top = 14.dp, start = 24.dp, end = 24.dp), color = Color.White, style = MaterialTheme.typography.titleMedium)
                            Text(if (f.isDirectory) "Ordner · " + anz(f.list()?.size ?: 0, "Element") else android.text.format.Formatter.formatShortFileSize(ctx, f.length()),
                                color = Color(0xFFBBBBBB), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Text("Im Papierkorb · ${leftText(e.daysLeft)} · ${e.from}", Modifier.fillMaxWidth().padding(8.dp), color = Color(0xFFBBBBBB),
                    style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                BinButtons(busy, onRestore, onDelete)
            }
        }
    }
}

/** The two buttons under every bin preview (files, notes, tasks). */
@Composable
fun BinButtons(busy: Boolean, onRestore: () -> Unit, onDelete: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 6.dp)) {
            listOf(Triple(Icons.Rounded.RestoreFromTrash, "Wiederherstellen", onRestore), Triple(Icons.Rounded.DeleteForever, "Endgültig löschen", onDelete)).forEach { (ic, l, f) ->
                Column(Modifier.weight(1f).clip(rs(12)).clickable(enabled = !busy, onClick = f).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(ic, null)
                    Text(l, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

/**
 * Bin for records kept in the app (Notizen, Aufgaben): cards like the notes, selection like everywhere, tap opens a
 * read-only look with the two buttons (4A, 5A, 6A).
 */
class BinRecord(val id: Long, val title: String, val sub: String, val time: Long, val days: Int,
    /** symbol and colour in front, when the bin holds several kinds */
    val icon: androidx.compose.ui.graphics.vector.ImageVector? = null, val color: Color = Color.Unspecified)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun RecordBin(
    title: String, items: List<BinRecord>, onBack: () -> Unit,
    onRestore: (List<Long>) -> Unit, onForever: (List<Long>) -> Unit,
    /** chips above the list (which kinds to show) */
    chips: (@Composable () -> Unit)? = null,
    preview: @Composable (Long) -> Unit,
) {
    var sel by remember { mutableStateOf(setOf<Long>()) }
    var look by remember { mutableStateOf<Long?>(null) }
    var askForever by remember { mutableStateOf<List<Long>?>(null) }
    var askEmpty by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    LaunchedEffect(items) { sel = sel.filter { id -> items.any { it.id == id } }.toSet() }
    BackHandler { when { look != null -> look = null; sel.isNotEmpty() -> sel = emptySet(); else -> onBack() } }
    val picked = items.filter { it.id in sel }
    Scaffold(
        topBar = {
            if (sel.isNotEmpty()) SelTopBar(
                count = sel.size, onClose = { sel = emptySet() },
                onSelectAll = { sel = if (sel.size == items.size) emptySet() else items.map { it.id }.toSet() },
                onInvert = { sel = items.map { it.id }.toSet() - sel },
                menu = { close -> MenuLine("Papierkorb leeren", Icons.Rounded.DeleteSweep) { close(); askEmpty = true } },
            ) else TopAppBar(
                colors = com.multiapp.ui.barColors(),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") } },
                title = { TitleText(title) },
                actions = {
                    if (items.isNotEmpty()) Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                        DropdownMenu(menu, { menu = false }) {
                            MenuLine("Alle wiederherstellen", Icons.Rounded.Restore) { menu = false; onRestore(items.map { it.id }) }
                            MenuLine("Papierkorb leeren", Icons.Rounded.DeleteSweep) { menu = false; askEmpty = true }
                        }
                    }
                    com.multiapp.ui.SwitcherButton()
                },
            )
        },
        bottomBar = {
            if (sel.isNotEmpty()) SelBar(listOf(
                SelAction(Icons.Rounded.RestoreFromTrash, "Wiederherstellen", key = "restore") { onRestore(sel.toList()); sel = emptySet() },
                SelAction(Icons.Rounded.DeleteForever, "Endgültig löschen", key = "forever") { askForever = sel.toList() },
            ), title = if (picked.size == 1) picked[0].title else "${anz(picked.size, "Element")}", kind = "bin")
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
        chips?.invoke()
        if (items.isEmpty()) {
            EmptyState(Icons.Rounded.Delete, Color(0xFF757780), "Der Papierkorb ist leer", "Gelöschtes bleibt hier 30 Tage und kann wiederhergestellt werden.", Modifier)
            return@Column
        }
        val groups = items.sortedByDescending { it.time }.groupBy { groupOf(it.time) }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            groups.forEach { (g, l) ->
                item(key = "h$g") { BinHead(g, l.size) }
                items(l, key = { it.id }) { r ->
                    val on = r.id in sel
                    Surface(shape = rs(16), color = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                        Row(Modifier.combinedClickable(onLongClick = { sel = if (on) sel - r.id else sel + r.id }) {
                            if (sel.isNotEmpty()) sel = if (on) sel - r.id else sel + r.id else look = r.id
                        }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            r.icon?.let { Icon(it, null, Modifier.padding(end = 12.dp).size(22.dp), tint = r.color) }
                            Column(Modifier.weight(1f)) {
                                Text(r.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(listOf(r.sub, leftText(r.days)).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (sel.isNotEmpty()) SelCircle(on, Modifier.padding(start = 8.dp))
                            else IconButton(onClick = { onRestore(listOf(r.id)) }) { Icon(Icons.Rounded.Restore, "Wiederherstellen", tint = MaterialTheme.colorScheme.primary) }
                        }
                    }
                }
            }
            item(key = "foot") {
                Text("30 Tage, dann endgültig weg", Modifier.fillMaxWidth().padding(16.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        }
    }
    look?.let { id ->
        val r = items.firstOrNull { it.id == id }
        if (r == null) look = null
        else Dialog(onDismissRequest = { look = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize(), color = com.multiapp.ui.overPage(MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { look = null }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") }
                        Text("Im Papierkorb · ${leftText(r.days)}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) { preview(id) }
                    BinButtons(false, onRestore = { look = null; onRestore(listOf(id)) }, onDelete = { askForever = listOf(id) })
                }
            }
        }
    }
    askForever?.let { l ->
        ConfirmDialog("Endgültig löschen?", if (l.size == 1) "Das kann nicht rückgängig gemacht werden." else "${anz(l.size, "Element")} werden endgültig gelöscht. Das kann nicht rückgängig gemacht werden.",
            "Löschen", { askForever = null }) { askForever = null; look = null; sel = emptySet(); onForever(l) }
    }
    if (askEmpty) ConfirmDialog("Papierkorb leeren?", "${anz(items.size, "Element")} ${com.multiapp.ui.wird(items.size)} endgültig gelöscht. Das kann nicht rückgängig gemacht werden.", "Leeren",
        { askEmpty = false }) { askEmpty = false; sel = emptySet(); onForever(items.map { it.id }) }
}
