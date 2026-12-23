package com.multiapp.screens

import com.multiapp.ui.lazyDrag
import com.multiapp.ui.rowColor
import com.multiapp.ui.anz

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.multiapp.data.ErrorText
import com.multiapp.data.PdfOps
import com.multiapp.data.ToolFiles
import com.multiapp.ui.Nav
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal val PdfRed = Color(0xFFD32F2F)

/** PDF tools: merge, split, pages (order, turn, delete), sign, fill forms. [handover] = a PDF path from Dateien. */
@Composable
fun PdfTools(nav: Nav, handover: String?, onHandled: () -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var mode by remember { mutableStateOf<String?>(null) }
    var given by remember { mutableStateOf<File?>(null) }
    // several PDFs from a selection: „Zusammenfügen“ opens with all of them
    var many by remember { mutableStateOf<List<File>>(emptyList()) }
    var saved by remember { mutableStateOf<List<ToolFiles.Saved>>(emptyList()) }
    LaunchedEffect(handover) {
        handover?.let { p ->
            val l = p.split('\n').map(::File).filter { it.isFile }
            if (l.size > 1) { many = l; mode = "merge" } else l.firstOrNull()?.let { given = it }
            onHandled()
        }
    }
    BackHandler(enabled = mode != null) { mode = null }
    val done: (List<ToolFiles.Saved>) -> Unit = { saved = it; mode = null }
    when (mode) {
        "merge" -> PdfMerge(nav, given, { mode = null; many = emptyList() }, done, many)
        "split" -> PdfSplit(nav, given, { mode = null }, done)
        "pages" -> PdfPages(nav, given, { mode = null }, done)
        "sign" -> PdfSign(nav, given, { mode = null }, done)
        "form" -> PdfForm(nav, given, { mode = null }, done)
        "compress" -> PdfCompress(nav, given, { mode = null }, done)
        "password" -> PdfPassword(nav, given, { mode = null }, done)
        "stamp" -> PdfStamp(nav, given, { mode = null }, done)
        "toimg" -> PdfToImages(nav, given, { mode = null }, done)
        "fromimg" -> PdfFromImages(nav, { mode = null }, done)
        "text" -> PdfText(nav, given, { mode = null }, done)
        else -> Scaffold(topBar = { ToolBar("PDF", nav, onBack) }) { pad ->
            LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (saved.isNotEmpty()) item { SavedCard(saved) { saved = emptyList() } }
                given?.let { g ->
                    item {
                        Surface(shape = rs(16), color = MaterialTheme.colorScheme.surfaceContainer) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.PictureAsPdf, null, tint = PdfRed)
                                Text(g.name, Modifier.weight(1f).padding(start = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                TextButton(onClick = { given = null }) { Text("Andere wählen") }
                            }
                        }
                    }
                }
                // tools in groups, look from Einstellungen › Werkzeuge › Werkzeug-Listen (picked screens 10)
                toolList("PDF", listOf(
                    ToolGroup("Zusammenstellen", Color(0xFFE53935), listOf(
                        ToolItem(Icons.Rounded.Layers, "Zusammenfügen", "Mehrere PDFs zu einer, Reihenfolge wählbar") { mode = "merge" },
                        ToolItem(Icons.Rounded.ContentCut, "Teilen", "Seitenbereiche oder jede Seite als eigene PDF") { mode = "split" },
                        ToolItem(Icons.Rounded.ViewModule, "Seiten ordnen", "Verschieben, drehen, löschen") { mode = "pages" },
                    )),
                    ToolGroup("Bearbeiten", PdfRed, listOf(
                        ToolItem(Icons.Rounded.Draw, "Unterschreiben", "Unterschrift zeichnen und auf die Seite setzen") { mode = "sign" },
                        ToolItem(Icons.Rounded.EditNote, "Formular ausfüllen", "Felder ausfüllen, ankreuzen, fixieren") { mode = "form" },
                        ToolItem(Icons.Rounded.FormatListNumbered, "Seitenzahlen, Wasserzeichen", "Zahlen unten oder oben, Text wie „KOPIE“ quer über jede Seite") { mode = "stamp" },
                        ToolItem(Icons.Rounded.Lock, "Passwort", "Passwort setzen oder entfernen") { mode = "password" },
                        ToolItem(Icons.Rounded.Compress, "Verkleinern", "Kleinere Datei für E-Mail und Uploads") { mode = "compress" },
                    )),
                    ToolGroup("Umwandeln", Color(0xFFB71C1C), listOf(
                        ToolItem(Icons.Rounded.Image, "PDF → Bilder", "Jede Seite als JPG oder PNG") { mode = "toimg" },
                        ToolItem(Icons.Rounded.PictureAsPdf, "Bilder → PDF", "Fotos oder Bilder als eine PDF, eine Seite pro Bild") { mode = "fromimg" },
                        ToolItem(Icons.Rounded.TextSnippet, "Text herausziehen", "Kopieren, teilen, als .txt speichern; Scans per Texterkennung") { mode = "text" },
                    )),
                ))
                item {
                    Text("Ergebnisse landen in Dokumente/Multi-App/PDF, das Original bleibt unverändert.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp))
                }
            }
        }
    }
}

/** Picks one PDF (or uses [given]) and copies it into the cache. */
@Composable
internal fun rememberOnePdf(given: File?, onCancel: () -> Unit): Pair<File?, () -> Unit> {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var file by remember { mutableStateOf(given) }
    var asked by remember { mutableStateOf(false) }
    val pick = rememberFilePicker("PDF wählen", listOf("application/pdf"), multiple = false, onCancel = { if (file == null) onCancel() }) { l ->
        val u: Uri? = l.firstOrNull()
        if (u == null) { if (file == null) onCancel() } else scope.launch {
            file = withContext(Dispatchers.IO) { runCatching { ToolFiles.copyIn(ctx, u, "pdf") }.getOrNull() }
            if (file == null) { toast(ctx, "Datei kann nicht gelesen werden"); onCancel() }
        }
    }
    LaunchedEffect(Unit) { if (file == null && !asked) { asked = true; pick() } }
    return file to { pick() }
}

internal fun outName(f: File, suffix: String) = f.name.substringBeforeLast('.') + "-$suffix.pdf"

internal suspend fun savePdf(ctx: android.content.Context, name: String, write: (java.io.OutputStream) -> Unit) =
    withContext(Dispatchers.IO) { ToolFiles.save(ctx, false, "PDF", name, "application/pdf", write = write) }

@Composable
internal fun FileHeader(f: File?, extra: String = "", onChange: () -> Unit) {
    if (f == null) return
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.PictureAsPdf, null, tint = PdfRed)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            if (extra.isNotEmpty()) Text(extra, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = onChange) { Text("Andere") }
    }
}

// ---------- merge ----------
@Composable
private fun PdfMerge(nav: Nav, given: File?, onBack: () -> Unit, done: (List<ToolFiles.Saved>) -> Unit, many: List<File> = emptyList()) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val files = remember { mutableStateListOf<File>().apply { if (many.isNotEmpty()) addAll(many) else given?.let { add(it) } } }
    var busy by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("Zusammengefügt") }
    val pick = rememberFilePicker("PDFs wählen", listOf("application/pdf")) { l: List<Uri> ->
        if (l.isNotEmpty()) scope.launch {
            busy = true
            val got = withContext(Dispatchers.IO) { l.mapNotNull { runCatching { ToolFiles.copyIn(ctx, it, "pdf") }.getOrNull() } }
            files.addAll(got); busy = false
        }
    }
    LaunchedEffect(Unit) { if (files.isEmpty()) pick() }
    Scaffold(topBar = { ToolBar("Zusammenfügen", nav, onBack) }) { pad ->
        val listState = androidx.compose.foundation.lazy.rememberLazyListState()
        val drag = com.multiapp.ui.rememberLazyDrag(listState, 1, files.size) { a, b -> files.add(b, files.removeAt(a)) }
        LazyColumn(Modifier.padding(pad).fillMaxSize().lazyDrag(drag), state = listState, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Text("Reihenfolge: am Griff rechts ziehen. Die PDFs werden in dieser Reihenfolge aneinandergehängt.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            itemsIndexed(drag.view(files.toList())) { i, f ->
                Surface(shape = rs(14), color = drag.rowColor(i, MaterialTheme.colorScheme.surfaceContainerLowest)) {
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}.", fontWeight = FontWeight.Bold, color = PdfRed)
                        Text(f.name, Modifier.weight(1f).padding(start = 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = { files.remove(f) }) { Icon(Icons.Rounded.Close, "Entfernen") }
                        com.multiapp.ui.LazyHandle(drag, i)
                    }
                }
            }
            item {
                OutlinedButton(onClick = { pick() }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("PDFs hinzufügen")
                }
            }
            item { OutlinedTextField(name, { name = it }, label = { Text("Name der neuen PDF") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item {
                if (busy) BusyRow("Bitte warten …")
                else Button(enabled = files.size >= 2, modifier = Modifier.fillMaxWidth(), onClick = {
                    busy = true
                    scope.launch {
                        val list = files.toList()
                        runCatching { savePdf(ctx, name.ifBlank { "Zusammengefügt" } + ".pdf") { PdfOps.merge(ctx, list, it) } }
                            .onSuccess { done(listOf(it)) }.onFailure { toast(ctx, "Fehler: " + ErrorText.of(it)) }
                        busy = false
                    }
                }) { Text(if (files.size < 2) "Mindestens 2 PDFs wählen" else "${files.size} PDFs zusammenfügen") }
            }
        }
    }
}

// ---------- split ----------
@Composable
private fun PdfSplit(nav: Nav, given: File?, onBack: () -> Unit, done: (List<ToolFiles.Saved>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val (file, change) = rememberOnePdf(given, onBack)
    var count by remember(file) { mutableIntStateOf(0) }
    var each by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(file) {
        val f = file ?: return@LaunchedEffect
        runCatching { withContext(Dispatchers.IO) { PdfOps.pageCount(ctx, f) } }.onSuccess { count = it }.onFailure { toast(ctx, ErrorText.of(it)); onBack() }
    }
    Scaffold(topBar = { ToolBar("PDF teilen", nav, onBack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FileHeader(file, if (count > 0) "${anz(count, "Seite")}" else "", change)
            Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(!each, { each = false }); Text("Seitenbereiche", Modifier.padding(start = 4.dp)) }
            if (!each) {
                OutlinedTextField(text, { text = it; err = null }, label = { Text("Seiten, z. B. 1-3, 5, 8-") }, singleLine = true,
                    isError = err != null, supportingText = { Text(err ?: "Jeder Bereich (durch Komma getrennt) wird eine eigene PDF.") },
                    modifier = Modifier.fillMaxWidth())
            }
            Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(each, { each = true }); Text("Jede Seite als eigene PDF", Modifier.padding(start = 4.dp)) }
            if (busy) BusyRow("Teile werden gespeichert …")
            else Button(enabled = file != null && count > 0, modifier = Modifier.fillMaxWidth(), onClick = {
                val f = file ?: return@Button
                val groups = runCatching { PdfOps.ranges(text, count, each) }.getOrElse { err = it.message; return@Button }
                busy = true
                scope.launch {
                    val out = mutableListOf<ToolFiles.Saved>()
                    runCatching {
                        groups.forEach { g ->
                            val label = if (g.size == 1) "Seite-${g[0] + 1}" else "Seiten-${g.first() + 1}-${g.last() + 1}"
                            out += savePdf(ctx, outName(f, label)) { PdfOps.extract(ctx, f, g, it) }
                        }
                    }.onFailure { toast(ctx, "Fehler: " + ErrorText.of(it)) }
                    busy = false
                    if (out.isNotEmpty()) done(out)
                }
            }) { Text("Teilen") }
        }
    }
}

// ---------- pages ----------
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PdfPages(nav: Nav, given: File?, onBack: () -> Unit, done: (List<ToolFiles.Saved>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val (file, change) = rememberOnePdf(given, onBack)
    var thumbs by remember(file) { mutableStateOf<List<Bitmap>>(emptyList()) }
    val order = remember(file) { mutableStateListOf<Int>() }
    val turn = remember(file) { mutableStateMapOf<Int, Int>() }
    var sel by remember(file) { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    var loading by remember(file) { mutableStateOf(true) }
    LaunchedEffect(file) {
        val f = file ?: return@LaunchedEffect
        loading = true
        runCatching { withContext(Dispatchers.IO) { PdfOps.thumbs(f, 220) } }
            .onSuccess { thumbs = it; order.clear(); order.addAll(it.indices) }
            .onFailure { toast(ctx, "PDF kann nicht angezeigt werden: " + ErrorText.of(it)); onBack() }
        loading = false
    }
    Scaffold(topBar = { ToolBar("Seiten ordnen", nav, onBack) }, bottomBar = {
        Surface(tonalElevation = 3.dp) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)) {
                val s = sel
                if (s != null) Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    val pos = order.indexOf(s)
                    IconButton(enabled = pos > 0, onClick = { order.add(pos - 1, order.removeAt(pos)) }) { Icon(Icons.Rounded.ChevronLeft, "Nach vorne") }
                    IconButton(onClick = { turn[s] = ((turn[s] ?: 0) + 270) % 360 }) { Icon(Icons.Rounded.RotateLeft, "Links drehen") }
                    IconButton(onClick = { turn[s] = ((turn[s] ?: 0) + 90) % 360 }) { Icon(Icons.Rounded.RotateRight, "Rechts drehen") }
                    IconButton(enabled = order.size > 1, onClick = { order.remove(s); sel = null }) { Icon(Icons.Rounded.Delete, "Seite löschen") }
                    IconButton(enabled = pos < order.lastIndex, onClick = { order.add(pos + 1, order.removeAt(pos)) }) { Icon(Icons.Rounded.ChevronRight, "Nach hinten") }
                } else Text("Seite antippen, um sie zu verschieben, zu drehen oder zu löschen.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
                if (busy) BusyRow("Wird gespeichert …")
                else Button(enabled = file != null && order.isNotEmpty(), modifier = Modifier.fillMaxWidth(), onClick = {
                    val f = file ?: return@Button
                    busy = true
                    scope.launch {
                        val o = order.toList(); val t = turn.toMap()
                        runCatching { savePdf(ctx, outName(f, "neu")) { PdfOps.rearrange(ctx, f, o, t, it) } }
                            .onSuccess { done(listOf(it)) }.onFailure { toast(ctx, "Fehler: " + ErrorText.of(it)) }
                        busy = false
                    }
                }) { Text("Als neue PDF speichern (${anz(order.size, "Seite")})") }
            }
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Box(Modifier.padding(horizontal = 12.dp)) { FileHeader(file, "${anz(thumbs.size, "Seite")}", change) }
            if (loading) BusyRow("Seiten werden geladen …")
            LazyVerticalGrid(GridCells.Adaptive(gridCell(104)), contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(order.toList(), key = { _, p -> p }) { i, p ->
                    val bm = thumbs.getOrNull(p) ?: return@itemsIndexed
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clip(rs(10)).border(if (sel == p) 3.dp else 1.dp, if (sel == p) PdfRed else MaterialTheme.colorScheme.outlineVariant, rs(10))
                            .clickableNoRipple { sel = if (sel == p) null else p }.padding(6.dp)) {
                        Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                            Image(bm.asImageBitmap(), "Seite ${p + 1}", Modifier.fillMaxSize().rotate((turn[p] ?: 0).toFloat()), contentScale = ContentScale.Fit)
                        }
                        Text("${i + 1}" + if (i != p) " (war ${p + 1})" else "", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        }
    }
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit) = this.then(Modifier.pointerInput(Unit) {
    detectTapGestures(onTap = { onClick() })
})

// ---------- sign ----------
@Composable
private fun PdfSign(nav: Nav, given: File?, onBack: () -> Unit, done: (List<ToolFiles.Saved>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val (file, change) = rememberOnePdf(given, onBack)
    var count by remember(file) { mutableIntStateOf(0) }
    var page by remember(file) { mutableIntStateOf(0) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    val sigFile = remember { File(ctx.filesDir, "signature.png") }
    var sig by remember { mutableStateOf<Bitmap?>(null) }
    var draw by remember { mutableStateOf(false) }
    var pos by remember { mutableStateOf(Offset(.55f, .8f)) }
    var width by remember { mutableFloatStateOf(.3f) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        sig = withContext(Dispatchers.IO) { if (sigFile.isFile) android.graphics.BitmapFactory.decodeFile(sigFile.path) else null }
        if (sig == null) draw = true
    }
    LaunchedEffect(file) {
        val f = file ?: return@LaunchedEffect
        runCatching { withContext(Dispatchers.IO) { PdfOps.pageCount(ctx, f) } }.onSuccess { count = it; page = it - 1 }.onFailure { toast(ctx, ErrorText.of(it)); onBack() }
    }
    LaunchedEffect(file, page) {
        val f = file ?: return@LaunchedEffect
        preview = withContext(Dispatchers.IO) { PdfOps.render(f, page, 1000) }
    }
    if (draw) SignaturePad(onDismiss = { draw = false; if (sig == null) onBack() }) { bm ->
        draw = false
        sig = bm
        scope.launch(Dispatchers.IO) { runCatching { sigFile.outputStream().use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) } } }
    }
    Scaffold(topBar = { ToolBar("Unterschreiben", nav, onBack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FileHeader(file, if (count > 0) "Seite ${page + 1} von $count" else "", change)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(enabled = page > 0, onClick = { page-- }) { Icon(Icons.Rounded.ChevronLeft, "Vorige Seite") }
                Text("Seite ${page + 1}", Modifier.weight(1f), fontWeight = FontWeight.Medium)
                IconButton(enabled = page < count - 1, onClick = { page++ }) { Icon(Icons.Rounded.ChevronRight, "Nächste Seite") }
                TextButton(onClick = { draw = true }) { Text("Ändern") }
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val pv = preview
                if (pv != null) {
                    val density = LocalDensity.current
                    Box(Modifier.aspectRatio(pv.width.toFloat() / pv.height).onSizeChanged { box = it }.border(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        .pointerInput(Unit) {
                            detectDragGestures { ch, d ->
                                ch.consume()
                                if (box.width > 0) pos = Offset((pos.x + d.x / box.width).coerceIn(0f, 1f - width), (pos.y + d.y / box.height).coerceIn(0f, .98f))
                            }
                        }) {
                        Image(pv.asImageBitmap(), "Seite", Modifier.fillMaxSize())
                        sig?.let { s ->
                            val wPx = box.width * width
                            Image(s.asImageBitmap(), "Unterschrift", Modifier
                                .offset(with(density) { (pos.x * box.width).toDp() }, with(density) { (pos.y * box.height).toDp() })
                                .width(with(density) { wPx.toDp() })
                                .border(1.dp, PdfRed.copy(alpha = .6f)), contentScale = ContentScale.FillWidth)
                        }
                    }
                } else BusyRow("Seite wird geladen …")
            }
            Text("Unterschrift mit dem Finger verschieben. Größe:", style = MaterialTheme.typography.bodySmall)
            Slider(width, { width = it; pos = pos.copy(x = pos.x.coerceAtMost(1f - it)) }, valueRange = .1f..0.8f)
            if (busy) BusyRow("Wird gespeichert …")
            else Button(enabled = file != null && sig != null && count > 0, modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp), onClick = {
                val f = file ?: return@Button; val s = sig ?: return@Button
                busy = true
                scope.launch {
                    val p = page; val x = pos.x; val y = pos.y; val w = width
                    runCatching { savePdf(ctx, outName(f, "unterschrieben")) { PdfOps.sign(ctx, f, p, s, x, y, w, it) } }
                        .onSuccess { done(listOf(it)) }.onFailure { toast(ctx, "Fehler: " + ErrorText.of(it)) }
                    busy = false
                }
            }) { Text("Unterschrift setzen und speichern") }
        }
    }
}

/** Draw a signature with the finger, or take it from a sheet of paper (pick 19A); returns a transparent picture cut to the strokes. */
@Composable
fun SignaturePad(onDismiss: () -> Unit, onDone: (Bitmap) -> Unit) {
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val paper = rememberPaperSignature(onDone)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Unterschrift") },
        text = {
            Column {
                Box(Modifier.fillMaxWidth().height(200.dp).clip(rs(12)).background(Color.White).border(1.dp, MaterialTheme.colorScheme.outline, rs(12))
                    .onSizeChanged { size = it }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { current = listOf(it) },
                            onDragEnd = { if (current.size > 1) strokes.add(current); current = emptyList() },
                            onDragCancel = { current = emptyList() },
                        ) { ch, _ -> ch.consume(); current = current + ch.position }
                    }) {
                    Canvas(Modifier.fillMaxSize()) {
                        (strokes + listOf(current)).forEach { s ->
                            if (s.size > 1) drawPath(Path().apply { moveTo(s[0].x, s[0].y); s.drop(1).forEach { lineTo(it.x, it.y) } }, Color(0xFF0D1B4C),
                                style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                    if (strokes.isEmpty() && current.isEmpty()) Text("Hier mit dem Finger unterschreiben", color = Color.Gray, modifier = Modifier.align(Alignment.Center))
                }
                com.multiapp.ui.ButtonRow(listOf(
                    com.multiapp.ui.Act("Vom Papier", Icons.Rounded.PhotoCamera) { paper(true) },
                    com.multiapp.ui.Act("Aus Foto", Icons.Rounded.PhotoLibrary) { paper(false) }), Modifier.padding(top = 10.dp))
                Text("Vom Papier: auf ein weißes Blatt unterschreiben und fotografieren, das Papier verschwindet.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                Text("Die Unterschrift bleibt nur auf diesem Handy gespeichert.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = strokes.isNotEmpty(), onClick = {
                val all = strokes.flatten()
                val minX = all.minOf { it.x } - 8; val minY = all.minOf { it.y } - 8
                val maxX = all.maxOf { it.x } + 8; val maxY = all.maxOf { it.y } + 8
                val w = (maxX - minX).toInt().coerceAtLeast(10); val h = (maxY - minY).toInt().coerceAtLeast(10)
                val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val c = android.graphics.Canvas(bm)
                val paint = android.graphics.Paint().apply {
                    color = 0xFF0D1B4C.toInt(); strokeWidth = 6f; style = android.graphics.Paint.Style.STROKE
                    strokeCap = android.graphics.Paint.Cap.ROUND; strokeJoin = android.graphics.Paint.Join.ROUND; isAntiAlias = true
                }
                strokes.forEach { s ->
                    val p = android.graphics.Path()
                    p.moveTo(s[0].x - minX, s[0].y - minY)
                    s.drop(1).forEach { p.lineTo(it.x - minX, it.y - minY) }
                    c.drawPath(p, paint)
                }
                onDone(bm)
            }) { Text("Übernehmen") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { strokes.clear() }) { Text("Löschen") }
                TextButton(onClick = onDismiss) { Text("Abbrechen") }
            }
        },
    )
}

/** Photographs (true) or picks (false) a signature on paper, lets the person frame it, and hands it on without the paper. */
@Composable
private fun rememberPaperSignature(onDone: (Bitmap) -> Unit): (Boolean) -> Unit {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var target by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    fun read(open: () -> ByteArray?) = scope.launch {
        val b = withContext(Dispatchers.IO) { runCatching { open()?.let { com.multiapp.data.NotePhotos.decode(it, 1600) } }.getOrNull() }
        if (b == null) toast(ctx, "Das Bild konnte nicht gelesen werden") else photo = b
    }
    val camera = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { ok ->
        val f = target?.let { File(it) }; target = null
        if (f != null) { if (ok) read { f.readBytes().also { f.delete() } } else f.delete() }
    }
    val pick = rememberMediaPicker(Pickers.Kind.IMAGES, 1) { l -> l.firstOrNull()?.let { u -> read { ctx.contentResolver.openInputStream(u)?.use { it.readBytes() } } } }
    photo?.let { b ->
        var frame by remember(b) { mutableStateOf<FloatArray?>(floatArrayOf(.06f, .25f, .94f, .75f)) }
        var busy by remember(b) { mutableStateOf(false) }
        AlertDialog(onDismissRequest = { photo = null }, title = { Text("Unterschrift einrahmen") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CropPreview(b, true, null, frame, 340.dp) { frame = it }
                Text("Nur die Unterschrift soll im Rahmen sein.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } },
            confirmButton = { TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    val f = frame ?: floatArrayOf(0f, 0f, 1f, 1f)
                    val ink = withContext(Dispatchers.Default) { runCatching {
                        val l = (f[0] * b.width).toInt(); val t = (f[1] * b.height).toInt()
                        val w = ((f[2] - f[0]) * b.width).toInt().coerceIn(1, b.width - l); val h = ((f[3] - f[1]) * b.height).toInt().coerceIn(1, b.height - t)
                        val px = IntArray(w * h); b.getPixels(px, 0, w, l, t, w, h)
                        com.multiapp.data.cut.PaperInk.lift(px, w, h)?.let { Bitmap.createBitmap(it.px, it.w, it.h, Bitmap.Config.ARGB_8888) }
                    }.getOrNull() }
                    busy = false
                    if (ink == null) toast(ctx, "Keine Unterschrift gefunden. Ein dunkler Stift auf weißem Papier geht am besten.") else { photo = null; onDone(ink) }
                }
            }) { Text("Übernehmen") } },
            dismissButton = { TextButton(onClick = { photo = null }) { Text("Abbrechen") } })
    }
    return { cam ->
        if (cam) {
            val (f, uri) = com.multiapp.data.NotePhotos.cameraTarget(ctx); target = f.absolutePath
            runCatching { camera.launch(uri) }.onFailure { target = null; toast(ctx, "Keine Kamera-App gefunden") }
        } else pick()
    }
}

// ---------- forms ----------
@Composable
private fun PdfForm(nav: Nav, given: File?, onBack: () -> Unit, done: (List<ToolFiles.Saved>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val (file, change) = rememberOnePdf(given, onBack)
    var fields by remember(file) { mutableStateOf<List<PdfOps.Field>?>(null) }
    val values = remember(file) { mutableStateMapOf<String, String>() }
    var flatten by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(file) {
        val f = file ?: return@LaunchedEffect
        runCatching { withContext(Dispatchers.IO) { PdfOps.fields(ctx, f) } }
            .onSuccess { l -> fields = l; l.forEach { values[it.name] = it.value } }
            .onFailure { toast(ctx, ErrorText.of(it)); onBack() }
    }
    Scaffold(topBar = { ToolBar("Formular ausfüllen", nav, onBack) }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { FileHeader(file, fields?.let { if (it.size == 1) "1 Feld" else "${it.size} Felder" } ?: "", change) }
            val fl = fields
            if (fl == null) item { BusyRow("Felder werden gelesen …") }
            else if (fl.isEmpty()) item {
                Text("Diese PDF hat keine ausfüllbaren Felder. Tipp: Mit „Unterschreiben“ kannst du trotzdem eine Unterschrift setzen.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else items(fl) { f ->
                when (f.kind) {
                    PdfOps.Kind.TEXT -> OutlinedTextField(values[f.name] ?: "", { values[f.name] = it }, label = { Text(f.label, maxLines = 1) },
                        singleLine = !f.multiline, minLines = if (f.multiline) 3 else 1, modifier = Modifier.fillMaxWidth())
                    PdfOps.Kind.CHECK -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(values[f.name] == "true", { values[f.name] = it.toString() })
                        Text(f.label, Modifier.weight(1f))
                    }
                    PdfOps.Kind.RADIO, PdfOps.Kind.CHOICE -> Column {
                        Text(f.label, style = MaterialTheme.typography.labelLarge)
                        var open by remember { mutableStateOf(false) }
                        Box {
                            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                                Text((values[f.name] ?: "").ifEmpty { "Auswählen" }, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Icon(Icons.Rounded.ArrowDropDown, null)
                            }
                            DropdownMenu(open, { open = false }) {
                                f.options.forEach { o -> DropdownMenuItem(text = { Text(o) }, onClick = { values[f.name] = o; open = false }) }
                            }
                        }
                    }
                }
            }
            if (!fl.isNullOrEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Fixieren")
                            Text("Felder werden zu normalem Text und lassen sich nicht mehr ändern", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(flatten, { flatten = it })
                    }
                }
                item {
                    if (busy) BusyRow("Wird gespeichert …")
                    else Button(modifier = Modifier.fillMaxWidth(), onClick = {
                        val f = file ?: return@Button
                        busy = true
                        scope.launch {
                            val v = values.toMap(); val fl2 = flatten
                            var failed = 0
                            runCatching { savePdf(ctx, outName(f, "ausgefüllt")) { failed = PdfOps.fill(ctx, f, v, fl2, it) } }
                                .onSuccess { if (failed > 0) toast(ctx, if (failed == 1) "1 Feld konnte nicht gesetzt werden" else "$failed Felder konnten nicht gesetzt werden"); done(listOf(it)) }
                                .onFailure { toast(ctx, "Fehler: " + ErrorText.of(it)) }
                            busy = false
                        }
                    }) { Text("Ausgefülltes Formular speichern") }
                }
            }
        }
    }
}
