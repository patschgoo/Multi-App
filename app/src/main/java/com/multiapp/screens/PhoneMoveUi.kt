package com.multiapp.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.multiapp.data.Backup
import com.multiapp.data.ErrorText
import com.multiapp.data.FileOps
import com.multiapp.data.PhoneMove
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * "Neues Handy": packs Multi-App (the APK) and all its data into one file to send to a new phone.
 * Share (Quick Share, Bluetooth, mail …) or save it (USB stick, SD card, Drive); no internet needed.
 */
@Composable
fun PhoneMoveButton(modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Button(onClick = { open = true }, modifier = modifier) {
        Icon(Icons.Rounded.PhoneAndroid, null, Modifier.size(18.dp))
        Text("Neues Handy: App und Daten mitnehmen", Modifier.padding(start = 8.dp))
    }
    if (open) PhoneMoveDialog { open = false }
}

@Composable
private fun PhoneMoveDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // Sent over Bluetooth, mail or chat: protected by default, the file holds server passwords and private notes
    var protect by remember { mutableStateOf(true) }
    var askPw by remember { mutableStateOf<String?>(null) } // "share" or "save" while the password is asked
    var pw by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val name = remember { PhoneMove.fileName() }

    fun share(p: String?) {
        busy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
                    dir.listFiles()?.filter { it.name.startsWith("Multi-App-Umzug-") }?.forEach { it.delete() }
                    File(dir, name).also { PhoneMove.build(ctx, p, it) }
                }
            }
            busy = false
            r.onSuccess { FileOps.share(ctx, listOf(it)); onClose() }
                .onFailure { toast(ctx, "Packen fehlgeschlagen: ${ErrorText.of(it)}") }
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u ->
        val p = pw
        pw = null
        if (u == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val tmp = File.createTempFile("umzug", ".zip", Backup.workDir(ctx))
                    try {
                        PhoneMove.build(ctx, p, tmp)
                        (Backup.openTruncating(ctx, u) ?: throw IllegalStateException("Datei konnte nicht geschrieben werden"))
                            .use { o -> tmp.inputStream().use { it.copyTo(o) } }
                    } finally { tmp.delete() }
                }
            }
            busy = false
            toast(ctx, r.fold({ "Gespeichert: $name" }, { "Speichern fehlgeschlagen: ${ErrorText.of(it)}" }))
            if (r.isSuccess) onClose()
        }
    }
    fun go(what: String) {
        if (protect) { askPw = what; return }
        if (what == "share") share(null) else save.launch(name)
    }
    askPw?.let { what ->
        PasswordDialog("Passwort für den Umzug", confirm = true, onDismiss = { askPw = null }) { p ->
            askPw = null
            if (what == "share") share(p) else { pw = p; save.launch(name) }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        icon = { Icon(Icons.Rounded.PhoneAndroid, null) },
        title = { Text("Auf ein neues Handy umziehen") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Packt Multi-App selbst und alle deine Daten in eine Datei. Schick sie per Quick Share, Bluetooth, Kabel, USB-Stick oder E-Mail aufs neue Handy. Kein Internet nötig.")
                BackupParts(Modifier.fillMaxWidth().padding(top = 10.dp))
                Text("Auf dem neuen Handy", Modifier.padding(top = 12.dp, bottom = 4.dp), fontWeight = FontWeight.Medium)
                listOf(
                    "Datei öffnen, z. B. in „Dateien“, und „${PhoneMove.APK}“ antippen: Multi-App wird installiert.",
                    "Multi-App öffnen › „Aus Sicherung wiederherstellen“ › dieselbe Datei wählen.",
                    "Sperre und Berechtigungen neu einrichten. Die Sperre reist aus Sicherheitsgründen nicht mit.",
                ).forEachIndexed { i, t ->
                    Row(Modifier.padding(vertical = 2.dp)) {
                        Text("${i + 1}.", Modifier.padding(end = 6.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                        Text(t, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Row(Modifier.fillMaxWidth().clickable(enabled = !busy) { protect = !protect }.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Mit Passwort schützen (empfohlen)")
                        Text("Die Datei enthält deine Notizen und Server-Zugänge. Verschlüsselt mit AES-256.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(protect, { protect = it }, enabled = !busy)
                }
                Text("Andere Apps lassen sich so nicht mitnehmen: Android lässt keine App die Daten einer anderen lesen. Dafür beim Einrichten des neuen Handys „Apps und Daten kopieren“ (oder Smart Switch) nutzen.",
                    Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (busy) Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    Text("Wird gepackt und geprüft …", Modifier.padding(start = 12.dp))
                } else Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { go("save") }, modifier = Modifier.weight(1f)) { Text("Speichern") }
                    FilledTonalButton(onClick = { go("share") }, modifier = Modifier.weight(1f)) { Text("Senden") }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onClose, enabled = !busy) { Text("Schließen") } },
    )
}
