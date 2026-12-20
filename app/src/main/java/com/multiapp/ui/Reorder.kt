package com.multiapp.ui

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent

/**
 * Drag rows up and down inside one Column (checklist items, task steps, tasks in „Eigene Reihenfolge“).
 * Put [reorderArea] on the Column and [reorderRow] on each of its direct children. The Column stays put
 * while rows swap under the finger, so the drag never jumps.
 */
class ReorderState {
    internal val rows = mutableStateMapOf<Int, Pair<Float, Float>>()
    /** Index of the row being dragged, -1 = none. */
    var dragging by mutableIntStateOf(-1)
        internal set

    internal fun indexAt(y: Float): Int {
        if (rows.isEmpty()) return -1
        val sorted = rows.entries.sortedBy { it.key }
        sorted.forEach { (i, r) -> if (y >= r.first && y < r.first + r.second) return i }
        return if (y < sorted.first().value.first) sorted.first().key else sorted.last().key
    }
}

fun Modifier.reorderArea(state: ReorderState, enabled: Boolean, onMove: (from: Int, to: Int) -> Unit): Modifier =
    if (!enabled) this else composed {
        val move by rememberUpdatedState(onMove)
        pointerInput(state) {
            detectDragGestures(
                onDragStart = { o -> state.dragging = state.indexAt(o.y) },
                onDragEnd = { state.dragging = -1 },
                onDragCancel = { state.dragging = -1 },
            ) { change, _ ->
                change.consume()
                val cur = state.dragging
                if (cur < 0) return@detectDragGestures
                val to = state.indexAt(change.position.y)
                if (to >= 0 && to != cur) { move(cur, to); state.dragging = to }
            }
        }
    }

/** Marks row [index] of a [reorderArea]; also forgets rows that are gone. */
fun Modifier.reorderRow(state: ReorderState, index: Int, count: Int): Modifier = onGloballyPositioned { c ->
    state.rows[index] = c.positionInParent().y to c.size.height.toFloat()
    state.rows.keys.filter { it >= count }.forEach { state.rows.remove(it) }
}

/** Moves one element of a list (for the onMove of [reorderArea]). */
fun <T> List<T>.moved(from: Int, to: Int): List<T> =
    if (from !in indices || to !in indices) this else toMutableList().also { it.add(to, it.removeAt(from)) }
