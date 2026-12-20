package com.multiapp.ui

import androidx.compose.ui.unit.sp

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.StarHalf
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * One way to select in every area (lists select on long-press, then more taps add more):
 * the top bar always has the same order (Favorit where the area has favourites, Teilen, Alle auswählen, Papierkorb, ⋮),
 * the bottom bar has up to three main actions for what is selected plus „Mehr“ (a sheet with one-line rows),
 * every row shows a circle while something is selected, and deleting shows „Rückgängig“.
 */
/** [key] names the action for „Leiste anpassen“; [enabled] false = it doesn't fit what is selected, so the bar leaves it out (picked 5A). */
class SelAction(val icon: ImageVector, val label: String, val enabled: Boolean = true, val key: String = label, val onClick: () -> Unit)

/**
 * The selection top bar. [fav] null = the area has no favourites; [menu] fills the ⋮ (always there, so it never moves).
 * [onDelete] null hides the bin (e.g. in a Papierkorb, where restore and delete forever come in [extra]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelTopBar(
    count: Int, onClose: () -> Unit,
    fav: Boolean? = null, onFav: (() -> Unit)? = null,
    /** some picked items are favourites, some not: a half star (picked 10A); a tap makes all of them favourites */
    favMixed: Boolean = false,
    onShare: (() -> Unit)? = null, shareEnabled: Boolean = true,
    onSelectAll: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    extra: @Composable () -> Unit = {},
    onInvert: (() -> Unit)? = null,
    menu: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null,
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Auswahl aufheben") } },
        // one medium size everywhere (picked 2C), so it doesn't jump between areas with more or fewer icons
        title = { FitText("$count ausgewählt", style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp), textAlign = androidx.compose.ui.text.style.TextAlign.Start) },
        actions = {
            if (fav != null && onFav != null) IconButton(onClick = onFav) {
                Icon(if (fav) Icons.Rounded.Star else if (favMixed) Icons.Rounded.StarHalf else Icons.Rounded.StarBorder,
                    if (fav) "Aus Favoriten entfernen" else "Zu Favoriten",
                    tint = if (fav || favMixed) Color(0xFFF6C344) else androidx.compose.material3.LocalContentColor.current)
            }
            if (onShare != null) IconButton(onClick = onShare, enabled = shareEnabled) { Icon(Icons.Rounded.Share, "Teilen") }
            if (onSelectAll != null) IconButton(onClick = onSelectAll) { Icon(Icons.Rounded.SelectAll, "Alle auswählen") }
            extra()
            if (onDelete != null) IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, "In den Papierkorb") }
            // the ⋮ is always there (picked 12A), at least with „Auswahl umkehren“
            if (menu != null || onInvert != null) Box {
                var open by remember { mutableStateOf(false) }
                IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                DropdownMenu(open, { open = false }) {
                    if (onInvert != null) MenuLine("Auswahl umkehren", Icons.Rounded.FlipToBack) { open = false; onInvert() }
                    if (menu != null) menu { open = false }
                }
            }
        },
    )
}

/** The bottom bar: the first three [actions] as buttons of the same width, the rest under „Mehr“ (a sheet titled [title]). */
@Composable
fun SelBar(actions: List<SelAction>, title: String = "", modifier: Modifier = Modifier, kind: String? = null) {
    // only what fits the selection; the person's own front three for this kind first (Leiste anpassen, picked 4C)
    val avail = actions.filter { it.enabled }
    if (avail.isEmpty()) return
    var more by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf(false) }
    val own = kind?.let { com.multiapp.data.Store.prefs.selBars[it] }
    val ordered = if (own != null) own.mapNotNull { k -> avail.firstOrNull { it.key == k } } + avail.filter { it.key !in own } else avail
    val shown = if (ordered.size <= 4) ordered else ordered.take(3)
    val rest = if (ordered.size <= 4) emptyList() else ordered.drop(3)
    val group = rememberFitGroup()
    val long: (() -> Unit)? = if (kind != null) ({ edit = true }) else null
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceAround) {
            shown.forEach { a -> SelBarButton(a.icon, a.label, Modifier.weight(1f), true, group, long, a.onClick) }
            if (rest.isNotEmpty()) SelBarButton(Icons.Rounded.MoreHoriz, "Mehr", Modifier.weight(1f), true, group, long) { more = true }
        }
    }
    if (more) MoreSheet(title, rest + listOfNotNull(if (kind != null) SelAction(Icons.Rounded.Tune, "Leiste anpassen …") { edit = true } else null)) { more = false }
    if (edit && kind != null) BarEditDialog(kind, ordered) { edit = false }
}

/** Long-press on the bar (or Mehr › Leiste anpassen): which three stand in front for this kind of selection. */
@Composable
private fun BarEditDialog(kind: String, actions: List<SelAction>, onDismiss: () -> Unit) {
    val first = actions.take(if (actions.size <= 4) 4 else 3).map { it.key }
    val picks = remember { androidx.compose.runtime.mutableStateListOf<String>().apply { addAll(first.take(3)) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Leiste anpassen") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Bis zu drei Aktionen vorne, der Rest steht unter „Mehr“. Gilt für diese Art von Auswahl hier.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                actions.forEach { a ->
                    val i = picks.indexOf(a.key)
                    Row(Modifier.fillMaxWidth().clip(rs(10)).clickable {
                        if (i >= 0) picks.remove(a.key) else if (picks.size < 3) picks.add(a.key)
                    }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(a.icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(a.label, Modifier.weight(1f).padding(start = 14.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (i >= 0) Box(Modifier.size(24.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelMedium)
                        } else Box(Modifier.size(24.dp).clip(CircleShape).border(2.dp, MaterialTheme.colorScheme.outline, CircleShape))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = {
            val p = com.multiapp.data.Store.prefs
            com.multiapp.data.Store.prefs = p.copy(selBars = p.selBars + (kind to picks.toList())); com.multiapp.data.Store.save(); onDismiss()
        }) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = {
            val p = com.multiapp.data.Store.prefs
            com.multiapp.data.Store.prefs = p.copy(selBars = p.selBars - kind); com.multiapp.data.Store.save(); onDismiss()
        }) { Text("Standard") } },
    )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SelBarButton(icon: ImageVector, label: String, modifier: Modifier, enabled: Boolean, group: FitGroup, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    val c = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = .38f)
    Column(modifier.clip(rs(12)).combinedClickable(enabled = enabled, onLongClick = onLong, onClick = onClick).padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = c)
        FitText(label, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.labelMedium, color = c, group = group)
    }
}

/** „Mehr“: a sheet that opens fully, one-line rows with symbol and name, the selection's name on top. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreSheet(title: String, actions: List<SelAction>, onDismiss: () -> Unit) {
    val st = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = st, containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
            if (title.isNotBlank()) Text(title, Modifier.padding(start = 4.dp, bottom = 6.dp), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            actions.filter { it.enabled }.forEach { a ->
                val c = if (a.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = .38f)
                Row(Modifier.fillMaxWidth().clip(rs(10)).clickable(enabled = a.enabled) { onDismiss(); a.onClick() }.padding(horizontal = 4.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(a.icon, null, Modifier.size(22.dp), tint = if (a.enabled) MaterialTheme.colorScheme.onSurfaceVariant else c)
                    Text(a.label, Modifier.padding(start = 16.dp), color = c, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The round mark on every row while something is selected: empty, or filled with a tick. */
@Composable
fun SelCircle(selected: Boolean, modifier: Modifier = Modifier, size: Dp = 24.dp, onDark: Boolean = false) {
    if (selected) Box(modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Check, "Ausgewählt", Modifier.size(size * .72f), tint = MaterialTheme.colorScheme.onPrimary)
    } else Box(modifier.size(size).clip(CircleShape).then(if (onDark) Modifier.background(Color.Black.copy(alpha = .25f)) else Modifier)
        .border(2.dp, if (onDark) Color.White else MaterialTheme.colorScheme.outline, CircleShape))
}

/** „In den Papierkorb gelegt · Rückgängig“ over every screen. */
object Undo {
    class Item(val text: String, val undo: () -> Unit, val id: Long = System.nanoTime())
    var current by mutableStateOf<Item?>(null)
        private set

    fun show(text: String, undo: () -> Unit) { current = Item(text, undo) }
    fun dismiss() { current = null }
}

/** Shown by the app's root, above bottom bars. */
@Composable
fun UndoHost() {
    val it = Undo.current ?: return
    LaunchedEffect(it.id) { delay(6000); if (Undo.current?.id == it.id) Undo.dismiss() }
    Box(Modifier.fillMaxSize().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 84.dp), contentAlignment = Alignment.BottomCenter) {
        Surface(shape = rs(8), color = MaterialTheme.colorScheme.inverseSurface, shadowElevation = 6.dp) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(it.text, Modifier.weight(1f).padding(vertical = 12.dp), color = MaterialTheme.colorScheme.inverseOnSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                TextButton(onClick = { Undo.dismiss(); it.undo() }) { Text("Rückgängig", color = MaterialTheme.colorScheme.inversePrimary) }
            }
        }
    }
}

/** Files into the Papierkorb in the background, then „Rückgängig“ (puts them back where they were). */
fun trashWithUndo(ctx: android.content.Context, files: List<java.io.File>, after: () -> Unit = {}) {
    val paths = files.map { it.absolutePath }
    val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main)
    scope.launch {
        val n = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            files.count { runCatching { com.multiapp.data.FileOps.moveToTrash(ctx, it) }.getOrDefault(false) }
        }
        after()
        if (n == 0) { toast(ctx, "Konnte nicht in den Papierkorb legen"); return@launch }
        Undo.show(if (n == 1) "In den Papierkorb gelegt" else "$n Elemente in den Papierkorb gelegt") {
            scope.launch {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.multiapp.data.FileTrash.restorePaths(ctx, paths) }
                after()
            }
        }
    }
}

/** The one question before deleting, where an area asks (Galerie, Dokumente). */
@Composable
fun TrashAskDialog(count: Int, onDismiss: () -> Unit, onOk: () -> Unit) =
    ConfirmDialog("In den Papierkorb?", if (count == 1) "1 Element wird in den Papierkorb gelegt. Du kannst es dort wiederherstellen."
        else "$count Elemente werden in den Papierkorb gelegt. Du kannst sie dort wiederherstellen.", "Papierkorb", onDismiss, onOk)

/** A picked tile gets smaller with round corners (the Galerie's way), the same in every grid. */
@Composable
fun SelShrink(sel: Boolean, modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    val pad by androidx.compose.animation.core.animateDpAsState(if (sel) 9.dp else 0.dp, label = "selShrink")
    Box(modifier.padding(pad).clip(androidx.compose.foundation.shape.RoundedCornerShape(if (sel) 10.dp else 0.dp)), content = content)
}

/**
 * A filter chip that also takes a long-press (folders, lists, shelves: long-press = their menu).
 * Looks like Material's FilterChip; [menu] is shown anchored to the chip.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun LongChip(
    selected: Boolean, label: String, onLong: (() -> Unit)? = null,
    leading: ImageVector? = null,
    menu: @Composable () -> Unit = {},
    onClick: () -> Unit,
) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
    Box {
        Surface(
            shape = shape,
            color = if (selected) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent,
            contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.height(32.dp).clip(shape).combinedClickable(onClick = onClick, onLongClick = onLong),
        ) {
            Row(Modifier.padding(start = if (selected || leading != null) 8.dp else 16.dp, end = 16.dp).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                val ic = if (selected) Icons.Rounded.Check else leading
                if (ic != null) { Icon(ic, null, Modifier.size(18.dp)); androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp)) }
                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
        menu()
    }
}
