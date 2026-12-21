package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Features 19A/19B: Google Authenticator export QR codes and HOTP. */
class OtpImportTest {
    @Test fun googleExampleExport() {
        // the example export of one TOTP account (secret „Hello!\xde\xad\xbe\xef“), batch id as a negative 64-bit varint
        val raw = "otpauth-migration://offline?data=CjEKCkhlbGxvId6tvu8SGEV4YW1wbGU6YWxpY2VAZ29vZ2xlLmNvbRoHRXhhbXBsZSABKAEwAhABGAEgACjr4JKK%2Bf%2F%2F%2F%2F8B"
        val b = OtpImport.parseMigration(raw)!!
        assertEquals(1, b.accounts.size)
        assertEquals(OtpImport.Account("JBSWY3DPEHPK3PXP", "Example", "alice@google.com"), b.accounts[0])
        assertEquals(0, b.index); assertEquals(1, b.size)
    }

    @Test fun twoAccountsHotpSha256EightDigits() {
        // built by hand: account 1 HOTP, SHA256, 8 digits, counter 42, issuer with umlaut; account 2 TOTP „GitHub:bob“ without issuer;
        // part 2 of 2; plus an unknown field 9 that is skipped
        val raw = "otpauth-migration://offline?data=CjoKFAECAwQFBgcICQoLDA0ODxAREhMUEhFhbGljZUBleGFtcGxlLmNvbRoHQmFuayDDhCACKAIwATgqCioKFDEyMzQ1Njc4OTAxMjM0NTY3ODkwEgpHaXRIdWI6Ym9iGgAgASgBMAIQARgCIAEoB0oDeHl6"
        val b = OtpImport.parseMigration(raw)!!
        assertEquals(listOf(
            OtpImport.Account("AEBAGBAFAYDQQCIKBMGA2DQPCAIREEYU", "Bank Ä", "alice@example.com", "SHA256", 8, hotp = true, counter = 42),
            OtpImport.Account("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ", "GitHub", "bob"),
        ), b.accounts)
        assertEquals(1, b.index); assertEquals(2, b.size)
    }

    @Test fun notAnExport() {
        assertNull(OtpImport.parseMigration("otpauth://totp/x?secret=JBSWY3DP"))
        assertNull(OtpImport.parseMigration("otpauth-migration://offline?data=%%%%"))
        assertNull(OtpImport.parseMigration("otpauth-migration://offline?data=CjEKCkhlbG"))
    }

    @Test fun hotpRfc4226() {
        // RFC 4226 appendix D
        val key = "12345678901234567890".toByteArray()
        val want = listOf("755224", "287082", "359152", "969429", "338314", "254676", "287922", "162583", "399871", "520489")
        want.forEachIndexed { i, c -> assertEquals(c, OtpImport.hotp(key, i.toLong())) }
        // RFC 6238: SHA1, 8 digits, T = 59 s → counter 1
        assertEquals("94287082", OtpImport.hotp(key, 1, "SHA1", 8))
    }

    @Test fun base32RoundTrip() {
        val b = byteArrayOf(0, 1, 2, -1, -128, 127, 55)
        assertEquals(b.toList(), OtpImport.base32Decode(OtpImport.base32(b)).toList())
        assertEquals("JBSWY3DP", OtpImport.base32("Hello".toByteArray()))
        assertEquals("a+b/c=", OtpImport.percentDecode("a+b%2Fc%3D"))
    }
}
