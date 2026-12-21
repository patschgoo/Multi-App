package com.multiapp.screens

import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.input.pointer.pointerInput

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
import androidx.compose.material.icons.rounded.PostAdd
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
import androidx.compose.material.icons.rounded.History

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalculatorScreen(nav: Nav) {
    // Opens on the first tab, or on the one used last when "Letzten Reiter merken" is on
    var tab by remember { mutableIntStateOf(com.multiapp.data.Store.prefs.let { if (it.lastTabs) it.calcTab else 0 }) }
    LaunchedEffect(tab) { val p = com.multiapp.data.Store.prefs; if (p.lastTabs && p.calcTab != tab) setPrefs(p.copy(calcTab = tab)) }
    var expr by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    Scaffold(topBar = {
        ModuleTopBar("Rechner", nav) {
            // a spoken calculation becomes the expression (always check it: numbers are easy to mishear)
            if (com.multiapp.data.Voice.calcMic) CalcMic { expr = Calc.raw(it); tab = 0 }
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            val tabFit = com.multiapp.ui.rememberFitGroup()
            // „Programmierer“ (picked 24B) is a fifth tab once it is switched on in Einstellungen › Rechner
            val prog = Store.prefs.calcProg
            if (!prog && tab == 4) tab = 0
            val labels = listOf("Rechner", "Umrechner", "Werkzeuge", "Verlauf") + if (prog) listOf("Programmierer") else emptyList()
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                labels.forEachIndexed { i, l ->
                    SegmentedButton(tab == i, { tab = i }, SegmentedButtonDefaults.itemShape(i, labels.size), label = { com.multiapp.ui.FitText(l, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp), group = tabFit) }, icon = {})
                }
            }
            when (tab) {
                0 -> CalcPad(expr) { expr = it }
                1 -> Converter()
                2 -> CalcTools()
                4 -> ProgPad()
                else -> History { expr = Calc.raw(it); tab = 0 }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CalcPad(expr: String, setExpr: (String) -> Unit) {
    var sci by remember { mutableStateOf(false) }
    var deg by remember { mutableStateOf(true) }
    var inv by remember { mutableStateOf(false) }
    // After "=", a digit starts a new calculation while an operator continues with the result.
    var fresh by remember { mutableStateOf(false) }
    // the calculation that led to the result shown big after "=" (small line above it)
    var done by remember { mutableStateOf<String?>(null) }
    // cursor position in expr; null = at the end (no cursor shown)
    var cursor by remember { mutableStateOf<Int?>(null) }
    // "=" pressed on a mistake: the hint turns red until the next key
    var loud by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    // fractions (picked 24A): ½ instead of 0,5 while this is on; the a/b key and a tap on the result switch
    val fracOn = Store.prefs.calcFrac
    var fracShow by remember { mutableStateOf(true) }
    val out = Calc.calc(expr, deg)
    val preview = (out as? Calc.Out.Ok)?.let { Calc.result(it.v) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val cur = cursor?.takeIf { it < expr.length }

    fun commit(before: String, after: String) {
        setExpr(before + after)
        cursor = if (after.isEmpty()) null else before.length
    }

    fun press(k: String) {
        val binary = "+−×÷^"
        val wasFresh = fresh
        fresh = false
        done = null
        loud = false
        com.multiapp.data.Feel.key(ctx)
        val c = (cur ?: expr.length).coerceIn(0, expr.length)
        val before = expr.substring(0, c)
        val after = expr.substring(c)
        val last = before.lastOrNull()
        val afterValue = last != null && (last.isDigit() || last in ")%!πe²¹")
        val continues = k in binary || k in listOf("%", "!", "²", "⁻¹", "ʸ√", "C", "P")
        when (k) {
            "AC" -> { setExpr(""); cursor = null }
            "⌫" -> {
                if (wasFresh) { setExpr(""); cursor = null; return }
                if (before.isEmpty()) return
                val stops = Calc.stops(expr)
                val from = stops.lastOrNull { it < c } ?: 0
                commit(before.substring(0, from), after)
            }
            "=" -> {
                when (out) {
                    is Calc.Out.Ok -> {
                        val s = preview!!
                        if (s != expr) Store.addCalc("${Calc.group(expr)} = ${Calc.group(s)}")
                        done = Calc.group(expr)
                        setExpr(s); cursor = null; fresh = true
                    }
                    else -> if (expr.isNotEmpty()) loud = true
                }
            }
            "( )" -> {
                if (wasFresh) { setExpr("("); cursor = null; return }
                val open = before.count { it == '(' } - before.count { it == ')' }
                commit(before + if (open > 0 && afterValue) ")" else "(", after)
            }
            "±" -> {
                if (wasFresh) { setExpr(if (expr.startsWith("−")) expr.drop(1) else "−$expr"); cursor = null; return }
                // the number left of the cursor (or right at it) gets or loses its minus
                var st = c
                while (st > 0 && (expr[st - 1].isDigit() || expr[st - 1] == ',')) st--
                val prev = expr.getOrNull(st - 1)
                val unaryMinus = prev == '−' && (st - 1 == 0 || expr[st - 2] in "+−×÷^(")
                if (unaryMinus) { setExpr(expr.removeRange(st - 1, st)); cursor = if (after.isEmpty()) null else c - 1 }
                else { setExpr(expr.substring(0, st) + "−" + expr.substring(st)); cursor = if (after.isEmpty()) null else c + 1 }
            }
            "," -> {
                if (wasFresh) { setExpr("0,"); cursor = null; return }
                val left = before.takeLastWhile { it.isDigit() || it == ',' }
                val right = after.takeWhile { it.isDigit() || it == ',' }
                if (',' in left || ',' in right) return
                commit(before + if (left.isEmpty()) "0," else ",", after)
            }
            "MC" -> setPrefs(Store.prefs.copy(calcMem = ""))
            "M+", "M−" -> {
                val v = (out as? Calc.Out.Ok)?.v ?: run { loud = expr.isNotEmpty(); return }
                val m = (Calc.calc(Store.prefs.calcMem) as? Calc.Out.Ok)?.v ?: java.math.BigDecimal.ZERO
                setPrefs(Store.prefs.copy(calcMem = Calc.plain(if (k == "M+") m.add(v) else m.subtract(v))))
                fresh = wasFresh
                if (wasFresh) done = null
                com.multiapp.ui.toast(ctx, "Gespeichert: ${Calc.show(Calc.group(Store.prefs.calcMem))}")
            }
            "MR" -> {
                // like Google Rechner: the memory replaces the number you are typing (5, MR → 3, not 53)
                val mem = Store.prefs.calcMem.ifEmpty { return }
                if (wasFresh) { setExpr(mem); cursor = null; return }
                var st = c
                while (st > 0 && (expr[st - 1].isDigit() || expr[st - 1] == ',')) st--
                var en = c
                while (en < expr.length && (expr[en].isDigit() || expr[en] == ',')) en++
                // a minus that belongs to that number goes too
                if (st < c && st > 0 && expr[st - 1] == '−' && (st - 1 == 0 || expr[st - 2] in "+−×÷^(")) st--
                val left = expr.substring(0, st)
                // after ")" or π a stored number is multiplied, written out so it is visible
                val ins = (if (left.lastOrNull()?.let { it in ")%!πe²¹" } == true) "×" else "") + mem
                setExpr(left + ins + expr.substring(en))
                cursor = if (en >= expr.length) null else (left + ins).length
            }
            else -> {
                val text = k
                if (wasFresh && !continues) { setExpr(text); cursor = null; return }
                when {
                    k in binary -> {
                        // replace an operator just typed; a minus may follow × ÷ ^ and an opening bracket
                        if (last != null && last in binary && !(k == "−" && last in "×÷^")) commit(before.dropLast(1) + k, after)
                        else if ((last == null || last == '(') && k != "−") Unit
                        else commit(before + k, after)
                    }
                    continues -> if (afterValue) commit(before + k, after)
                    else -> commit(before + text, after)
                }
            }
        }
    }

    // Tape at the top, display and keys at the bottom. When the height is short (large text, scientific rows),
    // the tape goes first, then the key rows share what is left, so the bottom row ("0 , ⌫ =") always shows.
    val ratio = if (sci) 1.9f else 1.35f
    val navBottom = WindowInsets.navigationBars.getBottom(LocalDensity.current)
    val cs = MaterialTheme.colorScheme
    // Pieces shared by the upright and the sideways layout (picked 12B: sideways, everything at once, no ⌄ for the scientific keys).
    val tapeUi: @Composable () -> Unit = {
        // paper tape: the last three calculations
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp), horizontalAlignment = Alignment.End) {
            Store.calcHistory.takeLast(3).forEach { h ->
                Text(Calc.show(h), Modifier.clickable { setExpr(Calc.raw(h.substringAfterLast("= "))); cursor = null; done = null; fresh = true }.padding(vertical = 2.dp),
                    color = cs.outline, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    val displayUi: @Composable () -> Unit = {
            Box(Modifier.fillMaxWidth()) {
                val d = done
                if (fresh && d != null) {
                    // after "=": the calculation small on top, the result big underneath
                    Column(Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClick = { menu = true }).padding(horizontal = 24.dp)) {
                        // the whole calculation, scrollable when it is long (no "…")
                        val doneScroll = androidx.compose.foundation.rememberScrollState()
                        LaunchedEffect(d) { doneScroll.scrollTo(doneScroll.maxValue) }
                        Text(Calc.show(d) + " =", Modifier.fillMaxWidth().heightIn(max = 78.dp).verticalScroll(doneScroll), textAlign = TextAlign.End, fontSize = 22.sp,
                            lineHeight = 26.sp, color = cs.onSurfaceVariant)
                        // tapping the result puts the cursor there to go on editing it
                        ExprLines(expr, null, listOf(50, 42, 36, 30), onTap = { i -> cursor = i; fresh = false; done = null }, onLong = { menu = true })
                    }
                } else {
                    ExprLines(expr, cur, listOf(42, 36, 30), Modifier.padding(horizontal = 24.dp),
                        onTap = { i -> cursor = i; if (fresh) { fresh = false; done = null } },
                        onLong = { menu = true })
                }
                Box(Modifier.align(Alignment.TopEnd).padding(end = 24.dp)) {
                    DisplayMenu(menu, { menu = false }, result = preview ?: expr.takeIf { fresh }, expr = expr,
                        onPaste = { t ->
                            val c = (cur ?: expr.length).coerceIn(0, expr.length)
                            if (fresh) { setExpr(t); cursor = null; fresh = false; done = null }
                            else commit(expr.substring(0, c) + t, expr.substring(c))
                        })
                }
            }
            // result line: "= 5.560", or why it can't be worked out (grey while typing, red after "=")
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 24.dp, top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (Store.prefs.calcMem.isNotEmpty()) {
                    Text("M " + Calc.show(Calc.group(Store.prefs.calcMem)), Modifier.clip(rs(6)).background(cs.secondaryContainer).padding(horizontal = 6.dp, vertical = 1.dp),
                        fontSize = 13.sp, color = cs.onSecondaryContainer, maxLines = 1)
                    Spacer(Modifier.padding(end = 8.dp))
                }
                val frac = if (fracOn && out is Calc.Out.Ok) com.multiapp.data.Frac.show(out.v) else null
                val (line, color) = when {
                    fresh && frac != null -> (if (fracShow) "= $frac" else "≈ " + Calc.show(Calc.group(preview ?: expr))) to cs.onSurfaceVariant
                    fresh -> " " to cs.onSurfaceVariant
                    out is Calc.Out.Ok && frac != null && fracShow -> "= $frac" to cs.onSurfaceVariant
                    out is Calc.Out.Ok -> (if (preview != expr) "= " + Calc.show(Calc.group(preview!!)) else " ") to cs.onSurfaceVariant
                    out is Calc.Out.Bad -> out.why to (if (loud) cs.error else cs.onSurfaceVariant)
                    loud -> "Die Rechnung ist noch nicht fertig" to cs.error
                    else -> " " to cs.onSurfaceVariant
                }
                com.multiapp.ui.FitText(line, Modifier.weight(1f).then(if (frac != null) Modifier.clickable { fracShow = !fracShow } else Modifier),
                    style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = if (line.startsWith("= ") || line.startsWith("≈ ") || line == " ") 26.sp else 18.sp, color = color, textAlign = TextAlign.End))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { deg = !deg }) { Text(if (deg) "DEG" else "RAD", fontSize = 15.sp) }
                // move the cursor one piece left / right ("sin(" counts as one)
                IconButton(onClick = {
                    val stops = Calc.stops(expr)
                    val c = cur ?: expr.length
                    stops.lastOrNull { it < c }?.let { cursor = it; if (fresh) { fresh = false; done = null } }
                }, enabled = expr.isNotEmpty() && (cur ?: expr.length) > 0) { Icon(Icons.Rounded.ChevronLeft, "Cursor nach links") }
                IconButton(onClick = {
                    val c = cur ?: return@IconButton
                    cursor = Calc.stops(expr).firstOrNull { it > c }?.takeIf { it < expr.length }
                }, enabled = cur != null) { Icon(Icons.Rounded.ChevronRight, "Cursor nach rechts") }
                // a/b: fraction ↔ decimal (picked 24A)
                if (fracOn) TextButton(onClick = { fracShow = !fracShow }) {
                    Text("a/b", fontSize = 15.sp, color = if (fracShow) cs.primary else cs.onSurfaceVariant)
                }
                Spacer(Modifier.weight(1f))
                // 🔊 the result in German words („eintausenddreihunderteinundzwanzig Komma fünf“)
                if (com.multiapp.data.Voice.calcSpeak) IconButton(onClick = {
                    val r = preview ?: expr.takeIf { fresh }
                    if (r == null) com.multiapp.ui.toast(ctx, "Noch kein Ergebnis")
                    else com.multiapp.data.Speaker.say(ctx, com.multiapp.data.ReadText.number(Calc.group(r).replace('−', '-')))
                }) { Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.VolumeUp, "Ergebnis vorlesen") }
                IconButton(onClick = { sci = !sci }) { Icon(if (sci) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, "Wissenschaftlich") }
            }
    }
    val sciUi: @Composable (Boolean) -> Unit = { fill ->
            run {
                // label shown to key typed; INV swaps the first two rows to their inverses
                val rows = listOf(
                    listOf("INV" to "", (if (inv) "asin" else "sin") to "", (if (inv) "acos" else "cos") to "", (if (inv) "atan" else "tan") to "", (if (inv) "eˣ" else "ln") to ""),
                    listOf((if (inv) "10ˣ" else "log") to "", (if (inv) "x²" else "√") to "", "π" to "", "e" to "", (if (inv) "ʸ√x" else "xʸ") to "", "!" to ""),
                    listOf("±" to "", "1/x" to "", "∛" to "", "|x|" to "", "nCr" to "", "nPr" to ""),
                    listOf("MC" to "", "MR" to "", "M+" to "", "M−" to ""),
                ).map { r -> r.map { it.first } }
                val typed = mapOf("sin" to "sin(", "cos" to "cos(", "tan" to "tan(", "asin" to "asin(", "acos" to "acos(", "atan" to "atan(",
                    "ln" to "ln(", "log" to "log(", "eˣ" to "e^(", "10ˣ" to "10^(", "x²" to "²", "xʸ" to "^", "ʸ√x" to "ʸ√",
                    "1/x" to "⁻¹", "|x|" to "abs(", "nCr" to "C", "nPr" to "P")
                // sideways the rows share the whole height next to the number keys
                Column(Modifier.padding(horizontal = 12.dp).then(if (fill) Modifier.fillMaxHeight() else Modifier)) {
                    rows.forEach { r ->
                        Row(if (fill) Modifier.weight(1f) else Modifier) {
                            r.forEach { k ->
                                TextButton(onClick = { if (k == "INV") inv = !inv else press(typed[k] ?: k) },
                                    modifier = Modifier.weight(1f).then(if (fill) Modifier.fillMaxHeight() else Modifier.height(40.dp)), contentPadding = PaddingValues(0.dp)) {
                                    Text(if (k == "INV" && inv) "INV ✓" else k, fontSize = 17.sp, maxLines = 1,
                                        color = if (k == "MR" && Store.prefs.calcMem.isEmpty()) cs.outline else cs.primary)
                                }
                            }
                        }
                    }
                }
            }
    }
    val keysUi: @Composable () -> Unit = {
        val keys = listOf("AC", "( )", "%", "÷", "7", "8", "9", "×", "4", "5", "6", "−", "1", "2", "3", "+", "0", ",", "⌫", "=")
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(bottom = 12.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            keys.chunked(4).forEach { row ->
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k -> Key(k, Modifier.weight(1f).fillMaxHeight()) { press(k) } }
                }
            }
        }
    }
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    if (conf.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE && conf.screenHeightDp < 600) {
        Row(Modifier.fillMaxSize().navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1.05f).fillMaxHeight().verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.Bottom) {
                tapeUi()
                displayUi()
            }
            Box(Modifier.weight(1f).fillMaxHeight().padding(vertical = 6.dp)) { sciUi(true) }
            Box(Modifier.weight(1f).fillMaxHeight()) { keysUi() }
        }
        return
    }
    Layout(content = {
        tapeUi()
        // scrolls only when the screen is too short for display + scientific rows (landscape, big text)
        Column(Modifier.fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            displayUi()
            if (sci) sciUi(false)
        }
        keysUi()
    }, modifier = Modifier.fillMaxSize()) { ms, c ->
        val w = c.maxWidth
        val loose = Constraints(maxWidth = w)
        val tape = ms[0].measure(loose)
        val gap = 8.dp.toPx()
        val keyW = (w - 24.dp.toPx() - 3 * gap) / 4f
        // Height the keys would have in their usual shape
        val natural = (5 * keyW / ratio + 4 * gap + 12.dp.toPx() + navBottom).toInt()
        // smallest keys (landscape, big text): the display gets the rest and scrolls instead of drawing over the tabs
        val smallest = (5 * 28.dp.toPx() + 4 * gap + 12.dp.toPx() + navBottom).toInt()
        val mid = ms[1].measure(if (c.hasBoundedHeight) Constraints(maxWidth = w, maxHeight = (c.maxHeight - minOf(c.maxHeight, smallest)).coerceAtLeast(0)) else loose)
        val h = if (c.hasBoundedHeight) c.maxHeight else tape.height + mid.height + natural
        val withTape = tape.height + mid.height + natural <= h
        val floor = minOf(h, natural, smallest)
        val padH = if (withTape) natural else (h - mid.height).coerceIn(floor, natural)
        val pad = ms[2].measure(Constraints.fixed(w, padH))
        layout(w, h) {
            if (withTape) tape.place(0, 0)
            mid.place(0, h - padH - mid.height)
            pad.place(0, h - padH)
        }
    }
}

/**
 * The calculation with thousands dots, end-aligned, on up to three lines. Lines break only before
 * + − × ÷ (never inside a number); the font steps down through [sizes] until it fits, after that
 * the newest lines stay in view. Tapping puts the cursor there; [cursor] is a position in [raw].
 */
@Composable
private fun ExprLines(raw: String, cursor: Int?, sizes: List<Int>, modifier: Modifier = Modifier, onTap: (Int) -> Unit, onLong: () -> Unit) {
    val (grouped, map) = remember(raw) { Calc.groupMap(raw) }
    val shown = Calc.show(grouped).ifEmpty { "0" }
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val base = androidx.compose.material3.LocalTextStyle.current
    val color = MaterialTheme.colorScheme.onSurface
    val caret = MaterialTheme.colorScheme.primary
    val blink = androidx.compose.animation.core.rememberInfiniteTransition(label = "caret").animateFloat(1f, 0f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(500, delayMillis = 450, easing = androidx.compose.animation.core.Easing { f -> if (f < .5f) 0f else 1f }),
            androidx.compose.animation.core.RepeatMode.Reverse), label = "caret")
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
        val maxW = constraints.maxWidth
        // pieces that must stay together: each starts with an operator (except the first)
        val parts = remember(shown) {
            val out = mutableListOf<Int>(0)
            shown.forEachIndexed { i, ch -> if (i > 0 && ch in "+−×÷" && shown[i - 1] !in "×÷^(E") out += i }
            out
        }
        val (size, lines) = remember(shown, maxW, sizes) {
            var pick = sizes.last() to listOf(0 to shown.length)
            for (sz in sizes) {
                val st = base.copy(fontSize = sz.sp)
                fun width(a: Int, b: Int) = measurer.measure(shown.substring(a, b), st).size.width
                val ls = mutableListOf<Pair<Int, Int>>()
                var start = 0
                var end = 0
                for (pi in parts.indices) {
                    val pe = parts.getOrNull(pi + 1) ?: shown.length
                    if (end > start && width(start, pe) > maxW) { ls += start to end; start = end }
                    // a single piece wider than the line: break it by characters
                    while (width(start, pe) > maxW && pe - start > 1) {
                        var e = pe - 1
                        while (e > start + 1 && width(start, e) > maxW) e--
                        ls += start to e; start = e
                    }
                    end = pe
                }
                ls += start to shown.length
                pick = sz to ls
                if (ls.size <= 3) break
            }
            pick
        }
        val lh = (size * 1.18f).sp
        val scroll = androidx.compose.foundation.rememberScrollState()
        val dispCur = cursor?.let { map.getOrElse(it) { grouped.length } }
        val lineH = with(LocalDensity.current) { lh.toDp() }
        val linePx = with(LocalDensity.current) { lh.toPx() }.toInt()
        // keep the line with the cursor in view (◀ ▶ and tapping too); without a cursor the newest line
        LaunchedEffect(lines.size, shown, dispCur) {
            val li = dispCur?.let { dc -> lines.indexOfFirst { (a, b) -> dc >= a && dc <= b } }?.takeIf { it >= 0 }
            if (li == null) scroll.scrollTo(scroll.maxValue)
            else {
                val top = li * linePx
                if (top < scroll.value) scroll.scrollTo(top)
                else if (top + linePx > scroll.value + 3 * linePx) scroll.scrollTo(top + linePx - 3 * linePx)
            }
        }
        Column(Modifier.fillMaxWidth().heightIn(max = lineH * 3).verticalScroll(scroll)) {
            lines.forEachIndexed { li, (a, b) ->
                var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
                val here = dispCur != null && dispCur >= a && (dispCur < b || (dispCur == b && li == lines.lastIndex))
                Text(shown.substring(a, b), Modifier.fillMaxWidth()
                    .pointerInput(shown, a) {
                        detectTapGestures(onLongPress = { onLong() }, onTap = { pos ->
                            val off = a + (layout?.getOffsetForPosition(pos) ?: 0)
                            val rawIdx = map.indexOfFirst { it >= off }.let { if (it < 0) raw.length else it }
                            val stops = Calc.stops(raw)
                            onTap(stops.lastOrNull { it <= rawIdx } ?: 0)
                        })
                    }
                    .drawWithContent {
                        drawContent()
                        val l = layout
                        if (here && l != null) {
                            val r = l.getCursorRect((dispCur!! - a).coerceIn(0, b - a))
                            drawRect(caret.copy(alpha = blink.value), androidx.compose.ui.geometry.Offset(r.left - 1.5.dp.toPx(), r.top + 2.dp.toPx()),
                                androidx.compose.ui.geometry.Size(3.dp.toPx(), r.height - 4.dp.toPx()))
                        }
                    },
                    textAlign = TextAlign.End, fontSize = size.sp, lineHeight = lh, color = color, maxLines = 1, softWrap = false,
                    onTextLayout = { layout = it })
            }
        }
    }
}

/** Long-press on the display: copy the result or the calculation, paste a number from elsewhere. */
@Composable
private fun DisplayMenu(open: Boolean, onClose: () -> Unit, result: String?, expr: String, onPaste: (String) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val cb = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    fun copy(t: String) {
        com.multiapp.ui.copyText(ctx, t, "Rechner")
    }
    androidx.compose.material3.DropdownMenu(open, onClose) {
        androidx.compose.material3.DropdownMenuItem(text = { Text("Ergebnis kopieren") }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
            enabled = result != null, onClick = { onClose(); result?.let { copy(Calc.show(Calc.group(it))) } })
        androidx.compose.material3.DropdownMenuItem(text = { Text("Rechnung kopieren") }, leadingIcon = { Icon(Icons.Rounded.Calculate, null) },
            enabled = expr.isNotEmpty(), onClick = { onClose(); copy(Calc.show(Calc.group(expr))) })
        // picked together 2A: the calculation with its result as a new note
        androidx.compose.material3.DropdownMenuItem(text = { Text("In Notiz") }, leadingIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.PostAdd, null) },
            enabled = expr.isNotEmpty() && result != null, onClick = {
                onClose()
                val line = Calc.show(Calc.group(expr)) + " = " + Calc.show(Calc.group(result ?: ""))
                com.multiapp.ui.NavHolder.nav?.jump(com.multiapp.ui.Mod.NOTIZEN, "text:$line")
            })
        androidx.compose.material3.DropdownMenuItem(text = { Text("Einfügen") }, leadingIcon = { Icon(Icons.Rounded.ContentPaste, null) },
            onClick = {
                onClose()
                val t = cb.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()
                val e = t?.let { Calc.fromPaste(it, Store.look.decimalPoint) }
                if (e == null) com.multiapp.ui.toast(ctx, "Keine Zahl in der Zwischenablage") else onPaste(e)
            })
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
        com.multiapp.ui.copyText(ctx, t, "Rechner")
    }
    androidx.compose.material3.DropdownMenu(open, onClose) {
        androidx.compose.material3.DropdownMenuItem(text = { Text("Ergebnis kopieren") }, leadingIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.ContentCopy, null) },
            onClick = { onClose(); copy(Calc.show(h.substringAfterLast("= "))) })
        androidx.compose.material3.DropdownMenuItem(text = { Text("Rechnung kopieren") }, leadingIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.Calculate, null) },
            onClick = { onClose(); copy(Calc.show(h)) })
        androidx.compose.material3.DropdownMenuItem(text = { Text("In Notiz") }, leadingIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.PostAdd, null) },
            onClick = { onClose(); com.multiapp.ui.NavHolder.nav?.jump(com.multiapp.ui.Mod.NOTIZEN, "text:" + com.multiapp.data.Convert.calcNote(h)) })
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
        com.multiapp.ui.EmptyState(androidx.compose.material.icons.Icons.Rounded.History, MaterialTheme.colorScheme.primary, "Noch keine Berechnungen", "Was du ausrechnest, steht hier. Antippen übernimmt es wieder.")
        return
    }
    Column {
        TextButton(onClick = {
            val old = Store.calcHistory.toList(); Store.calcHistory.clear(); Store.save()
            com.multiapp.ui.Undo.show("Verlauf gelöscht") { Store.calcHistory.clear(); Store.calcHistory.addAll(old); Store.save() }
        }, modifier = Modifier.align(Alignment.End).padding(end = 8.dp)) { Text("Verlauf löschen") }
        LazyColumn {
            items(Store.calcHistory.reversed()) { h ->
                var m by remember { mutableStateOf(false) }
                Box(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().combinedClickable(onClick = { onPick(h.substringAfterLast("= ")) }, onLongClick = { m = true })
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.End) {
                        Text(Calc.show(h.substringBeforeLast(" =")), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
                        com.multiapp.ui.FitText("= " + Calc.show(h.substringAfterLast("= ")), Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 22.sp), textAlign = TextAlign.End)
                    }
                    Box(Modifier.align(Alignment.TopEnd)) { CalcLineMenu(h, m) { m = false } }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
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
    // input is kept raw and German (no thousands dots, "," decimal) like the calculator; shown with dots and the chosen decimal sign
    val value = Calc.eval(input.ifEmpty { "0" }) ?: 0.0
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
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val cb = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            itemsIndexed(units) { i, u ->
                val sel = i == fromIdx
                val rawVal = if (sel) input else Calc.format(u.fromBase(base)).let { if (it == "Fehler") "0" else Calc.raw(it) }
                val shown = Calc.show(Calc.group(rawVal))
                var menu by remember { mutableStateOf(false) }
                Surface(
                    shape = rs(14),
                    color = if (sel) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                    modifier = Modifier.fillMaxWidth().clip(rs(14))
                        .combinedClickable(onClick = { if (!sel) { input = rawVal; fromIdx = i } }, onLongClick = { menu = true }),
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(u.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(u.symbol, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        // one line: long values get smaller instead of wrapping and squeezing the unit name
                        Box(Modifier.weight(1.2f)) {
                            com.multiapp.ui.FitText(shown, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = if (sel) 24.sp else 20.sp, fontWeight = if (sel) FontWeight.Medium else FontWeight.Normal), textAlign = TextAlign.End)
                            androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
                                androidx.compose.material3.DropdownMenuItem(text = { Text("Kopieren") }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) }, onClick = {
                                    menu = false
                                    com.multiapp.ui.copyText(ctx, shown, "Umrechner")
                                })
                                androidx.compose.material3.DropdownMenuItem(text = { Text("Einfügen") }, leadingIcon = { Icon(Icons.Rounded.ContentPaste, null) }, onClick = {
                                    menu = false
                                    val t = cb.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()
                                    val v = t?.let { Calc.fromPaste(it, Store.look.decimalPoint) }?.let { Calc.calc(it) as? Calc.Out.Ok }?.v
                                    if (v == null) com.multiapp.ui.toast(ctx, "Keine Zahl in der Zwischenablage")
                                    else { input = Calc.plain(v); fromIdx = i }
                                })
                            }
                        }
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
                                        "⌫" -> input.dropLast(1).let { if (it.isEmpty() || it == "−" || it == "-") "0" else it }
                                        "AC" -> "0"
                                        "±" -> if (input.startsWith("-") || input.startsWith("−")) input.drop(1) else "−$input"
                                        "," -> if (input.contains(',')) input else "$input,"
                                        else -> if (input == "0") (if (k == "00") "0" else k) else input + k
                                    }
                                }, contentAlignment = Alignment.Center) { Text(Calc.show(k), fontSize = 20.sp) }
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
