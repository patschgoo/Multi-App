package com.multiapp.screens

import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Wallpaper
import android.graphics.Bitmap
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
    onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    if (items.isEmpty()) { LaunchedEffect(Unit) { onClose() }; return }
    val pager = rememberPagerState(start.coerceIn(0, items.lastIndex)) { items.size }
    var chrome by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    var slideshow by remember { mutableStateOf(false) }
    var favTick by remember { mutableIntStateOf(0) }
    BackHandler { onClose() }
    LaunchedEffect(slideshow) {
        while (slideshow) { delay(3500); pager.animateScrollToPage((pager.currentPage + 1) % items.size) }
    }
    val cur = items.getOrNull(pager.currentPage) ?: items.first()
    val known = cur.id >= 0

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { items.getOrNull(it)?.uri?.toString() ?: it }) { page ->
            val m = items[page]
            if (m.video) VideoPage(m, active = page == pager.currentPage, chrome = chrome) { chrome = !chrome }
            else ZoomImage(m) { chrome = !chrome }
        }
        if (chrome) {
            Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = .5f)).statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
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
                        if (!cur.video) DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Wallpaper, null) }, text = { Text("Verwenden als … (Hintergrund, Kontakt)") }, onClick = { menu = false; Gallery.useAs(ctx, cur) })
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Edit, null) }, text = { Text("In anderer App bearbeiten") }, onClick = { menu = false; if (!Gallery.editElsewhere(ctx, cur)) toast(ctx, "Keine passende App") })
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Info, null) }, text = { Text("Info") }, onClick = { menu = false; info = true })
                    }
                }
            }
            if (!secure) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = .5f)).navigationBarsPadding().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly) {
                ViewerAction(Icons.Rounded.Share, "Teilen") { Gallery.share(ctx, listOf(cur)) }
                if (onEdit != null) ViewerAction(if (cur.video) Icons.Rounded.ContentCut else Icons.Rounded.Edit, if (cur.video) "Kürzen" else "Bearbeiten") { onEdit(cur) }
                if (cur.video) ViewerAction(Icons.Rounded.Gif, "Als GIF") { VideoStudio.open(listOf(cur), "gif") }
                ViewerAction(Icons.Rounded.Info, "Info") { info = true }
                if (onTrash != null && known) ViewerAction(Icons.Rounded.Delete, "Papierkorb") { onTrash(cur) }
            }
        }
    }
    if (info) ModalBottomSheet(onDismissRequest = { info = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)) {
        MediaInfo(cur)
    }
}

@Composable
private fun ViewerAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(Modifier.clip(com.multiapp.ui.rs(12)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = Color.White)
        Text(label, color = Color.White, fontSize = 11.sp, maxLines = 1)
    }
}

/** A photo that zooms with two fingers or a double tap. GIFs move. */
@Composable
private fun ZoomImage(m: Media, onTap: () -> Unit) {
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
    var scale by remember(m) { mutableFloatStateOf(1f) }
    var ox by remember(m) { mutableFloatStateOf(0f) }
    var oy by remember(m) { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxSize()
        .pointerInput(m) { detectTapGestures(onTap = { onTap() }, onDoubleTap = { if (scale > 1f) { scale = 1f; ox = 0f; oy = 0f } else scale = 2.5f }) }
        .then(if (scale > 1f) Modifier.pointerInput(m, scale > 1f) {
            detectTransformGestures { _, pan, zoom, _ ->
                scale = (scale * zoom).coerceIn(1f, 8f)
                if (scale > 1f) { ox += pan.x; oy += pan.y } else { ox = 0f; oy = 0f }
            }
        } else Modifier.pointerInput(m) {
            // Not zoomed: only pinching is taken, so a swipe still turns the page
            awaitEachGesture2 { zoom -> scale = (scale * zoom).coerceIn(1f, 8f) }
        }), contentAlignment = Alignment.Center) {
        val shown = bmp ?: preview
        if (shown != null) Image(shown.asImageBitmap(), m.name, Modifier.fillMaxSize().graphicsLayer {
            scaleX = scale; scaleY = scale; translationX = ox; translationY = oy
        }, contentScale = ContentScale.Fit)
        else if (bmp == null) androidx.compose.material3.CircularProgressIndicator(color = Color.White)
    }
}

/** Two-finger pinch without taking one-finger drags (those go to the pager). */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.awaitEachGesture2(onZoom: (Float) -> Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        do {
            val e = awaitPointerEvent()
            if (e.changes.count { it.pressed } >= 2) {
                val z = e.calculateZoom()
                if (z != 1f) { onZoom(z); e.changes.forEach { it.consume() } }
            }
        } while (e.changes.any { it.pressed })
    }
}

/** A video with play/pause, position and sound; plays only while its page is shown. */
@Composable
private fun VideoPage(m: Media, active: Boolean, chrome: Boolean, onTap: () -> Unit) {
    val ctx = LocalContext.current
    var view by remember(m) { mutableStateOf<VideoView?>(null) }
    var player by remember(m) { mutableStateOf<android.media.MediaPlayer?>(null) }
    var playing by remember(m) { mutableStateOf(false) }
    var started by remember(m) { mutableStateOf(false) }
    var pos by remember(m) { mutableLongStateOf(0L) }
    var dur by remember(m) { mutableLongStateOf(m.duration) }
    var muted by remember(m) { mutableStateOf(false) }
    val thumb by produceState(Gallery.cachedThumb(m), m) { if (value == null) value = withContext(Dispatchers.IO) { Gallery.thumb(ctx, m, 640) } }
    LaunchedEffect(active) { if (!active) { view?.pause(); playing = false } }
    LaunchedEffect(playing) { while (playing) { pos = (view?.currentPosition ?: 0).toLong(); delay(200) } }
    androidx.compose.runtime.DisposableEffect(m) { onDispose { runCatching { view?.stopPlayback() } } }

    Box(Modifier.fillMaxSize().pointerInput(m) { detectTapGestures(onTap = { onTap() }) }, contentAlignment = Alignment.Center) {
        if (started) AndroidView({ c ->
            VideoView(c).apply {
                setVideoURI(m.uri)
                setOnPreparedListener { mp -> player = mp; dur = mp.duration.toLong(); if (muted) mp.setVolume(0f, 0f); start(); playing = true }
                setOnCompletionListener { playing = false; pos = dur }
                setOnErrorListener { _, _, _ -> toast(c, "Video kann nicht abgespielt werden"); playing = false; true }
                view = this
            }
        }, Modifier.fillMaxSize().padding(vertical = 1.dp))
        else thumb?.let { Image(it.asImageBitmap(), m.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        if (!playing && (chrome || !started)) Box(Modifier.size(72.dp).clip(CircleShape).background(Color.Black.copy(alpha = .5f))
            .clickable { if (!started) started = true else { if (pos >= dur - 100) view?.seekTo(0); view?.start(); playing = true } }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PlayArrow, "Video abspielen", tint = Color.White, modifier = Modifier.size(44.dp))
        }
        if (chrome && started) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(start = 8.dp, end = 8.dp, bottom = 72.dp)
            .clip(com.multiapp.ui.rs(16)).background(Color.Black.copy(alpha = .5f)).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (playing) { view?.pause(); playing = false } else { view?.start(); playing = true } }) {
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Video anhalten" else "Video abspielen", tint = Color.White)
            }
            Text(Gallery.duration(pos), color = Color.White, fontSize = 12.sp)
            Slider(pos.toFloat().coerceIn(0f, dur.coerceAtLeast(1).toFloat()), { pos = it.toLong(); view?.seekTo(it.toInt()) }, Modifier.weight(1f).padding(horizontal = 8.dp),
                valueRange = 0f..dur.coerceAtLeast(1).toFloat(), colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White))
            Text(Gallery.duration(dur), color = Color.White, fontSize = 12.sp)
            IconButton(onClick = { muted = !muted; runCatching { player?.setVolume(if (muted) 0f else 1f, if (muted) 0f else 1f) } }) {
                Icon(if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp, if (muted) "Ton an" else "Ton aus", tint = Color.White)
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
