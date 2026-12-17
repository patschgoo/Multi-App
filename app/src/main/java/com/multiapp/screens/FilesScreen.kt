package com.multiapp.screens

import android.content.Intent
import android.net.Uri
import android.os.StatFs
import android.provider.Settings as SysSettings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.multiapp.data.ArchiveJob
import com.multiapp.data.ArchiveOps
import com.multiapp.data.FileOps
import com.multiapp.data.Kind
import com.multiapp.data.Store
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.IconTile
import com.multiapp.ui.Mod
import com.multiapp.ui.ModuleTopBar
import com.multiapp.ui.Nav
import com.multiapp.ui.fmtDate
import com.multiapp.ui.fmtSize
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.material3.FilterChip
import androidx.compose.material.icons.rounded.Insights

private sealed class FView {
    data object Home : FView()
    data class Dir(val dir: File) : FView()
    data class Cat(val kind: Kind, val title: String) : FView()
    data object Trash : FView()
    data object Analysis : FView()
}

fun kindIcon(k: Kind): Pair<ImageVector, Color> = when (k) {
    Kind.IMAGE -> Icons.Rounded.Image to Color(0xFFE8823A)
    Kind.VIDEO -> Icons.Rounded.Movie to Color(0xFFE04F5F)
    Kind.AUDIO -> Icons.Rounded.MusicNote to Color(0xFF9C5FC9)
    Kind.DOC -> Icons.Rounded.Description to Color(0xFF4B9E4F)
    Kind.ARCHIVE -> Icons.Rounded.FolderZip to Mod.ARCHIVE.color
    Kind.APK -> Icons.Rounded.Android to Mod.APPS.color
    Kind.OTHER -> Icons.Rounded.InsertDriveFile to Color(0xFF8D93A8)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var view by remember { mutableStateOf<FView>(FView.Home) }
    var selected by remember { mutableStateOf(setOf<File>()) }
    var clip by remember { mutableStateOf<Pair<List<File>, Boolean>?>(null) } // files, move
    var refresh by remember { mutableIntStateOf(0) }
    var access by remember { mutableStateOf(FileOps.hasAccess()) }
    var newFolder by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf<File?>(null) }
    var pack by remember { mutableStateOf<List<File>?>(null) }
    var confirmTrash by remember { mutableStateOf(false) }
    var emptyTrash by remember { mutableStateOf(false) }

    // re-check the all-files permission when coming back from Settings
    val owner = LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { access = FileOps.hasAccess(); refresh++ } }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    var scanning by remember { mutableStateOf(false) }
    var browse by remember { mutableStateOf<File?>(null) }
    LaunchedEffect(nav.pending) {
        nav.take()?.let { a ->
            if (a.startsWith("dir:")) view = FView.Dir(File(a.removePrefix("dir:")))
            if (a == "scan") scanning = true
        }
    }
    browse?.let { f ->
        ArchiveBrowser(f, onClose = { browse = null }) { dir -> browse = null; refresh++; view = FView.Dir(dir) }
        return
    }
    if (scanning) {
        ScanScreen(onClose = { scanning = false }) { f ->
            scanning = false
            refresh++
            if (f != null) view = FView.Dir(f.parentFile ?: FileOps.root)
        }
        return
    }

    fun up() {
        when (val v = view) {
            is FView.Dir -> {
                val p = v.dir.parentFile
                view = if (v.dir == FileOps.root || p == null || !p.absolutePath.startsWith(FileOps.root.absolutePath)) FView.Home else FView.Dir(p)
            }
            FView.Home -> nav.home()
            else -> view = FView.Home
        }
    }
    BackHandler(enabled = selected.isNotEmpty() || view != FView.Home) {
        if (selected.isNotEmpty()) selected = emptySet() else up()
    }

    fun openFile(f: File) {
        when {
            f.isDirectory -> view = FView.Dir(f)
            ArchiveOps.isArchive(f) || f.extension.lowercase() == "apk" -> browse = f
            !FileOps.open(ctx, f) -> toast(ctx, "Keine App zum Öffnen von .${f.extension} gefunden")
        }
    }

    val title = when (val v = view) {
        FView.Home -> "Dateien"
        is FView.Dir -> if (v.dir == FileOps.root) "Interner Speicher" else v.dir.name
        is FView.Cat -> v.title
        FView.Trash -> "Papierkorb"
        FView.Analysis -> "Speicheranalyse"
    }

    Scaffold(
        topBar = {
            if (selected.isNotEmpty()) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    navigationIcon = { IconButton(onClick = { selected = emptySet() }) { Icon(Icons.Rounded.Close, "Auswahl aufheben") } },
                    title = { Text("${selected.size} ausgewählt") },
                    actions = {
                        val v = view
                        if (v is FView.Dir) IconButton(onClick = { selected = FileOps.list(v.dir).toSet() }) { Icon(Icons.Rounded.SelectAll, "Alle auswählen") }
                        if (view != FView.Trash) {
                            IconButton(onClick = { FileOps.share(ctx, selected.filter { it.isFile }) }, enabled = selected.any { it.isFile }) { Icon(Icons.Rounded.Share, "Teilen") }
                            IconButton(onClick = { confirmTrash = true }) { Icon(Icons.Rounded.Delete, "In den Papierkorb") }
                        }
                    },
                )
            } else ModuleTopBar(title, nav, onBack = { up() })
        },
        bottomBar = {
            if (selected.isNotEmpty() && view != FView.Trash) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceAround) {
                        BarBtn(Icons.Rounded.ContentCopy, "Kopieren") { clip = selected.toList() to false; selected = emptySet() }
                        BarBtn(Icons.Rounded.ContentCut, "Verschieben") { clip = selected.toList() to true; selected = emptySet() }
                        BarBtn(Icons.Rounded.FolderZip, "Packen") { pack = selected.toList(); selected = emptySet() }
                        if (selected.size == 1) BarBtn(Icons.Rounded.DriveFileRenameOutline, "Umbenennen") { rename = selected.first(); selected = emptySet() }
                    }
                }
            } else if (clip != null && view is FView.Dir) {
                val dir = (view as FView.Dir).dir
                Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
                    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${clip!!.first.size} Elemente ${if (clip!!.second) "verschieben" else "kopieren"}", Modifier.weight(1f))
                        TextButton(onClick = { clip = null }) { Text("Abbrechen") }
                        Button(onClick = {
                            val (files, move) = clip!!
                            clip = null
                            scope.launch {
                                val n = withContext(Dispatchers.IO) { FileOps.paste(files, dir, move) }
                                toast(ctx, "$n Elemente eingefügt"); refresh++
                            }
                        }) { Icon(Icons.Rounded.ContentPaste, null); Spacer(Modifier.width(6.dp)); Text("Hier einfügen") }
                    }
                }
            }
        },
        floatingActionButton = {
            if (view is FView.Dir && selected.isEmpty() && clip == null) FloatingActionButton(onClick = { newFolder = true }) {
                Icon(Icons.Rounded.CreateNewFolder, "Neuer Ordner")
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (!access) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Für den Dateimanager braucht die App Zugriff auf alle Dateien.")
                        Button(modifier = Modifier.padding(top = 8.dp), onClick = {
                            runCatching {
                                ctx.startActivity(Intent(SysSettings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}")))
                            }.onFailure { ctx.startActivity(Intent(SysSettings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                        }) { Text("Zugriff erlauben") }
                    }
                }
            }
            if (ArchiveJob.running) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(ArchiveJob.title, style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(progress = { ArchiveJob.progress }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                }
            }
            when (val v = view) {
                FView.Home -> FilesHome(refresh, access, onDir = { view = FView.Dir(it) }, onCat = { k, t -> view = FView.Cat(k, t) },
                    onApps = { nav.open(Mod.APPS) }, onTrash = { view = FView.Trash }, onFile = { openFile(it) }, onAnalysis = { view = FView.Analysis },
                    onScan = { scanning = true }, onScans = { view = FView.Dir(com.multiapp.data.scan.Pipeline.scansDir.apply { mkdirs() }) })
                FView.Analysis -> StorageAnalysis(refresh, onFile = { openFile(it) }) { refresh++ }
                is FView.Dir -> {
                    Breadcrumb(v.dir) { view = if (it == null) FView.Home else FView.Dir(it) }
                    // null while loading, so "Leerer Ordner" only shows for folders that really are empty
                    val loaded by produceState<List<File>?>(null, v.dir, refresh, access) { value = withContext(Dispatchers.IO) { FileOps.list(v.dir) } }
                    val files = loaded ?: emptyList()
                    if (loaded?.isEmpty() == true) Text("Leerer Ordner", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FileList(files, selected, onClick = { f -> if (selected.isNotEmpty()) selected = selected.toggle(f) else openFile(f) },
                        onLong = { selected = selected.toggle(it) })
                }
                is FView.Cat -> {
                    val files by produceState(emptyList<File>(), v.kind, refresh, access) { value = withContext(Dispatchers.IO) { FileOps.byKind(ctx, v.kind) } }
                    FileList(files, selected, showPath = true, onClick = { f -> if (selected.isNotEmpty()) selected = selected.toggle(f) else openFile(f) },
                        onLong = { selected = selected.toggle(it) })
                }
                FView.Trash -> {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${Store.trash.size} Elemente · nach ${FileOps.TRASH_DAYS} Tagen automatisch gelöscht", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { emptyTrash = true }, enabled = Store.trash.isNotEmpty()) { Text("Papierkorb leeren") }
                    }
                    LazyColumn {
                        items(Store.trash.toList(), key = { it.first }) { (name, orig) ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                val (ic, col) = kindIcon(FileOps.kind(File(name)))
                                IconTile(ic, col, 38.dp)
                                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                    Text(File(orig).name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(File(orig).parent ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                                IconButton(onClick = { if (!FileOps.restore(ctx, name)) toast(ctx, "Wiederherstellen fehlgeschlagen") }) { Icon(Icons.Rounded.Restore, "Wiederherstellen") }
                                IconButton(onClick = { FileOps.deleteForever(ctx, name) }) { Icon(Icons.Rounded.DeleteForever, "Endgültig löschen") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (newFolder) NameDialog("Neuer Ordner", "") { name ->
        newFolder = false
        val v = view
        if (!name.isNullOrBlank() && v is FView.Dir) {
            if (File(v.dir, name.trim()).mkdirs()) refresh++ else toast(ctx, "Ordner konnte nicht erstellt werden")
        }
    }
    rename?.let { f ->
        NameDialog("Umbenennen", f.name) { name ->
            rename = null
            if (!name.isNullOrBlank() && name != f.name) {
                if (f.renameTo(File(f.parentFile, name.trim()))) refresh++ else toast(ctx, "Umbenennen fehlgeschlagen")
            }
        }
    }
    pack?.let { files ->
        PackDialog(files.first().nameWithoutExtension.let { if (files.size > 1) (files.first().parentFile?.name ?: it) else it },
            onDismiss = { pack = null }) { name, pw, fmt ->
            pack = null
            val dir = files.first().parentFile ?: ArchiveOps.downloads
            val dest = ArchiveOps.uniqueFile(dir, "$name.${fmt.ext}")
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { ArchiveOps.packFiles(files, dest, pw, fmt) } }
                toast(ctx, r.fold({ "${dest.name} erstellt" }, { "Packen fehlgeschlagen: ${it.message}" })); refresh++
            }
        }
    }
    if (confirmTrash) ConfirmDialog("In den Papierkorb?", "${selected.size} Elemente werden in den Papierkorb verschoben. Du kannst sie dort wiederherstellen.",
        "Verschieben", { confirmTrash = false }) {
        val files = selected.toList()
        selected = emptySet()
        scope.launch {
            val failed = withContext(Dispatchers.IO) { files.count { !FileOps.moveToTrash(ctx, it) } }
            if (failed > 0) toast(ctx, "$failed Elemente konnten nicht verschoben werden")
            refresh++
        }
    }
    if (emptyTrash) ConfirmDialog("Papierkorb leeren?", "${Store.trash.size} Elemente werden endgültig gelöscht. Das kann nicht rückgängig gemacht werden.",
        onDismiss = { emptyTrash = false }) {
        Store.trash.toList().forEach { FileOps.deleteForever(ctx, it.first) }
    }
}

private fun Set<File>.toggle(f: File) = if (f in this) this - f else this + f

@Composable
private fun BarBtn(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun Breadcrumb(dir: File, onGo: (File?) -> Unit) {
    val root = FileOps.root
    val parts = mutableListOf<File>()
    var d: File? = dir
    while (d != null && d.absolutePath.startsWith(root.absolutePath)) { parts.add(0, d); if (d == root) break; d = d.parentFile }
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        item {
            IconButton(onClick = { onGo(null) }) { Icon(Icons.Rounded.Home, "Dateien-Start", tint = Mod.DATEIEN.color) }
        }
        itemsIndexed(parts) { i, p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(if (p == root) "Speicher" else p.name, Modifier.clip(RoundedCornerShape(8.dp)).clickable { onGo(p) }.padding(6.dp),
                    fontWeight = if (i == parts.lastIndex) FontWeight.Medium else FontWeight.Normal,
                    color = if (i == parts.lastIndex) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileList(files: List<File>, selected: Set<File>, showPath: Boolean = false, onClick: (File) -> Unit, onLong: (File) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        items(files, key = { it.absolutePath }) { f ->
            val sel = f in selected
            Row(
                Modifier.fillMaxWidth().combinedClickable(onClick = { onClick(f) }, onLongClick = { onLong(f) })
                    .then(if (sel) Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = .6f)) else Modifier)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (f.isDirectory) IconTile(Icons.Rounded.Folder, Color(0xFFF2B134), 38.dp)
                else { val (ic, c) = kindIcon(FileOps.kind(f)); IconTile(ic, c, 38.dp) }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(f.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val sub = if (f.isDirectory) "${f.list()?.size ?: 0} Elemente" else "${fmtSize(f.length())} · ${fmtDate(f.lastModified())}"
                    Text(if (showPath) "$sub · ${f.parentFile?.name}" else sub, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                if (sel) Icon(Icons.Rounded.CheckCircle, "Ausgewählt", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FilesHome(refresh: Int, access: Boolean, onDir: (File) -> Unit, onCat: (Kind, String) -> Unit, onApps: () -> Unit, onTrash: () -> Unit, onFile: (File) -> Unit, onAnalysis: () -> Unit,
                      onScan: () -> Unit, onScans: () -> Unit) {
    val ctx = LocalContext.current
    val usage by produceState(emptyMap<Kind, Long>(), refresh, access) { value = withContext(Dispatchers.IO) { FileOps.usage(ctx) } }
    val recent by produceState(emptyList<File>(), refresh, access) { value = withContext(Dispatchers.IO) { FileOps.recent(ctx) } }
    val st = remember(refresh) { runCatching { StatFs(FileOps.root.path) }.getOrNull() }
    val total = st?.totalBytes ?: 1L
    val used = total - (st?.availableBytes ?: 0L)

    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clickable { onDir(FileOps.root) }) {
                Column(Modifier.padding(16.dp)) {
                    Row {
                        Text("Interner Speicher", Modifier.weight(1f), fontWeight = FontWeight.Medium)
                        Text("${fmtSize(used)} / ${fmtSize(total)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val parts = listOf(Kind.IMAGE, Kind.VIDEO, Kind.AUDIO, Kind.DOC, Kind.APK, Kind.ARCHIVE).map { it to (usage[it] ?: 0L) }
                    val other = (used - parts.sumOf { it.second }).coerceAtLeast(0)
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                        parts.forEach { (k, b) -> if (b > 0) Box(Modifier.weight(b.toFloat() / total).fillMaxHeight().background(kindIcon(k).second)) }
                        if (other > 0) Box(Modifier.weight(other.toFloat() / total).fillMaxHeight().background(Color(0xFF9E9E9E)))
                        val free = (total - used).coerceAtLeast(1)
                        Box(Modifier.weight(free.toFloat() / total))
                    }
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(Kind.IMAGE to "Bilder", Kind.VIDEO to "Videos", Kind.APK to "APKs", Kind.AUDIO to "Audio").forEach { (k, n) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(kindIcon(k).second))
                                Text(" $n ${fmtSize(usage[k] ?: 0)}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    TextButton(onClick = onAnalysis, modifier = Modifier.padding(top = 4.dp)) {
                        Icon(Icons.Rounded.Insights, null, Modifier.size(18.dp)); Text("  Speicher analysieren: große und doppelte Dateien")
                    }
                }
            }
        }
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                Row(Modifier.clickable(onClick = onScan).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DocumentScanner, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("Dokument scannen", fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        Text("Papier fotografieren, als sauberes PDF speichern", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = .8f))
                    }
                    TextButton(onClick = onScans) { Text("Scans") }
                }
            }
        }
        item {
            val places = listOf(
                Triple("Downloads", Icons.Rounded.Download, Color(0xFF3D8BD9)), Triple("Bilder", Icons.Rounded.Image, Color(0xFFE8823A)),
                Triple("Videos", Icons.Rounded.Movie, Color(0xFFE04F5F)), Triple("Audio", Icons.Rounded.MusicNote, Color(0xFF9C5FC9)),
                Triple("Dokumente", Icons.Rounded.Description, Color(0xFF4B9E4F)), Triple("Archive", Icons.Rounded.FolderZip, Mod.ARCHIVE.color),
                Triple("Apps", Icons.Rounded.Android, Mod.APPS.color), Triple("Papierkorb", Icons.Rounded.Delete, Color(0xFF757780)),
            )
            Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                places.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { (n, ic, c) ->
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable {
                                when (n) {
                                    "Downloads" -> onDir(ArchiveOps.downloads)
                                    "Bilder" -> onCat(Kind.IMAGE, n)
                                    "Videos" -> onCat(Kind.VIDEO, n)
                                    "Audio" -> onCat(Kind.AUDIO, n)
                                    "Dokumente" -> onCat(Kind.DOC, n)
                                    "Archive" -> onCat(Kind.ARCHIVE, n)
                                    "Apps" -> onApps()
                                    else -> onTrash()
                                }
                            }.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                IconTile(ic, c, 48.dp)
                                Text(n, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
            }
        }
        if (recent.isNotEmpty()) {
            item { Text("Zuletzt", Modifier.padding(start = 20.dp, top = 8.dp, bottom = 4.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium) }
            items(recent, key = { it.absolutePath }) { f ->
                Row(Modifier.fillMaxWidth().clickable { onFile(f) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val (ic, c) = kindIcon(FileOps.kind(f))
                    IconTile(ic, c, 36.dp)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${fmtSize(f.length())} · ${f.parentFile?.name}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** Big files and duplicates, each with a button to move it to the Papierkorb. */
@Composable
private fun StorageAnalysis(refresh: Int, onFile: (File) -> Unit, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    var gone by remember { mutableStateOf(setOf<String>()) }
    val big by produceState<List<Pair<File, Long>>?>(null, refresh) { value = withContext(Dispatchers.IO) { FileOps.largest(ctx) } }
    val dups by produceState<List<List<File>>?>(null, refresh, tab) {
        if (tab == 1 && value == null) value = withContext(Dispatchers.IO) { FileOps.duplicates(ctx) }
    }
    fun trash(f: File) {
        if (FileOps.moveToTrash(ctx, f)) { gone = gone + f.absolutePath; onChanged() } else toast(ctx, "Konnte nicht verschoben werden")
    }
    Column {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(tab == 0, { tab = 0 }, label = { Text("Große Dateien") })
            FilterChip(tab == 1, { tab = 1 }, label = { Text("Doppelte Dateien") })
        }
        if (tab == 0) {
            val list = big
            if (list == null) Text("Suche große Dateien …", Modifier.padding(20.dp))
            else LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                item { Text("${list.size} Dateien über 10 MB · zusammen ${fmtSize(list.sumOf { it.second })}", Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(list.filter { it.first.absolutePath !in gone }, key = { it.first.absolutePath }) { (f, size) -> AnalysisRow(f, "${fmtSize(size)} · ${f.parentFile?.name}", { onFile(f) }) { trash(f) } }
            }
        } else {
            val groups = dups
            if (groups == null) Text("Vergleiche Dateien … das kann einen Moment dauern.", Modifier.padding(20.dp))
            else if (groups.isEmpty()) Text("Keine doppelten Dateien gefunden.", Modifier.padding(20.dp))
            else LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                item {
                    val waste = groups.sumOf { g -> g.first().length() * (g.size - 1) }
                    Text("${groups.size} Gruppen · ${fmtSize(waste)} könnten frei werden. Die erste Datei jeder Gruppe bleibt am besten.",
                        Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                groups.forEachIndexed { gi, g ->
                    item(key = "h$gi") {
                        Text("${g.size}× ${fmtSize(g.first().length())}", Modifier.padding(start = 16.dp, top = 10.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                    }
                    items(g.filter { it.absolutePath !in gone }, key = { "d$gi" + it.absolutePath }) { f -> AnalysisRow(f, f.parent ?: "", { onFile(f) }) { trash(f) } }
                }
            }
        }
    }
}

@Composable
private fun AnalysisRow(f: File, sub: String, onOpen: () -> Unit, onTrash: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        val (ic, c) = kindIcon(FileOps.kind(f))
        IconTile(ic, c, 36.dp)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onTrash) { Icon(Icons.Rounded.Delete, "In den Papierkorb") }
    }
}
