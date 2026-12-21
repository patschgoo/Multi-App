package com.multiapp.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.documentfile.provider.DocumentFile
import com.multiapp.data.ArchiveOps
import com.multiapp.data.Store
import com.multiapp.ui.fmtSize
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Cloud folders in Dateien (off until switched on in Einstellungen › Dateien).
 * Uses Android's own folder picker: every app that offers its folders there (OneDrive,
 * Dropbox, Nextcloud, a USB stick …) works. Multi-App itself never talks to a server here.
 * Cloud-Sicherung (CloudBackup) is separate and unchanged.
 */
object CloudDirs {
    private const val RW = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    fun add(ctx: Context, uri: Uri) {
        runCatching { ctx.contentResolver.takePersistableUriPermission(uri, RW) }
            .recoverCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val p = Store.prefs
        val s = uri.toString()
        if (s !in p.cloudDirs) setPrefs(p.copy(cloudDirs = p.cloudDirs + s))
    }

    fun remove(ctx: Context, s: String) {
        runCatching { ctx.contentResolver.releasePersistableUriPermission(Uri.parse(s), RW) }
        runCatching { ctx.contentResolver.releasePersistableUriPermission(Uri.parse(s), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        setPrefs(Store.prefs.copy(cloudDirs = Store.prefs.cloudDirs - s))
    }

    /** Still allowed? A provider app that was removed or signed out drops the permission. */
    fun alive(ctx: Context, s: String) = ctx.contentResolver.persistedUriPermissions.any { it.uri.toString() == s && it.isReadPermission }

    fun name(ctx: Context, s: String): String =
        runCatching { DocumentFile.fromTreeUri(ctx, Uri.parse(s))?.name }.getOrNull() ?: Uri.parse(s).lastPathSegment?.substringAfterLast(':') ?: "Ordner"

    /** Provider name from the authority, e.g. „OneDrive“, „Dropbox“. */
    fun provider(s: String): String {
        val a = Uri.parse(s).authority.orEmpty().lowercase()
        return when {
            "onedrive" in a || "skydrive" in a -> "OneDrive"
            "dropbox" in a -> "Dropbox"
            "nextcloud" in a -> "Nextcloud"
            "owncloud" in a -> "ownCloud"
            "google" in a -> "Google Drive"
            "mega" in a -> "MEGA"
            "externalstorage" in a -> "Gerät"
            else -> a.substringBefore(".documents").substringAfterLast('.').ifEmpty { "Cloud" }
        }
    }

    fun open(ctx: Context, uri: Uri, mime: String?) {
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime ?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { ctx.startActivity(Intent.createChooser(i, "Öffnen mit")) } catch (_: ActivityNotFoundException) { toast(ctx, "Keine App zum Öffnen gefunden") }
    }

    /** Copy a cloud file into Download (or [dir]); returns the new file. */
    fun copyToPhone(ctx: Context, d: DocumentFile, dir: File = ArchiveOps.downloads): File {
        dir.mkdirs()
        val out = ArchiveOps.uniqueFile(dir, d.name ?: "Datei")
        // hidden „.name.part“ while copying: a cut-off copy never shows up with the real name
        val part = File(dir, "." + out.name + ".part")
        try {
            ctx.contentResolver.openInputStream(d.uri)!!.use { i -> part.outputStream().use { i.copyTo(it) } }
            if (d.length() > 0 && part.length() != d.length()) error("unvollständig")
            if (!part.renameTo(out)) error("rename")
        } catch (e: Throwable) { part.delete(); throw e }
        android.media.MediaScannerConnection.scanFile(ctx, arrayOf(out.path), null, null)
        return out
    }

    /** Copy phone files (from the system picker) into a cloud folder. Returns how many worked. */
    fun upload(ctx: Context, dir: DocumentFile, uris: List<Uri>): Int = uris.count { u ->
        runCatching {
            val cr = ctx.contentResolver
            val name = DocumentFile.fromSingleUri(ctx, u)?.name ?: "Datei"
            val mime = cr.getType(u) ?: "application/octet-stream"
            val t = dir.createFile(mime, name) ?: error("createFile")
            // a cut-off upload is deleted again instead of staying in the cloud with the real name
            try { cr.openInputStream(u)!!.use { i -> cr.openOutputStream(t.uri)!!.use { i.copyTo(it) } } }
            catch (e: Throwable) { runCatching { t.delete() }; throw e }
        }.isSuccess
    }
}

/** The card on the Dateien overview, shown only when „Cloud-Ordner“ is on. */
@Composable
fun CloudCard(onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val dirs = Store.prefs.cloudDirs
    val addTree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u -> if (u != null) CloudDirs.add(ctx, u) }
    val openOne = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) CloudDirs.open(ctx, u, ctx.contentResolver.getType(u))
    }
    Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Cloud, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Text("Cloud", Modifier.weight(1f).padding(start = 8.dp), fontWeight = FontWeight.Medium)
            }
            if (dirs.isEmpty()) Text("Noch kein Ordner. Füge einen Ordner von OneDrive, Dropbox, Nextcloud … über Androids Auswahl hinzu.",
                Modifier.padding(top = 6.dp, end = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            dirs.forEach { s ->
                val ok = remember(s) { CloudDirs.alive(ctx, s) }
                val dirName by androidx.compose.runtime.produceState(CloudDirs.provider(s), s) { value = withContext(Dispatchers.IO) { CloudDirs.name(ctx, s) } }
                var menu by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { if (ok) onOpen(s) else toast(ctx, "Kein Zugriff mehr. Bitte neu hinzufügen.") }
                    .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Folder, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(dirName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(CloudDirs.provider(s) + if (ok) "" else " · kein Zugriff mehr", style = MaterialTheme.typography.bodySmall,
                            color = if (ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text("Aus der Liste entfernen") }, leadingIcon = { Icon(Icons.Rounded.Close, null) },
                                onClick = { menu = false; CloudDirs.remove(ctx, s) })
                        }
                    }
                }
            }
            Row {
                TextButton(onClick = { addTree.launch(null) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Text(" Cloud-Ordner hinzufügen")
                }
                TextButton(onClick = { openOne.launch(arrayOf("*/*")) }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Datei aus Cloud öffnen") }
            }
            Text("Google Drive gibt keine ganzen Ordner frei: Dort öffnest du einzelne Dateien mit „Datei aus Cloud öffnen“.",
                Modifier.padding(end = 8.dp, bottom = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One entry of a cloud folder, read once (each question to the provider is slow). */
private class CloudItem(val doc: DocumentFile, val name: String, val dir: Boolean, val size: Long, val type: String?)

/** Full-screen browser for one cloud folder: open, copy to the phone, upload, new folder. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudBrowser(tree: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val root = remember(tree) { DocumentFile.fromTreeUri(ctx, Uri.parse(tree)) }
    val stack = remember(tree) { mutableStateListOf<DocumentFile>().apply { root?.let { add(it) } } }
    var reload by remember { mutableIntStateOf(0) }
    var items by remember { mutableStateOf<List<CloudItem>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var newDir by remember { mutableStateOf(false) }
    // every question to a cloud provider is a slow call: names, sizes and „may write“ are read once, off the main thread
    val names = remember(tree) { androidx.compose.runtime.mutableStateMapOf<String, String>() }
    var canWrite by remember { mutableStateOf(false) }
    val here = stack.lastOrNull()
    LaunchedEffect(here?.uri, reload) {
        items = null
        val (l, w) = withContext(Dispatchers.IO) {
            val l = runCatching { here?.listFiles()?.map { CloudItem(it, it.name.orEmpty(), it.isDirectory, it.length(), it.type) }
                ?.sortedWith(compareBy<CloudItem>({ !it.dir }, { it.name.lowercase() })) }.getOrNull() ?: emptyList()
            if (here != null && here.uri.toString() !in names) runCatching { here.name }.getOrNull()?.let { n -> withContext(Dispatchers.Main) { names[here.uri.toString()] = n } }
            l to (runCatching { here?.canWrite() == true }.getOrDefault(false))
        }
        items = l; canWrite = w
    }
    val upload = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { list ->
        val d = here ?: return@rememberLauncherForActivityResult
        if (list.isEmpty()) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val n = withContext(Dispatchers.IO) { CloudDirs.upload(ctx, d, list) }
            busy = false
            toast(ctx, if (n == list.size) "$n hochgeladen" else "$n von ${list.size} hochgeladen. Abgebrochene wurden nicht gespeichert.")
            reload++
        }
    }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) else onClose() }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BackHandler { back() }
        Scaffold(topBar = {
            TopAppBar(title = {
                Column {
                    Text(here?.let { names[it.uri.toString()] } ?: "Cloud", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(CloudDirs.provider(tree) + if (stack.size > 1) " · " + stack.drop(1).joinToString(" › ") { names[it.uri.toString()].orEmpty() } else "",
                        style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }, navigationIcon = { IconButton(onClick = { back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") } },
                actions = {
                    IconButton(onClick = { newDir = true }, enabled = canWrite) { Icon(Icons.Rounded.CreateNewFolder, "Neuer Ordner") }
                    IconButton(onClick = { upload.launch(arrayOf("*/*")) }, enabled = canWrite && !busy) { Icon(Icons.Rounded.CloudUpload, "Vom Handy hochladen") }
                })
        }) { pad ->
            val list = items
            when {
                root == null -> Text("Ordner nicht erreichbar.", Modifier.padding(pad).padding(24.dp))
                list == null || busy -> Row(Modifier.padding(pad).fillMaxWidth().padding(32.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center) { CircularProgressIndicator() }
                list.isEmpty() -> com.multiapp.ui.EmptyState(androidx.compose.material.icons.Icons.Rounded.Cloud, MaterialTheme.colorScheme.primary, "Der Ordner ist leer",
                    "Lade Dateien vom Handy hoch.", Modifier.padding(pad), action = if (canWrite) "Hochladen" else null, onAction = { upload.launch(arrayOf("*/*")) })
                else -> LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                    items(list, key = { it.doc.uri.toString() }) { item ->
                        val d = item.doc
                        var menu by remember { mutableStateOf(false) }
                        Row(Modifier.fillMaxWidth().clickable {
                            if (item.dir) { names[d.uri.toString()] = item.name; stack.add(d) } else CloudDirs.open(ctx, d.uri, item.type)
                        }.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (item.dir) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile, null, Modifier.size(26.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (!item.dir) Text(fmtSize(item.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (!item.dir) Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                                DropdownMenu(menu, { menu = false }) {
                                    DropdownMenuItem({ Text("Aufs Handy kopieren (Download)") }, leadingIcon = { Icon(Icons.Rounded.Download, null) }, onClick = {
                                        menu = false; busy = true
                                        scope.launch {
                                            val r = withContext(Dispatchers.IO) { runCatching { CloudDirs.copyToPhone(ctx, d) } }
                                            busy = false
                                            toast(ctx, r.fold({ "Gespeichert: Download/${it.name}" }, { "${d.name ?: "Datei"} nicht vollständig übertragen. Nichts gespeichert." }))
                                        }
                                    })
                                    DropdownMenuItem({ Text("Öffnen mit …") }, onClick = { menu = false; CloudDirs.open(ctx, d.uri, item.type) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (newDir) NameDialog("Neuer Ordner", "Neuer Ordner") { r ->
        newDir = false
        val n = r?.trim().orEmpty()
        if (n.isNotEmpty()) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { here?.createDirectory(n) }.getOrNull() != null }
            if (!ok) toast(ctx, "Ordner konnte nicht angelegt werden")
            reload++
        }
    }
}
