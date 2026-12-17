package com.multiapp.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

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

@Composable
fun MultiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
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
