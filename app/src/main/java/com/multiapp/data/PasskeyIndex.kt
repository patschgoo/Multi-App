package com.multiapp.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/**
 * Lets the closed Tresor know whether it has a passkey for a site, so that „Multi-App Tresor“ is only offered where it
 * helps. Only scrambled marks are kept, made with a key that never leaves this phone's key store: they can't be read
 * back as site names.
 */
object PasskeyIndex {
    private const val ALIAS = "multiapp-passkey-index"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("passkey_index", Context.MODE_PRIVATE)

    private fun mac(): Mac {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val k = ks.getKey(ALIAS, null) as? SecretKey ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore")
            .apply { init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN).build()) }.generateKey()
        return Mac.getInstance("HmacSHA256").apply { init(k) }
    }

    private fun Mac.mark(s: String) = Passkeys.b64(doFinal(s.toByteArray()).copyOf(16))

    @Synchronized fun write(ctx: Context, keys: List<Passkeys.Passkey>) {
        runCatching {
            if (keys.isEmpty()) { prefs(ctx).edit().clear().apply(); return }
            val m = mac()
            prefs(ctx).edit().putStringSet("m", keys.flatMap { listOf(m.mark("r:" + it.rp), m.mark("c:" + it.cred)) }.toSet()).apply()
        }
    }

    /** Whether there is a passkey for [rp]; [only] = the ones the site accepts (empty = any). */
    fun has(ctx: Context, rp: String, only: Set<String>): Boolean = runCatching {
        val s = prefs(ctx).getStringSet("m", null).orEmpty()
        if (s.isEmpty()) return false
        val m = mac()
        m.mark("r:$rp") in s && (only.isEmpty() || only.any { m.mark("c:$it") in s })
    }.getOrDefault(false)
}
