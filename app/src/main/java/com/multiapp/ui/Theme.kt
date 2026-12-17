package com.multiapp.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.multiapp.data.Store

private val Light = lightColorScheme(
    primary = Color(0xFF3755C3),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE1FF),
    onPrimaryContainer = Color(0xFF001356),
    secondaryContainer = Color(0xFFDDE1FF),
    onSecondaryContainer = Color(0xFF001356),
    background = Color(0xFFFBF8FF),
    onBackground = Color(0xFF1A1B21),
    surface = Color(0xFFFBF8FF),
    onSurface = Color(0xFF1A1B21),
    onSurfaceVariant = Color(0xFF45464F),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF4F3FB),
    surfaceContainer = Color(0xFFEFF0FA),
    surfaceContainerHigh = Color(0xFFE9E9F3),
    surfaceContainerHighest = Color(0xFFE3E3ED),
    outline = Color(0xFF757780),
    outlineVariant = Color(0xFFC5C6D0),
    error = Color(0xFFBA1A1A),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFB8C4FF),
    onPrimary = Color(0xFF0A2A86),
    primaryContainer = Color(0xFF1E3DAA),
    onPrimaryContainer = Color(0xFFDDE1FF),
    secondaryContainer = Color(0xFF2C3A75),
    onSecondaryContainer = Color(0xFFDDE1FF),
    background = Color(0xFF121318),
    onBackground = Color(0xFFE3E2E9),
    surface = Color(0xFF121318),
    onSurface = Color(0xFFE3E2E9),
    onSurfaceVariant = Color(0xFFC5C6D0),
    surfaceContainerLowest = Color(0xFF1B1C22),
    surfaceContainerLow = Color(0xFF1E1F25),
    surfaceContainer = Color(0xFF222329),
    surfaceContainerHigh = Color(0xFF2D2E34),
    surfaceContainerHighest = Color(0xFF38393F),
    outline = Color(0xFF8F909A),
    outlineVariant = Color(0xFF45464F),
    error = Color(0xFFFFB4AB),
)

/** Accent colours to pick in Settings › Aussehen (index 0 = the original blue). */
val Accents = listOf(
    "Blau" to Color(0xFF3755C3), "Türkis" to Color(0xFF00838F), "Grün" to Color(0xFF2E7D32), "Gelb" to Color(0xFFB08A00),
    "Orange" to Color(0xFFE65100), "Rot" to Color(0xFFC62828), "Pink" to Color(0xFFC2185B), "Lila" to Color(0xFF6A3FB5),
)

private fun hsl(c: Color): FloatArray { val o = FloatArray(3); ColorUtils.colorToHSL(c.toArgb(), o); return o }
private fun tone(c: Color, l: Float, satMul: Float = 1f): Color {
    val h = hsl(c); h[2] = l; h[1] = (h[1] * satMul).coerceIn(0f, 1f); return Color(ColorUtils.HSLToColor(h))
}

/** Light/dark schemes tinted by [seed]; the neutral surfaces get a faint hint of the accent. */
private fun schemeFor(seed: Color, dark: Boolean, black: Boolean): ColorScheme {
    if (!dark) return Light.copy(
        primary = tone(seed, .45f), onPrimary = Color.White,
        primaryContainer = tone(seed, .91f), onPrimaryContainer = tone(seed, .12f),
        secondaryContainer = tone(seed, .91f, .6f), onSecondaryContainer = tone(seed, .12f),
        background = tone(seed, .985f, .5f), surface = tone(seed, .985f, .5f),
        surfaceContainerLow = tone(seed, .965f, .35f), surfaceContainer = tone(seed, .95f, .35f),
        surfaceContainerHigh = tone(seed, .93f, .3f), surfaceContainerHighest = tone(seed, .91f, .3f),
    )
    val base = Dark.copy(
        primary = tone(seed, .82f), onPrimary = tone(seed, .2f),
        primaryContainer = tone(seed, .36f), onPrimaryContainer = tone(seed, .92f),
        secondaryContainer = tone(seed, .3f, .45f), onSecondaryContainer = tone(seed, .92f),
        background = tone(seed, .075f, .15f), surface = tone(seed, .075f, .15f),
        surfaceContainerLowest = tone(seed, .115f, .12f), surfaceContainerLow = tone(seed, .125f, .12f),
        surfaceContainer = tone(seed, .14f, .12f), surfaceContainerHigh = tone(seed, .19f, .1f),
        surfaceContainerHighest = tone(seed, .23f, .1f),
    )
    return if (!black) base else base.copy(
        background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color(0xFF0B0B0D),
        surfaceContainerLow = Color(0xFF111114), surfaceContainer = Color(0xFF16171A),
    )
}

@Composable
fun MultiTheme(content: @Composable () -> Unit) {
    val s = Store.settings
    val dark = when (s.themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val scheme = if (s.accent == 0 && !s.black) (if (dark) Dark else Light)
    else schemeFor(if (s.accent == Accents.size) Color(s.customAccent) else Accents.getOrElse(s.accent) { Accents[0] }.second, dark, s.black)
    MaterialTheme(colorScheme = scheme, content = content)
}

/** Note card colors (index 0 = default surface). */
val NoteColors = listOf(
    Color.Unspecified,
    Color(0xFFFFF7D6),
    Color(0xFFE3F0FF),
    Color(0xFFFDE7EF),
    Color(0xFFE6F4EA),
    Color(0xFFEFE6FF),
    Color(0xFFFFE8D6),
    Color(0xFFECEEF6),
)
