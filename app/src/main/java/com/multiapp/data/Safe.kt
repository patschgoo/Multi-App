package com.multiapp.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Streams of any size encrypted in chunks with AES-256-GCM: "MATR1" | 8-byte nonce prefix | chunks of
 * [CHUNK] plain bytes (+16 tag); each chunk's iv is prefix + chunk number, the last chunk is marked in its
 * additional data, so chunks can't be swapped, dropped or cut off unnoticed.
 */
object ChunkCrypt {
    private val MAGIC = "MATR1".toByteArray()
    const val CHUNK = 64 * 1024
    private const val TAG = 16

    private fun cipher(mode: Int, key: SecretKeySpec, prefix: ByteArray, n: Int, last: Boolean): Cipher {
        val iv = ByteArray(12)
        System.arraycopy(prefix, 0, iv, 0, 8)
        iv[8] = (n ushr 24).toByte(); iv[9] = (n ushr 16).toByte(); iv[10] = (n ushr 8).toByte(); iv[11] = n.toByte()
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(128, iv))
            updateAAD(byteArrayOf(if (last) 1 else 0))
        }
    }

    private fun readFull(i: InputStream, b: ByteArray): Int {
        var r = 0
        while (r < b.size) { val x = i.read(b, r, b.size - r); if (x < 0) break; r += x }
        return r
    }

    /** Encrypts all of [input] into [out]; [progress] gets the plain bytes done. */
    fun encrypt(key: SecretKeySpec, input: InputStream, out: OutputStream, progress: (Long) -> Unit = {}) {
        val prefix = ByteArray(8).also { SecureRandom().nextBytes(it) }
        out.write(MAGIC); out.write(prefix)
        var cur = ByteArray(CHUNK); var curLen = readFull(input, cur)
        var next = ByteArray(CHUNK)
        var n = 0
        var done = 0L
        while (true) {
            val nextLen = if (curLen == CHUNK) readFull(input, next) else 0
            val last = nextLen == 0
            out.write(cipher(Cipher.ENCRYPT_MODE, key, prefix, n, last).doFinal(cur, 0, curLen))
            done += curLen; progress(done)
            if (last) break
            val t = cur; cur = next; next = t; curLen = nextLen; n++
        }
        out.flush()
    }

    /** Decrypts [f] into [out]; throws when the key does not fit or the file was changed. */
    fun decrypt(key: SecretKeySpec, f: File, out: OutputStream) {
        RandomAccessFile(f, "r").use { raf ->
            val head = ByteArray(MAGIC.size + 8)
            raf.readFully(head)
            require(head.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) { "Keine Tresor-Datei" }
            val prefix = head.copyOfRange(MAGIC.size, head.size)
            val body = raf.length() - head.size
            val full = (CHUNK + TAG).toLong()
            val chunks = if (body <= 0) 0 else ((body + full - 1) / full).toInt()
            require(chunks > 0) { "Datei beschädigt" }
            val buf = ByteArray(CHUNK + TAG)
            for (n in 0 until chunks) {
                val len = if (n < chunks - 1) full.toInt() else (body - full * (chunks - 1)).toInt()
                raf.readFully(buf, 0, len)
                out.write(cipher(Cipher.DECRYPT_MODE, key, prefix, n, n == chunks - 1).doFinal(buf, 0, len))
            }
        }
        out.flush()
    }

    fun encryptBytes(key: SecretKeySpec, b: ByteArray, f: File) = SafeFile.write(f, ByteArrayOutputStream().also { encrypt(key, b.inputStream(), it) }.toByteArray())
    fun decryptBytes(key: SecretKeySpec, f: File): ByteArray = ByteArrayOutputStream().also { decrypt(key, f, it) }.toByteArray()
}

/**
 * "Tresor": files and photos encrypted inside Multi-App (AES-256-GCM). A random master key opens everything;
 * it is stored only wrapped by the Tresor password (PBKDF2), and optionally a second time by a fingerprint-bound
 * Android Keystore key. File names and the list are encrypted too. While open, the key is kept in memory only;
 * it is forgotten when the Tresor is closed, the app lock locks, or the app was in the background a while.
 */
object Safe {
    data class Item(
        val id: Long, val name: String, val size: Long, val mime: String, val added: Long, val hasThumb: Boolean,
        /** in the Tresor's own bin since then (p6 4B): an original that was deleted after it went into the Tresor */
        val del: Long? = null,
        /** where the original was (file path), for „Wiederherstellen“; null = it goes to Download */
        val orig: String? = null,
    ) {
        val inBin get() = del != null
        /** days left in the bin */
        fun daysLeft(now: Long = System.currentTimeMillis()) = del?.let { (BIN_DAYS - (now - it) / 86_400_000L).coerceAtLeast(0).toInt() } ?: 0
    }

    /** deleted originals stay this long in the Tresor's own bin, encrypted */
    const val BIN_DAYS = 30

    private const val KEY_FILE = "key.json"
    private const val INDEX = "index.bin"
    private const val KS_ALIAS = "multiapp_safe_bio"

    val items = mutableStateListOf<Item>()
    var open by mutableStateOf(false)
        private set
    /** bumped when thumbnails or contents changed */
    var version by mutableIntStateOf(0)
    private var master: SecretKeySpec? = null
    private var leftAt = 0L

    fun dir(ctx: Context) = File(ctx.filesDir, "tresor").apply { mkdirs() }
    /** The open Tresor's key, for [SafeSecrets] (Zugangsdaten and Codes are encrypted with it). null = closed. */
    internal fun key(): SecretKeySpec? = master
    /** Decrypted copies handed to other apps for viewing; emptied whenever the Tresor closes. */
    fun openDir(ctx: Context) = File(ctx.cacheDir, "tresor-open").apply { mkdirs() }

    fun exists(ctx: Context) = File(dir(ctx), KEY_FILE).isFile

    private fun keyJson(ctx: Context) = JSONObject(File(dir(ctx), KEY_FILE).readText())
    private fun writeKeyJson(ctx: Context, o: JSONObject) = SafeFile.write(File(dir(ctx), KEY_FILE), o.toString().toByteArray())

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)

    /** Makes a new, empty Tresor with [pw]. Slow (PBKDF2): not on the main thread. */
    fun create(ctx: Context, pw: String) {
        val raw = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val wrapped = Crypto.encrypt(pw, raw)
        writeKeyJson(ctx, JSONObject().put("v", 1).put("pw", b64(wrapped)))
        master = SecretKeySpec(raw, "AES")
        items.clear()
        saveIndex(ctx)
        SafeSecrets.load(ctx)
        open = true
    }

    /** Opens with the password; false if it is wrong. Slow: not on the main thread. */
    fun unlock(ctx: Context, pw: String): Boolean {
        val raw = Crypto.decrypt(pw, unb64(keyJson(ctx).getString("pw"))) ?: return false
        master = SecretKeySpec(raw, "AES")
        loadIndex(ctx)
        SafeSecrets.load(ctx)
        open = true
        dropOld(ctx)
        return true
    }

    fun changePassword(ctx: Context, newPw: String) {
        val k = master ?: return
        val o = keyJson(ctx).put("pw", b64(Crypto.encrypt(newPw, k.encoded)))
        writeKeyJson(ctx, o)
    }

    /** Files are coming in right now ([SafeImport]): closing waits until they are inside. */
    private var holds = 0
    private var closeLater = false
    fun hold() { holds++ }
    fun release(ctx: Context) {
        holds = (holds - 1).coerceAtLeast(0)
        if (holds == 0 && closeLater) { closeLater = false; close(ctx) }
    }

    fun close(ctx: Context?) {
        if (holds > 0 && ctx != null) { closeLater = true; return }
        master = null
        open = false
        items.clear()
        SafeSecrets.clear()
        ctx?.let { c -> runCatching { openDir(c).listFiles()?.forEach { it.delete() } } }
    }

    fun onBackground() { leftAt = System.currentTimeMillis() }
    /** After 30 s in the background the Tresor closes (like the app lock). */
    fun onForeground(ctx: Context) {
        if (open && leftAt > 0 && System.currentTimeMillis() - leftAt > 30_000L) close(ctx)
    }

    // ---------- fingerprint ----------
    fun bioEnabled(ctx: Context) = exists(ctx) && runCatching { keyJson(ctx).has("bio") }.getOrDefault(false)

    private fun bioKey(create: Boolean): SecretKey? {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KS_ALIAS, null) as? SecretKey)?.let { return it }
        if (!create) return null
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(KS_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).setUserAuthenticationRequired(true).setInvalidatedByBiometricEnrollment(true).build())
        return g.generateKey()
    }

    /** A cipher for the fingerprint prompt: encrypt (to switch it on) or decrypt (to open). null = not possible. */
    fun bioCipher(ctx: Context, forOpen: Boolean): Cipher? = runCatching {
        if (forOpen) {
            val o = keyJson(ctx).getJSONObject("bio")
            val key = bioKey(false) ?: return null
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, unb64(o.getString("iv")))) }
        } else {
            val key = bioKey(true) ?: return null
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
        }
    }.getOrElse {
        // fingerprints changed: the key is gone for good, the password still works
        if (forOpen) disableBio(ctx)
        null
    }

    fun enableBio(ctx: Context, c: Cipher): Boolean = runCatching {
        val k = master ?: return false
        val enc = c.doFinal(k.encoded)
        writeKeyJson(ctx, keyJson(ctx).put("bio", JSONObject().put("iv", b64(c.iv)).put("k", b64(enc))))
        true
    }.getOrDefault(false)

    fun unlockBio(ctx: Context, c: Cipher): Boolean = runCatching {
        val raw = c.doFinal(unb64(keyJson(ctx).getJSONObject("bio").getString("k")))
        master = SecretKeySpec(raw, "AES")
        loadIndex(ctx)
        SafeSecrets.load(ctx)
        open = true
        dropOld(ctx)
        true
    }.getOrDefault(false)

    fun disableBio(ctx: Context) {
        runCatching { writeKeyJson(ctx, keyJson(ctx).apply { remove("bio") }) }
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(KS_ALIAS) }
    }

    // ---------- list ----------
    private fun loadIndex(ctx: Context) {
        val k = master ?: return
        val f = File(dir(ctx), INDEX)
        items.clear()
        if (!f.isFile) { found(ctx, k); return }
        val a = JSONArray(String(ChunkCrypt.decryptBytes(k, f)))
        for (i in 0 until a.length()) a.getJSONObject(i).let {
            items.add(Item(it.getLong("id"), it.optString("n"), it.optLong("s"), it.optString("m"), it.optLong("a"), it.optBoolean("t"),
                if (it.has("d")) it.optLong("d") else null, if (it.has("o")) it.optString("o") else null))
        }
        found(ctx, k)
        // the Tresor's bin empties itself after [BIN_DAYS] days
        val old = items.filter { it.del != null && it.daysLeft() <= 0 && System.currentTimeMillis() - it.del > BIN_DAYS * 86_400_000L }.map { it.id }.toSet()
        if (old.isNotEmpty()) delete(ctx, old)
    }

    /** Files that lie in the Tresor but are in no list (the app was ended in the middle of an import) come back into it. */
    private fun found(ctx: Context, k: SecretKeySpec) {
        val known = items.map { it.id }.toSet()
        val lost = dir(ctx).listFiles()?.filter { BLOB.matches(it.name) && it.name.removeSuffix(".bin").toLongOrNull()?.let { id -> id !in known } == true }.orEmpty()
        if (lost.isEmpty()) return
        lost.forEach { f ->
            val head = ByteArrayOutputStream()
            var size = 0L
            // read whole: only a file that is complete and opens with this key counts
            val ok = runCatching { ChunkCrypt.decrypt(k, f, object : OutputStream() {
                override fun write(b: Int) { size++; if (head.size() < 16) head.write(b) }
                override fun write(b: ByteArray, off: Int, len: Int) { size += len; if (head.size() < 16) head.write(b, off, minOf(len, 16 - head.size())) }
            }) }.isSuccess
            if (!ok) return@forEach
            val (ext, mime) = sniff(head.toByteArray())
            val id = f.name.removeSuffix(".bin").toLong()
            items.add(Item(id, "Wiedergefunden ${java.text.SimpleDateFormat("yyyy-MM-dd HH.mm.ss", java.util.Locale.GERMANY).format(java.util.Date(f.lastModified()))}.$ext",
                size, mime, f.lastModified(), mime.startsWith("image/") && runCatching { makeThumb(ctx, k, id) }.getOrDefault(false)))
        }
        runCatching { saveIndex(ctx) }
    }

    /** File ending and type from the first bytes. */
    internal fun sniff(b: ByteArray): Pair<String, String> {
        fun at(i: Int, s: String) = b.size >= i + s.length && s.indices.all { b[i + it] == s[it].code.toByte() }
        return when {
            b.size > 2 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() -> "jpg" to "image/jpeg"
            at(1, "PNG") -> "png" to "image/png"
            at(0, "GIF8") -> "gif" to "image/gif"
            at(8, "WEBP") -> "webp" to "image/webp"
            at(4, "ftyphei") || at(4, "ftypmif1") -> "heic" to "image/heic"
            at(4, "ftypM4A") -> "m4a" to "audio/mp4"
            at(4, "ftyp") -> "mp4" to "video/mp4"
            at(0, "%PDF") -> "pdf" to "application/pdf"
            at(0, "PK") -> "zip" to "application/zip"
            at(0, "ID3") -> "mp3" to "audio/mpeg"
            else -> "bin" to "application/octet-stream"
        }
    }

    /** Removes a file that was encrypted but not entered in the list. */
    fun drop(ctx: Context, id: Long) { blob(ctx, id).delete(); thumbFile(ctx, id).delete() }

    private fun saveIndex(ctx: Context) {
        val k = master ?: throw IllegalStateException("Tresor ist zu")
        val a = JSONArray(items.map { JSONObject().put("id", it.id).put("n", it.name).put("s", it.size).put("m", it.mime).put("a", it.added).put("t", it.hasThumb)
            .apply { if (it.del != null) put("d", it.del); if (it.orig != null) put("o", it.orig) } })
        ChunkCrypt.encryptBytes(k, a.toString().toByteArray(), File(dir(ctx), INDEX))
    }

    private fun blob(ctx: Context, id: Long) = File(dir(ctx), "$id.bin")
    private fun thumbFile(ctx: Context, id: Long) = File(dir(ctx), "$id.thumb")

    /**
     * Encrypts [input] as a new item. Not on the main thread. The caller adds the returned items to [items]
     * on the main thread and then calls [commit] once.
     */
    fun add(ctx: Context, name: String, mime: String, input: InputStream, progress: (Long) -> Unit = {}): Item {
        val k = master ?: throw IllegalStateException("Tresor ist zu")
        var id = System.currentTimeMillis() * 1000 + (0..999).random()
        while (blob(ctx, id).exists()) id++
        val tmp = File(dir(ctx), "$id.part")
        var size = 0L
        try {
            tmp.outputStream().buffered().use { o -> ChunkCrypt.encrypt(k, input, o) { size = it; progress(it) } }
            if (!tmp.renameTo(blob(ctx, id))) throw java.io.IOException("Konnte nicht gespeichert werden")
        } finally { tmp.delete() }
        var thumb = false
        if (mime.startsWith("image/")) thumb = runCatching { makeThumb(ctx, k, id) }.getOrDefault(false)
        val item = Item(id, SafeName.of(name, "Datei"), size, mime, System.currentTimeMillis(), thumb)
        return item
    }

    /** Writes the list after [add]. */
    fun commit(ctx: Context) { saveIndex(ctx); version++ }

    private fun makeThumb(ctx: Context, k: SecretKeySpec, id: Long): Boolean {
        val tmp = File(ctx.cacheDir, "tresor-thumb.tmp")
        try {
            tmp.outputStream().use { ChunkCrypt.decrypt(k, blob(ctx, id), it) }
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tmp.path, o)
            var s = 1
            while (o.outWidth / (s * 2) >= 256 && o.outHeight / (s * 2) >= 256) s *= 2
            val bm = BitmapFactory.decodeFile(tmp.path, BitmapFactory.Options().apply { inSampleSize = s }) ?: return false
            val bytes = ByteArrayOutputStream().also { bm.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
            ChunkCrypt.encryptBytes(k, bytes, thumbFile(ctx, id))
            return true
        } finally { tmp.delete() }
    }

    fun thumb(ctx: Context, id: Long): Bitmap? {
        val k = master ?: return null
        val f = thumbFile(ctx, id)
        if (!f.isFile) return null
        return runCatching { ChunkCrypt.decryptBytes(k, f).let { BitmapFactory.decodeByteArray(it, 0, it.size) } }.getOrNull()
    }

    /** The whole decrypted content (for pictures shown inside the app). Not on the main thread. */
    fun bytes(ctx: Context, id: Long): ByteArray? {
        val k = master ?: return null
        return runCatching { ChunkCrypt.decryptBytes(k, blob(ctx, id)) }.getOrNull()
    }

    fun decryptTo(ctx: Context, it: Item, out: OutputStream) {
        val k = master ?: throw IllegalStateException("Tresor ist zu")
        ChunkCrypt.decrypt(k, blob(ctx, it.id), out)
    }

    /** A decrypted copy in the cache to open with another app; deleted when the Tresor closes. */
    fun tempCopy(ctx: Context, it: Item): File {
        val f = File(openDir(ctx), SafeName.of(it.name, "datei"))
        f.outputStream().use { o -> decryptTo(ctx, it, o) }
        return f
    }

    fun delete(ctx: Context, ids: Set<Long>) {
        ids.forEach { blob(ctx, it).delete(); thumbFile(ctx, it).delete() }
        items.removeAll { it.id in ids }
        saveIndexSafe(ctx)
    }

    /**
     * Keeps an encrypted copy of [it] (which is the original's content) in the Tresor's own bin before the original
     * is deleted for good (p6 4B). Returns the bin item, already in [items] and saved. Not on the main thread.
     */
    fun keepOriginal(ctx: Context, it: Item, origPath: String?): Item? = runCatching {
        if (master == null) return null
        var id = System.currentTimeMillis() * 1000 + (0..999).random()
        while (blob(ctx, id).exists()) id++
        blob(ctx, it.id).copyTo(blob(ctx, id))
        if (it.hasThumb) runCatching { thumbFile(ctx, it.id).copyTo(thumbFile(ctx, id)) }
        val b = it.copy(id = id, del = System.currentTimeMillis(), orig = origPath)
        android.os.Handler(android.os.Looper.getMainLooper()).post { items.add(b); saveIndexSafe(ctx) }
        b
    }.getOrNull()

    private fun saveIndexSafe(ctx: Context) { runCatching { saveIndex(ctx) }; version++ }

    /** Takes a bin item out of the list again (its original could not be deleted). */
    fun dropBinCopy(ctx: Context, id: Long) {
        blob(ctx, id).delete(); thumbFile(ctx, id).delete()
        android.os.Handler(android.os.Looper.getMainLooper()).post { items.removeAll { it.id == id }; saveIndexSafe(ctx) }
    }

    /**
     * „Wiederherstellen“ from the Tresor's bin: decrypts the original back to where it was (when that place is free and
     * writable), otherwise into Download/Multi-App. Returns where it went, or null. Not on the main thread.
     */
    fun restoreOriginal(ctx: Context, it: Item): String? {
        val k = master ?: return null
        val back = it.orig?.let { File(it) }?.takeIf { f -> !f.exists() && (f.parentFile?.let { p -> p.isDirectory || p.mkdirs() } == true) }
        if (back != null) {
            val ok = runCatching { back.outputStream().use { o -> ChunkCrypt.decrypt(k, blob(ctx, it.id), o) } }.isSuccess && back.length() > 0
            if (ok) {
                android.media.MediaScannerConnection.scanFile(ctx, arrayOf(back.path), null, null)
                return back.path
            }
            back.delete()
        }
        // no access to the old place: Download/Multi-App through Android's media store
        return runCatching {
            val v = android.content.ContentValues().apply {
                put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, it.name)
                put(android.provider.MediaStore.MediaColumns.MIME_TYPE, it.mime.ifBlank { "application/octet-stream" })
                put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/Multi-App")
            }
            val u = ctx.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: error("x")
            try {
                (ctx.contentResolver.openOutputStream(u) ?: error("x")).use { o -> ChunkCrypt.decrypt(k, blob(ctx, it.id), o) }
            } catch (e: Throwable) { ctx.contentResolver.delete(u, null, null); throw e }
            "Download/Multi-App/" + it.name
        }.getOrNull()
    }

    fun rename(ctx: Context, id: Long, name: String) {
        val i = items.indexOfFirst { it.id == id }
        if (i < 0) return
        items[i] = items[i].copy(name = SafeName.of(name, items[i].name))
        saveIndexSafe(ctx)
    }

    /** Removes the whole Tresor (forgotten password). */
    fun wipe(ctx: Context) {
        holds = 0
        close(ctx)
        disableBio(ctx)
        dir(ctx).listFiles()?.forEach { it.delete() }
    }

    fun totalSize() = items.filter { !it.inBin }.sumOf { it.size }

    // ---------- moving the Tresor to another phone ----------
    /** All encrypted files as one ZIP (still encrypted; the same password opens it). */
    fun exportZip(ctx: Context, out: OutputStream) {
        java.util.zip.ZipOutputStream(out).use { z ->
            dir(ctx).listFiles()?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".tmp") }?.forEach { f ->
                z.putNextEntry(java.util.zip.ZipEntry("tresor/" + f.name))
                f.inputStream().use { it.copyTo(z) }
                z.closeEntry()
            }
        }
    }

    /** Encrypted files of the Tresor ("<id>.bin", also those in its bin): counted without the password. */
    private val BLOB = Regex("""\d+\.bin""")

    /** How many encrypted files the Tresor holds (0 = empty or no Tresor). Works while it is closed. */
    fun fileCount(ctx: Context): Int = File(ctx.filesDir, "tresor").listFiles()?.count { it.isFile && (BLOB.matches(it.name) || it.name == SafeSecrets.FILE) } ?: 0

    /** Size of all Tresor files on the phone (encrypted). */
    fun diskSize(ctx: Context): Long = File(ctx.filesDir, "tresor").listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L

    /** Files of the Tresor that belong in a Sicherung or a Tresor backup (no half-written ones). */
    fun backupFiles(ctx: Context): List<File> =
        File(ctx.filesDir, "tresor").listFiles()?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".tmp") }.orEmpty()

    enum class Import { OK, NOT_TRESOR, NOT_EMPTY, INCOMPLETE }

    /**
     * Checks an unpacked Tresor in [staged]: key file there, and when it holds files also the list and no empty file.
     * Pure file checks (the list is encrypted, so the blobs can't be matched against it without the password).
     */
    fun checkStaged(staged: File): Import {
        val files = staged.listFiles().orEmpty()
        if (files.none { it.name == KEY_FILE && it.length() > 0 }) return Import.NOT_TRESOR
        val blobs = files.filter { BLOB.matches(it.name) }
        if (blobs.isNotEmpty() && files.none { it.name == INDEX && it.length() > 0 }) return Import.INCOMPLETE
        if (blobs.any { it.length() == 0L }) return Import.INCOMPLETE
        return Import.OK
    }

    /**
     * Puts the checked Tresor in [staged] in place of the one on this phone. The old one is moved aside first
     * (filesDir/tresor.old) and only removed once the new one is in place, so nothing is lost if it fails.
     * [keepOld] keeps tresor.old until the Tresor was opened once (see [unlock]).
     */
    fun install(ctx: Context, staged: File, keepOld: Boolean): Import {
        val r = checkStaged(staged)
        if (r != Import.OK) return r
        holds = 0
        close(ctx)
        disableBio(ctx)
        val cur = File(ctx.filesDir, "tresor")
        val old = File(ctx.filesDir, "tresor.old")
        val next = File(ctx.filesDir, "tresor.new")
        next.deleteRecursively()
        // same partition: a rename; otherwise copied and checked
        if (!staged.renameTo(next)) {
            next.mkdirs()
            staged.listFiles()?.forEach { f -> SafeFile.copy(f, File(next, f.name)) }
            if (checkStaged(next) != Import.OK || next.listFiles().orEmpty().size != staged.listFiles().orEmpty().size) {
                next.deleteRecursively(); return Import.INCOMPLETE
            }
        }
        old.deleteRecursively()
        if (cur.exists() && !cur.renameTo(old)) { next.deleteRecursively(); return Import.INCOMPLETE }
        if (!next.renameTo(cur)) {
            // put the old one back
            old.renameTo(cur)
            next.deleteRecursively()
            return Import.INCOMPLETE
        }
        // fingerprint keys can't move between phones
        runCatching { writeKeyJson(ctx, keyJson(ctx).apply { remove("bio") }) }
        if (!keepOld) old.deleteRecursively()
        return Import.OK
    }

    /** The Tresor that was replaced last, kept until the new one was opened once. */
    private fun dropOld(ctx: Context) { runCatching { File(ctx.filesDir, "tresor.old").deleteRecursively() } }

    /**
     * Restores a Tresor ZIP. Only into an empty Tresor (p17 5B): with files in it, [Import.NOT_EMPTY] and nothing
     * changes. The ZIP is unpacked next to the Tresor and checked before anything is replaced.
     */
    fun importZip(ctx: Context, input: InputStream): Import {
        if (fileCount(ctx) > 0) return Import.NOT_EMPTY
        val tmp = File(ctx.filesDir, "tresor.import").apply { deleteRecursively(); mkdirs() }
        try {
            java.util.zip.ZipInputStream(input).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    val n = e.name.removePrefix("tresor/")
                    if (e.isDirectory || n.contains('/') || n.contains("..") || n.isBlank()) continue
                    File(tmp, n).outputStream().use { z.copyTo(it) }
                }
            }
            return install(ctx, tmp, keepOld = false)
        } finally { tmp.deleteRecursively() }
    }
}
