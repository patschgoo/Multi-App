package com.multiapp.data

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Zugangsdaten and Bestätigungscodes in the Tresor (features 21A/21B). Kept in one file „secrets.bin“ inside the
 * Tresor folder, encrypted with the Tresor's key like everything else there, so it goes along with every Sicherung,
 * „Neues Handy“ and Tresor backup. Only readable while the Tresor is open; the lists are emptied when it closes.
 */
object SafeSecrets {
    const val FILE = "secrets.bin"

    data class Login(
        val id: Long, val site: String, val user: String, val pw: String,
        /** web address or app package (for Autofill), may be empty */
        val url: String = "", val note: String = "", val changed: Long = System.currentTimeMillis(),
    )

    data class Code(
        val id: Long, val issuer: String, val account: String,
        /** base32 secret as scanned */
        val secret: String, val digits: Int = 6, val period: Int = 30, val algo: String = "SHA1",
    )

    val logins = mutableStateListOf<Login>()
    val codes = mutableStateListOf<Code>()

    private fun file(ctx: Context) = File(Safe.dir(ctx), FILE)

    /** Reads the list after the Tresor was opened (background thread). */
    fun load(ctx: Context) {
        val k = Safe.key() ?: return
        val l = mutableListOf<Login>(); val c = mutableListOf<Code>()
        runCatching {
            val f = file(ctx)
            if (f.isFile) {
                val o = JSONObject(String(ChunkCrypt.decryptBytes(k, f)))
                o.optJSONArray("l")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let {
                    l += Login(it.getLong("id"), it.optString("s"), it.optString("u"), it.optString("p"), it.optString("w"), it.optString("n"), it.optLong("c"))
                } }
                o.optJSONArray("c")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let {
                    c += Code(it.getLong("id"), it.optString("i"), it.optString("a"), it.optString("k"), it.optInt("d", 6), it.optInt("t", 30), it.optString("h", "SHA1"))
                } }
            }
        }
        // state lists are changed on the main thread
        Handler(Looper.getMainLooper()).post { if (Safe.key() != null) { logins.clear(); logins.addAll(l); codes.clear(); codes.addAll(c) } }
    }

    fun clear() { logins.clear(); codes.clear() }

    private fun save(ctx: Context) {
        val k = Safe.key() ?: return
        val o = JSONObject()
            .put("l", JSONArray(logins.map { JSONObject().put("id", it.id).put("s", it.site).put("u", it.user).put("p", it.pw).put("w", it.url).put("n", it.note).put("c", it.changed) }))
            .put("c", JSONArray(codes.map { JSONObject().put("id", it.id).put("i", it.issuer).put("a", it.account).put("k", it.secret).put("d", it.digits).put("t", it.period).put("h", it.algo) }))
        ChunkCrypt.encryptBytes(k, o.toString().toByteArray(), file(ctx))
    }

    private fun newId(): Long = System.currentTimeMillis() * 10 + (0..9).random()

    /** Adds or replaces (same id) a login. Main thread (small file). */
    fun put(ctx: Context, l: Login) {
        val i = logins.indexOfFirst { it.id == l.id }
        val v = l.copy(id = if (l.id == 0L) newId() else l.id, changed = System.currentTimeMillis())
        if (i >= 0) logins[i] = v else logins.add(v)
        runCatching { save(ctx) }
    }

    fun putCode(ctx: Context, c: Code) {
        val i = codes.indexOfFirst { it.id == c.id }
        val v = if (c.id == 0L) c.copy(id = newId()) else c
        if (i >= 0) codes[i] = v else codes.add(v)
        runCatching { save(ctx) }
    }

    fun remove(ctx: Context, loginIds: Set<Long>, codeIds: Set<Long>) {
        logins.removeAll { it.id in loginIds }
        codes.removeAll { it.id in codeIds }
        runCatching { save(ctx) }
    }

    // ------------------------------------------------------------------ password generator

    private const val LOWER = "abcdefghijkmnopqrstuvwxyz"
    private const val UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val DIGITS = "23456789"
    private const val SYMBOLS = "!#\$%&*+-=?@_"

    /** A random password; each chosen kind appears at least once. Look-alikes (l, 1, O, 0) are left out. */
    fun generate(length: Int = 16, upper: Boolean = true, digits: Boolean = true, symbols: Boolean = true): String {
        val r = SecureRandom()
        val sets = listOfNotNull(LOWER, UPPER.takeIf { upper }, DIGITS.takeIf { digits }, SYMBOLS.takeIf { symbols })
        val all = sets.joinToString("")
        val n = length.coerceIn(sets.size, 64)
        val out = CharArray(n) { all[r.nextInt(all.length)] }
        // one of each kind at random places
        val spots = (0 until n).shuffled(java.util.Random(r.nextLong())).take(sets.size)
        sets.forEachIndexed { i, s -> out[spots[i]] = s[r.nextInt(s.length)] }
        return String(out)
    }

    // ------------------------------------------------------------------ clipboard, cleared after 30 s

    private val main = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null
    private var listener: ClipboardManager.OnPrimaryClipChangedListener? = null

    /** Copies [text] marked as secret; after 30 s it is taken out of the clipboard again, unless something else was copied since. */
    fun copySecret(ctx: Context, text: String, msg: String = "Kopiert, wird nach 30 s gelöscht") {
        val app = ctx.applicationContext
        val cm = app.getSystemService(ClipboardManager::class.java) ?: return
        pending?.let { main.removeCallbacks(it) }
        listener?.let { runCatching { cm.removePrimaryClipChangedListener(it) } }
        com.multiapp.ui.copyText(app, text, "Multi-App Tresor", sensitive = true, msg = msg)
        if (android.os.Build.VERSION.SDK_INT >= 33) com.multiapp.ui.toast(app, "Wird nach 30 s aus der Zwischenablage gelöscht")
        val l = ClipboardManager.OnPrimaryClipChangedListener {
            // our own copy is labelled; anything else copied since: leave the clipboard alone
            // (null = can't be read from the background: keep the plan)
            val label = runCatching { cm.primaryClipDescription?.label?.toString() }.getOrNull()
            if (label == null || label == "Multi-App Tresor") return@OnPrimaryClipChangedListener
            pending?.let { main.removeCallbacks(it) }; pending = null
            listener?.let { x -> runCatching { cm.removePrimaryClipChangedListener(x) } }; listener = null
        }
        listener = l
        cm.addPrimaryClipChangedListener(l)
        val r = Runnable {
            listener?.let { x -> runCatching { cm.removePrimaryClipChangedListener(x) } }; listener = null
            runCatching { cm.clearPrimaryClip() }
            pending = null
        }
        pending = r
        main.postDelayed(r, 30_000L)
    }

    // ------------------------------------------------------------------ TOTP (RFC 6238)

    fun base32(s: String): ByteArray {
        val a = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val clean = s.uppercase().filter { it != ' ' && it != '=' && it != '-' }
        val out = java.io.ByteArrayOutputStream()
        var buf = 0; var bits = 0
        for (ch in clean) {
            val v = a.indexOf(ch)
            require(v >= 0) { "Ungültiger Schlüssel" }
            buf = (buf shl 5) or v; bits += 5
            if (bits >= 8) { out.write((buf shr (bits - 8)) and 0xFF); bits -= 8 }
        }
        return out.toByteArray()
    }

    /** The code for [c] at [now] (ms), or null if the secret is broken. */
    fun code(c: Code, now: Long = System.currentTimeMillis()): String? = runCatching {
        val key = base32(c.secret)
        val counter = now / 1000 / c.period.coerceAtLeast(1)
        val msg = ByteArray(8) { i -> (counter ushr (8 * (7 - i))).toByte() }
        val alg = when (c.algo.uppercase()) { "SHA256" -> "HmacSHA256"; "SHA512" -> "HmacSHA512"; else -> "HmacSHA1" }
        val h = Mac.getInstance(alg).apply { init(SecretKeySpec(key, alg)) }.doFinal(msg)
        val o = h[h.size - 1].toInt() and 0x0f
        val bin = ((h[o].toInt() and 0x7f) shl 24) or ((h[o + 1].toInt() and 0xff) shl 16) or ((h[o + 2].toInt() and 0xff) shl 8) or (h[o + 3].toInt() and 0xff)
        val d = c.digits.coerceIn(6, 8)
        var p = 1; repeat(d) { p *= 10 }
        (bin % p).toString().padStart(d, '0')
    }.getOrNull()

    /** Seconds left until the code changes. */
    fun secondsLeft(c: Code, now: Long = System.currentTimeMillis()): Int = c.period - ((now / 1000) % c.period).toInt()

    /** Reads an „otpauth://totp/Issuer:konto?secret=…&issuer=…“ link from a website's QR code. null = not such a code. */
    fun parseOtpAuth(raw: String): Code? = runCatching {
        if (!raw.startsWith("otpauth://totp/", ignoreCase = true)) return null
        val u = Uri.parse(raw)
        val secret = u.getQueryParameter("secret")?.takeIf { it.isNotBlank() } ?: return null
        base32(secret)
        val label = Uri.decode(u.path?.trimStart('/') ?: "")
        val issuerQ = u.getQueryParameter("issuer").orEmpty()
        val (iss, acc) = if (':' in label) label.substringBefore(':').trim() to label.substringAfter(':').trim() else issuerQ to label.trim()
        Code(0, issuerQ.ifBlank { iss }.ifBlank { "Code" }, acc, secret.uppercase().filter { it != ' ' },
            u.getQueryParameter("digits")?.toIntOrNull() ?: 6, u.getQueryParameter("period")?.toIntOrNull()?.coerceIn(10, 300) ?: 30,
            u.getQueryParameter("algorithm") ?: "SHA1")
    }.getOrNull()

    // ------------------------------------------------------------------ matching for Autofill

    /** Logins that fit an app ([pkg]) or website ([domain]); best first. */
    fun matching(pkg: String?, domain: String?): List<Login> {
        val d = domain?.lowercase()?.removePrefix("www.").orEmpty()
        val p = pkg?.lowercase().orEmpty()
        val pkgWords = p.split('.').filter { it.length >= 4 && it !in setOf("com", "android", "mobile", "app", "apps", "client") }
        fun score(l: Login): Int {
            val url = l.url.lowercase(); val site = l.site.lowercase()
            return when {
                p.isNotEmpty() && url == p -> 4
                d.isNotEmpty() && (url.contains(d) || d.contains(url.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/').ifBlank { "\u0000" })) -> 3
                d.isNotEmpty() && site.isNotBlank() && d.contains(site.replace(" ", "")) -> 2
                pkgWords.any { w -> site.replace(" ", "").contains(w) || w.contains(site.replace(" ", "").ifBlank { "\u0000" }) } -> 1
                else -> 0
            }
        }
        return logins.map { it to score(it) }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
    }
}
