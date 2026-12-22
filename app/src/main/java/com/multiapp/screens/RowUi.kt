package com.multiapp.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.multiapp.data.RowArea
import com.multiapp.data.RowSize
import com.multiapp.data.ShelfArea
import com.multiapp.data.Store
import com.multiapp.data.Views
import com.multiapp.ui.rs

/*
 * How tall the rows of a list are ([rowLook], two fingers with [PinchRows], [RowSizeRow] in „Ansicht …“) and how big the
 * tiles in the rows you swipe sideways ([shelfWidth], [ShelfRows]). Kept in Prefs.views.
 */

fun setViews(change: Views.() -> Views) = setPrefs(Store.prefs.let { it.copy(views = it.views.change()) })

private val ROW_NAMES = listOf("Kompakt", "Normal", "Groß")

/** The rows of one area: what they measure and whether the second line has room. */
class RowLook(val size: Int) {
    val compact get() = size == RowSize.COMPACT
    val big get() = size == RowSize.BIG

    /** a picture that is [dp] wide in a normal row */
    fun icon(dp: Int): Dp = (dp * RowSize.icon(size)).dp

    /** the space above and below that is [dp] in a normal row */
    fun pad(dp: Int): Dp = (dp * RowSize.pad(size)).dp

    /** the least height of a row that is [dp] in a normal row */
    fun min(dp: Int): Dp = when (size) { RowSize.COMPACT -> 40.dp; RowSize.BIG -> (dp * 1.3f).dp; else -> dp.dp }

    /** Kompakt keeps the text readable, Groß makes the name a little bigger. */
    val title: TextStyle
        @Composable get() = when (size) {
            RowSize.COMPACT -> MaterialTheme.typography.bodyMedium
            RowSize.BIG -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal)
            else -> MaterialTheme.typography.bodyLarge
        }
}

fun rowLook(area: RowArea): RowLook = RowLook(Store.prefs.views.row(area))

/** What stands at the end of a compact row, in place of the second line (size, date, length). */
@Composable
fun RowEnd(text: String) = Text(text, Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)

private fun setRowSize(area: RowArea, n: Int?) = setViews { copy(rows = if (n == null) rows - area.key else rows + (area.key to n)) }

/** A list whose rows change between Kompakt, Normal and Groß with two fingers. */
@Composable
fun PinchRows(area: RowArea, modifier: Modifier = Modifier, on: Boolean = true, content: @Composable BoxScope.() -> Unit) =
    PinchBox(modifier, on, { d -> RowSize.step(Store.prefs.views.row(area), d)?.let { n -> setRowSize(area, n); ROW_NAMES[n] } }, content)

/** „Zeilenhöhe“ of one area for „Ansicht …“. */
@Composable
fun RowSizeRow(area: RowArea) {
    val v = Store.prefs.views
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Zeilenhöhe", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        if (area.key in v.rows) TextButton(onClick = { setRowSize(area, null) }) { Text("Wie alle Listen") }
    }
    ChoiceRow(ROW_NAMES, v.row(area)) { setRowSize(area, it) }
}

/** [ViewSheet] of an area that only has a row height. */
@Composable
fun RowSheet(area: RowArea, onDismiss: () -> Unit) = ViewSheet(onDismiss, ROW_NOTE) { RowSizeRow(area) }

const val ROW_NOTE = "In der Liste ändern zwei Finger die Zeilenhöhe auch direkt: zusammen für mehr Zeilen, auseinander für größere."

/** Einstellungen › Aussehen: the height all lists start with; a height chosen in an area wins there. */
@Composable
fun AllRowsSize() {
    val v = Store.prefs.views
    Label("Zeilenhöhe in Listen")
    ChoiceRow(ROW_NAMES, v.rowSize) { setViews { copy(rowSize = it) } }
    Text("Dateien, Titel, Aufgaben, Notizen, Dokumente, Apps und Termine. Eine Höhe, die du in einem Bereich gewählt hast (zwei Finger oder „Ansicht …“), gilt dort weiter.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (v.rows.isNotEmpty()) TextButton(onClick = { setViews { copy(rows = emptyMap()) } }) { Text("Eigene Höhen löschen (${v.rows.size})") }
}

// ------------------------------------------------------------------------------------------------ sideways rows

/** The width of a tile that is [dp] wide in the middle size. */
fun shelfWidth(area: ShelfArea, dp: Int): Dp = (dp * RowSize.shelf(Store.prefs.views.shelf(area))).dp

fun shelfBig(area: ShelfArea): Boolean = area.key in Store.prefs.views.shelfBig

/** „Reihen“ (Klein, Mittel, Groß) and the newest one big, for „Ansicht …“. [big] says what goes on top. */
@Composable
fun ShelfRows(area: ShelfArea, big: String) {
    val v = Store.prefs.views
    Label("Reihen zum Wischen")
    ChoiceRow(listOf("Klein", "Mittel", "Groß"), v.shelf(area)) { n -> setViews { copy(shelves = shelves + (area.key to n)) } }
    PrefSwitch("Das Neueste groß oben", big, shelfBig(area)) { on -> setViews { copy(shelfBig = if (on) shelfBig + area.key else shelfBig - area.key) } }
}

/** The newest one of an area, big on top: picture, name, how far you are and one button to go on. */
@Composable
fun BigNewest(title: String, sub: String, progress: Float?, button: String, onOpen: () -> Unit, onGo: () -> Unit = onOpen, pic: @Composable () -> Unit) {
    Surface(shape = rs(20), color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = .92f),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).clip(rs(20)).clickable(onClick = onOpen)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box { pic() }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (sub.isNotBlank()) Text(sub, Modifier.padding(top = 3.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (progress != null) LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
                Button(onClick = onGo, modifier = Modifier.padding(top = 12.dp), contentPadding = PaddingValues(start = 12.dp, end = 16.dp)) {
                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(20.dp))
                    Text(button, Modifier.padding(start = 6.dp), maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
