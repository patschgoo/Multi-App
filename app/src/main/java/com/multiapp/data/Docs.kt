package com.multiapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/**
 * Dateien › Dokumente: recently opened, favourites, own tags, view settings, files the person said are not sensitive.
 * Plus the helpers for tidy names, date-named folders and the offline check for passwords and keys. Kept in docs.json.
 */
object Docs {
    data class User(
        val recent: Map<String, Long> = emptyMap(),
        val fav: Set<String> = emptySet(),
        /** path → tag names */
        val tags: Map<String, List<String>> = emptyMap(),
        /** 0 Übersicht, 1 Liste, 2 Raster */
        val view: Int = 0,
        /** the "Alle" part of the overview as a grid */
        val allGrid: Boolean = false,
        val groupFolders: Boolean = false,
        /** first page as a small picture in the list instead of the coloured type symbol */
        val listThumbs: Boolean = false,
        val showEmpty: Boolean = true,
        val emptyCard: Boolean = false,
        val notSensitive: Set<String> = emptySet(),
        /** marked by hand as passwords or keys (long press › „Als sensibel markieren“) */
        val markedSensitive: Set<String> = emptySet(),
        val sensitiveHint: Boolean = true,
        val collapsed: Set<String> = emptySet(),
        /** plain file list instead of the Dokumente overview */
        val asFiles: Boolean = false,
        /** Word documents open as A4 pages (else as reflowed reading view) */
        val wordPage: Boolean = true,
    )

    var user by mutableStateOf(User())
        private set
    var version by mutableIntStateOf(0)
        private set
    private var file: File? = null
    private val io = Executors.newSingleThreadExecutor()

    @Synchronized
    fun load(ctx: Context) {
        if (file != null) return
        val f = File(ctx.filesDir, "docs.json").also { file = it }
        val o = SideFiles.readObject(f, "Dokumente", ctx) ?: return
        fun set(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: emptySet()
        user = User(
            recent = o.optJSONObject("recent")?.let { j -> j.keys().asSequence().associateWith { j.optLong(it) } } ?: emptyMap(),
            fav = set("fav"),
            tags = o.optJSONObject("tags")?.let { j -> j.keys().asSequence().associateWith { k -> j.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList() } } ?: emptyMap(),
            view = o.optInt("view"), allGrid = o.optBoolean("allGrid"), groupFolders = o.optBoolean("groupFolders"), listThumbs = o.optBoolean("listThumbs"),
            showEmpty = o.optBoolean("showEmpty", true), emptyCard = o.optBoolean("emptyCard"), notSensitive = set("notSensitive"), markedSensitive = set("markedSensitive"),
            sensitiveHint = o.optBoolean("sensitiveHint", true), collapsed = set("collapsed"), asFiles = o.optBoolean("asFiles"), wordPage = o.optBoolean("wordPage", true),
        )
    }

    private fun save() {
        val f = file ?: return
        val u = user
        val o = JSONObject()
        o.put("recent", JSONObject(u.recent)); o.put("fav", JSONArray(u.fav.toList()))
        o.put("tags", JSONObject().apply { u.tags.forEach { (k, v) -> put(k, JSONArray(v)) } })
        o.put("view", u.view); o.put("allGrid", u.allGrid); o.put("groupFolders", u.groupFolders); o.put("listThumbs", u.listThumbs)
        o.put("showEmpty", u.showEmpty); o.put("emptyCard", u.emptyCard); o.put("notSensitive", JSONArray(u.notSensitive.toList())); o.put("markedSensitive", JSONArray(u.markedSensitive.toList()))
        o.put("sensitiveHint", u.sensitiveHint); o.put("collapsed", JSONArray(u.collapsed.toList())); o.put("asFiles", u.asFiles); o.put("wordPage", u.wordPage)
        val text = o.toString()
        io.execute { SideFiles.write(f, text) }
    }

    /** Reads docs.json again (after a Sicherung was merged into it). */
    @Synchronized
    fun reload(ctx: Context) {
        file = null
        user = User()
        load(ctx)
        version++
    }

    fun change(ctx: Context, fn: (User) -> User) { load(ctx); user = fn(user); version++; save() }

    fun opened(ctx: Context, f: File) = change(ctx) { u ->
        val r = (u.recent + (f.absolutePath to System.currentTimeMillis())).entries.sortedByDescending { it.value }.take(60).associate { it.key to it.value }
        u.copy(recent = r)
    }

    /** Files or folders got a new path ([Moved]). */
    fun moved(ctx: Context, m: PathMap) {
        load(ctx)
        val u = user
        val n = u.copy(recent = m.keys(u.recent), fav = m.set(u.fav), tags = m.keys(u.tags), notSensitive = m.set(u.notSensitive), markedSensitive = m.set(u.markedSensitive))
        if (n != u) change(ctx) { n }
    }

    fun toggleFav(ctx: Context, f: File) = change(ctx) { u -> if (f.absolutePath in u.fav) u.copy(fav = u.fav - f.absolutePath) else u.copy(fav = u.fav + f.absolutePath) }

    fun setTags(ctx: Context, f: File, tags: List<String>) = change(ctx) { u ->
        if (tags.isEmpty()) u.copy(tags = u.tags - f.absolutePath) else u.copy(tags = u.tags + (f.absolutePath to tags.distinct()))
    }

    fun allTags(): List<String> = user.tags.values.flatten().distinct().sortedBy { it.lowercase() }

    // ------------------------------------------------------------------ type

    enum class Type(val label: String, val short: String, val color: Long) {
        PDF("PDF", "PDF", 0xFFD93025), WORD("Word", "W", 0xFF2B579A), SHEET("Tabellen", "X", 0xFF217346),
        SLIDES("Folien", "P", 0xFFD24726), TEXT("Text", "TXT", 0xFF6D6F78)
    }

    private val EXTS = setOf("pdf", "doc", "docx", "odt", "rtf", "xls", "xlsx", "ods", "csv", "ppt", "pptx", "odp", "txt", "md", "log")
    fun isDoc(f: File) = f.extension.lowercase() in EXTS

    fun type(f: File): Type = when (f.extension.lowercase()) {
        "pdf" -> Type.PDF
        "doc", "docx", "odt", "rtf" -> Type.WORD
        "xls", "xlsx", "ods", "csv" -> Type.SHEET
        "ppt", "pptx", "odp" -> Type.SLIDES
        else -> Type.TEXT
    }

    fun badge(f: File): String = when (val e = f.extension.lowercase()) {
        "pdf" -> "PDF"; "doc", "docx" -> "W"; "odt" -> "ODT"; "rtf" -> "RTF"; "xls", "xlsx" -> "X"; "ods" -> "ODS"; "csv" -> "CSV"
        "ppt", "pptx" -> "P"; "odp" -> "ODP"; "md" -> "MD"; else -> e.uppercase().take(4)
    }

    // ------------------------------------------------------------------ tidy names

    private val UNTITLED = Regex("^(kein titel|ohne titel|unbenannt|untitled|neues dokument|new document|neue notiz|note)\\b", RegexOption.IGNORE_CASE)
    private val LEADING_IDS = Regex("^[\\d\\s_\\-.]+(?=[^\\d\\s_\\-.])")

    /**
     * A friendlier name for showing (the file itself is not renamed): no extension, "_" as spaces (" _ " as " / "),
     * long number runs at the start dropped, and for "Kein Titel …" text files the first line of the text.
     */
    fun tidyName(name: String, firstLine: String? = null): String {
        var n = name.substringBeforeLast('.', name)
        val original = n
        if (firstLine != null && UNTITLED.containsMatchIn(n)) {
            val l = firstLine.trim().replace(Regex("\\s+"), " ")
            if (l.isNotBlank()) return if (l.length > 48) l.take(46).trimEnd() + " …" else l
        }
        LEADING_IDS.find(n)?.let { m -> if (m.value.count { it.isDigit() } >= 10) n = n.substring(m.value.length) }
        n = n.replace(" _ ", " / ").replace('_', ' ').replace(Regex("\\s+"), " ").trim()
        return n.ifBlank { original }
    }

    private val DATE_DIR = Regex("^(\\d{4})-(\\d{2})-(\\d{2})(?:[ _T-]?(\\d{2})[-.:]?(\\d{2})(?:[-.:]?(\\d{2}))?)?$")

    /** "2026-12-18 211606" → "Export vom 18.12.2026, 21:16"; other names stay. */
    fun folderName(dir: File?): String {
        val n = dir?.name ?: return ""
        val m = DATE_DIR.matchEntire(n) ?: return n
        val (y, mo, d, h, mi) = m.destructured
        return if (h.isNotEmpty()) "Export vom $d.$mo.$y, $h:$mi" else "Ordner vom $d.$mo.$y"
    }

    // ------------------------------------------------------------------ sensitive files (checked on the phone only)

    private val SENS_NAME = Regex("(passw(or)?(d|t)|kennwort|keystore|secret|geheim|token|private[ _-]?key|credentials|zugangsdaten|recovery|seed[ _-]?phrase|backup[ _-]?codes|\\bpins?\\b|\\btans?\\b|\\bpuk\\b|2fa|\\bkeys?\\b|schlüssel|\\blogins?\\b|zugang|anmeldedaten|cd[ _-]?key|lizenzschlüssel)",
        RegexOption.IGNORE_CASE)
    private val SENS_EXT = setOf("jks", "keystore", "p12", "pfx", "pem", "key", "kdbx", "ppk")
    private val SENS_TEXT = listOf(
        Regex("-----BEGIN [A-Z ]*PRIVATE KEY-----"),
        Regex("(?im)^\\s*(password|passwort|passwd|pwd|kennwort|pin|secret|token|api[_-]?key)\\s*[:=]\\s*\\S+"),
        Regex("\\b[A-Z]{2}\\d{2}(?: ?[A-Z0-9]{4}){3,7}(?: ?[A-Z0-9]{1,3})?\\b"),
        // ACCOUNT_KEY: …, SITE_KEY = …, client_secret: … followed by a long random value (also on the next line)
        Regex("(?i)\\b[a-z0-9]*[_-]?(key|secret|token)\\s*[:=]\\s*[A-Za-z0-9_+/=.-]{16,}"),
    )

    /** A key or certificate saved as Base64 text (DER starts with "MII…"), at least 200 characters long. */
    private val BASE64_KEY = Regex("MII[A-Za-z0-9+/]{60,}[A-Za-z0-9+/=\\s]{140,}")
    private val TOKEN = Regex("^[A-Za-z0-9!@#$%^&*()_+\\-=.,:;?/~|]{10,128}$")

    /**
     * A small file that holds nothing but one to three random-looking words, like a saved password:
     * no spaces, at least 14 characters with digits and three kinds of characters, not a web address. Pure.
     */
    fun looksLikePasswords(text: String): Boolean {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty() || lines.size > 3) return false
        return lines.all { l ->
            TOKEN.matches(l) && !l.contains("://") && !l.startsWith("www.", true) &&
                l.length >= 14 && l.any { it.isDigit() } &&
                listOf(l.any { it.isUpperCase() }, l.any { it.isLowerCase() }, l.any { it.isDigit() }, l.any { !it.isLetterOrDigit() }).count { it } >= 3
        }
    }

    /** Why a file looks sensitive, or null. Name and type always; the text of small text files too. Nothing leaves the phone. */
    fun sensitiveReason(f: File): String? {
        if (f.extension.lowercase() in SENS_EXT) return "Schlüsseldatei"
        val base = f.nameWithoutExtension.replace('_', ' ').replace('-', ' ')
        if (SENS_NAME.containsMatchIn(base) || SENS_NAME.containsMatchIn(f.nameWithoutExtension)) return "Name"
        if (f.extension.lowercase() in setOf("txt", "md", "csv", "json", "xml", "ini", "conf", "env", "properties") && f.length() in 1..200_000) {
            val t = runCatching { TextCodec.decode(f.readBytes()).text }.getOrNull() ?: return null
            if (SENS_TEXT[0].containsMatchIn(t)) return "privater Schlüssel"
            if (SENS_TEXT[1].containsMatchIn(t)) return "Passwort im Text"
            if (SENS_TEXT[2].containsMatchIn(t)) return "IBAN im Text"
            if (SENS_TEXT[3].containsMatchIn(t)) return "Schlüssel im Text"
            if (BASE64_KEY.containsMatchIn(t)) return "Schlüssel als Base64"
            if (looksLikePasswords(t)) return "sieht aus wie ein Passwort"
        }
        return null
    }

    /** First non-empty line of a small text file (for "Kein Titel …" names). */
    fun firstLine(f: File): String? {
        if (f.extension.lowercase() !in setOf("txt", "md") || f.length() !in 1..400_000) return null
        return runCatching { TextCodec.decode(f.readBytes()).text }.getOrNull()?.lineSequence()?.map { it.trim().trimStart('#', ' ') }?.firstOrNull { it.isNotBlank() }
    }
}
