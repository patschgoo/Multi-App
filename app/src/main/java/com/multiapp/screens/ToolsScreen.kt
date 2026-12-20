package com.multiapp.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import com.multiapp.ui.toast

/** The areas of "Werkzeuge". */
enum class ToolPart(val key: String, val title: String, val info: String, val icon: ImageVector, val color: Color) {
    PDF("pdf", "PDF", "Zusammenfügen, teilen, verkleinern, Passwort, unterschreiben", Icons.Rounded.PictureAsPdf, Color(0xFFD32F2F)),
    BILD("bild", "Bilder", "Verkleinern, zuschneiden, umwandeln, verpixeln", Icons.Rounded.Image, Color(0xFF0277BD)),
    SCAN("scan", "Dokument scannen", "Kamera, Text erkennen, als PDF", Icons.Rounded.DocumentScanner, Color(0xFFD9622B)),
    QR("qr", "QR-Code", "Codes lesen, auch aus Bildern, mit Verlauf", Icons.Rounded.QrCodeScanner, Color(0xFF2E7D5B)),
    VIDEO("video", "Videos", "Kürzen, als GIF, Ton, verkleinern, drehen", Icons.Rounded.Movie, Color(0xFF7B1FA2)),
    TEXT("text", "Text", "Zählen, vergleichen, umwandeln, Passwort", Icons.Rounded.TextFields, Color(0xFF5D4037)),
    QRMAKE("qrmake", "QR erstellen", "Link, WLAN, Kontakt, Telefon, E-Mail, Text", Icons.Rounded.QrCode2, Color(0xFF00897B)),
    MESSEN("messen", "Messen", "Wasserwaage, Lineal, Kompass, Lupe", Icons.Rounded.Straighten, Color(0xFF3949AB)),
    LAUT("laut", "Lautstärke", "Lärm in dB messen, Min, Ø und Max", Icons.Rounded.GraphicEq, Color(0xFFEF6C00)),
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
    LaunchedEffect(nav.pending) {
        val a = nav.takeFor(Mod.WERKZEUGE) ?: return@LaunchedEffect
        val k = a.substringBefore(':')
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
        if (handedFrom != null && nav.from == handedFrom) { handedFrom = null; nav.back() } else handedFrom = null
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
        ToolPart.RECENT -> RecentTools(nav, back)
        ToolPart.SCAN, ToolPart.QR -> part = null
        null -> Scaffold(topBar = {
            if (arrange) TopAppBar(title = { Text("Werkzeuge anordnen") },
                navigationIcon = { IconButton(onClick = { arrange = false }) { Icon(Icons.Rounded.Close, "Anordnen beenden") } },
                actions = { TextButton(onClick = { arrange = false }) { Text("Fertig") } })
            else ModuleTopBar("Werkzeuge", nav) {
                // the hints moved here from under the tiles, so the tiles get the whole page
                var menu by remember { mutableStateOf(false) }
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Anordnen und ausblenden") }, leadingIcon = { Icon(Icons.Rounded.SwapVert, null) },
                        onClick = { menu = false; arrange = true })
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
            val col = if (arrange) Modifier.verticalScroll(rememberScrollState()) else Modifier
            Column(Modifier.padding(pad).fillMaxSize().then(col).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (arrange) Text("Mit dem Auge ein- und ausblenden, mit den Pfeilen verschieben.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
                if (parts.isEmpty()) Text("Alle Werkzeuge sind ausgeblendet. ⋮ › „Anordnen und ausblenden“ blendet sie wieder ein.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp))
                val rows = parts.chunked(2)
                rows.forEach { row ->
                    val rowMod = if (arrange) Modifier.height(170.dp) else Modifier.weight(1f).heightIn(max = 170.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = rowMod.fillMaxWidth()) {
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
 * One Werkzeuge tile (picked design): thin outline in the tool's colour, muted symbol next to the full name,
 * the description centred in the space below, a big faint symbol in the corner. „Zuletzt erstellt“ lists its last 3 files.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ToolTile(p: ToolPart, recent: List<ToolRecent.Entry>, arrange: Boolean, hid: Boolean, modifier: Modifier,
                     onLong: () -> Unit, onClick: () -> Unit, arrangeRow: @Composable () -> Unit) {
    val dark = Color(0xFF17171E)
    val shape = rs(22)
    Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(1.5.dp, androidx.compose.ui.graphics.lerp(Color(0xFF2A2A33), p.color, 0.7f)),
        modifier = modifier.alpha(if (arrange && hid) 0.45f else 1f).clip(shape).combinedClickable(onLongClick = onLong, onClick = onClick)) {
        Box(Modifier.fillMaxSize()) {
            // decoration: the symbol big and faint in the lower right corner
            Icon(p.icon, null, tint = androidx.compose.ui.graphics.lerp(p.color, Color.White, 0.4f).copy(alpha = 0.13f),
                modifier = Modifier.align(Alignment.BottomEnd).offset(x = 14.dp, y = 18.dp).size(92.dp).rotate(-10f))
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                if (arrange) arrangeRow()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(rs(12)).background(androidx.compose.ui.graphics.lerp(dark, p.color, 0.34f)), contentAlignment = Alignment.Center) {
                        Icon(p.icon, null, tint = androidx.compose.ui.graphics.lerp(Color.White, p.color, 0.48f), modifier = Modifier.size(23.dp))
                    }
                    Box(Modifier.padding(start = 9.dp).weight(1f)) {
                        ShrinkText(p.title, MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp), 2, FontWeight.SemiBold)
                    }
                }
                // the description in the middle of the space under the name, whole text, smaller only if needed
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    if (p == ToolPart.RECENT && recent.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        recent.forEach { e ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (e.mime == "application/pdf") Icons.Rounded.PictureAsPdf else if (e.mime.startsWith("image/")) Icons.Rounded.Image
                                    else if (e.mime.startsWith("video/")) Icons.Rounded.Movie else Icons.Rounded.Description, null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                Text(e.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 5.dp))
                            }
                        }
                    } else ShrinkText(if (p == ToolPart.RECENT) "Noch nichts erstellt" else p.info,
                        MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp), 5, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Text that keeps all of [text] within [lines] lines: the font gets smaller (down to 9 sp) instead of cutting it. */
@Composable
private fun ShrinkText(text: String, style: androidx.compose.ui.text.TextStyle, lines: Int, weight: FontWeight? = null, color: Color = Color.Unspecified) {
    val base = if (style.fontSize.isSpecified) style.fontSize else 14.sp
    var size by remember(text, base) { mutableStateOf(base) }
    Text(text, style = style, fontSize = size, lineHeight = size * 1.2f, fontWeight = weight, color = color, maxLines = lines,
        overflow = TextOverflow.Clip, softWrap = lines > 1,
        onTextLayout = { r -> if ((r.hasVisualOverflow || r.didOverflowWidth) && size.value > 9f) size = (size.value * 0.92f).sp })
}

private fun partInfo(p: ToolPart): String = p.info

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
            ChosenBar(if (photos) "${chosen.size} Fotos ausgewählt" else chosen.first().name, { chosen = emptyList() }, acts)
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
                Text(if (saved.size == 1) "Gespeichert: ${saved[0].name}" else "${saved.size} Dateien gespeichert",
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
