package com.multiapp.screens

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.material.icons.rounded.GridView
import com.multiapp.data.RowArea
import com.multiapp.data.GridArea
import com.multiapp.ui.fileSelected
import com.multiapp.ui.anz

import com.multiapp.ui.rs
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.multiapp.data.ApkOps
import com.multiapp.data.AppItem
import com.multiapp.data.FileOps
import com.multiapp.ui.IconTile
import com.multiapp.ui.Mod
import com.multiapp.ui.ModuleTopBar
import com.multiapp.ui.Nav
import com.multiapp.ui.fmtDate
import com.multiapp.ui.fmtSize
import com.multiapp.ui.toast
import com.multiapp.data.Store
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Download
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val iconCache = HashMap<String, ImageBitmap?>()

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AppsScreen(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val apps by produceState<List<AppItem>?>(null) { value = withContext(Dispatchers.IO) { ApkOps.load(ctx) } }
    var system by remember { mutableStateOf(false) }
    var sort by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<String>()) }
    androidx.activity.compose.BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }
    var detail by remember { mutableStateOf<AppItem?>(null) }
    var busy by remember { mutableStateOf(false) }
    var pickDir by remember { mutableStateOf(false) }
    var viewSheet by remember { mutableStateOf(false) }

    val list = (apps ?: emptyList())
        .filter { it.system == system }
        .filter { query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true) }
        .let { l ->
            when (sort) {
                1 -> l.sortedByDescending { it.size }
                2 -> l.sortedByDescending { it.updated }
                3 -> l.sortedByDescending { it.installed }
                else -> l.sortedBy { it.label.lowercase() }
            }
        }
    val sel = list.filter { it.pkg in selected }

    fun export(items: List<AppItem>, bundle: Boolean = true) {
        busy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { items.map { a -> runCatching { ApkOps.export(ctx, a, bundle) } } }
            busy = false
            val ok = r.count { it.isSuccess }
            toast(ctx, if (ok == items.size) "$ok gesichert in ${ApkOps.targetLabel()}" else "$ok von ${items.size} gesichert")
        }
    }
    fun share(items: List<AppItem>) {
        busy = true
        scope.launch {
            val files = withContext(Dispatchers.IO) { items.mapNotNull { runCatching { ApkOps.shareFile(ctx, it) }.getOrNull() } }
            busy = false
            if (files.isNotEmpty()) FileOps.share(ctx, files)
        }
    }

    Scaffold(
        topBar = {
            if (selected.isNotEmpty()) com.multiapp.ui.SelTopBar(
                selected.size, onClose = { selected = emptySet() },
                onShare = { share(sel); selected = emptySet() },
                onSelectAll = { selected = list.map { it.pkg }.toSet() },
                onRange = { selected = com.multiapp.ui.fillRange(list.map { it.pkg }, selected) },
                onInvert = { selected = list.map { it.pkg }.toSet() - selected },
            ) else ModuleTopBar("Apps sichern", nav, actions = {
                // Sort order as a menu, so the filter row above the list fits on one line
                var sortMenu by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, "Sortieren") }
                    DropdownMenu(sortMenu, { sortMenu = false }) {
                        listOf("Name (A–Z)", "Größe", "Zuletzt aktualisiert", "Zuletzt installiert").forEachIndexed { i, l ->
                            DropdownMenuItem(text = { Text(l) }, onClick = { sort = i; sortMenu = false },
                                trailingIcon = { if (sort == i) Icon(Icons.Rounded.Check, "Ausgewählt") })
                        }
                    }
                }
                // picked 11A: where „APK sichern“ writes to, remembered
                var more by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { more = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                    DropdownMenu(more, { more = false }) {
                        com.multiapp.ui.MenuLine("Ansicht …", Icons.Rounded.GridView) { more = false; viewSheet = true }
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Folder, null) }, text = { Text("Zielordner wählen …") },
                            onClick = { more = false; pickDir = true })
                        if (Store.prefs.apkDir.isNotEmpty()) DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Download, null) },
                            text = { Text("Wieder nach Download/${ApkOps.FOLDER}") },
                            onClick = { more = false; Store.prefs = Store.prefs.copy(apkDir = ""); Store.save(); toast(ctx, "Ziel: Download/${ApkOps.FOLDER}") })
                    }
                }
            })
        },
        bottomBar = {
            // Teilen sits on top like everywhere; the app's own actions below
            if (selected.isNotEmpty()) com.multiapp.ui.SelBar(listOf(
                com.multiapp.ui.SelAction(Icons.Rounded.Unarchive, "APK sichern") { export(sel); selected = emptySet() },
                com.multiapp.ui.SelAction(Icons.Rounded.Info, "App-Info", enabled = sel.size == 1) { ApkOps.appInfo(ctx, sel.first().pkg) },
                com.multiapp.ui.SelAction(Icons.Rounded.Delete, "Deinstallieren", enabled = sel.none { it.system }) { sel.forEach { ApkOps.uninstall(ctx, it.pkg) }; selected = emptySet() },
            ), title = sel.singleOrNull()?.label ?: "${anz(sel.size, "App")}", kind = "apps")
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            // the one search field of the app, always visible here (picked 4A)
            com.multiapp.ui.SearchBox(query, { query = it }, "Apps oder Pakete suchen")
            ChoiceRow(listOf("Benutzer", "System"), if (system) 1 else 0, Modifier.padding(horizontal = 14.dp)) { system = it == 1 }
            if (apps == null || busy) Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            Text("${anz(list.size, "App")} · Tippen für Details, lange drücken zum Auswählen", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            fun tap(a: AppItem) { if (selected.isNotEmpty()) selected = if (a.pkg in selected) selected - a.pkg else selected + a.pkg else detail = a }
            fun hold(a: AppItem) { selected = if (a.pkg in selected) selected - a.pkg else selected + a.pkg }
            when (Store.prefs.views.apps) {
                1 -> PinchGrid(GridArea.APPS) {
                    LazyVerticalGrid(GridCells.Fixed(gridCols(GridArea.APPS)), contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 96.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(list.size, key = { list[it].pkg }) { i -> AppCell(list[i], list[i].pkg in selected, selected.isNotEmpty(), { tap(list[i]) }, { hold(list[i]) }) }
                    }
                }
                2 -> LazyVerticalGrid(GridCells.Fixed(2), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list.size, key = { list[it].pkg }) { i -> AppTile(list[i], list[i].pkg in selected, selected.isNotEmpty(), { tap(list[i]) }, { hold(list[i]) }) }
                }
                else -> PinchRows(RowArea.APPS, Modifier.fillMaxSize()) {
                    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                        items(list, key = { it.pkg }) { a -> AppRow(a, a.pkg in selected, selected.isNotEmpty(), { tap(a) }, { hold(a) }) }
                    }
                }
            }
        }
    }

    if (viewSheet) ViewSheet({ viewSheet = false }) {
        val v = Store.prefs.views
        Label("Apps zeigen als")
        ChoiceRow(listOf("Liste", "Symbole", "Kacheln"), v.apps) { setViews { copy(apps = it) } }
        when (v.apps) { 0 -> RowSizeRow(RowArea.APPS); 1 -> GridNumberRow(GridArea.APPS) }
    }
    if (pickDir) FolderPicker(ApkOps.ownDir()?.takeIf { it.isDirectory } ?: com.multiapp.data.FileOps.root, "Hier sichern", onCancel = { pickDir = false }) { d ->
        pickDir = false
        Store.prefs = Store.prefs.copy(apkDir = d.absolutePath); Store.save()
        toast(ctx, "Ziel: ${ApkOps.targetLabel()}")
    }
    detail?.let { a ->
        com.multiapp.ui.AppSheet(onDismissRequest = { detail = null }, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(a.pkg, 56)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(a.label, style = MaterialTheme.typography.titleLarge)
                        Text(a.pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(12.dp))
                listOf("Version" to a.version, "Größe" to fmtSize(a.size) + if (a.parts > 1) " (${a.parts} Teile)" else "",
                    "Installiert" to fmtDate(a.installed), "Aktualisiert" to fmtDate(a.updated)).forEach { (k, v) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Text(k, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(v)
                    }
                }
                Spacer(Modifier.height(14.dp))
                if (a.splits.isNotEmpty()) {
                    Button(onClick = { export(listOf(a), true); detail = null }, Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Unarchive, null); Spacer(Modifier.width(8.dp)); Text("Als Bundle sichern (.apks)")
                    }
                    OutlinedButton(onClick = { export(listOf(a), false); detail = null }, Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Android, null); Spacer(Modifier.width(8.dp)); Text("Nur Basis-APK (.apk)")
                    }
                } else {
                    Button(onClick = { export(listOf(a), false); detail = null }, Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Unarchive, null); Spacer(Modifier.width(8.dp)); Text("APK sichern")
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(onClick = { share(listOf(a)); detail = null }) { Icon(Icons.Rounded.Share, null); Spacer(Modifier.width(6.dp)); Text("Teilen") }
                    TextButton(onClick = { ApkOps.appInfo(ctx, a.pkg) }) { Icon(Icons.Rounded.Info, null); Spacer(Modifier.width(6.dp)); Text("App-Info") }
                }
                Text("Ziel: ${ApkOps.targetLabel()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** List: icon, name, version and size. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(a: AppItem, on: Boolean, selecting: Boolean, onClick: () -> Unit, onLong: () -> Unit) {
    val row = rowLook(RowArea.APPS)
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLong).fileSelected(on)
            .padding(horizontal = if (on && com.multiapp.ui.listCards()) 8.dp else 16.dp, vertical = row.pad(8)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(a.pkg, row.icon(44).value.toInt())
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = row.title)
            if (!row.compact) Text("${a.version} · ${fmtSize(a.size)}" + if (a.parts > 1) " · ${a.parts} Teile" else "",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        if (row.compact) RowEnd(fmtSize(a.size))
        if (selecting) com.multiapp.ui.SelCircle(on, Modifier.padding(start = 8.dp))
    }
}

/** Symbole: the icon with name and size below; the version comes with a tap. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppCell(a: AppItem, on: Boolean, selecting: Boolean, onClick: () -> Unit, onLong: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(rs(14)).then(if (on) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
        .combinedClickable(onClick = onClick, onLongClick = onLong)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AppIcon(a.pkg, 54)
            Text(a.label, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(fmtSize(a.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        if (selecting) com.multiapp.ui.SelCircle(on, Modifier.align(Alignment.TopEnd).padding(4.dp), 22.dp)
    }
}

/** Kacheln: 2 per row, icon left, name and size beside it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppTile(a: AppItem, on: Boolean, selecting: Boolean, onClick: () -> Unit, onLong: () -> Unit) {
    Surface(shape = rs(16), color = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth().clip(rs(16)).combinedClickable(onClick = onClick, onLongClick = onLong)) {
        Row(Modifier.padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(a.pkg, 40)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(a.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(fmtSize(a.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            if (selecting) com.multiapp.ui.SelCircle(on, Modifier.padding(start = 4.dp), 22.dp)
        }
    }
}

@Composable
internal fun AppIcon(pkg: String, size: Int) {
    val ctx = LocalContext.current
    val bmp by produceState(iconCache[pkg], pkg) {
        if (!iconCache.containsKey(pkg)) {
            value = withContext(Dispatchers.IO) { runCatching { ApkOps.icon(ctx, pkg)?.toBitmap(144, 144)?.asImageBitmap() }.getOrNull() }
            iconCache[pkg] = value
        }
    }
    val b = bmp
    if (b != null) Image(b, null, Modifier.size(size.dp).clip(RoundedCornerShape((size / 4).dp)))
    else IconTile(Icons.Rounded.Android, Mod.APPS.color, size.dp)
}

@Composable
private fun RowScope.Bar(icon: ImageVector, label: String, fit: com.multiapp.ui.FitGroup, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).clip(rs(12)).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val c = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
        Icon(icon, null, tint = c)
        com.multiapp.ui.FitText(label, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelMedium, color = c, fontWeight = FontWeight.Medium, group = fit)
    }
}
