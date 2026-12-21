package com.multiapp.screens

import com.multiapp.ui.anz

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.ErrorText
import com.multiapp.data.PdfExtras
import com.multiapp.data.ToolFiles
import com.multiapp.ui.Nav
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** One page of the extra PDF tools: the chosen file on top, settings, progress, the button at the bottom. */
@Composable
private fun ExtraPage(
    title: String, nav: Nav, onBack: () -> Unit, file: File?, change: (() -> Unit)?, busy: Float?, busyText: String,
    button: String, enabled: Boolean, onGo: () -> Unit, content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(topBar = { ToolBar(title, nav, onBack) }, bottomBar = {
        Surface(tonalElevation = 3.dp) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)) {
                if (busy != null) {
                    Text(busyText + if (busy > 0f) " ${(busy * 100).toInt()} %" else " …", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    if (busy > 0f) LinearProgressIndicator(progress = { busy }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(Modifier.fillMaxWidth())
                } else Button(onClick = onGo, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text(button) }
            }
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (change != null) FileHeader(file, "", change)
            content()
        }
    }
}

@Composable
private fun ExHint(t: String) = Text(t, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun ExHead(t: String) = Text(t, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

// ---------- make smaller ----------
@Composable
internal fun PdfCompress(nav: Nav, given: File?, onBack: () -> Unit, done: (List<ToolFiles.Saved>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val (file, change) = rememberOnePdf(given, onBack)
    var level by remember { mutableIntStateOf(1) }
    var pictures by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<Float?>(null) }
    ExtraPage("Verkleinern", nav, onBack, file, change, busy, "Wird verkleinert", "Verkleinern", file != null, onGo = {
        val f = file ?: return@ExtraPage
        busy = 0f
        scope.launch {
            val before = f.length()
            runCatching { savePdf(ctx, outName(f, "klein")) { PdfExtras.compress(ctx, f, level, pictures, it) { p -> busy = p } } }
                .onSuccess { s ->
                    val after = s.file?.length() ?: 0L
                    if (after > 0) toast(ctx, "Vorher " + android.text.format.Formatter.formatShortFileSize(ctx, before) +
                        ", jetzt " + android.text.format.Formatter.formatShortFileSize(ctx, after))
                    done(listOf(s))
                }
                .onFailure { toast(ctx, "Fehler: " + ErrorText.of(it)) }
            busy = null
        }
    }) {
        file?.let { ExHint("Jetzt " + android.text.format.Formatter.formatShortFileSize(ctx, it.length())) }
        ExHead("Stärke")
        ChoiceRow(listOf("Leicht", "Mittel", "Stark"), level) { level = it }
        ExHint(listOf("Bilder bleiben fast so scharf wie vorher.", "Gut für E-Mails und Uploads.", "Am kleinsten; Fotos werden sichtbar unschärfer.")[level])
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Seiten als Bilder")
                ExHint("Am kleinsten bei gescannten PDFs; Text lässt sich danach nicht mehr markieren oder suchen.")
            }
            Switch(pictures, { pictures = it })
        }
        ExHint("Bilder in der PDF werden kleiner gespeichert, Text bleibt Text. Das Original bleibt unverändert.")
    }
}

// ---------- password ----------
@Composable
internal fun PdfPassword(nav: Nav, given: File?, onBack: () -> Unit, done: (List<ToolFiles.Saved>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val (file, change) = rememberOnePdf(given, onBack)
    var prot by remember(file) { mutableStateOf<Boolean?>(null) }
    var locked by remember(file) { mutableStateOf(false) }
    var old by remember(file) { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(file) {
        val f = file ?: return@LaunchedEffect
        withContext(Dispatchers.IO) { runCatching { locked = PdfExtras.locked(ctx, f); prot = PdfExtras.protected(ctx, f) } }
    }
    fun go(newPw: String?) {
        val f = file ?: return
        busy = 0f; err = null
        scope.launch {
            runCatching { savePdf(ctx, outName(f, if (newPw == null) "ohne-passwort" else "geschuetzt")) { PdfExtras.password(ctx, f, old.ifEmpty { null }, newPw, it) } }
                .onSuccess { done(listOf(it)) }
                .onFailure { e -> if (e is PdfExtras.WrongPassword || e is PdfExtras.NeedsPassword) err = e.message else toast(ctx, "Fehler: " + ErrorText.of(e)) }
            busy = null
        }
    }
    val vt = if (show) VisualTransformation.None else PasswordVisualTransformation()
    val ok = pw.length >= 4 && pw == pw2
    ExtraPage("Passwort", nav, onBack, file, change, busy, "Wird gespeichert", "Passwort setzen", file != null && ok && (!locked || old.isNotEmpty()), onGo = { go(pw) }) {
        when (prot) {
            null -> ExHint("Wird geprüft …")
            true -> Surface(shape = rs(14), color = MaterialTheme.colorScheme.secondaryContainer) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lock, null)
                    Text(if (locked) "Diese PDF hat ein Passwort zum Öffnen." else "Diese PDF hat Einschränkungen (z. B. Drucken oder Kopieren gesperrt).",
                        Modifier.padding(start = 10.dp))
                }
            }
            false -> ExHint("Diese PDF hat noch kein Passwort.")
        }
        if (locked) OutlinedTextField(old, { old = it; err = null }, label = { Text("Jetziges Passwort") }, singleLine = true, visualTransformation = vt,
            isError = err != null, supportingText = { err?.let { Text(it) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
        if (prot == true) OutlinedButton(onClick = { go(null) }, enabled = busy == null && (!locked || old.isNotEmpty()), modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.LockOpen, null); Spacer(Modifier.width(6.dp)); Text("Passwort entfernen")
        }
        ExHead(if (prot == true) "Oder neues Passwort" else "Neues Passwort")
        OutlinedTextField(pw, { pw = it }, label = { Text("Passwort (mind. 4 Zeichen)") }, singleLine = true, visualTransformation = vt,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
            trailingIcon = { IconButton(onClick = { show = !show }) { Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Zeigen") } })
        OutlinedTextField(pw2, { pw2 = it }, label = { Text("Noch einmal") }, singleLine = true, visualTransformation = vt,
            isError = pw2.isNotEmpty() && pw2 != pw, supportingText = { if (pw2.isNotEmpty() && pw2 != pw) Text("Stimmt nicht überein") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
        ExHint("Verschlüsselt mit AES-256. Ohne das Passwort lässt sich die PDF nicht mehr öffnen, auch nicht von Multi-App. Gut merken!")
    }
}

// ---------- page numbers and watermark ----------
@Composable
internal fun PdfStamp(nav: Nav, given: File?, onBack: () -> Unit, done: (List<ToolFiles.Saved>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val (file, change) = rememberOnePdf(given, onBack)
    var numbers by remember { mutableStateOf(true) }
    var pos by remember { mutableIntStateOf(0) }
    var style by remember { mutableIntStateOf(0) }
    var skipFirst by remember { mutableStateOf(false) }
    var start by remember { mutableStateOf("1") }
    var mark by remember { mutableStateOf("") }
    var diag by remember { mutableStateOf(true) }
    var alpha by remember { mutableFloatStateOf(.18f) }
    var busy by remember { mutableStateOf<Float?>(null) }
    ExtraPage("Seitenzahlen, Wasserzeichen", nav, onBack, file, change, busy, "Wird gespeichert", "Speichern",
        file != null && (numbers || mark.isNotBlank()), onGo = {
            val f = file ?: return@ExtraPage
            val s = PdfExtras.Stamp(numbers, PdfExtras.NumPos.entries[pos], PdfExtras.NumStyle.entries[style], start.toIntOrNull()?.coerceAtLeast(0) ?: 1,
                skipFirst, mark, alpha, diag)
            busy = 0f
            scope.launch {
                runCatching { savePdf(ctx, outName(f, if (mark.isNotBlank()) "wasserzeichen" else "seitenzahlen")) { PdfExtras.stamp(ctx, f, s, it) { p -> busy = p } } }
                    .onSuccess { done(listOf(it)) }.onFailure { toast(ctx, "Fehler: " + ErrorText.of(it)) }
                busy = null
            }
        }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Seitenzahlen", Modifier.weight(1f), fontWeight = FontWeight.Medium); Switch(numbers, { numbers = it })
        }
        if (numbers) {
            ChoiceRow(PdfExtras.NumPos.entries.map { it.label }, pos) { pos = it }
            ChoiceRow(PdfExtras.NumStyle.entries.map { it.label }, style) { style = it }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(start, { start = it.filter(Char::isDigit).take(4) }, label = { Text("Beginnt bei") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(130.dp))
                Checkbox(skipFirst, { skipFirst = it }); Text("Deckblatt ohne Zahl")
            }
        }
        HorizontalDivider()
        Text("Wasserzeichen", fontWeight = FontWeight.Medium)
        OutlinedTextField(mark, { mark = it.take(40) }, label = { Text("Text, z. B. KOPIE oder ENTWURF") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (mark.isNotBlank()) {
            ChoiceRow(listOf("Schräg", "Waagerecht"), if (diag) 0 else 1) { diag = it == 0 }
            Text("Deckkraft ${(alpha * 100).toInt()} %", style = MaterialTheme.typography.labelLarge)
            Slider(alpha, { alpha = it }, valueRange = .05f..0.6f)
        }
        ExHint("Auf jede Seite, grau und durchscheinend. Das Original bleibt unverändert.")
    }
}

// ---------- PDF → pictures ----------
@Composable
internal fun PdfToImages(nav: Nav, given: File?, onBack: () -> Unit, done: (List<ToolFiles.Saved>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val (file, change) = rememberOnePdf(given, onBack)
    var png by remember { mutableStateOf(false) }
    var dpiI by remember { mutableIntStateOf(1) }
    var busy by remember { mutableStateOf<Float?>(null) }
    ExtraPage("PDF → Bilder", nav, onBack, file, change, busy, "Seiten werden gespeichert", "Als Bilder speichern", file != null, onGo = {
        val f = file ?: return@ExtraPage
        val dpi = listOf(100, 150, 300)[dpiI]
        busy = 0f
        scope.launch {
            val out = mutableListOf<ToolFiles.Saved>()
            val stem = f.name.substringBeforeLast('.')
            runCatching {
                withContext(Dispatchers.IO) {
                    PdfExtras.eachPage(f, dpi) { i, n, bm ->
                        val ext = if (png) "png" else "jpg"
                        out += ToolFiles.save(ctx, true, stem, "$stem-Seite-${i + 1}.$ext", if (png) "image/png" else "image/jpeg") { o ->
                            bm.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 90, o)
                        }
                        busy = (i + 1f) / n
                    }
                }
            }.onFailure { e ->
                toast(ctx, if (e is PdfExtras.NeedsPassword) "Erst das Passwort entfernen (PDF › Passwort)" else "Fehler: " + ErrorText.of(e))
            }
            busy = null
            if (out.isNotEmpty()) done(out)
        }
    }) {
        ExHead("Format"); ChoiceRow(listOf("JPG", "PNG"), if (png) 1 else 0) { png = it == 1 }
        ExHead("Schärfe"); ChoiceRow(listOf("Bildschirm", "Normal", "Druck"), dpiI) { dpiI = it }
        ExHint("Jede Seite wird ein eigenes Bild in Bilder/Multi-App/<Name der PDF>.")
    }
}

// ---------- pictures → PDF ----------
@Composable
internal fun PdfFromImages(nav: Nav, onBack: () -> Unit, done: (List<ToolFiles.Saved>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pics = remember { mutableStateListOf<File>() }
    var paper by remember { mutableIntStateOf(0) }
    var margin by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf("Bilder") }
    var busy by remember { mutableStateOf<Float?>(null) }
    fun add(l: List<Uri>) {
        if (l.isEmpty()) return
        scope.launch {
            busy = 0f
            pics += withContext(Dispatchers.IO) { l.mapNotNull { runCatching { ToolFiles.copyIn(ctx, it, "bild") }.getOrNull() } }
            busy = null
        }
    }
    val pickPhotos = rememberMediaPicker(Pickers.Kind.IMAGES, 100) { add(it) }
    val pickFiles = rememberFilePicker("Bilder wählen", listOf("image/*")) { add(it) }
    LaunchedEffect(Unit) { if (pics.isEmpty()) pickPhotos() }
    Scaffold(topBar = { ToolBar("Bilder → PDF", nav, onBack) }, bottomBar = {
        Surface(tonalElevation = 3.dp) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)) {
                val b = busy
                if (b != null) { Text("Bitte warten …"); Spacer(Modifier.height(6.dp)); LinearProgressIndicator(Modifier.fillMaxWidth()) }
                else Button(enabled = pics.isNotEmpty(), modifier = Modifier.fillMaxWidth(), onClick = {
                    val l = pics.toList()
                    busy = 0f
                    scope.launch {
                        runCatching { savePdf(ctx, name.ifBlank { "Bilder" } + ".pdf") { PdfExtras.fromPictures(ctx, l, PdfExtras.Paper.entries[paper], margin, it) } }
                            .onSuccess { done(listOf(it)) }.onFailure { toast(ctx, "Fehler: " + ErrorText.of(it)) }
                        busy = null
                    }
                }) { Text(if (pics.isEmpty()) "Bilder wählen" else "PDF mit ${anz(pics.size, "Seite")} erstellen") }
            }
        }
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { ExHint("Jedes Bild wird eine Seite, in dieser Reihenfolge.") }
            itemsIndexed(pics.toList()) { i, f ->
                Surface(shape = rs(14), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}.", fontWeight = FontWeight.Bold, color = PdfRed)
                        Text(f.name, Modifier.weight(1f).padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton(enabled = i > 0, onClick = { pics.add(i - 1, pics.removeAt(i)) }) { Icon(Icons.Rounded.ArrowUpward, "Nach oben") }
                        IconButton(enabled = i < pics.lastIndex, onClick = { pics.add(i + 1, pics.removeAt(i)) }) { Icon(Icons.Rounded.ArrowDownward, "Nach unten") }
                        IconButton(onClick = { pics.removeAt(i) }) { Icon(Icons.Rounded.Close, "Entfernen") }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickPhotos() }, modifier = Modifier.weight(1f)) { Icon(Icons.Rounded.AddPhotoAlternate, null); Spacer(Modifier.width(6.dp)); Text("Fotos") }
                    OutlinedButton(onClick = { pickFiles() }, modifier = Modifier.weight(1f)) { Icon(Icons.Rounded.FolderOpen, null); Spacer(Modifier.width(6.dp)); Text("Aus Dateien") }
                }
            }
            item { ExHead("Seitengröße") }
            item { ChoiceRow(PdfExtras.Paper.entries.map { it.label }, paper) { paper = it } }
            if (paper != 2) item {
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Kleiner Rand", Modifier.weight(1f)); Switch(margin, { margin = it }) }
            }
            item { OutlinedTextField(name, { name = it }, label = { Text("Name der PDF") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
        }
    }
}

// ---------- text ----------
@Composable
internal fun PdfText(nav: Nav, given: File?, onBack: () -> Unit, done: (List<ToolFiles.Saved>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    val (file, change) = rememberOnePdf(given, onBack)
    var text by remember(file) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<Float?>(null) }
    var busyText by remember { mutableStateOf("Text wird gelesen") }
    LaunchedEffect(file) {
        val f = file ?: return@LaunchedEffect
        busy = 0f; busyText = "Text wird gelesen"
        runCatching { withContext(Dispatchers.IO) { PdfExtras.text(ctx, f) } }
            .onSuccess { text = it }.onFailure { toast(ctx, ErrorText.of(it)); text = "" }
        busy = null
    }
    fun ocr() {
        val f = file ?: return
        busy = 0f; busyText = "Text wird erkannt"
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { PdfExtras.ocr(f) { busy = it } } }
                .onSuccess { text = it; if (it.isBlank()) toast(ctx, "Kein Text gefunden") }
                .onFailure { toast(ctx, "Fehler: " + ErrorText.of(it)) }
            busy = null
        }
    }
    val t = text
    ExtraPage("Text herausziehen", nav, onBack, file, change, busy, busyText, "Als Textdatei speichern", !t.isNullOrBlank(), onGo = {
        val f = file ?: return@ExtraPage
        val s = t ?: return@ExtraPage
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { ToolFiles.save(ctx, false, "Text", f.name.substringBeforeLast('.') + ".txt", "text/plain") { it.write(s.toByteArray()) } } }
                .onSuccess { done(listOf(it)) }.onFailure { toast(ctx, "Fehler: " + ErrorText.of(it)) }
        }
    }) {
        if (t != null && t.isBlank() && busy == null) {
            ExHint("Diese PDF hat keine Textebene (z. B. ein Scan oder Foto).")
            Button(onClick = { ocr() }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.DocumentScanner, null); Spacer(Modifier.width(6.dp)); Text("Text erkennen (auf dem Handy)") }
        }
        if (!t.isNullOrBlank()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { com.multiapp.ui.copyText(ctx, t) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Kopieren")
                }
                FilledTonalButton(onClick = {
                    runCatching {
                        ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(android.content.Intent.EXTRA_TEXT, t), "Teilen").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }, modifier = Modifier.weight(1f)) { Icon(Icons.Rounded.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Teilen") }
            }
            ExHint("${t.split(Regex("\\s+")).count { it.isNotBlank() }} Wörter · ${t.length} Zeichen")
            Surface(shape = rs(14), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                SelectionContainer { Text(t.take(200_000), Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.bodyMedium) }
            }
            TextButton(onClick = { ocr() }) { Text("Stattdessen Text erkennen (bei Scans genauer)") }
        }
    }
}
