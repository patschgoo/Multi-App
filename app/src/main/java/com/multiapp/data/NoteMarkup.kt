package com.multiapp.data

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em

/**
 * Formatting in notes (features 6A, 6C), #tags and [[links]] (7A).
 *
 * The text stays plain Markdown, so import, export, search and the lock keep working: **fett**, *kursiv*,
 * # Überschrift, - Liste, 1. Liste, [ ] / [x] Häkchen in der Zeile. „Volle Formatierung“ (6C) adds three small tags:
 * <u>unterstrichen</u>, <f #RRGGBB>Farbe</f>, <big>groß</big> / <small>klein</small>. [plain] takes them out again.
 * The signs stay in the text while typing (shown faint), so the cursor never jumps.
 */
object NoteMarkup {
    private val boldRx = Regex("""\*\*(?=\S)(.+?)(?<=\S)\*\*""")
    private val italRx = Regex("""(?<![*\w])\*(?=[^\s*])(.+?)(?<=[^\s*])\*(?![*\w])""")
    private val strikeRx = Regex("""~~(?=\S)(.+?)(?<=\S)~~""")
    private val headRx = Regex("""^(#{1,3})\s+(.*)$""", RegexOption.MULTILINE)
    private val bulletRx = Regex("""^(\s*)([-*•]|\d{1,3}[.)])\s""", RegexOption.MULTILINE)
    private val tickRx = Regex("""^(\s*)(?:[-*]\s)?\[( |x|X)]\s?(.*)$""", RegexOption.MULTILINE)
    private val linkRx = Regex("""\[\[([^\[\]\n]{1,120})]]""")
    private val tagRx = Regex("""(?<![\p{L}\p{N}_#&/])#([\p{L}][\p{L}\p{N}_\-]{0,40})""")
    private val uRx = Regex("""<u>(.*?)</u>""", RegexOption.DOT_MATCHES_ALL)
    private val colRx = Regex("""<f (#[0-9A-Fa-f]{6})>(.*?)</f>""", RegexOption.DOT_MATCHES_ALL)
    private val bigRx = Regex("""<(big|small)>(.*?)</\1>""", RegexOption.DOT_MATCHES_ALL)

    /** The colours of „Farbe“ in the full formatting (6C). */
    val Colors = listOf("#D32F2F", "#E65100", "#F9A825", "#2E7D32", "#1565C0", "#6A1B9A", "#AD1457", "#5D4037")

    /** The note text with the formatting shown (the signs stay, faint). [link] colours [[links]] and #tags. */
    fun styled(text: String, link: Color, faint: Color, rich: Boolean): AnnotatedString = buildAnnotatedString {
        append(text)
        val dim = SpanStyle(color = faint, fontSize = 0.8.em)
        headRx.findAll(text).forEach { m ->
            val level = m.groupValues[1].length
            addStyle(dim, m.range.first, m.range.first + level + 1)
            addStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = when (level) { 1 -> 1.45.em; 2 -> 1.25.em; else -> 1.1.em }),
                m.range.first + level + 1, m.range.last + 1)
        }
        boldRx.findAll(text).forEach { m ->
            addStyle(SpanStyle(fontWeight = FontWeight.Bold), m.range.first + 2, m.range.last - 1)
            addStyle(dim, m.range.first, m.range.first + 2); addStyle(dim, m.range.last - 1, m.range.last + 1)
        }
        italRx.findAll(text).forEach { m ->
            addStyle(SpanStyle(fontStyle = FontStyle.Italic), m.range.first + 1, m.range.last)
            addStyle(dim, m.range.first, m.range.first + 1); addStyle(dim, m.range.last, m.range.last + 1)
        }
        strikeRx.findAll(text).forEach { m ->
            addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), m.range.first + 2, m.range.last - 1)
            addStyle(dim, m.range.first, m.range.first + 2); addStyle(dim, m.range.last - 1, m.range.last + 1)
        }
        bulletRx.findAll(text).forEach { m -> addStyle(SpanStyle(color = link, fontWeight = FontWeight.Bold), m.groups[2]!!.range.first, m.groups[2]!!.range.last + 1) }
        tickRx.findAll(text).forEach { m ->
            val box = m.value.indexOf('[') + m.range.first
            addStyle(SpanStyle(color = link, fontWeight = FontWeight.Bold), box, box + 3)
            if (m.groupValues[2].equals("x", true)) m.groups[3]?.range?.let { r ->
                if (!r.isEmpty()) addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = faint), r.first, r.last + 1)
            }
        }
        linkRx.findAll(text).forEach { m ->
            addStyle(SpanStyle(color = link, textDecoration = TextDecoration.Underline), m.range.first + 2, m.range.last - 1)
            addStyle(dim, m.range.first, m.range.first + 2); addStyle(dim, m.range.last - 1, m.range.last + 1)
        }
        tagRx.findAll(text).forEach { m -> if (!isHex(m.groupValues[1])) addStyle(SpanStyle(color = link), m.range.first, m.range.last + 1) }
        // the tags of the full formatting are styled even when it is switched off, so nothing looks broken
        uRx.findAll(text).forEach { m ->
            addStyle(SpanStyle(textDecoration = TextDecoration.Underline), m.groups[1]!!.range.first, m.groups[1]!!.range.last + 1)
            tagDim(m.range.first, m.groups[1]!!.range.first, m.groups[1]!!.range.last + 1, m.range.last + 1, dim, rich)
        }
        colRx.findAll(text).forEach { m ->
            val c = runCatching { Color(android.graphics.Color.parseColor(m.groupValues[1])) }.getOrNull()
            val inner = m.groups[2]!!.range
            if (c != null && !inner.isEmpty()) addStyle(SpanStyle(color = c), inner.first, inner.last + 1)
            tagDim(m.range.first, inner.first, inner.last + 1, m.range.last + 1, dim, rich)
        }
        bigRx.findAll(text).forEach { m ->
            val inner = m.groups[2]!!.range
            if (!inner.isEmpty()) addStyle(SpanStyle(fontSize = if (m.groupValues[1] == "big") 1.35.em else 0.8.em), inner.first, inner.last + 1)
            tagDim(m.range.first, inner.first, inner.last + 1, m.range.last + 1, dim, rich)
        }
    }

    private fun AnnotatedString.Builder.tagDim(start: Int, innerStart: Int, innerEnd: Int, end: Int, dim: SpanStyle, rich: Boolean) {
        val s = if (rich) dim.copy(fontSize = 0.55.em) else dim
        if (innerStart > start) addStyle(s, start, innerStart)
        if (end > innerEnd) addStyle(s, innerEnd, end)
    }

    /** For the note's text field; keeps the cursor where it is (the text is not changed). */
    fun transformation(link: Color, faint: Color, rich: Boolean): VisualTransformation = VisualTransformation { t ->
        TransformedText(if (t.length > 60_000) t else styled(t.text, link, faint, rich), OffsetMapping.Identity)
    }

    /** Without the tags of the full formatting (for sharing, .txt and the previews). Markdown stays. */
    fun plain(text: String): String {
        if ('<' !in text) return text
        return text.replace(uRx, "$1").replace(colRx, "$2").replace(bigRx, "$2")
    }

    /** The short preview on the cards: without any signs. */
    fun preview(text: String): String = plain(text)
        .replace(boldRx, "$1").replace(strikeRx, "$1").replace(linkRx, "$1")
        .replace(Regex("""^#{1,3}\s+""", RegexOption.MULTILINE), "")
        .replace(Regex("""^(\s*)(?:[-*]\s)?\[[xX]]\s?""", RegexOption.MULTILINE), "$1☑ ")
        .replace(Regex("""^(\s*)(?:[-*]\s)?\[ ]\s?""", RegexOption.MULTILINE), "$1☐ ")

    /** #tags in a note, lower case, without the #. */
    fun tags(text: String): Set<String> = tagRx.findAll(text).map { it.groupValues[1] }.filterNot { isHex(it) }.map { it.lowercase() }.toSet()

    /** "#D32F2F" in <f #D32F2F> is a colour, not a tag */
    private fun isHex(s: String) = s.length == 6 && s.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }

    /** [[Titles]] this note links to, as written. */
    fun links(text: String): List<String> = linkRx.findAll(text).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.distinct().toList()

    // ---- toolbar ----

    /** Puts [before] and [after] around the selection (or around the word at the cursor), or takes them away again. */
    fun wrap(v: TextFieldValue, before: String, after: String = before): TextFieldValue {
        val t = v.text
        var s = v.selection.min; var e = v.selection.max
        if (s == e) {
            // the word at the cursor
            while (s > 0 && !t[s - 1].isWhitespace()) s--
            while (e < t.length && !t[e].isWhitespace()) e++
        }
        // already wrapped: unwrap
        if (s >= before.length && e + after.length <= t.length && t.substring(s - before.length, s) == before && t.substring(e, e + after.length) == after) {
            val nt = t.substring(0, s - before.length) + t.substring(s, e) + t.substring(e + after.length)
            return TextFieldValue(nt, TextRange(s - before.length, e - before.length))
        }
        val nt = t.substring(0, s) + before + t.substring(s, e) + after + t.substring(e)
        return TextFieldValue(nt, if (s == e) TextRange(s + before.length) else TextRange(s + before.length, e + before.length))
    }

    private fun lineStart(t: String, at: Int) = t.lastIndexOf('\n', (at - 1).coerceAtLeast(-1)).let { if (at == 0) 0 else it + 1 }

    /** Sets, changes or removes a sign at the start of the cursor's line: "# ", "- ", "1. ", "[ ] ". */
    fun linePrefix(v: TextFieldValue, prefix: String): TextFieldValue {
        val t = v.text
        val ls = lineStart(t, v.selection.min.coerceIn(0, t.length))
        val line = t.substring(ls).substringBefore('\n')
        val known = Regex("""^(#{1,3}\s+|[-*•]\s(?:\[[ xX]]\s?)?|\d{1,3}[.)]\s|\[[ xX]]\s?)""").find(line)?.value.orEmpty()
        val next = when {
            prefix == "# " && known.startsWith("#") -> if (known.trim().length >= 3) "" else "#" + known.trim() + " "
            prefix == "[ ] " && known.startsWith("[ ]") -> "[x] "
            prefix == "[ ] " && (known.startsWith("[x]") || known.startsWith("[X]")) -> ""
            known == prefix -> ""
            else -> prefix
        }
        val nt = t.substring(0, ls) + next + t.substring(ls + known.length)
        val shift = next.length - known.length
        return TextFieldValue(nt, TextRange((v.selection.start + shift).coerceIn(ls, nt.length), (v.selection.end + shift).coerceIn(ls, nt.length)))
    }

    /** After Enter in a list line, the next line gets the same sign ("- ", "2. ", "[ ] "); an empty list line ends the list. */
    fun continueList(old: String, new: TextFieldValue): TextFieldValue {
        val t = new.text
        if (t.length != old.length + 1 || new.selection.collapsed.not()) return new
        val at = new.selection.start
        if (at == 0 || t[at - 1] != '\n') return new
        val prev = t.substring(lineStart(t, at - 1), at - 1)
        val m = Regex("""^(\s*)([-*•]\s(?:\[[ xX]]\s)?|(\d{1,3})([.)])\s|\[[ xX]]\s)(.*)$""").find(prev) ?: return new
        if (m.groupValues[5].isBlank()) {
            // empty list line: remove its sign instead of continuing
            val ls = lineStart(t, at - 1)
            val nt = t.substring(0, ls) + t.substring(at)
            return TextFieldValue(nt, TextRange(ls))
        }
        val sign = when {
            m.groupValues[3].isNotEmpty() -> "${m.groupValues[3].toInt() + 1}${m.groupValues[4]} "
            m.groupValues[2].contains('[') -> m.groupValues[2].replace(Regex("""\[[xX]]"""), "[ ]")
            else -> m.groupValues[2]
        }
        val ins = m.groupValues[1] + sign
        return TextFieldValue(t.substring(0, at) + ins + t.substring(at), TextRange(at + ins.length))
    }
}
