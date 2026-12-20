package com.multiapp.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.multiapp.ui.LongChip
import com.multiapp.ui.Nav
import com.multiapp.ui.rs
import com.multiapp.ui.toast

/** Pure text helpers, kept apart from the UI so they can be tested. */
object TextKit {
    class Counts(val chars: Int, val noSpaces: Int, val words: Int, val lines: Int, val sentences: Int, val readMin: Int)

    fun count(t: String): Counts {
        val words = Regex("\\S+").findAll(t).count()
        return Counts(
            chars = t.codePointCount(0, t.length),
            noSpaces = t.filterNot { it.isWhitespace() }.let { it.codePointCount(0, it.length) },
            words = words,
            lines = if (t.isEmpty()) 0 else t.lines().size,
            sentences = Regex("[^.!?]+[.!?]+").findAll(t).count().let { if (it == 0 && t.isNotBlank()) 1 else it },
            readMin = if (words == 0) 0 else maxOf(1, (words + 199) / 200),
        )
    }

    enum class Op { SAME, ADD, DEL }
    class Piece(val op: Op, val text: String)

    /** Word-level difference (LCS); falls back to line level when the texts are very long. */
    fun diff(a: String, b: String): List<Piece> {
        val tok = { s: String -> Regex("\\s+|[^\\s]+").findAll(s).map { it.value }.toList() }
        var x = tok(a); var y = tok(b)
        if (x.size.toLong() * y.size > 4_000_000L) { x = a.split("\n").map { it + "\n" }; y = b.split("\n").map { it + "\n" } }
        if (x.size.toLong() * y.size > 4_000_000L) return listOf(Piece(Op.DEL, a), Piece(Op.ADD, b))
        val n = x.size; val m = y.size
        val l = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) for (j in m - 1 downTo 0)
            l[i][j] = if (x[i] == y[j]) l[i + 1][j + 1] + 1 else maxOf(l[i + 1][j], l[i][j + 1])
        val out = mutableListOf<Piece>()
        fun add(op: Op, s: String) { if (out.isNotEmpty() && out.last().op == op) out[out.lastIndex] = Piece(op, out.last().text + s) else out += Piece(op, s) }
        var i = 0; var j = 0
        while (i < n && j < m) {
            when {
                x[i] == y[j] -> { add(Op.SAME, x[i]); i++; j++ }
                l[i + 1][j] >= l[i][j + 1] -> { add(Op.DEL, x[i]); i++ }
                else -> { add(Op.ADD, y[j]); j++ }
            }
        }
        while (i < n) add(Op.DEL, x[i++])
        while (j < m) add(Op.ADD, y[j++])
        return out
    }

    fun b64(t: String, encode: Boolean): String = if (encode)
        android.util.Base64.encodeToString(t.toByteArray(), android.util.Base64.NO_WRAP)
    else String(android.util.Base64.decode(t.trim(), android.util.Base64.DEFAULT))

    fun url(t: String, encode: Boolean): String = if (encode) java.net.URLEncoder.encode(t, "UTF-8") else java.net.URLDecoder.decode(t, "UTF-8")

    fun password(len: Int, upper: Boolean, digits: Boolean, symbols: Boolean, easy: Boolean): String {
        val lowerS = if (easy) "abcdefghijkmnpqrstuvwxyz" else "abcdefghijklmnopqrstuvwxyz"
        val upperS = if (easy) "ABCDEFGHJKLMNPQRSTUVWXYZ" else "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        val digitS = if (easy) "23456789" else "0123456789"
        val symS = "!#%&*+-=?@_."
        val sets = listOfNotNull(lowerS, upperS.takeIf { upper }, digitS.takeIf { digits }, symS.takeIf { symbols })
        val all = sets.joinToString("")
        val r = java.security.SecureRandom()
        val chars = MutableList(len.coerceAtLeast(sets.size)) { all[r.nextInt(all.length)] }
        // at least one of each chosen kind
        sets.forEachIndexed { i, s -> chars[i] = s[r.nextInt(s.length)] }
        chars.shuffle(r)
        return chars.joinToString("")
    }

    fun titleCase(t: String) = t.split(Regex("(?<=\\s)")).joinToString("") { w -> w.lowercase().replaceFirstChar { it.titlecase() } }
}

/** Werkzeuge › Text (picked 15A): counting, comparing, converting and a password generator. */
@Composable
fun TextTools(nav: Nav, onBack: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("Zählen", "Vergleichen", "Umwandeln", "Passwort")
    Scaffold(topBar = { ToolBar("Text", nav, onBack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            LazyRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tabs.forEachIndexed { i, t -> item(t) { LongChip(tab == i, t) { tab = i } } }
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (tab) {
                    0 -> CountPart()
                    1 -> ComparePart()
                    2 -> ConvertPart()
                    else -> PasswordPart()
                }
            }
        }
    }
}

private fun copy(ctx: android.content.Context, s: String) {
    val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
    cm?.setPrimaryClip(android.content.ClipData.newPlainText("Text", s))
    toast(ctx, "Kopiert")
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier) {
    Surface(shape = rs(14), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = modifier) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CountPart() {
    var t by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth().heightIn(min = 160.dp), label = { Text("Text einfügen oder tippen") })
    val c = TextKit.count(t)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatBox("Wörter", "${c.words}", Modifier.weight(1f))
        StatBox("Zeichen", "${c.chars}", Modifier.weight(1f))
        StatBox("ohne Leerz.", "${c.noSpaces}", Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatBox("Zeilen", "${c.lines}", Modifier.weight(1f))
        StatBox("Sätze", "${c.sentences}", Modifier.weight(1f))
        StatBox("Lesezeit", "${c.readMin} min", Modifier.weight(1f))
    }
}

@Composable
private fun ComparePart() {
    var a by rememberSaveable { mutableStateOf("") }
    var b by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(a, { a = it }, Modifier.fillMaxWidth().heightIn(min = 100.dp), label = { Text("Text 1 (alt)") })
    OutlinedTextField(b, { b = it }, Modifier.fillMaxWidth().heightIn(min = 100.dp), label = { Text("Text 2 (neu)") })
    if (a.isEmpty() && b.isEmpty()) return
    val pieces = remember(a, b) { TextKit.diff(a, b) }
    val added = pieces.filter { it.op == TextKit.Op.ADD }.sumOf { Regex("\\S+").findAll(it.text).count() }
    val removed = pieces.filter { it.op == TextKit.Op.DEL }.sumOf { Regex("\\S+").findAll(it.text).count() }
    val addC = Color(0xFF2E7D32); val delC = Color(0xFFC62828)
    Text(if (added == 0 && removed == 0) "Beide Texte sind gleich." else "$added Wörter neu, $removed entfernt",
        fontWeight = FontWeight.Medium)
    val shown: AnnotatedString = buildAnnotatedString {
        pieces.forEach { p ->
            when (p.op) {
                TextKit.Op.SAME -> append(p.text)
                TextKit.Op.ADD -> withStyle(SpanStyle(background = addC.copy(alpha = .25f), color = addC)) { append(p.text) }
                TextKit.Op.DEL -> withStyle(SpanStyle(background = delC.copy(alpha = .2f), color = delC, textDecoration = TextDecoration.LineThrough)) { append(p.text) }
            }
        }
    }
    Surface(shape = rs(14), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        SelectionContainer { Text(shown, Modifier.fillMaxWidth().padding(12.dp)) }
    }
}

@Composable
private fun ConvertPart() {
    val ctx = LocalContext.current
    var t by rememberSaveable { mutableStateOf("") }
    var out by rememberSaveable { mutableStateOf("") }
    fun doRun(f: () -> String) { out = runCatching(f).getOrElse { "Das geht mit diesem Text nicht." } }
    OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth().heightIn(min = 120.dp), label = { Text("Eingabe") })
    val rows = listOf(
        listOf("Base64 ↑" to { TextKit.b64(t, true) }, "Base64 ↓" to { TextKit.b64(t, false) }),
        listOf("URL ↑" to { TextKit.url(t, true) }, "URL ↓" to { TextKit.url(t, false) }),
        listOf("GROSS" to { t.uppercase() }, "klein" to { t.lowercase() }, "Wörter Groß" to { TextKit.titleCase(t) }),
        listOf("Leerzeilen weg" to { t.lines().filter { it.isNotBlank() }.joinToString("\n") }, "Umdrehen" to { t.reversed() }),
    )
    rows.forEach { r ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            r.forEach { (label, f) -> FilledTonalButton(onClick = { doRun(f) }, modifier = Modifier.weight(1f)) { Text(label, maxLines = 1) } }
        }
    }
    Text("↑ verschlüsseln (kodieren), ↓ entschlüsseln (dekodieren)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (out.isNotEmpty()) Surface(shape = rs(14), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            SelectionContainer(Modifier.weight(1f).padding(vertical = 12.dp)) { Text(out, fontFamily = FontFamily.Monospace) }
            IconButton(onClick = { copy(ctx, out) }) { Icon(Icons.Rounded.ContentCopy, "Kopieren") }
        }
    }
}

@Composable
private fun PasswordPart() {
    val ctx = LocalContext.current
    var len by rememberSaveable { mutableFloatStateOf(16f) }
    var upper by rememberSaveable { mutableStateOf(true) }
    var digits by rememberSaveable { mutableStateOf(true) }
    var symbols by rememberSaveable { mutableStateOf(true) }
    var easy by rememberSaveable { mutableStateOf(false) }
    var pw by remember { mutableStateOf("") }
    fun make() { pw = TextKit.password(len.toInt(), upper, digits, symbols, easy) }
    if (pw.isEmpty()) make()
    Surface(shape = rs(16), color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            SelectionContainer(Modifier.weight(1f).padding(vertical = 16.dp)) {
                Text(pw, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium)
            }
            IconButton(onClick = { make() }) { Icon(Icons.Rounded.Refresh, "Neu") }
            IconButton(onClick = { copy(ctx, pw) }) { Icon(Icons.Rounded.ContentCopy, "Kopieren") }
        }
    }
    Text("Länge: ${len.toInt()}", fontWeight = FontWeight.Medium)
    Slider(len, { len = it; make() }, valueRange = 6f..64f, steps = 57)
    SwitchRow("Großbuchstaben", upper) { upper = it; make() }
    SwitchRow("Ziffern", digits) { digits = it; make() }
    SwitchRow("Sonderzeichen", symbols) { symbols = it; make() }
    SwitchRow("Leicht lesbar (ohne l, I, 0, O)", easy) { easy = it; make() }
    Text("Wird nur auf dem Handy erzeugt (sicherer Zufall) und nirgends gespeichert.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
