package com.multiapp.screens

import com.multiapp.ui.anz

import androidx.compose.foundation.background

import androidx.compose.foundation.combinedClickable

import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Edit
import com.multiapp.ui.rs
import android.Manifest
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.ArchiveOps
import com.multiapp.data.Store
import com.multiapp.data.net.NewHostKey
import com.multiapp.data.net.Proto
import com.multiapp.data.net.RFile
import com.multiapp.data.net.Remote
import com.multiapp.data.net.SafeUpload
import com.multiapp.data.net.Secret
import com.multiapp.data.net.ServerConf
import com.multiapp.data.net.ShareService
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.IconTile
import com.multiapp.ui.fmtDate
import com.multiapp.ui.fmtSize
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.multiapp.screens.viewers.VK
import com.multiapp.screens.viewers.Viewers
import androidx.compose.foundation.layout.Box
import java.io.File

private fun protoIcon(p: Proto): Pair<ImageVector, Color> = when (p) {
    Proto.SFTP -> Icons.Rounded.Dns to Color(0xFFC51A4A) // Raspberry red
    Proto.SMB -> Icons.Rounded.Lan to Color(0xFF3D8BD9)
    Proto.FTP -> Icons.Rounded.Storage to Color(0xFF7B4FBB)
    Proto.WEBDAV -> Icons.Rounded.Cloud to Color(0xFF0082C9)
}

/** Dateien › Netzwerk: saved servers, "Zugriff vom PC" (FTP server) and "WLAN-Übertragung" (browser). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun NetworkHome(onOpen: (ServerConf) -> Unit) {
    val ctx = LocalContext.current
    var editing by remember { mutableStateOf<ServerConf?>(null) }
    var adding by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<Long?>(null) }
    var deleting by remember { mutableStateOf<ServerConf?>(null) }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    fun ensureNotif() { if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS) }
    // Kept up to date by the service when Wi-Fi changes
    val ip = ShareService.ip
    // „Bildschirm anlassen während Übertragung“ (picked 20C): while this page is open and something transfers
    val sharePrefs = remember { ctx.getSharedPreferences("share", android.content.Context.MODE_PRIVATE) }
    var screenOn by remember { mutableStateOf(sharePrefs.getBoolean("screenOn", false)) }
    val transferring = ShareService.ftpOn || ShareService.webOn || com.multiapp.data.CopyJob.running
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(screenOn, transferring) {
        view.keepScreenOn = screenOn && transferring
        onDispose { view.keepScreenOn = false }
    }

    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        item { Head("Verbindungen") }
        item {
            Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                Column(Modifier.padding(vertical = 6.dp)) {
                    // picked look 8A: a real empty page with the button right in it
                    if (Store.servers.isEmpty()) com.multiapp.ui.EmptyState(Icons.Rounded.Dns, MaterialTheme.colorScheme.primary, "Noch keine Server",
                        "Zum Beispiel deinen Raspberry Pi (SFTP), eine Windows-Freigabe oder NAS (SMB), FTP oder Nextcloud (WebDAV).",
                        action = "+ Server", onAction = { adding = true })
                    Store.servers.forEach { c ->
                        // a single server is one thing: long-press opens its menu (no ⋮ on the row)
                        Row(Modifier.fillMaxWidth().combinedClickable(onLongClick = { menuFor = c.id }) { onOpen(c) }.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            val (ic, col) = protoIcon(c.proto)
                            IconTile(ic, col, 40.dp)
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(c.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            androidx.compose.foundation.layout.Box {
                                DropdownMenu(menuFor == c.id, { menuFor = null }) {
                                    val bm = "net:${c.id}"
                                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Bookmark, null) }, text = { Text(if (bm in Store.prefs.bookmarks) "Lesezeichen entfernen" else "Als Lesezeichen (Dateien-Start)") }, onClick = {
                                        menuFor = null
                                        val p = Store.prefs
                                        setPrefs(p.copy(bookmarks = if (bm in p.bookmarks) p.bookmarks - bm else p.bookmarks + bm))
                                    })
                                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Edit, null) }, text = { Text("Bearbeiten") }, onClick = { menuFor = null; editing = c })
                                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Delete, null) }, text = { Text("Löschen") }, onClick = { menuFor = null; deleting = c })
                                }
                            }
                        }
                    }
                    if (Store.servers.isNotEmpty()) TextButton(onClick = { adding = true }, modifier = Modifier.padding(start = 6.dp)) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Text("  Server hinzufügen (SFTP, SMB, FTP, WebDAV)")
                    }
                }
            }
        }
        item { Head("Zugriff vom PC") }
        item {
            ShareCard(
                on = ShareService.ftpOn,
                title = if (ShareService.ftpOn) "FTP-Server läuft" else "FTP-Server",
                sub = "Das Handy wird zum Laufwerk: Adresse im Windows-Explorer oder Finder eingeben. Nur im WLAN oder Hotspot, nur für Geräte im selben Netz. Schaltet sich nach 30 Minuten ohne Nutzung selbst aus.",
                toggle = { on -> if (on) ensureNotif(); ShareService.set(ctx, on, ShareService.webOn) },
            ) {
                if (ShareService.ftpOn) {
                    Text(ShareService.address("ftp", 2121), fontFamily = if (ip != null) FontFamily.Monospace else null,
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                    Text("Benutzer: multiapp · Passwort: ${ShareService.ftpPass}", style = MaterialTheme.typography.bodySmall)
                    if (ShareService.ftpLocked) Text("Zu viele falsche Passwörter: Anmelden ist gesperrt. Zum Entsperren aus- und wieder einschalten (neues Passwort).",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
        item { Head("WLAN-Übertragung") }
        item {
            ShareCard(
                on = ShareService.webOn,
                title = if (ShareService.webOn) "Im Browser öffnen" else "Übertragung im Browser",
                sub = "Auf jedem PC, Tablet oder Handy im selben WLAN: Adresse öffnen, Code eingeben, Dateien hineinziehen oder herunterladen. Kein Programm nötig. Aus nach 30 Minuten ohne Nutzung.",
                toggle = { on -> if (on) ensureNotif(); ShareService.set(ctx, ShareService.ftpOn, on) },
            ) {
                if (ShareService.webOn) {
                    Text(ShareService.address("http", 8080), fontFamily = if (ip != null) FontFamily.Monospace else null,
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                    Text("Code: ${ShareService.webPin}", style = MaterialTheme.typography.titleSmall)
                    if (ShareService.webLocked) Text("Zu viele falsche Codes: Die Übertragung nimmt keinen Code mehr an. Zum Entsperren aus- und wieder einschalten (neuer Code).",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Nur Download-Ordner freigeben")
                    Text("Statt des ganzen Speichers (gilt beim nächsten Einschalten)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(ShareService.downloadsOnly, { ShareService.downloadsOnly = it })
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Bildschirm anlassen während Übertragung")
                    Text("Solange diese Seite offen ist und etwas übertragen wird",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(screenOn, { screenOn = it; sharePrefs.edit().putBoolean("screenOn", it).apply() })
            }
            ShareService.error?.let { Text(it, Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.error) }
            if ((ShareService.ftpOn || ShareService.webOn) && ip == null) Text("Kein WLAN gefunden: PC und Handy müssen im selben Netz sein.",
                Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.error)
        }
    }

    if (adding) ServerDialog(null, { adding = false }) { Store.servers.add(it); Store.save(); adding = false }
    editing?.let { e -> ServerDialog(e, { editing = null }) { n -> val i = Store.servers.indexOfFirst { it.id == e.id }; if (i >= 0) Store.servers[i] = n; Store.save(); editing = null } }
    deleting?.let { d -> ConfirmDialog("Verbindung löschen?", "„${d.name}“ wird aus der Liste entfernt. Auf dem Server wird nichts gelöscht.", onDismiss = { deleting = null }) {
        Store.servers.removeAll { it.id == d.id }; Store.save()
    } }
}

@Composable
private fun Head(t: String) = Text(t, Modifier.padding(start = 24.dp, top = 14.dp, bottom = 6.dp), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)

@Composable
private fun ShareCard(on: Boolean, title: String, sub: String, toggle: (Boolean) -> Unit, content: @Composable () -> Unit) {
    Surface(shape = rs(18), color = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), fontWeight = FontWeight.Medium)
                Switch(on, toggle)
            }
            content()
            if (!on) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ServerDialog(initial: ServerConf?, onDismiss: () -> Unit, onSave: (ServerConf) -> Unit) {
    var proto by remember { mutableStateOf(initial?.proto ?: Proto.SFTP) }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var host by remember { mutableStateOf(initial?.host ?: "") }
    var port by remember { mutableStateOf((initial?.port ?: Proto.SFTP.port).toString()) }
    var user by remember { mutableStateOf(initial?.user ?: "") }
    var pass by remember { mutableStateOf(initial?.pass?.let { Secret.open(it) } ?: "") }
    var share by remember { mutableStateOf(initial?.share ?: "") }
    var start by remember { mutableStateOf(initial?.start ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Server hinzufügen" else "Server bearbeiten") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                com.multiapp.ui.FitSegments(Proto.entries.map { it.label }, proto.ordinal) {
                    val p = Proto.entries[it]
                    if (port == proto.port.toString()) port = p.port.toString()
                    proto = p
                }
                Text(when (proto) {
                    Proto.SFTP -> "Raspberry Pi, Linux-PC oder NAS mit SSH. Benutzer z. B. „pi“."
                    Proto.SMB -> "Windows-Freigabe, FRITZ!NAS, Synology oder Samba. Freigabe = Name des freigegebenen Ordners."
                    Proto.FTP -> "Klassischer FTP-Server (unverschlüsselt, am besten nur im Heimnetz)."
                    Proto.WEBDAV -> "Nextcloud: https://cloud…/remote.php/dav/files/BENUTZER"
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(name, { name = it }, label = { Text("Name (z. B. Raspberry Pi)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (proto == Proto.WEBDAV && host.trim().startsWith("http://", ignoreCase = true))
                    Text("Ohne https ist das Passwort für andere im selben WLAN lesbar. Multi-App verbindet sich so nur im Heimnetz.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                OutlinedTextField(host, { host = it }, label = { Text(if (proto == Proto.WEBDAV) "Adresse (URL)" else "Adresse (z. B. 192.168.178.50)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                if (proto != Proto.WEBDAV) OutlinedTextField(port, { port = it.filter(Char::isDigit).take(5) }, label = { Text("Port") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                if (proto == Proto.SMB) OutlinedTextField(share, { share = it }, label = { Text("Freigabe") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(user, { user = it }, label = { Text("Benutzer") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(pass, { pass = it }, label = { Text("Passwort") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                OutlinedTextField(start, { start = it }, label = { Text("Startordner (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = host.isNotBlank(), onClick = {
                val base = initial ?: ServerConf(name = "", proto = proto, host = "")
                onSave(base.copy(name = name.ifBlank { host.substringAfter("://").substringBefore('/') }, proto = proto, host = host.trim(),
                    port = port.toIntOrNull() ?: proto.port, user = user.trim(), pass = Secret.seal(pass), share = share.trim(), start = start.trim(),
                    hostKey = if (initial != null && initial.host == host.trim()) initial.hostKey else null))
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

/** Browse one server: folders, download to Download/, upload from the phone, new folder, delete. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun RemoteBrowser(conf: ServerConf, nav: com.multiapp.ui.Nav, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var remote by remember { mutableStateOf<Remote?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var path by remember { mutableStateOf<String?>(null) }
    var files by remember { mutableStateOf<List<RFile>?>(null) }
    // the place in the list stays while a film or document is open
    val listState = remember(path) { androidx.compose.foundation.lazy.LazyListState() }
    var tick by remember { mutableStateOf(0) }
    var job by remember { mutableStateOf<Triple<String, Long, Long>?>(null) } // label, done, total
    var askPw by remember { mutableStateOf(false) }
    var pw by remember { mutableStateOf(Secret.open(conf.pass)) }
    var newDir by remember { mutableStateOf(false) }
    // long-press selects (like Dateien): Alle auswählen and Löschen on top, Herunterladen below
    var picked by remember { mutableStateOf(setOf<String>()) }
    var del by remember { mutableStateOf<List<RFile>?>(null) }
    val io = remember { java.util.concurrent.Executors.newSingleThreadExecutor() }
    val dispatcher = remember { io.asCoroutineDispatcher() }

    // SFTP, first connection: the fingerprint the person confirmed (the password is only sent after that)
    var newKey by remember { mutableStateOf<String?>(null) }
    var trusted by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(conf.id, pw, trusted) {
        if (conf.pass.isNotEmpty() && pw.isEmpty()) { askPw = true; return@LaunchedEffect }
        err = null
        val c = trusted?.let { conf.copy(hostKey = it) } ?: conf
        val r = withContext(dispatcher) { runCatching { Remote.open(c, pw) } }
        r.onSuccess { (rem, newConf) ->
            remote = rem; path = rem.home
            if (newConf.hostKey != conf.hostKey) { val i = Store.servers.indexOfFirst { it.id == conf.id }; if (i >= 0) { Store.servers[i] = Store.servers[i].copy(hostKey = newConf.hostKey); Store.save() } }
        }.onFailure { e -> if (e is NewHostKey) newKey = e.fingerprint else err = com.multiapp.data.ErrorText.of(e) }
    }
    newKey?.let { fp ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { newKey = null; onClose() },
            title = { Text("Neuer Server – Fingerabdruck prüfen") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Du verbindest dich zum ersten Mal mit ${conf.host}. Prüfe, ob dieser Fingerabdruck zum Server gehört " +
                        "(auf dem Server z. B. mit „ssh-keygen -lf“ anzeigen). Erst danach wird das Passwort gesendet.")
                    Text(fp, style = MaterialTheme.typography.bodySmall, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                }
            },
            confirmButton = { com.multiapp.ui.DialogButtons(com.multiapp.ui.Act("Vertrauen und verbinden") { newKey = null; trusted = fp }, com.multiapp.ui.Act("Abbrechen") { newKey = null; onClose() }) },
        )
    }
    DisposableEffect(Unit) { onDispose { val r = remote; io.execute { runCatching { r?.close() } }; io.shutdown() } }
    LaunchedEffect(remote, path, tick) {
        val r = remote ?: return@LaunchedEffect
        val p = path ?: return@LaunchedEffect
        files = null
        files = withContext(dispatcher) { runCatching { r.list(p).sortedWith(compareBy({ !it.dir }, { it.name.lowercase() })) } }
            .onFailure { err = com.multiapp.data.ErrorText.of(it) }.getOrNull() ?: emptyList()
    }
    // Arrow and back gesture both go one folder up; at the server's top folder both leave
    fun up() {
        val p = path
        if (p != null && p != "/" && p.trimEnd('/') != remote?.home?.trimEnd('/')) path = Remote.parent(p) else onClose()
    }
    BackHandler { up() }

    // left over from a closed app
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Opened.root(ctx).listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000L }?.forEach { it.deleteRecursively() } } }
    // „Abbrechen“ of the running download or upload
    val stop = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    var clash by remember { mutableStateOf<Pair<List<String>, kotlinx.coroutines.CompletableDeferred<SafeUpload.Clash?>>?>(null) }
    clash?.let { (names, answer) ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { answer.complete(null) },
            title = { Text(if (names.size == 1) "Gibt es auf dem Server schon" else "${anz(names.size, "Datei")} gibt es schon") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(names.take(5).joinToString("\n") + if (names.size > 5) "\n… und ${names.size - 5} weitere" else "")
                    Text("Beim Ersetzen bleibt die alte Datei, bis die neue ganz angekommen ist.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { answer.complete(SafeUpload.Clash.KEEP_BOTH) }, modifier = Modifier.fillMaxWidth()) { Text("Beide behalten") }
                    TextButton(onClick = { answer.complete(SafeUpload.Clash.REPLACE) }, modifier = Modifier.fillMaxWidth()) { Text("Ersetzen") }
                    TextButton(onClick = { answer.complete(SafeUpload.Clash.SKIP) }, modifier = Modifier.fillMaxWidth()) { Text("Überspringen") }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { answer.complete(null) }) { Text("Abbrechen") } },
        )
    }
    val pick = rememberFilePicker("Zum Hochladen wählen") { uris: List<Uri> ->
        val r = remote ?: return@rememberFilePicker
        val dir = path ?: return@rememberFilePicker
        if (uris.isEmpty()) return@rememberFilePicker
        stop.set(false)
        scope.launch {
            var n = 0
            // what is on the server right now (the shown list may be old)
            val there = withContext(dispatcher) { runCatching { r.list(dir) } }.getOrElse { toast(ctx, com.multiapp.data.ErrorText.of(it)); return@launch }.toMutableList()
            val src = uris.map { u ->
                val (name, size) = if (u.scheme == "file") java.io.File(u.path ?: "").let { com.multiapp.data.SafeName.of(it.name) to it.length() }
                else ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) com.multiapp.data.SafeName.of(c.getString(0)) to (if (c.isNull(1)) -1L else c.getLong(1)) else null
                } ?: ("Datei" to -1L)
                Triple(u, name, size)
            }
            // the same name is there already: ask once for all of them (second check 1A)
            val doubles = src.filter { SafeUpload.clash(it.second, there, r.ignoreCase) != null }.map { it.second }
            val rule = if (doubles.isEmpty()) SafeUpload.Clash.KEEP_BOTH else {
                val answer = kotlinx.coroutines.CompletableDeferred<SafeUpload.Clash?>()
                clash = doubles to answer
                answer.await().also { clash = null } ?: return@launch
            }
            for ((u, wanted, size) in src) {
                if (stop.get()) break
                val old = SafeUpload.clash(wanted, there, r.ignoreCase)
                if (old != null && rule == SafeUpload.Clash.SKIP) continue
                val replace = old != null && !old.dir && rule == SafeUpload.Clash.REPLACE
                val name = if (old == null || replace) wanted else SafeUpload.freeName(wanted, there.map { it.name })
                job = Triple("↑ $name", 0, size)
                val ok = withContext(dispatcher) {
                    runCatching {
                        SafeUpload.put(r, dir, name, old.takeIf { replace }, size,
                            open = { StopIn(ctx.contentResolver.openInputStream(u) ?: throw java.io.IOException("Datei nicht lesbar"), stop) }) { d -> job = Triple("↑ $name", d, size) }
                    }
                }
                ok.onSuccess { n++; if (!replace) there += RFile(name, Remote.join(dir, name), false, size, 0L) }
                    .onFailure { if (stop.get()) toast(ctx, "Abgebrochen") else toast(ctx, "$name: ${com.multiapp.data.ErrorText.of(it)}") }
            }
            job = null; toast(ctx, "${anz(n, "Datei")} hochgeladen"); tick++
        }
    }

    /** Downloads one file after the other into Download. „Abbrechen“ stops it; the half-loaded file is removed (picked 6A). */
    fun download(list: List<RFile>) {
        val r = remote ?: return
        stop.set(false)
        scope.launch {
            var okCount = 0; var last = ""
            for (f in list.filter { !it.dir }) {
                if (stop.get()) break
                // The name comes from the server: only its last part, so the file always lands in Download
                val dest = ArchiveOps.uniqueFile(ArchiveOps.downloads, com.multiapp.data.SafeName.of(f.name, "Download"))
                job = Triple("↓ ${f.name}", 0, f.size)
                val ok = withContext(dispatcher) {
                    runCatching { dest.outputStream().use { o -> r.download(f.path, StopOut(o, stop)) { d -> job = Triple("↓ ${f.name}", d, f.size) } } }
                }
                job = null
                ok.onSuccess {
                    android.media.MediaScannerConnection.scanFile(ctx, arrayOf(dest.path), null, null)
                    okCount++; last = dest.name
                }.onFailure { dest.delete(); if (stop.get()) toast(ctx, "Abgebrochen") else toast(ctx, "Download fehlgeschlagen: ${com.multiapp.data.ErrorText.of(it)}") }
                if (stop.get()) break
            }
            if (okCount == 1) toast(ctx, "In Download gespeichert: $last")
            else if (okCount > 1) toast(ctx, "${anz(okCount, "Datei")} in Download gespeichert")
        }
    }
    fun download(f: RFile) = download(listOf(f))
    // long-run 13A: a tap opens straight from the server. Films and music play over the connection, everything else is
    // fetched into a folder of its own that is emptied again when the viewer closes
    var film by remember { mutableStateOf<Pair<File, List<File>>?>(null) }
    var shown by remember { mutableStateOf<Opened?>(null) }
    var back by remember { mutableStateOf<Opened?>(null) }
    fun openHere(f: RFile) {
        val r = remote ?: return
        val dir = path ?: return
        val here = files.orEmpty().filter { !it.dir }
        com.multiapp.data.net.RemoteFiles.remember(conf.id, pw)
        fun pseudo(x: RFile) = com.multiapp.data.net.RemoteFiles.fileOf(conf.id, x)
        val kind = Viewers.kind(File(f.name), always = true)
        when (kind) {
            VK.VIDEO -> film = pseudo(f) to here.map(::pseudo)
            VK.AUDIO -> {
                val songs = here.filter { com.multiapp.data.FileOps.kind(File(it.name)) == com.multiapp.data.Kind.AUDIO }
                    .sortedWith { a, b -> com.multiapp.data.formats.naturalOrder.compare(a.name, b.name) }
                com.multiapp.data.Music.playQueue(ctx, songs.map(::pseudo), songs.indexOf(f).coerceAtLeast(0))
            }
            // nothing here can show it, or a list whose titles lie elsewhere
            null, VK.PLAYLIST -> download(f)
            else -> {
                stop.set(false)
                scope.launch {
                    val tmp = File(Opened.root(ctx), System.nanoTime().toString()).apply { mkdirs() }
                    val dest = File(tmp, com.multiapp.data.SafeName.of(f.name, "Datei"))
                    job = Triple(f.name, 0, f.size)
                    val ok = withContext(dispatcher) {
                        runCatching { dest.outputStream().use { o -> r.download(f.path, StopOut(o, stop)) { d -> job = Triple(f.name, d, f.size) } } }
                    }
                    job = null
                    ok.onSuccess { shown = Opened(tmp, dest, kind, dir, f, dest.lastModified(), dest.length()) }
                        .onFailure { tmp.deleteRecursively(); toast(ctx, if (stop.get()) "Abgebrochen" else "Öffnen fehlgeschlagen: ${com.multiapp.data.ErrorText.of(it)}") }
                }
            }
        }
    }
    film?.let { (f, all) -> com.multiapp.screens.viewers.VideoPlayer(f, folder = all) { film = null }; return }
    shown?.let { s ->
        com.multiapp.screens.viewers.ViewerHost(s.file, s.kind, onClose = { shown = null; if (s.changed().isEmpty()) s.drop() else back = s })
        return
    }
    if (com.multiapp.data.Music.fullOpen && com.multiapp.data.Music.current != null) { FullPlayer(); return }
    // changed while it was open: only the server's file counts, the copy here goes away
    back?.let { s ->
        val l = s.changed()
        ConfirmDialog("Auf dem Server speichern?", "Geändert: " + l.joinToString(", ") { it.name } + ". Ohne Speichern gehen die Änderungen verloren.",
            "Speichern", onDismiss = { back = null; s.drop() }) {
            back = null
            val r = remote
            if (r != null) scope.launch {
                stop.set(false)
                val bad = withContext(dispatcher) {
                    runCatching {
                        val there = r.list(s.dir)
                        l.forEach { x ->
                            // the opened file replaces its original, new ones beside it never replace anything
                            val own = x == s.file
                            val old = if (own) there.firstOrNull { it.name == s.from.name } else null
                            val name = if (own) s.from.name else SafeUpload.freeName(x.name, there.map { it.name })
                            SafeUpload.put(r, s.dir, name, old, x.length(), open = { x.inputStream() }) { d -> job = Triple("↑ $name", d, x.length()) }
                        }
                    }.exceptionOrNull()
                }
                job = null
                if (bad == null) { toast(ctx, "Auf ${conf.name} gespeichert"); s.drop() }
                else {
                    // nothing is thrown away when the server didn't take it
                    withContext(Dispatchers.IO) { l.forEach { x -> runCatching { x.copyTo(ArchiveOps.uniqueFile(ArchiveOps.downloads, x.name)) } } }
                    s.drop(); toast(ctx, "Speichern auf dem Server fehlgeschlagen: ${com.multiapp.data.ErrorText.of(bad)}. Liegt jetzt in Download.")
                }
                tick++
            }
        }
    }
    androidx.activity.compose.BackHandler(enabled = picked.isNotEmpty()) { picked = emptySet() }
    LaunchedEffect(path) { picked = emptySet() }
    val pickedFiles = files.orEmpty().filter { it.path in picked }

    androidx.compose.material3.Scaffold(
        topBar = {
            if (picked.isNotEmpty()) com.multiapp.ui.SelTopBar(
                picked.size, onClose = { picked = emptySet() },
                onSelectAll = { picked = files.orEmpty().map { it.path }.toSet() },
                onRange = { picked = com.multiapp.ui.fillRange(files.orEmpty().map { it.path }, picked) },
                onInvert = { picked = files.orEmpty().map { it.path }.toSet() - picked },
                // deleting on a server is final: it still asks
                onDelete = { del = pickedFiles },
            ) else
            com.multiapp.ui.ModuleTopBar(conf.name, nav, onBack = { up() }) {
                if (remote != null) {
                    IconButton(onClick = { newDir = true }) { Icon(Icons.Rounded.CreateNewFolder, "Neuer Ordner") }
                    IconButton(onClick = { pick() }) { Icon(Icons.Rounded.Upload, "Hochladen") }
                }
            }
        },
        bottomBar = {
            if (picked.isNotEmpty() && job == null) com.multiapp.ui.SelBar(listOf(
                com.multiapp.ui.SelAction(Icons.Rounded.Download, "Herunterladen", enabled = pickedFiles.any { !it.dir }) { download(pickedFiles); picked = emptySet() },
            ), title = pickedFiles.singleOrNull()?.name ?: "${anz(pickedFiles.size, "Eintrag")}", kind = "net")
            if (picked.isEmpty() && job == null && com.multiapp.data.Music.current != null) Box(Modifier.navigationBarsPadding()) { MiniPlayer() }
            job?.let { (label, done, total) ->
                Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
                    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis); Text(if (total > 0) "${done * 100 / total} %" else fmtSize(done))
                            TextButton(onClick = { stop.set(true) }) { Text("Abbrechen") }
                        }
                        if (total > 0) LinearProgressIndicator(progress = { (done.toFloat() / total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                        else LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
                        Text("${fmtSize(done)}${if (total > 0) " von " + fmtSize(total) else ""}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Text(path ?: conf.subtitle, Modifier.padding(horizontal = 20.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // quality 8B: shown when this connection really is encrypted
            if (remote?.encrypted == true && err == null) Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Icon(Icons.Rounded.Lock, null, Modifier.size(17.dp), tint = com.multiapp.ui.Status.GUT.fg())
                com.multiapp.ui.FitText("Immer verschlüsselt, wenn der Server es kann", style = MaterialTheme.typography.bodySmall, color = com.multiapp.ui.Status.GUT.fg())
            }
            when {
                err != null -> Column(Modifier.padding(20.dp)) {
                    Text("Verbindung fehlgeschlagen", fontWeight = FontWeight.Medium)
                    Text(err ?: "", color = MaterialTheme.colorScheme.error)
                    Text("Prüfe Adresse, Port, Benutzer und Passwort und ob Handy und Gerät im selben Netz sind.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                    TextButton(onClick = { askPw = true }) { Text("Passwort eingeben") }
                }
                remote == null || files == null -> { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)); Text("Verbinde …", Modifier.padding(horizontal = 20.dp)) }
                else -> LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 96.dp)) {
                    if (files!!.isEmpty()) item { com.multiapp.ui.EmptyState(Icons.Rounded.FolderOpen, com.multiapp.ui.FolderYellow, "Leerer Ordner", "Auf dem Server liegt hier noch nichts.",
                        action = "Hochladen", onAction = { pick() }) }
                    items(files!!, key = { it.path }) { f ->
                        val sel = f.path in picked
                        Row(Modifier.fillMaxWidth().background(if (sel) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                            .combinedClickable(onLongClick = { picked = if (sel) picked - f.path else picked + f.path }) {
                                if (picked.isNotEmpty()) picked = if (sel) picked - f.path else picked + f.path
                                else if (f.dir) path = f.path else if (job == null) openHere(f)
                            }.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            if (f.dir) IconTile(Icons.Rounded.Folder, com.multiapp.ui.FolderYellow, 38.dp)
                            else { val (ic, c) = kindIcon(com.multiapp.data.FileOps.kind(File(f.name))); IconTile(ic, c, 38.dp) }
                            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (f.dir) "Ordner" else "${fmtSize(f.size)} · ${if (f.time > 0) fmtDate(f.time) else ""}", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (picked.isNotEmpty()) com.multiapp.ui.SelCircle(sel)
                        }
                    }
                }
            }
        }
    }

    if (askPw) PasswordDialog("Passwort für ${conf.name}", confirm = false, onDismiss = { askPw = false; if (remote == null) onClose() }) { p ->
        askPw = false; err = null; pw = p
        val i = Store.servers.indexOfFirst { it.id == conf.id }
        if (i >= 0) { Store.servers[i] = Store.servers[i].copy(pass = Secret.seal(p)); Store.save() }
    }
    if (newDir) NameDialog("Neuer Ordner", "") { n ->
        newDir = false
        val r = remote; val p = path
        if (!n.isNullOrBlank() && r != null && p != null) scope.launch {
            withContext(dispatcher) { runCatching { r.mkdir(Remote.join(p, n.trim())) } }.onFailure { toast(ctx, "Fehler: ${com.multiapp.data.ErrorText.of(it)}") }
            tick++
        }
    }
    del?.let { l -> ConfirmDialog("Auf dem Server löschen?",
        (if (l.size == 1) "„${l[0].name}“ wird" else "${anz(l.size, "Eintrag")} werden") + " auf ${conf.name} endgültig gelöscht${if (l.any { it.dir }) " (Ordner mit Inhalt, falls der Server das erlaubt)" else ""}.",
        onDismiss = { del = null }) {
        val r = remote
        picked = emptySet()
        if (r != null) scope.launch {
            for (f in l) withContext(dispatcher) { runCatching { r.delete(f) } }.onFailure { toast(ctx, "Löschen fehlgeschlagen: ${com.multiapp.data.ErrorText.of(it)}") }
            tick++
        }
    } }
}



/** A file of a server that is open in a viewer, in a folder of its own. */
private class Opened(val tmp: File, val file: File, val kind: VK, val dir: String, val from: RFile, private val time: Long, private val size: Long) {
    /** what the viewer changed or put beside it */
    fun changed(): List<File> = tmp.listFiles().orEmpty().filter { it.isFile && !it.name.startsWith(".") && (it != file || it.lastModified() != time || it.length() != size) }
    fun drop() { runCatching { tmp.deleteRecursively() } }
    companion object { fun root(ctx: android.content.Context) = File(ctx.cacheDir, "server-open") }
}

/** Passes bytes through until [stop] is set, then fails, so a download ends at once. */
private class StopOut(out: java.io.OutputStream, private val stop: java.util.concurrent.atomic.AtomicBoolean) : java.io.FilterOutputStream(out) {
    override fun write(b: Int) { if (stop.get()) throw java.io.IOException("Abgebrochen"); out.write(b) }
    override fun write(b: ByteArray, off: Int, len: Int) { if (stop.get()) throw java.io.IOException("Abgebrochen"); out.write(b, off, len) }
}

/** Reads until [stop] is set, then fails, so an upload ends at once. */
private class StopIn(inp: java.io.InputStream, private val stop: java.util.concurrent.atomic.AtomicBoolean) : java.io.FilterInputStream(inp) {
    override fun read(): Int { if (stop.get()) throw java.io.IOException("Abgebrochen"); return super.read() }
    override fun read(b: ByteArray, off: Int, len: Int): Int { if (stop.get()) throw java.io.IOException("Abgebrochen"); return super.read(b, off, len) }
}
