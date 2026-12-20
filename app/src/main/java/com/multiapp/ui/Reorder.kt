package com.multiapp.ui

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Drag rows up and down inside one Column (checklist items, task steps, tasks in „Eigene Reihenfolge“).
 * Put [reorderArea] on the Column, [reorderRow] on each of its direct children and [reorderHandle] on the
 * ⠿ handle of each row. Only the handle drags, so the rest of the list keeps scrolling. Put
 * [reorderViewport] on the scrolling container and pass its state to [reorderArea]: while a row is
 * dragged near the top or bottom edge, the list scrolls along by itself.
 */
class ReorderState {
    internal val rows = mutableStateMapOf<Int, Pair<Float, Float>>()
    /** Index of the row being dragged, -1 = none. */
    var dragging by mutableIntStateOf(-1)
        internal set
    internal var areaTop by mutableFloatStateOf(0f)
    internal var viewTop by mutableFloatStateOf(0f)
    internal var viewBottom by mutableFloatStateOf(0f)
    internal var scroller: ScrollableState? = null
    internal var onMove: (Int, Int) -> Unit = { _, _ -> }
    internal var enabled = false

    internal fun indexAt(y: Float): Int {
        if (rows.isEmpty()) return -1
        val sorted = rows.entries.sortedBy { it.key }
        sorted.forEach { (i, r) -> if (y >= r.first && y < r.first + r.second) return i }
        return if (y < sorted.first().value.first) sorted.first().key else sorted.last().key
    }

    /** Finger at [fingerRoot] (window y): move the dragged row to the row under it. */
    internal fun follow(fingerRoot: Float) {
        val cur = dragging
        if (cur < 0) return
        val to = indexAt(fingerRoot - areaTop)
        if (to >= 0 && to != cur) { onMove(cur, to); dragging = to }
    }
}

/** The Column whose direct children are moved. [scroll] = state of the list around it (for auto-scroll). */
fun Modifier.reorderArea(state: ReorderState, enabled: Boolean, scroll: ScrollableState? = null, onMove: (from: Int, to: Int) -> Unit): Modifier =
    composed {
        val move by rememberUpdatedState(onMove)
        state.onMove = { a, b -> move(a, b) }
        state.scroller = scroll
        state.enabled = enabled
        onGloballyPositioned { state.areaTop = it.positionInRoot().y }
    }

/** The scrolling container (LazyColumn or a Column with verticalScroll): its edges start the auto-scroll. */
fun Modifier.reorderViewport(state: ReorderState): Modifier = onGloballyPositioned { c ->
    val b = c.boundsInRoot(); state.viewTop = b.top; state.viewBottom = b.bottom
}

/** Marks row [index] of a [reorderArea]; also forgets rows that are gone. */
fun Modifier.reorderRow(state: ReorderState, index: Int, count: Int): Modifier = onGloballyPositioned { c ->
    state.rows[index] = c.positionInParent().y to c.size.height.toFloat()
    state.rows.keys.filter { it >= count }.forEach { state.rows.remove(it) }
}

/** The ⠿ handle of row [index]: pressing and dragging it moves the row; everywhere else the list scrolls. */
fun Modifier.reorderHandle(state: ReorderState, index: Int): Modifier = composed {
    val idx by rememberUpdatedState(index)
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val scope = rememberCoroutineScope()
    onGloballyPositioned { coords = it }.pointerInput(state) {
        var finger = 0f
        var job: Job? = null
        val edge = 64f * density
        fun stop() { state.dragging = -1; job?.cancel(); job = null }
        detectDragGestures(
            onDragStart = { o ->
                if (!state.enabled) return@detectDragGestures
                state.dragging = idx
                finger = (coords?.positionInRoot()?.y ?: 0f) + o.y
                job = scope.launch {
                    while (isActive && state.dragging >= 0) {
                        val sc = state.scroller
                        val top = state.viewTop; val bottom = state.viewBottom
                        val speed = when {
                            sc == null || bottom <= top -> 0f
                            finger < top + edge -> -((top + edge - finger) / edge).coerceIn(0f, 1f) * 28f * density / 2.5f
                            finger > bottom - edge -> ((finger - (bottom - edge)) / edge).coerceIn(0f, 1f) * 28f * density / 2.5f
                            else -> 0f
                        }
                        if (speed != 0f && sc != null) { sc.scrollBy(speed); delay(16); state.follow(finger) } else delay(32)
                    }
                }
            },
            onDragEnd = { stop() },
            onDragCancel = { stop() },
        ) { change, _ ->
            change.consume()
            if (state.dragging < 0) return@detectDragGestures
            finger = (coords?.positionInRoot()?.y ?: 0f) + change.position.y
            state.follow(finger)
        }
    }
}

/** Moves one element of a list (for the onMove of [reorderArea]). */
fun <T> List<T>.moved(from: Int, to: Int): List<T> =
    if (from !in indices || to !in indices) this else toMutableList().also { it.add(to, it.removeAt(from)) }
