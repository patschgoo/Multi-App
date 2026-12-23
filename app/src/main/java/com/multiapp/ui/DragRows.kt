package com.multiapp.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/*
 * The ⠿ symbol at the right end of every list whose order can be changed (picked 2026-12-23, 4A and 5A+B), and holding
 * and dragging a cell of a grid (1A). While dragging only the picture changes; the new order is reported once, on letting go.
 */

/** The scrolling page around [DragRows]: near its edges it scrolls along while a row is dragged. */
class DragScroll(val state: ScrollState) {
    internal var top = 0f
    internal var bottom = 0f
}

val LocalDragScroll = compositionLocalOf<DragScroll?> { null }

/** Measures the page for [LocalDragScroll]; stands before its verticalScroll. */
fun Modifier.dragScroll(s: DragScroll): Modifier = onGloballyPositioned { val b = it.boundsInRoot(); s.top = b.top; s.bottom = b.bottom }

/** A scrolling Column that scrolls along when one of its [DragRows] is dragged to its edge. */
@Composable
fun DragScrollColumn(modifier: Modifier = Modifier, verticalArrangement: Arrangement.Vertical = Arrangement.Top, content: @Composable () -> Unit) {
    val s = rememberScrollState()
    val host = remember(s) { DragScroll(s) }
    Column(modifier.dragScroll(host).verticalScroll(s), verticalArrangement = verticalArrangement) {
        CompositionLocalProvider(LocalDragScroll provides host) { content() }
    }
}

/** TalkBack: one step up or down without dragging. */
private fun Modifier.stepActions(i: Int, count: Int, onMove: (Int, Int) -> Unit): Modifier = semantics {
    customActions = listOfNotNull(
        if (i > 0) CustomAccessibilityAction("Nach oben") { onMove(i, i - 1); true } else null,
        if (i < count - 1) CustomAccessibilityAction("Nach unten") { onMove(i, i + 1); true } else null,
    )
}

/**
 * Rows in a normal Column that are dragged by their ⠿. [row] draws one and calls its handle at the right end.
 * Only the first [movable] rows can be moved. [onMove] gets the old and the new place.
 */
@Composable
fun <T> DragRows(items: List<T>, onMove: (from: Int, to: Int) -> Unit, modifier: Modifier = Modifier, movable: Int = items.size,
                 row: @Composable (index: Int, item: T, handle: @Composable () -> Unit) -> Unit) {
    val st = remember { ReorderState() }
    var from by remember { mutableIntStateOf(-1) }
    val haptic = LocalHapticFeedback.current
    val host = LocalDragScroll.current
    val move by rememberUpdatedState(onMove)
    SideEffect {
        st.host = host
        st.onStart = { from = it; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        st.onStop = { to -> val f = from; from = -1; if (to >= 0 && f >= 0 && f != to) move(f, to) }
    }
    val shown = if (st.dragging >= 0 && from >= 0) items.moved(from, st.dragging) else items
    Column(modifier.fillMaxWidth().reorderArea(st, true) { _, _ -> }) {
        shown.forEachIndexed { i, item ->
            Box((if (i < movable) Modifier.reorderRow(st, i, movable) else Modifier).fillMaxWidth()
                .background(if (st.dragging == i) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent, rs(10))) {
                row(i, item) {
                    if (i < movable) Icon(Icons.Rounded.DragIndicator, "Verschieben", Modifier.size(40.dp).reorderHandle(st, i).stepActions(i, movable, onMove).padding(8.dp),
                        tint = if (st.dragging == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    else Box(Modifier.size(40.dp))
                }
            }
        }
    }
}

/**
 * The same for a LazyColumn (queue, playlists, PDFs, places): the finger is followed by the list itself, so the taken row may
 * scroll out of sight. The rows to move are the items [first] until [first] + [count].
 */
class LazyDrag internal constructor(val list: LazyListState) {
    internal var first = 0
    internal var count = 0
    internal var grabbed = -1
    internal var onMove: (Int, Int) -> Unit = { _, _ -> }
    internal var from by mutableIntStateOf(-1)
    /** Where the dragged row stands now, -1 = none is dragged. */
    var at by mutableIntStateOf(-1)
        internal set

    /** [items] with the dragged row at its place under the finger. */
    fun <T> view(items: List<T>): List<T> = if (at >= 0 && from >= 0) items.moved(from, at) else items

    internal fun follow(y: Float) {
        val info = list.layoutInfo
        val p = y + info.viewportStartOffset
        val rows = info.visibleItemsInfo.filter { it.index - first in 0 until count }
        val t = rows.firstOrNull { p >= it.offset && p < it.offset + it.size } ?: return
        val to = t.index - first
        if (to == at) return
        val me = rows.firstOrNull { it.index - first == at }?.size ?: 0
        if (if (to > at) p < t.offset + t.size - me else p > t.offset + me) return
        // stay where the list is, instead of following a first row that is moved away
        list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        at = to
    }
}

@Composable
fun rememberLazyDrag(list: LazyListState, first: Int, count: Int, onMove: (from: Int, to: Int) -> Unit): LazyDrag {
    val d = remember(list) { LazyDrag(list) }
    SideEffect { d.first = first; d.count = count; d.onMove = onMove }
    return d
}

/** On the LazyColumn whose rows have a [LazyHandle]. */
fun Modifier.lazyDrag(d: LazyDrag): Modifier = composed {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    pointerInput(d) {
        val edge = 64f * density
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            // the handle is inside the list and saw this touch first
            if (d.grabbed !in 0 until d.count) { d.grabbed = -1; return@awaitEachGesture }
            var y = down.position.y
            var job: Job? = null
            var done = false
            try {
                while (true) {
                    // before the list itself, so it does not scroll with the finger
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    ch.consume()
                    if (!ch.pressed) { done = true; break }
                    y = ch.position.y
                    if (d.at < 0) {
                        if (kotlin.math.abs(y - down.position.y) < viewConfiguration.touchSlop / 2) continue
                        d.from = d.grabbed; d.at = d.grabbed
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val h = size.height
                        job = scope.launch {
                            while (isActive) {
                                val speed = when {
                                    y < edge -> -((edge - y) / edge).coerceIn(0f, 1f)
                                    y > h - edge -> ((y - (h - edge)) / edge).coerceIn(0f, 1f)
                                    else -> 0f
                                } * 11f * density
                                if (speed != 0f) { d.list.scrollBy(speed); d.follow(y); delay(16) } else delay(32)
                            }
                        }
                    }
                    d.follow(y)
                }
            } finally {
                job?.cancel()
                val f = d.from; val t = d.at
                d.from = -1; d.at = -1; d.grabbed = -1
                if (done && f >= 0 && t >= 0 && f != t) d.onMove(f, t)
            }
        }
    }
}

/** The ⠿ of row [index] in a LazyColumn with [lazyDrag]. */
@Composable
fun LazyHandle(d: LazyDrag, index: Int, modifier: Modifier = Modifier) {
    val i by rememberUpdatedState(index)
    Icon(Icons.Rounded.DragIndicator, "Verschieben", modifier.size(40.dp).pointerInput(d) {
        awaitEachGesture { awaitFirstDown(requireUnconsumed = false).consume(); d.grabbed = i }
    }.stepActions(index, d.count, d.onMove).padding(8.dp),
        tint = if (d.at == index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Colour behind the row that is being dragged. */
@Composable
fun LazyDrag.rowColor(index: Int, other: Color = Color.Transparent): Color = if (at == index) MaterialTheme.colorScheme.secondaryContainer else other

/** Hold a cell of an even grid, then drag it; the others make room. */
class CellDrag<T> {
    var item by mutableStateOf<T?>(null)
        internal set
    internal var list by mutableStateOf<List<T>>(emptyList())
    /** Top left corner of the lifted cell in the grid, and its size, in pixels. */
    var corner by mutableStateOf(Offset.Zero)
        internal set
    var size by mutableStateOf(Size.Zero)
        internal set

    fun view(items: List<T>): List<T> = if (item != null) list else items
}

/** On the grid: [cols] cells per row, [rowH] high, [gap] apart. Cells only change places with ones that are [alike]. */
fun <T> Modifier.cellDrag(d: CellDrag<T>, items: List<T>, cols: Int, rowH: Dp, gap: Dp, alike: (T, T) -> Boolean, onDrop: (item: T, order: List<T>) -> Unit): Modifier = composed {
    val now by rememberUpdatedState(items)
    val same by rememberUpdatedState(alike)
    val drop by rememberUpdatedState(onDrop)
    val haptic = LocalHapticFeedback.current
    pointerInput(d, cols, rowH, gap) {
        val g = gap.toPx(); val h = rowH.toPx() + g
        val w = (size.width + g) / cols
        var finger = Offset.Zero
        var grab = Offset.Zero
        fun at(o: Offset) = (o.y / h).toInt().coerceAtLeast(0) * cols + (o.x / w).toInt().coerceIn(0, cols - 1)
        detectDragGesturesAfterLongPress(
            onDragStart = { o ->
                val i = at(o)
                now.getOrNull(i)?.let { m ->
                    finger = o; d.corner = Offset(i % cols * w, i / cols * h); grab = o - d.corner
                    d.size = Size(w - g, h - g); d.list = now; d.item = m
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            },
            onDragEnd = {
                val m = d.item; val l = d.list
                d.item = null
                if (m != null && l != now) drop(m, l)
            },
            onDragCancel = { d.item = null },
        ) { ch, by ->
            val m = d.item ?: return@detectDragGesturesAfterLongPress
            ch.consume()
            finger += by; d.corner = finger - grab
            val from = d.list.indexOf(m)
            val to = at(finger)
            if (to != from && to in d.list.indices && same(d.list[to], m)) d.list = d.list.moved(from, to)
        }
    }
}
