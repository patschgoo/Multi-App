package com.multiapp.screens

import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.SyncAlt
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.RotateLeft
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.multiapp.data.Gallery
import com.multiapp.data.Media
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Looks for photos: a colour matrix each, shown live and baked in when saving. */
object PhotoLooks {
    /** name to (saturation, contrast, brightness, warmth, sepia) */
    val presets: List<Pair<String, FloatArray>> = listOf(
        "Ohne" to floatArrayOf(1f, 0f, 0f, 0f, 0f),
        "Lebendig" to floatArrayOf(1.4f, .12f, 0f, 0f, 0f),
        "Pop" to floatArrayOf(1.8f, .2f, .02f, 0f, 0f),
        "Warm" to floatArrayOf(1.1f, .05f, .02f, .55f, 0f),
        "Kühl" to floatArrayOf(1f, .05f, 0f, -.55f, 0f),
        "Schwarzweiß" to floatArrayOf(0f, .15f, 0f, 0f, 0f),
        "Noir" to floatArrayOf(0f, .45f, -.05f, 0f, 0f),
        "Sepia" to floatArrayOf(0f, .05f, .03f, 0f, 1f),
        "Vintage" to floatArrayOf(.7f, -.1f, .06f, .35f, 0f),
        "Blass" to floatArrayOf(.6f, -.18f, .1f, 0f, 0f),
        "Kontrast" to floatArrayOf(1.05f, .38f, 0f, 0f, 0f),
    )

    /** One colour matrix (4×5) for saturation [sat] (1 = as is), [con]/[bri]/[warm] from -1 to 1. */
    fun matrix(sat: Float, con: Float, bri: Float, warm: Float, sepia: Float = 0f): android.graphics.ColorMatrix {
        val m = android.graphics.ColorMatrix()
        m.setSaturation(sat)
        if (sepia > 0f) m.postConcat(android.graphics.ColorMatrix(floatArrayOf(
            .393f, .769f, .189f, 0f, 0f, .349f, .686f, .168f, 0f, 0f, .272f, .534f, .131f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
        val k = 1f + con
        val t = 128f * (1f - k) + 255f * bri * .5f
        m.postConcat(android.graphics.ColorMatrix(floatArrayOf(k, 0f, 0f, 0f, t, 0f, k, 0f, 0f, t, 0f, 0f, k, 0f, t, 0f, 0f, 0f, 1f, 0f)))
        if (warm != 0f) m.postConcat(android.graphics.ColorMatrix(floatArrayOf(
            1f + .12f * warm, 0f, 0f, 0f, 14f * warm, 0f, 1f, 0f, 0f, 3f * warm, 0f, 0f, 1f - .12f * warm, 0f, -14f * warm, 0f, 0f, 0f, 1f, 0f)))
        return m
    }

    /** Auto: stretches the darkest and brightest 1 % to full range and adds a little colour. */
    fun auto(b: Bitmap): android.graphics.ColorMatrix {
        val small = Bitmap.createScaledBitmap(b, 128, (128f * b.height / b.width).toInt().coerceAtLeast(1), true)
        val px = IntArray(small.width * small.height)
        small.getPixels(px, 0, small.width, 0, 0, small.width, small.height)
        val hist = IntArray(256)
        px.forEach { c -> hist[((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000]++ }
        val cut = px.size / 100
        var lo = 0; var acc = 0
        while (lo < 255 && acc + hist[lo] <= cut) { acc += hist[lo]; lo++ }
        var hi = 255; acc = 0
        while (hi > lo + 1 && acc + hist[hi] <= cut) { acc += hist[hi]; hi-- }
        if (small != b) small.recycle()
        val k = (255f / (hi - lo).coerceAtLeast(40)).coerceAtMost(2f)
        val t = -lo * k
        val m = android.graphics.ColorMatrix(floatArrayOf(k, 0f, 0f, 0f, t, 0f, k, 0f, 0f, t, 0f, 0f, k, 0f, t, 0f, 0f, 0f, 1f, 0f))
        m.postConcat(android.graphics.ColorMatrix().apply { setSaturation(1.12f) })
        return m
    }
}

private class EditState {
    var turns by mutableIntStateOf(0)
    var flip by mutableStateOf(false)
    /** crop in 0..1 of the turned picture */
    var l by mutableFloatStateOf(0f); var t by mutableFloatStateOf(0f); var r by mutableFloatStateOf(1f); var b by mutableFloatStateOf(1f)
    var aspect by mutableIntStateOf(0)
    var preset by mutableIntStateOf(0)
    var auto by mutableStateOf(false)
    var bri by mutableFloatStateOf(0f); var con by mutableFloatStateOf(0f); var sat by mutableFloatStateOf(0f); var warm by mutableFloatStateOf(0f)
    /** „Gerade richten“ in degrees, -45..45 (picked feature 10A); the corners are cut off so none stays empty */
    var straight by mutableFloatStateOf(0f)

    val changed get() = straight != 0f || turns != 0 || flip || l > 0f || t > 0f || r < 1f || b < 1f || preset != 0 || auto || bri != 0f || con != 0f || sat != 0f || warm != 0f

    fun matrix(autoM: android.graphics.ColorMatrix?): android.graphics.ColorMatrix {
        val m = android.graphics.ColorMatrix()
        if (auto && autoM != null) m.postConcat(autoM)
        val p = PhotoLooks.presets[preset].second
        m.postConcat(PhotoLooks.matrix(p[0], p[1], p[2], p[3], p[4]))
        m.postConcat(PhotoLooks.matrix(1f + sat, con * .6f, bri * .6f, warm))
        return m
    }
}

private val ASPECTS = listOf("Frei" to 0f, "Original" to -1f, "1:1" to 1f, "4:3" to 4f / 3f, "3:4" to 3f / 4f, "16:9" to 16f / 9f, "9:16" to 9f / 16f)

/** Turns and mirrors [src] as the editor shows it. */
private fun turned(src: Bitmap, turns: Int, flip: Boolean): Bitmap {
    if (turns % 4 == 0 && !flip) return src
    val m = Matrix()
    if (flip) m.postScale(-1f, 1f)
    m.postRotate(90f * turns)
    return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
}

/** How much a picture turned by [deg] must grow so it still covers its own frame (no empty corners). */
fun straightenScale(w: Float, h: Float, deg: Float): Float {
    val a = Math.toRadians(abs(deg).toDouble())
    val k = maxOf(w / h, h / w)
    return (kotlin.math.cos(a) + k * kotlin.math.sin(a)).toFloat()
}

/** [src] turned by [deg] around its middle and enlarged so the frame stays full; same size as [src]. */
private fun straightened(src: Bitmap, deg: Float): Bitmap {
    if (deg == 0f) return src
    val w = src.width; val h = src.height
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val s = straightenScale(w.toFloat(), h.toFloat(), deg)
    val m = Matrix().apply {
        postTranslate(-w / 2f, -h / 2f); postRotate(deg); postScale(s, s); postTranslate(w / 2f, h / 2f)
    }
    Canvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    return out
}

/**
 * Editing basics: crop (free or fixed sides), turn, mirror, looks, auto and sliders for light, contrast, colour and warmth.
 * Saves a copy next to the original, or replaces it when allowed. [target]: write there (another app asked to edit).
 */
@Composable
fun PhotoEditor(m: Media?, source: Uri, target: Uri? = null, canReplace: Boolean = m != null && m.id >= 0, onClose: (saved: Uri?) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val st = remember { EditState() }
    var src by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var askDiscard by remember { mutableStateOf(false) }
    val runner = rememberGalleryRunner()
    LaunchedEffect(source) {
        src = withContext(Dispatchers.IO) { Gallery.decode(ctx, source, 1600) }
        if (src == null) failed = true
    }
    val autoM = remember(src) { src?.let { runCatching { PhotoLooks.auto(it) }.getOrNull() } }
    val shown = remember(src, st.turns, st.flip) { src?.let { turned(it, st.turns, st.flip) } }
    // the straightened picture for the other tabs (Zuschneiden shows it live, turned on the screen)
    val shownStraight = if (tab != 0 && st.straight != 0f) remember(shown, st.straight) { shown?.let { runCatching { straightened(it, st.straight) }.getOrNull() } } else null
    var lastTab by remember { mutableIntStateOf(0) }
    var markBase by remember { mutableStateOf<Bitmap?>(null) }
    BackHandler { if (st.changed) askDiscard = true else onClose(null) }

    /** The edited picture at up to [max] pixels on the long side (null when it can't be made). */
    fun render(max: Int): Bitmap? {
        val big = Gallery.decode(ctx, source, max) ?: return null
        val tb0 = turned(big, st.turns, st.flip)
        val tb = straightened(tb0, st.straight)
        if (tb !== tb0 && tb0 !== big) tb0.recycle()
        val x = (st.l * tb.width).toInt().coerceIn(0, tb.width - 1); val y = (st.t * tb.height).toInt().coerceIn(0, tb.height - 1)
        val w = ((st.r - st.l) * tb.width).toInt().coerceIn(1, tb.width - x); val h = ((st.b - st.t) * tb.height).toInt().coerceIn(1, tb.height - y)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(tb, android.graphics.Rect(x, y, x + w, y + h), android.graphics.Rect(0, 0, w, h),
            Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(st.matrix(autoM)) })
        if (tb !== big) big.recycle()
        return out
    }

    /** „Markieren“ (picked feature 10A): the edited picture with the marks, always as a copy. */
    fun saveMarked(strokes: List<com.multiapp.data.DrawData.Stroke>) {
        saving = true
        scope.launch {
            val full = withContext(Dispatchers.IO) {
                var res: Bitmap? = null
                for (max in listOf(Int.MAX_VALUE, 6000, 4096)) {
                    res = runCatching { render(max)?.let { r -> com.multiapp.data.DrawData.onPhoto(r, strokes).also { if (it !== r) r.recycle() } } }.getOrNull()
                    if (res != null) break
                }
                res
            }
            if (full == null) { saving = false; toast(ctx, "Fehler beim Speichern"); return@launch }
            runner.run("Gespeichert", { Gallery.saveEdited(ctx, m, full, false, target = target) }) { done ->
                saving = false
                if (done.ok > 0) { toast(ctx, "Kopie mit Markierungen gespeichert"); onClose(target ?: m?.uri ?: source) }
                else toast(ctx, "Fehler beim Speichern")
            }
        }
    }

    fun save(replace: Boolean) {
        saving = true
        scope.launch {
            val full = withContext(Dispatchers.IO) {
                // full size; only when the phone runs out of memory, a smaller version (runCatching also catches OutOfMemoryError)
                var res: Bitmap? = null
                for (max in listOf(Int.MAX_VALUE, 6000, 4096)) {
                    res = runCatching { render(max) }.getOrNull()
                    if (res != null) break
                }
                res
            }
            if (full == null) { saving = false; toast(ctx, "Fehler beim Speichern"); return@launch }
            // HEIC and other formats can't be written back: a JPEG copy is saved instead of replacing
            val asCopy = replace && !Gallery.keepsFormat(m)
            runner.run("Gespeichert", { Gallery.saveEdited(ctx, m, full, replace && !asCopy, target = target) }) { done ->
                saving = false
                if (done.ok > 0) { toast(ctx, if (asCopy) "Dieses Format kann nicht ersetzt werden, als JPEG-Kopie gespeichert" else if (replace) "Bild ersetzt, das alte liegt im Papierkorb" else "Kopie gespeichert"); onClose(target ?: m?.uri ?: source) }
                else toast(ctx, "Fehler beim Speichern")
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (st.changed) askDiscard = true else onClose(null) }) { Icon(Icons.Rounded.Close, "Abbrechen", tint = Color.White) }
            Text("Bearbeiten", color = Color.White, fontSize = 18.sp, modifier = Modifier.weight(1f))
            // one „Speichern“ that asks: copy or replace (picked 2026-12-23, 3B)
            val ask = target == null && canReplace
            Box(Modifier.padding(end = 8.dp)) {
                var menu by remember { mutableStateOf(false) }
                Button(onClick = { if (ask) menu = true else save(false) }, enabled = (st.changed || target != null) && !saving) {
                    Text(if (ask || target != null) "Speichern" else "Kopie speichern")
                }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) }, text = { Text("Kopie speichern") }, onClick = { menu = false; save(false) })
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.SyncAlt, null) }, text = { Text("Original ersetzen") }, onClick = { menu = false; save(true) })
                }
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            val bmp = shown
            when {
                failed -> Text("Fehler beim Bearbeiten dieses Elements", color = Color.White)
                bmp == null || saving -> CircularProgressIndicator(color = Color.White)
                else -> {
                    val ratio = bmp.width.toFloat() / bmp.height
                    val boxW = maxWidth; val boxH = maxHeight
                    val (w, h) = if (boxW / boxH > ratio) (boxH * ratio) to boxH else boxW to (boxW / ratio)
                    Box(Modifier.size(w, h)) {
                        if (tab == 0 || tab == 3) {
                            val sc = straightenScale(bmp.width.toFloat(), bmp.height.toFloat(), st.straight)
                            Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize().clipToBounds().graphicsLayer {
                                rotationZ = st.straight; scaleX = sc; scaleY = sc
                            }, contentScale = ContentScale.FillBounds,
                                colorFilter = ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(st.matrix(autoM).array)))
                            CropOverlay(st, ratio)
                        } else {
                            // Only the cropped part, as big as fits
                            val cw = (st.r - st.l); val ch = (st.b - st.t)
                            val cr = ratio * cw / ch
                            val (iw, ih) = if (w / h > cr) (h * cr) to h else w to (w / cr)
                            Box(Modifier.align(Alignment.Center).size(iw, ih).clip(androidx.compose.ui.graphics.RectangleShape)) {
                                Image((shownStraight ?: bmp).asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer {
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                                    scaleX = 1f / cw; scaleY = 1f / ch
                                    translationX = -st.l * size.width / cw; translationY = -st.t * size.height / ch
                                }, contentScale = ContentScale.FillBounds,
                                    colorFilter = ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(st.matrix(autoM).array)))
                            }
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)).navigationBarsPadding()) {
            when (tab) {
                0 -> {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        IconButton(onClick = { st.turns = (st.turns + 3) % 4; resetCrop(st) }) { Icon(Icons.Rounded.RotateLeft, "Nach links drehen") }
                        IconButton(onClick = { st.turns = (st.turns + 1) % 4; resetCrop(st) }) { Icon(Icons.Rounded.RotateRight, "Nach rechts drehen") }
                        IconButton(onClick = { st.flip = !st.flip; resetCrop(st) }) { Icon(Icons.Rounded.Flip, "Spiegeln") }
                        TextButton(onClick = { resetCrop(st); st.aspect = 0; st.straight = 0f }) { Text("Zurücksetzen") }
                    }
                    // „Gerade richten“ (picked feature 10A): -45° … +45°, the corners are cut off automatically
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Gerade richten", Modifier.width(112.dp), style = MaterialTheme.typography.bodyMedium)
                        Slider(st.straight, { st.straight = (Math.round(it * 2f) / 2f) }, Modifier.weight(1f), valueRange = -45f..45f)
                        Text(String.format(java.util.Locale.GERMANY, "%.1f°", st.straight), Modifier.width(52.dp).clickable { st.straight = 0f },
                            textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall)
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ASPECTS.forEachIndexed { i, (label, a) ->
                            FilterChip(st.aspect == i, { st.aspect = i; shown?.let { applyAspect(st, a, it.width.toFloat() / it.height) } }, { Text(label) })
                        }
                    }
                }
                1 -> Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LookChip("Automatisch", st.auto, Icons.Rounded.AutoFixHigh, null, shown, null) { st.auto = !st.auto }
                    PhotoLooks.presets.forEachIndexed { i, (name, p) ->
                        LookChip(name, st.preset == i, null, PhotoLooks.matrix(p[0], p[1], p[2], p[3], p[4]), shown, autoM.takeIf { st.auto }) { st.preset = i }
                    }
                }
                2 -> Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    AdjustRow("Helligkeit", st.bri) { st.bri = it }
                    AdjustRow("Kontrast", st.con) { st.con = it }
                    AdjustRow("Farbe", st.sat) { st.sat = it }
                    AdjustRow("Wärme", st.warm) { st.warm = it }
                }
            }
            com.multiapp.ui.FitTabs(listOf("Zuschneiden", "Filter", "Anpassen", "Markieren"), tab, icons = listOf(Icons.Rounded.Crop, Icons.Rounded.AutoAwesome, Icons.Rounded.Tune, Icons.Rounded.Draw)) { i ->
                if (i == 3 && tab == 3) Unit
                else if (i == 3) {
                    // Markieren draws on the edited picture in the drawing tool of Notizen (pen, marker, text, arrow)
                    lastTab = tab; tab = 3
                    scope.launch { markBase = withContext(Dispatchers.IO) { runCatching { render(2048) }.getOrNull() }; if (markBase == null) { tab = lastTab; toast(ctx, "Fehler beim Bearbeiten dieses Elements") } }
                } else tab = i
            }
        }
    }
    markBase?.let { b ->
        DrawPad("Markieren", emptyList(), 1f, photo = b, withText = true, onCancel = { markBase = null; tab = lastTab }) { strokes ->
            markBase = null; tab = lastTab
            if (strokes.isNotEmpty()) saveMarked(strokes)
        }
    }
    if (askDiscard) AlertDialog(
        onDismissRequest = { askDiscard = false },
        title = { Text("Änderungen verwerfen?") },
        text = { Text("Die Änderungen werden nicht gespeichert.") },
        confirmButton = { TextButton(onClick = { askDiscard = false; onClose(null) }) { Text("Verwerfen") } },
        dismissButton = { TextButton(onClick = { askDiscard = false }) { Text("Weiter bearbeiten") } },
    )
}

private fun resetCrop(st: EditState) { st.l = 0f; st.t = 0f; st.r = 1f; st.b = 1f }

/** Biggest centred crop with sides [a] (width / height; 0 free, -1 like the original). */
private fun applyAspect(st: EditState, a: Float, ratio: Float) {
    resetCrop(st)
    if (a <= 0f) return
    val want = a
    // in 0..1 units: width fraction / height fraction = want / ratio
    val k = want / ratio
    if (k < 1f) { st.l = (1f - k) / 2f; st.r = st.l + k } else { val hk = 1f / k; st.t = (1f - hk) / 2f; st.b = st.t + hk }
}

/** Dark outside the crop, a frame with corner handles; drag a corner or the inside. */
@Composable
private fun CropOverlay(st: EditState, ratio: Float) {
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wPx = with(density) { maxWidth.toPx() }; val hPx = with(density) { maxHeight.toPx() }
        val grab = with(density) { 36.dp.toPx() }
        val min = .08f
        var handle by remember { mutableIntStateOf(-1) }
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize().pointerInput(wPx, hPx) {
            detectDragGestures(onDragStart = { p ->
                val x = p.x; val y = p.y
                val corners = listOf(st.l to st.t, st.r to st.t, st.l to st.b, st.r to st.b)
                handle = corners.indexOfFirst { (cx, cy) -> abs(cx * wPx - x) < grab && abs(cy * hPx - y) < grab }
                if (handle < 0 && x / wPx in st.l..st.r && y / hPx in st.t..st.b) handle = 4
            }, onDragEnd = { handle = -1 }) { ch, d ->
                ch.consume()
                val dx = d.x / wPx; val dy = d.y / hPx
                val fixed = ASPECTS[st.aspect].second.let { if (it < 0f) -1f else it }
                when (handle) {
                    4 -> {
                        val mx = dx.coerceIn(-st.l, 1f - st.r); val my = dy.coerceIn(-st.t, 1f - st.b)
                        st.l += mx; st.r += mx; st.t += my; st.b += my
                    }
                    0 -> { st.l = (st.l + dx).coerceIn(0f, st.r - min); st.t = (st.t + dy).coerceIn(0f, st.b - min) }
                    1 -> { st.r = (st.r + dx).coerceIn(st.l + min, 1f); st.t = (st.t + dy).coerceIn(0f, st.b - min) }
                    2 -> { st.l = (st.l + dx).coerceIn(0f, st.r - min); st.b = (st.b + dy).coerceIn(st.t + min, 1f) }
                    3 -> { st.r = (st.r + dx).coerceIn(st.l + min, 1f); st.b = (st.b + dy).coerceIn(st.t + min, 1f) }
                }
                // Fixed sides: the height follows the width
                if (fixed != 0f && handle in 0..3) {
                    val k = if (fixed < 0f) 1f else fixed / ratio
                    val hWant = (st.r - st.l) / k
                    if (handle <= 1) st.t = (st.b - hWant).coerceAtLeast(0f) else st.b = (st.t + hWant).coerceAtMost(1f)
                    val hNow = st.b - st.t
                    if (abs(hNow - hWant) > .001f) { if (handle % 2 == 0) st.l = st.r - hNow * k else st.r = st.l + hNow * k }
                }
            }
        }) {
            val l = st.l * size.width; val t = st.t * size.height; val r = st.r * size.width; val b = st.b * size.height
            val dim = Color.Black.copy(alpha = .55f)
            drawRect(dim, Offset.Zero, androidx.compose.ui.geometry.Size(size.width, t))
            drawRect(dim, Offset(0f, b), androidx.compose.ui.geometry.Size(size.width, size.height - b))
            drawRect(dim, Offset(0f, t), androidx.compose.ui.geometry.Size(l, b - t))
            drawRect(dim, Offset(r, t), androidx.compose.ui.geometry.Size(size.width - r, b - t))
            drawRect(Color.White, Offset(l, t), androidx.compose.ui.geometry.Size(r - l, b - t), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            // Rule of thirds while dragging
            if (handle >= 0) for (i in 1..2) {
                drawLine(Color.White.copy(alpha = .5f), Offset(l + (r - l) * i / 3, t), Offset(l + (r - l) * i / 3, b), 1.dp.toPx())
                drawLine(Color.White.copy(alpha = .5f), Offset(l, t + (b - t) * i / 3), Offset(r, t + (b - t) * i / 3), 1.dp.toPx())
            }
            val hl = 18.dp.toPx(); val sw = 4.dp.toPx()
            listOf(Offset(l, t) to Offset(1f, 1f), Offset(r, t) to Offset(-1f, 1f), Offset(l, b) to Offset(1f, -1f), Offset(r, b) to Offset(-1f, -1f)).forEach { (p, dir) ->
                drawLine(Color.White, p, Offset(p.x + hl * dir.x, p.y), sw)
                drawLine(Color.White, p, Offset(p.x, p.y + hl * dir.y), sw)
            }
        }
    }
}

@Composable
private fun LookChip(name: String, selected: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector?, m: android.graphics.ColorMatrix?,
                     bmp: Bitmap?, autoM: android.graphics.ColorMatrix?, onClick: () -> Unit) {
    Column(Modifier.width(72.dp).clip(rs(12)).clickable(onClick = onClick).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(rs(12)).then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, rs(12)) else Modifier)
            .background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            if (icon != null) Icon(icon, null, tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            else if (bmp != null && m != null) {
                val full = android.graphics.ColorMatrix().apply { autoM?.let { postConcat(it) }; postConcat(m) }
                Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                    colorFilter = ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(full.array)))
            }
        }
        com.multiapp.ui.FitText(name, Modifier.padding(top = 4.dp).width(72.dp), style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp))
    }
}

@Composable
private fun AdjustRow(label: String, v: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(92.dp), style = MaterialTheme.typography.bodyMedium)
        Slider(v, onChange, Modifier.weight(1f), valueRange = -1f..1f)
        Text("%+d".format((v * 100).toInt()), Modifier.width(44.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall)
    }
}

/** Cut the start and end off a video; saved as a new video next to it. */
@Composable
fun VideoTrimmer(m: Media, onClose: (saved: Boolean) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val dur = m.duration.coerceAtLeast(1L).toFloat()
    var range by remember { mutableStateOf(0f..dur) }
    var view by remember { mutableStateOf<VideoView?>(null) }
    var playing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    BackHandler { if (!busy) onClose(false) }
    LaunchedEffect(playing) {
        while (playing) {
            val p = view?.currentPosition ?: 0
            if (p >= range.endInclusive) { view?.pause(); playing = false }
            delay(100)
        }
    }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (!busy) onClose(false) }) { Icon(Icons.Rounded.Close, "Schneiden des Videos abbrechen", tint = Color.White) }
            Text("Video schneiden", color = Color.White, fontSize = 18.sp, modifier = Modifier.weight(1f))
            Button(enabled = !busy && (range.start > 0f || range.endInclusive < dur), onClick = {
                busy = true
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { Gallery.trimVideo(ctx, m, range.start.toLong(), range.endInclusive.toLong()) }
                    busy = false
                    toast(ctx, if (ok) "Fertig! Als neues Video gespeichert" else "Video konnte nicht geschnitten werden.")
                    if (ok) onClose(true)
                }
            }, modifier = Modifier.padding(end = 8.dp)) { Text("Kopie speichern") }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            AndroidView({ c -> VideoView(c).apply { setVideoURI(m.uri); seekTo(1); view = this } },
                Modifier.fillMaxSize())
            if (busy) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Color.White)
                Spacer(Modifier.height(8.dp))
                Text("Video wird geschnitten…", color = Color.White)
            }
        }
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)).navigationBarsPadding().padding(16.dp)) {
            RangeSlider(range, { r ->
                val moved = if (r.start != range.start) r.start else r.endInclusive
                range = r; view?.pause(); playing = false; view?.seekTo(moved.toInt())
            }, valueRange = 0f..dur)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Gallery.duration(range.start.toLong()), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = {
                    if (playing) { view?.pause(); playing = false } else { view?.seekTo(range.start.toInt()); view?.start(); playing = true }
                }) { Text(if (playing) "Anhalten" else "Abschnitt abspielen") }
                Spacer(Modifier.weight(1f))
                Text(Gallery.duration(range.endInclusive.toLong()) + " · Länge " + Gallery.duration((range.endInclusive - range.start).toLong()),
                    style = MaterialTheme.typography.bodySmall)
            }
            Text("Geschnitten wird ohne neu zu rechnen, daher beginnt das Video am Schlüsselbild kurz vor dem Anfang.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
