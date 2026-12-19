package com.multiapp.screens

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
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
    val u = Library.user
    val vols = remember { runCatching { Volumes.all(ctx) }.getOrDefault(emptyList()) }

    fun open(f: File) {
        com.multiapp.data.Opened.add(ctx, f)
        val k = Viewers.kind(f)
        if (k != null) viewer = k to f else if (!com.multiapp.data.FileOps.open(ctx, f)) toast(ctx, "Keine App zum Öffnen gefunden")
    }

    viewer?.let { (k, f) -> ViewerHost(f, k, onClose = { viewer = null }); return }

    // Back closes a series, the search or an open shelf, then the chosen chip and storage, then leaves — the same in every area
    val filtered = chip != ALL || u.storage != ALL
    fun clearFilters() { chip = ALL; if (u.storage != ALL) Library.changeUser(ctx, u.copy(storage = ALL)) }
    BackHandler(enabled = seriesKey != null || shelfOpen != null || search != null || filtered) {
        when {
            seriesKey != null -> seriesKey = null
            search != null -> search = null
            shelfOpen != null -> shelfOpen = null
            else -> clearFilters()
        }
    }

    // reading progress changes what the shelves show
    val rv = Reading.version
    val all = Library.series
    val onStorage = remember(all, u.storage, vols) {
        if (u.storage == ALL) all else all.filter { s -> s.items.any { storageOf(it.file, vols) == u.storage } }
    }
    val stats = remember(onStorage, rv) { onStorage.associate { it.key to Library.stats(it) } }

    seriesKey?.let { k ->
        val s = all.firstOrNull { it.key == k }
        if (s == null) { seriesKey = null; return }
        SeriesPage(s, onBack = { seriesKey = null }, onOpen = ::open, onEdit = { edit = s.key })
        edit?.let { ek -> all.firstOrNull { it.key == ek }?.let { es -> EditSheet(es, all, onDismiss = { edit = null }) { seriesKey = it } } }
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

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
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
                                DropdownMenuItem(text = { Text(t) }, leadingIcon = { RadioButton(u.sort == i, null) },
                                    onClick = { Library.changeUser(ctx, u.copy(sort = i)); sortMenu = false })
                            }
                            HorizontalDivider()
                            Text("Speicher", Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            (listOf(ALL, "Intern") + vols.filter { it.removable }.map { it.name }.distinct()).forEach { t ->
                                DropdownMenuItem(text = { Text(t) }, leadingIcon = { RadioButton(u.storage == t, null) },
                                    onClick = { Library.changeUser(ctx, u.copy(storage = t)); sortMenu = false })
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("Neues Regal") }, leadingIcon = { Icon(Icons.Rounded.Add, null) }, onClick = { menu = false; newShelf = true })
                            if (chip in u.shelves.map { it.name }) DropdownMenuItem(text = { Text("Regal „$chip“ löschen") }, onClick = { menu = false; removeShelf = chip })
                            DropdownMenuItem(text = { Text("Neu einlesen") }, leadingIcon = { Icon(Icons.Rounded.Refresh, null) }, onClick = {
                                menu = false
                                scope.launch { withContext(Dispatchers.IO) { runCatching { Library.scan(ctx) } } }
                            })
                            if (onFiles != null) DropdownMenuItem(text = { Text("Als Dateiliste") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.List, null) }, onClick = { menu = false; onFiles() })
                            HelpMenuItem(if (onFiles != null) Mod.DATEIEN else Mod.BIBLIOTHEK) { menu = false }
                        }
                    }
                    // the area switcher, as in every other area
                    nav?.let { n -> IconButton(onClick = { n.showSwitcher = true }) { Icon(Icons.Rounded.Apps, "Modul wechseln") } }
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
            // the chip row slides away while scrolling down and comes back as soon as you scroll up
            val hide = com.multiapp.ui.rememberHideOnScroll()
            if (search == null && shelfOpen == null) com.multiapp.ui.ScrollAway(hide) {
                val chips = listOf(ALL, COMICS, BOOKS) + (if (u.fav.isNotEmpty()) listOf(FAVS) else emptyList()) + u.shelves.map { it.name }
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(chips) { c -> FilterChip(chip == c, { chip = c }, label = { Text(c) }, leadingIcon = if (c == FAVS) { { Icon(Icons.Rounded.Star, null, Modifier.size(18.dp)) } } else null) }
                    item { FilterChip(false, { newShelf = true }, label = { Text("Regal") }, leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) }) }
                }
            }
            val q = search
            if (q != null) com.multiapp.ui.SearchField(q, { search = it }, "Titel oder Kapitel suchen", onClose = { search = null })
            Box(Modifier.fillMaxSize().nestedScroll(hide.connection)) {
            when {
                all.isEmpty() && Library.scanning -> Text("Suche Bücher und Comics …", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                all.isEmpty() -> EmptyState(Icons.Rounded.AutoStories, Mod.BIBLIOTHEK.color, "Noch keine Bücher oder Comics",
                    "EPUB, FB2, CBZ, CBR, DjVu und andere E-Books auf dem Handy erscheinen hier, nach Serien sortiert. Alles bleibt auf dem Handy.")
                q != null -> SeriesGrid(sorted(onStorage.filter { s -> q.isBlank() || s.title.contains(q, true) || s.author.contains(q, true) || s.items.any { it.name.contains(q, true) } }),
                    stats, onOpen = { s -> if (s.single) open(s.items.first().file) else seriesKey = s.key }, onLong = { edit = it.key })
                shelfOpen != null -> SeriesGrid(shelf(shelfOpen!!), stats, onOpen = { s -> if (s.single) open(s.items.first().file) else seriesKey = s.key }, onLong = { edit = it.key })
                chip != ALL -> {
                    val l = shelf(chip)
                    if (l.isEmpty()) EmptyState(if (chip == FAVS) Icons.Rounded.Star else Icons.AutoMirrored.Rounded.MenuBook, Mod.BIBLIOTHEK.color, "Noch leer",
                        if (chip in u.shelves.map { it.name }) "Lange auf ein Buch oder eine Serie tippen › „In Regal legen“." else "Hier ist nichts für diesen Filter.")
                    else SeriesGrid(l, stats, onOpen = { s -> if (s.single) open(s.items.first().file) else seriesKey = s.key }, onLong = { edit = it.key })
                }
                else -> {
                    val rows = listOf("Weiterlesen", "Neue Kapitel") + (if (u.fav.isNotEmpty()) listOf(FAVS) else emptyList()) +
                        u.shelves.map { it.name } + listOf(COMICS, BOOKS, "Fertig gelesen")
                    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                        rows.forEach { r ->
                            val l = shelf(r)
                            if (l.isNotEmpty()) item(key = "row:$r") {
                                ShelfRow(r, l, stats, onAll = { shelfOpen = r }, onOpen = { s -> if (s.single) open(s.items.first().file) else seriesKey = s.key },
                                    onLong = { edit = it.key }, wide = r == "Weiterlesen")
                            }
                        }
                    }
                }
            }
            }
        }
    }

    edit?.let { ek -> all.firstOrNull { it.key == ek }?.let { es -> EditSheet(es, all, onDismiss = { edit = null }) { seriesKey = it } } }
    if (newShelf) NameDialog("Neues Regal", "") { n -> newShelf = false; if (!n.isNullOrBlank()) { Library.addShelf(ctx, n); chip = n.trim() } }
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
                SeriesCard(s, stats[s.key], if (wide) 112.dp else 100.dp, onOpen, onLong, showNext = wide)
            }
        }
    }
}

@Composable
private fun SeriesGrid(list: List<Library.Series>, stats: Map<String, Library.Stats>, onOpen: (Library.Series) -> Unit, onLong: (Library.Series) -> Unit) {
    if (list.isEmpty()) { Text("Nichts gefunden.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    LazyVerticalGrid(GridCells.Adaptive(104.dp), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        items(list.size, key = { list[it].key }) { i -> SeriesCard(list[i], stats[list[i].key], null, onOpen, onLong, showNext = false) }
    }
}

/** Cover with "N neu" or a tick, a thin progress bar, the title and how far you are. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SeriesCard(s: Library.Series, st: Library.Stats?, width: Dp?, onOpen: (Library.Series) -> Unit, onLong: (Library.Series) -> Unit, showNext: Boolean) {
    val bookProgress = if (s.single) Reading.get(s.items.first().file)?.progress else null
    Column((if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
        .clip(rs(10)).combinedClickable(onClick = { onOpen(s) }, onLongClick = { onLong(s) })) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(rs(10))) {
            SeriesCover(s, Modifier.fillMaxSize())
            if (st != null) {
                if (st.done && !s.single || (bookProgress ?: 0f) >= .985f) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(22.dp).clip(CircleShape).background(Color(0xFF2E7D5B)),
                    contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Check, "Fertig", Modifier.size(16.dp), tint = Color.White) }
                else if (st.newCount > 0 && s.comic) Text("${st.newCount} neu", Modifier.align(Alignment.TopEnd).padding(5.dp).clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primary).padding(horizontal = 7.dp, vertical = 2.dp),
                    color = MaterialTheme.colorScheme.onPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                val p = bookProgress ?: if (s.single) 0f else st.frac
                if (p > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.Black.copy(alpha = .5f))) {
                    Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).height(4.dp).background(MaterialTheme.colorScheme.primary))
                }
            }
        }
        Text(s.title, Modifier.padding(top = 5.dp), style = MaterialTheme.typography.bodySmall, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
        val sub = when {
            st == null -> ""
            s.single -> bookProgress?.let { if (it >= .985f) "Fertig" else "${(it * 100).toInt()} %" } ?: s.author.ifBlank { s.items.first().file.extension.uppercase() }
            showNext && st.next != null && !st.done -> st.next.name.substringBefore(" · ").replace("Kapitel", "Kap.")
            st.done -> "Fertig"
            st.started -> "${st.read} von ${st.total} gelesen"
            else -> if (s.comic) "${st.total} Kapitel" else "${st.total} Bände"
        }
        Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private val coverCache = android.util.LruCache<String, ImageBitmap>(160)


// ---------------------------------------------------------------------------------------------- series page

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SeriesPage(s: Library.Series, onBack: () -> Unit, onOpen: (File) -> Unit, onEdit: () -> Unit) {
    val ctx = LocalContext.current
    val u = Library.user
    val rv = Reading.version
    val st = remember(s, rv) { Library.stats(s) }
    var newestFirst by remember(s.key) { mutableStateOf(s.comic && s.items.size > 20) }
    var chapterMenu by remember { mutableStateOf<Library.Item?>(null) }
    val shownItems = if (newestFirst) s.items.reversed() else s.items
    val fav = s.key in u.fav
    val grid = u.grid

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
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
        LazyVerticalGrid(
            if (grid) GridCells.Adaptive(84.dp) else GridCells.Fixed(1),
            Modifier.padding(pad).fillMaxSize(),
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
                            Text((if (s.comic) "Comic · ${s.items.size} Kapitel" else "Buchreihe · ${s.items.size} Bände"),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(listOfNotNull("${st.read} gelesen", if (st.newCount > 0 && st.started) "${st.newCount} neu" else null).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    val next = st.next
                    Button(onClick = { (next ?: s.items.first()).let { onOpen(it.file) } }, modifier = Modifier.fillMaxWidth().padding(horizontal = if (grid) 4.dp else 16.dp, vertical = 12.dp).height(48.dp)) {
                        Icon(Icons.Rounded.PlayArrow, null)
                        Spacer(Modifier.width(8.dp))
                        Text(when {
                            st.done -> "Nochmal lesen · ${s.items.first().name.substringBefore(" · ")}"
                            st.started && next != null -> "Weiterlesen · ${next.name.substringBefore(" · ")}"
                            else -> "Lesen · ${(next ?: s.items.first()).name.substringBefore(" · ")}"
                        }, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                if (grid) ChapterTile(it, rs0, isNew, { onOpen(it.file) }) { chapterMenu = it }
                else ChapterRow(it, rs0, isNew, { onOpen(it.file) }) { chapterMenu = it }
            }
        }
    }

    chapterMenu?.let { item ->
        val read = Reading.get(item.file)?.finished == true
        AlertDialog(onDismissRequest = { chapterMenu = null }, title = { Text(item.name) },
            text = {
                Column {
                    Row(Modifier.fillMaxWidth().clickable {
                        markRead(item, !read); chapterMenu = null
                    }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.DoneAll, null); Text(if (read) "Als ungelesen markieren" else "Als gelesen markieren", Modifier.padding(start = 16.dp))
                    }
                    Row(Modifier.fillMaxWidth().clickable {
                        // read the chapters before it too
                        s.items.takeWhile { it != item }.forEach { markRead(it, true) }; markRead(item, true); chapterMenu = null
                    }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.DoneAll, null); Text("Bis hier als gelesen markieren", Modifier.padding(start = 16.dp))
                    }
                    if (s.items.size > 1) Row(Modifier.fillMaxWidth().clickable { Library.takeOut(ctx, item); chapterMenu = null }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CallSplit, null); Text("Aus der Serie nehmen", Modifier.padding(start = 16.dp))
                    }
                    Text(item.file.name, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = { chapterMenu = null }) { Text("Schließen") } })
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
private fun ChapterRow(it: Library.Item, st: com.multiapp.data.ReadState?, isNew: Boolean, onClick: () -> Unit, onLong: () -> Unit) {
    val done = st?.finished == true
    Row(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLong).padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(it.name, maxLines = 2, overflow = TextOverflow.Ellipsis, color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified)
            val sub = when {
                done -> "Gelesen"
                st != null && st.total > 0 -> if (it.meta.comic) "Seite ${st.pos + 1} von ${st.total}" else "${(st.progress * 100).toInt()} % gelesen"
                else -> com.multiapp.ui.fmtSize(it.file.length())
            } + " · " + com.multiapp.ui.fmtDate(it.file.lastModified())
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            if (st != null && !done && st.total > 0) LinearProgressIndicator(progress = { st.progress }, modifier = Modifier.fillMaxWidth(.7f).padding(top = 5.dp))
        }
        when {
            isNew -> Text("neu", Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 8.dp, vertical = 2.dp),
                color = MaterialTheme.colorScheme.onPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            done -> Icon(Icons.Rounded.CheckCircle, "Gelesen", tint = Color(0xFF6FCF97))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChapterTile(it: Library.Item, st: com.multiapp.data.ReadState?, isNew: Boolean, onClick: () -> Unit, onLong: () -> Unit) {
    val ctx = LocalContext.current
    val done = st?.finished == true
    val ck = "ch:${it.file.absolutePath}:${com.multiapp.data.Store.prefs.chapterPic}:${com.multiapp.data.CoverFinder.version}"
    val bmp by produceState<ImageBitmap?>(coverCache.get(ck), ck) {
        if (value == null) value = withContext(Dispatchers.IO) { runCatching { Covers.load(ctx, it.file, 256)?.asImageBitmap() }.getOrNull()?.also { b -> coverCache.put(ck, b) } }
    }
    Column(Modifier.clip(rs(8)).combinedClickable(onClick = onClick, onLongClick = onLong)) {
        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(rs(8)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            bmp?.let { b -> Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = if (done) .45f else 1f) }
            if (isNew) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            if (done) Icon(Icons.Rounded.CheckCircle, "Gelesen", Modifier.align(Alignment.Center), tint = Color(0xFF6FCF97))
            if (st != null && !done && st.total > 0) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.Black.copy(alpha = .5f))) {
                Box(Modifier.fillMaxWidth(st.progress).height(3.dp).background(MaterialTheme.colorScheme.primary))
            }
        }
        Text(it.number?.let { n -> (if (it.meta.comic) "Kap. " else "Band ") + com.multiapp.data.LibNames.fmt(n) } ?: it.name,
            Modifier.fillMaxWidth().padding(top = 3.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

// ---------------------------------------------------------------------------------------------- editing a series

/** Long-press on a series: rename, merge, take chapters out, cover, shelves, favourite, mark read, undo changes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditSheet(s: Library.Series, all: List<Library.Series>, onDismiss: () -> Unit, onOpenSeries: (String) -> Unit) {
    val ctx = LocalContext.current
    val u = Library.user
    var rename by remember { mutableStateOf(false) }
    var merge by remember { mutableStateOf(false) }
    var takeOut by remember { mutableStateOf(false) }
    var cover by remember { mutableStateOf(false) }
    var shelves by remember { mutableStateOf(false) }
    val changed = s.key in u.rename || s.key in u.cover || u.merge.containsValue(s.key) || s.items.any { it.file.absolutePath in u.assign }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                SeriesCover(s, Modifier.width(48.dp).aspectRatio(2f / 3f).clip(rs(6)))
                Column(Modifier.padding(start = 14.dp)) {
                    Text(s.title, style = MaterialTheme.typography.titleMedium)
                    Text(if (s.comic) "${s.items.size} Kapitel" else if (s.single) s.items.first().file.name else "${s.items.size} Bände",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            @Composable fun row(icon: androidx.compose.ui.graphics.vector.ImageVector, t: String, sub: String? = null, onClick: () -> Unit) {
                Row(Modifier.fillMaxWidth().clip(rs(10)).clickable(onClick = onClick).padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(t)
                        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (!s.single) row(Icons.Rounded.AutoStories, "Serie öffnen") { onDismiss(); onOpenSeries(s.key) }
            row(Icons.Rounded.Edit, if (s.single) "Umbenennen" else "Serie umbenennen") { rename = true }
            row(Icons.Rounded.MergeType, "Mit anderer Serie zusammenführen", "z. B. wenn ein Kapitel ohne Serien-Angabe allein steht") { merge = true }
            if (s.items.size > 1) row(Icons.Rounded.CallSplit, "Kapitel herausnehmen") { takeOut = true }
            row(Icons.Rounded.Image, "Titelbild ändern") { cover = true }
            row(Icons.Rounded.Label, "In Regal legen", u.shelves.filter { s.key in it.keys }.joinToString { it.name }.ifBlank { "Favoriten und eigene Regale" }) { shelves = true }
            row(if (s.key in u.fav) Icons.Rounded.Star else Icons.Rounded.StarBorder, if (s.key in u.fav) "Aus Favoriten entfernen" else "Zu Favoriten") { Library.toggleFav(ctx, s) }
            row(Icons.Rounded.DoneAll, "Alles als gelesen markieren") { s.items.forEach { markRead(it, true) }; onDismiss() }
            if (changed) row(Icons.Rounded.RestartAlt, "Änderungen zurücksetzen", "Name, Zusammenführen, Titelbild, herausgenommene Kapitel") { Library.reset(ctx, s); onDismiss() }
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
}

@Composable
private fun PickSeriesDialog(list: List<Library.Series>, title: String, onDismiss: () -> Unit, onPick: (Library.Series) -> Unit) {
    var q by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, singleLine = true, placeholder = { Text("Suchen") }, modifier = Modifier.fillMaxWidth())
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

@Composable
private fun ShelvesDialog(s: Library.Series, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var picked by remember { mutableStateOf(Library.user.shelves.filter { s.key in it.keys }.map { it.name }.toSet()) }
    var fav by remember { mutableStateOf(s.key in Library.user.fav) }
    var newName by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("In Regal legen") },
        text = {
            Column {
                Row(Modifier.fillMaxWidth().clickable { fav = !fav }, verticalAlignment = Alignment.CenterVertically) { Checkbox(fav, { fav = it }); Text(FAVS) }
                Library.user.shelves.forEach { sh ->
                    val on = sh.name in picked
                    Row(Modifier.fillMaxWidth().clickable { picked = if (on) picked - sh.name else picked + sh.name }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(on, { picked = if (it) picked + sh.name else picked - sh.name }); Text(sh.name)
                    }
                }
                OutlinedTextField(newName, { newName = it }, singleLine = true, label = { Text("Neues Regal") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val n = newName.trim()
                if (n.isNotEmpty()) Library.addShelf(ctx, n)
                Library.setShelves(ctx, s, picked + (if (n.isNotEmpty()) setOf(n) else emptySet()))
                if (fav != (s.key in Library.user.fav)) Library.toggleFav(ctx, s)
                onDismiss()
            }) { Text("Fertig") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
}


/** The chip chosen last in the library; kept while the app runs, so leaving and coming back keeps the filter. */
private object LibChip { var last: String = ALL }
