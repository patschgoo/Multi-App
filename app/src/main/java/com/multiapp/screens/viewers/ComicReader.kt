package com.multiapp.screens.viewers

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.FileOps
import com.multiapp.data.ReadMark
import com.multiapp.data.Reading
import com.multiapp.data.formats.Comic
import com.multiapp.data.formats.Images
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val MODES = listOf("pages" to "Seiten", "manga" to "Manga (rechts nach links)", "webtoon" to "Webtoon (Endlos-Scrollen)")

/** Comic reader: pages left to right, manga right to left, or one long strip for webtoons with auto-scroll. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComicReader(file: File, o: Open, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var progress by remember { mutableFloatStateOf(0f) }
    val res = loadResult(file) { Comic.open(ctx, file) { progress = it } }
    BackHandler { onClose() }
    KeepScreenOn()
    val comic = res?.getOrNull()
    if (res == null) { Box(Modifier.fillMaxSize().background(Color.Black)) { Loading(progress = progress, text = "Comic wird geöffnet …") }; return }
    if (comic == null) { ViewerScaffold(file.name, onBack = onClose) { m -> OpenError(file, errText(res.exceptionOrNull()!!), o, m) }; return }

    val total = comic.pages.size
    var mode by remember { mutableStateOf(Reading.comicMode(file)) }
    var page by remember { mutableIntStateOf((Reading.get(file)?.pos ?: 0).coerceIn(0, total - 1)) }
    var chrome by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var modeSheet by remember { mutableStateOf(false) }
    var marksSheet by remember { mutableStateOf(false) }
    var auto by remember { mutableStateOf(false) }
    var jump by remember { mutableStateOf<Int?>(null) }
    val prefs = Reading.prefs
    Immersive(!chrome)
    LaunchedEffect(page, total) { Reading.savePos(file, "comic", page, 0f, total) }
    val marks = remember(Reading.version) { Reading.get(file)?.marks ?: emptyList() }
    val marked = marks.any { it.pos == page }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (mode == "webtoon") {
            val list = rememberLazyListState(page)
            LaunchedEffect(list) { snapshotFlow { list.firstVisibleItemIndex }.collect { page = it } }
            LaunchedEffect(jump) { jump?.let { list.scrollToItem(it); jump = null } }
            // auto-scroll: pixels per second, stops at the end or when the strip is touched
            LaunchedEffect(auto, prefs.scrollSpeed) {
                if (!auto) return@LaunchedEffect
                var last = 0L
                while (auto) {
                    withFrameNanos { t ->
                        val dt = if (last == 0L) 0f else (t - last) / 1e9f
                        last = t
                        dt
                    }.let { dt -> if (dt > 0f) { val moved = list.scrollBy(prefs.scrollSpeed * dt); if (moved == 0f && dt > 0f && !list.canScrollForward) auto = false } }
                }
            }
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wPx = with(LocalDensity.current) { maxWidth.roundToPx() }
                LazyColumn(state = list, modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures(onTap = { if (auto) auto = false else chrome = !chrome })
                }) {
                    items(total, key = { it }) { i -> StripPage(comic, i, wPx) }
                }
            }
        } else {
            val pager = rememberPagerState(page) { total }
            LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { page = it } }
            LaunchedEffect(jump) { jump?.let { pager.scrollToPage(it); jump = null } }
            val scope = rememberCoroutineScope()
            val rtl = mode == "manga"
            fun turn(forward: Boolean) = scope.launch { val t = pager.currentPage + if (forward) 1 else -1; if (t in 0 until total) pager.animateScrollToPage(t) }
            var zoomed by remember { mutableStateOf(false) }
            HorizontalPager(pager, Modifier.fillMaxSize(), reverseLayout = rtl, userScrollEnabled = !zoomed, beyondViewportPageCount = 1, key = { it }) { i ->
                ZoomPage(comic, i, onZoom = { zoomed = it }) { x ->
                    // tap: left / right edge turns the page (mirrored for manga), the middle shows the controls
                    when {
                        !prefs.tapZones || x in .3f..(.7f) -> chrome = !chrome
                        x < .3f -> turn(forward = rtl)
                        else -> turn(forward = !rtl)
                    }
                }
            }
        }

        if (chrome) {
            Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = .7f)).statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(file.nameWithoutExtension, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Seite ${page + 1} von $total · ${MODES.first { it.first == mode }.second.substringBefore(" (")}", color = Color.White.copy(alpha = .7f), fontSize = 12.sp)
                }
                IconButton(onClick = {
                    val added = Reading.toggleMark(file, "comic", ReadMark(page, 0f, "Seite ${page + 1}"))
                    toast(ctx, if (added) "Lesezeichen gesetzt" else "Lesezeichen entfernt")
                }) { Icon(if (marked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, "Lesezeichen", tint = Color.White) }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr", tint = Color.White) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("Lesemodus …") }, onClick = { menu = false; modeSheet = true })
                        DropdownMenuItem(text = { Text("Lesezeichen (${marks.size})") }, onClick = { menu = false; marksSheet = true })
                        DropdownMenuItem(text = { Text(if (prefs.tapZones) "Tippen am Rand blättert: an" else "Tippen am Rand blättert: aus") },
                            onClick = { Reading.changePrefs(prefs.copy(tapZones = !prefs.tapZones)) })
                        DropdownMenuItem(text = { Text("Seite als Bild teilen") }, onClick = {
                            menu = false
                            runCatching { FileOps.share(ctx, listOf(comic.page(page).let { p -> File(File(ctx.cacheDir, "share").apply { mkdirs() }, "${file.nameWithoutExtension}-Seite-${page + 1}.${p.extension}").also { p.copyTo(it, true) } })) }
                        })
                        DropdownMenuItem(text = { Text("In anderer App öffnen") }, onClick = { menu = false; FileOps.open(ctx, file) })
                    }
                }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = .7f)).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp)) {
                if (mode == "webtoon") Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { auto = !auto; if (auto) chrome = false }) { Icon(if (auto) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Automatisch scrollen", tint = Color.White) }
                    Text("Tempo", color = Color.White, fontSize = 13.sp)
                    Slider(prefs.scrollSpeed.toFloat(), { Reading.changePrefs(prefs.copy(scrollSpeed = it.toInt())) }, valueRange = 20f..600f, modifier = Modifier.weight(1f).padding(start = 8.dp))
                }
                if (total > 1) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${page + 1}", color = Color.White, fontSize = 13.sp, modifier = Modifier.width(36.dp))
                    var drag by remember(page) { mutableFloatStateOf(page.toFloat()) }
                    // manga: the slider runs right to left like the pages
                    Slider(drag, { drag = it }, onValueChangeFinished = { jump = drag.toInt() }, valueRange = 0f..(total - 1).toFloat(),
                        modifier = Modifier.weight(1f).graphicsLayer { if (mode == "manga") scaleX = -1f })
                    Text("$total", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }

    if (modeSheet) ModalBottomSheet(onDismissRequest = { modeSheet = false }) {
        var series by remember { mutableStateOf(true) }
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Lesemodus", style = MaterialTheme.typography.titleLarge)
            MODES.forEach { (k, label) ->
                FilterChip(selected = mode == k, onClick = {
                    mode = k; auto = false
                    Reading.setComicMode(file, k, series)
                    modeSheet = false
                }, label = { Text(label) }, modifier = Modifier.fillMaxWidth())
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { series = !series }) {
                Checkbox(series, { series = it })
                Text("Für alle Comics in „${file.parentFile?.name ?: "diesem Ordner"}“ merken")
            }
            TextButton(onClick = { Reading.changePrefs(prefs.copy(comicMode = mode)); toast(ctx, "Neue Comics öffnen so"); modeSheet = false }) {
                Text("Als Standard für neue Comics")
            }
        }
    }
    if (marksSheet) MarksSheet(marks, { "Seite ${it.pos + 1}" }, onPick = { jump = it.pos; marksSheet = false }, onDelete = { Reading.removeMark(file, "comic", it) }) { marksSheet = false }
}

/** List of bookmarks with jump and delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarksSheet(marks: List<ReadMark>, label: (ReadMark) -> String, onPick: (ReadMark) -> Unit, onDelete: (ReadMark) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text("Lesezeichen", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
            if (marks.isEmpty()) Text("Noch keine. Tippe oben auf das Lesezeichen-Symbol, um die aktuelle Stelle zu merken.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            marks.forEach { m ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onPick(m) }.padding(vertical = 6.dp)) {
                    Icon(Icons.Rounded.Bookmark, null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(m.label.ifBlank { label(m) }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(com.multiapp.ui.fmtDate(m.time), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { onDelete(m) }) { Text("Entfernen") }
                }
            }
        }
    }
}

/** One page in page mode: fits the screen, pinch or double-tap to zoom. */
@Composable
private fun ZoomPage(comic: Comic, i: Int, onZoom: (Boolean) -> Unit, onTap: (Float) -> Unit) {
    val conf = LocalConfiguration.current
    val maxPx = with(LocalDensity.current) { (maxOf(conf.screenWidthDp, conf.screenHeightDp).dp.roundToPx() * 1.5f).toInt().coerceAtMost(4096) }
    val bmp by produceState<Bitmap?>(null, comic, i) { value = withContext(Dispatchers.IO) { runCatching { Images.decode(comic.page(i), maxPx) }.getOrNull() } }
    var scale by remember { mutableFloatStateOf(1f) }
    var ox by remember { mutableFloatStateOf(0f) }
    var oy by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(Modifier.fillMaxSize()
        .pointerInput(i) {
            detectTapGestures(
                onTap = { p -> onTap(p.x / size.width) },
                onDoubleTap = { if (scale > 1f) { scale = 1f; ox = 0f; oy = 0f; onZoom(false) } else { scale = 2.5f; onZoom(true) } },
            )
        }
        .pointerInput(i) {
            detectTransformGestures { _, pan, zoom, _ ->
                scale = (scale * zoom).coerceIn(1f, 6f)
                if (scale > 1.01f) {
                    val mx = size.width * (scale - 1) / 2; val my = size.height * (scale - 1) / 2
                    ox = (ox + pan.x).coerceIn(-mx, mx); oy = (oy + pan.y).coerceIn(-my, my)
                } else { ox = 0f; oy = 0f }
                onZoom(scale > 1.01f)
            }
        }, contentAlignment = Alignment.Center) {
        val b = bmp
        if (b == null) Loading(text = "Seite ${i + 1}")
        else Image(b.asImageBitmap(), "Seite ${i + 1}", Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = ox; translationY = oy },
            contentScale = ContentScale.Fit)
    }
}

/**
 * One picture of a webtoon strip at the full width, without gaps. Very tall pictures are decoded in slices,
 * so no single bitmap gets too big to draw.
 */
@Composable
private fun StripPage(comic: Comic, i: Int, widthPx: Int) {
    val size by produceState<Pair<Int, Int>?>(null, comic, i) {
        value = withContext(Dispatchers.IO) { runCatching { Images.size(comic.page(i)) }.getOrNull() } ?: (1 to 1)
    }
    val s = size
    if (s == null) { Box(Modifier.fillMaxWidth().height(600.dp)); return }
    val (w, h) = s
    val sample = generateSequence(1) { it * 2 }.first { w / it <= widthPx * 1.25f || it >= 16 }
    val scale = widthPx.toFloat() / w
    // slices of at most ~2000 screen pixels
    val sliceSrc = ((2000 / scale).toInt()).coerceAtLeast(256)
    val slices = ((h + sliceSrc - 1) / sliceSrc).coerceAtLeast(1)
    val rgb = comic.pages[i].substringAfterLast('.').lowercase().let { it == "jpg" || it == "jpeg" }
    Column(Modifier.fillMaxWidth()) {
        for (k in 0 until slices) {
            val top = k * sliceSrc
            val bottom = minOf(h, top + sliceSrc)
            val bmp by produceState<Bitmap?>(null, comic, i, k) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        val f = comic.page(i)
                        val opts = BitmapFactory.Options().apply { inSampleSize = sample; if (rgb) inPreferredConfig = Bitmap.Config.RGB_565 }
                        if (slices == 1) Images.decode(f, maxOf(widthPx * 2, 2048)) ?: BitmapFactory.decodeFile(f.path, opts)
                        else {
                            @Suppress("DEPRECATION")
                            val d = if (android.os.Build.VERSION.SDK_INT >= 31) BitmapRegionDecoder.newInstance(f.path) else BitmapRegionDecoder.newInstance(f.path, false)
                            try { d?.decodeRegion(Rect(0, top, w, bottom), opts) } finally { d?.recycle() }
                        }
                    }.getOrNull()
                }
            }
            val ratio = w.toFloat() / (bottom - top).coerceAtLeast(1)
            val b = bmp
            if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxWidth().aspectRatio(ratio), contentScale = ContentScale.FillWidth)
            else Box(Modifier.fillMaxWidth().aspectRatio(ratio))
        }
    }
}
