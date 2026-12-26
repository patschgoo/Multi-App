package com.multiapp.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.multiapp.data.PhotoSplit
import com.multiapp.data.Store
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

/*
 * Photos by day, week, month, year or as one continuous flow (picked 2026-12-26): the choice in „Ansicht …“, in
 * Einstellungen › Galerie and at the top of the Galerie, and the three helpers that show the date in the flow.
 */

/** How the photos are split here: the open album's own choice ([own]) or the one for all. */
fun photoSplit(own: String? = null): PhotoSplit = Store.prefs.views.split(own)

/** Sets the split where it is chosen: for the album that has its own ([own]), else for all photos. */
fun setPhotoSplit(s: PhotoSplit, own: String? = null) = setViews { withSplit(s, own) }

/** The button at the top: from the flow back to the last split, and the other way round. Returns the new one. */
fun flipPhotoSplit(own: String? = null): PhotoSplit {
    val v = Store.prefs.views
    val next = if (v.split(own) == PhotoSplit.NONE) v.splitLast else PhotoSplit.NONE
    setPhotoSplit(next, own)
    return next
}

/** „Aufteilen nach“: Tage, Wochen, Monate, Jahre, Ohne. */
@Composable
fun SplitRow(own: String? = null) = ChoiceRow(PhotoSplit.entries.map { it.label }, photoSplit(own).ordinal) { setPhotoSplit(PhotoSplit.entries[it], own) }

/** „Datum zeigen“: the three helpers of the flow, each on or off. */
@Composable
fun FlowDateRow() {
    val v = Store.prefs.views
    MultiRow(listOf("Beim Scrollen", "Am Foto", "Griff rechts"), listOf(v.dateScroll, v.datePhoto, v.dateHandle)) { i ->
        setViews { when (i) { 0 -> copy(dateScroll = !dateScroll); 1 -> copy(datePhoto = !datePhoto); else -> copy(dateHandle = !dateHandle) } }
    }
}

/** Like [ChoiceRow], but each one is on or off by itself. */
@Composable
fun MultiRow(options: List<String>, on: List<Boolean>, onFlip: (Int) -> Unit) {
    val group = com.multiapp.ui.rememberFitGroup()
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { i, o ->
            val yes = on[i]
            Surface(checked = yes, onCheckedChange = { onFlip(i) }, modifier = Modifier.weight(1f).heightIn(min = 32.dp),
                shape = MaterialTheme.shapes.small, color = if (yes) cs.secondaryContainer else Color.Transparent,
                contentColor = if (yes) cs.onSecondaryContainer else cs.onSurfaceVariant,
                border = if (yes) null else androidx.compose.foundation.BorderStroke(1.dp, cs.outlineVariant)) {
                Box(Modifier.padding(horizontal = 4.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                    com.multiapp.ui.FitText(if (yes) "✓ $o" else o, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelLarge, group = group)
                }
            }
        }
    }
}

/**
 * Keeps the photos in place when headings come or go ([key] changes): the first photo on the screen stays where it was,
 * otherwise far down the list everything would jump by as many places as there are headings above.
 * [find] gives the new place of a cell by its key; keys that start with "h" are headings.
 */
@Composable
fun KeepPlace(grid: LazyGridState, key: Any, find: (Any) -> Int) {
    val where by rememberUpdatedState(find)
    // read while the old layout still stands
    val old = remember(key) {
        Snapshot.withoutReadObservation {
            if (grid.firstVisibleItemIndex == 0) null
            else grid.layoutInfo.visibleItemsInfo.firstOrNull { !it.key.toString().startsWith("h") }?.let { it.key to it.offset.y }
        }
    }
    LaunchedEffect(key) {
        val (k, y) = old ?: return@LaunchedEffect
        val at = where(k)
        if (at >= 0) grid.scrollToItem(at, -y)
    }
}

/**
 * Over a grid without headings: the month while scrolling and the handle at the right edge. Both go away shortly after.
 * [dayAt] = the day of the cell at that place of the grid, null for what isn't a photo.
 */
@Composable
fun BoxScope.FlowDates(grid: LazyGridState, dayAt: (Int) -> LocalDate?) {
    val v = Store.prefs.views
    if (!v.dateScroll && !v.dateHandle) return
    val day by rememberUpdatedState(dayAt)
    var pulling by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    val moving = grid.isScrollInProgress || pulling
    LaunchedEffect(moving) { if (moving) shown = true else { delay(1200); shown = false } }
    val month by remember(grid) {
        derivedStateOf { grid.layoutInfo.visibleItemsInfo.firstNotNullOfOrNull { day(it.index) }?.let { PhotoSplit.MONTHS.title(PhotoSplit.MONTHS.start(it), it) } }
    }
    if (v.dateScroll) AnimatedVisibility(shown && month != null, Modifier.align(Alignment.TopCenter).padding(top = 10.dp), enter = fadeIn(), exit = fadeOut()) {
        MonthPill(month.orEmpty())
    }
    // short lists need no handle
    val long by remember(grid) { derivedStateOf { grid.layoutInfo.let { it.visibleItemsInfo.isNotEmpty() && it.totalItemsCount > it.visibleItemsInfo.size * 3 } } }
    if (v.dateHandle && long) AnimatedVisibility(shown, Modifier.matchParentSize(), enter = fadeIn(), exit = fadeOut()) {
        FlowHandle(grid, if (v.dateScroll) null else month) { pulling = it }
    }
}

@Composable
private fun MonthPill(text: String) {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface, shadowElevation = 3.dp) {
        Text(text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

private val HANDLE = 56.dp

/** The handle that can be pulled through all photos; [month] stands next to it when nothing else shows the month. */
@Composable
private fun FlowHandle(grid: LazyGridState, month: String?, onPull: (Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    var pull by remember { mutableStateOf(false) }
    var at by remember { mutableFloatStateOf(0f) }
    var job by remember { mutableStateOf<Job?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val way = with(LocalDensity.current) { (maxHeight - HANDLE).toPx() }.coerceAtLeast(1f)
        // how far down the list is, 0 to 1
        val place by remember(grid) {
            derivedStateOf {
                val i = grid.layoutInfo
                val rest = (i.totalItemsCount - i.visibleItemsInfo.size).coerceAtLeast(1)
                (grid.firstVisibleItemIndex.toFloat() / rest).coerceIn(0f, 1f)
            }
        }
        val drag = rememberDraggableState { d ->
            at = (at + d / way).coerceIn(0f, 1f)
            val i = grid.layoutInfo
            val to = if (at >= 1f) i.totalItemsCount - 1 else (at * (i.totalItemsCount - i.visibleItemsInfo.size)).roundToInt()
            job?.cancel()
            job = scope.launch { grid.scrollToItem(to.coerceAtLeast(0)) }
        }
        Row(Modifier.align(Alignment.TopEnd).offset { IntOffset(0, ((if (pull) at else place) * way).roundToInt()) }.clearAndSetSemantics { },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (month != null) MonthPill(month)
            Box(Modifier.size(48.dp, HANDLE).systemGestureExclusion().draggable(drag, Orientation.Vertical, startDragImmediately = true,
                onDragStarted = { at = place; pull = true; onPull(true) }, onDragStopped = { pull = false; onPull(false) }), contentAlignment = Alignment.CenterEnd) {
                Surface(Modifier.size(32.dp, 52.dp), shape = RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50),
                    color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary, shadowElevation = 3.dp) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.UnfoldMore, null, Modifier.size(22.dp)) }
                }
            }
        }
    }
}
