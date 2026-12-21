package com.multiapp.screens

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.CrashLog
import com.multiapp.data.Store

/** Einstellungen › Sperre und Berechtigungen › Datenschutz (picked 17A). */
@Composable
fun PrivacySection() {
    val p = Store.prefs
    PrefSwitch("Tresor und gesperrte Notizen schützen", "Keine Bildschirmfotos, leere Vorschau in „Letzte Apps“. Nur solange ein Tresor-Inhalt oder eine entsperrte gesperrte Notiz zu sehen ist, sonst sind Bildschirmfotos überall möglich.",
        p.secureShots, def = com.multiapp.data.Prefs().secureShots) { setPrefs(p.copy(secureShots = it)) }
    // features 21C: Zugangsdaten from the Tresor in other apps, off until switched on
    val ctx = LocalContext.current
    var dlg by remember { mutableStateOf(false) }
    PrefValue("Autofill aus dem Tresor", if (com.multiapp.SafeAutofill.isOn(ctx)) "An" else "Aus",
        "Zugangsdaten beim Anmelden in anderen Apps einsetzen, nach Fingerabdruck") { dlg = true }
    if (dlg) SafeAutofillDialog { dlg = false }
}

/** Einstellungen › Hilfe und Über › Fehlerberichte (picked 19C): only on the phone, never sent. */
@Composable
fun CrashReportsSection() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val list = remember(tick) { CrashLog.list(ctx) }
    var open by remember { mutableStateOf<CrashLog.Report?>(null) }
    Text(if (list.isEmpty()) "Keine Fehlerberichte. Stürzt die App ab oder hängt, wird hier ein Bericht gespeichert. Er bleibt auf dem Handy und wird nie gesendet."
        else "Nur auf dem Handy gespeichert, nie gesendet. Zum Weitergeben: antippen, dann Teilen oder Kopieren.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    list.forEach { r ->
        Column(Modifier.fillMaxWidth().clickable { open = r }.padding(vertical = 8.dp)) {
            Text(r.title)
            Text(r.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (list.isNotEmpty()) TextButton(onClick = { list.forEach { it.file.delete() }; tick++ }) { Text("Alle löschen") }
    open?.let { r -> CrashReportDialog(r, onDelete = { r.file.delete(); open = null; tick++ }) { open = null } }
}

@Composable
fun CrashReportDialog(r: CrashLog.Report, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val text = remember(r) { runCatching { r.file.readText() }.getOrDefault("") }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text("Fehlerbericht") },
        text = {
            SelectionContainer {
                Text(text, Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                TextButton(onClick = {
                    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Multi-App Fehlerbericht").putExtra(Intent.EXTRA_TEXT, text)
                    runCatching { ctx.startActivity(Intent.createChooser(i, "Fehlerbericht teilen")) }
                }) { Text("Teilen") }
                TextButton(onClick = { com.multiapp.ui.copyText(ctx, text, "Fehlerbericht") }) { Text("Kopieren") }
            }
        },
        dismissButton = { TextButton(onClick = onDelete) { Text("Löschen") } })
}

/** Once after a crash: „Multi-App wurde unerwartet beendet · Bericht“; the button opens the newest report. */
@Composable
fun CrashNotice() {
    val ctx = LocalContext.current
    var show by remember { mutableStateOf<CrashLog.Report?>(null) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val newest = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            CrashLog.checkExits(ctx)
            if (CrashLog.takeUnseen(ctx)) CrashLog.list(ctx).firstOrNull() else null
        }
        if (newest != null) com.multiapp.ui.Undo.showAction(if (newest.anr) "Multi-App hing und wurde beendet." else "Multi-App wurde unerwartet beendet.", "Bericht") { show = newest }
    }
    show?.let { r -> CrashReportDialog(r, onDelete = { r.file.delete(); show = null }) { show = null } }
}
