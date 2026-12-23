package com.multiapp.screens

import androidx.compose.foundation.lazy.rememberLazyListState
import com.multiapp.ui.lazyDrag
import com.multiapp.ui.rowColor
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Podcasts
import com.multiapp.ui.fileSelected
import com.multiapp.ui.appear
import com.multiapp.ui.anz

import androidx.compose.ui.input.nestedscroll.nestedScroll
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.height
import com.multiapp.data.AudioLib
import com.multiapp.data.Music
import com.multiapp.data.Volumes
import com.multiapp.ui.EmptyState
import com.multiapp.ui.FitText
import com.multiapp.ui.Mod
import com.multiapp.ui.rememberFitGroup
import com.multiapp.ui.listMove
import com.multiapp.ui.rowActions
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val TILE = listOf(0xFF5E3FC4, 0xFF1F6E7A, 0xFF2F6B3A, 0xFF8A3A4A, 0xFF8A6A2A, 0xFFC2185B, 0xFF3755C3, 0xFFD9622B, 0xFF00796B, 0xFF6B4FBB)
    .map { Color(it) }
private val TABS = listOf("Start", "Titel", "Alben", "Künstler", "Ordner", "Playlists", "Podcasts")
private val TAB_ICONS = listOf(Icons.Rounded.Home, Icons.Rounded.MusicNote, Icons.Rounded.Album, Icons.Rounded.Person, Icons.Rounded.Folder,
    Icons.AutoMirrored.Rounded.QueueMusic, Icons.Rounded.Podcasts)

fun tileColor(key: String): Color = TILE[AudioLib.tileColour(key) % TILE.size]

fun mmss(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

fun minutesText(ms: Long): String {
    val m = (ms / 60000).toInt()
    return if (m >= 60) "${m / 60} Std. ${m % 60} Min." else "$m Min."
}

/** Album picture: own, embedded or from the folder; otherwise a coloured tile with the first letter. */
@Composable
fun AudioArt(key: String, title: String, first: File?, folder: File?, size: Dp, corner: Int = 12, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val v = AudioLib.coverVersion
    val bmp by produceState<Bitmap?>(null, key, v, AudioLib.user.covers[key]) {
        value = withContext(Dispatchers.IO) { runCatching { AudioLib.coverFor(ctx, key, first, folder) }.getOrNull() }
    }
    val b = bmp
    val m = modifier.size(size).clip(rs(corner))
    if (b != null) Image(b.asImageBitmap(), null, m, contentScale = ContentScale.Crop)
    else {
        val c = tileColor(key)
        Box(m.background(Brush.linearGradient(listOf(c, c.copy(alpha = .55f)))), contentAlignment = Alignment.Center) {
            Text(title.trim().firstOrNull()?.uppercase() ?: "♪", color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * .42f).sp)
        }
    }
}

@Composable
private fun AlbumArt(a: AudioLib.Album, size: Dp, corner: Int = 12) = AudioArt(a.key, a.title, a.tracks.firstOrNull()?.file, a.folder, size, corner)

@Composable
fun TrackArt(f: File, size: Dp, corner: Int = 10) {
    val t = AudioLib.trackOrGuess(f)
    AudioArt(t.albumKey, t.album, f, f.parentFile, size, corner)
}

private sealed class APage {
    data class Album(val key: String) : APage()
    data class Folder(val dir: File) : APage()
    data class Artist(val name: String) : APage()
    data class List(val name: String) : APage()
    data class Pod(val id: String) : APage()
}

/** The Musik tile on the start page (optional, hidden at first): the same music library as Dateien › Audio. */
@Composable
fun MusicScreen(nav: com.multiapp.ui.Nav) {
    LaunchedEffect(Unit) { nav.takeFor(Mod.MUSIK) }
    AudioBody(onBack = { nav.back() }, onFiles = null, nav = nav)
}

/**
 * Dateien › Audio as a music library: shelves on Start, then Titel, Alben, Künstler, Ordner and Playlists.
 * Audiobooks and podcasts remember where you stopped; ringtones and notification sounds stay out unless switched on.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioBody(onBack: () -> Unit, onFiles: (() -> Unit)?, nav: com.multiapp.ui.Nav? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { AudioLib.load(ctx); withContext(Dispatchers.IO) { AudioLib.scan(ctx) } }
    val u = AudioLib.user
    val vols = remember { runCatching { Volumes.all(ctx) }.getOrDefault(emptyList()) }
    var page by remember { mutableStateOf<APage?>(null) }
    var search by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var viewSheet by remember { mutableStateOf(false) }
    var bookDialog by remember { mutableStateOf(false) }
    var favDialog by remember { mutableStateOf(false) }
    var importDialog by remember { mutableStateOf(false) }
    var newList by remember { mutableStateOf<List<String>?>(null) }
    var addTo by remember { mutableStateOf<List<String>?>(null) }

    if (Music.fullOpen && Music.current != null) { Box(Modifier.fillMaxSize().appear(fromBelow = true, base = 300)) { FullPlayer() }; return }

    BackHandler(enabled = page != null || search != null) { if (page != null) page = null else search = null }
    // then the filters (Speicher, Art), then out — the same in every area
    val filtered = u.storage != "Alle" || u.type != "Alle"
    fun clearFilters() = AudioLib.change(ctx) { it.copy(storage = "Alle", type = "Alle") }
    BackHandler(enabled = filtered && page == null && search == null) { clearFilters() }

    val all = AudioLib.tracks
    val base = remember(all, u.showTones, u.storage, u.type, u.folderKind, u.bookMode, u.longMin) {
        all.filter { t ->
            (!t.tone || u.showTones) && (u.storage == "Alle" || storageName(t.file, vols) == u.storage) && when (u.type) {
                "Musik" -> !t.tone && AudioLib.kind(t) == AudioLib.Kind.MUSIC
                "Hörbücher" -> !t.tone && AudioLib.kind(t) != AudioLib.Kind.MUSIC
                "Töne" -> t.tone
                else -> true
            }
        }
    }
    val albums = remember(base) { AudioLib.albums(base) }

    fun playAll(list: List<File>, i: Int = 0, shuffled: Boolean = false) = Music.playQueue(ctx, list, i, shuffled)
    val actions = TrackActions(
        onNext = { Music.playNext(ctx, listOf(it)); toast(ctx, "Wird als Nächstes gespielt") },
        onQueue = { Music.enqueue(ctx, listOf(it)); toast(ctx, "Zur Warteschlange hinzugefügt") },
        onPlaylist = { addTo = listOf(it.absolutePath) },
        onAlbum = { f -> AudioLib.track(f)?.let { page = APage.Album(it.albumKey) } },
        onPlaylistMany = { l -> addTo = l.map { it.absolutePath } },
    )
    // a selection belongs to the page it was made on
    LaunchedEffect(page) { AudioSel.clear() }
    BackHandler(enabled = AudioSel.on && page == null) { AudioSel.clear() }

    page?.let { p ->
        when (p) {
            is APage.Album -> albums.firstOrNull { it.key == p.key }?.let { a -> AlbumPage(a, onBack = { page = null }, actions = actions, onSaveList = { newList = it }) }
                ?: run { page = null }
            is APage.Folder -> AlbumPage(AudioLib.folderAlbum(p.dir, base), onBack = { page = null }, actions = actions, onSaveList = { newList = it })
            is APage.Artist -> ArtistPage(p.name, base, onBack = { page = null }, onAlbum = { page = APage.Album(it.key) }, actions = actions)
            is APage.Pod -> PodcastPage(p.id) { page = null }
            is APage.List -> PlaylistPage(p.name, base, onBack = { page = null }, actions = actions)
        }
        addTo?.let { paths -> AddToPlaylistDialog(paths, onDismiss = { addTo = null }, onNew = { addTo = null; newList = paths }) }
        newList?.let { paths -> NameDialog("Neue Playlist", "") { n -> newList = null; if (!n.isNullOrBlank()) { AudioLib.addPlaylist(ctx, n, paths); toast(ctx, "Playlist „${n.trim()}“ gespeichert") } } }
        return
    }

    var binOpen by remember { mutableStateOf(false) }
    if (binOpen) { FileBin(BinScope.AUDIO, onBack = { binOpen = false }); return }
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            if (AudioSel.on) AudioSelTop() else TopAppBar(
                colors = com.multiapp.ui.barColors(),
                navigationIcon = { IconButton(onClick = { if (search != null) search = null else if (filtered) clearFilters() else onBack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") } },
                title = { com.multiapp.ui.TitleText(if (onFiles != null) "Audio" else "Musik") },
                actions = {
                    if (search == null && onFiles != null) IconButton(onClick = { search = "" }) { Icon(Icons.Rounded.Search, "Suchen") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                        DropdownMenu(menu, { menu = false }) {
                            if (u.tab != 6) com.multiapp.ui.MenuLine("Ansicht …", Icons.Rounded.GridView) { menu = false; viewSheet = true }
                            // one line each: the menu gets wider instead of breaking the words
                            com.multiapp.ui.MenuCheck("Klingel- und Systemtöne zeigen", u.showTones) {
                                AudioLib.change(ctx) { it.copy(showTones = !it.showTones, type = if (it.type == "Töne") "Alle" else it.type) }
                            }
                            com.multiapp.ui.MenuLine("Hörbücher und Podcasts erkennen …", Icons.Rounded.AutoStories) { menu = false; bookDialog = true }
                            com.multiapp.ui.MenuLine("Favoriten-Symbol: ${musikFav().word}", musikFav().on) { menu = false; favDialog = true }
                            DropdownMenuItem(text = { Text("Playlist importieren (.m3u)") }, leadingIcon = { Icon(Icons.Rounded.FileOpen, null) },
                                onClick = { menu = false; importDialog = true })
                            DropdownMenuItem(text = { Text("Neu einlesen") }, leadingIcon = { Icon(Icons.Rounded.Refresh, null) }, onClick = {
                                menu = false; scope.launch { withContext(Dispatchers.IO) { AudioLib.scan(ctx) } }
                            })
                            if (onFiles != null) DropdownMenuItem(text = { Text("Als Dateiliste") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.List, null) }, onClick = { menu = false; onFiles() })
                            // this area's part of the one Papierkorb (picked 8A)
                            com.multiapp.ui.MenuLine("Papierkorb", Icons.Rounded.Delete) { menu = false; binOpen = true }
                            HelpMenuItem(if (onFiles != null) Mod.DATEIEN else Mod.MUSIK) { menu = false }
                        }
                    }
                    // the area switcher, as in every other area
                    com.multiapp.ui.SwitcherButton(nav)
                },
            )
        },
        bottomBar = { if (AudioSel.on) AudioSelBottom(actions) else if (Music.current != null) Box(Modifier.navigationBarsPadding()) { MiniPlayer() } },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            val q = search
            // Musik: the search field is always there, typing starts the search (picked 4A)
            if (q == null && onFiles == null) com.multiapp.ui.SearchBox("", { if (it.isNotEmpty()) search = it }, "Titel, Künstler, Album")
            if (q != null) {
                com.multiapp.ui.SearchField(q, { search = it }, "Titel, Künstler, Album", onClose = { search = null })
                val hits = remember(q, base) { if (q.isBlank()) emptyList() else base.filter { it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true) } }
                TrackList(hits, actions, words = q, onPlay = { i -> playAll(hits.map { it.file }, i) })
                return@Column
            }
            val types = listOf("Alle", "Musik", "Hörbücher") + if (u.showTones) listOf("Töne") else emptyList()
            // the filter row slides away while scrolling down and comes back as soon as you scroll up
            val hide = com.multiapp.ui.rememberHideOnScroll()
            if (u.tab != 6) com.multiapp.ui.ScrollAway(hide) {
                FilterBar(listOf(
                    FilterSection("Speicher", storageOptions(vols), u.storage) { v -> AudioLib.change(ctx) { it.copy(storage = v) } },
                    FilterSection("Art", types, u.type) { v -> AudioLib.change(ctx) { it.copy(type = v) } },
                ))
            }
            // a symbol above a small label: six tabs fit a phone and stay easy to hit
            com.multiapp.ui.FitTabs(TABS, u.tab, icons = TAB_ICONS) { i -> AudioLib.change(ctx) { it.copy(tab = i) } }
            Box(Modifier.fillMaxSize().nestedScroll(hide.connection)) {
            when {
                u.tab == 6 -> PodcastsTab { page = APage.Pod(it) }
                all.isEmpty() && AudioLib.scanning -> Text("Suche Musik …", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                all.isEmpty() -> EmptyState(Icons.Rounded.MusicNote, Color(0xFF9C5FC9), "Keine Musik gefunden",
                    "MP3, M4A, FLAC, OGG und andere Audiodateien auf dem Handy erscheinen hier nach Alben, Künstlern und Ordnern sortiert.",
                    // Musik has no + button: the button reads the phone again (the menu's „Neu einlesen“)
                    action = "Neu einlesen", onAction = { scope.launch { withContext(Dispatchers.IO) { AudioLib.scan(ctx) } } })
                else -> when (u.tab) {
                    0 -> StartTab(base, albums, onAlbum = { page = APage.Album(it.key) }, onFolder = { page = APage.Folder(it) }, onPlay = { l, i -> playAll(l, i) })
                    1 -> {
                        val sorted = remember(base) { base.sortedBy { it.title.lowercase() } }
                        TrackList(sorted, actions, onPlay = { i -> playAll(sorted.map { it.file }, i) })
                    }
                    2 -> AlbumGrid(albums) { page = APage.Album(it.key) }
                    3 -> ArtistList(base) { page = APage.Artist(it) }
                    4 -> FolderList(base) { page = APage.Folder(it) }
                    else -> PlaylistsTab(base, onOpen = { page = APage.List(it) }, onNew = { newList = emptyList() }, onImport = { importDialog = true })
                }
            }
            }
        }
    }

    if (viewSheet) AudioViewSheet(u.tab) { viewSheet = false }
    if (bookDialog) BookModeDialog { bookDialog = false }
    if (favDialog) FavSymbolSheet { favDialog = false }
    if (importDialog) ImportM3uDialog { importDialog = false }
    addTo?.let { paths -> AddToPlaylistDialog(paths, onDismiss = { addTo = null }, onNew = { addTo = null; newList = paths }) }
    newList?.let { paths -> NameDialog("Neue Playlist", "") { n -> newList = null; if (!n.isNullOrBlank()) { AudioLib.addPlaylist(ctx, n, paths); toast(ctx, "Playlist „${n.trim()}“ gespeichert") } } }
}

private class TrackActions(val onNext: (File) -> Unit, val onQueue: (File) -> Unit, val onPlaylist: (File) -> Unit, val onAlbum: ((File) -> Unit)?,
                           val onPlaylistMany: (List<File>) -> Unit = { l -> l.firstOrNull()?.let(onPlaylist) })

/** ⋮ › „Ansicht …“: what the open tab can change. */
@Composable
private fun AudioViewSheet(tab: Int, onDismiss: () -> Unit) = ViewSheet(onDismiss, if (tab == 0) null else "Gilt nur für diese Seite in Musik. Auch mit zwei Fingern: zusammen für mehr, auseinander für größer.") {
    val v = com.multiapp.data.Store.prefs.views
    when (tab) {
        0 -> ShelfRows(com.multiapp.data.ShelfArea.MUSIC, "Das zuletzt gespielte Album mit Cover und Knopf zum Weiterhören")
        2 -> GridNumberRow(com.multiapp.data.GridArea.MUSIC)
        3 -> {
            Label("Künstler zeigen als")
            ChoiceRow(listOf("Liste", "Bilder"), if (v.artistPics) 1 else 0) { n -> setViews { copy(artistPics = n == 1) } }
            if (v.artistPics) GridNumberRow(com.multiapp.data.GridArea.ARTISTS) else RowSizeRow(com.multiapp.data.RowArea.MUSIC)
        }
        5 -> {
            Label("Playlists zeigen als")
            ChoiceRow(listOf("Liste", "Cover"), if (v.listCovers) 1 else 0) { n -> setViews { copy(listCovers = n == 1) } }
            if (v.listCovers) GridNumberRow(com.multiapp.data.GridArea.PLAYLISTS) else RowSizeRow(com.multiapp.data.RowArea.MUSIC)
        }
        else -> RowSizeRow(com.multiapp.data.RowArea.MUSIC)
    }
}

/** Selected titles (long-press, as in every list); shared by the start page and the album, artist and playlist pages. */
private object AudioSel {
    var paths by mutableStateOf(setOf<String>())
    /** the titles the open page shows, for „Alle auswählen“ (read only on tap) */
    var shown: List<AudioLib.Track> = emptyList()
    val on: Boolean get() = paths.isNotEmpty()
    fun toggle(p: String) { paths = if (p in paths) paths - p else paths + p }
    fun clear() { paths = emptySet() }
}

/** The selection bar on top: Favorit, Teilen, Alle auswählen, Papierkorb, ⋮ (as everywhere). */
@Composable
private fun AudioSelTop() {
    val ctx = LocalContext.current
    val files = AudioSel.paths.map { File(it) }
    val allFav = AudioSel.paths.all { it in AudioLib.user.fav }
    com.multiapp.ui.SelTopBar(files.size, onClose = { AudioSel.clear() },
        fav = allFav, favLook = musikFav(),
        favMixed = !allFav && AudioSel.paths.any { it in AudioLib.user.fav },
        onFav = { files.forEach { f -> if ((f.absolutePath in AudioLib.user.fav) == allFav) AudioLib.toggleFav(ctx, f) } },
        onShare = { com.multiapp.data.FileOps.share(ctx, files) },
        onSelectAll = { AudioSel.paths = AudioSel.shown.map { it.path }.toSet() },
        onRange = { AudioSel.paths = com.multiapp.ui.fillRange(AudioSel.shown.map { it.path }, AudioSel.paths) },
        onDelete = {
            AudioSel.clear()
            com.multiapp.ui.trashWithUndo(ctx, files) { kotlin.concurrent.thread { runCatching { AudioLib.scan(ctx) } } }
        },
        menu = { close ->
            com.multiapp.ui.MenuLine("Auswahl umkehren", Icons.Rounded.FlipToBack) { close(); AudioSel.paths = AudioSel.shown.map { it.path }.toSet() - AudioSel.paths }
        })
}

/** The bar below: Abspielen, Warteschlange, Playlist, Mehr (Als Nächstes, gehört, Zum Album, order in an own playlist). */
@Composable
private fun AudioSelBottom(actions: TrackActions, playlist: String? = null) {
    val ctx = LocalContext.current
    val sel = AudioSel.shown.filter { it.path in AudioSel.paths }.ifEmpty { AudioSel.paths.mapNotNull { AudioLib.track(File(it)) } }
    val files = sel.map { it.file }
    val one = sel.singleOrNull()
    val books = sel.filter { AudioLib.kind(it) != AudioLib.Kind.MUSIC }
    // Kopieren nach, Umbenennen, Details as in Galerie and Dokumente (picked 13A); the selection stays until they're done
    var copyTo by remember { mutableStateOf<List<File>?>(null) }
    var renaming by remember { mutableStateOf<File?>(null) }
    var details by remember { mutableStateOf<File?>(null) }
    var tagsFor by remember { mutableStateOf<List<File>?>(null) }
    fun rescan() { kotlin.concurrent.thread { runCatching { AudioLib.scan(ctx) } } }
    copyTo?.let { l -> MoveToSheet(l, false, onDismiss = { copyTo = null; AudioSel.clear() }) { rescan() } }
    renaming?.let { f -> RenameFileDialog(f, onDismiss = { renaming = null; AudioSel.clear() }) { rescan() } }
    details?.let { f -> PropertiesSheet(f) { details = null } }
    tagsFor?.let { l -> TagEditDialog(l) { tagsFor = null; AudioSel.clear() } }
    com.multiapp.ui.SelBar(listOfNotNull(
        com.multiapp.ui.SelAction(Icons.Rounded.PlayArrow, "Abspielen") { AudioSel.clear(); Music.playQueue(ctx, files, 0) },
        com.multiapp.ui.SelAction(Icons.AutoMirrored.Rounded.QueueMusic, "Warteschlange") { AudioSel.clear(); Music.enqueue(ctx, files); toast(ctx, "Zur Warteschlange hinzugefügt") },
        com.multiapp.ui.SelAction(Icons.AutoMirrored.Rounded.PlaylistAdd, "Playlist") { AudioSel.clear(); actions.onPlaylistMany(files) },
        com.multiapp.ui.SelAction(Icons.Rounded.SkipNext, "Als Nächstes abspielen") { AudioSel.clear(); Music.playNext(ctx, files); toast(ctx, "Wird als Nächstes gespielt") },
        if (books.isNotEmpty()) {
            val done = books.all { it.path in AudioLib.user.done }
            com.multiapp.ui.SelAction(Icons.Rounded.CheckCircle, if (done) "Als ungehört markieren" else "Als gehört markieren", key = "heard") { AudioSel.clear(); books.forEach { AudioLib.setDone(ctx, it, !done) } }
        } else null,
        if (one != null) actions.onAlbum?.let { go -> com.multiapp.ui.SelAction(Icons.Rounded.Album, "Zum Album") { AudioSel.clear(); go(one.file) } } else null,
        if (playlist != null && AudioLib.user.playlists.any { it.name == playlist }) com.multiapp.ui.SelAction(Icons.Rounded.RemoveCircleOutline, "Aus Playlist entfernen") {
            AudioSel.clear(); sel.forEach { AudioLib.removeFrom(ctx, playlist, it.path) }
        } else null,
        com.multiapp.ui.SelAction(Icons.Rounded.FileCopy, "Kopieren nach …", key = "copy") { copyTo = files },
        com.multiapp.ui.SelAction(Icons.Rounded.DriveFileRenameOutline, "Umbenennen", enabled = one != null, key = "rename") { renaming = one?.file },
        com.multiapp.ui.SelAction(Icons.Rounded.Info, "Details", enabled = one != null, key = "details") { details = one?.file },
        // picked features 22B: title, artist, album … written into the files, several at once
        com.multiapp.ui.SelAction(Icons.Rounded.Edit, "Infos bearbeiten", enabled = files.all { com.multiapp.data.TagEdit.canEdit(it) }, key = "tags") { tagsFor = files },
    ), title = one?.title ?: "${sel.size} Titel", kind = "audio")
}

// ------------------------------------------------------------------------------------------------ Start

@Composable
private fun StartTab(base: List<AudioLib.Track>, albums: List<AudioLib.Album>, onAlbum: (AudioLib.Album) -> Unit, onFolder: (File) -> Unit,
                     onPlay: (List<File>, Int) -> Unit) {
    val u = AudioLib.user
    val books = remember(base, u.folderKind, u.bookMode) { base.filter { !it.tone && AudioLib.kind(it) != AudioLib.Kind.MUSIC } }
    val cont = remember(books, u.pos, u.last) {
        books.filter { (u.pos[it.path] ?: 0L) > 0 && it.path !in u.done }.maxByOrNull { u.last[it.path] ?: 0L }
    }
    val recent = remember(albums, u.last) {
        albums.map { a -> a to (a.tracks.maxOfOrNull { u.last[it.path] ?: 0L } ?: 0L) }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
    }
    val newest = remember(albums) { albums.sortedByDescending { it.added } }
    val bookAlbums = remember(books) {
        books.groupBy { it.file.parentFile }.mapNotNull { (d, _) -> d?.let { AudioLib.folderAlbum(it, books) } }.sortedByDescending { a -> a.tracks.maxOfOrNull { u.last[it.path] ?: 0L } ?: 0L }
    }
    val cols = gridCols(com.multiapp.data.GridArea.MUSIC)
    val most = remember(albums, u.plays) {
        albums.map { a -> a to a.tracks.sumOf { u.plays[it.path] ?: 0 } }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
        cont?.let { t ->
            item("cont") {
                val folder = t.file.parentFile
                Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = .92f),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).clickable {
                        folder?.let { d -> val a = AudioLib.folderAlbum(d, base); onPlay(a.tracks.map { it.file }, a.tracks.indexOfFirst { it.path == t.path }.coerceAtLeast(0)) }
                    }) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        TrackArt(t.file, 64.dp, 8)
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text("Weiterhören", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                            Text(t.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val pos = u.pos[t.path] ?: 0L
                            Text("bei ${mmss(pos)} · noch ${minutesText((t.duration - pos).coerceAtLeast(0))}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            LinearProgressIndicator(progress = { AudioLib.progress(t) }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                        }
                        Icon(Icons.Rounded.PlayCircle, "Weiterhören", Modifier.size(42.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        val big = recent.firstOrNull()?.takeIf { shelfBig(com.multiapp.data.ShelfArea.MUSIC) }
        if (big != null) item("big") {
            // goes on with the title that played last
            val at = big.tracks.indices.maxByOrNull { u.last[big.tracks[it].path] ?: 0L } ?: 0
            BigNewest(big.title, listOf(big.artist, big.tracks.getOrNull(at)?.title.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "), null, "Weiterhören",
                onOpen = { onAlbum(big) }, onGo = { onPlay(big.tracks.map { it.file }, at) }) { AlbumArt(big, 120.dp) }
        }
        val others = if (big != null) recent.drop(1) else recent
        if (others.isNotEmpty()) item("recent") { AlbumShelf("Zuletzt gespielt", others, onAlbum) }
        if (bookAlbums.isNotEmpty()) item("books") {
            AlbumShelf("Hörbücher und Podcasts", bookAlbums, { a -> a.folder?.let(onFolder) ?: onAlbum(a) }, sub = { a ->
                val d = a.tracks.count { it.path in u.done }
                if (d == a.tracks.size) "Gehört" else "$d von ${a.tracks.size} gehört"
            })
        }
        if (newest.isNotEmpty()) item("new") { AlbumShelf("Neu hinzugefügt", newest, onAlbum) }
        if (most.isNotEmpty()) item("most") { AlbumShelf("Meistgespielt", most, onAlbum) }
        if (recent.isEmpty() && most.isEmpty()) item("all") {
            Text("Alle Alben", Modifier.padding(start = 18.dp, top = 10.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
        }
        if (recent.isEmpty() && most.isEmpty()) items(albums.chunked(cols), key = { "r:" + it.first().key }) { row ->
            Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { a -> AlbumCard(a, Modifier.weight(1f), onAlbum) }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun AlbumShelf(title: String, list: List<AudioLib.Album>, onAlbum: (AudioLib.Album) -> Unit, sub: ((AudioLib.Album) -> String)? = null) {
    val w = shelfWidth(com.multiapp.data.ShelfArea.MUSIC, 112)
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(title, Modifier.padding(start = 18.dp, top = 6.dp, bottom = 6.dp), style = MaterialTheme.typography.titleMedium)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(list.take(30), key = { it.key }) { a ->
                Column(Modifier.width(w).clip(rs(12)).clickable { onAlbum(a) }) {
                    AlbumArt(a, w)
                    Text(a.title, Modifier.padding(top = 5.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(sub?.invoke(a) ?: a.artist.ifBlank { "${a.tracks.size} Titel" }, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun AlbumCard(a: AudioLib.Album, modifier: Modifier, onAlbum: (AudioLib.Album) -> Unit) {
    BoxWithConstraints(modifier) {
        val w = this.maxWidth
        Column(Modifier.fillMaxWidth().clip(rs(12)).clickable { onAlbum(a) }) {
            AlbumArt(a, w)
            Text(a.title, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(a.artist, "${a.tracks.size} Titel").filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun AlbumGrid(albums: List<AudioLib.Album>, onAlbum: (AudioLib.Album) -> Unit) {
    PinchGrid(com.multiapp.data.GridArea.MUSIC) {
    LazyVerticalGrid(GridCells.Fixed(gridCols(com.multiapp.data.GridArea.MUSIC)), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 110.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        items(albums.size, key = { albums[it].key }) { i -> AlbumCard(albums[i], Modifier.fillMaxWidth(), onAlbum) }
    }
    }
}

// ------------------------------------------------------------------------------------------------ lists

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackRow(t: AudioLib.Track, actions: TrackActions, number: Int? = null, art: Boolean = true, onClick: () -> Unit,
                     extra: Any? = null) {
    val now = Music.current?.absolutePath == t.path
    val book = AudioLib.kind(t) != AudioLib.Kind.MUSIC
    val prog = if (book) AudioLib.progress(t) else 0f
    val selecting = AudioSel.on
    val sel = t.path in AudioSel.paths
    val look = rowLook(com.multiapp.data.RowArea.MUSIC)
    // no buttons on the row: long-press selects, the bars on top and below do the rest
    Row(Modifier.fillMaxWidth().combinedClickable(onClick = { if (selecting) AudioSel.toggle(t.path) else onClick() }, onLongClick = { AudioSel.toggle(t.path) })
        // TalkBack (picked look 16A): the whole row at once, the song actions in the actions menu
        .rowActions("Als Nächstes spielen" to { actions.onNext(t.file) }, "Zur Warteschlange" to { actions.onQueue(t.file) },
            "Zur Playlist …" to { actions.onPlaylist(t.file) })
        .fileSelected(sel)
        .padding(start = 16.dp, end = 16.dp, top = look.pad(8), bottom = look.pad(8)),
        verticalAlignment = Alignment.CenterVertically) {
        if (number != null) Text(if (number > 0) "$number" else "–", Modifier.width(28.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium)
        else if (art) TrackArt(t.file, look.icon(44), 8)
        Column(Modifier.weight(1f).padding(start = if (number != null) 4.dp else 14.dp)) {
            Text(t.title, maxLines = if (look.big) 2 else 1, overflow = TextOverflow.Ellipsis, style = look.title, color = if (now) MaterialTheme.colorScheme.primary else Color.Unspecified,
                fontWeight = if (now) FontWeight.Medium else FontWeight.Normal)
            val sub = when {
                book && t.path in AudioLib.user.done -> "Gehört"
                book && prog > 0f -> "weiter bei ${mmss(AudioLib.position(t))} von ${mmss(t.duration)}"
                number != null -> t.artist
                else -> listOf(t.artist, t.album).filter { it.isNotBlank() }.joinToString(" · ")
            }
            if (sub.isNotBlank() && !look.compact) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (book && prog > 0f && prog < 1f && !look.compact) LinearProgressIndicator(progress = { prog }, modifier = Modifier.fillMaxWidth(.7f).padding(top = 4.dp))
        }
        if (t.path in AudioLib.user.fav) musikFav().let { l -> Icon(l.on, "Favorit", Modifier.size(16.dp), tint = l.tint) }
        if (book && t.path in AudioLib.user.done) Icon(Icons.Rounded.CheckCircle, "Gehört", Modifier.padding(start = 6.dp).size(20.dp), tint = com.multiapp.ui.Status.GUT.fg())
        else if (t.duration > 0) Text(mmss(t.duration), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (selecting) com.multiapp.ui.SelCircle(sel, Modifier.padding(start = 10.dp))
    }
}

@Composable
private fun TrackList(list: List<AudioLib.Track>, actions: TrackActions, words: String? = null, onPlay: (Int) -> Unit) {
    AudioSel.shown = list
    if (list.isEmpty()) { com.multiapp.ui.EmptyState(androidx.compose.material.icons.Icons.Rounded.MusicNote, MaterialTheme.colorScheme.primary, "Nichts gefunden", "Hier ist noch nichts. Anderes Suchwort oder anderer Filter?", size = com.multiapp.ui.EmptySize.SEARCH,
        onSearchAll = com.multiapp.ui.searchAllFor(words)); return }
    PinchRows(com.multiapp.data.RowArea.MUSIC, Modifier.fillMaxSize()) { LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
        // picked look 15A: rows glide into place
        itemsIndexed(list, key = { _, t -> t.path }) { i, t -> Box(Modifier.listMove(this)) { TrackRow(t, actions, onClick = { onPlay(i) }) } }
    } }
}

@Composable
private fun ArtistList(base: List<AudioLib.Track>, onOpen: (String) -> Unit) {
    val artists = remember(base) {
        base.filter { !it.tone }.groupBy { it.artist.ifBlank { "Unbekannter Künstler" } }.map { (k, l) -> Triple(k, l.size, l.map { it.albumKey }.distinct().size) }
            .sortedBy { it.first.lowercase() }
    }
    if (com.multiapp.data.Store.prefs.views.artistPics) {
        // one title per album, to find a cover
        val firsts = remember(base) { base.filter { !it.tone }.groupBy { it.artist.ifBlank { "Unbekannter Künstler" } }.mapValues { (_, l) -> l.distinctBy { it.albumKey }.take(8) } }
        val area = com.multiapp.data.GridArea.ARTISTS
        PinchGrid(area, Modifier.fillMaxSize()) {
            LazyVerticalGrid(GridCells.Fixed(gridCols(area)), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 110.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                items(artists.size, key = { artists[it].first }) { i ->
                    val (name, n, _) = artists[i]
                    Column(Modifier.clip(rs(14)).clickable { onOpen(name) }.padding(bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        ArtistPic(name, firsts[name].orEmpty(), Modifier.fillMaxWidth().aspectRatio(1f))
                        Text(name, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("$n Titel", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        return
    }
    val look = rowLook(com.multiapp.data.RowArea.MUSIC)
    PinchRows(com.multiapp.data.RowArea.MUSIC, Modifier.fillMaxSize()) { LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
        items(artists, key = { it.first }) { (name, n, albums) ->
            MusicRow(look, name, "$albums ${if (albums == 1) "Album" else "Alben"} · $n Titel", "$n Titel", onClick = { onOpen(name) }) {
                Box(Modifier.size(look.icon(44)).clip(CircleShape).background(tileColor(name)), contentAlignment = Alignment.Center) {
                    Text(name.first().uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    } }
}

/** A round picture from the first of the artist's albums that has a cover; the letter stays without one. */
@Composable
private fun ArtistPic(name: String, albums: List<AudioLib.Track>, modifier: Modifier) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, name, albums, AudioLib.coverVersion) {
        value = withContext(Dispatchers.IO) { albums.firstNotNullOfOrNull { t -> runCatching { AudioLib.coverFor(ctx, t.albumKey, t.file, t.file.parentFile) }.getOrNull() } }
    }
    val b = bmp
    if (b != null) Image(b.asImageBitmap(), null, modifier.clip(CircleShape), contentScale = ContentScale.Crop)
    else Box(modifier.clip(CircleShape).background(tileColor(name)), contentAlignment = Alignment.Center) {
        Text(name.first().uppercase(), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineMedium)
    }
}

/** An artist, folder or playlist in a list; [short] stands at the end when the rows are Kompakt. */
@Composable
private fun MusicRow(look: RowLook, name: String, sub: String, short: String, onClick: () -> Unit, pic: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = look.min(72)).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = look.pad(8)), verticalAlignment = Alignment.CenterVertically) {
        pic()
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(name, maxLines = if (look.big) 2 else 1, overflow = TextOverflow.Ellipsis, style = look.title)
            if (!look.compact) Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (look.compact) RowEnd(short)
    }
}

@Composable
private fun FolderList(base: List<AudioLib.Track>, onOpen: (File) -> Unit) {
    val dirs = remember(base) { base.groupBy { it.file.parentFile }.mapNotNull { (d, l) -> d?.let { it to l } }.sortedBy { it.first.name.lowercase() } }
    val look = rowLook(com.multiapp.data.RowArea.MUSIC)
    PinchRows(com.multiapp.data.RowArea.MUSIC, Modifier.fillMaxSize()) { LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
        items(dirs, key = { it.first.absolutePath }) { (d, l) ->
            val k = AudioLib.kind(l.first())
            val count = "${l.size} ${if (l.first().tone) "Töne" else "Titel"}"
            MusicRow(look, d.name, "$count · ${minutesText(l.sumOf { it.duration })}" + if (k != AudioLib.Kind.MUSIC) " · ${k.label}" else "", count, onClick = { onOpen(d) }) {
                AudioArt("dir|${d.absolutePath}", d.name, l.first().file, d, look.icon(44), 10)
            }
        }
    } }
}

// ------------------------------------------------------------------------------------------------ album / folder page

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlbumPage(a: AudioLib.Album, onBack: () -> Unit, actions: TrackActions, onSaveList: (List<String>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var coverSheet by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf<List<Pair<File, File>>?>(null) }
    BackHandler(onBack = onBack)
    BackHandler(enabled = AudioSel.on) { AudioSel.clear() }
    val tracks = a.tracks
    val book = tracks.isNotEmpty() && tracks.all { AudioLib.kind(it) != AudioLib.Kind.MUSIC }
    val files = tracks.map { it.file }
    AudioSel.shown = tracks
    val resume = if (book) tracks.indexOfFirst { it.path !in AudioLib.user.done }.takeIf { it >= 0 } else null
    if (Music.fullOpen && Music.current != null) { Box(Modifier.fillMaxSize().appear(fromBelow = true, base = 300)) { FullPlayer() }; return }
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            if (AudioSel.on) AudioSelTop() else TopAppBar(colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") } },
                title = {},
                actions = {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("Cover ändern") }, leadingIcon = { Icon(Icons.Rounded.Image, null) }, onClick = { menu = false; coverSheet = true })
                            val plan = remember(a) { AudioLib.renamePlan(a) }
                            if (plan.isNotEmpty() && tracks.any { it.tagged }) DropdownMenuItem(text = { Text("Dateien nach Tags umbenennen …") }, leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) },
                                onClick = { menu = false; rename = plan })
                            DropdownMenuItem(text = { Text("Als Playlist speichern") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) }, onClick = { menu = false; onSaveList(files.map { it.absolutePath }) })
                            DropdownMenuItem(text = { Text("Alles zur Warteschlange") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) }, onClick = { menu = false; Music.enqueue(ctx, files) })
                            a.folder?.let { d ->
                                HorizontalDivider()
                                val cur = AudioLib.user.folderKind[d.absolutePath]
                                // one choice group: "Behandeln als", ✓ on the chosen kind (picked 3B; tap the chosen one again = automatisch)
                                Text("Behandeln als", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 2.dp))
                                listOf(Triple("music", "Musik", Icons.Rounded.MusicNote), Triple("book", "Hörbuch", Icons.Rounded.Headphones),
                                    Triple("podcast", "Podcast", Icons.Rounded.Podcasts)).forEach { (k, l, ic) ->
                                    DropdownMenuItem(text = { Text(l) }, leadingIcon = { Icon(ic, null) },
                                        trailingIcon = { com.multiapp.ui.MenuTick(cur == k) }, onClick = {
                                        menu = false; AudioLib.change(ctx) { u -> if (cur == k) u.copy(folderKind = u.folderKind - d.absolutePath) else u.copy(folderKind = u.folderKind + (d.absolutePath to k)) }
                                    })
                                }
                            }
                        }
                    }
                })
        },
        bottomBar = { if (AudioSel.on) AudioSelBottom(actions) else if (Music.current != null) Box(Modifier.navigationBarsPadding()) { MiniPlayer() } },
    ) { pad ->
        PinchRows(com.multiapp.data.RowArea.MUSIC, Modifier.padding(pad).fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 110.dp)) {
            item("head") {
                Row(Modifier.padding(horizontal = 18.dp, vertical = 6.dp), verticalAlignment = Alignment.Bottom) {
                    AlbumArt(a, 128.dp, 14)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(a.title, style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        if (a.artist.isNotBlank()) Text(a.artist, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${tracks.size} Titel · ${minutesText(a.duration)}" + if (book) " · ${tracks.count { it.path in AudioLib.user.done }} gehört" else "",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                com.multiapp.ui.WrapRow(Modifier.padding(horizontal = 18.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { Music.playQueue(ctx, files, resume ?: 0) }) {
                        Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(6.dp))
                        Text(if (resume != null && resume > 0 || (resume == 0 && AudioLib.position(tracks[0]) > 0)) "Weiterhören" else "Abspielen")
                    }
                    if (!book) OutlinedButton(onClick = { Music.playQueue(ctx, files, (files.indices).random(), shuffled = true) }) {
                        Icon(Icons.Rounded.Shuffle, null); Spacer(Modifier.width(6.dp)); Text("Zufällig")
                    }
                }
            }
            itemsIndexed(tracks, key = { _, t -> t.path }) { i, t ->
                TrackRow(t, actions.let { TrackActions(it.onNext, it.onQueue, it.onPlaylist, null, it.onPlaylistMany) }, number = t.track.takeIf { !book } ?: (i + 1), onClick = { Music.playQueue(ctx, files, i) })
            }
        }
        }
    }
    if (coverSheet) CoverSheet(a) { coverSheet = false }
    rename?.let { plan ->
        AlertDialog(onDismissRequest = { rename = null },
            title = { Text("Dateien nach Tags umbenennen?") },
            text = {
                Column {
                    Text("${anz(plan.size, "Datei")} bekommen Namen aus ihren Tags. Andere Apps sehen die neuen Namen.")
                    plan.take(4).forEach { (o, n) -> Text("„${o.name}“ → „${n.name}“", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall) }
                    if (plan.size > 4) Text("und ${plan.size - 4} weitere", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    rename = null
                    scope.launch {
                        val n = withContext(Dispatchers.IO) { AudioLib.rename(ctx, plan) }
                        toast(ctx, "${anz(n, "Datei")} umbenannt")
                    }
                }) { Text("Umbenennen") }
            },
            dismissButton = { TextButton(onClick = { rename = null }) { Text("Abbrechen") } })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArtistPage(name: String, base: List<AudioLib.Track>, onBack: () -> Unit, onAlbum: (AudioLib.Album) -> Unit, actions: TrackActions) {
    val ctx = LocalContext.current
    BackHandler(onBack = onBack)
    BackHandler(enabled = AudioSel.on) { AudioSel.clear() }
    if (Music.fullOpen && Music.current != null) { Box(Modifier.fillMaxSize().appear(fromBelow = true, base = 300)) { FullPlayer() }; return }
    val tracks = remember(base, name) { base.filter { !it.tone && it.artist.ifBlank { "Unbekannter Künstler" } == name }.sortedBy { it.title.lowercase() } }
    val albums = remember(tracks) { AudioLib.albums(tracks) }
    AudioSel.shown = tracks
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            if (AudioSel.on) AudioSelTop() else TopAppBar(colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") } },
                title = { com.multiapp.ui.TitleText(name) },
                actions = {
                    IconButton(onClick = { Music.playQueue(ctx, tracks.map { it.file }, 0, shuffled = true) }) { Icon(Icons.Rounded.Shuffle, "Zufällig abspielen") }
                })
        },
        bottomBar = { if (AudioSel.on) AudioSelBottom(actions) else if (Music.current != null) Box(Modifier.navigationBarsPadding()) { MiniPlayer() } },
    ) { pad ->
        PinchRows(com.multiapp.data.RowArea.MUSIC, Modifier.padding(pad).fillMaxSize()) { LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 110.dp)) {
            item("albums") { AlbumShelf("Alben", albums, onAlbum) }
            item("t") { Text("Titel", Modifier.padding(start = 18.dp, top = 8.dp), style = MaterialTheme.typography.titleMedium) }
            itemsIndexed(tracks, key = { _, t -> t.path }) { i, t -> TrackRow(t, actions, onClick = { Music.playQueue(ctx, tracks.map { it.file }, i) }) }
        } }
    }
}

// ------------------------------------------------------------------------------------------------ playlists

private const val FAV = "Favoriten"

/** Musik's favourite mark, the same in rows, player, selection bar, Favoriten playlist and hint (picked 10 A+B). */
private fun musikFav() = if (AudioLib.user.favHeart) com.multiapp.ui.FavLook.HEART else com.multiapp.ui.FavLook.STAR

/** Musik ⋮ › Favoriten-Symbol: Stern (default, like the rest of the app) or Herz. */
@Composable
private fun FavSymbolSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    com.multiapp.ui.ChoiceSheet("Favoriten-Symbol", listOf(
        com.multiapp.ui.Choice(false, "Stern", Icons.Rounded.Star, sub = "Wie in Aufgaben, Notizen und Dateien"),
        com.multiapp.ui.Choice(true, "Herz", Icons.Rounded.Favorite, sub = "Nur in Musik"),
    ), AudioLib.user.favHeart, onDismiss) { h -> AudioLib.change(ctx) { it.copy(favHeart = h) } }
}
private const val AUTO_NEW = "Zuletzt hinzugefügt"
private const val AUTO_MOST = "Meistgespielt"
private const val AUTO_OLD = "Lange nicht gehört"

private fun playlistTracks(name: String, base: List<AudioLib.Track>): List<AudioLib.Track> {
    val u = AudioLib.user
    val music = base.filter { !it.tone }
    val now = System.currentTimeMillis()
    return when (name) {
        AUTO_NEW -> music.filter { now - it.added < 30L * 86_400_000 }.sortedByDescending { it.added }
        AUTO_MOST -> music.filter { (u.plays[it.path] ?: 0) > 0 }.sortedByDescending { u.plays[it.path] ?: 0 }.take(50)
        AUTO_OLD -> music.filter { (u.last[it.path] ?: 0L) in 1 until now - 60L * 86_400_000 }.sortedBy { u.last[it.path] ?: 0L }.take(100)
        FAV -> music.filter { it.path in u.fav }
        else -> {
            val by = base.associateBy { it.path }
            u.playlists.firstOrNull { it.name == name }?.paths?.mapNotNull { p -> by[p] ?: File(p).takeIf { it.isFile }?.let { AudioLib.trackOrGuess(it) } } ?: emptyList()
        }
    }
}

@Composable
private fun PlaylistsTab(base: List<AudioLib.Track>, onOpen: (String) -> Unit, onNew: () -> Unit, onImport: () -> Unit) {
    val u = AudioLib.user
    val look = rowLook(com.multiapp.data.RowArea.MUSIC)
    if (com.multiapp.data.Store.prefs.views.listCovers) { PlaylistCovers(base, onOpen, onNew, onImport); return }
    PinchRows(com.multiapp.data.RowArea.MUSIC, Modifier.fillMaxSize()) { LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
        item { Text("Automatisch", Modifier.padding(start = 18.dp, top = 10.dp, bottom = 2.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) }
        listOf(Triple(AUTO_NEW, Icons.Rounded.NewReleases, Color(0xFF3755C3)), Triple(AUTO_MOST, Icons.AutoMirrored.Rounded.TrendingUp, Color(0xFFD9622B)),
            Triple(AUTO_OLD, Icons.Rounded.History, Color(0xFF5F6368))).forEach { (n, ic, c) ->
            item(n) { PlRow(look, n, ic, c, "${playlistTracks(n, base).size} Titel") { onOpen(n) } }
        }
        item { Text("Eigene", Modifier.padding(start = 18.dp, top = 14.dp, bottom = 2.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) }
        item(FAV) { musikFav().let { l -> PlRow(look, FAV, l.on, if (u.favHeart) Color(0xFFC2185B) else Color(0xFFC69214), "${u.fav.size} Titel") { onOpen(FAV) } } }
        items(u.playlists, key = { "pl:" + it.name }) { p -> PlRow(look, p.name, Icons.AutoMirrored.Rounded.QueueMusic, Color(0xFF5E3FC4), "${p.paths.size} Titel") { onOpen(p.name) } }
        item {
            com.multiapp.ui.ButtonRow(listOf(
                com.multiapp.ui.Act("Neue Playlist", Icons.Rounded.Add, com.multiapp.ui.BtnLook.OUTLINED, onClick = onNew),
                com.multiapp.ui.Act("Importieren", Icons.Rounded.FileOpen, com.multiapp.ui.BtnLook.OUTLINED, onClick = onImport)), Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
        }
    } }
}

@Composable
private fun PlRow(look: RowLook, name: String, icon: ImageVector, color: Color, sub: String, onClick: () -> Unit) = MusicRow(look, name, sub, sub, onClick) {
    Box(Modifier.size(look.icon(52)).clip(rs(12)).background(color), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(look.icon(24)), tint = Color.White)
    }
}

/** Playlists as covers made of four of their albums. */
@Composable
private fun PlaylistCovers(base: List<AudioLib.Track>, onOpen: (String) -> Unit, onNew: () -> Unit, onImport: () -> Unit) {
    val u = AudioLib.user
    val area = com.multiapp.data.GridArea.PLAYLISTS
    val fav = musikFav()
    // name, symbol and colour as in the list; the colour shows while a playlist is empty
    val all = listOf(Triple(AUTO_NEW, Icons.Rounded.NewReleases, Color(0xFF3755C3)), Triple(AUTO_MOST, Icons.AutoMirrored.Rounded.TrendingUp, Color(0xFFD9622B)),
        Triple(AUTO_OLD, Icons.Rounded.History, Color(0xFF5F6368)), Triple(FAV, fav.on, if (u.favHeart) Color(0xFFC2185B) else Color(0xFFC69214))) +
        u.playlists.map { Triple(it.name, Icons.AutoMirrored.Rounded.QueueMusic, Color(0xFF5E3FC4)) }
    PinchGrid(area, Modifier.fillMaxSize()) {
        LazyVerticalGrid(GridCells.Fixed(gridCols(area)), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 110.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(all.size, key = { "$it:" + all[it].first }) { i ->
                val (name, icon, color) = all[i]
                val tracks = remember(name, base, u) { playlistTracks(name, base) }
                Column(Modifier.clip(rs(14)).clickable { onOpen(name) }.padding(bottom = 4.dp)) {
                    val albums = remember(tracks) { tracks.distinctBy { it.albumKey }.take(4) }
                    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f).clip(rs(14)).background(color), contentAlignment = Alignment.Center) {
                        val w = this.maxWidth
                        when {
                            albums.size == 4 -> Column {
                                albums.chunked(2).forEach { r -> Row { r.forEach { t -> TrackArt(t.file, w / 2, 0) } } }
                            }
                            albums.isNotEmpty() -> TrackArt(albums[0].file, w, 0)
                            else -> Icon(icon, null, Modifier.size(44.dp), tint = Color.White)
                        }
                    }
                    Text(name, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${tracks.size} Titel", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item(key = "new", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                com.multiapp.ui.ButtonRow(listOf(
                    com.multiapp.ui.Act("Neue Playlist", Icons.Rounded.Add, com.multiapp.ui.BtnLook.OUTLINED, onClick = onNew),
                    com.multiapp.ui.Act("Importieren", Icons.Rounded.FileOpen, com.multiapp.ui.BtnLook.OUTLINED, onClick = onImport)))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaylistPage(name: String, base: List<AudioLib.Track>, onBack: () -> Unit, actions: TrackActions) {
    val ctx = LocalContext.current
    BackHandler(onBack = onBack)
    BackHandler(enabled = AudioSel.on) { AudioSel.clear() }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    if (Music.fullOpen && Music.current != null) { Box(Modifier.fillMaxSize().appear(fromBelow = true, base = 300)) { FullPlayer() }; return }
    val own = AudioLib.user.playlists.any { it.name == name }
    val tracks = playlistTracks(name, base)
    val files = tracks.map { it.file }
    AudioSel.shown = tracks
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            if (AudioSel.on) AudioSelTop() else TopAppBar(colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") } },
                title = { Column { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("${tracks.size} Titel · ${minutesText(tracks.sumOf { it.duration })}", style = MaterialTheme.typography.bodySmall) } },
                actions = {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("Als .m3u exportieren") }, leadingIcon = { Icon(Icons.Rounded.IosShare, null) }, onClick = {
                                menu = false
                                runCatching { AudioLib.writeM3u(name, files.map { it.absolutePath }) }
                                    .onSuccess { toast(ctx, "Gespeichert: Music/Playlists/${it.name}") }.onFailure { toast(ctx, "Export fehlgeschlagen") }
                            })
                            if (own) {
                                DropdownMenuItem(text = { Text("Umbenennen") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { menu = false; renaming = true })
                                DropdownMenuItem(text = { Text("Playlist löschen") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menu = false; deleting = true })
                            }
                        }
                    }
                })
        },
        bottomBar = { if (AudioSel.on) AudioSelBottom(actions, name) else if (Music.current != null) Box(Modifier.navigationBarsPadding()) { MiniPlayer() } },
    ) { pad ->
        val listState = rememberLazyListState()
        val drag = com.multiapp.ui.rememberLazyDrag(listState, 1, tracks.size) { a, b -> AudioLib.movePl(ctx, name, tracks[a].path, tracks[b].path) }
        PinchRows(com.multiapp.data.RowArea.MUSIC, Modifier.padding(pad).fillMaxSize()) { LazyColumn(Modifier.fillMaxSize().lazyDrag(drag), state = listState, contentPadding = PaddingValues(bottom = 110.dp)) {
            item {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { Music.playQueue(ctx, files, 0) }, enabled = files.isNotEmpty()) { Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Abspielen") }
                    OutlinedButton(onClick = { Music.playQueue(ctx, files, files.indices.random(), shuffled = true) }, enabled = files.isNotEmpty()) {
                        Icon(Icons.Rounded.Shuffle, null); Spacer(Modifier.width(6.dp)); Text("Zufällig")
                    }
                }
            }
            if (tracks.isEmpty()) item { Text(if (name == FAV) "Titel lange drücken › ${musikFav().word} oben." else "Noch keine Titel. Titel lange drücken › „Playlist“ unten.",
                Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            itemsIndexed(drag.view(tracks), key = { i, t -> "$i:${t.path}" }) { i, t ->
                // ⠿ at the right end of an own playlist; while selecting, the circles stand there
                if (own && !AudioSel.on) Row(Modifier.fillMaxWidth().background(drag.rowColor(i)), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { TrackRow(t, actions, onClick = { Music.playQueue(ctx, files, i) }) }
                    com.multiapp.ui.LazyHandle(drag, i, Modifier.padding(end = 4.dp))
                } else TrackRow(t, actions, onClick = { Music.playQueue(ctx, files, i) })
            }
        } }
    }
    if (renaming) NameDialog("Playlist umbenennen", name) { n -> renaming = false; if (!n.isNullOrBlank() && n != name) { AudioLib.renamePlaylist(ctx, name, n); onBack() } }
    if (deleting) com.multiapp.ui.ConfirmDialog("Playlist löschen?", "„$name“ wird gelöscht. Die Musikdateien bleiben, wo sie sind.", onDismiss = { deleting = false }) {
        deleting = false; AudioLib.removePlaylist(ctx, name); onBack()
    }
}

@Composable
private fun AddToPlaylistDialog(paths: List<String>, onDismiss: () -> Unit, onNew: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Zu einer Playlist") },
        text = {
            Column {
                ListItem(headlineContent = { Text("Neue Playlist …") }, leadingContent = { Icon(Icons.Rounded.Add, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent), modifier = Modifier.clickable(onClick = onNew))
                AudioLib.user.playlists.forEach { p ->
                    ListItem(headlineContent = { Text(p.name) }, supportingContent = { Text("${p.paths.size} Titel") },
                        leadingContent = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { AudioLib.addTo(ctx, p.name, paths); toast(ctx, "Zu „${p.name}“ hinzugefügt"); onDismiss() })
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
}

/** Lists .m3u/.m3u8/.pls files found on the phone; the chosen one becomes an own playlist. */
@Composable
private fun ImportM3uDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val found by produceState<List<File>?>(null) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                @Suppress("DEPRECATION") val data = android.provider.MediaStore.Files.FileColumns.DATA
                val out = mutableListOf<File>()
                ctx.contentResolver.query(android.provider.MediaStore.Files.getContentUri("external"), arrayOf(data),
                    "$data LIKE ? OR $data LIKE ? OR $data LIKE ?", arrayOf("%.m3u", "%.m3u8", "%.pls"), null)?.use { c ->
                    while (c.moveToNext()) c.getString(0)?.let { File(it) }?.takeIf { it.isFile }?.let { out += it }
                }
                out.sortedBy { it.name.lowercase() }
            }.getOrDefault(emptyList())
        }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Playlist importieren") },
        text = {
            val l = found
            when {
                l == null -> Text("Suche Playlists …")
                l.isEmpty() -> Text("Keine .m3u-, .m3u8- oder .pls-Dateien auf dem Handy gefunden.")
                else -> LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(l, key = { it.absolutePath }) { f ->
                        ListItem(headlineContent = { Text(f.nameWithoutExtension) }, supportingContent = { Text(f.parentFile?.name ?: "") },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable {
                                val paths = AudioLib.readM3u(f)
                                if (paths.isEmpty()) toast(ctx, "Keine der Dateien aus der Playlist ist auf dem Handy")
                                else { AudioLib.addPlaylist(ctx, f.nameWithoutExtension, paths); toast(ctx, "„${f.nameWithoutExtension}“: ${paths.size} Titel übernommen") }
                                onDismiss()
                            })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Schließen") } })
}

// ------------------------------------------------------------------------------------------------ settings and covers

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookModeDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val u = AudioLib.user
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Hörbücher und Podcasts") },
        text = {
            Column {
                Text("Bei Hörbüchern und Podcasts merkt sich die App die Stelle, zeigt Fortschritt und Häkchen und bietet −30 s / +30 s.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                listOf(
                    "Automatisch" to "Ordner wie Hörbücher, Audiobooks oder Podcasts, .m4b-Dateien und lange Dateien",
                    "Jede lange Datei" to "Alles ab der Länge unten",
                    "Nur von Hand" to "Ordner selbst markieren: Ordner öffnen › ⋮ › Als Hörbuch behandeln",
                ).forEachIndexed { i, (t, s) ->
                    Row(Modifier.fillMaxWidth().clip(rs(10)).clickable { AudioLib.change(ctx) { it.copy(bookMode = i) } }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(u.bookMode == i, null)
                        Column(Modifier.padding(start = 8.dp)) { Text(t); Text(s, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                Text("Lang heißt ab", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(10, 20, 30, 45, 60).forEach { m -> FilterChip(u.longMin == m, { AudioLib.change(ctx) { it.copy(longMin = m) } }, label = { Text("$m Min.") }) }
                }
                Text("Ein Ordner, den du von Hand markierst, gilt immer.", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CoverSheet(a: AudioLib.Album, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val pick = rememberMediaPicker(Pickers.Kind.IMAGES, 1) { l ->
        val uri = l.firstOrNull()
        if (uri != null) AudioLib.copyCover(ctx, a.key, uri)?.let { AudioLib.setCover(ctx, a.key, it); onDismiss() } ?: toast(ctx, "Bild konnte nicht übernommen werden")
    }
    val doc = rememberFilePicker("Bild wählen", listOf("image/*"), multiple = false) { l ->
        val uri = l.firstOrNull()
        if (uri != null) AudioLib.copyCover(ctx, a.key, uri)?.let { AudioLib.setCover(ctx, a.key, it); onDismiss() } ?: toast(ctx, "Bild konnte nicht übernommen werden")
    }
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AlbumArt(a, 56.dp, 8)
                Column(Modifier.padding(start = 14.dp)) { Text(a.title, style = MaterialTheme.typography.titleMedium); Text("Cover ändern", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            ListItem(headlineContent = { Text("Bild aus der Galerie wählen") }, leadingContent = { Icon(Icons.Rounded.PhotoLibrary, null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent), modifier = Modifier.clickable { pick() })
            ListItem(headlineContent = { Text("Bild aus Dateien wählen") }, leadingContent = { Icon(Icons.Rounded.FolderOpen, null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent), modifier = Modifier.clickable { doc() })
            Text("Farbe", Modifier.padding(top = 8.dp, bottom = 6.dp), style = MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TILE.forEachIndexed { i, c ->
                    Box(Modifier.size(28.dp).clip(CircleShape).background(c).clickable { AudioLib.setCover(ctx, a.key, "c:$i") }, contentAlignment = Alignment.Center) {
                        if (AudioLib.user.covers[a.key] == "c:$i") Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = Color.White)
                    }
                }
            }
            ListItem(headlineContent = { Text("Zurück auf automatisch") }, leadingContent = { Icon(Icons.Rounded.RestartAlt, null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent), modifier = Modifier.clickable { AudioLib.setCover(ctx, a.key, null); onDismiss() })
        }
    }
}

// ------------------------------------------------------------------------------------------------ players

/** Small player at the bottom: cover, title, artist, prev/play/next and a thin progress line. Tap opens the big player. */
@Composable
fun MiniPlayer() {
    val f = Music.current ?: return
    var pos by remember { mutableStateOf(0 to 0) }
    // progress only while playing and visible (shared ticker, picked 7A)
    val tick = com.multiapp.ui.rememberTicker(500, Music.playing)
    LaunchedEffect(f, Music.playing, tick) { pos = Music.position() }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = rs(16), tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).clickable { Music.fullOpen = true }) {
        Column {
            Row(Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TrackArt(f, 44.dp, 8)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(Music.titleOf(f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                    Text(Music.artistOf(f).ifBlank { "${Music.index + 1} von ${Music.queue.size}" }, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { Music.prev() }) { Icon(Icons.Rounded.SkipPrevious, "Zurück") }
                IconButton(onClick = { Music.toggle() }) {
                    Icon(if (Music.playing) Icons.Rounded.PauseCircle else Icons.Rounded.PlayCircle, if (Music.playing) "Pause" else "Abspielen",
                        Modifier.size(38.dp), tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = { Music.next() }) { Icon(Icons.Rounded.SkipNext, "Weiter") }
            }
            if (pos.second > 0) LinearProgressIndicator(progress = { pos.first.toFloat() / pos.second }, modifier = Modifier.fillMaxWidth().height(3.dp))
        }
    }
}

/** The big player: cover, seek bar, shuffle/repeat, favourite, and Schlaf-Timer, Tempo, Klang and Warteschlange. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullPlayer() {
    val ctx = LocalContext.current
    val f = Music.current ?: run { Music.fullOpen = false; return }
    BackHandler { Music.fullOpen = false }
    var pos by remember { mutableStateOf(0 to 0) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    val tick = com.multiapp.ui.rememberTicker(400, Music.playing)
    LaunchedEffect(f, Music.playing, tick) { pos = Music.position() }
    var sleepDlg by remember { mutableStateOf(false) }
    var speedDlg by remember { mutableStateOf(false) }
    var eqDlg by remember { mutableStateOf(false) }
    var queueSheet by remember { mutableStateOf(false) }
    // lyrics in place of the cover (features 22A), „Infos bearbeiten“ (22B)
    var lyricsOn by remember { mutableStateOf(false) }
    var editTags by remember { mutableStateOf(false) }
    val t = AudioLib.trackOrGuess(f)
    val book = AudioLib.isBook(f)
    // audiobooks (features 9A): chapters from the file, bookmarks with a note
    val chapters by produceState(emptyList<com.multiapp.data.formats.Chapters.Chapter>(), f, book) {
        value = if (book) withContext(Dispatchers.IO) { runCatching { Music.chapters(f) }.getOrDefault(emptyList()) } else emptyList()
    }
    var chapterSheet by remember { mutableStateOf(false) }
    var markDlg by remember { mutableStateOf<Long?>(null) }
    var marksSheet by remember { mutableStateOf(false) }
    val c = tileColor(t.albumKey)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(c.copy(alpha = .75f), MaterialTheme.colorScheme.surface)))
        .background(MaterialTheme.colorScheme.surface.copy(alpha = .35f))) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { Music.fullOpen = false }) { Icon(Icons.Rounded.KeyboardArrowDown, "Zuklappen", Modifier.size(30.dp)) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (book) "Hörbuch" else "Aus Album", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(t.album, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (com.multiapp.data.TagEdit.canEdit(f)) IconButton(onClick = { editTags = true }) { Icon(Icons.Rounded.Edit, "Infos bearbeiten") }
                IconButton(onClick = { Music.stop() }) { Icon(Icons.Rounded.Close, "Stopp") }
            }
            if (lyricsOn) LyricsView(f, pos.first.toLong(), Modifier.weight(1f).fillMaxWidth())
            else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val s = minOf(this.maxWidth, this.maxHeight)
                TrackArt(f, s, 20)
            }
            Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (t.artist.isNotBlank()) Text(t.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                val fav = t.path in AudioLib.user.fav
                IconButton(onClick = { AudioLib.toggleFav(ctx, f) }) {
                    val l = musikFav()
                    Icon(if (fav) l.on else l.off, if (fav) "Kein Favorit mehr" else "Favorit",
                        tint = if (fav) l.tint else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val dur = pos.second.coerceAtLeast(1)
            // with chapters the bar is the current chapter (features 9A): start and end of the chapter, not of the file
            val ci = chapterAt(chapters, pos.first.toLong())
            val from = if (ci >= 0) chapters[ci].startMs.toFloat().coerceAtMost(dur.toFloat()) else 0f
            val to = if (ci >= 0) (chapters.getOrNull(ci + 1)?.startMs?.toFloat() ?: dur.toFloat()).coerceIn(from + 1f, maxOf(from + 1f, dur.toFloat())) else dur.toFloat()
            if (ci >= 0) Text("Kapitel ${ci + 1} von ${chapters.size} · ${chapters[ci].title}", Modifier.fillMaxWidth().padding(top = 10.dp).clickable { chapterSheet = true },
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Slider((dragging ?: pos.first.toFloat()).coerceIn(from, to), { dragging = it }, valueRange = from..to,
                onValueChangeFinished = { dragging?.let { Music.seek(it.toInt()) }; dragging = null }, modifier = Modifier.padding(top = if (ci >= 0) 0.dp else 8.dp))
            Row {
                Text(mmss(((dragging ?: pos.first.toFloat()) - from).toLong().coerceAtLeast(0)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text("−" + mmss((to - (dragging ?: pos.first.toFloat())).toLong().coerceAtLeast(0)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (book) IconButton(onClick = { Music.seekBy(-30_000) }) { Icon(Icons.Rounded.Replay30, "30 Sekunden zurück", Modifier.size(30.dp)) }
                else IconButton(onClick = { Music.toggleShuffle() }) {
                    Icon(Icons.Rounded.Shuffle, if (Music.shuffle) "Zufall aus" else "Zufall an", tint = if (Music.shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = {
                    // with chapters: back to the start of this chapter, or (in its first seconds) to the one before
                    val ci = chapterAt(chapters, pos.first.toLong())
                    if (ci >= 0) Music.seek((if (pos.first - chapters[ci].startMs > 3000 || ci == 0) chapters[ci].startMs else chapters[ci - 1].startMs).toInt())
                    else Music.prev()
                }, Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipPrevious, if (chapters.isNotEmpty()) "Kapitel zurück" else "Zurück", Modifier.size(40.dp)) }
                FilledIconButton(onClick = { Music.toggle() }, Modifier.size(76.dp)) {
                    Icon(if (Music.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (Music.playing) "Pause" else "Abspielen", Modifier.size(40.dp))
                }
                IconButton(onClick = {
                    val ci = chapterAt(chapters, pos.first.toLong())
                    val nx = if (ci >= 0) chapters.getOrNull(ci + 1) else null
                    if (nx != null) Music.seek(nx.startMs.toInt()) else Music.next()
                }, Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipNext, if (chapters.isNotEmpty()) "Nächstes Kapitel" else "Weiter", Modifier.size(40.dp)) }
                if (book) IconButton(onClick = { Music.seekBy(30_000) }) { Icon(Icons.Rounded.Forward30, "30 Sekunden vor", Modifier.size(30.dp)) }
                else IconButton(onClick = { Music.cycleRepeat() }) {
                    Icon(if (Music.repeat == 2) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, when (Music.repeat) { 0 -> "Wiederholen aus"; 1 -> "Alle wiederholen"; else -> "Titel wiederholen" },
                        tint = if (Music.repeat > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (book) Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                if (chapters.isNotEmpty()) PlayerExtra(Icons.AutoMirrored.Rounded.List, "Kapitel", false) { chapterSheet = true }
                PlayerExtra(Icons.Rounded.BookmarkAdd, "Lesezeichen", false) { markDlg = Music.position().first.toLong() }
                val n = AudioLib.user.marks[f.absolutePath]?.size ?: 0
                PlayerExtra(Icons.Rounded.Bookmarks, if (n > 0) "Meine Stellen ($n)" else "Meine Stellen", false) { marksSheet = true }
            }
            Surface(shape = rs(16), color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = .7f), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    val sleepLabel = when { Music.sleepAt == -1L -> "Titelende"; Music.sleepAt > 0 -> "${((Music.sleepAt - System.currentTimeMillis()) / 60000 + 1).coerceAtLeast(1)} Min."; else -> "Schlaf-Timer" }
                    PlayerExtra(Icons.Rounded.Bedtime, sleepLabel, Music.sleepAt != 0L) { sleepDlg = true }
                    PlayerExtra(Icons.Rounded.Speed, com.multiapp.data.Tr.num("%.2f×".format(Music.speed).replace(".", ",").replace(",00×", ",0×")), Music.speed != 1f) { speedDlg = true }
                    PlayerExtra(Icons.Rounded.Equalizer, "Klang", com.multiapp.data.SoundFx.on) { eqDlg = true }
                    if (!book) PlayerExtra(Icons.Rounded.Subtitles, "Liedtext", lyricsOn) { lyricsOn = !lyricsOn }
                    PlayerExtra(Icons.AutoMirrored.Rounded.QueueMusic, "Warteschlange", false) { queueSheet = true }
                }
            }
        }
    }
    if (sleepDlg) ChoiceDialog("Schlaf-Timer", listOf("Aus", "15 Minuten", "30 Minuten", "45 Minuten", "60 Minuten", "Am Ende des Titels"),
        when { Music.sleepAt == 0L -> 0; Music.sleepAt == -1L -> 5; else -> -1 }, onDismiss = { sleepDlg = false }) { i ->
        Music.sleep(when (i) { 0 -> 0; 5 -> -1; else -> i * 15 }); sleepDlg = false
    }
    if (speedDlg) {
        val speeds = listOf(0.5f, 0.75f, 0.9f, 1f, 1.1f, 1.25f, 1.5f, 1.75f, 2f)
        ChoiceDialog("Tempo" + if (book) " (Hörbücher)" else "", speeds.map { com.multiapp.data.Tr.num("%.2f×".format(it).replace(".", ",")) }, speeds.indexOf(Music.speed),
            onDismiss = { speedDlg = false }) { i -> Music.changeSpeed(speeds[i]); speedDlg = false }
    }
    if (eqDlg) SoundSheet { eqDlg = false }
    if (queueSheet) QueueSheet { queueSheet = false }
    if (chapterSheet) ChapterSheet(chapters, chapterAt(chapters, pos.first.toLong())) { chapterSheet = false }
    markDlg?.let { at -> MarkDialog(f, at, chapters) { markDlg = null } }
    if (marksSheet) MarksSheet(f, chapters) { marksSheet = false }
    if (editTags) TagEditDialog(listOf(f)) { editTags = false }
}

/** Index of the chapter that [ms] is in (-1 without chapters). */
private fun chapterAt(l: List<com.multiapp.data.formats.Chapters.Chapter>, ms: Long): Int =
    if (l.isEmpty()) -1 else l.indexOfLast { it.startMs <= ms }.coerceAtLeast(0)

/** „Kapitel“: the audiobook's chapters with their start; tap jumps there (features 9A). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChapterSheet(chapters: List<com.multiapp.data.formats.Chapters.Chapter>, now: Int, onDismiss: () -> Unit) {
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss) {
        Text("Kapitel · ${chapters.size}", Modifier.padding(horizontal = 20.dp, vertical = 4.dp), style = MaterialTheme.typography.titleMedium)
        val state = androidx.compose.foundation.lazy.rememberLazyListState((now - 2).coerceAtLeast(0))
        LazyColumn(Modifier.heightIn(max = 520.dp), state = state, contentPadding = PaddingValues(bottom = 24.dp)) {
            itemsIndexed(chapters) { i, c ->
                ListItem(headlineContent = { Text(c.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = if (i == now) FontWeight.Medium else FontWeight.Normal) },
                    leadingContent = { Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    trailingContent = { Text(mmss(c.startMs), style = MaterialTheme.typography.labelMedium) },
                    colors = ListItemDefaults.colors(containerColor = if (i == now) MaterialTheme.colorScheme.primaryContainer.copy(alpha = .5f) else Color.Transparent),
                    modifier = Modifier.clickable { Music.seek(c.startMs.toInt()); onDismiss() })
            }
        }
    }
}

/** „Lesezeichen setzen“: the place (taken when tapped) and an own note. */
@Composable
private fun MarkDialog(f: File, at: Long, chapters: List<com.multiapp.data.formats.Chapters.Chapter>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var note by remember { mutableStateOf("") }
    val ci = chapterAt(chapters, at)
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text("Lesezeichen setzen") },
        text = {
            Column {
                Text((if (ci >= 0) "Kapitel ${ci + 1} · " else "") + "bei ${mmss(at)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth().padding(top = 10.dp), label = { Text("Notiz (freiwillig)") }, maxLines = 4)
            }
        },
        confirmButton = { TextButton(onClick = { AudioLib.addMark(ctx, f, at, note); toast(ctx, "Lesezeichen gesetzt"); onDismiss() }) { Text("Setzen") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
}

/** „Meine Stellen“: the bookmarks of this audiobook; tap jumps, the bin deletes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MarksSheet(f: File, chapters: List<com.multiapp.data.formats.Chapters.Chapter>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val marks = AudioLib.user.marks[f.absolutePath].orEmpty().sortedBy { it.pos }
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss) {
        Text("Meine Stellen", Modifier.padding(horizontal = 20.dp, vertical = 4.dp), style = MaterialTheme.typography.titleMedium)
        if (marks.isEmpty()) Text("Noch keine Lesezeichen. Tippe im Player auf „Lesezeichen“, um die Stelle mit einer Notiz zu merken.",
            Modifier.padding(horizontal = 20.dp, vertical = 12.dp).padding(bottom = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(Modifier.heightIn(max = 520.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(marks, key = { "${it.at}:${it.pos}" }) { m ->
                val ci = chapterAt(chapters, m.pos)
                ListItem(headlineContent = { Text(m.note.ifBlank { mmss(m.pos) }, maxLines = 3, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(mmss(m.pos) + if (ci >= 0) " · Kapitel ${ci + 1} · ${chapters[ci].title}" else "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingContent = { Icon(Icons.Rounded.Bookmark, null, tint = MaterialTheme.colorScheme.primary) },
                    trailingContent = { IconButton(onClick = { AudioLib.removeMark(ctx, f, m) }) { Icon(Icons.Rounded.Delete, "Lesezeichen löschen") } },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { Music.seek(m.pos.toInt()); onDismiss() })
            }
        }
    }
}

/**
 * „Klang“ (features 17A): the phone's presets as chips in one row, five band sliders, „Bass“ and „Lauter“.
 * Each change is heard at once and kept (audio.json); the player puts it on again when it starts anew.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SoundSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val info = remember { com.multiapp.data.SoundFx.info(ctx) }
    val u = AudioLib.user
    var levels by remember { mutableStateOf(info?.levels.orEmpty()) }
    var bass by remember { mutableFloatStateOf(u.bass.toFloat()) }
    var loud by remember { mutableFloatStateOf(u.loud.toFloat()) }
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text("Klang", style = MaterialTheme.typography.titleMedium)
            if (info == null || info.bands.isEmpty()) Text("Dieses Handy bietet keinen Equalizer an. Bass und „Lauter“ gehen trotzdem.",
                Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            else {
                // presets in one row (scrolls sideways when there are many)
                Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(AudioLib.user.eq == -1, { com.multiapp.data.SoundFx.setPreset(-1); levels = info.bands.map { 0 } }, { Text("Aus") })
                    info.presets.forEachIndexed { i, n ->
                        FilterChip(AudioLib.user.eq == i, {
                            com.multiapp.data.SoundFx.setPreset(i)
                            com.multiapp.data.SoundFx.presetLevels(ctx, i)?.let { levels = it }
                        }, { Text(n, maxLines = 1) })
                    }
                    if (AudioLib.user.eq == -2) FilterChip(true, {}, { Text("Eigene") })
                }
                Row(Modifier.fillMaxWidth().height(210.dp).padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    info.bands.forEach { b ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val v = levels.getOrElse(b.index) { 0 }
                            Text((if (v > 0) "+" else "") + "%.0f".format(v / 100f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            VerticalSlider(v.toFloat(), b.min.toFloat()..b.max.toFloat(), Modifier.weight(1f).width(44.dp),
                                onChange = { nv -> levels = info.bands.map { x -> if (x.index == b.index) nv.toInt() else levels.getOrElse(x.index) { 0 } } },
                                onDone = { com.multiapp.data.SoundFx.setBands(levels) })
                            Text(if (b.hz >= 1000) "${b.hz / 1000}k" else "${b.hz}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            Text("Bass", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelLarge)
            Slider(bass, { bass = it }, valueRange = 0f..1000f, onValueChangeFinished = { com.multiapp.data.SoundFx.setBass(bass.toInt()) })
            Text("Lauter", style = MaterialTheme.typography.labelLarge)
            Text("Hilft bei leisen Hörbüchern und Aufnahmen.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(loud, { loud = it }, valueRange = 0f..1000f, onValueChangeFinished = { com.multiapp.data.SoundFx.setLoud(loud.toInt()) })
        }
    }
}

/** A slider standing upright (lowest value at the bottom), for the equalizer bands. */
@Composable
private fun VerticalSlider(value: Float, range: ClosedFloatingPointRange<Float>, modifier: Modifier, onChange: (Float) -> Unit, onDone: () -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Slider(value.coerceIn(range), onChange, valueRange = range, onValueChangeFinished = onDone,
            modifier = Modifier
                .graphicsLayer { rotationZ = 270f; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f) }
                .layout { measurable, c ->
                    // measured lying down (width = the box's height), then turned upright
                    val placeable = measurable.measure(androidx.compose.ui.unit.Constraints(minWidth = c.maxHeight, maxWidth = c.maxHeight, minHeight = 0, maxHeight = c.maxWidth))
                    layout(placeable.height, placeable.width) { placeable.place(-placeable.width, 0) }
                })
    }
}

@Composable
private fun PlayerExtra(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Column(Modifier.clip(rs(12)).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 4.dp).widthIn(min = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        com.multiapp.ui.FitText(label, style = MaterialTheme.typography.labelSmall, color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ChoiceDialog(title: String, options: List<String>, selected: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) =
    // one choice sheet (picked 5A)
    com.multiapp.ui.ChoiceSheet(title, options.mapIndexed { i, o -> com.multiapp.ui.Choice(i, o) }, selected, onDismiss = onDismiss, onPick = onPick)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueSheet(onDismiss: () -> Unit) {
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss) {
        Text("Warteschlange · ${Music.queue.size} Titel", Modifier.padding(horizontal = 20.dp, vertical = 4.dp), style = MaterialTheme.typography.titleMedium)
        val listState = rememberLazyListState()
        val drag = com.multiapp.ui.rememberLazyDrag(listState, 0, Music.queue.size) { a, b -> Music.move(a, b) }
        LazyColumn(Modifier.heightIn(max = 520.dp).lazyDrag(drag), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
            itemsIndexed(drag.view(Music.queue), key = { i, f -> "$i:${f.absolutePath}" }) { i, f ->
                val now = if (drag.at < 0) i == Music.index else f == Music.current
                Row(Modifier.fillMaxWidth().background(drag.rowColor(i)).clickable { Music.jumpTo(i) }
                    .then(if (now) Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = .5f)) else Modifier)
                    .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TrackArt(f, 40.dp, 8)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(Music.titleOf(f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (now) FontWeight.Medium else FontWeight.Normal)
                        Text(Music.artistOf(f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    IconButton(onClick = { Music.removeAt(i) }) { Icon(Icons.Rounded.Close, "Entfernen") }
                    com.multiapp.ui.LazyHandle(drag, i)
                }
            }
        }
    }
}
