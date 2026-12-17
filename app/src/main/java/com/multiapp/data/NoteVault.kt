package com.multiapp.data

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** AES-256-GCM with a key derived from a password (PBKDF2, random salt per encryption). */
object Crypto {
    private const val ITER = 120_000

    private fun key(pw: String, salt: ByteArray): SecretKeySpec {
        val f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(f.generateSecret(PBEKeySpec(pw.toCharArray(), salt, ITER, 256)).encoded, "AES")
    }

    /** salt(16) | iv(12) | ciphertext+tag */
    fun encrypt(pw: String, plain: ByteArray): ByteArray {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also { rnd.nextBytes(it) }
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(pw, salt), GCMParameterSpec(128, iv))
        return salt + iv + c.doFinal(plain)
    }

    /** null if the password is wrong or the data is damaged */
    fun decrypt(pw: String, data: ByteArray): ByteArray? = runCatching {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(pw, data.copyOfRange(0, 16)), GCMParameterSpec(128, data, 16, 12))
        c.doFinal(data, 28, data.size - 28)
    }.getOrNull()
}

/**
 * Locked notes keep their title visible; text and checklist are stored encrypted in [Note.cipher].
 * Passwords typed in this session are kept in memory only, so an open note can be saved again.
 */
object NoteVault {
    const val MARK = "aes"
    private val pws = mutableMapOf<Long, String>()

    /** Checks the password; for old notes (only a hash) it is remembered so the next save encrypts them. */
    fun unlock(n: Note, pw: String): Boolean {
        val ok = if (n.cipher != null) decryptFields(n, pw) != null else Store.hash(pw) == n.passHash
        if (ok) pws[n.id] = pw
        return ok
    }

    fun remember(id: Long, pw: String) { pws[id] = pw }
    fun forget(id: Long) { pws.remove(id) }
    fun forgetAll() = pws.clear()

    /** The note with its text decrypted (when unlocked in this session). */
    fun plain(n: Note): Note {
        val c = n.cipher ?: return n
        val pw = pws[n.id] ?: return n
        val o = decryptFields(n, pw) ?: return n
        val items = mutableListOf<Step>()
        o.optJSONArray("i")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { items.add(Step(it.getString("t"), it.optBoolean("d"))) } }
        return n.copy(body = o.optString("b"), items = items, cipher = c)
    }

    /** Before saving: encrypt text and checklist of a locked note. Unlocked notes pass unchanged. */
    fun seal(n: Note): Note {
        if (n.passHash == null) return n.copy(cipher = null)
        val pw = pws[n.id] ?: return n
        val o = JSONObject().put("b", n.body).put("i", JSONArray(n.items.map { JSONObject().put("t", it.title).put("d", it.done) }))
        val enc = Base64.encodeToString(Crypto.encrypt(pw, o.toString().toByteArray()), Base64.NO_WRAP)
        return n.copy(body = "", items = emptyList(), cipher = enc, passHash = MARK)
    }

    private fun decryptFields(n: Note, pw: String): JSONObject? {
        val raw = runCatching { Base64.decode(n.cipher, Base64.NO_WRAP) }.getOrNull() ?: return null
        return Crypto.decrypt(pw, raw)?.let { runCatching { JSONObject(String(it)) }.getOrNull() }
    }
}
