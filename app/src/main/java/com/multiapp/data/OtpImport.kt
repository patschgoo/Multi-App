package com.multiapp.data

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Features 19A/19B, pure (no Android) so it is unit-tested: the export QR codes of Google Authenticator
 * („otpauth-migration://offline?data=…“, a base64 protobuf MigrationPayload, all offline) and HOTP / TOTP codes.
 */
object OtpImport {
    /** One account from an export; [secret] in base32 as the Tresor keeps it. */
    data class Account(
        val secret: String, val issuer: String, val account: String,
        val algo: String = "SHA1", val digits: Int = 6, val hotp: Boolean = false, val counter: Long = 0,
    )

    /** The accounts of one export QR code; Google Authenticator splits big exports into [size] codes (this is number [index] + 1). */
    data class Batch(val accounts: List<Account>, val index: Int = 0, val size: Int = 1)

    fun isMigration(raw: String) = raw.trim().startsWith("otpauth-migration://", ignoreCase = true)

    /** Reads an export QR code; null = not such a code or broken. Accounts without a secret are left out. */
    fun parseMigration(raw: String): Batch? = runCatching {
        val t = raw.trim()
        if (!isMigration(t)) return null
        val q = t.substringAfter('?', "")
        val data = q.split('&').firstOrNull { it.startsWith("data=") }?.removePrefix("data=") ?: return null
        val b64 = percentDecode(data).replace(' ', '+').replace('-', '+').replace('_', '/').filter { !it.isWhitespace() }
        val bytes = java.util.Base64.getDecoder().decode(b64 + "=".repeat((4 - b64.length % 4) % 4))
        val out = mutableListOf<Account>()
        var index = 0; var size = 1
        Proto(bytes).fields { no, v ->
            when (no) {
                1 -> (v as? ByteArray)?.let { account(it) }?.let { out += it }
                3 -> (v as? Long)?.let { size = it.toInt().coerceAtLeast(1) }
                4 -> (v as? Long)?.let { index = it.toInt().coerceAtLeast(0) }
            }
        }
        Batch(out, index, size)
    }.getOrNull()

    private fun account(b: ByteArray): Account? {
        var secret: ByteArray? = null; var name = ""; var issuer = ""
        var algo = 1L; var digits = 1L; var type = 2L; var counter = 0L
        Proto(b).fields { no, v ->
            when (no) {
                1 -> secret = v as? ByteArray
                2 -> name = (v as? ByteArray)?.toString(Charsets.UTF_8).orEmpty()
                3 -> issuer = (v as? ByteArray)?.toString(Charsets.UTF_8).orEmpty()
                4 -> algo = v as? Long ?: 1L
                5 -> digits = v as? Long ?: 1L
                6 -> type = v as? Long ?: 2L
                7 -> counter = v as? Long ?: 0L
            }
        }
        val s = secret?.takeIf { it.isNotEmpty() } ?: return null
        // the name is often „Issuer:konto“
        val acc = if (':' in name && (issuer.isBlank() || name.substringBefore(':').trim() == issuer.trim())) name.substringAfter(':').trim() else name.trim()
        val iss = issuer.trim().ifBlank { if (':' in name) name.substringBefore(':').trim() else "" }
        return Account(
            secret = base32(s), issuer = iss.ifBlank { "Code" }, account = acc,
            algo = when (algo) { 2L -> "SHA256"; 3L -> "SHA512"; 4L -> "MD5"; else -> "SHA1" },
            digits = if (digits == 2L) 8 else 6,
            hotp = type == 1L, counter = counter.coerceAtLeast(0),
        )
    }

    /** %XX → bytes (UTF-8); a „+“ stays a „+“ (it is part of base64, not a space). */
    fun percentDecode(s: String): String {
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '%' && i + 2 < s.length) {
                val h = s.substring(i + 1, i + 3).toIntOrNull(16)
                if (h != null) { out.write(h); i += 3; continue }
            }
            out.write(ch.toString().toByteArray(Charsets.UTF_8))
            i++
        }
        return out.toString("UTF-8")
    }

    private const val B32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    /** Bytes as base32 without padding (as otpauth links write secrets). */
    fun base32(b: ByteArray): String {
        val sb = StringBuilder()
        var buf = 0; var bits = 0
        for (x in b) {
            buf = (buf shl 8) or (x.toInt() and 0xff); bits += 8
            while (bits >= 5) { sb.append(B32[(buf shr (bits - 5)) and 31]); bits -= 5 }
        }
        if (bits > 0) sb.append(B32[(buf shl (5 - bits)) and 31])
        return sb.toString()
    }

    fun base32Decode(s: String): ByteArray {
        val clean = s.uppercase().filter { it != ' ' && it != '=' && it != '-' }
        val out = java.io.ByteArrayOutputStream()
        var buf = 0; var bits = 0
        for (ch in clean) {
            val v = B32.indexOf(ch)
            require(v >= 0) { "Ungültiger Schlüssel" }
            buf = (buf shl 5) or v; bits += 5
            if (bits >= 8) { out.write((buf shr (bits - 8)) and 0xFF); bits -= 8 }
        }
        return out.toByteArray()
    }

    /** RFC 4226: the code for [counter] (TOTP is this with counter = time / period). */
    fun hotp(key: ByteArray, counter: Long, algo: String = "SHA1", digits: Int = 6): String {
        val msg = ByteArray(8) { i -> (counter ushr (8 * (7 - i))).toByte() }
        val alg = when (algo.uppercase()) { "SHA256" -> "HmacSHA256"; "SHA512" -> "HmacSHA512"; else -> "HmacSHA1" }
        val h = Mac.getInstance(alg).apply { init(SecretKeySpec(key, alg)) }.doFinal(msg)
        val o = h[h.size - 1].toInt() and 0x0f
        val bin = ((h[o].toInt() and 0x7f) shl 24) or ((h[o + 1].toInt() and 0xff) shl 16) or ((h[o + 2].toInt() and 0xff) shl 8) or (h[o + 3].toInt() and 0xff)
        val d = digits.coerceIn(6, 8)
        var p = 1; repeat(d) { p *= 10 }
        return (bin % p).toString().padStart(d, '0')
    }

    /** A tiny protobuf reader: varints (as Long), length-delimited fields (as ByteArray); 32/64-bit fields are skipped. */
    private class Proto(val b: ByteArray) {
        var p = 0
        fun varint(): Long {
            var r = 0L; var shift = 0
            while (true) {
                require(p < b.size && shift < 64) { "kaputt" }
                val x = b[p++].toInt() and 0xff
                r = r or ((x and 0x7f).toLong() shl shift)
                if (x and 0x80 == 0) return r
                shift += 7
            }
        }
        fun fields(on: (Int, Any) -> Unit) {
            while (p < b.size) {
                val key = varint()
                val no = (key ushr 3).toInt(); val wt = (key and 7).toInt()
                when (wt) {
                    0 -> on(no, varint())
                    1 -> { require(p + 8 <= b.size) { "kaputt" }; p += 8 }
                    2 -> {
                        val n = varint()
                        require(n >= 0 && p + n <= b.size) { "kaputt" }
                        val v = b.copyOfRange(p, p + n.toInt()); p += n.toInt(); on(no, v)
                    }
                    5 -> { require(p + 4 <= b.size) { "kaputt" }; p += 4 }
                    else -> throw IllegalArgumentException("kaputt")
                }
            }
        }
    }
}
