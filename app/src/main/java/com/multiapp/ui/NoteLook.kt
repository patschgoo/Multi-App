package com.multiapp.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.multiapp.data.Store

/** How a coloured note is drawn: background, text, outline, left stripe, dot before the date. */
data class NoteTone(val bg: Color, val fg: Color, val border: Color?, val stripe: Color?, val dot: Color?, val borderWidth: Float = 1f)

/** Dark shades of the seven note colours (picked 1A, "Dunkel"). */
val NoteDarkColors = listOf(
    Color.Unspecified,
    Color(0xFF3D3619), Color(0xFF1E2F45), Color(0xFF44222F), Color(0xFF1F3A2A),
    Color(0xFF30264A), Color(0xFF44301E), Color(0xFF2D2F36),
)

/** Names of the "Notizfarben im Dunkeln" choices (Look.noteDark): 0 Kräftig, 1 Dunkel, 2 Streifen, 3 Zart (default). */
val NoteDarkNames = listOf("Kräftig", "Dunkel", "Streifen", "Zart")

/**
 * Colours of a note card or the editor page. Light mode keeps the pastels; in dark mode the person's
 * choice in Einstellungen › Aussehen › Notizfarben im Dunkeln applies. [base] is the page colour of an uncoloured note.
 */
@Composable
fun noteTone(color: Int, base: Color, colored: Boolean = color > 0): NoteTone {
    val cs = MaterialTheme.colorScheme
    if (!colored || color !in 1 until NoteColors.size) return NoteTone(base, cs.onSurface, null, null, null)
    val pastel = NoteColors[color]
    if (!isAppDark() || Store.look.noteDark == 0) return NoteTone(pastel, Color(0xFF1A1B21), null, null, null)
    return when (Store.look.noteDark) {
        1 -> NoteTone(NoteDarkColors[color], cs.onSurface, lerp(NoteDarkColors[color], pastel, .35f), null, null)
        2 -> NoteTone(base, cs.onSurface, null, pastel, null)
        else -> NoteTone(lerp(cs.surfaceContainerLow, pastel, .18f), cs.onSurface, pastel.copy(alpha = .55f), null, pastel, 1.5f)
    }
}
