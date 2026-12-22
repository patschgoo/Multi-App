package com.multiapp

import android.app.PendingIntent
import android.app.assist.AssistStructure
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveRequest
import android.text.InputType
import android.view.View
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.multiapp.data.Safe
import com.multiapp.data.SafeSecrets
import com.multiapp.ui.MultiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Autofill from the Tresor (features 21C). Off until switched on in Tresor › ⋮ › „Autofill in anderen Apps“: the
 * service is a disabled component until then. It never reads the Tresor by itself: it only offers
 * „Multi-App Tresor“ above the keyboard; tapping it asks for the fingerprint (or the Tresor password) and only then the
 * matching Zugangsdaten are filled in.
 */
object SafeAutofill {
    fun component(ctx: Context) = ComponentName(ctx, SafeAutofillService::class.java)

    fun isOn(ctx: Context): Boolean =
        ctx.packageManager.getComponentEnabledSetting(component(ctx)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    /** Whether Android uses Multi-App as its Autofill service right now. */
    fun isChosen(ctx: Context): Boolean = runCatching { ctx.getSystemService(AutofillManager::class.java)?.hasEnabledAutofillServices() == true }.getOrDefault(false)

    fun set(ctx: Context, on: Boolean) {
        ctx.packageManager.setComponentEnabledSetting(component(ctx),
            if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        if (on) openSystemChoice(ctx)
        else if (isChosen(ctx)) runCatching { ctx.getSystemService(AutofillManager::class.java)?.disableAutofillServices() }
    }

    /** Android's own page „Autofill-Dienst“ with Multi-App to pick. */
    fun openSystemChoice(ctx: Context) {
        runCatching {
            ctx.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE)
                .setData(android.net.Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    /** The fields of a login form. */
    data class Form(val user: AutofillId?, val pass: AutofillId?, val pkg: String, val domain: String?)

    private val USER_WORDS = listOf("user", "login", "email", "e-mail", "mail", "benutzer", "konto", "account", "nutzer", "kennung", "username")
    private val PASS_WORDS = listOf("pass", "pwd", "kennwort", "passwort", "pin")

    fun parse(s: AssistStructure): Form {
        var user: AutofillId? = null
        var pass: AutofillId? = null
        var domain: String? = null
        var lastText: AutofillId? = null
        fun walk(n: AssistStructure.ViewNode) {
            if (domain == null) n.webDomain?.takeIf { it.isNotBlank() }?.let { domain = it }
            val id = n.autofillId
            if (id != null && n.autofillType == View.AUTOFILL_TYPE_TEXT) {
                val hints = n.autofillHints?.map { it.lowercase() }.orEmpty()
                val words = listOfNotNull(n.idEntry, n.hint, n.text?.toString(), n.contentDescription?.toString()).joinToString(" ").lowercase()
                val html = n.htmlInfo?.attributes?.joinToString(" ") { "${it.first}=${it.second}" }?.lowercase().orEmpty()
                val cls = n.inputType and InputType.TYPE_MASK_CLASS
                val variation = n.inputType and InputType.TYPE_MASK_VARIATION
                val isPw = hints.any { "password" in it } || (cls == InputType.TYPE_CLASS_TEXT && (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)) ||
                    "type=password" in html || PASS_WORDS.any { it in words }
                val isUser = !isPw && (hints.any { "username" in it || "email" in it } || variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS || USER_WORDS.any { it in words } || "type=email" in html)
                when {
                    isPw && pass == null -> { pass = id; if (user == null) user = lastText }
                    isUser && user == null -> user = id
                }
                if (!isPw) lastText = id
            }
            for (i in 0 until n.childCount) walk(n.getChildAt(i))
        }
        for (i in 0 until s.windowNodeCount) walk(s.getWindowNodeAt(i).rootViewNode)
        return Form(user, pass, s.activityComponent?.packageName.orEmpty(), domain)
    }

    fun presentation(ctx: Context, text: String): RemoteViews =
        RemoteViews(ctx.packageName, android.R.layout.simple_list_item_1).apply { setTextViewText(android.R.id.text1, text) }

    /** The answer for one chosen login (re-check 6A: the person picks it after unlocking; nothing else is handed over). */
    @Suppress("DEPRECATION")
    fun response(ctx: Context, f: Form, l: SafeSecrets.Login): FillResponse {
        val ds = Dataset.Builder(presentation(ctx, l.site.ifBlank { l.user } + if (l.user.isNotBlank()) " · " + l.user else ""))
        f.user?.let { ds.setValue(it, AutofillValue.forText(l.user)) }
        f.pass?.let { ds.setValue(it, AutofillValue.forText(l.pw)) }
        return FillResponse.Builder().addDataset(ds.build()).build()
    }

    /** What is being filled, in words: „Webseite bank.de (in Chrome)“ or „App Sparkasse“. */
    fun targetName(ctx: Context, f: Form): String {
        val app = runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(f.pkg, 0)).toString() }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: f.pkg
        return if (!f.domain.isNullOrBlank()) "Webseite ${f.domain} (in $app)" else "App $app"
    }
}

class SafeAutofillService : AutofillService() {
    override fun onFillRequest(request: FillRequest, cancellationSignal: CancellationSignal, callback: FillCallback) {
        val r = runCatching {
            val s = request.fillContexts.lastOrNull()?.structure ?: return@runCatching null
            val f = SafeAutofill.parse(s)
            // only forms with a password field, never inside Multi-App itself, and only when a Tresor exists
            if (f.pass == null || f.pkg == packageName || !Safe.exists(this)) return@runCatching null
            val ids = listOfNotNull(f.user, f.pass).toTypedArray()
            val i = Intent(this, SafeAutofillActivity::class.java)
                .putExtra("pkg", f.pkg).putExtra("domain", f.domain).putExtra("user", f.user).putExtra("pass", f.pass)
            // the system adds the form to this intent, so it must stay changeable
            val flags = PendingIntent.FLAG_CANCEL_CURRENT or (if (android.os.Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pi = PendingIntent.getActivity(this, (f.pkg + f.domain).hashCode(), i, flags)
            FillResponse.Builder().setAuthentication(ids, pi.intentSender, SafeAutofill.presentation(this, "Multi-App Tresor · entsperren")).build()
        }.getOrNull()
        callback.onSuccess(r)
    }

    // saving new logins from other apps is not offered (kept simple: add them in the Tresor)
    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) { callback.onSuccess() }
}

/**
 * A small window over another app that asks for the fingerprint or the Tresor password every time, also when the Tresor
 * is open (re-check 6A), and closes the Tresor again if it was opened only for this. Used by Autofill and by passkeys.
 */
abstract class SafeConfirmActivity : FragmentActivity() {
    override fun attachBaseContext(base: android.content.Context) { super.attachBaseContext(base); com.multiapp.data.Tr.dress(this) }

    private var wasOpen = false
    /** 0 = unlock, others = the next steps of the window */
    protected var phase by mutableStateOf(0)

    /** What is confirmed, in one sentence. */
    protected abstract val why: String
    protected abstract val bioTitle: String
    /** The Tresor is open and confirmed, its lists are filled. */
    protected abstract fun confirmed()
    protected abstract fun cancelled()
    @androidx.compose.runtime.Composable protected abstract fun NextStep()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // the process may have been started just for this
        runCatching { com.multiapp.data.Store.load(this) }
        wasOpen = Safe.open
        // never shown in screenshots or the recent apps (passwords on screen)
        window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE, android.view.WindowManager.LayoutParams.FLAG_SECURE)
        setContent { MultiTheme { if (phase == 0) UnlockDialog() else NextStep() } }
    }

    @androidx.compose.runtime.Composable
    private fun UnlockDialog() {
        var pw by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        val bio = Safe.bioEnabled(this) && BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
        androidx.compose.runtime.LaunchedEffect(Unit) { if (bio) askBio { err = it } }
        AlertDialog(
            onDismissRequest = { cancelled() },
            title = { Text("Multi-App Tresor") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(why)
                    OutlinedTextField(pw, { pw = it; err = null }, label = { Text("Tresor-Passwort") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), isError = err != null, modifier = Modifier.fillMaxWidth())
                    err?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(enabled = pw.isNotEmpty() && !busy, onClick = {
                    busy = true
                    lifecycleScope.launch {
                        val ok = withContext(Dispatchers.IO) { runCatching { Safe.unlock(this@SafeConfirmActivity, pw) }.getOrDefault(false) }
                        busy = false
                        if (ok) unlocked() else err = "Falsches Passwort"
                    }
                }) { Text("Bestätigen") }
            },
            dismissButton = {
                Row {
                    if (bio) TextButton(onClick = { askBio { err = it } }) { Text("Fingerabdruck") }
                    TextButton(onClick = { cancelled() }) { Text("Abbrechen") }
                }
            },
        )
    }

    private fun askBio(onErr: (String) -> Unit) {
        val c = Safe.bioCipher(this, forOpen = true) ?: run { onErr("Fingerabdruck geht nicht mehr, bitte das Passwort eingeben"); return }
        val p = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                val ok = result.cryptoObject?.cipher ?: return
                lifecycleScope.launch {
                    val r = withContext(Dispatchers.IO) { Safe.unlockBio(this@SafeConfirmActivity, ok) }
                    if (r) unlocked() else onErr("Hat nicht geklappt, bitte das Passwort eingeben")
                }
            }
        })
        p.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(bioTitle).setSubtitle("Multi-App Tresor")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).setNegativeButtonText("Passwort eingeben").build(),
            BiometricPrompt.CryptoObject(c))
    }

    private fun unlocked() {
        lifecycleScope.launch {
            // the lists are filled on the main thread right after opening
            var tries = 0
            while (!SafeSecrets.loaded && tries < 100) { kotlinx.coroutines.delay(50); tries++ }
            confirmed()
        }
    }

    protected fun leave(result: Int, data: Intent? = null) {
        closeIfOpenedHere()
        setResult(result, data)
        finish()
    }

    /** Home or another app instead of choosing: the Tresor doesn't stay open behind it. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && !isFinishing && !wasOpen && Safe.open) cancelled()
    }

    /** opened only for this: close the Tresor again right away */
    private fun closeIfOpenedHere() { if (!wasOpen && Safe.open) Safe.close(this) }
}

/**
 * Shows the Zugangsdaten that fit this site or app exactly, after [SafeConfirmActivity] asked. „Andere Zugangsdaten …“
 * shows all others with the target named, so nothing goes to a strange app by mistake.
 */
class SafeAutofillActivity : SafeConfirmActivity() {
    private val form: SafeAutofill.Form
        @Suppress("DEPRECATION")
        get() = SafeAutofill.Form(intent.getParcelableExtra("user"), intent.getParcelableExtra("pass"), intent.getStringExtra("pkg").orEmpty(), intent.getStringExtra("domain"))

    override val why get() = "Zum Ausfüllen für ${SafeAutofill.targetName(this, form)} den Tresor bestätigen."
    override val bioTitle = "Zugangsdaten einsetzen"

    // 1 = fitting ones, 2 = all others
    @androidx.compose.runtime.Composable
    override fun NextStep() = PickDialog(all = phase == 2)

    override fun confirmed() {
        if (SafeSecrets.logins.isEmpty()) {
            com.multiapp.ui.toast(this, "Keine Zugangsdaten im Tresor")
            cancelled()
        } else phase = if (SafeSecrets.matching(form.pkg, form.domain).isEmpty()) 2 else 1
    }

    override fun cancelled() = leave(RESULT_CANCELED)

    private fun choose(l: SafeSecrets.Login) =
        leave(RESULT_OK, Intent().putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, SafeAutofill.response(this, form, l)))

    @androidx.compose.runtime.Composable
    private fun PickDialog(all: Boolean) {
        val f = form
        val fit = remember(SafeSecrets.logins.size) { SafeSecrets.matching(f.pkg, f.domain) }
        val list = if (all) SafeSecrets.logins.filter { it !in fit }.sortedBy { it.site.lowercase() } else fit
        AlertDialog(
            onDismissRequest = { cancelled() },
            title = { Text(if (all) "Andere Zugangsdaten" else "Zugangsdaten einsetzen") },
            text = {
                Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Für: " + SafeAutofill.targetName(this@SafeAutofillActivity, f), style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                    if (all) Text("Diese Einträge gehören zu einer anderen Seite oder App. Nur einsetzen, wenn du sicher bist, dass sie hierher gehören.",
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(vertical = 4.dp))
                    if (list.isEmpty()) Text(if (all) "Keine weiteren Zugangsdaten im Tresor." else "Keine passenden Zugangsdaten.",
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
                    list.forEach { l ->
                        TextButton(onClick = { choose(l) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(l.site.ifBlank { "Ohne Namen" })
                                Text(listOf(l.user, SafeSecrets.hostOf(l.url).orEmpty()).filter { it.isNotBlank() }.joinToString(" · "),
                                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (!all && SafeSecrets.logins.size > fit.size) TextButton(onClick = { phase = 2 }) { Text("Andere Zugangsdaten …") }
                }
            },
            confirmButton = {},
            dismissButton = {
                Row {
                    if (all && fit.isNotEmpty()) TextButton(onClick = { phase = 1 }) { Text("Zurück") }
                    TextButton(onClick = { cancelled() }) { Text("Abbrechen") }
                }
            },
        )
    }
}
