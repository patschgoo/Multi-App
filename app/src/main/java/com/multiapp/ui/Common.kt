package com.multiapp.ui

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PhotoCamera
import com.multiapp.ui.rs
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.focus.focusRequester
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.foundation.verticalScroll

enum class Mod(val title: String, val icon: ImageVector, val color: Color) {
    KALENDER("Kalender", Icons.Rounded.CalendarMonth, Color(0xFF3755C3)),
    AUFGABEN("Aufgaben", Icons.Rounded.TaskAlt, Color(0xFF2E7D5B)),
    NOTIZEN("Notizen", Icons.Rounded.StickyNote2, Color(0xFFB07D00)),
    DATEIEN("Dateien", Icons.Rounded.Folder, Color(0xFFD9622B)),
    RECHNER("Rechner", Icons.Rounded.Calculate, Color(0xFF00796B)),
    UHR("Uhr", Icons.Rounded.Alarm, Color(0xFF0277BD)),
    ARCHIVE("Archive", Icons.Rounded.FolderZip, Color(0xFF7B4FBB)),
    APPS("Apps sichern", Icons.Rounded.Android, Color(0xFF3F8F3A)),
    WERKZEUGE("Werkzeuge", Icons.Rounded.Handyman, Color(0xFFC2185B)),
    TRESOR("Tresor", Icons.Rounded.Lock, Color(0xFF5E35B1)),
    GALERIE("Galerie", Icons.Rounded.PhotoLibrary, Color(0xFF00838F)),
    BIBLIOTHEK("Bibliothek", Icons.Rounded.AutoStories, Color(0xFF8E5BD8)),
    /** optional tile (hidden at first): the music library from Dateien › Audio */
    MUSIK("Musik", Icons.Rounded.LibraryMusic, Color(0xFF9C5FC9)),
    /** optional tile (hidden at first): the second tab of Aufgaben on its own (long run 4A) */
    GEWOHNHEITEN("Gewohnheiten", Icons.Rounded.LocalFireDepartment, Color(0xFFC75B12)),
    EINSTELLUNGEN("Einstellungen", Icons.Rounded.Settings, Color(0xFF5D5E67)),
}

/** Simple app navigation: null = start page. */
class Nav {
    var current by mutableStateOf<Mod?>(null)
    var showSwitcher by mutableStateOf(false)
    /** One-shot action for the module that is opened next, e.g. "new". */
    var pending by mutableStateOf<String?>(null)

    fun open(m: Mod, action: String? = null) {
        from = null
        searchBack = null
        pending = action
        current = m
        showSwitcher = false
    }

    /**
     * The area this window belongs to when it runs as its own app (data/AreaWin.kt); null = Multi-App itself. Back from
     * another area returns to it first, and on its own first page the window closes ([leave], picked 3A).
     */
    var base: Mod? = null
    var leave: () -> Unit = {}
    /** Shows Multi-App's start page from an area's own window; not null = search there for these words. */
    var toStart: (String?) -> Unit = {}
    /** On the first level of the window's own area: Back leaves. */
    val atBase: Boolean get() = base != null && current == base && (from == null || from == base)

    fun home() {
        if (base != null) { showSwitcher = false; toStart(null); return }
        current = null
        showSwitcher = false
    }

    /** The module that jumped into the open one (e.g. Kalender › Kalender-Einstellungen); back returns there. Null = start page. */
    var from by mutableStateOf<Mod?>(null)
    /** Words of the search whose hit opened this module; back shows that search again. */
    var searchBack by mutableStateOf<String?>(null)
    /** Set by [back] for the start page: open the search again with these words. */
    var searchAgain by mutableStateOf<String?>(null)

    /** Opens [m] from inside another module: back (gesture or arrow) at its top level returns to where it came from. */
    fun jump(m: Mod, action: String? = null) {
        val f = current
        open(m, action)
        from = f?.takeIf { it != m }
    }

    /** Opens [m] for a search hit: back returns to the search with the same words. */
    fun fromSearch(m: Mod, action: String?, words: String) {
        open(m, action)
        searchBack = words
    }

    /** One level up from a module's top level: where it was opened from, else the start page. */
    fun back() {
        val f = from
        val s = searchBack
        from = null
        searchBack = null
        if (f != null && f != current) { pending = null; showSwitcher = false; current = f }
        else if (base != null) { if (current == base) leave() else { pending = null; showSwitcher = false; current = base } }
        else { home(); if (s != null) searchAgain = s }
    }

    fun take(): String? = pending.also { pending = null }

    /** Takes the pending action only while [m] is the open module (a screen still fading out must not take it). */
    fun takeFor(m: Mod): String? = if (current == m) take() else null
}

@Composable
fun ModIcon(mod: Mod, size: Dp = 40.dp) = IconTile(mod.symbol(), mod.tint(), size)

/** Tile colour: own colour from Startseite anpassen, else the module colour. */
fun Mod.tint(): Color = com.multiapp.data.Store.look.tileColors[name]?.let { Color(it) } ?: color

/** Tile symbol: own symbol, else the module symbol. */
fun Mod.symbol(): ImageVector = com.multiapp.data.Store.look.tileIcons[name]?.let { TileIcons[it] } ?: icon

/** Symbols to pick for a tile. */
val TileIcons: Map<String, ImageVector> = linkedMapOf(
    "calendar" to androidx.compose.material.icons.Icons.Rounded.CalendarMonth, "event" to androidx.compose.material.icons.Icons.Rounded.Event,
    "task" to androidx.compose.material.icons.Icons.Rounded.TaskAlt, "checklist" to androidx.compose.material.icons.Icons.Rounded.Checklist,
    "note" to androidx.compose.material.icons.Icons.Rounded.StickyNote2, "edit" to androidx.compose.material.icons.Icons.Rounded.EditNote,
    "idea" to androidx.compose.material.icons.Icons.Rounded.Lightbulb, "bookmark" to androidx.compose.material.icons.Icons.Rounded.Bookmark,
    "folder" to androidx.compose.material.icons.Icons.Rounded.Folder, "storage" to androidx.compose.material.icons.Icons.Rounded.Storage,
    "calc" to androidx.compose.material.icons.Icons.Rounded.Calculate, "alarm" to androidx.compose.material.icons.Icons.Rounded.Alarm, "zip" to androidx.compose.material.icons.Icons.Rounded.FolderZip,
    "android" to androidx.compose.material.icons.Icons.Rounded.Android, "apps" to androidx.compose.material.icons.Icons.Rounded.Apps,
    "settings" to androidx.compose.material.icons.Icons.Rounded.Settings, "star" to androidx.compose.material.icons.Icons.Rounded.Star,
    "heart" to androidx.compose.material.icons.Icons.Rounded.Favorite, "home" to androidx.compose.material.icons.Icons.Rounded.Home,
    "photo" to androidx.compose.material.icons.Icons.Rounded.PhotoLibrary, "camera" to androidx.compose.material.icons.Icons.Rounded.PhotoCamera,
)

@Composable
fun IconTile(icon: ImageVector, color: Color, size: Dp = 40.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(color),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.58f)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModuleTopBar(
    title: String,
    nav: Nav,
    onBack: (() -> Unit)? = null,
    short: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    // One rule for every area (picked 3A): back, title, at most 2 icons + ⋮, and ▦ always last.
    // The bar is see-through and turns surfaceContainer once the list underneath scrolls.
    TopAppBar(
        title = { if (short == null) TitleText(title) else TightTitle(title, short) },
        navigationIcon = {
            IconButton(onClick = onBack ?: { nav.back() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück")
            }
        },
        actions = {
            actions()
            SwitcherButton(nav)
        },
        colors = barColors(),
    )
}

/** Colours of every top bar: see-through, surfaceContainer after scrolling. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun barColors() = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
    containerColor = Color.Transparent,
    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
)

/** ▦ „Wechseln zu“: the last icon of every area's top bar. Without [nav] it uses the activity's ([NavHolder]). */
@Composable
fun SwitcherButton(nav: Nav? = null) {
    val n = nav ?: LocalNav.current ?: NavHolder.nav ?: return
    IconButton(onClick = { n.showSwitcher = true }) { Icon(Icons.Rounded.Apps, "Modul wechseln") }
}

/** The [Nav] of the window a screen is drawn in. */
val LocalNav = androidx.compose.runtime.staticCompositionLocalOf<Nav?> { null }

/** The [Nav] of the window in front, for taps in screens that are not handed one (Papierkorb, Bibliothek inside Dateien …). */
object NavHolder { var nav: Nav? = null }

/** „Heute“ as a small date chip with today's day number (Kalender top bar, picked 3A). */
@Composable
fun TodayChip(onClick: () -> Unit) {
    val day = remember(java.time.LocalDate.now()) { java.time.LocalDate.now().dayOfMonth }
    IconButton(onClick = onClick) {
        Box(
            Modifier.size(28.dp).border(1.5.dp, MaterialTheme.colorScheme.onSurfaceVariant, rs(8)),
            contentAlignment = Alignment.Center,
        ) {
            Text("$day", style = MaterialTheme.typography.labelLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                modifier = Modifier.semantics { contentDescription = "Heute" })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwitcherSheet(nav: Nav) {
    if (!nav.showSwitcher) return
    com.multiapp.ui.AppSheet(onDismissRequest = { nav.showSwitcher = false }, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        var editing by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (editing) "Bereiche wählen" else "Wechseln zu", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            if (editing) androidx.compose.material3.TextButton(onClick = { editing = false }) { Text("Fertig") }
            else IconButton(onClick = { editing = true }) { Icon(Icons.Rounded.Edit, "Bereiche wählen", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (editing) Text("Antippen nimmt einen Bereich heraus oder dazu. Halten und ziehen verschiebt ihn.",
            Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // Columns share the width; all names shrink together to one size, never broken inside a word
        val names = rememberFitGroup()
        val arr = com.multiapp.data.TileStyle.current.switcher
        val st = com.multiapp.ui.tileStyleHere()
        val pr = MaterialTheme.colorScheme.primary
        val cur = nav.current
        // the areas, then Startseite and Hilfe as cells that fill the last row
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val set = com.multiapp.data.Store.settings
        val prefs = com.multiapp.data.Store.prefs
        val tiles = com.multiapp.screens.orderedTiles(set)
        val listed = com.multiapp.data.Switcher.shown(tiles, set.hiddenTiles, prefs)
        // the pencil (picked 2C): every area with a tick, a tap takes it in or out
        val drag = remember { CellDrag<Mod>() }
        val choose = com.multiapp.data.Switcher.choose(tiles, set.hiddenTiles, prefs)
        fun pencil(m: Mod) =
            SwitchCell(m.symbol(), m.tint(), m.title, open = false, extra = false, ticked = m in listed, mod = m) {
                if (drag.item != null) Unit // held and let go without moving
                else if (com.multiapp.data.Switcher.locked(m, prefs)) toast(ctx, "Einstellungen bleiben immer hier. Ändern: Einstellungen › Startseite › „Einstellungen immer zeigen“")
                else com.multiapp.screens.setPrefs(com.multiapp.data.Switcher.toggle(tiles, set.hiddenTiles, com.multiapp.data.Store.prefs, m))
            }
        val cells = if (editing) drag.view(choose).map { pencil(it) } else listed.map { m ->
            SwitchCell(m.symbol(), m.tint(), m.title, open = cur == m, extra = false) { nav.open(m) }
        } + listOf(
            SwitchCell(Icons.Rounded.Home, pr, "Startseite", open = false, extra = true) { nav.home() },
            SwitchCell(Icons.AutoMirrored.Rounded.HelpOutline, pr, "Hilfe", open = false, extra = true) {
                nav.showSwitcher = false; com.multiapp.data.Help.open(cur?.let { com.multiapp.data.Help.forModule[it.name] } ?: "start")
            },
        )
        val cols = if (arr == com.multiapp.data.SwitcherArrangement.B) 2 else 4
        val rowH = when (arr) { com.multiapp.data.SwitcherArrangement.A -> 70.dp; com.multiapp.data.SwitcherArrangement.B -> 44.dp; else -> 76.dp }
        val gap = if (arr == com.multiapp.data.SwitcherArrangement.A || arr == com.multiapp.data.SwitcherArrangement.B) 6.dp else 4.dp
        // „Ausgewählte zuerst“: ticked areas change places among themselves, the others too
        val dragging = if (editing) Modifier.cellDrag(drag, choose, cols, rowH, gap, { a, b -> !prefs.switchOffLast || (a in listed) == (b in listed) }) { m, seen ->
            com.multiapp.screens.dropInSwitcher(tiles, m, seen)
        } else Modifier
        Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).then(dragging)) {
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            cells.chunked(cols).forEach { row ->
                Row(Modifier.fillMaxWidth().height(rowH), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { c ->
                        val t = c.ticked
                        if (t == null) SwitcherCell(c, arr, st, names, Modifier.weight(1f).fillMaxHeight())
                        else Box(Modifier.weight(1f).fillMaxHeight()) {
                            SwitcherCell(c, arr, st, names, Modifier.fillMaxSize().alpha(if (c.mod != null && c.mod == drag.item) .15f else if (t) 1f else .5f)
                                .semantics {
                                    stateDescription = if (t) "Ausgewählt" else "Nicht ausgewählt"
                                    val m = c.mod; val i = choose.indexOf(m)
                                    // TalkBack: one step without dragging
                                    if (m != null) customActions = listOf("Nach vorne" to i - 1, "Nach hinten" to i + 1).filter { it.second in choose.indices }.map { (l, to) ->
                                        androidx.compose.ui.semantics.CustomAccessibilityAction(l) { com.multiapp.screens.dropInSwitcher(tiles, m, choose.moved(i, to)); true }
                                    }
                                })
                            Icon(if (t) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, Modifier.align(Alignment.TopEnd).padding(end = 8.dp).size(20.dp)
                                .background(MaterialTheme.colorScheme.surfaceContainerLow, CircleShape), tint = if (t) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                        }
                    }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        drag.item?.let { m ->
            val px = androidx.compose.ui.platform.LocalDensity.current
            Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(drag.corner.x.toInt(), drag.corner.y.toInt()) }
                .size(with(px) { drag.size.width.toDp() }, with(px) { drag.size.height.toDp() })
                .graphicsLayer { scaleX = 1.12f; scaleY = 1.12f; shadowElevation = 12f; shape = RoundedCornerShape(18.dp); clip = true }
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                SwitcherCell(pencil(m), arr, st, names, Modifier.fillMaxSize())
            }
        }
        }
        Spacer(Modifier.height(12.dp))
        Spacer(Modifier.navigationBarsPadding())
    }
}

/** One entry of the "Wechseln zu" sheet: an area, or Startseite / Hilfe ([extra]). */
private class SwitchCell(val icon: ImageVector, val color: Color, val title: String, val open: Boolean, val extra: Boolean, val ticked: Boolean? = null, val mod: Mod? = null, val onClick: () -> Unit)

/**
 * One cell of the "Wechseln zu" sheet in the arrangement [arr]:
 * A = tile with symbol over name, the open area filled with its colour; B = tile with the name beside the symbol;
 * C = bright symbol over name; C_DARK = dark see-through symbol with an outline in its colour, the open area outlined and tinted.
 */
@Composable
private fun SwitcherCell(c: SwitchCell, arr: com.multiapp.data.SwitcherArrangement, st: com.multiapp.data.TileStyle, names: FitGroup, modifier: Modifier) {
    val dark = darkSurface()
    val cs = MaterialTheme.colorScheme
    val tiles = arr == com.multiapp.data.SwitcherArrangement.A || arr == com.multiapp.data.SwitcherArrangement.B
    if (tiles) {
        val shape = st.tileShape(if (arr == com.multiapp.data.SwitcherArrangement.A) 18 else 16)
        val back = when {
            c.extra -> Modifier.background(cs.surfaceContainerHigh, shape)
            c.open -> Modifier.background(androidx.compose.ui.graphics.lerp(if (dark) Color(0xFF17171E) else Color.White, c.color, if (dark) .45f else .3f), shape)
            else -> Modifier.tileBack(c.color, shape, st)
        }
        val fg = if (c.extra) cs.primary else Color.Unspecified
        val symbol: @Composable () -> Unit = {
            if (c.extra) Icon(c.icon, null, tint = cs.primary, modifier = Modifier.size(if (arr == com.multiapp.data.SwitcherArrangement.A) 26.dp else 24.dp))
            else StyleSymbol(c.icon, c.color, if (arr == com.multiapp.data.SwitcherArrangement.A) 32.dp else 30.dp, st.symbol)
        }
        if (arr == com.multiapp.data.SwitcherArrangement.A) Column(
            modifier.then(back).clip(shape).clickable(onClick = c.onClick).padding(horizontal = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            symbol()
            Spacer(Modifier.height(6.dp))
            FitText(c.title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp), color = fg,
                fontWeight = FontWeight.SemiBold, group = names)
        } else Row(
            modifier.then(back).clip(shape).clickable(onClick = c.onClick).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(30.dp), contentAlignment = Alignment.Center) { symbol() }
            FitText(c.title, Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.5.sp),
                color = fg, textAlign = TextAlign.Start, fontWeight = FontWeight.SemiBold, group = names)
        }
        return
    }
    val darkSym = arr == com.multiapp.data.SwitcherArrangement.C_DARK
    val cellShape = rs(16)
    val back = when {
        !c.open -> Modifier
        darkSym -> Modifier.background(c.color.copy(alpha = if (dark) .16f else .12f), cellShape)
            .border(2.dp, liteOf(c.color), cellShape)
        else -> Modifier.background(cs.onSurface.copy(alpha = .1f), cellShape)
    }
    Column(
        modifier.then(back).clip(cellShape).clickable(onClick = c.onClick).padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        val sq = RoundedCornerShape(13.dp)
        when {
            c.extra -> Box(Modifier.size(44.dp).border(1.5.dp, cs.outline, sq), contentAlignment = Alignment.Center) {
                Icon(c.icon, null, tint = cs.primary, modifier = Modifier.size(24.dp))
            }
            darkSym -> Box(
                Modifier.size(44.dp).clip(sq)
                    .background(if (dark) androidx.compose.ui.graphics.lerp(Color(0xFF17171E), c.color, .22f).copy(alpha = .85f)
                        else androidx.compose.ui.graphics.lerp(Color.White, c.color, .14f))
                    .border(1.5.dp, androidx.compose.ui.graphics.lerp(if (dark) Color(0xFF2A2A33) else Color(0xFFD9D9E2), c.color, .75f), sq),
                contentAlignment = Alignment.Center,
            ) {
                Icon(c.icon, null, modifier = Modifier.size(25.dp),
                    tint = if (dark) androidx.compose.ui.graphics.lerp(Color.White, c.color, .48f) else androidx.compose.ui.graphics.lerp(Color.Black, c.color, .8f))
            }
            else -> IconTile(c.icon, c.color, 44.dp)
        }
        Spacer(Modifier.height(5.dp))
        FitText(c.title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp),
            color = if (c.extra) cs.primary else Color.Unspecified,
            fontWeight = if (c.open) FontWeight.Bold else FontWeight.Medium, group = names)
    }
}

/** A colour or symbol circle to choose: TalkBack reads its [name], "Optionsfeld" and whether it is chosen. */
fun Modifier.choice(name: String, selected: Boolean, onClick: () -> Unit): Modifier =
    semantics { contentDescription = name }.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)

/** Round check circle like To Do. */
@Composable
fun RoundCheck(checked: Boolean, color: Color = Mod.AUFGABEN.color, size: Dp = 24.dp, onToggle: () -> Unit) {
    Box(
        Modifier.size(size + 16.dp).clip(CircleShape).toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics { contentDescription = "Erledigt" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(size).clip(CircleShape)
                .then(if (checked) Modifier.background(color) else Modifier.border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)),
            contentAlignment = Alignment.Center,
        ) { if (checked) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(size * 0.7f)) }
    }
}

// ---------- formatting (German) ----------
val DE: Locale = Locale.GERMANY
private val fShort = DateTimeFormatter.ofPattern("EEE, d. MMM", DE)
private val fLong = DateTimeFormatter.ofPattern("EEEE, d. MMMM", DE)
private val fDate = DateTimeFormatter.ofPattern("dd.MM.yyyy", DE)
private val fTime = DateTimeFormatter.ofPattern("HH:mm", DE)

fun LocalDate.deShort(): String = format(fShort)
fun LocalDate.deLong(): String = format(fLong)
fun LocalDate.deDate(): String = format(fDate)
fun LocalTime.de(): String = format(fTime)
fun millisToDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
fun millisToTime(ms: Long): LocalTime = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalTime()
fun fmtDate(ms: Long): String = millisToDate(ms).deDate()

fun relDay(d: LocalDate): String {
    val t = LocalDate.now()
    return when (d) {
        t -> "Heute"
        t.plusDays(1) -> "Morgen"
        t.minusDays(1) -> "Gestern"
        else -> d.deShort()
    }
}

fun fmtSize(bytes: Long): String {
    if (bytes < 1000) return "$bytes B"
    val units = listOf("kB", "MB", "GB", "TB")
    var v = bytes / 1000.0
    var i = 0
    while (v >= 1000 && i < units.lastIndex) { v /= 1000; i++ }
    return DecimalFormat(if (v >= 100) "#,##0" else "#,##0.##", DecimalFormatSymbols(DE)).format(v) + " " + units[i]
}

/**
 * A short message. While the app is on screen it shows in the app's own message bar (icon by [kind], picked 6C);
 * in the background it is an Android toast.
 */
fun toast(ctx: Context, msg: String, kind: MsgKind = Msg.kindOf(msg)) {
    if (Msg.hostActive) Msg.show(msg, kind)
    else if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    else android.os.Handler(android.os.Looper.getMainLooper()).post { Toast.makeText(ctx.applicationContext, msg, Toast.LENGTH_SHORT).show() }
}

// ---------- pickers ----------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePick(initial: LocalDate?, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val start = (initial ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val st = rememberDatePickerState(initialSelectedDateMillis = start)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                st.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    ) { DatePicker(st) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePick(initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val st = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    // dial or typing the time with the keyboard; scrolls when the screen is low (landscape)
    var dial by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(LocalTime.of(st.hour, st.minute)); onDismiss() }) { Text("OK") } },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.IconButton(onClick = { dial = !dial }) {
                    androidx.compose.material3.Icon(if (dial) androidx.compose.material.icons.Icons.Rounded.Keyboard else androidx.compose.material.icons.Icons.Rounded.Schedule,
                        if (dial) "Uhrzeit eintippen" else "Uhrzeit mit Zifferblatt wählen")
                }
                TextButton(onClick = onDismiss) { Text("Abbrechen") }
            }
        },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                if (dial) TimePicker(st) else androidx.compose.material3.TimeInput(st)
            }
        },
    )
}

/** How much larger than normal the text is (Android's text size and the app's own), at least 1: fixed heights grow with it. */
@Composable
fun textGrow(): Float = with(androidx.compose.ui.platform.LocalDensity.current) { 14.sp.toDp() / 14.dp }.coerceAtLeast(1f)

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String = "Löschen", onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { DialogButtons(Act(confirm) { onConfirm(); onDismiss() }, Act("Abbrechen") { onDismiss() }) },
    )
}

/** Friendly empty screen: a large round symbol, a short headline and one line of text. */
@Composable
fun EmptyState(icon: ImageVector, color: Color, title: String, text: String, modifier: Modifier = Modifier,
               size: EmptySize = EmptySize.PAGE, action: String? = null, onAction: (() -> Unit)? = null, onSearchAll: (() -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    when (size) {
        // a part of a page: a card with the circle on the left
        EmptySize.SECTION -> androidx.compose.material3.Surface(shape = rs(16), color = cs.surfaceContainerLow,
            modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(Modifier.padding(12.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).clip(CircleShape).background(color.copy(alpha = .16f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(28.dp), tint = color)
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                if (action != null && onAction != null) TextButton(onClick = onAction) {
                    if (action.startsWith("+ ")) Icon(androidx.compose.material.icons.Icons.Rounded.Add, null, Modifier.padding(end = 4.dp).size(18.dp))
                    Text(action.removePrefix("+ "))
                }
            }
        }
        else -> Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(if (size == EmptySize.SEARCH) 72.dp else 88.dp).clip(CircleShape).background(color.copy(alpha = .16f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(if (size == EmptySize.SEARCH) 36.dp else 46.dp), tint = color)
            }
            Text(title, style = if (size == EmptySize.SEARCH) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
            if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = cs.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp))
            // "+ Wort" (picked look 8A): the + symbol and the same word as the area's + button
            if (action != null && onAction != null) androidx.compose.material3.FilledTonalButton(onClick = onAction, shape = rs(20),
                modifier = Modifier.padding(top = 16.dp).heightIn(min = 40.dp)) {
                if (action.startsWith("+ ")) {
                    Icon(androidx.compose.material.icons.Icons.Rounded.Add, null, Modifier.size(18.dp))
                    Text(action.removePrefix("+ "), Modifier.padding(start = 6.dp))
                } else Text(action)
            }
            if (onSearchAll != null) androidx.compose.material3.AssistChip(onClick = onSearchAll, modifier = Modifier.padding(top = 12.dp),
                leadingIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.Search, null, Modifier.size(18.dp)) },
                label = { Text("Überall suchen") })
        }
    }
}

/** How big an [EmptyState] is (picked 7A): a whole page, a part of a page, or a search without hits. */
enum class EmptySize { PAGE, SECTION, SEARCH }

/** „Überall suchen“: the start page's search with the same words. */
fun Nav.searchEverywhere(words: String) { if (base != null) toStart(words) else { home(); searchAgain = words } }

/** „Überall suchen“ for an [EmptyState] after a search without hits (picked look 8A); null when nothing was typed. */
fun searchAllFor(words: String?): (() -> Unit)? {
    val w = words?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (NavHolder.nav == null) return null
    return { NavHolder.nav?.searchEverywhere(w) }
}


/**
 * Labels in one row that shrink together: every [FitText] of the group uses the smallest size any of them needs,
 * so a row of chips or tabs never shows several font sizes.
 */
class FitGroup {
    internal val need = mutableStateMapOf<Any, Float>()
    internal val scale: Float get() = need.values.minOrNull() ?: 1f
}

@Composable
fun rememberFitGroup(): FitGroup = remember { FitGroup() }

/** Smallest size a [FitText] shrinks to; below it the text is cut at the edge. */
private const val MIN_FIT = .4f

/**
 * One line of text that shrinks until it fits its width, instead of being cut off; it grows back when there is
 * more room. The size is worked out in one pass while measuring, so the text is never hidden.
 * Used in rows of equally wide chips and buttons, which get narrow with large text or display size.
 * With [group], all labels of a row share one size.
 */
@OptIn(ExperimentalTextApi::class)
@Composable
fun FitText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = androidx.compose.material3.LocalTextStyle.current,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = TextAlign.Center,
    fontWeight: androidx.compose.ui.text.font.FontWeight? = null,
    group: FitGroup? = null,
) {
    val measurer = rememberTextMeasurer()
    val base = if (style.fontSize.isSpecified) style.fontSize else 14.sp
    val st = style.merge(TextStyle(color = color.takeOrElse { style.color.takeOrElse { LocalContentColor.current } }, fontWeight = fontWeight))
    val label = text
    val key = remember { Any() }
    if (group != null) DisposableEffect(group) { onDispose { group.need.remove(key) } }
    var shown by remember { mutableStateOf<TextLayoutResult?>(null) }
    fun m(scale: Float) = measurer.measure(text, st.copy(fontSize = base * scale), overflow = TextOverflow.Clip, softWrap = false, maxLines = 1)
    val policy = object : MeasurePolicy {
        override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
            var r = m(1f)
            var own = 1f
            if (constraints.hasBoundedWidth && r.size.width > constraints.maxWidth) {
                own = (constraints.maxWidth.toFloat() / r.size.width).coerceAtLeast(MIN_FIT)
                r = m(own)
                var n = 0
                while (r.size.width > constraints.maxWidth && own > MIN_FIT && n < 8) { own = (own * .95f).coerceAtLeast(MIN_FIT); r = m(own); n++ }
            }
            var scale = own
            if (group != null) {
                if (group.need[key] != own) group.need[key] = own
                scale = minOf(own, group.scale)
                if (scale != own) r = m(scale)
            }
            shown = r
            return layout(r.size.width.coerceIn(constraints.minWidth, constraints.maxWidth),
                r.size.height.coerceIn(constraints.minHeight, constraints.maxHeight)) {}
        }
        // Intrinsic sizes are the full-size text; they must not change the shared size of the group
        override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) = m(1f).size.width
        override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) = m(1f).size.width
        override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = m(1f).size.height
        override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = m(1f).size.height
    }
    Layout(
        modifier = modifier.semantics { this.text = AnnotatedString(label) }.clipToBounds().drawBehind {
            shown?.let { r ->
                val x = when (textAlign) {
                    TextAlign.Center -> (size.width - r.size.width) / 2f
                    TextAlign.End, TextAlign.Right -> size.width - r.size.width
                    else -> 0f
                }
                drawText(r, topLeft = Offset(x, 0f))
            }
        },
        measurePolicy = policy,
    )
}

/**
 * The search field, the same in every area: under the top bar, full width, rounded, 🔍 in front and ✕ to close.
 * It gets the keyboard when it opens.
 */
@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, onClose: () -> Unit, modifier: Modifier = Modifier, focusNow: Boolean = true) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    if (focusNow) androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(60); runCatching { focus.requestFocus() } }
    // slides in under the bar when 🔍 is tapped (picked 4A)
    val shown = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
    androidx.compose.animation.AnimatedVisibility(shown, enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn()) {
        SearchBox(value, onChange, placeholder, modifier.focusRequester(focus)) {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Suche schließen") }
        }
    }
}

/**
 * The one search field of the app (picked 4A, the Notizen look): round, filled surfaceContainerHigh, no outline,
 * 🔍 left, ✕ and (when voice input is on) the mic right. [trailing] is the ✕; leave it empty for always-visible
 * fields, which show their own ✕ only while there is text.
 */
@Composable
fun SearchBox(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier,
    /** set: the keyboard shows „Suchen“ and runs this (readers, Überall suchen) */
    onSearch: (() -> Unit)? = null,
    /** small text at the end, e.g. „2/7“ hits */
    suffix: (@Composable () -> Unit)? = null,
    /** outer padding; 14 dp at the sides under a top bar, less inside a row or sheet */
    outer: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 4.dp),
    trailing: @Composable () -> Unit = {
    if (value.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Rounded.Close, "Leeren") }
}) {
    androidx.compose.material3.TextField(value, onChange,
        modifier.fillMaxWidth().padding(outer).heightIn(min = 48.dp), singleLine = true,
        shape = rs(24),
        placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        suffix = suffix,
        keyboardOptions = if (onSearch != null) androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search)
            else androidx.compose.foundation.text.KeyboardOptions.Default,
        keyboardActions = if (onSearch != null) androidx.compose.foundation.text.KeyboardActions(onSearch = { onSearch?.invoke() })
            else androidx.compose.foundation.text.KeyboardActions.Default,
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                trailing()
                if (com.multiapp.data.Voice.micFields) MicButton(value, onChange, replace = true)
            }
        },
        colors = androidx.compose.material3.TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh))
}

/**
 * Rows above a list (filter row, folder path) that slide away while you scroll down and come back as soon as you
 * scroll up a little. Put [connection] on the box around the list and wrap the rows in [ScrollAway].
 */
class HideOnScroll {
    var shown by mutableStateOf(true)
    val connection = object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
        override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
            if (available.y < -4f) shown = false else if (available.y > 4f) shown = true
            return androidx.compose.ui.geometry.Offset.Zero
        }
    }
}

@Composable
fun rememberHideOnScroll() = remember { HideOnScroll() }

@Composable
fun ScrollAway(h: HideOnScroll, content: @Composable () -> Unit) {
    androidx.compose.animation.AnimatedVisibility(h.shown, enter = androidx.compose.animation.expandVertically(), exit = androidx.compose.animation.shrinkVertically()) {
        Column { content() }
    }
}

/** A menu row with a check box whose text stays on one line (the menu gets wider instead of breaking it). */
@Composable
fun MenuCheck(text: String, on: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 8.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, maxLines = 1, softWrap = false, style = MaterialTheme.typography.bodyLarge) // fits: the menu gets as wide as its text
        Spacer(Modifier.weight(1f).width(16.dp))
        androidx.compose.material3.Checkbox(on, null)
    }
}

/**
 * The mark of a one-of-several choice in a dropdown menu (picked 3B): a ✓ in front of the chosen row, an empty slot of
 * the same width on the others, so the texts line up. Use as the menu item's leadingIcon.
 */
@Composable
fun MenuTick(on: Boolean) {
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        if (on) Icon(Icons.Rounded.Check, "ausgewählt", tint = MaterialTheme.colorScheme.primary)
    }
}

/** A menu row (symbol and text) whose text stays on one line. */
@Composable
fun MenuLine(text: String, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant); Spacer(Modifier.width(12.dp)) }
        Text(text, maxLines = 1, softWrap = false, style = MaterialTheme.typography.bodyLarge) // fits: the menu gets as wide as its text
    }
}

/** A top bar title: one line in the normal size; a long name scrolls (marquee) instead of shrinking or breaking a word. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TitleText(text: String, modifier: Modifier = Modifier) =
    // one size in every top bar; a name too long for the room scrolls slowly instead of shrinking (picked 4C)
    androidx.compose.material3.Text(text, modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1500), maxLines = 1, softWrap = false)

/** A title with a shorter form for narrow screens: [text] where it fits on one line, else [short]. */
@Composable
fun TightTitle(text: String, short: String) {
    val style = androidx.compose.material3.LocalTextStyle.current
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints {
        val room = constraints.maxWidth
        val fits = remember(text, style, room) { measure.measure(text, style, softWrap = false, maxLines = 1).size.width <= room }
        // the short form shrinks where even that is too wide (very large text): a month must never be cut
        if (fits) TitleText(text) else ShrinkText(short, style, 1)
    }
}
