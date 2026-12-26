package com.multiapp.screens

import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.ViewDay
import com.multiapp.data.PhotoSplit
import com.multiapp.ui.searchEverywhere
import com.multiapp.ui.anz
import com.multiapp.ui.wird

import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.MotionPhotosOn
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
    var pickAlbum by remember { mutableStateOf<Boolean?>(null) } // true = move, false = copy
    var foldersDialog by remember { mutableStateOf(false) }
    var settingsDialog by remember { mutableStateOf(false) }
    var viewSheet by remember { mutableStateOf(false) }
    // the step after 6 per row: whole months with tiny pictures (picked rows 3B)
    val months = remember { mutableStateOf(false) }
    // the question before deleting: its own title and verb per case (bugs 17A), no more „Sicher?“ / „Ja“
    var confirm by remember { mutableStateOf<GalAsk?>(null) }
    val prefs = Store.prefs

    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { allowed = Gallery.hasPermission(ctx); tick++ }
    LaunchedEffect(Unit) { if (!allowed) perm.launch(Gallery.permissions()) }
    // keyed on the action, so the Fotorahmen widget also works while Galerie is already open
    LaunchedEffect(nav.pending) {
        val a = (if (embedded) null else nav.takeFor(Mod.GALERIE)) ?: return@LaunchedEffect
        if (a == "trash") view = "trash"
        // from Dateien › Speicheranalyse (features 18) and from the Heute card's „Vor 1 Jahr“ (16A)
        if (a == "similar") view = "similar"
        if (a.startsWith("memory:")) memOpen = a.removePrefix("memory:").toIntOrNull()
        // from the Fotorahmen widget (pick 9C): its album
        if (a.startsWith("album:")) { viewer = null; memOpen = null; view = a }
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
    /** the album that is open, for its own number per row (picked rows 5D) */
    val albumKey = if (view?.startsWith("album:") == true) shown.firstOrNull()?.let { "album:" + it.folder } else null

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
                    onDelete = if (inTrash) null else { { val l = selected; com.multiapp.ui.DeleteAsk.run(l.size) { toTrash(l) } } },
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
                        // picked flow 5C: without headings (and with them) every photo of the same day or month as the marked ones
                        fun whole(part: PhotoSplit) {
                            close()
                            val days = selected.map { part.start(millisToDate(it.time)) }.toSet()
                            sel = sel + shown.filter { part.start(millisToDate(it.time)) in days }.map { it.id }
                        }
                        com.multiapp.ui.MenuLine("Ganzer Tag", Icons.Rounded.Today) { whole(PhotoSplit.DAYS) }
                        com.multiapp.ui.MenuLine("Ganzer Monat", Icons.Rounded.CalendarMonth) { whole(PhotoSplit.MONTHS) }
                        com.multiapp.ui.MenuLine("Auswahl umkehren", Icons.Rounded.FlipToBack) { close(); sel = shown.map { it.id }.toSet() - sel }
                    })
            } else TopAppBar(
                colors = com.multiapp.ui.barColors(),
                title = { com.multiapp.ui.TitleText(title) },
                navigationIcon = { IconButton(onClick = { if (find != null) find = null else if (view != null) view = null else if (chipOn) filter = 0 else (onBack ?: { nav.back() })() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") } },
                actions = {
                    // picked flow 3B: one tap between the last split and one flow
                    if (allowed && !inTrash && view != "large" && view != "similar" && (tab == 0 || view != null || find != null)) {
                        val flow = photoSplit(albumKey) == PhotoSplit.NONE
                        IconButton(onClick = {
                            val now = flipPhotoSplit(albumKey)
                            com.multiapp.ui.Msg.show(if (now == PhotoSplit.NONE) "Ohne Aufteilung" else "Aufgeteilt nach: ${now.label}")
                        }) {
                            Icon(Icons.Rounded.ViewDay, if (flow) "Nach Datum aufteilen" else "Ohne Aufteilung",
                                tint = if (flow) MaterialTheme.colorScheme.primary else androidx.compose.material3.LocalContentColor.current)
                        }
                    }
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
                            if (tab != 2 || view != null) com.multiapp.ui.MenuLine("Ansicht …", Icons.Rounded.GridView) { menu = false; viewSheet = true }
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
                        MediaGrid(found, headers = true, sel, months = months, badge = { null },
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
                    else MediaGrid(shown, headers = view != "large", sel, months = months, own = albumKey,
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
                    // Personen, Tiere, Dinge as circles (17 follow-up C)
                    com.multiapp.ui.FitTabs(listOf("Fotos", "Alben") + if (!embedded && onlyVideo == null) listOf("Entdecken") else emptyList(), tab) {
                        tab = it; sel = emptySet(); if (!embedded) rememberTab(it)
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
                        else MediaGrid(shown, headers = true, sel, months = months, badge = { null },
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
            onTrash = { m -> com.multiapp.ui.DeleteAsk.run(1) { toTrash(listOf(m)) { val l = list - m; viewer = if (l.isEmpty()) null else l to list.indexOf(m).coerceAtMost(l.lastIndex) } } },
            nav = nav,
            autoPlay = viewerPlay,
        ) { viewer = null; viewerPlay = false }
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
    if (viewSheet) {
        if (tab == 1 && view == null && find == null) AlbumsViewSheet { viewSheet = false }
        else PhotosViewSheet(months, albumKey, canMonths = view != "large", onMore = { viewSheet = false; settingsDialog = true }) { viewSheet = false }
    }
    confirm?.let { a ->
        com.multiapp.ui.ConfirmDialog(a.title, a.text, a.verb, { confirm = null }) { confirm = null; a.action() }
    }
}

/** A question before deleting in the Galerie: title, text and the button's verb. */
private class GalAsk(val title: String, val text: String, val verb: String, val action: () -> Unit)

// ------------------------------------------------------------------------------------------------ grid

private sealed class Cell {
    class Head(val day: LocalDate, val ids: List<Long>, val part: PhotoSplit) : Cell()
    /** [fit] only for whole photos: its share of the row and its height; [month] stands on the first photo of a month */
    class Item(val m: Media, val index: Int, val fit: com.multiapp.data.GridCols.Fit? = null, val month: String? = null) : Cell()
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
            com.multiapp.ui.WrapRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.FilledTonalButton(onClick = onAlbum) { Text("Album erstellen") }
                if (t.photos.count { !it.video } >= 2) androidx.compose.material3.OutlinedButton(onClick = onCollage) { Text("Collage") }
            }
        }
    }
}

/**
 * Photos in a grid; with [headers] split by day, week, month, year or not at all, as chosen ([photoSplit]). Two fingers change how many go in a row ([own] = the open
 * album's own number); one step after 6 come whole [months] with tiny pictures, a tap there goes back to that photo.
 * Tap opens, long press starts choosing;
 * while choosing a tap adds or removes, and a tap on a day's heading takes the whole day.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaGrid(
    items: List<Media>, headers: Boolean, sel: Set<Long>,
    badge: (Media) -> String?,
    onToggle: (List<Long>, Boolean) -> Unit,
    head: (@Composable () -> Unit)? = null,
    /** the name of that day's event next to the date (picked together 15A) */
    dayLabel: (LocalDate) -> String? = { null },
    own: String? = null,
    months: androidx.compose.runtime.MutableState<Boolean> = remember { mutableStateOf(false) },
    onOpen: (Int) -> Unit,
) {
    val byMonth = months.value && headers
    val choosing = sel.isNotEmpty()
    val split = if (headers) photoSplit(own) else PhotoSplit.NONE
    /** one continuous flow, also in the tiny pictures (picked flow 2 · 3A) */
    val flow = headers && split == PhotoSplit.NONE
    // the headings there are now: tiny pictures by month, and in the flow the days while selecting if wanted (5B)
    val part = when {
        flow -> if (choosing && !byMonth && Store.prefs.views.splitChoosing) PhotoSplit.DAYS else PhotoSplit.NONE
        byMonth -> PhotoSplit.MONTHS
        else -> split
    }
    val labels = flow && !byMonth && part == PhotoSplit.NONE && Store.prefs.views.datePhoto
    val inOrder = remember(items, flow) { flow && PhotoSplit.inOrder(items.map { it.time }) }
    val per = gridCols(com.multiapp.data.GridArea.PHOTOS, own)
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    val cols = if (byMonth) (conf.screenWidthDp / 45).coerceAtLeast(8) else per
    val whole = Store.prefs.galWhole && !byMonth
    // uncut photos: their rows are worked out for this width
    val rowWidth = if (whole) (conf.screenWidthDp - 4).toFloat() else 0f
    val cells = remember(items, part, byMonth, labels, inOrder, whole, if (whole) cols else 0, rowWidth) {
        val out = ArrayList<Cell>(items.size + 64)
        var i = 0
        val starts = if (labels && inOrder) PhotoSplit.monthStarts(items.map { millisToDate(it.time) }) else emptySet()
        fun month(at: Int, m: Media) = if (at in starts) PhotoSplit.shortMonth(millisToDate(m.time)) else null
        fun add(l: List<Media>) {
            if (!whole) { l.forEach { out += Cell.Item(it, i, month = month(i, it)); i++ }; return }
            val fits = com.multiapp.data.GridCols.justify(l.map { if (it.width > 0 && it.height > 0) it.width.toFloat() / it.height else 1f }, rowWidth, cols)
            l.forEachIndexed { k, m -> out += Cell.Item(m, i, fits[k], month(i, m)); i++ }
        }
        if (part == PhotoSplit.NONE) add(items)
        else items.groupBy { part.start(millisToDate(it.time)) }.forEach { (d, l) -> out += Cell.Head(d, l.map { it.id }, part); add(l) }
        out
    }
    val px = when { byMonth -> 128; cols == 1 -> 768; cols == 2 -> 512; cols <= 3 || whole -> 384; else -> 256 }
    /** the photo tapped in the months: the grid goes there once the days are back */
    var jump by remember { mutableStateOf<Long?>(null) }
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
    val top = if (head != null) 1 else 0
    KeepPlace(grid, part) { k -> cells.indexOfFirst { it is Cell.Item && "m" + it.m.id == k }.let { if (it >= 0) it + top else -1 } }
    val keyIdx = remember(cells) { cells.mapNotNull { c -> (c as? Cell.Item)?.let { ("m" + it.m.id) to it.index } }.toMap() }
    BackHandler(byMonth) { months.value = false }
    LaunchedEffect(jump, cells) {
        val id = jump ?: return@LaunchedEffect
        if (byMonth) return@LaunchedEffect
        val at = cells.indexOfFirst { it is Cell.Item && it.m.id == id }
        if (at >= 0) grid.scrollToItem(at + if (head != null) 1 else 0, -grid.layoutInfo.viewportSize.height / 3)
        jump = null
    }
    val area = com.multiapp.data.GridArea.PHOTOS
    val now = gridNumber(area, own)
    PinchGrid(area, Modifier.fillMaxSize(), onStep = { d ->
        if (byMonth) { if (d < 0) { months.value = false; perRow(now) } else null }
        else {
            val n = com.multiapp.data.GridCols.step(area, now, d)
            if (n != null) { setGridCols(gridKey(area, own), n); perRow(n) }
            else if (d > 0 && headers) { months.value = true; if (flow) "Ganz klein" else "Ganze Monate" }
            else null
        }
    }) {
    LazyVerticalGrid(GridCells.Fixed(if (whole) com.multiapp.data.GridCols.TRACKS else cols),
        Modifier.fillMaxSize().dragSelectGrid(grid, drag) { k -> keyIdx[k] }, state = grid, contentPadding = PaddingValues(2.dp),
        horizontalArrangement = Arrangement.spacedBy(if (whole) 0.dp else if (byMonth) 1.dp else 2.dp),
        verticalArrangement = Arrangement.spacedBy(if (whole) 0.dp else if (byMonth) 1.dp else 2.dp)) {
        if (head != null) item(key = "head", span = { GridItemSpan(maxLineSpan) }) { head() }
        items(cells, key = { c -> if (c is Cell.Head) "h" + c.day else "m" + (c as Cell.Item).m.id },
            span = { c -> GridItemSpan(if (c is Cell.Item) c.fit?.span ?: 1 else maxLineSpan) }) { c ->
            when (c) {
                is Cell.Head -> {
                    val allIn = choosing && c.ids.all { it in sel }
                    Row(Modifier.fillMaxWidth().clip(rs(8)).clickable(enabled = choosing) { onToggle(c.ids, !allIn) }
                        .padding(start = 10.dp, end = 6.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        val evName = if (c.part != PhotoSplit.DAYS) null else dayLabel(c.day)
                        Text(if (c.part != PhotoSplit.DAYS) c.part.title(c.day, LocalDate.now()) else if (evName == null) dayTitle(c.day) else dayTitle(c.day) + " · " + evName, style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (choosing) Icon(if (allIn) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            when (c.part) {
                                PhotoSplit.WEEKS -> if (allIn) "Woche abwählen" else "Ganze Woche auswählen"
                                PhotoSplit.MONTHS -> if (allIn) "Monat abwählen" else "Ganzen Monat auswählen"
                                PhotoSplit.YEARS -> if (allIn) "Jahr abwählen" else "Ganzes Jahr auswählen"
                                else -> if (allIn) "Tag abwählen" else "Ganzen Tag auswählen"
                            }, tint = if (allIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                    }
                }
                is Cell.Item -> {
                    val m = c.m
                    val on = m.id in sel
                    Thumb(m, px, (c.fit?.let { Modifier.height(it.height.dp).padding(1.dp) } ?: Modifier.aspectRatio(1f)).combinedClickable(
                        onLongClick = { if (!on) onToggle(listOf(m.id), true) },
                        onClick = {
                            if (choosing) onToggle(listOf(m.id), !on)
                            else if (byMonth) { jump = m.id; months.value = false }
                            else onOpen(c.index)
                        },
                    ), selected = if (choosing) on else null, badge = if (byMonth) null else badge(m), tiny = byMonth, month = if (choosing) null else c.month)
                }
            }
        }
    }
    // the date over the flow (picked flow 1)
    if (part == PhotoSplit.NONE && inOrder) FlowDates(grid) { at -> (cells.getOrNull(at - top) as? Cell.Item)?.let { millisToDate(it.m.time) } }
    }
}

@Composable
fun Thumb(m: Media, px: Int, modifier: Modifier, selected: Boolean? = null, badge: String? = null, corner: Int = 0,
          /** too small for the signs on it (whole months) */
          tiny: Boolean = false,
          /** the month, on its first photo in the flow */
          month: String? = null) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(Gallery.cachedThumb(m, px), m.id, m.time, px) {
        if (value == null) value = withContext(Dispatchers.IO) { Gallery.thumb(ctx, m, px) }
    }
    // grey box of the final size while loading, then the picture fades in (picked 7A)
    val fade by androidx.compose.animation.core.animateFloatAsState(if (bmp != null) 1f else 0f, androidx.compose.animation.core.tween(150), label = "thumb")
    Box(modifier.clip(rs(corner)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        val pad = if (selected != true) 0.dp else if (tiny) 4.dp else 10.dp
        bmp?.let { Image(it.asImageBitmap(), m.name, Modifier.fillMaxSize().padding(pad).clip(rs(if (selected == true) 10 else corner)).graphicsLayer { alpha = fade }, contentScale = ContentScale.Crop) }
        if (tiny) {
            if (selected != null) com.multiapp.ui.SelCircle(selected, Modifier.align(Alignment.TopEnd).padding(2.dp), 14.dp, onDark = true)
            return@Box
        }
        if (m.id >= 0 && Gallery.isFav(m)) Icon(Icons.Rounded.Star, "Favorit", tint = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(4.dp).size(16.dp))
        // at the bottom, above what already stands there (star, length of a video)
        if (month != null) Box(Modifier.align(Alignment.BottomStart).padding(start = 3.dp, end = 3.dp, bottom = if (m.video || badge != null || (m.id >= 0 && Gallery.isFav(m))) 24.dp else 4.dp)
            .clip(rs(6)).background(Color.Black.copy(alpha = .6f)).padding(horizontal = 5.dp, vertical = 1.dp)) {
            com.multiapp.ui.FitText(month, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
        }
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

// ------------------------------------------------------------------------------------------------ albums (the tab itself: AlbumsUi.kt)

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
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss,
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
    var albumLook by remember { mutableStateOf(false) }
    if (albumLook) AlbumsViewSheet { albumLook = false }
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
        // picked flow 3D: the same as in „Ansicht …“, and the switch that isn't there
        Label("Fotos aufteilen nach")
        SplitRow()
        Text("Ohne: alle Fotos und Videos laufen ohne Datumszeilen durch. Gilt für Galerie, Bilder, Videos und Screenshots.", style = MaterialTheme.typography.bodySmall)
        Label("Datum zeigen")
        FlowDateRow()
        Text("Nur bei „Ohne“: der Monat beim Scrollen, der Monat auf dem ersten Foto oder ein Griff rechts, mit dem du schnell weit zurück kommst.", style = MaterialTheme.typography.bodySmall)
        PrefSwitch("Tage beim Auswählen zeigen", "Nur bei „Ohne“: Die Datumszeilen kommen zurück, solange du auswählst", Store.prefs.views.splitChoosing, def = false) { on -> setViews { copy(splitChoosing = on) } }
        // picked rows 1C: the same numbers as in „Ansicht …“ and with two fingers
        GridNumberRow(com.multiapp.data.GridArea.ALBUMS) { n -> pickAlbumCols(n) }
        TextButton(onClick = { albumLook = true }) { Text("Aussehen der Alben …") }
        GridNumberRow(com.multiapp.data.GridArea.PHOTOS)
        GridNumberRow(com.multiapp.data.GridArea.PICKER)
        Text("Auch in der Galerie über ⋮ › „Ansicht …“ und mit zwei Fingern.", style = MaterialTheme.typography.bodySmall)
        PrefSwitch("Ganze Fotos", "Nichts wird zum Quadrat abgeschnitten: breite Fotos bleiben breit, hohe bleiben hoch", Store.prefs.galWhole) { setPrefs(Store.prefs.copy(galWhole = it)) }
        Row(Modifier.fillMaxWidth().clip(rs(8)).clickable { Store.prefs = Store.prefs.copy(galVideoRow = !Store.prefs.galVideoRow); Store.save() }
            .padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Videos als Reihe oben", style = MaterialTheme.typography.titleSmall)
                Text("Unter „Alle“ stehen die Videos in einer Reihe mit großen Vorschauen, darunter die Fotos.", style = MaterialTheme.typography.bodySmall)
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
                MediaGrid(shown, headers = true, sel, badge = { null },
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
    val big = shelfBig(com.multiapp.data.ShelfArea.GALLERY)
    val w = shelfWidth(com.multiapp.data.ShelfArea.GALLERY, 168)
    // the newest over the whole width; a tap plays it, as on every video
    if (big) Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clickable { onOpen(0) }, contentAlignment = Alignment.Center) {
        Thumb(vids[0], 1024, Modifier.fillMaxWidth().aspectRatio(16f / 9f), corner = 16)
        Icon(Icons.Rounded.PlayArrow, "Abspielen", Modifier.size(56.dp).background(Color.Black.copy(alpha = .5f), CircleShape).padding(10.dp), tint = Color.White)
    }
    val first = if (big) 1 else 0
    androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items((vids.size - first).coerceIn(0, 60), key = { vids[it + first].id }) { n ->
            val i = n + first
            Thumb(vids[i], 384, Modifier.width(w).aspectRatio(1.75f).clickable { onOpen(i) }, corner = 12)
        }
    }
}
