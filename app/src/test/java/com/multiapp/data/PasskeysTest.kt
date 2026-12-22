package com.multiapp.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

class PasskeysTest {
    private val site = Passkeys.Caller("https://login.example.com", true, "com.android.chrome")
    private val app = Passkeys.Caller(Passkeys.appOrigin(byteArrayOf(1, 2, 3)), false, "com.example.app")
    private fun ask(rp: String? = "example.com", not: String = "", alg: Int = -7) =
        """{"rp":{"name":"Beispiel"${if (rp != null) ",\"id\":\"$rp\"" else ""}},"user":{"id":"dXNlcg","name":"patsch","displayName":"P"},"challenge":"YS9i_-","pubKeyCredParams":[{"type":"public-key","alg":-257},{"type":"public-key","alg":$alg}],"excludeCredentials":[$not]}"""

    private fun kind(f: () -> Unit) = assertThrows(Passkeys.Refused::class.java) { f() }.kind

    /** What a website does with both answers. */
    private fun signIn(c: Passkeys.Caller, hash: ByteArray?) {
        val m = Passkeys.create(ask(), c, hash, emptyList(), 5)
        val r = JSONObject(m.response).getJSONObject("response")
        val auth = Passkeys.unb64(r.getString("authenticatorData"))
        assertEquals("example.com", m.key.rp); assertEquals("patsch", m.key.user)
        assertTrue(Passkeys.sha("example.com".toByteArray()).contentEquals(auth.copyOf(32)))
        assertEquals(0x5d, auth[32].toInt()); assertEquals(32 + 1 + 4 + 16 + 2 + 16 + 77, auth.size)
        val att = Passkeys.unb64(r.getString("attestationObject"))
        // map(3), "fmt" "none", "attStmt" {}, "authData" bytes(148)
        assertEquals("a363666d74646e6f6e656761747453746d74a068617574684461746158" + "%02x".format(auth.size), att.copyOf(att.size - auth.size).joinToString("") { "%02x".format(it) })
        val pub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Passkeys.unb64(r.getString("publicKey"))))
        val g = JSONObject(Passkeys.sign("""{"challenge":"YS9i_-","rpId":"example.com"}""", c, hash, m.key))
        assertEquals(m.key.cred, g.getString("id"))
        val s = g.getJSONObject("response"); assertEquals("dXNlcg", s.getString("userHandle"))
        val a2 = Passkeys.unb64(s.getString("authenticatorData")); assertEquals(37, a2.size); assertEquals(0x1d, a2[32].toInt())
        val client = Passkeys.unb64(s.getString("clientDataJSON"))
        assertTrue(Signature.getInstance("SHA256withECDSA").run { initVerify(pub); update(a2); update(hash ?: Passkeys.sha(client)); verify(Passkeys.unb64(s.getString("signature"))) })
        if (hash == null) assertEquals("""{"type":"webauthn.get","challenge":"YS9i_-","origin":"${c.origin}","crossOrigin":false,"androidPackageName":"com.example.app"}""", String(client))
    }
    @Test fun browser() = signIn(site, Passkeys.sha("x".toByteArray()))
    @Test fun nativeApp() = signIn(app, null)

    @Test fun refuses() {
        assertEquals("NotSupportedError", kind { Passkeys.create(ask(alg = -8), site, null, emptyList()) })
        val k = Passkeys.create(ask(), site, null, emptyList()).key
        assertEquals("InvalidStateError", kind { Passkeys.create(ask(not = """{"type":"public-key","id":"${k.cred}"}"""), site, null, listOf(k)) })
        assertEquals("SecurityError", kind { Passkeys.create(ask("bank.de"), site, null, emptyList()) })
        assertEquals("SecurityError", kind { Passkeys.create(ask("com"), site, null, emptyList()) })
        assertEquals("SecurityError", kind { Passkeys.create(ask("ample.com"), site, null, emptyList()) })
        assertEquals("SecurityError", kind { Passkeys.sign("""{"challenge":"YQ","rpId":"login.example.com"}""", site, null, k) })
        assertEquals("SecurityError", kind { Passkeys.create(ask(null), app, null, emptyList()) })
        assertEquals("login.example.com", Passkeys.create(ask(null), site, null, emptyList()).key.rp)
    }
    @Test fun hosts() {
        assertEquals("a.de", Passkeys.originHost("https://a.de:8443")); assertNull(Passkeys.originHost("http://a.de")); assertEquals("localhost", Passkeys.originHost("http://localhost:3000"))
    }
    @Test fun picksTheRightOnes() {
        val a = Passkeys.create(ask(), site, null, emptyList()).key; val b = Passkeys.create(ask(), site, null, emptyList()).key; val o = b.copy(rp = "bank.de")
        assertEquals(listOf(a, b), Passkeys.fitting(listOf(a, b, o), "example.com", """{"allowCredentials":[]}"""))
        assertEquals(listOf(b), Passkeys.fitting(listOf(a, b, o), "example.com", """{"allowCredentials":[{"id":"${b.cred}="}]}"""))
    }
    @Test fun browsers() {
        assertTrue(Passkeys.trusted("com.android.chrome", true, null)); assertTrue(Passkeys.trusted("org.mozilla.firefox", false, "com.android.vending"))
        assertFalse(Passkeys.trusted("org.mozilla.firefox", false, "com.android.chrome")); assertFalse(Passkeys.trusted("com.evil", true, null))
        val i = JSONObject(Passkeys.allowlist("p.q", listOf(byteArrayOf(1)))).getJSONArray("apps").getJSONObject(0).getJSONObject("info")
        assertEquals("p.q", i.getString("package_name")); assertEquals(95, i.getJSONArray("signatures").getJSONObject(0).getString("cert_fingerprint_sha256").length)
        assertEquals(43, Base64.getUrlEncoder().withoutPadding().encodeToString(Passkeys.sha(byteArrayOf(1))).length)
    }
}
