package com.multiapp.screens

import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.ErrorText
import com.multiapp.data.Kdbx
import com.multiapp.data.Passkeys
import com.multiapp.data.PwCheck
import com.multiapp.data.PwImport
import com.multiapp.data.Safe
import com.multiapp.data.SafeSecrets
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.Status
import com.multiapp.ui.anz
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** „Passwort-Check“ above the Zugangsdaten (long-run 12B): one line for each finding, a tap shows only those. */
@Composable
fun PwCheckCard(r: PwCheck.Report, only: String, onOnly: (String) -> Unit) {
    @Composable fun line(icon: ImageVector, tint: Color, text: String, key: String?) {
        Row(Modifier.fillMaxWidth().clip(rs(10)).clickable(enabled = key != null) { key?.let(onOnly) }.padding(vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, Modifier.size(20.dp), tint = tint)
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            if (key != null) Text(if (only == key) "Alle zeigen" else "Zeigen", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
    Surface(shape = rs(16), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("Passwort-Check", style = MaterialTheme.typography.titleSmall)
            if (r.reused.isNotEmpty()) line(Icons.Rounded.Error, MaterialTheme.colorScheme.error, "${r.reused.size} mehrfach benutzt", "reused")
            if (r.weak.isNotEmpty()) line(Icons.Rounded.Warning, Status.ACHTUNG.fg(), "${r.weak.size} zu kurz oder leicht zu erraten", "weak")
            if (r.fine > 0) line(Icons.Rounded.CheckCircle, Status.GUT.fg(), "${r.fine} in Ordnung", null)
        }
    }
}

/** One passkey below the Zugangsdaten: site and account, the bin puts it under „Gelöscht“. */
@Composable
fun PasskeyRow(k: Passkeys.Passkey) {
    val ctx = LocalContext.current
    var ask by remember { mutableStateOf(false) }
    Surface(shape = rs(16), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Fingerprint, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(k.rp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(k.user, "seit " + com.multiapp.ui.fmtDate(k.made)).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { ask = true }) { Icon(Icons.Rounded.Delete, "Passkey löschen") }
        }
    }
    if (ask) ConfirmDialog("Passkey löschen?", "Die Anmeldung bei ${k.rp} geht dann nicht mehr mit diesem Passkey. Er bleibt noch ${anz(Safe.BIN_DAYS, "Tag")} unter „Gelöscht“.",
        onDismiss = { ask = false }) { ask = false; SafeSecrets.removeKey(ctx, k.id) }
}

/**
 * Tresor › ⋮ › „Passwörter übernehmen …“ (long-run 12A): the export of Google/Chrome, Bitwarden or others, or a KeePass
 * file. Shows what is inside first; the readable export file can be deleted at the end, because everybody could read it.
 */
@Composable
fun PwImportDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var file by remember { mutableStateOf<Uri?>(null) }
    var name by remember { mutableStateOf("") }
    var haul by remember { mutableStateOf<PwImport.Haul?>(null) }
    var locked by remember { mutableStateOf<ByteArray?>(null) }
    var pw by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var drop by remember { mutableStateOf(true) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u == null) return@rememberLauncherForActivityResult
        err = null; haul = null; locked = null; file = u; busy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    name = ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }.orEmpty()
                    val b = ctx.contentResolver.openInputStream(u)?.use { it.readNBytesUpTo(MAX + 1) } ?: error("leer")
                    if (b.size > MAX) throw PwImport.Unreadable("Die Datei ist zu groß für eine Passwort-Datei.")
                    if (Kdbx.isKdbx(b)) b to null else null to PwImport.read(b)
                }
            }
            busy = false
            r.onSuccess { (l, h) -> locked = l; haul = h; drop = h != null && h.skipped == 0 }
                .onFailure { err = if (it is PwImport.Unreadable) it.message else "Die Datei lässt sich nicht lesen: " + ErrorText.of(it) }
        }
    }
    fun open() {
        val b = locked ?: return
        busy = true; err = null
        scope.launch {
            val r = withContext(Dispatchers.Default) { runCatching { Kdbx.read(b, pw) } }
            busy = false
            r.onSuccess { haul = it; locked = null; pw = ""; drop = false }
                .onFailure { err = when (it) { is Kdbx.WrongPassword -> "Falsches Passwort"; is PwImport.Unreadable -> it.message; is OutOfMemoryError -> "Diese KeePass-Datei braucht mehr Speicher, als das Handy hergibt"; else -> "Die Datei lässt sich nicht lesen" } }
        }
    }
    val h = haul
    val dup = remember(h) { h?.let { SafeSecrets.known(it.entries).size } ?: 0 }
    // the KeePass file is the person's own, encrypted store and stays
    val plain = h != null && !name.endsWith(".kdbx", true) && h.from != "KeePass"
    fun take() {
        val x = haul ?: return
        if (!Safe.open) { toast(ctx, "Der Tresor ist zu, bitte noch einmal"); onDismiss(); return }
        val t = SafeSecrets.importLogins(ctx, x.entries)
        if (!t.saved) { onDismiss(); return }
        val what = listOfNotNull("${t.logins} übernommen", if (t.codes > 0) anz(t.codes, "Code") else null, if (t.known > 0) "${t.known} schon da" else null).joinToString(", ")
        val u = file
        onDismiss()
        if (!plain || !drop || u == null) { toast(ctx, what); return }
        kotlinx.coroutines.MainScope().launch {
            val gone = withContext(Dispatchers.IO) {
                // straight away for good: in the Papierkorb the passwords would still be readable
                runCatching { Pickers.fileOf(ctx, u)?.delete() }.getOrNull() == true ||
                    runCatching { DocumentsContract.deleteDocument(ctx.contentResolver, u) }.getOrDefault(false)
            }
            toast(ctx, if (gone) "$what, Datei gelöscht" else "$what. Die Datei „$name“ ließ sich nicht löschen, bitte selbst löschen.")
        }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Passwörter übernehmen") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    busy -> Text(if (locked != null) "Wird entschlüsselt, das kann ein paar Sekunden dauern …" else "Wird gelesen …")
                    locked != null -> {
                        Text("„$name“ ist mit einem eigenen Passwort verschlüsselt. Es wird nur jetzt gebraucht und nicht gespeichert.")
                        OutlinedTextField(pw, { pw = it; err = null }, label = { Text("KeePass-Passwort") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    }
                    h != null -> {
                        Text("${h.from}: ${anz(h.entries.size, "Eintrag")}", style = MaterialTheme.typography.titleMedium)
                        val codes = h.entries.count { it.otp.isNotBlank() }
                        if (codes > 0) Text("${anz(codes, "Bestätigungscode")} (Zwei-Faktor) kommen unter „Codes“.", style = MaterialTheme.typography.bodyMedium)
                        if (dup > 0) Text("$dup davon sind schon im Tresor und werden nicht doppelt angelegt.", style = MaterialTheme.typography.bodyMedium)
                        if (h.skipped > 0) Text("${anz(h.skipped, "Eintrag")} ohne Passwort (z. B. Notizen, Karten) ${if (h.skipped == 1) "bleibt" else "bleiben"} weg.", style = MaterialTheme.typography.bodyMedium)
                        if (plain) Row(Modifier.fillMaxWidth().clip(rs(10)).clickable { drop = !drop }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(drop, { drop = it })
                            Column { Text("Exportdatei danach löschen"); Text("In ihr stehen alle Passwörter lesbar. Sie wird endgültig gelöscht.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                    else -> {
                        Text("In der bisherigen App die Passwörter exportieren und die Datei hier wählen:")
                        listOf("Google / Chrome" to ".csv · Passwortmanager › Einstellungen › Passwörter exportieren", "Bitwarden" to ".json oder .csv · Einstellungen › Tresor exportieren (nicht verschlüsselt)",
                            "KeePass" to ".kdbx · die Datei selbst, ihr Passwort wird gefragt").forEach { (a, b) ->
                            Column { Text(a, style = MaterialTheme.typography.titleSmall); Text(b, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        Text("Andere .csv mit den Spalten Webseite, Benutzer und Passwort gehen auch. Alles bleibt auf dem Handy.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            when {
                busy -> {}
                locked != null -> TextButton(enabled = pw.isNotEmpty(), onClick = { open() }) { Text("Öffnen") }
                h != null -> TextButton(enabled = h.entries.isNotEmpty(), onClick = { take() }) { Text("Übernehmen") }
                else -> TextButton(onClick = { pick.launch(arrayOf("*/*")) }) { Text("Datei wählen") }
            }
        },
        dismissButton = { if (!busy) TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

private const val MAX = 32 * 1024 * 1024

/** Up to [n] bytes; InputStream.readNBytes only exists from Android 13. */
private fun java.io.InputStream.readNBytesUpTo(n: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(65536)
    while (out.size() < n) { val r = read(buf, 0, minOf(buf.size, n - out.size())); if (r < 0) break; out.write(buf, 0, r) }
    return out.toByteArray()
}
