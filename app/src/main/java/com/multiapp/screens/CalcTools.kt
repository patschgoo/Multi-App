package com.multiapp.screens

import com.multiapp.ui.anz

import com.multiapp.ui.rs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.Calc
import com.multiapp.data.Formula
import com.multiapp.data.Holidays
import com.multiapp.data.Money
import com.multiapp.data.Store
import com.multiapp.ui.DatePick
import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.text.style.TextAlign

/**
 * Standard VAT rates (and reduced rates) per country, as of 2025/2026. Every other country can be picked too and asks
 * for an own rate (bugs 14A/B), which is remembered per country. Brazil is left out on purpose: it has no single
 * national rate (ICMS differs per state, e.g. 17–22 %, plus federal taxes), so it asks for the own rate as well.
 * The US likewise (only state and city sales taxes).
 */
val VAT_RATES: Map<String, List<Double>> = mapOf(
    "DE" to listOf(19.0, 7.0), "AT" to listOf(20.0, 13.0, 10.0), "CH" to listOf(8.1, 2.6, 3.8), "NL" to listOf(21.0, 9.0),
    "BE" to listOf(21.0, 12.0, 6.0), "LU" to listOf(17.0, 14.0, 8.0, 3.0), "FR" to listOf(20.0, 10.0, 5.5, 2.1),
    "IT" to listOf(22.0, 10.0, 5.0, 4.0), "ES" to listOf(21.0, 10.0, 4.0), "PT" to listOf(23.0, 13.0, 6.0),
    "PL" to listOf(23.0, 8.0, 5.0), "CZ" to listOf(21.0, 12.0), "DK" to listOf(25.0), "SE" to listOf(25.0, 12.0, 6.0),
    "NO" to listOf(25.0, 15.0, 12.0), "FI" to listOf(25.5, 14.0, 10.0), "GB" to listOf(20.0, 5.0), "IE" to listOf(23.0, 13.5, 9.0),
    "GR" to listOf(24.0, 13.0, 6.0), "HU" to listOf(27.0, 18.0, 5.0), "HR" to listOf(25.0, 13.0, 5.0), "SK" to listOf(23.0, 19.0, 5.0),
    "SI" to listOf(22.0, 9.5, 5.0), "RO" to listOf(21.0, 11.0), "BG" to listOf(20.0, 9.0), "EE" to listOf(24.0, 13.0, 9.0),
    "LV" to listOf(21.0, 12.0, 5.0), "LT" to listOf(21.0, 9.0, 5.0), "CY" to listOf(19.0, 9.0, 5.0), "MT" to listOf(18.0, 7.0, 5.0),
    "TR" to listOf(20.0, 10.0, 1.0), "AU" to listOf(10.0), "NZ" to listOf(15.0), "JP" to listOf(10.0, 8.0), "CA" to listOf(5.0),
    "IN" to listOf(18.0, 5.0, 40.0), "ZA" to listOf(15.0), "MX" to listOf(16.0), "AE" to listOf(5.0),
)

private fun num(s: String): Double? = Money.parse(s, Store.look.decimalPoint)
/** With the decimal sign chosen in the Rechner. */
private fun money(v: Double) = Calc.show(Money.format(v))
private fun dec(v: Double) = Calc.show(Calc.format(v))
private fun money(v: java.math.BigDecimal) = Calc.show(Money.format(v))

@Composable
fun CalcTools() {
    val tools = listOf("MwSt", "Rabatt", "Rechnung teilen", "Prozent", "Datum", "Alter", "Eigene Formeln")
    var t by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(tools) { i, l -> FilterChip(t == i, { t = i }, label = { Text(l) }) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (t) {
                0 -> VatTool()
                1 -> DiscountTool()
                2 -> SplitTool()
                3 -> PercentTool()
                4 -> DateTool()
                5 -> AgeTool()
                else -> FormulaTool()
            }
        }
    }
}

@Composable
private fun NumField(label: String, v: String, suffix: String = "", modifier: Modifier = Modifier.fillMaxWidth(), set: (String) -> Unit) =
    OutlinedTextField(v, set, modifier, label = { Text(label) }, singleLine = true,
        suffix = if (suffix.isNotEmpty()) ({ Text(suffix) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun ResultCard(rows: List<Pair<String, String>>, big: Int = rows.lastIndex) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = rs(18), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEachIndexed { i, (k, v) ->
                // tap or long-press a value to copy it
                Row(Modifier.fillMaxWidth().clip(rs(8)).combinedClickable(onClick = { copyValue(ctx, v) }, onLongClick = { copyValue(ctx, v) }),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(k, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSecondaryContainer)
                    Box(Modifier.weight(1f)) {
                        com.multiapp.ui.FitText(v, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = if (i == big) 24.sp else 17.sp, fontWeight = if (i == big) FontWeight.Bold else FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSecondaryContainer, textAlign = TextAlign.End)
                    }
                }
            }
        }
    }
}

private fun copyValue(ctx: android.content.Context, v: String) {
    com.multiapp.ui.copyText(ctx, v, "Rechner", msg = "Kopiert: $v")
}

/** Country of the MwSt tool: every country (bugs 14A), with its known rate, the remembered own rate or „Eigener Satz“. */
@Composable
private fun VatCountryButton(cc: String, own: Map<String, Double>, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Land", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = { open = true }) { Text(Holidays.countryName(cc)) }
    }
    if (!open) return
    var q by remember { mutableStateOf("") }
    val all = remember { Holidays.allCountries() }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Land") },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), placeholder = { Text("Land suchen") }, singleLine = true)
                LazyColumn(Modifier.padding(top = 6.dp).heightIn(max = 380.dp)) {
                    val list = all.filter { q.isBlank() || Holidays.countryName(it).contains(q.trim(), true) || it.equals(q.trim(), true) }
                    items(list) { c ->
                        Row(Modifier.fillMaxWidth().clickable { open = false; onPick(c) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(Holidays.countryName(c), Modifier.weight(1f))
                            val hint = VAT_RATES[c]?.first()?.let { dec(it) + " %" }
                                ?: own[c]?.let { dec(it) + " % · gemerkt" } ?: "Eigener Satz"
                            Text(hint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Abbrechen") } },
    )
}

@Composable
private fun VatTool() {
    val p = Store.prefs
    val cc = p.vatCountry
    val known = VAT_RATES[cc].orEmpty()
    val saved = p.vatOwn[cc]
    var amount by remember { mutableStateOf("100") }
    var own by remember(cc) { mutableStateOf("") }
    // no silent 19 % any more (bugs 14A): without a known or remembered rate there is no rate until one is typed
    var rate by remember(cc) { mutableStateOf<Double?>(known.firstOrNull() ?: saved) }
    var gross by remember { mutableStateOf(false) }
    val ownFocus = remember { FocusRequester() }
    VatCountryButton(cc, p.vatOwn) { setPrefs(Store.prefs.copy(vatCountry = it)) }
    if (known.isEmpty() && saved == null) {
        Text("Für dieses Land kennen wir keinen Satz. Gib ihn unten ein, er wird für dieses Land gemerkt.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LaunchedEffect(cc) { runCatching { ownFocus.requestFocus() } }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        known.forEach { r ->
            FilterChip(own.isEmpty() && rate == r, { rate = r; own = "" }, label = { Text(dec(r) + " %") })
        }
        // the own rate remembered for this country (bugs 14B)
        if (saved != null && saved !in known) FilterChip(own.isEmpty() && rate == saved, { rate = saved; own = "" }, label = { Text(dec(saved) + " % · gemerkt") })
        FilterChip(own.isNotEmpty(), { runCatching { ownFocus.requestFocus() } }, label = { Text("Eigener Satz …") })
    }
    NumField("Eigener Satz", own, "%", Modifier.fillMaxWidth().focusRequester(ownFocus)) { own = it }
    // a typed rate is remembered for the country (not for countries with known rates: those have their chips)
    val typed = num(own)?.takeIf { it >= 0 && it < 100 }
    LaunchedEffect(cc, typed) {
        if (typed == null || known.isNotEmpty() || typed == Store.prefs.vatOwn[cc]) return@LaunchedEffect
        kotlinx.coroutines.delay(800)
        setPrefs(Store.prefs.copy(vatOwn = Store.prefs.vatOwn + (cc to typed)))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!gross, { gross = false }, label = { Text("Betrag ist netto") })
        FilterChip(gross, { gross = true }, label = { Text("Betrag ist brutto") })
    }
    NumField("Betrag", amount) { amount = it }
    val ratePct = typed ?: rate ?: return
    val r = ratePct / 100
    val a = num(amount) ?: return
    val v = Money.vat(a, ratePct, gross)
    ResultCard(listOf("Netto" to money(v.net), "MwSt (${dec(r * 100)} %)" to money(v.vat), "Brutto" to money(v.gross)),
        big = if (gross) 0 else 2)
}

@Composable
private fun DiscountTool() {
    var price by remember { mutableStateOf("") }
    var pct by remember { mutableStateOf("20") }
    var extra by remember { mutableStateOf("") }
    NumField("Preis", price) { price = it }
    NumField("Rabatt", pct, "%") { pct = it }
    NumField("Zusätzlicher Rabatt (optional)", extra, "%") { extra = it }
    val p = num(price) ?: return
    val after1 = p * (1 - (num(pct) ?: 0.0) / 100)
    val after = after1 * (1 - (num(extra) ?: 0.0) / 100)
    val newPrice = Money.cents(after)
    ResultCard(listOf("Du sparst" to money(Money.cents(p) - newPrice), "Gesamtrabatt" to dec(Math.round((1 - after / p) * 1000) / 10.0) + " %", "Neuer Preis" to money(newPrice)))
}

@Composable
private fun SplitTool() {
    var total by remember { mutableStateOf("") }
    var people by remember { mutableIntStateOf(2) }
    var tip by remember { mutableStateOf(10.0) }
    var round by remember { mutableStateOf(false) }
    NumField("Rechnungsbetrag", total) { total = it }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Personen", Modifier.weight(1f))
        IconButton(onClick = { if (people > 1) people-- }) { Text("−", fontSize = 22.sp) }
        Text("$people", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        IconButton(onClick = { people++ }) { Icon(Icons.Rounded.Add, "Mehr") }
    }
    Text("Trinkgeld", color = MaterialTheme.colorScheme.onSurfaceVariant)
    val tips = listOf(0.0, 5.0, 10.0, 15.0, 20.0)
    ChoiceRow(tips.map { "${it.toInt()} %" }, tips.indexOf(tip)) { tip = tips[it] }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Pro Person auf ganze Euro aufrunden", Modifier.weight(1f))
        androidx.compose.material3.Switch(round, { round = it })
    }
    val t = num(total) ?: return
    val withTip = Money.cents(t * (1 + tip / 100))
    val tipAmount = withTip - Money.cents(t)
    if (round) {
        val each = kotlin.math.ceil(withTip.toDouble() / people)
        ResultCard(listOf("Trinkgeld" to money(tipAmount), "Gesamt" to money(each * people), "Pro Person" to money(each)))
    } else {
        // shares add up to the total: the missing cents are paid by some people (1 ct more each)
        val sp = Money.split(withTip, people)
        val rows = mutableListOf("Trinkgeld" to money(tipAmount), "Gesamt" to money(withTip))
        if (sp.extraCentPeople > 0) rows += (if (sp.extraCentPeople == 1) "1 Person zahlt" else "${sp.extraCentPeople} Personen zahlen") to
            money(sp.each + java.math.BigDecimal("0.01"))
        rows += "Pro Person" to money(sp.each)
        ResultCard(rows)
    }
}

@Composable
private fun PercentTool() {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var mode by remember { mutableIntStateOf(0) }
    val modes = listOf("x % von y", "x ist wie viel % von y", "Änderung von x auf y")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        modes.forEachIndexed { i, m -> FilterChip(mode == i, { mode = i }, label = { Text(m) }) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumField("x", a, if (mode == 0) "%" else "", Modifier.weight(1f)) { a = it }
        NumField("y", b, "", Modifier.weight(1f)) { b = it }
    }
    val x = num(a) ?: return
    val y = num(b) ?: return
    val res = when (mode) {
        0 -> "Ergebnis" to dec(x / 100 * y)
        1 -> "Anteil" to if (y == 0.0) "–" else dec(Math.round(x / y * 10000) / 100.0) + " %"
        else -> "Änderung" to if (x == 0.0) "–" else (if (y >= x) "+" else "") + dec(Math.round((y - x) / x * 10000) / 100.0) + " %"
    }
    ResultCard(listOf(res))
}

private val dFmt = DateTimeFormatter.ofPattern("EEE, d. MMMM yyyy", Locale.GERMAN)

@Composable
private fun DateButton(label: String, d: LocalDate, onPick: (LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = { open = true }) { Text(d.format(dFmt)) }
    }
    if (open) DatePick(d, { open = false }) { onPick(it); open = false }
}

@Composable
private fun DateTool() {
    val p = Store.prefs
    var mode by remember { mutableIntStateOf(0) }
    var a by remember { mutableStateOf(LocalDate.now()) }
    var b by remember { mutableStateOf(LocalDate.now().plusDays(30)) }
    var n by remember { mutableStateOf("14") }
    var workOnly by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(mode == 0, { mode = 0 }, label = { Text("Tage zwischen") })
        FilterChip(mode == 1, { mode = 1 }, label = { Text("Tage addieren") })
    }
    val cc = p.holCountry.ifEmpty { "DE" }
    Text("Arbeitstage nach Feiertagen in: ${Holidays.countryName(cc)}${if (p.holRegion.isNotEmpty()) " · " + Holidays.regionName(p.holRegion) else ""} (Kalender-Einstellungen)",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (mode == 0) {
        DateButton("Von", a) { a = it }
        DateButton("Bis", b) { b = it }
        val days = ChronoUnit.DAYS.between(a, b)
        val per = Period.between(minOf(a, b), maxOf(a, b))
        ResultCard(listOf(
            "Wochen" to "${kotlin.math.abs(days) / 7} Wochen, ${kotlin.math.abs(days) % 7} Tage",
            "Monate" to "${per.toTotalMonths()} Monate, ${anz(per.days, "Tag")}",
            "Arbeitstage (inkl. beider Tage)" to "${Holidays.workdays(a, b, cc, p.holRegion)}",
            "Tage" to "$days",
        ))
    } else {
        DateButton("Start", a) { a = it }
        NumField("Tage (minus für zurück)", n) { n = it }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Nur Arbeitstage zählen", Modifier.weight(1f))
            androidx.compose.material3.Switch(workOnly, { workOnly = it })
        }
        val k = n.trim().toIntOrNull() ?: return
        if (workOnly && kotlin.math.abs(k) > Holidays.MAX_WORKDAYS)
            Text("Arbeitstage: höchstens ${dec(Holidays.MAX_WORKDAYS.toDouble())} Tage.", color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall)
        val r = remember(a, k, workOnly, cc, p.holRegion) {
            if (workOnly) Holidays.addWorkdays(a, k, cc, p.holRegion) else a.plusDays(k.toLong())
        }
        ResultCard(listOf("Kalenderwoche" to "KW ${r.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR)}", "Ergebnis" to r.format(dFmt)))
    }
}

@Composable
private fun AgeTool() {
    var born by remember { mutableStateOf(LocalDate.now().minusYears(30)) }
    DateButton("Geburtstag", born) { born = it }
    val now = LocalDate.now()
    val per = Period.between(born, now)
    var next = born.withYear(now.year)
    if (next.isBefore(now)) next = next.plusYears(1)
    val until = ChronoUnit.DAYS.between(now, next)
    ResultCard(listOf(
        "Genau" to "${per.years} J., ${per.months} M., ${per.days} T.",
        "Gelebte Tage" to dec(ChronoUnit.DAYS.between(born, now).toDouble()),
        "Nächster Geburtstag" to if (until == 0L) "Heute 🎉" else "in $until Tagen (${next.format(DateTimeFormatter.ofPattern("EEEE", Locale.GERMAN))})",
        "Alter" to "${per.years} Jahre",
    ))
}

/** Words in a formula are its inputs: "Strecke / 100 * Verbrauch * Preis" asks for Strecke, Verbrauch, Preis. */
fun formulaVars(expr: String): List<String> =
    Regex("[A-Za-zÄÖÜäöüß_][A-Za-zÄÖÜäöüß_0-9]*").findAll(expr).map { it.value }
        .filter { it.lowercase() !in FORMULA_WORDS }.distinct().toList()

/** Words a formula may use that are not inputs. */
private val FORMULA_WORDS = setOf("sin", "cos", "tan", "asin", "acos", "atan", "abs", "ln", "log", "sqrt", "pi", "e", "π")

fun formulaEval(expr: String, values: Map<String, Double>): Double? {
    // in a formula "1.19" and "1,19" both mean the decimal number (there are no thousands dots in formulas)
    var s = expr.replace('.', ',')
    formulaVars(expr).sortedByDescending { it.length }.forEach { v ->
        val x = values[v] ?: return null
        s = s.replace(Regex("(?<![A-Za-zÄÖÜäöüß_0-9])${Regex.escape(v)}(?![A-Za-zÄÖÜäöüß_0-9])"), "(" + Calc.format(x).replace(".", "") + ")")
    }
    val w = "(?<![A-Za-zÄÖÜäöüß_0-9])"
    s = s.replace(Regex("${w}(?i:sqrt)"), "√").replace(Regex("${w}(?i:pi)(?![A-Za-zÄÖÜäöüß_0-9])"), "π")
    return Calc.eval(s.replace(" ", ""))
}

@Composable
private fun FormulaTool() {
    val p = Store.prefs
    var edit by remember { mutableStateOf<Pair<Int, Formula>?>(null) }
    val vals = remember { mutableStateMapOf<String, String>() }
    p.formulas.forEachIndexed { i, f ->
        Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(f.name, fontWeight = FontWeight.Bold)
                        Text(f.expr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { edit = i to f }) { Text("Ändern") }
                }
                formulaVars(f.expr).forEach { v -> NumField(v, vals["$i:$v"].orEmpty()) { vals["$i:$v"] = it } }
                val values = formulaVars(f.expr).associateWith { num(vals["$i:${it}"].orEmpty()) ?: Double.NaN }.filterValues { !it.isNaN() }
                val r = formulaEval(f.expr, values)
                HorizontalDivider()
                Text(if (r == null) "Alle Werte eingeben" else "= " + dec(Math.round(r * 100) / 100.0),
                    fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
    OutlinedButton(onClick = { edit = -1 to Formula("", "") }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Rounded.Add, null); Text("Neue Formel")
    }
    Text("Wörter in der Formel werden zu Eingabefeldern, z. B. „Preis * Menge * 1,19“.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    edit?.let { (i, f) ->
        var name by remember(i, f) { mutableStateOf(f.name) }
        var ex by remember(i, f) { mutableStateOf(f.expr) }
        AlertDialog(
            onDismissRequest = { edit = null },
            title = { Text(if (i < 0) "Neue Formel" else "Formel ändern") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(ex, { ex = it }, label = { Text("Formel") }, singleLine = true)
                    val test = formulaEval(ex, formulaVars(ex).associateWith { 1.0 })
                    if (ex.isNotBlank() && test == null) Text("Die Formel ist noch nicht gültig.", color = MaterialTheme.colorScheme.error)
                    if (i >= 0) TextButton(onClick = {
                        setPrefs(p.copy(formulas = p.formulas.filterIndexed { k, _ -> k != i })); edit = null
                    }) { Icon(Icons.Rounded.Delete, null); Text("Löschen") }
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank() && formulaEval(ex, formulaVars(ex).associateWith { 1.0 }) != null, onClick = {
                    val nf = Formula(name.trim(), ex.trim())
                    setPrefs(p.copy(formulas = if (i < 0) p.formulas + nf else p.formulas.mapIndexed { k, o -> if (k == i) nf else o }))
                    edit = null
                }) { Text("Speichern") }
            },
            dismissButton = { TextButton(onClick = { edit = null }) { Text("Abbrechen") } },
        )
    }
}
