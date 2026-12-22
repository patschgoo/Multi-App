package com.multiapp.data

/**
 * Rechner: a spoken calculation becomes an expression for [Calc]:
 * „zwölf Komma fünf mal vier plus achtzehn Komma neun“ → „12,5×4+18,9“.
 * With the app in English: „twelve point five times four“. Understands German number words (also long ones like „dreihundertfünfundvierzig“), digits as the
 * speech recogniser writes them, and the usual operator words.
 */
object SpokenCalc {
    private val small = mapOf(
        "null" to 0L, "ein" to 1L, "eins" to 1L, "eine" to 1L, "einen" to 1L, "einer" to 1L, "zwei" to 2L, "zwo" to 2L, "drei" to 3L,
        "vier" to 4L, "fünf" to 5L, "fuenf" to 5L, "sechs" to 6L, "sieben" to 7L, "acht" to 8L, "neun" to 9L, "zehn" to 10L,
        "elf" to 11L, "zwölf" to 12L, "zwoelf" to 12L, "dreizehn" to 13L, "vierzehn" to 14L, "fünfzehn" to 15L, "fuenfzehn" to 15L,
        "sechzehn" to 16L, "siebzehn" to 17L, "achtzehn" to 18L, "neunzehn" to 19L,
    )
    private val tens = mapOf(
        "zwanzig" to 20L, "dreißig" to 30L, "dreissig" to 30L, "vierzig" to 40L, "fünfzig" to 50L, "fuenfzig" to 50L,
        "sechzig" to 60L, "siebzig" to 70L, "achtzig" to 80L, "neunzig" to 90L,
    )
    // English words, never the same as a German one
    private val smallEn = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen",
        "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen").withIndex().associate { (i, w) -> w to i.toLong() }
    private val tensEn = listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety").withIndex().associate { (i, w) -> w to (i + 2) * 10L }
    private val scalesEn = mapOf("hundred" to 100L, "thousand" to 1000L, "million" to 1_000_000L, "billion" to 1_000_000_000L)
    private val runEn = (smallEn.keys + tensEn.keys).joinToString("|").let { n ->
        Regex("(?<![\\p{L}\\d])(?:(?:$n|a(?= hundred| thousand| million))(?:[ -](?:and (?=$n))?(?:$n|hundred|thousand|million|billion))*)(?![\\p{L}\\d])", RegexOption.IGNORE_CASE)
    }

    /** "twenty-five" → 25, "three hundred and forty" → 340, "one four" → "1 4" (digits read one by one). */
    internal fun englishNumbers(text: String): String = runEn.replace(text) { m ->
        val out = mutableListOf<Long>()
        var sum = 0L; var part = 0L; var last = Long.MAX_VALUE; var any = false
        fun end() { if (any) out += sum + part; sum = 0; part = 0; last = Long.MAX_VALUE; any = false }
        for (w in m.value.lowercase().split(' ', '-').filter { it != "and" && it.isNotEmpty() }) {
            val s = scalesEn[w]
            if (s != null) {
                if (s == 100L) part = part.coerceAtLeast(1) * 100 else { sum += part.coerceAtLeast(1) * s; part = 0 }
                last = s; any = true
            } else {
                val v = if (w == "a") 1L else smallEn[w] ?: tensEn[w] ?: continue
                // a number that doesn't fit behind the one before starts a new one
                if (any && (v >= last || last < 10)) end()
                part += v; last = if (v in 1..19 || v == 0L) 1 else 10; any = true
            }
        }
        end()
        out.joinToString(" ")
    }

    private val scales = mapOf("million" to 1_000_000L, "millionen" to 1_000_000L, "milliarde" to 1_000_000_000L, "milliarden" to 1_000_000_000L)

    private fun under100(w: String): Long? {
        if (w.isEmpty()) return 0
        small[w]?.let { return it }
        tens[w]?.let { return it }
        val i = w.indexOf("und")
        if (i > 0) {
            val unit = w.substring(0, i).let { if (it == "ein") 1L else small[it] } ?: return null
            val t = tens[w.substring(i + 3)] ?: return null
            if (unit in 1..9) return t + unit
        }
        return null
    }

    private fun under1000(w: String): Long? {
        val i = w.indexOf("hundert")
        if (i < 0) return under100(w)
        val l = if (i == 0) 1L else (small[w.substring(0, i)]?.takeIf { it in 1..9 } ?: return null)
        val r = under100(w.substring(i + 7)) ?: return null
        return l * 100 + r
    }

    /** Value of one German number word ("einundzwanzig" → 21, "zweitausendvierhundert" → 2400), or null. */
    fun wordValue(word: String): Long? {
        val w = word.lowercase().trim()
        if (w.isEmpty()) return null
        if (w.all { it.isDigit() } && w.length <= 15) return w.toLong()
        englishNumbers(w).let { e -> if (e != w) return e.toLongOrNull() }
        val i = w.indexOf("tausend")
        if (i < 0) return under1000(w)
        val l = if (i == 0) 1L else (under1000(w.substring(0, i))?.takeIf { it > 0 } ?: return null)
        val r = under1000(w.substring(i + 7)) ?: return null
        return l * 1000 + r
    }

    private const val B = "(?<![\\p{L}\\d])"
    private const val E = "(?![\\p{L}\\d])"
    private fun w(words: String) = Regex("$B(?:$words)$E", RegexOption.IGNORE_CASE)

    /** Operator words, longest first, each replaced by its symbol with spaces around it. */
    private val ops: List<Pair<Regex, String>> = listOf(
        w("geteilt durch|dividiert durch|geteilt|durch") to " ÷ ",
        w("multipliziert mit|mal") to " × ",
        w("klammer auf") to " ( ",
        w("klammer zu") to " ) ",
        w("quadratwurzel aus|wurzel aus|wurzel von|wurzel") to " √ ",
        w("zum quadrat|im quadrat") to " ^ 2 ",
        w("hoch") to " ^ ",
        w("prozent") to " % ",
        w("plus|und") to " + ",
        w("minus|weniger") to " − ",
        w("komma") to " , ",
        w("eineinhalb|anderthalb") to " 1,5 ",
        w("gleich|ergibt|ist|sind|was|rechne|bitte|wie viel|wieviel") to " ",
    )

    private val opsEn: List<Pair<Regex, String>> = listOf(
        w("divided by|over") to " ÷ ",
        w("multiplied by|times") to " × ",
        w("open (?:bracket|parenthesis|paren)") to " ( ",
        w("close (?:bracket|parenthesis|paren)") to " ) ",
        w("(?:the )?square root of|root of|square root") to " √ ",
        w("squared") to " ^ 2 ",
        w("cubed") to " ^ 3 ",
        w("(?:raised )?to the power of") to " ^ ",
        w("percent of|per cent of") to " % × ",
        w("percent|per cent") to " % ",
        w("plus|and|add") to " + ",
        w("minus|less") to " − ",
        w("point") to " , ",
        w("equals?|is|are|what|what's|calculate|please|how much") to " ",
    )

    private sealed class Tok {
        data class Num(val v: Long) : Tok()
        data class Lit(val s: String) : Tok()
        data class Scale(val v: Long) : Tok()
        object Comma : Tok()
        data class Op(val s: String) : Tok()
    }

    private fun tokens(text: String): List<Tok>? {
        var s = " " + text.lowercase() + " "
        if (Tr.en) {
            s = englishNumbers(s).replace(Regex("(?<=\\d),(?=\\d{3}(?!\\d))"), "")
            for ((re, r) in opsEn) s = re.replace(s, r)
        } else for ((re, r) in ops) s = re.replace(s, r)
        // symbols the recogniser may write itself
        s = s.replace(Regex("(?<=\\d)\\s*[xX*]\\s*(?=\\d)"), " × ").replace(Regex("$B[xX]$E"), " × ").replace("*", " × ")
            .replace("/", " ÷ ").replace(":", " ÷ ").replace("+", " + ").replace("=", " ").replace("−", " − ")
            .replace("-", " − ").replace("(", " ( ").replace(")", " ) ")
            .replace("^", " ^ ").replace("%", " % ").replace("√", " √ ").replace("÷", " ÷ ").replace("×", " × ")
            // a comma between digits stays inside the number; a lonely one is the word „Komma“
            .replace(Regex("(?<!\\d),|,(?!\\d)"), " , ")
        val out = mutableListOf<Tok>()
        for (t in s.split(Regex("\\s+")).filter { it.isNotEmpty() }) {
            when {
                t in setOf("+", "−", "×", "÷", "^", "%", "(", ")", "√") -> out += Tok.Op(t)
                t == "," -> out += Tok.Comma
                t in scales -> out += Tok.Scale(scales.getValue(t))
                t[0].isDigit() -> {
                    // 1.000 / 12.345.678 are thousands; 12.5 is a decimal point
                    val lit = if (!Tr.en && Regex("\\d{1,3}(\\.\\d{3})+(,\\d+)?").matches(t)) t.replace(".", "") else t.replace('.', ',')
                    if (!Regex("\\d+(,\\d+)?").matches(lit)) return null
                    out += Tok.Lit(lit)
                }
                else -> out += Tok.Num(wordValue(t) ?: continue)
            }
        }
        return out
    }

    /** The expression for [Calc.eval], or null when no number was recognised. */
    fun toExpression(spoken: String): String? {
        val toks = tokens(spoken) ?: return null
        val out = StringBuilder()
        // the number being read: integer part (value or digit string) and decimals
        var big = 0L
        var cur: Long? = null
        var digits: String? = null
        var frac: String? = null
        var has = false
        fun intPart(): String = digits ?: (big + (cur ?: 0L)).toString()
        fun flush() {
            if (!has) return
            out.append(intPart()); if (!frac.isNullOrEmpty()) out.append(',').append(frac)
            big = 0; cur = null; digits = null; frac = null; has = false
        }
        fun lowestPlace(v: Long): Long { var p = 1L; var x = v; while (x != 0L && x % 10 == 0L) { p *= 10; x /= 10 }; return p }
        for (t in toks) when (t) {
            is Tok.Num -> when {
                frac != null -> frac += t.v.toString()
                !has -> { cur = t.v; has = true }
                digits != null -> digits += t.v.toString()
                // "hundert fünfzig" = 150, "tausend fünf" = 1005
                cur != null && t.v < lowestPlace(cur!!) && cur!! >= 10 -> cur = cur!! + t.v
                cur == null && big > 0 -> cur = t.v
                // "zwei fünf" read digit by digit
                else -> digits = intPart() + t.v.toString()
            }
            is Tok.Lit -> {
                if (frac != null && !t.s.contains(',')) frac += t.s
                else { flush(); digits = t.s.substringBefore(','); frac = t.s.substringAfter(',', "").ifEmpty { null }; has = true }
            }
            is Tok.Scale -> if (digits == null && frac == null) { big += (cur ?: 1L) * t.v; cur = null; has = true }
            Tok.Comma -> if (has && frac == null) frac = ""
            is Tok.Op -> {
                flush()
                val last = out.lastOrNull()
                val binary = t.s in setOf("+", "×", "÷", "^")
                when {
                    binary && (last == null || last == '(') -> Unit
                    binary && last != null && last in "+−×÷^" -> out.setCharAt(out.length - 1, t.s[0])
                    t.s == "−" && last != null && last in "+−" -> out.setCharAt(out.length - 1, '−')
                    else -> out.append(t.s)
                }
            }
        }
        flush()
        while (out.isNotEmpty() && out.last() in "+−×÷^(√") out.setLength(out.length - 1)
        val r = out.toString()
        return if (r.any { it.isDigit() }) r else null
    }
}
