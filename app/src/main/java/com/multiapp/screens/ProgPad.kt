package com.multiapp.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.ProgCalc
import com.multiapp.ui.rs

/**
 * Rechner › Programmierer (picked 24B): whole numbers in HEX, DEC, OCT and BIN. The four lines show the
 * result in every base; tapping one types in that base from then on (the calculation is converted).
 */
@Composable
fun ProgPad() {
    val ctx = LocalContext.current
    var base by rememberSaveable { mutableIntStateOf(16) }
    var expr by rememberSaveable { mutableStateOf("") }
    var loud by rememberSaveable { mutableStateOf(false) }
    val out = ProgCalc.calc(expr, base)
    val cs = MaterialTheme.colorScheme

    fun last(): String? = ProgCalc.tokens(expr).lastOrNull()
    fun lastIsNumber(): Boolean = last()?.let { it !in ProgCalc.ops } ?: false
    fun press(k: String) {
        loud = false
        com.multiapp.data.Feel.key(ctx)
        val t = ProgCalc.tokens(expr).toMutableList()
        when (k) {
            "AC" -> expr = ""
            "⌫" -> {
                val l = t.lastOrNull() ?: return
                if (l !in ProgCalc.ops && l.removePrefix("−").length > 1) t[t.lastIndex] = l.dropLast(1) else t.removeAt(t.lastIndex)
                expr = t.joinToString(" ")
            }
            "=" -> when (out) {
                is ProgCalc.Out.Ok -> {
                    val r = ProgCalc.typed(out.v, base)
                    if (r != expr) com.multiapp.data.Store.addCalc("${baseName(base)}: $expr = ${ProgCalc.show(out.v, base)}")
                    expr = r
                }
                else -> if (expr.isNotEmpty()) loud = true
            }
            "±" -> {
                val l = t.lastOrNull()
                if (l != null && l !in ProgCalc.ops) t[t.lastIndex] = if (l.startsWith("−")) l.removePrefix("−") else "−$l"
                else t += "−"
                expr = t.joinToString(" ")
            }
            in ProgCalc.ops -> {
                val binary = k !in listOf("NOT", "(", ")")
                val l = t.lastOrNull()
                if (binary && l != null && l in ProgCalc.ops && l !in listOf(")") ) t[t.lastIndex] = k
                else if (binary && l == null) return
                else t += k
                expr = t.joinToString(" ")
            }
            else -> {
                if (!ProgCalc.digitOk(k[0], base)) return
                if (lastIsNumber()) t[t.lastIndex] = t.last() + k else t += k
                expr = t.joinToString(" ")
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Text(expr.ifEmpty { "0" }, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp), textAlign = TextAlign.End,
            fontSize = 30.sp, lineHeight = 34.sp, maxLines = 3, fontFamily = FontFamily.Monospace)
        val why = when (out) {
            is ProgCalc.Out.Bad -> out.why
            ProgCalc.Out.Open -> if (loud) "Die Rechnung ist noch nicht fertig" else null
            else -> null
        }
        if (why != null) Text(why, Modifier.fillMaxWidth().padding(horizontal = 24.dp), textAlign = TextAlign.End,
            color = if (loud || out is ProgCalc.Out.Bad) cs.error else cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        val v = (out as? ProgCalc.Out.Ok)?.v
        // HEX / DEC / OCT / BIN lines; the chosen one is marked, a tap switches and converts what is typed
        listOf(16, 10, 8, 2).forEach { b ->
            val on = b == base
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(rs(10))
                .then(if (on) Modifier.background(cs.secondaryContainer) else Modifier)
                .clickable { if (b != base) { expr = ProgCalc.convert(expr, base, b); base = b } }
                .padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(baseName(b), Modifier.width(44.dp), fontWeight = FontWeight.Medium, color = if (on) cs.onSecondaryContainer else cs.primary, fontSize = 14.sp)
                Text(v?.let { ProgCalc.show(it, b) } ?: "", Modifier.weight(1f), textAlign = TextAlign.End, maxLines = 2,
                    fontFamily = FontFamily.Monospace, fontSize = if (b == 2) 12.sp else 15.sp, color = if (on) cs.onSecondaryContainer else cs.onSurfaceVariant)
            }
        }
        val rows = listOf(
            listOf("A", "B", "AND", "OR", "AC"),
            listOf("C", "D", "XOR", "NOT", "⌫"),
            listOf("E", "F", "<<", ">>", "MOD"),
            listOf("7", "8", "9", "(", "÷"),
            listOf("4", "5", "6", ")", "×"),
            listOf("1", "2", "3", "±", "−"),
            listOf("0", "=", "+"),
        )
        Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp).padding(top = 8.dp, bottom = 12.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { r ->
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    r.forEach { k ->
                        val digit = k.length == 1 && k[0].isLetterOrDigit()
                        val ok = !digit || ProgCalc.digitOk(k[0], base)
                        val op = !digit && k != "AC" && k != "⌫"
                        val w = when { r.size == 3 && k == "0" -> 2f; r.size == 3 && k == "=" -> 2f; else -> 1f }
                        Box(Modifier.weight(w).fillMaxHeight().clip(rs(16))
                            .background(when { k == "=" -> cs.primary; op -> cs.secondaryContainer; else -> cs.surfaceContainerHigh })
                            .clickable(enabled = ok) { press(k) }, contentAlignment = Alignment.Center) {
                            Text(k, fontSize = if (k.length > 2) 14.sp else 19.sp, fontWeight = if (k.length > 1) FontWeight.Medium else FontWeight.Normal,
                                color = when { !ok -> cs.outline.copy(alpha = .5f); k == "=" -> cs.onPrimary; op -> cs.onSecondaryContainer; else -> cs.onSurface })
                        }
                    }
                }
            }
        }
    }
}

private fun baseName(b: Int) = when (b) { 16 -> "HEX"; 8 -> "OCT"; 2 -> "BIN"; else -> "DEC" }
