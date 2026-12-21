package com.multiapp.screens

import com.multiapp.ui.anz

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.Conflict
import com.multiapp.data.CopyJob
import com.multiapp.data.FileOps
import com.multiapp.data.Store
import com.multiapp.data.Volumes
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import java.io.File

/**
 * Progress of copying/moving (with waiting jobs), shown on top of Dateien, Galerie and Dokumente while it runs.
 */
@Composable
fun CopyProgress() {
    if (!CopyJob.running) return
    Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(CopyJob.title + if (CopyJob.queued > 0) " · ${CopyJob.queued} ${if (CopyJob.queued == 1) "Auftrag wartet" else "Aufträge warten"}" else "",
                style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(if (CopyJob.paused) "Pausiert" else CopyJob.current, CopyJob.timeLeft()).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            androidx.compose.material3.LinearProgressIndicator(progress = { CopyJob.progress }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
        }
        TextButton(onClick = { CopyJob.paused = !CopyJob.paused }) { Text(if (CopyJob.paused) "Weiter" else "Pause") }
        TextButton(onClick = { CopyJob.cancelAll() }) { Text("Abbrechen") }
    }
}

/**
 * „Verschieben nach …“ / „Kopieren nach …“ where no folder is open (categories, Galerie, Dokumente; picked 3A):
 * the target is chosen right away: recent targets, bookmarks, the storages, or a folder picked step by step.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoveToSheet(files: List<File>, move: Boolean, onDismiss: () -> Unit, onStarted: () -> Unit = {}) {
    val ctx = LocalContext.current
    var browse by remember { mutableStateOf<File?>(null) }
    var conflicts by remember { mutableStateOf<Pair<List<File>, File>?>(null) }
    val verb = if (move) "Verschieben" else "Kopieren"
    fun go(dir: File) {
        if (files.any { dir.canonicalPath == it.canonicalPath || dir.canonicalPath.startsWith(it.canonicalPath + "/") }) { toast(ctx, "Ein Ordner kann nicht in sich selbst"); return }
        val p = Store.prefs
        Store.prefs = p.copy(moveTargets = (listOf(dir.absolutePath) + p.moveTargets.filter { it != dir.absolutePath }).take(5)); Store.save()
        val c = CopyJob.conflicts(files, dir)
        if (CopyJob.running) toast(ctx, "Startet, sobald das laufende Kopieren fertig ist")
        if (c.isEmpty()) { CopyJob.start(ctx, files, dir, move) { Conflict.KEEP_BOTH }; onStarted(); onDismiss() }
        else conflicts = c to dir
    }
    val st = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    if (browse == null && conflicts == null) ModalBottomSheet(onDismissRequest = onDismiss, sheetState = st,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
            Text("${if (files.size == 1) files[0].name else "${anz(files.size, "Element")}"} · $verb nach …", Modifier.padding(start = 4.dp, bottom = 6.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val here = files.mapNotNull { it.parentFile?.absolutePath }.toSet()
            Store.prefs.moveTargets.map(::File).filter { it.isDirectory && it.absolutePath !in here }.take(4).forEach { d ->
                TargetRow(Icons.Rounded.History, "Zuletzt: " + shortPath(d)) { go(d) }
            }
            Store.prefs.bookmarks.map(::File).filter { it.isDirectory && it.absolutePath !in here }.forEach { d ->
                TargetRow(Icons.Rounded.Star, "Lesezeichen: " + d.name) { go(d) }
            }
            remember { Volumes.all(ctx) }.forEach { v ->
                TargetRow(if (v.usb) Icons.Rounded.Usb else if (v.removable) Icons.Rounded.SdCard else Icons.Rounded.PhoneAndroid, v.name + " …") { browse = v.root }
            }
            TargetRow(Icons.Rounded.CreateNewFolder, "Neuer Ordner …") { browse = FileOps.root }
        }
    }
    browse?.let { d -> FolderPicker(d, "$verb hierhin", onCancel = { browse = null }) { picked -> browse = null; go(picked) } }
    conflicts?.let { (c, dir) ->
        ConflictDialog(c, dir, onCancel = { conflicts = null; onDismiss() }) { choice ->
            conflicts = null
            CopyJob.start(ctx, files, dir, move) { f -> choice[f.name] ?: Conflict.KEEP_BOTH }
            onStarted(); onDismiss()
        }
    }
}

private fun shortPath(d: File): String = d.absolutePath.removePrefix(FileOps.root.absolutePath).trimStart('/').ifEmpty { "Interner Speicher" }

@Composable
private fun TargetRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip10().clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, Modifier.padding(start = 16.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun Modifier.clip10() = clip(rs(10))

/** A folder chosen step by step: tap a folder to go in, back arrow to go up, „Neuer Ordner“, then the button. */
@Composable
fun FolderPicker(start: File, confirm: String, onCancel: () -> Unit, onPick: (File) -> Unit) {
    var dir by remember { mutableStateOf(start) }
    var newName by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val subs = remember(dir, newName) { dir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }?.sortedBy { it.name.lowercase() }.orEmpty() }
    val top = Volumes.all(ctx).any { it.root.absolutePath == dir.absolutePath }
    AlertDialog(
        onDismissRequest = onCancel,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!top) Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Nach oben", Modifier.clip10().clickable { dir.parentFile?.let { dir = it } }.padding(4.dp))
                Text(if (top) Volumes.all(ctx).first { it.root.absolutePath == dir.absolutePath }.name else dir.name, Modifier.padding(start = 6.dp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        text = {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                if (subs.isEmpty()) item { Text("Keine Unterordner", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp)) }
                items(subs) { s -> TargetRow(Icons.Rounded.Folder, s.name) { dir = s } }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(dir) }) { Icon(Icons.Rounded.FolderOpen, null); Text(" $confirm") } },
        dismissButton = { TextButton(onClick = { newName = true }) { Text("Neuer Ordner") } },
    )
    if (newName) NameDialog("Neuer Ordner", "") { name ->
        newName = false
        if (!name.isNullOrBlank()) {
            val f = File(dir, name.trim())
            if (f.mkdirs() || f.isDirectory) dir = f else toast(ctx, "Ordner konnte nicht erstellt werden")
        }
    }
}
