package com.multiapp.screens

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/** Looks of the QR scanner frame (Prefs.qrDesign). Name and a short line shown in the picker. */
val QR_DESIGNS = listOf(
    "Klassisch" to "Ruhiger, runder Rahmen",
    "Ecken" to "Vier Ecken, die leicht atmen",
    "Laser" to "Roter Laser fährt auf und ab",
    "Neon" to "Leuchtender Farbverlauf",
    "Radar" to "Runder Sucher mit Radarstrahl",
    "Bunt" to "Vier Farben wandern im Kreis",
    "Raster" to "Punkte, über die eine Welle läuft",
    "Puls" to "Wellen in deiner Farbe",
    "Pixel" to "Retro wie ein alter Spielautomat",
    "Sucher" to "Kamera-Sucher mit Fokus",
    "Polarlicht" to "Sanftes Farbband zieht durch",
    "Ziel" to "Fadenkreuz, das sich dreht",
)

private val PINK = Color(0xFFFF4F79)
private val CYAN = Color(0xFF3DDCFF)
private val YELLOW = Color(0xFFFFC93C)
private val VIOLET = Color(0xFF8C7CFF)
private val RADAR = Color(0xFF39FF88)
private val RETRO = Color(0xFF7CFF4F)

/** The aiming frame [r] for design [d] at animation phase [t] (0..1, loops). [accent] = the person's colour.
 *  [thick] makes lines thicker, for the small previews. */
fun DrawScope.drawQrFrame(d: Int, r: Rect, t: Float, accent: Color, thick: Float = 1f) {
    val u = r.width / 90f * thick
    val design = d.coerceIn(0, QR_DESIGNS.lastIndex)
    val cr = when (design) { 8, 9 -> 0f; 1, 2, 5 -> 6 * u; else -> 8 * u }
    val circle = design == 4 || design == 11
    val wave = sin(2 * PI * t).toFloat()

    // dark outside, the frame stays clear
    val hole = Path().apply {
        if (circle) addOval(Rect(r.center, r.width / 2)) else addRoundRect(RoundRect(r, CornerRadius(cr)))
    }
    val outside = Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addPath(hole) }
    drawPath(outside, Color.Black.copy(alpha = if (design == 9 || design == 8) .6f else .5f))

    when (design) {
        0 -> drawRoundRect(Color.White, r.topLeft, r.size, CornerRadius(cr), style = Stroke(1.1f * u))
        1 -> {
            val grow = 1.5f * u * wave
            corners(r.inflate(grow), 16 * u + 2 * u * wave, 1.8f * u, cr) { Color.White }
        }
        2 -> {
            corners(r, 14 * u, 1.3f * u, cr) { Color.White }
            val y = r.top + 4 * u + (r.height - 8 * u) * (0.5f - 0.5f * cos(2 * PI * t).toFloat())
            val red = Color(0xFFFF3B30)
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, red.copy(alpha = .35f), Color.Transparent), y - 9 * u, y + 9 * u),
                Offset(r.left + 3 * u, y - 9 * u), Size(r.width - 6 * u, 18 * u))
            drawLine(Brush.horizontalGradient(listOf(Color.Transparent, red, red, Color.Transparent), r.left, r.right),
                Offset(r.left + 3 * u, y), Offset(r.right - 3 * u, y), 0.9f * u, StrokeCap.Round)
        }
        3 -> {
            val h = 360f * t
            val brush = Brush.sweepGradient(listOf(hsv(h), hsv(h + 90), hsv(h + 180), hsv(h + 270), hsv(h)), r.center)
            for (i in 4 downTo 1) drawRoundRect(brush, r.topLeft, r.size, CornerRadius(cr), alpha = .09f, style = Stroke(i * 2.2f * u))
            drawRoundRect(brush, r.topLeft, r.size, CornerRadius(cr), style = Stroke(1.2f * u))
        }
        4 -> {
            val rad = r.width / 2
            drawCircle(RADAR.copy(alpha = .9f), rad, r.center, style = Stroke(1f * u))
            for (f in listOf(.33f, .66f)) drawCircle(RADAR.copy(alpha = .25f), rad * f, r.center, style = Stroke(.5f * u))
            drawLine(RADAR.copy(alpha = .25f), Offset(r.left, r.center.y), Offset(r.right, r.center.y), .5f * u)
            drawLine(RADAR.copy(alpha = .25f), Offset(r.center.x, r.top), Offset(r.center.x, r.bottom), .5f * u)
            val a = 360f * t - 90f
            for (i in 0 until 10) drawArc(RADAR.copy(alpha = .28f * (1 - i / 10f)), a - (i + 1) * 4.5f, 4.6f, true, r.topLeft, r.size)
            val rr = Math.toRadians(a.toDouble())
            drawLine(RADAR, r.center, Offset(r.center.x + rad * cos(rr).toFloat(), r.center.y + rad * sin(rr).toFloat()), .9f * u, StrokeCap.Round)
        }
        5 -> {
            val cols = listOf(PINK, CYAN, YELLOW, VIOLET)
            val step = floor(t * 4).toInt()
            val inset = 1.5f * u * abs(wave)
            corners(r.deflate(inset), 18 * u, 2.2f * u, cr) { i -> cols[(i + step) % 4] }
        }
        6 -> {
            drawRoundRect(Color.White.copy(alpha = .55f), r.topLeft, r.size, CornerRadius(cr), style = Stroke(.7f * u))
            val n = 9
            val gap = r.width / (n + 1)
            val maxD = hypot(r.width / 2, r.height / 2)
            for (x in 1..n) for (y in 1..n) {
                val p = Offset(r.left + x * gap, r.top + y * gap)
                val dist = hypot(p.x - r.center.x, p.y - r.center.y) / maxD
                val v = cos(dist * 2 * PI * 1.5 - 2 * PI * t).toFloat().coerceAtLeast(0f)
                drawCircle(Color.White.copy(alpha = .12f + .7f * v), (0.7f + 0.9f * v) * u, p)
            }
        }
        7 -> {
            for (k in 0 until 2) {
                val p = (t + k * .5f) % 1f
                val g = r.inflate(p * 14 * u)
                drawRoundRect(accent.copy(alpha = (1 - p) * .8f), g.topLeft, g.size, CornerRadius(cr + p * 14 * u), style = Stroke(1.6f * u * (1 - p) + .3f * u))
            }
            drawRoundRect(Color.White, r.topLeft, r.size, CornerRadius(cr), style = Stroke(1.1f * u))
        }
        8 -> {
            val px = 3.2f * u
            val col = RETRO.copy(alpha = if ((t * 4).toInt() % 2 == 0) 1f else .55f)
            // each corner: an L of blocks
            listOf(Triple(r.left, r.top, 1 to 1), Triple(r.right - px, r.top, -1 to 1), Triple(r.left, r.bottom - px, 1 to -1), Triple(r.right - px, r.bottom - px, -1 to -1))
                .forEach { (x, y, dir) ->
                    for (i in 0 until 4) {
                        drawRect(col, Offset(x + dir.first * i * px, y), Size(px * .86f, px * .86f))
                        if (i > 0) drawRect(col, Offset(x, y + dir.second * i * px), Size(px * .86f, px * .86f))
                    }
                }
            // scan lines
            var yy = r.top
            while (yy < r.bottom) { drawLine(RETRO.copy(alpha = .06f), Offset(r.left, yy), Offset(r.right, yy), .4f * u); yy += 2.4f * u }
        }
        9 -> {
            val f = if (t < .2f) 1 - t / .2f else 0f
            val focus = r.deflate(-6 * u * f)
            val col = if (t < .2f) Color.White else YELLOW
            corners(focus, 9 * u, 1f * u, 0f) { col }
            for (i in 1..2) {
                drawLine(Color.White.copy(alpha = .18f), Offset(r.left + r.width * i / 3, r.top), Offset(r.left + r.width * i / 3, r.bottom), .4f * u)
                drawLine(Color.White.copy(alpha = .18f), Offset(r.left, r.top + r.height * i / 3), Offset(r.right, r.top + r.height * i / 3), .4f * u)
            }
            val c = r.center
            drawLine(Color.White, Offset(c.x - 4 * u, c.y), Offset(c.x + 4 * u, c.y), .6f * u)
            drawLine(Color.White, Offset(c.x, c.y - 4 * u), Offset(c.x, c.y + 4 * u), .6f * u)
            if ((t * 2).toInt() % 2 == 0) drawCircle(Color(0xFFFF3B30), 1.6f * u, Offset(r.left + 4 * u, r.top - 5 * u))
        }
        10 -> {
            val shift = r.width * 2 * t
            val brush = Brush.linearGradient(listOf(Color(0xFF00E5A8), Color(0xFF4FC3F7), Color(0xFFB388FF), Color(0xFF00E5A8)),
                start = Offset(r.left - r.width * 2 + shift, r.top), end = Offset(r.left + shift, r.bottom),
                tileMode = androidx.compose.ui.graphics.TileMode.Repeated)
            drawRoundRect(brush, r.topLeft, r.size, CornerRadius(cr), alpha = .14f)
            for (i in 3 downTo 1) drawRoundRect(brush, r.topLeft, r.size, CornerRadius(cr), alpha = .12f, style = Stroke(i * 2.4f * u))
            drawRoundRect(brush, r.topLeft, r.size, CornerRadius(cr), style = Stroke(1.2f * u))
        }
        else -> {
            val rad = r.width / 2
            val c = r.center
            drawCircle(Color.White.copy(alpha = .9f), rad, c, style = Stroke(.8f * u))
            val a = 360f * t
            // four arcs that turn
            for (i in 0 until 4) drawArc(accent, a + i * 90f + 10f, 50f, false, r.topLeft.plus(Offset(-3 * u, -3 * u)),
                Size(r.width + 6 * u, r.height + 6 * u), style = Stroke(1.8f * u, cap = StrokeCap.Round))
            for (i in 0 until 4) {
                val rr = Math.toRadians((i * 90).toDouble())
                val o = Offset(cos(rr).toFloat(), sin(rr).toFloat())
                drawLine(Color.White, c + o * (rad - 6 * u), c + o * (rad + 1 * u), .9f * u)
            }
            val s = rad * (.12f + .03f * wave)
            drawCircle(accent, s, c, style = Stroke(.8f * u))
            drawCircle(accent, .9f * u, c)
        }
    }
}

private fun hsv(h: Float) = Color.hsv(((h % 360f) + 360f) % 360f, .75f, 1f)

/** Four L-shaped corners; [color] gets the corner index 0 top-left, 1 top-right, 2 bottom-right, 3 bottom-left. */
private fun DrawScope.corners(r: Rect, len: Float, w: Float, cr: Float, color: (Int) -> Color) {
    val c = cr.coerceAtMost(len * .7f)
    val l = len.coerceAtMost(r.width / 2)
    fun leg(i: Int, ax: Float, ay: Float, sx: Float, sy: Float) {
        val p = Path().apply {
            moveTo(ax, ay + sy * l)
            lineTo(ax, ay + sy * c)
            quadraticTo(ax, ay, ax + sx * c, ay)
            lineTo(ax + sx * l, ay)
        }
        drawPath(p, color(i), style = Stroke(w, cap = StrokeCap.Round))
    }
    leg(0, r.left, r.top, 1f, 1f)
    leg(1, r.right, r.top, -1f, 1f)
    leg(2, r.right, r.bottom, -1f, -1f)
    leg(3, r.left, r.bottom, 1f, -1f)
}
