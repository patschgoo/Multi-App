package com.multiapp.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.SafeSecrets
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.rememberTicker
import com.multiapp.ui.rs
import com.multiapp.ui.toast

/** A steady colour per name, for the letter square in front of a login or code. */
private fun letterColor(s: String): Color {
    val cs = listOf(0xFFD32F2F, 0xFFEF6C00, 0xFF1E66D0, 0xFF2E7D32, 0xFF6A1B9A, 0xFF00838F, 0xFF5D4037, 0xFF455A64)
    return Color(cs[(s.lowercase().hashCode() and 0x7fffffff) % cs.size])
}

@Composable
private fun Letter(name: String) {
    Box(Modifier.size(40.dp).clip(rs(12)).background(letterColor(name)), contentAlignment = Alignment.Center) {
        Text(name.trim().take(1).uppercase().ifBlank { "?" }, color = Color.White, fontWeight = FontWeight.Bold)
    }
}

/** Zugangsdaten list (Tresor chip „Zugangsdaten“, features 21A). Long-press selects (re-check 12A); the bars are in SafeUi. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SafeLogins(find: String?, sel: MutableList<Long>, onNew: (() -> Unit)? = null, onImport: (() -> Unit)? = null, onEdit: (SafeSecrets.Login) -> Unit) {
    val ctx = LocalContext.current
    val q = find?.trim().orEmpty()
    // long-run 12B: the check above the list; a tap on a line shows only those
    val report by remember { androidx.compose.runtime.derivedStateOf { com.multiapp.data.PwCheck.check(SafeSecrets.logins.map { it.id to it.pw }) } }
    var only by remember { mutableStateOf("") }
    val hits = when (only) { "reused" -> report.reused; "weak" -> report.weak; else -> null }
    // everything changed: back to the whole list
    if (hits != null && hits.isEmpty()) androidx.compose.runtime.LaunchedEffect(Unit) { only = "" }
    val list = shownLogins(find).filter { hits.isNullOrEmpty() || it.id in hits }
        // same passwords next to each other
        .let { l -> if (only == "reused") l.groupBy { it.pw }.values.flatten() else l }
    val keys = if (hits != null) emptyList() else SafeSecrets.keys.filter { q.isEmpty() || it.rp.contains(q, true) || it.user.contains(q, true) }.sortedBy { it.rp }
    if (list.isEmpty() && keys.isEmpty()) {
        if (q.isEmpty() && onImport != null) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TextButton(onClick = onImport) { Text("Aus einer anderen App übernehmen …") }
        }
        com.multiapp.ui.EmptyState(Icons.Rounded.Key, Color(0xFF5E35B1), if (q.isEmpty()) "Noch keine Zugangsdaten" else "Nichts gefunden",
            if (q.isEmpty()) "Benutzer und Passwort einer Seite oder App sicher ablegen." else "Kein Eintrag passt zu „$q“.",
            // picked look 8A: the same word as the + menu's entry
            action = if (q.isEmpty() && onNew != null) "+ Zugangsdaten" else null, onAction = onNew)
        return
    }
    LazyColumn(contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (q.isEmpty() && sel.isEmpty() && SafeSecrets.logins.isNotEmpty()) item(key = "check") { PwCheckCard(report, only) { only = if (only == it) "" else it } }
        items(list, key = { it.id }) { l ->
            val on = l.id in sel
            Surface(shape = rs(16), color = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().clip(rs(16)).combinedClickable(
                    onClick = { if (sel.isNotEmpty()) { if (on) sel.remove(l.id) else sel.add(l.id) } else onEdit(l) },
                    onLongClick = { if (on) sel.remove(l.id) else sel.add(l.id) })) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Letter(l.site.ifBlank { l.user })
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(l.site.ifBlank { "Ohne Namen" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOf(l.user, "Passwort ••••••").filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    // the circle on the right while selecting, like every list
                    if (sel.isNotEmpty()) com.multiapp.ui.SelCircle(on)
                    else IconButton(onClick = { SafeSecrets.copySecret(ctx, l.pw) }) { Icon(Icons.Rounded.ContentCopy, "Passwort kopieren") }
                }
            }
        }
        if (keys.isNotEmpty() && sel.isEmpty()) {
            item(key = "pk") { Text("Passkeys", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 6.dp, top = 8.dp)) }
            items(keys, key = { "pk${it.id}" }) { k -> PasskeyRow(k) }
        }
    }
}

/** The logins shown for a search (also used by „Alle auswählen“). */
fun shownLogins(find: String?): List<SafeSecrets.Login> {
    val q = find?.trim().orEmpty()
    return SafeSecrets.logins.filter { q.isEmpty() || it.site.contains(q, true) || it.user.contains(q, true) || it.url.contains(q, true) }
        .sortedBy { it.site.lowercase() }
}

fun shownCodes(find: String?): List<SafeSecrets.Code> {
    val q = find?.trim().orEmpty()
    return SafeSecrets.codes.filter { q.isEmpty() || it.issuer.contains(q, true) || it.account.contains(q, true) }
}

/** Bestätigungscodes (2FA, features 21B): 6-digit codes with a countdown ring, tap copies. Long-press selects (re-check 12A). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SafeCodes(find: String?, sel: MutableList<Long>, onScan: () -> Unit) {
    val ctx = LocalContext.current
    val q = find?.trim().orEmpty()
    val list = shownCodes(find)
    val now = rememberTicker(1000L, list.isNotEmpty())
    // features 19B: counter codes (HOTP) show their code only after a tap; a fetched code counts as used at once,
    // so it isn't offered again next time (the website would refuse it)
    var fetched by remember { mutableStateOf(mapOf<Long, String>()) }
    fun fetch(c: SafeSecrets.Code) {
        val got = SafeSecrets.code(c) ?: return
        SafeSecrets.nextCounter(ctx, c)
        fetched = fetched + (c.id to got)
        SafeSecrets.copySecret(ctx, got, "Code kopiert")
    }
    MigrationImportDialog()
    if (list.isEmpty()) {
        com.multiapp.ui.EmptyState(Icons.Rounded.QrCodeScanner, Color(0xFF5E35B1), if (q.isEmpty()) "Noch keine Bestätigungscodes" else "Nichts gefunden",
            if (q.isEmpty()) "Auf der Webseite die Zwei-Faktor-Anmeldung mit einer Authenticator-App einschalten und den QR-Code hier einlesen. Aus Google Authenticator: dort „Konten übertragen › Exportieren“ und den QR-Code hier scannen. Alles bleibt offline im Tresor." else "Kein Code passt zu „$q“.",
            action = if (q.isEmpty()) "QR scannen" else null, onAction = if (q.isEmpty()) onScan else null)
        return
    }
    LazyColumn(contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(list, key = { it.id }) { c ->
            val on = c.id in sel
            val code = if (c.hotp) fetched[c.id] ?: SafeSecrets.code(c, now) else SafeSecrets.code(c, now)
            val left = SafeSecrets.secondsLeft(c, now)
            val hidden = c.hotp && c.id !in fetched
            Surface(shape = rs(16), color = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().clip(rs(16)).combinedClickable(
                    onClick = {
                        if (sel.isNotEmpty()) { if (on) sel.remove(c.id) else sel.add(c.id) }
                        else if (hidden) fetch(c)
                        else code?.let { SafeSecrets.copySecret(ctx, it, "Code kopiert") }
                    },
                    onLongClick = { if (on) sel.remove(c.id) else sel.add(c.id) })) {
                if (c.hotp) Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Letter(c.issuer.ifBlank { c.account })
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(listOf(c.issuer, c.account).filter { it.isNotBlank() }.joinToString(" · ") + " · Zähler ${c.counter}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (hidden) Text("Code holen", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        else Text(code?.let { it.chunked(3).joinToString(" ") } ?: "Schlüssel ungültig", fontSize = 26.sp, letterSpacing = 2.sp,
                            fontFamily = FontFamily.Monospace, color = if (code == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    }
                    if (sel.isNotEmpty()) com.multiapp.ui.SelCircle(on)
                    else if (!hidden && code != null) TextButton(onClick = { fetch(c) }) { Text("Nächster Code") }
                } else Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Letter(c.issuer.ifBlank { c.account })
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(listOf(c.issuer, c.account).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(code?.let { it.chunked(3).joinToString(" ") } ?: "Schlüssel ungültig", fontSize = 26.sp, letterSpacing = 2.sp,
                            fontFamily = FontFamily.Monospace, color = if (code == null) MaterialTheme.colorScheme.error else if (left <= 5) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    }
                    if (sel.isNotEmpty()) com.multiapp.ui.SelCircle(on)
                    else Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(progress = { left / c.period.toFloat() }, modifier = Modifier.size(30.dp), strokeWidth = 3.dp)
                        Text("$left", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

/** Moves the picked logins/codes to „Gelöscht“ with „Rückgängig“ (re-check 12A). */
fun trashSecrets(ctx: android.content.Context, loginIds: Set<Long>, codeIds: Set<Long>) {
    if (loginIds.isEmpty() && codeIds.isEmpty()) return
    SafeSecrets.remove(ctx, loginIds, codeIds)
    val what = when {
        codeIds.isEmpty() -> if (loginIds.size == 1) "Zugangsdaten gelöscht" else "${loginIds.size} Zugangsdaten gelöscht"
        loginIds.isEmpty() -> (if (codeIds.size == 1) "Code" else "${codeIds.size} Codes") + " gelöscht"
        else -> "${loginIds.size + codeIds.size} Einträge gelöscht"
    }
    com.multiapp.ui.Undo.show("$what, ${com.multiapp.ui.anz(com.multiapp.data.Safe.BIN_DAYS, "Tag")} unter „Gelöscht“") { SafeSecrets.restore(ctx, loginIds, codeIds) }
}

/** Deleted logins and codes on top of the Tresor's „Gelöscht“ (re-check 12A): restore or delete for good. */
@Composable
fun SafeSecretsBin() {
    val ctx = LocalContext.current
    if (SafeSecrets.binLogins.isEmpty() && SafeSecrets.binCodes.isEmpty() && SafeSecrets.binKeys.isEmpty() && SafeSecrets.binCards.isEmpty()) return
    var cardForever by remember { mutableStateOf<Long?>(null) }
    var keyForever by remember { mutableStateOf<Long?>(null) }
    var forever by remember { mutableStateOf<Pair<Set<Long>, Set<Long>>?>(null) }
    val now = System.currentTimeMillis()
    fun left(g: Long) = com.multiapp.ui.anz((com.multiapp.data.Safe.BIN_DAYS - (now - g) / 86_400_000L).coerceAtLeast(0).toInt(), "Tag")
    Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        (SafeSecrets.binLogins.map { (l, g) -> Triple(l.site.ifBlank { l.user }, "Zugangsdaten · noch ${left(g)}", setOf(l.id) to emptySet<Long>()) } +
            SafeSecrets.binCodes.map { (c, g) -> Triple(c.issuer.ifBlank { c.account }, "Code · noch ${left(g)}", emptySet<Long>() to setOf(c.id)) }).forEach { (name, sub, ids) ->
            Surface(shape = rs(16), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Letter(name)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(name.ifBlank { "Ohne Namen" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { SafeSecrets.restore(ctx, ids.first, ids.second); toast(ctx, "Wiederhergestellt") }) { Icon(Icons.Rounded.RestoreFromTrash, "Wiederherstellen") }
                    IconButton(onClick = { forever = ids }) { Icon(Icons.Rounded.DeleteForever, "Endgültig löschen") }
                }
            }
        }
        SafeSecrets.binCards.forEach { (c, g) ->
            Surface(shape = rs(16), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Letter(c.name)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(c.name.ifBlank { "Karte" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Karte · noch ${left(g)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { SafeSecrets.restoreCard(ctx, c.id); toast(ctx, "Wiederhergestellt") }) { Icon(Icons.Rounded.RestoreFromTrash, "Wiederherstellen") }
                    IconButton(onClick = { cardForever = c.id }) { Icon(Icons.Rounded.DeleteForever, "Endgültig löschen") }
                }
            }
        }
        SafeSecrets.binKeys.forEach { (k, g) ->
            Surface(shape = rs(16), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Letter(k.rp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(k.rp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Passkey · noch ${left(g)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { SafeSecrets.restoreKey(ctx, k.id); toast(ctx, "Wiederhergestellt") }) { Icon(Icons.Rounded.RestoreFromTrash, "Wiederherstellen") }
                    IconButton(onClick = { keyForever = k.id }) { Icon(Icons.Rounded.DeleteForever, "Endgültig löschen") }
                }
            }
        }
    }
    cardForever?.let { id ->
        ConfirmDialog("Endgültig löschen?", "Die Karte und ihre Bilder sind dann weg.", onDismiss = { cardForever = null }) {
            SafeSecrets.binCards.firstOrNull { it.first.id == id }?.first?.pics?.takeIf { it.isNotEmpty() }?.let { com.multiapp.data.Safe.delete(ctx, it.toSet()) }
            SafeSecrets.purgeCard(ctx, id); cardForever = null
        }
    }
    keyForever?.let { id ->
        ConfirmDialog("Endgültig löschen?", "Mit diesem Passkey kommst du dann dort nicht mehr hinein.", onDismiss = { keyForever = null }) { SafeSecrets.purgeKey(ctx, id); keyForever = null }
    }
    forever?.let { ids ->
        ConfirmDialog("Endgültig löschen?", if (ids.second.isNotEmpty()) "Ohne diesen Code kommst du dort vielleicht nicht mehr hinein." else "Die Zugangsdaten sind dann weg.",
            onDismiss = { forever = null }) { SafeSecrets.purge(ctx, ids.first, ids.second); forever = null }
    }
}

/** New or changed Zugangsdaten; the key button opens the generator. */
@Composable
fun LoginDialog(start: SafeSecrets.Login?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var site by remember { mutableStateOf(start?.site.orEmpty()) }
    var user by remember { mutableStateOf(start?.user.orEmpty()) }
    var pw by remember { mutableStateOf(start?.pw.orEmpty()) }
    var url by remember { mutableStateOf(start?.url.orEmpty()) }
    var note by remember { mutableStateOf(start?.note.orEmpty()) }
    var show by remember { mutableStateOf(false) }
    var gen by remember { mutableStateOf(false) }
    // something typed (or a password generated): a tap beside the window or back asks first (second check 8)
    val changed = site != start?.site.orEmpty() || user != start?.user.orEmpty() || pw != start?.pw.orEmpty() || url != start?.url.orEmpty() || note != start?.note.orEmpty()
    var drop by remember { mutableStateOf(false) }
    if (drop) ConfirmDialog("Eingaben verwerfen?", if (pw.isNotEmpty() && pw != start?.pw) "Auch das neue Passwort ist dann weg." else "Was du eingegeben hast, wird nicht gespeichert.",
        "Verwerfen", { drop = false }) { onDismiss() }
    AlertDialog(
        onDismissRequest = { if (changed) drop = true else onDismiss() },
        title = { Text(if (start == null) "Neue Zugangsdaten" else "Zugangsdaten") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(site, { site = it }, label = { Text("Name (z. B. Sparkasse)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(user, { user = it }, label = { Text("Benutzer oder E-Mail") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                OutlinedTextField(pw, { pw = it }, label = { Text("Passwort") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        Row {
                            IconButton(onClick = { show = !show }) { Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (show) "Ausblenden" else "Zeigen") }
                            IconButton(onClick = { gen = true }) { Icon(Icons.Rounded.Password, "Passwort erzeugen") }
                        }
                    })
                OutlinedTextField(url, { url = it }, label = { Text("Webseite oder App (für Autofill)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                OutlinedTextField(note, { note = it }, label = { Text("Notiz") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = (site.isNotBlank() || user.isNotBlank()) && pw.isNotEmpty(), onClick = {
                SafeSecrets.put(ctx, SafeSecrets.Login(start?.id ?: 0L, site.trim(), user.trim(), pw, url.trim(), note.trim()))
                toast(ctx, "Im Tresor gespeichert")
                onDismiss()
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
    if (gen) PasswordGenDialog(onUse = { pw = it; show = true; gen = false }) { gen = false }
}

/** „Passwort erzeugen“: length and kinds of characters; [onUse] null = only copy. */
@Composable
fun PasswordGenDialog(onUse: ((String) -> Unit)? = null, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var len by remember { mutableFloatStateOf(16f) }
    var upper by remember { mutableStateOf(true) }
    var digits by remember { mutableStateOf(true) }
    var symbols by remember { mutableStateOf(true) }
    var pw by remember { mutableStateOf(SafeSecrets.generate()) }
    fun again() { pw = SafeSecrets.generate(len.toInt(), upper, digits, symbols) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Passwort erzeugen") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(pw, Modifier.weight(1f), fontFamily = FontFamily.Monospace, fontSize = 18.sp)
                    IconButton(onClick = { again() }) { Icon(Icons.Rounded.Refresh, "Neu") }
                }
                Text("Länge: ${len.toInt()}", style = MaterialTheme.typography.bodySmall)
                Slider(len, { len = it; again() }, valueRange = 8f..40f, steps = 31)
                listOf(Triple("Großbuchstaben", upper) { v: Boolean -> upper = v }, Triple("Ziffern", digits) { v: Boolean -> digits = v },
                    Triple("Sonderzeichen", symbols) { v: Boolean -> symbols = v }).forEach { (t, on, set) ->
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(on, { set(it); again() }); Text(t) }
                }
            }
        },
        confirmButton = {
            com.multiapp.ui.DialogButtons(
                if (onUse != null) com.multiapp.ui.Act("Übernehmen") { onUse(pw) } else com.multiapp.ui.Act("Kopieren") { SafeSecrets.copySecret(ctx, pw); onDismiss() },
                com.multiapp.ui.Act(if (onUse != null) "Abbrechen" else "Schließen") { onDismiss() })
        },
    )
}

/** Features 19A: a scanned Google Authenticator export waiting for „Übernehmen“ (only in memory, never saved). */
private val pendingExport = mutableStateOf<com.multiapp.data.OtpImport.Batch?>(null)

/** Preview of a Google Authenticator export: all accounts with a tick each, „Übernehmen“ adds the ticked ones. */
@Composable
fun MigrationImportDialog() {
    val ctx = LocalContext.current
    val b = pendingExport.value ?: return
    val accs = b.accounts
    val known = remember(b) { accs.filter { a -> SafeSecrets.codes.any { it.secret.uppercase().filter { ch -> ch != ' ' && ch != '=' } == a.secret } }.toSet() }
    var picked by remember(b) { mutableStateOf(accs.filter { it !in known }.toSet()) }
    AlertDialog(
        onDismissRequest = { pendingExport.value = null },
        title = { Text("Aus Google Authenticator") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text((if (b.size > 1) "QR-Code ${b.index + 1} von ${b.size}. " else "") +
                    "${accs.size} ${if (accs.size == 1) "Konto" else "Konten"} gefunden. Ausgewählte kommen verschlüsselt in den Tresor.",
                    style = MaterialTheme.typography.bodyMedium)
                accs.forEach { a ->
                    val dup = a in known
                    Row(Modifier.fillMaxWidth().clip(rs(10)).clickable(enabled = !dup) { picked = if (a in picked) picked - a else picked + a },
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(a in picked, { v -> picked = if (v) picked + a else picked - a }, enabled = !dup)
                        Column(Modifier.weight(1f)) {
                            Text(a.issuer, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(listOfNotNull(a.account.ifBlank { null }, if (a.hotp) "Zähler-Code" else null, if (a.digits != 6) "${a.digits} Ziffern" else null,
                                if (dup) "schon im Tresor" else null).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (b.size > 1) Text("Danach die übrigen QR-Codes aus Google Authenticator nacheinander scannen.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = picked.isNotEmpty(), onClick = {
                if (!com.multiapp.data.Safe.open) toast(ctx, "Der Tresor ist zu, bitte noch einmal")
                else {
                    val n = SafeSecrets.importAccounts(ctx, accs.filter { it in picked })
                    toast(ctx, if (n == 1) "1 Konto aus Google Authenticator übernommen" else "$n Konten aus Google Authenticator übernommen")
                }
                pendingExport.value = null
            }) { Text("Übernehmen") }
        },
        dismissButton = { TextButton(onClick = { pendingExport.value = null }) { Text("Abbrechen") } },
    )
}

/** Starts the app's own QR scanner; an otpauth code (TOTP, HOTP or a Google Authenticator export) goes straight (and only) into the Tresor. */
fun scanCodeIntoSafe(ctx: android.content.Context) {
    com.multiapp.data.QrScanner.result = null
    com.multiapp.data.QrScanner.consumer = consumer@{ raw ->
        if (com.multiapp.data.OtpImport.isMigration(raw)) {
            val b = com.multiapp.data.OtpImport.parseMigration(raw)
            when {
                b == null || b.accounts.isEmpty() -> toast(ctx, "Dieser Export-Code lässt sich nicht lesen")
                !com.multiapp.data.Safe.open -> toast(ctx, "Der Tresor ist zu, bitte noch einmal")
                else -> pendingExport.value = b
            }
            return@consumer
        }
        val c = SafeSecrets.parseOtpAuth(raw)
        if (c == null) toast(ctx, "Das ist kein Code für die Zwei-Faktor-Anmeldung")
        else if (!com.multiapp.data.Safe.open) toast(ctx, "Der Tresor ist zu, bitte noch einmal")
        else if (SafeSecrets.codes.any { it.secret == c.secret }) toast(ctx, "Diesen Code gibt es schon")
        else { SafeSecrets.putCode(ctx, c); toast(ctx, "Code für ${c.issuer} im Tresor") }
    }
    com.multiapp.data.QrScanner.scanning = true
}

/** Tresor › ⋮ › „Autofill und Passkeys“ (features 21C, long-run 12C): off until switched on. */
@Composable
fun SafeAutofillDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(com.multiapp.SafeAutofill.isOn(ctx)) }
    var pk by remember { mutableStateOf(com.multiapp.SafePasskeys.isOn(ctx)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Autofill und Passkeys") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Beim Anmelden in anderen Apps und im Browser schlägt die Tastatur „Multi-App Tresor“ vor. Erst nach Fingerabdruck oder Tresor-Passwort werden Benutzer und Passwort eingesetzt. Nichts geht ins Internet.",
                    style = MaterialTheme.typography.bodyMedium)
                PrefSwitch("Autofill einschalten", if (on) "Android fragt einmal, ob Multi-App der Autofill-Dienst sein soll" else "Aus", on) { v ->
                    com.multiapp.SafeAutofill.set(ctx, v); on = com.multiapp.SafeAutofill.isOn(ctx)
                }
                if (on && !com.multiapp.SafeAutofill.isChosen(ctx)) TextButton(onClick = { com.multiapp.SafeAutofill.openSystemChoice(ctx) }) { Text("Bei Android auswählen …") }
                Text("Ein Passkey ersetzt das Passwort: Webseiten und Apps fragen „Mit Passkey anmelden“, du bestätigst mit Fingerabdruck oder Tresor-Passwort. Der Schlüssel liegt verschlüsselt im Tresor und kommt mit jeder Sicherung mit.",
                    style = MaterialTheme.typography.bodyMedium)
                if (com.multiapp.SafePasskeys.possible) {
                    PrefSwitch("Passkeys einschalten", if (pk) "Android fragt einmal, ob Multi-App Passkeys anbieten darf" else "Aus", pk) { v ->
                        com.multiapp.SafePasskeys.set(ctx, v); pk = com.multiapp.SafePasskeys.isOn(ctx)
                    }
                    if (pk && !com.multiapp.SafePasskeys.isChosen(ctx)) TextButton(onClick = { com.multiapp.SafePasskeys.openSystemChoice(ctx) }) { Text("Bei Android erlauben …") }
                } else Text("Passkeys brauchen Android 14 oder neuer.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } },
    )
}
