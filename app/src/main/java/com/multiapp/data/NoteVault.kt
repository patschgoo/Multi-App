package com.multiapp.data

import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** AES-256-GCM with a key derived from a password (PBKDF2, random salt per encryption). */
object Crypto {
    private const val ITER = 120_000

    /** PBKDF2 key for [pw] and [salt]. Slow on purpose (hundreds of ms on a phone): not on the main thread. */
    fun key(pw: String, salt: ByteArray): SecretKeySpec {
        val f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(f.generateSecret(PBEKeySpec(pw.toCharArray(), salt, ITER, 256)).encoded, "AES")
    }

    fun newSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    /** salt(16) | iv(12) | ciphertext+tag */
    fun encrypt(pw: String, plain: ByteArray): ByteArray {
        val salt = newSalt()
        return encryptWith(key(pw, salt), salt, plain)
    }

    /** Same format as [encrypt] with a key derived before for [salt]; a fresh iv every time. Fast. */
    fun encryptWith(key: SecretKeySpec, salt: ByteArray, plain: ByteArray): ByteArray {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        return salt + iv + c.doFinal(plain)
    }

    /** null if the password is wrong or the data is damaged */
    fun decrypt(pw: String, data: ByteArray): ByteArray? =
        if (data.size < 28) null else runCatching { decryptWith(key(pw, data.copyOfRange(0, 16)), data) }.getOrNull()

    /** With a key derived before; null if it does not fit (other salt, wrong password, damaged data). */
    fun decryptWith(key: SecretKeySpec, data: ByteArray): ByteArray? = runCatching {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, data, 16, 12))
        c.doFinal(data, 28, data.size - 28)
    }.getOrNull()
}

/**
 * Locked notes keep their title visible; text and checklist are stored encrypted in [Note.cipher].
 * After a note was unlocked, only the derived key is kept in memory for this session (not the password),
 * so saving it again is fast. Unlocking derives the key and is slow: call [unlock] and [remember] off the main thread.
 */
object NoteVault {
    const val MARK = "aes"
    private class Key(val salt: ByteArray, val key: SecretKeySpec)
    private val keys = ConcurrentHashMap<Long, Key>()
    /** Changes when all keys were forgotten (app lock locked again), so open screens notice. */
    var epoch by mutableIntStateOf(0)
        private set

    /** Checks the password and keeps the key for this session. Slow: call off the main thread. */
    fun unlock(n: Note, pw: String): Boolean {
        val c = n.cipher
        if (c != null) {
            val raw = runCatching { Base64.decode(c, Base64.NO_WRAP) }.getOrNull() ?: return false
            if (raw.size < 28) return false
            val salt = raw.copyOfRange(0, 16)
            val k = Crypto.key(pw, salt)
            if (Crypto.decryptWith(k, raw) == null) return false
            keys[n.id] = Key(salt, k)
            return true
        }
        // older locked notes: only a password hash, text not encrypted yet (see [encryptOld])
        if (Store.hash(pw) != n.passHash) return false
        remember(n.id, pw)
        return true
    }

    /** A new password for the note. Slow: call off the main thread. */
    fun remember(id: Long, pw: String) {
        val salt = Crypto.newSalt()
        keys[id] = Key(salt, Crypto.key(pw, salt))
    }

    fun forget(id: Long) { keys.remove(id) }

    /** Forgets every unlocked note (when the app lock locks again). */
    fun forgetAll() {
        if (keys.isEmpty()) return
        keys.clear()
        epoch++
    }

    fun isOpen(id: Long) = keys.containsKey(id)

    /** The note with its text decrypted (when unlocked in this session). */
    fun plain(n: Note): Note {
        val c = n.cipher ?: return n
        val k = keys[n.id] ?: return n
        val o = decryptFields(c, k) ?: return n
        val items = mutableListOf<Step>()
        o.optJSONArray("i")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { items.add(Step(it.getString("t"), it.optBoolean("d"))) } }
        return n.copy(body = o.optString("b"), items = items, cipher = c)
    }

    /** Before saving: encrypt text and checklist of a locked note. Unlocked notes pass unchanged. */
    fun seal(n: Note): Note {
        if (n.passHash == null) return n.copy(cipher = null)
        // Not unlocked (any more): never store the text in the clear; the encrypted text saved before stays.
        val k = keys[n.id] ?: return if (n.cipher != null) n.copy(body = "", items = emptyList()) else n
        val o = JSONObject().put("b", n.body).put("i", JSONArray(n.items.map { JSONObject().put("t", it.title).put("d", it.done) }))
        val enc = Base64.encodeToString(Crypto.encryptWith(k.key, k.salt, o.toString().toByteArray()), Base64.NO_WRAP)
        return n.copy(body = "", items = emptyList(), cipher = enc, passHash = MARK)
    }

    /** Encrypts an older locked note (only a password hash so far) right after it was unlocked. Main thread. */
    fun encryptOld(id: Long) {
        val i = Store.notes.indexOfFirst { it.id == id }
        if (i < 0) return
        val n = Store.notes[i]
        if (!n.locked || n.cipher != null || !isOpen(id)) return
        Store.notes[i] = seal(n)
        Store.save()
    }

    private fun decryptFields(cipher: String, k: Key): JSONObject? {
        val raw = runCatching { Base64.decode(cipher, Base64.NO_WRAP) }.getOrNull() ?: return null
        if (raw.size < 28 || !raw.copyOfRange(0, 16).contentEquals(k.salt)) return null
        return Crypto.decryptWith(k.key, raw)?.let { runCatching { JSONObject(String(it)) }.getOrNull() }
    }
}
