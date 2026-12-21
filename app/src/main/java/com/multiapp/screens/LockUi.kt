package com.multiapp.screens

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.multiapp.data.AppLock
import com.multiapp.data.LockHash
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Full-screen lock shown instead of the app (or instead of Notizen). */
@Composable
fun LockScreen(title: String = "Multi-App ist gesperrt") {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pw by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    // Fingerprint chosen, but the phone has none left: use the password instead when there is one
    var usePw by remember { mutableStateOf(false) }
    val bio = AppLock.method == AppLock.Method.BIOMETRIC && !usePw
    fun noDeviceLock() { if (AppLock.hasPassword()) usePw = true else AppLock.switchOffNoDeviceLock(ctx) }
    fun promptNow() {
        if (!AppLock.biometricAvailable(ctx)) { noDeviceLock(); return }
        (ctx as? FragmentActivity)?.let { AppLock.prompt(it, onError = { if (!AppLock.biometricAvailable(ctx)) noDeviceLock() }) {} }
    }
    LaunchedEffect(Unit) { if (bio) promptNow() }
    // Seconds left after too many wrong passwords (counts down on its own)
    var waitS by remember { mutableStateOf(0L) }
    LaunchedEffect(AppLock.waitUntil) {
        while (true) {
            waitS = (AppLock.waitLeft() + 999) / 1000
            if (waitS <= 0) break
            kotlinx.coroutines.delay(1000)
        }
    }
    fun tryPw() {
        if (busy || waitS > 0 || pw.isEmpty()) return
        busy = true
        scope.launch {
            if (AppLock.check(pw)) AppLock.locked = false else { wrong = true; pw = "" }
            busy = false
        }
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background.copy(alpha = 1f)) {
        Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(Icons.Rounded.Lock, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(16.dp))
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(24.dp))
            if (bio) {
                Button(onClick = { promptNow() }) {
                    Icon(Icons.Rounded.Fingerprint, null); Spacer(Modifier.size(8.dp)); Text("Entsperren")
                }
            } else {
                OutlinedTextField(pw, { pw = it; wrong = false }, Modifier.widthIn(max = 320.dp).fillMaxWidth(), label = { Text("Passwort") },
                    singleLine = true, isError = wrong, enabled = waitS <= 0,
                    supportingText = {
                        when {
                            waitS > 0 -> Text("Zu viele Fehlversuche. Bitte noch $waitS s warten.")
                            wrong -> Text("Falsches Passwort")
                        }
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { tryPw() }))
                Button(onClick = { tryPw() }, Modifier.padding(top = 8.dp), enabled = !busy && waitS <= 0) { Text("Entsperren") }
                TextButton(onClick = { (ctx as? FragmentActivity)?.let { AppLock.recover(it) } }, Modifier.padding(top = 4.dp)) {
                    Text("Passwort vergessen?")
                }
            }
        }
    }
}

/** Choose what to protect and how. Used for the first-start question and in Einstellungen. */
@Composable
fun LockSetupDialog(firstStart: Boolean, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val bioOk = remember { AppLock.biometricAvailable(ctx) }
    var scope by remember { mutableStateOf(if (AppLock.scope == AppLock.Scope.OFF) AppLock.Scope.APP else AppLock.scope) }
    var method by remember { mutableStateOf(if (bioOk) AppLock.method else AppLock.Method.PASSWORD) }
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val co = rememberCoroutineScope()
    val needPw = method == AppLock.Method.PASSWORD && (pw.isNotEmpty() || !AppLock.hasPassword())
    val ok = !needPw || (pw.length >= 4 && pw == pw2)
    AlertDialog(
        onDismissRequest = { if (firstStart) AppLock.setAsked(ctx); onDismiss() },
        icon = { Icon(Icons.Rounded.Lock, null) },
        title = { Text(if (firstStart) "App mit Sperre schützen?" else "Sperre einrichten") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (firstStart) Text("Du kannst das jederzeit in den Einstellungen ändern.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
                Text("Was schützen", style = MaterialTheme.typography.titleSmall)
                listOf(AppLock.Scope.APP, AppLock.Scope.NOTES).forEach { s ->
                    Row(Modifier.fillMaxWidth().selectable(scope == s) { scope = s }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(scope == s, { scope = s }); Text(s.label)
                    }
                }
                Text("Womit", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                AppLock.Method.entries.forEach { m ->
                    val enabled = m != AppLock.Method.BIOMETRIC || bioOk
                    Row(Modifier.fillMaxWidth().selectable(method == m, enabled) { method = m }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(method == m, { method = m }, enabled = enabled)
                        Text(if (m == AppLock.Method.BIOMETRIC && !bioOk) "Fingerabdruck (auf diesem Gerät nicht eingerichtet)" else m.label,
                            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
                    }
                }
                if (method == AppLock.Method.PASSWORD) {
                    OutlinedTextField(pw, { pw = it }, Modifier.fillMaxWidth(), label = { Text(if (AppLock.hasPassword()) "Neues Passwort (leer = behalten)" else "Passwort (mind. 4 Zeichen)") },
                        singleLine = true, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    OutlinedTextField(pw2, { pw2 = it }, Modifier.fillMaxWidth(), label = { Text("Passwort wiederholen") },
                        singleLine = true, visualTransformation = PasswordVisualTransformation(), isError = pw2.isNotEmpty() && pw != pw2,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ok && !saving, onClick = {
                saving = true
                val newPw = pw.takeIf { method == AppLock.Method.PASSWORD && it.isNotEmpty() }
                co.launch {
                    val h = newPw?.let { withContext(Dispatchers.Default) { LockHash.make(it) } }
                    AppLock.configureHashed(ctx, scope, method, h)
                    onDismiss()
                }
            }) { Text("Einrichten") }
        },
        dismissButton = {
            TextButton(onClick = { if (firstStart) AppLock.setAsked(ctx); onDismiss() }) { Text(if (firstStart) "Nicht jetzt" else "Abbrechen") }
        },
    )
}

/** Einstellungen › Sperre */
@Composable
fun LockSection() {
    val ctx = LocalContext.current
    var setup by remember { mutableStateOf(false) }
    var verifyFor by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pw by remember { mutableStateOf("") }
    val co = rememberCoroutineScope()
    val on = AppLock.scope != AppLock.Scope.OFF
    /** Changing an active lock needs the fingerprint or password first. */
    fun guarded(action: () -> Unit) {
        when {
            !on -> action()
            AppLock.method == AppLock.Method.BIOMETRIC -> (ctx as? FragmentActivity)?.let { AppLock.prompt(it, onOk = action) } ?: action()
            else -> { pw = ""; verifyFor = action }
        }
    }
    Text(if (on) "An: ${AppLock.scope.label} mit ${AppLock.method.label}. Nach 30 Sekunden im Hintergrund wird wieder gesperrt." else "Aus. Schütze die ganze App oder nur die Notizen mit Fingerabdruck oder Passwort.",
        style = MaterialTheme.typography.bodyMedium)
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { guarded { setup = true } }) { Text(if (on) "Ändern" else "Einrichten") }
        if (on) OutlinedButton(onClick = { guarded { AppLock.configure(ctx, AppLock.Scope.OFF, AppLock.method, null) } }) { Text("Ausschalten") }
    }
    if (setup) LockSetupDialog(false) { setup = false }
    verifyFor?.let { action ->
        // wrong password and the wait: red under the field, no Android toast (bugs 16A)
        var wrong by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var waitS by remember { mutableStateOf(0L) }
        LaunchedEffect(AppLock.waitUntil) {
            while (true) {
                waitS = (AppLock.waitLeft() + 999) / 1000
                if (waitS <= 0) break
                kotlinx.coroutines.delay(1000)
            }
        }
        fun tryPw() {
            if (busy || waitS > 0 || pw.isEmpty()) return
            busy = true
            co.launch {
                if (AppLock.check(pw)) { verifyFor = null; action() } else { wrong = true; pw = "" }
                busy = false
            }
        }
        AlertDialog(
            onDismissRequest = { verifyFor = null },
            title = { Text("Passwort eingeben") },
            text = {
                OutlinedTextField(pw, { pw = it; wrong = false }, singleLine = true, label = { Text("Aktuelles Passwort") },
                    isError = wrong || waitS > 0, enabled = waitS <= 0,
                    supportingText = {
                        val tries = AppLock.triesBeforeWait()
                        when {
                            waitS > 0 -> Text("Zu viele Fehlversuche. Bitte noch $waitS s warten.")
                            wrong && tries in 1..3 -> Text("Falsches Passwort. Noch ${if (tries == 1) "1 Versuch" else "$tries Versuche"}, dann ${(com.multiapp.data.LockHash.delayAfter(5) / 1000)} Sek. warten.")
                            wrong -> Text("Falsches Passwort")
                        }
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { tryPw() }))
            },
            confirmButton = {
                TextButton(onClick = { tryPw() }, enabled = !busy && waitS <= 0) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { verifyFor = null }) { Text("Abbrechen") } },
        )
    }
}
