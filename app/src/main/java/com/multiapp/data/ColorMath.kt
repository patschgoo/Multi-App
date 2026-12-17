package com.multiapp.data

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** Colour maths for the theme, kept free of Android so it can be tested: HSL as in androidx ColorUtils, WCAG contrast. */
object ColorMath {
    fun toHsl(argb: Int): FloatArray {
        val r = (argb shr 16 and 0xFF) / 255f; val g = (argb shr 8 and 0xFF) / 255f; val b = (argb and 0xFF) / 255f
        val max = maxOf(r, g, b); val min = minOf(r, g, b); val d = max - min
        val l = (max + min) / 2f
        var h: Float; val s: Float
        if (max == min) { h = 0f; s = 0f } else {
            h = when (max) { r -> ((g - b) / d) % 6f; g -> (b - r) / d + 2f; else -> (r - g) / d + 4f }
            s = d / (1f - abs(2f * l - 1f))
        }
        h = (h * 60f) % 360f; if (h < 0) h += 360f
        return floatArrayOf(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    fun fromHsl(hsl: FloatArray): Int {
        val h = hsl[0]; val s = hsl[1]; val l = hsl[2]
        val c = (1f - abs(2f * l - 1f)) * s; val m = l - .5f * c; val x = c * (1f - abs((h / 60f % 2f) - 1f))
        val (r, g, b) = when ((h / 60f).toInt()) {
            0 -> Triple(c + m, x + m, m); 1 -> Triple(x + m, c + m, m); 2 -> Triple(m, c + m, x + m)
            3 -> Triple(m, x + m, c + m); 4 -> Triple(x + m, m, c + m); else -> Triple(c + m, m, x + m)
        }
        fun ch(v: Float) = (v * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }

    /** [argb] with HSL lightness [l] and saturation multiplied by [satMul] (the theme's tone rule). */
    fun tone(argb: Int, l: Float, satMul: Float = 1f): Int {
        val h = toHsl(argb); h[2] = l.coerceIn(0f, 1f); h[1] = (h[1] * satMul).coerceIn(0f, 1f); return fromHsl(h)
    }

    fun luminance(argb: Int): Double {
        fun lin(c: Int): Double { val v = c / 255.0; return if (v <= .04045) v / 12.92 else ((v + .055) / 1.055).pow(2.4) }
        return .2126 * lin(argb shr 16 and 0xFF) + .7152 * lin(argb shr 8 and 0xFF) + .0722 * lin(argb and 0xFF)
    }

    fun contrast(a: Int, b: Int): Double {
        val x = luminance(a) + .05; val y = luminance(b) + .05
        return if (x > y) x / y else y / x
    }

    /**
     * [seed] at lightness [start]; if text in colour [on] does not reach [min] contrast on it, the lightness is moved
     * step by step (darker when [darker], else lighter) until it does.
     */
    fun readableTone(seed: Int, start: Float, on: Int, darker: Boolean = true, min: Double = 4.5, satMul: Float = 1f): Int {
        var l = start
        var c = tone(seed, l, satMul)
        while (contrast(on, c) < min && l > 0f && l < 1f) {
            l = if (darker) (l - .01f).coerceAtLeast(0f) else (l + .01f).coerceAtMost(1f)
            c = tone(seed, l, satMul)
        }
        return c
    }
}
