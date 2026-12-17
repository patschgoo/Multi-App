package com.multiapp.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.ArchiveJob
import com.multiapp.data.ArchiveOps
import com.multiapp.data.NeedsPassword
import com.multiapp.data.Store
import com.multiapp.ui.IconTile
import com.multiapp.ui.Mod
import com.multiapp.ui.ModuleTopBar
import com.multiapp.ui.Nav
import com.multiapp.ui.fmtDate
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveScreen(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var askPw by remember { mutableStateOf<Pair<File, String>?>(null) } // file, "extract"/"test"
    var packUris by remember { mutableStateOf<List<Uri>?>(null) }
    var lastResult by remember { mutableStateOf<File?>(null) }

    fun run(file: File, mode: String, pw: String?) {
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching { if (mode == "test") { ArchiveOps.test(file, pw); null } else ArchiveOps.extract(file, pw) }
            }
            r.onSuccess { dest ->
                if (dest != null) { lastResult = dest; toast(ctx, "Entpackt nach ${dest.name}") } else toast(ctx, "Archiv ist in Ordnung")
            }.onFailure { e ->
                if (e is NeedsPassword) askPw = file to mode
                else toast(ctx, "Fehler: " + (e.message ?: e.javaClass.simpleName).let {
                    if (it.contains("password", true) || it.contains("Wrong", true)) "Falsches Passwort" else if (it.contains("RAR5", true) || it.contains("Unsupported", true)) "Dieses RAR-Format (RAR5) wird nicht unterstützt" else it
                })
            }
        }
    }

    val pickExtract = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) scope.launch {
            val f = withContext(Dispatchers.IO) { ArchiveOps.cacheCopy(ctx, u) }
            val dest = ArchiveOps.uniqueDir(ArchiveOps.downloads, f.nameWithoutExtension)
            val r = withContext(Dispatchers.IO) { runCatching { ArchiveOps.extract(f, null, dest) } }
            r.onSuccess { lastResult = it; toast(ctx, "Entpackt nach Download/${it.name}") }
                .onFailure { e -> if (e is NeedsPassword) toast(ctx, "Passwortgeschützt: bitte über Dateien öffnen") else toast(ctx, "Fehler: ${e.message}") }
        }
    }
    val pickTest = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) scope.launch {
            val f = withContext(Dispatchers.IO) { ArchiveOps.cacheCopy(ctx, u) }
            run(f, "test", null)
        }
    }
    val pickPack = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { l -> if (l.isNotEmpty()) packUris = l }

    LaunchedEffect(Unit) {
        val a = nav.take()
        if (a?.startsWith("extract:") == true) run(File(a.removePrefix("extract:")), "extract", null)
    }

    Scaffold(topBar = { ModuleTopBar("Archive", nav) }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigBtn(Icons.Rounded.Archive, "Packen", true, Modifier.weight(1f)) { pickPack.launch(arrayOf("*/*")) }
                    BigBtn(Icons.Rounded.Unarchive, "Entpacken", false, Modifier.weight(1f)) {
                        pickExtract.launch(arrayOf("application/zip", "application/x-rar-compressed", "application/vnd.rar", "application/octet-stream", "*/*"))
                    }
                    BigBtn(Icons.Rounded.FactCheck, "Testen", false, Modifier.weight(1f)) { pickTest.launch(arrayOf("*/*")) }
                }
                Text("ZIP: packen und entpacken, auch mit Passwort (AES-256). RAR: entpacken (RAR4, ohne Passwort). Tipp: In Dateien öffnet ein Tipp auf ein Archiv es direkt hier.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp, start = 4.dp))
            }
            if (ArchiveJob.running) item {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Row {
                            Text(ArchiveJob.title, Modifier.weight(1f), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${(ArchiveJob.progress * 100).toInt()} %", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        LinearProgressIndicator(progress = { ArchiveJob.progress }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), color = Mod.ARCHIVE.color)
                        Text(ArchiveJob.detail, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            lastResult?.let { d ->
                item {
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.secondaryContainer,
                        onClick = { nav.open(Mod.DATEIEN, "dir:${d.absolutePath}") }) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Check, null)
                            Text("Fertig: ${d.name} in Dateien öffnen", Modifier.padding(start = 10.dp))
                        }
                    }
                }
            }
            if (Store.archives.isNotEmpty()) item {
                Text("Zuletzt", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
            }
            items(Store.archives.reversed()) { e ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Icons.Rounded.FolderZip, Mod.ARCHIVE.color, 36.dp)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${e.info} · ${fmtDate(e.time)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    askPw?.let { (f, mode) ->
        PasswordDialog("Passwort für ${f.name}", confirm = false, onDismiss = { askPw = null }) { pw -> askPw = null; run(f, mode, pw) }
    }
    packUris?.let { uris ->
        PackDialog("Archiv_${LocalDate.now()}", onDismiss = { packUris = null }) { name, pw ->
            packUris = null
            val dest = ArchiveOps.uniqueFile(ArchiveOps.downloads, "$name.zip")
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { ArchiveOps.packUris(ctx, uris, dest, pw) } }
                r.onSuccess { toast(ctx, "Gespeichert: Download/${dest.name}") }.onFailure { toast(ctx, "Packen fehlgeschlagen: ${it.message}") }
            }
        }
    }
}

@Composable
private fun BigBtn(icon: ImageVector, label: String, primary: Boolean, mod: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(18.dp),
        color = if (primary) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest, modifier = mod.height(88.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, null, tint = Mod.ARCHIVE.color)
            Spacer(Modifier.height(6.dp))
            Text(label, fontWeight = FontWeight.Medium)
        }
    }
}

/** Name + optional password for a new ZIP. */
@Composable
fun PackDialog(defaultName: String, onDismiss: () -> Unit, onOk: (String, String?) -> Unit) {
    var name by remember { mutableStateOf(defaultName) }
    var usePw by remember { mutableStateOf(false) }
    var pw by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Als ZIP packen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Archivname") }, singleLine = true, suffix = { Text(".zip") })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Mit Passwort schützen", Modifier.weight(1f))
                    Switch(usePw, { usePw = it })
                }
                if (usePw) OutlinedTextField(pw, { pw = it }, label = { Text("Passwort") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && (!usePw || pw.isNotEmpty()), onClick = { onOk(name.trim(), if (usePw) pw else null) }) { Text("Packen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
