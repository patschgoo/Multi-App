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
 * Locked notes store title, text and checklist encrypted in [Note.cipher]; their photos and voice memo are
 * encrypted on disk (see [sealFiles]).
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
        // older ciphers have no title inside: then the visible title stays
        return n.copy(title = if (o.has("t")) o.optString("t") else n.title, body = o.optString("b"), items = items, cipher = c)
    }

    /** Before saving: encrypt text and checklist of a locked note. Unlocked notes pass unchanged. */
    fun seal(n: Note): Note {
        if (n.passHash == null) return n.copy(cipher = null)
        // Not unlocked (any more): never store the text in the clear; the encrypted text saved before stays.
        val k = keys[n.id] ?: return if (n.cipher != null)
            n.copy(title = Store.notes.firstOrNull { it.id == n.id }?.title ?: "", body = "", items = emptyList()) else n
        sealFilesLater(n)
        val o = JSONObject().put("t", n.title).put("b", n.body).put("i", JSONArray(n.items.map { JSONObject().put("t", it.title).put("d", it.done) }))
        val enc = Base64.encodeToString(Crypto.encryptWith(k.key, k.salt, o.toString().toByteArray()), Base64.NO_WRAP)
        return n.copy(title = "", body = "", items = emptyList(), cipher = enc, passHash = MARK)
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

    // ---------- photos and voice memo of locked notes ----------

    /** Start of an encrypted note file, followed by salt | iv | ciphertext+tag (see [Crypto]). */
    private val FILE_MAGIC = "MAEN1".toByteArray()
    private val fileIo = java.util.concurrent.Executors.newSingleThreadExecutor()

    fun isSealed(f: java.io.File): Boolean = runCatching {
        if (f.length() < FILE_MAGIC.size) return false
        val head = ByteArray(FILE_MAGIC.size)
        f.inputStream().use { var r = 0; while (r < head.size) { val x = it.read(head, r, head.size - r); if (x < 0) break; r += x } }
        head.contentEquals(FILE_MAGIC)
    }.getOrDefault(false)

    /** A file's contents, decrypted when it is sealed and the note is unlocked; null when that is not possible. Not on the main thread. */
    fun readFile(id: Long, path: String): ByteArray? = runCatching {
        val f = java.io.File(path)
        val raw = f.readBytes()
        if (raw.size < FILE_MAGIC.size || !raw.copyOfRange(0, FILE_MAGIC.size).contentEquals(FILE_MAGIC)) return raw
        val k = keys[id] ?: return null
        Crypto.decryptWith(k.key, raw.copyOfRange(FILE_MAGIC.size, raw.size))
    }.getOrNull()

    /** Replaces [f] by [bytes] safely: temp file, then renamed. */
    private fun replace(f: java.io.File, bytes: ByteArray) {
        val tmp = java.io.File(f.parentFile, f.name + ".tmp")
        tmp.outputStream().use { it.write(bytes); it.fd.sync() }
        if (!tmp.renameTo(f)) { tmp.copyTo(f, overwrite = true); tmp.delete() }
    }

    /** Encrypts the files of a locked, unlocked note that are still plain. Not on the main thread. */
    fun sealFiles(n: Note) {
        val k = keys[n.id] ?: return
        if (!n.locked) return
        n.files.map { java.io.File(it) }.filter { it.isFile && !isSealed(it) }.forEach { f ->
            runCatching { replace(f, FILE_MAGIC + Crypto.encryptWith(k.key, k.salt, f.readBytes())) }
        }
    }

    /** [sealFiles] in the background (one file job after the other). */
    fun sealFilesLater(n: Note) {
        if (n.files.isEmpty() || !isOpen(n.id)) return
        fileIo.execute { sealFiles(n) }
    }

    /** When the lock is removed: decrypts the note's files again. Call before [forget]. Not on the main thread. */
    fun openFiles(n: Note) {
        n.files.map { java.io.File(it) }.filter { it.isFile && isSealed(it) }.forEach { f ->
            readFile(n.id, f.path)?.let { runCatching { replace(f, it) } }
        }
    }

    /** Waits until queued file jobs are done (lock removal, recording on a locked note). Not on the main thread. */
    fun awaitFiles() { runCatching { fileIo.submit(Runnable {}).get(30, java.util.concurrent.TimeUnit.SECONDS) } }

}
