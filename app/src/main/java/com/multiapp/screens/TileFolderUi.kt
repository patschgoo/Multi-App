package com.multiapp.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.StartArrangement
import com.multiapp.data.Store
import com.multiapp.data.TileFolder
import com.multiapp.data.TileFolders
import com.multiapp.data.TileStyle
import com.multiapp.ui.Mod
import com.multiapp.ui.ModIcon
import com.multiapp.ui.StyledTile
import com.multiapp.ui.TileLayout
import com.multiapp.ui.rs
import com.multiapp.ui.tint

private fun modsOf(names: List<String>): List<Mod> = names.mapNotNull { n -> Mod.entries.firstOrNull { it.name == n } }

private fun save(l: List<TileFolder>) { Store.settings = Store.settings.copy(folders = l); Store.save() }

/** The symbols of the first four areas as a small grid, in the place of one symbol of the size [s]. */
@Composable
private fun MiniGrid(mods: List<Mod>, s: Dp) {
    val one = (s - 3.dp) / 2
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        mods.take(4).chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { row.forEach { ModIcon(it, one) } } }
    }
}

/** A tile folder on the start page: small symbols, its name and what is in it. Tap opens it. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun FolderTile(p: TileFolders.Cell, lead: Mod, ts: TileStyle, arr: StartArrangement, styled: Boolean, modifier: Modifier, lifted: Boolean, press: Modifier, onClick: () -> Unit) {
    val mods = modsOf(p.members)
    val title = p.folder?.name?.ifBlank { null } ?: lead.title
    val names = mods.joinToString(", ") { it.title }
    if (styled) {
        StyledTile(Icons.Rounded.Folder, lead.tint(), title, modifier, info = names,
            layout = when (arr) { StartArrangement.C -> TileLayout.SIDE; StartArrangement.D -> TileLayout.COLUMN; else -> TileLayout.STACK }, style = ts,
            nameSize = when (arr) { StartArrangement.B -> 17.5.sp; StartArrangement.D -> 15.5.sp; else -> 16.5.sp },
            infoSize = when (arr) { StartArrangement.B -> 14.sp; StartArrangement.A -> 13.sp; else -> 12.5.sp },
            symbolSize = when (arr) { StartArrangement.B -> 32.dp; StartArrangement.C -> 38.dp; StartArrangement.D -> 34.dp; else -> 30.dp },
            pad = when (arr) { StartArrangement.B -> 11.dp; StartArrangement.D -> 9.dp; else -> 10.dp },
            markSize = 84.dp, nameLines = if (arr == StartArrangement.D) 1 else 2, infoLines = if (arr == StartArrangement.B) 4 else 3,
            elevated = lifted, press = press, symbol = { s -> MiniGrid(mods, s) }, onClick = onClick)
        return
    }
    Surface(shape = rs(20), color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = if (lifted) 8.dp else if (Store.look.seeThrough) 0.dp else 1.dp,
        modifier = modifier.clip(rs(20)).combinedClickable(onClick = onClick).then(press)) {
        if (Store.look.homeLayout == 1) Column(Modifier.fillMaxSize().padding(6.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            MiniGrid(mods, 40.dp)
            Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        } else Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            MiniGrid(mods, 38.dp)
            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(names, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The open folder: its areas, tap opens one. The pencil renames it, takes areas out or dissolves it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TileFolderSheet(f: TileFolder, onChange: (TileFolder?) -> Unit, onOpen: (Mod) -> Unit, onDismiss: () -> Unit) {
    var edit by remember { mutableStateOf(false) }
    val mods = modsOf(f.mods)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (edit) OutlinedTextField(f.name, { n ->
                    val now = f.copy(name = n.take(24))
                    save(Store.settings.folders.map { if (it.mods == f.mods) now else it }); onChange(now)
                }, Modifier.weight(1f), singleLine = true, label = { Text("Name des Ordners") })
                else Text(f.name.ifBlank { mods.firstOrNull()?.title.orEmpty() }, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
                if (edit) TextButton(onClick = { edit = false }) { Text("Fertig") }
                else IconButton(onClick = { edit = true }) { Icon(Icons.Rounded.Edit, "Ordner bearbeiten") }
            }
            if (edit) Text("✕ legt eine Kachel zurück auf die Startseite.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            mods.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                    row.forEach { m ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                            Column(Modifier.fillMaxWidth().clip(rs(16)).clickable(enabled = !edit) { onOpen(m) }.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                ModIcon(m, 54.dp)
                                Text(m.title, Modifier.padding(top = 8.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                            }
                            if (edit) Surface(onClick = {
                                val next = TileFolders.remove(Store.settings.folders, m.name)
                                save(next); onChange(next.firstOrNull { it.mods == f.mods - m.name })
                            }, shape = rs(14), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.align(Alignment.TopEnd)) {
                                Icon(Icons.Rounded.Close, "${m.title} herausnehmen", Modifier.padding(5.dp).size(18.dp), tint = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (edit) TextButton(onClick = {
                val before = Store.settings.folders
                save(before.filter { it.mods != f.mods }); onChange(null)
                com.multiapp.ui.Undo.show("Ordner aufgelöst") { save(before) }
            }, modifier = Modifier.padding(top = 10.dp)) { Text("Ordner auflösen") }
        }
    }
}
