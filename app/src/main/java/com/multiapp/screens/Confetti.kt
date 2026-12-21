package com.multiapp.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import com.multiapp.data.Feel
import kotlin.random.Random

private class Bit(val x: Float, val vx: Float, val vy: Float, val color: Color, val spin: Float, val w: Float)

/** A short burst of confetti over everything (Feel.celebrate). */
@Composable
fun Confetti() {
    val start = Feel.confettiAt
    if (start == 0L) return
    // "Animationen entfernen" on the phone (or Animationen: Aus): no confetti
    if (com.multiapp.ui.Motion.factor(androidx.compose.ui.platform.LocalContext.current) == 0f) { androidx.compose.runtime.SideEffect { Feel.confettiAt = 0L }; return }
    val bits = remember(start) {
        val cs = listOf(0xFFFFD54F, 0xFFFF8A65, 0xFFA5D6A7, 0xFF90CAF9, 0xFFCE93D8, 0xFFF48FB1).map { Color(it) }
        List(90) { Bit(Random.nextFloat(), (Random.nextFloat() - .5f) * .5f, -(.6f + Random.nextFloat() * .7f), cs.random(), Random.nextFloat() * 720f - 360f, 6f + Random.nextFloat() * 8f) }
    }
    var t by remember(start) { mutableFloatStateOf(0f) }
    LaunchedEffect(start) {
        val t0 = withFrameMillis { it }
        while (t < 2.2f) { t = (withFrameMillis { it } - t0) / 1000f }
        Feel.confettiAt = 0L
    }
    Canvas(Modifier.fillMaxSize()) {
        bits.forEach { b ->
            // thrown up from the bottom, falling back with gravity
            val x = (b.x + b.vx * t) * size.width
            val y = size.height * (1f + b.vy * t + .55f * t * t)
            rotate(b.spin * t, Offset(x, y)) {
                drawRect(b.color.copy(alpha = (1f - t / 2.2f).coerceIn(0f, 1f)), Offset(x, y), Size(b.w, b.w * .45f))
            }
        }
    }
}
