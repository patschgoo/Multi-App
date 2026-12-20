package com.multiapp.screens

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.multiapp.data.Attachments
import com.multiapp.data.FileOps
import com.multiapp.data.Kind
import com.multiapp.screens.viewers.VK
import com.multiapp.screens.viewers.ViewerHost
import com.multiapp.screens.viewers.Viewers
import com.multiapp.ui.Undo
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Attachments of an event or a task (picked 4C/5B): „Anhang hinzufügen“ picks any file (it is copied into the app),
 * tap opens it in the app's own viewer, hold: Öffnen, Teilen, Entfernen.
 * [key] null = not saved yet: picked files wait in [pending] and are copied when it is saved.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AttachmentList(key: String?, pending: List<Uri> = emptyList(), onPending: (List<Uri>) -> Unit = {}, showAdd: Boolean = true) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val files by produceState(emptyList<File>(), key, Attachments.version) {
        value = if (key == null) emptyList() else withContext(Dispatchers.IO) { Attachments.list(ctx, key) }
    }
    var viewing by remember { mutableStateOf<File?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        if (key == null) onPending(pending + uris)
        else scope.launch {
            val bad = withContext(Dispatchers.IO) { uris.count { Attachments.add(ctx, key, it) == null } }
            if (bad > 0) toast(ctx, if (bad == 1) "Eine Datei konnte nicht gelesen werden" else "$bad Dateien konnten nicht gelesen werden")
        }
    }
    Column {
        files.forEach { f ->
            var menu by remember(f) { mutableStateOf(false) }
            Box {
                AttRow(Attachments.shownName(f), FileOps.kind(f) == Kind.IMAGE, Modifier.combinedClickable(onClick = { viewing = f }, onLongClick = { menu = true }))
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) }, text = { Text("Öffnen") }, onClick = { menu = false; viewing = f })
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Share, null) }, text = { Text("Teilen") }, onClick = {
                        menu = false; runCatching { FileOps.share(ctx, listOf(f)) }
                    })
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Delete, null) }, text = { Text("Entfernen") }, onClick = {
                        menu = false
                        val kept = Attachments.remove(ctx, f)
                        if (kept != null) Undo.show("Anhang entfernt") { Attachments.restore(ctx, kept) }
                    })
                }
            }
        }
        pending.forEach { u ->
            val name = remember(u) { Attachments.displayName(ctx, u) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                AttRow(name, false, Modifier.weight(1f))
                IconButton(onClick = { onPending(pending - u) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.Close, "Entfernen", Modifier.size(18.dp)) }
            }
        }
        if (showAdd) Text(if (files.isEmpty() && pending.isEmpty()) "Anhang hinzufügen" else "Weiteren Anhang hinzufügen",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().clip(rs(8)).clickable { pick.launch(arrayOf("*/*")) }.padding(vertical = 10.dp))
    }
    viewing?.let { f -> AttachmentViewer(f) { viewing = null } }
}

@Composable
private fun AttRow(name: String, image: Boolean, modifier: Modifier) {
    Row(modifier.fillMaxWidth().clip(rs(8)).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (image) Icons.Rounded.Image else Icons.Rounded.Description, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Text(name, Modifier.padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Opens an attachment in the app's own viewer (pictures, PDF, text, …), else in another app. */
@Composable
fun AttachmentViewer(f: File, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val kind = remember(f) { Viewers.kind(f) }
    if (kind == null || kind == VK.AUDIO || kind == VK.PLAYLIST) {
        androidx.compose.runtime.LaunchedEffect(f) {
            when {
                kind == VK.AUDIO -> com.multiapp.data.Music.play(ctx, f)
                !FileOps.open(ctx, f) -> toast(ctx, "Keine App zum Öffnen von .${f.extension} gefunden")
            }
            onClose()
        }
        return
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = if (kind == VK.IMAGE) Color.Black else MaterialTheme.colorScheme.surface) {
            if (kind == VK.IMAGE) AttImage(f, onClose) else ViewerHost(f, kind, onClose = { onClose() })
        }
    }
}

/** One picture, without the other files around it. */
@Composable
private fun AttImage(f: File, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val bmp by produceState<android.graphics.Bitmap?>(null, f) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.absolutePath, o)
                var s = 1
                while (o.outWidth / s > 2560 || o.outHeight / s > 2560) s *= 2
                BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = s })
            }.getOrNull()
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        bmp?.let { Image(it.asImageBitmap(), Attachments.shownName(f), Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        Row(Modifier.systemBarsPadding().fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Schließen", tint = Color.White) }
            Text(Attachments.shownName(f), Modifier.weight(1f), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton(onClick = { runCatching { FileOps.share(ctx, listOf(f)) } }) { Icon(Icons.Rounded.Share, "Teilen", tint = Color.White) }
            IconButton(onClick = { if (!FileOps.open(ctx, f)) toast(ctx, "Keine App zum Öffnen gefunden") }) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, "In anderer App öffnen", tint = Color.White)
            }
        }
    }
}

/** Icon for the attachments section. */
val AttachIcon get() = Icons.Rounded.AttachFile
