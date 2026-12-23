package com.multiapp.screens

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import com.multiapp.ui.anz

import com.multiapp.ui.choice
import com.multiapp.ui.symbol
import com.multiapp.ui.tint
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.combinedClickable
import com.multiapp.ui.rs
import com.multiapp.data.HomeExtras
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import android.Manifest
import android.os.Environment
import android.os.StatFs
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.CalendarRepo
import com.multiapp.data.Ev
import com.multiapp.data.Settings
import com.multiapp.data.Release
import com.multiapp.data.Store
import com.multiapp.data.Updater
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.LaunchedEffect
import com.multiapp.ui.Mod
import com.multiapp.ui.ModIcon
import com.multiapp.ui.Nav
import com.multiapp.ui.RoundCheck
import com.multiapp.ui.deLong
import com.multiapp.ui.fmtSize
import com.multiapp.ui.millisToTime
import com.multiapp.ui.de
import com.multiapp.ui.relDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import java.time.LocalDate
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.unit.sp
import com.multiapp.data.StartArrangement
import com.multiapp.data.LiveContent
import com.multiapp.data.TileStyle
import com.multiapp.ui.StyledTile
import com.multiapp.ui.TileLayout
import com.multiapp.ui.TileLine
import com.multiapp.ui.gap
import com.multiapp.ui.pagePad

/** Order when the person has not moved any tile (the person's own pick, 2026-12-19): all 14, shown at first. */
val DEFAULT_TILES = listOf(
    Mod.AUFGABEN, Mod.NOTIZEN,
    Mod.KALENDER, Mod.UHR,
    Mod.RECHNER, Mod.DATEIEN,
    Mod.TRESOR, Mod.GALERIE,
    Mod.BIBLIOTHEK, Mod.MUSIK,
    Mod.ARCHIVE, Mod.WERKZEUGE,
    Mod.APPS, Mod.EINSTELLUNGEN,
)

/** Counts one opening of [m] for "Nach Nutzung sortieren" (only while that is on). */
fun recordTileUse(m: Mod) {
    val s = Store.settings
    if (!s.tilesByUse) return
    val today = LocalDate.now().toEpochDay().toInt()
    val use = s.tileUse.mapValues { (_, v) -> v.filter { today - it < 28 } }.filterValues { it.isNotEmpty() }.toMutableMap()
    use[m.name] = (use[m.name].orEmpty() + today).takeLast(200)
    Store.settings = s.copy(tileUse = use)
    Store.save()
}

/** How long a lifted start tile has to be held still before Symbol und Farbe opens. */
private const val RING_MS = 1000L

fun orderedTiles(s: Settings): List<Mod> {
    val base = manualTiles(s)
    if (!s.tilesByUse) return base
    // Most opened in the last 4 weeks first; ties keep the normal order; Einstellungen stays last
    val today = LocalDate.now().toEpochDay().toInt()
    fun uses(m: Mod) = s.tileUse[m.name].orEmpty().count { today - it < 28 }
    val sorted = base.filter { it != Mod.EINSTELLUNGEN }.sortedByDescending { uses(it) }
    // tiles the person moved while keeping it on stay where they were put
    return com.multiapp.data.ByUse.arrange(if (Mod.EINSTELLUNGEN in base) sorted + Mod.EINSTELLUNGEN else sorted, { it.name },
        com.multiapp.data.ByUse.pins(com.multiapp.data.ByUse.TILES))
}

/** The order without "Nach Nutzung": the person's own or the default. */
fun manualTiles(s: Settings): List<Mod> {
    if (s.tileOrder.isEmpty()) return DEFAULT_TILES.dropLast(1) + Mod.entries.filter { it !in DEFAULT_TILES } + Mod.EINSTELLUNGEN
    val known = s.tileOrder.mapNotNull { n -> Mod.entries.firstOrNull { it.name == n } }
    val added = Mod.entries.filter { it !in known }
    // areas added by an update come before Einstellungen, when that is the last tile
    if (added.isNotEmpty() && known.lastOrNull() == Mod.EINSTELLUNGEN) return known.dropLast(1) + added + Mod.EINSTELLUNGEN
    return known + added
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(nav: Nav) {
    val ctx = LocalContext.current
    // the Archive tile names the archive opened last
    LaunchedEffect(Unit) { com.multiapp.data.Opened.load(ctx) }
    // a new day at midnight or on coming back (picked 15A)
    val today = com.multiapp.ui.rememberToday()
    var customize by remember { mutableStateOf(false) }
    var openFolder by remember { mutableStateOf<com.multiapp.data.TileFolder?>(null) }
    var editTile by remember { mutableStateOf<Mod?>(null) }
    var fabOpen by remember { mutableStateOf(false) }
    var plusEdit by remember { mutableStateOf(false) }
    var speakSheet by remember { mutableStateOf(false) }
    val settings = Store.settings
    // Kachel-Stil (Einstellungen › Aussehen und Designs): TODAY keeps the page as it was
    val ts = com.multiapp.ui.tileStyleHere()
    val arr = ts.start
    val newLook = arr != StartArrangement.TODAY
    // where the + is: floating (Wie bisher, A, C), in the header (B) or the 15th tile „Neu“ (D)
    val plusTop = arr == StartArrangement.B
    val plusFloats = arr == StartArrangement.TODAY || arr == StartArrangement.A || arr == StartArrangement.C
    val searchBar = arr == StartArrangement.A || arr == StartArrangement.C
    val events by produceState(emptyList<Ev>(), Store.calVersion, today) {
        value = withContext(Dispatchers.IO) { CalendarRepo.events(ctx, today, today.plusDays(1)) }
    }
    val countdown by produceState(emptyList<com.multiapp.data.Countdown.Item>(), Store.calVersion, settings.countdownIds, settings.cardCountdown, today) {
        value = if (!settings.cardCountdown) emptyList() else withContext(Dispatchers.IO) {
            runCatching { com.multiapp.data.Countdown.items(ctx, settings.countdownIds) }.getOrDefault(emptyList())
        }
    }
    val calPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { Store.calVersion++ }
    var updateDialog by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var whatsNew by remember { mutableStateOf<Release?>(null) }
    // With auto-updates on: look for a new GitHub release when the start page opens (at most every 6 hours).
    LaunchedEffect(Unit) {
        // "Nur im WLAN" also applies here, not only to the background check
        if (Updater.auto && (!Updater.wifi || com.multiapp.data.CloudBackup.onWifi(ctx)) && System.currentTimeMillis() - Updater.lastCheck > 6 * 3600_000L) Updater.check(ctx)
    }
    // After an update: short message with a link to the release notes.
    LaunchedEffect(Updater.justUpdated) {
        val rel = Updater.justUpdated ?: return@LaunchedEffect
        Updater.justUpdated = null
        com.multiapp.ui.Undo.showAction("Aktualisiert auf ${rel.name}", "Was ist neu") { whatsNew = rel }
    }

    DayAutoRead()
    val grad = Store.look.gradient
    Box(Modifier.fillMaxSize().then(if (grad) Modifier.background(Brush.verticalGradient(
        0f to MaterialTheme.colorScheme.primaryContainer.copy(alpha = .75f), .45f to Color.Transparent)) else Modifier)) {
        Scaffold(
            containerColor = if (grad) Color.Transparent else MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    colors = if (grad) androidx.compose.material3.TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent) else androidx.compose.material3.TopAppBarDefaults.topAppBarColors(),
                    title = {
                        Column {
                            Text(greeting())
                            Text(today.deLong(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            (ctx as? android.app.Activity)?.let { a -> com.multiapp.data.QrScanner.start(a) { m -> com.multiapp.ui.toast(ctx, m) } }
                        }) { Icon(Icons.Rounded.QrCodeScanner, "QR-Code scannen") }
                        if (!searchBar) IconButton(onClick = { searching = true }) { Icon(Icons.Rounded.Search, "Suchen") }
                        IconButton(onClick = { customize = true }) { Icon(Icons.Rounded.Tune, "Startseite anpassen") }
                        // Anordnung B: the + sits up here, so it never covers a tile; long-press opens „Plus-Menü anpassen“
                        if (plusTop) Surface(
                            shape = rs(13),
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(start = 2.dp, end = 8.dp).size(40.dp).clip(rs(13))
                                .combinedClickable(onClick = { fabOpen = !fabOpen }, onLongClick = { fabOpen = false; plusEdit = true }),
                        ) { Box(contentAlignment = Alignment.Center) { Icon(if (fabOpen) Icons.Rounded.Close else Icons.Rounded.Add, if (fabOpen) "Schließen" else "Hinzufügen") } }
                    },
                )
            },
        ) { pad ->
            // Everything fits on one screen: the Heute card takes at most 40 % of the height (what does not fit
            // is behind "+ N weitere"), the tiles share the rest.
            BoxWithConstraints(
                Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()).navigationBarsPadding()
                    .then(if (newLook) Modifier.padding(start = ts.pagePad, end = ts.pagePad, bottom = if (searchBar) 16.dp else ts.pagePad)
                        else Modifier.padding(start = 14.dp, end = 14.dp, bottom = 84.dp)),
            ) {
            val cardMax = maxHeight * .4f
            val fullH = maxHeight
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(if (newLook) ts.gap.coerceAtLeast(6.dp) else 10.dp)) {
                Updater.offered?.let { rel -> UpdateBanner(rel) { updateDialog = true } }
                TipBanner(nav)
                if (settings.showCard) {
                    TodayCard(settings, events, countdown, nav, Modifier.heightIn(max = cardMax), onConnect = {
                        calPerm.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
                    }, onHide = {
                        val before = Store.settings
                        Store.settings = before.copy(showCard = false); Store.save()
                        com.multiapp.ui.Undo.show("Ausgeblendet. Wieder einblenden: Einstellungen › Startseite") {
                            Store.settings = Store.settings.copy(showCard = true); Store.save()
                        }
                    })
                }
                val tiles = orderedTiles(settings).filter { it.name !in settings.hiddenTiles }
                // tile folders (long run 3B): one place per folder, standing at its first tile
                val places = com.multiapp.data.TileFolders.cells(tiles.map { it.name }, settings.folders, settings.foldersOn)
                val folderAt = places.filter { it.folder != null }.associateBy { it.lead }
                val leads = places.map { p -> tiles.first { it.name == p.lead } }
                val chosen = when (Store.look.homeLayout) { 1 -> 3; 2 -> 1; else -> 2 }
                // Many tiles: rows that would get too low switch to one more column, so all fit evenly on one screen
                val room = fullH - (if (settings.showCard) cardMax else 0.dp)
                fun rowH(c: Int) = room / ((leads.size + c - 1) / c).coerceAtLeast(1)
                val cols = when {
                    // the new arrangements: 2 per row (A, B, C) or 3 per row with „Neu“ (D)
                    arr == StartArrangement.D -> 3
                    newLook -> 2
                    chosen == 1 && rowH(1) < 48.dp -> if (rowH(2) < 56.dp) 3 else 2
                    chosen == 2 && rowH(2) < 56.dp -> 3
                    else -> chosen
                }
                val gap = if (newLook) ts.gap else if (cols == 1) 8.dp else 10.dp
                // Anordnung D: the + is the last tile „Neu“ (null)
                val cells: List<Mod?> = if (arr == StartArrangement.D) leads + listOf<Mod?>(null) else leads
                // Long-press: the tile lifts and a ring fills for 1 s. Drag before it is full = move the tile; let it fill = Symbol und Farbe.
                val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                val bounds = remember { mutableMapOf<Mod, androidx.compose.ui.geometry.Rect>() }
                var lifted by remember { mutableStateOf<Mod?>(null) }
                var dragging by remember { mutableStateOf(false) }
                var off by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
                val ring = remember { androidx.compose.animation.core.Animatable(0f) }
                LaunchedEffect(lifted, dragging) {
                    ring.snapTo(0f)
                    if (lifted != null && !dragging) ring.animateTo(1f, androidx.compose.animation.core.tween(RING_MS.toInt(), easing = androidx.compose.animation.core.LinearEasing))
                }
                fun dropTarget(m: Mod): Mod? {
                    val c = (bounds[m] ?: return null).center + off
                    return bounds.entries.firstOrNull { it.key != m && it.key in leads && it.value.contains(c) }?.key
                }
                val over = lifted?.takeIf { dragging }?.let { dropTarget(it) }
                // held still over another tile: letting go makes a folder instead of moving
                var intoFolder by remember { mutableStateOf<Mod?>(null) }
                LaunchedEffect(over) {
                    intoFolder = null
                    if (over != null && Store.settings.foldersOn) {
                        kotlinx.coroutines.delay(FOLDER_MS)
                        intoFolder = over
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    }
                }
                fun fold(m: Mod, t: Mod) {
                    val before = Store.settings.folders
                    Store.settings = Store.settings.copy(folders = com.multiapp.data.TileFolders.put(before, m.name, t.name, t.title)); Store.save()
                    com.multiapp.ui.Undo.show("In den Ordner gelegt") { Store.settings = Store.settings.copy(folders = before); Store.save() }
                }
                fun drop(m: Mod) {
                    val t = dropTarget(m) ?: return
                    if (intoFolder == t && Store.settings.foldersOn) { fold(m, t); return }
                    val o = orderedTiles(Store.settings).map { it.name }
                    // while the app sorts by use, moving by hand asks first (off, or keep on and pin the tile there)
                    byUseMove(com.multiapp.data.ByUse.TILES, o, o.indexOf(m.name), o.indexOf(t.name)) { Store.settings = Store.settings.copy(tileOrder = it); Store.save() }
                }
                // TalkBack: "Nach vorne" / "Nach hinten" move a tile without dragging
                fun step(m: Mod, by: Int) {
                    val o = orderedTiles(Store.settings).map { it.name }
                    val i = o.indexOf(m.name); val j = i + by
                    if (i < 0 || j !in o.indices) return
                    byUseMove(com.multiapp.data.ByUse.TILES, o, i, j) { Store.settings = Store.settings.copy(tileOrder = it); Store.save() }
                }
                Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
                    cells.chunked(cols).forEach { row ->
                        Row(Modifier.weight(1f).fillMaxWidth().zIndex(if (lifted != null && lifted in row) 1f else 0f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            row.forEach { cell ->
                                if (cell == null) NewTile(ts, Modifier.weight(1f).fillMaxHeight(), fabOpen, onLong = { fabOpen = false; plusEdit = true }) { fabOpen = !fabOpen }
                                else {
                                val m: Mod = cell
                                val up = lifted == m
                                val gesture = Modifier
                                    .onGloballyPositioned { bounds[m] = it.boundsInRoot() }
                                    .zIndex(if (up) 1f else 0f)
                                    .graphicsLayer {
                                        if (up) { translationX = off.x; translationY = off.y; scaleX = 1.06f; scaleY = 1.06f }
                                    }
                                    .then(if (intoFolder == m && over == m) Modifier.border(4.dp, MaterialTheme.colorScheme.tertiary, rs(20))
                                        else if (over == m) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, rs(20)) else Modifier)
                                    .semantics {
                                        customActions = listOf(
                                            CustomAccessibilityAction("Nach vorne") { step(m, -1); true },
                                            CustomAccessibilityAction("Nach hinten") { step(m, 1); true },
                                        ) + (if (!settings.foldersOn) emptyList() else leads.getOrNull(leads.indexOf(m) - 1)?.let { p ->
                                            listOf(CustomAccessibilityAction("In einen Ordner mit ${p.title}") { fold(m, p); true }) }.orEmpty())
                                    }
                                val press = Modifier.pointerInput(m) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            val lp = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                                            lp.consume()
                                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                            lifted = m; dragging = false; off = androidx.compose.ui.geometry.Offset.Zero
                                            val start = System.currentTimeMillis()
                                            var total = androidx.compose.ui.geometry.Offset.Zero
                                            var edit = false
                                            while (true) {
                                                val left = RING_MS - (System.currentTimeMillis() - start)
                                                if (!dragging && left <= 0) { edit = true; break }
                                                val ev = if (dragging) awaitPointerEvent() else withTimeoutOrNull(left) { awaitPointerEvent() } ?: continue
                                                val ch = ev.changes.firstOrNull { it.id == lp.id } ?: ev.changes.first()
                                                if (!ch.pressed) { ch.consume(); break }
                                                val d = ch.positionChange()
                                                ch.consume()
                                                total += d
                                                if (!dragging && total.getDistance() > viewConfiguration.touchSlop) dragging = true
                                                if (dragging) off += d
                                            }
                                            if (edit) {
                                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                                if (folderAt[m.name] != null) openFolder = folderAt[m.name]?.folder else editTile = m
                                                // swallow the rest of this touch so letting go does not open the area
                                                do { val e = awaitPointerEvent(); e.changes.forEach { it.consume() } } while (e.changes.any { it.pressed })
                                            } else if (dragging) drop(m)
                                            lifted = null; dragging = false; off = androidx.compose.ui.geometry.Offset.Zero
                                        }
                                    }
                                val place = folderAt[m.name]
                                if (place != null) FolderTile(place, m, ts, arr, newLook, Modifier.weight(1f).fillMaxHeight().then(gesture), lifted = up, press = press) { openFolder = place.folder }
                                else if (newLook) StartStyledTile(m, events, ts, arr, Modifier.weight(1f).fillMaxHeight().then(gesture),
                                    ring = if (up && !dragging) ring.value else null, lifted = up, press = press) { nav.open(m) }
                                else Tile(m, tileInfo(m, events), Modifier.weight(1f).fillMaxHeight().then(gesture), cols,
                                    ring = if (up && !dragging) ring.value else null, lifted = up, press = press) { nav.open(m) }
                                }
                            }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                // Anordnung A and C: the search field beside the floating +, so the + never covers a tile
                if (searchBar) Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(onClick = { searching = true }, shape = rs(20), color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = androidx.compose.foundation.BorderStroke(1.2.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(11.dp))
                            Text("Überall suchen", color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                    // room for the + (56 dp, 16 dp from the edge)
                    Spacer(Modifier.width(72.dp + gap - ts.pagePad))
                }
            }
            }
        }

        // Quick add: scrim + menu with equal-size buttons
        AnimatedVisibility(fabOpen, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f))
                    .clickable(remember { MutableInteractionSource() }, null) { fabOpen = false },
            )
        }
        Column(
            // with the + in the header (B) the menu opens under it
            if (plusTop) Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 60.dp, end = 12.dp)
            else Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (fabOpen) {
                // one column of slim pills: the entries chosen in Einstellungen › Startseite › Plus-Menü, then „Menü anpassen …“
                if (com.multiapp.data.Voice.speakAdd)
                    QuickBtn(Icons.Rounded.Mic, "Sprechen", MaterialTheme.colorScheme.primary) { fabOpen = false; speakSheet = true }
                plusShown(Store.settings).forEach { p ->
                    QuickBtn(p.icon, p.label, p.mod.color) { fabOpen = false; plusRun(ctx, nav, p.key) }
                }
                Surface(onClick = { fabOpen = false; plusEdit = true }, shape = rs(20), color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.height(36.dp)) {
                    Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                        Text("Menü anpassen …", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            // „Halten und sprechen“: hold +, speak, let go; the app decides and offers „Rückgängig“
            // (Anordnung B: no floating +; D: only while the menu is open, as its close button)
            if (!plusTop && (plusFloats || fabOpen)) if (com.multiapp.data.Voice.holdPlus) HoldToSpeakFab(fabOpen, onClick = { fabOpen = !fabOpen }) { spoken ->
                fabOpen = false
                val done = quickCreate(ctx, nav, spoken)
                if (done != null) com.multiapp.ui.Undo.show(done.first) { done.second() }
            } else Surface(
                // like a FloatingActionButton, plus: long-press opens „Plus-Menü anpassen“
                shape = rs(16),
                color = if (fabOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                contentColor = if (fabOpen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
                shadowElevation = 6.dp,
                modifier = Modifier.size(56.dp).clip(rs(16)).combinedClickable(onClick = { fabOpen = !fabOpen }, onLongClick = { fabOpen = false; plusEdit = true }),
            ) { Box(contentAlignment = Alignment.Center) { Icon(if (fabOpen) Icons.Rounded.Close else Icons.Rounded.Add, if (fabOpen) "Schließen" else "Hinzufügen") } }
        }
    }

    if (customize) CustomizeDialog { customize = false }
    openFolder?.let { f -> TileFolderSheet(f, onChange = { openFolder = it }, onOpen = { openFolder = null; nav.open(it) }) { openFolder = null } }
    if (plusEdit) PlusMenuDialog { plusEdit = false }
    editTile?.let { m -> TileEditDialog(m) { editTile = null } }
    // Back from a module that a search hit opened shows that search again
    var searchWords by remember { mutableStateOf("") }
    LaunchedEffect(nav.searchAgain) { nav.searchAgain?.let { searchWords = it; searching = true; nav.searchAgain = null } }
    if (searching) SearchScreen(nav, searchWords) { searching = false; searchWords = "" }
    // Back closes the open + menu first
    androidx.activity.compose.BackHandler(enabled = fabOpen) { fabOpen = false }
    // „Sprechen“ from the + menu or the quick-settings tile
    if (speakSheet || (SpeakRequest.open && com.multiapp.data.Voice.speakTile))
        SpeakAddSheet(nav) { speakSheet = false; SpeakRequest.open = false }
    Updater.available?.let { rel -> if (updateDialog) UpdateDialog(rel) { updateDialog = false } }
    whatsNew?.let { WhatsNewDialog(it) { whatsNew = null } }
}

@Composable
private fun QuickBtn(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = rs(24),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = if (Store.look.seeThrough) 0.dp else 3.dp,
        modifier = Modifier.width(200.dp).height(42.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(22.dp), tint = color)
            Spacer(Modifier.width(12.dp))
            Text(label, fontWeight = FontWeight.Medium)
        }
    }
}

/** "Guten Abend, Pat" when the greeting is on, else the app name. */
private fun greeting(): String {
    val l = Store.look
    if (!l.greet) return "Multi-App"
    val h = java.time.LocalTime.now().hour
    val g = when (h) { in 5..10 -> "Guten Morgen"; in 11..17 -> "Guten Tag"; in 18..22 -> "Guten Abend"; else -> "Gute Nacht" }
    return if (l.name.isBlank()) g else "$g, ${l.name.trim()}"
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Tile(m: Mod, info: String, modifier: Modifier, cols: Int, ring: Float? = null, lifted: Boolean = false, press: Modifier = Modifier, onClick: () -> Unit) {
    val look = Store.look
    val tint = m.tint()
    val base = MaterialTheme.colorScheme.surfaceContainerLowest
    val bg = if (look.tileStyle == 1) androidx.compose.ui.graphics.lerp(base.copy(alpha = 1f), tint, .28f).copy(alpha = base.alpha) else base
    val size = look.tileSize
    Surface(
        shape = rs(20),
        color = bg,
        // A shadow under a see-through tile shows as a dark inner rectangle
        shadowElevation = if (lifted) 8.dp else if (look.seeThrough) 0.dp else 1.dp,
        // press (long-press: move or Symbol und Farbe) sits inside the click, so it sees the touch first and can stop the tap
        modifier = modifier.clip(rs(20)).combinedClickable(onClick = onClick).then(press),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val h = maxHeight
            if (cols == 3) {
                // Three columns: symbol above a short name
                Column(Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    ModIcon(m, (if (h < 80.dp) 30 else if (size == 2) 46 else 38).dp)
                    Text(m.title, style = if (size == 0) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                }
            } else if (h < 104.dp || cols == 1 || size == 0) {
                // Small tiles and list rows: symbol beside the text
                Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ModIcon(m, (if (h < 64.dp) 30 else if (size == 2) 44 else 36).dp)
                    Column(Modifier.padding(start = 10.dp).weight(1f)) {
                        Text(m.title, style = if (size == 2) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (h >= 56.dp) Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (h >= 84.dp && cols != 1) 2 else 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (cols == 1) Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    ModIcon(m, if (size == 2) 52.dp else 40.dp)
                    Column {
                        Text(m.title, style = if (size == 2) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            // long-press ring: full = Symbol und Farbe
            if (ring != null) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(28.dp), contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator(progress = { ring }, modifier = Modifier.fillMaxSize(), strokeWidth = 3.dp, color = MaterialTheme.colorScheme.primary)
                Icon(Icons.Rounded.Palette, "Symbol und Farbe", Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
            }
            // Archive tile: a thin progress bar while unpacking, packing or testing
            if (m == Mod.ARCHIVE && (com.multiapp.data.ArchiveJob.running || ArchiveTestAll.running)) {
                val p = if (ArchiveTestAll.running && ArchiveTestAll.total > 0) ArchiveTestAll.done.toFloat() / ArchiveTestAll.total else com.multiapp.data.ArchiveJob.progress
                androidx.compose.material3.LinearProgressIndicator(progress = { p }, color = tint,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).height(3.dp))
            }
            // Musik tile: play/pause right on the tile while something is loaded
            if (m == Mod.MUSIK && com.multiapp.data.Music.current != null) {
                IconButton(onClick = { com.multiapp.data.Music.toggle() }, modifier = Modifier.align(if (cols != 3 && (h < 104.dp || cols == 1 || size == 0)) Alignment.CenterEnd else Alignment.TopEnd).padding(2.dp)) {
                    Icon(if (com.multiapp.data.Music.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (com.multiapp.data.Music.playing) "Pause" else "Abspielen", tint = tint)
                }
            }
        }
    }
}

/**
 * A start tile in the Kachel-Stil (arrangements A to D): Werkzeuge look by default, the style's shape, colour,
 * symbol, spacing and info position, and the live content (short info, one or two live lines).
 * Keeps the long-press ring, the Archive progress bar and the Musik play button.
 */
@Composable
private fun StartStyledTile(m: Mod, events: List<Ev>, ts: TileStyle, arr: StartArrangement, modifier: Modifier,
                            ring: Float?, lifted: Boolean, press: Modifier, onClick: () -> Unit) {
    val tint = m.tint()
    val short = tileInfo(m, events)
    val info = if (ts.live == LiveContent.ONE) liveOne(m, events) ?: short else short
    val lines = if (ts.live == LiveContent.TWO) liveTwo(m, events) else emptyList()
    val layout = when (arr) { StartArrangement.C -> TileLayout.SIDE; StartArrangement.D -> TileLayout.COLUMN; else -> TileLayout.STACK }
    StyledTile(m.symbol(), tint, m.title, modifier, info = info, lines = lines, layout = layout, style = ts,
        nameSize = when (arr) { StartArrangement.B -> 17.5.sp; StartArrangement.D -> 15.5.sp; else -> 16.5.sp },
        infoSize = when (arr) { StartArrangement.B -> 14.sp; StartArrangement.A -> 13.sp; else -> 12.5.sp },
        symbolSize = when (arr) { StartArrangement.B -> 32.dp; StartArrangement.C -> 38.dp; StartArrangement.D -> 34.dp; else -> 30.dp },
        pad = when (arr) { StartArrangement.B -> 11.dp; StartArrangement.D -> 9.dp; else -> 10.dp },
        markSize = 84.dp, nameLines = if (arr == StartArrangement.D) 1 else 2, infoLines = if (arr == StartArrangement.B) 4 else 3,
        elevated = lifted, press = press,
        overlay = {
            // long-press ring: full = Symbol und Farbe
            if (ring != null) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(28.dp), contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator(progress = { ring }, modifier = Modifier.fillMaxSize(), strokeWidth = 3.dp, color = MaterialTheme.colorScheme.primary)
                Icon(Icons.Rounded.Palette, "Symbol und Farbe", Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
            }
            // Archive tile: a thin progress bar while unpacking, packing or testing
            if (m == Mod.ARCHIVE && (com.multiapp.data.ArchiveJob.running || ArchiveTestAll.running)) {
                val p = if (ArchiveTestAll.running && ArchiveTestAll.total > 0) ArchiveTestAll.done.toFloat() / ArchiveTestAll.total else com.multiapp.data.ArchiveJob.progress
                androidx.compose.material3.LinearProgressIndicator(progress = { p }, color = tint,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).height(3.dp))
            }
            // Musik tile: play/pause right on the tile while something is loaded
            if (m == Mod.MUSIK && com.multiapp.data.Music.current != null) {
                IconButton(onClick = { com.multiapp.data.Music.toggle() },
                    modifier = Modifier.align(if (layout == TileLayout.SIDE) Alignment.CenterEnd else Alignment.TopEnd).padding(2.dp)) {
                    Icon(if (com.multiapp.data.Music.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (com.multiapp.data.Music.playing) "Pause" else "Abspielen", tint = tint)
                }
            }
        },
        onClick = onClick)
}

/** How long a dragged tile has to rest on another until letting go makes a folder. */
private const val FOLDER_MS = 700L

/** Anordnung D: the + as the last tile „Neu“; long-press opens „Plus-Menü anpassen“. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun NewTile(ts: TileStyle, modifier: Modifier, open: Boolean, onLong: () -> Unit, onClick: () -> Unit) {
    val shape = ts.spacing.corner(22).let { rs(it) }
    Box(modifier.clip(shape).background(MaterialTheme.colorScheme.primary, shape).combinedClickable(onLongClick = onLong, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(if (open) Icons.Rounded.Close else Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(40.dp))
            Text(if (open) "Schließen" else "Neu", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun hhmm(ms: Long): String = millisToTime(ms).de()

/** Title of a note for a live line (locked notes say so, untitled ones show their first line). */
private fun noteName(n: com.multiapp.data.Note): String = when {
    n.passHash != null || com.multiapp.data.AppLock.blocks(notes = true) -> "Gesperrte Notiz"
    n.title.isNotBlank() -> n.title
    else -> n.body.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(40) ?: "Notiz"
}

/** Open tasks in the order a live line names them: today and overdue first, then important, then the rest. */
private fun nextTasks(): List<com.multiapp.data.Task> = Store.tasks.filter { !it.done }
    .sortedWith(compareByDescending<com.multiapp.data.Task> { it.forToday }.thenByDescending { it.important }.thenBy { it.due ?: Long.MAX_VALUE })

private fun upcomingEvents(events: List<Ev>): List<Ev> {
    val now = System.currentTimeMillis()
    return events.filter { it.end > now }.sortedBy { if (it.allDay) Long.MIN_VALUE else it.begin }
}

private fun evText(e: Ev): String = if (e.allDay) "Heute: ${e.title}" else "${hhmm(e.begin)} ${e.title}"

private fun alarmText(): String? = com.multiapp.data.Clock.upcoming()?.let { "Wecker " + it.second.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) }

private fun timerText(t: com.multiapp.data.ClockTimer): String {
    val sec = (t.remaining() / 1000).coerceAtLeast(0)
    return (if (t.label.isBlank()) "Timer " else t.label + " ") + "%d:%02d".format(sec / 60, sec % 60)
}

/** Live content, one line (Kachel-Stil „1 Zeile live“); null = the short info. Only real data, nothing made up. */
private fun liveOne(m: Mod, events: List<Ev>): String? = when (m) {
    Mod.AUFGABEN -> nextTasks().firstOrNull()?.let { "Nächste: ${it.title}" }
    Mod.NOTIZEN -> Store.notes.maxByOrNull { it.modified }?.let { "Zuletzt: ${noteName(it)}" }
    Mod.KALENDER -> upcomingEvents(events).firstOrNull()?.let { evText(it) }
    Mod.UHR -> com.multiapp.data.Clock.timers.firstOrNull { it.running }?.let { timerText(it) } ?: alarmText()
    Mod.DATEIEN -> runCatching { "${fmtSize(StatFs(Environment.getExternalStorageDirectory().path).availableBytes)} frei" }.getOrNull()
    Mod.TRESOR -> if (com.multiapp.data.Safe.open) "Offen" else "Gesperrt"
    Mod.GEWOHNHEITEN -> LocalDate.now().let { t -> Store.habits.firstOrNull { !it.paused && it.openOn(t) }?.let { "Offen: ${it.name}" } }
    Mod.GALERIE -> com.multiapp.data.Gallery.cache.let { l ->
        val start = LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val n = l.count { it.time >= start }
        if (l.isEmpty()) null else if (n == 0) null else if (n == 1) "1 neues Foto heute" else "$n neue Fotos heute"
    }
    Mod.MUSIK -> com.multiapp.data.Music.current?.let { f ->
        "Zuletzt: " + (com.multiapp.data.AudioLib.tracks.firstOrNull { it.file == f }?.title ?: f.nameWithoutExtension)
    }
    else -> null
}

/** Live content, two lines with small symbols (Kachel-Stil „2 Zeilen live“); empty = the short info. */
private fun liveTwo(m: Mod, events: List<Ev>): List<TileLine> = when (m) {
    Mod.AUFGABEN -> nextTasks().take(2).map { TileLine(Icons.Rounded.RadioButtonUnchecked, it.title) }
    Mod.NOTIZEN -> Store.notes.sortedByDescending { it.modified }.take(2).map { TileLine(Icons.Rounded.StickyNote2, noteName(it)) }
    Mod.KALENDER -> upcomingEvents(events).take(2).map { TileLine(Icons.Rounded.Event, evText(it)) }
    Mod.UHR -> listOfNotNull(
        alarmText()?.let { TileLine(Icons.Rounded.Alarm, it) },
        com.multiapp.data.Clock.timers.firstOrNull { it.running }?.let { TileLine(Icons.Rounded.Timer, timerText(it)) },
    )
    Mod.RECHNER -> Store.calcHistory.takeLast(2).reversed().map { TileLine(Icons.Rounded.History, com.multiapp.data.Calc.show(it)) }
    Mod.TRESOR -> listOf(TileLine(Icons.Rounded.Lock, if (com.multiapp.data.Safe.open) "Offen" else "Gesperrt")) +
        (if (com.multiapp.data.Safe.open) listOf(TileLine(Icons.Rounded.Folder, anz(com.multiapp.data.Safe.items.count { !it.inBin }, "Datei"))) else emptyList())
    Mod.GEWOHNHEITEN -> LocalDate.now().let { t -> Store.habits.filter { !it.paused && it.openOn(t) }.take(2).map { TileLine(Icons.Rounded.RadioButtonUnchecked, it.name) } }
    Mod.MUSIK -> com.multiapp.data.Music.current?.let { f ->
        val t = com.multiapp.data.AudioLib.tracks.firstOrNull { it.file == f }
        listOfNotNull(TileLine(Icons.Rounded.MusicNote, t?.title ?: f.nameWithoutExtension), t?.artist?.takeIf { it.isNotBlank() }?.let { TileLine(Icons.Rounded.Person, it) })
    } ?: emptyList()
    else -> emptyList()
}

private fun tileInfo(m: Mod, events: List<Ev>): String = when (m) {
    Mod.KALENDER -> {
        val now = System.currentTimeMillis()
        events.firstOrNull { !it.allDay && it.end > now }?.let { "Nächster: ${millisToTime(it.begin).de()} ${it.title}" }
            ?: if (events.isEmpty()) "Heute keine Termine" else if (events.size == 1) "1 Termin heute" else "${anz(events.size, "Termin")} heute"
    }
    Mod.AUFGABEN -> {
        val open = Store.tasks.count { !it.done }
        val od = Store.tasks.count { it.overdue }
        if (open == 0) "Alles erledigt" else "$open offen" + if (od > 0) ", $od überfällig" else ""
    }
    Mod.NOTIZEN -> {
        val c = Store.notes.count { it.checklist }
        com.multiapp.ui.parts(Store.notes.size - c to "Notiz", c to "Checkliste").ifEmpty { "Keine Notizen" }
    }
    Mod.DATEIEN -> runCatching {
        val st = StatFs(Environment.getExternalStorageDirectory().path)
        val used = st.totalBytes - st.availableBytes
        // nearly full (90 % and more): said first, so it is seen on the tile
        if (st.totalBytes > 0 && used * 10 >= st.totalBytes * 9) "⚠ Speicher fast voll: nur noch ${fmtSize(st.availableBytes)} frei"
        else "${fmtSize(used)} von ${fmtSize(st.totalBytes)} belegt"
    }.getOrDefault("Speicher durchsuchen")
    Mod.RECHNER -> Store.calcHistory.lastOrNull()?.substringAfterLast("= ")?.let { "Letzte: ${com.multiapp.data.Calc.show(it)}" } ?: "Rechnen & Umrechnen"
    Mod.ARCHIVE -> archiveTileText()
    Mod.APPS -> "Apps als APK sichern"
    Mod.WERKZEUGE -> "PDF, Bilder, Scanner, QR"
    Mod.GEWOHNHEITEN -> {
        val t = LocalDate.now()
        val due = Store.habits.count { !it.paused && it.counts(t) }
        if (Store.habits.isEmpty()) "Einmal am Tag abhaken" else if (due == 0) "Heute nichts fällig"
        else "${Store.habits.count { !it.paused && it.counts(t) && it.doneOn(t) }} von $due heute"
    }
    Mod.TRESOR -> if (com.multiapp.data.Safe.open) "Offen · " + anz(com.multiapp.data.Safe.items.count { !it.inBin }, "Datei") else "Verschlüsselte Fotos und Dateien"
    Mod.GALERIE -> com.multiapp.data.Gallery.cache.let { l ->
        if (l.isEmpty()) "Fotos und Videos" else { val v = l.count { it.video }; com.multiapp.ui.parts(l.size - v to "Foto", v to "Video") }
    }
    Mod.UHR -> {
        val running = com.multiapp.data.Clock.timers.count { it.running }
        val next = com.multiapp.data.Clock.upcoming()
        when {
            running > 0 -> if (running == 1) "1 Timer läuft" else "$running Timer laufen"
            com.multiapp.data.Clock.swStart != null -> "Stoppuhr läuft"
            next != null -> "Wecker " + next.second.format(java.time.format.DateTimeFormatter.ofPattern("EE HH:mm", java.util.Locale.GERMANY))
            else -> "Wecker, Timer, Weltuhr"
        }
    }
    Mod.EINSTELLUNGEN -> "Aussehen, Sperre, Sicherung"
    Mod.BIBLIOTHEK -> com.multiapp.data.Library.tileText()
    Mod.MUSIK -> com.multiapp.data.Music.current?.let { f ->
        val t = com.multiapp.data.AudioLib.tracks.firstOrNull { it.file == f }
        (if (com.multiapp.data.Music.playing) "▶ " else "⏸ ") + (t?.let { if (it.artist.isBlank()) it.title else "${it.title} · ${it.artist}" } ?: f.nameWithoutExtension)
    } ?: com.multiapp.data.AudioLib.tracks.size.let { if (it == 0) "Musik-Bibliothek" else "$it Titel" }
}

/** Names of the tile symbols for TalkBack. */
private val TileIconNames = mapOf(
    "calendar" to "Kalender", "event" to "Termin", "task" to "Aufgabe", "checklist" to "Checkliste", "note" to "Notiz",
    "edit" to "Bearbeiten", "idea" to "Idee", "bookmark" to "Lesezeichen", "folder" to "Ordner", "storage" to "Speicher",
    "calc" to "Rechner", "alarm" to "Wecker", "zip" to "Archiv", "android" to "Android", "apps" to "Apps", "settings" to "Zahnrad",
    "star" to "Stern", "heart" to "Herz", "home" to "Haus",
)

/** One line of the Heute card; [counts] is false for the dividers between the parts. */
private class CardLine(val counts: Boolean = true, val content: @Composable () -> Unit)

/**
 * The lines of the Heute card, as many as fit the height it may use; the rest is counted in [more]
 * ("+ N weitere"). The card never scrolls, and the page neither (one screen, D-02).
 */
@Composable
private fun CappedLines(lines: List<CardLine>, modifier: Modifier = Modifier, more: @Composable (Int) -> Unit) {
    SubcomposeLayout(modifier) { c ->
        val lc = Constraints(maxWidth = c.maxWidth)
        val ps = lines.mapIndexed { i, l -> subcompose(i) { Box { l.content() } }.first().measure(lc) }
        var count = lines.size
        var moreP: Placeable? = null
        if (c.hasBoundedHeight && ps.sumOf { it.height } > c.maxHeight) {
            val probe = subcompose("probe") { Box { more(lines.size) } }.first().measure(lc)
            val room = c.maxHeight - probe.height
            var used = 0
            count = 0
            while (count < lines.size && used + ps[count].height <= room) { used += ps[count].height; count++ }
            while (count > 0 && !lines[count - 1].counts) count--
            val hidden = lines.drop(count).count { it.counts }
            moreP = subcompose("more") { Box { more(hidden) } }.first().measure(lc)
        }
        val shown = ps.take(count)
        val h = (shown.sumOf { it.height } + (moreP?.height ?: 0)).coerceIn(c.minHeight, c.maxHeight)
        layout(c.maxWidth, h) {
            var y = 0
            shown.forEach { it.place(0, y); y += it.height }
            moreP?.place(0, y)
        }
    }
}

/** small pill on the right of a Heute-card row: time, countdown or progress */
@Composable
private fun CardPill(text: String, onP: Color, bold: Boolean = false) {
    Text(text, color = onP, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium, style = MaterialTheme.typography.labelMedium, maxLines = 1,
        modifier = Modifier.padding(start = 8.dp).clip(rs(11)).background(onP.copy(alpha = .16f)).padding(horizontal = 8.dp, vertical = 3.dp))
}

/** A reminder put off with a snooze button (second check 9B): when it comes; tapping changes the time or drops it. */
@Composable
private fun SnoozeLine(s: com.multiapp.data.Snoozes.Item, onP: Color) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val at = java.time.Instant.ofEpochMilli(s.at).atZone(java.time.ZoneId.systemDefault())
    Box {
        Row(Modifier.fillMaxWidth().clickable { menu = true }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Snooze, "Erinnerung verschoben", tint = onP.copy(alpha = .85f), modifier = Modifier.padding(end = 8.dp).size(20.dp))
            Text(s.title.ifBlank { "Erinnerung" }, Modifier.weight(1f), color = onP, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            CardPill((if (at.toLocalDate() != java.time.LocalDate.now()) relDay(at.toLocalDate()) + " " else "") + at.toLocalTime().de(), onP)
        }
        androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
            com.multiapp.data.TaskMore.snooze.forEach { k ->
                androidx.compose.material3.DropdownMenuItem(text = { Text(com.multiapp.data.TaskMore.label(k)) }, leadingIcon = { Icon(Icons.Rounded.Snooze, null) }, onClick = {
                    menu = false; com.multiapp.data.Reminders.snoozeAt(ctx, s.kind, s.id, s.title, com.multiapp.data.TaskMore.at(k))
                })
            }
            androidx.compose.material3.DropdownMenuItem(text = { Text("Nicht mehr erinnern") }, leadingIcon = { Icon(Icons.Rounded.NotificationsOff, null) }, onClick = {
                menu = false; com.multiapp.data.Reminders.dropSnooze(ctx, s.kind, s.id)
                com.multiapp.ui.Undo.show("Erinnerung weggelassen") { com.multiapp.data.Reminders.snoozeAt(ctx, s.kind, s.id, s.title, s.at) }
            })
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun TodayCard(s: Settings, events: List<Ev>, countdown: List<com.multiapp.data.Countdown.Item>, nav: Nav, modifier: Modifier = Modifier,
                      onConnect: () -> Unit, onHide: () -> Unit) {
    val ctx = LocalContext.current
    val onP = MaterialTheme.colorScheme.onPrimary
    val look = Store.look
    com.multiapp.ui.DayTick.day // read so the card is drawn again on a new day
    val todayTasks = Store.tasks.filter { it.forToday && !it.done }.sortedByDescending { it.important }
    val pinned = if (s.cardNote) Store.notes.filter { it.pinned && !it.locked }.maxByOrNull { it.modified } else null
    val reading = remember(com.multiapp.data.Reading.version, com.multiapp.data.Library.user.hidden) { if (com.multiapp.data.Reading.prefs.onToday) com.multiapp.data.Reading.recent(8).filter { !com.multiapp.data.Library.isHidden(java.io.File(it.path)) }.take(2) else emptyList() }
    // picked 6A: Gewohnheiten (tickable), the next alarm with „Überspringen“, birthdays of the next 7 days
    HomeExtras.init(ctx)
    val today = com.multiapp.ui.DayTick.day
    com.multiapp.data.Snoozes.load(ctx)
    val snoozed = com.multiapp.data.Snoozes.all.filter { it.kind != "note" || !com.multiapp.data.AppLock.blocks(notes = true) }
    val dueHabits = Store.habits.filter { !it.paused && it.due(today) && (it.counts(today) || it.skippedOn(today)) }.sortedBy { !it.openOn(today) }
    val nextAlarm = com.multiapp.data.Clock.alarms.toList().let { com.multiapp.data.Clock.upcoming() }
        ?.takeIf { java.time.Duration.between(java.time.LocalDateTime.now(), it.second).toHours() < 24 }
    val birthdays by androidx.compose.runtime.produceState(emptyList<Ev>(), today, HomeExtras.cardBirthdays) {
        value = if (!HomeExtras.cardBirthdays) emptyList() else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.multiapp.data.Birthdays.events(ctx, today, today.plusDays(7)) }.getOrDefault(emptyList())
        }
    }
    // „Vor 1 Jahr“ (features 16A): photos from this day a year or more ago
    val memToday by androidx.compose.runtime.produceState<com.multiapp.data.PhotoMore.Memory?>(null, today, com.multiapp.data.PhotoMore.settings.memHeute) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (!com.multiapp.data.PhotoMore.load(ctx).memHeute || !com.multiapp.data.Gallery.hasPermission(ctx)) null
            else runCatching {
                val l = com.multiapp.data.Gallery.cache.ifEmpty { com.multiapp.data.Gallery.load(ctx) }
                com.multiapp.data.PhotoMore.memories(l.filter { it.folder !in Store.prefs.galHidden }, today).firstOrNull()
            }.getOrNull()
        }
    }
    // picked 4A and 18A: a line when the last backup is old, and „Dein Jahr“ in December and January
    val nudge = HomeExtras.nudge(ctx).also { HomeExtras.lastBackup; HomeExtras.nudgeHidden; HomeExtras.nudgeDays }
    val reviewYear = HomeExtras.reviewYear(today)?.takeIf { it != HomeExtras.reviewHidden }
    WeatherWatch()
    val weatherToday = com.multiapp.data.Weather.day(today)
    var weatherOpen by remember { mutableStateOf(false) }
    if (weatherOpen) WeatherDays { weatherOpen = false }
    var review by remember { mutableStateOf<Int?>(null) }
    review?.let { YearReviewDialog(it) { review = null } }
    if (look.cardStyle == 1) {
        // Compact: one line with the counts and the next countdown
        Surface(shape = rs(22), color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (s.cardEvents) Text("${anz(events.size, "Termin")}", color = onP, fontWeight = FontWeight.Medium, modifier = Modifier.clickable { nav.open(Mod.KALENDER) })
                if (s.cardTasks) Text("${anz(todayTasks.size, "Aufgabe")}", color = onP, fontWeight = FontWeight.Medium, modifier = Modifier.clickable { nav.open(Mod.AUFGABEN) })
                if (s.cardCountdown) countdown.firstOrNull()?.let { c ->
                    Text("${c.ev.title} ${c.label}", color = onP.copy(alpha = .9f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                }
                Spacer(Modifier.weight(1f))
                DayReadButton(events, countdown, onP.copy(alpha = .85f), 28.dp)
                IconButton(onClick = onHide, modifier = Modifier.size(28.dp)) { Icon(Icons.Rounded.VisibilityOff, "Heute-Karte ausblenden", tint = onP.copy(alpha = .85f)) }
            }
        }
        return
    }
    val parts: Map<String, Pair<Boolean, () -> List<CardLine>>> = mapOf(
        // „4° / −1° · ab 15 Uhr Schnee“ and the town (long-run 18A)
        "we" to ((weatherToday != null) to {
            listOfNotNull(weatherToday?.let { d ->
                CardLine {
                    val f = com.multiapp.data.Weather.now
                    Row(Modifier.fillMaxWidth().clip(rs(10)).clickable { weatherOpen = true }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(com.multiapp.data.Forecast.sky(d.code).emoji, Modifier.width(28.dp), fontSize = 18.sp)
                        Text(com.multiapp.data.Forecast.span(d) + " · " + (f?.outlook(java.time.LocalDateTime.now(f.zone ?: java.time.ZoneId.systemDefault())) ?: ""), Modifier.weight(1f), color = onP,
                            style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        CardPill(com.multiapp.data.Weather.town?.name.orEmpty(), onP)
                    }
                }
            })
        }),
        "cd" to ((s.cardCountdown && countdown.isNotEmpty()) to {
            countdown.map { c ->
                CardLine {
                    Row(Modifier.fillMaxWidth().clickable { nav.open(Mod.KALENDER) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.HourglassTop, null, tint = onP.copy(alpha = .85f), modifier = Modifier.padding(end = 8.dp).size(20.dp))
                        Text(c.ev.title, Modifier.weight(1f), color = onP, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        CardPill(c.label, onP, bold = true)
                    }
                }
            }
        }),
        "ev" to (s.cardEvents to {
            if (!CalendarRepo.canRead(ctx) && events.isEmpty() && !CalendarRepo.offlineOnly(ctx)) listOf(CardLine {
                Column {
                    Text("Termine aus deinem Kalender anzeigen?", color = onP)
                    TextButton(onClick = onConnect) { Text("Kalender verbinden", color = onP, fontWeight = FontWeight.Bold) }
                }
            }) else if (events.isEmpty()) listOf(CardLine {
                Text("Heute keine Termine", color = onP, style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.clickable { nav.open(Mod.KALENDER) })
            }) else events.map { e ->
                CardLine {
                    Row(Modifier.fillMaxWidth().clickable { nav.open(Mod.KALENDER) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        // calendar colour bar instead of the time column; time as a pill on the right
                        Box(Modifier.width(28.dp)) {
                            Box(Modifier.size(width = 4.dp, height = 20.dp).clip(RoundedCornerShape(2.dp))
                                .background(if (e.color != 0) Color(e.color or 0xFF000000.toInt()) else onP)
                                .border(1.dp, onP.copy(alpha = .3f), RoundedCornerShape(2.dp)))
                        }
                        Text(e.title, Modifier.weight(1f), color = onP, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        CardPill(if (e.allDay) "Ganzt." else millisToTime(e.begin).de(), onP)
                    }
                }
            }
        }),
        "tk" to (s.cardTasks to {
            if (todayTasks.isEmpty() && snoozed.isEmpty()) listOf(CardLine {
                Text("Keine Aufgaben für heute", color = onP.copy(alpha = .9f), modifier = Modifier.clickable { nav.open(Mod.AUFGABEN) })
            }) else todayTasks.map { t ->
                CardLine {
                    // long-press a task: Erledigt, Auf morgen, Öffnen
                    var m by remember { mutableStateOf(false) }
                    Box {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()
                            .combinedClickable(onClick = { nav.open(Mod.AUFGABEN) }, onLongClick = { m = true })) {
                            Box(Modifier.width(28.dp)) {
                                RoundCheck(false, onP, 18.dp) { com.multiapp.data.Feel.tick(ctx); Store.upsertTask(t.copy(done = true, doneAt = System.currentTimeMillis())) }
                            }
                            Text(t.title, Modifier.weight(1f), color = onP, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (t.important) Icon(Icons.Rounded.Star, "Wichtig", tint = onP.copy(alpha = .85f), modifier = Modifier.size(16.dp))
                        }
                        androidx.compose.material3.DropdownMenu(m, { m = false }) {
                            androidx.compose.material3.DropdownMenuItem(text = { Text("Erledigt") }, leadingIcon = { Icon(Icons.Rounded.TaskAlt, null) }, onClick = {
                                m = false; com.multiapp.data.Feel.tick(ctx); Store.upsertTask(t.copy(done = true, doneAt = System.currentTimeMillis()))
                            })
                            androidx.compose.material3.DropdownMenuItem(text = { Text("Auf morgen") }, leadingIcon = { Icon(Icons.Rounded.Event, null) }, onClick = {
                                m = false; Store.upsertTask(t.copy(due = java.time.LocalDate.now().plusDays(1).toEpochDay(), myDay = null))
                            })
                            androidx.compose.material3.DropdownMenuItem(text = { Text("Öffnen") }, leadingIcon = { Icon(Icons.Rounded.OpenInNew, null) }, onClick = {
                                m = false; nav.open(Mod.AUFGABEN, "open:${t.id}")
                            })
                        }
                    }
                }
            } + snoozed.map { sn -> CardLine { SnoozeLine(sn, onP) } }
        }),
        // books, comics and PDFs read lately and not finished
        "rd" to ((com.multiapp.data.Reading.prefs.onToday && reading.isNotEmpty()) to {
            reading.map { r ->
                CardLine {
                    Row(Modifier.fillMaxWidth().clip(rs(10)).clickable { nav.open(Mod.DATEIEN, "open:${r.path}") }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (r.kind == "comic") Icons.Rounded.ChatBubble else Icons.AutoMirrored.Rounded.MenuBook, null,
                            tint = onP.copy(alpha = .85f), modifier = Modifier.padding(end = 8.dp).size(20.dp))
                        Text(r.title, Modifier.weight(1f), color = onP, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        CardPill("${(r.progress * 100).toInt()} %", onP)
                    }
                }
            }
        }),
        "hb" to ((HomeExtras.cardHabits && dueHabits.isNotEmpty()) to {
            dueHabits.map { h ->
                CardLine {
                    val done = h.doneOn(today)
                    // skipped today: grey, not counted; „zurück“ takes it back
                    val skipped = h.skippedOn(today) && !done
                    Row(Modifier.fillMaxWidth().clickable { nav.open(Mod.AUFGABEN, "habits") }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(28.dp)) {
                            if (!skipped) RoundCheck(done, onP, 18.dp) { com.multiapp.data.Feel.tick(ctx); com.multiapp.data.Habits.toggleToday(ctx, h.id) }
                        }
                        Text((h.emoji.takeIf { it.isNotBlank() }?.let { "$it " } ?: "") + h.name, Modifier.weight(1f), color = if (done || skipped) onP.copy(alpha = .6f) else onP,
                            style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val streak = com.multiapp.data.HabitMath.streak(h, today)
                        if (skipped) Text("Übersprungen · zurück", color = onP, style = MaterialTheme.typography.labelMedium, maxLines = 1,
                            modifier = Modifier.padding(start = 8.dp).clip(rs(11)).background(onP.copy(alpha = .16f)).clickable {
                                com.multiapp.data.Habits.upsert(ctx, com.multiapp.data.HabitMath.setSkipped(h, today, false))
                            }.padding(horizontal = 8.dp, vertical = 3.dp))
                        else if (streak > 1) CardPill("$streak Tage", onP)
                    }
                }
            }
        }),
        "al" to ((HomeExtras.cardAlarm && nextAlarm != null) to {
            listOfNotNull(nextAlarm?.let { (a, at) ->
                CardLine {
                    Row(Modifier.fillMaxWidth().clickable { nav.open(Mod.UHR, "alarm:${a.id}") }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Alarm, null, tint = onP.copy(alpha = .85f), modifier = Modifier.padding(end = 8.dp).size(20.dp))
                        Text("%02d:%02d".format(at.hour, at.minute) + (if (at.toLocalDate() != today) " morgen" else "") + (a.label.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                            Modifier.weight(1f), color = onP, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Überspringen", color = onP, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.labelMedium, maxLines = 1,
                            modifier = Modifier.padding(start = 8.dp).clip(rs(11)).background(onP.copy(alpha = .16f)).clickable {
                                val before = a
                                com.multiapp.data.ClockAlarms.skipNext(ctx, a)
                                com.multiapp.ui.Undo.show(if (a.once && a.date == null) "Wecker ausgeschaltet" else "Wecker übersprungen") {
                                    com.multiapp.data.Clock.upsert(ctx, before)
                                }
                            }.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                }
            })
        }),
        "bd" to ((HomeExtras.cardBirthdays && birthdays.isNotEmpty()) to {
            birthdays.sortedBy { it.begin }.map { b ->
                CardLine {
                    val d = java.time.Instant.ofEpochMilli(b.begin).atZone(java.time.ZoneOffset.UTC).toLocalDate()
                    Row(Modifier.fillMaxWidth().clickable { nav.open(Mod.KALENDER, "day:${d.toEpochDay()}") }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(b.title, Modifier.weight(1f).padding(start = 0.dp), color = onP, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        CardPill(when (java.time.temporal.ChronoUnit.DAYS.between(today, d)) {
                            0L -> "heute"; 1L -> "morgen"
                            else -> d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.GERMAN)
                        }, onP, bold = d == today)
                    }
                }
            }
        }),
        "mm" to ((com.multiapp.data.PhotoMore.settings.memHeute && memToday != null) to {
            listOfNotNull(memToday?.let { m ->
                CardLine {
                    // the date at once, the place when the photo index was read (in the background; same one line)
                    val sub by produceState(com.multiapp.data.PhotoMore.memoryDateSub(m), m) {
                        value = withContext(Dispatchers.IO) { runCatching { com.multiapp.data.PhotoMore.memorySub(ctx, m, emptyList()) }.getOrDefault(value) }
                    }
                    Row(Modifier.fillMaxWidth().clip(rs(10)).clickable { nav.open(Mod.GALERIE, "memory:${m.years}") }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Thumb(m.items[m.items.size / 2], 160, Modifier.size(40.dp), corner = 10)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(m.title, color = onP, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(sub, color = onP.copy(alpha = .85f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            })
        }),
        "nt" to ((pinned != null) to {
            // Sperre "Nur Notizen" and the notes not unlocked yet: no note text on the start page
            if (com.multiapp.data.AppLock.blocks(notes = true)) listOf(CardLine {
                Text("Angeheftete Notiz · Gesperrt", color = onP.copy(alpha = .9f),
                    modifier = Modifier.fillMaxWidth().clip(rs(12)).clickable { nav.open(Mod.NOTIZEN) })
            }) else listOfNotNull(pinned?.let { n ->
                CardLine {
                    Column(Modifier.fillMaxWidth().clip(rs(12)).clickable { nav.open(Mod.NOTIZEN, "open:${n.id}") }) {
                        Text(n.displayTitle, color = onP, fontWeight = FontWeight.Medium)
                        val preview = if (n.checklist) n.items.joinToString("  ") { (if (it.done) "☑ " else "☐ ") + it.title } else n.body
                        Text(preview, color = onP.copy(alpha = .85f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    }
                }
            })
        }),
    )
    val heads = mapOf("cd" to "COUNTDOWN", "ev" to "TERMINE", "tk" to "AUFGABEN", "rd" to "WEITER", "nt" to "NOTIZ",
        "hb" to "GEWOHNHEITEN · ${dueHabits.count { it.doneOn(today) }} von ${dueHabits.size}", "al" to "WECKER", "bd" to "GEBURTSTAGE", "mm" to "VOR 1 JAHR")
    val lines = buildList {
        // old backup (4A) and „Dein Jahr“ (18A) come first, each with its own way to put it away
        nudge?.let { days ->
            add(CardLine {
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Backup, null, tint = onP, modifier = Modifier.padding(end = 8.dp).size(20.dp))
                    Text(if (HomeExtras.lastBackup == 0L && Store.backupJobs.none { it.lastOk && it.lastRun > 0 }) "Noch keine Sicherung" else "Letzte Sicherung vor $days Tagen",
                        Modifier.weight(1f), color = onP, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Sichern", color = onP, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.clip(rs(11)).background(onP.copy(alpha = .16f)).clickable { SettingsNav.page = "backup"; nav.open(Mod.EINSTELLUNGEN) }
                            .padding(horizontal = 8.dp, vertical = 3.dp))
                    IconButton(onClick = { HomeExtras.hideNudge(ctx) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, "Später erinnern", tint = onP.copy(alpha = .8f), modifier = Modifier.size(16.dp))
                    }
                }
            })
        }
        reviewYear?.let { y ->
            add(CardLine {
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp).clip(rs(10)).clickable { review = y }, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = onP, modifier = Modifier.padding(end = 8.dp).size(20.dp))
                    Text("Dein Jahr $y ansehen", Modifier.weight(1f), color = onP, fontWeight = FontWeight.Medium, maxLines = 1)
                    IconButton(onClick = { HomeExtras.hideReview(ctx, y) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, "Ausblenden", tint = onP.copy(alpha = .8f), modifier = Modifier.size(16.dp))
                    }
                }
            })
        }
        look.cardOrder.mapNotNull { k -> parts[k]?.takeIf { it.first }?.second?.invoke()?.let { k to it } }.filter { it.second.isNotEmpty() }.forEachIndexed { i, (k, part) ->
            if (i > 0) add(CardLine(counts = false) { HorizontalDivider(Modifier.padding(top = 8.dp, bottom = 6.dp), thickness = 0.5.dp, color = onP.copy(alpha = .2f)) })
            heads[k]?.let { h -> add(CardLine(counts = false) {
                Text(h, color = onP.copy(alpha = .7f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(bottom = 4.dp))
            }) }
            addAll(part)
        }
    }
    var whole by remember { mutableStateOf(false) }
    Surface(shape = rs(22), color = MaterialTheme.colorScheme.primary, modifier = modifier.fillMaxWidth()) {
        Box {
            Column(Modifier.align(Alignment.TopEnd).padding(4.dp)) {
                IconButton(onClick = onHide, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.VisibilityOff, "Heute-Karte ausblenden", tint = onP.copy(alpha = .85f))
                }
                DayReadButton(events, countdown, onP.copy(alpha = .85f))
            }
            CappedLines(lines, Modifier.padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 48.dp)) { hidden ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(rs(10)).clickable { whole = true }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("+ $hidden weitere", color = onP, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                    Text("Ganzen Tag zeigen", color = onP.copy(alpha = .85f), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    Icon(Icons.Rounded.ChevronRight, null, tint = onP)
                }
            }
        }
    }
    // The whole day: every line of the card in a window that scrolls
    if (whole) androidx.compose.ui.window.Dialog(onDismissRequest = { whole = false }) {
        Surface(shape = rs(22), color = MaterialTheme.colorScheme.primary) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                Text("Heute", color = onP, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 10.dp))
                lines.forEach { it.content() }
                TextButton(onClick = { whole = false }, modifier = Modifier.align(Alignment.End)) { Text("Schließen", color = onP) }
            }
        }
    }
}

/** Start page customization: card parts and tile order/visibility. */
@Composable
fun CustomizeDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } },
        title = { Text("Startseite anpassen") },
        text = { CustomizeContent() },
    )
}

@Composable
fun CustomizeContent(scroll: Boolean = true) {
    val s = Store.settings
    val l = Store.look
    fun set(n: Settings) { Store.settings = n; Store.save() }
    var editTile by remember { mutableStateOf<Mod?>(null) }
    // In Settings the page itself scrolls; a second scroll inside it crashes.
    Column(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier) {
        // restyle: the arrangement of the Kachel-Stil; the old switches only apply to „Wie bisher“
        val ts = TileStyle.current
        Label("Anordnung", 0)
        ChoiceRow(listOf("Bisher", "Suche", "+ oben", "Leicht", "3er"), ts.start.ordinal) { i ->
            TileStyle.setLayout { copy(start = StartArrangement.entries[i]) }
        }
        Text(when (ts.start) {
            StartArrangement.TODAY -> "Wie bisher: Spalten, Größe und Farben stellst du hier ein."
            StartArrangement.A -> "2 pro Zeile, Suchfeld neben dem +."
            StartArrangement.B -> "2 pro Zeile, das + oben neben den Symbolen."
            StartArrangement.C -> "Leicht: Symbol links, Text rechts."
            StartArrangement.D -> "3 pro Zeile, das + ist die Kachel „Neu“."
        } + " Form und Farben der Kacheln: Einstellungen › Aussehen und Designs › Kachel-Stil.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // own Kachel-Stil for the start page (picked 2C)
        var styleSheet by remember { mutableStateOf(false) }
        TextButton(onClick = { styleSheet = true }) {
            Icon(Icons.Rounded.Palette, null, Modifier.size(18.dp)); Text(" Stil …: ${com.multiapp.data.TileStyle.partName(com.multiapp.data.TilePart.START)}")
        }
        if (styleSheet) PartStyleSheet(com.multiapp.data.TilePart.START) { styleSheet = false }
        if (ts.start == StartArrangement.TODAY) {
            Label("Spalten")
            ChoiceRow(listOf("2 Spalten", "3 Spalten", "Liste"), l.homeLayout) { setLook(l.copy(homeLayout = it)) }
            Label("Kachelgröße")
            ChoiceRow(listOf("Klein", "Mittel", "Groß"), l.tileSize) { setLook(l.copy(tileSize = it)) }
            Label("Kachelfarben")
            ChoiceRow(listOf("Neutral", "Getönt"), l.tileStyle) { setLook(l.copy(tileStyle = it)) }
        }
        Text("Kachel halten und ziehen: verschieben. Still halten, bis der Ring voll ist (oder hier aufs Symbol tippen): eigene Farbe und eigenes Symbol.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)

        Label("Heute-Karte", 14)
        ChoiceRow(listOf("Ausführlich", "Kompakt", "Aus"), if (!s.showCard) 2 else l.cardStyle) {
            if (it == 2) set(s.copy(showCard = false)) else { set(s.copy(showCard = true)); setLook(Store.look.copy(cardStyle = it)) }
        }
        if (s.showCard) {
            val names = mapOf("cd" to "Countdown (Reisen, Urlaub, markierte Termine)", "ev" to "Termine", "tk" to "Aufgaben", "nt" to "Angeheftete Notiz",
                "rd" to "Weiterlesen (Bücher, Comics, PDFs)", "hb" to "Gewohnheiten (zum Abhaken)", "al" to "Nächster Wecker (in 24 Stunden)",
                "we" to "Wetter (online)", "bd" to "Geburtstage (nächste 7 Tage)", "mm" to "Vor 1 Jahr (Fotos von diesem Tag)")
            val cctx = LocalContext.current
            HomeExtras.init(cctx)
            var townPick by remember { mutableStateOf(false) }
            if (townPick) TownDialog { townPick = false }
            l.cardOrder.forEachIndexed { i, k ->
                val on = when (k) { "cd" -> s.cardCountdown; "ev" -> s.cardEvents; "tk" -> s.cardTasks; "rd" -> com.multiapp.data.Reading.prefs.onToday
                    "we" -> Store.prefs.weather; "hb", "al", "bd" -> HomeExtras.partOn(k); "mm" -> com.multiapp.data.PhotoMore.load(cctx).memHeute; else -> s.cardNote }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(names[k] ?: k, Modifier.weight(1f))
                    IconButton(enabled = i > 0, onClick = { val o = l.cardOrder.toMutableList(); o.add(i - 1, o.removeAt(i)); setLook(l.copy(cardOrder = o)) },
                        modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.ArrowUpward, "Nach oben") }
                    IconButton(enabled = i < l.cardOrder.lastIndex, onClick = { val o = l.cardOrder.toMutableList(); o.add(i + 1, o.removeAt(i)); setLook(l.copy(cardOrder = o)) },
                        modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.ArrowDownward, "Nach unten") }
                    Switch(on, { v ->
                        if (k == "rd") com.multiapp.data.Reading.changePrefs(com.multiapp.data.Reading.prefs.copy(onToday = v))
                        else if (k == "we") { if (v && com.multiapp.data.Weather.town == null) townPick = true else setPrefs(Store.prefs.copy(weather = v)) }
                        else if (k == "hb" || k == "al" || k == "bd") HomeExtras.setCardPart(cctx, k, v)
                        else if (k == "mm") com.multiapp.data.PhotoMore.set(cctx, com.multiapp.data.PhotoMore.load(cctx).copy(memHeute = v))
                        else set(when (k) { "cd" -> s.copy(cardCountdown = v); "ev" -> s.copy(cardEvents = v); "tk" -> s.copy(cardTasks = v); else -> s.copy(cardNote = v) })
                    })
                }
            }
        }
        SwitchRow("Begrüßung mit Namen", l.greet) { setLook(l.copy(greet = it)) }
        if (l.greet) OutlinedTextField(l.name, { setLook(Store.look.copy(name = it.take(30))) }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Dein Name") })
        TipsPref()

        SwitcherSetting()

        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Kacheln", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (s.tileOrder.isNotEmpty()) TextButton(onClick = { com.multiapp.data.ByUse.clearPins(com.multiapp.data.ByUse.TILES); set(Store.settings.copy(tileOrder = emptyList())) }) { Text("Standard-Reihenfolge") }
        }
        TilesByUseSwitch()
        PrefSwitch("Kachel-Ordner", "Auf der Startseite eine Kachel auf eine andere ziehen und kurz still halten: beide kommen in einen Ordner." +
            (if (s.folders.isNotEmpty()) " Jetzt: " + s.folders.joinToString(", ") { "„${it.name}“" } + "." else ""), s.foldersOn, def = false) { set(Store.settings.copy(foldersOn = it)) }
        val order = if (s.tilesByUse) orderedTiles(s) else manualTiles(s)
        fun move(i: Int, j: Int) = byUseMove(com.multiapp.data.ByUse.TILES, order.map { it.name }, i, j) { set(Store.settings.copy(tileOrder = it)) }
        order.forEachIndexed { i, m ->
            val hidden = m.name in s.hiddenTiles
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(rs(8)).clickable { editTile = m }) { ModIcon(m, 28.dp) }
                Text(m.title, Modifier.weight(1f).padding(start = 10.dp), color = if (hidden) MaterialTheme.colorScheme.outline else Color.Unspecified)
                IconButton(onClick = {
                    set(s.copy(hiddenTiles = if (hidden) s.hiddenTiles - m.name else s.hiddenTiles + m.name))
                }, modifier = Modifier.size(36.dp)) {
                    Icon(if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (hidden) "Einblenden" else "Ausblenden")
                }
                ByUsePin(com.multiapp.data.ByUse.TILES, m.name, m.title)
                IconButton(enabled = i > 0, onClick = { move(i, i - 1) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.ArrowUpward, "Nach oben") }
                IconButton(enabled = i < order.lastIndex, onClick = { move(i, i + 1) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.ArrowDownward, "Nach unten") }
            }
        }
    }
    editTile?.let { m -> TileEditDialog(m) { editTile = null } }
}

/** The tile list of the setup: all ticked at first, untick what you don't need, arrows change the order (picked 7C). */
@Composable
fun TilesPickList() {
    val s = Store.settings
    fun set(n: com.multiapp.data.Settings) { Store.settings = n; Store.save() }
    val order = if (s.tilesByUse) orderedTiles(s) else manualTiles(s)
    fun move(i: Int, j: Int) = byUseMove(com.multiapp.data.ByUse.TILES, order.map { it.name }, i, j) { set(Store.settings.copy(tileOrder = it)) }
    order.forEachIndexed { i, m ->
        val on = m.name !in s.hiddenTiles
        Row(Modifier.fillMaxWidth().clip(rs(10)).clickable { set(s.copy(hiddenTiles = if (on) s.hiddenTiles + m.name else s.hiddenTiles - m.name)) },
            verticalAlignment = Alignment.CenterVertically) {
            ModIcon(m, 28.dp)
            Text(m.title, Modifier.weight(1f).padding(start = 10.dp), color = if (on) Color.Unspecified else MaterialTheme.colorScheme.outline)
            androidx.compose.material3.Checkbox(on, { v -> set(s.copy(hiddenTiles = if (v) s.hiddenTiles - m.name else s.hiddenTiles + m.name)) })
            IconButton(enabled = i > 0, onClick = { move(i, i - 1) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.ArrowUpward, "${m.title} nach oben") }
            IconButton(enabled = i < order.lastIndex, onClick = { move(i, i + 1) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.ArrowDownward, "${m.title} nach unten") }
        }
    }
}

/** "Nach Nutzung sortieren": off by default; also asked in the setup. */
@Composable
fun TilesByUseSwitch() {
    val s = Store.settings
    ByUseSwitch(com.multiapp.data.ByUse.TILES, onText = "Die meistgenutzten Bereiche der letzten 4 Wochen stehen oben, Einstellungen bleibt unten. Deine eigene Reihenfolge gilt wieder, wenn du es ausschaltest.",
        offText = "Aus: Die Kacheln bleiben in der Reihenfolge unten.")
}

/** Own colour and symbol for one start page tile. */
@Composable
fun TileEditDialog(m: Mod, onDismiss: () -> Unit) {
    val l = Store.look
    var picker by remember { mutableStateOf(false) }
    val cur = m.tint()
    val colors = listOf(m.color) + com.multiapp.ui.Accents.map { it.second }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kachel „${m.title}“") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Farbe", style = MaterialTheme.typography.titleSmall)
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    colors.forEachIndexed { i, c ->
                        val on = c == cur
                        val name = if (i == 0) "Standardfarbe" else com.multiapp.ui.Accents[i - 1].first
                        Box(Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).background(c)
                            .border(if (on) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            .choice(name, on) { setLook(Store.look.copy(tileColors = Store.look.tileColors + (m.name to c.toArgb()))) },
                            contentAlignment = Alignment.Center) { if (on) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                    }
                }
                TextButton(onClick = { picker = true }) { Text("Eigene Farbe …") }
                Text("Symbol", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
                com.multiapp.ui.TileIcons.entries.chunked(6).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { (k, icon) ->
                            val on = icon == m.symbol()
                            Box(Modifier.weight(1f).aspectRatio(1f).clip(rs(10)).background(if (on) cur else MaterialTheme.colorScheme.surfaceContainerHigh)
                                .choice("Symbol ${TileIconNames[k] ?: k}", on) { setLook(Store.look.copy(tileIcons = Store.look.tileIcons + (m.name to k))) }, contentAlignment = Alignment.Center) {
                                Icon(icon, null, tint = if (on) Color.White else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                            }
                        }
                        repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } },
        dismissButton = { TextButton(onClick = {
            setLook(l.copy(tileColors = l.tileColors - m.name, tileIcons = l.tileIcons - m.name)); onDismiss()
        }) { Text("Zurücksetzen") } },
    )
    if (picker) ColorPickerDialog(cur.toArgb(), onDismiss = { picker = false }) { c ->
        picker = false; setLook(Store.look.copy(tileColors = Store.look.tileColors + (m.name to c)))
    }
}

@Composable
fun SwitchRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(value, onChange)
    }
}
