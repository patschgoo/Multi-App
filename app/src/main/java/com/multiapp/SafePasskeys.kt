package com.multiapp

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.CancellationSignal
import android.os.OutcomeReceiver
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.GetCredentialResponse
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.CreateCredentialUnknownException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.NoCredentialException
import androidx.credentials.exceptions.domerrors.DomError
import androidx.credentials.exceptions.domerrors.InvalidStateError
import androidx.credentials.exceptions.domerrors.NotSupportedError
import androidx.credentials.exceptions.domerrors.SecurityError
import androidx.credentials.exceptions.publickeycredential.CreatePublicKeyCredentialDomException
import androidx.credentials.exceptions.publickeycredential.GetPublicKeyCredentialDomException
import androidx.credentials.provider.BeginCreateCredentialRequest
import androidx.credentials.provider.BeginCreateCredentialResponse
import androidx.credentials.provider.BeginCreatePublicKeyCredentialRequest
import androidx.credentials.provider.BeginGetCredentialRequest
import androidx.credentials.provider.BeginGetCredentialResponse
import androidx.credentials.provider.BeginGetPublicKeyCredentialOption
import androidx.credentials.provider.CallingAppInfo
import androidx.credentials.provider.CreateEntry
import androidx.credentials.provider.CredentialEntry
import androidx.credentials.provider.CredentialProviderService
import androidx.credentials.provider.PendingIntentHandler
import androidx.credentials.provider.ProviderClearCredentialStateRequest
import androidx.credentials.provider.PublicKeyCredentialEntry
import com.multiapp.data.PasskeyIndex
import com.multiapp.data.Passkeys
import com.multiapp.data.Safe
import com.multiapp.data.SafeSecrets
import java.util.concurrent.atomic.AtomicInteger

/**
 * Passkeys from the Tresor for other apps and websites (long-run 12C). Android 14 and newer; off until switched on in
 * Tresor › ⋮ › „Autofill und Passkeys“: the service is a disabled component until then.
 */
object SafePasskeys {
    /** Older Android has no place where another app can offer passkeys. */
    val possible get() = Build.VERSION.SDK_INT >= 34

    private fun component(ctx: Context) = ComponentName(ctx.packageName, "com.multiapp.SafePasskeyService")

    fun isOn(ctx: Context) = possible && ctx.packageManager.getComponentEnabledSetting(component(ctx)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    /** Whether Android really asks Multi-App for passkeys. */
    fun isChosen(ctx: Context): Boolean = possible && runCatching {
        ctx.getSystemService(android.credentials.CredentialManager::class.java)?.isEnabledCredentialProviderService(component(ctx)) == true
    }.getOrDefault(false)

    fun set(ctx: Context, on: Boolean) {
        ctx.packageManager.setComponentEnabledSetting(component(ctx),
            if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        if (on) openSystemChoice(ctx)
    }

    /** Android's page „Passwörter, Passkeys und Konten“. */
    fun openSystemChoice(ctx: Context) {
        if (!possible) return
        runCatching {
            ctx.startActivity(Intent(android.provider.Settings.ACTION_CREDENTIAL_PROVIDER)
                .setData(android.net.Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    private val code = AtomicInteger((System.currentTimeMillis() and 0xffffff).toInt())

    /** The window that asks and answers. Android adds the request to it, so it must stay changeable. */
    @RequiresApi(34)
    fun ask(ctx: Context, make: Boolean, key: Long = 0): PendingIntent =
        PendingIntent.getActivity(ctx, code.incrementAndGet(), Intent(ctx, SafePasskeyActivity::class.java).putExtra("make", make).putExtra("key", key),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Who asks. A website's name is only taken from browsers that are known and came the normal way. */
    @RequiresApi(34)
    fun caller(ctx: Context, info: CallingAppInfo): Passkeys.Caller {
        val si = info.signingInfo
        val now = si.apkContentsSigners.orEmpty().map { it.toByteArray() }
        val pkg = info.packageName
        if (!info.isOriginPopulated()) return Passkeys.Caller(Passkeys.appOrigin(now.firstOrNull() ?: throw Passkeys.Refused("SecurityError", "App ohne Signatur")), false, pkg)
        val pm = ctx.packageManager
        val system = runCatching { pm.getApplicationInfo(pkg, 0).flags and ApplicationInfo.FLAG_SYSTEM != 0 }.getOrDefault(false)
        val from = runCatching { pm.getInstallSourceInfo(pkg).initiatingPackageName }.getOrNull()
        if (!Passkeys.trusted(pkg, system, from)) throw Passkeys.Refused("SecurityError", "Diesen Browser kennt der Tresor nicht")
        val all = (now + si.signingCertificateHistory.orEmpty().map { it.toByteArray() }).distinctBy { it.toList() }
        val o = runCatching { info.getOrigin(Passkeys.allowlist(pkg, all)) }.getOrNull() ?: throw Passkeys.Refused("SecurityError", "Der Browser nennt keine Webseite")
        return Passkeys.Caller(o.trimEnd('/'), true, pkg)
    }

    /** „github.com (in Chrome)“ or „App GitHub (github.com)“ */
    fun where(ctx: Context, c: Passkeys.Caller, rp: String): String {
        val app = runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(c.pkg, 0)).toString() }.getOrNull()?.takeIf { it.isNotBlank() } ?: c.pkg
        return if (c.web) "$rp (in $app)" else "App $app ($rp)"
    }

    fun dom(kind: String): DomError = when (kind) {
        "InvalidStateError" -> InvalidStateError()
        "NotSupportedError" -> NotSupportedError()
        else -> SecurityError()
    }
}

@RequiresApi(34)
class SafePasskeyService : CredentialProviderService() {
    override fun onBeginCreateCredentialRequest(request: BeginCreateCredentialRequest, cancellationSignal: CancellationSignal,
                                                callback: OutcomeReceiver<BeginCreateCredentialResponse, CreateCredentialException>) {
        // passwords are not offered here, Autofill does those
        if (request !is BeginCreatePublicKeyCredentialRequest || !Safe.exists(this)) { callback.onResult(BeginCreateCredentialResponse()); return }
        callback.onResult(BeginCreateCredentialResponse(listOf(
            CreateEntry.Builder("Multi-App Tresor", SafePasskeys.ask(this, make = true)).setDescription("Verschlüsselt auf diesem Handy. Fingerabdruck oder Tresor-Passwort nötig.").build())))
    }

    override fun onBeginGetCredentialRequest(request: BeginGetCredentialRequest, cancellationSignal: CancellationSignal,
                                             callback: OutcomeReceiver<BeginGetCredentialResponse, GetCredentialException>) {
        val out = mutableListOf<CredentialEntry>()
        runCatching {
            if (Safe.exists(this)) request.beginGetCredentialOptions.filterIsInstance<BeginGetPublicKeyCredentialOption>().forEach { o ->
                // without a name the site itself is meant; only the browser knows it, and that is asked later
                val rp = Passkeys.askedRp(o.requestJson) ?: return@forEach
                if (Safe.open && SafeSecrets.loaded) Passkeys.fitting(SafeSecrets.keys.toList(), rp, o.requestJson).forEach { k ->
                    out += PublicKeyCredentialEntry.Builder(this, k.user.ifBlank { k.rpName }, SafePasskeys.ask(this, false, k.id), o).setDisplayName("Multi-App Tresor").build()
                }
                // closed: only that there is one, not for which account
                else if (PasskeyIndex.has(this, rp, Passkeys.allowed(o.requestJson)))
                    out += PublicKeyCredentialEntry.Builder(this, "Passkey für $rp", SafePasskeys.ask(this, false), o).setDisplayName("Multi-App Tresor").build()
            }
        }
        callback.onResult(BeginGetCredentialResponse(out))
    }

    override fun onClearCredentialStateRequest(request: ProviderClearCredentialStateRequest, cancellationSignal: CancellationSignal,
                                               callback: OutcomeReceiver<Void?, ClearCredentialException>) { callback.onResult(null) }
}

/** Asks for the fingerprint or the Tresor password, then makes a passkey or signs in with one. */
@RequiresApi(34)
class SafePasskeyActivity : SafeConfirmActivity() {
    private val make get() = intent.getBooleanExtra("make", false)
    private var fit: List<Passkeys.Passkey> = emptyList()

    private class Ask(val json: String, val hash: ByteArray?, val who: Passkeys.Caller, val rp: String)

    /** The request that Android put into this window, checked; a refusal is kept and answered after the unlock step. */
    private val ask: Result<Ask> by lazy {
        runCatching {
            if (make) {
                val r = PendingIntentHandler.retrieveProviderCreateCredentialRequest(intent) ?: error("leer")
                val q = r.callingRequest as CreatePublicKeyCredentialRequest
                val c = SafePasskeys.caller(this, r.callingAppInfo)
                Ask(q.requestJson, q.clientDataHash, c, Passkeys.rpOfCreate(q.requestJson, c))
            } else {
                val r = PendingIntentHandler.retrieveProviderGetCredentialRequest(intent) ?: error("leer")
                val q = r.credentialOptions.filterIsInstance<GetPublicKeyCredentialOption>().first()
                val c = SafePasskeys.caller(this, r.callingAppInfo)
                Ask(q.requestJson, q.clientDataHash, c, Passkeys.rpOfGet(q.requestJson, c))
            }
        }
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        ask.onFailure { fail(it) }
    }

    override val why: String get() {
        val a = ask.getOrNull() ?: return "Diese Anfrage geht nicht."
        val to = SafePasskeys.where(this, a.who, a.rp)
        return if (make) "Passkey für $to im Tresor speichern?" else "Mit Passkey anmelden: $to"
    }
    override val bioTitle get() = if (make) "Passkey speichern" else "Mit Passkey anmelden"

    override fun confirmed() {
        val a = ask.getOrNull() ?: return
        if (make) {
            runCatching {
                val m = Passkeys.create(a.json, a.who, a.hash, SafeSecrets.keys.toList())
                // the site gets it only once it is safely stored
                if (!SafeSecrets.addKey(this, m.key)) error("Nicht gespeichert")
                m
            }.onSuccess { m ->
                com.multiapp.ui.toast(this, "Passkey im Tresor gespeichert")
                leave(RESULT_OK, Intent().also { PendingIntentHandler.setCreateCredentialResponse(it, CreatePublicKeyCredentialResponse(m.response)) })
            }.onFailure { fail(it) }
            return
        }
        fit = Passkeys.fitting(SafeSecrets.keys.toList(), a.rp, a.json)
        val asked = intent.getLongExtra("key", 0)
        val one = fit.firstOrNull { it.id == asked } ?: fit.singleOrNull()
        when {
            one != null -> use(one)
            fit.isEmpty() -> {
                com.multiapp.ui.toast(this, "Kein passender Passkey im Tresor")
                leave(RESULT_OK, Intent().also { PendingIntentHandler.setGetCredentialException(it, NoCredentialException("Kein passender Passkey")) })
            }
            else -> phase = 1
        }
    }

    private fun use(k: Passkeys.Passkey) {
        val a = ask.getOrNull() ?: return
        runCatching { Passkeys.sign(a.json, a.who, a.hash, k) }
            .onSuccess { j -> leave(RESULT_OK, Intent().also { PendingIntentHandler.setGetCredentialResponse(it, GetCredentialResponse(PublicKeyCredential(j))) }) }
            .onFailure { fail(it) }
    }

    private fun fail(e: Throwable) {
        com.multiapp.ui.toast(this, (e as? Passkeys.Refused)?.message ?: "Mit dem Passkey hat es nicht geklappt")
        val i = Intent()
        if (make) PendingIntentHandler.setCreateCredentialException(i, if (e is Passkeys.Refused) CreatePublicKeyCredentialDomException(SafePasskeys.dom(e.kind), e.message)
            else CreateCredentialUnknownException("Fehler im Tresor"))
        else PendingIntentHandler.setGetCredentialException(i, if (e is Passkeys.Refused) GetPublicKeyCredentialDomException(SafePasskeys.dom(e.kind), e.message)
            else GetCredentialUnknownException("Fehler im Tresor"))
        leave(RESULT_OK, i)
    }

    override fun cancelled() {
        val i = Intent()
        if (make) PendingIntentHandler.setCreateCredentialException(i, CreateCredentialCancellationException("Abgebrochen"))
        else PendingIntentHandler.setGetCredentialException(i, GetCredentialCancellationException("Abgebrochen"))
        leave(RESULT_OK, i)
    }

    /** Several accounts at the same site. */
    @Composable
    override fun NextStep() = AlertDialog(
        onDismissRequest = { cancelled() },
        title = { Text("Mit Passkey anmelden") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(ask.getOrNull()?.let { SafePasskeys.where(this@SafePasskeyActivity, it.who, it.rp) }.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                fit.forEach { k -> TextButton(onClick = { use(k) }, modifier = Modifier.fillMaxWidth()) { Text(k.user.ifBlank { k.rpName }, Modifier.fillMaxWidth()) } }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { cancelled() }) { Text("Abbrechen") } },
    )
}
