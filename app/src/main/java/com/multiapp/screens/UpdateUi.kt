package com.multiapp.screens

import com.multiapp.ui.rs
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.multiapp.data.Release
import com.multiapp.data.Updater
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private fun mb(bytes: Long) = String.format(Locale.GERMANY, "%.1f MB", bytes / 1_048_576.0)

private fun notesText(notes: String) = notes.ifBlank { "Fehlerbehebungen und Verbesserungen." }

/** Start page banner shown while a newer release is available. */
@Composable
fun UpdateBanner(rel: Release, onClick: () -> Unit) {
    Surface(
        shape = rs(16),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.SystemUpdate, null)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                val p = Updater.progress
                Text(if (p != null) "Update wird geladen …" else "Update ${rel.name} verfügbar", fontWeight = FontWeight.Medium)
                Text(notesText(rel.notes).lineSequence().first().removePrefix("- ").take(60),
                    style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            val p = Updater.progress
            Text(if (p != null) "${(p * 100).toInt()} %" else "Aktualisieren", fontWeight = FontWeight.Medium)
        }
    }
}

/** Release notes, then a progress bar while the APK loads; the app closes when Android installs it. */
@Composable
fun UpdateDialog(rel: Release, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = Updater.progress
    AlertDialog(
        onDismissRequest = { if (p == null) onDismiss() },
        title = { Text("Version ${rel.name}") },
        text = {
            Column {
                if (rel.size > 0) Text(mb(rel.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(notesText(rel.notes), Modifier.padding(top = 8.dp).heightIn(max = 260.dp).verticalScroll(rememberScrollState()))
                if (p != null) {
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (p >= 1f) "Wird installiert …" else "Wird geladen …", style = MaterialTheme.typography.bodySmall)
                        Text("${(p * 100).toInt()} %", style = MaterialTheme.typography.bodySmall)
                    }
                    LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                }
                Updater.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 10.dp)) }
            }
        },
        confirmButton = {
            if (p == null) TextButton(onClick = {
                if (Updater.ensureInstallAllowed(ctx)) scope.launch { Updater.downloadAndInstall(ctx, rel) }
            }) { Text("Aktualisieren") }
        },
        dismissButton = { if (p == null) TextButton(onClick = onDismiss) { Text("Später") } },
    )
}

@Composable
fun WhatsNewDialog(rel: Release, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Neu in ${rel.name}") },
        text = { Text(notesText(rel.notes), Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    )
}

/** Settings › Über: version, check button and the automatic update switch. */
@Composable
fun UpdateSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf(false) }
    val rel = Updater.available
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = rs(12), color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp)) {
            Icon(Icons.Rounded.SystemUpdate, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(10.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Multi-App ${Updater.currentName(ctx)}", fontWeight = FontWeight.Medium)
            val sub = when {
                Updater.checking -> "Suche nach Updates …"
                rel != null -> "Version ${rel.name} ist verfügbar"
                Updater.error != null -> Updater.error!!
                Updater.lastCheck > 0 -> "Aktuell · geprüft " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.GERMANY).format(Date(Updater.lastCheck))
                else -> "Noch nicht geprüft"
            }
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    com.multiapp.ui.WrapRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (rel != null) {
            Button(onClick = { dialog = true }) {
                Icon(Icons.Rounded.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Aktualisieren")
            }
        } else {
            FilledTonalButton(onClick = { scope.launch { Updater.check(ctx) } }, enabled = !Updater.checking) {
                Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Nach Updates suchen")
            }
        }
    }
    Text(if (Updater.auto) "Automatisch: ${Updater.everyLabel(Updater.every)}${if (Updater.wifi) ", nur im WLAN" else ""}. Wartet, bis nichts mehr läuft." else "Automatische Updates sind aus (Online-Funktionen oben).",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
    // an automatic update that waits for running work (copying, music, an alarm …)
    if (Updater.auto) Updater.waiting?.let { w ->
        Text("Update $w · neuer Versuch in 1 Std.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
    }
    if (dialog && rel != null) UpdateDialog(rel) { dialog = false }
    if (Updater.auto) {
        PrefChoice(UPDATE_WHICH, if (Updater.calm) "Erst wenn 2 Tage keine neuere kam. Schnelle Korrekturen sind dann schon drin." else "Jede neue Version, sobald sie da ist.",
            listOf("Sofort", "Ruhig"), if (Updater.calm) 1 else 0, def = 0) { Updater.setCalm(ctx, it == 1) }
        if (Updater.calm && rel != null && Updater.offered == null) Text("Version ${rel.name} kommt von selbst am ${ripeDay(rel)}, wenn bis dahin keine neuere erscheint. Mit „Aktualisieren“ sofort.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 2.dp))
    }
    UpdateBackupPart()
}

/** Title of the choice in Einstellungen › Hilfe und Über (also searchable). */
const val UPDATE_WHICH = "Welche Updates"

private fun ripeDay(rel: Release) = java.text.SimpleDateFormat("EEEE, HH:mm", Locale.GERMANY)
    .format(Date(rel.at + Updater.CALM_DAYS * 86_400_000L)) + " Uhr"

/** „Vor jedem Update sichern“: the switch, the last backup made for an update and the way back. */
@Composable
private fun UpdateBackupPart() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val last = remember(tick, Updater.progress) { com.multiapp.data.UpdateBackup.last(ctx) }
    PrefSwitch("Vor jedem Update sichern", "Eine Sicherung in der App, falls eine Version Ärger macht. Ohne den Tresor, den ein Update nicht anfasst.",
        Updater.backup, def = true) { Updater.setBackup(ctx, it) }
    Text(if (last == null) "Noch keine Sicherung vor einem Update."
        else "Letzte Sicherung: ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.GERMANY).format(Date(last.time))}, Version ${last.version}, ${mb(last.file.length())}",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = {
            busy = true
            scope.launch {
                val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { com.multiapp.data.UpdateBackup.make(ctx) } }
                busy = false; tick++
                com.multiapp.ui.toast(ctx, r.fold({ "Gesichert" }, { "Sicherung fehlgeschlagen: ${com.multiapp.data.ErrorText.of(it)}" }))
            }
        }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(if (busy) "Sichert …" else "Jetzt sichern") }
        if (last != null) RestoreButton("Zurückholen", Modifier.weight(1f), from = android.net.Uri.fromFile(last.file))
    }
}

/** The steps of „Damit Updates weiter gehen“; the text after | explains. */
private val GUIDE = listOf(
    "Entwickleroptionen öffnen|Einstellungen des Handys › Telefoninfo (bei Samsung noch „Softwareinformationen“): 7-mal auf „Buildnummer“ tippen. Danach stehen sie unter „System“ oder ganz unten.",
    "„Apps von nicht verifizierten Entwicklern zulassen“ einschalten|Den Schritten auf dem Bildschirm folgen: Displaysperre bestätigen, Handy neu starten.",
    "Einmal 24 Stunden warten|Das verlangt Android als Schutz vor Betrügern. Danach nie wieder.",
    "„Dauerhaft“ wählen|Nicht „7 Tage“. Danach gehen Updates wieder, eventuell mit einem „Trotzdem installieren“.",
)

/**
 * „Damit Updates weiter gehen“ (long run 1C): from 2027 on Android asks for registered developers outside the Play Store.
 * Says honestly what that means here and leads to the phone's own switch.
 */
@Composable
fun InstallGuide() {
    val ctx = LocalContext.current
    var ticked by remember { mutableStateOf(Updater.guideSteps(ctx)) }
    if (Updater.blocked) Surface(shape = rs(14), color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Text("Android hat das letzte Update nicht erlaubt, weil Multi-App nicht aus dem Play Store kommt. Deine Daten sind sicher, die App läuft normal weiter. Mit diesen Schritten geht es wieder:",
            Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
    }
    Text("Ab 2027 lässt Android Apps von außerhalb des Play Stores nur noch zu, wenn der Entwickler angemeldet ist, oder wenn du es auf deinem Handy selbst erlaubst. " +
        "Solange Updates ankommen, musst du nichts tun. Den Schalter gibt es noch nicht auf jedem Handy.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    GUIDE.forEachIndexed { i, s ->
        val on = i in ticked
        val flip = { ticked = if (on) ticked - i else ticked + i; Updater.setGuideSteps(ctx, ticked) }
        Row(Modifier.fillMaxWidth().clickable { flip() }.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Checkbox(on, { flip() })
            Column(Modifier.weight(1f)) {
                Text("${i + 1}. ${s.substringBefore('|')}", style = MaterialTheme.typography.bodyMedium)
                Text(s.substringAfter('|'), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    FilledTonalButton(onClick = {
        // the developer options when they are on already, otherwise the page with the build number
        val devOn = runCatching { android.provider.Settings.Global.getInt(ctx.contentResolver, android.provider.Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1 }.getOrDefault(false)
        val tries = listOfNotNull(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS.takeIf { devOn },
            android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS, android.provider.Settings.ACTION_SETTINGS)
        if (tries.none { a -> runCatching { ctx.startActivity(android.content.Intent(a)) }.isSuccess }) com.multiapp.ui.toast(ctx, "Bitte die Einstellungen des Handys öffnen")
    }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("Hinführen") }
}
