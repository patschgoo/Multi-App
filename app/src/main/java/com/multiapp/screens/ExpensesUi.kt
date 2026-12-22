package com.multiapp.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.Expense
import com.multiapp.data.Expenses
import com.multiapp.data.FileOps
import com.multiapp.data.Money
import com.multiapp.data.Receipt
import com.multiapp.data.Tr
import com.multiapp.data.scan.Ocr
import com.multiapp.ui.AddFabMenu
import com.multiapp.ui.AddKind
import com.multiapp.ui.DatePick
import com.multiapp.ui.EmptyState
import com.multiapp.ui.FitText
import com.multiapp.ui.IconTile
import com.multiapp.ui.MenuLine
import com.multiapp.ui.Nav
import com.multiapp.ui.Undo
import com.multiapp.ui.anz
import com.multiapp.ui.deDate
import com.multiapp.ui.relDay
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthName = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.GERMANY)

/** Symbol of a category; own ones get the wallet. */
private fun catIcon(cat: String): ImageVector = when (cat) {
    Receipt.FOOD -> Icons.Rounded.ShoppingCart
    Receipt.HOME, Receipt.FLAT -> Icons.Rounded.Home
    Receipt.CAR -> Icons.Rounded.DirectionsCar
    Receipt.FUN -> Icons.Rounded.SportsEsports
    Receipt.HEALTH -> Icons.Rounded.LocalHospital
    Receipt.OUT -> Icons.Rounded.Restaurant
    Receipt.CLOTHES -> Icons.Rounded.ShoppingBag
    Receipt.TECH -> Icons.Rounded.Devices
    else -> Icons.Rounded.Payments
}

/** Reads a receipt photo: text recognition, rows, total/shop/date. Null when no total was found. Not on the main thread. */
fun readReceipt(ctx: android.content.Context, uri: Uri): Receipt.Info? {
    val b = com.multiapp.data.Gallery.decode(ctx, uri, 2400) ?: return null
    return Receipt.parse(receiptRows(Ocr.read(b)), LocalDate.now())
}

fun receiptRows(p: Ocr.Page): List<String> = Receipt.rows(p.lines.map { Receipt.Piece(it.text, it.box.left, it.box.top, it.box.bottom) })

/** Werkzeuge › Ausgaben (long-run 15A): the month's sum, bars per category, every expense below. */
@Composable
fun ExpensesTool(nav: Nav, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { Expenses.load(ctx) }
    var monthNo by rememberSaveable { mutableStateOf(YearMonth.now().let { it.year * 12 + it.monthValue - 1 }) }
    val month = YearMonth.of(monthNo / 12, monthNo % 12 + 1)
    var cat by rememberSaveable { mutableStateOf<String?>(null) }
    var edit by remember { mutableStateOf<Expense?>(null) }
    var fab by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    // from the scanner: look it over, then save
    LaunchedEffect(Expenses.draft) { Expenses.draft?.let { edit = it; Expenses.draft = null } }

    fun blank() = Expense(0, 0, Expenses.currency(), "", Receipt.OTHER, (if (month == YearMonth.now()) LocalDate.now() else month.atEndOfMonth()).toEpochDay())
    fun take(uri: Uri, tidy: File?) {
        busy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { readReceipt(ctx, uri) }.getOrNull().also { tidy?.delete() } }
            busy = false
            if (r == null) toast(ctx, "Kein Betrag erkannt. Bitte selbst eintragen.")
            edit = r?.let { Expenses.from(it) } ?: blank()
        }
    }
    var cameraFile by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraFile?.let { File(it) }
        cameraFile = null
        if (f != null) { if (ok && f.length() > 0L) take(FileOps.uri(ctx, f), f) else f.delete() }
    }
    val pick = rememberFilePicker("Foto vom Beleg wählen", listOf("image/*"), multiple = false) { l -> l.firstOrNull()?.let { take(it, null) } }

    val all = Expenses.of(month)
    val shown = if (cat == null) all else all.filter { it.cat == cat }
    fun share(l: List<Expense>, name: String) {
        if (l.isEmpty()) { toast(ctx, "Noch keine Ausgaben"); return }
        runCatching {
            val f = File(File(ctx.cacheDir, "picked").apply { mkdirs() }, "$name.csv")
            f.writeText(Expenses.csv(l))
            FileOps.share(ctx, listOf(f))
        }.onFailure { toast(ctx, "Teilen hat nicht geklappt: ${com.multiapp.data.ErrorText.of(it)}") }
    }

    Scaffold(topBar = {
        ToolBar("Ausgaben", nav, onBack) {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                DropdownMenu(menu, { menu = false }) {
                    MenuLine("Monat als Tabelle teilen", Icons.Rounded.Share) { menu = false; share(all, "Ausgaben $month") }
                    MenuLine("Alles als Tabelle teilen", Icons.Rounded.Share) { menu = false; share(Expenses.list.toList(), "Ausgaben") }
                    MenuLine("Hilfe zu Ausgaben", Icons.AutoMirrored.Rounded.HelpOutline) { menu = false; com.multiapp.data.Help.open("ausgaben") }
                }
            }
        }
    }, floatingActionButton = {
        AddFabMenu("Ausgabe", listOf(
            AddKind(Icons.Rounded.Edit, "Selbst eintragen") { edit = blank() },
            AddKind(Icons.Rounded.PhotoLibrary, "Foto vom Beleg wählen") { pick() },
            AddKind(Icons.Rounded.PhotoCamera, "Beleg fotografieren") {
                val (f, uri) = com.multiapp.data.NotePhotos.cameraTarget(ctx)
                cameraFile = f.absolutePath
                runCatching { camera.launch(uri) }.onFailure { cameraFile = null; f.delete(); toast(ctx, "Keine Kamera-App gefunden") }
            }), fab, { fab = it })
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item("m") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { monthNo-- }) { Icon(Icons.Rounded.ChevronLeft, "Voriger Monat") }
                    Text(month.format(monthName), Modifier.weight(1f).clip(rs(10)).clickable { monthNo = YearMonth.now().let { it.year * 12 + it.monthValue - 1 } }.padding(vertical = 8.dp),
                        style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    IconButton(onClick = { monthNo++ }) { Icon(Icons.Rounded.ChevronRight, "Nächster Monat") }
                }
            }
            if (busy) item("busy") { BusyRow("Beleg wird gelesen …") }
            if (all.isNotEmpty()) item("sum") { SumCard(all, YearMonth.from(LocalDate.now()) == month, Expenses.of(month.minusMonths(1)), cat) { cat = if (cat == it) null else it } }
            else item("none") {
                EmptyState(Icons.Rounded.Payments, ToolPart.AUSGABEN.color, "Keine Ausgaben in diesem Monat",
                    "Fotografiere einen Kassenbon: Betrag, Geschäft und Datum liest Multi-App selbst. Oder trag eine Ausgabe von Hand ein.")
            }
            var last: Long? = null
            shown.forEach { e ->
                if (e.day != last) {
                    last = e.day
                    val d = e.date
                    item("d${e.day}") { Text(relDay(d), Modifier.padding(start = 6.dp, top = 10.dp, bottom = 2.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
                }
                item(e.id) { ExpenseRow(e) { edit = e } }
            }
        }
    }
    edit?.let { e0 ->
        ExpenseDialog(e0, onDismiss = { edit = null }, onDelete = if (e0.id == 0L) null else ({
            edit = null
            Expenses.remove(ctx, e0.id)
            Undo.show("Ausgabe gelöscht") { Expenses.put(ctx, e0) }
        })) { e ->
            Expenses.put(ctx, e); edit = null
            val m = YearMonth.from(e.date)
            monthNo = m.year * 12 + m.monthValue - 1
            if (cat != null && cat != e.cat) cat = null
        }
    }
}

@Composable
private fun SumCard(all: List<Expense>, now: Boolean, before: List<Expense>, cat: String?, onCat: (String) -> Unit) {
    // different currencies are never added together
    val by = all.groupBy { it.cur }.mapValues { (_, l) -> l.sumOf { it.cents } }.entries.sortedByDescending { it.value }
    val main = by.first().key
    val cs = MaterialTheme.colorScheme
    Surface(shape = rs(18), color = cs.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            FitText(Expenses.money(by.first().value, main), style = MaterialTheme.typography.displaySmall)
            by.drop(1).forEach { Text("+ " + Expenses.money(it.value, it.key), style = MaterialTheme.typography.titleMedium) }
            val prev = before.filter { it.cur == main }.sumOf { it.cents }
            Text(anz(all.size, "Ausgabe") + (if (prev > 0) " · Vormonat ${Expenses.money(prev, main)}" else "") + if (now) " · bis heute" else "",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            val cats = all.filter { it.cur == main }.groupBy { it.cat }.mapValues { (_, l) -> l.sumOf { it.cents } }.entries.sortedByDescending { it.value }
            val top = cats.maxOf { it.value }.coerceAtLeast(1)
            cats.forEach { (c, v) ->
                val f by animateFloatAsState(v.toFloat() / top, label = "bar")
                Column(Modifier.fillMaxWidth().clip(rs(8)).clickable { onCat(c) }.background(if (cat == c) cs.secondaryContainer else Color.Transparent).padding(horizontal = 6.dp, vertical = 5.dp)) {
                    Row { Text(c, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text(Expenses.money(v, main), style = MaterialTheme.typography.bodyMedium) }
                    Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(8.dp).clip(rs(4)).background(cs.surfaceContainerHighest)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(f.coerceIn(0.01f, 1f)).clip(rs(4)).background(if (cat == null || cat == c) cs.primary else cs.outlineVariant))
                    }
                }
            }
            if (cat != null) TextButton(onClick = { onCat(cat) }) { Text("Alle Kategorien zeigen") }
        }
    }
}

@Composable
private fun ExpenseRow(e: Expense, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = rs(14), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(catIcon(e.cat), ToolPart.AUSGABEN.color, 38.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(e.shop.ifBlank { e.cat }, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(e.cat.takeIf { e.shop.isNotBlank() }, e.note.takeIf { it.isNotBlank() }, "vom Scan gelesen".takeIf { e.read }).joinToString(" · ")
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(Expenses.money(e.cents, e.cur), fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun ExpenseDialog(e0: Expense, onDismiss: () -> Unit, onDelete: (() -> Unit)?, onSave: (Expense) -> Unit) {
    var amount by remember(e0) { mutableStateOf(if (e0.cents == 0L) "" else Tr.num(Money.format(java.math.BigDecimal(e0.cents).movePointLeft(2)))) }
    var cur by remember(e0) { mutableStateOf(e0.cur) }
    var shop by remember(e0) { mutableStateOf(e0.shop) }
    var cat by remember(e0) { mutableStateOf(e0.cat) }
    // until a category is tapped it follows the shop
    var catTouched by remember(e0) { mutableStateOf(e0.id != 0L || e0.read) }
    var day by remember(e0) { mutableStateOf(e0.date) }
    var note by remember(e0) { mutableStateOf(e0.note) }
    var datePick by remember { mutableStateOf(false) }
    var ownCat by remember { mutableStateOf<String?>(null) }
    val cents = Money.parse(amount, Tr.en)?.takeIf { it > 0 && it < 10_000_000 }?.let { Math.round(it * 100) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (e0.id != 0L) "Ausgabe" else if (e0.read) "Vom Beleg gelesen" else "Neue Ausgabe") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (e0.read && e0.id == 0L) Text("Bitte kurz prüfen, ob alles stimmt.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(amount, { amount = it }, Modifier.weight(1f), label = { Text("Betrag") }, singleLine = true, isError = amount.isNotBlank() && cents == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(cur, { cur = it.uppercase().filter(Char::isLetter).take(3) }, Modifier.weight(.6f), label = { Text("Währung") }, singleLine = true, isError = cur.length != 3)
            }
            OutlinedTextField(shop, { shop = it; if (!catTouched) cat = Expenses.catOf(it) ?: Receipt.OTHER }, Modifier.fillMaxWidth(), label = { Text("Wo oder wofür") }, singleLine = true)
            Text("Kategorie", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (Expenses.cats() + cat).distinct().forEach { c -> FilterChip(c == cat, { cat = c; catTouched = true }, { Text(c) }) }
                FilterChip(false, { ownCat = "" }, { Text("+ Eigene") })
            }
            ownCat?.let { t ->
                OutlinedTextField(t, { ownCat = it }, Modifier.fillMaxWidth(), label = { Text("Neue Kategorie") }, singleLine = true,
                    trailingIcon = { TextButton(enabled = t.isNotBlank(), onClick = { cat = t.trim(); catTouched = true; ownCat = null }) { Text("OK") } })
            }
            Surface(onClick = { datePick = true }, shape = rs(12), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CalendarMonth, null); Text(day.deDate(), Modifier.padding(start = 12.dp))
                }
            }
            OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Notiz") })
        }
    }, confirmButton = {
        TextButton(enabled = cents != null && cur.length == 3, onClick = {
            val c = ownCat?.trim()?.takeIf { it.isNotEmpty() } ?: cat
            onSave(e0.copy(cents = cents!!, cur = cur, shop = shop.trim(), cat = c, day = day.toEpochDay(), note = note.trim()))
        }) { Text("Speichern") }
    }, dismissButton = {
        Row {
            if (onDelete != null) TextButton(onClick = onDelete) { Text("Löschen") }
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    })
    if (datePick) DatePick(day, { datePick = false }) { day = it; datePick = false }
}
