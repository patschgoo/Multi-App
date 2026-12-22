package com.multiapp.screens

import androidx.compose.material.icons.rounded.GridView
import com.multiapp.ui.anz

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import androidx.fragment.app.FragmentActivity
import com.multiapp.data.ErrorText
import com.multiapp.data.Safe
import com.multiapp.data.SafeImport
import com.multiapp.data.ToolFiles
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.Nav
import com.multiapp.ui.fmtDate
import com.multiapp.ui.fmtSize
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

internal val SafeViolet = Color(0xFF5E35B1)

private fun bioPossible(ctx: android.content.Context) =
    BiometricManager.from(ctx).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

/** Shows the fingerprint prompt bound to [cipher]; [onOk] gets the unlocked cipher. */
private fun bioPrompt(act: FragmentActivity, title: String, cipher: javax.crypto.Cipher, onOk: (javax.crypto.Cipher) -> Unit) {
    val p = BiometricPrompt(act, ContextCompat.getMainExecutor(act), object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { result.cryptoObject?.cipher?.let(onOk) }
    })
    p.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(title).setSubtitle("Fingerabdruck")
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).setNegativeButtonText("Passwort eingeben").build(),
        BiometricPrompt.CryptoObject(cipher))
}

/** Tresor: encrypted files and photos. [handover] = "add:<paths separated by newlines>" from Dateien. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SafeTools(nav: Nav, handover: String?, onHandled: () -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    // open Tresor: protected from screenshots and the „Letzte Apps“ preview (setting, on by default)
    if (Safe.open) com.multiapp.ui.SecureWhileShown()
    val act = ctx as? FragmentActivity
    val scope = rememberCoroutineScope()
    var exists by remember { mutableStateOf(Safe.exists(ctx)) }
    var busy by remember { mutableStateOf<String?>(null) }
    val selected = remember { mutableStateListOf<Long>() }
    // selected Zugangsdaten / Codes (re-check 12A), same bars as the files
    val secSel = remember { mutableStateListOf<Long>() }
    // search by file name (only while the Tresor is open)
    var find by remember { mutableStateOf<String?>(null) }
    androidx.activity.compose.BackHandler(enabled = selected.isNotEmpty() || secSel.isNotEmpty() || find != null) {
        if (secSel.isNotEmpty()) secSel.clear() else if (selected.isNotEmpty()) selected.clear() else find = null
    }
    var viewing by remember { mutableStateOf<Safe.Item?>(null) }
    // chips (p6 4B): 0 Alle, 1 Fotos und Videos, 2 Dokumente, 3 Gelöscht (the Tresor's own bin); features 21A/21B: 4 Zugangsdaten, 5 Codes
    var tab by remember { mutableIntStateOf(0) }
    var editLogin by remember { mutableStateOf<com.multiapp.data.SafeSecrets.Login?>(null) }
    var newLogin by remember { mutableStateOf(false) }
    var genPw by remember { mutableStateOf(false) }
    var viewSheet by remember { mutableStateOf(false) }
    var autofillDlg by remember { mutableStateOf(false) }
    var pwImport by remember { mutableStateOf(false) }
    // long-run 16B: chip 6 „Karten“
    var editCard by remember { mutableStateOf<com.multiapp.data.Card?>(null) }
    // originals that are MediaStore items: Android asks once to delete them (first = done before, second = all)
    var mediaDone by remember { mutableStateOf(0 to 0) }
    val mediaAsk = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val (n, all) = mediaDone
        val got = if (r.resultCode == android.app.Activity.RESULT_OK) all else n
        com.multiapp.data.Gallery.version++
        toast(ctx, if (got == all) "Originale gelöscht, noch ${anz(Safe.BIN_DAYS, "Tag")} unter „Gelöscht“" else "$got von $all Originalen gelöscht. Die übrigen bitte in der Galerie löschen.")
    }
    var menu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf("") }
    var pendingPaths by remember { mutableStateOf<List<String>>(emptyList()) }
    // copies made for the Tresor (shared into Multi-App, scans, own camera): no „Originale löschen“, removed after import
    var pendingCopies by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(handover) {
        val h = handover ?: return@LaunchedEffect
        onHandled()
        if (h.startsWith("add:")) pendingPaths = h.removePrefix("add:").split('\n').filter { it.isNotBlank() }
        if (h.startsWith("addcopy:")) pendingCopies = h.removePrefix("addcopy:").split('\n').filter { it.isNotBlank() }
    }

    fun importAll(sources: List<Pair<Uri?, File?>>, copies: Boolean = false) =
        SafeImport.start(ctx, sources.map { (u, f) -> SafeImport.Src(u, f) }, copies)

    // own choosers: photos and videos like the Galerie, other files like Dateien; the original file is kept as a file
    // where possible, so „Originale löschen“ can move it to the Papierkorb
    val takeIn = { l: List<Uri> ->
        if (l.isNotEmpty()) scope.launch {
            val src = withContext(Dispatchers.IO) { l.map { u -> Pickers.fileOf(ctx, u)?.let { f -> null to f } ?: (u to null) } }
            importAll(src)
        }
    }
    val pickMedia = rememberMediaPicker(Pickers.Kind.BOTH, 100) { takeIn(it) }
    val pickFiles = rememberFilePicker("In den Tresor") { takeIn(it) }
    var addMenu by remember { mutableStateOf(false) }
    var safeErr by remember { mutableStateOf<String?>(null) }
    val exportTo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree: Uri? ->
        if (tree == null) return@rememberLauncherForActivityResult
        val list = Safe.items.filter { it.id in selected }
        scope.launch {
            busy = "Wird entschlüsselt …"
            val n = withContext(Dispatchers.IO) {
                val dir = DocumentFile.fromTreeUri(ctx, tree) ?: return@withContext 0
                list.count { it2 ->
                    runCatching {
                        val d = dir.createFile(it2.mime.ifBlank { "application/octet-stream" }, it2.name) ?: error("x")
                        (ctx.contentResolver.openOutputStream(d.uri) ?: error("x")).use { o -> Safe.decryptTo(ctx, it2, o) }
                    }.isSuccess
                }
            }
            busy = null
            selected.clear()
            toast(ctx, "$n von ${anz(list.size, "Datei")} herausgeholt (sie bleiben auch im Tresor)")
        }
    }
    val backupTo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u: Uri? ->
        if (u != null) scope.launch {
            busy = "Tresor wird gesichert …"
            val r = withContext(Dispatchers.IO) { runCatching { (ctx.contentResolver.openOutputStream(u) ?: error("x")).use { Safe.exportZip(ctx, it) } } }
            busy = null
            toast(ctx, if (r.isSuccess) "Tresor gesichert (verschlüsselt, gleiches Passwort)" else "Sichern fehlgeschlagen")
        }
    }
    val restoreFrom = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? ->
        if (u != null) scope.launch {
            busy = "Tresor wird wiederhergestellt …"
            val r = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(u)?.use { Safe.importZip(ctx, it) } ?: Safe.Import.NOT_TRESOR }.getOrDefault(Safe.Import.INCOMPLETE) }
            busy = null
            exists = Safe.exists(ctx)
            when (r) {
                Safe.Import.OK -> toast(ctx, "Tresor wiederhergestellt. Mit dem Passwort dieses Tresors öffnen.")
                Safe.Import.NOT_TRESOR -> toast(ctx, "Das ist keine Tresor-Sicherung")
                // p17 5B: only into an empty Tresor
                Safe.Import.NOT_EMPTY -> dialog = "notEmpty"
                Safe.Import.INCOMPLETE -> toast(ctx, "Wiederherstellen fehlgeschlagen (Datei unvollständig oder Speicher voll). Dein bisheriger Tresor ist unverändert.")
            }
        }
    }

    // files from Dateien wait until the Tresor is open
    LaunchedEffect(Safe.open, pendingPaths) {
        if (Safe.open && pendingPaths.isNotEmpty()) {
            val l = pendingPaths.map { File(it) }.filter { it.isFile }
            pendingPaths = emptyList()
            importAll(l.map { null to it })
        }
    }
    LaunchedEffect(Safe.open, pendingCopies) {
        if (Safe.open && pendingCopies.isNotEmpty()) {
            val cache = ctx.cacheDir.canonicalPath + "/"
            // only copies Multi-App made in its own cache
            val l = pendingCopies.map { File(it) }.filter { it.isFile && it.canonicalPath.startsWith(cache) }
            pendingCopies = emptyList()
            importAll(l.map { null to it }, copies = true)
        }
    }
    // picked together 13A: „Foto aufnehmen“ and „Dokument scannen“ right inside the Tresor
    var cameraFile by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraFile?.let { File(it) }
        cameraFile = null
        if (f != null) {
            if (!ok || f.length() == 0L) f.delete()
            else scope.launch {
                val named = File(f.parentFile, "Foto ${java.text.SimpleDateFormat("yyyy-MM-dd HH.mm.ss", java.util.Locale.GERMANY).format(java.util.Date())}.jpg")
                val src = if (f.renameTo(named)) named else f
                if (Safe.open) importAll(listOf(null to src), copies = true) else pendingCopies = listOf(src.absolutePath)
            }
        }
    }
    fun takePhoto() {
        val (f, uri) = com.multiapp.data.NotePhotos.cameraTarget(ctx)
        cameraFile = f.absolutePath
        runCatching { camera.launch(uri) }.onFailure { cameraFile = null; f.delete(); toast(ctx, "Keine Kamera-App gefunden") }
    }
    var scanning by remember { mutableStateOf(false) }
    if (scanning && Safe.open) {
        ScanScreen(onClose = { scanning = false }, toSafe = { files -> scanning = false; importAll(files.map { null to it }, copies = true) }) { scanning = false }
        return
    }

    val hasBin = Safe.items.any { it.inBin } || com.multiapp.data.SafeSecrets.binLogins.isNotEmpty() || com.multiapp.data.SafeSecrets.binCodes.isNotEmpty() || com.multiapp.data.SafeSecrets.binKeys.isNotEmpty() || com.multiapp.data.SafeSecrets.binCards.isNotEmpty()
    LaunchedEffect(hasBin) { if (!hasBin && tab == 3) tab = 0 }
    LaunchedEffect(tab) { selected.clear(); secSel.clear() }
    val secTab = tab == 4 || tab == 5
    val inBin = tab == 3
    val shown = Safe.items.filter { i ->
        (if (inBin) i.inBin else !i.inBin && when (tab) {
            1 -> i.mime.startsWith("image/") || i.mime.startsWith("video/")
            2 -> !(i.mime.startsWith("image/") || i.mime.startsWith("video/"))
            4, 5, 6 -> false
            else -> true
        }) && (find.isNullOrBlank() || i.name.contains(find!!.trim(), true))
    }.sortedByDescending { it.del ?: it.added }
    Scaffold(bottomBar = {
        if (Safe.open && secTab && secSel.isNotEmpty()) {
            val one = secSel.singleOrNull()
            val login = if (tab == 4) com.multiapp.data.SafeSecrets.logins.firstOrNull { it.id == one } else null
            val code = if (tab == 5) com.multiapp.data.SafeSecrets.codes.firstOrNull { it.id == one } else null
            com.multiapp.ui.SelBar(listOf(
                com.multiapp.ui.SelAction(Icons.Rounded.Password, "Passwort kopieren", enabled = login != null) { login?.let { com.multiapp.data.SafeSecrets.copySecret(ctx, it.pw) }; secSel.clear() },
                com.multiapp.ui.SelAction(Icons.Rounded.ContentCopy, "Benutzer kopieren", enabled = login?.user?.isNotBlank() == true) { login?.let { com.multiapp.ui.copyText(ctx, it.user, "Benutzer") }; secSel.clear() },
                com.multiapp.ui.SelAction(Icons.Rounded.Edit, "Bearbeiten", enabled = login != null) { login?.let { editLogin = it }; secSel.clear() },
                com.multiapp.ui.SelAction(Icons.Rounded.ContentCopy, "Code kopieren", enabled = code != null) {
                    code?.let { c -> com.multiapp.data.SafeSecrets.code(c, System.currentTimeMillis())?.let { com.multiapp.data.SafeSecrets.copySecret(ctx, it, "Code kopiert") } }; secSel.clear()
                },
            ), title = login?.site ?: code?.issuer ?: if (tab == 4) "${secSel.size} Zugangsdaten" else "${secSel.size} Codes", kind = if (tab == 4) "safeLogins" else "safeCodes")
        } else
        // same selection bars as everywhere: select all and delete on top, Herausholen below (in „Gelöscht“: Wiederherstellen)
        if (Safe.open && selected.isNotEmpty()) com.multiapp.ui.SelBar(listOf(
            if (inBin) com.multiapp.ui.SelAction(Icons.Rounded.RestoreFromTrash, "Wiederherstellen") {
                val l = Safe.items.filter { it.id in selected && it.inBin }; selected.clear()
                scope.launch {
                    busy = "Wird wiederhergestellt …"
                    val back = withContext(Dispatchers.IO) { l.mapNotNull { b -> Safe.restoreOriginal(ctx, b)?.let { b.id to it } } }
                    val ids = back.map { it.first }.toSet()
                    if (ids.isNotEmpty()) withContext(Dispatchers.IO) { Safe.delete(ctx, ids) }
                    busy = null
                    toast(ctx, when {
                        back.size == l.size && l.size == 1 -> "Wiederhergestellt: " + back[0].second
                        back.size == l.size -> "${anz(l.size, "Datei")} wiederhergestellt"
                        else -> "${back.size} von ${anz(l.size, "Datei")} wiederhergestellt"
                    })
                }
            } else com.multiapp.ui.SelAction(Icons.Rounded.Output, "Herausholen") { exportTo.launch(null) },
        ), title = Safe.items.firstOrNull { it.id == selected.singleOrNull() }?.name ?: "${anz(selected.size, "Datei")}", kind = "safe")
    }, topBar = {
        if (Safe.open && secTab && secSel.isNotEmpty()) {
            val ids = if (tab == 4) shownLogins(find).map { it.id } else shownCodes(find).map { it.id }
            com.multiapp.ui.SelTopBar(
                secSel.size, onClose = { secSel.clear() },
                onSelectAll = { secSel.clear(); secSel.addAll(ids) },
                onInvert = { val inv = ids.filterNot { it in secSel }; secSel.clear(); secSel.addAll(inv) },
                // to „Gelöscht“ with „Rückgängig“, like everywhere (re-check 12A)
                onDelete = {
                    val picked = secSel.toSet(); secSel.clear()
                    if (tab == 4) trashSecrets(ctx, picked, emptySet()) else trashSecrets(ctx, emptySet(), picked)
                },
            )
        } else
        if (Safe.open && selected.isNotEmpty()) com.multiapp.ui.SelTopBar(
            selected.size, onClose = { selected.clear() },
            onSelectAll = { selected.clear(); selected.addAll(shown.map { it.id }) },
            onInvert = { val inv = shown.map { it.id }.filterNot { it in selected }; selected.clear(); selected.addAll(inv) },
            // deleting inside the Tresor is final, so it still asks
            onDelete = { dialog = "delete" },
        ) else
        ToolBar("Tresor", nav, onBack = { if (find != null) find = null else onBack() }) {
            if (Safe.open) {
                if (find == null && (Safe.items.isNotEmpty() || com.multiapp.data.SafeSecrets.logins.isNotEmpty() || com.multiapp.data.SafeSecrets.codes.isNotEmpty() || com.multiapp.data.SafeSecrets.cards.isNotEmpty())) IconButton(onClick = { find = "" }) { Icon(Icons.Rounded.Search, "Suchen") }
                IconButton(onClick = { if (SafeImport.busy != null) toast(ctx, "Der Tresor schließt sich, sobald alles verschlüsselt ist"); Safe.close(ctx) }) { Icon(Icons.Rounded.Lock, "Tresor schließen") }
            }
            if (exists) Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                DropdownMenu(menu, { menu = false }) {
                    if (Safe.open) {
                        if (tab <= 3) com.multiapp.ui.MenuLine("Ansicht …", Icons.Rounded.GridView) { menu = false; viewSheet = true }
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Password, null) }, text = { Text("Passwort ändern") }, onClick = { menu = false; dialog = "pw" })
                        if (bioPossible(ctx)) DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Fingerprint, null) }, text = { Text(if (Safe.bioEnabled(ctx)) "Fingerabdruck ausschalten" else "Mit Fingerabdruck öffnen") }, onClick = {
                            menu = false
                            if (Safe.bioEnabled(ctx)) { Safe.disableBio(ctx); toast(ctx, "Fingerabdruck aus") }
                            else {
                                val c = Safe.bioCipher(ctx, forOpen = false)
                                if (c == null || act == null) toast(ctx, "Auf diesem Handy nicht möglich")
                                else bioPrompt(act, "Fingerabdruck für den Tresor", c) { ok -> toast(ctx, if (Safe.enableBio(ctx, ok)) "Tresor öffnet jetzt auch mit Fingerabdruck" else "Hat nicht geklappt") }
                            }
                        })
                        // features 21C: off until switched on
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Key, null) }, text = { Text("Autofill und Passkeys …") }, onClick = { menu = false; autofillDlg = true })
                        // long-run 12A
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.MoveToInbox, null) }, text = { Text("Passwörter übernehmen …") }, onClick = { menu = false; tab = 4; pwImport = true })
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Backup, null) }, text = { Text("Tresor sichern …") }, onClick = { menu = false; backupTo.launch("Multi-App-Tresor-${LocalDate.now()}.zip") })
                    }
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Restore, null) }, text = { Text("Tresor wiederherstellen …") }, onClick = { menu = false; dialog = "restore" })
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.DeleteForever, null) }, text = { Text("Tresor löschen …") }, onClick = { menu = false; dialog = "wipe" })
                }
            }
        }
    }, floatingActionButton = {
        if (Safe.open && selected.isEmpty() && busy == null && SafeImport.busy == null)
            com.multiapp.ui.AddFabMenu("Hinzufügen", listOf(
                // features 21A/21B: Zugangsdaten, a generated password, a 2FA code from the website's QR
                com.multiapp.ui.AddKind(Icons.Rounded.Key, "Zugangsdaten") { newLogin = true },
                com.multiapp.ui.AddKind(Icons.Rounded.CreditCard, "Karte oder Ausweis") { tab = 6; editCard = com.multiapp.data.Card(0, "", "", "CODE_128") },
                com.multiapp.ui.AddKind(Icons.Rounded.Password, "Passwort erzeugen") { genPw = true },
                com.multiapp.ui.AddKind(Icons.Rounded.QrCodeScanner, "Bestätigungscode, auch aus Google Authenticator") { tab = 5; scanCodeIntoSafe(ctx) },
                com.multiapp.ui.AddKind(Icons.Rounded.FolderOpen, "Andere Dateien") { pickFiles() },
                com.multiapp.ui.AddKind(Icons.Rounded.DocumentScanner, "Dokument scannen") { scanning = true },
                com.multiapp.ui.AddKind(Icons.Rounded.PhotoCamera, "Foto aufnehmen") { takePhoto() },
                com.multiapp.ui.AddKind(Icons.Rounded.PhotoLibrary, "Fotos und Videos") { pickMedia() }), addMenu, { addMenu = it })
    }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                !exists -> SafeCreate(onRestore = { restoreFrom.launch(arrayOf("application/zip", "application/octet-stream")) }) { pw ->
                    scope.launch {
                        busy = "Tresor wird angelegt …"
                        val r = withContext(Dispatchers.IO) { runCatching { Safe.create(ctx, pw) } }
                        busy = null
                        r.onSuccess { exists = true }.onFailure { toast(ctx, "Fehler: " + ErrorText.of(it)) }
                    }
                }
                !Safe.open -> SafeUnlock(
                    error = safeErr, onTyped = { safeErr = null },
                    bio = Safe.bioEnabled(ctx) && bioPossible(ctx) && act != null,
                    onBio = {
                        val c = Safe.bioCipher(ctx, forOpen = true)
                        if (c == null || act == null) { safeErr = "Fingerabdruck geht nicht mehr, bitte das Passwort eingeben" }
                        else bioPrompt(act, "Tresor öffnen", c) { ok ->
                            scope.launch { val r = withContext(Dispatchers.IO) { Safe.unlockBio(ctx, ok) }; if (!r) { safeErr = "Mit Fingerabdruck hat es nicht geklappt. Bitte das Passwort eingeben." } }
                        }
                    },
                ) { pw ->
                    scope.launch {
                        busy = "Wird geöffnet …"
                        val ok = withContext(Dispatchers.IO) { runCatching { Safe.unlock(ctx, pw) }.getOrDefault(false) }
                        busy = null
                        safeErr = if (ok) null else "Falsches Passwort. Bitte noch einmal."
                    }
                }
                Safe.items.isEmpty() && com.multiapp.data.SafeSecrets.logins.isEmpty() && com.multiapp.data.SafeSecrets.codes.isEmpty() && com.multiapp.data.SafeSecrets.cards.isEmpty() && com.multiapp.data.SafeSecrets.binCards.isEmpty() && editCard == null && com.multiapp.data.SafeSecrets.binLogins.isEmpty() && com.multiapp.data.SafeSecrets.binCodes.isEmpty() -> Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(Icons.Rounded.Lock, null, Modifier.size(64.dp), tint = SafeViolet)
                    Text("Der Tresor ist leer", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
                    Text("Mit „Hinzufügen“ Fotos, Dateien, Zugangsdaten und Bestätigungscodes hineinlegen. Sie werden verschlüsselt und sind nur hier mit deinem Passwort zu sehen. In Dateien geht es auch über ⋮ › „In den Tresor“.",
                        textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                }
                else -> Column {
                    find?.let { q ->
                        com.multiapp.ui.SearchField(q, { find = it }, "Name suchen", onClose = { find = null })
                    }
                    // one row of chips; „Gelöscht“ only while the Tresor's bin has something (p6 4B)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (listOf(0 to "Alle", 1 to "Fotos und Videos", 2 to "Dokumente", 4 to "Zugangsdaten", 5 to "Codes", 6 to "Karten") + if (hasBin) listOf(3 to "Gelöscht") else emptyList()).forEach { (i, l) ->
                            FilterChip(tab == i, { tab = i }, label = { Text(l) })
                        }
                    }
                    if (tab == 4) { SafeLogins(find, secSel, onNew = { newLogin = true }, onImport = { pwImport = true }) { editLogin = it }; return@Column }
                    if (tab == 5) { SafeCodes(find, secSel) { scanCodeIntoSafe(ctx) }; return@Column }
                    if (tab == 6) { SafeCards(find, editCard) { editCard = it }; return@Column }
                    // deleted Zugangsdaten and Codes on top of „Gelöscht“ (re-check 12A)
                    if (inBin) SafeSecretsBin()
                    val live = Safe.items.filter { !it.inBin }
                    Text(if (inBin) "Gelöschte Originale bleiben ${anz(Safe.BIN_DAYS, "Tag")} verschlüsselt hier. „Wiederherstellen“ legt sie zurück an ihren Platz."
                        else "${anz(live.size, "Datei")} · ${fmtSize(live.sumOf { it.size })} · verschlüsselt", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp))
                    PinchGrid(com.multiapp.data.GridArea.SAFE) {
                    LazyVerticalGrid(GridCells.Fixed(gridCols(com.multiapp.data.GridArea.SAFE)), contentPadding = PaddingValues(10.dp, 4.dp, 10.dp, 88.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(shown, key = { it.id }) { it2 ->
                            val sel = it2.id in selected
                            val thumb by produceState<Bitmap?>(null, it2.id, Safe.version) {
                                value = if (it2.hasThumb) withContext(Dispatchers.IO) { Safe.thumb(ctx, it2.id) } else null
                            }
                            Column(Modifier.clip(rs(12))
                                .combinedClickable(onLongClick = { if (sel) selected.remove(it2.id) else selected.add(it2.id) }) {
                                    if (selected.isNotEmpty()) { if (sel) selected.remove(it2.id) else selected.add(it2.id) }
                                    else viewing = it2
                                }) {
                                Box(Modifier.fillMaxWidth().aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceContainer), contentAlignment = Alignment.Center) {
                                    val t = thumb
                                    com.multiapp.ui.SelShrink(sel, Modifier.fillMaxSize()) {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            if (t != null) Image(t.asImageBitmap(), it2.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                            else Icon(iconFor(it2.mime), null, Modifier.size(40.dp), tint = SafeViolet)
                                        }
                                    }
                                    if (selected.isNotEmpty()) com.multiapp.ui.SelCircle(sel, Modifier.align(Alignment.TopEnd).padding(6.dp), size = 22.dp, onDark = true)
                                }
                                Text(it2.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(4.dp))
                                if (it2.inBin) Text("noch ${anz(it2.daysLeft(), "Tag")}", style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
                            }
                        }
                    }
                    }
                }
            }
            (busy ?: SafeImport.busy)?.let { b ->
                Surface(Modifier.align(Alignment.BottomCenter).padding(16.dp), shape = rs(16), tonalElevation = 6.dp, shadowElevation = 4.dp) {
                    Box(Modifier.padding(horizontal = 16.dp)) { BusyRow(b) }
                }
            }
        }
    }

    viewing?.let { v -> SafeViewer(v, onDismiss = { viewing = null }) }
    if (Safe.open && (newLogin || editLogin != null)) LoginDialog(editLogin) { newLogin = false; editLogin = null }
    if (genPw) PasswordGenDialog(onUse = null) { genPw = false }
    if (viewSheet) GridSheet(com.multiapp.data.GridArea.SAFE, "den Tresor") { viewSheet = false }
    if (autofillDlg) SafeAutofillDialog { autofillDlg = false }
    if (Safe.open && pwImport) PwImportDialog { pwImport = false }

    // second check 3A: what didn't get in still lies where it was; „Erneut versuchen“ takes it from there
    if (SafeImport.failed.isNotEmpty() && SafeImport.busy == null) AlertDialog(
        onDismissRequest = {},
        title = { Text("${anz(SafeImport.failed.size, "Datei")} nicht im Tresor") },
        text = { Text(SafeImport.why.ifBlank { "Der Speicher ist vielleicht voll." } + "\n\nDavon wurde nichts gelöscht." +
            if (SafeImport.failedCopies) " Mit „Nicht übernehmen“ kommen sie unverschlüsselt nach Download." else "") },
        confirmButton = { com.multiapp.ui.DialogButtons(com.multiapp.ui.Act("Erneut versuchen", enabled = Safe.open) { SafeImport.retry(ctx) },
            com.multiapp.ui.Act("Nicht übernehmen") { SafeImport.dismissFailed(ctx) }) },
    )
    val askDeleteOriginals = SafeImport.inside
    if (Safe.open && SafeImport.busy == null && SafeImport.failed.isEmpty() && askDeleteOriginals.isNotEmpty()) AlertDialog(
        onDismissRequest = { SafeImport.inside = emptyList() },
        title = { Text("Originale löschen?") },
        text = { Text("${anz(askDeleteOriginals.size, "Datei")} liegen jetzt verschlüsselt im Tresor. Sollen die unverschlüsselten Originale gelöscht werden, damit sie nicht mehr in der Galerie oder in Dateien zu sehen sind? " +
            "Sie kommen nicht in den normalen Papierkorb, sondern verschlüsselt unter „Gelöscht“ im Tresor (${anz(Safe.BIN_DAYS, "Tag")}).") },
        confirmButton = {
            TextButton(onClick = {
                val l = askDeleteOriginals; SafeImport.inside = emptyList()
                scope.launch {
                    val media = mutableListOf<Uri>()
                    val n = withContext(Dispatchers.IO) {
                        l.count { (src, item) ->
                            val u = src.uri; val f = src.file
                            // first an encrypted copy in the Tresor's own bin, then the original is deleted for good (p6 4B)
                            val kept = Safe.keepOriginal(ctx, item, f?.absolutePath) ?: return@count false
                            if (f == null && u!!.authority == android.provider.MediaStore.AUTHORITY && android.os.Build.VERSION.SDK_INT >= 30) { media += u; return@count false }
                            val ok = runCatching {
                                if (f != null) f.delete().also { ok -> if (ok) android.media.MediaScannerConnection.scanFile(ctx, arrayOf(f.path), null, null) }
                                else runCatching { android.provider.DocumentsContract.deleteDocument(ctx.contentResolver, u!!) }.getOrDefault(false) ||
                                    ctx.contentResolver.delete(u!!, null, null) > 0
                            }.getOrDefault(false)
                            if (!ok) Safe.dropBinCopy(ctx, kept.id)
                            ok
                        }
                    }
                    // photos and videos from the own picker (no all-files access): Android asks once for all of them
                    if (media.isNotEmpty()) {
                        val pi = runCatching { android.provider.MediaStore.createDeleteRequest(ctx.contentResolver, media) }.getOrNull()
                        if (pi != null) { mediaDone = n to l.size; mediaAsk.launch(androidx.activity.result.IntentSenderRequest.Builder(pi.intentSender).build()); return@launch }
                    }
                    toast(ctx, if (n == l.size) "Originale gelöscht, noch ${anz(Safe.BIN_DAYS, "Tag")} unter „Gelöscht“" else "$n von ${l.size} Originalen gelöscht. Die übrigen bitte in der Galerie löschen.")
                }
            }) { Text("Löschen") }
        },
        dismissButton = { TextButton(onClick = { SafeImport.inside = emptyList() }) { Text("Behalten") } },
    )

    when (dialog) {
        "delete" -> ConfirmDialog(if (inBin) "Endgültig löschen?" else "Aus dem Tresor löschen?", "${anz(selected.size, "Datei")} ${com.multiapp.ui.wird(selected.size)} endgültig gelöscht.", onDismiss = { dialog = "" }) {
            val ids = selected.toSet(); selected.clear()
            scope.launch(Dispatchers.IO) { Safe.delete(ctx, ids) }
        }
        "wipe" -> ConfirmDialog("Ganzen Tresor löschen?", "Alle Dateien im Tresor werden endgültig gelöscht. Das geht auch ohne Passwort (falls du es vergessen hast).", onDismiss = { dialog = "" }) {
            Safe.wipe(ctx); exists = false
        }
        "restore" -> {
            val n = remember { Safe.fileCount(ctx) }
            if (n > 0) NotEmptyDialog(n, onBackup = { dialog = ""; backupTo.launch("Multi-App-Tresor-${LocalDate.now()}.zip") }) { dialog = "" }
            else ConfirmDialog("Tresor wiederherstellen?", "Eine Tresor-Sicherung kommt in deinen leeren Tresor. Sie öffnet sich mit dem Passwort, das sie hatte.",
                confirm = "Datei wählen", onDismiss = { dialog = "" }) {
                restoreFrom.launch(arrayOf("application/zip", "application/octet-stream"))
            }
        }
        "notEmpty" -> NotEmptyDialog(remember { Safe.fileCount(ctx) }, onBackup = { dialog = ""; backupTo.launch("Multi-App-Tresor-${LocalDate.now()}.zip") }) { dialog = "" }
        "pw" -> PasswordDialog("Neues Tresor-Passwort", confirm = true, onDismiss = { dialog = "" }) { pw ->
            dialog = ""
            scope.launch {
                busy = "Passwort wird geändert …"
                val r = withContext(Dispatchers.IO) { runCatching { Safe.changePassword(ctx, pw) } }
                busy = null
                toast(ctx, if (r.isSuccess) "Passwort geändert" else "Hat nicht geklappt")
            }
        }
    }
}

private fun iconFor(mime: String) = when {
    mime.startsWith("image/") -> Icons.Rounded.Image
    mime.startsWith("video/") -> Icons.Rounded.Movie
    mime.startsWith("audio/") -> Icons.Rounded.MusicNote
    mime == "application/pdf" -> Icons.Rounded.PictureAsPdf
    mime.startsWith("text/") -> Icons.Rounded.Description
    else -> Icons.Rounded.InsertDriveFile
}

@Composable
private fun SafeCreate(onRestore: () -> Unit, onCreate: (String) -> Unit) {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Rounded.Lock, null, Modifier.size(56.dp), tint = SafeViolet)
        Text("Tresor einrichten", style = MaterialTheme.typography.headlineSmall)
        Text("Fotos und Dateien im Tresor werden mit AES-256 verschlüsselt, auch ihre Namen. Ohne das Passwort kann sie niemand öffnen, auch nicht über einen PC. Später kannst du zusätzlich den Fingerabdruck erlauben.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Wichtig: Wer das Passwort vergisst, kommt nicht mehr an die Dateien. Es gibt keine Hintertür.",
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(a, { a = it }, label = { Text("Passwort (mind. 4 Zeichen)") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(b, { b = it }, label = { Text("Passwort wiederholen") }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
            isError = b.isNotEmpty() && a != b, modifier = Modifier.fillMaxWidth())
        Button(enabled = a.length >= 4 && a == b, onClick = { onCreate(a) }, modifier = Modifier.fillMaxWidth()) { Text("Tresor anlegen") }
        TextButton(onClick = onRestore) { Text("Tresor aus einer Sicherung wiederherstellen") }
    }
}

@Composable
private fun SafeUnlock(error: String? = null, onTyped: () -> Unit = {}, bio: Boolean, onBio: () -> Unit, onPw: (String) -> Unit) {
    var pw by remember { mutableStateOf("") }
    LaunchedEffect(bio) { if (bio) onBio() }
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Rounded.Lock, null, Modifier.size(64.dp), tint = SafeViolet)
        Text("Tresor ist verschlossen", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 12.dp))
        // wrong password and other problems right under the field (picked 6C)
        OutlinedTextField(pw, { pw = it; onTyped() }, label = { Text("Tresor-Passwort") }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
            isError = error != null, supportingText = error?.let { e -> { Text(e) } }, modifier = Modifier.fillMaxWidth())
        Button(enabled = pw.isNotEmpty(), onClick = { onPw(pw); pw = "" }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Öffnen") }
        if (bio) OutlinedButton(onClick = onBio, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Fingerprint, null); Spacer(Modifier.width(8.dp)); Text("Mit Fingerabdruck")
        }
        Text("Der Tresor schließt sich von selbst, wenn Multi-App länger als 30 Sekunden im Hintergrund ist.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
    }
}

/** Pictures are shown inside the app (never written decrypted); other files open in another app from a temporary copy. */
@Composable
private fun SafeViewer(item: Safe.Item, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var rename by remember { mutableStateOf(false) }
    val bm by produceState<Bitmap?>(null, item.id) {
        if (item.mime.startsWith("image/")) value = withContext(Dispatchers.IO) {
            Safe.bytes(ctx, item.id)?.let { b ->
                val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size, o)
                var s = 1
                while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= 2400) s *= 2
                val raw = android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = s })
                val rot = runCatching { androidx.exifinterface.media.ExifInterface(b.inputStream()).rotationDegrees }.getOrDefault(0)
                raw?.let { com.multiapp.data.ImageOps.turn(it, rot) }
            }
        }
    }
    fun openExternal(share: Boolean) {
        scope.launch {
            val f = withContext(Dispatchers.IO) { runCatching { Safe.tempCopy(ctx, item) }.getOrNull() }
            if (f == null) { toast(ctx, "Konnte nicht entschlüsselt werden"); return@launch }
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
            val i = if (share) Intent(Intent.ACTION_SEND).setType(item.mime).putExtra(Intent.EXTRA_STREAM, uri)
                else Intent(Intent.ACTION_VIEW).setDataAndType(uri, item.mime)
            runCatching { ctx.startActivity(Intent.createChooser(i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), if (share) "Teilen" else "Öffnen mit")) }
                .onFailure { toast(ctx, "Keine App gefunden") }
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color.Black) {
            Column {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Schließen", tint = Color.White) }
                    Column(Modifier.weight(1f)) {
                        Text(item.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                        Text("${fmtSize(item.size)} · ${fmtDate(item.added)}", color = Color.White.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { rename = true }) { Icon(Icons.Rounded.Edit, "Umbenennen", tint = Color.White) }
                    IconButton(onClick = { openExternal(true) }) { Icon(Icons.Rounded.Share, "Teilen", tint = Color.White) }
                    if (!item.mime.startsWith("image/")) IconButton(onClick = { openExternal(false) }) { Icon(Icons.Rounded.OpenInNew, "Öffnen", tint = Color.White) }
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val b = bm
                    when {
                        b != null -> Image(b.asImageBitmap(), item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        item.mime.startsWith("image/") -> CircularProgressIndicator()
                        else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(iconFor(item.mime), null, Modifier.size(72.dp), tint = Color.White)
                            Button(onClick = { openExternal(false) }, modifier = Modifier.padding(top = 16.dp)) { Text("Mit App öffnen") }
                            Text("Dafür wird kurz eine entschlüsselte Kopie angelegt; sie wird beim Schließen des Tresors gelöscht.",
                                color = Color.White.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                                modifier = Modifier.padding(24.dp))
                        }
                    }
                }
            }
        }
    }
    if (rename) {
        var name by remember { mutableStateOf(item.name) }
        AlertDialog(onDismissRequest = { rename = false }, title = { Text("Umbenennen") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { rename = false; scope.launch(Dispatchers.IO) { Safe.rename(ctx, item.id, name) } }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { rename = false }) { Text("Abbrechen") } })
    }
}

/** p17 5B: a Tresor file can only be restored into an empty Tresor. */
@Composable
private fun NotEmptyDialog(count: Int, onBackup: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Tresor ist nicht leer") },
    text = { Text("Leere zuerst deinen Tresor ($count ${if (count == 1) "Datei" else "Dateien"}) oder sichere ihn, dann kannst du die Datei wiederherstellen.") },
    confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    dismissButton = { TextButton(onClick = onBackup) { Text("Tresor sichern") } },
)
