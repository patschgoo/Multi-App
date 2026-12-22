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
import androidx.compose.foundation.gestures.calculatePan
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
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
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

/** The PDF needs a password before it can be shown. */
class PdfLocked : IllegalStateException("Die PDF ist mit einem Passwort geschützt.")

/** The phone's own PDF renderer; one page at a time (it is not thread-safe). */
class PdfDoc(file: File) : Closeable {
    private val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val r = try { PdfRenderer(pfd) } catch (e: SecurityException) { pfd.close(); throw PdfLocked() }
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

/**
 * PDFs with a password (reader 5A): opened with PDFBox and the password, saved without protection as a copy in the
 * app's cache that only this reader uses, deleted again when it closes (and any left over, e.g. after a crash, the
 * next time). The password itself is never stored.
 */
object PdfUnlock {
    private val inUse = java.util.Collections.synchronizedSet(HashSet<String>())

    private fun dir(ctx: android.content.Context) = File(ctx.cacheDir, "pdf-unlocked").apply { mkdirs() }

    /** The open copy, or null when the password is wrong. Blocking. */
    fun open(ctx: android.content.Context, file: File, password: String): File? {
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(ctx.applicationContext)
        val d = dir(ctx)
        d.listFiles()?.forEach { if (it.absolutePath !in inUse) it.delete() }
        return try {
            com.tom_roush.pdfbox.pdmodel.PDDocument.load(file, password).use { doc ->
                doc.setAllSecurityToBeRemoved(true)
                val out = File(d, "${System.nanoTime()}.pdf")
                inUse += out.absolutePath
                try { doc.save(out) } catch (e: Throwable) { release(out); throw e }
                out
            }
        } catch (e: com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException) { null }
    }

    fun release(f: File) { inUse -= f.absolutePath; f.delete() }
}

/** One entry of the PDF's own table of contents ([page] -1: it points nowhere this reader can go). */
private data class PdfOutline(val title: String, val page: Int, val depth: Int)

/** The PDF's table of contents (outline / bookmarks of the file), nested. Blocking. */
private fun pdfOutline(ctx: android.content.Context, f: File): List<PdfOutline> {
    com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(ctx.applicationContext)
    return com.tom_roush.pdfbox.pdmodel.PDDocument.load(f).use { d ->
        val out = ArrayList<PdfOutline>()
        fun walk(node: com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode, depth: Int) {
            var next = node.firstChild
            var n = 0
            while (next != null && out.size < 5000 && n++ < 2000 && depth < 16) {
                val item = next
                val page = runCatching { item.findDestinationPage(d)?.let { p -> d.pages.indexOf(p) } }.getOrNull() ?: -1
                out += PdfOutline(item.title?.replace(Regex("\\s+"), " ")?.trim().orEmpty().ifBlank { "…" }, page, depth)
                walk(item, depth + 1)
                next = item.nextSibling
            }
        }
        d.documentCatalog.documentOutline?.let { walk(it, 0) }
        out
    }
}

/** The text of one page (0-based). Blocking. */
private fun pdfPageText(ctx: android.content.Context, f: File, page: Int): String {
    com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(ctx.applicationContext)
    return com.tom_roush.pdfbox.pdmodel.PDDocument.load(f).use { d ->
        val strip = com.tom_roush.pdfbox.text.PDFTextStripper()
        strip.startPage = page + 1; strip.endPage = page + 1
        strip.getText(d)
    }
}

/** PDF reader: pages one under another, pinch or double-tap to zoom, search, bookmarks, night mode, password, contents. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfReader(file: File, o: Open, onClose: (changed: Boolean) -> Unit) {
    // written into (picked 10A): the reader goes on with the saved file, opened anew
    var shown by remember(file) { mutableStateOf(file) }
    var round by remember(file) { mutableStateOf(0) }
    androidx.compose.runtime.key(shown, round) {
        PdfReaderPage(shown, o, onSaved = { shown = it; round++ }) { onClose(round > 0) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfReaderPage(file: File, o: Open, onSaved: (File) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    // with a password: the open copy in the cache (deleted when the reader closes)
    var unlocked by remember(file) { mutableStateOf<File?>(null) }
    DisposableEffect(unlocked) { val u = unlocked; onDispose { u?.let { PdfUnlock.release(it) } } }
    val src = unlocked ?: file
    val res = loadResult(src) { PdfDoc(src) }
    BackHandler { onClose() }
    val doc = res?.getOrNull()
    DisposableEffect(doc) { onDispose { doc?.close() } }
    if (res == null) { ViewerScaffold(file.name, onBack = onClose) { m -> Loading(m) }; return }
    if (res.exceptionOrNull() is PdfLocked) { ViewerScaffold(file.name, onBack = onClose) { m -> PdfPassword(file, m, onOpen = { unlocked = it }, onCancel = onClose) }; return }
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
    var outlineSheet by remember { mutableStateOf(false) }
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
    /** „Text dieser Seite kopieren“ (the text inside the PDF; scans have none) */
    fun copyPage() {
        val p = page
        scope.launch {
            val t = withContext(Dispatchers.IO) { runCatching { pdfPageText(ctx, src, p) } }
            t.onSuccess { text ->
                val clean = text.trim()
                if (clean.isEmpty()) toast(ctx, "Auf Seite ${p + 1} ist kein Text (z. B. nur ein Bild oder Scan).")
                else com.multiapp.ui.copyText(ctx, clean, "PDF Seite ${p + 1}", msg = "Text von Seite ${p + 1} kopiert")
            }.onFailure { toast(ctx, "Kopieren nicht möglich: ${errText(it)}") }
        }
    }
    // ---- writing into the PDF
    var pen by remember { mutableStateOf<PdfPen?>(null) }
    /** the pages without the marks they already have (those are drawn on top while writing) */
    var clean by remember { mutableStateOf<Pair<PdfDoc, File>?>(null) }
    var preparing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var askLeave by remember { mutableStateOf(false) }
    val inSafe = remember(file) { file.absolutePath.startsWith(com.multiapp.data.Safe.openDir(ctx).absolutePath + "/") }
    fun dropPen() {
        val p = pen; val c = clean
        pen = null; clean = null; askLeave = false
        c?.first?.close(); c?.second?.delete()
        if (p != null) scope.launch(Dispatchers.IO) { runCatching { p.pdf.close() } }
    }
    DisposableEffect(Unit) { onDispose { clean?.let { it.first.close(); it.second.delete() }; pen?.let { runCatching { it.pdf.close() } } } }
    fun startPen(tool: PdfPen.Tool = PdfPen.Tool.MARK) {
        if (pen != null || preparing) return
        preparing = true
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val m = com.multiapp.data.PdfMarkFile(ctx, src)
                    try {
                        val c = if (m.marks.isEmpty()) null else File.createTempFile("pdf-pen", ".pdf", ctx.cacheDir).let { f -> m.saveClean(f); PdfDoc(f) to f }
                        PdfPen(m, m.marks) to c
                    } catch (e: Throwable) { m.close(); throw e }
                }
            }
            preparing = false
            r.onSuccess { (p, c) -> clean = c; night = false; pen = p.also { it.tool = tool } }
                .onFailure { toast(ctx, "In diese PDF lässt sich nicht schreiben: ${if (it is OutOfMemoryError) "sie ist zu groß" else errText(it)}") }
        }
    }
    fun savePen() {
        val p = pen ?: return
        if (!p.changed) { dropPen(); return }
        saving = true; askLeave = false
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { com.multiapp.data.PdfMarkFile.store(ctx, p.pdf, p.marks.toMap(), p.pdf.marks.isNotEmpty() && unlocked == null, file) } }
            saving = false
            r.onSuccess { to ->
                // the copy goes on where the original was being read
                if (to != file) Reading.savePos(to, "pdf", list.firstVisibleItemIndex, 0f, doc.count)
                toast(ctx, if (to != file) "Gespeichert als „${to.name}“${if (unlocked != null) ", ohne Passwort" else ""}. Das Original bleibt, wie es war." else "Gespeichert")
                dropPen()
                onSaved(to)
            }.onFailure { toast(ctx, "Speichern nicht möglich: ${if (it is OutOfMemoryError) "die PDF ist zu groß" else errText(it)}") }
        }
    }
    fun leavePen() { if (saving) return; if (pen?.changed == true) askLeave = true else dropPen() }
    BackHandler(pen != null) { leavePen() }
    val sideways = rememberScrollState()
    Immersive(!chrome && pen == null)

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
                            if (z != 1f) zoom = (zoom * z).coerceIn(1f, 5f)
                            // one finger writes, so two also scroll
                            if (pen != null) ev.calculatePan().let { list.dispatchRawDelta(-it.y); sideways.dispatchRawDelta(-it.x) }
                            if (z != 1f || pen != null) ev.changes.forEach { it.consume() }
                        }
                    } while (ev.changes.any { it.pressed })
                }
            }) {
            val density = LocalDensity.current
            val wDp = maxWidth * zoom
            // sharper pages after zooming, in steps so pages are not drawn again on every frame
            val renderPx = (with(density) { maxWidth.roundToPx() } * when { zoom < 1.4f -> 1f; zoom < 2.4f -> 2f; else -> 3f }).toInt().coerceAtMost(3200)
            Box(Modifier.fillMaxSize().horizontalScroll(sideways, enabled = zoom > 1.01f && pen == null)) {
                LazyColumn(state = list, modifier = Modifier.width(wDp).fillMaxHeight(), userScrollEnabled = pen == null,
                    // while writing, the bars stay: the first and last page can be pulled out from under them
                    contentPadding = if (pen == null) PaddingValues(vertical = 6.dp) else PaddingValues(top = 96.dp, bottom = 170.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(doc.count, key = { it }) { i ->
                        val (pw, ph) = doc.sizes[i]
                        val bmp by produceState<Bitmap?>(null, i, renderPx, clean) { val from = clean?.first ?: doc; value = withContext(Dispatchers.IO) { runCatching { from.render(i, renderPx) }.getOrNull() } }
                        Box(Modifier.width(wDp).aspectRatio(pw.toFloat() / ph).background(if (night) Color.Black else Color.White)
                            .pointerInput(Unit) {
                                detectTapGestures(onTap = { chrome = !chrome }, onDoubleTap = { zoom = if (zoom > 1.2f) 1f else 2.5f })
                            }) {
                            bmp?.let { Image(it.asImageBitmap(), "Seite ${i + 1}", Modifier.fillMaxSize(), colorFilter = if (night) INVERT else null) }
                            pen?.let { PdfPenPage(it, i, pw.toFloat()) }
                        }
                    }
                }
            }
        }

        if (preparing) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.Center).padding(horizontal = 60.dp))
        val p = pen
        if (p != null) {
            PdfPenTop(p, saving, onCancel = { leavePen() }, onDone = { savePen() })
            if (!saving) PdfPenBar(p, Modifier.align(Alignment.BottomCenter))
            else Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitEachGesture { awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } } })
        } else if (chrome) {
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
                            if (!inSafe) com.multiapp.ui.MenuLine("In die PDF schreiben", Icons.Rounded.Draw) { menu = false; startPen() }
                            com.multiapp.ui.MenuLine("Gehe zu Seite …", Icons.Rounded.Pin) { menu = false; goto = true }
                            com.multiapp.ui.MenuLine("Inhalt", Icons.AutoMirrored.Rounded.List) { menu = false; outlineSheet = true }
                            com.multiapp.ui.MenuLine("Text dieser Seite kopieren", Icons.Rounded.ContentCopy) { menu = false; copyPage() }
                            com.multiapp.ui.MenuLine("Lesezeichen (${marks.size})", Icons.Rounded.Bookmark) { menu = false; marksSheet = true }
                            com.multiapp.ui.MenuLine(if (night) "Nachtmodus aus" else "Nachtmodus", Icons.Rounded.DarkMode) { menu = false; night = !night }
                            if (scanId != null) com.multiapp.ui.MenuLine("Scan bearbeiten", Icons.Rounded.DocumentScanner) { menu = false; editScan() }
                            com.multiapp.ui.MenuLine("Teilen", Icons.Rounded.Share) { menu = false; FileOps.share(ctx, listOf(file)) }
                            com.multiapp.ui.MenuLine("Drucken oder andere App", Icons.Rounded.Print) { menu = false; FileOps.open(ctx, file) }
                        }
                    }
                }
            }
            if (scanId != null && chrome) androidx.compose.material3.ExtendedFloatingActionButton(
                onClick = { editScan() }, icon = { Icon(Icons.Rounded.DocumentScanner, null) }, text = { Text("Scan bearbeiten") },
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 16.dp, bottom = if (doc.count > 1) 128.dp else 72.dp),
            )
            Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = .96f), modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                Column(Modifier.navigationBarsPadding()) {
                    // „Inhalt“ · „Text kopieren“ · „Suchen“ (picked 5A)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!inSafe) AssistChip(onClick = { startPen() }, label = { Text("Schreiben") }, leadingIcon = { Icon(Icons.Rounded.Draw, null) })
                        AssistChip(onClick = { outlineSheet = true }, label = { Text("Inhalt") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.List, null) })
                        AssistChip(onClick = { copyPage() }, label = { Text("Text kopieren") }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) })
                        AssistChip(onClick = { searchSheet = true }, label = { Text("Suchen") }, leadingIcon = { Icon(Icons.Rounded.Search, null) })
                    }
                    if (doc.count > 1) Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        var drag by remember(page) { mutableFloatStateOf(page.toFloat()) }
                        Text("${page + 1}", Modifier.width(40.dp), fontSize = 13.sp)
                        androidx.compose.material3.Slider(drag, { drag = it }, onValueChangeFinished = { scope.launch { list.scrollToItem(drag.toInt()) } },
                            valueRange = 0f..(doc.count - 1).toFloat(), modifier = Modifier.weight(1f))
                        Text("${doc.count}", Modifier.padding(start = 8.dp), fontSize = 13.sp)
                    }
                }
            }
        }
    }

    pen?.let { PdfNoteDialog(it) }
    if (askLeave) AlertDialog(onDismissRequest = { askLeave = false }, title = { Text("Geschriebenes speichern?") },
        confirmButton = { com.multiapp.ui.DialogButtons(com.multiapp.ui.Act("Speichern") { savePen() }, com.multiapp.ui.Act("Verwerfen") { dropPen() }, com.multiapp.ui.Act("Abbrechen") { askLeave = false }) })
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
    if (outlineSheet) PdfOutlineSheet(src, page, onPick = { p -> outlineSheet = false; scope.launch { list.scrollToItem(p.coerceIn(0, doc.count - 1)) } }) { outlineSheet = false }
    if (searchSheet) PdfSearchSheet(src, onPick = { p -> searchSheet = false; scope.launch { list.scrollToItem(p) } }) { searchSheet = false }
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
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            // the app's one search field (picked 7A); the search runs on „Suchen“ on the keyboard
            com.multiapp.ui.SearchBox(q, { q = it }, "In der PDF suchen", onSearch = { run = q.trim() },
                outer = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp))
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

/** Asks for the password of a protected PDF (picked 5A); wrong ones are said in red. The password is not stored. */
@Composable
private fun PdfPassword(file: File, modifier: Modifier, onOpen: (File) -> Unit, onCancel: () -> Unit) {
    val ctx = LocalContext.current
    var pw by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(true) }
    var fail by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun tryOpen(p: String, silent: Boolean) {
        busy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { PdfUnlock.open(ctx, file, p) } }
            busy = false
            r.onSuccess { f -> if (f != null) onOpen(f) else if (!silent) wrong = true }
                .onFailure { fail = "Die PDF lässt sich nicht entschlüsseln: ${errText(it)}" }
        }
    }
    // some files only have an empty password for opening
    LaunchedEffect(file) { tryOpen("", silent = true) }
    Box(modifier) {
        val f = fail
        if (f != null) OpenError(file, f, null)
        else if (busy && pw.isEmpty()) Loading()
        else AlertDialog(onDismissRequest = onCancel,
            title = { Text("Passwort") },
            text = {
                OutlinedTextField(pw, { pw = it; wrong = false }, label = { Text("Passwort der PDF") }, singleLine = true, isError = wrong,
                    visualTransformation = PasswordVisualTransformation(), enabled = !busy,
                    supportingText = { Text(if (wrong) "Falsches Passwort" else "Wird nicht gespeichert.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { if (pw.isNotEmpty() && !busy) tryOpen(pw, silent = false) }))
            },
            confirmButton = { TextButton(enabled = pw.isNotEmpty() && !busy, onClick = { tryOpen(pw, silent = false) }) { Text(if (busy) "Wird geöffnet …" else "Öffnen") } },
            dismissButton = { TextButton(onClick = onCancel) { Text("Abbrechen") } })
    }
}

/** „Inhalt“: the PDF's own table of contents, nested; a tap goes to the page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfOutlineSheet(file: File, current: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val items by produceState<Result<List<PdfOutline>>?>(null, file) { value = withContext(Dispatchers.IO) { runCatching { pdfOutline(ctx, file) } } }
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss) {
        Text("Inhalt", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp))
        val r = items
        when {
            r == null -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp))
            r.isFailure -> Text("Inhalt nicht lesbar: ${errText(r.exceptionOrNull()!!)}", color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp))
            r.getOrNull().isNullOrEmpty() -> Text("Diese PDF hat kein Inhaltsverzeichnis.", color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp))
            else -> {
                val list = r.getOrNull()!!
                // the entry for the page being read (the last one that starts on or before it)
                val here = list.indexOfLast { it.page in 0..current }
                LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                    items(list.size) { i ->
                        val e = list[i]
                        Row(Modifier.fillMaxWidth().clickable(enabled = e.page >= 0) { onPick(e.page) }
                            .padding(start = (20 + e.depth * 16).dp, end = 20.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(e.title, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                                fontWeight = if (i == here) androidx.compose.ui.text.font.FontWeight.Bold else null,
                                color = when { i == here -> MaterialTheme.colorScheme.primary; e.page < 0 -> MaterialTheme.colorScheme.onSurfaceVariant; else -> Color.Unspecified })
                            if (e.page >= 0) Text("${e.page + 1}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                }
            }
        }
    }
}
