package com.multiapp.screens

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
import androidx.compose.material3.ModalBottomSheet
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
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                placeholder = { Text("Apps oder Pakete suchen") }, singleLine = true, shape = rs(28),
                leadingIcon = { Icon(Icons.Rounded.Search, null) })
            ChoiceRow(listOf("Benutzer", "System"), if (system) 1 else 0, Modifier.padding(horizontal = 14.dp)) { system = it == 1 }
            if (apps == null || busy) Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            Text("${anz(list.size, "App")} · Tippen für Details, lange drücken zum Auswählen", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                items(list, key = { it.pkg }) { a ->
                    val on = a.pkg in selected
                    Row(
                        Modifier.fillMaxWidth()
                            .combinedClickable(
                                onClick = { if (selected.isNotEmpty()) { selected = if (on) selected - a.pkg else selected + a.pkg } else { detail = a } },
                                onLongClick = { selected = if (on) selected - a.pkg else selected + a.pkg },
                            )
                            .fileSelected(on)
                            .padding(horizontal = if (on && com.multiapp.ui.listCards()) 8.dp else 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(a.pkg, 44)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${a.version} · ${fmtSize(a.size)}" + if (a.parts > 1) " · ${a.parts} Teile" else "",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        if (selected.isNotEmpty()) com.multiapp.ui.SelCircle(on)
                    }
                }
            }
        }
    }

    if (pickDir) FolderPicker(ApkOps.ownDir()?.takeIf { it.isDirectory } ?: com.multiapp.data.FileOps.root, "Hier sichern", onCancel = { pickDir = false }) { d ->
        pickDir = false
        Store.prefs = Store.prefs.copy(apkDir = d.absolutePath); Store.save()
        toast(ctx, "Ziel: ${ApkOps.targetLabel()}")
    }
    detail?.let { a ->
        ModalBottomSheet(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f), onDismissRequest = { detail = null }, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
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

@Composable
private fun AppIcon(pkg: String, size: Int) {
    val ctx = LocalContext.current
    val bmp by produceState(iconCache[pkg], pkg) {
        if (!iconCache.containsKey(pkg)) {
            value = withContext(Dispatchers.IO) { runCatching { ApkOps.icon(ctx, pkg)?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull() }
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
