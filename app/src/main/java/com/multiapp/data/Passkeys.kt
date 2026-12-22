package com.multiapp.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64

/**
 * Passkeys kept in the Tresor (long-run 12C): makes one for a site and signs in with it, as WebAuthn wants it.
 * Pure (no Android), unit-tested. The private key only ever lives in the encrypted secrets.bin.
 */
object Passkeys {
    data class Passkey(
        val id: Long, /** the site it belongs to, "github.com" */ val rp: String, val rpName: String,
        val user: String, /** base64url */ val userId: String, /** base64url */ val cred: String,
        /** PKCS8, base64 */ val key: String, val made: Long,
    )

    /** The site asks for something that isn't possible here; [kind] is the WebAuthn name of the problem. */
    class Refused(val kind: String, msg: String) : Exception(msg)

    /** Who asks: a browser hands over the website ([web] = its origin), everything else is an app with its own origin. */
    class Caller(val origin: String, val web: Boolean, val pkg: String)

    private val enc = Base64.getUrlEncoder().withoutPadding()
    fun b64(b: ByteArray): String = enc.encodeToString(b)
    fun unb64(s: String): ByteArray = Base64.getUrlDecoder().decode(s.trimEnd('='))
    fun sha(b: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(b)

    /** The origin of an app: the fingerprint of the certificate it is signed with. */
    fun appOrigin(cert: ByteArray): String = "android:apk-key-hash:" + b64(sha(cert))

    /** "https://login.github.com:443" → "login.github.com"; null for anything but https (and localhost). */
    fun originHost(origin: String): String? {
        val o = origin.lowercase()
        val rest = when { o.startsWith("https://") -> o.removePrefix("https://"); o.startsWith("http://localhost") -> o.removePrefix("http://"); else -> return null }
        return rest.substringBefore('/').substringBefore(':').trimEnd('.').ifBlank { null }
    }

    /**
     * The site a request is for. A website may only ask for itself or the domain above it, never for a bare ending like
     * „com“; the browser checks this too, this is the second lock.
     */
    fun rpOf(asked: String?, c: Caller): String {
        val host = if (c.web) originHost(c.origin) ?: throw Refused("SecurityError", "Die Seite ist nicht sicher verbunden") else null
        val rp = asked?.trim()?.lowercase()?.trimEnd('.')?.ifBlank { null } ?: host ?: throw Refused("SecurityError", "Die App sagt nicht, für welche Seite")
        if (host != null && host != rp && !(host.endsWith(".$rp") && '.' in rp)) throw Refused("SecurityError", "$host darf keinen Passkey für $rp verlangen")
        return rp
    }

    fun rpOfCreate(json: String, c: Caller) = rpOf(JSONObject(json).optJSONObject("rp")?.let { if (it.isNull("id")) null else it.optString("id") }, c)
    fun rpOfGet(json: String, c: Caller) = rpOf(JSONObject(json).let { if (it.isNull("rpId")) null else it.optString("rpId") }, c)

    /** The site a sign-in asks for before anything is checked (only to decide whether to offer something). */
    fun askedRp(json: String): String? = runCatching { JSONObject(json).optString("rpId").trim().lowercase().ifBlank { null } }.getOrNull()

    private fun ids(json: String, list: String): Set<String> {
        val a = JSONObject(json).optJSONArray(list) ?: return emptySet()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("id")?.trimEnd('=')?.ifBlank { null } }.toSet()
    }
    /** Passkeys the site names for this sign-in (empty = any of this site). */
    fun allowed(json: String) = ids(json, "allowCredentials")

    fun fitting(all: List<Passkey>, rp: String, json: String): List<Passkey> {
        val only = allowed(json)
        return all.filter { it.rp == rp && (only.isEmpty() || it.cred in only) }
    }

    // ---------------------------------------------------------------- CBOR, only what is needed

    private fun ByteArrayOutputStream.head(major: Int, n: Int) {
        val m = major shl 5
        when {
            n < 24 -> write(m or n)
            n < 256 -> { write(m or 24); write(n) }
            else -> { write(m or 25); write(n shr 8); write(n and 255) }
        }
    }
    private fun ByteArrayOutputStream.int(v: Int) = if (v >= 0) head(0, v) else head(1, -1 - v)
    private fun ByteArrayOutputStream.bytes(b: ByteArray) { head(2, b.size); write(b, 0, b.size) }
    private fun ByteArrayOutputStream.text(s: String) { val b = s.toByteArray(); head(3, b.size); write(b, 0, b.size) }

    private fun fixed(n: BigInteger): ByteArray {
        val b = n.toByteArray()
        return ByteArray(32).also { out -> val l = minOf(32, b.size); b.copyInto(out, 32 - l, b.size - l) }
    }

    /** ES256 public key as a COSE key. */
    fun cose(k: ECPublicKey): ByteArray = ByteArrayOutputStream().apply {
        head(5, 5); int(1); int(2); int(3); int(-7); int(-1); int(1); int(-2); bytes(fixed(k.w.affineX)); int(-3); bytes(fixed(k.w.affineY))
    }.toByteArray()

    /** Flags: the person was there and confirmed it, and the key can be in a backup. */
    private const val FLAGS = 0x01 or 0x04 or 0x08 or 0x10

    /** The signature counter stays 0: the same key can live on two phones, a counter would look like a stolen copy. */
    fun authData(rp: String, cred: ByteArray? = null, pub: ECPublicKey? = null): ByteArray = ByteArrayOutputStream().apply {
        write(sha(rp.toByteArray()), 0, 32)
        write(if (cred != null) FLAGS or 0x40 else FLAGS)
        repeat(4) { write(0) }
        if (cred != null && pub != null) {
            repeat(16) { write(0) }
            write(cred.size shr 8); write(cred.size and 255); write(cred, 0, cred.size)
            val c = cose(pub); write(c, 0, c.size)
        }
    }.toByteArray()

    private fun clientData(type: String, challenge: String, c: Caller): ByteArray {
        // written by hand: the order counts and "/" must not become "\/"
        fun q(s: String) = JSONObject.quote(s).replace("\\/", "/")
        return ("{\"type\":${q(type)},\"challenge\":${q(challenge)},\"origin\":${q(c.origin)},\"crossOrigin\":false" +
            (if (c.web) "" else ",\"androidPackageName\":${q(c.pkg)}") + "}").toByteArray()
    }

    class Made(val key: Passkey, val response: String)

    /** Makes a new passkey for [json] (PublicKeyCredentialCreationOptions). [hash] comes from browsers, which build the client data themselves. */
    fun create(json: String, c: Caller, hash: ByteArray?, have: List<Passkey>, now: Long = System.currentTimeMillis()): Made {
        val o = JSONObject(json)
        val rp = rpOfCreate(json, c)
        val algs = o.optJSONArray("pubKeyCredParams")
        if (algs != null && algs.length() > 0 && (0 until algs.length()).none { algs.optJSONObject(it)?.optInt("alg") == -7 })
            throw Refused("NotSupportedError", "Die Seite verlangt ein Verfahren, das es hier nicht gibt")
        val not = ids(json, "excludeCredentials")
        if (have.any { it.rp == rp && it.cred in not }) throw Refused("InvalidStateError", "Für dieses Konto gibt es schon einen Passkey im Tresor")
        val u = o.getJSONObject("user")
        val g = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val pub = g.public as ECPublicKey
        val cred = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val auth = authData(rp, cred, pub)
        val att = ByteArrayOutputStream().apply {
            head(5, 3); text("fmt"); text("none"); text("attStmt"); head(5, 0); text("authData"); bytes(auth)
        }.toByteArray()
        val client = if (hash != null) "{}".toByteArray() else clientData("webauthn.create", o.getString("challenge"), c)
        val id = b64(cred)
        val r = JSONObject().put("id", id).put("rawId", id).put("type", "public-key").put("authenticatorAttachment", "platform")
            .put("response", JSONObject().put("clientDataJSON", b64(client)).put("attestationObject", b64(att)).put("authenticatorData", b64(auth))
                .put("publicKeyAlgorithm", -7).put("publicKey", b64(pub.encoded)).put("transports", JSONArray(listOf("internal"))))
            .put("clientExtensionResults", JSONObject().put("credProps", JSONObject().put("rk", true)))
        val name = u.optString("name").ifBlank { u.optString("displayName") }
        val k = Passkey(0, rp, o.optJSONObject("rp")?.optString("name").orEmpty().ifBlank { rp }, name, u.getString("id").trimEnd('='), id,
            Base64.getEncoder().encodeToString(g.private.encoded), now)
        return Made(k, r.toString())
    }

    /** Signs in with [k] for [json] (PublicKeyCredentialRequestOptions). */
    fun sign(json: String, c: Caller, hash: ByteArray?, k: Passkey): String {
        val rp = rpOfGet(json, c)
        if (k.rp != rp) throw Refused("SecurityError", "Dieser Passkey gehört zu ${k.rp}")
        val auth = authData(rp)
        val client = if (hash != null) "{}".toByteArray() else clientData("webauthn.get", JSONObject(json).getString("challenge"), c)
        val priv = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(k.key)))
        val sig = Signature.getInstance("SHA256withECDSA").run { initSign(priv); update(auth); update(hash ?: sha(client)); sign() }
        return JSONObject().put("id", k.cred).put("rawId", k.cred).put("type", "public-key").put("authenticatorAttachment", "platform")
            .put("response", JSONObject().put("clientDataJSON", b64(client)).put("authenticatorData", b64(auth)).put("signature", b64(sig)).put("userHandle", k.userId))
            .put("clientExtensionResults", JSONObject()).toString()
    }

    // ---------------------------------------------------------------- browsers

    /**
     * Browsers that may name a website. A program with one of these names counts only when it was on the phone from the
     * start or came from an app shop, so a look-alike file can't pretend to be one.
     */
    val BROWSERS = setOf("com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.google.android.apps.chrome", "org.mozilla.firefox", "org.mozilla.firefox_beta", "org.mozilla.fenix",
        "org.mozilla.focus", "org.mozilla.klar", "org.mozilla.fennec_fdroid", "com.sec.android.app.sbrowser", "com.sec.android.app.sbrowser.beta", "com.microsoft.emmx", "com.brave.browser", "com.brave.browser_beta",
        "com.opera.browser", "com.opera.mini.native", "com.vivaldi.browser", "com.duckduckgo.mobile.android", "com.ecosia.android", "com.kagi.orion", "org.cromite.cromite", "com.google.android.gms")
    val SHOPS = setOf("com.android.vending", "com.sec.android.app.samsungapps", "com.huawei.appmarket", "com.xiaomi.mipicks", "com.amazon.venezia", "org.fdroid.fdroid", "com.aurora.store")

    fun trusted(pkg: String, preinstalled: Boolean, from: String?) = pkg in BROWSERS && (preinstalled || from in SHOPS)

    /** The list Android's helper wants to see before it hands over the website: just this browser with its own certificates. */
    fun allowlist(pkg: String, certs: List<ByteArray>): String = JSONObject().put("apps", JSONArray().put(JSONObject().put("type", "android").put("info",
        JSONObject().put("package_name", pkg).put("signatures", JSONArray(certs.map { c ->
            JSONObject().put("build", "release").put("cert_fingerprint_sha256", sha(c).joinToString(":") { "%02X".format(it) })
        }))))).toString()
}
