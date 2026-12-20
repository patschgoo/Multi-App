package com.multiapp.screens

import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Delete

import com.multiapp.ui.rs
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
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
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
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
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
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
    // Opens on the first tab, or on the one used last when "Letzten Reiter merken" is on
    var tab by remember { mutableIntStateOf(com.multiapp.data.Store.prefs.let { if (it.lastTabs) it.calcTab else 0 }) }
    LaunchedEffect(tab) { val p = com.multiapp.data.Store.prefs; if (p.lastTabs && p.calcTab != tab) setPrefs(p.copy(calcTab = tab)) }
    var expr by remember { mutableStateOf("") }
    Scaffold(topBar = {
        ModuleTopBar("Rechner", nav) {
            // a spoken calculation becomes the expression (always check it: numbers are easy to mishear)
            if (com.multiapp.data.Voice.calcMic) CalcMic { expr = it; tab = 0 }
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            val tabFit = com.multiapp.ui.rememberFitGroup()
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                listOf("Rechner", "Umrechner", "Werkzeuge", "Verlauf").forEachIndexed { i, l ->
                    SegmentedButton(tab == i, { tab = i }, SegmentedButtonDefaults.itemShape(i, 4), label = { com.multiapp.ui.FitText(l, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp), group = tabFit) }, icon = {})
                }
            }
            when (tab) {
                0 -> CalcPad(expr) { expr = it }
                1 -> Converter()
                2 -> CalcTools()
                else -> History { expr = it; tab = 0 }
            }
        }
    }
}

@Composable
private fun CalcPad(expr: String, setExpr: (String) -> Unit) {
    var sci by remember { mutableStateOf(false) }
    var deg by remember { mutableStateOf(true) }
    var inv by remember { mutableStateOf(false) }
    // After "=", a digit starts a new calculation while an operator continues with the result.
    var fresh by remember { mutableStateOf(false) }
    val preview = Calc.eval(expr, deg)?.let { Calc.result(it) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    fun press(k: String) {
        val ops = "+−×÷^"
        val wasFresh = fresh
        fresh = false
        com.multiapp.data.Feel.key(ctx)
        when (k) {
            "AC" -> setExpr("")
            "⌫" -> setExpr(if (wasFresh) "" else expr.dropLast(1))
            "=" -> {
                val r = Calc.eval(expr, deg) ?: return
                val s = Calc.result(r)
                if (s != expr) Store.addCalc("$expr = $s")
                setExpr(s); fresh = true
            }
            "( )" -> {
                if (wasFresh) { setExpr("("); return }
                val open = expr.count { it == '(' } - expr.count { it == ')' }
                val last = expr.lastOrNull()
                setExpr(expr + if (open > 0 && last != null && (last.isDigit() || last == ')' || last == '%' || last == 'π')) ")" else "(")
            }
            else -> {
                val startsNew = wasFresh && k !in ops && k != "%" && k != "!"
                val e = if (startsNew) "" else expr
                if (k in ops && e.isNotEmpty() && e.last() in ops) setExpr(e.dropLast(1) + k)
                else if (k in ops && e.isEmpty() && k != "−") Unit
                else setExpr(e + k)
            }
        }
    }
    // Tape at the top, display and keys at the bottom. When the height is short (large text, scientific rows),
    // the tape goes first, then the key rows share what is left, so the bottom row ("0 , ⌫ =") always shows.
    val ratio = if (sci) 1.6f else 1.35f
    val navBottom = WindowInsets.navigationBars.getBottom(LocalDensity.current)
    Layout(content = {
        // paper tape: the last three calculations
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp), horizontalAlignment = Alignment.End) {
            Store.calcHistory.takeLast(3).forEach { h ->
                Text(Calc.show(h), Modifier.clickable { setExpr(h.substringAfterLast("= ")); fresh = true }.padding(vertical = 2.dp),
                    color = MaterialTheme.colorScheme.outline, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
        Column(Modifier.fillMaxWidth()) {
        Text(Calc.show(expr.ifEmpty { "0" }), Modifier.fillMaxWidth().padding(horizontal = 24.dp), textAlign = TextAlign.End,
            fontSize = if (expr.length > 14) 30.sp else 42.sp, maxLines = 2)
        Text(if (preview != null && preview != expr) Calc.show(preview) else " ", Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
            textAlign = TextAlign.End, fontSize = 26.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { deg = !deg }) { Text(if (deg) "DEG" else "RAD", fontSize = 15.sp) }
            Spacer(Modifier.weight(1f))
            // 🔊 the result in German words („eintausenddreihunderteinundzwanzig Komma fünf“)
            if (com.multiapp.data.Voice.calcSpeak) IconButton(onClick = {
                val r = preview ?: Calc.eval(expr, deg)?.let { Calc.result(it) }
                if (r == null) com.multiapp.ui.toast(ctx, "Noch kein Ergebnis")
                else com.multiapp.data.Speaker.say(ctx, com.multiapp.data.ReadText.number(r))
            }) { Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.VolumeUp, "Ergebnis vorlesen") }
            IconButton(onClick = { sci = !sci }) { Icon(if (sci) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, "Wissenschaftlich") }
        }
        if (sci) {
            val trig = if (inv) listOf("asin", "acos", "atan") else listOf("sin", "cos", "tan")
            val rows = listOf(listOf("INV") + trig + listOf("ln"), listOf("log", "√", "π", "e", "^", "!"))
            Column(Modifier.padding(horizontal = 12.dp)) {
                rows.forEach { r ->
                    Row {
                        r.forEach { k ->
                            TextButton(onClick = {
                                when (k) {
                                    "INV" -> inv = !inv
                                    in listOf("sin", "cos", "tan", "asin", "acos", "atan", "ln", "log") -> press("$k(")
                                    else -> press(k)
                                }
                            }, modifier = Modifier.weight(1f)) {
                                Text(if (k == "INV" && inv) "INV ✓" else k, fontSize = 17.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
        }
        val keys = listOf("AC", "( )", "%", "÷", "7", "8", "9", "×", "4", "5", "6", "−", "1", "2", "3", "+", "0", ",", "⌫", "=")
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(bottom = 12.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            keys.chunked(4).forEach { row ->
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k -> Key(k, Modifier.weight(1f).fillMaxHeight()) { press(k) } }
                }
            }
        }
    }, modifier = Modifier.fillMaxSize()) { ms, c ->
        val w = c.maxWidth
        val loose = Constraints(maxWidth = w)
        val tape = ms[0].measure(loose)
        val mid = ms[1].measure(loose)
        val gap = 8.dp.toPx()
        val keyW = (w - 24.dp.toPx() - 3 * gap) / 4f
        // Height the keys would have in their usual shape
        val natural = (5 * keyW / ratio + 4 * gap + 12.dp.toPx() + navBottom).toInt()
        val h = if (c.hasBoundedHeight) c.maxHeight else tape.height + mid.height + natural
        val withTape = tape.height + mid.height + natural <= h
        val floor = minOf(h, natural, (5 * 32.dp.toPx() + 4 * gap + 12.dp.toPx() + navBottom).toInt())
        val padH = if (withTape) natural else (h - mid.height).coerceIn(floor, natural)
        val pad = ms[2].measure(Constraints.fixed(w, padH))
        layout(w, h) {
            if (withTape) tape.place(0, 0)
            mid.place(0, h - padH - mid.height)
            pad.place(0, h - padH)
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
    val style = Store.look.keyStyle
    val shape = if (style == 1) com.multiapp.ui.rs(12) else RoundedCornerShape(50)
    val b = if (style == 2 && k != "=") androidx.compose.ui.graphics.Color.Transparent else bg
    Box(mod.clip(shape).background(b).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(Calc.show(k), fontSize = 24.sp, color = if (style == 2 && k != "=" && b != bg && fg == cs.onPrimaryContainer) cs.primary else fg)
    }
}

/** Long-press a calculation: Kopieren (the result or the whole line), Löschen. */
@Composable
private fun CalcLineMenu(h: String, open: Boolean, onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    fun copy(t: String) {
        (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
            .setPrimaryClip(android.content.ClipData.newPlainText("Rechner", t))
        com.multiapp.ui.toast(ctx, "Kopiert")
    }
    androidx.compose.material3.DropdownMenu(open, onClose) {
        androidx.compose.material3.DropdownMenuItem(text = { Text("Ergebnis kopieren") }, leadingIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.ContentCopy, null) },
            onClick = { onClose(); copy(h.substringAfterLast("= ")) })
        androidx.compose.material3.DropdownMenuItem(text = { Text("Rechnung kopieren") }, leadingIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.Calculate, null) },
            onClick = { onClose(); copy(Calc.show(h)) })
        androidx.compose.material3.DropdownMenuItem(text = { Text("Löschen") }, leadingIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.Delete, null) },
            onClick = {
                onClose()
                val i = Store.calcHistory.lastIndexOf(h)
                if (i >= 0) { Store.calcHistory.removeAt(i); Store.save(); com.multiapp.ui.Undo.show("Rechnung gelöscht") { Store.calcHistory.add(i.coerceAtMost(Store.calcHistory.size), h); Store.save() } }
            })
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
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
                var m by remember { mutableStateOf(false) }
                Box(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().combinedClickable(onClick = { onPick(h.substringAfterLast("= ")) }, onLongClick = { m = true })
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.End) {
                        Text(h.substringBeforeLast(" ="), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("= " + h.substringAfterLast("= "), fontSize = 22.sp)
                    }
                    Box(Modifier.align(Alignment.TopEnd)) { CalcLineMenu(h, m) { m = false } }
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
    // „Nach Nutzung“ (Einstellungen › Bedienung): most used first, fixed while the page is open so chips don't jump
    val cats = remember { com.multiapp.data.ByUse.sort(com.multiapp.data.ByUse.CONV, listOf(currency) + Units.categories) { it.name } }
    var cat by remember { mutableIntStateOf(0) }
    val isCur = cats[cat] === currency
    var fromIdx by remember(cat) { mutableIntStateOf(0) }
    var input by remember(cat) { mutableStateOf("1") }
    var loading by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    suspend fun load() {
        loading = true; failed = false
        val r = withContext(Dispatchers.IO) { Units.fetchEcb() }
        if (r != null) { Store.ratesDate = r.first; Store.rates = r.second; Store.ratesFetched = System.currentTimeMillis(); Store.save() } else failed = true
        loading = false
    }
    // Online only when the person turned it on (Einstellungen › Online-Funktionen).
    LaunchedEffect(Store.settings.ratesAuto) {
        if (Store.settings.ratesAuto && System.currentTimeMillis() - Store.ratesFetched > 6 * 3600_000L) load()
    }

    val units: List<ConvUnit> = if (isCur) {
        val order = Units.currencyNames.keys.toList()
        Store.rates.keys.sortedBy { order.indexOf(it).let { i -> if (i < 0) 999 else i } }.map { code ->
            val rate = Store.rates[code] ?: 1.0
            ConvUnit("$code · ${Units.currencyNames[code] ?: code}", code, { it / rate }, { it * rate })
        }
    } else cats[cat].units
    val value = com.multiapp.data.Money.parse(input) ?: 0.0
    val base = units.getOrNull(fromIdx)?.toBase?.invoke(value) ?: 0.0

    Column(Modifier.fillMaxSize()) {
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(cats) { i, c -> FilterChip(cat == i, { cat = i; com.multiapp.data.ByUse.count(com.multiapp.data.ByUse.CONV, c.name) }, label = { Text(c.name) }) }
        }
        if (isCur) {
            val old = System.currentTimeMillis() - Store.ratesFetched > 3 * 24 * 3600_000L
            Text(
                when {
                    loading -> "Lade Kurse der Europäischen Zentralbank…"
                    failed -> "Keine Verbindung. Gespeicherte Kurse werden verwendet."
                    Store.rates.isEmpty() -> "Noch keine Kurse gespeichert. Laden geht einmal kurz ins Internet (EZB)."
                    else -> "Kurse der EZB vom ${Store.ratesDate} · offline gespeichert"
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp),
            )
            if (!Store.settings.ratesAuto && !loading && (Store.rates.isEmpty() || old)) {
                Surface(shape = rs(16), color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (Store.rates.isEmpty()) "Kurse fehlen" else "Kurse sind älter als 3 Tage", Modifier.weight(1f), fontWeight = FontWeight.Medium)
                            RecommendedBadge()
                        }
                        Text("Automatisch laden hält die Kurse aktuell (höchstens alle 6 Stunden, sonst bleibt alles offline).",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { Store.settings = Store.settings.copy(ratesAuto = true); Store.save() }, Modifier.weight(1f)) { Text("Automatisch", maxLines = 1) }
                            OutlinedButton(onClick = { scope.launch { load() } }, Modifier.weight(1f)) { Text("Einmal laden", maxLines = 1) }
                        }
                    }
                }
            }
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            itemsIndexed(units) { i, u ->
                val sel = i == fromIdx
                val shown = if (sel) input else Calc.format(u.fromBase(base))
                Surface(
                    onClick = { if (!sel) { input = Calc.format(u.fromBase(base)).let { if (it == "Fehler") "0" else it }; fromIdx = i } },
                    shape = rs(14),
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

/** Mic in the Rechner top bar: „zwölf Komma fünf mal vier plus achtzehn Komma neun“ → 12,5×4+18,9. */
@Composable
private fun CalcMic(onExpr: (String) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val sp = com.multiapp.ui.rememberSpeech { spoken ->
        val e = com.multiapp.data.SpokenCalc.toExpression(spoken)
        if (e == null) com.multiapp.ui.toast(ctx, "Keine Rechnung erkannt: „$spoken“")
        else onExpr(e)
    }
    com.multiapp.ui.MicIcon(sp.listening, sp.level) { if (sp.listening) sp.stop() else sp.start() }
}
