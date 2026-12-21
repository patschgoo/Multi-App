package com.multiapp.screens

import com.multiapp.ui.searchEverywhere
import com.multiapp.ui.anz
import com.multiapp.ui.wird

import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.MotionPhotosOn
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.ui.input.nestedscroll.nestedScroll
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.PhotoAlbum
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import com.multiapp.ui.dragSelectGrid
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.Album
import com.multiapp.data.CopyJob
import com.multiapp.data.FileOps
import com.multiapp.data.Gallery
import com.multiapp.data.ShotIndex
import com.multiapp.data.Media
import com.multiapp.data.Store
import com.multiapp.data.EventPhotos
import com.multiapp.ui.EmptyState
import com.multiapp.ui.Mod
import com.multiapp.ui.Nav
import com.multiapp.ui.deShort
import com.multiapp.ui.fmtSize
import com.multiapp.ui.millisToDate
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import androidx.compose.material.icons.rounded.SearchOff

// ------------------------------------------------------------------------------------------------ system questions

/** Runs a change; when Android must ask first (trash, move, replace), shows its question and goes on after a yes. */
class GalleryRunner internal constructor(
    private val scope: kotlinx.coroutines.CoroutineScope,
    private val launch: (IntentSenderRequest) -> Unit,
) {
    internal var pending: (() -> Gallery.Result)? = null
    internal var then: ((Gallery.Result.Done) -> Unit)? = null

    fun run(label: String, job: () -> Gallery.Result, onDone: (Gallery.Result.Done) -> Unit) {
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { job() }.getOrElse { Gallery.Result.Done(0, 1) } }
            finish(r, onDone)
        }
    }

    internal fun finish(r: Gallery.Result, onDone: (Gallery.Result.Done) -> Unit) {
        when (r) {
            is Gallery.Result.Done -> onDone(r)
            is Gallery.Result.Ask -> { pending = r.after; then = onDone; launch(IntentSenderRequest.Builder(r.sender).build()) }
        }
    }

    internal fun answered(ok: Boolean) {
        val p = pending; val t = then
        pending = null; then = null
        if (p == null || t == null) return
        if (!ok) { t(Gallery.Result.Done(0, 0)); return }
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { p() }.getOrElse { Gallery.Result.Done(0, 1) } }
            finish(r, t)
        }
    }
}

@Composable
fun rememberGalleryRunner(): GalleryRunner {
    val scope = rememberCoroutineScope()
    val holder = remember { arrayOfNulls<GalleryRunner>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        holder[0]?.answered(res.resultCode == Activity.RESULT_OK)
    }
    return remember { GalleryRunner(scope) { launcher.launch(it) }.also { holder[0] = it } }
}

// ------------------------------------------------------------------------------------------------ screen

private val FILTERS = listOf("Alle", "Fotos", "Videos", "Favoriten", "Screenshots")
/** Chips inside Dateien › Bilder / Videos, where only one kind is shown */
private val PHOTO_CHIPS = listOf("Alle", "Kamera", "Screenshots", "WhatsApp", "Download", "Favoriten")
private val VIDEO_CHIPS = listOf("Alle", "Kamera", "Bildschirm", "WhatsApp", "Download", "Favoriten")

private fun chipMatch(chip: String, m: Media): Boolean {
    val p = m.relPath
    return when (chip) {
        "Kamera" -> p.startsWith("DCIM/Camera", true) || m.bucket.equals("Camera", true)
        "Screenshots" -> Gallery.isScreenshot(m)
        "Bildschirm" -> p.contains("Screen", true) || m.bucket.contains("Screen", true) || m.name.startsWith("Screen", true)
        "WhatsApp" -> p.contains("WhatsApp", true)
        "Download" -> p.startsWith("Download", true)
        "Favoriten" -> Gallery.isFav(m)
        else -> true
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    nav: Nav,
    /** filter chip to start on (1 = Fotos, 2 = Videos) when shown inside Dateien */
    start: Int = 0,
    /** set when shown inside Dateien › Bilder / Videos */
    embedTitle: String? = null,
    onBack: (() -> Unit)? = null,
    onFiles: (() -> Unit)? = null,
) {
    val embedded = embedTitle != null
    /** inside Dateien: Bilder shows only pictures, Videos only videos (also in albums and search) */
    val onlyVideo: Boolean? = if (embedded) start == 2 else null
    val chips = when (onlyVideo) { null -> FILTERS; true -> VIDEO_CHIPS; false -> PHOTO_CHIPS }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val runner = rememberGalleryRunner()
    var allowed by remember { mutableStateOf(Gallery.hasPermission(ctx)) }
    var all by remember { mutableStateOf(Gallery.cache.takeIf { it.isNotEmpty() }) }
    var trash by remember { mutableStateOf<List<Media>?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(if (embedded) 0 else Store.prefs.let { when (it.galStart) { 2 -> it.galLastTab; 3 -> 2; else -> it.galStart } }) }
    var filter by remember { mutableIntStateOf(if (embedded) 0 else start) }
    /** null = tabs; "album:<id>", "fav", "large", "trash" */
    var view by remember { mutableStateOf<String?>(null) }
    var viewer by remember { mutableStateOf<Pair<List<Media>, Int>?>(null) }
    // the viewer starts as a slideshow (a memory was tapped)
    var viewerPlay by remember { mutableStateOf(false) }
    var memOpen by remember { mutableStateOf<Int?>(null) }
    var editing by remember { mutableStateOf<Media?>(null) }
    var moveTo by remember { mutableStateOf<List<java.io.File>?>(null) }
    var readText by remember { mutableStateOf<Media?>(null) }
    var copyTo by remember { mutableStateOf<List<java.io.File>?>(null) }
    var renaming by remember { mutableStateOf<java.io.File?>(null) }
    var renamingAlbum by remember { mutableStateOf<java.io.File?>(null) }
    var details by remember { mutableStateOf<java.io.File?>(null) }
    // picked feature 14C: photos whose date is changed, and whether from their names
    var dateFix by remember { mutableStateOf<Pair<List<Media>, Boolean>?>(null) }
    var sel by remember { mutableStateOf(setOf<Long>()) }
    var menu by remember { mutableStateOf(false) }
    var selMenu by remember { mutableStateOf(false) }
    var askTrash by remember { mutableStateOf(false) }
    var pickAlbum by remember { mutableStateOf<Boolean?>(null) } // true = move, false = copy
    var foldersDialog by remember { mutableStateOf(false) }
    var settingsDialog by remember { mutableStateOf(false) }
    var sortDialog by remember { mutableStateOf(false) }
    // the question before deleting: its own title and verb per case (bugs 17A), no more „Sicher?“ / „Ja“
    var confirm by remember { mutableStateOf<GalAsk?>(null) }
    val prefs = Store.prefs

    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { allowed = Gallery.hasPermission(ctx); tick++ }
    LaunchedEffect(Unit) {
        val a = if (embedded) null else nav.takeFor(Mod.GALERIE)
        if (a == "trash") view = "trash"
        // from Dateien › Speicheranalyse (features 18) and from the Heute card's „Vor 1 Jahr“ (16A)
        if (a == "similar") view = "similar"
        if (a?.startsWith("memory:") == true) memOpen = a.removePrefix("memory:").toIntOrNull()
        // from the Fotorahmen widget (pick 9C): its album
        if (a?.startsWith("album:") == true) view = a
        if (!allowed) perm.launch(Gallery.permissions())
    }
    // New photos from the camera: load again whenever the app comes back
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) { allowed = Gallery.hasPermission(ctx); tick++ }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    // also reloads when a copy/move ends or a new picture/video was made elsewhere (GIF, Kürzen)
    LaunchedEffect(allowed, tick, Gallery.version, CopyJob.finished) {
        if (!allowed) return@LaunchedEffect
        all = withContext(Dispatchers.IO) { Gallery.load(ctx) }
    }
    // places, text and things are read while the phone charges (features 17C)
    LaunchedEffect(allowed) { if (allowed) withContext(Dispatchers.IO) { com.multiapp.data.PhotoMore.load(ctx); com.multiapp.data.PhotoIndex.schedule(ctx) } }
    LaunchedEffect(view, tick) {
        if (view == "trash" && allowed) trash = withContext(Dispatchers.IO) { Gallery.load(ctx, trashed = true) }
    }
    fun reload() { tick++ }
    // photos and the calendar (picked together 15A): event names over the days, and the card after a trip
    var tripTick by remember { mutableIntStateOf(0) }
    var galEvents by remember { mutableStateOf<List<com.multiapp.data.Ev>>(emptyList()) }
    LaunchedEffect(all, prefs.evPhotos, Store.calVersion) {
        val list = all
        galEvents = if (!prefs.evPhotos || list.isNullOrEmpty()) emptyList() else withContext(Dispatchers.IO) {
            val today = LocalDate.now()
            val oldest = millisToDate(list.minOf { it.time }).let { if (it.isBefore(today.minusYears(3))) today.minusYears(3) else it }
            runCatching { com.multiapp.data.CalendarRepo.events(ctx, oldest, today.plusDays(1)) }.getOrDefault(emptyList())
        }
    }
    val evDays = remember(galEvents) { EventPhotos.dayTitles(galEvents) }
    val trips = remember(galEvents, all, tripTick) {
        if (galEvents.isEmpty()) emptyList() else EventPhotos.finishedTrips(galEvents, all.orEmpty(), dismissed = EventPhotos.dismissed(ctx))
    }

    val base = remember(all) { all.orEmpty().let { l -> if (onlyVideo == null) l else l.filter { it.video == onlyVideo } } }
    // „Vor 1 Jahr / 3 Jahren“ (features 16A)
    val memories = remember(all, com.multiapp.ui.DayTick.day, com.multiapp.data.PhotoMore.settings.memGallery) {
        if (embedded || !com.multiapp.data.PhotoMore.settings.memGallery) emptyList()
        else com.multiapp.data.PhotoMore.memories(all.orEmpty().filter { it.folder !in prefs.galHidden }, com.multiapp.ui.DayTick.day)
    }
    LaunchedEffect(memOpen, all) {
        val y = memOpen ?: return@LaunchedEffect
        val l = all ?: return@LaunchedEffect
        memOpen = null
        com.multiapp.data.PhotoMore.memories(l.filter { it.folder !in prefs.galHidden }, com.multiapp.ui.DayTick.day).firstOrNull { it.years == y }
            ?.let { m -> viewerPlay = true; viewer = m.items to 0 }
    }
    val visible = remember(base, prefs.galHidden) { base.filter { it.folder !in prefs.galHidden } }
    val albums = remember(visible, prefs.galSort) { Gallery.albums(visible, prefs.galSort) }
    val shownAll: List<Media> = remember(view, visible, base, filter, trash, prefs.galFav, prefs.galVideoRow) {
        when {
            view == "trash" -> trash.orEmpty()
            view == "fav" -> base.filter { Gallery.isFav(it) }
            view == "large" -> base.sortedByDescending { it.size }.take(300)
            view?.startsWith("album:") == true -> view!!.removePrefix("album:").toLongOrNull().let { id -> base.filter { it.bucketId == id } }
            onlyVideo != null -> visible.filter { chipMatch(chips[filter], it) }
            // Galerie-Einstellungen › „Videos als Reihe oben“: under „Alle“ the grid shows the photos, the videos are a row above
            filter == 0 && prefs.galVideoRow -> visible.filter { !it.video }
            else -> when (filter) {
                1 -> visible.filter { !it.video }
                2 -> visible.filter { it.video }
                3 -> visible.filter { Gallery.isFav(it) }
                4 -> visible.filter { Gallery.isScreenshot(it) }
                else -> visible
            }
        }
    }
    // Screenshots chip: the row turns into app chips (WhatsApp, Instagram …), the „← Screenshots“ chip leads back
    val shotMode = tab == 0 && view == null && chips.getOrNull(filter) == "Screenshots" && prefs.shotApps
    var shotApp by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(filter, view, tab) { shotApp = null }
    LaunchedEffect(shotMode) { if (shotMode) withContext(Dispatchers.IO) { ShotIndex.prepare(ctx) } }
    val shotApps = remember(shownAll, shotMode, ShotIndex.ready, ShotIndex.manual, ShotIndex.seen) {
        if (shotMode) shownAll.associate { it.id to ShotIndex.appOf(it.path, it.name) } else emptyMap()
    }
    val shotCounts = remember(shotApps) { shotAppCounts(shotApps.values) }
    val shown = remember(shownAll, shotApp, shotApps) { if (shotApp == null) shownAll else shownAll.filter { shotApps[it.id]?.label == shotApp } }
    val selected = remember(sel, shown) { shown.filter { it.id in sel } }
    val inTrash = view == "trash"

    fun report(done: Gallery.Result.Done, what: String) {
        if (done.ok == 0 && done.failed == 0) return
        com.multiapp.ui.Msg.show(if (done.failed == 0) what else "$what ${done.failed} konnten nicht geändert werden.",
            if (done.failed == 0) com.multiapp.ui.MsgKind.OK else com.multiapp.ui.MsgKind.WARN)
    }
    fun toTrash(items: List<Media>, after: () -> Unit = {}) {
        val inApp = FileOps.hasAccess()
        val paths = items.map { it.path }.filter { it.isNotBlank() }
        runner.run("trash", { Gallery.trash(ctx, items) }) { d ->
            if (d.ok > 0) { sel = emptySet(); reload(); after() }
            // the app's own Papierkorb: „Rückgängig“ like everywhere (picked 9A, after the same question as Dokumente)
            if (inApp && d.ok > 0) com.multiapp.ui.Undo.show(if (d.ok == 1) "In den Papierkorb gelegt" else "${anz(d.ok, "Element")} in den Papierkorb gelegt") {
                scope.launch { withContext(Dispatchers.IO) { com.multiapp.data.FileTrash.restorePaths(ctx, paths) }; Gallery.version++; reload() }
            } else report(d, if (d.ok == 1) "In den Papierkorb gelegt" else "${anz(d.ok, "Element")} in den Papierkorb gelegt")
        }
    }
    /** The viewer's bin button asks first too (the same question as the grid). */
    var viewerAsk by remember { mutableStateOf<Media?>(null) }

    BackHandler(enabled = sel.isNotEmpty() || view != null) { if (sel.isNotEmpty()) sel = emptySet() else view = null }
    // Search by file or album name over all photos and videos
    var find by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = find != null && sel.isEmpty()) { find = null }
    // then the chip (Fotos, Videos, Kamera …), then out — the same in every area
    val chipOn = filter != 0 && view == null && tab == 0
    BackHandler(enabled = chipOn && find == null && sel.isEmpty()) { filter = 0 }
    BackHandler(enabled = shotApp != null && find == null && sel.isEmpty()) { shotApp = null }
    // search by name and album, place, date, text and things in photos (features 17C)
    var findKind by remember { mutableStateOf<com.multiapp.data.PhotoMore.Kind?>(null) }
    var findPick by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(find) { findKind = null; findPick = null }
    val hits by produceState<List<com.multiapp.data.PhotoMore.Hit>?>(null, find, visible, com.multiapp.data.PhotoIndex.version) {
        val q = find?.trim()?.takeIf { it.isNotEmpty() }
        value = if (q == null) null else withContext(Dispatchers.Default) {
            kotlinx.coroutines.delay(150)
            runCatching { com.multiapp.data.PhotoMore.search(ctx, q, visible) }.getOrDefault(emptyList())
        }
    }
    val found = remember(hits, findKind, findPick) {
        hits?.let { h ->
            val pickHit = findPick?.let { h.getOrNull(it) }
            (pickHit?.let { listOf(it) } ?: h.filter { findKind == null || it.kind == findKind }).flatMap { it.items }.distinctBy { it.id }.sortedByDescending { it.time }
        }
    }

    val title = when {
        view == "trash" -> "Papierkorb"
        view == "fav" -> "Favoriten"
        view == "large" -> "Große Dateien"
        view?.startsWith("album:") == true -> shown.firstOrNull()?.bucket ?: "Album"
        else -> embedTitle ?: Mod.GALERIE.title
    }

    // „Ähnliche Fotos“ and „Unscharfe Fotos“ (features 18 A+B)
    if (view == "similar") {
        SimilarPhotos(visible.filter { !it.video }, onBack = { view = null }, onTrash = { items, after -> toTrash(items, after) })
        return
    }
    // the Galerie's part of the one Papierkorb: only photos and videos (picked 1C), plus what is still in Android's own bin
    if (view == "trash") {
        FileBin(BinScope.GALLERY, onBack = { view = null }, legacy = trash.orEmpty(), onLegacy = { ms, back ->
            if (back) runner.run("restore", { Gallery.restore(ctx, ms) }) { d -> reload(); if (d.ok > 0) toast(ctx, "Wiederhergestellt") }
            else runner.run("delete", { Gallery.deleteForever(ctx, ms) }) { d -> reload(); if (d.ok > 0) toast(ctx, "Endgültig gelöscht") }
        })
        return
    }
    dateFix?.let { (l, byName) -> PhotoDateDialog(l, byName) { dateFix = null; sel = emptySet(); reload() } }
    Scaffold(
        bottomBar = {
            // Galerie's own main actions below, the rest under „Mehr“
            if (sel.isNotEmpty() && !inTrash) {
                val photos = selected.count { !it.video }
                val vids = selected.size - photos
                // what fits the selection only (picked 5A), own front three per kind (4C)
                val kind = if (vids == 0) "img" else if (photos == 0) "vid" else "mix"
                com.multiapp.ui.SelBar(listOf(
                    com.multiapp.ui.SelAction(Icons.Rounded.Edit, "Bearbeiten", enabled = selected.size == 1 && photos == 1, key = "edit") { editing = selected[0]; sel = emptySet() },
                    com.multiapp.ui.SelAction(Icons.Rounded.Gif, "Als GIF", enabled = (vids == 1 && photos == 0) || (vids == 0 && photos >= 2), key = "gif") {
                        val l = selected; sel = emptySet(); VideoStudio.open(l, "gif")
                    },
                    com.multiapp.ui.SelAction(Icons.Rounded.ContentCut, "Kürzen", enabled = vids == 1 && photos == 0, key = "trim") {
                        val l = selected; sel = emptySet(); VideoStudio.open(l, "trim")
                    },
                    com.multiapp.ui.SelAction(Icons.Rounded.Dashboard, "Collage", enabled = vids == 0 && photos in 2..9, key = "collage") {
                        scope.launch {
                            val uri = withContext(Dispatchers.IO) { Gallery.collage(ctx, selected) }
                            if (uri != null) { sel = emptySet(); reload(); com.multiapp.ui.Msg.show("Collage im Ordner „Collagen“ gespeichert") }
                            else toast(ctx, "Collage konnte nicht erstellt werden")
                        }
                    },
                    // picked together 3A: the text in one photo or screenshot
                    com.multiapp.ui.SelAction(Icons.Rounded.TextFields, "Text lesen", enabled = selected.size == 1 && photos == 1, key = "ocr") { readText = selected[0] },
                    com.multiapp.ui.SelAction(Icons.Rounded.PictureAsPdf, "Als PDF", enabled = vids == 0 && photos > 0, key = "pdf") {
                        scope.launch {
                            toast(ctx, "PDF wird vorbereitet")
                            val f = withContext(Dispatchers.IO) { Gallery.pdf(ctx, selected) }
                            if (f != null) com.multiapp.data.FileOps.share(ctx, listOf(f)) else toast(ctx, "Fehler beim Teilen")
                        }
                    },
                    com.multiapp.ui.SelAction(Icons.Rounded.PhotoAlbum, "In Album", key = "album") { pickAlbum = true },
                    com.multiapp.ui.SelAction(Icons.Rounded.ContentCopy, "In Album kopieren", key = "albumCopy") { pickAlbum = false },
                    com.multiapp.ui.SelAction(Icons.Rounded.DriveFileMove, "Verschieben nach …", enabled = selected.all { it.path.isNotBlank() }, key = "move") {
                        moveTo = selected.map { java.io.File(it.path) }; sel = emptySet()
                    },
                    com.multiapp.ui.SelAction(Icons.Rounded.FileCopy, "Kopieren nach …", enabled = selected.all { it.path.isNotBlank() }, key = "copy") {
                        copyTo = selected.map { java.io.File(it.path) }; sel = emptySet()
                    },
                    com.multiapp.ui.SelAction(Icons.Rounded.DriveFileRenameOutline, "Umbenennen", enabled = selected.size == 1 && selected[0].path.isNotBlank(), key = "rename") {
                        renaming = java.io.File(selected[0].path); sel = emptySet()
                    },
                    com.multiapp.ui.SelAction(Icons.Rounded.Info, "Details", enabled = selected.size == 1 && selected[0].path.isNotBlank(), key = "details") {
                        details = java.io.File(selected[0].path)
                    },
                    // picked feature 14C: the date by hand, or from the file names (both show a preview first)
                    com.multiapp.ui.SelAction(Icons.Rounded.EditCalendar, "Datum ändern …", enabled = photos > 0, key = "date") {
                        dateFix = selected.filter { !it.video && it.id >= 0 } to false
                    },
                    com.multiapp.ui.SelAction(Icons.Rounded.EventRepeat, "Datum aus Dateiname übernehmen", key = "dateName") {
                        dateFix = selected.filter { it.id >= 0 } to true
                    },
                    com.multiapp.ui.SelAction(Icons.Rounded.Lock, "In den Tresor", key = "safe") {
                        val paths = selected.mapNotNull { it.path.takeIf { p -> p.isNotBlank() } }
                        if (paths.isNotEmpty()) { sel = emptySet(); nav.jump(Mod.TRESOR, "add:" + paths.joinToString("\n")) }
                    },
                ), title = if (selected.size == 1) selected[0].name else "${anz(selected.size, "Element")}", kind = "gal:$kind")
            }
        },
        topBar = {
            if (sel.isNotEmpty()) {
                // the same order in every area: Favorit, Teilen, Alle auswählen, Papierkorb, ⋮
                val allFav = selected.isNotEmpty() && selected.all { Gallery.isFav(it) }
                com.multiapp.ui.SelTopBar(sel.size, onClose = { sel = emptySet() },
                    fav = if (inTrash) null else allFav, onFav = { Gallery.toggleFav(selected, !allFav); if (!allFav) toast(ctx, "Zu Favoriten hinzugefügt") },
                    onShare = if (inTrash) null else { { Gallery.share(ctx, selected) } },
                    onSelectAll = { sel = shown.map { it.id }.toSet() },
                    onRange = { sel = com.multiapp.ui.fillRange(shown.map { it.id }, sel) },
                    onDelete = if (inTrash) null else { {
                        // Galerie asks first, with the same question as Dokumente
                        askTrash = true
                    } },
                    extra = {
                        if (inTrash) {
                            IconButton(onClick = {
                                runner.run("restore", { Gallery.restore(ctx, selected) }) { d -> if (d.ok > 0) { sel = emptySet(); reload() }; report(d, "Elemente aus dem Papierkorb wiederhergestellt.") }
                            }) { Icon(Icons.Rounded.Restore, "Wiederherstellen") }
                            IconButton(onClick = {
                                confirm = GalAsk("Endgültig löschen?", "${anz(selected.size, "Element")} ${wird(selected.size)} sofort gelöscht. Das kann nicht rückgängig gemacht werden.", "Löschen") {
                                    runner.run("delete", { Gallery.deleteForever(ctx, selected) }) { d -> if (d.ok > 0) { sel = emptySet(); reload() }; report(d, "Elemente wurden gelöscht.") }
                                }
                            }) { Icon(Icons.Rounded.DeleteForever, "Endgültig löschen") }
                        }
                    },
                    menu = { close ->
                        com.multiapp.ui.MenuLine("Auswahl umkehren", Icons.Rounded.FlipToBack) { close(); sel = shown.map { it.id }.toSet() - sel }
                    })
            } else TopAppBar(
                colors = com.multiapp.ui.barColors(),
                title = { com.multiapp.ui.TitleText(title) },
                navigationIcon = { IconButton(onClick = { if (find != null) find = null else if (view != null) view = null else if (chipOn) filter = 0 else (onBack ?: { nav.back() })() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") } },
                actions = {
                    if (find == null && view == null && allowed) IconButton(onClick = { find = "" }) { Icon(Icons.Rounded.Search, "Suchen") }
                    if (inTrash && trash.orEmpty().isNotEmpty()) TextButton(onClick = {
                        confirm = GalAsk("Papierkorb leeren?", "Alle ${anz(trash.orEmpty().size, "Element")} ${wird(trash.orEmpty().size)} endgültig gelöscht. Das kann nicht rückgängig gemacht werden.", "Leeren") {
                            runner.run("empty", { Gallery.deleteForever(ctx, trash.orEmpty()) }) { d -> if (d.ok > 0) reload(); report(d, "Papierkorb wurde geleert") }
                        }
                    }) { Text("Leeren") }
                    Box {
                        var albumStyle by remember { mutableStateOf(false) }
                        if (albumStyle) PartStyleSheet(com.multiapp.data.TilePart.ALBUMS) { albumStyle = false }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                        DropdownMenu(menu, { menu = false }) {
                            if (view?.startsWith("album:") == true) shown.firstOrNull()?.let { m ->
                                DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) }, text = { Text("Album umbenennen") }, onClick = { menu = false; renamingAlbum = java.io.File(m.folder) })
                                DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) }, text = { Text("Ordner ausblenden") }, onClick = { menu = false; Gallery.setHidden(m.folder, true); view = null })
                                DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Delete, null) }, text = { Text("Ordner in den Papierkorb") }, onClick = {
                                    menu = false
                                    confirm = GalAsk("Album in den Papierkorb?", "Alle ${anz(shown.size, "Element")} von „${m.bucket}“ kommen in den Papierkorb. Du kannst sie dort 30 Tage lang wiederherstellen.", "In den Papierkorb") { toTrash(shown) { view = null } }
                                })
                            }
                            if (tab == 0 || view != null) {
                                DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.ZoomIn, null) }, text = { Text("Größere Vorschau") }, enabled = prefs.galCols > 2, onClick = { menu = false; Store.prefs = prefs.copy(galCols = prefs.galCols - 1); Store.save() })
                                DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.ZoomOut, null) }, text = { Text("Kleinere Vorschau") }, enabled = prefs.galCols < 6, onClick = { menu = false; Store.prefs = prefs.copy(galCols = prefs.galCols + 1); Store.save() })
                            }
                            if (tab == 1 && view == null) DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.SwapVert, null) }, text = { Text("Alben sortieren") }, onClick = { menu = false; sortDialog = true })
                            if (view == null && (com.multiapp.data.PhotoMore.settings.similar || com.multiapp.data.PhotoMore.settings.blurry))
                                DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Dashboard, null) },
                                    text = { Text(if (com.multiapp.data.PhotoMore.settings.similar) "Ähnliche Fotos" else "Unscharfe Fotos") }, onClick = { menu = false; view = "similar" })
                            if (view == null) DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Delete, null) }, text = { Text("Papierkorb") }, onClick = { menu = false; view = "trash" })
                            DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Tune, null) }, text = { Text("Ordneroptionen") }, onClick = { menu = false; foldersDialog = true })
                            if (tab == 1 && view == null) DropdownMenuItem(leadingIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.Palette, null) }, text = { Text("Stil …") }, onClick = { menu = false; albumStyle = true })
                            DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Settings, null) }, text = { Text("Galerie-Einstellungen") }, onClick = { menu = false; settingsDialog = true })
                            if (onFiles != null && view == null) DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.TableRows, null) }, text = { Text("Als Dateiliste") }, onClick = { menu = false; onFiles() })
                            HelpMenuItem(if (embedded) Mod.DATEIEN else Mod.GALERIE) { menu = false }
                        }
                    }
                    IconButton(onClick = { nav.showSwitcher = true }) { Icon(androidx.compose.material.icons.Icons.Rounded.Apps, "Modul wechseln") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            CopyProgress()
            find?.let { q ->
                com.multiapp.ui.SearchField(q, { find = it }, "Name, Ort, Datum, Text oder Ding", onClose = { find = null })
            }
            if (allowed) PartialMediaBanner()
            when {
                found != null && allowed && all != null -> {
                    if (found.isEmpty()) com.multiapp.ui.EmptyState(androidx.compose.material.icons.Icons.Rounded.SearchOff, MaterialTheme.colorScheme.primary, "Nichts gefunden für „${find.orEmpty().trim()}“",
                        "Gesucht wird in Namen und Alben, nach Datum („Mai 2024“, „Sommer 2023“) und, sobald das Handy beim Aufladen die Fotos gelesen hat, nach Orten, Text und Dingen.", size = com.multiapp.ui.EmptySize.SEARCH,
                        onSearchAll = find?.trim()?.takeIf { it.isNotEmpty() }?.let { w -> { nav.searchEverywhere(w) } })
                    else {
                        val h = hits.orEmpty()
                        MediaGrid(found, prefs.galCols, headers = true, sel, badge = { null },
                            onToggle = { ids, on -> sel = if (on) sel + ids else sel - ids.toSet() },
                            head = if (h.size > 1 || h.any { it.kind != com.multiapp.data.PhotoMore.Kind.NAME }) { {
                                PhotoSearchHead(h, findKind, { findKind = it }, findPick, { findPick = it })
                            } } else null) { i -> viewer = found to i }
                    }
                }
                !allowed -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    // picked look 8A: the button sits in the empty page like everywhere else
                    EmptyState(Icons.Rounded.PhotoLibrary, Mod.GALERIE.color, "Zugriff auf Fotos und Videos", "Erlaube Multi-App den Zugriff, um deine Fotos und Videos ansehen zu können. Alles bleibt auf dem Handy.",
                        action = "Erlauben", onAction = {
                            perm.launch(Gallery.permissions())
                            // Refused twice: Android no longer asks, so the app's settings open
                            if (ctx is Activity && Gallery.permissions().none { ctx.shouldShowRequestPermissionRationale(it) })
                                runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + ctx.packageName))) }
                        })
                }
                all == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { androidx.compose.material3.CircularProgressIndicator() }
                view != null -> {
                    if (inTrash) Text(
                        if (android.os.Build.VERSION.SDK_INT >= 30) "Elemente im Papierkorb werden nach 30 Tagen entfernt."
                        else "Auf Android 10 kommen gelöschte Fotos in den Papierkorb von Dateien.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    if (shown.isEmpty()) EmptyState(
                        if (inTrash) Icons.Rounded.Delete else if (view == "fav") Icons.Rounded.StarBorder else Icons.Rounded.PhotoLibrary, Mod.GALERIE.color,
                        when (view) { "trash" -> "Der Papierkorb ist leer"; "fav" -> "Du hast keine Favoriten"; else -> "Dieser Ordner ist leer" },
                        when (view) { "trash" -> "Gelöschte Fotos und Videos werden hier angezeigt."; "fav" -> "Tippe beim Ansehen oben auf den Stern, um ein Foto als Favorit zu markieren."; else -> "" },
                    )
                    else MediaGrid(shown, prefs.galCols, headers = view != "large", sel,
                        badge = { m ->
                            when (view) {
                                "large" -> fmtSize(m.size)
                                "trash" -> if (m.expires > 0) "${((m.expires - System.currentTimeMillis()) / 86_400_000L).coerceAtLeast(0)} T." else null
                                else -> null
                            }
                        },
                        onToggle = { ids, on -> sel = if (on) sel + ids else sel - ids.toSet() },
                    ) { i -> if (!inTrash) viewer = shown to i }
                }
                else -> {
                    TabRow(tab) {
                        Tab(tab == 0, { tab = 0; sel = emptySet(); if (!embedded) rememberTab(0) }, text = { Text("Fotos") })
                        Tab(tab == 1, { tab = 1; sel = emptySet(); if (!embedded) rememberTab(1) }, text = { Text("Alben") })
                        // Personen, Tiere, Dinge as circles (17 follow-up C)
                        if (!embedded && onlyVideo == null) Tab(tab == 2, { tab = 2; sel = emptySet(); rememberTab(2) }, text = { Text("Entdecken") })
                    }
                    if (tab == 2 && !embedded && onlyVideo == null) {
                        DiscoverTab(remember(base, prefs.galHidden) { base.filter { it.folder !in prefs.galHidden } }) { list, i -> viewerPlay = false; viewer = list to i }
                    } else if (tab == 0) {
                        // the chip row slides away while scrolling down and comes back as soon as you scroll up
                        val hide = com.multiapp.ui.rememberHideOnScroll()
                        com.multiapp.ui.ScrollAway(hide) {
                            if (shotMode && shotCounts.isNotEmpty()) androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth(),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item(key = "back") { ShotBackChip { filter = 0; shotApp = null; sel = emptySet() } }
                                shotAppChips(shotCounts, shotApp) { shotApp = it; sel = emptySet() }
                            } else Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                chips.forEachIndexed { i, f -> FilterChip(filter == i, { filter = i; sel = emptySet() }, { Text(f, maxLines = 1) }) }
                            }
                        }
                        val vids = remember(visible) { visible.filter { it.video } }
                        // the video row is part of the grid, so it scrolls with it
                        val showVids = onlyVideo == null && filter == 0 && prefs.galVideoRow && vids.isNotEmpty()
                        // a trip that just ended (picked together 15A): make an album or a collage of its photos
                        val trip = if (onlyVideo == null && filter == 0) trips.firstOrNull() else null
                        val mems = if (onlyVideo == null && filter == 0) memories else emptyList()
                        val head: (@Composable () -> Unit)? = if (showVids || trip != null || mems.isNotEmpty()) { {
                            Column {
                                if (mems.isNotEmpty()) MemoryRow(mems, galEvents) { m -> viewerPlay = true; viewer = m.items to 0 }
                                if (trip != null) TripCard(trip,
                                    onAlbum = {
                                        val items = trip.photos
                                        runner.run("move", { Gallery.move(ctx, items, Gallery.newAlbumPath(trip.ev.title)) }) { d ->
                                            if (d.ok > 0) { EventPhotos.dismiss(ctx, trip.key); tripTick++; reload() }
                                            report(d, "Album „${trip.ev.title.trim()}“ mit ${anz(d.ok, "Element")} erstellt.")
                                        }
                                    },
                                    onCollage = {
                                        scope.launch {
                                            val pics = trip.photos.filter { !it.video }
                                            val pick = if (pics.size <= 9) pics else (0 until 9).map { pics[it * (pics.size - 1) / 8] }
                                            val uri = withContext(Dispatchers.IO) { Gallery.collage(ctx, pick) }
                                            if (uri != null) { reload(); com.multiapp.ui.Msg.show("Collage im Ordner „Collagen“ gespeichert") }
                                            else toast(ctx, "Collage konnte nicht erstellt werden")
                                        }
                                    },
                                    onClose = { EventPhotos.dismiss(ctx, trip.key); tripTick++ })
                                if (showVids) VideoRow(vids) { i -> viewer = vids to i }
                            }
                        } } else null
                        Box(Modifier.fillMaxSize().nestedScroll(hide.connection)) {
                        if (shown.isEmpty()) EmptyState(Icons.Rounded.PhotoLibrary, Mod.GALERIE.color, "Noch nichts hier", if (filter == 0 && onlyVideo == null) "Nimm ein Foto auf. Fotos und Videos werden hier angezeigt." else "Für diesen Filter gibt es nichts.")
                        else MediaGrid(shown, prefs.galCols, headers = true, sel, badge = { null },
                            onToggle = { ids, on -> sel = if (on) sel + ids else sel - ids.toSet() }, head = head, dayLabel = { evDays[it] }) { i -> viewer = shown to i }
                        }
                    } else AlbumsTab(albums, base, onOpen = { view = it }, onHide = { Gallery.setHidden(it.folder, true) },
                        onRename = { renamingAlbum = java.io.File(it.folder) },
                        onTrash = { a -> confirm = GalAsk("Album in den Papierkorb?", "Alle ${anz(a.count, "Element")} von „${a.name}“ kommen in den Papierkorb. Du kannst sie dort 30 Tage lang wiederherstellen.", "In den Papierkorb") { toTrash(a.items) } })
                }
            }
        }
    }

    readText?.let { m -> PhotoTextSheet({ Gallery.decode(ctx, m.uri, 2400) }, nav) { readText = null; sel = emptySet() } }
    viewer?.let { (list, start) ->
        GalleryViewer(list, start,
            onEdit = { m -> editing = m },
            onTrash = { m -> viewerAsk = m },
            nav = nav,
            autoPlay = viewerPlay,
        ) { viewer = null; viewerPlay = false }
        viewerAsk?.let { m ->
            com.multiapp.ui.TrashAskDialog(1, { viewerAsk = null }) {
                viewerAsk = null
                toTrash(listOf(m)) { val l = list - m; viewer = if (l.isEmpty()) null else l to list.indexOf(m).coerceAtMost(l.lastIndex) }
            }
        }
    }
    moveTo?.let { l -> MoveToSheet(l, true, onDismiss = { moveTo = null }) { reload() } }
    copyTo?.let { l -> MoveToSheet(l, false, onDismiss = { copyTo = null }) { reload() } }
    renaming?.let { f -> RenameFileDialog(f, onDismiss = { renaming = null }) { reload() } }
    renamingAlbum?.let { d ->
        FileNameDialog(d, "Album umbenennen") { name ->
            renamingAlbum = null
            if (name != null) scope.launch {
                val err = withContext(Dispatchers.IO) { Gallery.renameAlbum(ctx, d.absolutePath, name) }
                if (err != null) toast(ctx, err) else { view = null; reload() }
            }
        }
    }
    details?.let { f -> PropertiesSheet(f) { details = null } }
    editing?.let { m ->
        if (m.video) VideoTrimmer(m) { saved -> editing = null; if (saved) { viewer = null; reload() } }
        else PhotoEditor(m, m.uri) { saved -> editing = null; if (saved != null) { viewer = null; reload() } }
    }
    pickAlbum?.let { move ->
        AlbumPickerDialog(albums, if (move) "In Album verschieben" else "In Album kopieren", onDismiss = { pickAlbum = null }) { rel ->
            pickAlbum = null
            val items = selected
            if (move) runner.run("move", { Gallery.move(ctx, items, rel) }) { d -> if (d.ok > 0) { sel = emptySet(); reload() }; report(d, "${anz(d.ok, "Element")} verschoben.") }
            else runner.run("copy", { Gallery.copy(ctx, items, rel) }) { d -> if (d.ok > 0) { sel = emptySet(); reload() }; report(d, "${anz(d.ok, "Element")} kopiert.") }
        }
    }
    if (foldersDialog) HiddenFoldersDialog(Gallery.albums(all.orEmpty(), 1)) { foldersDialog = false }
    if (settingsDialog) GallerySettingsDialog { settingsDialog = false }
    if (sortDialog) com.multiapp.ui.ChoiceSheet("Alben sortieren",
        listOf("Zuletzt geändert", "Name (A–Z)", "Name (Z–A)", "Größe", "Anzahl").mapIndexed { i, l -> com.multiapp.ui.Choice(i, l) },
        prefs.galSort, onDismiss = { sortDialog = false }) { i -> Store.prefs = Store.prefs.copy(galSort = i); Store.save() }
    if (askTrash) com.multiapp.ui.TrashAskDialog(selected.size, { askTrash = false }) { askTrash = false; toTrash(selected) }
    confirm?.let { a ->
        com.multiapp.ui.ConfirmDialog(a.title, a.text, a.verb, { confirm = null }) { confirm = null; a.action() }
    }
}

/** A question before deleting in the Galerie: title, text and the button's verb. */
private class GalAsk(val title: String, val text: String, val verb: String, val action: () -> Unit)

// ------------------------------------------------------------------------------------------------ grid

private sealed class Cell {
    class Head(val day: LocalDate, val ids: List<Long>) : Cell()
    class Item(val m: Media, val index: Int) : Cell()
}

private fun dayTitle(d: LocalDate): String {
    val t = LocalDate.now()
    return when {
        d == t -> "Heute"
        d == t.minusDays(1) -> "Gestern"
        d.year == t.year -> d.deShort()
        else -> d.format(java.time.format.DateTimeFormatter.ofPattern("EE, d. MMM yyyy", java.util.Locale.GERMAN))
    }
}

/** „Urlaub Kroatien ist vorbei · 214 Fotos“ with Album erstellen / Collage (picked together 15A). */
@Composable
private fun TripCard(t: EventPhotos.Trip, onAlbum: () -> Unit, onCollage: () -> Unit, onClose: () -> Unit) {
    androidx.compose.material3.Surface(shape = rs(16), color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
        Column(Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${t.ev.title.trim()} ist vorbei · ${anz(t.photos.size, "Foto")}", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                androidx.compose.material3.IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Ausblenden") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.FilledTonalButton(onClick = onAlbum) { Text("Album erstellen") }
                if (t.photos.count { !it.video } >= 2) androidx.compose.material3.OutlinedButton(onClick = onCollage) { Text("Collage") }
            }
        }
    }
}

/**
 * Photos in a grid, by day with a heading when [headers]. Tap opens, long press starts choosing;
 * while choosing a tap adds or removes, and a tap on a day's heading takes the whole day.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaGrid(
    items: List<Media>, cols: Int, headers: Boolean, sel: Set<Long>,
    badge: (Media) -> String?,
    onToggle: (List<Long>, Boolean) -> Unit,
    head: (@Composable () -> Unit)? = null,
    /** the name of that day's event next to the date (picked together 15A) */
    dayLabel: (LocalDate) -> String? = { null },
    onOpen: (Int) -> Unit,
) {
    val cells = remember(items, headers) {
        if (!headers) items.mapIndexed { i, m -> Cell.Item(m, i) }
        else {
            val out = ArrayList<Cell>(items.size + 64)
            var i = 0
            items.groupBy { millisToDate(it.time) }.forEach { (d, l) ->
                out += Cell.Head(d, l.map { it.id })
                l.forEach { out += Cell.Item(it, i++) }
            }
            out
        }
    }
    val choosing = sel.isNotEmpty()
    val px = if (cols <= 3) 384 else 256
    // hold a photo, then drag over others: all between get selected (picked 5C); dragging back lets go of them again
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val curSel by androidx.compose.runtime.rememberUpdatedState(sel)
    val curItems by androidx.compose.runtime.rememberUpdatedState(items)
    val toggle by androidx.compose.runtime.rememberUpdatedState(onToggle)
    val drag = remember {
        val base = arrayOf(emptySet<Long>()); val prev = arrayOf(emptySet<Long>())
        com.multiapp.ui.DragSel(start = { base[0] = curSel; prev[0] = emptySet() }, range = { a, b ->
            val l = curItems
            if (l.isNotEmpty()) {
                val ids = l.subList(minOf(a, b).coerceIn(0, l.lastIndex), maxOf(a, b).coerceIn(0, l.lastIndex) + 1).map { it.id }.toSet()
                val add = ids - curSel
                val drop = prev[0] - ids - base[0]
                if (add.isNotEmpty()) toggle(add.toList(), true)
                if (drop.isNotEmpty()) toggle(drop.toList(), false)
                prev[0] = ids
            }
        })
    }
    val keyIdx = remember(cells) { cells.mapNotNull { c -> (c as? Cell.Item)?.let { ("m" + it.m.id) to it.index } }.toMap() }
    LazyVerticalGrid(GridCells.Fixed(cols), Modifier.fillMaxSize().dragSelectGrid(grid, drag) { k -> keyIdx[k] }, state = grid, contentPadding = PaddingValues(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (head != null) item(key = "head", span = { GridItemSpan(maxLineSpan) }) { head() }
        items(cells, key = { c -> if (c is Cell.Head) "h" + c.day else "m" + (c as Cell.Item).m.id },
            span = { c -> GridItemSpan(if (c is Cell.Head) maxLineSpan else 1) }) { c ->
            when (c) {
                is Cell.Head -> {
                    val allIn = choosing && c.ids.all { it in sel }
                    Row(Modifier.fillMaxWidth().clip(rs(8)).clickable(enabled = choosing) { onToggle(c.ids, !allIn) }
                        .padding(start = 10.dp, end = 6.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        val evName = dayLabel(c.day)
                        Text(if (evName == null) dayTitle(c.day) else dayTitle(c.day) + " · " + evName, style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (choosing) Icon(if (allIn) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            if (allIn) "Tag abwählen" else "Ganzen Tag auswählen", tint = if (allIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                    }
                }
                is Cell.Item -> {
                    val m = c.m
                    val on = m.id in sel
                    Thumb(m, px, Modifier.aspectRatio(1f).combinedClickable(
                        onLongClick = { if (!on) onToggle(listOf(m.id), true) },
                        onClick = { if (choosing) onToggle(listOf(m.id), !on) else onOpen(c.index) },
                    ), selected = if (choosing) on else null, badge = badge(m))
                }
            }
        }
    }
}

@Composable
fun Thumb(m: Media, px: Int, modifier: Modifier, selected: Boolean? = null, badge: String? = null, corner: Int = 0) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(Gallery.cachedThumb(m, px), m.id, m.time, px) {
        if (value == null) value = withContext(Dispatchers.IO) { Gallery.thumb(ctx, m, px) }
    }
    // grey box of the final size while loading, then the picture fades in (picked 7A)
    val fade by androidx.compose.animation.core.animateFloatAsState(if (bmp != null) 1f else 0f, androidx.compose.animation.core.tween(150), label = "thumb")
    Box(modifier.clip(rs(corner)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        val pad = if (selected == true) 10.dp else 0.dp
        bmp?.let { Image(it.asImageBitmap(), m.name, Modifier.fillMaxSize().padding(pad).clip(rs(if (selected == true) 10 else corner)).graphicsLayer { alpha = fade }, contentScale = ContentScale.Crop) }
        if (m.id >= 0 && Gallery.isFav(m)) Icon(Icons.Rounded.Star, "Favorit", tint = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(4.dp).size(16.dp))
        // motion photo (picked feature 13A): known from the name, or already found in the viewer
        if (!m.video && (MotionClips.nameHint(m.name) || MotionClips.cached(m) != null))
            Icon(Icons.Rounded.MotionPhotosOn, "Bewegtes Foto", tint = Color.White, modifier = Modifier.align(Alignment.TopStart).padding(4.dp).size(16.dp))
        // bottom right: size or days left, then the video length (top right is the selection circle, like every grid)
        Column(Modifier.align(Alignment.BottomEnd).padding(4.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            badge?.let {
                Text(it, color = Color.White, fontSize = 11.sp, modifier = Modifier.clip(rs(6))
                    .background(Color.Black.copy(alpha = .5f)).padding(horizontal = 4.dp))
            }
            if (m.video) Row(Modifier.clip(rs(6)).background(Color.Black.copy(alpha = .45f)).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PlayArrow, "Video", tint = Color.White, modifier = Modifier.size(16.dp))
                Text(Gallery.duration(m.duration), color = Color.White, fontSize = 12.sp)
            }
        }
        if (selected != null) com.multiapp.ui.SelCircle(selected, Modifier.align(Alignment.TopEnd).padding(5.dp), 22.dp, onDark = true)
    }
}

// ------------------------------------------------------------------------------------------------ albums

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumsTab(albums: List<Album>, all: List<Media>, onOpen: (String) -> Unit, onHide: (Album) -> Unit, onRename: (Album) -> Unit, onTrash: (Album) -> Unit) {
    // Kachel-Stil: A 3 per row / C 2 per row wide, both with the text on the picture; TODAY = as before.
    // Always the „Galerie › Alben“ style, wherever the albums show (Galerie, Dateien › Bilder/Videos, picked 8A).
    val arr = com.multiapp.data.TileStyle.current.albums
    if (arr != com.multiapp.data.AlbumsArrangement.TODAY) {
        com.multiapp.ui.InPart(com.multiapp.data.TilePart.ALBUMS) { AlbumsStyled(arr, albums, all, onOpen, onHide, onRename, onTrash) }
        return
    }
    val primary = android.os.Environment.getExternalStorageDirectory().path
    LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShortcutCard(Icons.Rounded.Star, "Favoriten", Modifier.weight(1f)) { onOpen("fav") }
                ShortcutCard(Icons.Rounded.Straighten, "Große Dateien", Modifier.weight(1f)) { onOpen("large") }
                ShortcutCard(Icons.Rounded.Delete, "Papierkorb", Modifier.weight(1f)) { onOpen("trash") }
            }
        }
        if (albums.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            EmptyState(Icons.Rounded.PhotoLibrary, Mod.GALERIE.color, "Keine Alben", if (all.isEmpty()) "Nimm ein Foto auf." else "Alle Ordner sind ausgeblendet (Ordneroptionen).")
        }
        items(albums, key = { it.id }) { a ->
            var menu by remember { mutableStateOf(false) }
            Column(Modifier.clip(rs(14)).combinedClickable(onLongClick = { menu = true }) { onOpen("album:${a.id}") }) {
                Box {
                    Thumb(a.cover, 384, Modifier.fillMaxWidth().aspectRatio(1f), corner = 14)
                    if (!a.folder.startsWith(primary)) Icon(Icons.Rounded.SdCard, "Ordner ist auf SD-Karte oder USB-Stick", tint = Color.White,
                        modifier = Modifier.align(Alignment.TopStart).padding(6.dp).size(20.dp))
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) }, text = { Text("Umbenennen") }, onClick = { menu = false; onRename(a) })
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) }, text = { Text("Ausblenden") }, onClick = { menu = false; onHide(a) })
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Delete, null) }, text = { Text("Ordner in den Papierkorb") }, onClick = { menu = false; onTrash(a) })
                    }
                }
                Text(a.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp, start = 2.dp))
                Text(if (a.count == 1) "1 Element" else "${anz(a.count, "Element")}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 2.dp))
            }
        }
    }
}

/** Galerie › Alben in the Kachel-Stil: one slim shortcut row, then the albums with name and count on a dark fade over the picture. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AlbumsStyled(arr: com.multiapp.data.AlbumsArrangement, albums: List<Album>, all: List<Media>, onOpen: (String) -> Unit,
                         onHide: (Album) -> Unit, onRename: (Album) -> Unit, onTrash: (Album) -> Unit) {
    val style = com.multiapp.ui.tileStyleHere()
    val primary = android.os.Environment.getExternalStorageDirectory().path
    val gap = style.spacing.gapDp.dp
    val pad = style.spacing.padDp.dp
    val corner = style.spacing.corner(14)
    val wide = arr == com.multiapp.data.AlbumsArrangement.C
    LazyVerticalGrid(GridCells.Fixed(if (wide) 2 else 3), Modifier.fillMaxSize(), contentPadding = PaddingValues(pad),
        horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                SlimShortcut(Icons.Rounded.Star, "Favoriten", corner, Modifier.weight(1f)) { onOpen("fav") }
                SlimShortcut(Icons.Rounded.Straighten, "Große Dateien", corner, Modifier.weight(1f)) { onOpen("large") }
                SlimShortcut(Icons.Rounded.Delete, "Papierkorb", corner, Modifier.weight(1f)) { onOpen("trash") }
            }
        }
        if (albums.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            EmptyState(Icons.Rounded.PhotoLibrary, Mod.GALERIE.color, "Keine Alben", if (all.isEmpty()) "Nimm ein Foto auf." else "Alle Ordner sind ausgeblendet (Ordneroptionen).")
        }
        items(albums, key = { it.id }) { a ->
            var menu by remember { mutableStateOf(false) }
            Box(Modifier.fillMaxWidth().aspectRatio(if (wide) 1.25f else 0.82f).clip(rs(corner))
                .combinedClickable(onLongClick = { menu = true }) { onOpen("album:${a.id}") }) {
                Thumb(a.cover, if (wide) 512 else 384, Modifier.fillMaxSize(), corner = corner)
                // dark fade at the bottom so the name stays readable on any picture
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.55f)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)))))
                Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Text(a.name, color = Color.White, style = if (wide) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelLarge,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(if (a.count == 1) "1 Element" else "${anz(a.count, "Element")}", color = Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
                if (!a.folder.startsWith(primary)) Icon(Icons.Rounded.SdCard, "Ordner ist auf SD-Karte oder USB-Stick", tint = Color.White,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp).size(18.dp))
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) }, text = { Text("Umbenennen") }, onClick = { menu = false; onRename(a) })
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.VisibilityOff, null) }, text = { Text("Ausblenden") }, onClick = { menu = false; onHide(a) })
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Delete, null) }, text = { Text("Ordner in den Papierkorb") }, onClick = { menu = false; onTrash(a) })
                }
            }
        }
    }
}

/** One slim shortcut (symbol beside the name) for the styled Alben view. */
@Composable
private fun SlimShortcut(icon: ImageVector, label: String, corner: Int, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = rs(corner), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier.height(40.dp)) {
        Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Icon(icon, null, tint = Mod.GALERIE.color, modifier = Modifier.size(18.dp))
            com.multiapp.ui.FitText(label, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun ShortcutCard(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = rs(14), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier.height(64.dp)) {
        Column(Modifier.fillMaxSize().padding(4.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = Mod.GALERIE.color)
            com.multiapp.ui.FitText(label, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Album to move or copy into: from the bottom like every picker (picked 2A), one tap; „Neues Album …“ asks for the name. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlbumPickerDialog(albums: List<Album>, title: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var naming by remember { mutableStateOf(false) }
    if (naming) {
        NameDialog("Neues Album", "") { n -> naming = false; if (!n.isNullOrBlank()) onPick(Gallery.newAlbumPath(n)) }
        return
    }
    val cs = MaterialTheme.colorScheme
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = rs(28)) {
        Text(title, style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp).semantics { heading() })
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            items(albums.filter { it.relPath.isNotEmpty() }, key = { it.id }) { a ->
                Row(Modifier.padding(horizontal = 12.dp).fillMaxWidth().heightIn(min = 56.dp).clip(rs(12)).clickable { onPick(a.relPath) }
                    .padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Thumb(a.cover, 256, Modifier.size(44.dp), corner = 8)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(a.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(a.relPath.trimEnd('/'), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 12.dp).fillMaxWidth().heightIn(min = 52.dp).clip(rs(12)).clickable { naming = true }
                    .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(24.dp), tint = cs.primary)
                    Spacer(Modifier.width(16.dp))
                    Text("Neues Album …", style = MaterialTheme.typography.bodyLarge, color = cs.primary)
                }
            }
        }
    }
}

@Composable
private fun HiddenFoldersDialog(albums: List<Album>, onDismiss: () -> Unit) {
    val hidden = Store.prefs.galHidden
    val extra = hidden.filter { h -> albums.none { it.folder == h } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ordneroptionen") },
        text = {
            Column {
                Text("Auswählen, welche Ordner in der Galerie angezeigt werden.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(albums, key = { it.id }) { a ->
                        val on = a.folder !in hidden
                        Row(Modifier.fillMaxWidth().clip(rs(8)).clickable { Gallery.setHidden(a.folder, on) }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(on, { Gallery.setHidden(a.folder, !it) })
                            Column(Modifier.weight(1f)) {
                                Text(a.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${a.count} · ${fmtSize(a.size)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    items(extra) { f ->
                        Row(Modifier.fillMaxWidth().clickable { Gallery.setHidden(f, false) }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(false, { Gallery.setHidden(f, false) }); Text(f.substringAfterLast('/'), maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } },
    )
}

/** Standard gallery for the camera, and asking less when trashing or moving. */
@Composable
fun GallerySettingsDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Galerie-Einstellungen") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { GallerySettingsContent() } },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } },
    )
}

/** The Galerie settings, also in Einstellungen › Galerie (re-check 17A). Doesn't scroll by itself. */
@Composable
fun GallerySettingsContent() {
    val ctx = LocalContext.current
    var manage by remember { mutableStateOf(Gallery.canManageMedia(ctx)) }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) manage = Gallery.canManageMedia(ctx) }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    Column {
        Text("Beim Öffnen zeigen", style = MaterialTheme.typography.titleSmall)
        // four chips evenly in one row (bugs 12B); the stored numbers stay: 0 Fotos, 1 Alben, 2 Zuletzt, 3 Entdecken
        val fit = com.multiapp.ui.rememberFitGroup()
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0 to "Fotos", 1 to "Alben", 3 to "Entdecken", 2 to "Zuletzt").forEach { (i, t) ->
                FilterChip(Store.prefs.galStart == i, { Store.prefs = Store.prefs.copy(galStart = i); Store.save() },
                    { com.multiapp.ui.FitText(t, Modifier.fillMaxWidth(), group = fit) }, modifier = Modifier.weight(1f))
            }
        }
        Row(Modifier.fillMaxWidth().clip(rs(8)).clickable { Store.prefs = Store.prefs.copy(galVideoRow = !Store.prefs.galVideoRow); Store.save() }
            .padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Videos als Reihe oben", style = MaterialTheme.typography.titleSmall)
                Text("Unter „Alle“ stehen die Videos in einer Reihe mit großen Vorschauen, darunter die Fotos nach Tagen.", style = MaterialTheme.typography.bodySmall)
            }
            androidx.compose.material3.Switch(Store.prefs.galVideoRow, { Store.prefs = Store.prefs.copy(galVideoRow = it); Store.save() })
        }
        Spacer(Modifier.height(8.dp))
        Text("Betrachter", style = MaterialTheme.typography.titleSmall)
        Text("Fotostreifen: kleine Vorschauen über den Knöpfen. Positionslinie: nur eine dünne Linie unten. Nach unten ziehen schließt bei beiden.", style = MaterialTheme.typography.bodySmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Fotostreifen", "Positionslinie").forEachIndexed { i, t ->
                FilterChip(Store.prefs.viewerStyle == i, { Store.prefs = Store.prefs.copy(viewerStyle = i); Store.save() },
                    { Text(t, maxLines = 1) }, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(8.dp))
        // features 16A, 17C, 18 A+B
        PhotoMorePrefs()
        Spacer(Modifier.height(8.dp))
        Text("Als Standard-Galerie", style = MaterialTheme.typography.titleSmall)
        Text("Öffne die Kamera, tippe auf das kleine Vorschaubild und wähle „Multi-App Galerie“ und dann „Immer“. " +
            "Fotos und Videos aus anderen Apps öffnen sich dann auch hier. Ob das geht, entscheidet die Kamera-App: " +
            "Die Samsung-Kamera öffnet zum Beispiel immer die Samsung-Galerie.", style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = {
            runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
                .onFailure { runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) } }
        }) { Text("Standard-Apps von Android öffnen") }
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            Spacer(Modifier.height(8.dp))
            Text("Ohne Nachfrage löschen und verschieben", style = MaterialTheme.typography.titleSmall)
            Text(if (manage || Gallery.mayWrite(ctx)) "An: Android fragt nicht bei jedem Papierkorb oder Verschieben nach."
                else "Android fragt bei jedem Papierkorb und Verschieben nach. Mit „Medien verwalten“ fällt die Frage weg.",
                style = MaterialTheme.typography.bodySmall)
            if (!manage && !Gallery.mayWrite(ctx)) TextButton(onClick = { Gallery.manageMediaIntent(ctx)?.let { runCatching { ctx.startActivity(it) } } }) { Text("„Medien verwalten“ erlauben") }
        }
        Spacer(Modifier.height(8.dp))
        Text("Alles bleibt offline auf dem Handy. Die Galerie nutzt den Papierkorb von Android: Gelöschtes bleibt 30 Tage.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Keeps the last tab for "Beim Öffnen zeigen: Zuletzt". */
private fun rememberTab(t: Int) {
    if (Store.prefs.galLastTab != t) { Store.prefs = Store.prefs.copy(galLastTab = t); Store.save() }
}

// ------------------------------------------------------------------------------------------------ picker (other apps ask for a photo)

/** Choose photos or videos for another app (PICK / GET_CONTENT). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryPicker(videos: Boolean?, multiple: Boolean, onCancel: () -> Unit, onPick: (List<Media>) -> Unit) {
    val ctx = LocalContext.current
    var allowed by remember { mutableStateOf(Gallery.hasPermission(ctx)) }
    var all by remember { mutableStateOf<List<Media>?>(null) }
    var sel by remember { mutableStateOf(setOf<Long>()) }
    var album by remember { mutableStateOf<Long?>(null) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { allowed = Gallery.hasPermission(ctx) }
    LaunchedEffect(Unit) { if (!allowed) perm.launch(Gallery.permissions()) }
    LaunchedEffect(allowed) { if (allowed) all = withContext(Dispatchers.IO) { Gallery.load(ctx) }.filter { videos == null || it.video == videos } }
    val shown = remember(all, album) { all.orEmpty().filter { album == null || it.bucketId == album } }
    val albums = remember(all) { Gallery.albums(all.orEmpty()) }
    BackHandler { onCancel() }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(if (sel.isEmpty()) (if (multiple) "Elemente auswählen" else "Element auswählen") else "${sel.size} ausgewählt") },
            navigationIcon = { IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, "Abbrechen") } },
            actions = { if (multiple && sel.isNotEmpty()) Button(onClick = { onPick(all.orEmpty().filter { it.id in sel }) }, Modifier.padding(end = 8.dp)) { Text("Fertig") } },
        )
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (!allowed) EmptyState(Icons.Rounded.PhotoLibrary, Mod.GALERIE.color, "Zugriff auf Fotos und Videos", "Erlaube den Zugriff, um ein Foto auszuwählen.")
            else {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(album == null, { album = null }, { Text("Alle") })
                    albums.forEach { a -> FilterChip(album == a.id, { album = a.id }, { Text(a.name, maxLines = 1) }) }
                }
                MediaGrid(shown, 4, headers = true, sel, badge = { null },
                    onToggle = { ids, on ->
                        if (multiple) { sel = if (on) sel + ids else sel - ids.toSet() }
                        else { shown.firstOrNull { it.id == ids.first() }?.let { onPick(listOf(it)) } }
                    },
                ) { i -> if (multiple && sel.isNotEmpty()) { val id = shown[i].id; sel = if (id in sel) sel - id else sel + id } else onPick(listOf(shown[i])) }
            }
        }
    }
}

/** Galerie-Einstellungen › „Videos als Reihe oben“: wide previews with length, newest first. */
@Composable
private fun VideoRow(vids: List<Media>, onOpen: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Videos", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text("${vids.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(vids.size.coerceAtMost(60), key = { vids[it].id }) { i ->
            Thumb(vids[i], 384, Modifier.width(168.dp).height(96.dp).clickable { onOpen(i) }, corner = 12)
        }
    }
}
