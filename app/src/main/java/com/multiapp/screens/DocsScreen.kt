package com.multiapp.screens

import androidx.compose.material.icons.rounded.GridView
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import com.multiapp.ui.fileSelected
import com.multiapp.ui.anz

import androidx.compose.ui.input.nestedscroll.nestedScroll
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.Cat
import com.multiapp.data.CatQuery
import com.multiapp.data.DocIndex
import com.multiapp.data.Docs
import com.multiapp.data.FileOps
import com.multiapp.data.Volumes
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.EmptyState
import com.multiapp.ui.Mod
import com.multiapp.ui.Nav
import com.multiapp.ui.fmtDate
import com.multiapp.ui.fmtSize
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val SEL_ALL = "Alle"
private const val SEL_FAV = "Favoriten"
private const val SEL_RECENT = "Zuletzt geöffnet"
private const val SEL_SENS = "Sensibel"

fun typeColor(t: Docs.Type) = Color(t.color)

/** Coloured type symbol: red PDF, blue W, green X, orange P, grey TXT. */
@Composable
fun DocBadge(f: File, size: Dp = 44.dp) {
    val t = Docs.type(f)
    val label = Docs.badge(f)
    Box(Modifier.size(size).clip(rs(12)).background(typeColor(t)), contentAlignment = Alignment.Center) {
        Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * if (label.length > 2) .26f else .36f).sp, maxLines = 1)
    }
}

/**
 * Small picture of the first page: PDFs and documents with a built-in preview as pictures; Word, slides, sheets and text
 * as a white page with their first lines. [badge] shows the type in the corner.
 */
@Composable
fun DocPage(f: File, w: Dp, h: Dp, badge: Boolean = true, hidden: Boolean = false) {
    val ctx = LocalContext.current
    // passwords and keys never show their text as a preview
    if (hidden) {
        Box(Modifier.size(w, h).clip(rs(6)).background(Color(0xFF3A3F4B)).border(1.dp, Color(0x22000000), rs(6)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Lock, "Geschützt", tint = Color(0xFFE5D6B0), modifier = Modifier.size((w.value * .32f).coerceIn(14f, 40f).dp))
            if (badge) Text(Docs.badge(f), Modifier.align(Alignment.BottomStart).padding(4.dp).clip(rs(4)).background(typeColor(Docs.type(f))).padding(horizontal = 4.dp, vertical = 1.dp),
                color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
        return
    }
    val bmp by produceState<Bitmap?>(null, f.absolutePath, f.lastModified()) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                if (f.extension.equals("pdf", true)) com.multiapp.data.formats.Covers.load(ctx, f, 320) else zipThumb(ctx, f)
            }.getOrNull()
        }
    }
    val text by produceState<String?>(null, f.absolutePath, f.lastModified(), DocIndex.done) {
        value = if (bmp != null) null else withContext(Dispatchers.IO) { runCatching { DocIndex.preview(ctx, f, 360) }.getOrNull() }
    }
    val t = Docs.type(f)
    Box(Modifier.size(w, h).clip(rs(6)).background(Color(0xFFFAFAFA)).border(1.dp, Color(0x22000000), rs(6))) {
        val b = bmp
        when {
            b != null -> Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
            t == Docs.Type.SLIDES -> Box(Modifier.fillMaxSize().background(typeColor(t)).padding(6.dp), contentAlignment = Alignment.Center) {
                Text(text?.lineSequence()?.map { it.trim() }?.firstOrNull { it.isNotBlank() } ?: Docs.tidyName(f.name), color = Color.White,
                    fontWeight = FontWeight.Bold, fontSize = (w.value * .1f).coerceAtLeast(6f).sp, maxLines = 4, lineHeight = (w.value * .12f).coerceAtLeast(7f).sp)
            }
            else -> Text(text.orEmpty(), Modifier.padding(horizontal = (w.value * .08f).dp, vertical = (w.value * .09f).dp),
                color = Color(0xFF333333), fontSize = (w.value * .068f).coerceAtLeast(4f).sp, lineHeight = (w.value * .09f).coerceAtLeast(5f).sp,
                fontFamily = if (t == Docs.Type.TEXT || t == Docs.Type.SHEET) FontFamily.Monospace else FontFamily.Serif, overflow = TextOverflow.Clip)
        }
        if (badge) Text(Docs.badge(f), Modifier.align(Alignment.BottomStart).padding(4.dp).clip(rs(4)).background(typeColor(t)).padding(horizontal = 4.dp, vertical = 1.dp),
            color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

/** Built-in preview pictures of OpenDocument (Thumbnails/thumbnail.png) and Office files (docProps/thumbnail.jpeg). */
private fun zipThumb(ctx: android.content.Context, f: File): Bitmap? {
    if (f.extension.lowercase() !in setOf("odt", "ods", "odp", "docx", "xlsx", "pptx")) return null
    return runCatching {
        java.util.zip.ZipFile(f).use { z ->
            val e = z.getEntry("Thumbnails/thumbnail.png") ?: z.getEntry("docProps/thumbnail.jpeg") ?: z.getEntry("docProps/thumbnail.jpg") ?: return null
            z.getInputStream(e).use { android.graphics.BitmapFactory.decodeStream(it) }
        }
    }.getOrNull()
}

private data class DocInfo(val f: File, val name: String, val empty: Boolean, val sensitive: String?) {
    /** looks like passwords or keys (or was marked by hand) and the person didn't say otherwise */
    val sens: Boolean get() = (sensitive != null || f.absolutePath in Docs.user.markedSensitive) && f.absolutePath !in Docs.user.notSensitive
    /** no text preview anywhere */
    val hide: Boolean get() = sens && !com.multiapp.data.Store.prefs.showSensitive
}

/**
 * Dateien › Dokumente: an overview (Zuletzt geöffnet, types, Favoriten, Projekte, all documents), a list or a grid of first
 * pages; folders as groups, tidy names, favourites and tags, search inside the documents, a hint for passwords and keys
 * lying around in plain text, and empty files marked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocsBody(nav: Nav, onBack: () -> Unit, onOpen: (File) -> Unit, onFiles: () -> Unit, onDir: (File) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { Docs.load(ctx); DocIndex.schedule(ctx) }
    val u = Docs.user
    val vols = remember { runCatching { Volumes.all(ctx) }.getOrDefault(emptyList()) }
    var refresh by remember { mutableIntStateOf(0) }
    // moved/copied files: the list follows once the job is done
    LaunchedEffect(com.multiapp.data.CopyJob.finished) { if (com.multiapp.data.CopyJob.finished > 0) refresh++ }
    val raw by produceState<List<File>?>(null, refresh) { value = withContext(Dispatchers.IO) { CatQuery.files(ctx, Cat.DOCS, limit = 5000) } }
    LaunchedEffect(raw) { raw?.let { l -> withContext(Dispatchers.IO) { runCatching { DocIndex.update(ctx, l) } } } }
    val infos by produceState<List<DocInfo>?>(null, raw) {
        value = raw?.let { l ->
            withContext(Dispatchers.IO) {
                l.map { f ->
                    val first = if (f.name.contains("titel", true) || f.name.contains("untitled", true) || f.name.contains("unbenannt", true)) Docs.firstLine(f) else null
                    DocInfo(f, Docs.tidyName(f.name, first), f.length() == 0L, runCatching { Docs.sensitiveReason(f) }.getOrNull())
                }
            }
        }
    }
    var storage by remember { mutableStateOf("Alle") }
    var type by remember { mutableStateOf("Alle") }
    var size by remember { mutableStateOf("Alle") }
    var sel by remember { mutableStateOf(DocsSel.last) }
    LaunchedEffect(sel) { DocsSel.last = sel }
    var search by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var tagFor by remember { mutableStateOf<File?>(null) }
    var moveTo by remember { mutableStateOf<List<File>?>(null) }
    var copyTo by remember { mutableStateOf<List<File>?>(null) }
    var renaming by remember { mutableStateOf<File?>(null) }
    var details by remember { mutableStateOf<File?>(null) }
    // long-press selects (as in every list); the bars on top and below act on the selection
    var picked by remember { mutableStateOf(setOf<File>()) }
    fun toggle(f: File) { picked = if (f in picked) picked - f else picked + f }
    var gridSheet by remember { mutableStateOf(false) }
    var cleanAsk by remember { mutableStateOf(false) }
    var showAll by remember { mutableStateOf(false) }

    // Back closes the search or "Alle Dokumente" first
    BackHandler(enabled = picked.isNotEmpty()) { picked = emptySet() }
    BackHandler(enabled = picked.isEmpty() && (search != null || showAll)) {
        if (search != null) search = null else showAll = false
    }

    fun open(f: File) { if (picked.isNotEmpty()) { toggle(f); return }; Docs.opened(ctx, f); onOpen(f) }

    val all = infos ?: emptyList()
    val shown = remember(all, storage, type, size, sel, u.showEmpty, u.fav, u.tags, u.recent, u.notSensitive, u.markedSensitive) {
        all.filter { d ->
            val f = d.f
            (u.showEmpty || d.empty.not() || size == "Leer") &&
                (storage == "Alle" || storageName(f, vols) == storage) &&
                (type == "Alle" || Docs.type(f).label == type) &&
                when (size) {
                    "Leer" -> d.empty; "Unter 1 MB" -> f.length() < 1_000_000; "Über 10 MB" -> f.length() > 10_000_000; else -> true
                } &&
                when (sel) {
                    SEL_ALL -> true
                    SEL_FAV -> f.absolutePath in u.fav
                    SEL_RECENT -> f.absolutePath in u.recent
                    SEL_SENS -> d.sens
                    else -> sel in (u.tags[f.absolutePath] ?: emptyList())
                }
        }.let { l -> if (sel == SEL_RECENT) l.sortedByDescending { u.recent[it.f.absolutePath] ?: 0L } else l }
    }
    val sensitive = remember(all, u.notSensitive, u.markedSensitive) { all.filter { it.sens } }
    val filtered = storage != "Alle" || type != "Alle" || size != "Alle" || sel != SEL_ALL
    // Back (gesture and arrow): first the search, then all filters, then out of Dokumente — the same in every area
    fun clearFilters() { storage = "Alle"; type = "Alle"; size = "Alle"; sel = SEL_ALL }
    BackHandler(enabled = filtered && search == null && !showAll) { clearFilters() }

    var binOpen by remember { mutableStateOf(false) }
    if (binOpen) { FileBin(BinScope.DOCS, onBack = { binOpen = false }); return }
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            if (picked.isNotEmpty()) {
                val pl = picked.toList()
                val allFav = pl.all { it.absolutePath in u.fav }
                com.multiapp.ui.SelTopBar(pl.size, onClose = { picked = emptySet() },
                    fav = allFav, onFav = { pl.forEach { f -> if ((f.absolutePath in Docs.user.fav) == allFav) Docs.toggleFav(ctx, f) } },
                    onShare = {
                        // sensitive files are never shared
                        val ok = pl.filter { f -> all.firstOrNull { it.f == f }?.sens != true }
                        if (ok.size < pl.size) toast(ctx, "Passwörter und Schlüssel werden nicht geteilt")
                        if (ok.isNotEmpty()) FileOps.share(ctx, ok)
                    },
                    onSelectAll = { picked = shown.map { it.f }.toSet() },
                    onRange = { picked = com.multiapp.ui.fillRange(shown.map { it.f }, picked) },
                    onDelete = { val l = picked.toList(); com.multiapp.ui.DeleteAsk.run(l.size) { picked = emptySet(); com.multiapp.ui.trashNow(ctx, l) { refresh++ } } },
                    menu = { close ->
                        com.multiapp.ui.MenuLine("Auswahl umkehren", Icons.Rounded.FlipToBack) { close(); picked = shown.map { it.f }.toSet() - picked }
                    })
            } else TopAppBar(
                colors = com.multiapp.ui.barColors(),
                navigationIcon = { IconButton(onClick = { if (search != null) search = null else if (showAll) showAll = false else if (filtered) clearFilters() else onBack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") } },
                title = { com.multiapp.ui.TitleText(if (showAll) "Alle Dokumente" else "Dokumente") },
                actions = {
                    if (search == null) IconButton(onClick = { search = "" }) { Icon(Icons.Rounded.Search, "In Dokumenten suchen") }
                    IconButton(onClick = { Docs.change(ctx) { it.copy(view = (it.view + 1) % 3) } }) {
                        Icon(when (u.view) { 0 -> Icons.Rounded.Dashboard; 1 -> Icons.AutoMirrored.Rounded.List; else -> Icons.Rounded.GridView },
                            "Ansicht: " + listOf("Übersicht", "Liste", "Raster")[u.view.coerceIn(0, 2)])
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                        DropdownMenu(menu, { menu = false }) {
                            Text("Ansicht", Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            listOf("Übersicht", "Liste", "Raster").forEachIndexed { i, l ->
                                DropdownMenuItem(text = { Text(l) }, leadingIcon = { com.multiapp.ui.MenuTick(u.view == i) }, onClick = { menu = false; Docs.change(ctx) { it.copy(view = i) } })
                            }
                            com.multiapp.ui.MenuLine("Größen …", Icons.Rounded.GridView) { menu = false; gridSheet = true }
                            HorizontalDivider()
                            // one line each: the menu gets wider instead of breaking the words
                            @Composable fun check(t: String, on: Boolean, fn: (Docs.User) -> Docs.User) = com.multiapp.ui.MenuCheck(t, on) { Docs.change(ctx, fn) }
                            check("Nach Ordner gruppieren", u.groupFolders) { it.copy(groupFolders = !it.groupFolders) }
                            check("Erste Seite in der Liste", u.listThumbs) { it.copy(listThumbs = !it.listThumbs) }
                            check("Leere Dateien zeigen", u.showEmpty) { it.copy(showEmpty = !it.showEmpty) }
                            check("Hinweis: leere Dateien aufräumen", u.emptyCard) { it.copy(emptyCard = !it.emptyCard) }
                            check("Hinweis: Passwörter und Schlüssel", u.sensitiveHint) { it.copy(sensitiveHint = !it.sensitiveHint) }
                            HorizontalDivider()
                            com.multiapp.ui.MenuLine("Leere Dateien aufräumen …", Icons.Rounded.DeleteSweep) { menu = false; cleanAsk = true }
                            com.multiapp.ui.MenuLine("Suchverzeichnis neu aufbauen", Icons.Rounded.Refresh) {
                                menu = false
                                scope.launch { withContext(Dispatchers.IO) { DocIndex.clear(ctx); raw?.let { DocIndex.update(ctx, it) } } }
                            }
                            DropdownMenuItem(text = { Text("Als Dateiliste") }, leadingIcon = { Icon(Icons.Rounded.FolderOpen, null) }, onClick = { menu = false; onFiles() })
                            // this area's part of the one Papierkorb (picked 8A)
                            com.multiapp.ui.MenuLine("Papierkorb", Icons.Rounded.Delete) { menu = false; binOpen = true }
                            HelpMenuItem(Mod.DATEIEN) { menu = false }
                        }
                    }
                    // the area switcher, as in every other area
                    IconButton(onClick = { nav.showSwitcher = true }) { Icon(Icons.Rounded.Apps, "Modul wechseln") }
                },
            )
        },
        bottomBar = {
            if (picked.isNotEmpty()) {
                val pl = picked.toList()
                val one = pl.singleOrNull()
                val sens = pl.all { f -> all.firstOrNull { it.f == f }?.sens == true }
                val pdfs = pl.filter { it.extension.equals("pdf", true) }
                com.multiapp.ui.SelBar(listOfNotNull(
                    if (pdfs.size >= 2 && pdfs.size == pl.size) com.multiapp.ui.SelAction(Icons.Rounded.Layers, "Zusammenfügen", key = "merge") {
                        picked = emptySet(); nav.jump(Mod.WERKZEUGE, "pdf:" + pdfs.joinToString("\n") { it.absolutePath })
                    } else null,
                    com.multiapp.ui.SelAction(Icons.AutoMirrored.Rounded.Label, "Tags", enabled = one != null, key = "tags") { one?.let { tagFor = it }; picked = emptySet() },
                    com.multiapp.ui.SelAction(Icons.Rounded.Lock, "Tresor") { picked = emptySet(); nav.jump(Mod.TRESOR, "add:" + pl.joinToString("\n") { it.absolutePath }) },
                    com.multiapp.ui.SelAction(Icons.Rounded.DriveFileMove, "Verschieben nach …", key = "move") { moveTo = pl; picked = emptySet() },
                    com.multiapp.ui.SelAction(Icons.Rounded.FileCopy, "Kopieren nach …", key = "copy") { copyTo = pl; picked = emptySet() },
                    com.multiapp.ui.SelAction(Icons.Rounded.DriveFileRenameOutline, "Umbenennen", enabled = one != null, key = "rename") { renaming = one; picked = emptySet() },
                    com.multiapp.ui.SelAction(Icons.Rounded.Info, "Details", enabled = one != null, key = "details") { details = one },
                    com.multiapp.ui.SelAction(Icons.Rounded.FolderOpen, "In Dateien", enabled = one != null, key = "show") { picked = emptySet(); one?.parentFile?.let(onDir) },
                    if (sens) com.multiapp.ui.SelAction(Icons.Rounded.DoNotDisturbOn, "Nicht sensibel", key = "sens") {
                        picked = emptySet(); val ps = pl.map { it.absolutePath }
                        Docs.change(ctx) { it.copy(notSensitive = it.notSensitive + ps, markedSensitive = it.markedSensitive - ps.toSet()) }
                    } else com.multiapp.ui.SelAction(Icons.Rounded.Key, "Als sensibel markieren", key = "sens") {
                        picked = emptySet(); val ps = pl.map { it.absolutePath }
                        Docs.change(ctx) { it.copy(markedSensitive = it.markedSensitive + ps, notSensitive = it.notSensitive - ps.toSet()) }
                    },
                    one?.takeIf { it.extension.equals("pdf", true) }?.let { f ->
                        com.multiapp.ui.SelAction(Icons.Rounded.Build, "Mit Werkzeugen bearbeiten") { picked = emptySet(); nav.jump(Mod.WERKZEUGE, "pdf:" + f.absolutePath) }
                    },
                ), title = one?.name ?: "${anz(pl.size, "Dokument")}", kind = "docs:doc")
            } else if (com.multiapp.data.Music.current != null) Box(Modifier.navigationBarsPadding()) { MiniPlayer() }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            CopyProgress()
            if (DocIndex.building && DocIndex.total > 20) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text("Suchverzeichnis wird aufgebaut … ${DocIndex.done} von ${DocIndex.total}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LinearProgressIndicator(progress = { DocIndex.done.toFloat() / DocIndex.total.coerceAtLeast(1) }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                }
            }
            val q = search
            if (q != null) {
                com.multiapp.ui.SearchField(q, { search = it }, "In Dokumenten suchen", onClose = { search = null })
                DocSearch(q, all, ::open); return@Column
            }
            val tags = Docs.allTags()
            val sections = listOf(
                FilterSection("Auswahl", listOf(SEL_ALL, SEL_FAV, SEL_RECENT) + (if (sensitive.isNotEmpty()) listOf(SEL_SENS) else emptyList()) + tags, sel) { sel = it },
                FilterSection("Typ", listOf("Alle") + Docs.Type.entries.map { it.label }, type) { type = it },
                FilterSection("Speicher", storageOptions(vols), storage) { storage = it },
                FilterSection("Größe", listOf("Alle", "Leer", "Unter 1 MB", "Über 10 MB"), size) { size = it },
            )
            // the filter rows slide away while scrolling down and come back as soon as you scroll up
            val hide = com.multiapp.ui.rememberHideOnScroll()
            var sheet by remember { mutableStateOf(false) }
            com.multiapp.ui.ScrollAway(hide) {
            // one row: a small filter button, then each type with its count (tap = only that type)
            val counts = remember(all) { all.groupingBy { Docs.type(it.f) }.eachCount() }
            val others = sections.filter { it.active && it.title != "Typ" }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = rs(8), color = if (others.isNotEmpty()) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                    border = if (others.isNotEmpty()) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.height(34.dp).clip(rs(8)).clickable { sheet = true }) {
                    Row(Modifier.padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Tune, "Filter", Modifier.size(18.dp))
                        if (others.isNotEmpty()) Text("${others.size}", Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelLarge)
                    }
                }
                Docs.Type.entries.filter { (counts[it] ?: 0) > 0 }.forEach { t ->
                    val on = type == t.label
                    Surface(shape = rs(8), color = if (on) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                        border = if (on) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.weight(1f).height(34.dp).clip(rs(8)).clickable { type = if (on) "Alle" else t.label }) {
                        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Box(Modifier.size(20.dp).clip(rs(5)).background(typeColor(t)), contentAlignment = Alignment.Center) {
                                Text(t.short, color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (t.short.length > 2) 6.5.sp else 9.sp, maxLines = 1)
                            }
                            Text("${counts[t] ?: 0}", Modifier.padding(start = 5.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }
                    }
                }
            }
            if (others.isNotEmpty()) LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(others, key = { it.title }) { f ->
                    InputChip(true, { f.onSelect(f.options.first()) }, label = { Text(f.selected) },
                        trailingIcon = { Icon(Icons.Rounded.Close, "Filter ${f.title} entfernen", Modifier.size(16.dp)) })
                }
            }
            }
            if (sheet) FilterSheet(sections) { sheet = false }
            PinchRows(com.multiapp.data.RowArea.DOCS, Modifier.fillMaxSize().nestedScroll(hide.connection), on = u.view != 2 && !(showAll && u.allGrid)) {
            when {
                infos == null -> Text("Suche Dokumente …", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                all.isEmpty() -> EmptyState(Icons.Rounded.Description, Color(0xFF4B9E4F), "Keine Dokumente gefunden",
                    "PDF, Word, Tabellen, Folien und Textdateien auf dem Handy erscheinen hier.")
                else -> {
                    val rowFn: @Composable (DocInfo) -> Unit = { d -> DocRow(d, u, d.f in picked, picked.isNotEmpty(), onClick = { open(d.f) }, onLong = { toggle(d.f) }) }
                    val head: LazyListScope.() -> Unit = {
                        if (u.sensitiveHint && sensitive.isNotEmpty() && sel != SEL_SENS) item("sens") {
                            SensitiveBanner(sensitive.size, onShow = { sel = SEL_SENS }, onSafe = {
                                nav.jump(Mod.TRESOR, "add:" + sensitive.joinToString("\n") { it.f.absolutePath })
                            }, onNever = { Docs.change(ctx) { it.copy(notSensitive = it.notSensitive + sensitive.map { s -> s.f.absolutePath }) } })
                        }
                        val empties = all.count { it.empty }
                        if (u.emptyCard && empties > 0) item("empty") {
                            Surface(shape = rs(16), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
                                Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.DeleteSweep, null, tint = MaterialTheme.colorScheme.primary)
                                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                        Text("$empties leere ${if (empties == 1) "Datei" else "Dateien"}", fontWeight = FontWeight.Medium)
                                        Text("0 Byte, ohne Inhalt", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    TextButton(onClick = { cleanAsk = true }) { Text("Aufräumen") }
                                }
                            }
                        }
                    }
                    when {
                        u.view == 2 || (showAll && u.allGrid) -> DocGrid(shown, head, ::open, picked = picked, onLong = ::toggle,
                            recent = if (!filtered && !showAll) recentOf(all, u) else emptyList(), u = u, onAll = { sel = SEL_RECENT })
                        u.view == 0 && !filtered && !showAll -> Overview(all, u, head, rowFn, onType = { type = it.label }, onSel = { sel = it }, onAll = { showAll = true },
                            onOpen = ::open, onDir = onDir)
                        else -> DocList(shown, u, head, rowFn, recentOnTop = u.view == 1 && !filtered && !showAll, all = all, onOpen = ::open,
                            onAll = { sel = SEL_RECENT })
                    }
                }
            }
            }
        }
    }

    tagFor?.let { f -> TagDialog(f) { tagFor = null } }
    moveTo?.let { l -> MoveToSheet(l, true, onDismiss = { moveTo = null }) }
    copyTo?.let { l -> MoveToSheet(l, false, onDismiss = { copyTo = null }) }
    renaming?.let { f -> RenameFileDialog(f, onDismiss = { renaming = null }) { refresh++ } }
    details?.let { f -> PropertiesSheet(f) { details = null } }
    if (gridSheet) ViewSheet({ gridSheet = false }, "Gilt nur für Dokumente. Zwei Finger ändern die Zahl im Raster und die Zeilenhöhe in der Liste auch direkt.") {
        if (u.view == 2 || (showAll && u.allGrid)) GridNumberRow(com.multiapp.data.GridArea.DOCS) else RowSizeRow(com.multiapp.data.RowArea.DOCS)
        ShelfRows(com.multiapp.data.ShelfArea.DOCS, "Das zuletzt geöffnete Dokument mit großer erster Seite und Knopf zum Öffnen")
    }
    if (cleanAsk) {
        val empties = all.filter { it.empty }
        ConfirmDialog("Leere Dateien aufräumen?", if (empties.isEmpty()) "Es gibt keine leeren Dokumente." else
            "${empties.size} leere Dateien (0 Byte) kommen in den Papierkorb. Dort kannst du sie 30 Tage lang wiederherstellen.", "In den Papierkorb",
            onDismiss = { cleanAsk = false }) {
            cleanAsk = false
            scope.launch {
                val n = withContext(Dispatchers.IO) { empties.count { FileOps.moveToTrash(ctx, it.f) } }
                toast(ctx, "${anz(n, "Datei")} in den Papierkorb verschoben"); refresh++
            }
        }
    }
}

@Composable
private fun SensitiveBanner(n: Int, onShow: () -> Unit, onSafe: () -> Unit, onNever: () -> Unit) {
    Surface(shape = rs(16), color = com.multiapp.ui.Status.ACHTUNG.bg(), contentColor = MaterialTheme.colorScheme.onSurface, modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
        Column(Modifier.padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Row {
                Icon(Icons.Rounded.Key, null, tint = com.multiapp.ui.Status.ACHTUNG.fg())
                Column(Modifier.padding(start = 12.dp)) {
                    Text("$n ${if (n == 1) "Datei sieht" else "Dateien sehen"} nach Passwörtern oder Schlüsseln aus", fontWeight = FontWeight.Medium)
                    Text("Jede App mit Dateizugriff kann sie lesen. Im Tresor sind sie verschlüsselt. Geprüft wurde nur auf dem Handy, nichts wurde geteilt.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val warn = com.multiapp.ui.Status.ACHTUNG
            Column(Modifier.padding(top = 10.dp, end = 6.dp)) {
                com.multiapp.ui.ButtonRow(listOf(com.multiapp.ui.Act("In den Tresor", look = com.multiapp.ui.BtnLook.FILLED, color = warn.fg(), onColor = warn.bg(), onClick = onSafe)))
                com.multiapp.ui.ButtonRow(listOf(
                    com.multiapp.ui.Act("Nicht mehr fragen", look = com.multiapp.ui.BtnLook.TEXT, color = MaterialTheme.colorScheme.onSurfaceVariant, onClick = onNever),
                    com.multiapp.ui.Act("Ansehen", look = com.multiapp.ui.BtnLook.TEXT, color = warn.fg(), onClick = onShow)))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocRow(d: DocInfo, u: Docs.User, selected: Boolean, selecting: Boolean, onClick: () -> Unit, onLong: () -> Unit) {
    val f = d.f
    val sens = d.sens
    val row = rowLook(com.multiapp.data.RowArea.DOCS)
    // no buttons on the row: long-press selects, the bars on top and below do the rest
    Row(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLong)
        .fileSelected(selected)
        .padding(start = 16.dp, end = 16.dp, top = row.pad(6), bottom = row.pad(6)), verticalAlignment = Alignment.CenterVertically) {
        Box {
            if (u.listThumbs && !d.empty) DocPage(f, row.icon(40), row.icon(52), badge = false, hidden = d.hide) else DocBadge(f, row.icon(44))
            if (sens) Box(Modifier.align(Alignment.BottomEnd).offset(5.dp, 5.dp).size(20.dp).clip(CircleShape).background(Color(0xFFFFB300)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Key, "Sieht sensibel aus", Modifier.size(12.dp), tint = Color(0xFF3A2A00))
            }
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(d.name, Modifier.weight(1f, fill = false), maxLines = if (row.compact) 1 else 2, style = row.title, overflow = TextOverflow.Ellipsis,
                    color = if (d.empty) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified)
                Text(f.extension.uppercase(), Modifier.padding(start = 6.dp).border(1.dp, MaterialTheme.colorScheme.outline, rs(5)).padding(horizontal = 4.dp),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                // a favourite shows as a small star after the name (set it in the selection bar)
                if (f.absolutePath in u.fav) Icon(Icons.Rounded.Star, "Favorit", Modifier.padding(start = 4.dp).size(16.dp), tint = Color(0xFFF6C344))
            }
            val tags = u.tags[f.absolutePath].orEmpty()
            if (!row.compact) Text(buildAnnotatedString {
                tags.forEach { t -> withStyle(SpanStyle(color = tagColor(t), fontWeight = FontWeight.Medium)) { append("● $t  ") } }
                if (d.empty) withStyle(SpanStyle(color = MaterialTheme.colorScheme.error)) { append("Leer") } else append(fmtSize(f.length()))
                append(" · ${fmtDate(f.lastModified())} · ${Docs.folderName(f.parentFile)}")
            }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (row.compact) RowEnd(if (d.empty) "Leer" else fmtSize(f.length()))
        if (selecting) com.multiapp.ui.SelCircle(selected, Modifier.padding(start = 8.dp))
    }
}

private val TAG_COLORS = listOf(0xFF3755C3, 0xFFD9622B, 0xFF2E7D5B, 0xFFC2185B, 0xFF7B4FBB, 0xFF00838F, 0xFFB07D00, 0xFF5F6368).map { Color(it) }
fun tagColor(t: String): Color = TAG_COLORS[(t.lowercase().hashCode() and 0x7fffffff) % TAG_COLORS.size]

@Composable
private fun DocList(list: List<DocInfo>, u: Docs.User, head: LazyListScope.() -> Unit, row: @Composable (DocInfo) -> Unit, recentOnTop: Boolean, all: List<DocInfo>,
                    onOpen: (File) -> Unit, onAll: () -> Unit = {}) {
    val ctx = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
        head()
        if (recentOnTop) {
            val rec = recentOf(all, u)
            if (rec.isNotEmpty()) {
                item("r") { RecentStrip(rec, u, onAll = onAll, onOpen = onOpen) }
                item("ah") { Header("Alle · ${list.size}") }
            }
        }
        if (list.isEmpty()) item("none") { com.multiapp.ui.EmptyState(androidx.compose.material.icons.Icons.Rounded.FilterAltOff, MaterialTheme.colorScheme.primary, "Keine Dokumente für diesen Filter", "Oben einen anderen Typ oder Filter wählen.") }
        if (u.groupFolders) {
            list.groupBy { it.f.parentFile?.absolutePath ?: "" }.toList().sortedBy { Docs.folderName(File(it.first)).lowercase() }.forEach { (dir, l) ->
                val open = dir !in u.collapsed
                item("g:$dir") {
                    Row(Modifier.fillMaxWidth().clickable { Docs.change(ctx) { x -> x.copy(collapsed = if (open) x.collapsed + dir else x.collapsed - dir) } }
                        .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = .5f)).padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            val dn = Docs.folderName(File(dir))
                            Text(dn, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (dn != File(dir).name) Text(File(dir).name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${l.size} ${if (l.size == 1) "Datei" else "Dateien"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (open) "Zuklappen" else "Aufklappen")
                    }
                }
                if (open) items(l, key = { it.f.absolutePath }) { row(it) }
            }
        } else items(list, key = { it.f.absolutePath }) { row(it) }
    }
}

@Composable
private fun Header(t: String, end: String? = null, onEnd: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 0.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        if (end != null && onEnd != null) TextButton(onClick = onEnd) { Text(end) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocGrid(list: List<DocInfo>, head: LazyListScope.() -> Unit, onOpen: (File) -> Unit, recent: List<DocInfo> = emptyList(), u: Docs.User? = null,
                    onAll: () -> Unit = {}, picked: Set<File> = emptySet(), onLong: (File) -> Unit = {}) {
    Column {
        LazyColumn(Modifier.heightIn(max = 400.dp)) { head() }
        PinchGrid(com.multiapp.data.GridArea.DOCS) {
        LazyVerticalGrid(GridCells.Fixed(gridCols(com.multiapp.data.GridArea.DOCS)), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 110.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // "Zuletzt geöffnet" above the grid, as in the overview
            if (recent.isNotEmpty() && u != null) item(key = "recent", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                // full width: undo the grid's side padding so the row lines up with the overview
                Column(Modifier.layout { m, c ->
                    val extra = 28.dp.roundToPx()
                    val pl = m.measure(c.copy(minWidth = c.maxWidth + extra, maxWidth = c.maxWidth + extra))
                    layout(c.maxWidth, pl.height) { pl.place(-extra / 2, 0) }
                }) {
                    RecentStrip(recent, u, onAll, onOpen)
                    Header("Alle Dokumente · ${list.size}")
                }
            }
            items(list.size, key = { list[it].f.absolutePath }) { i ->
                val d = list[i]
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val w = this.maxWidth
                    Column(Modifier.fillMaxWidth().clip(rs(8)).combinedClickable(onClick = { onOpen(d.f) }, onLongClick = { onLong(d.f) })) {
                        Box {
                            com.multiapp.ui.SelShrink(d.f in picked) { DocPage(d.f, w, w * 1.3f, hidden = d.hide) }
                            if (picked.isNotEmpty()) com.multiapp.ui.SelCircle(d.f in picked, Modifier.align(Alignment.TopEnd).padding(5.dp), 22.dp, onDark = true)
                        }
                        Text(d.name, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(if (d.empty) "Leer" else fmtDate(d.f.lastModified()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        }
    }
}

/** "Zuletzt geöffnet": the same row of first pages in the overview, the list and the grid. */
@Composable
private fun RecentStrip(recent: List<DocInfo>, u: Docs.User, onAll: () -> Unit, onOpen: (File) -> Unit) {
    Column {
        Header("Zuletzt geöffnet", "Alle", onEnd = onAll)
        val w = shelfWidth(com.multiapp.data.ShelfArea.DOCS, 84)
        val big = recent.firstOrNull()?.takeIf { shelfBig(com.multiapp.data.ShelfArea.DOCS) }
        if (big != null) BigNewest(big.name, relTime(u.recent[big.f.absolutePath] ?: 0L), com.multiapp.data.Reading.progress(big.f.absolutePath), "Öffnen", onOpen = { onOpen(big.f) }) {
            DocPage(big.f, 112.dp, 142.dp, hidden = big.hide)
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(if (big != null) recent.drop(1) else recent, key = { it.f.absolutePath }) { d ->
                Column(Modifier.width(w).clip(rs(8)).clickable { onOpen(d.f) }) {
                    DocPage(d.f, w, w * 1.26f, hidden = d.hide)
                    Text(d.name, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(relTime(u.recent[d.f.absolutePath] ?: 0L), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun recentOf(all: List<DocInfo>, u: Docs.User): List<DocInfo> =
    all.filter { it.f.absolutePath in u.recent }.sortedByDescending { u.recent[it.f.absolutePath] ?: 0L }.take(12)

@Composable
private fun Overview(all: List<DocInfo>, u: Docs.User, head: LazyListScope.() -> Unit, row: @Composable (DocInfo) -> Unit, onType: (Docs.Type) -> Unit,
                     onSel: (String) -> Unit, onAll: () -> Unit, onOpen: (File) -> Unit, onDir: (File) -> Unit) {
    val ctx = LocalContext.current
    val shownAll = if (u.showEmpty) all else all.filter { !it.empty }
    val recent = remember(all, u.recent) { recentOf(all, u) }
    val favs = remember(all, u.fav) { all.filter { it.f.absolutePath in u.fav } }
    val projects = remember(all) {
        all.groupBy { it.f.parentFile }.filter { (d, l) -> d != null && l.size >= 2 && d.name !in setOf("Download", "Documents", "0") }
            .map { (d, l) -> d!! to l.sortedByDescending { it.f.lastModified() } }.sortedByDescending { p -> p.second.maxOf { it.f.lastModified() } }.take(12)
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
        head()
        if (recent.isNotEmpty()) item("r") { RecentStrip(recent, u, onAll = { onSel(SEL_RECENT) }, onOpen = onOpen) }
        if (favs.isNotEmpty()) {
            item("fh") { Header("Favoriten", if (favs.size > 5) "Alle ${favs.size}" else null, onEnd = { onSel(SEL_FAV) }) }
            items(favs.take(5), key = { "f:" + it.f.absolutePath }) { row(it) }
        }
        if (projects.isNotEmpty()) {
            item("ph") { Header("Projekte") }
            item("p") {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(projects, key = { it.first.absolutePath }) { (d, l) ->
                        Surface(shape = rs(16), color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = .85f), modifier = Modifier.width(150.dp).clip(rs(16)).clickable { onDir(d) }) {
                            Column(Modifier.padding(8.dp)) {
                                Box(Modifier.height(58.dp).fillMaxWidth()) {
                                    l.take(3).forEachIndexed { i, x -> Box(Modifier.offset(x = (i * 28).dp)) { DocPage(x.f, 44.dp, 58.dp, badge = false, hidden = x.hide) } }
                                }
                                Text(Docs.folderName(d), Modifier.padding(top = 6.dp), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${anz(l.size, "Datei")} · " + l.map { Docs.type(it.f).label }.distinct().take(2).joinToString(", "), style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
        item("ah") {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Alle Dokumente · ${shownAll.size}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                IconButton(onClick = { Docs.change(ctx) { it.copy(allGrid = !it.allGrid) }; if (!u.allGrid) onAll() }) {
                    Icon(if (u.allGrid) Icons.AutoMirrored.Rounded.List else Icons.Rounded.GridView, if (u.allGrid) "Als Liste" else "Als Raster")
                }
            }
        }
        items(shownAll.take(40), key = { "a:" + it.f.absolutePath }) { row(it) }
        if (shownAll.size > 40) item("more") {
            TextButton(onClick = onAll, Modifier.padding(horizontal = 12.dp)) { Text("Alle ${anz(shownAll.size, "Dokument")} zeigen") }
        }
    }
}

private fun relTime(ms: Long): String {
    if (ms <= 0) return ""
    val d = java.time.temporal.ChronoUnit.DAYS.between(com.multiapp.ui.millisToDate(ms), java.time.LocalDate.now())
    return when (d) { 0L -> "heute " + com.multiapp.ui.millisToTime(ms).let { "%02d:%02d".format(it.hour, it.minute) }; 1L -> "gestern"; else -> fmtDate(ms) }
}

@Composable
private fun DocSearch(q: String, all: List<DocInfo>, onOpen: (File) -> Unit) {
    val ctx = LocalContext.current
    var inName by remember { mutableStateOf(false) }
    val hits by produceState<List<DocIndex.Hit>?>(null, q, DocIndex.done) {
        value = null
        kotlinx.coroutines.delay(250)
        value = withContext(Dispatchers.IO) { DocIndex.search(ctx, q) }
    }
    val byName = remember(q, all) { if (q.isBlank()) emptyList() else all.filter { it.name.contains(q, true) || it.f.name.contains(q, true) || (it.f.parentFile?.name ?: "").contains(q, true) } }
    val names = remember(all) { all.associate { it.f.absolutePath to it.name } }
    val hidden = remember(all, Docs.user.notSensitive, Docs.user.markedSensitive) { all.filter { it.hide }.map { it.f.absolutePath }.toSet() }
    Column {
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!inName, { inName = false }, label = { Text("Im Inhalt · ${hits?.map { it.file }?.distinct()?.size ?: "…"}") })
            FilterChip(inName, { inName = true }, label = { Text("Im Namen · ${byName.size}") })
        }
        if (q.length < 2) { Text("Mindestens 2 Zeichen eingeben.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant); return@Column }
        LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
            if (inName) items(byName, key = { it.f.absolutePath }) { d ->
                ListItem(headlineContent = { Text(d.name) }, supportingContent = { Text("${fmtSize(d.f.length())} · ${Docs.folderName(d.f.parentFile)}") },
                    leadingContent = { DocBadge(d.f, 40.dp) }, colors = ListItemDefaults.colors(containerColor = Color.Transparent), modifier = Modifier.clickable { onOpen(d.f) })
            } else {
                val h = hits
                if (h == null) item { Text("Suche …", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                else if (h.isEmpty()) item { com.multiapp.ui.EmptyState(androidx.compose.material.icons.Icons.Rounded.SearchOff, MaterialTheme.colorScheme.primary, "Nichts gefunden für „$q“", if (DocIndex.building) "Das Suchverzeichnis wird noch aufgebaut." else "Anders schreiben oder „Im Namen“ wählen.", size = com.multiapp.ui.EmptySize.SEARCH,
                    onSearchAll = com.multiapp.ui.searchAllFor(q)) }
                else items(h.size) { i ->
                    val hit = h[i]
                    Row(Modifier.fillMaxWidth().clickable { onOpen(hit.file) }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        DocBadge(hit.file, 40.dp)
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(names[hit.file.absolutePath] ?: Docs.tidyName(hit.file.name), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val hl = MaterialTheme.colorScheme.tertiaryContainer
                            if (hit.file.absolutePath in hidden) Text("Treffer im Inhalt · Vorschau ausgeblendet (Passwörter oder Schlüssel)", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            else Text(buildAnnotatedString {
                                val s = hit.snippet
                                val a = hit.start.coerceIn(0, s.length); val b = (hit.start + hit.len).coerceIn(a, s.length)
                                append(s.substring(0, a))
                                withStyle(SpanStyle(background = hl, fontWeight = FontWeight.Medium)) { append(s.substring(a, b)) }
                                append(s.substring(b))
                            }, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            Text("${hit.where} · ${Docs.folderName(hit.file.parentFile)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
                item { Text("Das Suchverzeichnis liegt nur auf dem Handy und wird beim Laden aktualisiert.", Modifier.padding(20.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagDialog(f: File, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var chosen by remember { mutableStateOf(Docs.user.tags[f.absolutePath].orEmpty().toSet()) }
    var new by remember { mutableStateOf("") }
    val known = (Docs.allTags() + chosen).distinct()
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Tags") },
        text = {
            Column {
                Text(Docs.tidyName(f.name), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    known.forEach { t ->
                        FilterChip(t in chosen, { chosen = if (t in chosen) chosen - t else chosen + t }, label = { Text(t) },
                            leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(tagColor(t))) })
                    }
                }
                OutlinedTextField(new, { new = it }, singleLine = true, label = { Text("Neuer Tag") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    trailingIcon = { IconButton(enabled = new.isNotBlank(), onClick = { chosen = chosen + new.trim(); new = "" }) { Icon(Icons.Rounded.Add, "Hinzufügen") } })
            }
        },
        confirmButton = { TextButton(onClick = { Docs.setTags(ctx, f, (chosen + listOfNotNull(new.trim().takeIf { it.isNotBlank() })).toList()); onDismiss() }) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
}

/** The selection chosen last in Dokumente; kept while the app runs. */
private object DocsSel { var last: String = SEL_ALL }
