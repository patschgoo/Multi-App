package com.multiapp.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.multiapp.data.AlbumsArrangement
import com.multiapp.data.GridArea
import com.multiapp.data.GridCols
import com.multiapp.data.Store
import com.multiapp.data.TileStyle
import com.multiapp.ui.rs
import kotlinx.coroutines.delay

/*
 * How many tiles go in a row: the number of an area ([gridCols]), two fingers ([PinchGrid]) and the window „Ansicht …“
 * ([ViewSheet]). All three change the same setting, Prefs.gridCols.
 */

/** Sets (or with null: gives back to the app) how many tiles of [key] go in a row. */
fun setGridCols(key: String, n: Int?) = setPrefs(Store.prefs.let { it.copy(gridCols = if (n == null) it.gridCols - key else it.gridCols + (key to n)) })

/** The setting [area] reads here: an album with its own number, else the area. */
fun gridKey(area: GridArea, own: String?): String = own?.takeIf { it in Store.prefs.gridCols } ?: area.key

/** The number of [area] without an own one; the albums' comes from the Kachel-Stil (Seiten › Galerie › Alben). */
private fun standard(area: GridArea): Int = if (area != GridArea.ALBUMS) area.fixed else when (TileStyle.current.albums) {
    AlbumsArrangement.TODAY -> 0; AlbumsArrangement.A -> 3; AlbumsArrangement.C -> 2
}

/** Tiles per row of [area] on this screen; [own] = a key that wins when it has a number (one album). */
@Composable
fun gridCols(area: GridArea, own: String? = null): Int {
    val c = LocalConfiguration.current
    return GridCols.columns(area, c.screenWidthDp, minOf(c.screenWidthDp, c.screenHeightDp), Store.prefs.gridCols[gridKey(area, own)], Store.prefs.gridSize, standard(area))
}

/** The number shown in „Ansicht …“: as held upright, whatever way the phone is turned. */
@Composable
fun gridNumber(area: GridArea, own: String? = null): Int {
    val c = LocalConfiguration.current
    val n = minOf(c.screenWidthDp, c.screenHeightDp)
    return GridCols.columns(area, n, n, Store.prefs.gridCols[gridKey(area, own)], Store.prefs.gridSize, standard(area)).coerceIn(area.min, area.max)
}

/** The tile width [cell] of a grid without an own number, in the size for all grids. */
fun gridCell(cell: Int): Dp = GridCols.cell(cell, Store.prefs.gridSize).dp

/**
 * Two fingers together = 1 (more tiles per row), apart = -1 (fewer), again and again while they move.
 * One finger stays with the list: scrolling, tapping and holding work as always.
 */
fun Modifier.pinchSteps(on: Boolean = true, onStep: (Int) -> Unit): Modifier = if (!on) this else composed {
    val step by rememberUpdatedState(onStep)
    Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var base = 0f
            var two = false
            do {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                val p = e.changes.filter { it.pressed }
                if (p.size >= 2) {
                    two = true
                    val d = (p[0].position - p[1].position).getDistance().coerceAtLeast(1f)
                    when {
                        base == 0f -> base = d
                        d < base * .75f -> { step(1); base = d }
                        d > base * 1.33f -> { step(-1); base = d }
                    }
                } else base = 0f
                // the finger that stays longer must not open or scroll anything
                if (two) e.changes.forEach { it.consume() }
            } while (e.changes.any { it.pressed })
        }
    }
}

/** Something whose size changes with two fingers: [onStep] does the step and returns what to show for a moment (null = at the end). */
@Composable
fun PinchBox(modifier: Modifier = Modifier, on: Boolean = true, onStep: (Int) -> String?, content: @Composable BoxScope.() -> Unit) {
    var pill by remember { mutableStateOf("") }
    var shown by remember { mutableIntStateOf(0) }
    Box(modifier.pinchSteps(on) { d -> onStep(d)?.let { pill = it; shown++ } }) {
        content()
        LaunchedEffect(shown) { if (shown > 0) { delay(1100); shown = 0 } }
        AnimatedVisibility(shown > 0, Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp), enter = fadeIn(), exit = fadeOut()) {
            Surface(shape = rs(18), color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface) {
                Text(pill, Modifier.padding(horizontal = 18.dp, vertical = 9.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * A grid whose number per row changes with two fingers; the new number shows for a moment.
 * [onStep] does the step itself and returns what to show; without it the number of [area] (or [own]) changes.
 */
@Composable
fun PinchGrid(area: GridArea, modifier: Modifier = Modifier, own: String? = null, on: Boolean = true,
              onStep: ((Int) -> String?)? = null, content: @Composable BoxScope.() -> Unit) {
    val now = gridNumber(area, own)
    PinchBox(modifier, on, onStep ?: { d -> GridCols.step(area, now, d)?.let { n -> setGridCols(gridKey(area, own), n); perRow(n) } }, content)
}

fun perRow(n: Int): String = "$n pro Reihe"

/** „Alben pro Reihe“ and its numbers; „Automatisch“ gives an own number back. */
@Composable
fun GridNumberRow(area: GridArea, own: String? = null, onPick: ((Int) -> Unit)? = null) {
    val key = gridKey(area, own)
    val now = gridNumber(area, own)
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(area.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        if (key in Store.prefs.gridCols && own != key) TextButton(onClick = { setGridCols(key, null) }) { Text("Automatisch") }
    }
    ChoiceRow((area.min..area.max).map { "$it" }, now - area.min) { i -> (onPick ?: { setGridCols(key, it) })(area.min + i) }
}

/** ⋮ › „Ansicht …“: from below, with little shade, so the page behind shows every change at once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewSheet(onDismiss: () -> Unit, note: String? = null, content: @Composable ColumnScope.() -> Unit) {
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), showBehind = true) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding()) {
            Text("Ansicht", style = MaterialTheme.typography.titleLarge)
            content()
            if (note != null) Text(note, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** [ViewSheet] of an area that only has a number per row. */
@Composable
fun GridSheet(area: GridArea, where: String, onDismiss: () -> Unit) = ViewSheet(onDismiss, "Gilt nur für $where. Auch mit zwei Fingern: zusammen für mehr, auseinander für weniger.") {
    GridNumberRow(area)
}

/** Einstellungen › Aussehen: one size for all grids; a number chosen in an area wins there. */
@Composable
fun GridSizeRow() {
    val p = Store.prefs
    Label("Größe aller Raster")
    ChoiceRow(listOf("Groß", "Normal", "Klein"), p.gridSize) { setPrefs(Store.prefs.copy(gridSize = it)) }
    Text("Alben, Fotos, Bücher, Musik, Notizen, Dateien, Dokumente und Screenshots: eine Größe für alle. Eine Zahl, die du in einem Bereich unter „Ansicht …“ gewählt hast, gilt dort weiter.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (p.gridCols.isNotEmpty()) TextButton(onClick = { setPrefs(Store.prefs.copy(gridCols = emptyMap())) }) { Text("Eigene Zahlen löschen (${p.gridCols.size})") }
}
