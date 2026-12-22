package com.multiapp.data

import org.bouncycastle.crypto.engines.ChaCha7539Engine
import org.bouncycastle.crypto.engines.Salsa20Engine
import org.bouncycastle.crypto.engines.TwofishEngine
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.modes.CBCBlockCipher
import org.bouncycastle.crypto.paddings.PaddedBufferedBlockCipher
import org.bouncycastle.crypto.params.Argon2Parameters
import org.bouncycastle.crypto.params.KeyParameter
import org.bouncycastle.crypto.params.ParametersWithIV
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Base64
import java.util.zip.GZIPInputStream
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Reads KeePass databases (.kdbx, versions 3.1 and 4) with their password (picked 12A). Only reading. Unit-tested. */
object Kdbx {
    class WrongPassword : Exception("Das Passwort stimmt nicht (Datenbanken mit Schlüsseldatei gehen nicht).")

    fun isKdbx(b: ByteArray) = b.size > 12 && le(b).int == 0x9AA2D903.toInt() && ByteBuffer.wrap(b, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int == 0xB54BFB67.toInt()

    private fun le(b: ByteArray) = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
    private fun sha(vararg b: ByteArray) = MessageDigest.getInstance("SHA-256").also { d -> b.forEach(d::update) }.digest()
    private fun sha512(vararg b: ByteArray) = MessageDigest.getInstance("SHA-512").also { d -> b.forEach(d::update) }.digest()
    private fun hmac(key: ByteArray, vararg b: ByteArray) = Mac.getInstance("HmacSHA256").also { m -> m.init(SecretKeySpec(key, "HmacSHA256")); b.forEach(m::update) }.doFinal()
    private fun bytes(v: Long, n: Int) = ByteArray(n) { (v shr (8 * it)).toByte() }
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    private const val AES = "31c1f2e6bf714350be5805216afc5aff"
    private const val CHACHA = "d6038a2b8b6f4cb5a524339a31dbb59a"
    private const val TWOFISH = "ad68f29f576f4bb9a36ad47af965346c"
    private const val KDF_AES3 = "c9d9f39a628a4460bf740d08c18a4fea"
    private const val KDF_AES4 = "7c02bb8279a74ac0927d114a00648238"
    private const val KDF_ARGON2D = "ef636ddf8c29444b91f7a9a403e30a0c"
    private const val KDF_ARGON2ID = "9e298b1956db4773b23dfc3ec6f0a1e6"

    fun read(b: ByteArray, password: String): PwImport.Haul {
        if (!isKdbx(b)) throw PwImport.Unreadable("Das ist keine KeePass-Datenbank (.kdbx).")
        try { return entries(open(b, password)) }
        catch (e: WrongPassword) { throw e }
        catch (e: PwImport.Unreadable) { throw e }
        catch (e: Exception) { throw PwImport.Unreadable("Diese KeePass-Datenbank lässt sich nicht lesen.") }
    }

    /** the XML inside, and the stream that hides the passwords in it */
    private class Opened(val xml: ByteArray, val unhide: (ByteArray) -> ByteArray)

    private fun open(b: ByteArray, password: String): Opened {
        val buf = le(b); buf.position(8)
        val minor = buf.short; val major = buf.short.toInt()
        if (major !in 3..4) throw PwImport.Unreadable("Diese Version von KeePass kann Multi-App nicht lesen (${major}.$minor).")
        val f = HashMap<Int, ByteArray>()
        while (true) {
            val id = buf.get().toInt()
            val n = if (major >= 4) buf.int else buf.short.toInt() and 0xffff
            val v = ByteArray(n).also { buf.get(it) }
            f[id] = v
            if (id == 0) break
        }
        val header = b.copyOf(buf.position())
        val composite = sha(sha(password.toByteArray()))
        val seed = f.getValue(4); val iv = f.getValue(7)
        val master = if (major == 3) aesKdf(composite, f.getValue(5), le(f.getValue(6)).long) else kdf4(composite, variants(f.getValue(11)))
        val key = sha(seed, master)
        val gzip = le(f.getValue(3)).int == 1
        if (major == 3) {
            val plain = runCatching { decrypt(hex(f.getValue(2)), key, iv, b.copyOfRange(buf.position(), b.size)) }.getOrElse { throw WrongPassword() }
            if (!plain.copyOf(32).contentEquals(f.getValue(9))) throw WrongPassword()
            // blocks: number, hash, size, content
            val out = ByteArrayOutputStream(); val p = le(plain); p.position(32)
            while (true) { p.int; p.position(p.position() + 32); val n = p.int; if (n == 0) break; out.write(ByteArray(n).also { p.get(it) }) }
            return Opened(unzip(out.toByteArray(), gzip), stream(le(f.getValue(10)).int, f.getValue(8)))
        }
        val hash = ByteArray(32).also { buf.get(it) }; val mac = ByteArray(32).also { buf.get(it) }
        if (!hash.contentEquals(sha(header))) throw PwImport.Unreadable("Die KeePass-Datenbank ist beschädigt.")
        val macBase = sha512(seed, master, byteArrayOf(1))
        fun blockKey(i: Long) = sha512(bytes(i, 8), macBase)
        if (!mac.contentEquals(hmac(blockKey(-1), header))) throw WrongPassword()
        val enc = ByteArrayOutputStream()
        var i = 0L
        while (true) {
            val m = ByteArray(32).also { buf.get(it) }; val n = buf.int
            val block = ByteArray(n).also { buf.get(it) }
            if (!m.contentEquals(hmac(blockKey(i), bytes(i, 8), bytes(n.toLong(), 4), block))) throw PwImport.Unreadable("Die KeePass-Datenbank ist beschädigt.")
            if (n == 0) break
            enc.write(block); i++
        }
        val plain = le(unzip(decrypt(hex(f.getValue(2)), key, iv, enc.toByteArray()), gzip))
        var sid = 0; var skey = ByteArray(0)
        while (true) {
            val id = plain.get().toInt(); val v = ByteArray(plain.int).also { plain.get(it) }
            when (id) { 1 -> sid = le(v).int; 2 -> skey = v }
            if (id == 0) break
        }
        return Opened(ByteArray(plain.remaining()).also { plain.get(it) }, stream(sid, skey))
    }

    private fun unzip(b: ByteArray, gzip: Boolean) = if (gzip) GZIPInputStream(ByteArrayInputStream(b)).use { it.readBytes() } else b

    private fun aesKdf(composite: ByteArray, seed: ByteArray, rounds: Long): ByteArray {
        val c = Cipher.getInstance("AES/ECB/NoPadding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(seed, "AES")) }
        var k = composite.copyOf()
        val next = ByteArray(32)
        for (r in 0 until rounds) { c.update(k, 0, 32, next, 0); next.copyInto(k) }
        k = sha(k)
        return k
    }

    /** KeePass 4 keeps the settings of the key as name → value. */
    private fun variants(b: ByteArray): Map<String, ByteArray> {
        val p = le(b); p.short
        val out = HashMap<String, ByteArray>()
        while (true) {
            if (p.get().toInt() == 0) break
            val k = String(ByteArray(p.int).also { p.get(it) }); out[k] = ByteArray(p.int).also { p.get(it) }
        }
        return out
    }

    private fun kdf4(composite: ByteArray, v: Map<String, ByteArray>): ByteArray {
        fun num(k: String) = v.getValue(k).let { if (it.size == 8) le(it).long else le(it).int.toLong() }
        return when (val id = hex(v.getValue("\$UUID"))) {
            KDF_AES3, KDF_AES4 -> aesKdf(composite, v.getValue("S"), num("R"))
            KDF_ARGON2D, KDF_ARGON2ID -> {
                val memory = num("M") / 1024
                if (memory > 512 * 1024) throw PwImport.Unreadable("Diese Datenbank braucht zum Öffnen mehr Speicher, als eine App am Handy bekommt. Stelle in KeePass weniger als 512 MB ein (Datenbank › Sicherheit).")
                val p = Argon2Parameters.Builder(if (id == KDF_ARGON2D) Argon2Parameters.ARGON2_d else Argon2Parameters.ARGON2_id)
                    .withVersion(num("V").toInt()).withSalt(v.getValue("S")).withIterations(num("I").toInt()).withMemoryAsKB(memory.toInt()).withParallelism(num("P").toInt())
                    .apply { v["K"]?.let { withSecret(it) }; v["A"]?.let { withAdditional(it) } }.build()
                ByteArray(32).also { Argon2BytesGenerator().apply { init(p) }.generateBytes(composite, it) }
            }
            else -> throw PwImport.Unreadable("Diese Art von KeePass-Schlüssel kennt Multi-App nicht.")
        }
    }

    private fun decrypt(cipher: String, key: ByteArray, iv: ByteArray, data: ByteArray): ByteArray = when (cipher) {
        AES -> Cipher.getInstance("AES/CBC/PKCS5Padding").apply { init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv)) }.doFinal(data)
        CHACHA -> ByteArray(data.size).also { ChaCha7539Engine().apply { init(false, ParametersWithIV(KeyParameter(key), iv)) }.processBytes(data, 0, data.size, it, 0) }
        TWOFISH -> PaddedBufferedBlockCipher(CBCBlockCipher.newInstance(TwofishEngine())).run {
            init(false, ParametersWithIV(KeyParameter(key), iv))
            val out = ByteArray(getOutputSize(data.size)); var n = processBytes(data, 0, data.size, out, 0); n += doFinal(out, n); out.copyOf(n)
        }
        else -> throw PwImport.Unreadable("Diese Verschlüsselung kennt Multi-App nicht.")
    }

    private fun stream(id: Int, key: ByteArray): (ByteArray) -> ByteArray {
        val e = when (id) {
            0 -> return { it }
            2 -> Salsa20Engine().apply { init(false, ParametersWithIV(KeyParameter(sha(key)), byteArrayOf(0xE8.toByte(), 0x30, 0x09, 0x4B, 0x97.toByte(), 0x20, 0x5D, 0x2A))) }
            3 -> sha512(key).let { h -> ChaCha7539Engine().apply { init(false, ParametersWithIV(KeyParameter(h.copyOf(32)), h.copyOfRange(32, 44))) } }
            else -> throw PwImport.Unreadable("Diese Verschlüsselung kennt Multi-App nicht.")
        }
        return { b -> ByteArray(b.size).also { e.processBytes(b, 0, b.size, it, 0) } }
    }

    private fun Element.kids(tag: String? = null): List<Element> = (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }.filter { tag == null || it.tagName == tag }

    private fun entries(o: Opened): PwImport.Haul {
        val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(o.xml)).documentElement
        // hidden values share one stream: all of them must be read in the order they stand, also old and deleted ones
        val plain = java.util.IdentityHashMap<Element, String>()
        fun walk(e: Element) {
            val hidden = e.getAttribute("Protected").equals("True", true)
            if (hidden || e.tagName == "Value") plain[e] = if (hidden) String(o.unhide(Base64.getMimeDecoder().decode(e.textContent.trim()))) else e.textContent
            e.kids().forEach { walk(it) }
        }
        walk(doc)
        val root = doc.kids("Root").firstOrNull() ?: return PwImport.Haul("KeePass", emptyList(), 0)
        val bin = doc.kids("Meta").firstOrNull()?.kids("RecycleBinUUID")?.firstOrNull()?.textContent?.trim().orEmpty()
        val out = ArrayList<PwImport.Entry>(); var skipped = 0
        fun group(g: Element) {
            if (bin.isNotEmpty() && g.kids("UUID").firstOrNull()?.textContent?.trim() == bin) return
            for (e in g.kids("Entry")) {
                val s = e.kids("String").associate { x -> x.kids("Key").firstOrNull()?.textContent.orEmpty() to x.kids("Value").firstOrNull()?.let { plain[it] }.orEmpty() }
                val otp = s["otp"] ?: s["TimeOtp-Secret-Base32"] ?: ""
                PwImport.entry(s["Title"].orEmpty(), s["UserName"].orEmpty(), s["Password"].orEmpty(), s["URL"].orEmpty(), s["Notes"].orEmpty(), otp)?.let { out += it } ?: skipped++
            }
            g.kids("Group").forEach { group(it) }
        }
        root.kids("Group").forEach { group(it) }
        return PwImport.Haul("KeePass", out, skipped)
    }
}
