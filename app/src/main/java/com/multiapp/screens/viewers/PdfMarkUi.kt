package com.multiapp.screens.viewers

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.multiapp.data.PdfMark
import com.multiapp.data.PdfMarkFile
import com.multiapp.data.PdfMarks
import com.multiapp.data.PdfWord
import com.multiapp.ui.Act
import com.multiapp.ui.DialogButtons
import com.multiapp.ui.SymbolRow
import com.multiapp.ui.choice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Writing into a PDF while reading it (picked 10A): Markieren, Stift, Zettel, Radierer. */
class PdfPen(val pdf: PdfMarkFile, start: Map<Int, List<PdfMark>>) {
    enum class Tool(val label: String) { MARK("Markieren"), PEN("Stift"), NOTE("Zettel"), ERASE("Radierer") }

    var tool by mutableStateOf(Tool.MARK)
    var markColor by mutableIntStateOf(MARK_COLORS[0])
    var penColor by mutableIntStateOf(PEN_COLORS[0])
    var penWidth by mutableIntStateOf(1)
    var noteColor by mutableIntStateOf(MARK_COLORS[0])
    val marks = mutableStateMapOf<Int, List<PdfMark>>().also { it.putAll(start) }
    /** what a page looked like before each change */
    private val undo = mutableStateListOf<Pair<Int, List<PdfMark>>>()
    /** the words of the pages seen so far, for the highlighter */
    val words = mutableStateMapOf<Int, List<PdfWord>>()
    /** the note being written: page and mark ([PdfMark.text] empty = new) */
    var writing by mutableStateOf<Pair<Int, PdfMark>?>(null)

    val changed get() = undo.isNotEmpty()

    fun set(page: Int, list: List<PdfMark>, remember: Boolean = true) {
        if (remember) undo += page to (marks[page] ?: emptyList())
        marks[page] = list
    }

    fun add(page: Int, m: PdfMark) = set(page, (marks[page] ?: emptyList()) + m)
    fun undo() { undo.removeLastOrNull()?.let { (p, l) -> marks[p] = l } }

    companion object {
        val MARK_COLORS = listOf(0xFFFFE27A, 0xFFB5F0A8, 0xFFA8DCFF, 0xFFFFBFD6, 0xFFFFCF9E).map { it.toInt() }
        val PEN_COLORS = listOf(0xFFE53935, 0xFF1E4FC2, 0xFF1B8A4B, 0xFF222222, 0xFFF07C00).map { it.toInt() }
        val WIDTHS = listOf(1.2f, 2.4f, 5f)
    }
}

private fun DrawScope.drawMark(m: PdfMark, k: Float, note: (PdfMark) -> androidx.compose.ui.graphics.ImageBitmap) {
    val c = Color(m.color)
    when (m.kind) {
        PdfMark.TEXT -> m.pts.chunked(4).filter { it.size == 4 }.forEach {
            drawRect(c, Offset(it[0] * k, it[1] * k), Size((it[2] - it[0]) * k, (it[3] - it[1]) * k), blendMode = BlendMode.Multiply)
        }
        PdfMark.NOTE -> {
            val bm = note(m)
            drawImage(bm, dstOffset = IntOffset((m.pts[0] * k).toInt(), (m.pts[1] * k).toInt()), dstSize = IntSize((m.width * k).toInt(), (m.width * k * bm.height / bm.width).toInt()))
        }
        else -> if (m.pts.size >= 2) {
            val p = Path().apply {
                moveTo(m.pts[0] * k, m.pts[1] * k)
                if (m.pts.size < 4) lineTo(m.pts[0] * k + .1f, m.pts[1] * k)
                for (i in 2 until m.pts.size - 1 step 2) lineTo(m.pts[i] * k, m.pts[i + 1] * k)
            }
            drawPath(p, c, style = Stroke(m.width * k, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = if (m.kind == PdfMark.MARKER) BlendMode.Multiply else BlendMode.SrcOver)
        }
    }
}

/** Lies over one page while writing: shows its marks and takes the finger. [pageWidth]: the page's width in points. */
@Composable
fun PdfPenPage(pen: PdfPen, page: Int, pageWidth: Float) {
    // the piece under the finger, not part of the page yet
    var live by remember { mutableStateOf<PdfMark?>(null) }
    val bitmaps = remember { HashMap<PdfMark, androidx.compose.ui.graphics.ImageBitmap>() }
    LaunchedEffect(page) {
        if (page !in pen.words) pen.words[page] = withContext(Dispatchers.IO) { runCatching { pen.pdf.words(page) }.getOrDefault(emptyList()) }
    }
    // sizes follow the paper: the same on A4 and on a page measured in pixels
    val u = pageWidth / 595f
    Canvas(Modifier.fillMaxSize().pointerInput(page, pageWidth) {
        awaitEachGesture {
            val k = size.width / pageWidth
            val down = awaitFirstDown(requireUnconsumed = false)
            val ax = down.position.x / k; val ay = down.position.y / k
            val reach = 14.dp.toPx() / k
            val tool = pen.tool
            val before = pen.marks[page] ?: emptyList()
            val words = pen.words[page].orEmpty()
            // a finger on a note moves it (Zettel), also while the pen is chosen it stays a pen
            val grabbed = if (tool == PdfPen.Tool.NOTE) before.lastOrNull { it.kind == PdfMark.NOTE && PdfMarks.hit(it, ax, ay, 0f, PdfMarkFile::noteHeight) } else null
            val path = arrayListOf(ax, ay)
            var moved = false
            var erased = before
            fun erase(x: Float, y: Float) {
                val left = erased.filterNot { PdfMarks.hit(it, x, y, reach, PdfMarkFile::noteHeight) }
                if (left.size != erased.size) { erased = left; pen.marks[page] = left }
            }
            fun show(x: Float, y: Float) {
                live = when (tool) {
                    PdfPen.Tool.MARK -> {
                        val lines = PdfMarks.pick(words, ax, ay, x, y, 26.dp.toPx() / k)
                        if (lines.isNotEmpty()) PdfMark(PdfMark.TEXT, pen.markColor, 0f, lines)
                        // no text there (a scan, a picture): by hand
                        else PdfMark(PdfMark.MARKER, pen.markColor, 13f * u, path.toList())
                    }
                    PdfPen.Tool.PEN -> PdfMark(PdfMark.PEN, pen.penColor, PdfPen.WIDTHS[pen.penWidth] * u, path.toList())
                    else -> null
                }
            }
            if (tool == PdfPen.Tool.ERASE) erase(ax, ay) else show(ax, ay)
            var cancelled = false
            while (true) {
                val ev = awaitPointerEvent()
                // the second finger scrolls and zooms: nothing is written
                if (ev.changes.count { it.pressed } >= 2) { cancelled = true; break }
                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed) { c.consume(); break }
                val x = c.position.x / k; val y = c.position.y / k
                if (!moved && (c.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                c.consume()
                path += x; path += y
                when {
                    grabbed != null -> if (moved) pen.marks[page] = before.map { if (it === grabbed) it.copy(pts = listOf(it.pts[0] + x - ax, it.pts[1] + y - ay)) else it }
                    tool == PdfPen.Tool.ERASE -> erase(x, y)
                    else -> show(x, y)
                }
            }
            val done = live
            live = null
            if (cancelled) { pen.marks[page] = before; return@awaitEachGesture }
            when (tool) {
                PdfPen.Tool.MARK, PdfPen.Tool.PEN -> if (done != null && (moved || tool == PdfPen.Tool.PEN || done.kind == PdfMark.TEXT)) pen.add(page, done.copy(pts = if (done.kind == PdfMark.TEXT) done.pts else PdfMarks.thin(done.pts, .8f * u)))
                PdfPen.Tool.ERASE -> if (erased.size != before.size) { pen.marks[page] = before; pen.set(page, erased) }
                PdfPen.Tool.NOTE -> when {
                    grabbed != null && moved -> { val now = pen.marks[page] ?: before; pen.marks[page] = before; pen.set(page, now) }
                    grabbed != null -> pen.writing = page to grabbed
                    !moved -> pen.writing = page to PdfMark(PdfMark.NOTE, pen.noteColor, 140f * u, listOf((ax - 8 * u).coerceIn(0f, (pageWidth - 140f * u).coerceAtLeast(0f)), ay - 8 * u))
                }
            }
        }
    }) {
        val k = size.width / pageWidth
        val list = (pen.marks[page] ?: emptyList()) + listOfNotNull(live)
        list.sortedBy { when (it.kind) { PdfMark.TEXT, PdfMark.MARKER -> 0; PdfMark.PEN -> 1; else -> 2 } }.forEach { m ->
            // the picture of a note does not depend on where it lies
            drawMark(m, k) { n -> bitmaps.getOrPut(n.copy(pts = emptyList())) { PdfMarkFile.noteBitmap(n, 3f / u).asImageBitmap() } }
        }
    }
}

/** The bar on top while writing: ✕, how it works, undo, ✓. */
@Composable
fun PdfPenTop(pen: PdfPen, saving: Boolean, onCancel: () -> Unit, onDone: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCancel, enabled = !saving) { Icon(Icons.Rounded.Close, "Schließen") }
            Text(if (saving) "Wird gespeichert …" else "Zwei Finger: blättern und zoomen", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            IconButton(onClick = { pen.undo() }, enabled = pen.changed && !saving) { Icon(Icons.Rounded.Undo, "Rückgängig") }
            if (saving) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp))
            else IconButton(onClick = onDone) { Icon(Icons.Rounded.Check, "Speichern", tint = MaterialTheme.colorScheme.primary) }
        }
    }
}

@Composable
private fun Dot(color: Int, name: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(CircleShape).choice(name, on, onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.size(if (on) 32.dp else 26.dp).clip(CircleShape).background(Color(color)).border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape))
    }
}

/** The tools at the bottom, with the colours (and widths) of the chosen one above. */
@Composable
fun PdfPenBar(pen: PdfPen, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = com.multiapp.ui.rs(24), shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 12.dp)) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            if (pen.tool == PdfPen.Tool.ERASE) Text("Über etwas Geschriebenes wischen löscht es.", Modifier.padding(horizontal = 8.dp, vertical = 11.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                val names = if (pen.tool == PdfPen.Tool.PEN) listOf("Rot", "Blau", "Grün", "Schwarz", "Orange") else listOf("Gelb", "Grün", "Blau", "Rosa", "Orange")
                val colors = if (pen.tool == PdfPen.Tool.PEN) PdfPen.PEN_COLORS else PdfPen.MARK_COLORS
                val now = when (pen.tool) { PdfPen.Tool.PEN -> pen.penColor; PdfPen.Tool.NOTE -> pen.noteColor; else -> pen.markColor }
                colors.forEachIndexed { i, c ->
                    Dot(c, names[i], c == now) { when (pen.tool) { PdfPen.Tool.PEN -> pen.penColor = c; PdfPen.Tool.NOTE -> pen.noteColor = c; else -> pen.markColor = c } }
                }
                if (pen.tool == PdfPen.Tool.PEN) listOf("Dünn", "Mittel", "Dick").forEachIndexed { i, n ->
                    Box(Modifier.size(36.dp).clip(CircleShape).background(if (pen.penWidth == i) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent).choice(n, pen.penWidth == i) { pen.penWidth = i },
                        contentAlignment = Alignment.Center) { Box(Modifier.size((5 + i * 5).dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface)) }
                }
            }
            val icons = listOf(Icons.Rounded.FormatColorFill, Icons.Rounded.Draw, Icons.Rounded.StickyNote2, Icons.Rounded.LayersClear)
            SymbolRow(PdfPen.Tool.entries.mapIndexed { i, t ->
                Act(t.label, icons[i], color = if (pen.tool == t) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) { pen.tool = t }
            })
        }
    }
}

/** The text of a sticky note. */
@Composable
fun PdfNoteDialog(pen: PdfPen) {
    val (page, mark) = pen.writing ?: return
    val fresh = mark.text.isEmpty()
    var t by remember(mark) { mutableStateOf(mark.text) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    fun close() { pen.writing = null }
    AlertDialog(onDismissRequest = { close() }, title = { Text("Zettel") },
        text = { OutlinedTextField(t, { t = it.take(1000) }, Modifier.fillMaxWidth().focusRequester(focus), placeholder = { Text("Text") }, minLines = 3, maxLines = 8) },
        confirmButton = {
            val ok = Act("OK", enabled = t.isNotBlank()) {
                val m = mark.copy(text = t.trim())
                if (fresh) pen.add(page, m) else pen.set(page, (pen.marks[page] ?: emptyList()).map { if (it == mark) m else it })
                close()
            }
            val cancel = Act("Abbrechen") { close() }
            if (fresh) DialogButtons(ok, cancel)
            else DialogButtons(ok, Act("Löschen", color = MaterialTheme.colorScheme.error) { pen.set(page, (pen.marks[page] ?: emptyList()) - mark); close() }, cancel)
        })
}
