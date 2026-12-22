package com.multiapp.data

/**
 * Dictation: spoken punctuation becomes characters („Komma“ → „,“, „neue Zeile“ → line break) and each recognised
 * piece is joined to the text so far with the right spaces and a capital letter at a sentence start.
 */
object SpokenText {
    /** The punctuation words (as said) and what they become (as shown in the settings list). */
    val WORDS: List<Pair<String, String>> = listOf(
        "Punkt" to ".", "Komma" to ",", "Fragezeichen" to "?", "Ausrufezeichen" to "!", "Doppelpunkt" to ":",
        "Semikolon" to ";", "Bindestrich" to "-", "neue Zeile" to "Zeilenumbruch", "neuer Absatz" to "Leerzeile",
    )

    private const val B = "(?<![\\p{L}\\d])"
    private const val E = "(?![\\p{L}\\d])"
    private val rules: List<Pair<Regex, String>> = listOf(
        "neuer absatz|neuen absatz" to "\n\n",
        "neue zeile|nächste zeile|naechste zeile|zeilenumbruch" to "\n",
        "fragezeichen" to "?",
        "ausrufezeichen|ausrufzeichen" to "!",
        "doppelpunkt" to ":",
        "semikolon|strichpunkt" to ";",
        "bindestrich" to "-",
        "komma" to ",",
        "punkt" to ".",
    ).map { (w, c) -> Regex("\\s*$B(?:$w)$E", RegexOption.IGNORE_CASE) to c }
    private val rulesEn: List<Pair<Regex, String>> = listOf(
        "new paragraph" to "\n\n",
        "new line|next line|line break" to "\n",
        "question mark" to "?",
        "exclamation (?:mark|point)" to "!",
        "semicolon" to ";",
        "colon" to ":",
        "hyphen|dash" to "-",
        "comma" to ",",
        "period|full stop" to ".",
    ).map { (w, c) -> Regex("\\s*$B(?:$w)$E", RegexOption.IGNORE_CASE) to c }

    /** Replaces the spoken punctuation words in one recognised piece. */
    fun convert(raw: String): String {
        var s = raw
        for ((re, c) in if (Tr.en) rulesEn else rules) s = re.replace(s) { c }
        // "8 , 5" said as "acht Komma fünf" with digits: a decimal number
        if (!Tr.en) s = Regex("(\\d) ?, ?(?=\\d)").replace(s, "$1,")
        // one space after a punctuation mark before a word, none before it
        s = Regex("[ \\t]+([.,?!:;])").replace(s, "$1")
        s = Regex("([.?!:;])(?=\\p{L})").replace(s, "$1 ")
        s = Regex(",(?=\\p{L})").replace(s, ", ")
        s = Regex("[ \\t]*\n[ \\t]*").replace(s, "\n")
        s = Regex("[ \\t]{2,}").replace(s, " ")
        return capitalizeSentences(s)
    }

    private fun capitalizeSentences(s: String): String {
        val b = StringBuilder(s)
        var start = false
        for (i in b.indices) {
            val c = b[i]
            if (start && c.isLetter()) { b.setCharAt(i, c.uppercaseChar()); start = false }
            else if (c == '.' || c == '?' || c == '!' || c == '\n') start = true
            else if (!c.isWhitespace()) start = false
        }
        return b.toString()
    }

    /** True when the next text starts a new sentence (empty text, or after . ? ! or a line break). */
    fun atSentenceStart(existing: String): Boolean {
        val t = existing.trimEnd(' ', '\t')
        return t.isEmpty() || t.last() in ".?!\n"
    }

    /**
     * Adds a recognised [piece] to [existing]: punctuation words replaced, a space in between where needed,
     * a capital letter at a sentence start.
     */
    fun append(existing: String, piece: String): String {
        var p = convert(piece).trim(' ', '\t')
        if (p.isEmpty()) return existing
        if (atSentenceStart(existing)) {
            val i = p.indexOfFirst { it.isLetter() }
            if (i >= 0 && p.substring(0, i).none { it.isLetterOrDigit() }) p = p.substring(0, i) + p[i].uppercaseChar() + p.substring(i + 1)
        }
        val space = existing.isNotEmpty() && !existing.last().isWhitespace() && p.first() !in ".,?!:;\n"
        // punctuation said at the start of a piece sticks to the text before it
        val base = if (p.first() in ".,?!:;\n") existing.trimEnd(' ', '\t') else existing
        return base + (if (space) " " else "") + p
    }

    /** Inserts a punctuation mark from a chip („Punkt“, „Komma“, „Neue Zeile“ …). */
    fun insertMark(existing: String, mark: String): String = when (mark) {
        "\n", "\n\n" -> existing.trimEnd(' ', '\t') + mark
        else -> existing.trimEnd(' ', '\t') + mark + " "
    }
}
