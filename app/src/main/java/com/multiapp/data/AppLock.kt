package com.multiapp.data

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** Optional lock for the whole app or only the notes; off until the person turns it on. */
object AppLock {
    enum class Scope(val key: String, val label: String) { OFF("off", "Aus"), APP("app", "Ganze App"), NOTES("notes", "Nur Notizen") }
    enum class Method(val key: String, val label: String) { BIOMETRIC("bio", "Fingerabdruck"), PASSWORD("pw", "Passwort") }

    private const val PREFS = "lock"
    /** Lock again after the app was in the background this long. */
    private const val GRACE_MS = 30_000L

    var scope by mutableStateOf(Scope.OFF)
    var method by mutableStateOf(Method.BIOMETRIC)
    /** True while the app (or the notes) must be unlocked first. */
    var locked by mutableStateOf(false)
    private var hash: String? = null
    private var backgroundAt = 0L
    /** Locked once per app start; rotating or a dark-mode switch recreates the screen but must not lock again. */
    private var loadedOnce = false

    fun load(ctx: Context) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        scope = Scope.entries.firstOrNull { it.key == p.getString("scope", "off") } ?: Scope.OFF
        method = Method.entries.firstOrNull { it.key == p.getString("method", "bio") } ?: Method.BIOMETRIC
        hash = p.getString("hash", null)
        if (!loadedOnce) { locked = scope != Scope.OFF; loadedOnce = true }
    }

    fun asked(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("asked", false)
    fun setAsked(ctx: Context) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("asked", true).apply() }

    fun biometricAvailable(ctx: Context) =
        BiometricManager.from(ctx).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS

    fun configure(ctx: Context, s: Scope, m: Method, password: String?) {
        scope = s; method = m
        if (password != null) hash = Store.hash(password)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("scope", s.key).putString("method", m.key).putString("hash", hash).putBoolean("asked", true).apply()
        locked = false
    }

    fun hasPassword() = hash != null
    fun check(pw: String) = hash != null && Store.hash(pw) == hash

    fun onBackground() { backgroundAt = System.currentTimeMillis() }
    fun onForeground() {
        if (scope != Scope.OFF && backgroundAt > 0 && System.currentTimeMillis() - backgroundAt > GRACE_MS) locked = true
    }

    /** Is [module] behind the lock right now? */
    fun blocks(notes: Boolean) = locked && (scope == Scope.APP || (scope == Scope.NOTES && notes))

    fun prompt(activity: FragmentActivity, onOk: () -> Unit) {
        val p = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { locked = false; onOk() }
        })
        p.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Multi-App entsperren")
                .setSubtitle("Fingerabdruck oder Displaysperre")
                .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
                .build(),
        )
    }
}
