package com.multiapp.screens

import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.multiapp.data.Album
import com.multiapp.data.AlbumsArrangement
import com.multiapp.data.GridArea
import com.multiapp.data.GridCols
import com.multiapp.data.Media
import com.multiapp.data.Store
import com.multiapp.data.TileStyle
import com.multiapp.ui.EmptyState
import com.multiapp.ui.Mod
import com.multiapp.ui.anz
import com.multiapp.ui.rs

/** How the albums look now: what „Ansicht …“ says, else what the Kachel-Stil brings (picked rows 2). */
object AlbumLook {
    const val BELOW = 0
    const val ON = 1
    const val LIST = 2
    const val BIG = 3
    const val PLAIN = 4

    val now: Int get() = Store.prefs.albumLook.takeIf { it >= 0 } ?: if (TileStyle.current.albums == AlbumsArrangement.TODAY) BELOW else ON
}

/** A number per row picked by hand; the looks with one album per row give way to one that shows it. */
fun pickAlbumCols(n: Int) {
    val look = if (AlbumLook.now == AlbumLook.LIST || AlbumLook.now == AlbumLook.BIG) AlbumLook.ON else Store.prefs.albumLook
    setPrefs(Store.prefs.let { it.copy(albumLook = look, gridCols = it.gridCols + (GridArea.ALBUMS.key to n)) })
}

/** What can be done with an album (hold it, or ⋮ in the list). */
class AlbumActions(val open: (Album) -> Unit, val hide: (Album) -> Unit, val rename: (Album) -> Unit, val trash: (Album) -> Unit)

/** Galerie › Alben. Always in the „Galerie › Alben“ style, wherever the albums show (Galerie, Dateien › Bilder/Videos, picked 8A). */
@Composable
fun AlbumsTab(albums: List<Album>, all: List<Media>, onOpen: (String) -> Unit, onHide: (Album) -> Unit, onRename: (Album) -> Unit, onTrash: (Album) -> Unit) =
    com.multiapp.ui.InPart(com.multiapp.data.TilePart.ALBUMS) {
        val p = Store.prefs
        val look = AlbumLook.now
        val per = gridCols(GridArea.ALBUMS)
        val now = gridNumber(GridArea.ALBUMS)
        val act = remember(onOpen, onHide, onRename, onTrash) { AlbumActions({ onOpen("album:${it.id}") }, onHide, onRename, onTrash) }
        val wide = LocalConfiguration.current.screenWidthDp >= 600
        val cols = if (look == AlbumLook.LIST || look == AlbumLook.BIG) (if (wide) 2 else 1) else per
        // name below: the gaps from before; name on the picture: those of the Kachel-Stil
        val sp = com.multiapp.ui.tileStyleHere().spacing
        val roomy = look == AlbumLook.BELOW
        val gap = if (roomy) (if (cols > 3) 8 else 12) else sp.gapDp
        val pad = if (roomy) 12 else sp.padDp
        val corner = if (roomy) 14 else sp.corner(14)
        // features rows 5B: pinned albums stay on top, in the chosen order
        val pinned = remember(albums, p.galPins) { albums.filter { it.folder in p.galPins } }
        val rest = remember(albums, p.galPins) { albums.filter { it.folder !in p.galPins } }
        PinchGrid(GridArea.ALBUMS, Modifier.fillMaxSize(), onStep = { d ->
            when (look) {
                AlbumLook.LIST -> null
                AlbumLook.BIG -> if (d > 0) { pickAlbumCols(2); perRow(2) } else null
                else -> GridCols.step(GridArea.ALBUMS, now, d)?.let { n -> pickAlbumCols(n); perRow(n) }
            }
        }) {
            LazyVerticalGrid(GridCells.Fixed(cols), Modifier.fillMaxSize(), contentPadding = PaddingValues(pad.dp),
                horizontalArrangement = Arrangement.spacedBy(gap.dp),
                verticalArrangement = Arrangement.spacedBy(if (look == AlbumLook.LIST) 0.dp else if (roomy) 14.dp else gap.dp)) {
                if (p.albumShortcuts) item(key = "short", span = { GridItemSpan(maxLineSpan) }) {
                    val cuts = listOf(Triple(Icons.Rounded.Star, "Favoriten", "fav"), Triple(Icons.Rounded.Straighten, "Große Dateien", "large"), Triple(Icons.Rounded.Delete, "Papierkorb", "trash"))
                    val high = TileStyle.current.albums == AlbumsArrangement.TODAY && roomy
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (roomy) 8.dp else gap.dp)) {
                        cuts.forEach { (ic, l, to) ->
                            if (high) ShortcutCard(ic, l, Modifier.weight(1f)) { onOpen(to) } else SlimShortcut(ic, l, corner, Modifier.weight(1f)) { onOpen(to) }
                        }
                    }
                }
                if (albums.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(Icons.Rounded.PhotoLibrary, Mod.GALERIE.color, "Keine Alben", if (all.isEmpty()) "Nimm ein Foto auf." else "Alle Ordner sind ausgeblendet (Ordneroptionen).")
                }
                // picked rows 5C: the very first album big, the next ones around it
                var hero = p.albumHero && cols >= 3 && look != AlbumLook.LIST
                fun part(l: List<Album>) {
                    var left = l
                    if (hero && l.size >= 3) {
                        val n = minOf(l.size, 1 + 2 * (cols - 2))
                        item(key = "hero", span = { GridItemSpan(maxLineSpan) }) { AlbumHero(l.take(n), look, cols, gap, if (roomy) 14 else gap, corner, act) }
                        left = l.drop(n)
                        hero = false
                    }
                    items(left, key = { "a${it.id}" }) { a ->
                        if (look == AlbumLook.LIST) AlbumRow(a, act) else AlbumTile(a, look, cols, corner, act, Modifier.fillMaxWidth())
                    }
                }
                if (pinned.isNotEmpty()) item(key = "pinHead", span = { GridItemSpan(maxLineSpan) }) { AlbumHead("Angeheftet", Icons.Rounded.PushPin) }
                part(pinned)
                if (pinned.isNotEmpty() && rest.isNotEmpty()) item(key = "allHead", span = { GridItemSpan(maxLineSpan) }) { AlbumHead("Alle Alben", null) }
                part(rest)
            }
        }
    }

@Composable
private fun AlbumHead(t: String, icon: ImageVector?) {
    val c = if (icon != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(icon, null, Modifier.padding(end = 6.dp).size(16.dp), tint = c)
        Text(t, style = MaterialTheme.typography.titleSmall, color = c, modifier = Modifier.semantics { heading() })
    }
}

private fun countText(a: Album) = if (a.count == 1) "1 Element" else "${anz(a.count, "Element")}"

@Composable
private fun AlbumMenu(open: Boolean, a: Album, act: AlbumActions, close: () -> Unit) {
    DropdownMenu(open, close) {
        val pin = a.folder in Store.prefs.galPins
        com.multiapp.ui.MenuLine(if (pin) "Nicht mehr anheften" else "Anheften", Icons.Rounded.PushPin) {
            close(); setPrefs(Store.prefs.let { it.copy(galPins = if (pin) it.galPins - a.folder else it.galPins + a.folder) })
        }
        com.multiapp.ui.MenuLine("Umbenennen", Icons.Rounded.DriveFileRenameOutline) { close(); act.rename(a) }
        com.multiapp.ui.MenuLine("Ausblenden", Icons.Rounded.VisibilityOff) { close(); act.hide(a) }
        com.multiapp.ui.MenuLine("Ordner in den Papierkorb", Icons.Rounded.Delete) { close(); act.trash(a) }
    }
}

@Composable
private fun CardMark(a: Album, modifier: Modifier) {
    if (!a.folder.startsWith(android.os.Environment.getExternalStorageDirectory().path)) Icon(Icons.Rounded.SdCard,
        "Ordner ist auf SD-Karte oder USB-Stick", tint = Color.White, modifier = modifier.padding(6.dp).size(18.dp))
}

/**
 * One album. [fill]: the picture takes the height it is given (the big one of [AlbumHero]) instead of its own shape.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumTile(a: Album, look: Int, cols: Int, corner: Int, act: AlbumActions, modifier: Modifier, fill: Boolean = false) {
    var menu by remember { mutableStateOf(false) }
    val p = Store.prefs
    val px = if (fill || cols <= 1) 768 else if (cols == 2) 512 else 384
    val type = MaterialTheme.typography
    val nameStyle = when { fill || cols <= 1 -> type.titleMedium; cols == 2 -> type.titleSmall; cols == 3 -> type.labelLarge; else -> type.labelMedium }
    val click = Modifier.combinedClickable(onLongClick = { menu = true }, onLongClickLabel = "Mehr") { act.open(a) }
        // a picture without its name still says it to a screen reader
        .then(if (look == AlbumLook.PLAIN || !p.albumName) Modifier.semantics { contentDescription = a.name } else Modifier)
    if (look == AlbumLook.BELOW) Column(modifier.clip(rs(corner)).then(click)) {
        Box(if (fill) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth().aspectRatio(if (cols <= 1) 2f else 1f)) {
            Thumb(a.cover, px, Modifier.fillMaxSize(), corner = corner)
            CardMark(a, Modifier.align(Alignment.TopStart))
            AlbumMenu(menu, a, act) { menu = false }
        }
        if (p.albumName) Text(a.name, style = nameStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp, start = 2.dp))
        if (p.albumCount) Text(countText(a), style = if (cols > 3) type.labelSmall else type.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 2.dp, top = if (p.albumName) 0.dp else 6.dp))
    } else Box((if (fill) modifier else modifier.aspectRatio(when { look == AlbumLook.PLAIN && cols > 1 -> 1f; cols <= 1 -> 2f; cols == 2 -> 1.25f; else -> .82f }))
        .clip(rs(corner)).then(click)) {
        Thumb(a.cover, px, Modifier.fillMaxSize(), corner = corner)
        if (look != AlbumLook.PLAIN && (p.albumName || p.albumCount)) {
            // dark fade at the bottom so the name stays readable on any picture
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.55f)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)))))
            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 8.dp, vertical = 6.dp)) {
                if (p.albumName) Text(a.name, color = Color.White, style = nameStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (p.albumCount) Text(countText(a), color = Color.White.copy(alpha = 0.8f), style = type.labelSmall, maxLines = 1)
            }
        }
        CardMark(a, Modifier.align(Alignment.TopStart))
        AlbumMenu(menu, a, act) { menu = false }
    }
}

/** The first of [l] over two columns and two rows, the others small beside it. */
@Composable
private fun AlbumHero(l: List<Album>, look: Int, cols: Int, gap: Int, rowGap: Int, corner: Int, act: AlbumActions) {
    val side = cols - 2
    Layout(modifier = Modifier.fillMaxWidth(), content = {
        AlbumTile(l[0], look, cols, corner, act, Modifier.fillMaxSize(), fill = true)
        for (c in 0 until side) Column(verticalArrangement = Arrangement.spacedBy(rowGap.dp)) {
            listOfNotNull(l.getOrNull(1 + c), l.getOrNull(1 + c + side)).forEach { AlbumTile(it, look, cols, corner, act, Modifier.fillMaxWidth()) }
        }
    }) { parts, c ->
        val g = gap.dp.roundToPx()
        val cell = (c.maxWidth - g * (cols - 1)) / cols
        // the small ones say how high the row is, the big one fills it
        val small = parts.drop(1).map { it.measure(Constraints.fixedWidth(cell)) }
        val high = small.maxOf { it.height }
        val big = parts[0].measure(Constraints.fixed(c.maxWidth - (cell + g) * side, high))
        layout(c.maxWidth, high) {
            big.placeRelative(0, 0)
            small.forEachIndexed { k, p -> p.placeRelative(big.width + g + k * (cell + g), 0) }
        }
    }
}

/** An album in the list: small picture, name and number, ⋮ (or hold) for more. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumRow(a: Album, act: AlbumActions) {
    var menu by remember { mutableStateOf(false) }
    val p = Store.prefs
    Row(Modifier.fillMaxWidth().clip(rs(12)).combinedClickable(onLongClick = { menu = true }) { act.open(a) }.padding(start = 4.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Thumb(a.cover, 256, Modifier.size(56.dp), corner = 12)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(a.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (p.albumCount) Text(countText(a), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            AlbumMenu(menu, a, act) { menu = false }
        }
    }
}

/** One slim shortcut (symbol beside the name) for the styled Alben view. */
@Composable
private fun SlimShortcut(icon: ImageVector, label: String, corner: Int, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = rs(corner), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier.height(40.dp)) {
        Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Icon(icon, null, tint = Mod.GALERIE.color, modifier = Modifier.size(18.dp))
            com.multiapp.ui.FitText(label, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun ShortcutCard(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = rs(14), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier.height(64.dp)) {
        Column(Modifier.fillMaxSize().padding(4.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = Mod.GALERIE.color)
            com.multiapp.ui.FitText(label, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Galerie › Alben › ⋮ › „Ansicht …“: number per row, look, order and what is shown (picked rows 1A, 2, 5). */
@Composable
fun AlbumsViewSheet(onDismiss: () -> Unit) = ViewSheet(onDismiss, "Alben anheften: gedrückt halten. Zwei Finger zusammen oder auseinander ändern die Zahl auch direkt.") {
    val p = Store.prefs
    val look = AlbumLook.now
    val single = look == AlbumLook.LIST || look == AlbumLook.BIG
    if (!single) GridNumberRow(GridArea.ALBUMS) { n -> pickAlbumCols(n) }
    Label("Aussehen")
    fun set(i: Int) = setPrefs(Store.prefs.copy(albumLook = i))
    ChoiceRow(listOf("Name darunter", "Name im Bild", "Nur Bilder"), listOf(AlbumLook.BELOW, AlbumLook.ON, AlbumLook.PLAIN).indexOf(look)) { set(listOf(AlbumLook.BELOW, AlbumLook.ON, AlbumLook.PLAIN)[it]) }
    ChoiceRow(listOf("Liste", "Eins groß pro Reihe"), listOf(AlbumLook.LIST, AlbumLook.BIG).indexOf(look)) { set(listOf(AlbumLook.LIST, AlbumLook.BIG)[it]) }
    Label("Sortieren")
    ChoiceRow(listOf("Zuletzt", "A–Z", "Z–A", "Größe", "Anzahl"), p.galSort) { setPrefs(Store.prefs.copy(galSort = it)) }
    if (look != AlbumLook.PLAIN && look != AlbumLook.LIST) PrefSwitch("Name zeigen", null, p.albumName) { setPrefs(Store.prefs.copy(albumName = it)) }
    if (look != AlbumLook.PLAIN) PrefSwitch("Anzahl zeigen", null, p.albumCount) { setPrefs(Store.prefs.copy(albumCount = it)) }
    if (!single && gridNumber(GridArea.ALBUMS) >= 3) PrefSwitch("Erstes Album groß", "Die nächsten stehen klein daneben", p.albumHero) { setPrefs(Store.prefs.copy(albumHero = it)) }
    PrefSwitch("Favoriten, Große Dateien, Papierkorb", "Die drei Knöpfe über den Alben", p.albumShortcuts) { setPrefs(Store.prefs.copy(albumShortcuts = it)) }
}

/** ⋮ › „Ansicht …“ over photos: number per row (also only for the open album), uncut photos, whole months (picked rows 3, 5D). */
@Composable
fun PhotosViewSheet(months: MutableState<Boolean>, album: String?, canMonths: Boolean, onMore: () -> Unit, onDismiss: () -> Unit) =
    ViewSheet(onDismiss, "Zwei Finger zusammen oder auseinander ändern die Zahl auch direkt.") {
        val p = Store.prefs
        val now = gridNumber(GridArea.PHOTOS, album)
        GridNumberRow(GridArea.PHOTOS, album) { n -> months.value = false; setGridCols(gridKey(GridArea.PHOTOS, album), n) }
        if (album != null) PrefSwitch("Eigene Zahl für dieses Album", "Die anderen Alben und alle Fotos bleiben, wie sie sind", album in p.gridCols) { on ->
            setGridCols(album, if (on) now else null)
        }
        // picked flow 2C, 4D and 2A of the second page: the split, and its helpers only when they do something
        if (canMonths) {
            Label("Aufteilen nach")
            SplitRow(album)
            if (album != null) PrefSwitch("Eigene Aufteilung für dieses Album", "Die anderen Alben und alle Fotos bleiben, wie sie sind", album in p.views.albumSplit) { on ->
                setViews { copy(albumSplit = if (on) albumSplit + (album to split(album)) else albumSplit - album) }
            }
            if (photoSplit(album) == com.multiapp.data.PhotoSplit.NONE) {
                Label("Datum zeigen")
                FlowDateRow()
            }
        }
        PrefSwitch("Ganze Fotos", "Nichts wird zum Quadrat abgeschnitten: breite Fotos bleiben breit, hohe bleiben hoch", p.galWhole) { setPrefs(Store.prefs.copy(galWhole = it)) }
        if (canMonths) PrefSwitch("Ganze Monate", "Winzige Bilder, um schnell weit zurück zu springen. Ein Tipp geht zu diesem Foto. Kommt auch nach 6 pro Reihe, wenn du die Finger weiter zusammenziehst.",
            months.value) { months.value = it }
        if (album == null && p.galVideoRow) ShelfRows(com.multiapp.data.ShelfArea.GALLERY, "Das neueste Video über die ganze Breite")
        if (canMonths) Row(Modifier.fillMaxWidth().clip(rs(8)).clickable(onClick = onMore).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Mehr in den Galerie-Einstellungen", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.primary)
        }
    }
