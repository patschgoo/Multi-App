package com.multiapp.screens

import com.multiapp.ui.lazyDrag
import com.multiapp.ui.rowColor
import com.multiapp.ui.searchEverywhere
import com.multiapp.ui.listMove
import com.multiapp.ui.rowActions
import com.multiapp.ui.fileSelected
import com.multiapp.ui.anz

import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.multiapp.ui.rs
import android.content.Intent
import android.net.Uri
import android.os.StatFs
import android.provider.Settings as SysSettings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CalendarViewDay
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.multiapp.data.ArchiveJob
import com.multiapp.data.ArchiveOps
import com.multiapp.data.FileOps
import com.multiapp.data.Kind
import com.multiapp.data.Cat
import com.multiapp.data.CatQuery
import com.multiapp.ui.dragSelectList
import com.multiapp.ui.dragSelectGrid
import com.multiapp.data.Volume
import com.multiapp.data.Volumes
import com.multiapp.data.ApkInfo
import com.multiapp.data.Installers
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Eject
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.FiberNew
import androidx.compose.material.icons.rounded.DataUsage
import com.multiapp.data.ShotIndex
import com.multiapp.data.Store
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.IconTile
import com.multiapp.ui.Mod
import com.multiapp.ui.ModuleTopBar
import com.multiapp.ui.Nav
import com.multiapp.ui.fmtDate
import com.multiapp.ui.fmtSize
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.multiapp.data.CopyJob
import com.multiapp.data.Conflict
import com.multiapp.data.Music
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material3.FilterChip
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import com.multiapp.data.FilesArrangement
import com.multiapp.data.TileStyle
import com.multiapp.ui.StyleSymbol
import com.multiapp.ui.StyledTile
import com.multiapp.ui.TileLayout
import com.multiapp.ui.gap
import com.multiapp.ui.pagePad
import com.multiapp.ui.tileBack
import com.multiapp.ui.tileShape
import androidx.compose.material.icons.rounded.SearchOff

private sealed class FView {
    data object Home : FView()
    data class Dir(val dir: File) : FView()
    data class Cat(val cat: com.multiapp.data.Cat) : FView()
    data object Trash : FView()
    data object Analysis : FView()
    data object Net : FView()
    /** all recently changed files ("Zuletzt" › Alle) */
    data object Recent : FView()
}

/**
 * Where Dateien was when you left it for another area (picked 1A): the open folder or category, its scroll spots and the
 * „Hier einfügen“ files. Kept while the app runs, so coming back from Galerie or the start page lands at the same spot.
 */
private object FilesMem {
    var view: FView = FView.Home
    var clip: Pair<List<File>, Boolean>? = null
    /** scroll spot per folder or category (first visible item, its offset) */
    val scroll = HashMap<String, Pair<Int, Int>>()
}
private fun FView.memKey(): String = when (this) {
    is FView.Dir -> "d:" + dir.absolutePath
    is FView.Cat -> "c:" + cat.name
    else -> toString()
}

/** A list position kept per folder/category in [FilesMem]: a new folder opens at the top, going back finds the old spot (picked 3A). */
@Composable
private fun memList(k: String): androidx.compose.foundation.lazy.LazyListState {
    val st = remember(k) { FilesMem.scroll[k].let { androidx.compose.foundation.lazy.LazyListState(it?.first ?: 0, it?.second ?: 0) } }
    androidx.compose.runtime.DisposableEffect(k) { onDispose { FilesMem.scroll[k] = st.firstVisibleItemIndex to st.firstVisibleItemScrollOffset } }
    return st
}
@Composable
private fun memGrid(k: String): androidx.compose.foundation.lazy.grid.LazyGridState {
    val st = remember(k) { FilesMem.scroll["g$k"].let { androidx.compose.foundation.lazy.grid.LazyGridState(it?.first ?: 0, it?.second ?: 0) } }
    androidx.compose.runtime.DisposableEffect(k) { onDispose { FilesMem.scroll["g$k"] = st.firstVisibleItemIndex to st.firstVisibleItemScrollOffset } }
    return st
}

/** Categories with their own view (unless switched to the plain list); Bilder/Videos/Audio/Dokumente/E-Books are handled before. */
private val OWN_VIEWS = setOf(Cat.INSTALL, Cat.ARCHIVES, Cat.SCREENSHOTS, Cat.NEW, Cat.LARGE, Cat.DOWNLOADS, Cat.WHATSAPP)
/** own views as a list by days, which also have the grid */
private val DAY_VIEWS = setOf(Cat.NEW, Cat.DOWNLOADS, Cat.WHATSAPP)
private fun ownView(c: Cat) = c in OWN_VIEWS && c.name !in Store.prefs.catAsFiles
/** chips shown in the one filter row of an own view, in place of the type group of the filter sheet */
private val QUICK_CHIPS = mapOf(
    Cat.INSTALL to listOf("Alle", "Updates", "Nicht installiert"),
    Cat.ARCHIVES to listOf("Alle", "ZIP", "RAR", "7z", "Mit Passwort"),
    Cat.DOWNLOADS to listOf("Alle", "Apps", "PDF", "Bilder", "Bücher"),
    // no „Alle“: the page starts with the documents
    Cat.WHATSAPP to com.multiapp.data.ChatFiles.SECTIONS,
)
fun ageText(days: Int) = when (days) { 7 -> "7 Tage"; 14 -> "14 Tage"; 30 -> "30 Tage"; 90 -> "3 Monate"; 180 -> "6 Monate"; 365 -> "1 Jahr"; else -> "${anz(days, "Tag")}" }

fun kindIcon(k: Kind): Pair<ImageVector, Color> = when (k) {
    Kind.IMAGE -> Icons.Rounded.Image to Color(0xFFE8823A)
    Kind.VIDEO -> Icons.Rounded.Movie to Color(0xFFE04F5F)
    Kind.AUDIO -> Icons.Rounded.MusicNote to Color(0xFF9C5FC9)
    Kind.DOC -> Icons.Rounded.Description to Color(0xFF4B9E4F)
    Kind.ARCHIVE -> Icons.Rounded.FolderZip to Mod.ARCHIVE.color
    Kind.APK -> Icons.Rounded.Android to Mod.APPS.color
    Kind.OTHER -> Icons.Rounded.InsertDriveFile to Color(0xFF8D93A8)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen(nav: Nav, start: Cat? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // [start]: opened as its own area (the Archive start tile shows Dateien › Archive); back from there leaves
    var view by remember { mutableStateOf<FView>(start?.let { FView.Cat(it) } ?: FilesMem.view.takeIf { it is FView.Dir || it is FView.Cat || it == FView.Recent }
        // the day list of Downloads was switched off in the settings meanwhile
        ?.let { v -> if (v == FView.Cat(Cat.DOWNLOADS) && !Store.prefs.downloadsDays) FView.Dir(ArchiveOps.downloads) else v }
        ?.takeIf { v -> v !is FView.Dir || v.dir.isDirectory } ?: FView.Home) }
    // A folder opened by a shortcut (Downloads, Meine Scans, a bookmark, a jump from another area): back from it returns to
    // where it was opened from instead of climbing the folders. Second = the view to return to, null = leave Dateien.
    var entry by remember { mutableStateOf<Pair<File, FView?>?>(null) }
    // A file opened from another area (Heute › Weiterlesen, Suche): closing it leaves Dateien again
    var leaveOnClose by remember { mutableStateOf(false) }
    // The scanner was opened from another area (Werkzeuge › Scannen)
    var scanFromOutside by remember { mutableStateOf(false) }
    var scanToText by remember { mutableStateOf(false) }
    var fromRoot by remember { mutableStateOf(false) }
    fun enter(dir: File, back: FView?) { entry = dir to back; view = FView.Dir(dir) }
    // the Downloads tile: the normal folder, or all files by day; back goes to the overview (or the start page, as for the other tiles)
    fun openDownloads() {
        if (Store.prefs.downloadsDays) view = FView.Cat(Cat.DOWNLOADS)
        else enter(ArchiveOps.downloads, if (Store.prefs.catBackStart) null else FView.Home)
    }
    var selected by remember { mutableStateOf(setOf<File>()) }
    // what the open view shows right now, for „Alle auswählen“ and „Auswahl umkehren“ (not state: read only on tap)
    val shownRef = remember { arrayOf<List<File>>(emptyList()) }
    var clip by remember { mutableStateOf(if (start == null) FilesMem.clip else null) } // files, move
    // remember the spot for the next visit (not when opened as the Archive area)
    if (start == null) {
        androidx.compose.runtime.SideEffect { FilesMem.view = view; FilesMem.clip = clip }
    }
    // „Verschieben/Kopieren nach …“ outside folders: the target sheet
    var moveTo by remember { mutableStateOf<Pair<List<File>, Boolean>?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var access by remember { mutableStateOf(FileOps.hasAccess()) }
    // Android 10: the classic storage permission instead of "all files"
    val legacyAsk = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { access = FileOps.hasAccess(); refresh++ }
    var newFolder by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf<File?>(null) }
    var batchRename by remember { mutableStateOf<List<File>?>(null) }
    var newMenu by remember { mutableStateOf(false) }
    var newFile by remember { mutableStateOf(false) }
    /** rename target that already exists: (file, new name) */
    var renameClash by remember { mutableStateOf<Pair<File, String>?>(null) }
    var pack by remember { mutableStateOf<List<File>?>(null) }
    var emptyTrash by remember { mutableStateOf(false) }
    var forever by remember { mutableStateOf<com.multiapp.data.TrashItem?>(null) }
    var trashBusy by remember { mutableStateOf(false) }
    // „Entpacken nach …“: the archive waits while a folder is chosen
    var extractTo by remember { mutableStateOf<File?>(null) }
    val arch = rememberArchiveActions()
    // Packen / Entpacken … / Testen … for files from elsewhere; created here so the picker result always arrives
    val pickers = rememberArchivePickers(arch) { d -> refresh++; enter(d, view) }

    // re-check the all-files permission when coming back from Settings
    val owner = LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { access = FileOps.hasAccess(); refresh++ } }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    // SD cards and USB sticks appear and disappear live when plugged in or out
    androidx.compose.runtime.DisposableEffect(Unit) {
        val rx = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context, i: android.content.Intent) { refresh++ }
        }
        val f = android.content.IntentFilter().apply {
            listOf(android.content.Intent.ACTION_MEDIA_MOUNTED, android.content.Intent.ACTION_MEDIA_UNMOUNTED, android.content.Intent.ACTION_MEDIA_REMOVED,
                android.content.Intent.ACTION_MEDIA_EJECT, android.content.Intent.ACTION_MEDIA_BAD_REMOVAL).forEach { addAction(it) }
            addDataScheme("file")
        }
        androidx.core.content.ContextCompat.registerReceiver(ctx, rx, f, androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
        onDispose { runCatching { ctx.unregisterReceiver(rx) } }
    }
    var scanning by remember { mutableStateOf(false) }
    val vols by produceState(listOf<Volume>(), refresh, access) { value = withContext(Dispatchers.IO) { Volumes.all(ctx) } }
    // A card or stick was pulled while open: back to the start page of Dateien.
    LaunchedEffect(vols) {
        val v = view
        if (vols.isNotEmpty() && v is FView.Dir && !v.dir.absolutePath.startsWith(FileOps.root.absolutePath) &&
            vols.none { v.dir.absolutePath.startsWith(it.root.absolutePath) } && !v.dir.exists()) view = FView.Home
    }
    fun volRoot(f: File): Volume? = vols.filter { f.absolutePath.startsWith(it.root.absolutePath) }.maxByOrNull { it.root.absolutePath.length }
    var sortMenu by remember { mutableStateOf(false) }
    var remoteConf by remember { mutableStateOf<com.multiapp.data.net.ServerConf?>(null) }
    var browse by remember { mutableStateOf<File?>(null) }
    var viewer by remember { mutableStateOf<Pair<com.multiapp.screens.viewers.VK, File>?>(null) }
    // Photos open in the same viewer as in Galerie (swipe through the folder, edit, favourite)
    var galView by remember { mutableStateOf<Pair<List<com.multiapp.data.Media>, Int>?>(null) }
    var galEdit by remember { mutableStateOf<com.multiapp.data.Media?>(null) }
    var props by remember { mutableStateOf<File?>(null) }
    var linkFile by remember { mutableStateOf<File?>(null) }
    // Speicheranalyse opens on „Aufräumen“ (features 20A)
    var analysisTab by remember { mutableStateOf(3) }
    var conflicts by remember { mutableStateOf<Triple<List<File>, File, Boolean>?>(null) }
    var pending by remember { mutableStateOf<List<File>>(emptyList()) }
    // tabs (features 19A): each tab remembers its folder; not when opened as the Archive area
    val tabsOn = start == null && remember { com.multiapp.data.FileTabs.isOn(ctx) }
    var tabs by remember { mutableStateOf(if (tabsOn) com.multiapp.data.FileTabs.list(ctx) else emptyList()) }
    var tabAt by remember { mutableIntStateOf(com.multiapp.data.FileTabs.index(ctx).coerceIn(0, (tabs.size - 1).coerceAtLeast(0))) }
    LaunchedEffect(view) {
        val d = (view as? FView.Dir)?.dir ?: return@LaunchedEffect
        if (!tabsOn) return@LaunchedEffect
        tabs = if (tabs.isEmpty()) listOf(d) else tabs.toMutableList().also { it[tabAt.coerceIn(0, it.lastIndex)] = d }
        com.multiapp.data.FileTabs.save(ctx, tabs, tabAt)
    }
    // „In Tab kopieren/verschieben“ with more than one other tab: which one
    var toTab by remember { mutableStateOf<Pair<List<File>, Boolean>?>(null) }
    fun pasteInto(files: List<File>, dir: File, move: Boolean) {
        if (CopyJob.running) toast(ctx, "Startet, sobald das laufende Kopieren fertig ist")
        val c = CopyJob.conflicts(files, dir)
        if (c.isEmpty()) CopyJob.start(ctx, files, dir, move) { Conflict.KEEP_BOTH }
        else { pending = files; conflicts = Triple(c, dir, move) }
    }
    LaunchedEffect(CopyJob.finished) { if (CopyJob.finished > 0) refresh++ }
    LaunchedEffect(nav.pending) {
        nav.takeFor(com.multiapp.ui.Mod.DATEIEN)?.let { a ->
            if (a.startsWith("dir:")) enter(File(a.removePrefix("dir:")), null)
            if (a == "scan") { scanning = true; scanFromOutside = true }
            // shortcuts and widget (p6 item 10): "Scan zu Text" opens on the Text tab, "Letzter Scan" opens the last saved one
            if (a == "scantext") { scanning = true; scanFromOutside = true; scanToText = true }
            if (a == "lastscan") com.multiapp.data.scan.ScanShortcuts.openLast(ctx) { f -> enter(f.parentFile ?: FileOps.root, null)
                com.multiapp.screens.viewers.Viewers.kind(f)?.let { k -> com.multiapp.data.Opened.add(ctx, f); viewer = k to f; leaveOnClose = true } }
            if (a == "net") view = FView.Net
            // the weekly clean-up summary (Zusammenspiel 17A) opens the Papierkorb; „tidy“ the rules
            if (a == "trash") view = FView.Trash
            if (a == "tidy") { analysisTab = 2; view = FView.Analysis }
            if (a.startsWith("open:")) File(a.removePrefix("open:")).takeIf { it.isFile }?.let { f ->
                enter(f.parentFile ?: FileOps.root, null)
                com.multiapp.screens.viewers.Viewers.kind(f)?.let { k -> com.multiapp.data.Opened.add(ctx, f); viewer = k to f; leaveOnClose = true }
                    // an archive from the search (.jar, .zip …): look inside; closing it shows the folder it lies in
                    ?: run { if (ArchiveOps.isArchive(f)) { com.multiapp.data.Opened.add(ctx, f); browse = f } }
            }
        }
    }
    remoteConf?.let { c -> RemoteBrowser(c, nav) { remoteConf = null }; return }
    galView?.let { (l, i) ->
        GalleryViewer(l, i, onEdit = { galEdit = it }, nav = nav, onTrash = { m ->
            // like every Dateien delete: in the background, then „Rückgängig“ (picked 9A)
            val rest = l - m
            galView = if (rest.isEmpty()) null else rest to l.indexOf(m).coerceAtMost(rest.lastIndex)
            com.multiapp.ui.trashWithUndo(ctx, listOf(File(m.path))) { refresh++ }
        }) { galView = null }
        galEdit?.let { m -> PhotoEditor(m, m.uri) { saved -> galEdit = null; if (saved != null) { galView = null; refresh++ } } }
        return
    }
    viewer?.let { (kind, f) ->
        com.multiapp.screens.viewers.ViewerHost(f, kind, onClose = { ch -> viewer = null; if (ch) refresh++; if (leaveOnClose) { leaveOnClose = false; entry = null; nav.back() } },
            onBrowse = { a -> viewer = null; browse = a })
        return
    }
    browse?.let { f ->
        // unpacking gives a folder; „Reparieren“/„Umwandeln“ give a new archive: show the folder it lies in
        ArchiveBrowser(f, onClose = { browse = null }) { res -> browse = null; refresh++; view = FView.Dir(if (res.isDirectory) res else res.parentFile ?: res) }
        return
    }
    // the one Papierkorb with everything (Galerie, Dokumente, Audio show only their kind from their own ⋮)
    if (view == FView.Trash) { FileBin(BinScope.ALL, onBack = { view = FView.Home }, grid = Store.prefs.trashGrid); return }
    // Back from a category (also Audio and E-Books, which are drawn below before the other back handler) goes to the Dateien start page
    // the WhatsApp page opened from „Interner Speicher“ goes back there
    fun catBack() { if (start != null) { nav.back(); return }; if (fromRoot) { fromRoot = false; view = FView.Dir(FileOps.root); return }; view = FView.Home; if (Store.prefs.catBackStart) nav.back() }
    BackHandler(enabled = view is FView.Cat) { catBack() }
    // Audio is the music library (albums, artists, playlists, player) unless the person switched to the plain file list
    (view as? FView.Cat)?.takeIf { it.cat == Cat.AUDIO }?.let {
        com.multiapp.data.AudioLib.load(ctx)
        if (!com.multiapp.data.AudioLib.user.asFiles) {
            AudioBody(onBack = { catBack() }, onFiles = { com.multiapp.data.AudioLib.change(ctx) { u -> u.copy(asFiles = true) } }, nav = nav)
            return
        }
    }
    if (Music.fullOpen && Music.current != null) { FullPlayer(); return }
    // E-Books is the library (covers, series, shelves) unless the person switched to the plain file list
    (view as? FView.Cat)?.takeIf { it.cat == Cat.EBOOKS && !com.multiapp.data.Library.user.asFiles }?.let {
        LibraryBody("E-Books", onBack = { catBack() }, onFiles = {
            com.multiapp.data.Library.changeUser(ctx, com.multiapp.data.Library.user.copy(asFiles = true))
        }, nav = nav)
        return
    }
    // Bilder and Videos are the Galerie view (timeline, albums, viewer, editor) unless the person switched to the plain file list
    (view as? FView.Cat)?.takeIf { (it.cat == Cat.IMAGES || it.cat == Cat.VIDEOS) && it.cat.name !in Store.prefs.catAsFiles }?.let { v ->
        androidx.compose.runtime.key(v.cat) {
            GalleryScreen(nav, start = if (v.cat == Cat.IMAGES) 1 else 2, embedTitle = v.cat.title, onBack = { catBack() }, onFiles = {
                Store.prefs = Store.prefs.copy(catAsFiles = Store.prefs.catAsFiles + v.cat.name); Store.save()
            })
        }
        return
    }
    if (scanning) {
        ScanScreen(onClose = { scanning = false; scanToText = false; if (scanFromOutside) { scanFromOutside = false; nav.back() } }, toText = scanToText) { f ->
            scanning = false
            scanToText = false
            refresh++
            if (f != null) enter(f.parentFile ?: FileOps.root, if (scanFromOutside) null else FView.Home)
            scanFromOutside = false
        }
        return
    }

    fun up() {
        when (val v = view) {
            is FView.Dir -> {
                val e = entry
                if (e != null && e.first == v.dir) {
                    entry = null
                    if (e.second == null) nav.back() else view = e.second!!
                    return
                }
                val p = v.dir.parentFile
                val r = volRoot(v.dir)?.root ?: FileOps.root
                view = if (v.dir == r || p == null || !p.absolutePath.startsWith(r.absolutePath)) FView.Home else FView.Dir(p)
            }
            FView.Home -> nav.back()
            is FView.Cat -> catBack()
            else -> view = FView.Home
        }
    }
    BackHandler(enabled = selected.isNotEmpty() || view != FView.Home) {
        if (selected.isNotEmpty()) selected = emptySet() else up()
    }
    // Search by name inside a folder or category (closed again by back or when leaving it)
    var find by remember { mutableStateOf<String?>(null) }
    // the chips under the search in a folder: „Auch Unterordner“, Typ, Größe, Datum (picked feature 1A)
    val searchOpts = remember { FileSearchOpts() }
    LaunchedEffect(view) { find = null; searchOpts.reset() }
    LaunchedEffect(find == null) { if (find == null) searchOpts.reset() }
    // Screenshots › selection › „App festlegen“
    var setShotApp by remember { mutableStateOf(false) }
    var shotKnown by remember { mutableStateOf(emptyList<ShotIndex.App>()) }
    if (setShotApp) {
        val files = selected.filter { it.isFile }
        ShotAppDialog(files.size, shotKnown, ShotIndex.hasManual(files), onPick = { a ->
            ShotIndex.setApp(files, a); setShotApp = false; selected = emptySet()
            toast(ctx, if (a == null) "Zurückgesetzt" else "App: ${a.label}")
        }) { setShotApp = false }
    }
    // set while a category has a filter on: back (gesture and arrow) clears the filters before leaving
    var clearCatFilters by remember { mutableStateOf<(() -> Unit)?>(null) }
    LaunchedEffect(view) { clearCatFilters = null }
    BackHandler(enabled = find != null && selected.isEmpty()) { find = null }
    // long-press on the overview: arrange its parts and tiles right there
    var arrange by remember { mutableStateOf(false) }
    var layoutDlg by remember { mutableStateOf(false) }
    var gridSheet by remember { mutableStateOf(false) }
    var lookSheet by remember { mutableStateOf(false) }
    val sheetCat = (view as? FView.Cat)?.cat
    if (gridSheet && sheetCat == Cat.SCREENSHOTS && ownView(Cat.SCREENSHOTS)) ShotViewSheet { gridSheet = false }
    else if (gridSheet) ViewSheet({ gridSheet = false }, "Gilt für alle Ordner und Dateilisten. Zwei Finger ändern die Zahl im Raster und die Zeilenhöhe in der Liste auch direkt.") {
        // Installierbar, Archive and Große Dateien are always lists
        val choice = sheetCat == null || sheetCat != Cat.INSTALL && (!ownView(sheetCat) || sheetCat in DAY_VIEWS)
        if (choice) {
            Label("Dateien zeigen als")
            ChoiceRow(listOf("Liste", "Raster"), if (Store.settings.fileGrid) 1 else 0) { Store.settings = Store.settings.copy(fileGrid = it == 1); Store.save() }
        }
        if (choice && Store.settings.fileGrid) GridNumberRow(com.multiapp.data.GridArea.FILES) else RowSizeRow(com.multiapp.data.RowArea.FILES)
    }
    if (lookSheet) FilesLookSheet { lookSheet = false }
    LaunchedEffect(view) { if (view != FView.Home) arrange = false }
    BackHandler(enabled = arrange && selected.isEmpty()) { arrange = false }
    if (layoutDlg) FilesLayoutDialog { layoutDlg = false }
    // a word anywhere in the name, or a pattern with * and ? (picked feature 1A)
    fun found(l: List<File>): List<File> = find?.trim()?.takeIf { it.isNotEmpty() }?.let { q -> val m = com.multiapp.data.NameSearch.matcher(q); l.filter { m(it.name) } } ?: l

    fun openFile(f: File) {
        val k = if (f.isDirectory) null else com.multiapp.screens.viewers.Viewers.kind(f)
        // every opened file counts for "Zuletzt geöffnet" (documents also for the Dokumente overview)
        if (f.isFile) com.multiapp.data.Opened.add(ctx, f)
        when {
            f.isDirectory -> view = FView.Dir(f)
            // a photo: the Galerie viewer with the other photos of its folder; pictures the phone doesn't index use the simple viewer
            k == com.multiapp.screens.viewers.VK.IMAGE -> scope.launch {
                val l = withContext(Dispatchers.IO) {
                    runCatching { com.multiapp.data.Gallery.load(ctx).filter { !it.video && File(it.path).parent == f.parent } }.getOrDefault(emptyList())
                }
                val i = l.indexOfFirst { it.path == f.absolutePath }
                if (i >= 0) galView = l to i else viewer = k to f
            }
            k == com.multiapp.screens.viewers.VK.AUDIO -> Music.play(ctx, f)
            k == com.multiapp.screens.viewers.VK.PLAYLIST -> com.multiapp.screens.viewers.Playlists.play(ctx, f)
            k != null -> viewer = k to f
            ArchiveOps.isArchive(f) || f.extension.lowercase() == "apk" -> browse = f
            // nothing on the phone opens it: show its bytes and checksums instead
            !FileOps.open(ctx, f) -> viewer = com.multiapp.screens.viewers.VK.HEX to f
        }
    }

    // Dokumente is the overview (recent, projects, search inside files) unless the person switched to the plain file list
    (view as? FView.Cat)?.takeIf { it.cat == Cat.DOCS }?.let {
        com.multiapp.data.Docs.load(ctx)
        if (!com.multiapp.data.Docs.user.asFiles) {
            DocsBody(nav, onBack = { catBack() }, onOpen = { openFile(it) },
                onFiles = { com.multiapp.data.Docs.change(ctx) { u -> u.copy(asFiles = true) } }, onDir = { enter(it, FView.Cat(Cat.DOCS)) })
            return
        }
    }

    val title = when (val v = view) {
        FView.Home -> "Dateien"
        is FView.Dir -> vols.firstOrNull { it.root == v.dir }?.name ?: if (v.dir == FileOps.root) "Interner Speicher" else v.dir.name
        is FView.Cat -> v.cat.title
        FView.Trash -> "Papierkorb"
        FView.Analysis -> "Speicheranalyse"
        FView.Net -> "Netzwerk"
        FView.Recent -> "Zuletzt"
    }

    Scaffold(
        topBar = {
            if (selected.isNotEmpty()) {
                val v = view
                val shotOk = (v as? FView.Cat)?.cat == Cat.SCREENSHOTS && Store.prefs.shotApps
                // the same order in every area: Teilen, Alle auswählen, Papierkorb, ⋮
                com.multiapp.ui.SelTopBar(selected.size, onClose = { selected = emptySet() },
                    onShare = if (v != FView.Trash) { { FileOps.share(ctx, selected.filter { it.isFile }) } } else null, shareEnabled = selected.any { it.isFile },
                    onSelectAll = { selected = shownRef[0].toSet() },
                    onDelete = if (v != FView.Trash) { {
                        val l = selected.toList(); selected = emptySet()
                        com.multiapp.ui.trashWithUndo(ctx, l) { refresh++ }
                    } } else null,
                    menu = { close ->
                        if (selected.size == 1) com.multiapp.ui.MenuLine("Details", Icons.Rounded.Info) { close(); props = selected.first() }
                        // a file or folder linked with a note, task, list or event (Zusammenspiel 14A)
                        if (selected.size == 1 && v != FView.Trash) com.multiapp.ui.MenuLine("Verknüpfen …", Icons.Rounded.Link) { close(); linkFile = selected.first() }
                        com.multiapp.ui.MenuLine("Auswahl umkehren", Icons.Rounded.FlipToBack) { close(); selected = shownRef[0].toSet() - selected }
                        if (selected.size >= 2) com.multiapp.ui.MenuLine("Bis hier auswählen", Icons.Rounded.UnfoldMore) { close(); selected = com.multiapp.ui.fillRange(shownRef[0], selected) }
                        if (shotOk) com.multiapp.ui.MenuLine("App festlegen", Icons.Rounded.Apps) { close(); setShotApp = true }
                    })
            } else if (arrange && view == FView.Home) {
                TopAppBar(
                    navigationIcon = { IconButton(onClick = { arrange = false }) { Icon(Icons.Rounded.Close, "Anordnen beenden") } },
                    title = { com.multiapp.ui.TitleText("Anordnen") },
                    actions = {
                        IconButton(onClick = { layoutDlg = true }) { Icon(Icons.Rounded.Tune, "Weitere Einstellungen") }
                        TextButton(onClick = { arrange = false }) { Text("Fertig") }
                    },
                )
            } else ModuleTopBar(title, nav, onBack = { val c = clearCatFilters; if (find != null) find = null else if (c != null) c() else up() }) {
                val st = Store.settings
                // Scannen and Netzwerk as icons in the top bar (Dateien anpassen › „Oben in der Leiste“)
                if (view == FView.Home && Store.prefs.filesTools == 2) {
                    if (FilesLayout.SCAN !in Store.prefs.filesHidden) IconButton(onClick = { scanning = true }) { Icon(Icons.Rounded.DocumentScanner, "Scannen") }
                    if (FilesLayout.NET !in Store.prefs.filesHidden) IconButton(onClick = { view = FView.Net }) { Icon(Icons.Rounded.Lan, "Netzwerk") }
                }
                if ((view is FView.Dir || view is FView.Cat || view == FView.Recent) && find == null) IconButton(onClick = { find = "" }) { Icon(Icons.Rounded.Search, "Suchen") }
                // overview: ⋮ with „Ansicht …“ (look of the overview and its tiles, picked 2C) and „Anordnen“
                if (view == FView.Home) Box {
                    var homeMenu by remember { mutableStateOf(false) }
                    IconButton(onClick = { homeMenu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                    DropdownMenu(homeMenu, { homeMenu = false }) {
                        com.multiapp.ui.MenuLine("Ansicht …", Icons.Rounded.Dashboard) { homeMenu = false; lookSheet = true }
                        com.multiapp.ui.MenuLine("Anordnen", Icons.Rounded.Tune) { homeMenu = false; arrange = true }
                        HelpMenuItem(Mod.DATEIEN) { homeMenu = false }
                    }
                }
                // the own views (Installierbar, Archive, Screenshots …) have their own layout: no grid button there
                val catV = (view as? FView.Cat)?.cat
                if (view is FView.Dir || (catV != null && catV != Cat.INSTALL && (!ownView(catV) || catV in DAY_VIEWS))) {
                    IconButton(onClick = { Store.settings = st.copy(fileGrid = !st.fileGrid); Store.save() }) {
                        Icon(if (st.fileGrid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView, if (st.fileGrid) "Liste" else "Raster")
                    }
                }
                if (catV != null || view == FView.Trash) Box {
                    var catMenu by remember { mutableStateOf(false) }
                    IconButton(onClick = { catMenu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                    DropdownMenu(catMenu, { catMenu = false }) {
                        // the sort of plain category lists sits in this menu (at most 2 icons + ⋮, picked 3A)
                        if (catV != null) com.multiapp.ui.MenuLine("Ansicht …", Icons.Rounded.GridView) { catMenu = false; gridSheet = true }
                        if (catV == Cat.DOWNLOADS) com.multiapp.ui.MenuLine("Als Ordner", Icons.Rounded.FolderOpen) {
                            catMenu = false; FilesLayout.set(FilesLayout.withDownloadsDays(Store.prefs, false)); openDownloads()
                        }
                        if (catV != null && !ownView(catV)) {
                            val p = Store.prefs
                            listOf("Name", "Datum", "Größe", "Typ").forEachIndexed { i, l ->
                                DropdownMenuItem(text = { Text("Sortieren: $l") }, trailingIcon = { if (p.catSort == i) Icon(Icons.Rounded.Check, null) },
                                    onClick = { Store.prefs = p.copy(catSort = i, catDesc = if (p.catSort == i) !p.catDesc else i == 1 || i == 2); Store.save(); catMenu = false })
                            }
                            DropdownMenuItem(text = { Text(if (p.catDesc) "Absteigend" else "Aufsteigend") },
                                leadingIcon = { Icon(if (p.catDesc) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward, null) },
                                onClick = { Store.prefs = p.copy(catDesc = !p.catDesc); Store.save(); catMenu = false })
                            androidx.compose.material3.HorizontalDivider()
                        }
                        val key = catV?.name ?: "TRASH"
                        val own = if (catV != null) ownView(catV) else key !in Store.prefs.catAsFiles
                        if (own) DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.TableRows, null) }, text = { Text("Als Dateiliste") }, onClick = {
                            catMenu = false; Store.prefs = Store.prefs.copy(catAsFiles = Store.prefs.catAsFiles + key); Store.save()
                        }) else if (catV == null || catV in OWN_VIEWS) DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Dashboard, null) }, text = { Text("Übersicht") }, onClick = {
                            catMenu = false; Store.prefs = Store.prefs.copy(catAsFiles = Store.prefs.catAsFiles - key); Store.save()
                        })
                        if (catV == Cat.ARCHIVES) DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.FactCheck, null) }, text = { Text(if (ArchiveTestAll.running) "Test läuft …" else "Alle testen") },
                            enabled = !ArchiveTestAll.running, onClick = {
                                catMenu = false
                                scope.launch { ArchiveTestAll.start(withContext(Dispatchers.IO) { CatQuery.files(ctx, Cat.ARCHIVES) }) }
                            })
                        HelpMenuItem(if (start == Cat.ARCHIVES) Mod.ARCHIVE else Mod.DATEIEN) { catMenu = false }
                    }
                }
                // categories with a plain list and „Zuletzt“: their own sort, newest first unless changed (picked 3A)
                if (view == FView.Recent) Box {
                    var catSortMenu by remember { mutableStateOf(false) }
                    IconButton(onClick = { catSortMenu = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, "Sortieren") }
                    DropdownMenu(catSortMenu, { catSortMenu = false }) {
                        val p = Store.prefs
                        listOf("Name", "Datum", "Größe", "Typ").forEachIndexed { i, l ->
                            DropdownMenuItem(text = { Text(l) }, trailingIcon = { if (p.catSort == i) Icon(Icons.Rounded.Check, null) },
                                onClick = { Store.prefs = p.copy(catSort = i, catDesc = if (p.catSort == i) !p.catDesc else i == 1 || i == 2); Store.save(); catSortMenu = false })
                        }
                        DropdownMenuItem(text = { Text(if (p.catDesc) "Absteigend" else "Aufsteigend") },
                            onClick = { Store.prefs = p.copy(catDesc = !p.catDesc); Store.save(); catSortMenu = false })
                    }
                }
                if (view is FView.Dir) Box {
                    // sort, hidden files, bookmark … under ⋮ (at most 2 icons + ⋮, picked 3A)
                    IconButton(onClick = { sortMenu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                    DropdownMenu(sortMenu, { sortMenu = false }) {
                        com.multiapp.ui.MenuLine("Ansicht …", Icons.Rounded.GridView) { sortMenu = false; gridSheet = true }
                        if ((view as? FView.Dir)?.dir == ArchiveOps.downloads) com.multiapp.ui.MenuLine("Alle Dateien nach Tagen", Icons.Rounded.CalendarViewDay) {
                            sortMenu = false; entry = null; FilesLayout.set(FilesLayout.withDownloadsDays(Store.prefs, true)); openDownloads()
                        }
                        listOf("Name", "Datum", "Größe", "Typ").forEachIndexed { i, l ->
                            DropdownMenuItem(text = { Text("Sortieren: $l") }, trailingIcon = { if (st.fileSort == i) Icon(Icons.Rounded.Check, null) },
                                onClick = { Store.settings = st.copy(fileSort = i, fileDesc = if (st.fileSort == i) !st.fileDesc else i == 1 || i == 2); Store.save(); sortMenu = false })
                        }
                        DropdownMenuItem(text = { Text(if (st.fileDesc) "Absteigend" else "Aufsteigend") },
                            leadingIcon = { Icon(if (st.fileDesc) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward, null) },
                            onClick = { Store.settings = st.copy(fileDesc = !st.fileDesc); Store.save(); sortMenu = false })
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Visibility, null) }, text = { Text("Versteckte Dateien zeigen") }, trailingIcon = { if (st.showHidden) Icon(Icons.Rounded.Check, null) },
                            onClick = { Store.settings = st.copy(showHidden = !st.showHidden); Store.save(); sortMenu = false })
                        androidx.compose.material3.HorizontalDivider()
                        (view as? FView.Dir)?.let { d ->
                            val marked = d.dir.absolutePath in Store.prefs.bookmarks
                            DropdownMenuItem(leadingIcon = { Icon(if (marked) Icons.Rounded.Star else Icons.Rounded.StarBorder, null) },
                                text = { Text(if (marked) "Lesezeichen entfernen" else "Als Lesezeichen merken") }, onClick = {
                                    sortMenu = false
                                    val p = Store.prefs
                                    setPrefs(p.copy(bookmarks = if (marked) p.bookmarks - d.dir.absolutePath else p.bookmarks + d.dir.absolutePath))
                                    toast(ctx, if (marked) "Lesezeichen entfernt" else "Als Lesezeichen gemerkt")
                                })
                        }
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Home, null) }, text = { Text("Verknüpfung auf Startbildschirm") }, onClick = {
                            sortMenu = false; (view as? FView.Dir)?.let { pinFolderShortcut(ctx, it.dir) }
                        })
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Info, null) }, text = { Text("Eigenschaften") }, onClick = { sortMenu = false; props = (view as? FView.Dir)?.dir })
                        HelpMenuItem(Mod.DATEIEN) { sortMenu = false }
                    }
                }
            }
        },
        bottomBar = {
            if (selected.isNotEmpty() && view != FView.Trash) {
                // up to three main actions for what is selected, the rest under „Mehr“
                val sel = selected.toList()
                val archives = sel.all { ArchiveOps.isArchive(it) }
                val apks = sel.all { it.isFile && it.extension.lowercase() in Cat.INSTALL_EXT }
                val one = sel.singleOrNull()?.takeIf { it.isFile }
                val ext = one?.extension?.lowercase()
                val toolsOk = ext == "pdf" || ext in listOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp")
                // the bar fits the kind of file (picked 4C): own actions first, copy/move with a target list outside folders (3A)
                val inFolder = view is FView.Dir
                val kinds = sel.map { if (it.isDirectory) null else com.multiapp.data.FileOps.kind(it) }.toSet()
                val k1 = kinds.singleOrNull()
                val pdfs = sel.filter { it.isFile && it.extension.equals("pdf", true) }
                val kind = when {
                    archives -> "arc"; apks -> "apk"
                    k1 == com.multiapp.data.Kind.IMAGE -> "img"; k1 == com.multiapp.data.Kind.VIDEO -> "vid"
                    k1 == com.multiapp.data.Kind.DOC -> "doc"; k1 == com.multiapp.data.Kind.AUDIO -> "aud"
                    else -> "mix"
                }
                fun media() = sel.map { com.multiapp.data.Gallery.mediaOf(ctx, it) }
                val own = buildList {
                    if (archives) {
                        add(com.multiapp.ui.SelAction(Icons.Rounded.Unarchive, "Entpacken", key = "extract") {
                            selected = emptySet(); sel.forEach { f -> arch.extract(f) { d -> refresh++; if (sel.size == 1) enter(d, view) } }
                        })
                        add(com.multiapp.ui.SelAction(Icons.Rounded.FactCheck, "Testen", key = "test") {
                            selected = emptySet(); if (sel.size == 1) arch.test(sel[0]) else ArchiveTestAll.start(sel)
                        })
                        add(com.multiapp.ui.SelAction(Icons.Rounded.Unarchive, "Entpacken nach …", enabled = sel.size == 1, key = "extractTo") {
                            val f = sel[0]; selected = emptySet(); extractTo = f; enter(f.parentFile ?: FileOps.root, view); toast(ctx, "Ordner wählen, dann „Hier“")
                        })
                        // picked 8A / 9B: turn into ZIP or 7z (also RAR), rescue a damaged ZIP
                        add(com.multiapp.ui.SelAction(Icons.Rounded.Transform, "Umwandeln", enabled = sel.size == 1, key = "convert") {
                            val f = sel[0]; selected = emptySet(); arch.askConvert = f to null
                        })
                        add(com.multiapp.ui.SelAction(Icons.Rounded.Healing, "Reparieren", enabled = sel.size == 1 && sel[0].extension.equals("zip", true), key = "repair") {
                            val f = sel[0]; selected = emptySet(); arch.repair(f) { refresh++ }
                        })
                    }
                    if (apks) add(com.multiapp.ui.SelAction(Icons.Rounded.InstallMobile, "Installieren", key = "install") {
                        selected = emptySet(); sel.forEach { f -> Installers.install(ctx, f)?.let { toast(ctx, it) } }
                    })
                    if (kind == "vid") {
                        add(com.multiapp.ui.SelAction(Icons.Rounded.Gif, "Als GIF", enabled = sel.size == 1, key = "gif") { selected = emptySet(); VideoStudio.open(media(), "gif") })
                        add(com.multiapp.ui.SelAction(Icons.Rounded.ContentCut, "Kürzen", enabled = sel.size == 1, key = "trim") { selected = emptySet(); VideoStudio.open(media(), "trim") })
                    }
                    if (toolsOk) add(com.multiapp.ui.SelAction(Icons.Rounded.Build, "Bearbeiten", key = "edit") {
                        selected = emptySet(); nav.jump(Mod.WERKZEUGE, (if (ext == "pdf") "pdf:" else "bild:") + one!!.absolutePath)
                    })
                    if (kind == "img") {
                        add(com.multiapp.ui.SelAction(Icons.Rounded.PictureAsPdf, "Als PDF", key = "pdf") {
                            selected = emptySet()
                            scope.launch {
                                toast(ctx, "PDF wird vorbereitet")
                                val f = withContext(Dispatchers.IO) { com.multiapp.data.Gallery.pdf(ctx, media()) }
                                if (f != null) FileOps.share(ctx, listOf(f)) else toast(ctx, "PDF konnte nicht erstellt werden")
                            }
                        })
                        add(com.multiapp.ui.SelAction(Icons.Rounded.Dashboard, "Collage", enabled = sel.size in 2..9, key = "collage") {
                            selected = emptySet()
                            scope.launch {
                                val u = withContext(Dispatchers.IO) { com.multiapp.data.Gallery.collage(ctx, media()) }
                                toast(ctx, if (u != null) "Collage in Bilder › Collagen gespeichert" else "Collage konnte nicht erstellt werden")
                            }
                        })
                        add(com.multiapp.ui.SelAction(Icons.Rounded.Gif, "Als GIF", enabled = sel.size >= 2, key = "gif") { selected = emptySet(); VideoStudio.open(media(), "gif") })
                    }
                    if (pdfs.size >= 2 && pdfs.size == sel.size) add(com.multiapp.ui.SelAction(Icons.Rounded.Layers, "Zusammenfügen", key = "merge") {
                        selected = emptySet(); nav.jump(Mod.WERKZEUGE, "pdf:" + pdfs.joinToString("\n") { it.absolutePath })
                    })
                }
                val copy = com.multiapp.ui.SelAction(Icons.Rounded.ContentCopy, if (inFolder) "Kopieren" else "Kopieren nach …", key = "copy") {
                    selected = emptySet(); if (inFolder) clip = sel to false else moveTo = sel to false
                }
                val move = com.multiapp.ui.SelAction(if (inFolder) Icons.Rounded.ContentCut else Icons.Rounded.DriveFileMove, if (inFolder) "Verschieben" else "Verschieben nach …", key = "move") {
                    selected = emptySet(); if (inFolder) clip = sel to true else moveTo = sel to true
                }
                // features 19A: straight into the folder of another tab
                val others = if (inFolder && tabsOn) tabs.filterIndexed { i, t -> i != tabAt && t != (view as? FView.Dir)?.dir } else emptyList()
                val tabActs = if (others.isEmpty()) emptyList() else listOf(
                    com.multiapp.ui.SelAction(Icons.Rounded.FileCopy, "In Tab kopieren", key = "tabcopy") {
                        selected = emptySet(); if (others.size == 1) pasteInto(sel, others[0], false) else toTab = sel to false
                    },
                    com.multiapp.ui.SelAction(Icons.Rounded.DriveFileMove, "In Tab verschieben", key = "tabmove") {
                        selected = emptySet(); if (others.size == 1) pasteInto(sel, others[0], true) else toTab = sel to true
                    },
                )
                val common = listOf(
                    com.multiapp.ui.SelAction(Icons.Rounded.DriveFileRenameOutline, "Umbenennen", key = "rename") {
                        if (sel.size == 1) rename = sel.first() else batchRename = sel; selected = emptySet()
                    },
                    com.multiapp.ui.SelAction(Icons.AutoMirrored.Rounded.OpenInNew, "Öffnen mit …", enabled = sel.size == 1 && sel[0].isFile, key = "openwith") {
                        val f = sel[0]; selected = emptySet()
                        if (!FileOps.openWith(ctx, f)) toast(ctx, "Keine App gefunden, die diese Datei öffnet")
                    },
                    com.multiapp.ui.SelAction(Icons.Rounded.FolderZip, "Packen", key = "pack") { pack = sel; selected = emptySet() },
                    com.multiapp.ui.SelAction(Icons.Rounded.Lock, "In den Tresor", enabled = sel.all { it.isFile }, key = "safe") {
                        selected = emptySet(); nav.jump(Mod.TRESOR, "add:" + sel.joinToString("\n") { it.absolutePath })
                    },
                    com.multiapp.ui.SelAction(Icons.Rounded.FolderOpen, "In Dateien zeigen", enabled = !inFolder && sel.size == 1, key = "show") {
                        selected = emptySet(); sel[0].parentFile?.let { enter(it, view) }
                    },
                )
                val fits = own.filter { it.enabled }
                // in a folder copy and move come right after the first own action; elsewhere after all own actions
                // with a second tab open, „In Tab kopieren/verschieben“ stand in front (features 19A)
                val acts = if (inFolder) tabActs + fits.take(1) + listOf(copy, move) + fits.drop(1) + common
                    else if (fits.isEmpty()) listOf(move, copy, common[1]) + common
                    else fits + listOf(move, copy) + common
                com.multiapp.ui.SelBar(acts.distinctBy { it.key }, title = if (sel.size == 1) sel[0].name else "${anz(sel.size, "Element")}",
                    kind = "files:" + kind + if (inFolder) "-dir" else "")
            } else if (extractTo != null && view is FView.Dir) {
                val dir = (view as FView.Dir).dir
                val f = extractTo!!
                Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
                    com.multiapp.ui.WrapRow(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text("${f.name} hierhin entpacken", Modifier.weight(1f).align(Alignment.CenterVertically), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        TextButton(onClick = { extractTo = null }) { Text("Abbrechen") }
                        Button(enabled = !ArchiveJob.running, onClick = {
                            extractTo = null
                            arch.extract(f, into = dir) { d -> refresh++; enter(d, view) }
                        }) { Icon(Icons.Rounded.Unarchive, null); Spacer(Modifier.width(6.dp)); Text("Hier") }
                    }
                }
            } else if (clip != null && view is FView.Dir) {
                val dir = (view as FView.Dir).dir
                Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
                    com.multiapp.ui.WrapRow(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(clip!!.first.size.let { n -> if (n == 1) "1 Element" else "${anz(n, "Element")}" } + if (clip!!.second) " verschieben" else " kopieren",
                            Modifier.weight(1f).align(Alignment.CenterVertically), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        TextButton(onClick = { clip = null }) { Text("Abbrechen") }
                        Button(onClick = {
                            val (files, move) = clip!!
                            clip = null
                            if (CopyJob.running) toast(ctx, "Startet, sobald das laufende Kopieren fertig ist")
                            val c = CopyJob.conflicts(files, dir)
                            if (c.isEmpty()) CopyJob.start(ctx, files, dir, move) { Conflict.KEEP_BOTH }
                            else { pending = files; conflicts = Triple(c, dir, move) }
                        }) { Icon(Icons.Rounded.ContentPaste, null); Spacer(Modifier.width(6.dp)); Text("Hier einfügen") }
                    }
                }
            } else if (Music.current != null) {
                Box(Modifier.navigationBarsPadding()) { MiniPlayer() }
            }
        },
        floatingActionButton = {
            // „+“ offers a new folder or a new empty text file (picked 7A)
            if (view is FView.Dir && selected.isEmpty() && clip == null)
                com.multiapp.ui.AddFabMenu("Neu", listOf(
                    com.multiapp.ui.AddKind(Icons.AutoMirrored.Rounded.NoteAdd, "Neue Datei (.txt)") { newFile = true },
                    com.multiapp.ui.AddKind(Icons.Rounded.CreateNewFolder, "Neuer Ordner") { newFolder = true }), newMenu, { newMenu = it })
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (!access) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = rs(16), modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Für den Dateimanager braucht die App Zugriff auf alle Dateien.")
                        Button(modifier = Modifier.padding(top = 8.dp), onClick = {
                            FileOps.askAccess(ctx) { legacyAsk.launch(FileOps.LEGACY_PERMS) }
                        }) { Text("Zugriff erlauben") }
                    }
                }
            }
            CopyProgress()
            ArchiveProgress()
            find?.let { q ->
                com.multiapp.ui.SearchField(q, { find = it }, if ((view as? FView.Cat)?.cat == Cat.SCREENSHOTS && Store.prefs.shotRead) "Name oder Text im Bild" else "Name suchen", onClose = { find = null })
                if (view is FView.Dir) FileSearchChips(searchOpts, Modifier.padding(bottom = 4.dp))
            }
            when (val v = view) {
                // Dateien may use another tile look than the start page (Einstellungen › Dateien, picked 2B)
                FView.Home -> androidx.compose.runtime.CompositionLocalProvider(com.multiapp.ui.LocalTileStyle provides TileStyle.forPart(com.multiapp.data.TilePart.FILES)) {
                    FilesHome(refresh, access, vols, onDir = { enter(it, FView.Home) }, onCat = { c -> if (c == Cat.DOWNLOADS) openDownloads() else view = FView.Cat(c) }, onNet = { view = FView.Net },
                    onTrash = { view = FView.Trash }, onFile = { openFile(it) }, onAnalysis = { view = FView.Analysis },
                    onScan = { scanning = true }, onScans = { enter(com.multiapp.data.scan.Pipeline.scansDir.apply { mkdirs() }, FView.Home) },
                    onServer = { remoteConf = it }, arrange = arrange, onArrange = { arrange = true }, onRecentAll = { view = FView.Recent })
                }
                FView.Recent -> {
                    val ps = Store.prefs
                    val list by produceState(emptyList<File>(), refresh, access, ps.catSort, ps.catDesc) {
                        value = withContext(Dispatchers.IO) { FileOps.recent(ctx, 200).let { if (ps.catSort == 1 && ps.catDesc) it else FileOps.sorted(it, ps.catSort, ps.catDesc) } }
                    }
                    shownRef[0] = found(list)
                    val rl = found(list)
                    PinchRows(com.multiapp.data.RowArea.FILES, Modifier.fillMaxSize()) { FileList(rl, selected, showPath = true, onClick = { if (selected.isNotEmpty()) selected = selected.toggle(it) else openFile(it) },
                        onLong = { selected = selected + it }, state = memList("recent"), drag = com.multiapp.ui.rememberDragSel(rl, selected) { selected = it }) }
                }
                FView.Net -> NetworkHome { remoteConf = it }
                FView.Analysis -> StorageAnalysis(refresh, selected, onToggle = { f -> selected = if (f in selected) selected - f else selected + f },
                    onShown = { shownRef[0] = it }, onFile = { openFile(it) }, startTab = analysisTab,
                    onAccess = { FileOps.askAccess(ctx) { legacyAsk.launch(FileOps.LEGACY_PERMS) } },
                    onSimilar = { nav.jump(Mod.GALERIE, "similar") })
                is FView.Dir -> {
                    val vr = volRoot(v.dir)
                    // the folder path slides away while scrolling down and comes back when scrolling up
                    val hide = com.multiapp.ui.rememberHideOnScroll()
                    com.multiapp.ui.ScrollAway(hide) {
                        Column {
                            if (tabsOn) FileTabsRow(tabs, tabAt, onPick = { i ->
                                tabs.getOrNull(i)?.let { d -> tabAt = i; entry = null; view = FView.Dir(d); com.multiapp.data.FileTabs.save(ctx, tabs, i) }
                            }, onAdd = {
                                if (tabs.size >= com.multiapp.data.FileTabs.MAX) toast(ctx, "Höchstens ${com.multiapp.data.FileTabs.MAX} Tabs")
                                else { tabs = tabs + v.dir; tabAt = tabs.lastIndex; com.multiapp.data.FileTabs.save(ctx, tabs, tabAt) }
                            }, onClose = { i ->
                                if (tabs.size > 1) {
                                    val l = tabs.toMutableList().also { it.removeAt(i) }
                                    val at = if (i < tabAt || tabAt >= l.size) (tabAt - 1).coerceAtLeast(0) else tabAt
                                    tabs = l; tabAt = at; com.multiapp.data.FileTabs.save(ctx, l, at)
                                    if (i == tabAt || l[at] != v.dir) { entry = null; view = FView.Dir(l[at]) }
                                }
                            })
                            Breadcrumb(v.dir, vr?.root ?: FileOps.root, vr?.name ?: "Speicher") { view = if (it == null) FView.Home else FView.Dir(it) }
                        }
                    }
                    val st = Store.settings
                    // null while loading, so "Leerer Ordner" only shows for folders that really are empty
                    // listed and sorted off the main thread (sorting by size looks into every sub-folder)
                    val loaded by produceState<List<File>?>(null, v.dir, refresh, access, st.showHidden, st.fileSort, st.fileDesc) {
                        value = withContext(Dispatchers.IO) { FileOps.sorted(FileOps.list(v.dir, st.showHidden), st.fileSort, st.fileDesc) }
                    }
                    // „Auch Unterordner“: hits stream in from the folders below, with their path (picked feature 1A)
                    val deepOn = find != null && searchOpts.deep && (!find.isNullOrBlank() || searchOpts.filtered)
                    val deep = if (deepOn) rememberDeepSearch(v.dir, find.orEmpty(), searchOpts, st.showHidden) else null
                    val now = remember(loaded, find) { System.currentTimeMillis() }
                    val files = if (deep != null) deep.files.toList()
                        else found(loaded ?: emptyList()).let { l -> if (find != null && searchOpts.filtered) l.filter { searchOpts.fits(it, now) } else l }
                    shownRef[0] = files
                    // picked look 8A: the same word as the + button; a search without hits offers „Überall suchen“
                    if (loaded?.isEmpty() == true) com.multiapp.ui.EmptyState(Icons.Rounded.FolderOpen, Mod.DATEIEN.color, "Leerer Ordner", "Hier liegt noch nichts. Füge Dateien über „Hier einfügen“ ein.",
                        action = if (clip == null) "+ Neu" else null, onAction = { newMenu = true })
                    else if (loaded != null && files.isEmpty() && deep?.running != true && (!find.isNullOrBlank() || (find != null && searchOpts.filtered))) com.multiapp.ui.EmptyState(androidx.compose.material.icons.Icons.Rounded.SearchOff,
                        MaterialTheme.colorScheme.primary, if (find.isNullOrBlank()) "Nichts gefunden" else "Nichts gefunden für „${find?.trim()}“",
                        if (deep != null) "Gesucht wird im Namen, in diesem Ordner und allen darunter." else "Gesucht wird im Namen. Tipp: „Auch Unterordner“ sucht tiefer.",
                        size = com.multiapp.ui.EmptySize.SEARCH,
                        onSearchAll = com.multiapp.ui.searchAllFor(find))
                    if (deep != null && (deep.running || deep.capped)) Text(
                        if (deep.capped) "Die ersten ${files.size} Treffer · Suche genauer eingrenzen" else "Sucht weiter … ${deep.folders} Ordner",
                        Modifier.padding(horizontal = 20.dp, vertical = 2.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val click = { f: File -> if (selected.isNotEmpty()) selected = selected.toggle(f) else openFile(f) }
                    val drag = com.multiapp.ui.rememberDragSel(files, selected) { selected = it }
                    // picked 3B: the way to WhatsApp's files, which lie seven folders deep
                    val hasWa = remember(refresh, access) { com.multiapp.data.ChatFiles.hasWhatsApp() }
                    val wa = hasWa && v.dir == FileOps.root && find == null && clip == null && extractTo == null
                    val waHead: @Composable () -> Unit = { if (wa) WhatsAppRow { if (selected.isEmpty()) { fromRoot = true; view = FView.Cat(Cat.WHATSAPP) } } }
                    // Download: installers lying right in it whose app is already installed, as a card at the end (off until switched on)
                    val card = Store.prefs.downloadsCard && v.dir == ArchiveOps.downloads
                    val stale by produceState(emptyList<File>(), loaded, card) {
                        value = if (!card) emptyList() else withContext(Dispatchers.IO) {
                            loaded.orEmpty().filter { f -> f.isFile && f.extension.lowercase() in Cat.INSTALL_EXT &&
                                Installers.info(ctx, f)?.status.let { it == ApkInfo.Status.SAME || it == ApkInfo.Status.OLDER } }
                        }
                    }
                    val foot: (@Composable () -> Unit)? = if (stale.isEmpty() || find != null || selected.isNotEmpty() || clip != null || extractTo != null) null else { {
                        CleanCard("${stale.size} alte Installer", "schon installiert · ${fmtSize(stale.sumOf { it.length() })}", "Aufräumen") { selected = stale.toSet() }
                    } }
                    // Download: a file that got a number although its name is free by now, the newest first (picked 2A)
                    val inDownload = v.dir == ArchiveOps.downloads
                    val kept = Store.prefs.keepNumber
                    val numbered by produceState<Pair<File, String>?>(null, loaded, inDownload, kept) {
                        value = if (!inDownload) null else withContext(Dispatchers.IO) {
                            val here = loaded.orEmpty().filter { it.isFile }.associateBy { it.name }
                            com.multiapp.data.FreeName.offers(here.keys.toList()).map { (n, free) -> here.getValue(n) to free }
                                .filter { (f, free) -> f.absolutePath !in kept && !File(f.parentFile, free).exists() }.maxByOrNull { it.first.lastModified() }
                        }
                    }
                    val top: @Composable () -> Unit = {
                        waHead()
                        if (find == null && selected.isEmpty() && clip == null && extractTo == null) numbered?.let { (f, free) ->
                            FreeNameCard(f.name, free, onNo = {
                                // files that are gone don't stay in the list for ever
                                Store.prefs = Store.prefs.copy(keepNumber = kept.filterTo(LinkedHashSet()) { File(it).exists() } + f.absolutePath); Store.save()
                            }) {
                                val to = File(f.parentFile, free)
                                if (!to.exists() && f.renameTo(to)) { notifyRenamed(ctx, listOf(f to to)); toast(ctx, "Umbenannt in „$free“") } else toast(ctx, "Umbenennen fehlgeschlagen")
                                refresh++
                            }
                        }
                    }
                    PinchRows(com.multiapp.data.RowArea.FILES, Modifier.fillMaxSize().nestedScroll(hide.connection), on = deep != null || !st.fileGrid) {
                        val mk = v.memKey()
                        val trash = { f: File -> com.multiapp.ui.trashWithUndo(ctx, listOf(f)) { refresh++ } }
                        if (deep != null) FileList(files, selected, onClick = click, onLong = { selected = selected + it }, drag = drag, onTrash = trash,
                            pathOf = { f -> com.multiapp.data.NameSearch.relPath(v.dir.absolutePath, f.parent).ifEmpty { "Hier" } })
                        else if (st.fileGrid) FileGrid(files, selected, onClick = click, onLong = { selected = selected + it }, head = top, state = memGrid(mk), drag = drag, onTrash = trash, foot = foot)
                        else FileList(files, selected, onClick = click, onLong = { selected = selected + it }, head = top, state = memList(mk), drag = drag, onTrash = trash, foot = foot)
                    }
                }
                is FView.Cat -> {
                    val c = v.cat
                    // all files (picked 3A), the newest ones first right away; a chosen sort applies to the plain list
                    val ps = Store.prefs
                    val plain = !ownView(c)
                    val natural = if (c == Cat.LARGE) ps.catSort == 2 && ps.catDesc else ps.catSort == 1 && ps.catDesc
                    val all by produceState<List<File>?>(null, c, refresh, access, ps.catSort, ps.catDesc) {
                        withContext(Dispatchers.IO) {
                            if (!plain || natural) value = CatQuery.files(ctx, c, limit = 300)
                            val full = CatQuery.files(ctx, c)
                            value = if (!plain || natural) full else FileOps.sorted(full, ps.catSort, ps.catDesc)
                        }
                    }
                    val infos = remember(c) { androidx.compose.runtime.mutableStateMapOf<String, ApkInfo?>() }
                    if (c == Cat.INSTALL || c == Cat.DOWNLOADS) LaunchedEffect(all) {
                        withContext(Dispatchers.IO) {
                            all?.forEach { f ->
                                if (f.extension.lowercase() in Cat.INSTALL_EXT && f.absolutePath !in infos) { val i = Installers.info(ctx, f); withContext(Dispatchers.Main) { infos[f.absolutePath] = i } }
                            }
                        }
                    }
                    // Archive: how many files, and whether a password is needed (read in the background, list only)
                    val sums = remember(c) { androidx.compose.runtime.mutableStateMapOf<String, ArchiveOps.Summary?>() }
                    if (c == Cat.ARCHIVES) LaunchedEffect(all) {
                        withContext(Dispatchers.IO) { all?.forEach { f -> if (f.absolutePath !in sums) { val r = ArchiveOps.summary(f); withContext(Dispatchers.Main) { sums[f.absolutePath] = r } } } }
                    }
                    val own = ownView(c)
                    var storage by remember(c) { mutableStateOf("Alle") }
                    val quick = own && c in QUICK_CHIPS
                    val anyType = if (quick) QUICK_CHIPS[c]!!.first() else "Alle"
                    var type by remember(c, anyType) { mutableStateOf(anyType) }
                    var size by remember(c) { mutableStateOf("Alle") }
                    var app by remember(c) { mutableStateOf("Alle") }
                    var inhalt by remember(c) { mutableStateOf("Alle") }
                    // Screenshots: the app of each one (name, set by hand, or the app that was open) and the text read in it
                    val shots = c == Cat.SCREENSHOTS
                    if (shots) {
                        LaunchedEffect(all) {
                            val l = all ?: return@LaunchedEffect
                            withContext(Dispatchers.IO) {
                                ShotIndex.prepare(ctx)
                                ShotIndex.learnOpen(ctx, l)
                            }
                            ShotIndex.schedule(ctx)
                            withContext(Dispatchers.IO) { ShotIndex.readTexts(ctx, l) }
                        }
                    }
                    val appOf = remember(all, ShotIndex.ready, ShotIndex.manual, ShotIndex.seen) {
                        if (shots) (all ?: emptyList()).associateWith { ShotIndex.appOf(it) } else emptyMap()
                    }
                    val appCounts = remember(appOf) { shotAppCounts(appOf.values) }
                    if (shots) LaunchedEffect(appCounts) { shotKnown = appCounts.map { it.first } }
                    var block by remember(c) { mutableStateOf<com.multiapp.data.Kind?>(null) }
                    val catFiltered = storage != "Alle" || type != anyType || size != "Alle" || app != "Alle" || inhalt != "Alle" || block != null
                    val clear = { storage = "Alle"; type = anyType; size = "Alle"; app = "Alle"; inhalt = "Alle"; block = null }
                    LaunchedEffect(catFiltered) { clearCatFilters = if (catFiltered) clear else null }
                    BackHandler(enabled = catFiltered && find == null && selected.isEmpty()) { clear() }
                    // Neu and Groß: the endings in this very list, most first, next to the groups (picked 6A)
                    val endings = remember(all, c) { if (c == Cat.NEW || c == Cat.LARGE) com.multiapp.data.Endings.count(all.orEmpty().map { it.name }).take(20) else emptyList() }
                    val sections = buildList {
                        add(FilterSection("Speicher", storageOptions(vols), storage) { storage = it })
                        if (!quick) CatQuery.types(c).takeIf { it.isNotEmpty() }?.let { add(FilterSection(if (c == Cat.INSTALL) "Status" else "Typ", listOf("Alle") + it + endings.map { e -> e.first }, type,
                            label = { o -> endings.firstOrNull { e -> e.first == o }?.let { e -> "${e.first} ${e.second}" } ?: o }) { v -> type = v }) }
                        // Screenshots: what they show, guessed from the text read in them (the apps are chips in the row)
                        if (shots && Store.prefs.shotRead) add(FilterSection("Inhalt", listOf("Alle") + com.multiapp.data.ShotApps.KINDS, inhalt) { inhalt = it })
                        add(FilterSection("Größe", listOf("Alle", "Leer", "Unter 1 MB", "Über 10 MB", "Über 100 MB"), size) { size = it })
                    }
                    // the filter row slides away while scrolling down and comes back as soon as you scroll up
                    val hide = com.multiapp.ui.rememberHideOnScroll()
                    com.multiapp.ui.ScrollAway(hide) { FilterBar(sections, tail = {
                        // Screenshots: one chip per app, with its icon and how many, in the same row
                        if (shots && Store.prefs.shotApps && appCounts.isNotEmpty()) shotAppChips(appCounts, app.takeIf { it != "Alle" }) { app = it ?: "Alle" }
                    }) {
                        // quick chips of the own views: Updates / Nicht installiert, ZIP / RAR / 7z / Mit Passwort, Apps / PDF / Bilder / Bücher
                        if (quick) QUICK_CHIPS[c]!!.let { l -> items(l.size) { i -> FilterChip(type == l[i], { type = l[i] }, label = { Text(l[i]) }) } }
                        // the way back to the overview: same name and symbol in E-Books, Dokumente and Audio
                        val toOverview: (() -> Unit)? = when (c) {
                            Cat.EBOOKS -> { { com.multiapp.data.Library.changeUser(ctx, com.multiapp.data.Library.user.copy(asFiles = false)) } }
                            Cat.DOCS -> { { com.multiapp.data.Docs.change(ctx) { u -> u.copy(asFiles = false) } } }
                            Cat.AUDIO -> { { com.multiapp.data.AudioLib.change(ctx) { u -> u.copy(asFiles = false) } } }
                            Cat.IMAGES, Cat.VIDEOS, in OWN_VIEWS -> { { Store.prefs = Store.prefs.copy(catAsFiles = Store.prefs.catAsFiles - c.name); Store.save() } }
                            else -> null
                        }
                        if (toOverview != null && !own) item {
                            FilterChip(false, toOverview, label = { Text("Übersicht") },
                                leadingIcon = { Icon(Icons.Rounded.Dashboard, null, Modifier.size(18.dp)) })
                        }
                    } }
                    // worked out only when the list or a filter changes (each size or storage look is a disk access)
                    val shownAll by remember(all, storage, type, size, app, inhalt, vols, appOf) { androidx.compose.runtime.derivedStateOf { (all ?: emptyList()).filter { f ->
                        val okStorage = storage == "Alle" || storageName(f, vols) == storage
                        val okType = when (type) {
                            "Alle" -> true
                            "Nicht installiert" -> infos[f.absolutePath]?.status == ApkInfo.Status.NOT_INSTALLED
                            "Updates" -> infos[f.absolutePath]?.status == ApkInfo.Status.NEWER
                            "Mit Passwort" -> sums[f.absolutePath]?.locked == true
                            else -> CatQuery.matchesType(type, f)
                        }
                        val len = if (size == "Alle") 0L else f.length()
                        val okSize = when (size) {
                            "Leer" -> len == 0L
                            "Unter 1 MB" -> len < 1_000_000L
                            "Über 10 MB" -> len > 10_000_000L
                            "Über 100 MB" -> len > 100_000_000L
                            else -> true
                        }
                        val okApp = app == "Alle" || appOf[f]?.label == app
                        val okInhalt = inhalt == "Alle" || ShotIndex.textOf(f)?.kinds?.contains(inhalt) == true
                        okStorage && okType && okSize && okApp && okInhalt
                    } } }
                    val shown = shownAll.let { l ->
                        // Screenshots: the search also finds the words in the picture
                        val q = find?.trim()
                        if (shots && !q.isNullOrEmpty()) l.filter { it.name.contains(q, true) || ShotIndex.textOf(it)?.text?.contains(q, true) == true } else found(l)
                    }
                    when {
                        all == null -> Text("Suche Dateien …", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        shown.isEmpty() -> com.multiapp.ui.EmptyState(androidx.compose.material.icons.Icons.Rounded.SearchOff, MaterialTheme.colorScheme.primary, if (find.isNullOrBlank()) "Keine Dateien" else "Nichts gefunden für „${find?.trim()}“",
                            if (find.isNullOrBlank()) "Hier ist nichts, oder der Filter blendet alles aus." else "Gesucht wird im Namen" + if (shots) " und im Text der Bilder." else ".",
                            size = if (find.isNullOrBlank()) com.multiapp.ui.EmptySize.PAGE else com.multiapp.ui.EmptySize.SEARCH,
                            onSearchAll = find?.trim()?.takeIf { it.isNotEmpty() }?.let { w -> { nav.searchEverywhere(w) } })
                    }
                    shownRef[0] = shown
                    val catDrag = com.multiapp.ui.rememberDragSel(shown, selected) { selected = it }
                    val click = { f: File -> if (selected.isNotEmpty()) selected = selected.toggle(f) else openFile(f) }
                    // "Zuletzt geöffnet" on top, as in Audio, Bibliothek and Dokumente (not while filtering or selecting)
                    LaunchedEffect(Unit) { com.multiapp.data.Opened.load(ctx) }
                    val opened = remember(all, com.multiapp.data.Opened.all, Store.archives.size) {
                        // archives: also the ones unpacked or tested, with what was done (picked 2A)
                        if (c == Cat.ARCHIVES) recentArchives(all.orEmpty()) else com.multiapp.data.Opened.recentOf(all.orEmpty())
                    }
                    val withRecent = opened.isNotEmpty() && !catFiltered && selected.isEmpty() && find == null
                    // part of the list, so it scrolls away with it
                    val head: @Composable () -> Unit = {
                        // Archive: Packen / Entpacken … / Testen … for files from elsewhere, and the „Alle testen“ card
                        if (c == Cat.ARCHIVES && own && selected.isEmpty()) Column { ArchiveToolRow(pickers); TestAllCard() }
                        if (withRecent) Column {
                            if (c == Cat.ARCHIVES) RecentArchives(opened, onOpen = { openFile(it) }) else RecentFiles(opened, onOpen = { openFile(it) })
                            Text("Alle ${c.title} · ${shown.size}", Modifier.padding(start = 20.dp, top = 4.dp, bottom = 2.dp),
                                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    // Neu, Downloads and WhatsApp follow the choice between Liste and Raster too
                    val days = own && c in DAY_VIEWS
                    val asGrid = Store.settings.fileGrid && (days || !own && c != Cat.INSTALL)
                    PinchRows(com.multiapp.data.RowArea.FILES, Modifier.fillMaxSize().nestedScroll(hide.connection), on = !asGrid && !(own && c == Cat.SCREENSHOTS)) {
                    val long = { f: File -> selected = selected.toggle(f) }
                    val now = System.currentTimeMillis()
                    if (own) when (c) {
                        Cat.INSTALL -> InstallerCards(shown, infos, selected, click, long, head, onInstall = { f -> Installers.install(ctx, f)?.let { toast(ctx, it) } }) { pkg ->
                            if (!Installers.launch(ctx, pkg)) toast(ctx, "Diese App hat keinen Startbildschirm")
                        }
                        Cat.ARCHIVES -> ArchiveRows(shown, sums, selected, click, long, head, onAct = { f, a ->
                            when (a) {
                                ArchiveAct.VIEW -> openFile(f)
                                ArchiveAct.EXTRACT_TO -> { extractTo = f; enter(f.parentFile ?: FileOps.root, view); toast(ctx, "Ordner wählen, dann „Hier“") }
                                ArchiveAct.TEST -> arch.test(f)
                                ArchiveAct.SHARE -> FileOps.share(ctx, listOf(f))
                                ArchiveAct.SAFE -> nav.jump(Mod.TRESOR, "add:${f.absolutePath}")
                            }
                        }) { f ->
                            toast(ctx, "Entpacke ${f.name} …")
                            arch.extract(f) { d -> refresh++; enter(d, view) }
                        }
                        Cat.SCREENSHOTS -> {
                            val p = Store.prefs
                            val old = remember(shown, p.shotOldDays) { shown.filter { it.lastModified() < now - p.shotOldDays * 86_400_000L } }
                            val q = find?.trim()?.takeIf { it.length >= 2 }
                            ShotGrid(shown, icon = if (p.shotApps && p.shotIcon) { f -> appOf[f] } else null, app = { f -> appOf[f] },
                                note = if (q != null) { f -> ShotIndex.snippet(f, q) } else null, selected = selected, onClick = click, onLong = long, top = {
                                Column {
                                    head()
                                    ShotIndex.reading?.takeIf { q != null || inhalt != "Alle" }?.let { r ->
                                        Text("Text in Screenshots wird gelesen (auf dem Handy) · $r", Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (p.shotClean && old.isNotEmpty() && selected.isEmpty())
                                        CleanCard("${old.size} Screenshots älter als ${ageText(p.shotOldDays)}", "${fmtSize(old.sumOf { it.length() })} · ansehen und aufräumen", "Prüfen") { selected = old.toSet() }
                                }
                            })
                        }
                        Cat.NEW -> DayList(shown, { dayBucket(it.lastModified(), "Diese Woche") }, selected, click, long,
                            sub = { f -> fmtSize(f.length()) + if (com.multiapp.data.ChatFiles.origin(f.absolutePath) == null) " · ${f.parentFile?.name ?: ""}" else "" },
                            origin = { f -> com.multiapp.data.ChatFiles.origin(f.absolutePath) }, head = head, grid = asGrid)
                        Cat.WHATSAPP -> DayList(shown, { dayBucket(it.lastModified(), fmtDate(it.lastModified())) }, selected, click, long,
                            sub = { f -> fmtSize(f.length()) + " · " + if (com.multiapp.data.ChatFiles.sent(f.absolutePath)) "Gesendet" else "Empfangen" }, head = head, grid = asGrid)
                        Cat.DOWNLOADS -> {
                            val stale = shown.filter { f -> infos[f.absolutePath]?.status.let { it == ApkInfo.Status.SAME || it == ApkInfo.Status.OLDER } }
                            val clean: @Composable () -> Unit = {
                                CleanCard("${stale.size} alte Installer", "schon installiert · ${fmtSize(stale.sumOf { it.length() })}", "Aufräumen") { selected = stale.toSet() }
                            }
                            DayList(shown, { dayBucket(it.lastModified(), "Älter") }, selected, click, long,
                                sub = { f -> fmtSize(f.length()) + (f.parentFile?.takeIf { it != ArchiveOps.downloads }?.let { " · ${it.name}" } ?: "") }, head = head, grid = asGrid,
                                footer = clean.takeIf { stale.isNotEmpty() && selected.isEmpty() })
                        }
                        Cat.LARGE -> {
                            if (Store.prefs.largeBlocks) {
                                val l = block?.let { k -> shown.filter { FileOps.kind(it) == k } } ?: shown
                                SizeBars(l, selected, click, long) { SizeBlocks(shown, block) { block = it } }
                            } else SizeBars(shown, selected, click, long)
                        }
                        else -> {}
                    }
                    else if (c == Cat.INSTALL) InstallerList(shown, infos, selected, onClick = click, onLong = { selected = selected.toggle(it) }, head = head) { f ->
                        Installers.install(ctx, f)?.let { toast(ctx, it) }
                    }
                    else if (Store.settings.fileGrid) FileGrid(shown, selected, onClick = click, onLong = { selected = selected + it }, head = head,
                        state = memGrid(v.memKey()), drag = catDrag)
                    else FileList(shown, selected, showPath = true, onClick = click, onLong = { selected = selected + it }, head = head,
                        state = memList(v.memKey()), drag = catDrag)
                    }
                }
                FView.Trash -> {}
            }
        }
    }

    props?.let { f -> PropertiesSheet(f) { props = null } }
    linkFile?.let { f -> LinksSheet(com.multiapp.data.Links.End.file(f), nav) { linkFile = null; selected = emptySet() } }
    moveTo?.let { (l, mv) -> MoveToSheet(l, mv, onDismiss = { moveTo = null }) { refresh++ } }
    toTab?.let { (files, move) ->
        val cur = (view as? FView.Dir)?.dir
        // one way to pick (re-check 15A): the choice sheet from the bottom
        com.multiapp.ui.ChoiceSheet(
            title = if (move) "In welchen Tab verschieben?" else "In welchen Tab kopieren?",
            options = tabs.filterIndexed { i, t -> i != tabAt && t != cur }.map { t ->
                com.multiapp.ui.Choice(t, com.multiapp.data.FileTabs.label(t), Icons.Rounded.Folder)
            },
            selected = null,
            onDismiss = { toTab = null },
        ) { t -> pasteInto(files, t, move) }
    }
    conflicts?.let { (c, dir, move) ->
        ConflictDialog(c, dir, onCancel = { conflicts = null }) { choice ->
            conflicts = null
            CopyJob.start(ctx, pending, dir, move) { f -> choice[f.name] ?: Conflict.KEEP_BOTH }
        }
    }
    if (newFolder) NameDialog("Neuer Ordner", "", check = { n -> val d = (view as? FView.Dir)?.dir
        when { n.contains('/') -> "Der Name darf kein „/“ enthalten"; d != null && File(d, n).exists() -> "„$n“ gibt es hier schon"; else -> null } }) { name ->
        newFolder = false
        val v = view
        if (!name.isNullOrBlank() && v is FView.Dir) {
            if (File(v.dir, name.trim()).mkdirs()) refresh++ else toast(ctx, "Ordner konnte nicht erstellt werden")
        }
    }
    if (newFile) NameDialog("Neue Datei", "Neu.txt", check = { raw -> val d = (view as? FView.Dir)?.dir
        val n = if (!raw.contains('.')) "$raw.txt" else raw
        when { n.contains('/') -> "Der Name darf kein „/“ enthalten"; d != null && File(d, n).exists() -> "„$n“ gibt es hier schon"; else -> null } }) { name ->
        newFile = false
        val v = view
        val n = name?.trim().orEmpty().let { if (it.isNotEmpty() && !it.contains('.')) "$it.txt" else it }
        if (n.isNotEmpty() && v is FView.Dir) when {
            n.contains('/') -> toast(ctx, "Der Name darf kein „/“ enthalten")
            File(v.dir, n).exists() -> toast(ctx, "„$n“ gibt es hier schon")
            else -> if (runCatching { File(v.dir, n).createNewFile() }.getOrDefault(false)) refresh++ else toast(ctx, "Datei konnte nicht erstellt werden")
        }
    }
    batchRename?.let { files ->
        BatchRenameDialog(files, onDismiss = { batchRename = null }) { done ->
            refresh++
            if (done.isNotEmpty()) com.multiapp.ui.Undo.show(if (done.size == 1) "1 Element umbenannt" else "${anz(done.size, "Element")} umbenannt") {
                scope.launch { withContext(Dispatchers.IO) { undoBatchRename(ctx, done) }; refresh++ }
            }
        }
    }
    rename?.let { f ->
        FileNameDialog(f) { name ->
            rename = null
            val n = name?.trim().orEmpty()
            when {
                n.isEmpty() || n == f.name -> {}
                n.contains('/') || n == "." || n == ".." -> toast(ctx, "Der Name darf kein „/“ enthalten")
                // same name in other case: the storage treats it as the same file, so rename directly
                !n.equals(f.name, ignoreCase = true) && File(f.parentFile, n).exists() -> renameClash = f to n
                else -> { val to = File(f.parentFile, n); if (f.renameTo(to)) { notifyRenamed(ctx, listOf(f to to)); refresh++ } else toast(ctx, "Umbenennen fehlgeschlagen") }
            }
        }
    }
    renameClash?.let { (f, n) ->
        // never overwrite silently: ask, the replaced file goes to the Papierkorb
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { renameClash = null },
            title = { Text("„$n“ gibt es schon") },
            text = { Text("In diesem Ordner gibt es schon eine Datei mit diesem Namen.") },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        renameClash = null
                        val dest = ArchiveOps.uniqueFile(f.parentFile ?: return@TextButton, n)
                        if (f.renameTo(dest)) { notifyRenamed(ctx, listOf(f to dest)); refresh++ } else toast(ctx, "Umbenennen fehlgeschlagen")
                    }) { Text("Beide behalten") }
                    TextButton(onClick = {
                        renameClash = null
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                val old = File(f.parentFile, n)
                                com.multiapp.data.FileTrash.moveToTrash(ctx, old) && f.renameTo(old)
                            }
                            if (ok) { notifyRenamed(ctx, listOf(f to File(f.parentFile, n))); refresh++ } else toast(ctx, "Umbenennen fehlgeschlagen")
                        }
                    }) { Text("Ersetzen") }
                }
            },
            dismissButton = { TextButton(onClick = { renameClash = null }) { Text("Abbrechen") } },
        )
    }
    ArchiveDialogs(arch) { refresh++ }
    pack?.let { files ->
        PackDialog(files.first().nameWithoutExtension.let { if (files.size > 1) (files.first().parentFile?.name ?: it) else it },
            onDismiss = { pack = null }) { name, pw, fmt ->
            pack = null
            val dir = files.first().parentFile ?: ArchiveOps.downloads
            val dest = ArchiveOps.uniqueFile(dir, "$name.${fmt.ext}")
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { ArchiveOps.packFiles(files, dest, pw, fmt) } }
                toast(ctx, r.fold({ "${dest.name} erstellt" }, { "Packen fehlgeschlagen: ${com.multiapp.data.ErrorText.of(it)}" })); refresh++
            }
        }
    }
    if (emptyTrash) ConfirmDialog("Papierkorb leeren?", "${anz(com.multiapp.data.FileTrash.items.size, "Element")} ${com.multiapp.ui.wird(com.multiapp.data.FileTrash.items.size)} endgültig gelöscht. Das kann nicht rückgängig gemacht werden.",
        onDismiss = { emptyTrash = false }) {
        val all = com.multiapp.data.FileTrash.items.toList()
        trashBusy = true
        scope.launch {
            withContext(Dispatchers.IO) { all.forEach { runCatching { com.multiapp.data.FileTrash.deleteForever(ctx, it) } } }
            trashBusy = false
        }
    }
    forever?.let { item ->
        ConfirmDialog("Endgültig löschen?", "„${item.title}“ wird endgültig gelöscht. Das kann nicht rückgängig gemacht werden.",
            onDismiss = { forever = null }) {
            trashBusy = true
            scope.launch {
                withContext(Dispatchers.IO) { runCatching { com.multiapp.data.FileTrash.deleteForever(ctx, item) } }
                trashBusy = false
            }
        }
    }
}

private fun Set<File>.toggle(f: File) = if (f in this) this - f else this + f

/** First row of „Interner Speicher“: opens the page with WhatsApp's files (picked 3B). */
@Composable
private fun WhatsAppRow(onClick: () -> Unit) {
    val info = FilesLayout.info(Cat.WHATSAPP.name) ?: return
    val row = rowLook(com.multiapp.data.RowArea.FILES)
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = row.pad(8)), verticalAlignment = Alignment.CenterVertically) {
        IconTile(info.icon, info.color, row.icon(38))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text("WhatsApp-Dateien", style = row.title)
            Text("Dokumente, Bilder, Videos, Sprache", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Breadcrumb(dir: File, root: File, rootName: String, onGo: (File?) -> Unit) {
    val parts = mutableListOf<File>()
    var d: File? = dir
    while (d != null && d.absolutePath.startsWith(root.absolutePath)) { parts.add(0, d); if (d == root) break; d = d.parentFile }
    // the path follows you: the open folder is always in view at the end (picked 3A)
    val row = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(dir) { runCatching { row.scrollToItem(parts.size) } }
    LazyRow(state = row, contentPadding = PaddingValues(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        item {
            IconButton(onClick = { onGo(null) }) { Icon(Icons.Rounded.Home, "Dateien-Start", tint = Mod.DATEIEN.color) }
        }
        itemsIndexed(parts) { i, p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(if (p == root) rootName else p.name, Modifier.clip(rs(8)).clickable { onGo(p) }.padding(6.dp),
                    fontWeight = if (i == parts.lastIndex) FontWeight.Medium else FontWeight.Normal,
                    color = if (i == parts.lastIndex) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** TalkBack actions on a file row or tile (picked look 16A): Auswählen, Teilen, In den Papierkorb. */
private fun Modifier.fileActions(ctx: android.content.Context, f: File, onLong: (File) -> Unit, onTrash: ((File) -> Unit)?): Modifier = rowActions(
    "Auswählen" to { onLong(f) },
    "Teilen" to (if (f.isDirectory) null else ({ FileOps.share(ctx, listOf(f)) })),
    "In den Papierkorb" to onTrash?.let { t -> { t(f) } },
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileList(files: List<File>, selected: Set<File>, showPath: Boolean = false, onClick: (File) -> Unit, onLong: (File) -> Unit, head: @Composable () -> Unit = {},
                     state: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(), drag: com.multiapp.ui.DragSel? = null,
                     onTrash: ((File) -> Unit)? = null, pathOf: ((File) -> String)? = null, foot: (@Composable () -> Unit)? = null) {
    val ctx = LocalContext.current
    val idx = remember(files) { files.withIndex().associate { it.value.absolutePath to it.index } }
    val row = rowLook(com.multiapp.data.RowArea.FILES)
    LazyColumn(Modifier.dragSelectList(state, drag) { k -> idx[k] }, state = state, contentPadding = PaddingValues(bottom = 96.dp)) {
        item(key = "head") { head() }
        items(files, key = { it.absolutePath }) { f ->
            val sel = f in selected
            Row(
                // picked look 15A: rows glide into place; 16A: TalkBack reads the row at once and offers its actions
                Modifier.listMove(this).fillMaxWidth().combinedClickable(onClick = { onClick(f) }, onLongClick = { onLong(f) })
                    .fileActions(ctx, f, onLong, onTrash)
                    .fileSelected(sel)
                    .padding(horizontal = if (sel && com.multiapp.ui.listCards()) 8.dp else 16.dp, vertical = row.pad(8)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (f.isDirectory) IconTile(Icons.Rounded.Folder, com.multiapp.ui.FolderYellow, row.icon(38))
                else Thumb(f, row.icon(38))
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(f.name, maxLines = if (row.compact) 1 else 2, overflow = TextOverflow.Ellipsis, style = row.title)
                    val read = if (f.isDirectory) null else com.multiapp.data.Reading.version.let { com.multiapp.data.Reading.progress(f.absolutePath) }
                    val sub = if (f.isDirectory) anz(f.list()?.size ?: 0, "Element") else "${fmtSize(f.length())} · ${fmtDate(f.lastModified())}" +
                        (read?.let { p -> if (p >= .985f) " · gelesen" else " · ${(p * 100).toInt()} % gelesen" } ?: "")
                    // deep search: where it lies below the searched folder, on its own line
                    if (pathOf != null) Text(pathOf(f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!row.compact) Text(if (showPath) "$sub · ${f.parentFile?.name}" else sub, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                if (row.compact) RowEnd(if (f.isDirectory) "${f.list()?.size ?: 0}" else fmtSize(f.length()))
                // while selecting, every row shows a circle (the same in every list)
                if (selected.isNotEmpty()) com.multiapp.ui.SelCircle(sel, Modifier.padding(start = 8.dp))
            }
        }
        if (foot != null) item(key = "foot") { foot() }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun FilesHome(refresh: Int, access: Boolean, vols: List<Volume>, onDir: (File) -> Unit, onCat: (Cat) -> Unit, onNet: () -> Unit, onTrash: () -> Unit, onFile: (File) -> Unit, onAnalysis: () -> Unit,
                      onScan: () -> Unit, onScans: () -> Unit, onServer: (com.multiapp.data.net.ServerConf) -> Unit = {},
                      arrange: Boolean = false, onArrange: () -> Unit = {}, onRecentAll: () -> Unit = {}) {
    val ctx = LocalContext.current
    val p = Store.prefs
    // Kachel-Stil: TODAY draws the overview as before; A, B and C draw it as tiles (the arrangement decides tiles per row and recent count)
    val ts = TileStyle.forPart(com.multiapp.data.TilePart.FILES)
    val look = ts.files
    val styled = look != FilesArrangement.TODAY
    val recentN = if (styled) ts.recentFiles else p.filesRecent
    // storages in one place (one tile or tiles side by side) as with "Speicher kompakt"
    val merged = p.filesCompact || styled
    val usage by produceState(emptyMap<Kind, Long>(), refresh, access) { value = withContext(Dispatchers.IO) { FileOps.usage(ctx) } }
    val recent by produceState(emptyList<File>(), refresh, access, recentN) { value = withContext(Dispatchers.IO) { FileOps.recent(ctx, recentN) } }
    val st = remember(refresh) { runCatching { StatFs(FileOps.root.path) }.getOrNull() }
    val total = st?.totalBytes ?: 1L
    val used = total - (st?.availableBytes ?: 0L)
    val removable = vols.filter { it.removable }
    val parts = FilesLayout.parts(p, vols)
    // in arrange mode a tap does not open anything; a long press anywhere starts arranging
    val longPress: (() -> Unit)? = if (arrange) null else onArrange
    var cloudOpen by remember { mutableStateOf<String?>(null) }
    fun go(f: () -> Unit) { if (!arrange) f() }
    fun shown(k: String) = arrange || k !in FilesLayout.hidden(p)

    @Composable
    fun ArrangeBar(k: String, handle: @Composable () -> Unit) {
        val hid = k in FilesLayout.hidden(p)
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(FilesLayout.partIcon(k, vols), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Text(FilesLayout.partName(k, vols) + if (hid) " (ausgeblendet)" else "", Modifier.weight(1f).padding(start = 8.dp),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton(onClick = { FilesLayout.toggle(k) }, modifier = Modifier.size(36.dp)) {
                Icon(if (hid) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (hid) "Einblenden" else "Ausblenden")
            }
            handle()
        }
    }

    @Composable
    fun InternalCard() {
        Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(rs(18))
                .combinedClickable(onLongClick = longPress) { go { onDir(FileOps.root) } }) {
            Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 2.dp)) {
                com.multiapp.ui.WrapRow(Modifier.fillMaxWidth().padding(end = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Interner Speicher", Modifier.padding(end = 8.dp), fontWeight = FontWeight.Medium)
                    Text("${fmtSize(used)} / ${fmtSize(total)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val kinds = listOf(Kind.IMAGE, Kind.VIDEO, Kind.AUDIO, Kind.DOC, Kind.APK, Kind.ARCHIVE).map { it to (usage[it] ?: 0L) }
                val other = (used - kinds.sumOf { it.second }).coerceAtLeast(0)
                Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp).height(10.dp).clip(rs(5)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    kinds.forEach { (k, b) -> if (b > 0) Box(Modifier.weight(b.toFloat() / total).fillMaxHeight().background(kindIcon(k).second)) }
                    if (other > 0) Box(Modifier.weight(other.toFloat() / total).fillMaxHeight().background(Color(0xFF9E9E9E)))
                    val free = (total - used).coerceAtLeast(1)
                    Box(Modifier.weight(free.toFloat() / total))
                }
                com.multiapp.ui.WrapRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${fmtSize((total - used).coerceAtLeast(0))} frei", Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { go(onAnalysis) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Rounded.Insights, null, Modifier.size(18.dp)); Text(" Analysieren")
                    }
                }
            }
        }
    }

    @Composable
    fun VolumeCard(v: Volume) {
        val tot = maxOf(1L, v.total)
        val usedV = tot - v.free
        Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(rs(18))
                .combinedClickable(onLongClick = longPress) { go { onDir(v.root) } }) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (v.usb) Icons.Rounded.Usb else Icons.Rounded.SdCard, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        Text(v.name, fontWeight = FontWeight.Medium, maxLines = 1)
                        Text("${fmtSize(v.free)} frei von ${fmtSize(tot)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    // Android lets only its own settings unmount a volume: open them there.
                    TextButton(onClick = { go { runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) } } }) {
                        Icon(Icons.Rounded.Eject, null, Modifier.size(18.dp)); Text(" Auswerfen")
                    }
                }
                Box(Modifier.fillMaxWidth().padding(top = 10.dp).height(10.dp).clip(rs(5)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Box(Modifier.fillMaxWidth(usedV.toFloat() / tot).fillMaxHeight().background(if (v.usb) Color(0xFFFFB68A) else Color(0xFF8FD6A6)))
                }
            }
        }
    }

    /** "Speicher kompakt": every storage that is not hidden in one card, a bar each. */
    @Composable
    fun CompactStorage() {
        val showInt = shown(FilesLayout.INT) && FilesLayout.INT !in p.filesHidden
        val vs = removable.filter { FilesLayout.vol(it) !in p.filesHidden }
        if (!showInt && vs.isEmpty()) return
        Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
            Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 2.dp)) {
                @Composable
                fun Line(icon: ImageVector, name: String, free: Long, tot: Long, color: Color, root: File) {
                    Row(Modifier.fillMaxWidth().clip(rs(8)).combinedClickable(onLongClick = longPress) { go { onDir(root) } }.padding(vertical = 6.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(name, Modifier.width(96.dp).padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.weight(1f).height(8.dp).clip(rs(4)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                            Box(Modifier.fillMaxWidth(((tot - free).toFloat() / maxOf(1L, tot)).coerceIn(0f, 1f)).fillMaxHeight().background(color))
                        }
                        Text("${fmtSize(free)} frei", Modifier.width(86.dp).padding(start = 8.dp), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                }
                if (showInt) Line(Icons.Rounded.PhoneAndroid, "Intern", (total - used).coerceAtLeast(0), total, Color(0xFF4CAF50), FileOps.root)
                vs.forEach { v -> Line(if (v.usb) Icons.Rounded.Usb else Icons.Rounded.SdCard, v.name, v.free, v.total, if (v.usb) Color(0xFFFFB68A) else Color(0xFF8FD6A6), v.root) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { go(onAnalysis) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Rounded.Insights, null, Modifier.size(18.dp)); Text(" Analysieren")
                    }
                    if (vs.isNotEmpty()) TextButton(onClick = { go { runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) } } },
                        contentPadding = PaddingValues(horizontal = 8.dp)) { Icon(Icons.Rounded.Eject, null, Modifier.size(18.dp)); Text(" Auswerfen") }
                }
            }
        }
    }

    @Composable
    fun Tiles() {
        // every type across internal storage and SD card, with how many files each has
        // the WhatsApp folders are only counted while their tile is on
        val cats = Cat.entries.filter { it != Cat.WHATSAPP || p.filesWa && com.multiapp.data.ChatFiles.hasWhatsApp() }
        val counts by produceState(emptyMap<Cat, Int>(), refresh, access, p.filesWa) {
            value = withContext(Dispatchers.IO) { cats.associateWith { CatQuery.count(ctx, it) } }
        }
        val keys = FilesLayout.shownTiles(p).filter { shown(it) }
        // A, B and C: four per row (the arrangement decides); A and B draw each tile in the Kachel-Stil, C keeps the bright symbols, smaller
        val per = if (styled) 4 else p.filesPerRow
        val size = if (look == FilesArrangement.C) 44.dp else when (per) { 3 -> 52.dp; 5 -> 40.dp; else -> 46.dp }
        val boxed = look == FilesArrangement.A || look == FilesArrangement.B
        val shape = if (boxed) ts.tileShape(if (look == FilesArrangement.A) 16 else 18) else rs(14)
        val between = if (boxed) ts.gap else 0.dp
        // dragging a tile (arrange mode): where each tile is, which one moves and how far
        val bounds = remember { mutableMapOf<String, androidx.compose.ui.geometry.Rect>() }
        var drag by remember { mutableStateOf<String?>(null) }
        var off by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
        fun target(): String? {
            val b = bounds[drag ?: return null] ?: return null
            val c = b.center + off
            return bounds.entries.firstOrNull { it.key != drag && it.key in keys && it.value.contains(c) }?.key
        }
        val over = if (drag != null) target() else null
        Column(if (styled) Modifier.padding(horizontal = ts.pagePad, vertical = ts.gap / 2) else Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(between)) {
            keys.chunked(per).forEach { row ->
                Row(Modifier.fillMaxWidth().zIndex(if (drag in row) 1f else 0f), horizontalArrangement = Arrangement.spacedBy(between)) {
                    row.forEach { k ->
                        val info = FilesLayout.info(k) ?: return@forEach
                        val hid = k in FilesLayout.hidden(p)
                        val moving = drag == k
                        val sub = when (k) {
                            FilesLayout.TRASH -> com.multiapp.data.FileTrash.items.size.toString()
                            FilesLayout.SCAN -> "Meine Scans"
                            FilesLayout.NET -> "${Store.servers.size} Server"
                            else -> runCatching { Cat.valueOf(k) }.getOrNull()?.let { counts[it]?.toString() } ?: ""
                        }
                        Column(Modifier.weight(1f)
                            .onGloballyPositioned { bounds[k] = it.boundsInRoot() }
                            .zIndex(if (moving) 1f else 0f)
                            .graphicsLayer {
                                if (moving) { translationX = off.x; translationY = off.y; scaleX = 1.12f; scaleY = 1.12f }
                                alpha = if (hid) .4f else 1f
                            }
                            .then(if (arrange) Modifier.pointerInput(k) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { drag = k; off = androidx.compose.ui.geometry.Offset.Zero },
                                    onDragEnd = {
                                        val t = target()
                                        if (t != null) { val all = FilesLayout.shownTiles(Store.prefs); FilesLayout.moveTile(all.indexOf(k), all.indexOf(t)) }
                                        drag = null; off = androidx.compose.ui.geometry.Offset.Zero
                                    },
                                    onDragCancel = { drag = null; off = androidx.compose.ui.geometry.Offset.Zero },
                                ) { ch, amount -> ch.consume(); off += amount }
                            } else Modifier)
                            .then(if (boxed) Modifier.tileBack(info.color, shape) else Modifier)
                            .clip(shape)
                            .then(if (over == k) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
                            .combinedClickable(onLongClick = longPress) {
                                if (!arrange) com.multiapp.data.ByUse.count(com.multiapp.data.ByUse.FILES, k)
                                if (arrange) FilesLayout.toggle(k) else when (k) {
                                    FilesLayout.TRASH -> onTrash()
                                    FilesLayout.SCAN -> onScan()
                                    FilesLayout.NET -> onNet()
                                    else -> runCatching { Cat.valueOf(k) }.getOrNull()?.let(onCat)
                                }
                            }.then(when (look) {
                                FilesArrangement.A -> Modifier.padding(start = 7.dp, end = 8.dp, top = 7.dp, bottom = 6.dp)
                                FilesArrangement.C -> Modifier.padding(vertical = 5.dp)
                                else -> Modifier.padding(vertical = 8.dp)
                            }), horizontalAlignment = if (look == FilesArrangement.A) Alignment.Start else Alignment.CenterHorizontally) {
                            @Composable
                            fun Eye() {
                                Box(Modifier.size(22.dp).clip(CircleShape)
                                    .background(if (hid) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                                    Icon(if (hid) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (hid) "Einblenden" else "Ausblenden",
                                        Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onPrimary)
                                }
                            }
                            if (look == FilesArrangement.A) {
                                // A: symbol left, the count big on the right, the name small below
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    StyleSymbol(info.icon, info.color, 28.dp)
                                    Spacer(Modifier.weight(1f))
                                    if (arrange) Eye()
                                    else if (p.filesCounts && sub.isNotEmpty() && sub.all { it.isDigit() })
                                        Text(sub, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                                com.multiapp.ui.FitText(info.title, Modifier.fillMaxWidth().padding(top = 5.dp), style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Start, fontWeight = FontWeight.Medium)
                            } else if (look == FilesArrangement.B) {
                                // B: symbol on top, name and count under it
                                Box {
                                    StyleSymbol(info.icon, info.color, 34.dp)
                                    if (arrange) Box(Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-4).dp)) { Eye() }
                                }
                                com.multiapp.ui.FitText(info.title, Modifier.fillMaxWidth().padding(top = 5.dp, start = 3.dp, end = 3.dp),
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp), fontWeight = FontWeight.SemiBold,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                if (p.filesCounts) Text(sub.ifEmpty { " " }, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            } else {
                            Box {
                                IconTile(info.icon, info.color, size)
                                if (arrange) Box(Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-6).dp).size(22.dp).clip(CircleShape)
                                    .background(if (hid) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                                    Icon(if (hid) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (hid) "Einblenden" else "Ausblenden",
                                        Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onPrimary)
                                }
                            }
                            com.multiapp.ui.FitText(info.title, Modifier.fillMaxWidth().padding(top = 5.dp, start = 2.dp, end = 2.dp), style = MaterialTheme.typography.labelMedium,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            if (p.filesCounts) Text(sub.ifEmpty { " " }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                    repeat(per - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }

    @Composable
    fun Tools() {
        val showScan = shown(FilesLayout.SCAN)
        val showNet = shown(FilesLayout.NET)
        if (!showScan && !showNet) return
        // Scannen and Netzwerk side by side; one alone fills the row
        val stack = com.multiapp.ui.textGrow() > 1.4f
        (if (stack && showScan && showNet) listOf(true to false, false to true) else listOf(showScan to showNet)).forEach { (showScan, showNet) ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val netOn = com.multiapp.data.net.ShareService.ftpOn || com.multiapp.data.net.ShareService.webOn
            if (showScan) Surface(shape = rs(18), color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.weight(1f).graphicsLayer { alpha = if (FilesLayout.SCAN in p.filesHidden) .4f else 1f }) {
                Row(Modifier.combinedClickable(onLongClick = longPress) { if (arrange) FilesLayout.toggle(FilesLayout.SCAN) else onScan() }
                    .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DocumentScanner, null, Modifier.size(26.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text("Scannen", fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        Text("Meine Scans", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = .8f),
                            modifier = Modifier.clip(rs(6)).clickable { go(onScans) })
                    }
                    if (arrange) Icon(if (FilesLayout.SCAN in p.filesHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null, Modifier.padding(end = 8.dp).size(20.dp))
                }
            }
            if (showNet) Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier.weight(1f).graphicsLayer { alpha = if (FilesLayout.NET in p.filesHidden) .4f else 1f }) {
                Row(Modifier.combinedClickable(onLongClick = longPress) { if (arrange) FilesLayout.toggle(FilesLayout.NET) else onNet() }
                    .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lan, null, Modifier.size(26.dp), tint = Color(0xFF3D8BD9))
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text("Netzwerk", fontWeight = FontWeight.Medium)
                        Text(if (netOn) "Übertragung an" else "${Store.servers.size} Server · PC",
                            style = MaterialTheme.typography.bodySmall, color = if (netOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    if (arrange) Icon(if (FilesLayout.NET in p.filesHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null, Modifier.padding(end = 8.dp).size(20.dp))
                }
            }
        }
        }
    }

    // ---------- Kachel-Stil (A, B, C): storages, Scannen/Netzwerk and Zuletzt as tiles ----------

    /** One storage as the styled overview shows it. */
    class Store1(val key: String, val icon: ImageVector, val color: Color, val name: String, val free: Long, val tot: Long, val root: File, val vol: Volume?)

    fun storages(): List<Store1> {
        val out = mutableListOf<Store1>()
        if (shown(FilesLayout.INT) && FilesLayout.INT !in p.filesHidden)
            out += Store1(FilesLayout.INT, Icons.Rounded.PhoneAndroid, Color(0xFFD9622B), "Interner Speicher", (total - used).coerceAtLeast(0), total, FileOps.root, null)
        removable.filter { FilesLayout.vol(it) !in p.filesHidden }.forEach { v ->
            out += Store1(FilesLayout.vol(v), if (v.usb) Icons.Rounded.Usb else Icons.Rounded.SdCard, if (v.usb) Color(0xFFEF6C00) else Color(0xFF3F8F3A),
                v.name, v.free, maxOf(1L, v.total), v.root, v)
        }
        return out
    }

    /** The usage bar: by kind for the internal storage, one colour for a card or stick. */
    @Composable
    fun Bar(s: Store1, h: androidx.compose.ui.unit.Dp) {
        Row(Modifier.fillMaxWidth().height(h).clip(rs(h.value.toInt() / 2)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            if (s.vol == null) {
                val kinds = listOf(Kind.IMAGE, Kind.VIDEO, Kind.AUDIO, Kind.DOC, Kind.APK, Kind.ARCHIVE).map { it to (usage[it] ?: 0L) }
                val other = (used - kinds.sumOf { it.second }).coerceAtLeast(0)
                kinds.forEach { (k, b) -> if (b > 0) Box(Modifier.weight(b.toFloat() / total).fillMaxHeight().background(kindIcon(k).second)) }
                if (other > 0) Box(Modifier.weight(other.toFloat() / total).fillMaxHeight().background(Color(0xFF9E9E9E)))
                Box(Modifier.weight((total - used).coerceAtLeast(1).toFloat() / total))
            } else {
                val u = ((s.tot - s.free).toFloat() / s.tot).coerceIn(0f, 1f)
                if (u > 0f) Box(Modifier.weight(u).fillMaxHeight().background(if (s.vol.usb) Color(0xFFFFB68A) else Color(0xFF8FD6A6)))
                if (u < 1f) Box(Modifier.weight(1f - u))
            }
        }
    }

    /** Small coloured button: Analysieren on the internal storage, Auswerfen on a card or stick. */
    @Composable
    fun Act(s: Store1) {
        val c = com.multiapp.ui.liteOf(s.color)
        Row(Modifier.clip(rs(9)).background(s.color.copy(alpha = .22f))
            .clickable { go { if (s.vol == null) onAnalysis() else runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) } } }
            .padding(start = 7.dp, end = 9.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (s.vol == null) Icons.Rounded.Insights else Icons.Rounded.Eject, null, Modifier.size(15.dp), tint = c)
            Text(if (s.vol == null) " Analysieren" else " Auswerfen", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c, maxLines = 1)
        }
    }

    /** A: each storage its own tile, side by side. */
    @Composable
    fun StorageTiles() {
        val all = storages()
        if (all.isEmpty()) return
        val grow = com.multiapp.ui.textGrow()
        Row(Modifier.fillMaxWidth().padding(horizontal = ts.pagePad, vertical = ts.gap / 2), horizontalArrangement = Arrangement.spacedBy(ts.gap)) {
            all.forEach { s ->
                StyledTile(s.icon, s.color, s.name, Modifier.weight(1f).height(138.dp * grow), symbolSize = 28.dp, nameSize = 15.sp, nameLines = if (grow > 1.2f) 2 else 1, pad = 10.dp,
                    markSize = 76.dp, onLongClick = longPress, body = {
                        Column(Modifier.fillMaxWidth()) {
                            Box(Modifier.padding(top = 4.dp, bottom = 6.dp)) { Bar(s, 8.dp) }
                            Text("${fmtSize(s.free)} frei von ${fmtSize(s.tot)}", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = if (grow > 1.2f) 2 else 1,
                                overflow = TextOverflow.Ellipsis)
                            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) { Act(s) }
                        }
                    }) { go { onDir(s.root) } }
            }
        }
    }

    /** B and C: every storage as a line in one tile. */
    @Composable
    fun StorageWide() {
        val all = storages()
        if (all.isEmpty()) return
        val shape = ts.tileShape(20)
        Column(Modifier.fillMaxWidth().padding(horizontal = ts.pagePad, vertical = ts.gap / 2)
            .tileBack(Color(0xFFD9622B), shape).clip(shape).padding(horizontal = 10.dp, vertical = 9.dp)) {
            all.forEachIndexed { i, s ->
                if (i > 0) Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = .07f)))
                Row(Modifier.fillMaxWidth().clip(rs(10)).combinedClickable(onLongClick = longPress) { go { onDir(s.root) } },
                    verticalAlignment = Alignment.CenterVertically) {
                    if (look == FilesArrangement.C) IconTile(s.icon, s.color, 36.dp) else StyleSymbol(s.icon, s.color, 36.dp)
                    Column(Modifier.weight(1f).padding(start = 9.dp)) {
                        // one line as before; below each other only with large text
                        if (com.multiapp.ui.textGrow() <= 1.1f) Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(s.name, Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${fmtSize(s.free)} frei von ${fmtSize(s.tot)}", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        } else com.multiapp.ui.WrapRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(s.name, Modifier.padding(end = 8.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${fmtSize(s.free)} frei von ${fmtSize(s.tot)}", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).padding(end = 9.dp)) { Bar(s, 8.dp) }
                            Act(s)
                        }
                    }
                }
            }
        }
    }

    /** A, B and C: Scannen and Netzwerk as two tiles. */
    @Composable
    fun StyledTools() {
        val keys = listOf(FilesLayout.SCAN, FilesLayout.NET).filter { shown(it) }
        if (keys.isEmpty()) return
        val netOn = com.multiapp.data.net.ShareService.ftpOn || com.multiapp.data.net.ShareService.webOn
        // side by side; with very large text one below the other
        val grow = com.multiapp.ui.textGrow()
        keys.chunked(if (grow > 1.4f) 1 else 2).forEach { row -> Row(Modifier.fillMaxWidth().padding(horizontal = ts.pagePad, vertical = ts.gap / 2), horizontalArrangement = Arrangement.spacedBy(ts.gap)) {
            row.forEach { k ->
                val info = FilesLayout.info(k) ?: return@forEach
                val hid = k in FilesLayout.hidden(p)
                val sub = if (k == FilesLayout.SCAN) "Meine Scans" else if (netOn) "Übertragung an" else "${Store.servers.size} Server · PC"
                StyledTile(info.icon, info.color, info.title, Modifier.weight(1f).height(56.dp * grow), layout = TileLayout.SIDE, symbolSize = 32.dp,
                    nameSize = 15.5.sp, infoSize = 12.5.sp, nameLines = 1, infoLines = 1, pad = 10.dp, corner = 18, fade = if (hid) .4f else 1f,
                    onLongClick = longPress,
                    body = {
                        Text(sub, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (k == FilesLayout.NET && netOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = if (k == FilesLayout.SCAN) Modifier.clip(rs(6)).clickable { go(onScans) } else Modifier)
                    },
                    overlay = {
                        if (arrange) Icon(if (hid) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null,
                            Modifier.align(Alignment.CenterEnd).padding(end = 8.dp).size(20.dp))
                    }) {
                    if (arrange) FilesLayout.toggle(k) else if (k == FilesLayout.SCAN) onScan() else onNet()
                }
            }
        } }
    }

    /** A, B and C: the recent files as lines in one tile. */
    @Composable
    fun StyledRecent() {
        Column(Modifier.fillMaxWidth().padding(horizontal = ts.pagePad, vertical = ts.gap / 2)) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!arrange) Text("Zuletzt", Modifier.weight(1f), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
                else Spacer(Modifier.weight(1f))
                TextButton(onClick = { go(onRecentAll) }) { Text("Alle") }
            }
            if (recent.isNotEmpty()) {
                val shape = ts.tileShape(20)
                Column(Modifier.fillMaxWidth().tileBack(MaterialTheme.colorScheme.primary, shape).clip(shape)) {
                    recent.forEachIndexed { i, f ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = .07f)))
                        Row(Modifier.fillMaxWidth().combinedClickable(onLongClick = longPress) { go { onFile(f) } }
                            .padding(start = 9.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            val (ic, c) = kindIcon(FileOps.kind(f))
                            if (look == FilesArrangement.C) IconTile(ic, c, 30.dp) else StyleSymbol(ic, c, 30.dp)
                            Text(f.name, Modifier.weight(1f).padding(start = 10.dp), fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${fmtSize(f.length())} · ${f.parentFile?.name}", Modifier.padding(start = 8.dp).widthIn(max = 140.dp), fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    // while arranging, the parts are dragged by their ⠿; Lesezeichen only shows when there are some
    val order = parts.filter { it != FilesLayout.BM || Store.prefs.bookmarks.isNotEmpty() }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val drag = com.multiapp.ui.rememberLazyDrag(listState, 1, order.size) { a, b -> FilesLayout.movePart(vols, parts.indexOf(order[a]), parts.indexOf(order[b])) }
    LazyColumn(if (arrange) Modifier.lazyDrag(drag) else Modifier, state = listState, contentPadding = PaddingValues(bottom = 96.dp)) {
        if (arrange) item {
            Text("Kachel halten und ziehen zum Verschieben, antippen zum Ausblenden. Bereiche am Griff rechts ziehen.",
                Modifier.padding(horizontal = 20.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        drag.view(order).forEachIndexed { at, k ->
            if (!shown(k) && !(k == FilesLayout.INT && merged)) return@forEachIndexed
            val bms = Store.prefs.bookmarks
            if (k == FilesLayout.RECENT && recent.isEmpty() && !arrange) return@forEachIndexed
            item(key = k) {
                Column(Modifier.background(drag.rowColor(at)).graphicsLayer { alpha = if (k in FilesLayout.hidden(p)) .45f else 1f }) {
                    if (arrange) ArrangeBar(k) { com.multiapp.ui.LazyHandle(drag, at) }
                    when {
                        k == FilesLayout.BM -> Column {
                          if (!arrange) Text("Lesezeichen", Modifier.padding(start = 20.dp, top = 6.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                          LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(bms) { b ->
                                if (b.startsWith("net:")) {
                                    val conf = Store.servers.firstOrNull { it.id.toString() == b.removePrefix("net:") }
                                    if (conf != null) androidx.compose.material3.AssistChip({ go { onServer(conf) } }, label = { Text(conf.name) },
                                        leadingIcon = { Icon(Icons.Rounded.Lan, null, Modifier.size(18.dp)) })
                                } else {
                                    val f = File(b)
                                    androidx.compose.material3.AssistChip({ go { if (f.isDirectory) onDir(f) else toast(ctx, "Ordner nicht gefunden (SD-Karte entfernt?)") } },
                                        label = { Text(com.multiapp.data.Widgets.bookmarkName(b)) },
                                        leadingIcon = { Icon(if (vols.any { it.removable && b.startsWith(it.root.absolutePath) }) Icons.Rounded.SdCard else Icons.Rounded.Star, null, Modifier.size(18.dp)) })
                                }
                            }
                          }
                        }
                        k == FilesLayout.INT -> when (look) {
                            FilesArrangement.A -> StorageTiles()
                            FilesArrangement.B, FilesArrangement.C -> StorageWide()
                            else -> if (p.filesCompact) CompactStorage() else InternalCard()
                        }
                        k.startsWith("VOL:") -> if (!merged) removable.firstOrNull { FilesLayout.vol(it) == k }?.let { VolumeCard(it) }
                        k == FilesLayout.CATS -> Tiles()
                        k == FilesLayout.TOOLS -> if (styled) StyledTools() else Tools()
                        k == FilesLayout.RECENT && styled -> StyledRecent()
                        k == FilesLayout.RECENT -> {
                            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (!arrange) Text("Zuletzt", Modifier.weight(1f), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                                else Spacer(Modifier.weight(1f))
                                TextButton(onClick = { go(onRecentAll) }) { Text("Alle") }
                            }
                            recent.forEach { f ->
                                Row(Modifier.fillMaxWidth().combinedClickable(onLongClick = longPress) { go { onFile(f) } }.padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    val (ic, c) = kindIcon(FileOps.kind(f))
                                    IconTile(ic, c, 36.dp)
                                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                        Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${fmtSize(f.length())} · ${f.parentFile?.name}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (p.cloudOn && !arrange) item(key = "cloud") { CloudCard { cloudOpen = it } }
    }
    cloudOpen?.let { CloudBrowser(it) { cloudOpen = null } }
}

/** Big files and duplicates. Long-press selects (as in every list); the selection bar puts them into the Papierkorb with „Rückgängig“. */
@Composable
private fun StorageAnalysis(refresh: Int, selected: Set<File>, onToggle: (File) -> Unit, onShown: (List<File>) -> Unit, onFile: (File) -> Unit,
                            startTab: Int = 0, onAccess: () -> Unit = {}, onSimilar: () -> Unit = {}) {
    val ctx = LocalContext.current
    var tab by remember(startTab) { mutableStateOf(startTab) }
    val big by produceState<List<Pair<File, Long>>?>(null, refresh) { value = withContext(Dispatchers.IO) { FileOps.largest(ctx) } }
    val dups by produceState<List<List<File>>?>(null, refresh, tab) {
        if (tab == 1) value = withContext(Dispatchers.IO) { FileOps.duplicates(ctx) }
    }
    val selecting = selected.isNotEmpty()
    fun tap(f: File) { if (selecting) onToggle(f) else onFile(f) }
    Column {
        Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // one page with everything that could go (features 20A)
            FilterChip(tab == 3, { tab = 3 }, label = { Text("Aufräumen") })
            FilterChip(tab == 0, { tab = 0 }, label = { Text("Große Dateien") })
            FilterChip(tab == 1, { tab = 1 }, label = { Text("Doppelte Dateien") })
            // rules that tidy up while charging (Zusammenspiel 17A)
            FilterChip(tab == 2, { tab = 2 }, label = { Text("Aufräum-Regeln") })
            // look-alike and blurry photos open in Galerie (features 18 A+B)
            com.multiapp.data.PhotoMore.load(ctx)
            if (com.multiapp.data.PhotoMore.settings.similar || com.multiapp.data.PhotoMore.settings.blurry)
                FilterChip(false, onSimilar, label = { Text(if (com.multiapp.data.PhotoMore.settings.similar) "Ähnliche Fotos" else "Unscharfe Fotos") })
        }
        if (tab == 3) CleanupPage(refresh, onFile, onDuplicates = { tab = 1 }, onRules = { tab = 2 })
        else if (tab == 2) TidyRules(onAccess)
        else if (tab == 0) {
            val list = big
            if (list == null) Text("Suche große Dateien …", Modifier.padding(20.dp))
            else {
                val shown = list.filter { it.first.exists() }
                onShown(shown.map { it.first })
                LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                    item { Text("${anz(shown.size, "Datei")} über 10 MB · zusammen ${fmtSize(shown.sumOf { it.second })} · lange drücken zum Auswählen", Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(shown, key = { it.first.absolutePath }) { (f, size) ->
                        AnalysisRow(f, "${fmtSize(size)} · ${f.parentFile?.name}", f in selected, selecting, { tap(f) }) { onToggle(f) }
                    }
                }
            }
        } else {
            val groups = dups?.map { g -> g.filter { it.exists() } }?.filter { it.size > 1 }
            if (groups == null) Text("Vergleiche Dateien … das kann einen Moment dauern.", Modifier.padding(20.dp))
            else if (groups.isEmpty()) com.multiapp.ui.EmptyState(androidx.compose.material.icons.Icons.Rounded.ContentCopy, MaterialTheme.colorScheme.primary, "Keine doppelten Dateien", "Keine Datei liegt doppelt auf dem Handy.")
            else {
                onShown(groups.flatten())
                LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                    item {
                        val waste = groups.sumOf { g -> g.first().length() * (g.size - 1) }
                        Text("${groups.size} Gruppen · ${fmtSize(waste)} könnten frei werden. Die erste Datei jeder Gruppe bleibt am besten. Lange drücken zum Auswählen.",
                            Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    groups.forEachIndexed { gi, g ->
                        item(key = "h$gi") {
                            Text("${g.size}× ${fmtSize(g.first().length())}", Modifier.padding(start = 16.dp, top = 10.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                        }
                        items(g, key = { "d$gi" + it.absolutePath }) { f -> AnalysisRow(f, f.parent ?: "", f in selected, selecting, { tap(f) }) { onToggle(f) } }
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AnalysisRow(f: File, sub: String, sel: Boolean, selecting: Boolean, onClick: () -> Unit, onLong: () -> Unit) {
    Row(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLong)
        .then(if (sel) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val (ic, c) = kindIcon(FileOps.kind(f))
        IconTile(ic, c, 36.dp)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (selecting) com.multiapp.ui.SelCircle(sel, Modifier.padding(start = 10.dp))
    }
}


/** "Zuletzt geöffnet" row of a category: previews (videos with how far they were watched), name and when. */
@Composable
private fun RecentFiles(files: List<File>, onOpen: (File) -> Unit) {
    Column {
        Text("Zuletzt geöffnet", Modifier.padding(start = 20.dp, top = 4.dp, bottom = 6.dp), style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary)
        androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(files, key = { it.absolutePath }) { f ->
                Column(Modifier.width(96.dp).clip(rs(10)).clickable { onOpen(f) }) {
                    Box(Modifier.size(96.dp, 72.dp).clip(rs(10)).background(MaterialTheme.colorScheme.surfaceContainerLowest), contentAlignment = Alignment.Center) {
                        val media = FileOps.kind(f).let { it == Kind.IMAGE || it == Kind.VIDEO } || com.multiapp.data.formats.Covers.supports(f)
                        if (media) Thumb(f, 40.dp, fill = true) else Thumb(f, 40.dp)
                        // how far a video was watched
                        com.multiapp.data.Reading.get(f)?.takeIf { it.kind == "video" && it.total > 0 && it.pos > 0 }?.let { r ->
                            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(r.pos.toFloat() / r.total).height(4.dp).background(Color(0xFFFF3B30)))
                        }
                    }
                    Text(f.nameWithoutExtension, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(android.text.format.DateUtils.getRelativeTimeSpanString(com.multiapp.data.Opened.time(f), System.currentTimeMillis(),
                        android.text.format.DateUtils.MINUTE_IN_MILLIS).toString(), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

private val thumbCache = com.multiapp.data.ImageCache.images("files")

/** Picture/video preview, or the file type icon. [px] = how sharp, [top] = what doesn't fit goes away at the bottom, not on both sides. */
@Composable
fun Thumb(f: File, size: androidx.compose.ui.unit.Dp, fill: Boolean = false, px: Int = 256, top: Boolean = false) {
    val k = FileOps.kind(f)
    val key = f.absolutePath + f.lastModified() + (if (px == 256) "" else ":$px")
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val cover = !f.isDirectory && com.multiapp.data.formats.Covers.supports(f)
    val wants = k == Kind.IMAGE || k == Kind.VIDEO || cover
    // while a preview loads: a grey box of the final size, then the picture fades in (picked 7A)
    var tried by remember(key) { mutableStateOf(!wants || thumbCache.get(key) != null) }
    val bmp by produceState(thumbCache.get(key), key) {
        if (value == null && wants) value = withContext(Dispatchers.IO) {
            runCatching {
                val sz = android.util.Size(px, px)
                // books, comics, PDFs, app icons and pictures the system can't preview (SVG, RAW, AVIF)
                // pictures and videos Android has indexed: its own (cached) preview; videos are also kept on disk (picked 8C)
                fun image() = com.multiapp.data.ImageCache.mediaThumb(ctx, f, false, px) ?: android.media.ThumbnailUtils.createImageThumbnail(f, sz, null)
                if (cover) com.multiapp.data.formats.Covers.load(ctx, f)?.asImageBitmap()
                    ?: (if (k == Kind.IMAGE) image().asImageBitmap() else null)
                else (if (k == Kind.IMAGE) image() else com.multiapp.data.ImageCache.videoThumb(ctx, f, 256))?.asImageBitmap()
            }.getOrNull()?.also { thumbCache.put(key, it) }
        }
        tried = true
    }
    val m = if (fill) Modifier.fillMaxSize() else Modifier.size(size)
    val b = bmp
    val fade by androidx.compose.animation.core.animateFloatAsState(if (b != null) 1f else 0f, androidx.compose.animation.core.tween(150), label = "thumb")
    if (b != null) androidx.compose.foundation.Image(b, null, m.clip(rs(10)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
        .graphicsLayer { alpha = fade }, alignment = if (top) Alignment.TopCenter else Alignment.Center, contentScale = androidx.compose.ui.layout.ContentScale.Crop)
    else if (!tried) Box(m.clip(rs(10)).background(MaterialTheme.colorScheme.surfaceContainerHigh))
    else { val (ic, c) = kindIcon(k); Box(m, contentAlignment = Alignment.Center) { IconTile(ic, c, size) } }
}

/** Grid with large previews (pictures and videos), folders and other files as tiles. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileGrid(files: List<File>, selected: Set<File>, onClick: (File) -> Unit, onLong: (File) -> Unit, head: @Composable () -> Unit = {},
                     state: androidx.compose.foundation.lazy.grid.LazyGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState(), drag: com.multiapp.ui.DragSel? = null,
                     onTrash: ((File) -> Unit)? = null, foot: (@Composable () -> Unit)? = null) {
    val idx = remember(files) { files.withIndex().associate { it.value.absolutePath to it.index } }
    PinchGrid(com.multiapp.data.GridArea.FILES) {
    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
        modifier = Modifier.dragSelectGrid(state, drag) { k -> idx[k] }, state = state,
        columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(gridCols(com.multiapp.data.GridArea.FILES)),
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(key = "head", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { Box(Modifier.padding(horizontal = 0.dp)) { head() } }
        items(files.size, key = { files[it].absolutePath }) { i ->
            val f = files[i]
            FileTile(f, f in selected, selected.isNotEmpty(), Modifier.listMove(this), { onClick(f) }, { onLong(f) }, onTrash)
        }
        if (foot != null) item(key = "foot", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { foot() }
    }
    }
}

/** One tile of a file grid: the picture fills it, folders and other files show their symbol, the name below. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FileTile(f: File, sel: Boolean, selecting: Boolean, modifier: Modifier, onClick: () -> Unit, onLong: () -> Unit, onTrash: ((File) -> Unit)? = null) {
            val ctx = LocalContext.current
            Box(modifier.aspectRatio(1f).clip(rs(12)).background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .combinedClickable(onClick = onClick, onLongClick = onLong).fileActions(ctx, f, { onLong() }, onTrash)) {
                val media = FileOps.kind(f).let { it == Kind.IMAGE || it == Kind.VIDEO } ||
                    f.extension.lowercase() in setOf("epub", "pdf", "cbz", "cbr", "cb7", "cbt", "fb2", "fbz")
                com.multiapp.ui.SelShrink(sel, Modifier.fillMaxSize()) {
                if (f.isDirectory) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { IconTile(Icons.Rounded.Folder, com.multiapp.ui.FolderYellow, 48.dp) }
                else if (media) Thumb(f, 48.dp, fill = true)
                else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Thumb(f, 48.dp) }
                Text(f.name, Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .background(if (media) Color.Black.copy(alpha = .45f) else Color.Transparent).padding(horizontal = 6.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (media) Color.White else MaterialTheme.colorScheme.onSurface)
                }
                if (selecting) com.multiapp.ui.SelCircle(sel, Modifier.align(Alignment.TopEnd).padding(6.dp), 22.dp, onDark = true)
            }
}

/** APK, APKS, XAPK and APKM files with what they contain and an install button. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InstallerList(files: List<File>, infos: Map<String, ApkInfo?>, selected: Set<File>, onClick: (File) -> Unit, onLong: (File) -> Unit, head: @Composable () -> Unit = {}, onInstall: (File) -> Unit) {
    val row = rowLook(com.multiapp.data.RowArea.FILES)
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        item(key = "head") { head() }
        items(files, key = { it.absolutePath }) { f ->
            val info = infos[f.absolutePath]
            val sel = f in selected
            Row(
                Modifier.fillMaxWidth().combinedClickable(onClick = { onClick(f) }, onLongClick = { onLong(f) })
                    .then(if (sel) Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = .6f)) else Modifier)
                    .padding(start = 16.dp, end = 4.dp, top = row.pad(8), bottom = row.pad(8)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(Icons.Rounded.Android, Color(0xFF3F8F3A), row.icon(40))
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(info?.label?.let { l -> l + (info.version?.let { " $it" } ?: "") } ?: f.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = row.title)
                    if (!row.compact) Text("${fmtSize(f.length())} · ${f.parentFile?.name} · ${fmtDate(f.lastModified())}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (info != null) Text(info.status.text, style = MaterialTheme.typography.bodySmall, color = when (info.status) {
                        ApkInfo.Status.NEWER -> com.multiapp.ui.Status.GUT.fg()
                        ApkInfo.Status.SAME -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.primary
                    })
                }
                if (selected.isNotEmpty()) com.multiapp.ui.SelCircle(sel, Modifier.padding(horizontal = 12.dp))
                else IconButton(onClick = { onInstall(f) }) { Icon(Icons.Rounded.InstallMobile, "Installieren", tint = MaterialTheme.colorScheme.primary) }
            }
        }
    }
}


/** Pins a shortcut to [dir] on the home screen (the launcher asks the person to confirm). */
fun pinFolderShortcut(ctx: android.content.Context, dir: File) {
    val sm = ctx.getSystemService(android.content.pm.ShortcutManager::class.java)
    if (sm == null || !sm.isRequestPinShortcutSupported) { toast(ctx, "Dein Startbildschirm unterstützt keine Verknüpfungen"); return }
    val intent = com.multiapp.data.AreaWin.intent(ctx, "DATEIEN", "dir:${dir.absolutePath}")
    val info = android.content.pm.ShortcutInfo.Builder(ctx, "dir:" + dir.absolutePath.hashCode()).setActivity(com.multiapp.data.AppIcons.current(ctx))
        .setShortLabel(com.multiapp.data.Widgets.bookmarkName(dir.absolutePath).take(20))
        .setLongLabel(dir.absolutePath.take(60))
        .setIcon(android.graphics.drawable.Icon.createWithResource(ctx, com.multiapp.R.drawable.ic_shortcut_folder))
        .setIntent(intent).build()
    runCatching { sm.requestPinShortcut(info, null) }.onFailure { toast(ctx, "Verknüpfung nicht möglich") }
}


/** The tab row above the folder path (features 19A): tap = that tab's folder, long-press = close, + = new tab here. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun FileTabsRow(tabs: List<File>, at: Int, onPick: (Int) -> Unit, onAdd: () -> Unit, onClose: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            tabs.forEachIndexed { i, t ->
                val on = i == at
                var menu by remember { mutableStateOf(false) }
                Box {
                    Surface(shape = rs(12), color = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.clip(rs(12)).combinedClickable(onClick = { onPick(i) }, onLongClick = { if (tabs.size > 1) menu = true })) {
                        Text(com.multiapp.data.FileTabs.label(t), Modifier.padding(horizontal = 12.dp, vertical = 7.dp), style = MaterialTheme.typography.labelLarge,
                            maxLines = 1, color = if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Close, null) }, text = { Text("Tab schließen") }, onClick = { menu = false; onClose(i) })
                    }
                }
            }
        }
        IconButton(onClick = onAdd) { Icon(Icons.Rounded.Add, "Neuer Tab", tint = MaterialTheme.colorScheme.primary) }
    }
}
