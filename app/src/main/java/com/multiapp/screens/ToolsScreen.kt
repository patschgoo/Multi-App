package com.multiapp.screens

import com.multiapp.ui.anz

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import com.multiapp.data.Store
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.ui.unit.sp
import com.multiapp.data.ToolFiles
import com.multiapp.data.ToolRecent
import com.multiapp.data.Media
import kotlinx.coroutines.launch
import com.multiapp.ui.IconTile
import com.multiapp.ui.LongChip
import com.multiapp.ui.Mod
import com.multiapp.ui.ModuleTopBar
import com.multiapp.ui.Nav
import com.multiapp.ui.rs
import com.multiapp.ui.tileBack
import com.multiapp.ui.tileShape
import com.multiapp.ui.toast

/** The areas of "Werkzeuge". */
enum class ToolPart(val key: String, val title: String, val info: String, val icon: ImageVector, val color: Color) {
    PDF("pdf", "PDF", "Zusammenfügen, teilen, verkleinern, Passwort, unterschreiben", Icons.Rounded.PictureAsPdf, Color(0xFFD32F2F)),
    BILD("bild", "Bilder", "Verkleinern, zuschneiden, umwandeln, verpixeln", Icons.Rounded.Image, Color(0xFF0277BD)),
    // picked 1C (2026-12-23)
    FREI("frei", "Freistellen", "Hintergrund weg, Etwas entfernen, Sticker", Icons.Rounded.ContentCut, Color(0xFFAD1457)),
    SCAN("scan", "Dokument scannen", "Kamera, Text erkennen, als PDF", Icons.Rounded.DocumentScanner, Color(0xFFD9622B)),
    QR("qr", "QR-Code", "Codes lesen, auch aus Bildern, mit Verlauf", Icons.Rounded.QrCodeScanner, Color(0xFF2E7D5B)),
    VIDEO("video", "Videos", "Kürzen, als GIF, Ton, verkleinern, drehen", Icons.Rounded.Movie, Color(0xFF7B1FA2)),
    TEXT("text", "Text", "Zählen, vergleichen, umwandeln, Passwort", Icons.Rounded.TextFields, Color(0xFF5D4037)),
    QRMAKE("qrmake", "QR erstellen", "Link, WLAN, Kontakt, Telefon, E-Mail, Text", Icons.Rounded.QrCode2, Color(0xFF00897B)),
    MESSEN("messen", "Messen", "Wasserwaage, Lineal, Kompass, Lupe", Icons.Rounded.Straighten, Color(0xFF3949AB)),
    LAUT("laut", "Lautstärke", "Lärm in dB messen, Min, Ø und Max", Icons.Rounded.GraphicEq, Color(0xFFEF6C00)),
    // picked features 23A
    AUFNAHMEN("aufnahmen", "Aufnahmen", "Aufnehmen mit Pause und Marken, als Text mit Suche", Icons.Rounded.Mic, Color(0xFFE53935)),
    // long-run 15A and 16A
    AUSGABEN("ausgaben", "Ausgaben", "Beleg fotografieren, Summe je Monat und Kategorie", Icons.Rounded.Payments, Color(0xFF33803A)),
    KARTEN("karten", "Karten", "Kundenkarten scannen und an der Kasse zeigen", Icons.Rounded.CreditCard, Color(0xFFC2185B)),
    RECENT("recent", "Zuletzt erstellt", "Dateien aus den Werkzeugen", Icons.Rounded.History, Color(0xFF546E7A)),
}

/** Werkzeuge: PDF, Bilder, document scanner and QR scanner, each opened from a big card. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ToolsScreen(nav: Nav) {
    val ctx = LocalContext.current
    var part by rememberSaveable { mutableStateOf<String?>(null) }
    // a file handed over from Dateien: "pdf:<path>", "bild:<path>"
    var handover by remember { mutableStateOf<String?>(null) }
    var handedFrom by remember { mutableStateOf<Mod?>(null) }
    var direct by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(nav.pending) {
        val a = nav.takeFor(Mod.WERKZEUGE) ?: return@LaunchedEffect
        direct = false
        val k = a.substringBefore(':')
        // „Aufnahme“ from the + menu (starts recording) and the recorder's notification
        if (k == "aufnahmen") { if (a == "aufnahmen:rec") com.multiapp.data.Recordings.autoStart = true
            // „aufnahmen:open:<ms>:<file name>“ from the search
            if (a.startsWith("aufnahmen:open:")) a.removePrefix("aufnahmen:open:").let { x -> com.multiapp.data.Recordings.openName = x.substringAfter(':') to x.substringBefore(':').toLongOrNull() }
            part = k; handedFrom = nav.from; return@LaunchedEffect }
        // „karten:<id>“ from the widget (0 = the last one), „ausgaben“ from the scanner
        if (k == "karten" || k == "ausgaben") {
            if (k == "karten") com.multiapp.data.Cards.openId = a.substringAfter(':', "").toLongOrNull()
            part = k; handedFrom = nav.from; return@LaunchedEffect
        }
        // a widget of a single tool: back leaves again instead of showing the other tools
        if (k == "tool") {
            val t = a.substringAfter(':')
            if (t == "frei" || t == "erase" || t == "sticker") { if (CutStudio.job == null) CutStudio.open(t) { nav.back() } }
            else ToolPart.entries.firstOrNull { it.key == t }?.let { part = it.key; direct = true }
            return@LaunchedEffect
        }
        ToolPart.entries.firstOrNull { it.key == k && (it == ToolPart.PDF || it == ToolPart.BILD) }?.let { part = it.key; handedFrom = nav.from }
        handover = a.substringAfter(':', "").ifEmpty { null }
    }
    val cur = ToolPart.entries.firstOrNull { it.key == part }
    // Videos: one video = Kürzen / Als GIF, several photos = GIF from photos (no permission needed with the system picker)
    val pickVideo = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val typed = uris.map { u -> u to (ctx.contentResolver.getType(u)?.startsWith("video/") == true) }
        val vids = typed.filter { it.second }
        when {
            vids.size == 1 && typed.size == 1 -> VideoStudio.open(listOf(com.multiapp.data.Gallery.mediaOf(ctx, vids[0].first, nameOf(ctx, vids[0].first), true)), "trim")
            vids.isEmpty() && typed.size >= 2 -> VideoStudio.open(typed.map { com.multiapp.data.Gallery.mediaOf(ctx, it.first, nameOf(ctx, it.first), false) }, "gif")
            else -> toast(ctx, "Ein Video oder mindestens zwei Fotos wählen")
        }
    }
    // A file handed over from Dateien: back from that tool returns to Dateien
    val back: () -> Unit = {
        part = null
        if (direct) { direct = false; nav.back() }
        else if (handedFrom != null && nav.from == handedFrom) { handedFrom = null; nav.back() } else handedFrom = null
    }
    BackHandler(enabled = cur != null) { back() }
    // long-press a card: arrange the cards right here (p6 note 15)
    var arrange by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = cur == null && arrange) { arrange = false }
    when (cur) {
        ToolPart.PDF -> PdfTools(nav, handover, { handover = null }, back)
        ToolPart.BILD -> ImageTools(nav, handover, { handover = null }, back)
        ToolPart.VIDEO -> VideoTools(nav, back)
        ToolPart.TEXT -> TextTools(nav, back)
        ToolPart.QRMAKE -> QrMakeTool(nav, back)
        ToolPart.MESSEN -> MeasureTool(nav, back)
        ToolPart.LAUT -> SoundMeterTool(nav, back)
        ToolPart.AUFNAHMEN -> RecorderTool(nav, back)
        ToolPart.AUSGABEN -> ExpensesTool(nav, back)
        ToolPart.KARTEN -> CardsTool(nav, back)
        ToolPart.RECENT -> RecentTools(nav, back)
        ToolPart.SCAN, ToolPart.QR, ToolPart.FREI -> part = null
        null -> Scaffold(topBar = {
            if (arrange) TopAppBar(title = { Text("Werkzeuge anordnen") },
                navigationIcon = { IconButton(onClick = { arrange = false }) { Icon(Icons.Rounded.Close, "Anordnen beenden") } },
                actions = { TextButton(onClick = { arrange = false }) { Text("Fertig") } })
            else ModuleTopBar("Werkzeuge", nav) {
                // the hints moved here from under the tiles, so the tiles get the whole page
                var menu by remember { mutableStateOf(false) }
                var styleSheet by remember { mutableStateOf(false) }
                if (styleSheet) PartStyleSheet(com.multiapp.data.TilePart.TOOLS) { styleSheet = false }
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Anordnen und ausblenden") }, leadingIcon = { Icon(Icons.Rounded.SwapVert, null) },
                        onClick = { menu = false; arrange = true })
                    DropdownMenuItem(text = { Text("Stil …") }, leadingIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.Palette, null) },
                        onClick = { menu = false; styleSheet = true })
                    DropdownMenuItem(text = { Text("Hilfe zu Werkzeugen") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.HelpOutline, null) },
                        onClick = { menu = false; com.multiapp.data.Help.open(com.multiapp.data.Help.forModule[Mod.WERKZEUGE.name] ?: "start") })
                }
            }
        }) { pad ->
            // own order and hidden tiles (Einstellungen › Werkzeuge, or long-press here); by use when that is on
            val all = ToolsLayout.arranged(Store.prefs)
            val parts = if (arrange) all else all.filter { it.key !in Store.prefs.toolsHidden }
            // „Zuletzt erstellt“ shows the names of the last 3 files on its tile
            val recentFiles by produceState(emptyList<ToolRecent.Entry>(), cur) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ToolRecent.present(ctx).take(3) }
            }
            fun open(p: ToolPart) {
                com.multiapp.data.ByUse.count(com.multiapp.data.ByUse.TOOLS, p.key)
                when (p) {
                    ToolPart.SCAN -> nav.jump(Mod.DATEIEN, "scan")
                    ToolPart.FREI -> CutStudio.open(CutStudio.Kind.CUT)
                    ToolPart.QR -> com.multiapp.data.QrScanner.scanning = true
                    // the newest videos right on the page (picked 5A); Android's picker when Multi-App may not read them
                    ToolPart.VIDEO -> {
                        if (com.multiapp.data.Gallery.hasPermission(ctx)) { part = p.key }
                        else { pickVideo.launch(androidx.activity.result.PickVisualMediaRequest(
                            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
                    }
                    else -> part = p.key
                }
            }
            // Like the start page: 2 tiles per row sharing the whole height, no scrolling (arrange mode scrolls).
            // An odd number: the last tile takes the full width.
            // More tiles than fit with readable text: the page scrolls
            val grow = com.multiapp.ui.textGrow()
            val tight = !arrange && (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp - 110) / ((parts.size + 1) / 2).coerceAtLeast(1) < 92 * grow
            val col = if (arrange || tight) Modifier.verticalScroll(rememberScrollState()) else Modifier
            // gaps and page edge follow the Kachel-Stil (Kompakt 6/8 dp, Eng 3/4, Luftig 10/12)
            val ts = com.multiapp.ui.tileStyleHere()
            val tgap = ts.spacing.gapDp.dp
            Column(Modifier.padding(pad).fillMaxSize().then(col).padding(ts.spacing.padDp.dp), verticalArrangement = Arrangement.spacedBy(tgap)) {
                if (arrange) Text("Mit dem Auge ein- und ausblenden, mit den Pfeilen verschieben.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
                if (parts.isEmpty()) Text("Alle Werkzeuge sind ausgeblendet. ⋮ › „Anordnen und ausblenden“ blendet sie wieder ein.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp))
                val rows = parts.chunked(2)
                rows.forEach { row ->
                    val rowMod = if (arrange) Modifier.height(170.dp * grow) else if (tight) Modifier.height(96.dp * grow) else Modifier.weight(1f).heightIn(max = 170.dp * grow)
                    Row(horizontalArrangement = Arrangement.spacedBy(tgap), modifier = rowMod.fillMaxWidth()) {
                        row.forEach { p ->
                            val idx = all.indexOf(p)
                            val hid = p.key in Store.prefs.toolsHidden
                            ToolTile(p, recentFiles, arrange, hid, Modifier.weight(1f).fillMaxHeight(),
                                onLong = { if (!arrange) arrange = true }, onClick = { if (!arrange) open(p) }) {
                                Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    IconButton(enabled = idx > 0, onClick = { ToolsLayout.move(idx, idx - 1) }, modifier = Modifier.size(36.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Nach vorn") }
                                    IconButton(onClick = { ToolsLayout.toggle(p) }, modifier = Modifier.size(36.dp)) {
                                        Icon(if (hid) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (hid) "Einblenden" else "Ausblenden")
                                    }
                                    IconButton(enabled = idx < all.lastIndex, onClick = { ToolsLayout.move(idx, idx + 1) }, modifier = Modifier.size(36.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Nach hinten") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * One Werkzeuge tile in the Kachel-Stil (Einstellungen › Aussehen und Designs; base = the picked Werkzeuge design):
 * symbol next to the full name, the description below, a big faint symbol in the corner. „Zuletzt erstellt“ lists its last 3 files.
 */
@Composable
private fun ToolTile(p: ToolPart, recent: List<ToolRecent.Entry>, arrange: Boolean, hid: Boolean, modifier: Modifier,
                     onLong: () -> Unit, onClick: () -> Unit, arrangeRow: @Composable () -> Unit) {
    val recentLines = if (p == ToolPart.RECENT) recent.map { e ->
        com.multiapp.ui.TileLine(if (e.mime == "application/pdf") Icons.Rounded.PictureAsPdf else if (e.mime.startsWith("image/")) Icons.Rounded.Image
            else if (e.mime.startsWith("video/")) Icons.Rounded.Movie else Icons.Rounded.Description, e.name)
    } else emptyList()
    com.multiapp.ui.StyledTile(p.icon, p.color, p.title, modifier,
        info = if (p == ToolPart.RECENT && recent.isEmpty()) "Noch nichts erstellt" else if (p == ToolPart.RECENT) "" else p.info,
        lines = recentLines, fade = if (arrange && hid) 0.45f else 1f, onLongClick = onLong,
        top = if (arrange) arrangeRow else null, onClick = onClick)
}

/**
 * Werkzeuge › Videos (picked 5A): the newest videos right here; a tap chooses one, then Kürzen or Als GIF.
 * „Fotos für GIF“ shows photos instead: choose two or more, then „GIF aus Fotos“.
 */
@Composable
private fun VideoTools(nav: Nav, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var photos by rememberSaveable { mutableStateOf(false) }
    var chosen by remember { mutableStateOf(listOf<Media>()) }
    // videos (or photos) that the Galerie can't see: from Dateien or a cloud (picked 6A)
    val scope = rememberCoroutineScope()
    val fromFiles = rememberFilePicker(if (photos) "Fotos wählen" else "Video wählen", listOf(if (photos) "image/*" else "video/*"), multiple = photos) { l ->
        val ph = photos
        if (l.isNotEmpty()) scope.launch {
            val got = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { l.map { u -> com.multiapp.data.Gallery.mediaOf(ctx, u, nameOf(ctx, u), !ph) } }
            chosen = (if (ph) chosen else emptyList()) + got
        }
    }
    Scaffold(topBar = { ToolBar("Videos", nav, onBack) }, bottomBar = {
        if (chosen.isNotEmpty()) {
            val acts = if (!photos) listOf(
                ChosenAction(Icons.Rounded.ContentCut, "Kürzen") { VideoStudio.open(listOf(chosen.first()), "trim") },
                ChosenAction(Icons.Rounded.Gif, "Als GIF") { VideoStudio.open(listOf(chosen.first()), "gif") },
                ChosenAction(Icons.Rounded.MoreHoriz, "Mehr") { VideoStudio.open(listOf(chosen.first()), "more") },
            ) else listOf(
                ChosenAction(Icons.Rounded.Gif, "GIF aus Fotos") {
                    if (chosen.size >= 2) VideoStudio.open(chosen, "gif") else toast(ctx, "Mindestens zwei Fotos wählen")
                },
            )
            ChosenBar(if (photos) "${anz(chosen.size, "Foto")} ausgewählt" else chosen.first().name, { chosen = emptyList() }, acts)
        }
    }) { pad ->
        MediaChooser(if (photos) Pickers.Kind.IMAGES else Pickers.Kind.VIDEOS, if (photos) 100 else 1, chosen, { chosen = it },
            Modifier.padding(pad).fillMaxSize(), allLabel = "Neueste",
            chips = listOf(MediaChip.ALL, MediaChip.CAMERA, MediaChip.ALBUMS),
            header = { FromFilesRow("Aus Dateien oder Cloud …") { fromFiles() } },
            lead = {
                item("videos") { LongChip(!photos, "Videos", leading = Icons.Rounded.Movie) { if (photos) { photos = false; chosen = emptyList() } } }
                item("photos") { LongChip(photos, "Fotos für GIF", leading = Icons.Rounded.Gif) { if (!photos) { photos = true; chosen = emptyList() } } }
            })
    }
}

private fun nameOf(ctx: android.content.Context, u: android.net.Uri): String = runCatching {
    ctx.contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
}.getOrNull() ?: "Video.mp4"

/** The Tresor tile. Files from Dateien arrive as "add:<paths>". */
@Composable
fun SafeScreen(nav: Nav) {
    var handover by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(nav.pending) { nav.takeFor(Mod.TRESOR)?.let { handover = it } }
    SafeTools(nav, handover, { handover = null }) { nav.back() }
}

/** Top bar of a Werkzeuge area: back goes to the Werkzeuge overview. */
@Composable
fun ToolBar(title: String, nav: Nav, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) =
    ModuleTopBar(title, nav, onBack = onBack, actions = actions)

/** "Gespeichert in …" with Öffnen and Teilen. */
@Composable
fun SavedCard(saved: List<ToolFiles.Saved>, onClose: () -> Unit) {
    if (saved.isEmpty()) return
    val ctx = LocalContext.current
    Surface(shape = rs(16), color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, null)
                Text(if (saved.size == 1) "Gespeichert: ${saved[0].name}" else "${anz(saved.size, "Datei")} gespeichert",
                    Modifier.weight(1f).padding(start = 10.dp), fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Schließen") }
            }
            Text("in ${saved[0].where}", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                if (saved.size == 1) FilledTonalButton(onClick = { if (!ToolFiles.open(ctx, saved[0])) toast(ctx, "Keine App zum Öffnen gefunden") }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.OpenInNew, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Öffnen")
                }
                FilledTonalButton(onClick = { ToolFiles.share(ctx, saved) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Teilen")
                }
            }
        }
    }
}

/** A big action button of a tool page. */
@Composable
fun ToolAction(icon: ImageVector, title: String, text: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = modifier) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, color, 40.dp)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(title, fontWeight = FontWeight.Medium)
                Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Busy overlay text while a tool works. */
@Composable
fun BusyRow(text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
        Text(text, Modifier.padding(start = 12.dp))
    }
}

// ---- Werkzeug-Listen (picked screens 10: Today / A / B / C, ★ B) ----

/** One tool on a tool page (PDF …): [text] is the short sentence, shown as a line (Liste) or on long-press. */
class ToolItem(val icon: ImageVector, val title: String, val text: String, val onClick: () -> Unit)

/** A group of tools with its own shade of the tool colour. */
class ToolGroup(val name: String, val color: Color, val items: List<ToolItem>)

/** Names of the four looks, in the order of [com.multiapp.data.Prefs.toolList]. */
val TOOL_LIST_LOOKS = listOf("Liste mit Satz", "Gruppen, 2 pro Reihe", "Kompakt gruppiert", "3 pro Reihe")

private fun rememberToolUse(page: String, title: String) {
    val p = Store.prefs
    if (p.toolLast[page] == title) return
    Store.prefs = p.copy(toolLast = p.toolLast + (page to title)); Store.save()
}

/** The tool groups of [page] in the look picked under Einstellungen › Werkzeuge (Werkzeug-Listen). */
fun androidx.compose.foundation.lazy.LazyListScope.toolList(page: String, groups: List<ToolGroup>) {
    item(key = "toollist-$page") { ToolListBody(page, groups) }
}

/**
 * The tools of [groups] in the look picked under Einstellungen › Werkzeuge › Werkzeug-Listen: the PDF page, „Mehr“ in Bilder
 * and in Videos (look 17B). 2 and 3 per row are drawn in the Kachel-Stil of Werkzeuge, the last row fills the width (look 6A);
 * „Kurzbeschreibung in den Kacheln“ shows each tool's sentence as a second line (look 6C), else a long-press shows it.
 * [heads]: group names above the groups (off where the page has its own heading, e.g. „Mehr“).
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ToolListBody(page: String, groups: List<ToolGroup>, heads: Boolean = true) {
    val look = Store.prefs.toolList
    val subs = Store.prefs.toolSubs
    val last = Store.prefs.toolLast[page]
    val ctx = LocalContext.current
    val tap: (ToolItem) -> () -> Unit = { t -> { rememberToolUse(page, t.title); t.onClick() } }
    // without the second line, a long-press tells what the tool does
    val hold: (ToolItem) -> (() -> Unit)? = { t -> if (subs) null else ({ toast(ctx, t.text) }) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(if (look == 0) 10.dp else 0.dp)) {
        when (look) {
            0 -> groups.flatMap { g -> g.items.map { it to g } }.forEach { (t, g) -> ToolAction(t.icon, t.title, t.text, g.color, onClick = tap(t)) }
            2 -> groups.forEach { g ->
                if (heads) ToolGroupHead(g.name)
                Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                    Column {
                        g.items.forEachIndexed { i, t ->
                            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 52.dp)
                                    .combinedClickable(onClick = tap(t), onLongClick = hold(t))
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(t.icon, null, tint = g.color, modifier = Modifier.size(24.dp))
                                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                    Text(t.title, style = MaterialTheme.typography.bodyLarge)
                                    if (subs) Text(t.text, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (t.title == last) Text("Zuletzt benutzt", style = MaterialTheme.typography.bodySmall, color = muted)
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                val per = if (look == 1) 2 else 3
                // the tiles look like the Werkzeuge page: its Kachel-Stil (form, colour, symbol, gaps)
                val st = com.multiapp.data.TileStyle.forPart(com.multiapp.data.TilePart.TOOLS)
                val gap = st.spacing.gapDp.dp.coerceAtLeast(6.dp)
                groups.forEach { g ->
                    if (heads) ToolGroupHead(g.name) else Spacer(Modifier.height(4.dp))
                    // no empty places: the last row's tiles share the whole width
                    g.items.chunked(per).forEach { row ->
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(bottom = gap), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            row.forEach { t ->
                                val shape = st.tileShape(16)
                                val tile = Modifier.weight(1f).heightIn(min = if (per == 2) (if (subs) 76.dp else 64.dp) else (if (subs) 118.dp else 96.dp))
                                    .fillMaxHeight().tileBack(g.color, shape, st).clip(shape)
                                    .combinedClickable(onClick = tap(t), onLongClick = hold(t))
                                if (per == 2) Row(tile.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    com.multiapp.ui.StyleSymbol(t.icon, g.color, 34.dp, st.symbol)
                                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                        Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        if (subs) Text(t.text, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                } else Column(tile.padding(horizontal = 6.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    com.multiapp.ui.StyleSymbol(t.icon, g.color, 38.dp, st.symbol)
                                    Text(t.title, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium, maxLines = 2,
                                        overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                    if (subs) Text(t.text, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.labelSmall, color = muted, maxLines = 3,
                                        overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolGroupHead(name: String) {
    Text(name, Modifier.padding(start = 6.dp, top = 10.dp, bottom = 6.dp), style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
}

/** Einstellungen › Werkzeuge: how tool pages (PDF …) list their tools. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ToolListLookPicker() = Column {
    Text("Werkzeug-Listen", style = MaterialTheme.typography.titleSmall)
    // look 17B: the PDF page and „Mehr“ in Bilder and Videos follow it (Text keeps its own page)
    Text("Wie PDF, Bilder und Videos ihre Werkzeuge zeigen (bei Bilder und Videos unter „Mehr“)." +
        if (Store.prefs.toolSubs) "" else " Lange drücken zeigt, was ein Werkzeug macht.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.padding(top = 4.dp)) {
        TOOL_LIST_LOOKS.forEachIndexed { i, n ->
            Row(Modifier.fillMaxWidth().clip(rs(10)).combinedClickable(onClick = { Store.prefs = Store.prefs.copy(toolList = i); Store.save() })
                .padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(Store.prefs.toolList == i, { Store.prefs = Store.prefs.copy(toolList = i); Store.save() })
                Text(n + if (i == 2) " (Standard)" else "")
            }
        }
    }
    // look 6C (A+C, default A): the short description as a second line instead of only on long-press
    PrefSwitch("Kurzbeschreibung in den Kacheln", "Unter jedem Werkzeug steht in einer zweiten Zeile, was es macht", Store.prefs.toolSubs,
        def = com.multiapp.data.Prefs().toolSubs) { setPrefs(Store.prefs.copy(toolSubs = it)) }
}
