package com.multiapp.data

/**
 * Plain text helpers for reading aloud (no Android here, so they are tested on the JVM):
 * cutting a text into sentences that keep their place in the text (for the highlight),
 * and a calculator result in a form the German speech engine reads well.
 */
object ReadText {
    /** One sentence: [start] until [end] (exclusive) in the original text. */
    data class Seg(val start: Int, val end: Int)

    /** Words with a dot that do not end a sentence. */
    private val abbrev = setOf(
        "z", "b", "bzw", "ca", "usw", "dr", "nr", "st", "str", "evtl", "ggf", "inkl", "zzgl", "vgl", "bspw", "u", "a", "d", "h",
        "mio", "mrd", "tel", "jan", "feb", "mär", "apr", "jun", "jul", "aug", "sep", "sept",
        "okt", "nov", "dez", "prof", "hr", "fr", "abs", "std", "sek", "etc", "geb", "allg",
    )

    /** Longest piece handed to the speech engine at once (engines take about 4000 characters). */
    const val MAX = 3000

    /**
     * Sentences of [text]: ends at . ! ? … (also with closing quotes or brackets after them) followed by a space,
     * and at every line break. Not after abbreviations like „z. B.“ or „Nr.“, nor after a number with a dot
     * („18. Dezember“). Empty pieces are dropped; very long pieces are cut at a space.
     */
    fun split(text: String, max: Int = MAX): List<Seg> {
        val out = mutableListOf<Seg>()
        fun add(s: Int, e: Int) {
            var a = s; var b = e
            while (a < b && text[a].isWhitespace()) a++
            while (b > a && text[b - 1].isWhitespace()) b--
            if (a >= b) return
            // nothing to say: only punctuation, dashes, bullets
            if (text.substring(a, b).none { it.isLetterOrDigit() }) return
            while (b - a > max) {
                var cut = text.lastIndexOf(' ', a + max)
                if (cut <= a) cut = a + max
                out += Seg(a, cut)
                a = cut
                while (a < b && text[a].isWhitespace()) a++
            }
            if (a < b) out += Seg(a, b)
        }
        var start = 0
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '\n') { add(start, i); start = i + 1; i++; continue }
            if (c == '.' || c == '!' || c == '?' || c == '…') {
                var j = i + 1
                // "?!", "...", closing quotes and brackets belong to the sentence
                while (j < text.length && (text[j] in ".!?…\"'“”‘’»«)]")) j++
                val atEnd = j >= text.length || text[j].isWhitespace()
                if (atEnd && !(c == '.' && j == i + 1 && keepsGoing(text, i))) {
                    add(start, j); start = j; i = j; continue
                }
                i = j; continue
            }
            i++
        }
        add(start, text.length)
        return out
    }

    /** A single dot at [dot] that is not a sentence end: after an abbreviation or a number („3. Mai“). */
    private fun keepsGoing(text: String, dot: Int): Boolean {
        var k = dot - 1
        while (k >= 0 && text[k].isLetterOrDigit()) k--
        val word = text.substring(k + 1, dot)
        if (word.isEmpty()) return false
        if (word.all { it.isDigit() }) {
            // "am 18. Dezember", "3. Etage": a number with up to 4 digits and more text after it on the line
            return word.length <= 4 && nextVisible(text, dot + 1)?.let { it.isLetterOrDigit() } == true
        }
        return word.lowercase() in abbrev && word.length <= 5
    }

    private fun nextVisible(text: String, from: Int): Char? {
        var k = from
        while (k < text.length && text[k] == ' ') k++
        return text.getOrNull(k)?.takeIf { it != '\n' }
    }

    /**
     * A calculator result as the German speech engine should say it: „1.321,5“ → „1321 Komma 5“,
     * digits after the comma one by one („Komma 2 5“), „-3“ → „minus 3“, „1,5E20“ → „1 Komma 5 mal zehn hoch 20“.
     */
    fun number(result: String): String {
        var s = result.trim().replace('−', '-').replace(" ", "").replace("\u202F", "").replace("\u00A0", "")
        if (s.isEmpty()) return ""
        if (s == "Fehler") return "Fehler"
        val neg = s.startsWith("-")
        if (neg) s = s.drop(1)
        val exp = s.substringAfter('E', "").takeIf { s.contains('E') }
        val mant = s.substringBefore('E').replace(".", "")
        val whole = mant.substringBefore(',').ifEmpty { "0" }
        val frac = mant.substringAfter(',', "")
        val sb = StringBuilder()
        if (neg) sb.append("minus ")
        sb.append(whole)
        if (frac.isNotEmpty()) sb.append(" Komma ").append(frac.toList().joinToString(" "))
        if (exp != null) {
            val e = exp.removePrefix("+")
            sb.append(" mal zehn hoch ").append(if (e.startsWith("-")) "minus " + e.drop(1) else e)
        }
        return sb.toString()
    }
}
