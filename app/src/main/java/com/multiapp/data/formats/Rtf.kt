package com.multiapp.data.formats

import java.nio.charset.Charset

/** RTF to simple HTML: paragraphs, bold/italic/underline, umlauts (\'xx and \uN), tables as rows. Pictures are left out. */
object Rtf {
    private val SKIP = setOf("fonttbl", "colortbl", "stylesheet", "info", "pict", "header", "footer", "headerl", "headerr", "footerl", "footerr",
        "object", "xmlnstbl", "listtable", "listoverridetable", "rsidtbl", "generator", "themedata", "colorschememapping", "latentstyles",
        "datastore", "fldinst", "bkmkstart", "bkmkend", "revtbl", "pgdsctbl", "mmathPr", "operator", "author", "title", "company")

    private class State(var b: Boolean = false, var i: Boolean = false, var u: Boolean = false, var skip: Boolean = false, var uc: Int = 1) {
        fun copy() = State(b, i, u, skip, uc)
    }

    fun toHtml(bytes: ByteArray): String {
        val src = String(bytes, Charsets.ISO_8859_1)
        var cs: Charset = Charset.forName("windows-1252")
        Regex("\\\\ansicpg(\\d+)").find(src)?.groupValues?.get(1)?.let { runCatching { cs = Charset.forName("windows-$it") }.recoverCatching { cs = Charset.forName("cp$it") } }
        val out = StringBuilder()
        val para = StringBuilder()
        val stack = ArrayDeque<State>()
        var st = State()
        var open = State()   // formatting currently open in [para]
        var pendingBytes = java.io.ByteArrayOutputStream()
        var skipChars = 0
        var inTable = false

        fun flushBytes() {
            if (pendingBytes.size() > 0) { para.append(Xml.esc(String(pendingBytes.toByteArray(), cs))); pendingBytes = java.io.ByteArrayOutputStream() }
        }
        fun syncFormat() {
            flushBytes()
            if (open.u && !st.u) para.append("</u>"); if (open.i && !st.i) para.append("</i>"); if (open.b && !st.b) para.append("</b>")
            if (!open.b && st.b) para.append("<b>"); if (!open.i && st.i) para.append("<i>"); if (!open.u && st.u) para.append("<u>")
            open = State(st.b, st.i, st.u)
        }
        fun text(s: String) { if (st.skip) return; if (skipChars > 0) { skipChars--; return }; syncFormat(); para.append(Xml.esc(s)) }
        fun endPara(tag: String = "p") {
            flushBytes()
            if (open.u) para.append("</u>"); if (open.i) para.append("</i>"); if (open.b) para.append("</b>")
            open = State()
            val t = para.toString()
            para.setLength(0)
            if (tag == "cell") { out.append("<td>").append(t).append("</td>"); return }
            if (t.isBlank()) out.append("<p>&nbsp;</p>") else out.append("<p>").append(t).append("</p>")
        }

        var i = 0
        val n = src.length
        while (i < n) {
            val c = src[i]
            when (c) {
                '{' -> { flushBytes(); stack.addLast(st); st = st.copy(); i++
                    // {\* ...} destinations nobody needs
                    if (src.startsWith("\\*", i)) st.skip = true
                }
                '}' -> { flushBytes(); st = stack.removeLastOrNull() ?: State(); i++ }
                '\\' -> {
                    i++
                    if (i >= n) break
                    val d = src[i]
                    when {
                        d == '\'' -> {
                            val hex = src.substring(i + 1, minOf(i + 3, n))
                            i += 3
                            if (st.skip) continue
                            if (skipChars > 0) { skipChars--; continue }
                            hex.toIntOrNull(16)?.let { if (pendingBytes.size() == 0) syncFormat(); pendingBytes.write(it) }
                        }
                        d == '\\' || d == '{' || d == '}' -> { text(d.toString()); i++ }
                        d == '~' -> { text("\u00a0"); i++ }
                        d == '-' -> { i++ }
                        d == '_' -> { text("-"); i++ }
                        d == '\n' || d == '\r' -> { if (!st.skip) endPara(); i++ }
                        d.isLetter() -> {
                            val start = i
                            while (i < n && src[i].isLetter()) i++
                            val word = src.substring(start, i)
                            var num: Int? = null
                            if (i < n && (src[i] == '-' || src[i].isDigit())) {
                                val s2 = i; i++
                                while (i < n && src[i].isDigit()) i++
                                num = src.substring(s2, i).toIntOrNull()
                            }
                            if (i < n && src[i] == ' ') i++
                            if (word in SKIP) { st.skip = true; continue }
                            if (st.skip) continue
                            when (word) {
                                "par", "line" -> if (word == "line") { syncFormat(); para.append("<br>") } else { if (inTable) { syncFormat(); para.append("<br>") } else endPara() }
                                "tab" -> text("\t")
                                "b" -> st.b = num != 0
                                "i" -> st.i = num != 0
                                "ul" -> st.u = num != 0
                                "ulnone" -> st.u = false
                                "plain" -> { st.b = false; st.i = false; st.u = false }
                                "uc" -> st.uc = num ?: 1
                                "u" -> { num?.let { v -> text(String(Character.toChars(if (v < 0) v + 65536 else v))) }; skipChars = st.uc }
                                "emdash" -> text("—")
                                "endash" -> text("–")
                                "bullet" -> text("•")
                                "lquote" -> text("‘")
                                "rquote" -> text("’")
                                "ldblquote" -> text("“")
                                "rdblquote" -> text("”")
                                "trowd" -> if (!inTable) { if (para.isNotBlank()) endPara(); out.append("<table><tr>"); inTable = true } else out.append("<tr>")
                                "cell" -> endPara("cell")
                                "row" -> out.append("</tr>")
                                "pard" -> if (inTable && !src.startsWith("\\intbl", i) && !src.substring(i, minOf(n, i + 200)).contains("\\intbl")) { out.append("</table>"); inTable = false }
                            }
                        }
                        else -> i++
                    }
                }
                '\r', '\n' -> i++
                else -> {
                    if (st.skip) { i++; continue }
                    // plain run of text
                    val start = i
                    while (i < n && src[i] != '\\' && src[i] != '{' && src[i] != '}' && src[i] != '\r' && src[i] != '\n') i++
                    var s = src.substring(start, i)
                    if (skipChars > 0) { val k = minOf(skipChars, s.length); s = s.substring(k); skipChars -= k }
                    if (s.isNotEmpty()) { syncFormat(); para.append(Xml.esc(String(s.toByteArray(Charsets.ISO_8859_1), cs))) }
                }
            }
        }
        if (para.isNotEmpty()) endPara()
        if (inTable) out.append("</table>")
        return out.toString()
    }
}
