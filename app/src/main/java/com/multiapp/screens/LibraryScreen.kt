package com.multiapp.screens

import androidx.compose.material.icons.rounded.Dns
import com.multiapp.ui.anz

import androidx.compose.ui.input.nestedscroll.nestedScroll
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RemoveDone
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ViewDay
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.Library
import com.multiapp.data.Reading
import com.multiapp.data.Volumes
import com.multiapp.data.formats.Comic
import com.multiapp.data.formats.Covers
import com.multiapp.data.formats.Images
import com.multiapp.screens.viewers.VK
import com.multiapp.screens.viewers.ViewerHost
import com.multiapp.screens.viewers.Viewers
import com.multiapp.ui.EmptyState
import com.multiapp.ui.Mod
import com.multiapp.ui.Nav
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The optional "Bibliothek" start tile. */
@Composable
fun LibraryScreen(nav: Nav) = LibraryBody("Bibliothek", onBack = { nav.back() }, onFiles = null, nav = nav)

private const val ALL = "Alle"
private const val COMICS = "Comics"
private const val BOOKS = "Bücher"
private const val FAVS = "Favoriten"
private const val DOCS = "Dokumente"
private const val DOCS_READING = "Dokumente weiterlesen"

/**
 * Books and comics as a library: shelves that scroll sideways (Weiterlesen, Neue Kapitel, …), chips for the type,
 * favourites and own shelves, a cover grid, and a page per series. Shown in Dateien › E-Books and on the optional tile.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryBody(title: String, onBack: () -> Unit, onFiles: (() -> Unit)?, nav: com.multiapp.ui.Nav? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        Reading.load(ctx)
        withContext(Dispatchers.IO) { runCatching { Library.scan(ctx) } }
    }
    var chip by remember { mutableStateOf(LibChip.last) }
    LaunchedEffect(chip) { LibChip.last = chip }
    var shelfOpen by remember { mutableStateOf<String?>(null) }
    var seriesKey by remember { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf<String?>(null) }
    var viewer by remember { mutableStateOf<Pair<VK, File>?>(null) }
    var edit by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var newShelf by remember { mutableStateOf(false) }
    var removeShelf by remember { mutableStateOf<String?>(null) }
    var shelfMenu by remember { mutableStateOf<String?>(null) }
    var renameShelf by remember { mutableStateOf<String?>(null) }
    val u = Library.user
    val vols = remember { runCatching { Volumes.all(ctx) }.getOrDefault(emptyList()) }
    var viewSheet by remember { mutableStateOf(false) }
    var hiddenOpen by remember { mutableStateOf(false) }
    var docMenu by remember { mutableStateOf<File?>(null) }
    // a series asked for by a shortcut, opened as soon as the library knows it
    var wantSeries by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(wantSeries, Library.series) {
        val w = wantSeries ?: return@LaunchedEffect
        if (Library.series.any { it.key == w }) { seriesKey = w; wantSeries = null } else if (!Library.scanning && Library.series.isNotEmpty()) wantSeries = null
    }
    // documents only load while the part is switched on
    val docs = rememberLibDocs(u.docs)
    LaunchedEffect(u.docs) { if (!u.docs && chip == DOCS) chip = ALL }

    /** A short note with "Rückgängig" at the bottom: the same bar as in every area. */
    fun undoable(msg: String, undo: suspend () -> Unit) {
        com.multiapp.ui.Undo.show(msg) { scope.launch { undo() } }
    }

    /** A series or book into the Papierkorb, with "Rückgängig". Runs here, not in the menu, which closes at once. */
    fun trash(s: Library.Series) {
        val files = s.items.map { it.file }
        val paths = files.map { it.absolutePath }
        scope.launch {
            val n = withContext(Dispatchers.IO) { files.count { runCatching { com.multiapp.data.FileOps.moveToTrash(ctx, it) }.getOrDefault(false) }.also { runCatching { Library.scan(ctx) } } }
            if (n == 0) { toast(ctx, "Konnte nicht in den Papierkorb legen"); return@launch }
            undoable(if (n == 1) "In den Papierkorb gelegt" else "${anz(n, "Datei")} in den Papierkorb gelegt") {
                withContext(Dispatchers.IO) { com.multiapp.data.FileTrash.restorePaths(ctx, paths); runCatching { Library.scan(ctx) } }
            }
        }
    }

    fun open(f: File) {
        com.multiapp.data.Opened.add(ctx, f)
        if (com.multiapp.data.Docs.isDoc(f)) com.multiapp.data.Docs.opened(ctx, f)
        val k = Viewers.kind(f)
        if (k != null) viewer = k to f else if (!com.multiapp.data.FileOps.open(ctx, f)) toast(ctx, "Keine App zum Öffnen gefunden")
    }

    // long-press selects series and documents (picked 8A); a tap while selecting adds or removes
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { LibSel.clear() } }
    fun tapSeries(s: Library.Series) { if (LibSel.on) LibSel.toggleSeries(s.key) else if (s.single) open(s.items.first().file) else seriesKey = s.key }
    fun longSeries(s: Library.Series) { LibSel.toggleSeries(s.key) }
    fun tapDoc(f: File) { if (LibSel.on) LibSel.toggleDoc(f) else open(f) }
    fun longDoc(f: File) { LibSel.toggleDoc(f) }
    var selShelf by remember { mutableStateOf(false) }
    var selCover by remember { mutableStateOf<Library.Series?>(null) }
    var selRename by remember { mutableStateOf<Library.Series?>(null) }
    var docRename by remember { mutableStateOf<File?>(null) }
    var docDetails by remember { mutableStateOf<File?>(null) }
    var docMove by remember { mutableStateOf<List<File>?>(null) }

    // a home-screen shortcut opens its series or book
    LaunchedEffect(nav?.pending) {
        val a = nav?.takeFor(Mod.BIBLIOTHEK) ?: return@LaunchedEffect
        if (a.startsWith("series:")) wantSeries = a.removePrefix("series:")
        if (a.startsWith("file:")) File(a.removePrefix("file:")).takeIf { it.isFile }?.let { open(it) }
        // the App-Widget „Weiterlesen“: the book, comic or PDF read last
        // (in the screen's scope: taking the action restarts this effect, which would stop it while it still reads)
        if (a == "continue") scope.launch {
            val f = withContext(Dispatchers.IO) { com.multiapp.data.Reading.recent(20, 3650).map { File(it.path) }.firstOrNull { !Library.isHidden(it) } }
            if (f != null) open(f) else toast(ctx, "Noch nichts angefangen")
        }
    }

    viewer?.let { (k, f) -> ViewerHost(f, k, onClose = { viewer = null }); return }

    // long-run 19A: the chosen book server instead of the phone's own books
    LaunchedEffect(Unit) { com.multiapp.data.net.BookServers.load(ctx) }
    var addServer by remember { mutableStateOf(false) }
    if (addServer) BookServerDialog(null, { addServer = false }) { addServer = false; LibChip.server = it.id }
    val server = LibChip.server

    // Back closes a series, the search or an open shelf, then the chosen chip and storage, then leaves — the same in every area
    val filtered = chip != ALL || u.storage != ALL
    fun clearFilters() { chip = ALL; if (u.storage != ALL) Library.changeUser(ctx, u.copy(storage = ALL)) }
    BackHandler(enabled = LibSel.on || seriesKey != null || shelfOpen != null || search != null || filtered) {
        when {
            LibSel.on -> LibSel.clear()
            seriesKey != null -> seriesKey = null
            search != null -> search = null
            shelfOpen != null -> shelfOpen = null
            else -> clearFilters()
        }
    }

    // reading progress changes what the shelves show
    val rv = Reading.version
    val all = Library.series
    val onStorage = remember(all, u.storage, vols, u.hidden) {
        all.filter { it.key !in u.hidden }.let { l -> if (u.storage == ALL) l else l.filter { s -> s.items.any { storageOf(it.file, vols) == u.storage } } }
    }
    val docsHere = remember(docs, u.storage, vols) { docs?.let { l -> if (u.storage == ALL) l else l.filter { storageOf(it.f, vols) == u.storage } } }
    val stats = remember(onStorage, rv) { onStorage.associate { it.key to Library.stats(it) } }

    seriesKey?.let { k ->
        val s = all.firstOrNull { it.key == k }
        if (s == null) { seriesKey = null; return }
        SeriesPage(s, onBack = { seriesKey = null }, onOpen = ::open, onEdit = { edit = s.key })
        edit?.let { ek -> all.firstOrNull { it.key == ek }?.let { es ->
            EditSheet(es, all, onDismiss = { edit = null }, onOpenSeries = { seriesKey = it }, onOpen = ::open, onUndo = ::undoable, onTrash = ::trash, nav = nav)
        } }
        return
    }

    fun sorted(l: List<Library.Series>) = when (u.sort) {
        1 -> l.sortedByDescending { it.newest }
        2 -> l.sortedBy { it.title.lowercase() }
        else -> l.sortedWith(compareByDescending<Library.Series> { stats[it.key]?.lastRead ?: 0L }.thenByDescending { it.newest })
    }

    fun shelf(name: String): List<Library.Series> = when (name) {
        "Weiterlesen" -> onStorage.filter { stats[it.key]?.let { st -> st.started && !st.done } == true }.sortedByDescending { stats[it.key]?.lastRead ?: 0L }
        "Neue Kapitel" -> onStorage.filter { it.comic && stats[it.key]?.let { st -> st.started && st.newCount > 0 } == true }.sortedByDescending { it.newest }
        COMICS -> sorted(onStorage.filter { it.comic })
        BOOKS -> sorted(onStorage.filter { !it.comic })
        FAVS -> sorted(onStorage.filter { it.key in u.fav })
        "Fertig gelesen" -> sorted(onStorage.filter { stats[it.key]?.done == true })
        ALL -> sorted(onStorage)
        else -> u.shelves.firstOrNull { it.name == name }?.let { sh -> sorted(onStorage.filter { it.key in sh.keys }) } ?: emptyList()
    }

    // what „Alle auswählen“ takes: the series and documents the open view shows
    fun visibleSeries(): List<Library.Series> {
        val q = search
        return when {
            q != null -> onStorage.filter { s -> q.isBlank() || s.title.contains(q, true) || s.author.contains(q, true) || s.items.any { it.name.contains(q, true) } }
            shelfOpen == DOCS || shelfOpen == DOCS_READING || (shelfOpen == null && chip == DOCS) -> emptyList()
            shelfOpen != null -> shelf(shelfOpen!!)
            chip != ALL -> shelf(chip)
            else -> onStorage
        }
    }
    fun visibleDocs(): List<File> {
        val d = docsHere ?: return emptyList()
        return when {
            search != null -> emptyList()
            shelfOpen == DOCS || (shelfOpen == null && chip == DOCS) -> d.map { it.f }
            shelfOpen == DOCS_READING -> LibDocs.reading(d).map { it.f }
            shelfOpen == null && chip == ALL && u.docs && u.docsOnAll -> d.map { it.f }
            else -> emptyList()
        }
    }
    val selSeries = all.filter { it.key in LibSel.series }
    val selDocs = LibSel.docs.map { File(it) }
    val selFiles = selSeries.flatMap { sr -> sr.items.map { it.file } } + selDocs
    fun rescan() { scope.launch { withContext(Dispatchers.IO) { runCatching { Library.scan(ctx) } } } }

    var binOpen by remember { mutableStateOf(false) }
    if (binOpen) { FileBin(BinScope.BOOKS, onBack = { binOpen = false }); return }
    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            if (LibSel.on) {
                val one = selSeries.singleOrNull()?.takeIf { selDocs.isEmpty() }
                val oneDoc = selDocs.singleOrNull()?.takeIf { selSeries.isEmpty() }
                if (selDocs.isEmpty()) {
                    // series and books: what you do with them most, the rest under „Mehr“
                    val allRead = selSeries.isNotEmpty() && selSeries.all { Library.stats(it).done }
                    com.multiapp.ui.SelBar(listOfNotNull(
                        com.multiapp.ui.SelAction(if (allRead) Icons.Rounded.RemoveDone else Icons.Rounded.DoneAll, if (allRead) "Ungelesen" else "Gelesen", key = "read") {
                            selSeries.forEach { sr -> sr.items.forEach { markRead(it, !allRead) } }
                            toast(ctx, if (allRead) "Als ungelesen markiert" else "Als gelesen markiert"); LibSel.clear()
                        },
                        com.multiapp.ui.SelAction(Icons.Rounded.Label, "In Regal", key = "shelf") { selShelf = true },
                        com.multiapp.ui.SelAction(Icons.Rounded.Image, "Titelbild", enabled = one != null, key = "cover") { selCover = one },
                        com.multiapp.ui.SelAction(Icons.Rounded.Edit, "Umbenennen", enabled = one != null, key = "rename") { selRename = one },
                        com.multiapp.ui.SelAction(Icons.Rounded.FolderOpen, "In Dateien zeigen", enabled = one != null, key = "show") {
                            val dir = one?.items?.first()?.file?.parentFile; LibSel.clear()
                            if (nav != null && dir != null) nav.jump(Mod.DATEIEN, "dir:${dir.absolutePath}")
                        },
                        com.multiapp.ui.SelAction(Icons.Rounded.VisibilityOff, "Ausblenden", key = "hide") {
                            val keys = selSeries.map { it.key }.toSet(); LibSel.clear()
                            Library.changeUser(ctx, Library.user.copy(hidden = Library.user.hidden + keys))
                            undoable(if (keys.size == 1) "Ausgeblendet" else "${keys.size} ausgeblendet") { Library.changeUser(ctx, Library.user.copy(hidden = Library.user.hidden - keys)) }
                        },
                        // the rarer things for one series (zusammenführen, Kapitel herausnehmen, Lesemodus, Details, Startbildschirm …)
                        com.multiapp.ui.SelAction(Icons.Rounded.MoreVert, "Weitere Optionen …", enabled = one != null, key = "more") { edit = one?.key },
                    ), title = one?.title ?: "${selSeries.size} Titel", kind = "lib:series")
                } else {
                    val begun = selDocs.filter { Reading.get(it) != null }
                    com.multiapp.ui.SelBar(listOfNotNull(
                        com.multiapp.ui.SelAction(Icons.Rounded.FolderOpen, "In Dateien zeigen", enabled = oneDoc != null, key = "show") {
                            val dir = oneDoc?.parentFile; LibSel.clear()
                            if (nav != null && dir != null) nav.jump(Mod.DATEIEN, "dir:${dir.absolutePath}")
                        },
                        com.multiapp.ui.SelAction(Icons.Rounded.DriveFileMove, "Verschieben nach …", enabled = selSeries.isEmpty(), key = "move") { docMove = selDocs; LibSel.clear() },
                        com.multiapp.ui.SelAction(Icons.Rounded.Edit, "Umbenennen", enabled = oneDoc != null, key = "rename") { docRename = oneDoc },
                        com.multiapp.ui.SelAction(Icons.Rounded.Info, "Details", enabled = oneDoc != null, key = "details") { docDetails = oneDoc },
                        com.multiapp.ui.SelAction(Icons.Rounded.RemoveDone, "Aus „Weiterlesen“ nehmen", enabled = begun.isNotEmpty(), key = "forget") {
                            begun.forEach { Reading.forget(it) }; LibSel.clear()
                        },
                    ), title = oneDoc?.let { com.multiapp.data.Docs.tidyName(it.name) } ?: anz(selDocs.size + selSeries.size, "Element"), kind = "lib:doc")
                }
            }
        },
        topBar = {
            if (LibSel.on) {
                val allFav = selSeries.isNotEmpty() && selSeries.all { it.key in u.fav }
                com.multiapp.ui.SelTopBar(LibSel.series.size + LibSel.docs.size, onClose = { LibSel.clear() },
                    fav = if (selSeries.isNotEmpty() && selDocs.isEmpty()) allFav else null,
                    onFav = {
                        val keys = selSeries.map { it.key }.toSet()
                        Library.changeUser(ctx, u.copy(fav = if (allFav) u.fav - keys else u.fav + keys))
                    },
                    onShare = { com.multiapp.data.FileOps.share(ctx, selFiles) },
                    onSelectAll = { LibSel.series = visibleSeries().map { it.key }.toSet(); LibSel.docs = visibleDocs().map { it.absolutePath }.toSet() },
                    onDelete = {
                        val files = selFiles; LibSel.clear()
                        com.multiapp.ui.trashWithUndo(ctx, files) { rescan() }
                    },
                    onInvert = {
                        LibSel.series = visibleSeries().map { it.key }.toSet() - LibSel.series
                        LibSel.docs = visibleDocs().map { it.absolutePath }.toSet() - LibSel.docs
                    })
            } else
            TopAppBar(
                colors = com.multiapp.ui.barColors(),
                navigationIcon = {
                    IconButton(onClick = { if (search != null) search = null else if (shelfOpen != null) shelfOpen = null else if (filtered) clearFilters() else onBack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück")
                    }
                },
                title = { com.multiapp.ui.TitleText(shelfOpen ?: title) },
                actions = {
                    if (search == null) IconButton(onClick = { search = "" }) { Icon(Icons.Rounded.Search, "Suchen") }
                    Box {
                        IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, "Sortieren und Speicher") }
                        DropdownMenu(sortMenu, { sortMenu = false }) {
                            Text("Sortieren", Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            listOf("Zuletzt gelesen", "Neu hinzugefügt", "Name").forEachIndexed { i, t ->
                                DropdownMenuItem(text = { Text(t) }, leadingIcon = { com.multiapp.ui.MenuTick(u.sort == i) },
                                    onClick = { Library.changeUser(ctx, u.copy(sort = i)); sortMenu = false })
                            }
                            HorizontalDivider()
                            Text("Speicher", Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            (listOf(ALL, "Intern") + vols.filter { it.removable }.map { it.name }.distinct()).forEach { t ->
                                DropdownMenuItem(text = { Text(t) }, leadingIcon = { com.multiapp.ui.MenuTick(u.storage == t) },
                                    onClick = { Library.changeUser(ctx, u.copy(storage = t)); sortMenu = false })
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("Neues Regal") }, leadingIcon = { Icon(Icons.Rounded.Add, null) }, onClick = { menu = false; newShelf = true })
                            com.multiapp.ui.MenuLine("Ansicht …", Icons.Rounded.GridView) { menu = false; viewSheet = true }
                            com.multiapp.ui.MenuLine("Bücher-Server hinzufügen", Icons.Rounded.Dns) { menu = false; addServer = true }
                            com.multiapp.ui.MenuCheck("Dokumente anzeigen", u.docs) { Library.changeUser(ctx, u.copy(docs = !u.docs)) }
                            if (u.hidden.isNotEmpty()) DropdownMenuItem(text = { Text("Ausgeblendete (${u.hidden.size})") }, leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) },
                                onClick = { menu = false; hiddenOpen = true })
                            DropdownMenuItem(text = { Text("Neu einlesen") }, leadingIcon = { Icon(Icons.Rounded.Refresh, null) }, onClick = {
                                menu = false
                                scope.launch { withContext(Dispatchers.IO) { runCatching { Library.scan(ctx) } } }
                            })
                            if (onFiles != null) DropdownMenuItem(text = { Text("Als Dateiliste") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.List, null) }, onClick = { menu = false; onFiles() })
                            // this area's part of the one Papierkorb (picked 8A)
                            com.multiapp.ui.MenuLine("Papierkorb", Icons.Rounded.Delete) { menu = false; binOpen = true }
                            HelpMenuItem(if (onFiles != null) Mod.DATEIEN else Mod.BIBLIOTHEK) { menu = false }
                        }
                    }
                    // the area switcher, as in every other area
                    com.multiapp.ui.SwitcherButton(nav)
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (Library.scanning && Library.scanTotal > 0) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text("Bibliothek wird eingelesen … ${Library.scanDone} von ${Library.scanTotal}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LinearProgressIndicator(progress = { Library.scanDone.toFloat() / Library.scanTotal.coerceAtLeast(1) }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                }
            }
            if (com.multiapp.data.net.BookServers.list.isNotEmpty() && search == null && shelfOpen == null && !LibSel.on) BookServerChips(server) { LibChip.server = it }
            if (server != null && search == null && shelfOpen == null) {
                BookServerPane(server, onLeave = { LibChip.server = null }) { f -> val k = Viewers.kind(f); if (k != null) viewer = k to f else toast(ctx, "Dieses Format kann die App nicht öffnen") }
                return@Column
            }
            // the chip row slides away while scrolling down and comes back as soon as you scroll up
            val hide = com.multiapp.ui.rememberHideOnScroll()
            if (search == null && shelfOpen == null) com.multiapp.ui.ScrollAway(hide) {
                val chips = listOf(ALL, COMICS, BOOKS) + (if (u.docs) listOf(DOCS) else emptyList()) + (if (u.fav.isNotEmpty()) listOf(FAVS) else emptyList()) + u.shelves.map { it.name }
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(chips) { c ->
                        // long-press an own shelf: Umbenennen, Regal löschen
                        val own = c in u.shelves.map { it.name }
                        com.multiapp.ui.LongChip(chip == c, c, onLong = if (own) ({ shelfMenu = c }) else null,
                            leading = if (c == FAVS) Icons.Rounded.Star else null,
                            menu = {
                                if (own) DropdownMenu(shelfMenu == c, { shelfMenu = null }) {
                                    DropdownMenuItem(text = { Text("Umbenennen") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { shelfMenu = null; renameShelf = c })
                                    DropdownMenuItem(text = { Text("Regal löschen") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { shelfMenu = null; removeShelf = c })
                                }
                            }) { chip = c }
                    }
                    item { com.multiapp.ui.LongChip(false, "Regal", leading = Icons.Rounded.Add) { newShelf = true } }
                }
            }
            val q = search
            if (q != null) com.multiapp.ui.SearchField(q, { search = it }, "Titel oder Kapitel suchen", onClose = { search = null })
            Box(Modifier.fillMaxSize().nestedScroll(hide.connection)) {
            when {
                all.isEmpty() && Library.scanning -> Text("Suche Bücher und Comics …", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                all.isEmpty() -> EmptyState(Icons.Rounded.AutoStories, Mod.BIBLIOTHEK.color, "Noch keine Bücher oder Comics",
                    "EPUB, FB2, CBZ, CBR, DjVu und andere E-Books auf dem Handy erscheinen hier, nach Serien sortiert. Alles bleibt auf dem Handy.",
                    // Bibliothek has no + button: the button reads the phone again (the menu's „Neu einlesen“, picked look 8A)
                    action = "Neu einlesen", onAction = { scope.launch { withContext(Dispatchers.IO) { runCatching { Library.scan(ctx) } } } })
                q != null -> SeriesGrid(sorted(onStorage.filter { s -> q.isBlank() || s.title.contains(q, true) || s.author.contains(q, true) || s.items.any { it.name.contains(q, true) } }),
                    stats, onOpen = ::tapSeries, onLong = ::longSeries, words = q)
                (shelfOpen == DOCS || shelfOpen == null && chip == DOCS) && q == null -> LibDocsView(docsHere, onOpen = ::tapDoc, onLong = ::longDoc)
                shelfOpen == DOCS_READING && q == null -> LibDocsView(docsHere?.let { LibDocs.reading(it) }, onOpen = ::tapDoc, onLong = ::longDoc)
                shelfOpen != null -> SeriesGrid(shelf(shelfOpen!!), stats, onOpen = ::tapSeries, onLong = ::longSeries)
                chip != ALL -> {
                    val l = shelf(chip)
                    if (l.isEmpty()) EmptyState(if (chip == FAVS) Icons.Rounded.Star else Icons.AutoMirrored.Rounded.MenuBook, Mod.BIBLIOTHEK.color, "Noch leer",
                        if (chip in u.shelves.map { it.name }) "Lange auf ein Buch oder eine Serie tippen › „In Regal legen“." else "Hier ist nichts für diesen Filter.",
                        action = "Alle zeigen", onAction = { chip = ALL })
                    else SeriesGrid(l, stats, onOpen = ::tapSeries, onLong = ::longSeries)
                }
                else -> {
                    val rows = listOf("Weiterlesen", "Neue Kapitel") + (if (u.fav.isNotEmpty()) listOf(FAVS) else emptyList()) +
                        u.shelves.map { it.name } + listOf(COMICS, BOOKS, "Fertig gelesen")
                    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                        val big = shelf("Weiterlesen").firstOrNull()?.takeIf { shelfBig(com.multiapp.data.ShelfArea.BOOKS) }
                        if (big != null) item(key = "big") {
                            val st = stats[big.key]
                            val next = st?.next ?: big.items.first()
                            val p = if (big.single) Reading.get(big.items.first().file)?.progress ?: 0f else st?.frac ?: 0f
                            BigNewest(big.title, (if (big.single) big.author + " · " else next.name.substringBefore(" · ") + " · ").removePrefix(" · ") + "${(p * 100).toInt()} %", p, "Weiterlesen",
                                onOpen = { tapSeries(big) }, onGo = { open(next.file) }) { SeriesCover(big, Modifier.width(112.dp).aspectRatio(2f / 3f).clip(rs(12))) }
                        }
                        rows.forEach { r ->
                            val l = shelf(r).let { if (r == "Weiterlesen" && big != null) it.drop(1) else it }
                            if (l.isNotEmpty()) item(key = "row:$r") {
                                ShelfRow(r, l, stats, onAll = { shelfOpen = r }, onOpen = ::tapSeries,
                                    onLong = ::longSeries, wide = r == "Weiterlesen")
                            }
                            // with "Dokumente auch unter Alle": begun documents after Weiterlesen, all documents after Bücher
                            val d = docsHere
                            if (u.docs && u.docsOnAll && d != null) {
                                if (r == "Weiterlesen") LibDocs.reading(d).takeIf { it.isNotEmpty() }?.let { rd ->
                                    item(key = "row:docsReading") { DocsShelfRow(DOCS_READING, rd, onAll = { shelfOpen = DOCS_READING }, onOpen = ::tapDoc, onLong = ::longDoc) }
                                }
                                if (r == BOOKS && d.isNotEmpty()) item(key = "row:docs") {
                                    DocsShelfRow(DOCS, LibDocs.sorted(d), onAll = { shelfOpen = DOCS }, onOpen = ::tapDoc, onLong = ::longDoc)
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }

    edit?.let { ek -> all.firstOrNull { it.key == ek }?.let { es ->
        EditSheet(es, all, onDismiss = { edit = null; LibSel.clear() }, onOpenSeries = { seriesKey = it }, onOpen = ::open, onUndo = ::undoable, onTrash = ::trash, nav = nav)
    } }
    if (viewSheet) ViewSheet({ viewSheet = false }, "Gilt nur für die Bibliothek. Zwei Finger zusammen oder auseinander ändern die Zahl auch direkt.") {
        GridNumberRow(com.multiapp.data.GridArea.BOOKS)
        if (u.docs) GridNumberRow(com.multiapp.data.GridArea.DOCS)
        if (!u.grid) RowSizeRow(com.multiapp.data.RowArea.CHAPTERS)
        ShelfRows(com.multiapp.data.ShelfArea.BOOKS, "Das zuletzt gelesene Buch mit Fortschritt und Knopf zum Weiterlesen")
    }
    if (hiddenOpen) HiddenDialog(all.filter { it.key in u.hidden }) { hiddenOpen = false }
    docMenu?.let { f -> DocMenu(f, onDismiss = { docMenu = null }, onOpen = { docMenu = null; open(f) }, nav = nav) }
    if (selShelf) MultiShelfDialog(selSeries.map { it.key }) { selShelf = false; LibSel.clear() }
    selCover?.let { sr -> CoverSheet(sr) { selCover = null; LibSel.clear() } }
    selRename?.let { sr -> NameDialog("Umbenennen", sr.title) { n -> selRename = null; LibSel.clear(); if (!n.isNullOrBlank()) Library.rename(ctx, sr, n) } }
    docRename?.let { f -> RenameFileDialog(f, onDismiss = { docRename = null; LibSel.clear() }) { LibDocs.cache = null; rescan() } }
    docDetails?.let { f -> PropertiesSheet(f) { docDetails = null } }
    docMove?.let { l -> MoveToSheet(l, true, onDismiss = { docMove = null }) { rescan() } }
    if (newShelf) NameDialog("Neues Regal", "") { n -> newShelf = false; if (!n.isNullOrBlank()) { Library.addShelf(ctx, n); chip = n.trim() } }
    renameShelf?.let { old ->
        NameDialog("Regal umbenennen", old) { name ->
            renameShelf = null
            val n = name?.trim()
            val u2 = Library.user
            if (!n.isNullOrBlank() && n != old && u2.shelves.none { it.name == n }) {
                Library.changeUser(ctx, u2.copy(shelves = u2.shelves.map { if (it.name == old) it.copy(name = n) else it }))
                if (chip == old) chip = n
            }
        }
    }
    removeShelf?.let { n ->
        com.multiapp.ui.ConfirmDialog("Regal löschen?", "Das Regal „$n“ wird gelöscht. Die Bücher und Comics darin bleiben, wo sie sind.", onDismiss = { removeShelf = null }) {
            Library.removeShelf(ctx, n); chip = ALL
        }
    }
}

private fun storageOf(f: File, vols: List<com.multiapp.data.Volume>): String {
    val v = vols.filter { f.absolutePath.startsWith(it.root.absolutePath) }.maxByOrNull { it.root.absolutePath.length }
    return if (v == null || !v.removable) "Intern" else v.name
}

/** One shelf: title, "Alle ›" and covers that scroll sideways. */
@Composable
private fun ShelfRow(title: String, list: List<Library.Series>, stats: Map<String, Library.Stats>, onAll: () -> Unit,
                     onOpen: (Library.Series) -> Unit, onLong: (Library.Series) -> Unit, wide: Boolean) {
    Column(Modifier.padding(top = 6.dp, bottom = 6.dp)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onAll).padding(start = 18.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text("Alle ${list.size} ›", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list.take(30), key = { it.key }) { s ->
                SeriesCard(s, stats[s.key], shelfWidth(com.multiapp.data.ShelfArea.BOOKS, if (wide) 112 else 100), onOpen, onLong, showNext = wide)
            }
        }
    }
}

@Composable
private fun SeriesGrid(list: List<Library.Series>, stats: Map<String, Library.Stats>, onOpen: (Library.Series) -> Unit, onLong: (Library.Series) -> Unit,
                       words: String? = null) {
    if (list.isEmpty()) { com.multiapp.ui.EmptyState(Icons.AutoMirrored.Rounded.MenuBook, MaterialTheme.colorScheme.primary, "Nichts gefunden", "Anderes Suchwort, Regal oder Filter versuchen.", size = com.multiapp.ui.EmptySize.SEARCH,
        onSearchAll = com.multiapp.ui.searchAllFor(words)); return }
    PinchGrid(com.multiapp.data.GridArea.BOOKS) {
    LazyVerticalGrid(GridCells.Fixed(gridCols(com.multiapp.data.GridArea.BOOKS)), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        items(list.size, key = { list[it].key }) { i -> SeriesCard(list[i], stats[list[i].key], null, onOpen, onLong, showNext = false) }
    }
    }
}

/** Cover with "N neu" or a tick, a thin progress bar, the title and how far you are. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SeriesCard(s: Library.Series, st: Library.Stats?, width: Dp?, onOpen: (Library.Series) -> Unit, onLong: (Library.Series) -> Unit, showNext: Boolean) {
    val bookProgress = if (s.single) Reading.get(s.items.first().file)?.progress else null
    val sel = s.key in LibSel.series
    Column((if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
        .clip(rs(10)).combinedClickable(onClick = { onOpen(s) }, onLongClick = { onLong(s) })) {
        // picked: smaller with round corners and a circle top right, as in every grid
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) { com.multiapp.ui.SelShrink(sel, Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().clip(rs(10))) {
            SeriesCover(s, Modifier.fillMaxSize())
            if (st != null) {
                if (LibSel.on) Unit
                else if (st.done && !s.single || (bookProgress ?: 0f) >= .985f) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(22.dp).clip(CircleShape).background(Color(0xFF2E7D5B)),
                    contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Check, "Gelesen", Modifier.size(16.dp), tint = Color.White) }
                else if (st.newCount > 0 && s.comic) Text("${st.newCount} neu", Modifier.align(Alignment.TopEnd).padding(5.dp).clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primary).padding(horizontal = 7.dp, vertical = 2.dp),
                    color = MaterialTheme.colorScheme.onPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                val p = bookProgress ?: if (s.single) 0f else st.frac
                if (p > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.Black.copy(alpha = .5f))) {
                    Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).height(4.dp).background(MaterialTheme.colorScheme.primary))
                }
            }
        }
        }
            if (LibSel.on) com.multiapp.ui.SelCircle(sel, Modifier.align(Alignment.TopEnd).padding(5.dp), size = 22.dp, onDark = true)
        }
        Text(s.title, Modifier.padding(top = 5.dp), style = MaterialTheme.typography.bodySmall, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
        val sub = when {
            st == null -> ""
            s.single -> bookProgress?.let { if (it >= .985f) "Gelesen" else "${(it * 100).toInt()} %" } ?: s.author.ifBlank { s.items.first().file.extension.uppercase() }
            showNext && st.next != null && !st.done -> st.next.name.substringBefore(" · ").replace("Kapitel", "Kap.")
            st.done -> "Gelesen"
            st.started -> "${st.read} von ${st.total} gelesen"
            else -> if (s.comic) "${st.total} Kapitel" else "${anz(st.total, "Band")}"
        }
        Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private val coverCache = com.multiapp.data.ImageCache.images("chapters")


// ---------------------------------------------------------------------------------------------- series page

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SeriesPage(s: Library.Series, onBack: () -> Unit, onOpen: (File) -> Unit, onEdit: () -> Unit) {
    val ctx = LocalContext.current
    val u = Library.user
    val rv = Reading.version
    val st = remember(s, rv) { Library.stats(s) }
    var newestFirst by remember(s.key) { mutableStateOf(s.comic && s.items.size > 20) }
    // long-press selects chapters (picked 8A), as in every list
    var picked by remember(s.key) { mutableStateOf(setOf<String>()) }
    BackHandler(picked.isNotEmpty()) { picked = emptySet() }
    val shownItems = if (newestFirst) s.items.reversed() else s.items
    val pickedItems = s.items.filter { it.file.absolutePath in picked }
    fun toggle(it: Library.Item) { val k = it.file.absolutePath; picked = if (k in picked) picked - k else picked + k }
    val fav = s.key in u.fav
    val grid = u.grid
    val scope = rememberCoroutineScope()

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            if (picked.isNotEmpty()) {
                val allRead = pickedItems.all { Reading.get(it.file)?.finished == true }
                val one = pickedItems.singleOrNull()
                com.multiapp.ui.SelBar(listOfNotNull(
                    com.multiapp.ui.SelAction(if (allRead) Icons.Rounded.RemoveDone else Icons.Rounded.DoneAll, if (allRead) "Ungelesen" else "Gelesen", key = "read") {
                        pickedItems.forEach { markRead(it, !allRead) }; picked = emptySet()
                    },
                    com.multiapp.ui.SelAction(Icons.Rounded.DoneAll, "Bis hier gelesen", enabled = one != null, key = "upto") {
                        one?.let { item -> s.items.takeWhile { it != item }.forEach { markRead(it, true) }; markRead(item, true) }; picked = emptySet()
                    },
                    com.multiapp.ui.SelAction(Icons.Rounded.CallSplit, "Aus der Serie nehmen", enabled = s.items.size > pickedItems.size, key = "takeout") {
                        pickedItems.forEach { Library.takeOut(ctx, it) }; picked = emptySet()
                    },
                ), title = one?.name ?: "${pickedItems.size} ${if (s.comic) "Kapitel" else "Bände"}", kind = "lib:chapter")
            }
        },
        topBar = {
            if (picked.isNotEmpty()) com.multiapp.ui.SelTopBar(picked.size, onClose = { picked = emptySet() },
                onShare = { com.multiapp.data.FileOps.share(ctx, pickedItems.map { it.file }) },
                onSelectAll = { picked = s.items.map { it.file.absolutePath }.toSet() },
                onRange = { picked = com.multiapp.ui.fillRange(s.items.map { it.file.absolutePath }, picked) },
                onDelete = {
                    val files = pickedItems.map { it.file }; picked = emptySet()
                    com.multiapp.ui.trashWithUndo(ctx, files) { scope.launch { withContext(Dispatchers.IO) { runCatching { Library.scan(ctx) } } } }
                },
                onInvert = { picked = s.items.map { it.file.absolutePath }.toSet() - picked },
            ) else
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") } },
                title = {},
                actions = {
                    IconButton(onClick = { Library.toggleFav(ctx, s) }) { Icon(if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder, if (fav) "Aus Favoriten" else "Zu Favoriten") }
                    IconButton(onClick = onEdit) { Icon(Icons.Rounded.MoreVert, "Serie bearbeiten") }
                },
            )
        },
    ) { pad ->
        PinchRows(com.multiapp.data.RowArea.CHAPTERS, Modifier.padding(pad).fillMaxSize(), on = !grid) {
        PinchGrid(com.multiapp.data.GridArea.CHAPTERS, Modifier.fillMaxSize(), on = grid) {
        LazyVerticalGrid(
            GridCells.Fixed(if (grid) gridCols(com.multiapp.data.GridArea.CHAPTERS) else 1),
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = if (grid) 14.dp else 0.dp, end = if (grid) 14.dp else 0.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(if (grid) 8.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(if (grid) 10.dp else 0.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Row(Modifier.padding(horizontal = if (grid) 4.dp else 18.dp), verticalAlignment = Alignment.Bottom) {
                        SeriesCover(s, Modifier.width(104.dp).aspectRatio(2f / 3f).clip(rs(10)))
                        Column(Modifier.weight(1f).padding(start = 16.dp, bottom = 4.dp)) {
                            Text(s.title, style = MaterialTheme.typography.titleLarge)
                            if (s.author.isNotBlank()) Text(s.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text((if (s.comic) "Comic · ${s.items.size} Kapitel" else "Buchreihe · ${anz(s.items.size, "Band")}"),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(listOfNotNull("${st.read} gelesen", if (st.newCount > 0 && st.started) "${st.newCount} neu" else null).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    val next = st.next
                    Button(onClick = { (next ?: s.items.first()).let { onOpen(it.file) } }, modifier = Modifier.fillMaxWidth().padding(horizontal = if (grid) 4.dp else 16.dp, vertical = 12.dp).heightIn(min = 48.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 6.dp)) {
                        Icon(Icons.Rounded.PlayArrow, null)
                        Spacer(Modifier.width(10.dp))
                        // the short word on the button, the chapter small below (picked 2026-12-23, 7A)
                        Column(Modifier.weight(1f)) {
                            Text(if (st.done) "Nochmal lesen" else if (st.started && next != null) "Weiterlesen" else "Lesen")
                            Text((if (st.done) s.items.first() else next ?: s.items.first()).name.substringBefore(" · "), style = MaterialTheme.typography.bodySmall,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(start = if (grid) 4.dp else 18.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (s.comic) "Kapitel" else "Bände", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = { newestFirst = !newestFirst }) {
                            Icon(Icons.Rounded.SwapVert, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp))
                            Text(if (newestFirst) "Neueste zuerst" else "Älteste zuerst")
                        }
                        IconButton(onClick = { Library.changeUser(ctx, u.copy(grid = !grid)) }) {
                            Icon(if (grid) Icons.AutoMirrored.Rounded.List else Icons.Rounded.GridView, if (grid) "Als Liste" else "Als Raster")
                        }
                    }
                }
            }
            items(shownItems.size, key = { shownItems[it].file.absolutePath }) { i ->
                val it = shownItems[i]
                val rs0 = Reading.get(it.file)
                val isNew = rs0 == null && st.started && st.newCount > 0 && isNewItem(s, it)
                val sel = if (picked.isEmpty()) null else it.file.absolutePath in picked
                val tap = { if (picked.isNotEmpty()) toggle(it) else onOpen(it.file) }
                if (grid) ChapterTile(it, rs0, isNew, sel, tap) { toggle(it) }
                else ChapterRow(it, rs0, isNew, sel, tap) { toggle(it) }
            }
        }
        }
        }
    }

}

private fun isNewItem(s: Library.Series, it: Library.Item): Boolean {
    val maxRead = s.items.filter { x -> Reading.get(x.file)?.finished == true }.mapNotNull { x -> x.number }.maxOrNull() ?: return true
    return (it.number ?: Double.MAX_VALUE) > maxRead
}

private fun markRead(item: Library.Item, read: Boolean) {
    val kind = if (item.meta.comic) "comic" else Viewers.kind(item.file)?.let { Viewers.progressKind(it) } ?: "book"
    if (read) {
        val total = Reading.get(item.file)?.total?.takeIf { it > 0 } ?: 1
        Reading.savePos(item.file, kind, total - 1, 1f, total)
    } else Reading.forget(item.file)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChapterRow(it: Library.Item, st: com.multiapp.data.ReadState?, isNew: Boolean, sel: Boolean?, onClick: () -> Unit, onLong: () -> Unit) {
    val done = st?.finished == true
    val row = rowLook(com.multiapp.data.RowArea.CHAPTERS)
    Row(Modifier.fillMaxWidth().background(if (sel == true) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
        .combinedClickable(onClick = onClick, onLongClick = onLong).padding(horizontal = 18.dp, vertical = row.pad(9)),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(it.name, maxLines = if (row.compact) 1 else 2, overflow = TextOverflow.Ellipsis, style = row.title, color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified)
            val sub = when {
                done -> "Gelesen"
                st != null && st.total > 0 -> if (it.meta.comic) "Seite ${st.pos + 1} von ${st.total}" else "${(st.progress * 100).toInt()} % gelesen"
                else -> com.multiapp.ui.fmtSize(it.file.length())
            } + " · " + com.multiapp.ui.fmtDate(it.file.lastModified())
            if (!row.compact) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            if (!row.compact && st != null && !done && st.total > 0) LinearProgressIndicator(progress = { st.progress }, modifier = Modifier.fillMaxWidth(.7f).padding(top = 5.dp))
        }
        if (row.compact && !done && st != null && st.total > 0) RowEnd("${(st.progress * 100).toInt()} %")
        when {
            isNew -> Text("neu", Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 8.dp, vertical = 2.dp),
                color = MaterialTheme.colorScheme.onPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            done -> Icon(Icons.Rounded.CheckCircle, "Gelesen", tint = com.multiapp.ui.Status.GUT.fg())
        }
        if (sel != null) com.multiapp.ui.SelCircle(sel, Modifier.padding(start = 10.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChapterTile(it: Library.Item, st: com.multiapp.data.ReadState?, isNew: Boolean, sel: Boolean?, onClick: () -> Unit, onLong: () -> Unit) {
    val ctx = LocalContext.current
    val done = st?.finished == true
    val ck = "ch:${it.file.absolutePath}:${com.multiapp.data.Store.prefs.chapterPic}:${com.multiapp.data.CoverFinder.version}"
    val bmp by produceState<ImageBitmap?>(coverCache.get(ck), ck) {
        if (value == null) value = withContext(Dispatchers.IO) { runCatching { Covers.load(ctx, it.file, 256)?.asImageBitmap() }.getOrNull()?.also { b -> coverCache.put(ck, b) } }
    }
    Column(Modifier.clip(rs(8)).combinedClickable(onClick = onClick, onLongClick = onLong)) {
        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f)) {
        com.multiapp.ui.SelShrink(sel == true, Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().clip(rs(8)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            bmp?.let { b -> Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = if (done) .45f else 1f) }
            if (isNew) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            if (done) Icon(Icons.Rounded.CheckCircle, "Gelesen", Modifier.align(Alignment.Center), tint = com.multiapp.ui.Status.GUT.fg())
            if (st != null && !done && st.total > 0) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.Black.copy(alpha = .5f))) {
                Box(Modifier.fillMaxWidth(st.progress).height(3.dp).background(MaterialTheme.colorScheme.primary))
            }
        }
        }
            if (sel != null) com.multiapp.ui.SelCircle(sel, Modifier.align(Alignment.TopEnd).padding(5.dp), size = 22.dp, onDark = true)
        }
        Text(it.number?.let { n -> (if (it.meta.comic) "Kap. " else "Band ") + com.multiapp.data.LibNames.fmt(n) } ?: it.name,
            Modifier.fillMaxWidth().padding(top = 3.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

// ---------------------------------------------------------------------------------------------- editing a series

/**
 * Long-press on a series: opens fully. Four quick buttons (Weiterlesen, Favorit, Gelesen, Teilen), then one-line rows:
 * open, rename, cover, shelves, merge, take out, unread, reading mode, show in Dateien, details, home screen, hide, Papierkorb.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditSheet(s: Library.Series, all: List<Library.Series>, onDismiss: () -> Unit, onOpenSeries: (String) -> Unit,
                      onOpen: (File) -> Unit, onUndo: (String, suspend () -> Unit) -> Unit, onTrash: (Library.Series) -> Unit, nav: Nav?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val u = Library.user
    var rename by remember { mutableStateOf(false) }
    var merge by remember { mutableStateOf(false) }
    var takeOut by remember { mutableStateOf(false) }
    var cover by remember { mutableStateOf(false) }
    var shelves by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    var modeAsk by remember { mutableStateOf(false) }
    val rv = Reading.version
    val st = remember(s, rv) { Library.stats(s) }
    val files = s.items.map { it.file }
    val changed = s.key in u.rename || s.key in u.cover || u.merge.containsValue(s.key) || s.items.any { it.file.absolutePath in u.assign }
    val fav = s.key in u.fav
    val sheet = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, bottom = 10.dp)) {
                SeriesCover(s, Modifier.width(44.dp).aspectRatio(2f / 3f).clip(rs(6)))
                Column(Modifier.padding(start = 14.dp)) {
                    Text(s.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val sub = when {
                        s.single -> s.items.first().file.name
                        else -> (if (s.comic) "${s.items.size} Kapitel" else "${anz(s.items.size, "Band")}") + " · ${st.read} gelesen"
                    }
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            // the four things done most, as big buttons of the same width
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val next = st.next ?: s.items.first()
                QuickButton(Icons.Rounded.PlayArrow, if (st.started && !st.done) "Weiter" else "Lesen", Modifier.weight(1f), on = true) { onDismiss(); onOpen(next.file) }
                QuickButton(if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder, "Favorit", Modifier.weight(1f), on = fav) { Library.toggleFav(ctx, s) }
                QuickButton(Icons.Rounded.DoneAll, "Gelesen", Modifier.weight(1f), on = st.done) {
                    if (st.done) { s.items.forEach { markRead(it, false) }; toast(ctx, "Als ungelesen markiert") }
                    else { s.items.forEach { markRead(it, true) }; toast(ctx, "Als gelesen markiert") }
                }
                QuickButton(Icons.Rounded.Share, "Teilen", Modifier.weight(1f)) { onDismiss(); com.multiapp.data.FileOps.share(ctx, files) }
            }
            @Composable fun row(icon: androidx.compose.ui.graphics.vector.ImageVector, t: String, end: String? = null, tint: Color? = null, onClick: () -> Unit) {
                Row(Modifier.fillMaxWidth().clip(rs(10)).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, Modifier.size(22.dp), tint = tint ?: MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(t, Modifier.padding(start = 16.dp), color = tint ?: Color.Unspecified, maxLines = 1, softWrap = false) // fits: a few words over the whole width
                    Spacer(Modifier.weight(1f).width(12.dp))
                    if (end != null) Text(end, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            @Composable fun gap() = HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
            if (!s.single) row(Icons.Rounded.AutoStories, "Serie öffnen") { onDismiss(); onOpenSeries(s.key) }
            row(Icons.Rounded.Edit, if (s.single) "Umbenennen" else "Serie umbenennen") { rename = true }
            row(Icons.Rounded.Image, "Titelbild ändern", if (s.key in u.cover) "eigenes" else null) { cover = true }
            row(Icons.Rounded.Label, "In Regal legen", u.shelves.filter { s.key in it.keys }.joinToString { it.name }.ifBlank { null }) { shelves = true }
            row(Icons.Rounded.MergeType, "Mit Serie zusammenführen") { merge = true }
            if (s.items.size > 1) row(Icons.Rounded.CallSplit, "Kapitel herausnehmen") { takeOut = true }
            gap()
            if (st.started) row(Icons.Rounded.RemoveDone, "Als ungelesen markieren") {
                s.items.forEach { markRead(it, false) }; toast(ctx, "Als ungelesen markiert"); onDismiss()
            }
            if (s.comic) row(Icons.Rounded.ViewDay, "Lesemodus für die Serie", Reading.seriesMode(files)?.let { modeName(it) } ?: "gemischt") { modeAsk = true }
            row(Icons.Rounded.FolderOpen, "In Dateien zeigen") {
                onDismiss()
                val dir = files.first().parentFile
                if (nav != null && dir != null) nav.jump(Mod.DATEIEN, "dir:${dir.absolutePath}")
            }
            row(Icons.Rounded.Info, "Details", com.multiapp.ui.fmtSize(files.sumOf { it.length() })) { details = true }
            row(Icons.Rounded.Home, "Auf den Startbildschirm") { scope.launch { pinSeriesShortcut(ctx, s) } }
            gap()
            row(Icons.Rounded.VisibilityOff, "Aus der Bibliothek ausblenden", "Dateien bleiben") {
                Library.changeUser(ctx, u.copy(hidden = u.hidden + s.key)); onDismiss()
                onUndo("„${s.title}“ ausgeblendet") { Library.changeUser(ctx, Library.user.copy(hidden = Library.user.hidden - s.key)) }
            }
            row(Icons.Rounded.Delete, "In den Papierkorb", if (s.single) null else "${anz(files.size, "Datei")}", tint = MaterialTheme.colorScheme.error) {
                onDismiss(); onTrash(s)
            }
            if (changed) row(Icons.Rounded.RestartAlt, "Änderungen zurücksetzen") { Library.reset(ctx, s); onDismiss() }
        }
    }
    if (rename) NameDialog("Umbenennen", s.title) { n -> rename = false; if (!n.isNullOrBlank()) Library.rename(ctx, s, n) }
    if (merge) PickSeriesDialog(all.filter { it.key != s.key && it.comic == s.comic }, "Zusammenführen mit …", onDismiss = { merge = false }) { into ->
        merge = false; Library.merge(ctx, s, into); toast(ctx, "Zu „${into.title}“ hinzugefügt"); onDismiss()
    }
    if (takeOut) AlertDialog(onDismissRequest = { takeOut = false }, title = { Text("Kapitel herausnehmen") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(s.items, key = { it.file.absolutePath }) { it ->
                    Column(Modifier.fillMaxWidth().clickable { Library.takeOut(ctx, it); takeOut = false; toast(ctx, "„${it.name}“ steht jetzt allein") }.padding(vertical = 8.dp)) {
                        Text(it.name)
                        Text(it.file.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { takeOut = false }) { Text("Abbrechen") } })
    if (cover) CoverSheet(s) { cover = false }
    if (shelves) ShelvesDialog(s) { shelves = false }
    if (modeAsk) {
        val now = Reading.seriesMode(files)
        // one choice sheet (picked 5A)
        com.multiapp.ui.ChoiceSheet("Lesemodus für die Serie",
            listOf("pages", "manga", "webtoon", "").map { m ->
                if (m.isEmpty()) com.multiapp.ui.Choice(m, "Wie eingestellt (${modeName(Reading.prefs.comicMode)})", sub = "Gilt für alle Kapitel, auch für neue im selben Ordner.")
                else com.multiapp.ui.Choice(m, modeName(m)) },
            now?.takeIf { it.isNotEmpty() } ?: "", onDismiss = { modeAsk = false }) { m -> Reading.setSeriesMode(files, m) }
    }
    if (details) {
        val dirs = files.mapNotNull { it.parentFile?.absolutePath }.distinct()
        val types = files.map { it.extension.uppercase() }.distinct().joinToString()
        val lines = listOfNotNull(
            "Dateien" to "${files.size} ($types)",
            "Größe" to com.multiapp.ui.fmtSize(files.sumOf { it.length() }),
            "Gelesen" to "${st.read} von ${st.total}",
            "Neueste Datei" to com.multiapp.ui.fmtDate(files.maxOf { it.lastModified() }),
            (if (s.author.isNotBlank()) "Autor" to s.author else null),
            (if (dirs.size == 1) "Ort" to dirs.first() else "Orte" to "${dirs.size} Ordner: " + dirs.joinToString("\n")),
        )
        AlertDialog(onDismissRequest = { details = false }, title = { Text(s.title) },
            text = {
                Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                    lines.forEach { (k, v) ->
                        Text(k, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(v, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }, confirmButton = { TextButton(onClick = { details = false }) { Text("Schließen") } })
    }
}

private fun modeName(m: String) = when (m) { "manga" -> "Manga"; "webtoon" -> "Webtoon"; else -> "Seiten" }

/** A big button in the sheet's top row: symbol above a short label, filled when it is on. */
@Composable
private fun QuickButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, on: Boolean = false, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(modifier.clip(rs(14)).background(if (on) cs.primaryContainer else cs.surfaceContainerHighest).clickable(onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = if (on) cs.onPrimaryContainer else cs.onSurfaceVariant)
        com.multiapp.ui.FitText(label, Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp), style = MaterialTheme.typography.labelMedium,
            color = if (on) cs.onPrimaryContainer else cs.onSurface)
    }
}

/** Pins a shortcut that opens the series (its cover as the symbol; the launcher asks the person to confirm). */
private suspend fun pinSeriesShortcut(ctx: android.content.Context, s: Library.Series) {
    val sm = ctx.getSystemService(android.content.pm.ShortcutManager::class.java)
    if (sm == null || !sm.isRequestPinShortcutSupported) { toast(ctx, "Dein Startbildschirm unterstützt keine Verknüpfungen"); return }
    val bmp = withContext(Dispatchers.IO) {
        runCatching {
            Library.user.cover[s.key]?.let { BitmapFactory.decodeFile(it) }
                ?: if (s.comic) com.multiapp.data.CoverFinder.series(ctx, s) else com.multiapp.data.CoverFinder.book(ctx, s.items.first().file, s.title)
        }.getOrNull()?.let { squareIcon(it) }
    }
    val intent = com.multiapp.data.AreaWin.intent(ctx, Mod.BIBLIOTHEK.name, if (s.single) "file:${s.items.first().file.absolutePath}" else "series:${s.key}")
    val icon = if (bmp != null) android.graphics.drawable.Icon.createWithAdaptiveBitmap(bmp)
        else android.graphics.drawable.Icon.createWithResource(ctx, com.multiapp.R.drawable.ic_shortcut_folder)
    val info = android.content.pm.ShortcutInfo.Builder(ctx, "series:" + s.key.hashCode()).setActivity(com.multiapp.data.AppIcons.current(ctx))
        .setShortLabel(s.title.take(20)).setLongLabel(s.title.take(60)).setIcon(icon).setIntent(intent).build()
    runCatching { sm.requestPinShortcut(info, null) }.onFailure { toast(ctx, "Verknüpfung nicht möglich") }
}

/** The cover's top part as a square for an adaptive launcher icon (the outer third may be cut by the icon shape). */
private fun squareIcon(b: Bitmap): Bitmap {
    val side = minOf(b.width, b.height)
    val sq = Bitmap.createBitmap(b, (b.width - side) / 2, 0, side, side)
    return Bitmap.createScaledBitmap(sq, 324, 324, true)
}

@Composable
private fun PickSeriesDialog(list: List<Library.Series>, title: String, onDismiss: () -> Unit, onPick: (Library.Series) -> Unit) {
    var q by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) },
        text = {
            Column {
                com.multiapp.ui.SearchBox(q, { q = it }, "Suchen", outer = androidx.compose.foundation.layout.PaddingValues(0.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp).padding(top = 8.dp)) {
                    items(list.filter { q.isBlank() || it.title.contains(q, true) }.sortedBy { it.title.lowercase() }, key = { it.key }) { s ->
                        Row(Modifier.fillMaxWidth().clickable { onPick(s) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            SeriesCover(s, Modifier.width(32.dp).aspectRatio(2f / 3f).clip(rs(4)))
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${s.items.size} " + if (s.comic) "Kapitel" else "Bände", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
}

/** „In Regal legen“ for one series: from the bottom (picked 2A), ✓ toggles, „Fertig“ applies; Favoriten is the first row. */
@Composable
private fun ShelvesDialog(s: Library.Series, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val start = remember { Library.user.shelves.filter { s.key in it.keys }.map { it.name }.toSet() + (if (s.key in Library.user.fav) setOf(FAV_PICK) else emptySet()) }
    var made by remember { mutableStateOf(emptySet<String>()) }
    var newShelf by remember { mutableStateOf(false) }
    com.multiapp.ui.MultiChoiceSheet("In Regal legen",
        listOf(com.multiapp.ui.Choice(FAV_PICK, FAVS, Icons.Rounded.Star)) + Library.user.shelves.map { com.multiapp.ui.Choice(it.name, it.name, Icons.Rounded.Label) },
        start + made, onDismiss,
        actions = listOf(com.multiapp.ui.ChoiceAction("Neues Regal …", Icons.Rounded.Add) { newShelf = true })) { picked ->
        Library.setShelves(ctx, s, picked - FAV_PICK)
        if ((FAV_PICK in picked) != (s.key in Library.user.fav)) Library.toggleFav(ctx, s)
    }
    if (newShelf) NameDialog("Neues Regal", "") { n -> newShelf = false; if (!n.isNullOrBlank()) { Library.addShelf(ctx, n); made = made + n.trim() } }
}

/** Stands for „Favoriten“ among the shelf names in the „In Regal legen“ sheet (no shelf can have this name). */
private const val FAV_PICK = "\u0000fav"

/** Bibliothek ⋮ › Ausgeblendete: series hidden from the library, each can come back. */
@Composable
private fun HiddenDialog(list: List<Library.Series>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Ausgeblendet") },
        text = {
            Column {
                Text("Die Dateien liegen weiter an ihrem Ort, nur die Bibliothek zeigt sie nicht.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(Modifier.heightIn(max = 380.dp).padding(top = 8.dp)) {
                    items(list.sortedBy { it.title.lowercase() }, key = { it.key }) { s ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            SeriesCover(s, Modifier.width(32.dp).aspectRatio(2f / 3f).clip(rs(4)))
                            Text(s.title, Modifier.weight(1f).padding(start = 12.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = {
                                Library.changeUser(ctx, Library.user.copy(hidden = Library.user.hidden - s.key))
                                if (Library.user.hidden.isEmpty()) onDismiss()
                            }) { Text("Einblenden") }
                        }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = onDismiss) { Text("Schließen") } })
}

/** „In Regal“ for several picked series: tick the shelves they all go into; from the bottom (picked 2A). */
@Composable
private fun MultiShelfDialog(keys: List<String>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val start = remember { Library.user.shelves.filter { sh -> keys.all { it in sh.keys } }.map { it.name }.toSet() }
    var made by remember { mutableStateOf(emptySet<String>()) }
    var newShelf by remember { mutableStateOf(false) }
    com.multiapp.ui.MultiChoiceSheet("In Regal legen", Library.user.shelves.map { com.multiapp.ui.Choice(it.name, it.name, Icons.Rounded.Label) },
        start + made, onDismiss,
        actions = listOf(com.multiapp.ui.ChoiceAction("Neues Regal …", Icons.Rounded.Add) { newShelf = true })) { picked ->
        val now = Library.user
        Library.changeUser(ctx, now.copy(shelves = now.shelves.map { sh ->
            if (sh.name in picked) sh.copy(keys = (sh.keys + keys).distinct()) else sh.copy(keys = sh.keys - keys.toSet())
        }))
    }
    if (newShelf) NameDialog("Neues Regal", "") { n -> newShelf = false; if (!n.isNullOrBlank()) { Library.addShelf(ctx, n); made = made + n.trim() } }
}

/** Long-press on a document in the library. */
@Composable
private fun DocMenu(f: File, onDismiss: () -> Unit, onOpen: () -> Unit, nav: Nav?) {
    val ctx = LocalContext.current
    val begun = Reading.get(f) != null
    AlertDialog(onDismissRequest = onDismiss, title = { Text(com.multiapp.data.Docs.tidyName(f.name), maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                com.multiapp.ui.MenuLine("Öffnen", Icons.Rounded.PlayArrow) { onOpen() }
                com.multiapp.ui.MenuLine("Teilen", Icons.Rounded.Share) { onDismiss(); com.multiapp.data.FileOps.share(ctx, listOf(f)) }
                com.multiapp.ui.MenuLine("In Dateien zeigen", Icons.Rounded.FolderOpen) {
                    onDismiss(); f.parentFile?.let { d -> nav?.jump(Mod.DATEIEN, "dir:${d.absolutePath}") }
                }
                if (begun) com.multiapp.ui.MenuLine("Aus „Weiterlesen“ nehmen", Icons.Rounded.RemoveDone) { Reading.forget(f); onDismiss() }
                Text("${com.multiapp.ui.fmtSize(f.length())} · ${f.parent}", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }, confirmButton = { TextButton(onClick = onDismiss) { Text("Schließen") } })
}

/** The chip chosen last in the library; kept while the app runs, so leaving and coming back keeps the filter. */
private object LibChip { var last: String = ALL
    /** the chosen book server, null = the books on the phone */
    var server by mutableStateOf<Long?>(null) }
