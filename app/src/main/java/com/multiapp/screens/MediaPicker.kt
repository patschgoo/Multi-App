package com.multiapp.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.multiapp.data.FileOps
import com.multiapp.data.Gallery
import com.multiapp.data.Media
import com.multiapp.data.Store
import com.multiapp.ui.LongChip
import com.multiapp.ui.SearchField
import com.multiapp.ui.SelCircle
import com.multiapp.ui.SelShrink
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Multi-App's own choosers (picked 1B, 2A, 3B, 4A): photos and videos look and work like the Galerie, other files like
 * Dateien. Both are shown over every screen (also over sheets and dialogs) by [PickerHost]. Without the needed access
 * ([Gallery.hasPermission] / [FileOps.hasAccess]) the callers fall back to Android's own picker.
 */
object Pickers {
    enum class Kind(val title: String) { IMAGES("Bilder wählen"), VIDEOS("Videos wählen"), BOTH("Fotos oder Videos wählen") }

    class MediaReq(val kind: Kind, val max: Int, val onResult: (List<Uri>) -> Unit)

    /** [mediaRow]: a row „Fotos und Videos …“ at the top that opens the media chooser instead. */
    class FileReq(val title: String, val mimes: List<String>, val multiple: Boolean, val mediaRow: Boolean = false, val onCancel: () -> Unit = {}, val onResult: (List<Uri>) -> Unit)

    var media by mutableStateOf<MediaReq?>(null)
    var file by mutableStateOf<FileReq?>(null)

    /**
     * Results go to the screen that asked through a key that survives Android rebuilding the screen (dark mode at
     * sunset, font size, language): the callback of the old screen would be gone, so the result waits in [pending]
     * until the rebuilt screen with the same key picks it up.
     */
    private val live = HashMap<String, (List<Uri>) -> Unit>()
    val pending = androidx.compose.runtime.mutableStateMapOf<String, List<Uri>>()

    fun deliver(key: String, l: List<Uri>) {
        val c = live[key]
        if (c != null) c(l) else pending[key] = l
    }

    /** The key of the calling screen; its results arrive in [onResult], also after the screen was rebuilt. */
    @Composable
    fun rememberResultKey(onResult: (List<Uri>) -> Unit): String {
        val key = androidx.compose.runtime.saveable.rememberSaveable { java.util.UUID.randomUUID().toString() }
        val cb by rememberUpdatedState(onResult)
        androidx.compose.runtime.DisposableEffect(key) {
            val mine: (List<Uri>) -> Unit = { cb(it) }
            live[key] = mine
            onDispose { if (live[key] === mine) live.remove(key) }
        }
        val waiting = pending[key]
        androidx.compose.runtime.LaunchedEffect(key, waiting) { if (waiting != null) { pending.remove(key); cb(waiting) } }
        return key
    }

    /** The folder the file chooser showed last (it starts there next time). */
    var lastDir: java.io.File? = null

    fun mimesOf(kind: Kind) = when (kind) {
        Kind.IMAGES -> listOf("image/*")
        Kind.VIDEOS -> listOf("video/*")
        Kind.BOTH -> listOf("image/*", "video/*")
    }

    /**
     * The file behind a uri from these choosers (own file provider, file uri or the photo index), when Multi-App may
     * change it (all-files access), so the caller can move the original away afterwards. Else null.
     */
    fun fileOf(ctx: android.content.Context, uri: Uri): java.io.File? = runCatching {
        if (!FileOps.hasAccess()) return@runCatching null
        val f = when {
            uri.scheme == "file" -> uri.path?.let { java.io.File(it) }
            uri.authority == ctx.packageName + ".files" && uri.pathSegments.firstOrNull() == "external" ->
                java.io.File(FileOps.root, uri.pathSegments.drop(1).joinToString("/"))
            uri.authority == android.provider.MediaStore.AUTHORITY -> ctx.contentResolver.query(uri, arrayOf(android.provider.MediaStore.MediaColumns.DATA), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0)?.let { java.io.File(it) } else null }
            else -> null
        }
        f?.takeIf { it.isFile }
    }.getOrNull()

    /** true when [mime] fits one of [mimes] (everything, all images, only PDF …). */
    fun mimeOk(mime: String, mimes: List<String>): Boolean = mimes.any { p ->
        p == "*/*" || p.equals(mime, true) || (p.endsWith("/*") && mime.startsWith(p.dropLast(1), true))
    }
}

/** Shows the open chooser; in MainActivity over every screen. */
@Composable
fun PickerHost() {
    Pickers.media?.let { r -> key(r) { MediaPickerScreen(r) } }
    Pickers.file?.let { r -> key(r) { FilePickerScreen(r) } }
}

/**
 * Starts the own photo/video chooser (or Android's when the app may not read photos). [max] = how many at most
 * (1 = a tap chooses at once). Returns content uris.
 */
@Composable
fun rememberMediaPicker(kind: Pickers.Kind, max: Int = 50, onResult: (List<Uri>) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val cb by rememberUpdatedState(onResult)
    val key = Pickers.rememberResultKey(onResult)
    val many = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(max.coerceAtLeast(2))) { if (it.isNotEmpty()) cb(it) }
    val one = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) cb(listOf(u)) }
    return {
        if (Gallery.hasPermission(ctx)) {
            Pickers.media = Pickers.MediaReq(kind, max) { Pickers.deliver(key, it) }
        } else {
            val type = when (kind) {
                Pickers.Kind.IMAGES -> ActivityResultContracts.PickVisualMedia.ImageOnly
                Pickers.Kind.VIDEOS -> ActivityResultContracts.PickVisualMedia.VideoOnly
                Pickers.Kind.BOTH -> ActivityResultContracts.PickVisualMedia.ImageAndVideo
            }
            if (max <= 1) one.launch(PickVisualMediaRequest(type)) else many.launch(PickVisualMediaRequest(type))
        }
    }
}

@Composable
private fun MediaPickerScreen(req: Pickers.MediaReq) {
    val ctx = LocalContext.current
    var sel by remember { mutableStateOf(listOf<Media>()) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    val close = { Pickers.media = null }
    val finish = { l: List<Uri> -> Pickers.media = null; req.onResult(l) }
    val docs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { if (it.isNotEmpty()) finish(it.take(req.max)) }
    val fromFiles = {
        if (FileOps.hasAccess()) {
            Pickers.file = Pickers.FileReq("Aus Dateien wählen", Pickers.mimesOf(req.kind), req.max > 1) { finish(it.take(req.max)) }
        } else {
            docs.launch(Pickers.mimesOf(req.kind).toTypedArray())
        }
    }
    Dialog(onDismissRequest = { if (searching) { searching = false; query = "" } else close() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = com.multiapp.ui.overPage()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = close) { Icon(Icons.Rounded.Close, "Schließen") }
                    Text(req.kind.title, Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = { searching = !searching; if (!searching) { query = "" } }) { Icon(Icons.Rounded.Search, "Suchen") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text("Aus Dateien oder Cloud …") }, { menu = false; fromFiles() })
                            if (sel.isNotEmpty()) DropdownMenuItem({ Text("Alle abwählen") }, { menu = false; sel = emptyList() })
                        }
                    }
                }
                if (searching) SearchField(query, { query = it }, "Name oder Album", { searching = false; query = "" })
                MediaChooser(req.kind, req.max, sel, { l -> if (req.max <= 1 && l.isNotEmpty()) { finish(l.map { it.uri }) } else { sel = l } },
                    Modifier.weight(1f), query = query,
                    header = { FromFilesRow("Aus Dateien oder Cloud …") { fromFiles() } })
                if (req.max > 1) DoneBar(sel.size, req.max) { finish(sel.map { it.uri }) }
            }
        }
    }
}

/** „N ausgewählt“ + Fertig, under both choosers. */
@Composable
internal fun DoneBar(count: Int, max: Int = 0, onDone: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(when {
                count == 0 -> "Nichts ausgewählt"
                max in 2 until 1000 && count >= max -> "$count ausgewählt (höchstens $max)"
                else -> "$count ausgewählt"
            }, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Button(onClick = onDone, enabled = count > 0) { Text("Fertig") }
        }
    }
}

/** The row „Aus Dateien oder Cloud …“ above the photos. */
@Composable
internal fun FromFilesRow(text: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Rounded.FolderOpen, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, Modifier.weight(1f))
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One tool in [ChosenBar]. */
internal class ChosenAction(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/** Under the photos in Werkzeuge (picked 5A): „N ausgewählt“, Abwählen, and the tools for what is chosen. */
@Composable
internal fun ChosenBar(title: String, onClear: () -> Unit, actions: List<ChosenAction>) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 6.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                androidx.compose.material3.TextButton(onClick = onClear) { Text("Abwählen") }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                actions.forEach { a ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = a.onClick).padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(a.icon, null)
                        Text(a.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** The filter chips of [MediaChooser]. */
enum class MediaChip(val label: String) { ALL("Alle"), CAMERA("Kamera"), SHOTS("Screenshots"), WHATSAPP("WhatsApp"), ALBUMS("Alben") }

/** The order number on a chosen tile (where the circle is when not chosen). */
@Composable
internal fun OrderCircle(n: Int, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Box(modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
        Text("$n", color = MaterialTheme.colorScheme.onPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/**
 * Photos and videos to choose from, newest first, like the Galerie grid (picked 4A): a tap chooses (with its number),
 * another tap takes it away, holding shows it big, holding and dragging chooses everything in between.
 * [selected] is kept by the caller, in the order chosen. Hidden Galerie folders are left out.
 */
@Composable
fun MediaChooser(
    kind: Pickers.Kind, max: Int, selected: List<Media>, onSelected: (List<Media>) -> Unit,
    modifier: Modifier = Modifier, query: String = "", allLabel: String = "Alle",
    chips: List<MediaChip> = MediaChip.entries.toList(),
    lead: (LazyListScope.() -> Unit)? = null,
    header: (@Composable () -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val hidden = Store.prefs.galHidden
    val fits: (Media) -> Boolean = { m ->
        m.folder !in hidden && when (kind) { Pickers.Kind.IMAGES -> !m.video; Pickers.Kind.VIDEOS -> m.video; Pickers.Kind.BOTH -> true }
    }
    var loading by remember { mutableStateOf(Gallery.cache.isEmpty()) }
    val initial = remember(kind, hidden) { Gallery.cache.filter(fits) }
    val all by produceState(initial, Gallery.version, kind, hidden) {
        val l = withContext(Dispatchers.IO) { runCatching { Gallery.load(ctx) }.getOrDefault(emptyList()) }
        value = l.filter(fits); loading = false
    }
    var chip by remember { mutableStateOf(MediaChip.ALL) }
    var album by remember { mutableStateOf<Long?>(null) }
    val albums = remember(all) { Gallery.albums(all) }
    val q = query.trim()
    val shown = remember(all, chip, album, q) {
        val a = album
        val base = when {
            a != null -> all.filter { it.bucketId == a }
            chip == MediaChip.CAMERA -> all.filter { it.relPath.equals("DCIM/Camera/", true) || it.folder.endsWith("/DCIM/Camera", true) }
            chip == MediaChip.SHOTS -> all.filter { Gallery.isScreenshot(it) }
            chip == MediaChip.WHATSAPP -> all.filter { it.relPath.contains("WhatsApp", true) || it.bucket.contains("WhatsApp", true) || it.path.contains("/WhatsApp/", true) }
            else -> all
        }
        if (q.isEmpty()) base else base.filter { it.name.contains(q, true) || it.bucket.contains(q, true) }
    }
    val order = remember(selected) { selected.withIndex().associate { (i, m) -> m.id to i + 1 } }

    // the latest values for the gesture code below (it is set up once)
    val shownNow by rememberUpdatedState(shown)
    val selNow by rememberUpdatedState(selected)
    val change by rememberUpdatedState(onSelected)
    val maxNow by rememberUpdatedState(max)
    val toggle: (Int) -> Unit = { i ->
        shownNow.getOrNull(i)?.let { m ->
            val cur = selNow
            when {
                cur.any { it.id == m.id } -> change(cur.filter { it.id != m.id })
                maxNow <= 1 -> change(listOf(m))
                cur.size >= maxNow -> toast(ctx, "Höchstens $maxNow auf einmal")
                else -> change(cur + m)
            }
        }
    }
    var preview by remember { mutableStateOf<Int?>(null) }

    Column(modifier) {
        PartialMediaBanner()
        LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            lead?.invoke(this)
            val a = album
            if (a != null) item("back") {
                LongChip(true, albums.firstOrNull { it.id == a }?.name ?: "Album", leading = Icons.Rounded.ArrowBack) { album = null }
            } else chips.forEach { c ->
                item(c.name) { LongChip(chip == c, if (c == MediaChip.ALL) allLabel else c.label) { chip = c } }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (chip == MediaChip.ALBUMS && album == null) {
                LazyVerticalGrid(GridCells.Adaptive(gridCell(110)), Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    header?.let { h -> item(span = { GridItemSpan(maxLineSpan) }) { h() } }
                    items(albums, key = { it.id }) { al ->
                        Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable { album = al.id }) {
                            Thumb(al.cover, 320, Modifier.fillMaxWidth().aspectRatio(1f), corner = 12)
                            Text(al.name, Modifier.padding(top = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            Text("${al.count}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            } else {
                val state = rememberLazyGridState()
                val headerCount = if (header != null) 1 else 0
                // index in [shown] of the tile under a point
                val at: (Offset) -> Int? = { o ->
                    state.layoutInfo.visibleItemsInfo.firstOrNull {
                        o.x.toInt() in it.offset.x until it.offset.x + it.size.width && o.y.toInt() in it.offset.y until it.offset.y + it.size.height
                    }?.let { info -> (info.index - headerCount).takeIf { it in shownNow.indices } }
                }
                var auto by remember { mutableFloatStateOf(0f) }
                var anchor by remember { mutableIntStateOf(-1) }
                var last by remember { mutableStateOf(Offset.Zero) }
                val base = remember { arrayOf<List<Media>>(emptyList()) }
                val removing = remember { booleanArrayOf(false) }
                val range: (Int, Int) -> Unit = { from, to ->
                    val l = shownNow
                    if (l.isNotEmpty()) {
                        val lo = minOf(from, to).coerceIn(0, l.lastIndex); val hi = maxOf(from, to).coerceIn(0, l.lastIndex)
                        val part = l.subList(lo, hi + 1)
                        if (removing[0]) {
                            val ids = part.map { it.id }.toSet()
                            change(base[0].filter { it.id !in ids })
                        } else {
                            val have = base[0].map { it.id }.toMutableSet()
                            val out = base[0].toMutableList()
                            for (m in part) { if (out.size >= maxNow) break; if (have.add(m.id)) out += m }
                            change(out)
                        }
                    }
                }
                LaunchedEffect(auto) {
                    while (auto != 0f && anchor >= 0) {
                        state.scrollBy(auto)
                        at(last)?.let { if (anchor >= 0) range(anchor, it) }
                        delay(16)
                    }
                }
                PinchGrid(com.multiapp.data.GridArea.PICKER) {
                LazyVerticalGrid(GridCells.Fixed(gridCols(com.multiapp.data.GridArea.PICKER)), Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        // before the long-press time: a tap chooses, moving scrolls the grid as always
                        val early = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            var r: String? = null
                            while (r == null) {
                                val e = awaitPointerEvent(PointerEventPass.Initial)
                                val c = e.changes.firstOrNull { it.id == down.id }
                                // two fingers change the number per row and choose nothing
                                if (e.changes.count { it.pressed } > 1) r = "move"
                                else if (c == null || !c.pressed) r = "up"
                                else if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) r = "move"
                            }
                            r
                        }
                        if (early == "up") { at(down.position)?.let(toggle); return@awaitEachGesture }
                        if (early != null) return@awaitEachGesture
                        val first = at(down.position) ?: return@awaitEachGesture
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        var dragging = false
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            val c = e.changes.firstOrNull { it.id == down.id } ?: break
                            if (!dragging && e.changes.count { it.pressed } > 1) { anchor = -1; return@awaitEachGesture }
                            // the held finger belongs to the chooser now: the grid neither scrolls nor gets a tap
                            c.consume()
                            if (!c.pressed) break
                            if (!dragging && (c.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                dragging = true
                                base[0] = selNow
                                removing[0] = selNow.any { it.id == shownNow[first].id }
                                anchor = first
                            }
                            if (!dragging) continue
                            last = c.position
                            val h = size.height.toFloat()
                            val edge = h * .12f
                            auto = when {
                                c.position.y < edge -> -((edge - c.position.y) / 3f + 4f)
                                c.position.y > h - edge -> (c.position.y - (h - edge)) / 3f + 4f
                                else -> 0f
                            }
                            at(c.position)?.let { range(first, it) }
                        }
                        // held without moving: show it big
                        if (!dragging) preview = first
                        anchor = -1; auto = 0f
                    }
                }, state = state, contentPadding = PaddingValues(bottom = 8.dp)) {
                    header?.let { h -> item(span = { GridItemSpan(maxLineSpan) }, key = "header") { h() } }
                    items(shown, key = { it.id }) { m ->
                        val n = order[m.id]
                        Box(Modifier.aspectRatio(1f).padding(1.5.dp)) {
                            SelShrink(n != null, Modifier.fillMaxSize()) { Thumb(m, 320, Modifier.fillMaxSize()) }
                            Box(Modifier.align(Alignment.TopEnd).padding(5.dp)) {
                                if (n != null && max > 1) OrderCircle(n, size = 22.dp) else SelCircle(n != null, size = 22.dp, onDark = true)
                            }
                        }
                    }
                }
                }
                if (shown.isEmpty()) Box(Modifier.fillMaxSize().padding(top = if (header != null) 72.dp else 0.dp), contentAlignment = Alignment.Center) {
                    if (loading) CircularProgressIndicator()
                    else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        Text(if (q.isNotEmpty()) "Nichts gefunden" else when (kind) {
                            Pickers.Kind.VIDEOS -> "Keine Videos"
                            Pickers.Kind.IMAGES -> "Keine Bilder"
                            Pickers.Kind.BOTH -> "Keine Fotos oder Videos"
                        }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
    preview?.let { start ->
        MediaPreview(shown, start, order, max, onToggle = toggle) { preview = null }
    }
}

/** Held on a tile: the photo or video big, swipe to the next, choose or take away from here too. */
@Composable
private fun MediaPreview(items: List<Media>, start: Int, order: Map<Long, Int>, max: Int, onToggle: (Int) -> Unit, onClose: () -> Unit) {
    if (items.isEmpty()) { onClose(); return }
    val ctx = LocalContext.current
    val pager = rememberPagerState(start.coerceIn(0, items.lastIndex)) { items.size }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), key = { items.getOrNull(it)?.id ?: it }) { page ->
                val m = items[page]
                val bmp by produceState<Bitmap?>(Gallery.cachedThumb(m, 320), m.id) {
                    value = withContext(Dispatchers.IO) {
                        (if (m.video) null else Gallery.decode(ctx, m.uri, 2048)) ?: Gallery.thumb(ctx, m, 1080)
                    } ?: value
                }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    bmp?.let { Image(it.asImageBitmap(), m.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                    if (m.video) Text("▶ " + Gallery.duration(m.duration), color = Color.White, modifier = Modifier.clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = .5f)).padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
            val cur = items.getOrNull(pager.currentPage)
            Row(Modifier.fillMaxWidth().statusBarsPadding().background(Color.Black.copy(alpha = .35f)).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Schließen", tint = Color.White) }
                Text(cur?.name ?: "", Modifier.weight(1f), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${pager.currentPage + 1} / ${items.size}", color = Color.White.copy(alpha = .8f), modifier = Modifier.padding(end = 12.dp))
            }
            if (cur != null) {
                val n = order[cur.id]
                Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp).clip(RoundedCornerShape(24.dp))
                    .background(Color.Black.copy(alpha = .55f)).clickable { onToggle(pager.currentPage) }.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (n != null && max > 1) OrderCircle(n) else SelCircle(n != null, onDark = true)
                    Spacer(Modifier.width(10.dp))
                    Text(if (n != null) "Ausgewählt" else "Auswählen", color = Color.White)
                }
            }
        }
    }
}
