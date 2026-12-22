package com.multiapp.screens

import com.multiapp.ui.rs
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import com.multiapp.data.BackupJob
import com.multiapp.data.CloudBackup
import com.multiapp.data.Store
import com.multiapp.data.Volumes
import com.multiapp.data.net.Secret
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.toast
import kotlinx.coroutines.launch
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** Einstellungen › Automatische Sicherung: backup jobs to the cloud, a folder or a server. Off until a job exists. */
@Composable
fun CloudBackupSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<BackupJob?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<BackupJob?>(null) }
    Text("Sichere App-Daten und Ordner nach Google Drive, Dropbox, OneDrive, auf SD-Karte oder USB-Stick, in die Nextcloud oder auf deinen eigenen Server. Aus, bis du einen Auftrag anlegst; von selbst läuft er nur, wenn du täglich oder wöchentlich wählst.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Store.backupJobs.forEach { job ->
        val busy = job.id in CloudBackup.running
        Surface(shape = rs(14), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CloudUpload, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(job.name, fontWeight = FontWeight.Medium)
                        Text("${job.where} · ${CloudBackup.scheduleLabel(job.schedule)}" + (if (job.onUsb) " · beim Einstecken" else ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { editing = job }) { Icon(Icons.Rounded.Edit, "Bearbeiten") }
                    IconButton(onClick = { deleting = job }) { Icon(Icons.Rounded.Delete, "Löschen") }
                }
                if (job.lastRun > 0) Text(
                    (if (job.lastOk) "✓ " else "✗ ") + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.GERMANY).format(Date(job.lastRun)) + " · " + job.lastResult,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (job.lastOk) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 4.dp))
                FilledTonalButton(enabled = !busy, modifier = Modifier.padding(top = 6.dp), onClick = {
                    scope.launch {
                        val r = CloudBackup.runAndRecord(ctx, job)
                        toast(ctx, r.fold({ "Gesichert: $it" }, { "Sichern fehlgeschlagen: ${com.multiapp.data.ErrorText.of(it)}" }))
                    }
                }) {
                    if (busy) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                    Text(if (busy) "Sichert …" else "Jetzt sichern")
                }
                if (!job.lastOk && job.lastResult == CloudBackup.PW_LOST)
                    TextButton(onClick = { editing = job }) { Text("Passwort eingeben") }
            }
        }
    }
    OutlinedButton(onClick = { adding = true }, Modifier.padding(top = 10.dp)) { Text("Auftrag hinzufügen") }
    if (adding) JobDialog(null, { adding = false }) { Store.backupJobs.add(it); Store.save(); CloudBackup.schedule(ctx); adding = false }
    editing?.let { e ->
        JobDialog(e, { editing = null }) { n ->
            val i = Store.backupJobs.indexOfFirst { it.id == e.id }
            if (i >= 0) Store.backupJobs[i] = n
            Store.save(); CloudBackup.schedule(ctx); editing = null
        }
    }
    deleting?.let { d ->
        ConfirmDialog("Auftrag löschen?", "„${d.name}“ wird entfernt. Schon gesicherte Dateien am Ziel bleiben erhalten.", "Löschen", { deleting = null }) {
            Store.backupJobs.removeAll { it.id == d.id }; Store.save(); CloudBackup.schedule(ctx); deleting = null
        }
    }
}

/** Readable name of a picked file or folder, e.g. "Google Drive · Multi-App.zip". */
internal fun describe(ctx: android.content.Context, u: Uri, tree: Boolean): String {
    val a = u.authority ?: ""
    val app = when {
        "google.android.apps.docs" in a -> "Google Drive"
        "dropbox" in a -> "Dropbox"
        "skydrive" in a || "onedrive" in a -> "OneDrive"
        "nextcloud" in a -> "Nextcloud"
        "owncloud" in a -> "ownCloud"
        "externalstorage" in a -> "Speicher"
        "downloads" in a -> "Downloads"
        else -> a.substringAfterLast('.').ifEmpty { "Datei" }
    }
    val name = runCatching { if (tree) DocumentFile.fromTreeUri(ctx, u)?.name else DocumentFile.fromSingleUri(ctx, u)?.name }.getOrNull()
    return if (name.isNullOrEmpty()) app else "$app · $name"
}

@Composable
private fun JobDialog(initial: BackupJob?, onDismiss: () -> Unit, onSave: (BackupJob) -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(initial?.name ?: "Sicherung") }
    var appData by remember { mutableStateOf(initial?.appData ?: true) }
    var folders by remember { mutableStateOf(initial?.folders ?: emptyList()) }
    var target by remember { mutableStateOf(initial?.target ?: BackupJob.Target.FILE) }
    var uri by remember { mutableStateOf(initial?.uri ?: "") }
    var where by remember { mutableStateOf(initial?.where ?: "") }
    var serverId by remember { mutableStateOf(initial?.serverId ?: Store.servers.firstOrNull()?.id ?: 0L) }
    var path by remember { mutableStateOf(initial?.path ?: "") }
    var schedule by remember { mutableStateOf(initial?.schedule ?: 0) }
    var wifi by remember { mutableStateOf(initial?.wifiOnly ?: true) }
    var charge by remember { mutableStateOf(initial?.chargeOnly ?: false) }
    var usb by remember { mutableStateOf(initial?.onUsb ?: false) }
    var pw by remember { mutableStateOf(initial?.pw?.takeIf { it.isNotEmpty() }?.let { Secret.open(it) } ?: "") }
    // A password was set but can't be opened on this phone (e.g. restored from another one): it must be typed again.
    val pwLost = remember { initial != null && initial.pw.isNotEmpty() && pw.isEmpty() }
    var picking by remember { mutableStateOf(false) }
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u ->
        if (u != null) { runCatching { ctx.contentResolver.takePersistableUriPermission(u, flags) }; uri = u.toString(); where = describe(ctx, u, false) }
    }
    val pickTree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) { runCatching { ctx.contentResolver.takePersistableUriPermission(u, flags) }; uri = u.toString(); where = describe(ctx, u, true) }
    }
    val targetOk = when (target) {
        BackupJob.Target.SERVER -> Store.servers.any { it.id == serverId }
        else -> uri.isNotEmpty() && (initial?.target == target || where.isNotEmpty())
    }
    val ok = name.isNotBlank() && (appData || folders.isNotEmpty()) && targetOk
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Neuer Sicherungs-Auftrag" else "Auftrag bearbeiten") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
                Text("Was", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp))
                Row(Modifier.fillMaxWidth().clickable { appData = !appData }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(appData, { appData = it }); Text("App-Daten (Aufgaben, Notizen, Termine, Einstellungen)")
                }
                folders.forEach { f ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Folder, null, Modifier.padding(start = 12.dp).size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(f.removePrefix("/storage/emulated/0/"), Modifier.weight(1f).padding(start = 12.dp), maxLines = 2)
                        IconButton(onClick = { folders = folders - f }) { Icon(Icons.Rounded.Close, "Entfernen") }
                    }
                }
                TextButton(onClick = { picking = true }) { Text("Ordner hinzufügen") }

                Text("Wohin", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                listOf(
                    BackupJob.Target.FILE to "Eine ZIP-Datei: Google Drive, Dropbox, OneDrive …",
                    BackupJob.Target.FOLDER to "Ein Ordner: SD-Karte, USB-Stick, Nextcloud-App …",
                    BackupJob.Target.SERVER to "Ein Server: Raspberry Pi, NAS, Nextcloud (WebDAV) …",
                ).forEach { (t, label) ->
                    Row(Modifier.fillMaxWidth().selectable(target == t) { if (target != t) { target = t; uri = ""; where = "" } }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(target == t, { if (target != t) { target = t; uri = ""; where = "" } }); Text(label)
                    }
                }
                when (target) {
                    BackupJob.Target.FILE -> {
                        Text("Im Auswahlfenster links im Menü Drive, Dropbox oder OneDrive wählen (die App muss installiert sein). Die Datei wird bei jedem Lauf ersetzt; gewählte Ordner kommen mit in die ZIP.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(onClick = { pickFile.launch("Multi-App-Sicherung.zip") }) { Text(if (where.isEmpty()) "Ziel-Datei wählen" else where, maxLines = 1) }
                    }
                    BackupJob.Target.FOLDER -> {
                        Text("Ordner werden gespiegelt: neue und geänderte Dateien werden kopiert, am Ziel wird nichts gelöscht.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(onClick = { pickTree.launch(null) }) { Text(if (where.isEmpty()) "Ziel-Ordner wählen" else where, maxLines = 1) }
                    }
                    BackupJob.Target.SERVER -> {
                        if (Store.servers.isEmpty()) Text("Noch kein Server gespeichert. Lege ihn unter Dateien › Netzwerk an.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        Store.servers.forEach { c ->
                            Row(Modifier.fillMaxWidth().selectable(serverId == c.id) { serverId = c.id }, verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(serverId == c.id, { serverId = c.id }); Text("${c.name} (${c.proto.label})")
                            }
                        }
                        OutlinedTextField(path, { path = it }, Modifier.fillMaxWidth(), label = { Text("Ordner auf dem Server (leer = Startordner)") }, singleLine = true)
                        Text("Ordner werden gespiegelt, am Ziel wird nichts gelöscht.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Text("Wann", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp))
                ChoiceRow(listOf("Von Hand", "Täglich", "Wöchentlich"), schedule) { schedule = it }
                if (schedule > 0) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Nur im WLAN", Modifier.weight(1f)); Switch(wifi, { wifi = it })
                }
                if (schedule > 0) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Nur beim Aufladen")
                        Text("Startet, sobald das Handy am Ladekabel hängt", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(charge, { charge = it })
                }
                // picked 4A: also as soon as a USB stick or SD card is put in (any schedule, also „Von Hand“)
                if (target != BackupJob.Target.SERVER) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Wenn USB-Stick oder SD-Karte erkannt")
                        Text("Sichert, sobald ein Stick oder eine Karte eingesteckt wird, höchstens einmal pro Stunde", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(usb, { usb = it })
                }
                if (appData) {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    OutlinedTextField(pw, { pw = it }, Modifier.fillMaxWidth(), label = { Text("Passwort für App-Daten (optional)") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation())
                    Text("Verschlüsselt die App-Daten (AES-256). Es wird sicher auf diesem Handy gespeichert, damit automatische Läufe ohne Nachfrage gehen.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (pwLost && pw.isEmpty()) Text("Passwort der Sicherung neu eingeben: Das gespeicherte Passwort lässt sich auf diesem Handy nicht öffnen. Bis dahin wird nicht gesichert.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = {
                onSave(BackupJob(
                    id = initial?.id ?: System.currentTimeMillis(), name = name.trim(), appData = appData, folders = folders, target = target,
                    uri = if (target == BackupJob.Target.SERVER) "" else uri,
                    where = if (target == BackupJob.Target.SERVER) Store.servers.firstOrNull { it.id == serverId }?.let { "${it.name}${if (path.isNotBlank()) " · " + path.trim() else ""}" } ?: "" else where,
                    serverId = serverId, path = path.trim(), schedule = schedule, wifiOnly = wifi, chargeOnly = charge, onUsb = usb && target != BackupJob.Target.SERVER,
                    // keep the unreadable password until a new one is typed: never fall back to an unprotected backup
                    pw = if (pw.isEmpty()) (if (pwLost && appData) initial?.pw ?: "" else "") else Secret.seal(pw),
                    names = initial?.names ?: emptyMap(),
                    lastRun = initial?.lastRun ?: 0, lastOk = initial?.lastOk ?: true, lastResult = initial?.lastResult ?: "",
                ))
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
    if (picking) FolderPickerDialog({ picking = false }) { f -> if (f.absolutePath !in folders) folders = folders + f.absolutePath; picking = false }
}

/** Simple folder chooser over all storages (internal, SD cards, USB sticks). */
@Composable
fun FolderPickerDialog(onDismiss: () -> Unit, onPick: (File) -> Unit) {
    val ctx = LocalContext.current
    val vols = remember { Volumes.all(ctx) }
    var cur by remember { mutableStateOf<File?>(null) }
    val atRoot = cur != null && vols.any { it.root == cur }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(cur?.let { c -> vols.firstOrNull { it.root == c }?.name ?: c.name } ?: "Ordner wählen") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                val c = cur
                if (c == null) vols.forEach { v ->
                    Text(v.name, Modifier.fillMaxWidth().clickable { cur = v.root }.padding(vertical = 12.dp))
                } else {
                    Row(Modifier.fillMaxWidth().clickable { cur = if (atRoot) null else c.parentFile }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ArrowUpward, null, Modifier.size(20.dp)); Text("  Zurück")
                    }
                    (c.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }?.sortedBy { it.name.lowercase() } ?: emptyList()).forEach { d ->
                        Row(Modifier.fillMaxWidth().clickable { cur = d }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Folder, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary); Text("  " + d.name)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = cur != null, onClick = { cur?.let(onPick) }) { Text("Diesen Ordner wählen") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
