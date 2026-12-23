package com.multiapp.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Circle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Create
import androidx.compose.material.icons.rounded.LineWeight
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.multiapp.data.DrawData
import com.multiapp.data.DrawData.Stroke
import com.multiapp.data.DrawData.Tool
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.rs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Drawing (features 9A „Zeichnung“ note, 9B „Foto markieren“): pen, marker, eraser (removes whole strokes),
 * circle, arrow and own stickers (pick 19B: one finger moves, two resize), 8 colours, three line widths, undo and redo. [photo] = draw on this picture (9B),
 * else on white paper with the height [ratio] × width.
 */
@Composable
fun DrawPad(
    title: String,
    start: List<Stroke>,
    ratio: Float,
    photo: Bitmap? = null,
    /** offer the „Text“ tool (photo editor „Markieren“, picked feature 10A) */
    withText: Boolean = false,
    onCancel: () -> Unit,
    onSave: (List<Stroke>) -> Unit,
) {
    val strokes = remember { mutableStateListOf<Stroke>().apply { addAll(start) } }
    val undo = remember { mutableStateListOf<List<Stroke>>() }
    val redo = remember { mutableStateListOf<List<Stroke>>() }
    var tool by remember { mutableStateOf(if (photo != null) Tool.CIRCLE else Tool.PEN) }
    var color by remember { mutableStateOf(if (photo != null) DrawData.Colors[3] else DrawData.Colors[0]) }
    var widthStep by remember { mutableStateOf(1) }
    var live by remember { mutableStateOf<Stroke?>(null) }
    var askDiscard by remember { mutableStateOf(false) }
    // Text tool: where the tap was (relative to the width), until the words are typed
    var textAt by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var pickSticker by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope(); val ctx = androidx.compose.ui.platform.LocalContext.current
    val changed = undo.isNotEmpty()
    fun back() { if (changed) askDiscard = true else onCancel() }
    fun snapshot() { undo.add(strokes.toList()); if (undo.size > 60) undo.removeAt(0); redo.clear() }
    fun lineWidth(t: Tool): Float {
        val base = when (widthStep) { 0 -> .004f; 1 -> .008f; else -> .016f }
        return if (t == Tool.MARKER) base * 4f else base
    }

    Dialog(onDismissRequest = { back() }, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Surface(Modifier.fillMaxSize(), color = if (photo != null) Color.Black else com.multiapp.ui.overPage(MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                // top: close, title, undo, redo, done
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    val fg = if (photo != null) Color.White else MaterialTheme.colorScheme.onSurface
                    IconButton(onClick = { back() }) { Icon(Icons.Rounded.Close, "Schließen", tint = fg) }
                    com.multiapp.ui.FitText(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = fg, textAlign = androidx.compose.ui.text.style.TextAlign.Start)
                    IconButton(onClick = { redo.add(strokes.toList()); val p = undo.removeAt(undo.lastIndex); strokes.clear(); strokes.addAll(p) }, enabled = undo.isNotEmpty()) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, "Rückgängig", tint = fg.copy(alpha = if (undo.isNotEmpty()) 1f else .35f))
                    }
                    IconButton(onClick = { undo.add(strokes.toList()); val p = redo.removeAt(redo.lastIndex); strokes.clear(); strokes.addAll(p) }, enabled = redo.isNotEmpty()) {
                        Icon(Icons.AutoMirrored.Rounded.Redo, "Wiederholen", tint = fg.copy(alpha = if (redo.isNotEmpty()) 1f else .35f))
                    }
                    IconButton(onClick = { onSave(strokes.toList()) }) { Icon(Icons.Rounded.Check, "Fertig", tint = MaterialTheme.colorScheme.primary) }
                }
                // the drawing area, as big as fits
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                    val r = if (photo != null) photo.height.toFloat() / photo.width.coerceAtLeast(1) else ratio
                    val density = LocalDensity.current
                    val availW = with(density) { maxWidth.toPx() }
                    val availH = with(density) { maxHeight.toPx() }
                    val w = minOf(availW, availH / r)
                    val boxW = with(density) { w.toDp() }
                    val boxH = with(density) { (w * r).toDp() }
                    Box(Modifier.size(boxW, boxH).clip(rs(6)).background(Color.White)) {
                        photo?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
                        Canvas(Modifier.fillMaxSize().pointerInput(tool, color, widthStep) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                val sw = size.width.toFloat().coerceAtLeast(1f)
                                val pts = ArrayList<Float>()
                                pts += down.position.x / sw; pts += down.position.y / sw
                                if (tool == Tool.TEXT) {
                                    down.consume()
                                    textAt = pts[0] to pts[1]
                                    return@awaitEachGesture
                                }
                                if (tool == Tool.STICKER) {
                                    down.consume()
                                    val i = DrawData.stickerAt(strokes, pts[0], pts[1])
                                    if (i < 0) return@awaitEachGesture
                                    var kept = false; var gap = 0f; var side = strokes[i].w
                                    var dx = strokes[i].pts[0] - pts[0]; var dy = strokes[i].pts[1] - pts[1]
                                    while (true) {
                                        val ps = awaitPointerEvent().changes.filter { it.pressed }
                                        if (ps.isEmpty()) break
                                        ps.forEach { it.consume() }
                                        val mx = ps.map { it.position.x }.average().toFloat() / sw; val my = ps.map { it.position.y }.average().toFloat() / sw
                                        val g = if (ps.size > 1) (ps[0].position - ps[1].position).getDistance() / sw else 0f
                                        // a finger more or less: go on from here without a jump
                                        if ((g > 0f) != (gap > 0f)) { gap = g; side = strokes[i].w; dx = strokes[i].pts[0] - mx; dy = strokes[i].pts[1] - my; continue }
                                        if (!kept) { snapshot(); kept = true }
                                        val w = if (gap > 0f) (side * g / gap).coerceIn(.06f, 1.2f) else strokes[i].w
                                        strokes[i] = strokes[i].copy(w = w, pts = floatArrayOf(mx + dx, my + dy))
                                    }
                                    return@awaitEachGesture
                                }
                                snapshot()
                                if (tool == Tool.ERASER) {
                                    val left = DrawData.erase(strokes, pts[0], pts[1])
                                    if (left.size != strokes.size) { strokes.clear(); strokes.addAll(left) }
                                } else live = Stroke(tool, color, lineWidth(tool), pts.toFloatArray())
                                down.consume()
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!c.pressed) break
                                    val x = c.position.x / sw; val y = c.position.y / sw
                                    if (tool == Tool.ERASER) {
                                        val left = DrawData.erase(strokes, x, y)
                                        if (left.size != strokes.size) { strokes.clear(); strokes.addAll(left) }
                                    } else {
                                        if (tool == Tool.CIRCLE || tool == Tool.ARROW) { if (pts.size > 2) { pts.removeAt(pts.lastIndex); pts.removeAt(pts.lastIndex) } }
                                        pts += x; pts += y
                                        live = Stroke(tool, color, lineWidth(tool), pts.toFloatArray())
                                    }
                                    c.consume()
                                }
                                live?.let { strokes.add(it) }
                                live = null
                                // nothing happened (an eraser tap on nothing): no undo step
                                if (undo.isNotEmpty() && undo.last() == strokes.toList()) undo.removeAt(undo.lastIndex)
                            }
                        }) {
                            drawIntoCanvas { c -> DrawData.paint(c.nativeCanvas, strokes + listOfNotNull(live), size.width) }
                        }
                    }
                }
                // tools
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = rs(24), modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            @Composable fun androidx.compose.foundation.layout.RowScope.T(t: Tool, icon: ImageVector) {
                                val on = tool == t
                                Column(Modifier.weight(1f).clip(rs(12)).clickable { if (t == Tool.STICKER) pickSticker = true; tool = t }.padding(horizontal = 2.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(icon, null, tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                    com.multiapp.ui.FitText(t.label, style = MaterialTheme.typography.labelSmall, color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            T(Tool.PEN, Icons.Rounded.Create)
                            T(Tool.MARKER, Icons.Rounded.BorderColor)
                            T(Tool.CIRCLE, Icons.Rounded.Circle)
                            T(Tool.ARROW, Icons.AutoMirrored.Rounded.ArrowForward)
                            if (withText) T(Tool.TEXT, Icons.Rounded.TextFields)
                            T(Tool.STICKER, StickerIcon)
                            T(Tool.ERASER, Icons.Rounded.AutoFixNormal)
                            Column(Modifier.weight(1f).clip(rs(12)).clickable { widthStep = (widthStep + 1) % 3 }.padding(horizontal = 2.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.LineWeight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                com.multiapp.ui.FitText(listOf("Dünn", "Mittel", "Dick")[widthStep], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        // 8 colours, evenly spread over the width
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            DrawData.Colors.forEach { c ->
                                val on = c == color
                                Box(Modifier.size(30.dp).clip(CircleShape).background(Color(c))
                                    .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                                    .clickable { color = c; if (tool == Tool.ERASER || tool == Tool.STICKER) tool = Tool.PEN })
                            }
                        }
                    }
                }
            }
        }
    }
    textAt?.let { (tx, ty) ->
        var words by remember { mutableStateOf("") }
        androidx.compose.material3.AlertDialog(onDismissRequest = { textAt = null },
            title = { Text("Text") },
            text = { androidx.compose.material3.OutlinedTextField(words, { words = it }, placeholder = { Text("z. B. Hier!") }) },
            confirmButton = { androidx.compose.material3.TextButton(enabled = words.isNotBlank(), onClick = {
                snapshot()
                // letters: thin 4 %, medium 6 %, thick 9 % of the width
                strokes.add(Stroke(Tool.TEXT, color, listOf(.04f, .06f, .09f)[widthStep], floatArrayOf(tx, ty), words.trim()))
                textAt = null
            }) { Text("Einfügen") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { textAt = null }) { Text("Abbrechen") } })
    }
    if (pickSticker) StickerPick({ pickSticker = false }, canMake = false) { s ->
        scope.launch {
            val t = withContext(Dispatchers.IO) { DrawData.packSticker(com.multiapp.data.cut.Stickers.file(ctx, s)) }
            if (t == null) com.multiapp.ui.toast(ctx, "Der Sticker konnte nicht gelesen werden") else {
                snapshot(); tool = Tool.STICKER
                val high = if (photo != null) photo.height.toFloat() / photo.width.coerceAtLeast(1) else ratio
                strokes.add(Stroke(Tool.STICKER, 0, .34f, floatArrayOf(.5f, high / 2), t))
            }
        }
    }
    if (askDiscard) ConfirmDialog("Änderungen verwerfen?", "Was du gezeichnet hast, wird nicht gespeichert.", "Verwerfen", { askDiscard = false }) {
        askDiscard = false; onCancel()
    }
}

/** Saves the picture of a drawing next to the note photos; its path, or null. Not on the main thread. */
fun saveDrawingPicture(ctx: android.content.Context, d: DrawData.Drawing): String? = runCatching {
    val b = DrawData.render(d, 1200)
    val f = java.io.File(com.multiapp.data.NotePhotos.dir(ctx), "drawing_${System.currentTimeMillis()}_${(1000..9999).random()}.jpg")
    f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    b.recycle()
    f.absolutePath
}.getOrNull()

/** A note photo with the marks drawn on it (9B), as a new photo file; its path, or null. Not on the main thread. */
fun saveMarkedPhoto(ctx: android.content.Context, photo: Bitmap, strokes: List<Stroke>): String? = runCatching {
    val b = DrawData.onPhoto(photo, strokes)
    val tmp = java.io.File(java.io.File(ctx.cacheDir, "picked").apply { mkdirs() }, "marked_${System.currentTimeMillis()}.jpg")
    tmp.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    b.recycle()
    com.multiapp.data.NotePhotos.importFile(ctx, tmp)
}.getOrNull()
