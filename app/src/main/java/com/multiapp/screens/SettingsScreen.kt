package com.multiapp.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Icon
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.layout.onGloballyPositioned
import com.multiapp.ui.anz

import com.multiapp.ui.choice
import com.multiapp.ui.rs
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as SysSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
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
    val files = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    androidx.compose.runtime.key(tick) {
            PermRow("Kalender", "Termine lesen und anlegen (synchron mit Google Kalender)", CalendarRepo.canRead(ctx)) {
                cal.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
            }
            PermRow("Kontakte", "Geburtstage im Kalender anzeigen", com.multiapp.data.Birthdays.allowed(ctx)) {
                contacts.launch(Manifest.permission.READ_CONTACTS)
            }
            PermRow("Alle Dateien", "Für den Dateimanager und Archive", FileOps.hasAccess()) {
                FileOps.askAccess(ctx) { files.launch(FileOps.LEGACY_PERMS) }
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

/** Picks a backup file (also from Google Drive etc.; or takes [from]), asks for its password if needed, and restores it. */
@Composable
fun RestoreButton(label: String = "Wiederherstellen", modifier: Modifier = Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, from: Uri? = null, onLooked: () -> Unit = {}, onDone: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Backup.Content?>(null) }
    var askOpenPw by remember { mutableStateOf<Uri?>(null) }
    var openPwErr by remember { mutableStateOf<String?>(null) }
    // Automatic uploads of folders in the file: listed and only kept on when the person ticks the box
    var newJobs by remember { mutableStateOf<List<com.multiapp.data.BackupJob>>(emptyList()) }
    var keepJobs by remember { mutableStateOf(false) }
    var noTresor by remember { mutableStateOf(false) }
    // long run 8A: look inside and take back single things
    var look by remember { mutableStateOf<Backup.Content?>(null) }
    look?.let { c -> BackupLookPage("In der Sicherung", c.json, c.images) { look = null; onLooked() } }
    if (noTresor) androidx.compose.material3.AlertDialog(
        onDismissRequest = { noTresor = false },
        title = { Text("Tresor nicht übernommen") },
        text = { Text("Alles andere ist wiederhergestellt, der Tresor aus der Sicherung aber nicht: Er ist unvollständig oder der Speicher reicht nicht. Bewahre die Sicherung und das alte Handy auf, mach Platz und stelle noch einmal wieder her. Ein Tresor, der schon hier war, ist unverändert.") },
        confirmButton = { TextButton(onClick = { noTresor = false }) { Text("Verstanden") } },
    )
    fun readBackup(u: Uri, pw: String?) = scope.launch {
        val r = withContext(Dispatchers.IO) { runCatching { Backup.read(ctx, u, pw).let { it to com.multiapp.data.RestoreGuard.newUploadJobs(it.json) } } }
        r.onSuccess { (b, jobs) -> newJobs = jobs; keepJobs = false; pending = b }.onFailure {
            if (it is Backup.NeedPassword) { openPwErr = if (pw != null) "Falsches Passwort. Bitte noch einmal." else null; askOpenPw = u }
            else toast(ctx, com.multiapp.data.ErrorText.of(it))
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) readBackup(u, null) }
    askOpenPw?.let { u ->
        PasswordDialog("Passwort der Sicherung", confirm = false, onDismiss = { askOpenPw = null; openPwErr = null }, error = openPwErr) { pw -> askOpenPw = null; readBackup(u, pw) }
    }
    OutlinedButton(onClick = { if (from != null) readBackup(from, null) else open.launch(arrayOf("application/zip", "application/octet-stream")) }, modifier = modifier) {
        if (icon != null) Icon(icon, null, Modifier.padding(end = 8.dp).size(18.dp))
        Text(label)
    }
    pending?.let { c ->
        val newer = remember(c) { Store.formatOf(c.json) > Store.FORMAT }
        // p17 1A: a Tresor in the backup goes into an empty Tresor; over one with files the person decides
        val phoneSafe = remember(c) { com.multiapp.data.Safe.fileCount(ctx) }
        val backupSafe = remember(c) { c.tresorFiles }
        var replaceTresor by remember(c) { mutableStateOf(false) }
        val intro = "Deine aktuellen Aufgaben, Notizen und Einstellungen werden durch die Sicherung ersetzt." +
            if (newer) " Die Sicherung stammt aus einer neueren Version von Multi-App: Aktualisiere die App, damit alles übernommen wird." else ""
        val merged = remember(c) { mergedText(c.extras.keys) }
        fun restore() {
            pending = null
            val pause = if (keepJobs) emptySet<Long>() else newJobs.map { it.id }.toSet()
            val replace = replaceTresor || phoneSafe == 0
            scope.launch {
                runCatching { val r = Backup.apply(ctx, c, replace); com.multiapp.data.RestoreGuard.pause(ctx, pause); r }
                    .onSuccess { r ->
                        val bad = r.bad
                        if (backupSafe > 0 && replace && r.tresor != com.multiapp.data.Safe.Import.OK) noTresor = true
                        onDone()
                        toast(ctx, "Wiederhergestellt: ${anz(Store.notes.size, "Notiz")}, ${anz(Store.tasks.size, "Aufgabe")}" +
                            (if (r.tresor == com.multiapp.data.Safe.Import.OK && backupSafe > 0) ", Tresor (mit seinem Passwort öffnen)" else "") +
                            if (bad > 0) " ($bad beschädigte Einträge übersprungen)" else "")
                    }
                    .onFailure { toast(ctx, "Wiederherstellen fehlgeschlagen: ${com.multiapp.data.ErrorText.of(it)}") }
            }
        }
        val inside = remember(c) { Backup.contents(c) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Sicherung wiederherstellen?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (inside.isNotEmpty()) {
                        Text("In dieser Sicherung", fontWeight = FontWeight.Medium)
                        inside.forEach { (what, n) ->
                            Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                                Text(what, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                Text(n, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    Text(intro, Modifier.padding(top = 10.dp))
                    if (merged != null) Text(merged, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
                    if (backupSafe > 0 && phoneSafe > 0) {
                        Text("In der Sicherung ist ein Tresor ($backupSafe ${if (backupSafe == 1) "Datei" else "Dateien"}). Auf diesem Handy ist schon einer ($phoneSafe ${if (phoneSafe == 1) "Datei" else "Dateien"}).",
                            Modifier.padding(top = 10.dp), fontWeight = FontWeight.Medium)
                        Row(Modifier.fillMaxWidth().clickable { replaceTresor = false }.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.RadioButton(!replaceTresor, { replaceTresor = false })
                            Text("Meinen Tresor behalten (Tresor der Sicherung weglassen)", style = MaterialTheme.typography.bodySmall)
                        }
                        Row(Modifier.fillMaxWidth().clickable { replaceTresor = true }, verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.RadioButton(replaceTresor, { replaceTresor = true })
                            Text("Tresor der Sicherung übernehmen (ersetzt meinen; er bleibt aufgehoben, bis der neue einmal geöffnet wurde)", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (newJobs.isNotEmpty()) {
                        Text("Die Sicherung enthält automatische Sicherungen, die Ordner hochladen:", Modifier.padding(top = 10.dp), fontWeight = FontWeight.Medium)
                        newJobs.forEach { Text("• " + com.multiapp.data.RestoreGuard.describe(it), style = MaterialTheme.typography.bodySmall) }
                        Row(Modifier.fillMaxWidth().clickable { keepJobs = !keepJobs }.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Checkbox(keepJobs, { keepJobs = it })
                            Text("Automatisch weiterlaufen lassen (sonst pausiert, „Nur von Hand“)", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                com.multiapp.ui.DialogButtons(com.multiapp.ui.Act("Wiederherstellen") { restore() },
                    com.multiapp.ui.Act("Nur Einzelnes zurückholen") { pending = null; look = c },
                    com.multiapp.ui.Act("Abbrechen") { pending = null })
            },
        )
    }
}

/** The extra parts of a backup in words ("Bibliothek, Lese-Positionen …"), or null when it has none (p17 2A). */
private fun mergedText(names: Set<String>): String? {
    val l = listOfNotNull(
        "Bibliothek".takeIf { "library.json" in names },
        "Lese-Positionen".takeIf { "reading.json" in names },
        "Playlists".takeIf { "audio.json" in names },
        "Dokumente-Schlagwörter".takeIf { "docs.json" in names },
        "QR-Verlauf".takeIf { Backup.QR_HISTORY in names },
        "Zuletzt geöffnet".takeIf { "opened.json" in names || "tool_recent.json" in names },
    )
    if (l.isEmpty()) return null
    return l.joinToString(", ") + " werden zusammengelegt: was auf dem Handy schon ist, bleibt; was aus der Sicherung fehlt, kommt dazu."
}

/**
 * Where the parts (Sections) of a long settings page sit, for the row of part chips on top (look 13C).
 * [content] is the scrolled content of the page; each Section puts its heading in [spots].
 */
internal class SectionSpots {
    var content: androidx.compose.ui.layout.LayoutCoordinates? = null
    val spots = HashMap<String, androidx.compose.ui.layout.LayoutCoordinates>()

    /** Top of the part [title] within the scrolled content, in px; null while it isn't laid out. */
    fun top(title: String): Int? {
        val c = content ?: return null
        val s = spots[title] ?: return null
        if (!c.isAttached || !s.isAttached) return null
        return c.localPositionOf(s, androidx.compose.ui.geometry.Offset.Zero).y.toInt().coerceAtLeast(0)
    }
}

/** The page's [SectionSpots] while it shows part chips; null elsewhere. */
internal val LocalSectionSpots = androidx.compose.runtime.staticCompositionLocalOf<SectionSpots?> { null }

@Composable
internal fun Section(title: String, content: @Composable () -> Unit) {
    val spots = LocalSectionSpots.current
    // the spot is taken before the padding, so a jump shows the gap above the heading too
    Text(title, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium,
        modifier = (if (spots != null) Modifier.onGloballyPositioned { spots.spots[title] = it } else Modifier)
            .padding(start = 8.dp, top = 16.dp, bottom = 6.dp).semantics { heading() })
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
            r.onSuccess { toast(ctx, "Gesichert\n$it", com.multiapp.ui.MsgKind.OK) }
                .onFailure { toast(ctx, "Sichern fehlgeschlagen: ${com.multiapp.data.ErrorText.of(it)}") }
        }
    }
    val name = "Multi-App-Sicherung-${java.time.LocalDate.now()}.zip"
    if (askSavePw) PasswordDialog("Passwort für die Sicherung", confirm = true, onDismiss = { askSavePw = false }) { pw ->
        askSavePw = false; backupPw = pw; save.launch(name)
    }
    Text("Alle Aufgaben, Notizen (mit Fotos und früheren Versionen), Listen, Ordner, Einstellungen, Bibliothek, Lese-Positionen, Playlists und der Tresor (verschlüsselt) in einer Datei, z. B. für ein neues Handy. Termine im Handy-Kalender liegen schon in deinem Kalender-Konto, Termine im Multi-App-Kalender sind mit drin. Die Sperre ist nicht dabei: Sie wird auf dem neuen Handy neu eingerichtet.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    var calTick by remember { mutableStateOf(0) }
    BackupParts(Modifier.fillMaxWidth().padding(top = 8.dp), calTick)
    // one below the other, so no word is split (picked 2026-12-23, 1B)
    FilledTonalButton(onClick = { if (Store.settings.backupPw) askSavePw = true else save.launch(name) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Icon(Icons.Rounded.Save, null, Modifier.padding(end = 8.dp).size(18.dp))
        Text("Jetzt sichern")
    }
    RestoreButton(modifier = Modifier.fillMaxWidth(), icon = Icons.Rounded.Restore)
    // the shared settings row, so long-press gives „Auf Standard zurücksetzen“ and „Was macht das?“ here too
    Box(Modifier.padding(top = 4.dp)) {
        PrefSwitch("Mit Passwort schützen", "Die ganze Sicherung wird verschlüsselt (AES-256). Ohne Passwort lässt sie sich nicht wiederherstellen.",
            Store.settings.backupPw, def = false) { Store.settings = Store.settings.copy(backupPw = it); Store.save() }
    }
    // p6 5A: attachments of events and tasks, with their size
    val attSize by androidx.compose.runtime.produceState(-1L, com.multiapp.data.Attachments.version) {
        value = withContext(Dispatchers.IO) { runCatching { com.multiapp.data.Attachments.totalBytes(ctx) }.getOrDefault(0L) }
    }
    Box {
        PrefSwitch("Anhänge mitsichern", (if (attSize >= 0) android.text.format.Formatter.formatShortFileSize(ctx, attSize) + " · " else "") +
            "Fotos, Videos und Dateien an Terminen und Aufgaben. Anhänge gelöschter Termine und Aufgaben werden von selbst aufgeräumt.",
            Store.prefs.backupAtt, def = com.multiapp.data.Prefs().backupAtt) { setPrefs(Store.prefs.copy(backupAtt = it)) }
    }
    // check 0102, 11B
    val sound by androidx.compose.runtime.produceState<Pair<Long, Int>?>(null, com.multiapp.data.Recordings.version) {
        value = withContext(Dispatchers.IO) { runCatching { com.multiapp.data.Recordings.files(ctx).let { l -> l.sumOf { it.length() } to l.size } }.getOrNull() }
    }
    Box {
        PrefSwitch("Aufnahmen mitsichern", (sound?.let { (b, n) -> (if (n > 0) android.text.format.Formatter.formatShortFileSize(ctx, b) + " · " else "") + "${anz(n, "Aufnahme")} aus Werkzeuge. " } ?: "") +
            "Der Ton kommt mit in die Datei, sie wird um diese Größe größer. Marken und Texte sind immer dabei.",
            Store.prefs.backupRec, def = com.multiapp.data.Prefs().backupRec) { setPrefs(Store.prefs.copy(backupRec = it)) }
    }
    // picked 2026-12-23, 10A
    val calPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (com.multiapp.data.CalendarRepo.canRead(ctx)) calTick++
        else { setPrefs(Store.prefs.copy(backupCal = false)); toast(ctx, "Dafür braucht Multi-App Zugriff auf den Kalender.") }
    }
    Box {
        PrefSwitch("Handy-Kalender mitsichern", "Legt eine Kopie deiner Termine aus Google und anderen Handy-Kalendern in die Datei. Beim Wiederherstellen wählst du, in welchen Kalender sie kommen.",
            Store.prefs.backupCal, def = com.multiapp.data.Prefs().backupCal) {
            setPrefs(Store.prefs.copy(backupCal = it))
            if (it && !com.multiapp.data.CalendarRepo.canRead(ctx)) calPerm.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
        }
    }
    PhoneMoveButton(Modifier.fillMaxWidth().padding(top = 12.dp))
    Text("Multi-App und alle Daten in einer Datei, zum Installieren und Wiederherstellen auf dem neuen Handy.",
        Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}


/** Lets the person add the quick settings tiles (Android 13+ asks directly, older versions explain how). */
@Composable
internal fun QuickTilesSection() {
    val ctx = LocalContext.current
    Text("Kacheln für die Schnelleinstellungen (Wischen von oben):", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    val tiles = listOf(
        Triple(com.multiapp.data.NoteTile::class.java, "Neue Notiz", com.multiapp.R.drawable.tile_note),
        Triple(com.multiapp.data.TaskTile::class.java, "Neue Aufgabe", com.multiapp.R.drawable.tile_task),
        Triple(com.multiapp.data.CalcTile::class.java, "Rechner", com.multiapp.R.drawable.tile_calc),
        Triple(com.multiapp.data.ScanTile::class.java, "Dokument scannen", com.multiapp.R.drawable.tile_scan),
        Triple(com.multiapp.data.QrTile::class.java, "QR-Code scannen", com.multiapp.R.drawable.tile_qr),
        Triple(com.multiapp.data.TimerTile::class.java, "Timer", com.multiapp.R.drawable.tile_timer),
        Triple(com.multiapp.data.FtpTile::class.java, "PC-Zugriff", com.multiapp.R.drawable.tile_pc),
        Triple(com.multiapp.data.WebTile::class.java, "WLAN-Übertragung", com.multiapp.R.drawable.tile_wifi),
        // „Sprechen“ only works (and shows) once it is switched on
    ) + listOfNotNull(Triple(com.multiapp.data.SpeakTile::class.java, "Sprechen", com.multiapp.R.drawable.tile_speak).takeIf { com.multiapp.data.Voice.speakTile })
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
fun LookSection(extras: Boolean = true) {
    val s = Store.settings
    fun set(n: com.multiapp.data.Settings) { Store.settings = n; Store.save() }
    var picker by remember { mutableStateOf(false) }
    com.multiapp.ui.FitSegments(listOf("System", "Hell", "Dunkel"), s.themeMode) { set(s.copy(themeMode = it)) }
    Box(Modifier.padding(top = 4.dp)) {
        PrefSwitch("Tiefschwarz", "Schwarzer Hintergrund im dunklen Design, spart Akku bei OLED", s.black, def = false) { set(s.copy(black = it)) }
    }
    Text("Akzentfarbe", Modifier.padding(top = 10.dp, bottom = 6.dp))
    // one row across the full width: every circle the same size, equal gaps, nothing left over at the sides
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        com.multiapp.ui.Accents.forEachIndexed { i, (name, c) ->
            val on = s.accent == i
            androidx.compose.foundation.layout.Box(
                Modifier.weight(1f).aspectRatio(1f).clip(androidx.compose.foundation.shape.CircleShape).background(c)
                    .border(if (on) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, androidx.compose.foundation.shape.CircleShape)
                    .choice(name, on) { set(s.copy(accent = i)) },
                contentAlignment = Alignment.Center,
            ) { if (on) androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Check, null, tint = androidx.compose.ui.graphics.Color.White) }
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
                .choice("Eigene Farbe", own) { picker = true },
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
    if (!extras) return
    LookExtras()
    ListAndNotifLook()
    // look 5 (A+B, default A): colours of the groups on the Einstellungen overview
    Label("Farben in Einstellungen")
    ChoiceRow(listOf("Wie die Bereiche", "Einheitlich"), Store.prefs.setColors) { setPrefs(Store.prefs.copy(setColors = it)) }
    Text(if (Store.prefs.setColors == 0) "Jeder Bereich in der Farbe seiner Start-Kachel (auch deine eigenen), der Rest in ruhigen Farben"
        else "Alle Gruppen in einer ruhigen Farbe",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            Column(Modifier.verticalScroll(rememberScrollState())) {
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
