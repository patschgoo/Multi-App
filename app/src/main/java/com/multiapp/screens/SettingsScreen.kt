package com.multiapp.screens

import com.multiapp.ui.rs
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
import com.multiapp.data.Setup
import com.multiapp.ui.ModuleTopBar
import com.multiapp.ui.Nav
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.toast
import com.multiapp.data.Backup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.Check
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

    Scaffold(topBar = { ModuleTopBar("Einstellungen", nav) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            Section("Hilfe und Einrichtung") {
                Text("Alle Funktionen erklärt, mit Suche. Oder die Fragen vom ersten Start noch einmal durchgehen.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { com.multiapp.data.Help.show = true }) { Text("Hilfe") }
                    OutlinedButton(onClick = { Setup.show = true }) { Text("Einrichtung starten") }
                }
            }
            Section("Aussehen") { LookSection() }
            Section("Designs") { DesignsSection() }
            Section("Startseite") { CustomizeContent(scroll = false) }
            Section("Aufgaben") { TasksPrefs() }
            Section("Notizen") { NotesPrefs() }
            Section("Kalender") { CalendarPrefs() }
            Section("Dateien") { FilesPrefs() }
            Section("Rechner") { CalcPrefs() }
            Section("App-Symbol") { IconSection() }
            Section("Widgets") { WidgetLookSection() }
            Section("Bedienung") { FeelSection() }
            Section("Berechtigungen") { PermissionsContent() }
            Section("Online-Funktionen") { OnlineContent() }
            Section("Schnelleinstellungen") { QuickTilesSection() }
            Section("Sicherung") { BackupSection() }
            Section("Automatische Sicherung") { CloudBackupSection() }
            Section("Sperre") { LockSection() }
            Section("Über") {
                UpdateSection()
                Text("Kalender, Aufgaben, Notizen, Dateien, Archive, Rechner und App-Sicherung in einer App. Deine Daten bleiben auf dem Gerät. Ins Internet geht die App nur mit den Online-Funktionen, die du selbst einschaltest.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp))
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Permissions with what each is for; also a step of the first-start setup. */
@Composable
fun PermissionsContent() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    // Re-check when coming back from Android's settings pages.
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    val cal = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++; Store.calVersion++ }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val contacts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++; Store.calVersion++ }
    androidx.compose.runtime.key(tick) {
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
                PermRow("Benachrichtigungen", "Für Erinnerungen an Aufgaben, Termine und Notizen", ok) { notif.launch(Manifest.permission.POST_NOTIFICATIONS) }
            }
        
    }
}

/** Picks a backup file (also from Google Drive etc.), asks for its password if needed, and restores it. */
@Composable
fun RestoreButton(label: String = "Wiederherstellen", onDone: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Pair<String, Map<String, ByteArray>>?>(null) }
    var askOpenPw by remember { mutableStateOf<Uri?>(null) }
    fun readBackup(u: Uri, pw: String?) = scope.launch {
        val r = withContext(Dispatchers.IO) { runCatching { Backup.read(ctx, u, pw) } }
        r.onSuccess { pending = it }.onFailure {
            if (it is Backup.NeedPassword) { if (pw != null) toast(ctx, "Falsches Passwort"); askOpenPw = u }
            else toast(ctx, it.message ?: "Datei nicht lesbar")
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) readBackup(u, null) }
    askOpenPw?.let { u ->
        PasswordDialog("Passwort der Sicherung", confirm = false, onDismiss = { askOpenPw = null }) { pw -> askOpenPw = null; readBackup(u, pw) }
    }
    OutlinedButton(onClick = { open.launch(arrayOf("application/zip", "application/octet-stream")) }) { Text(label) }
    pending?.let { (json, images) ->
        ConfirmDialog("Sicherung wiederherstellen?", "Deine aktuellen Aufgaben, Notizen und Einstellungen werden durch die Sicherung ersetzt.",
            "Wiederherstellen", { pending = null }) {
            pending = null
            runCatching { Backup.apply(ctx, json, images) }
                .onSuccess { onDone(); toast(ctx, "Wiederhergestellt: ${Store.notes.size} Notizen, ${Store.tasks.size} Aufgaben") }
                .onFailure { toast(ctx, "Wiederherstellen fehlgeschlagen: ${it.message}") }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Text(title, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 6.dp))
    Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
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
fun BackupSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var backupPw by remember { mutableStateOf<String?>(null) }
    var askSavePw by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u ->
        val pw = backupPw
        backupPw = null
        if (u != null) scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Backup.export(ctx, u, pw) } }
            toast(ctx, r.fold({ "Gesichert: $it" }, { "Sichern fehlgeschlagen: ${it.message}" }))
        }
    }
    val name = "Multi-App-Sicherung-${java.time.LocalDate.now()}.zip"
    if (askSavePw) PasswordDialog("Passwort für die Sicherung", confirm = true, onDismiss = { askSavePw = false }) { pw ->
        askSavePw = false; backupPw = pw; save.launch(name)
    }
    Text("Alle Aufgaben, Notizen (mit Fotos), Listen, Ordner und Einstellungen in einer Datei, z. B. für ein neues Handy. Termine im Handy-Kalender liegen schon in deinem Kalender-Konto, Termine im Multi-App-Kalender sind mit drin.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { if (Store.settings.backupPw) askSavePw = true else save.launch(name) }) { Text("Sichern") }
        RestoreButton()
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Mit Passwort schützen")
            Text("Die ganze Sicherung wird verschlüsselt (AES-256). Ohne Passwort lässt sie sich nicht wiederherstellen.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.Switch(Store.settings.backupPw, { Store.settings = Store.settings.copy(backupPw = it); Store.save() })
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


@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun LookSection() {
    val s = Store.settings
    fun set(n: com.multiapp.data.Settings) { Store.settings = n; Store.save() }
    var picker by remember { mutableStateOf(false) }
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        listOf("System", "Hell", "Dunkel").forEachIndexed { i, l ->
            SegmentedButton(s.themeMode == i, { set(s.copy(themeMode = i)) },
                SegmentedButtonDefaults.itemShape(i, 3)) { Text(l) }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Tiefschwarz")
            Text("Schwarzer Hintergrund im dunklen Design, spart Akku bei OLED", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.Switch(s.black, { set(s.copy(black = it)) })
    }
    Text("Akzentfarbe", Modifier.padding(top = 10.dp, bottom = 6.dp))
    // one row across the full width: every circle the same size, equal gaps, nothing left over at the sides
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        com.multiapp.ui.Accents.forEachIndexed { i, (name, c) ->
            val on = s.accent == i
            androidx.compose.foundation.layout.Box(
                Modifier.weight(1f).aspectRatio(1f).clip(androidx.compose.foundation.shape.CircleShape).background(c)
                    .border(if (on) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, androidx.compose.foundation.shape.CircleShape)
                    .clickable { set(s.copy(accent = i)) },
                contentAlignment = Alignment.Center,
            ) { if (on) androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Check, name, tint = androidx.compose.ui.graphics.Color.White) }
        }
        // own colour: rainbow ring, opens the picker
        val own = s.accent == com.multiapp.ui.Accents.size
        androidx.compose.foundation.layout.Box(
            Modifier.weight(1f).aspectRatio(1f).clip(androidx.compose.foundation.shape.CircleShape)
                .background(androidx.compose.ui.graphics.Brush.sweepGradient(listOf(
                    androidx.compose.ui.graphics.Color.Red, androidx.compose.ui.graphics.Color.Yellow, androidx.compose.ui.graphics.Color.Green,
                    androidx.compose.ui.graphics.Color.Cyan, androidx.compose.ui.graphics.Color.Blue, androidx.compose.ui.graphics.Color.Magenta,
                    androidx.compose.ui.graphics.Color.Red)))
                .border(if (own) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, androidx.compose.foundation.shape.CircleShape)
                .clickable { picker = true },
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(.5f).clip(androidx.compose.foundation.shape.CircleShape)
                .background(androidx.compose.ui.graphics.Color(s.customAccent)))
        }
    }
    if (picker) ColorPickerDialog(s.customAccent, onDismiss = { picker = false }) { c ->
        picker = false
        set(Store.settings.copy(accent = com.multiapp.ui.Accents.size, customAccent = c))
    }
    LookExtras()
}

/** Own accent colour: hue, saturation and brightness sliders, hex field and a live preview. */
@Composable
fun ColorPickerDialog(initial: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val start = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) } }
    var h by remember { mutableStateOf(start[0]) }
    var sat by remember { mutableStateOf(start[1]) }
    var v by remember { mutableStateOf(start[2]) }
    val argb = android.graphics.Color.HSVToColor(floatArrayOf(h, sat, v))
    var hex by remember { mutableStateOf("%06X".format(initial and 0xFFFFFF)) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Eigene Farbe") },
        text = {
            Column {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(56.dp).clip(rs(14))
                    .background(androidx.compose.ui.graphics.Color(argb)), contentAlignment = Alignment.Center) {
                    Text("Vorschau", color = androidx.compose.ui.graphics.Color.White)
                }
                Text("Farbton", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall)
                androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(10.dp).clip(rs(5))
                    .background(androidx.compose.ui.graphics.Brush.horizontalGradient((0..6).map {
                        androidx.compose.ui.graphics.Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f))) })))
                androidx.compose.material3.Slider(h, { h = it; hex = "%06X".format(android.graphics.Color.HSVToColor(floatArrayOf(h, sat, v)) and 0xFFFFFF) }, valueRange = 0f..360f)
                Text("Sättigung", style = MaterialTheme.typography.bodySmall)
                androidx.compose.material3.Slider(sat, { sat = it; hex = "%06X".format(android.graphics.Color.HSVToColor(floatArrayOf(h, sat, v)) and 0xFFFFFF) }, valueRange = 0.15f..1f)
                Text("Helligkeit", style = MaterialTheme.typography.bodySmall)
                androidx.compose.material3.Slider(v, { v = it; hex = "%06X".format(android.graphics.Color.HSVToColor(floatArrayOf(h, sat, v)) and 0xFFFFFF) }, valueRange = 0.3f..1f)
                androidx.compose.material3.OutlinedTextField(hex, { t ->
                    hex = t.uppercase().filter { it.isDigit() || it in 'A'..'F' }.take(6)
                    if (hex.length == 6) runCatching {
                        val hsv = FloatArray(3); android.graphics.Color.colorToHSV(android.graphics.Color.parseColor("#$hex"), hsv)
                        h = hsv[0]; sat = hsv[1].coerceAtLeast(0.15f); v = hsv[2].coerceAtLeast(0.3f)
                    }
                }, label = { Text("Hex-Code") }, prefix = { Text("#") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onPick(argb) }) { Text("Übernehmen") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
