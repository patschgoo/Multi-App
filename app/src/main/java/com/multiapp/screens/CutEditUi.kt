package com.multiapp.screens

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.multiapp.data.cut.Comp
import com.multiapp.data.cut.CutBitmaps
import com.multiapp.data.cut.CutDoc
import com.multiapp.data.cut.CutPrefs
import com.multiapp.data.cut.Cutter
import com.multiapp.data.cut.ExtraModel
import com.multiapp.data.cut.FineModel
import com.multiapp.data.cut.TapModel
import com.multiapp.data.cut.Mask
import com.multiapp.data.cut.MaskOps
import com.multiapp.data.cut.Sessions
import com.multiapp.ui.Act
import com.multiapp.ui.Choice
import com.multiapp.ui.ChoiceSheet
import com.multiapp.ui.DialogButtons
import com.multiapp.ui.FitSegments
import com.multiapp.ui.FitText
import com.multiapp.ui.rememberFitGroup
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class CutMode(val label: String) { AUTO("Auto"), COLOR("Farbe"), MAGIC("Zauber"), ERASE("Radieren"), RESTORE("Ergänzen"), LASSO("Lasso"), FORM("Form") }
private fun CutMode.icon() = when (this) {
    CutMode.AUTO -> Icons.Rounded.AutoAwesome
    CutMode.COLOR -> Icons.Rounded.Colorize
    CutMode.MAGIC -> Icons.Rounded.AutoFixHigh
    CutMode.ERASE -> Icons.Rounded.AutoFixNormal
    CutMode.RESTORE -> Icons.Rounded.Brush
    CutMode.LASSO -> Icons.Rounded.Gesture
    CutMode.FORM -> Icons.Rounded.Category
}

/** What a [CutDoc] does with the things found by Auto, a tap or a frame (pick 6B+C). */
internal object CutThings {
    private fun thumb(doc: CutDoc, m: Mask): Bitmap {
        val s = CutBitmaps.scaled(doc.src, 420)
        return CutBitmaps.scaled(CutBitmaps.trim(CutBitmaps.cut(s, MaskOps.resize(m, s.width, s.height))), 140)
    }
    /** Background thread. */
    fun of(doc: CutDoc, m: Mask) = CutDoc.Thing(m.pack(), thumb(doc, m), true)

    /** [m] is the new thing [t]; the first one replaces the whole picture. Main thread. */
    fun add(doc: CutDoc, t: CutDoc.Thing, m: Mask, alone: Boolean) {
        doc.remember()
        if (alone || doc.things.isEmpty()) { m.a.copyInto(doc.mask.a); doc.things = listOf(t) }
        else { MaskOps.add(doc.mask, m); doc.things = doc.things + t }
        doc.changed = true; doc.show()
    }

    fun toggle(doc: CutDoc, i: Int) {
        doc.remember()
        val t = doc.things[i]; val m = Mask.unpack(doc.w, doc.h, t.z)
        doc.things = doc.things.mapIndexed { k, o -> if (k == i) CutDoc.Thing(o.z, o.thumb, !o.on) else o }
        if (t.on) { MaskOps.sub(doc.mask, m); doc.things.filter { it.on }.forEach { MaskOps.add(doc.mask, Mask.unpack(doc.w, doc.h, it.z)) } }
        else MaskOps.add(doc.mask, m)
        doc.changed = true; doc.show()
    }

    /** The thing at a point, or -1. */
    fun at(doc: CutDoc, x: Int, y: Int): Int = doc.things.indexOfLast { Mask.unpack(doc.w, doc.h, it.z)[x, y] > 127 }
}

/** The page with the seven tools (picks 3B, 4B, 5B, 6B+C, 8B). */
@Composable
internal fun CutPage(j: CutStudio.Job, doc: CutDoc) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val dens = LocalDensity.current
    val view = remember(doc) { BoardView() }
    var mode by remember(doc) { mutableStateOf<CutMode?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf(false) }
    var showUnder by remember { mutableStateOf(false) }
    var underColor by remember { mutableIntStateOf(0) }
    var fineThere by remember { mutableStateOf(FineModel.ready(ctx)) }
    var tapThere by remember { mutableStateOf(TapModel.ready(ctx)) }
    // switched off just now: the loaded file may go
    var spare by remember { mutableStateOf<ExtraModel?>(null) }
    // begun strokes, lines and frames
    val line = remember { mutableStateListOf<Offset>() }
    var outside by remember { mutableStateOf(true) }
    var form by remember { mutableStateOf(MaskOps.Form.KREIS) }
    var formAt by remember(doc) { mutableStateOf(Offset(doc.w / 2f, doc.h / 2f)) }
    var formR by remember(doc) { mutableFloatStateOf(min(doc.w, doc.h) * .42f) }
    var start by remember { mutableStateOf(Offset.Zero) }
    var last by remember { mutableStateOf(Offset.Zero) }
    val magic = remember { arrayOf(MaskOps.Magic()) }
    // the last tap of „Farbe“, so the slider can change it afterwards
    var tapped by remember(doc) { mutableStateOf<Pair<Offset, Int>?>(null) }
    var changes by remember(doc) { mutableIntStateOf(0) }

    val leave = {
        when {
            j.fixing != null -> { j.fixing = null; j.doc = null; j.step = CutStudio.Step.BATCH }
            doc.changed && !j.saved -> ask = true
            j.fromPacks -> j.step = CutStudio.Step.PACKS
            else -> CutStudio.close()
        }
    }
    BackHandler { leave() }
    // kept for „Weitermachen“ a moment after every change
    LaunchedEffect(changes, doc.version) { if (doc.changed) { delay(1500); withContext(Dispatchers.IO) { doc.save() }; Sessions.version++ } }

    fun auto(fine: Boolean) {
        busy = "Motiv wird gesucht …"
        scope.launch {
            val r = withContext(Dispatchers.Default) { runCatching { Cutter.subject(ctx, doc.src, fine).let { m -> if (m.share() < .004f) null else m to CutThings.of(doc, m) } } }
            busy = null
            val f = r.getOrNull()
            if (f != null) CutThings.add(doc, f.second, f.first, alone = true)
            else toast(ctx, if (r.isFailure) "Das hat nicht geklappt. Versuch es mit einem kleineren Bild." else "Kein Motiv gefunden. Tippe auf das, was bleiben soll.")
        }
    }
    fun find(word: String, run: () -> Mask?) {
        busy = word
        scope.launch {
            val f = withContext(Dispatchers.Default) { runCatching { run()?.takeIf { it.share() > .0002f }?.let { it to CutThings.of(doc, it) } }.getOrNull() }
            busy = null
            if (f != null) CutThings.add(doc, f.second, f.first, alone = false) else toast(ctx, "Hier wurde nichts gefunden. Zieh einen Rahmen darum.")
        }
    }
    fun flood(p: Offset) {
        val x = p.x.toInt(); val y = p.y.toInt()
        if (x !in 0 until doc.w || y !in 0 until doc.h) return
        doc.remember(); MaskOps.flood(doc.px, doc.mask, x, y, CutPrefs.similar); doc.changed = true; doc.show(); tapped = p to CutPrefs.similar
    }

    val radius = with(dens) { CutPrefs.size.dp.toPx() } / 2 / view.scale(doc.w, doc.h)
    val brushing = mode == CutMode.ERASE || mode == CutMode.RESTORE || mode == CutMode.MAGIC
    val under = Under.entries[CutPrefs.under.coerceIn(Under.entries.indices)]
    val cell = with(dens) { 9.dp.toPx() }
    val ghost = under == Under.ORIGINAL || mode == CutMode.RESTORE || mode == CutMode.AUTO && doc.things.isNotEmpty()

    fun work(a: Offset, b: Offset) {
        when (mode) {
            CutMode.ERASE -> MaskOps.brush(doc.mask, a.x, a.y, b.x, b.y, radius, CutPrefs.hard / 100f, true)
            CutMode.RESTORE -> MaskOps.brush(doc.mask, a.x, a.y, b.x, b.y, radius, .7f, false)
            else -> {
                val n = max(1, ((b - a).getDistance() / (radius * .35f)).roundToInt())
                for (i in 1..n) { val p = a + (b - a) * (i / n.toFloat()); MaskOps.magic(doc.px, doc.mask, p.x, p.y, radius, magic[0]) }
            }
        }
        doc.show()
    }

    fun paint(c: android.graphics.Canvas) {
        doc.version
        val r = view.rect(doc.w, doc.h)
        CutPaint.ground(c, r, if (under == Under.ORIGINAL) Under.BLACK else under, UNDER_COLORS[underColor].toInt(), cell)
        CutPaint.cut(c, doc.src, doc.view, r, ghost)
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            CutBar("Freistellen", { leave() }, "Weiter", enabled = busy == null, onNext = {
                if (doc.mask.share() < .0005f) toast(ctx, "Es ist nichts übrig. Hol mit „Ergänzen“ etwas zurück.") else { scope.launch(Dispatchers.IO) { doc.save() }; j.step = CutStudio.Step.EDGES }
            }) {
                IconButton(onClick = { doc.undo(); tapped = null }, enabled = doc.canUndo) { Icon(Icons.Rounded.Undo, "Rückgängig") }
                IconButton(onClick = { doc.redo(); tapped = null }, enabled = doc.canRedo) { Icon(Icons.Rounded.Redo, "Wiederholen") }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Board(view, doc.w, doc.h,
                    onDown = { p ->
                        start = p; last = p
                        when {
                            brushing -> { tapped = null; doc.remember(); magic[0] = MaskOps.Magic(); work(p, p) }
                            mode == CutMode.LASSO -> { line.clear(); line += p }
                            mode == CutMode.FORM -> {}
                        }
                    },
                    onMove = { p ->
                        when {
                            brushing -> { work(last, p); last = p }
                            mode == CutMode.LASSO -> if ((p - last).getDistance() * view.scale(doc.w, doc.h) > 3f) { line += p; last = p }
                            mode == CutMode.FORM -> { formAt = Offset((formAt.x + p.x - last.x).coerceIn(0f, doc.w.toFloat()), (formAt.y + p.y - last.y).coerceIn(0f, doc.h.toFloat())); last = p }
                            else -> last = p
                        }
                    },
                    onUp = { tap ->
                        when (mode) {
                            CutMode.COLOR -> if (tap) flood(start)
                            CutMode.AUTO -> if (tap) {
                                val x = start.x.toInt(); val y = start.y.toInt()
                                if (x in 0 until doc.w && y in 0 until doc.h) {
                                    val i = CutThings.at(doc, x, y)
                                    if (i >= 0) CutThings.toggle(doc, i) else find("Wird gesucht …") { Cutter.tap(ctx, doc.src, x, y) }
                                }
                            } else {
                                val l = min(start.x, last.x).coerceIn(0f, doc.w - 1f).toInt(); val t = min(start.y, last.y).coerceIn(0f, doc.h - 1f).toInt()
                                val r = max(start.x, last.x).coerceIn(0f, doc.w.toFloat()).toInt(); val b = max(start.y, last.y).coerceIn(0f, doc.h.toFloat()).toInt()
                                if (r - l > 12 && b - t > 12) find("Wird gesucht …") { Cutter.frame(ctx, doc.src, l, t, r, b) }
                            }
                            CutMode.LASSO -> {
                                if (!tap && line.size > 7) {
                                    doc.remember()
                                    MaskOps.clip(doc.mask, MaskOps.polygon(doc.w, doc.h, FloatArray(line.size * 2) { if (it % 2 == 0) line[it / 2].x else line[it / 2].y }), outside)
                                    doc.changed = true; doc.show()
                                }
                                line.clear()
                            }
                            null -> if (tap) toast(ctx, "Wähle unten ein Werkzeug")
                            else -> if (brushing) { doc.changed = true; changes++ }
                        }
                    },
                    onCancel = { if (brushing) doc.forget(); line.clear() },
                ) {
                    drawIntoCanvas { paint(it.nativeCanvas) }
                    val s = view.scale(doc.w, doc.h); val o = Offset(view.left(doc.w, doc.h), view.top(doc.w, doc.h))
                    val dash = Stroke(2.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f)))
                    fun outline(p: Path) { drawPath(p, Color.Black.copy(alpha = .6f), style = Stroke(4.dp.toPx())); drawPath(p, Color.White, style = dash) }
                    if (mode == CutMode.AUTO && view.finger != null && (last - start).getDistance() * s > 24) outline(Path().apply {
                        addRect(androidx.compose.ui.geometry.Rect(o.x + min(start.x, last.x) * s, o.y + min(start.y, last.y) * s, o.x + max(start.x, last.x) * s, o.y + max(start.y, last.y) * s)) })
                    if (line.size > 1) outline(Path().apply { line.forEachIndexed { i, p -> if (i == 0) moveTo(o.x + p.x * s, o.y + p.y * s) else lineTo(o.x + p.x * s, o.y + p.y * s) } })
                    if (mode == CutMode.FORM) outline(Path().apply {
                        val q = MaskOps.outline(form, o.x + formAt.x * s, o.y + formAt.y * s, formR * s)
                        for (i in 0 until q.size / 2) if (i == 0) moveTo(q[0], q[1]) else lineTo(q[2 * i], q[2 * i + 1]); close() })
                    if (brushing) view.finger?.let { f ->
                        ring(Offset(o.x + f.x * s, o.y + f.y * s), radius * s)
                        if (CutPrefs.loupe) loupe(view, doc.w, doc.h, radius) { paint(it) }
                    }
                }
                Icon(Icons.Rounded.Layers, "Untergrund", Modifier.align(Alignment.BottomEnd).padding(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { showUnder = !showUnder }.padding(10.dp), tint = if (showUnder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (showUnder) UnderRow(under, UNDER_COLORS[underColor].toInt()) { u -> if (u == Under.COLOR && under == u) underColor = (underColor + 1) % UNDER_COLORS.size; CutPrefs.under = u.ordinal }
            Hint(when (mode) {
                null -> "Werkzeug wählen"
                CutMode.AUTO -> if (doc.things.isEmpty()) "Findet das Motiv selbst" else "Tippe auf alles, was bleiben soll. Noch einmal tippen nimmt es wieder weg."
                CutMode.COLOR -> "Auf eine Farbe tippen: alles Ähnliche verschwindet"
                CutMode.MAGIC -> "Grob am Rand entlang wischen, das Motiv bleibt stehen"
                CutMode.ERASE -> "Löscht genau da, wo du wischst"
                CutMode.RESTORE -> "Holt zurück, was zu viel gelöscht wurde"
                CutMode.LASSO -> "Um das Motiv herum zeichnen"
                CutMode.FORM -> "Form wählen und auf das Bild schieben"
            })
            when (mode) {
                CutMode.AUTO -> {
                    if (doc.things.isNotEmpty()) ThingRow(doc) { toast(ctx, "Tippe auf das nächste Motiv oder zieh einen Rahmen darum") }
                    FitSegments(listOf("Schnell", "Fein"), if (CutPrefs.fine) 1 else 0, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { i ->
                        val f = i == 1
                        if (f != CutPrefs.fine || doc.things.isEmpty()) { CutPrefs.fine = f; spare = if (!f && fineThere) FineModel else null; if (!f || fineThere) auto(f) }
                    }
                    if (CutPrefs.fine && !fineThere) ModelRow(FineModel, "„Fein“") { fineThere = FineModel.ready(ctx); auto(true) }
                    SwitchLine("Genauer antippen", CutPrefs.exact, "Für kleine Dinge und volle Bilder") { CutPrefs.exact = it; spare = if (!it && TapModel.ready(ctx)) TapModel else null }
                    if (CutPrefs.exact && !tapThere) ModelRow(TapModel, "„Genauer antippen“") { tapThere = TapModel.ready(ctx) }
                    spare?.let { m -> Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Die Datei liegt noch auf dem Handy (${m.mb} MB).", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        androidx.compose.material3.TextButton(onClick = { m.delete(ctx); spare = null; fineThere = FineModel.ready(ctx); tapThere = TapModel.ready(ctx) }) { Text("Löschen") }
                    } }
                }
                CutMode.COLOR -> SlideRow("Ähnlichkeit", CutPrefs.similar.toFloat(), 1f..100f, "${CutPrefs.similar}", onDone = {
                    tapped?.let { (p, was) -> if (was != CutPrefs.similar) { doc.forget(); flood(p) } }
                }) { CutPrefs.similar = it.roundToInt() }
                CutMode.MAGIC, CutMode.ERASE, CutMode.RESTORE -> {
                    SlideRow("Größe", CutPrefs.size.toFloat(), 6f..110f, "${CutPrefs.size}") { CutPrefs.size = it.roundToInt() }
                    if (mode == CutMode.ERASE) SlideRow("Härte", CutPrefs.hard.toFloat(), 0f..100f, "${CutPrefs.hard} %") { CutPrefs.hard = it.roundToInt() }
                    SwitchLine("Lupe beim Radieren", CutPrefs.loupe) { CutPrefs.loupe = it }
                }
                CutMode.LASSO -> FitSegments(listOf("Außen löschen", "Innen löschen"), if (outside) 0 else 1, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { outside = it == 0 }
                CutMode.FORM -> {
                    FormRow(form, none = false) { it?.let { f -> form = f } }
                    SlideRow("Größe", formR, min(doc.w, doc.h) * .08f..max(doc.w, doc.h) * .75f, "${(formR * 200 / max(doc.w, doc.h)).roundToInt()} %") { formR = it }
                    com.multiapp.ui.ButtonRow(listOf(Act("Ausschneiden", CutIcon) {
                        doc.remember(); MaskOps.clip(doc.mask, MaskOps.polygon(doc.w, doc.h, MaskOps.outline(form, formAt.x, formAt.y, formR)), true); doc.changed = true; doc.show()
                    }), Modifier.padding(horizontal = 16.dp))
                }
                null -> {}
            }
            ToolStrip(CutMode.entries.map { CutTool(it.label, it.icon()) }, mode?.ordinal ?: -1) { i ->
                val m = CutMode.entries[i]; val again = mode == m; mode = m; tapped = null; line.clear()
                if (m == CutMode.AUTO && (doc.things.isEmpty() || again && doc.things.none { it.on })) { if (CutPrefs.fine && !fineThere) Unit else auto(CutPrefs.fine) }
            }
        }
        busy?.let { BusyOver(it) }
    }
    if (ask) AlertDialog(onDismissRequest = { ask = false }, title = { Text("Freistellen beenden?") },
        text = { Text("Das Bild ist noch nicht gespeichert. Mit „Später“ findest du es unter „Weitermachen“ wieder.") },
        confirmButton = { DialogButtons(
            Act("Später") { ask = false; scope.launch { withContext(Dispatchers.IO) { doc.save() }; Sessions.version++; CutStudio.close() } },
            Act("Verwerfen") { ask = false; doc.dir.deleteRecursively(); Sessions.version++; CutStudio.close() },
            Act("Weiter bearbeiten") { ask = false }) })
}

/** „Behalten“ with a small picture of each thing found (pick 6B). */
@Composable
private fun ThingRow(doc: CutDoc, onAdd: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Behalten", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        Row(Modifier.weight(3f, fill = false).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            doc.things.forEachIndexed { i, t ->
                Box(Modifier.size(50.dp).clip(rs(12)).background(Color(0xFF33333B)).border(3.dp, if (t.on) cs.primary else cs.outlineVariant, rs(12))
                    .toggleable(t.on, role = Role.Checkbox) { CutThings.toggle(doc, i) }.padding(5.dp)) {
                    Image(t.thumb.asImageBitmap(), "Motiv ${i + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.Fit, alpha = if (t.on) 1f else .35f)
                }
            }
            Box(Modifier.size(50.dp).clip(rs(12)).border(1.5.dp, cs.outline, rs(12)).clickable(onClick = onAdd), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Add, "Motiv dazu", tint = cs.onSurfaceVariant)
            }
        }
    }
}

/** The six grounds to look at the cut-out on (pick 8B); they are never saved. */
@Composable
private fun UnderRow(on: Under, color: Int, onPick: (Under) -> Unit) {
    val fit = rememberFitGroup(); val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
        Under.entries.forEach { u ->
            Column(Modifier.weight(1f).clip(rs(12)).selectable(u == on, role = Role.RadioButton) { onPick(u) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.size(38.dp).clip(CircleShape).border(if (u == on) 3.dp else 1.dp, if (u == on) cs.primary else cs.outline, CircleShape)) {
                    drawIntoCanvas {
                        val r = RectF(0f, 0f, size.width, size.height)
                        CutPaint.ground(it.nativeCanvas, r, if (u == Under.ORIGINAL) Under.BLACK else u, color, 7.dp.toPx())
                    }
                    if (u == Under.ORIGINAL) drawRect(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF2C5A2C), Color(0xFF8BB07A))), alpha = .7f)
                }
                FitText(u.label, Modifier.fillMaxWidth().padding(top = 3.dp), style = MaterialTheme.typography.labelSmall.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                    color = if (u == on) cs.primary else cs.onSurfaceVariant, group = fit)
            }
        }
    }
}

/** Edges (pick 7B): a part of the edge big, the whole on a strong colour below; then what to do with it. */
@Composable
internal fun EdgePage(j: CutStudio.Job, doc: CutDoc) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    BackHandler { j.step = CutStudio.Step.CUT }
    var pic by remember(doc) { mutableStateOf<Bitmap?>(null) }
    var where by remember(doc) { mutableStateOf<Offset?>(null) }
    var next by remember { mutableStateOf(false) }
    var save by remember { mutableStateOf(false) }
    var color by remember { mutableIntStateOf(0) }
    LaunchedEffect(doc, doc.soft, doc.grow, doc.fringe) {
        if (pic != null) delay(120)
        val b = withContext(Dispatchers.Default) { runCatching { doc.preview() }.getOrNull() }
        if (where == null) where = withContext(Dispatchers.Default) { edgeSpot(doc.mask) }
        pic = b
    }
    fun sticker(cut: Bitmap) { j.draft = StickerDraft(cut, null, photo = doc.src, name = doc.name); j.step = CutStudio.Step.STICKER }
    fun go(what: String, run: () -> Unit) { j.busy = what; scope.launch { withContext(Dispatchers.Default) { runCatching(run).onFailure { withContext(Dispatchers.Main) { toast(ctx, "Das hat nicht geklappt") } } }; j.busy = null } }
    Column(Modifier.fillMaxSize()) {
        CutBar("Kanten", { j.step = CutStudio.Step.CUT }, "Weiter", enabled = pic != null, onNext = {
            doc.changed = true; scope.launch(Dispatchers.IO) { doc.save() }
            val f = j.fixing
            if (f != null) { f.done(doc); j.fixing = null; j.doc = null; j.step = CutStudio.Step.BATCH }
            else if (j.kind == CutStudio.Kind.STICKER || j.kind == CutStudio.Kind.PACKS) go("Sticker wird vorbereitet …") { val c = doc.result(1400); scope.launch { sticker(c) } }
            else next = true
        })
        val p = pic
        Canvas(Modifier.weight(1.1f).fillMaxWidth().clipToBounds()) {
            if (p == null) return@Canvas
            val w = where ?: Offset(p.width / 2f, p.height / 2f)
            val z = size.width / (p.width * .24f)
            drawIntoCanvas { cc ->
                val c = cc.nativeCanvas; val r = RectF(0f, 0f, size.width, size.height)
                c.save(); c.clipRect(r)
                CutPaint.ground(c, r, Under.COLOR, UNDER_COLORS[color].toInt(), 1f)
                c.translate(size.width / 2, size.height / 2); c.scale(z, z); c.translate(-w.x, -w.y); c.drawBitmap(p, 0f, 0f, CutPaint.smooth); c.restore()
            }
        }
        var box by remember { mutableStateOf(IntSize.Zero) }
        fun at(o: Offset): Offset? { val b = pic ?: return null; val s = min(box.width.toFloat() / b.width, box.height.toFloat() / b.height)
            return Offset(((o.x - (box.width - b.width * s) / 2) / s).coerceIn(0f, b.width.toFloat()), ((o.y - (box.height - b.height * s) / 2) / s).coerceIn(0f, b.height.toFloat())) }
        Canvas(Modifier.weight(1f).fillMaxWidth().padding(top = 3.dp).clipToBounds().onSizeChanged { box = it }
            .pointerInput(doc) { detectTapGestures { at(it)?.let { q -> where = q } } }.pointerInput(doc) { detectDragGestures { c, _ -> c.consume(); at(c.position)?.let { where = it } } }) {
            if (p == null) return@Canvas
            val s = min(size.width / p.width, size.height / p.height); val l = (size.width - p.width * s) / 2; val t = (size.height - p.height * s) / 2
            drawIntoCanvas { cc -> val c = cc.nativeCanvas
                CutPaint.ground(c, RectF(0f, 0f, size.width, size.height), Under.COLOR, UNDER_COLORS[color].toInt(), 1f)
                c.drawBitmap(p, null, RectF(l, t, l + p.width * s, t + p.height * s), CutPaint.smooth) }
            where?.let { w -> val fw = p.width * .24f * s; val fh = fw * 1.1f * size.height / size.width
                drawRect(Color.White, Offset(l + w.x * s - fw / 2, t + w.y * s - fh / 2), Size(fw, fh), style = Stroke(2.dp.toPx())) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Hint("Unten antippen, was oben groß zu sehen ist", Modifier.weight(1f))
            Box(Modifier.padding(end = 16.dp).size(28.dp).clip(CircleShape).background(Color(UNDER_COLORS[(color + 1) % UNDER_COLORS.size])).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                .clickable(onClickLabel = "Andere Farbe dahinter") { color = (color + 1) % UNDER_COLORS.size })
        }
        SlideRow("Weich", doc.soft.toFloat(), 0f..100f, "${doc.soft}") { doc.soft = it.roundToInt() }
        SlideRow("Rand", doc.grow.toFloat(), -100f..100f, (if (doc.grow > 0) "+" else "") + doc.grow) { doc.grow = it.roundToInt() }
        SwitchLine("Farbsaum entfernen", doc.fringe) { doc.fringe = it }
        Box(Modifier.height(8.dp))
    }
    if (next) ChoiceSheet("Was soll daraus werden?", listOf(
        Choice(0, "Speichern", Icons.Rounded.Save, "PNG, WebP oder JPG, auch kopieren und teilen"),
        Choice(1, "Neuer Hintergrund", Icons.Rounded.Wallpaper, "Farbe, Verlauf, unscharf oder ein anderes Foto"),
        Choice(2, "Sticker machen", StickerIcon, "Mit Rand, Text und Emoji"),
    ), null, { next = false }) { what ->
        when (what) {
            0 -> save = true
            1 -> go("Hintergrund wird vorbereitet …") {
                val cut = doc.preview()
                Comp.clear(doc.dir)
                val c = Comp(doc.dir, doc.w.toFloat() / doc.h).apply { own = doc.src; add(cut, doc.name, whole = true) }
                scope.launch { j.comp = c; j.step = CutStudio.Step.BACK }
            }
            else -> go("Sticker wird vorbereitet …") { val c = doc.result(1400); scope.launch { sticker(c) } }
        }
    }
    if (save) SaveSheet(doc.name + "_frei", clear = true, make = { max -> doc.result(max) }, onSticker = { c -> save = false; sticker(c) }, onSaved = { j.saved = true }, onDone = { save = false; CutStudio.close() }) { save = false }
}

/** A place on the edge of the mask, near the middle of its height: where the big part starts. */
private fun edgeSpot(m: Mask): Offset {
    val b = MaskOps.bounds(m) ?: return Offset(m.w / 2f, m.h / 2f)
    val y0 = b[1] + (b[3] - b[1]) / 3
    for (d in 0 until (b[3] - b[1]) / 2) for (y in intArrayOf(y0 + d, y0 - d)) {
        if (y !in 0 until m.h) continue
        for (x in b[0].coerceAtLeast(2) until b[2].coerceAtMost(m.w - 2)) if (abs(m[x, y] - m[x - 1, y]) > 60) return Offset(x.toFloat(), y.toFloat())
    }
    return Offset(b[0].toFloat(), y0.toFloat())
}

/** A model that has to be loaded once: what it costs, „Laden“, and how far it is. [name] stands in quotes. */
@Composable
internal fun ModelRow(model: ExtraModel, name: String, onReady: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var part by remember(model) { mutableStateOf<Float?>(null) }
    val stop = remember(model) { AtomicBoolean(false) }
    androidx.compose.runtime.DisposableEffect(model) { onDispose { stop.set(true) } }
    val p = part
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text(if (p == null) "$name wird einmal geladen (${model.mb} MB), danach geht es ohne Internet." else "Wird geladen … ${(p * 100).toInt()} %",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (p != null) LinearProgressIndicator({ p }, Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        androidx.compose.material3.TextButton(onClick = {
            if (p != null) stop.set(true) else {
                part = 0f; stop.set(false)
                scope.launch {
                    val err = withContext(Dispatchers.IO) { model.load(ctx, { stop.get() }) { part = it } }
                    part = null
                    if (err != null) toast(ctx, err) else onReady()
                }
            }
        }) { Text(if (p == null) "Laden" else "Abbrechen") }
    }
}
