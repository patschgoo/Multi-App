package com.multiapp.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.Calc
import com.multiapp.data.ConvCategory
import com.multiapp.data.ConvUnit
import com.multiapp.data.Store
import com.multiapp.data.Units
import com.multiapp.ui.ModuleTopBar
import com.multiapp.ui.Nav
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalculatorScreen(nav: Nav) {
    var tab by remember { mutableIntStateOf(0) }
    var expr by remember { mutableStateOf("") }
    Scaffold(topBar = { ModuleTopBar("Rechner", nav) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                listOf("Rechner", "Umrechner", "Verlauf").forEachIndexed { i, l ->
                    SegmentedButton(tab == i, { tab = i }, SegmentedButtonDefaults.itemShape(i, 3)) { Text(l) }
                }
            }
            when (tab) {
                0 -> CalcPad(expr) { expr = it }
                1 -> Converter()
                else -> History { expr = it; tab = 0 }
            }
        }
    }
}

@Composable
private fun CalcPad(expr: String, setExpr: (String) -> Unit) {
    var sci by remember { mutableStateOf(false) }
    val preview = Calc.eval(expr)?.let { Calc.format(it) }
    fun press(k: String) {
        val ops = "+−×÷^"
        when (k) {
            "AC" -> setExpr("")
            "⌫" -> setExpr(expr.dropLast(1))
            "=" -> {
                val r = Calc.eval(expr) ?: return
                val s = Calc.format(r)
                if (s != expr) Store.addCalc("$expr = $s")
                setExpr(s)
            }
            "( )" -> {
                val open = expr.count { it == '(' } - expr.count { it == ')' }
                val last = expr.lastOrNull()
                setExpr(expr + if (open > 0 && last != null && (last.isDigit() || last == ')' || last == '%' || last == 'π')) ")" else "(")
            }
            else -> {
                if (k in ops && expr.isNotEmpty() && expr.last() in ops) setExpr(expr.dropLast(1) + k)
                else if (k in ops && expr.isEmpty() && k != "−") Unit
                else setExpr(expr + k)
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Text(Store.calcHistory.lastOrNull() ?: "", Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            textAlign = TextAlign.End, color = MaterialTheme.colorScheme.outline, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.weight(1f))
        Text(expr.ifEmpty { "0" }, Modifier.fillMaxWidth().padding(horizontal = 24.dp), textAlign = TextAlign.End,
            fontSize = if (expr.length > 14) 30.sp else 42.sp, maxLines = 2)
        Text(if (preview != null && preview != expr) preview else " ", Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
            textAlign = TextAlign.End, fontSize = 26.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (sci) listOf("√", "π", "^", "!").forEach { k ->
                TextButton(onClick = { press(k) }, modifier = Modifier.weight(1f)) { Text(k, fontSize = 18.sp) }
            } else Spacer(Modifier.weight(1f))
            IconButton(onClick = { sci = !sci }) { Icon(if (sci) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, "Wissenschaftlich") }
        }
        val keys = listOf("AC", "( )", "%", "÷", "7", "8", "9", "×", "4", "5", "6", "−", "1", "2", "3", "+", "0", ",", "⌫", "=")
        Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            keys.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k -> Key(k, Modifier.weight(1f)) { press(k) } }
                }
            }
        }
    }
}

@Composable
private fun Key(k: String, mod: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val (bg, fg) = when {
        k == "=" -> cs.primary to cs.onPrimary
        k in listOf("AC", "( )", "%", "÷", "×", "−", "+") -> cs.primaryContainer to cs.onPrimaryContainer
        else -> cs.surfaceContainerHigh to cs.onSurface
    }
    Box(mod.aspectRatio(1.35f).clip(RoundedCornerShape(50)).background(bg).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(k, fontSize = 24.sp, color = fg)
    }
}

@Composable
private fun History(onPick: (String) -> Unit) {
    if (Store.calcHistory.isEmpty()) {
        Text("Noch keine Berechnungen.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Column {
        TextButton(onClick = { Store.calcHistory.clear(); Store.save() }, modifier = Modifier.align(Alignment.End).padding(end = 8.dp)) { Text("Verlauf löschen") }
        LazyColumn {
            items(Store.calcHistory.reversed()) { h ->
                Column(Modifier.fillMaxWidth().clickable { onPick(h.substringAfterLast("= ")) }.padding(horizontal = 24.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.End) {
                    Text(h.substringBeforeLast(" ="), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("= " + h.substringAfterLast("= "), fontSize = 22.sp)
                }
            }
        }
    }
}

@Composable
private fun Converter() {
    val currency = remember {
        ConvCategory("Währung", emptyList())
    }
    val cats = listOf(currency) + Units.categories
    var cat by remember { mutableIntStateOf(0) }
    var fromIdx by remember(cat) { mutableIntStateOf(0) }
    var input by remember(cat) { mutableStateOf("1") }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (System.currentTimeMillis() - Store.ratesFetched > 6 * 3600_000L) {
            loading = true
            val r = withContext(Dispatchers.IO) { Units.fetchEcb() }
            if (r != null) { Store.ratesDate = r.first; Store.rates = r.second; Store.ratesFetched = System.currentTimeMillis(); Store.save() }
            loading = false
        }
    }

    val units: List<ConvUnit> = if (cat == 0) {
        val order = Units.currencyNames.keys.toList()
        Store.rates.keys.sortedBy { order.indexOf(it).let { i -> if (i < 0) 999 else i } }.map { code ->
            val rate = Store.rates[code] ?: 1.0
            ConvUnit("$code · ${Units.currencyNames[code] ?: code}", code, { it / rate }, { it * rate })
        }
    } else cats[cat].units
    val value = input.replace(".", "").replace(',', '.').toDoubleOrNull() ?: 0.0
    val base = units.getOrNull(fromIdx)?.toBase?.invoke(value) ?: 0.0

    Column(Modifier.fillMaxSize()) {
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(cats) { i, c -> FilterChip(cat == i, { cat = i }, label = { Text(c.name) }) }
        }
        if (cat == 0) Text(
            when {
                loading -> "Lade Kurse der Europäischen Zentralbank…"
                Store.rates.isEmpty() -> "Keine Kurse gespeichert. Für Währungen einmal mit dem Internet verbinden."
                else -> "Kurse der EZB vom ${Store.ratesDate} · offline gespeichert"
            },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp),
        )
        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            itemsIndexed(units) { i, u ->
                val sel = i == fromIdx
                val shown = if (sel) input else Calc.format(u.fromBase(base))
                Surface(
                    onClick = { if (!sel) { input = Calc.format(u.fromBase(base)).let { if (it == "Fehler") "0" else it }; fromIdx = i } },
                    shape = RoundedCornerShape(14.dp),
                    color = if (sel) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(u.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(u.symbol, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(shown, fontSize = if (sel) 24.sp else 20.sp, fontWeight = if (sel) FontWeight.Medium else FontWeight.Normal)
                    }
                }
            }
        }
        val keys = listOf("7", "8", "9", "⌫", "4", "5", "6", "AC", "1", "2", "3", "±", "0", "00", ",", "")
        Column(Modifier.padding(12.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            keys.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { k ->
                        if (k.isEmpty()) Spacer(Modifier.weight(1f)) else
                            Box(Modifier.weight(1f).height(52.dp).clip(CircleShape)
                                .background(if (k in listOf("⌫", "AC", "±")) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable {
                                    input = when (k) {
                                        "⌫" -> input.dropLast(1).ifEmpty { "0" }
                                        "AC" -> "0"
                                        "±" -> if (input.startsWith("-")) input.drop(1) else "-$input"
                                        "," -> if (input.contains(',')) input else "$input,"
                                        else -> if (input == "0") (if (k == "00") "0" else k) else input + k
                                    }
                                }, contentAlignment = Alignment.Center) { Text(k, fontSize = 20.sp) }
                    }
                }
            }
        }
    }
}
