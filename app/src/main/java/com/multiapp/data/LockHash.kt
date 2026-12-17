package com.multiapp.data

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Stored form of the lock password: "pbkdf2$<iterations>$<salt>$<hash>" (Base64), PBKDF2-HMAC-SHA256 with a
 * random salt. Older versions stored one unsalted SHA-256 in hex; [verify] still accepts it and [needsUpgrade]
 * tells the caller to store the new form after the next correct entry. Pure JVM, no Android.
 */
object LockHash {
    const val ITERATIONS = 60_000
    private const val PREFIX = "pbkdf2"

    fun make(pw: String, iterations: Int = ITERATIONS, salt: ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }): String {
        val b64 = Base64.getEncoder()
        return "$PREFIX\$$iterations\$${b64.encodeToString(salt)}\$${b64.encodeToString(derive(pw, salt, iterations))}"
    }

    fun verify(pw: String, stored: String?): Boolean {
        if (stored.isNullOrEmpty()) return false
        if (!stored.startsWith("$PREFIX\$")) return MessageDigest.isEqual(legacy(pw).toByteArray(), stored.toByteArray())
        val parts = stored.split('$')
        if (parts.size != 4) return false
        val iterations = parts[1].toIntOrNull()?.takeIf { it in 1..10_000_000 } ?: return false
        val dec = Base64.getDecoder()
        val salt = runCatching { dec.decode(parts[2]) }.getOrNull() ?: return false
        val want = runCatching { dec.decode(parts[3]) }.getOrNull() ?: return false
        val got = runCatching { derive(pw, salt, iterations) }.getOrNull() ?: return false
        return MessageDigest.isEqual(got, want)
    }

    /** True for the old unsalted format (or a weaker iteration count): store [make] after a correct entry. */
    fun needsUpgrade(stored: String?): Boolean {
        if (stored.isNullOrEmpty()) return false
        if (!stored.startsWith("$PREFIX\$")) return true
        return (stored.split('$').getOrNull(1)?.toIntOrNull() ?: 0) < ITERATIONS
    }

    /** The old format (same as Store.hash): SHA-256 of "multiapp:" + password, hex. */
    fun legacy(pw: String): String =
        MessageDigest.getInstance("SHA-256").digest(("multiapp:" + pw).toByteArray()).joinToString("") { "%02x".format(it) }

    /** Waiting time after [fails] wrong entries in a row: none for the first 5, then 30 s, doubling, at most 30 min. */
    fun delayAfter(fails: Int): Long {
        if (fails < 5) return 0L
        val steps = (fails - 5).coerceAtMost(6)
        return (30_000L shl steps).coerceAtMost(30 * 60_000L)
    }

    private fun derive(pw: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pw.toCharArray(), salt, iterations, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
    }
}
