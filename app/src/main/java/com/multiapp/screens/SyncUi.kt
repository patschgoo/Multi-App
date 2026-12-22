package com.multiapp.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.multiapp.data.ErrorText
import com.multiapp.data.Store
import com.multiapp.data.Sync
import com.multiapp.data.SyncRoom
import com.multiapp.data.net.Secret
import com.multiapp.ui.Act
import com.multiapp.ui.BtnLook
import com.multiapp.ui.ButtonRow
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.DialogButtons
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** „vor 2 Min.“, „vor 3 Std.“, „gestern“ … */
internal fun agoShort(t: Long, now: Long = System.currentTimeMillis()): String {
    val m = (now - t).coerceAtLeast(0) / 60_000
    return when { m < 1 -> "gerade eben"; m < 60 -> "vor $m Min."; m < 24 * 60 -> "vor ${m / 60} Std."; m < 48 * 60 -> "gestern"; else -> "vor ${m / 1440} Tagen" }
}

private fun targetText(r: SyncRoom): String = when (r.target) {
    SyncRoom.Target.SERVER -> "Server " + (Store.servers.firstOrNull { it.id == r.serverId }?.name ?: "(gelöscht)")
    SyncRoom.Target.FOLDER -> "Ordner " + r.where.ifBlank { "auf dem Handy" }
    SyncRoom.Target.NONE -> "Kein Server, kein Ordner"
}

@Composable
private fun Small(t: String, modifier: Modifier = Modifier) = Text(t, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Einstellungen › Abgleich (long-run 14): own devices and shared lists. */
@Composable
fun SyncSection() {
    val ctx = LocalContext.current
    remember { Sync.load(ctx); 0 }
    var setup by remember { mutableStateOf(false) }
    var joining by remember { mutableStateOf<Sync.Invitation?>(null) }
    var typed by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(false) }
    val own = Sync.own()
    if (own == null) {
        SyncPicture(SyncRoom.Target.SERVER, "Handy · dein Server oder Ordner · Tablet")
        Text("Hält Aufgaben, Notizen und den Multi-App Kalender auf deinen Geräten gleich: über deinen eigenen Server, über einen Ordner (zum Beispiel von Nextcloud) oder direkt im selben WLAN. Alles wird auf dem Handy verschlüsselt, bevor es irgendwo hingeht. Aus, bis du es einrichtest.",
            Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyMedium)
        ButtonRow(listOf(Act("Einrichten", look = BtnLook.FILLED) { setup = true }, Act("Code scannen", Icons.Rounded.QrCodeScanner) { scanInvite(ctx) { joining = it } }), Modifier.padding(top = 12.dp))
        Small("„Einrichten“ auf dem ersten Gerät, „Code scannen“ auf jedem weiteren.", Modifier.padding(top = 6.dp))
    } else OwnRoom(own)
    HorizontalDivider(Modifier.padding(vertical = 12.dp))
    Text("Geteilte Listen", fontWeight = FontWeight.Medium)
    val shared = Sync.rooms.filter { it.list != null }
    var open by remember { mutableStateOf<String?>(null) }
    if (shared.isEmpty()) Small("Keine. In Aufgaben eine Liste gedrückt halten › „Liste teilen …“, dann können andere mit Multi-App sie mit dir abhaken.")
    shared.forEach { r ->
        Row(Modifier.fillMaxWidth().clip(rs(12)).clickable { open = r.list }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Group, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).padding(start = 12.dp)) { Text(r.list.orEmpty()); StatusLine(r) }
        }
    }
    open?.let { l -> ShareListDialog(l) { open = null } }
    ButtonRow(listOf(Act("Einladung scannen", Icons.Rounded.QrCodeScanner) { scanInvite(ctx) { joining = it } }, Act("Als Text einfügen") { typed = true }), Modifier.padding(top = 8.dp))
    HorizontalDivider(Modifier.padding(vertical = 12.dp))
    PrefValue("Name für die anderen", Sync.me, "Steht bei deinen Änderungen in geteilten Listen und in der Geräteliste.") { name = true }
    if (name) NameDialog("Name für die anderen", Sync.me) { n -> name = false; if (!n.isNullOrBlank()) Sync.rename(ctx, n) }
    if (setup) TargetDialog(null, "Wo treffen sich deine Geräte?", { setup = false }) { edit -> setup = false; Sync.create(ctx, null, edit); toast(ctx, "Eingerichtet. Jetzt „Gerät dazunehmen“ antippen und den Code auf dem anderen Gerät scannen.") }
    if (typed) NameDialog("Einladung einfügen", "") { t -> typed = false; if (!t.isNullOrBlank()) Sync.read(t).let { if (it == null) toast(ctx, "Das ist keine Einladung von Multi-App") else joining = it } }
    joining?.let { inv -> JoinDialog(inv) { joining = null } }
}

/** The app's own scanner; the text of the code goes only here, not into the history. */
private fun scanInvite(ctx: android.content.Context, onFound: (Sync.Invitation) -> Unit) {
    com.multiapp.data.QrScanner.result = null
    com.multiapp.data.QrScanner.consumer = { raw -> Sync.read(raw).let { if (it == null) toast(ctx, "Das ist kein Abgleich-Code von Multi-App") else onFound(it) } }
    com.multiapp.data.QrScanner.scanning = true
}

@Composable
private fun SyncPicture(t: SyncRoom.Target, text: String) {
    val cs = MaterialTheme.colorScheme
    Surface(shape = rs(18), color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(Icons.Rounded.Smartphone, null, Modifier.size(40.dp))
                if (t == SyncRoom.Target.NONE) Icon(Icons.Rounded.Wifi, null, Modifier.size(30.dp), tint = cs.primary) else {
                    Icon(Icons.Rounded.SyncAlt, null, Modifier.size(28.dp), tint = cs.primary)
                    Icon(if (t == SyncRoom.Target.FOLDER) Icons.Rounded.Folder else Icons.Rounded.Dns, null, Modifier.size(40.dp))
                    Icon(Icons.Rounded.SyncAlt, null, Modifier.size(28.dp), tint = cs.primary)
                }
                Icon(Icons.Rounded.TabletAndroid, null, Modifier.size(40.dp))
            }
            Small(text, Modifier.padding(top = 10.dp))
        }
    }
}

@Composable
private fun StatusLine(r: SyncRoom) {
    val cs = MaterialTheme.colorScheme
    Text(when {
        Sync.running -> "Läuft …"
        r.lastAt == 0L -> "Noch nicht abgeglichen"
        r.lastOk -> "Zuletzt ${agoShort(r.lastAt)} · ${r.lastMsg.ifBlank { "Alles gleich" }} · verschlüsselt"
        else -> "${r.lastMsg} (${agoShort(r.lastAt)})"
    }, style = MaterialTheme.typography.bodySmall, color = if (r.lastOk || Sync.running) cs.onSurfaceVariant else cs.error)
}

/** Many entries are gone on this phone: asked before they go everywhere. */
@Composable
private fun AskGone(r: SyncRoom) {
    if (r.ask <= 0) return
    val ctx = LocalContext.current
    Surface(shape = rs(16), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text("${com.multiapp.ui.anz(r.ask, "Eintrag")} fehlen auf diesem Gerät, mehr als die Hälfte. Hast du sie gelöscht? Bis du wählst, wird nichts abgeglichen.", color = MaterialTheme.colorScheme.onErrorContainer)
            ButtonRow(listOf(Act("Wieder holen", look = BtnLook.FILLED) { Sync.answer(ctx, r.id, false) }, Act("Überall löschen") { Sync.answer(ctx, r.id, true) }), Modifier.padding(top = 10.dp))
        }
    }
}

@Composable
private fun OwnRoom(r: SyncRoom) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf(false) }
    var invite by remember { mutableStateOf(false) }
    var end by remember { mutableStateOf(false) }
    var safePw by remember { mutableStateOf(false) }
    var others by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
    LaunchedEffect(r.lastAt) { others = Sync.members(ctx, r) }
    SyncPicture(r.target, if (r.target == SyncRoom.Target.NONE) "Direkt im selben WLAN, ohne Server" else "Handy · ${targetText(r)} · andere Geräte")
    AskGone(r)
    ButtonRow(listOf(Act("Jetzt abgleichen", look = BtnLook.FILLED, enabled = !Sync.running) { scope.launch { Sync.run(ctx, r.id, hand = true).onFailure { toast(ctx, ErrorText.of(it)) } } },
        Act("Gerät dazunehmen") { invite = true }), Modifier.padding(top = 10.dp))
    Column(Modifier.padding(vertical = 6.dp)) { StatusLine(r) }
    fun part(p: String, on: Boolean) = Sync.setPart(ctx, r.id, p, on)
    PrefSwitch("Aufgaben und Gewohnheiten", "Mit Listen, Schritten und Anhängen.", "tasks" in r.parts, true) { part("tasks", it) }
    PrefSwitch("Notizen", "Mit Ordnern, Fotos und Sprachmemos.", "notes" in r.parts, true) { part("notes", it) }
    PrefSwitch("Multi-App Kalender", "Die Termine, die nur in der App liegen. Google-Kalender gleicht Android selbst ab.", "cal" in r.parts, true) { part("cal", it) }
    PrefSwitch("Tresor: Zugangsdaten und Karten", "Auch Codes und Passkeys, solange der Tresor offen ist. Mit einem eigenen Passwort zusätzlich verschlüsselt. Fotos und Dateien bleiben auf jedem Gerät.", "safe" in r.parts, false) {
        if (!it) part("safe", false) else if (!com.multiapp.data.Safe.open) toast(ctx, "Bitte zuerst den Tresor öffnen, dann hier einschalten") else safePw = true
    }
    HorizontalDivider(Modifier.padding(vertical = 6.dp))
    PrefSwitch("Direkt im selben WLAN", "Ohne Server, solange die App auf beiden Geräten offen ist.", r.lan, true) { v -> Sync.change(ctx, r.id) { it.copy(lan = v) } }
    PrefValue("Server oder Ordner", if (r.target == SyncRoom.Target.NONE) "Keiner" else "Ändern", targetText(r) + ". Damit geht es auch, wenn das andere Gerät gerade aus ist: jede Stunde und kurz nach einer Änderung.") { target = true }
    if (r.target != SyncRoom.Target.NONE) PrefSwitch("Abgleich nur im WLAN", "Aus: auch über mobile Daten.", r.wifiOnly, true) { v -> Sync.change(ctx, r.id) { it.copy(wifiOnly = v) } }
    if (others.isNotEmpty()) {
        Text("Geräte", Modifier.padding(top = 8.dp), fontWeight = FontWeight.Medium)
        Small((listOf("${Sync.me} (dieses)") + others.map { (n, d) -> n + if (System.currentTimeMillis() - d > 14 * 86_400_000L) " (zuletzt ${agoShort(d)})" else "" }).joinToString(" · "))
    }
    TextButton(onClick = { end = true }) { Text("Abgleich beenden") }
    if (target) TargetDialog(r, "Server oder Ordner", { target = false }) { e -> target = false; Sync.change(ctx, r.id) { e(it).copy(lan = it.lan) } }
    if (invite) InviteDialog(r) { invite = false }
    if (end) ConfirmDialog("Abgleich beenden?", "Auf diesem Gerät bleibt alles, wie es ist. Die anderen Geräte gleichen weiter untereinander ab.", "Beenden", { end = false }) { Sync.leave(ctx, r.id) }
    if (safePw) SafePasswordDialog(r) { safePw = false }
}

@Composable
private fun SafePasswordDialog(r: SyncRoom, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Passwort für den Tresor-Abgleich") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("Auf jedem Gerät dasselbe eingeben. Ohne dieses Passwort kann niemand die Zugangsdaten lesen, auch nicht mit dem Code zum Verbinden. Es liegt nur im Tresor.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(a, { a = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Passwort (mindestens 8 Zeichen)") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            OutlinedTextField(b, { b = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Noch einmal") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
        }
    }, confirmButton = { DialogButtons(Act("Einschalten", enabled = !busy && a.length >= 8 && a == b) {
        busy = true
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { Sync.setSafePassword(ctx, r, a) } }
                .onSuccess { Sync.change(ctx, r.id) { it.copy(parts = it.parts + "safe") }; onDismiss() }
                .onFailure { busy = false; toast(ctx, ErrorText.of(it)) }
        }
    }, Act("Abbrechen") { onDismiss() }) })
}

/** The code for another device or person. */
@Composable
private fun InviteDialog(r: SyncRoom, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val code = remember(r.id, r.target, r.path, r.parts) { Sync.invite(r) }
    if (code == null) { LaunchedEffect(Unit) { toast(ctx, "Der Schlüssel ist auf diesem Handy nicht lesbar. Bitte den Abgleich beenden und neu einrichten."); onDismiss() }; return }
    val bmp = remember(code) { runCatching { QrPayload.bitmap(code, 900).asImageBitmap() }.getOrNull() }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (r.list == null) "Gerät dazunehmen" else "Zu „${r.list}“ einladen") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (r.list == null) "Auf dem anderen Gerät: Einstellungen › Abgleich › „Code scannen“." else "Auf dem anderen Handy: Einstellungen › Abgleich › „Einladung scannen“. Dort muss Multi-App installiert sein.",
                Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium)
            bmp?.let { Image(it, "Code zum Verbinden", Modifier.padding(top = 12.dp).size(260.dp).clip(rs(12))) }
            Small("Wer diesen Code hat, kann mitlesen und mitschreiben. Zeig ihn nur Leuten, die das sollen." +
                if (r.target == SyncRoom.Target.SERVER) " Das Passwort des Servers steht nicht darin." else "", Modifier.fillMaxWidth().padding(top = 10.dp))
            TextButton(onClick = {
                runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, code), "Einladung senden").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }) { Text("Als Text senden") }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } })
}

/** Where the devices meet: only in the Wi-Fi, a saved server, or a folder. [onOk] gets the change to make. */
@Composable
private fun TargetDialog(r: SyncRoom?, title: String, onDismiss: () -> Unit, hint: String? = null, onOk: ((SyncRoom) -> SyncRoom) -> Unit) {
    val ctx = LocalContext.current
    var pick by remember { mutableStateOf(r?.target ?: SyncRoom.Target.NONE) }
    var server by remember { mutableStateOf(r?.serverId ?: 0L) }
    var path by remember { mutableStateOf(r?.path.orEmpty()) }
    var uri by remember { mutableStateOf(r?.uri.orEmpty()) }
    var where by remember { mutableStateOf(r?.where.orEmpty()) }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            uri = u.toString(); where = describe(ctx, u, true); pick = SyncRoom.Target.FOLDER
        }
    }
    @Composable fun Line(on: Boolean, t: String, sub: String?, click: () -> Unit) = Row(Modifier.fillMaxWidth().clip(rs(12)).clickable(onClick = click).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(on, click); Column(Modifier.weight(1f)) { Text(t); if (sub != null) Small(sub) }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            hint?.let { Text(it, Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.bodyMedium) }
            Line(pick == SyncRoom.Target.NONE, "Nur direkt im selben WLAN", "Ohne Server. Beide Geräte brauchen die offene App.") { pick = SyncRoom.Target.NONE }
            Store.servers.forEach { s -> Line(pick == SyncRoom.Target.SERVER && server == s.id, s.name, s.subtitle) { pick = SyncRoom.Target.SERVER; server = s.id } }
            if (Store.servers.isEmpty()) Small("Eigener Server (Raspberry Pi, NAS, Nextcloud): zuerst unter Dateien › Netzwerk anlegen, dann steht er hier.", Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp))
            Line(pick == SyncRoom.Target.FOLDER, if (where.isBlank()) "Ordner wählen …" else "Ordner: $where", "Zum Beispiel von Nextcloud, einer SD-Karte oder einem USB-Stick") { if (uri.isEmpty() || pick == SyncRoom.Target.FOLDER) tree.launch(null) else pick = SyncRoom.Target.FOLDER }
            if (pick == SyncRoom.Target.SERVER) OutlinedTextField(path, { path = it }, Modifier.fillMaxWidth().padding(top = 6.dp), label = { Text("Ordner auf dem Server (leer = Startordner)") }, singleLine = true)
            if (pick != SyncRoom.Target.NONE) Small("Dort entsteht der Ordner „${Sync.FOLDER}“ mit verschlüsselten Dateien.", Modifier.padding(top = 6.dp))
        }
    }, confirmButton = { DialogButtons(Act("Speichern", enabled = pick != SyncRoom.Target.FOLDER || uri.isNotEmpty()) {
        val p = pick; val s = server; val w = where; val u = uri; val pa = path.trim()
        onOk { it.copy(target = p, serverId = if (p == SyncRoom.Target.SERVER) s else 0L, path = if (p == SyncRoom.Target.SERVER) pa else "", uri = if (p == SyncRoom.Target.FOLDER) u else "", where = if (p == SyncRoom.Target.FOLDER) w else "") }
    }, Act("Abbrechen") { onDismiss() }) })
}

/** After a code was scanned. */
@Composable
private fun JoinDialog(inv: Sync.Invitation, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val known = remember(inv.id) { inv.server?.let { s -> Store.servers.firstOrNull { it.host == s.host && it.proto == s.proto && it.port == s.port && it.share == s.share } } }
    var user by remember { mutableStateOf(inv.server?.user.orEmpty()) }
    var pw by remember { mutableStateOf("") }
    var uri by remember { mutableStateOf("") }
    var where by remember { mutableStateOf("") }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) { runCatching { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }; uri = u.toString(); where = describe(ctx, u, true) }
    }
    val from = inv.from.ifBlank { "einem anderen Gerät" }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (inv.list == null) "Mit $from abgleichen?" else "Liste „${inv.list}“ von $from") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(if (inv.list == null) "Aufgaben, Notizen und Termine beider Geräte werden zusammengelegt. Nichts wird gelöscht; steht etwas auf beiden, zählt das neuere." else "Die Liste erscheint in deinen Aufgaben. Ihr seht gegenseitig, was abgehakt oder geändert wird.")
            inv.server?.let { s ->
                Text("Server: ${s.name} (${s.subtitle})", Modifier.padding(top = 10.dp), fontWeight = FontWeight.Medium)
                if (known != null) Small("Ist auf diesem Handy schon eingerichtet.") else {
                    OutlinedTextField(user, { user = it }, Modifier.fillMaxWidth().padding(top = 6.dp), label = { Text("Benutzer") }, singleLine = true)
                    OutlinedTextField(pw, { pw = it }, Modifier.fillMaxWidth().padding(top = 6.dp), label = { Text("Passwort des Servers") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                }
            }
            inv.folder?.let { f ->
                Text("Ordner: ${f.ifBlank { "vom anderen Gerät" }}", Modifier.padding(top = 10.dp), fontWeight = FontWeight.Medium)
                Small("Wähle auf diesem Gerät denselben Ordner, zum Beispiel in der Nextcloud-App.")
                TextButton(onClick = { tree.launch(null) }) { Text(if (where.isBlank()) "Ordner wählen …" else where) }
            }
            if (inv.server == null && inv.folder == null) Small("Direkt im selben WLAN: Lass die App auf beiden Geräten kurz offen.", Modifier.padding(top = 10.dp))
        }
    }, confirmButton = { DialogButtons(Act("Verbinden", enabled = inv.folder == null || uri.isNotEmpty() || inv.lan) {
        val sid = when {
            known != null -> known.id
            inv.server != null -> inv.server.copy(id = System.nanoTime(), user = user.trim(), pass = Secret.seal(pw)).also { Store.servers.add(it); Store.save() }.id
            else -> 0L
        }
        val r = Sync.join(ctx, inv) { when {
            inv.server != null -> it.copy(target = SyncRoom.Target.SERVER, serverId = sid, path = inv.path)
            uri.isNotEmpty() -> it.copy(target = SyncRoom.Target.FOLDER, uri = uri, where = where)
            else -> it
        } }
        toast(ctx, if (r == null) "Dieses Gerät ist schon verbunden" else "Verbunden, der erste Abgleich läuft gleich")
        onDismiss()
    }, Act("Abbrechen") { onDismiss() }) })
}

/** „Liste teilen …“ in Aufgaben (long-run 14B). */
@Composable
fun ShareListDialog(list: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    remember { Sync.load(ctx); 0 }
    val r = Sync.shared(list)
    if (r == null) {
        TargetDialog(null, "„$list“ teilen", onDismiss, "Andere mit Multi-App sehen diese Liste und haken mit ab. Für alle erreichbar wird sie über einen Server oder Ordner, an den ihr beide herankommt. Name, Fälligkeit, Schritte und Haken gehen mit; Erinnerungen und „Mein Tag“ bleiben bei jedem selbst.") { edit -> Sync.create(ctx, list, edit) }
        return
    }
    var invite by remember { mutableStateOf(r.lastAt == 0L) }
    var target by remember { mutableStateOf(false) }
    var end by remember { mutableStateOf(false) }
    var others by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
    LaunchedEffect(r.lastAt) { others = Sync.members(ctx, r) }
    if (invite) { InviteDialog(r) { invite = false }; return }
    if (target) { TargetDialog(r, "Server oder Ordner", { target = false }) { e -> target = false; Sync.change(ctx, r.id) { e(it).copy(lan = it.lan) } }; return }
    if (end) { ConfirmDialog("„$list“ nicht mehr teilen?", "Die Liste bleibt mit allen Aufgaben bei dir und bei den anderen. Nur Änderungen gehen nicht mehr hin und her.", "Nicht mehr teilen", { end = false }) { Sync.leave(ctx, r.id); onDismiss() }; return }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(list) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Group, null, tint = MaterialTheme.colorScheme.primary)
                Text(if (others.isEmpty()) "Noch niemand dabei" else "Geteilt mit " + others.joinToString(", ") { it.first }, Modifier.padding(start = 10.dp))
            }
            Column(Modifier.padding(vertical = 8.dp)) { StatusLine(r) }
            AskGone(r)
            ButtonRow(listOf(Act("Einladen", look = BtnLook.FILLED) { invite = true }, Act("Jetzt abgleichen", enabled = !Sync.running) { scope.launch { Sync.run(ctx, r.id, hand = true).onFailure { toast(ctx, ErrorText.of(it)) } } }))
            Spacer(Modifier.height(6.dp))
            PrefValue("Server oder Ordner", "Ändern", targetText(r)) { target = true }
            PrefSwitch("Direkt im selben WLAN", null, r.lan, true) { v -> Sync.change(ctx, r.id) { it.copy(lan = v) } }
            if (r.target != SyncRoom.Target.NONE) PrefSwitch("Abgleich nur im WLAN", null, r.wifiOnly, true) { v -> Sync.change(ctx, r.id) { it.copy(wifiOnly = v) } }
        }
    }, confirmButton = { DialogButtons(Act("Fertig") { onDismiss() }, Act("Nicht mehr teilen") { end = true }) })
}

/** „Geteilt mit Lea“ on top of a shared list. */
@Composable
fun SharedLine(list: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val ctx = LocalContext.current
    remember { Sync.load(ctx); 0 }
    val r = Sync.shared(list) ?: return
    var others by remember(r.id) { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
    LaunchedEffect(r.id, r.lastAt) { others = Sync.members(ctx, r) }
    Surface(shape = rs(50), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier.clip(rs(50)).clickable(onClick = onClick)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Group, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text(if (r.ask > 0) "Es fehlen viele Einträge, bitte antippen" else if (others.isEmpty()) "Geteilt, noch niemand dabei" else "Geteilt mit " + others.joinToString(", ") { it.first },
                style = MaterialTheme.typography.bodySmall, color = if (r.ask > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
