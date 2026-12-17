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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
    /** Wrong passwords in a row; after 5 the lock screen makes the person wait ([waitUntil]). */
    private var fails = 0
    var waitUntil by mutableStateOf(0L)
        private set
    private var hash: String? = null
    private var backgroundAt = 0L
    private var app: Context? = null
    /** Locked once per app start; rotating or a dark-mode switch recreates the screen but must not lock again. */
    private var loadedOnce = false

    fun load(ctx: Context) {
        app = ctx.applicationContext
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        scope = Scope.entries.firstOrNull { it.key == p.getString("scope", "off") } ?: Scope.OFF
        method = Method.entries.firstOrNull { it.key == p.getString("method", "bio") } ?: Method.BIOMETRIC
        hash = p.getString("hash", null)
        fails = p.getInt("fails", 0)
        waitUntil = p.getLong("waitUntil", 0L)
        if (!loadedOnce) { locked = scope != Scope.OFF; loadedOnce = true }
    }

    /** The configured scope read straight from the settings, for widgets and notifications (no activity needed). */
    fun scopeIn(ctx: Context): Scope {
        val key = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("scope", "off")
        return Scope.entries.firstOrNull { it.key == key } ?: Scope.OFF
    }

    /** Widgets and notifications can't know whether the app is unlocked right now, so they hide content whenever the lock covers it. */
    fun hidesNotes(ctx: Context) = scopeIn(ctx) != Scope.OFF
    fun hidesAll(ctx: Context) = scopeIn(ctx) == Scope.APP

    fun asked(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("asked", false)
    fun setAsked(ctx: Context) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("asked", true).apply() }

    fun biometricAvailable(ctx: Context) =
        BiometricManager.from(ctx).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS

    fun configure(ctx: Context, s: Scope, m: Method, password: String?) =
        configureHashed(ctx, s, m, password?.let { LockHash.make(it) })

    /** Like [configure] with the password already turned into [LockHash.make] (slow, so callers do that off the main thread). */
    fun configureHashed(ctx: Context, s: Scope, m: Method, newHash: String?) {
        scope = s; method = m
        if (newHash != null) hash = newHash
        fails = 0; waitUntil = 0L
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("scope", s.key).putString("method", m.key).putString("hash", hash).putBoolean("asked", true)
            .putInt("fails", 0).putLong("waitUntil", 0L).apply()
        locked = false
        Widgets.requestUpdate(ctx)
    }

    fun hasPassword() = hash != null

    /** Milliseconds the person still has to wait before the next try (0 = may try now). */
    fun waitLeft() = (waitUntil - System.currentTimeMillis()).coerceAtLeast(0L)

    /**
     * Checks the password (PBKDF2, off the main thread). An old unsalted hash is replaced by the new format after
     * a correct entry. Wrong entries are counted; from the fifth on the person has to wait 30 s, doubling each time.
     */
    suspend fun check(pw: String): Boolean {
        if (waitLeft() > 0) return false
        val stored = hash
        val ok = withContext(Dispatchers.Default) { LockHash.verify(pw, stored) }
        val p = app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (ok) {
            if (LockHash.needsUpgrade(stored)) {
                val h = withContext(Dispatchers.Default) { LockHash.make(pw) }
                hash = h
                p?.edit()?.putString("hash", h)?.apply()
            }
            fails = 0; waitUntil = 0L
        } else {
            fails++
            val d = LockHash.delayAfter(fails)
            waitUntil = if (d > 0) System.currentTimeMillis() + d else 0L
        }
        p?.edit()?.putInt("fails", fails)?.putLong("waitUntil", waitUntil)?.apply()
        return ok
    }

    /** Is a screen lock (PIN, pattern, password) set up on the phone itself? */
    fun deviceSecure(ctx: Context) =
        ctx.getSystemService(android.app.KeyguardManager::class.java)?.isDeviceSecure == true

    /** The phone has no screen lock and no fingerprint any more: switch the Sperre off instead of locking the person out. */
    fun switchOffNoDeviceLock(ctx: Context) {
        configureHashed(ctx, Scope.OFF, method, null)
        android.widget.Toast.makeText(ctx, "Sperre ausgeschaltet: Auf dem Handy ist keine Displaysperre eingerichtet.", android.widget.Toast.LENGTH_LONG).show()
    }

    /**
     * "Passwort vergessen?": unlock with the phone's own screen lock (PIN, pattern, password or fingerprint).
     * Without any screen lock on the phone the Sperre is switched off with a message.
     */
    fun recover(activity: FragmentActivity) {
        if (!deviceSecure(activity) && !biometricAvailable(activity)) { switchOffNoDeviceLock(activity); return }
        val p = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                fails = 0; waitUntil = 0L
                app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putInt("fails", 0)?.putLong("waitUntil", 0L)?.apply()
                locked = false
                android.widget.Toast.makeText(activity, "Entsperrt. Ein neues Passwort legst du in Einstellungen › Sperre fest.", android.widget.Toast.LENGTH_LONG).show()
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (!deviceSecure(activity) && !biometricAvailable(activity)) switchOffNoDeviceLock(activity)
            }
        })
        p.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Mit Displaysperre entsperren")
                .setSubtitle("PIN, Muster oder Fingerabdruck des Handys")
                .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
                .build(),
        )
    }

    fun onBackground() { backgroundAt = System.currentTimeMillis() }
    fun onForeground() {
        if (scope != Scope.OFF && backgroundAt > 0 && System.currentTimeMillis() - backgroundAt > GRACE_MS) {
            locked = true
            // Unlocked notes need their password again after the lock.
            NoteVault.forgetAll()
        }
    }

    /** Is [module] behind the lock right now? */
    fun blocks(notes: Boolean) = locked && (scope == Scope.APP || (scope == Scope.NOTES && notes))

    fun prompt(activity: FragmentActivity, onError: ((Int) -> Unit)? = null, onOk: () -> Unit) {
        val p = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { locked = false; onOk() }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { onError?.invoke(errorCode) }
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
