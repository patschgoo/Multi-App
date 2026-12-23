package com.multiapp.screens

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.cut.Mask
import com.multiapp.data.cut.MaskOps
import com.multiapp.ui.FitText
import com.multiapp.ui.rememberFitGroup
import com.multiapp.ui.rs

/*
 * Parts that the cut-out, erase and sticker pages share: the top bar with the one next step, the picture that is
 * worked on with one finger and moved with two, the row of tools.
 */

/** Back, title, own symbols and the next step as the button on the right. */
@Composable
internal fun CutBar(title: String, onBack: () -> Unit, next: String? = null, enabled: Boolean = true, onNext: () -> Unit = {}, actions: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 4.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") }
        Text(title, Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
        if (next != null) Button(onClick = onNext, enabled = enabled, modifier = Modifier.padding(start = 4.dp), contentPadding = PaddingValues(horizontal = 16.dp)) { com.multiapp.ui.FitText(next) }
    }
}

@Composable
internal fun Hint(text: String, modifier: Modifier = Modifier) = Text(text, modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), textAlign = TextAlign.Center,
    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Where the picture is on the screen: [k] = extra zoom, [x], [y] = how far it was moved. */
@Stable
class BoardView {
    var k by mutableFloatStateOf(1f); var x by mutableFloatStateOf(0f); var y by mutableFloatStateOf(0f)
    var size by mutableStateOf(IntSize.Zero)
    /** the finger in picture coordinates while it draws, else null */
    var finger by mutableStateOf<Offset?>(null)
    fun reset() { k = 1f; x = 0f; y = 0f }

    fun fit(w: Int, h: Int) = if (size.width == 0) 1f else minOf(size.width.toFloat() / w, size.height.toFloat() / h) * .96f
    fun scale(w: Int, h: Int) = fit(w, h) * k
    fun left(w: Int, h: Int) = (size.width - w * scale(w, h)) / 2 + x
    fun top(w: Int, h: Int) = (size.height - h * scale(w, h)) / 2 + y
    fun toPicture(p: Offset, w: Int, h: Int) = Offset((p.x - left(w, h)) / scale(w, h), (p.y - top(w, h)) / scale(w, h))

    /** Zoom by [z] round [at] and move by [d]; the picture can't leave the screen. */
    fun change(z: Float, at: Offset, d: Offset, w: Int, h: Int) {
        val q = toPicture(at, w, h)
        k = (k * z).coerceIn(1f, 12f)
        x += at.x + d.x - (left(w, h) + q.x * scale(w, h)); y += at.y + d.y - (top(w, h) + q.y * scale(w, h))
        val mx = (w * scale(w, h) - size.width * .5f).coerceAtLeast(0f) / 2 + size.width * .2f * (k - 1).coerceAtMost(1f)
        val my = (h * scale(w, h) - size.height * .5f).coerceAtLeast(0f) / 2 + size.height * .2f * (k - 1).coerceAtMost(1f)
        x = if (k <= 1f) 0f else x.coerceIn(-mx, mx); y = if (k <= 1f) 0f else y.coerceIn(-my, my)
    }
}

/**
 * The picture of [w] × [h] being worked on: one finger works ([onDown], [onMove], [onUp] in picture coordinates), two
 * fingers zoom and move at any time. A second finger that comes right after the first takes the begun stroke back ([onCancel]).
 */
@Composable
internal fun Board(view: BoardView, w: Int, h: Int, modifier: Modifier = Modifier, onDown: (Offset) -> Unit = {}, onMove: (Offset) -> Unit = {}, onUp: (tap: Boolean) -> Unit = {},
                   onCancel: () -> Unit = {}, draw: DrawScope.() -> Unit) {
    val down by rememberUpdatedState(onDown); val move by rememberUpdatedState(onMove); val up by rememberUpdatedState(onUp); val cancel by rememberUpdatedState(onCancel)
    Canvas(modifier.fillMaxSize().clipToBounds().onSizeChanged { view.size = it }.pointerInput(w, h) {
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false)
            first.consume()
            val began = first.position; val at = first.uptimeMillis
            var zooming = false; var moved = false
            view.finger = view.toPicture(began, w, h); down(view.finger!!)
            while (true) {
                val ev = awaitPointerEvent()
                val on = ev.changes.filter { it.pressed }
                if (on.isEmpty()) {
                    view.finger = null
                    if (!zooming) up(!moved)
                    break
                }
                if (!zooming && on.size > 1) {
                    zooming = true; view.finger = null
                    // a stroke that was already on its way stays
                    val far = (on.first().position - began).getDistance() > viewConfiguration.touchSlop * 3
                    if (far || on.first().uptimeMillis - at > 500 && moved) up(false) else cancel()
                }
                if (zooming) {
                    if (on.size > 1) {
                        val c0 = Offset(on.map { it.previousPosition.x }.average().toFloat(), on.map { it.previousPosition.y }.average().toFloat())
                        val c1 = Offset(on.map { it.position.x }.average().toFloat(), on.map { it.position.y }.average().toFloat())
                        val d0 = on.map { (it.previousPosition - c0).getDistance() }.average().toFloat(); val d1 = on.map { (it.position - c1).getDistance() }.average().toFloat()
                        view.change(if (d0 > 1f) d1 / d0 else 1f, c0, c1 - c0, w, h)
                    }
                } else {
                    val c = on.first()
                    if (c.positionChanged()) {
                        if ((c.position - began).getDistance() > viewConfiguration.touchSlop) moved = true
                        view.finger = view.toPicture(c.position, w, h); move(view.finger!!)
                    }
                }
                ev.changes.forEach { it.consume() }
            }
        }
    }, onDraw = draw)
}

/** What shows where the picture is empty (pick 8B). */
enum class Under(val label: String) { LIGHT("Hell"), DARK("Dunkel"), WHITE("Weiß"), BLACK("Schwarz"), COLOR("Farbe"), ORIGINAL("Original") }

/** The colours „Farbe“ goes through with every tap: strong ones that show leftovers. */
internal val UNDER_COLORS = listOf(0xFFE8543F, 0xFF00B894, 0xFF2D6CDF, 0xFFFFD400, 0xFFE04FD0)

internal object CutPaint {
    val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
    private val keep = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private val faint = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 90 }
    fun checker(dark: Boolean): Paint {
        val b = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        val c1 = if (dark) 0xFF3A3A42.toInt() else 0xFFFFFFFF.toInt(); val c2 = if (dark) 0xFF2A2A31.toInt() else 0xFFD9D9DE.toInt()
        b.setPixel(0, 0, c1); b.setPixel(1, 1, c1); b.setPixel(1, 0, c2); b.setPixel(0, 1, c2)
        return Paint().apply { shader = BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) }
    }
    val light = checker(false); val dark = checker(true)

    /** The empty ground of a page; [cell] = side of a square in pixels. */
    fun ground(c: android.graphics.Canvas, r: RectF, under: Under, color: Int, cell: Float) {
        when (under) {
            Under.LIGHT, Under.DARK -> {
                val p = if (under == Under.LIGHT) light else dark
                c.save(); c.clipRect(r); c.translate(r.left, r.top); c.scale(cell, cell); c.drawRect(0f, 0f, r.width() / cell, r.height() / cell, p); c.restore()
            }
            else -> c.drawRect(r, Paint().apply { this.color = when (under) { Under.WHITE -> 0xFFFFFFFF.toInt(); Under.COLOR -> color; else -> 0xFF000000.toInt() } })
        }
    }

    /** [src] where [mask] keeps it, over the ground; [ghost]: the rest stays faintly visible. */
    fun cut(c: android.graphics.Canvas, src: Bitmap, mask: Bitmap, r: RectF, ghost: Boolean) {
        if (ghost) c.drawBitmap(src, null, r, faint)
        c.saveLayer(r, null)
        c.drawBitmap(src, null, r, smooth); c.drawBitmap(mask, null, r, keep)
        c.restore()
    }
}

internal fun BoardView.rect(w: Int, h: Int): RectF { val s = scale(w, h); val l = left(w, h); val t = top(w, h); return RectF(l, t, l + w * s, t + h * s) }

/**
 * The magnifier (pick 5B): a round window at the top corner away from the finger that shows what is under it, twice as
 * big, with the ring of the brush. [paint] draws the page as it is on the screen.
 */
internal fun DrawScope.loupe(view: BoardView, w: Int, h: Int, ring: Float, paint: (android.graphics.Canvas) -> Unit) {
    val f = view.finger ?: return
    val s = view.scale(w, h); val at = Offset(view.left(w, h) + f.x * s, view.top(w, h) + f.y * s)
    val r = 64.dp.toPx(); val gap = 12.dp.toPx()
    val left = at.x > size.width / 2
    val mid = Offset(if (left) r + gap else size.width - r - gap, r + gap)
    drawIntoCanvas { cc ->
        val c = cc.nativeCanvas
        val path = android.graphics.Path().apply { addCircle(mid.x, mid.y, r, android.graphics.Path.Direction.CW) }
        c.save(); c.clipPath(path)
        c.drawColor(0xFF000000.toInt())
        c.translate(mid.x, mid.y); c.scale(2f, 2f); c.translate(-at.x, -at.y)
        paint(c)
        c.restore()
    }
    ring(mid, (ring * s * 2).coerceAtMost(r * .92f))
    drawCircle(Color.White, r, mid, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
}

/** The brush: white with a dark line, so it shows on any picture. */
internal fun DrawScope.ring(at: Offset, r: Float) {
    drawCircle(Color.Black.copy(alpha = .55f), r + 1.dp.toPx(), at, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
    drawCircle(Color.White, r, at, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
}

/** One tool of the row at the bottom. */
internal class CutTool(val label: String, val icon: ImageVector)

/** Up to seven tools with the symbol above the word, equally wide; the words share one size. */
@Composable
internal fun ToolStrip(tools: List<CutTool>, on: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val fit = rememberFitGroup(); val cs = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp).selectableGroup()) {
        tools.forEachIndexed { i, t ->
            val sel = i == on
            Column(Modifier.weight(1f).clip(rs(14)).selectable(sel, role = Role.Tab) { onPick(i) }.heightIn(min = 56.dp).padding(horizontal = 1.dp, vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.width(46.dp).clip(rs(14)).background(if (sel) cs.secondaryContainer else Color.Transparent).padding(vertical = 3.dp), contentAlignment = Alignment.Center) {
                    Icon(t.icon, null, Modifier.size(23.dp), tint = if (sel) cs.onSecondaryContainer else cs.onSurfaceVariant)
                }
                FitText(t.label, Modifier.fillMaxWidth().padding(top = 2.dp), style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, textAlign = TextAlign.Center),
                    color = if (sel) cs.primary else cs.onSurfaceVariant, group = fit)
            }
        }
    }
}

/** Name, slider and value in one line. */
@Composable
internal fun SlideRow(name: String, value: Float, range: ClosedFloatingPointRange<Float>, shown: String, modifier: Modifier = Modifier, onDone: () -> Unit = {}, onChange: (Float) -> Unit) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        com.multiapp.ui.FitText(name, Modifier.width(92.dp), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Start)
        Slider(value, onChange, Modifier.weight(1f), valueRange = range, onValueChangeFinished = onDone)
        Text(shown, Modifier.width(46.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall)
    }
}

/** A line with a switch; the whole line can be tapped. */
@Composable
internal fun SwitchLine(name: String, on: Boolean, sub: String? = null, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    Row(modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(name)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(on, null)
    }
}

/** Round colours over the full width; [more] = own colour at the end. */
@Composable
internal fun ColorDots(colors: List<Int>, value: Int?, modifier: Modifier = Modifier, more: Boolean = true, onPick: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val ask = androidx.compose.runtime.remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        val own = value != null && value !in colors
        colors.forEach { c ->
            Box(Modifier.size(32.dp).clip(CircleShape).background(Color(c)).border(if (c == value) 3.dp else 1.dp, if (c == value) cs.primary else cs.outline, CircleShape)
                .selectable(c == value, role = Role.RadioButton) { onPick(c) })
        }
        if (more) Box(Modifier.size(32.dp).clip(CircleShape).background(
            if (own) androidx.compose.ui.graphics.SolidColor(Color(value!!)) else androidx.compose.ui.graphics.Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
            .border(if (own) 3.dp else 1.dp, if (own) cs.primary else cs.outline, CircleShape).selectable(own, role = Role.Button) { ask.value = true })
    }
    if (ask.value) ColorPickerDialog(value ?: colors.first(), { ask.value = false }) { ask.value = false; onPick(it) }
}

internal val STICKER_COLORS = listOf(0xFFFFFFFF, 0xFF17181D, 0xFFE53935, 0xFFFB8C00, 0xFFFDD835, 0xFF43A047, 0xFF1E88E5, 0xFF8E24AA).map { it.toInt() }

/** The symbols of the shapes. */
internal fun MaskOps.Form.icon(): ImageVector = when (this) {
    MaskOps.Form.KREIS -> CutIcons.Circle
    MaskOps.Form.QUADRAT -> CutIcons.Square
    MaskOps.Form.HERZ -> CutIcons.Heart
    MaskOps.Form.STERN -> CutIcons.Star
    MaskOps.Form.SECHSECK -> CutIcons.Hexagon
    MaskOps.Form.FUENFECK -> CutIcons.Pentagon
}
internal fun MaskOps.Form.label() = when (this) {
    MaskOps.Form.KREIS -> "Kreis"; MaskOps.Form.QUADRAT -> "Quadrat"; MaskOps.Form.HERZ -> "Herz"
    MaskOps.Form.STERN -> "Stern"; MaskOps.Form.SECHSECK -> "Sechseck"; MaskOps.Form.FUENFECK -> "Fünfeck"
}

@Composable
internal fun FormRow(value: MaskOps.Form?, none: Boolean, onPick: (MaskOps.Form?) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween) {
        val all: List<MaskOps.Form?> = (if (none) listOf<MaskOps.Form?>(null) else emptyList<MaskOps.Form?>()) + MaskOps.Form.entries
        all.forEach { f ->
            val on = f == value
            Box(Modifier.size(44.dp).clip(rs(14)).background(if (on) cs.secondaryContainer else cs.surfaceContainerHighest).selectable(on, role = Role.RadioButton) { onPick(f) }, contentAlignment = Alignment.Center) {
                Icon(f?.icon() ?: CutIcons.None, f?.label() ?: "Ohne Form", tint = if (on) cs.onSecondaryContainer else cs.onSurfaceVariant)
            }
        }
    }
}
