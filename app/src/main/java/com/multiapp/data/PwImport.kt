package com.multiapp.data

import org.json.JSONObject

/** Passwords exported by other apps (picked 12A), read on the phone. Pure, unit-tested; KeePass is in [Kdbx]. */
object PwImport {
    class Entry(val site: String, val user: String, val pw: String, val url: String = "", val note: String = "", val otp: String = "")
    /** [skipped]: entries without a password (cards, notes, empty ones) */
    class Haul(val from: String, val entries: List<Entry>, val skipped: Int)
    class Unreadable(msg: String) : Exception(msg)

    private fun text(b: ByteArray): String = when {
        b.size > 1 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte() -> String(b, Charsets.UTF_16LE)
        b.size > 1 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte() -> String(b, Charsets.UTF_16BE)
        else -> String(b, Charsets.UTF_8)
    }.removePrefix("\uFEFF")

    fun read(b: ByteArray): Haul {
        val t = text(b)
        return if (t.trimStart().startsWith("{")) json(t) else csv(t)
    }

    // what the columns are called: Chrome/Google, Bitwarden, Firefox, Apple, LastPass, 1Password, KeePass, Dashlane, Proton Pass
    private val names = mapOf(
        "site" to listOf("name", "title", "titel", "account"), "url" to listOf("url", "login_uri", "website", "web site", "hostname", "uri", "urls"),
        "user" to listOf("username", "login_username", "user name", "login name", "login", "user", "benutzername", "email"),
        "pw" to listOf("password", "login_password", "passwort", "kennwort"), "note" to listOf("note", "notes", "extra", "notizen", "comments"),
        "otp" to listOf("login_totp", "totp", "otpauth", "otpurl", "otp"),
    )

    private fun csv(t: String): Haul {
        val rows = ForeignFormats.csvRows(t).filter { r -> r.any { it.isNotBlank() } }
        val head = rows.firstOrNull()?.map { it.trim().lowercase() } ?: throw Unreadable("Die Datei ist leer.")
        val col = names.mapValues { (_, n) -> n.firstNotNullOfOrNull { w -> head.indexOf(w).takeIf { it >= 0 } } ?: -1 }
        if (col.getValue("pw") < 0) throw Unreadable("In dieser Datei ist keine Spalte mit Passwörtern.")
        var skipped = 0
        val out = rows.drop(1).mapNotNull { r ->
            fun c(k: String) = col.getValue(k).let { if (it < 0) "" else r.getOrElse(it) { "" } }
            entry(c("site"), c("user"), c("pw"), c("url").substringBefore(','), c("note"), c("otp")) ?: run { skipped++; null }
        }
        return Haul(if ("login_password" in head) "Bitwarden" else if (head.take(4) == listOf("name", "url", "username", "password")) "Google" else "CSV-Datei", out, skipped)
    }

    private fun json(t: String): Haul {
        val o = runCatching { JSONObject(t) }.getOrNull() ?: throw Unreadable("Die Datei ist beschädigt.")
        if (o.optBoolean("encrypted")) throw Unreadable("Dieser Bitwarden-Export ist verschlüsselt. Exportiere dort noch einmal als „.json“ ohne Verschlüsselung; die Datei kannst du hier danach löschen lassen.")
        val items = o.optJSONArray("items") ?: throw Unreadable("Das ist kein Bitwarden-Export.")
        fun JSONObject.s(k: String) = if (isNull(k)) "" else optString(k)
        var skipped = 0
        val out = (0 until items.length()).mapNotNull { i ->
            val it = items.getJSONObject(i)
            val l = it.optJSONObject("login")
            val uri = l?.optJSONArray("uris")?.let { a -> if (a.length() > 0) a.getJSONObject(0).s("uri") else "" }.orEmpty()
            entry(it.s("name"), l?.s("username").orEmpty(), l?.s("password").orEmpty(), uri, it.s("notes"), l?.s("totp").orEmpty()) ?: run { skipped++; null }
        }
        return Haul("Bitwarden", out, skipped)
    }

    /** null: nothing to sign in with. Chrome keeps app logins as „android://…@com.app/“, Bitwarden as „androidapp://com.app“. */
    fun entry(site: String, user: String, pw: String, url: String, note: String, otp: String = ""): Entry? {
        if (pw.isEmpty()) return null
        val u = url.trim().let { x -> if (x.startsWith("android://")) x.substringAfterLast('@').trimEnd('/') else x.removePrefix("androidapp://") }
        val name = site.trim().takeIf { it.isNotEmpty() && !it.startsWith("android://") && !it.startsWith("http") } ?: SafeMatch.host(u) ?: site.trim()
        return Entry(name, user.trim(), pw, u, note.trim(), otp.trim())
    }
}

/** The host part of a web address; also the package name of an app as typed. */
object SafeMatch {
    fun host(url: String): String? {
        val u = url.trim().lowercase()
        if (u.isEmpty()) return null
        return u.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':').removePrefix("www.").ifBlank { null }
    }
}

/** Password check (picked 12B): nothing leaves the phone, so leaks on the internet are not looked up. Pure, unit-tested. */
object PwCheck {
    const val SHORT = 10
    // the start of the lists every attacker tries first
    private val common = setOf("password", "passwort", "qwertz", "qwerty", "hallo", "schatz", "ficken", "iloveyou", "sommer", "winter", "fussball", "football", "monkey", "dragon", "master",
        "welcome", "willkommen", "admin", "login", "letmein", "geheim", "berlin", "princess", "sunshine", "abc", "test", "asdf", "yxcvbnm", "michael", "daniel", "schalke", "bayern")

    /** ids by finding; an entry can be in both */
    class Report(val reused: Set<Long>, val weak: Set<Long>, val fine: Int)

    fun weak(pw: String): Boolean {
        if (pw.length < SHORT) return true
        if (pw.toSet().size <= 4) return true
        val core = pw.lowercase().trimEnd { !it.isLetter() }.trimStart { !it.isLetter() }
        if (core in common) return true
        if (pw.all { it.isDigit() } && pw.length < 16) return true
        // 1234567890, abcdefghij
        return (1 until pw.length).count { pw[it] - pw[it - 1] == 1 || pw[it] - pw[it - 1] == -1 } >= pw.length - 3
    }

    fun check(all: List<Pair<Long, String>>): Report {
        val reused = all.groupBy { it.second }.filter { it.key.isNotEmpty() && it.value.size > 1 }.values.flatten().map { it.first }.toSet()
        val weak = all.filter { weak(it.second) }.map { it.first }.toSet()
        return Report(reused, weak, all.count { it.first !in reused && it.first !in weak })
    }
}
