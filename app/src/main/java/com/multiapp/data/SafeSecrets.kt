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
        /** features 19B: a counter code (HOTP) instead of a time code; [counter] is the next one to use */
        val hotp: Boolean = false, val counter: Long = 0,
    )

    private fun codeOf(it: JSONObject) = Code(it.getLong("id"), it.optString("i"), it.optString("a"), it.optString("k"), it.optInt("d", 6), it.optInt("t", 30),
        it.optString("h", "SHA1"), hotp = it.optBoolean("y", false), counter = it.optLong("n", 0L).coerceAtLeast(0))

    private fun codeJson(it: Code) = JSONObject().put("id", it.id).put("i", it.issuer).put("a", it.account).put("k", it.secret).put("d", it.digits).put("t", it.period).put("h", it.algo)
        .apply { if (it.hotp) put("y", true).put("n", it.counter) }

    val logins = mutableStateListOf<Login>()
    val codes = mutableStateListOf<Code>()
    /** Deleted ones with the time they were deleted (re-check 12A): kept under „Gelöscht“ for [Safe.BIN_DAYS] days. */
    val binLogins = mutableStateListOf<Pair<Login, Long>>()
    val binCodes = mutableStateListOf<Pair<Code, Long>>()
    /** Passkeys (long-run 12C) and the deleted ones */
    val keys = mutableStateListOf<Passkeys.Passkey>()
    val binKeys = mutableStateListOf<Pair<Passkeys.Passkey, Long>>()

    /** Private cards (long-run 16B) and the deleted ones */
    val cards = mutableStateListOf<Card>()
    val binCards = mutableStateListOf<Pair<Card, Long>>()

    private fun keyOf(it: JSONObject) = Passkeys.Passkey(it.getLong("id"), it.optString("r"), it.optString("rn"), it.optString("u"), it.optString("ui"), it.optString("cr"), it.optString("k"), it.optLong("c"))
    private fun keyJson(it: Passkeys.Passkey) = JSONObject().put("id", it.id).put("r", it.rp).put("rn", it.rpName).put("u", it.user).put("ui", it.userId).put("cr", it.cred).put("k", it.key).put("c", it.made)

    /** the list couldn't be read completely when the Tresor was opened */
    @Volatile var problem = false
        private set
    /** the lists are filled (a moment after opening) */
    @Volatile var loaded = false
        private set
    /** nothing may be written, because the unreadable file could not be put aside */
    @Volatile private var blocked = false

    private fun file(ctx: Context) = File(Safe.dir(ctx), FILE)

    /** Reads the list after the Tresor was opened (background thread). */
    fun load(ctx: Context) {
        val k = Safe.key() ?: return
        val l = mutableListOf<Login>(); val c = mutableListOf<Code>()
        val bl = mutableListOf<Pair<Login, Long>>(); val bc = mutableListOf<Pair<Code, Long>>()
        val pk = mutableListOf<Passkeys.Passkey>(); val bk = mutableListOf<Pair<Passkeys.Passkey, Long>>()
        val cd = mutableListOf<Card>(); val bcd = mutableListOf<Pair<Card, Long>>()
        val keepFrom = System.currentTimeMillis() - Safe.BIN_DAYS * 86_400_000L
        problem = false
        val f = file(ctx)
        runCatching {
            if (f.isFile) {
                val o = JSONObject(String(ChunkCrypt.decryptBytes(k, f)))
                o.optJSONArray("l")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let {
                    l += Login(it.getLong("id"), it.optString("s"), it.optString("u"), it.optString("p"), it.optString("w"), it.optString("n"), it.optLong("c"))
                } }
                o.optJSONArray("c")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let {
                    c += codeOf(it)
                } }
                // deleted ones, older than the bin's days are dropped
                o.optJSONArray("dl")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let {
                    val g = it.optLong("g")
                    if (g >= keepFrom) bl += Login(it.getLong("id"), it.optString("s"), it.optString("u"), it.optString("p"), it.optString("w"), it.optString("n"), it.optLong("c")) to g
                } }
                o.optJSONArray("dc")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let {
                    val g = it.optLong("g")
                    if (g >= keepFrom) bc += codeOf(it) to g
                } }
                o.optJSONArray("pk")?.let { a -> for (i in 0 until a.length()) pk += keyOf(a.getJSONObject(i)) }
                o.optJSONArray("dpk")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let {
                    val g = it.optLong("g")
                    if (g >= keepFrom) bk += keyOf(it) to g
                } }
                o.optJSONArray("cd")?.let { a -> for (i in 0 until a.length()) cd += Card.from(a.getJSONObject(i)) }
                o.optJSONArray("dcd")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let {
                    val g = it.optLong("g")
                    if (g >= keepFrom) bcd += Card.from(it) to g
                } }
            }
        }.onFailure {
            // the file stays aside as it is; without that copy nothing is written over it
            problem = true
            val aside = File(f.parentFile, "secrets-beschaedigt-${System.currentTimeMillis()}.keep")
            val kept = f.parentFile?.listFiles()?.any { x -> x.name.startsWith("secrets-beschaedigt-") && x.length() == f.length() } == true ||
                runCatching { SafeFile.copy(f, aside); aside.length() == f.length() }.getOrDefault(false)
            blocked = !kept
            Handler(Looper.getMainLooper()).post {
                com.multiapp.ui.toast(ctx, if (kept) "Die Zugangsdaten sind beschädigt und nur zum Teil lesbar. Eine Kopie der Datei wurde aufgehoben."
                    else "Die Zugangsdaten konnten nicht gelesen werden. Änderungen werden nicht gespeichert, damit nichts verloren geht.")
            }
        }
        PasskeyIndex.write(ctx, pk)
        // state lists are changed on the main thread
        Handler(Looper.getMainLooper()).post {
            if (Safe.key() != null) {
                logins.clear(); logins.addAll(l); codes.clear(); codes.addAll(c)
                binLogins.clear(); binLogins.addAll(bl); binCodes.clear(); binCodes.addAll(bc)
                keys.clear(); keys.addAll(pk); binKeys.clear(); binKeys.addAll(bk)
                cards.clear(); cards.addAll(cd); binCards.clear(); binCards.addAll(bcd)
                loaded = true
            }
        }
    }

    fun clear() { loaded = false; problem = false; blocked = false; keys.clear(); binKeys.clear(); cards.clear(); binCards.clear(); logins.clear(); codes.clear(); binLogins.clear(); binCodes.clear() }

    /** Saves and says so when it didn't work (storage full). */
    private fun store(ctx: Context): Boolean =
        runCatching { if (blocked) error("blockiert"); save(ctx) }
            .onFailure { com.multiapp.ui.toast(ctx, "Nicht gespeichert: ${if (blocked) "Die Datei mit den Zugangsdaten ist nicht lesbar" else ErrorText.of(it)}") }
            .isSuccess

    private fun save(ctx: Context) {
        val k = Safe.key() ?: error("Der Tresor ist zu")
        val o = JSONObject()
            .put("l", JSONArray(logins.map { JSONObject().put("id", it.id).put("s", it.site).put("u", it.user).put("p", it.pw).put("w", it.url).put("n", it.note).put("c", it.changed) }))
            .put("c", JSONArray(codes.map { codeJson(it) }))
            .put("dl", JSONArray(binLogins.map { (it, g) -> JSONObject().put("id", it.id).put("s", it.site).put("u", it.user).put("p", it.pw).put("w", it.url).put("n", it.note).put("c", it.changed).put("g", g) }))
            .put("dc", JSONArray(binCodes.map { (it, g) -> codeJson(it).put("g", g) }))
            .put("pk", JSONArray(keys.map { keyJson(it) }))
            .put("dpk", JSONArray(binKeys.map { (it, g) -> keyJson(it).put("g", g) }))
            .put("cd", JSONArray(cards.map { it.json() }))
            .put("dcd", JSONArray(binCards.map { (it, g) -> it.json().put("g", g) }))
        ChunkCrypt.encryptBytes(k, o.toString().toByteArray(), file(ctx))
    }

    private fun newId(): Long = System.currentTimeMillis() * 10 + (0..9).random()

    /** Adds or replaces (same id) a login. Main thread (small file). */
    fun put(ctx: Context, l: Login) {
        val i = logins.indexOfFirst { it.id == l.id }
        val v = l.copy(id = if (l.id == 0L) newId() else l.id, changed = System.currentTimeMillis())
        if (i >= 0) logins[i] = v else logins.add(v)
        store(ctx)
    }

    fun putCode(ctx: Context, c: Code) {
        val i = codes.indexOfFirst { it.id == c.id }
        val v = if (c.id == 0L) c.copy(id = newId()) else c
        if (i >= 0) codes[i] = v else codes.add(v)
        store(ctx)
    }

    /**
     * Features 19A: adds the accounts of a Google Authenticator export. Accounts already here (same secret) are left out.
     * Returns how many were added.
     */
    fun importAccounts(ctx: Context, list: List<OtpImport.Account>): Int {
        var n = 0
        list.forEach { a ->
            val sec = a.secret.uppercase()
            if (codes.any { it.secret.uppercase().filter { ch -> ch != ' ' && ch != '=' } == sec }) return@forEach
            val c = Code(newId() + n, a.issuer, a.account, sec, a.digits, 30, a.algo, hotp = a.hotp, counter = a.counter)
            codes.add(c); n++
        }
        if (n > 0) store(ctx)
        return n
    }

    class Taken(val logins: Int, val codes: Int, val known: Int, val saved: Boolean)

    /** Entries of [list] that are here already with the same site, user and password. */
    fun known(list: List<PwImport.Entry>): Set<PwImport.Entry> {
        fun k(site: String, url: String, user: String, pw: String) = listOf(hostOf(url) ?: site.trim().lowercase(), user.trim().lowercase(), pw)
        val have = logins.map { k(it.site, it.url, it.user, it.pw) }.toHashSet()
        return list.filterNot { have.add(k(it.site, it.url, it.user, it.pw)) }.toSet()
    }

    /** Long-run 12A: takes over the entries of another password app, saved once at the end. Its 2FA keys become codes. */
    fun importLogins(ctx: Context, list: List<PwImport.Entry>): Taken {
        val dup = known(list)
        val used = (logins.map { it.id } + codes.map { it.id } + binLogins.map { it.first.id } + binCodes.map { it.first.id }).toHashSet()
        var next = newId()
        fun id(): Long { while (!used.add(next)) next++; return next }
        val now = System.currentTimeMillis()
        val add = list.filter { it !in dup }.map { Login(id(), it.site, it.user, it.pw, it.url, it.note, now) }
        val secrets = codes.map { it.secret.filter { c -> c != ' ' && c != '=' }.uppercase() }.toHashSet()
        val cs = list.filter { it.otp.isNotBlank() }.mapNotNull { e ->
            val c = parseOtpAuth(e.otp) ?: e.otp.filter { it != ' ' && it != '-' }.uppercase()
                .takeIf { s -> s.trimEnd('=').length >= 8 && runCatching { base32(s) }.isSuccess }?.let { Code(0, e.site, e.user, it) }
            c?.takeIf { secrets.add(it.secret.filter { x -> x != ' ' && x != '=' }.uppercase()) }
                ?.let { it.copy(id = id(), issuer = it.issuer.takeIf { n -> n != "Code" } ?: e.site, account = it.account.ifBlank { e.user }) }
        }
        logins.addAll(add); codes.addAll(cs)
        val ok = (add.isEmpty() && cs.isEmpty()) || store(ctx)
        // not saved: nothing stays behind that would be gone later
        if (!ok) { logins.removeAll(add); codes.removeAll(cs) }
        return Taken(add.size, cs.size, dup.size, ok)
    }

    /** Adds a new passkey; false = it could not be saved, so the site must not get it. */
    fun addKey(ctx: Context, k: Passkeys.Passkey): Boolean {
        val v = k.copy(id = newId())
        // the same account at the same site again: the new one takes its place, the old one goes to „Gelöscht“
        val old = keys.filter { it.rp == v.rp && it.userId == v.userId }
        keys.removeAll(old); keys.add(v)
        binKeys.addAll(old.map { it to System.currentTimeMillis() })
        if (store(ctx)) { PasskeyIndex.write(ctx, keys.toList()); return true }
        keys.remove(v); keys.addAll(old); binKeys.removeAll { it.first in old }
        return false
    }

    fun removeKey(ctx: Context, id: Long) {
        val k = keys.firstOrNull { it.id == id } ?: return
        keys.remove(k); binKeys.add(k to System.currentTimeMillis())
        store(ctx); PasskeyIndex.write(ctx, keys.toList())
    }

    fun restoreKey(ctx: Context, id: Long) {
        val k = binKeys.firstOrNull { it.first.id == id }?.first ?: return
        binKeys.removeAll { it.first.id == id }
        if (keys.none { it.id == id }) keys.add(k)
        store(ctx); PasskeyIndex.write(ctx, keys.toList())
    }

    fun putCard(ctx: Context, c: Card): Boolean {
        val v = if (c.id == 0L) c.copy(id = newId()) else c
        val i = cards.indexOfFirst { it.id == v.id }
        if (i >= 0) cards[i] = v else cards.add(v)
        return store(ctx)
    }
    fun removeCard(ctx: Context, id: Long) {
        val c = cards.firstOrNull { it.id == id } ?: return
        cards.remove(c); binCards.add(c to System.currentTimeMillis()); store(ctx)
    }
    fun restoreCard(ctx: Context, id: Long) {
        val c = binCards.firstOrNull { it.first.id == id }?.first ?: return
        binCards.removeAll { it.first.id == id }
        if (cards.none { it.id == id }) cards.add(c)
        store(ctx)
    }
    fun purgeCard(ctx: Context, id: Long) { binCards.removeAll { it.first.id == id }; store(ctx) }

    fun purgeKey(ctx: Context, id: Long) { binKeys.removeAll { it.first.id == id }; store(ctx) }

    /** Features 19B: HOTP „Nächster Code“: counts on and saves; returns the updated entry. */
    fun nextCounter(ctx: Context, c: Code): Code {
        val v = c.copy(counter = c.counter + 1)
        val i = codes.indexOfFirst { it.id == c.id }
        if (i >= 0) { codes[i] = v; store(ctx) }
        return v
    }

    // ---- Abgleich (long-run 14A) ----

    private fun loginJson(it: Login) = JSONObject().put("id", it.id).put("s", it.site).put("u", it.user).put("p", it.pw).put("w", it.url).put("n", it.note).put("c", it.changed)

    /** All entries for the Abgleich; pictures of cards and when a card was used stay on each phone. */
    fun entries(): Map<String, JSONObject> = logins.associate { "l:${it.id}" to loginJson(it) } + codes.associate { "c:${it.id}" to codeJson(it) } +
        keys.associate { "p:${it.id}" to keyJson(it) } + cards.associate { "k:${it.id}" to it.json().apply { remove("p"); remove("u") } }

    /** Puts entries of another device in (null = deleted there, goes to „Gelöscht“); false = nothing was saved. */
    fun take(ctx: Context, l: Map<String, JSONObject?>): Boolean {
        if (!Safe.open || !loaded || blocked) return false
        val now = System.currentTimeMillis()
        for ((k, o) in l) {
            val id = k.substringAfter(':').toLongOrNull() ?: continue
            when (k.substringBefore(':')) {
                "l" -> { val i = logins.indexOfFirst { it.id == id }
                    if (o == null) { if (i >= 0) binLogins.add(logins.removeAt(i) to now) }
                    else Login(id, o.optString("s"), o.optString("u"), o.optString("p"), o.optString("w"), o.optString("n"), o.optLong("c")).let { if (i >= 0) logins[i] = it else logins.add(it) } }
                "c" -> { val i = codes.indexOfFirst { it.id == id }
                    if (o == null) { if (i >= 0) binCodes.add(codes.removeAt(i) to now) } else codeOf(o.put("id", id)).let { if (i >= 0) codes[i] = it else codes.add(it) } }
                "p" -> { val i = keys.indexOfFirst { it.id == id }
                    if (o == null) { if (i >= 0) binKeys.add(keys.removeAt(i) to now) } else keyOf(o.put("id", id)).let { if (i >= 0) keys[i] = it else keys.add(it) } }
                "k" -> { val i = cards.indexOfFirst { it.id == id }
                    if (o == null) { if (i >= 0) binCards.add(cards.removeAt(i) to now) }
                    else Card.from(o.put("id", id)).let { c -> if (i >= 0) cards[i] = c.copy(pics = cards[i].pics, used = cards[i].used) else cards.add(c) } }
            }
        }
        val ok = store(ctx)
        PasskeyIndex.write(ctx, keys.toList())
        return ok
    }

    /** Moves logins and codes to „Gelöscht“ (re-check 12A); [restore] takes them back. */
    fun remove(ctx: Context, loginIds: Set<Long>, codeIds: Set<Long>) {
        val now = System.currentTimeMillis()
        binLogins.addAll(logins.filter { it.id in loginIds }.map { it to now })
        binCodes.addAll(codes.filter { it.id in codeIds }.map { it to now })
        logins.removeAll { it.id in loginIds }
        codes.removeAll { it.id in codeIds }
        store(ctx)
    }

    fun restore(ctx: Context, loginIds: Set<Long>, codeIds: Set<Long>) {
        binLogins.filter { it.first.id in loginIds }.forEach { (l, _) -> if (logins.none { it.id == l.id }) logins.add(l) }
        binCodes.filter { it.first.id in codeIds }.forEach { (c, _) -> if (codes.none { it.id == c.id }) codes.add(c) }
        binLogins.removeAll { it.first.id in loginIds }
        binCodes.removeAll { it.first.id in codeIds }
        store(ctx)
    }

    /** Deletes from „Gelöscht“ for good. */
    fun purge(ctx: Context, loginIds: Set<Long>, codeIds: Set<Long>) {
        binLogins.removeAll { it.first.id in loginIds }
        binCodes.removeAll { it.first.id in codeIds }
        store(ctx)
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

    fun base32(s: String): ByteArray = OtpImport.base32Decode(s)

    /** The code for [c] at [now] (ms), or null if the secret is broken. HOTP: the code of its current counter. */
    fun code(c: Code, now: Long = System.currentTimeMillis()): String? = runCatching {
        val counter = if (c.hotp) c.counter else now / 1000 / c.period.coerceAtLeast(1)
        OtpImport.hotp(base32(c.secret), counter, c.algo, c.digits)
    }.getOrNull()

    /** Seconds left until the code changes. */
    fun secondsLeft(c: Code, now: Long = System.currentTimeMillis()): Int = c.period - ((now / 1000) % c.period).toInt()

    /**
     * Reads an „otpauth://totp/Issuer:konto?secret=…&issuer=…“ link from a website's QR code, also counter codes
     * „otpauth://hotp/…&counter=…“ (features 19B). null = not such a code.
     */
    fun parseOtpAuth(raw: String): Code? = runCatching {
        val hotp = raw.startsWith("otpauth://hotp/", ignoreCase = true)
        if (!raw.startsWith("otpauth://totp/", ignoreCase = true) && !hotp) return null
        val u = Uri.parse(raw)
        val secret = u.getQueryParameter("secret")?.takeIf { it.isNotBlank() } ?: return null
        base32(secret)
        val label = Uri.decode(u.path?.trimStart('/') ?: "")
        val issuerQ = u.getQueryParameter("issuer").orEmpty()
        val (iss, acc) = if (':' in label) label.substringBefore(':').trim() to label.substringAfter(':').trim() else issuerQ to label.trim()
        Code(0, issuerQ.ifBlank { iss }.ifBlank { "Code" }, acc, secret.uppercase().filter { it != ' ' },
            u.getQueryParameter("digits")?.toIntOrNull() ?: 6, u.getQueryParameter("period")?.toIntOrNull()?.coerceIn(10, 300) ?: 30,
            u.getQueryParameter("algorithm") ?: "SHA1",
            hotp = hotp, counter = if (hotp) u.getQueryParameter("counter")?.toLongOrNull()?.coerceAtLeast(0) ?: 0L else 0L)
    }.getOrNull()

    // ------------------------------------------------------------------ matching for Autofill

    /** The host of a saved address („https://www.bank.de/login“ → „bank.de“), or the app package as typed; null = none. */
    fun hostOf(url: String): String? {
        val u = url.trim().lowercase()
        if (u.isEmpty()) return null
        val h = u.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':').removePrefix("www.")
        return h.ifBlank { null }
    }

    /**
     * Logins that fit an app ([pkg]) or website ([domain]) exactly (re-check 6A): the site's host is the saved host or a
     * subdomain of it („login.bank.de“ fits „bank.de“, „bank.de.evil.com“ does not); an app fits only its exact package.
     * In a browser the website counts, not the browser's package. Everything else goes through „Andere Zugangsdaten …“.
     */
    fun matching(pkg: String?, domain: String?): List<Login> {
        val d = domain?.lowercase()?.trim()?.removePrefix("www.")?.substringBefore(':').orEmpty()
        val p = pkg?.lowercase()?.trim().orEmpty()
        fun fits(l: Login): Boolean {
            val h = hostOf(l.url) ?: return false
            return if (d.isNotEmpty()) d == h || d.endsWith(".$h") else p.isNotEmpty() && h == p
        }
        return logins.filter { fits(it) }
    }
}
