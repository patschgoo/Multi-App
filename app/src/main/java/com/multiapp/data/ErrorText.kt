package com.multiapp.data

/**
 * Turns an error into a short German sentence for toasts and status lines, instead of the raw (mostly English)
 * technical text such as "ENOSPC (No space left on device)". The app's own German messages are kept.
 */
object ErrorText {
    fun of(t: Throwable?): String {
        if (t == null) return UNKNOWN
        val chain = generateSequence(t) { it.cause.takeIf { c -> c !== it } }.take(8).toList()
        val text = chain.joinToString(" ") { it.message.orEmpty() }
        fun has(vararg s: String) = s.any { text.contains(it, ignoreCase = true) }
        fun isA(vararg names: String) = chain.any { e -> generateSequence<Class<*>>(e.javaClass) { it.superclass }.any { it.name in names } }
        return when {
            isA("com.multiapp.data.ArchiveCancelled") -> "Abgebrochen"
            has("ENOSPC", "EDQUOT", "No space left", "Disk quota") -> "Kein Speicherplatz mehr frei"
            has("EROFS", "Read-only file system") -> "Der Speicherort ist schreibgeschützt"
            has("EACCES", "EPERM", "Permission denied", "STATUS_ACCESS_DENIED") ||
                isA("java.lang.SecurityException", "java.nio.file.AccessDeniedException") -> "Kein Zugriff – Berechtigung fehlt"
            has("Wrong password", "STATUS_LOGON_FAILURE", "Auth fail", "Login incorrect") -> "Anmeldung oder Passwort falsch"
            isA("javax.crypto.AEADBadTagException", "javax.crypto.BadPaddingException") -> "Falsches Passwort oder beschädigte Datei"
            has("ETIMEDOUT", "timed out", "timeout") || isA("java.net.SocketTimeoutException") -> "Zeitüberschreitung – keine Antwort"
            isA("java.net.UnknownHostException") -> "Server nicht gefunden – Adresse oder Internet prüfen"
            has("ECONNREFUSED", "ENETUNREACH", "EHOSTUNREACH", "Network is unreachable") ||
                isA("java.net.ConnectException", "java.net.NoRouteToHostException") -> "Keine Verbindung zum Server"
            isA("javax.net.ssl.SSLException") -> "Sichere Verbindung fehlgeschlagen"
            has("ENOENT", "No such file", "STATUS_OBJECT_NAME_NOT_FOUND", "STATUS_OBJECT_PATH_NOT_FOUND") ||
                isA("java.io.FileNotFoundException", "java.nio.file.NoSuchFileException") -> "Datei oder Ordner nicht gefunden"
            isA("java.lang.OutOfMemoryError") -> "Nicht genug Arbeitsspeicher"
            else -> chain.firstNotNullOfOrNull { it.message?.trim()?.takeIf(::looksGerman) } ?: UNKNOWN
        }
    }

    const val UNKNOWN = "Unbekannter Fehler"

    private val germanWords = Regex(
        "\\b(nicht|kein|keine|Datei|Dateien|Ordner|Server|Speichern|Passwort|Anmeldung|Bitte|Format|beschädigt|abgebrochen|Ziel|antwortet|Fehler|Sicherung)\\b",
        RegexOption.IGNORE_CASE,
    )

    /** The app's own messages are German; library messages are English. */
    fun looksGerman(s: String): Boolean = s.isNotBlank() && (s.any { it in "äöüßÄÖÜ" } || germanWords.containsMatchIn(s))
}
