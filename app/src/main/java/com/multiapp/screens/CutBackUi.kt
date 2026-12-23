package com.multiapp.screens

import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.multiapp.data.ImageOps
import com.multiapp.data.ToolFiles
import com.multiapp.data.cut.Back
import com.multiapp.data.cut.Comp
import com.multiapp.data.cut.CutBitmaps
import com.multiapp.data.cut.CutPrefs
import com.multiapp.data.cut.Cutter
import com.multiapp.data.cut.Layer
import com.multiapp.data.cut.MaskOps
import com.multiapp.data.cut.Sessions
import com.multiapp.ui.Act
import com.multiapp.ui.DialogButtons
import com.multiapp.ui.DragRows
import com.multiapp.ui.DragScrollColumn
import com.multiapp.ui.FitSegments
import com.multiapp.ui.FitText
import com.multiapp.ui.rememberFitGroup
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

/** New background and several cut-outs in one picture (pick 9C). */
@Composable
internal fun BackPage(j: CutStudio.Job, comp: Comp) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var on by remember(comp) { mutableIntStateOf(comp.layers.lastIndex) }
    var tab by remember { mutableIntStateOf(0) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    var save by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf(false) }
    var changes by remember { mutableIntStateOf(0) }
    val back = { if (changes > 0 && !j.saved) ask = true else j.step = CutStudio.Step.EDGES }
    BackHandler { back() }
    LaunchedEffect(changes) { delay(1200); withContext(Dispatchers.IO) { comp.save() } }
    val l = comp.layers.getOrNull(on)

    suspend fun decode(u: android.net.Uri, max: Int) = withContext(Dispatchers.IO) { runCatching { ToolFiles.copyIn(ctx, u, "bild").let { f -> ImageOps.decode(f, max) to f.name.substringBeforeLast('.') } }.getOrNull() }
    val pickBack = rememberMediaPicker(Pickers.Kind.IMAGES, 1) { u -> scope.launch {
        val b = decode(u[0], 2600)
        if (b == null) toast(ctx, "Das Bild konnte nicht gelesen werden") else { comp.photo = b.first; comp.back = Back.PHOTO; changes++ }
    } }
    val pickMore = rememberMediaPicker(Pickers.Kind.IMAGES, 1) { u ->
        j.busy = "Motiv wird gesucht …"
        scope.launch {
            val r = decode(u[0], 1600)?.let { (b, n) -> withContext(Dispatchers.Default) { runCatching {
                // an already cut-out picture stays as it is
                (if (CutBitmaps.alpha(b) != null) b else { val m = Cutter.subject(ctx, b, CutPrefs.fine && com.multiapp.data.cut.FineModel.ready(ctx)); if (m.share() < .004f) b else CutBitmaps.cut(b, MaskOps.edges(m, 12, 0)) }) to n
            }.getOrNull() } }
            j.busy = null
            if (r == null) toast(ctx, "Das Bild konnte nicht gelesen werden") else { withContext(Dispatchers.IO) { comp.add(r.first, r.second, whole = false) }; on = comp.layers.lastIndex; changes++ }
        }
    }

    Column(Modifier.fillMaxSize()) {
        CutBar("Hintergrund", { back() }, "Speichern", enabled = comp.layers.any { it.visible }, onNext = { save = true })
        Box(Modifier.weight(1f).fillMaxWidth().padding(8.dp).onSizeChanged { box = it }) {
            val w = if (box.width == 0) 1f else min(box.width.toFloat(), box.height * comp.ratio); val h = w / comp.ratio
            val x0 = (box.width - w) / 2; val y0 = (box.height - h) / 2
            Canvas(Modifier.fillMaxSize().clipToBounds().pointerInput(comp, box) {
                awaitEachGesture {
                    val d = awaitFirstDown(); d.consume()
                    val ww = min(size.width.toFloat(), size.height * comp.ratio); val hh = ww / comp.ratio
                    val px = (d.position.x - (size.width - ww) / 2) / ww; val py = (d.position.y - (size.height - hh) / 2) / hh
                    comp.at(px, py).let { if (it >= 0) on = it }
                    var any = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.none { it.pressed }) break
                        val t = comp.layers.getOrNull(on) ?: continue
                        val pan = ev.calculatePan(); val z = ev.calculateZoom(); val r = ev.calculateRotation()
                        t.cx = (t.cx + pan.x / ww).coerceIn(-.3f, 1.3f); t.cy = (t.cy + pan.y / hh).coerceIn(-.3f, 1.3f)
                        t.scale = (t.scale * z).coerceIn(.04f, 6f); t.turn += r
                        if (pan.x != 0f || pan.y != 0f || z != 1f || r != 0f) any = true
                        ev.changes.forEach { it.consume() }
                    }
                    if (any) changes++
                }
            }) {
                if (box.width == 0) return@Canvas
                drawIntoCanvas { cc ->
                    val c = cc.nativeCanvas
                    c.save(); c.translate(x0, y0)
                    if (comp.back == Back.NONE) CutPaint.ground(c, RectF(0f, 0f, w, h), Under.DARK, 0, 9.dp.toPx())
                    comp.draw(c, w, h)
                    // a dashed frame round the chosen one, when there are several
                    if (l != null && l.visible && comp.layers.size > 1) {
                        val m = comp.matrix(l, w, h)
                        val q = floatArrayOf(0f, 0f, l.bmp.width.toFloat(), 0f, l.bmp.width.toFloat(), l.bmp.height.toFloat(), 0f, l.bmp.height.toFloat()); m.mapPoints(q)
                        val p = android.graphics.Path().apply { moveTo(q[0], q[1]); lineTo(q[2], q[3]); lineTo(q[4], q[5]); lineTo(q[6], q[7]); close() }
                        c.drawPath(p, android.graphics.Paint(1).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = 2.dp.toPx(); color = -1; setShadowLayer(3f, 0f, 0f, 0xFF000000.toInt())
                            pathEffect = android.graphics.DashPathEffect(floatArrayOf(16f, 10f), 0f) })
                    }
                    c.restore()
                }
            }
        }
        FitSegments(listOf("Hintergrund", "Ebenen"), tab, Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { tab = it }
        if (tab == 0) {
            BackRow(comp) { i ->
                when (i) {
                    0 -> comp.back = Back.NONE
                    1 -> { comp.back = Back.COLOR; comp.color = -1 }
                    2 -> { comp.back = Back.COLOR; if (comp.color == -1) comp.color = 0xFFF2B63C.toInt() }
                    3 -> comp.back = Back.GRAD
                    4 -> comp.back = Back.BLUR
                    else -> if (comp.photo == null || comp.back == Back.PHOTO) pickBack() else comp.back = Back.PHOTO
                }
                changes++
            }
            when {
                comp.back == Back.COLOR && comp.color != -1 -> ColorDots(listOf(0xFFF2B63C, 0xFFE8543F, 0xFFE58FB1, 0xFF8E6BD8, 0xFF3F7DD8, 0xFF35A67A, 0xFF17181D).map { it.toInt() }, comp.color) { comp.color = it; changes++ }
                comp.back == Back.GRAD -> Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween) {
                    Comp.GRADS.forEachIndexed { i, g -> Box(Modifier.size(40.dp).clip(rs(12)).background(Brush.verticalGradient(listOf(Color(g.first), Color(g.second))))
                        .border(if (i == comp.grad) 3.dp else 1.dp, if (i == comp.grad) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, rs(12))
                        .selectable(i == comp.grad, role = Role.RadioButton) { comp.grad = i; changes++ }) }
                }
                comp.back == Back.BLUR -> SlideRow("Unschärfe", comp.blur.toFloat(), 5f..100f, "${comp.blur}", onDone = { changes++ }) { comp.blur = (it / 5).roundToInt() * 5 }
            }
        } else {
            // the topmost thing stands on top of the list
            val shown = comp.layers.reversed()
            DragScrollColumn(Modifier.fillMaxWidth().heightIn(max = 190.dp)) {
                DragRows(shown, { a, b -> val n = comp.layers.lastIndex; val t = comp.layers.removeAt(n - a); comp.layers.add(n - b, t); on = n - b; changes++ }) { i, t, handle ->
                    val at = comp.layers.lastIndex - i
                    Row(Modifier.fillMaxWidth().background(if (comp.layers.getOrNull(on) === t) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .5f) else Color.Transparent, rs(10)).clickable { on = at }
                        .padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(remember(t) { CutBitmaps.scaled(t.bmp, 120).asImageBitmap() }, null, Modifier.padding(vertical = 3.dp).size(40.dp).clip(rs(9)).background(Color(0xFF33333B)).padding(3.dp), contentScale = ContentScale.Fit)
                        Text(t.name, Modifier.weight(1f).padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = { t.visible = !t.visible; changes++ }) { Icon(if (t.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, if (t.visible) "Ausblenden" else "Einblenden") }
                        if (comp.layers.size > 1) IconButton(onClick = { comp.remove(t); on = comp.layers.lastIndex; changes++ }) { Icon(Icons.Rounded.Delete, "Entfernen") }
                        handle()
                    }
                }
            }
            androidx.compose.material3.TextButton(onClick = { pickMore() }, modifier = Modifier.padding(horizontal = 8.dp)) { Icon(AddPicIcon, null, Modifier.padding(end = 8.dp)); Text("Bild dazu") }
        }
        if (l != null) SwitchLine("Schatten", l.shadow) { l.shadow = it; changes++ }
        Hint("Mit einem Finger schieben, mit zwei Fingern größer, kleiner und drehen")
    }
    if (save) SaveSheet(j.name + "_neu", clear = comp.back == Back.NONE, make = { m -> comp.render(comp.naturalSide().let { if (m in 1 until it) m else it }) },
        onSticker = { b -> save = false; j.draft = StickerDraft(b, null, name = j.name); j.step = CutStudio.Step.STICKER },
        onSaved = { j.saved = true; scope.launch(Dispatchers.IO) { comp.save() } }, onDone = { save = false; Sessions.version++; CutStudio.close() }) { save = false }
    if (ask) AlertDialog(onDismissRequest = { ask = false }, title = { Text("Zurück zu den Kanten?") }, text = { Text("Hintergrund und Ebenen werden dabei verworfen.") },
        confirmButton = { DialogButtons(Act("Verwerfen") { ask = false; Comp.clear(comp.dir); j.comp = null; j.step = CutStudio.Step.EDGES },
            Act("Später") { ask = false; scope.launch { withContext(Dispatchers.IO) { comp.save() }; Sessions.version++; CutStudio.close() } }, Act("Weiter bearbeiten") { ask = false }) })
}

@Composable
private fun BackRow(comp: Comp, onPick: (Int) -> Unit) {
    val fit = rememberFitGroup(); val cs = MaterialTheme.colorScheme
    val now = when (comp.back) { Back.NONE -> 0; Back.COLOR -> if (comp.color == -1) 1 else 2; Back.GRAD -> 3; Back.BLUR -> 4; Back.PHOTO -> 5 }
    val blurred = remember(comp.own) { comp.own?.let { Comp.blurOf(CutBitmaps.scaled(it, 200), 60).asImageBitmap() } }
    val photo = remember(comp.photo) { comp.photo?.let { CutBitmaps.scaled(it, 160).asImageBitmap() } }
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)) {
        listOf("Ohne", "Weiß", "Farbe", "Verlauf", "Unscharf", "Foto").forEachIndexed { i, n ->
            Column(Modifier.weight(1f).clip(rs(12)).selectable(i == now, role = Role.RadioButton) { onPick(i) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(46.dp).clip(rs(13)).border(if (i == now) 3.dp else 1.dp, if (i == now) cs.primary else cs.outline, rs(13)), contentAlignment = Alignment.Center) {
                    when (i) {
                        0 -> Canvas(Modifier.fillMaxSize()) { drawIntoCanvas { CutPaint.ground(it.nativeCanvas, RectF(0f, 0f, size.width, size.height), Under.LIGHT, 0, 7.dp.toPx()) } }
                        1 -> Box(Modifier.fillMaxSize().background(Color.White))
                        2 -> Box(Modifier.fillMaxSize().background(Color(if (comp.color == -1) 0xFFF2B63C.toInt() else comp.color)))
                        3 -> Comp.GRADS[comp.grad].let { g -> Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(g.first), Color(g.second))))) }
                        4 -> if (blurred != null) Image(blurred, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else -> if (photo != null) Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon(Icons.Rounded.Image, null, tint = cs.onSurfaceVariant)
                    }
                }
                FitText(n, Modifier.fillMaxWidth().padding(top = 3.dp), style = MaterialTheme.typography.labelSmall.copy(textAlign = TextAlign.Center), color = if (i == now) cs.primary else cs.onSurfaceVariant, group = fit)
            }
        }
    }
}
