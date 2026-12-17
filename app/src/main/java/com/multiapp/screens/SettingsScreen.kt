package com.multiapp.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as SysSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.multiapp.data.CalendarRepo
import com.multiapp.data.FileOps
import com.multiapp.data.Store
import com.multiapp.ui.ModuleTopBar
import com.multiapp.ui.Nav
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.toast
import com.multiapp.data.Backup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(nav: Nav) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val cal = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++; Store.calVersion++ }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val contacts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++; Store.calVersion++ }

    Scaffold(topBar = { ModuleTopBar("Einstellungen", nav) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            Section("Startseite") { CustomizeContent(scroll = false) }
            Section("Berechtigungen") { androidx.compose.runtime.key(tick) {
                PermRow("Kalender", "Termine lesen und anlegen (synchron mit Google Kalender)", CalendarRepo.canRead(ctx)) {
                    cal.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
                }
                PermRow("Kontakte", "Geburtstage im Kalender anzeigen", com.multiapp.data.Birthdays.allowed(ctx)) {
                    contacts.launch(Manifest.permission.READ_CONTACTS)
                }
                PermRow("Alle Dateien", "Für den Dateimanager und Archive", FileOps.hasAccess()) {
                    runCatching { ctx.startActivity(Intent(SysSettings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}"))) }
                }
                PermRow("Updates installieren", "Damit sich Multi-App selbst aktualisieren kann", ctx.packageManager.canRequestPackageInstalls()) {
                    runCatching { ctx.startActivity(Intent(SysSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))) }
                }
                if (Build.VERSION.SDK_INT >= 33) {
                    val ok = ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    PermRow("Benachrichtigungen", "Für Erinnerungen an Aufgaben", ok) { notif.launch(Manifest.permission.POST_NOTIFICATIONS) }
                }
            } }
            Section("Schnelleinstellungen") { QuickTilesSection() }
            Section("Sicherung") { BackupSection() }
            Section("Sperre") { LockSection() }
            Section("Über") {
                UpdateSection()
                Text("Kalender, Aufgaben, Notizen, Dateien, Archive, Rechner und App-Sicherung in einer App. Deine Daten bleiben auf dem Gerät; geladen werden nur die Währungskurse der Europäischen Zentralbank und Updates von GitHub.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp))
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Text(title, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 6.dp))
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
private fun PermRow(title: String, sub: String, granted: Boolean, onGrant: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (granted) Text("Erlaubt", color = MaterialTheme.colorScheme.primary) else TextButton(onClick = onGrant) { Text("Erlauben") }
    }
}

@Composable
private fun BackupSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Pair<String, Map<String, ByteArray>>?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u ->
        if (u != null) scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Backup.export(ctx, u) } }
            toast(ctx, r.fold({ "Gesichert: $it" }, { "Sichern fehlgeschlagen: ${it.message}" }))
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Backup.read(ctx, u) } }
            r.onSuccess { pending = it }.onFailure { toast(ctx, it.message ?: "Datei nicht lesbar") }
        }
    }
    Text("Alle Aufgaben, Notizen (mit Fotos), Listen, Ordner und Einstellungen in einer Datei, z. B. für ein neues Handy. Termine liegen schon in deinem Kalender-Konto.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { save.launch("Multi-App-Sicherung-${java.time.LocalDate.now()}.zip") }) { Text("Sichern") }
        OutlinedButton(onClick = { open.launch(arrayOf("application/zip", "application/octet-stream")) }) { Text("Wiederherstellen") }
    }
    pending?.let { (json, images) ->
        ConfirmDialog("Sicherung wiederherstellen?", "Deine aktuellen Aufgaben, Notizen und Einstellungen werden durch die Sicherung ersetzt.",
            "Wiederherstellen", { pending = null }) {
            pending = null
            runCatching { Backup.apply(ctx, json, images) }
                .onSuccess { toast(ctx, "Wiederhergestellt: ${Store.notes.size} Notizen, ${Store.tasks.size} Aufgaben") }
                .onFailure { toast(ctx, "Wiederherstellen fehlgeschlagen: ${it.message}") }
        }
    }
}


/** Lets the person add the quick settings tiles (Android 13+ asks directly, older versions explain how). */
@Composable
private fun QuickTilesSection() {
    val ctx = LocalContext.current
    Text("Kacheln für die Schnelleinstellungen (Wischen von oben):", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    val tiles = listOf(
        Triple(com.multiapp.data.NoteTile::class.java, "Neue Notiz", com.multiapp.R.drawable.tile_note),
        Triple(com.multiapp.data.TaskTile::class.java, "Neue Aufgabe", com.multiapp.R.drawable.tile_task),
        Triple(com.multiapp.data.CalcTile::class.java, "Rechner", com.multiapp.R.drawable.tile_calc),
        Triple(com.multiapp.data.ScanTile::class.java, "Dokument scannen", com.multiapp.R.drawable.tile_scan),
        Triple(com.multiapp.data.QrTile::class.java, "QR-Code scannen", com.multiapp.R.drawable.tile_qr),
    )
    tiles.forEach { (cls, label, icon) ->
        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f))
            TextButton(onClick = {
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    val sbm = ctx.getSystemService(android.app.StatusBarManager::class.java)
                    sbm.requestAddTileService(
                        android.content.ComponentName(ctx, cls), label,
                        android.graphics.drawable.Icon.createWithResource(ctx, icon), ctx.mainExecutor,
                    ) { }
                } else {
                    com.multiapp.ui.toast(ctx, "Schnelleinstellungen öffnen › Bearbeiten (Stift) › \"$label\" nach oben ziehen")
                }
            }) { Text("Hinzufügen") }
        }
    }
}
