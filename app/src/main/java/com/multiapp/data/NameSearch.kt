package com.multiapp.data

/**
 * The name search of Dateien (picked feature 1A): a word anywhere in the name, or a pattern with `*` (any text) and
 * `?` (one character), plus the „Größe“ and „Datum“ chips. Pure, so it is unit tested.
 */
object NameSearch {
    val SIZES = listOf("Alle", "Leer", "Unter 1 MB", "1 bis 10 MB", "10 bis 100 MB", "Über 100 MB", "Über 1 GB")
    val DATES = listOf("Alle", "Heute", "Letzte 7 Tage", "Letzte 30 Tage", "Dieses Jahr", "Älter als 1 Jahr")
    /** type chip of the search; the words are the ones [CatQuery.matchesType] knows */
    val TYPES = listOf("Alle", "Ordner", "Bilder", "Videos", "Musik", "PDF", "Word", "Tabellen", "Text", "Bücher", "Archive", "Apps")

    /** true when [q] has a wildcard: then the whole name must fit the pattern (case ignored). */
    fun isPattern(q: String) = '*' in q || '?' in q

    fun toRegex(q: String): Regex {
        val sb = StringBuilder()
        q.forEach { c ->
            when (c) {
                '*' -> sb.append(".*")
                '?' -> sb.append('.')
                else -> sb.append(Regex.escape(c.toString()))
            }
        }
        return Regex(sb.toString(), setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    }

    /** A matcher made once per query: blank matches everything. */
    fun matcher(query: String): (String) -> Boolean {
        val q = query.trim()
        if (q.isEmpty()) return { true }
        if (!isPattern(q)) return { it.contains(q, true) }
        val r = toRegex(q)
        return { r.matches(it) }
    }

    fun sizeOk(chip: String, len: Long): Boolean = when (chip) {
        "Leer" -> len == 0L
        "Unter 1 MB" -> len < 1_000_000L
        "1 bis 10 MB" -> len in 1_000_000L..10_000_000L
        "10 bis 100 MB" -> len in 10_000_000L..100_000_000L
        "Über 100 MB" -> len > 100_000_000L
        "Über 1 GB" -> len > 1_000_000_000L
        else -> true
    }

    /** [modified] and [now] in ms since 1970, [zone] for „Heute“ and „Dieses Jahr“. */
    fun dateOk(chip: String, modified: Long, now: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Boolean {
        val day = 86_400_000L
        return when (chip) {
            "Heute" -> java.time.Instant.ofEpochMilli(modified).atZone(zone).toLocalDate() == java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            "Letzte 7 Tage" -> modified >= now - 7 * day
            "Letzte 30 Tage" -> modified >= now - 30 * day
            "Dieses Jahr" -> java.time.Instant.ofEpochMilli(modified).atZone(zone).year == java.time.Instant.ofEpochMilli(now).atZone(zone).year
            "Älter als 1 Jahr" -> modified < now - 365 * day
            else -> true
        }
    }

    /** Where a found file lies below the searched folder, e.g. „Documents › 2025 › Telefon“ (empty when right in it). */
    fun relPath(root: String, parent: String?): String {
        if (parent == null) return ""
        val r = root.trimEnd('/')
        if (!parent.startsWith(r)) return parent
        return parent.removePrefix(r).trim('/').split('/').filter { it.isNotEmpty() }.joinToString(" › ")
    }
}
