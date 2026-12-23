package com.multiapp.screens

import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Wallpaper
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.multiapp.data.Gallery
import com.multiapp.data.Media
import com.multiapp.ui.fmtSize
import com.multiapp.ui.millisToDate
import com.multiapp.ui.millisToTime
import com.multiapp.ui.de
import com.multiapp.ui.deLong
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Full-screen photos and videos: swipe, pinch and double-tap to zoom, videos play in place.
 * [secure]: opened from the lock screen by the camera, only looking (no sharing, editing or deleting).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryViewer(
    items: List<Media>,
    start: Int,
    secure: Boolean = false,
    onEdit: ((Media) -> Unit)? = null,
    onTrash: ((Media) -> Unit)? = null,
    nav: com.multiapp.ui.Nav? = null,
    /** starts as a slideshow („Vor 1 Jahr“, features 16A) */
    autoPlay: Boolean = false,
    onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    if (items.isEmpty()) { LaunchedEffect(Unit) { onClose() }; return }
    val pager = rememberPagerState(start.coerceIn(0, items.lastIndex)) { items.size }
    var chrome by remember { mutableStateOf(!autoPlay) }
    var menu by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    var slideshow by remember { mutableStateOf(autoPlay) }
    // picked together 3A: the photo's text
    var readText by remember { mutableStateOf<Media?>(null) }
    var favTick by remember { mutableIntStateOf(0) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    BackHandler { onClose() }
    LaunchedEffect(slideshow) {
        while (slideshow) { delay(3500); pager.animateScrollToPage((pager.currentPage + 1) % items.size) }
    }
    val cur = items.getOrNull(pager.currentPage) ?: items.first()
    val known = cur.id >= 0
    // motion photo (picked feature 13A): ⋮ › „Video speichern“
    val curMotion by produceState(MotionClips.cached(cur), cur) { if (value == null) value = withContext(Dispatchers.IO) { MotionClips.find(ctx, cur) } }
    // Info › „Datum ändern“ (picked feature 14C)
    var dateFor by remember { mutableStateOf<List<Media>?>(null) }
    // Galerie-Einstellungen › Betrachter (picked screens 9): 0 photo strip (standard), 1 thin position line
    val look = com.multiapp.data.Store.prefs.viewerStyle
    // drag down to close (both looks): the photo follows the finger and shrinks, the black fades
    var dragY by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableIntStateOf(1) }
    val closeAt = with(androidx.compose.ui.platform.LocalDensity.current) { 120.dp.toPx() }
    val dragScope = androidx.compose.runtime.rememberCoroutineScope()
    val dragK = (dragY / height.coerceAtLeast(1)).coerceIn(0f, 1f)

    Box(Modifier.fillMaxSize().onSizeChanged { height = it.height }.background(Color.Black.copy(alpha = 1f - dragK * 0.8f))
        .pointerInput(Unit) {
            detectVerticalDragGestures(
                onDragEnd = {
                    if (dragY > closeAt) onClose()
                    else { val y0 = dragY; dragScope.launch { androidx.compose.animation.core.animate(y0, 0f, animationSpec = androidx.compose.animation.core.tween(180)) { v, _ -> dragY = v } } }
                },
                onDragCancel = { dragY = 0f },
            ) { ch, dy -> if (dy > 0 || dragY > 0) { dragY = (dragY + dy).coerceAtLeast(0f); ch.consume() } }
        }) {
        HorizontalPager(pager, Modifier.fillMaxSize().graphicsLayer {
            val k = 1f - dragK * 0.35f
            scaleX = k; scaleY = k; translationY = dragY * 0.6f
            if (dragY > 0f) { clip = true; shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp) }
        }, key = { items.getOrNull(it)?.uri?.toString() ?: it }) { page ->
            val m = items[page]
            if (m.video) VideoPage(m, active = page == pager.currentPage, chrome = chrome) { chrome = !chrome }
            else ZoomImage(m, lift = !secure) { chrome = !chrome }
        }
        // bars fade in and out (150 ms) instead of popping
        androidx.compose.animation.AnimatedVisibility(chrome && dragY == 0f && !com.multiapp.data.VideoBg.inPip, Modifier.fillMaxSize(), enter = com.multiapp.ui.fadeEnter(), exit = com.multiapp.ui.fadeExit()) { Box(Modifier.fillMaxSize()) {
            // soft gradients instead of flat black bars (picked screens 9)
            Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .6f), Color.Transparent)))
                .statusBarsPadding().padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 28.dp), verticalAlignment = Alignment.Top) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    if (cur.time > 0) {
                        Text(millisToDate(cur.time).deLong(), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(millisToTime(cur.time).de() + if (items.size > 1) " · ${pager.currentPage + 1} von ${items.size}" else "",
                            color = Color.White.copy(alpha = .7f), fontSize = 12.sp)
                    } else Text(cur.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!secure && known) {
                    val fav = remember(cur, favTick) { Gallery.isFav(cur) }
                    IconButton(onClick = { Gallery.toggleFav(listOf(cur), !fav); favTick++; if (!fav) toast(ctx, "Zu Favoriten hinzugefügt") }) {
                        Icon(if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder, if (fav) "Aus Favoriten entfernen" else "Zu Favoriten", tint = if (fav) Color(0xFFFFC107) else Color.White)
                    }
                }
                if (!secure) Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr", tint = Color.White) }
                    DropdownMenu(menu, { menu = false }) {
                        if (items.size > 1) DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Slideshow, null) }, text = { Text(if (slideshow) "Diashow beenden" else "Diashow") }, onClick = { menu = false; slideshow = !slideshow; chrome = !slideshow })
                        // features 7C: the video's sound goes on in the background
                        if (cur.video) com.multiapp.screens.viewers.AudioOnlyItem { menu = false }
                        if (!cur.video) DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Wallpaper, null) }, text = { Text("Verwenden als … (Hintergrund, Kontakt)") }, onClick = { menu = false; Gallery.useAs(ctx, cur) })
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Edit, null) }, text = { Text("In anderer App bearbeiten") }, onClick = { menu = false; if (!Gallery.editElsewhere(ctx, cur)) toast(ctx, "Keine passende App") })
                        if (curMotion != null) DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Movie, null) }, text = { Text("Video speichern") }, onClick = {
                            menu = false
                            val m = cur
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) { MotionClips.save(ctx, m) }
                                toast(ctx, if (ok) "Video gespeichert" else "Video konnte nicht gespeichert werden.")
                            }
                        })
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Info, null) }, text = { Text("Info") }, onClick = { menu = false; info = true })
                    }
                }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .7f))))
                .navigationBarsPadding().padding(top = 36.dp, bottom = 4.dp)) {
                if (look == 0 && items.size > 1) ThumbStrip(items, pager.currentPage) { i -> scope.launch { pager.animateScrollToPage(i) } }
                val fit = com.multiapp.ui.rememberFitGroup()
                if (!secure) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    ViewerAction(Icons.Rounded.Share, "Teilen", fit) { Gallery.share(ctx, listOf(cur)) }
                    if (onEdit != null) ViewerAction(if (cur.video) Icons.Rounded.ContentCut else Icons.Rounded.Edit, if (cur.video) "Kürzen" else "Bearbeiten", fit) { onEdit(cur) }
                    // the same tools as in Werkzeuge › Bilder (picked 1B, 2026-12-23)
                    if (!cur.video) ViewerAction(Icons.Rounded.ContentCut, "Freistellen", fit) { CutStudio.open(CutStudio.Kind.CUT, listOf(cur.uri)) }
                    if (cur.video) ViewerAction(Icons.Rounded.Gif, "Als GIF", fit) { VideoStudio.open(listOf(cur), "gif") }
                    else ViewerAction(Icons.Rounded.TextFields, "Text", fit) { readText = cur }
                    ViewerAction(Icons.Rounded.Info, "Info", fit) { info = true }
                    if (onTrash != null && known) ViewerAction(Icons.Rounded.Delete, "Löschen", fit) { onTrash(cur) }
                }
                if (look == 1 && items.size > 1) Box(Modifier.fillMaxWidth().padding(top = 8.dp).height(2.dp).background(Color.White.copy(alpha = .2f))) {
                    // thin line: where you are in the row of photos
                    val w = (1f / items.size).coerceAtLeast(0.03f)
                    val cp = pager.currentPage
                    Box(Modifier.fillMaxWidth(w).height(2.dp).graphicsLayer {
                        translationX = size.width * (1f / w - 1f) * cp / (items.size - 1).coerceAtLeast(1)
                    }.background(Color.White))
                }
            }
        } }
    }
    readText?.let { m -> PhotoTextSheet({ Gallery.decode(ctx, m.uri, 2400) }, nav) { readText = null } }
    if (info) com.multiapp.ui.AppSheet(onDismissRequest = { info = false }) {
        MediaInfo(cur)
        // picked feature 14C: the date of this photo (written into the photo and the file)
        if (!secure && known && !cur.video) TextButton(onClick = { info = false; dateFor = listOf(cur) }, modifier = Modifier.padding(start = 12.dp, bottom = 16.dp)) {
            Icon(Icons.Rounded.EditCalendar, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Datum ändern")
        }
    }
    dateFor?.let { l -> PhotoDateDialog(l, fromName = false) { dateFor = null } }
}

/** Row of small photos above the buttons, following the pager; the current one is bigger with a white edge (picked screens 9A). */
@Composable
private fun ThumbStrip(list: List<Media>, current: Int, onPick: (Int) -> Unit) {
    val ctx = LocalContext.current
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(current) { runCatching { state.animateScrollToItem((current - 3).coerceAtLeast(0)) } }
    androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth().height(60.dp).padding(bottom = 4.dp), state = state,
        horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)) {
        items(list.size, key = { list[it].uri.toString() }) { i ->
            val m = list[i]
            val sel = i == current
            val bmp by produceState(Gallery.cachedThumb(m), m) { if (value == null) value = withContext(Dispatchers.IO) { runCatching { Gallery.thumb(ctx, m) }.getOrNull() } }
            Box(Modifier.padding(horizontal = if (sel) 4.dp else 0.dp).size(if (sel) 56.dp else 44.dp).clip(com.multiapp.ui.rs(6))
                .then(if (sel) Modifier.border(2.dp, Color.White, com.multiapp.ui.rs(6)) else Modifier)
                .background(Color.White.copy(alpha = .12f)).clickable { onPick(i) }) {
                bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.ViewerAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, fit: com.multiapp.ui.FitGroup, onClick: () -> Unit) {
    Column(Modifier.weight(1f).clip(com.multiapp.ui.rs(12)).clickable(onClick = onClick).padding(horizontal = 1.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = Color.White)
        com.multiapp.ui.FitText(label, Modifier.fillMaxWidth(), style = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 11.sp, letterSpacing = 0.sp), color = Color.White, group = fit)
    }
}

/** A photo that zooms with two fingers or a double tap. GIFs move. */
@Composable
private fun ZoomImage(m: Media, lift: Boolean, onTap: () -> Unit) {
    val ctx = LocalContext.current
    if (m.mime == "image/gif") {
        AndroidView({ c -> android.widget.ImageView(c).apply { scaleType = android.widget.ImageView.ScaleType.FIT_CENTER; setOnClickListener { onTap() } } },
            Modifier.fillMaxSize(), update = { v ->
                runCatching {
                    val d = android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(ctx.contentResolver, m.uri))
                    v.setImageDrawable(d)
                    (d as? android.graphics.drawable.AnimatedImageDrawable)?.start()
                }
            })
        return
    }
    val preview = remember(m) { Gallery.cachedThumb(m) }
    val bmp by produceState<Bitmap?>(null, m) { value = withContext(Dispatchers.IO) { Gallery.decode(ctx, m.uri, 2560) } }
    // motion photo (picked feature 13A): „Bewegt“ mark; a tap on it or a long press plays the few seconds
    val motion by produceState(MotionClips.cached(m), m) { if (value == null) value = withContext(Dispatchers.IO) { MotionClips.find(ctx, m) } }
    var motionFile by remember(m) { mutableStateOf<java.io.File?>(null) }
    val motionScope = androidx.compose.runtime.rememberCoroutineScope()
    fun playMotion() {
        if (motionFile != null) { motionFile = null; return }
        motionScope.launch {
            val f = withContext(Dispatchers.IO) { MotionClips.extract(ctx, m) }
            if (f == null) toast(ctx, "Die Bewegung kann nicht abgespielt werden.") else motionFile = f
        }
    }
    var scale by remember(m) { mutableFloatStateOf(1f) }
    var ox by remember(m) { mutableFloatStateOf(0f) }
    var oy by remember(m) { mutableFloatStateOf(0f) }
    var box by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val shown = bmp ?: preview
    val shownNow by androidx.compose.runtime.rememberUpdatedState(shown)
    // the photo as drawn at 1× (fitted into the screen), to keep its edges at the screen border while zoomed (picked 7B)
    fun fitted(): androidx.compose.ui.geometry.Size {
        val b = shownNow ?: return androidx.compose.ui.geometry.Size(box.width.toFloat(), box.height.toFloat())
        if (box.width == 0 || box.height == 0 || b.width == 0 || b.height == 0) return androidx.compose.ui.geometry.Size(box.width.toFloat(), box.height.toFloat())
        val k = minOf(box.width.toFloat() / b.width, box.height.toFloat() / b.height)
        return androidx.compose.ui.geometry.Size(b.width * k, b.height * k)
    }
    fun clamp() {
        val f = fitted()
        val mx = ((f.width * scale - box.width) / 2f).coerceAtLeast(0f)
        val my = ((f.height * scale - box.height) / 2f).coerceAtLeast(0f)
        ox = ox.coerceIn(-mx, mx); oy = oy.coerceIn(-my, my)
    }
    /** zoom by [z] around [c] (a point on the screen), so what is under the fingers stays under them */
    fun zoomAt(z: Float, c: androidx.compose.ui.geometry.Offset, min: Float = .7f) {
        val ns = (scale * z).coerceIn(min, 8f)
        val cx = c.x - box.width / 2f; val cy = c.y - box.height / 2f
        ox = cx - (cx - ox) * (ns / scale); oy = cy - (cy - oy) * (ns / scale)
        scale = ns
        if (scale >= 1f) clamp()
    }
    /** after letting go below 1×, the photo springs back to fit */
    fun settle() {
        if (scale >= 1f) { clamp(); return }
        val s0 = scale; val x0 = ox; val y0 = oy
        scope.launch {
            androidx.compose.animation.core.animate(0f, 1f, animationSpec = androidx.compose.animation.core.tween(180)) { t, _ ->
                scale = s0 + (1f - s0) * t; ox = x0 * (1f - t); oy = y0 * (1f - t)
            }
        }
    }
    // holding a thing lifts it out of the photo (picked 18A, 2026-12-23); photos with a clip go on playing it instead
    var lifted by remember(m) { mutableStateOf<Lifted?>(null) }
    var lifting by remember(m) { mutableStateOf(false) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    fun liftAt(p: androidx.compose.ui.geometry.Offset) {
        val b = shownNow ?: return
        if (!lift || lifting || box.width == 0) return
        val k = minOf(box.width.toFloat() / b.width, box.height.toFloat() / b.height) * scale
        val x = (p.x - box.width / 2f - ox) / k / b.width + .5f; val y = (p.y - box.height / 2f - oy) / k / b.height + .5f
        if (x !in 0f..1f || y !in 0f..1f) return
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        lifting = true
        scope.launch {
            val r = withContext(Dispatchers.Default) { runCatching { Lifted.of(ctx, b, x, y) }.getOrNull() }
            lifting = false; if (r == null) toast(ctx, "Hier wurde nichts gefunden") else lifted = r
        }
    }
    androidx.activity.compose.BackHandler(lifted != null) { lifted = null }
    Box(Modifier.fillMaxSize().onSizeChanged { box = it }
        .pointerInput(m) {
            detectTapGestures(onTap = { if (lifted != null) lifted = null else onTap() }, onLongPress = { p -> if (motion != null && scale <= 1f) playMotion() else liftAt(p) }, onDoubleTap = { p ->
                if (scale > 1f) {
                    val s0 = scale; val x0 = ox; val y0 = oy
                    scope.launch {
                        androidx.compose.animation.core.animate(0f, 1f, animationSpec = androidx.compose.animation.core.tween(200)) { t, _ ->
                            scale = s0 + (1f - s0) * t; ox = x0 * (1f - t); oy = y0 * (1f - t)
                        }
                    }
                } else zoomAt(2f, p)
            })
        }
        .then(if (scale > 1f) Modifier.pointerInput(m, scale > 1f) {
            // zoomed: one finger moves the photo (up to its edges), two fingers zoom where they are
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                do {
                    val e = awaitPointerEvent()
                    val z = e.calculateZoom(); val pan = e.calculatePan()
                    if (z != 1f) zoomAt(z, e.calculateCentroid(useCurrent = false))
                    if (pan != androidx.compose.ui.geometry.Offset.Zero) { ox += pan.x; oy += pan.y; if (scale >= 1f) clamp() }
                    e.changes.forEach { if (it.positionChanged()) it.consume() }
                } while (e.changes.any { it.pressed })
                settle()
            }
        } else Modifier.pointerInput(m) {
            // Not zoomed: only pinching is taken, so a swipe still turns the page
            awaitEachGesture2(onZoom = { z, c -> zoomAt(z, c) }, onEnd = { settle() })
        }), contentAlignment = Alignment.Center) {
        if (shown != null) Image(shown.asImageBitmap(), m.name, Modifier.fillMaxSize().graphicsLayer {
            scaleX = scale; scaleY = scale; translationX = ox; translationY = oy
        }, contentScale = ContentScale.Fit)
        else if (bmp == null) androidx.compose.material3.CircularProgressIndicator(color = Color.White)
        lifted?.let { l ->
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .6f)))
            Image(l.glow.asImageBitmap(), "Motiv", Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = ox; translationY = oy }, contentScale = ContentScale.Fit)
            LiftedBar(l, m.name.substringBeforeLast('.'), Modifier.align(Alignment.Center)) { lifted = null }
        }
        if (lifting) androidx.compose.material3.CircularProgressIndicator(color = Color.White)
        motionFile?.let { f -> MotionClipView(f) { motionFile = null } }
        if (motion != null) MotionBadge(motionFile != null, Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 16.dp, top = 64.dp)) { playMotion() }
    }
}

/** Two-finger pinch without taking one-finger drags (those go to the pager); [onZoom] gets the zoom and where the fingers are. */
internal suspend fun androidx.compose.ui.input.pointer.PointerInputScope.awaitEachGesture2(
    onZoom: (Float, androidx.compose.ui.geometry.Offset) -> Unit, onEnd: () -> Unit = {},
) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var pinched = false
        do {
            val e = awaitPointerEvent()
            if (e.changes.count { it.pressed } >= 2) {
                val z = e.calculateZoom()
                if (z != 1f) { pinched = true; onZoom(z, e.calculateCentroid(useCurrent = false)); e.changes.forEach { it.consume() } }
            }
        } while (e.changes.any { it.pressed })
        if (pinched) onEnd()
    }
}

/**
 * A video page: its preview with a play button; once started, the same ExoPlayer as in Dateien (features 6A,
 * [com.multiapp.screens.viewers.GalleryVideo]). Swiping away releases the player (one at a time); coming back
 * goes on where it was.
 */
@Composable
private fun VideoPage(m: Media, active: Boolean, chrome: Boolean, onTap: () -> Unit) {
    val ctx = LocalContext.current
    var started by remember(m) { mutableStateOf(false) }
    var pos by remember(m) { mutableLongStateOf(0L) }
    val thumb by produceState(Gallery.cachedThumb(m), m) { if (value == null) value = withContext(Dispatchers.IO) { Gallery.thumb(ctx, m, 640) } }
    LaunchedEffect(active) { if (!active) started = false }
    // the file itself, when it may be read: subtitle files next to it (Film.srt) come along
    val file = remember(m) { m.path.takeIf { it.isNotEmpty() && com.multiapp.data.FileOps.hasAccess() }?.let { java.io.File(it) }?.takeIf { it.isFile } }

    Box(Modifier.fillMaxSize().pointerInput(m) { detectTapGestures(onTap = { onTap() }) }, contentAlignment = Alignment.Center) {
        if (started) com.multiapp.screens.viewers.GalleryVideo(m.uri, file, m.name, chrome, pos, onPos = { pos = it }, onTap = onTap)
        else {
            thumb?.let { Image(it.asImageBitmap(), m.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            Box(Modifier.size(72.dp).clip(CircleShape).background(Color.Black.copy(alpha = .5f)).clickable { started = true }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.PlayArrow, "Video abspielen", tint = Color.White, modifier = Modifier.size(44.dp))
            }
        }
    }
}

/** Date, size, resolution, folder and the camera's data (EXIF), with the place if the photo has one. */
@Composable
fun MediaInfo(m: Media) {
    val ctx = LocalContext.current
    val exif by produceState<Map<String, String>?>(null, m) {
        value = withContext(Dispatchers.IO) {
            if (m.video) return@withContext emptyMap()
            runCatching {
                val uri = runCatching { android.provider.MediaStore.setRequireOriginal(m.uri) }.getOrDefault(m.uri)
                val s = runCatching { ctx.contentResolver.openInputStream(uri) }.getOrNull() ?: ctx.contentResolver.openInputStream(m.uri)
                s!!.use { st ->
                    val e = android.media.ExifInterface(st)
                    val out = LinkedHashMap<String, String>()
                    val cam = listOfNotNull(e.getAttribute(android.media.ExifInterface.TAG_MAKE), e.getAttribute(android.media.ExifInterface.TAG_MODEL))
                        .joinToString(" ").trim()
                    if (cam.isNotEmpty()) out["Kamera"] = cam
                    val parts = mutableListOf<String>()
                    e.getAttributeDouble(android.media.ExifInterface.TAG_F_NUMBER, 0.0).takeIf { it > 0 }?.let { parts += "f/%.1f".format(it) }
                    e.getAttributeDouble(android.media.ExifInterface.TAG_EXPOSURE_TIME, 0.0).takeIf { it > 0 }?.let {
                        parts += if (it < 1) "1/%.0f s".format(1 / it) else "%.1f s".format(it)
                    }
                    e.getAttributeDouble(android.media.ExifInterface.TAG_FOCAL_LENGTH, 0.0).takeIf { it > 0 }?.let { parts += "%.1f mm".format(it) }
                    e.getAttributeInt(android.media.ExifInterface.TAG_ISO_SPEED_RATINGS, 0).takeIf { it > 0 }?.let { parts += "ISO $it" }
                    if (parts.isNotEmpty()) out["Belichtung"] = parts.joinToString(" · ")
                    val ll = FloatArray(2)
                    @Suppress("DEPRECATION")
                    if (e.getLatLong(ll)) out["Ort"] = "%.5f, %.5f".format(java.util.Locale.ROOT, ll[0], ll[1])
                    out
                }
            }.getOrDefault(emptyMap())
        }
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
        Text("Info", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(12.dp))
        @Composable fun kv(k: String, v: String) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(k, Modifier.width(110.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(v, Modifier.weight(1f), fontWeight = FontWeight.Medium)
            }
        }
        if (m.time > 0) kv("Datum", millisToDate(m.time).deLong() + ", " + millisToTime(m.time).de() + " Uhr")
        kv("Name", m.name)
        if (m.size > 0) kv("Größe", fmtSize(m.size))
        if (m.width > 0) kv("Auflösung", "${m.width} × ${m.height}" + if (!m.video) " (%.1f MP)".format(m.width * m.height / 1_000_000.0) else "")
        if (m.video && m.duration > 0) kv("Länge", Gallery.duration(m.duration))
        if (m.path.isNotEmpty()) kv("Ordner", m.folder.removePrefix(android.os.Environment.getExternalStorageDirectory().path).removePrefix("/").ifEmpty { "Interner Speicher" })
        exif?.forEach { (k, v) -> kv(k, v) }
        exif?.get("Ort")?.let { ll ->
            TextButton(onClick = {
                runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("geo:$ll?q=$ll"))) }
                    .onFailure { toast(ctx, "Keine Karten-App gefunden") }
            }) { Text("Standort in Karten-App ansehen") }
        }
    }
}
