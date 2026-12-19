package com.multiapp.screens.viewers

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.FileOps
import com.multiapp.data.ReadMark
import com.multiapp.data.Reading
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File

/** The phone's own PDF renderer; one page at a time (it is not thread-safe). */
class PdfDoc(file: File) : Closeable {
    private val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val r = try { PdfRenderer(pfd) } catch (e: SecurityException) { pfd.close(); throw IllegalStateException("Die PDF ist mit einem Passwort geschützt. Öffne sie in einer anderen App.") }
        catch (e: Exception) { pfd.close(); throw IllegalStateException("Die PDF ist beschädigt oder kein PDF.") }
    val count = r.pageCount
    val sizes: List<Pair<Int, Int>> = synchronized(this) { (0 until count).map { i -> r.openPage(i).use { it.width to it.height } } }
    @Volatile private var closed = false

    fun render(i: Int, widthPx: Int): Bitmap? = synchronized(this) {
        if (closed) return null
        val (w, h) = sizes[i]
        val s = widthPx.toFloat() / w
        val bmp = Bitmap.createBitmap(widthPx.coerceAtLeast(1), (h * s).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.WHITE)
        r.openPage(i).use { it.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
        bmp
    }

    override fun close() = synchronized(this) { closed = true; runCatching { r.close() }; runCatching { pfd.close() }; Unit }
}

private val INVERT = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)))

/** PDF reader: pages one under another, pinch or double-tap to zoom, search, bookmarks, night mode. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfReader(file: File, o: Open, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val res = loadResult(file) { PdfDoc(file) }
    BackHandler { onClose() }
    val doc = res?.getOrNull()
    DisposableEffect(doc) { onDispose { doc?.close() } }
    if (res == null) { ViewerScaffold(file.name, onBack = onClose) { m -> Loading(m) }; return }
    if (doc == null) { ViewerScaffold(file.name, onBack = onClose) { m -> OpenError(file, errText(res.exceptionOrNull()!!), o, m) }; return }
    if (doc.count == 0) { ViewerScaffold(file.name, onBack = onClose) { m -> OpenError(file, "Die PDF hat keine Seiten.", o, m) }; return }
    KeepScreenOn()

    val saved = remember { Reading.get(file) }
    val list = rememberLazyListState((saved?.pos ?: 0).coerceIn(0, doc.count - 1))
    var zoom by remember { mutableFloatStateOf(1f) }
    var chrome by remember { mutableStateOf(true) }
    var night by remember { mutableStateOf(Reading.prefs.theme == 2) }
    var menu by remember { mutableStateOf(false) }
    var goto by remember { mutableStateOf(false) }
    var marksSheet by remember { mutableStateOf(false) }
    var searchSheet by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val page = list.firstVisibleItemIndex
    LaunchedEffect(list) {
        snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }.collect { (i, off) ->
            val h = list.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 1
            Reading.savePos(file, "pdf", i, (off.toFloat() / h).coerceIn(0f, 1f), doc.count)
        }
    }
    val marks = remember(Reading.version) { Reading.get(file)?.marks ?: emptyList() }
    // made with Multi-App's scanner and the page photos are still kept: it can be changed ("Scan bearbeiten")
    val scanId = remember(file) { runCatching { com.multiapp.data.scan.ScanStore.idFor(ctx, file) }.getOrNull() }
    fun editScan() { scanId?.let { com.multiapp.screens.ScanEdit.id = it; onClose() } }
    Immersive(!chrome)

    Box(Modifier.fillMaxSize().background(if (night) Color(0xFF202020) else Color(0xFF6B6B6B))) {
        BoxWithConstraints(Modifier.fillMaxSize()
            .pointerInput(Unit) {
                // two fingers: zoom (the list itself keeps scrolling with one finger)
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        if (ev.changes.count { it.pressed } >= 2) {
                            val z = ev.calculateZoom()
                            if (z != 1f) { zoom = (zoom * z).coerceIn(1f, 5f); ev.changes.forEach { it.consume() } }
                        }
                    } while (ev.changes.any { it.pressed })
                }
            }) {
            val density = LocalDensity.current
            val wDp = maxWidth * zoom
            // sharper pages after zooming, in steps so pages are not drawn again on every frame
            val renderPx = (with(density) { maxWidth.roundToPx() } * when { zoom < 1.4f -> 1f; zoom < 2.4f -> 2f; else -> 3f }).toInt().coerceAtMost(3200)
            Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState(), enabled = zoom > 1.01f)) {
                LazyColumn(state = list, modifier = Modifier.width(wDp).fillMaxHeight(), contentPadding = PaddingValues(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(doc.count, key = { it }) { i ->
                        val (pw, ph) = doc.sizes[i]
                        val bmp by produceState<Bitmap?>(null, i, renderPx) { value = withContext(Dispatchers.IO) { runCatching { doc.render(i, renderPx) }.getOrNull() } }
                        Box(Modifier.width(wDp).aspectRatio(pw.toFloat() / ph).background(if (night) Color.Black else Color.White)
                            .pointerInput(Unit) {
                                detectTapGestures(onTap = { chrome = !chrome }, onDoubleTap = { zoom = if (zoom > 1.2f) 1f else 2.5f })
                            }) {
                            bmp?.let { Image(it.asImageBitmap(), "Seite ${i + 1}", Modifier.fillMaxSize(), colorFilter = if (night) INVERT else null) }
                        }
                    }
                }
            }
        }

        if (chrome) {
            Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = .96f), shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") }
                    Column(Modifier.weight(1f).clickable { goto = true }) {
                        Text(file.nameWithoutExtension, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Seite ${page + 1} von ${doc.count}" + if (zoom > 1.01f) " · ${(zoom * 100).toInt()} %" else "", fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { searchSheet = true }) { Icon(Icons.Rounded.Search, "Suchen") }
                    IconButton(onClick = {
                        val added = Reading.toggleMark(file, "pdf", ReadMark(page, 0f, "Seite ${page + 1}"))
                        toast(ctx, if (added) "Lesezeichen gesetzt" else "Lesezeichen entfernt")
                    }) { Icon(if (marks.any { it.pos == page }) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, "Lesezeichen") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("Gehe zu Seite …") }, onClick = { menu = false; goto = true })
                            DropdownMenuItem(text = { Text("Lesezeichen (${marks.size})") }, onClick = { menu = false; marksSheet = true })
                            DropdownMenuItem(text = { Text(if (night) "Nachtmodus aus" else "Nachtmodus") }, leadingIcon = { Icon(Icons.Rounded.DarkMode, null) },
                                onClick = { menu = false; night = !night })
                            if (scanId != null) DropdownMenuItem(text = { Text("Scan bearbeiten") }, leadingIcon = { Icon(Icons.Rounded.DocumentScanner, null) },
                                onClick = { menu = false; editScan() })
                            DropdownMenuItem(text = { Text("Teilen") }, onClick = { menu = false; FileOps.share(ctx, listOf(file)) })
                            DropdownMenuItem(text = { Text("Drucken oder in anderer App öffnen") }, onClick = { menu = false; FileOps.open(ctx, file) })
                        }
                    }
                }
            }
            if (scanId != null && chrome) androidx.compose.material3.ExtendedFloatingActionButton(
                onClick = { editScan() }, icon = { Icon(Icons.Rounded.DocumentScanner, null) }, text = { Text("Scan bearbeiten") },
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 16.dp, bottom = if (doc.count > 1) 72.dp else 16.dp),
            )
            if (doc.count > 1) Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = .96f), modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                Row(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    var drag by remember(page) { mutableFloatStateOf(page.toFloat()) }
                    Text("${page + 1}", Modifier.width(40.dp), fontSize = 13.sp)
                    androidx.compose.material3.Slider(drag, { drag = it }, onValueChangeFinished = { scope.launch { list.scrollToItem(drag.toInt()) } },
                        valueRange = 0f..(doc.count - 1).toFloat(), modifier = Modifier.weight(1f))
                    Text("${doc.count}", Modifier.padding(start = 8.dp), fontSize = 13.sp)
                }
            }
        }
    }

    if (goto) {
        var t by remember { mutableStateOf("") }
        fun go() { t.toIntOrNull()?.let { n -> scope.launch { list.scrollToItem((n - 1).coerceIn(0, doc.count - 1)) } }; goto = false }
        AlertDialog(onDismissRequest = { goto = false }, title = { Text("Gehe zu Seite") },
            text = { OutlinedTextField(t, { t = it.filter(Char::isDigit).take(6) }, singleLine = true, placeholder = { Text("1 – ${doc.count}") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { go() })) },
            confirmButton = { TextButton(onClick = { go() }) { Text("Los") } }, dismissButton = { TextButton(onClick = { goto = false }) { Text("Abbrechen") } })
    }
    if (marksSheet) MarksSheet(marks, { "Seite ${it.pos + 1}" }, onPick = { m -> marksSheet = false; scope.launch { list.scrollToItem(m.pos) } },
        onDelete = { Reading.removeMark(file, "pdf", it) }) { marksSheet = false }
    if (searchSheet) PdfSearchSheet(file, onPick = { p -> searchSheet = false; scope.launch { list.scrollToItem(p) } }) { searchSheet = false }
}

/** Full-text search through every page (the text inside the PDF, not in scanned pictures). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfSearchSheet(file: File, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    var run by remember { mutableStateOf("") }
    val hits = remember { mutableStateListOf<Pair<Int, String>>() }
    var done by remember { mutableStateOf(0f) }
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(run) {
        hits.clear(); note = null; done = 0f
        if (run.isBlank()) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            runCatching {
                com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(ctx.applicationContext)
                com.tom_roush.pdfbox.pdmodel.PDDocument.load(file).use { d ->
                    val n = d.numberOfPages
                    var any = false
                    val strip = com.tom_roush.pdfbox.text.PDFTextStripper()
                    for (p in 0 until n) {
                        if (!isActive) break
                        strip.startPage = p + 1; strip.endPage = p + 1
                        val text = strip.getText(d).replace(Regex("\\s+"), " ")
                        if (text.isNotBlank()) any = true
                        var idx = text.indexOf(run, ignoreCase = true)
                        var perPage = 0
                        while (idx >= 0 && perPage < 5) {
                            val s = text.substring(maxOf(0, idx - 40), minOf(text.length, idx + run.length + 60))
                            withContext(Dispatchers.Main) { hits += p to s }
                            perPage++
                            idx = text.indexOf(run, idx + run.length, ignoreCase = true)
                        }
                        done = (p + 1f) / n
                    }
                    if (!any) note = "Diese PDF enthält keinen Text (nur Bilder, z. B. ein Scan)."
                }
            }.onFailure { note = "Suche nicht möglich: ${errText(it)}" }
        }
        done = 1f
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("In der PDF suchen") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { run = q.trim() }),
                trailingIcon = { IconButton(onClick = { run = q.trim() }) { Icon(Icons.Rounded.Search, "Suchen") } })
            if (run.isNotBlank() && done < 1f) LinearProgressIndicator(progress = { done }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            note?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp)) }
            if (run.isNotBlank() && done >= 1f && hits.isEmpty() && note == null) Text("Nichts gefunden.", modifier = Modifier.padding(vertical = 8.dp))
            if (hits.isNotEmpty()) Text("${hits.size} Treffer", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        }
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            items(hits) { (p, s) ->
                Column(Modifier.fillMaxWidth().clickable { onPick(p) }.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text("Seite ${p + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text("… $s …", maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
