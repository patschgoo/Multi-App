package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class PwImportTest {
    private fun line(e: PwImport.Entry) = listOf(e.site, e.user, e.pw, e.url, e.note).joinToString("|")

    @Test fun google() {
        val h = PwImport.read("name,url,username,password,note\ngithub.com,https://github.com/login,patsch,\"a,b\"\"c\",\n,android://abc==@com.spotify.music/,me@x.de,pw1234,\nleer.de,https://leer.de,ich,,\n".toByteArray())
        assertEquals("Google", h.from); assertEquals(1, h.skipped)
        assertEquals(listOf("github.com|patsch|a,b\"c|https://github.com/login|", "com.spotify.music|me@x.de|pw1234|com.spotify.music|"), h.entries.map(::line))
    }
    @Test fun bitwardenCsv() {
        val h = PwImport.read("folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp\n,,login,Bank,\"Zeile 1\nZeile 2\",,0,https://bank.de,0815,geheim,JBSWY3DPEHPK3PXP\n,,note,Zettel,text,,0,,,,\n".toByteArray())
        assertEquals("Bitwarden", h.from); assertEquals("Bank|0815|geheim|https://bank.de|Zeile 1\nZeile 2", line(h.entries.single())); assertEquals("JBSWY3DPEHPK3PXP", h.entries[0].otp); assertEquals(1, h.skipped)
    }
    @Test fun bitwardenJson() {
        val h = PwImport.read("""{"encrypted":false,"folders":[],"items":[{"type":1,"name":"Netflix","notes":null,"login":{"uris":[{"match":null,"uri":"androidapp://com.netflix.mediaclient"}],"username":"familie","password":"p w","totp":null}},{"type":3,"name":"Karte"}]}""".toByteArray())
        assertEquals("Netflix|familie|p w|com.netflix.mediaclient|", line(h.entries.single())); assertEquals(1, h.skipped)
    }
    @Test fun otherColumns() = assertEquals("example.com|u|p|https://example.com|", line(PwImport.read("\uFEFF\"url\";\"username\";\"password\"\n\"https://example.com\";\"u\";\"p\"".toByteArray()).entries.single()))
    @Test fun saysWhyNot() {
        assertTrue(assertThrows(PwImport.Unreadable::class.java) { PwImport.read("{\"encrypted\":true}".toByteArray()) }.message!!.contains("verschlüsselt"))
        assertThrows(PwImport.Unreadable::class.java) { PwImport.read("a,b\n1,2".toByteArray()) }
    }
    private fun kdbx() = javaClass.classLoader!!.getResourceAsStream("pwtest.kdbx")!!.readBytes()
    @Test fun keepass() {
        val h = Kdbx.read(kdbx(), "geheim ü")
        assertEquals(listOf("Sparkasse|0815|Sommer!2024|https://www.sparkasse.de/login|Zeile 1\nZeile 2", "GitHub|patsch|x&<y>\"ä€|github.com|"), h.entries.map(::line))
        assertEquals(1, h.skipped); assertTrue(h.entries[1].otp.startsWith("otpauth://"))
    }
    @Test fun keepassWrongPassword() { assertThrows(Kdbx.WrongPassword::class.java) { Kdbx.read(kdbx(), "falsch") } }

    @Test fun check() {
        val r = PwCheck.check(listOf(1L to "Kx7!pQ2v#mZ9", 2L to "Kx7!pQ2v#mZ9", 3L to "kurz1", 4L to "tB4&wR8*nL1$", 5L to "passwort1234", 6L to "123456789012"))
        assertEquals(setOf(1L, 2L), r.reused); assertEquals(setOf(3L, 5L, 6L), r.weak); assertEquals(1, r.fine)
    }
}
