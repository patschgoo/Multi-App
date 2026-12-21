package com.multiapp.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * The four status colours (handling pick 10A), each with a light and a dark value, so a warning banner or an
 * "OK" pill reads well in Hell and Dunkel. Use [fg] for text and icons, [bg] for banners and pill backgrounds.
 */
enum class Status { GUT, ACHTUNG, FEHLER, INFO;

    @Composable
    fun fg(): Color = when (this) {
        GUT -> if (isAppDark()) Color(0xFF7BD88F) else Color(0xFF1E7A3C)
        ACHTUNG -> if (isAppDark()) Color(0xFFFFD166) else Color(0xFF8A5A00)
        FEHLER -> MaterialTheme.colorScheme.error
        INFO -> MaterialTheme.colorScheme.primary
    }

    @Composable
    fun bg(): Color = when (this) {
        GUT -> if (isAppDark()) Color(0xFF1E3A27) else Color(0xFFDDF3E2)
        ACHTUNG -> if (isAppDark()) Color(0xFF3A2F12) else Color(0xFFFFEFC7)
        FEHLER -> MaterialTheme.colorScheme.errorContainer
        INFO -> MaterialTheme.colorScheme.secondaryContainer
    }

    /** Text on [bg]. */
    @Composable
    fun on(): Color = when (this) {
        FEHLER -> MaterialTheme.colorScheme.onErrorContainer
        INFO -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> fg()
    }
}

/** The one folder colour everywhere (Dateien, Netzwerk, Papierkorb, Auswahl). */
val FolderYellow = Color(0xFFF2B134)
