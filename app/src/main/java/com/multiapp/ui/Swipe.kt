package com.multiapp.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Swipes to the left or right that are meant: nothing happens until the finger has gone 28 dp sideways without going up
 * or down, so scrolling with a slanted thumb or a shaky tap never starts one. [onEnd] gets the whole distance.
 */
suspend fun PointerInputScope.clearSwipes(onStart: () -> Unit = {}, onMove: (Float) -> Unit = {}, onCancel: () -> Unit = {}, onEnd: (Float) -> Unit) {
    val start = 28.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val slop = viewConfiguration.touchSlop
        while (true) {
            val e = awaitPointerEvent()
            val c = e.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
            if (!c.pressed || c.isConsumed || e.changes.count { it.pressed } > 1) return@awaitEachGesture
            val d = c.position - down.position
            if (abs(d.y) > slop) return@awaitEachGesture
            if (abs(d.x) >= start) { c.consume(); break }
        }
        onStart()
        var total = 0f
        val done = horizontalDrag(down.id) { c -> total += c.positionChange().x; c.consume(); onMove(total) }
        if (done) onEnd(total) else onCancel()
    }
}

/**
 * A row that can be pulled to the side. The action runs only when the finger lets go after almost half of the width;
 * a quick flick is not enough, and going back before letting go cancels. [behind] (right?, far enough?) is what shows below.
 */
@Composable
fun SwipeRow(toRight: Boolean, toLeft: Boolean, onSwipe: (right: Boolean) -> Unit, modifier: Modifier = Modifier,
    behind: @Composable BoxScope.(right: Boolean, armed: Boolean) -> Unit, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val x = remember { Animatable(0f) }
    var armed by remember { mutableStateOf(false) }
    val act by rememberUpdatedState(onSwipe)
    val ctx = LocalContext.current
    Box(modifier.pointerInput(toRight, toLeft) {
        if (!toRight && !toLeft) return@pointerInput
        fun back() { armed = false; scope.launch { x.animateTo(0f) } }
        clearSwipes(
            onMove = { t ->
                val v = t.coerceIn(if (toLeft) -size.width.toFloat() else 0f, if (toRight) size.width.toFloat() else 0f)
                val far = abs(v) >= minOf(size.width * .45f, 220.dp.toPx())
                if (far != armed) { armed = far; if (far) com.multiapp.data.Feel.tick(ctx) }
                scope.launch { x.snapTo(v) }
            },
            onCancel = ::back,
            onEnd = { t -> val go = armed; back(); if (go) act(t > 0) },
        )
    }) {
        if (x.value != 0f) Box(Modifier.matchParentSize()) { behind(x.value > 0, armed) }
        Box(Modifier.offset { IntOffset(x.value.roundToInt(), 0) }) { content() }
    }
}
