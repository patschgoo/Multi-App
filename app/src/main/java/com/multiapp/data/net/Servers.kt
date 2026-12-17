package com.multiapp.data.net

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class Proto(val label: String, val port: Int) { SFTP("SFTP", 22), SMB("SMB", 445), FTP("FTP", 21), WEBDAV("WebDAV", 443) }

/** A saved server. [pass] is encrypted with a key that never leaves this phone (Android Keystore). */
data class ServerConf(
    val id: Long = System.nanoTime(),
    val name: String,
    val proto: Proto,
    /** host name or IP; for WebDAV the full URL */
    val host: String,
    val port: Int = proto.port,
    val user: String = "",
    val pass: String = "",
    /** SMB share name */
    val share: String = "",
    /** folder to open first */
    val start: String = "",
    /** SFTP: fingerprint of the server key seen on first connect */
    val hostKey: String? = null,
) {
    val subtitle get() = when (proto) {
        Proto.SFTP -> "SFTP · ${if (user.isNotBlank()) "$user@" else ""}$host"
        Proto.SMB -> "SMB · \\\\$host\\$share"
        Proto.FTP -> "FTP · $host"
        Proto.WEBDAV -> "WebDAV · " + host.removePrefix("https://").removePrefix("http://").substringBefore('/')
    }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("proto", proto.name).put("host", host).put("port", port)
        .put("user", user).put("pass", pass).put("share", share).put("start", start).put("hostKey", hostKey ?: JSONObject.NULL)

    companion object {
        fun from(o: JSONObject) = ServerConf(
            o.getLong("id"), o.optString("name"), runCatching { Proto.valueOf(o.getString("proto")) }.getOrDefault(Proto.SFTP),
            o.optString("host"), o.optInt("port"), o.optString("user"), o.optString("pass"), o.optString("share"), o.optString("start"),
            if (o.isNull("hostKey")) null else o.optString("hostKey"),
        )
    }
}

/** Encrypts small secrets (server passwords) with an AES key in the Android Keystore. */
object Secret {
    private const val ALIAS = "multiapp-net"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return g.generateKey()
    }

    fun seal(plain: String): String {
        if (plain.isEmpty()) return ""
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        return Base64.encodeToString(c.iv + c.doFinal(plain.toByteArray()), Base64.NO_WRAP)
    }

    /** "" when it can't be read (e.g. restored on another phone): the password is asked again. */
    fun open(sealed: String): String = runCatching {
        if (sealed.isEmpty()) return ""
        val raw = Base64.decode(sealed, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
        String(c.doFinal(raw, 12, raw.size - 12))
    }.getOrDefault("")
}
