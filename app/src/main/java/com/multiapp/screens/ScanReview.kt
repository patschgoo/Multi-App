package com.multiapp.screens

import androidx.compose.material.icons.rounded.GridView
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.FileOps
import com.multiapp.data.Store
import com.multiapp.data.scan.Enhance
import com.multiapp.data.scan.Ocr
import com.multiapp.data.scan.PaperSize
import com.multiapp.data.scan.Pipeline
import com.multiapp.data.scan.Preset
import com.multiapp.data.scan.ScanExport
import com.multiapp.data.scan.ScanFormat
import com.multiapp.data.scan.ScanPage
import com.multiapp.data.scan.ScanSet
import com.multiapp.data.scan.ScanStore
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** A page drawn for the review, and what was read on it (boxes in the bitmap's pixels). */
private class Shown(val img: ImageBitmap, val w: Int, val h: Int, val ocr: Ocr.Page?)

/** The review after taking photos: Scan | Text tabs, clean-up, paper, name, then "Weiter" to the save-and-share sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReviewView(
    pages: MutableList<ScanPage>, paper: PaperSize, onPaper: (PaperSize) -> Unit, startName: String, editing: ScanStore.Saved?,
    onAddMore: () -> Unit, onCrop: (Int) -> Unit, onClose: () -> Unit, onSaved: (File?) -> Unit, startTab: Int = 0,
    toSafe: ((List<File>) -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var sel by remember { mutableIntStateOf(pages.lastIndex) }
    if (sel !in pages.indices) sel = pages.lastIndex.coerceAtLeast(0)
    var name by remember { mutableStateOf(startName) }
    var nameEdited by remember { mutableStateOf(editing != null) }
    var tab by remember { mutableIntStateOf(startTab) }
    var viewSheet by remember { mutableStateOf(false) }
    if (viewSheet) GridSheet(com.multiapp.data.GridArea.SCANS, "die Seiten") { viewSheet = false }
    // p6 item 9: Raster / Streifen / Liste, pages reordered by dragging
    var view by remember { mutableIntStateOf(Store.prefs.scan.pageView) }
    fun setView(v: Int) { view = v; val p = Store.prefs; setPrefs(p.copy(scan = p.scan.copy(pageView = v))) }
    /** Moves a page; the selected page stays selected. */
    fun movePage(from: Int, to: Int) {
        if (from !in pages.indices || to !in pages.indices || from == to) return
        val selId = pages.getOrNull(sel)?.id
        pages.add(to, pages.removeAt(from))
        sel = pages.indexOfFirst { it.id == selId }.coerceAtLeast(0)
    }
    var enhanceSheet by remember { mutableStateOf(false) }
    var exportSheet by remember { mutableStateOf(false) }
    // p6 item 8: "Automatisch speichern" on "Weiter"
    var auto by remember { mutableStateOf<ScanExport.AutoResult?>(null) }
    var autoBusy by remember { mutableStateOf(false) }
    fun goOn() {
        val set = Store.prefs.scan
        // scanned inside the Tresor: nothing is saved outside it
        if (!set.autoSave || editing != null || toSafe != null) { exportSheet = true; return }
        val snap = pages.toList()
        val title = name.trim().ifBlank { "Scan" }
        val key = listOf(snap, title, paper).hashCode()
        if (auto?.key == key) { exportSheet = true; return }
        autoBusy = true
        val prev = auto
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { ScanExport.autoSave(ctx, title, snap, paper, set, FileOps.hasAccess(), key, prev) } }
            autoBusy = false
            r.onSuccess { auto = it; toast(ctx, "Automatisch gespeichert: ${it.where}") }
                .onFailure { toast(ctx, "Automatisch speichern fehlgeschlagen: ${com.multiapp.data.ErrorText.of(it)}") }
            exportSheet = true
        }
    }
    val page = pages.getOrNull(sel)

    // read the first page in the background to suggest a file name like "Rechnung Telekom 2026-12"
    val firstPage = pages.firstOrNull()
    val firstText by produceState<String?>(null, firstPage?.id, firstPage?.rotation, firstPage?.corners) {
        val p0 = firstPage ?: return@produceState
        value = withContext(Dispatchers.Default) {
            runCatching { p0.text ?: Ocr.read(Pipeline.render(p0.copy(enhance = Enhance.of(Preset.ORIGINAL)), 1800)).text }.getOrNull()
        }
    }
    // long-run 15A: a receipt offers itself as an expense; its rows need the places of the lines, not just the text
    val receipt by produceState<com.multiapp.data.Receipt.Info?>(null, firstPage?.id, firstPage?.rotation, firstPage?.corners) {
        val p0 = firstPage ?: return@produceState
        value = withContext(Dispatchers.Default) {
            runCatching { com.multiapp.data.Receipt.parse(receiptRows(firstRead(p0)), java.time.LocalDate.now()) }.getOrNull()?.takeIf { it.sure }
        }
    }
    var spent by remember { mutableStateOf<com.multiapp.data.Expense?>(null) }
    val suggestion = remember(firstText) { firstText?.let { runCatching { Ocr.suggestName(it) }.getOrNull() } }
    // picked together 13A: a deadline in the letter („zahlbar bis 15.1.“) offers a task with that date
    val deadline = remember(firstText) { firstText?.let { runCatching { com.multiapp.data.Convert.deadline(it) }.getOrNull() } }
    var deadlineTask by remember { mutableStateOf<Long?>(null) }
    // the page as it will look, plus its text lines (for tapping a line and for the Text tab)
    val shown by produceState<Shown?>(null, page?.copy(text = null)) {
        val p = page ?: return@produceState
        value = null
        value = withContext(Dispatchers.Default) {
            runCatching {
                val b = Pipeline.render(p, 1400)
                val o = runCatching { Ocr.read(b) }.getOrNull()
                Shown(b.asImageBitmap(), b.width, b.height, o)
            }.getOrNull()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${pages.size} ${if (pages.size == 1) "Seite" else "Seiten"}") },
                navigationIcon = { IconButton(onClose) { Icon(Icons.Rounded.Close, "Verwerfen") } },
                actions = {
                    if (tab == 0 && view == 0) IconButton({ viewSheet = true }) { Icon(Icons.Rounded.GridView, "Ansicht") }
                    IconButton(onAddMore) { Icon(Icons.Rounded.AddAPhoto, "Seite hinzufügen") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            com.multiapp.ui.FitTabs(listOf("Scan", "Text"), tab, Modifier.padding(horizontal = 12.dp)) { tab = it }
            if (tab == 0) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Raster", "Streifen", "Liste").forEachIndexed { i, l ->
                    FilterChip(view == i, { setView(i) }, { Text(l, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1) }, Modifier.weight(1f))
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (tab == 0 && view != 1) PageBoard(pages, sel, grid = view == 0, onPick = { sel = it; setView(1) }, onMove = { a, b -> movePage(a, b) })
                else if (tab == 0) ScanPicture(shown) { line -> ScanExport.copyText(ctx, line); com.multiapp.ui.copiedToast(ctx, "Zeile kopiert: „${line.take(40)}“") }
                else if (page != null) TextTab(page, shown, name) { t -> pages[sel] = page.copy(text = t) }
            }
            val drag = remember { PageDrag() }
            val stepPx = with(LocalDensity.current) { 56.dp.toPx() }
            if (tab == 1 || view == 1) LazyRow(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)) {
                itemsIndexed(pages, key = { _, p -> p.id }) { i, p ->
                    val th = rememberThumb(p)
                    val dragging = drag.id == p.id
                    Box(Modifier.size(48.dp, 64.dp)
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer { if (dragging) { translationX = drag.dx; scaleX = 1.1f; scaleY = 1.1f } }
                        .pointerInput(p.id) {
                            // hold a page, then drag it sideways to a new place
                            detectDragGesturesAfterLongPress(
                                onDragStart = { drag.start(p.id) }, onDragEnd = { drag.stop() }, onDragCancel = { drag.stop() },
                            ) { ch, d ->
                                ch.consume()
                                drag.dx += d.x
                                val at = pages.indexOfFirst { it.id == p.id }
                                if (drag.dx > stepPx / 2 && at < pages.lastIndex) { movePage(at, at + 1); drag.dx -= stepPx }
                                else if (drag.dx < -stepPx / 2 && at > 0) { movePage(at, at - 1); drag.dx += stepPx }
                            }
                        }
                        .clip(rs(6))
                        .border(if (i == sel) 3.dp else 1.dp, if (i == sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, rs(6))
                        .background(Color.White).clickable { sel = i }) {
                        th?.let { androidx.compose.foundation.Image(it, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
                        Text(if (p.card) "${i + 1} ▭" else "${i + 1}", Modifier.align(Alignment.BottomStart).padding(2.dp).background(Color(0x99000000), rs(3)).padding(horizontal = 3.dp),
                            color = Color.White, fontSize = 10.sp)
                    }
                }
            }
            if (tab == 0) {
                com.multiapp.ui.SymbolRow(listOf(
                    com.multiapp.ui.Act("Ränder", Icons.Rounded.Crop) { onCrop(sel) },
                    com.multiapp.ui.Act("Drehen", Icons.Rounded.RotateRight) { page?.let { pages[sel] = it.copy(rotation = (it.rotation + 90) % 360, text = null) } },
                    com.multiapp.ui.Act("Verbessern", Icons.Rounded.Tune) { enhanceSheet = true },
                    com.multiapp.ui.Act("Löschen", Icons.Rounded.Delete) {
                        if (page != null) {
                            pages.removeAt(sel)
                            // a book photo holds two pages; photos of a saved scan are tidied when it is saved again
                            if (page.original.parentFile?.name == "scan" && pages.none { it.original == page.original }) page.original.delete()
                            if (pages.isEmpty()) onAddMore()
                        }
                    }), Modifier.padding(horizontal = 8.dp))
                // the look applies to every page; fixes and sliders per page are in "Verbessern"
                val cur = page?.enhance?.preset ?: Preset.AUTO
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Preset.entries.forEach { p ->
                        FilterChip(p == cur, { for (i in pages.indices) pages[i] = pages[i].copy(enhance = pages[i].enhance.withPreset(p)) }, { Text(p.label) })
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Seite:", style = MaterialTheme.typography.bodyMedium)
                    paperOrder().forEach { s -> FilterChip(paper == s, { onPaper(s) }, { Text(s.label) }) }
                }
            }
            val sug = suggestion
            if (sug != null && sug != name && !nameEdited) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Vorschlag:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SuggestionChip(onClick = { name = sug; nameEdited = true }, label = { Text(sug, maxLines = 1) }, modifier = Modifier.padding(start = 8.dp))
            }
            deadline?.let { dl ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${dl.words}:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val made = deadlineTask
                    androidx.compose.material3.AssistChip(onClick = {
                        if (made != null) {
                            com.multiapp.data.Store.tasks.firstOrNull { it.id == made }?.let { com.multiapp.data.Store.deleteTask(it.id) }
                            deadlineTask = null; toast(ctx, "Aufgabe wieder entfernt")
                        } else {
                            val t = com.multiapp.data.Task(title = (suggestion ?: name.trim().ifBlank { "Scan" }) + " erledigen", due = dl.date.toEpochDay(),
                                note = "Frist aus dem Scan „${name.trim()}“: ${dl.words} ${com.multiapp.data.Convert.dayText(dl.date)}")
                            com.multiapp.data.Store.upsertTask(t)
                            deadlineTask = t.id
                            toast(ctx, "Aufgabe bis ${com.multiapp.data.Convert.dayText(dl.date)} angelegt")
                        }
                    }, label = { Text(if (made != null) "✓ Aufgabe bis ${com.multiapp.data.Convert.dayText(dl.date)}" else "Als Aufgabe bis ${com.multiapp.data.Convert.dayText(dl.date)}", maxLines = 1) },
                        leadingIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.TaskAlt, null, Modifier.size(18.dp)) },
                        modifier = Modifier.padding(start = 8.dp))
                }
            }
            receipt?.let { r ->
                val made = spent
                val e = remember(r) { com.multiapp.data.Expenses.load(ctx); com.multiapp.data.Expenses.from(r) }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.AssistChip(onClick = {
                        if (made != null) { com.multiapp.data.Expenses.remove(ctx, made.id); spent = null; toast(ctx, "Ausgabe wieder entfernt") }
                        else {
                            val x = e.copy(id = System.nanoTime())
                            com.multiapp.data.Expenses.put(ctx, x); spent = x
                            toast(ctx, com.multiapp.data.Expenses.warning(x) ?: "In Werkzeuge › Ausgaben eingetragen (${x.cat})")
                        }
                    }, label = { Text((if (made != null) "✓ Ausgabe: " else "Als Ausgabe: ") + listOf(e.shop, com.multiapp.data.Expenses.money(e.cents, e.cur)).filter { it.isNotBlank() }.joinToString(" · "), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.Payments, null, Modifier.size(18.dp)) })
                }
            }
            Row(Modifier.fillMaxWidth().padding(12.dp).navigationBarsPadding(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(name, { name = it; nameEdited = true }, Modifier.weight(1f), label = { Text("Name") }, singleLine = true)
                Spacer(Modifier.width(10.dp))
                Button(enabled = pages.isNotEmpty() && !autoBusy, onClick = { goOn() }) {
                    if (autoBusy) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                    Text("Weiter"); Spacer(Modifier.width(6.dp)); Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(18.dp))
                }
            }
        }
    }
    if (enhanceSheet && page != null) EnhanceSheet(page.enhance, onDismiss = { enhanceSheet = false },
        onChange = { e -> pages[sel] = pages[sel].copy(enhance = e, text = null) },
        onAll = { e -> for (i in pages.indices) pages[i] = pages[i].copy(enhance = e, text = if (i == sel) null else pages[i].text); toast(ctx, "Auf alle Seiten angewendet") })
    if (exportSheet) ExportSheet(pages.toList(), paper, name, editing, auto, onDismiss = { exportSheet = false }, onSaved = { f -> exportSheet = false; onSaved(f) }, toSafe = toSafe)
}

private fun firstRead(p: ScanPage): Ocr.Page = Ocr.read(Pipeline.render(p.copy(enhance = Enhance.of(Preset.ORIGINAL)), 1800))

/** The page being dragged and how far it moved since its last place change. */
private class PageDrag {
    var id by mutableStateOf<Long?>(null)
    var dx by mutableFloatStateOf(0f)
    var dy by mutableFloatStateOf(0f)
    fun start(page: Long) { id = page; dx = 0f; dy = 0f }
    fun stop() { id = null; dx = 0f; dy = 0f }
}

/** A small picture of the page as it will look. */
@Composable
private fun rememberThumb(p: ScanPage, px: Int = 300): ImageBitmap? {
    val th by produceState<ImageBitmap?>(null, p.copy(text = null), px) {
        value = withContext(Dispatchers.Default) { runCatching { Pipeline.render(p, px).asImageBitmap() }.getOrNull() }
    }
    return th
}

/**
 * Raster (two pages a row, two fingers change that) or Liste: every page with its number; drag the ⠿ handle to put a page somewhere else,
 * the rest of the view scrolls as usual. A tap opens the page big (Streifen).
 */
@Composable
private fun PageBoard(pages: MutableList<ScanPage>, sel: Int, grid: Boolean, onPick: (Int) -> Unit, onMove: (Int, Int) -> Unit) {
    val drag = remember { PageDrag() }
    var cell by remember { mutableStateOf(IntSize(1, 1)) }
    val cols = gridCols(com.multiapp.data.GridArea.SCANS)
    val per by androidx.compose.runtime.rememberUpdatedState(cols)
    val gap = with(LocalDensity.current) { 12.dp.toPx() }
    val cs = MaterialTheme.colorScheme
    /** The handle: while dragging, the page jumps one place each time it passed half a cell. */
    @Composable
    fun Handle(p: ScanPage, tint: Color) {
        Icon(Icons.Rounded.DragIndicator, "Verschieben", tint = tint, modifier = Modifier.size(36.dp).pointerInput(p.id) {
            detectDragGestures(onDragStart = { drag.start(p.id) }, onDragEnd = { drag.stop() }, onDragCancel = { drag.stop() }) { ch, d ->
                ch.consume()
                drag.dx += d.x; drag.dy += d.y
                val at = pages.indexOfFirst { it.id == p.id }
                if (at < 0) return@detectDragGestures
                val w = cell.width + gap; val h = cell.height + gap
                when {
                    grid && drag.dx > w / 2 && at % per < per - 1 && at < pages.lastIndex -> { onMove(at, at + 1); drag.dx -= w }
                    grid && drag.dx < -w / 2 && at % per > 0 -> { onMove(at, at - 1); drag.dx += w }
                    grid && drag.dy > h / 2 && at + per <= pages.lastIndex -> { onMove(at, at + per); drag.dy -= h }
                    grid && drag.dy < -h / 2 && at >= per -> { onMove(at, at - per); drag.dy += h }
                    !grid && drag.dy > h / 2 && at < pages.lastIndex -> { onMove(at, at + 1); drag.dy -= h }
                    !grid && drag.dy < -h / 2 && at > 0 -> { onMove(at, at - 1); drag.dy += h }
                }
            }
        })
    }
    fun Modifier.dragged(p: ScanPage): Modifier = this
        .zIndex(if (drag.id == p.id) 1f else 0f)
        .graphicsLayer { if (drag.id == p.id) { translationX = if (grid) drag.dx else 0f; translationY = drag.dy; shadowElevation = 12f } }
    if (grid) {
        PinchGrid(com.multiapp.data.GridArea.SCANS) {
        LazyVerticalGrid(GridCells.Fixed(cols), Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            gridItemsIndexed(pages, key = { _, p -> p.id }) { i, p ->
                val th = rememberThumb(p, if (cols == 1) 1000 else 500)
                Box(Modifier.dragged(p).onSizeChanged { cell = it }.aspectRatio(.72f).clip(rs(8))
                    .border(if (i == sel) 3.dp else 1.dp, if (i == sel) cs.primary else cs.outlineVariant, rs(8))
                    .background(Color.White).clickable { onPick(i) }) {
                    th?.let { androidx.compose.foundation.Image(it, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Fit) }
                    Box(Modifier.align(Alignment.BottomStart).padding(4.dp).clip(CircleShape).background(Color(0x99000000))) { Handle(p, Color.White) }
                    Text("${i + 1}", Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(CircleShape).background(cs.primary).padding(horizontal = 8.dp, vertical = 1.dp),
                        color = cs.onPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        }
    } else {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(pages, key = { _, p -> p.id }) { i, p ->
                val th = rememberThumb(p)
                Row(Modifier.dragged(p).onSizeChanged { cell = it }.fillMaxWidth().clip(rs(12)).background(if (i == sel) cs.secondaryContainer else cs.surfaceContainerHigh)
                    .clickable { onPick(i) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(54.dp, 72.dp).clip(rs(4)).background(Color.White)) {
                        th?.let { androidx.compose.foundation.Image(it, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text("Seite ${i + 1}", style = MaterialTheme.typography.titleSmall)
                        val t = p.text?.lineSequence()?.firstOrNull { it.isNotBlank() }
                        Text(t ?: if (p.card) "Ausweis" else p.enhance.preset.label, style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Handle(p, cs.primary)
                }
            }
        }
    }
}

/** Paper sizes with the one for the person's country first. */
private fun paperOrder(): List<PaperSize> {
    val home = PaperSize.forCountry(Store.prefs.holCountry)
    return listOf(home) + PaperSize.entries.filter { it != home }
}

/** The page; lines that were read show a faint dotted box, a tap copies that line. */
@Composable
private fun ScanPicture(s: Shown?, onLine: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(cs.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        if (s == null) { CircularProgressIndicator(); return@Box }
        var hit by remember(s) { mutableIntStateOf(-1) }
        val m = with(LocalDensity.current) { 16.dp.toPx() }
        fun geom(w: Float, h: Float): Triple<Float, Float, Float> {
            val sc = minOf((w - 2 * m) / s.w, (h - 2 * m) / s.h)
            return Triple(sc, (w - s.w * sc) / 2, (h - s.h * sc) / 2)
        }
        Canvas(Modifier.fillMaxSize().pointerInput(s) {
            detectTapGestures { o ->
                val (sc, ox, oy) = geom(size.width.toFloat(), size.height.toFloat())
                val x = (o.x - ox) / sc; val y = (o.y - oy) / sc
                val lines = s.ocr?.lines ?: return@detectTapGestures
                val i = lines.indexOfFirst { l -> x >= l.box.left - 6 && x <= l.box.right + 6 && y >= l.box.top - 6 && y <= l.box.bottom + 6 }
                if (i >= 0) { hit = i; onLine(lines[i].text) }
            }
        }) {
            val (sc, ox, oy) = geom(size.width, size.height)
            drawImage(s.img, dstOffset = IntOffset(ox.toInt(), oy.toInt()), dstSize = IntSize((s.w * sc).toInt(), (s.h * sc).toInt()))
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            s.ocr?.lines?.forEachIndexed { i, l ->
                val tl = Offset(ox + l.box.left * sc - 2, oy + l.box.top * sc - 2)
                val sz = androidx.compose.ui.geometry.Size(l.box.width() * sc + 4, l.box.height() * sc + 4)
                if (i == hit) drawRect(cs.primary.copy(alpha = .25f), tl, sz)
                drawRect(if (i == hit) cs.primary else Color(0x553755C3), tl, sz, style = Stroke(if (i == hit) 2.dp.toPx() else 1f, pathEffect = if (i == hit) null else dash))
            }
        }
        if (s.ocr?.lines?.isNotEmpty() == true && hit < 0) Text("Tippe auf eine Zeile, um sie zu kopieren", Modifier.align(Alignment.BottomCenter).padding(8.dp)
            .clip(CircleShape).background(Color(0xB0141620)).padding(horizontal = 12.dp, vertical = 5.dp), color = Color.White, fontSize = 12.sp)
    }
}

/** The page's text: fix mistakes here, they also go into the searchable PDF, Word and text exports. */
@Composable
private fun TextTab(page: ScanPage, s: Shown?, name: String, onText: (String) -> Unit) {
    val ctx = LocalContext.current
    val read = s?.ocr?.text
    val text = page.text ?: read
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        when {
            text == null && s == null -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else -> OutlinedTextField(text ?: "", onText, Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp),
                placeholder = { Text("Kein Text erkannt") }, supportingText = { Text(if (page.text != null) "Von dir korrigiert" else "Bearbeitbar") })
        }
        com.multiapp.ui.WrapRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(enabled = !text.isNullOrBlank(), onClick = { ScanExport.copyText(ctx, text ?: ""); com.multiapp.ui.copiedToast(ctx) }) {
                Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp)); Text(" Alles kopieren")
            }
            TextButton(enabled = !text.isNullOrBlank(), onClick = {
                Store.upsertNote(com.multiapp.data.Note(title = name.trim(), body = text ?: "")); toast(ctx, "Als Notiz gespeichert")
            }) { Icon(Icons.Rounded.StickyNote2, null, Modifier.size(18.dp)); Text(" Als Notiz") }
            ReadAloudButton("scan", title = { name.trim().ifBlank { "Erkannter Text" } }) { text ?: "" }
        }
    }
}

/** "Verbessern": the four fixes from Docs+ and three sliders, for this page or all pages. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EnhanceSheet(e: Enhance, onDismiss: () -> Unit, onChange: (Enhance) -> Unit, onAll: (Enhance) -> Unit) {
    com.multiapp.ui.AppSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState())) {
            Text("Verbessern", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 6.dp))
            PrefSwitch("Magisch säubern", "Papier weiß, Schrift dunkler und schärfer", e.magic) { onChange(e.copy(magic = it)) }
            PrefSwitch("Schatten entfernen", "Gleicht ungleiches Licht aus", e.shadows) { onChange(e.copy(shadows = it)) }
            PrefSwitch("Falten glätten", "Weicht Knicke und Papierstruktur auf", e.wrinkles) { onChange(e.copy(wrinkles = it)) }
            PrefSwitch("Finger entfernen", "Finger am Rand, die die Seite halten, werden weiß", e.fingers) { onChange(e.copy(fingers = it)) }
            EnhanceSlider("Helligkeit", e.brightness, -50, 50) { onChange(e.copy(brightness = it)) }
            EnhanceSlider("Kontrast", e.contrast, -50, 50) { onChange(e.copy(contrast = it)) }
            EnhanceSlider("Schärfe", e.sharpness, 0, 100) { onChange(e.copy(sharpness = it)) }
            com.multiapp.ui.WrapRow(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton({ onChange(Enhance.of(e.preset)) }) { Text("Zurücksetzen") }
                androidx.compose.material3.FilledTonalButton({ onAll(e) }) { Text("Auf alle Seiten") }
            }
        }
    }
}

/** The picture is drawn again only when the finger lets go. */
@Composable
private fun EnhanceSlider(title: String, value: Int, min: Int, max: Int, onDone: (Int) -> Unit) {
    var v by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column(Modifier.padding(vertical = 4.dp)) {
        Row {
            Text(title, Modifier.weight(1f))
            val n = v.toInt()
            Text(if (min < 0 && n > 0) "+$n" else "$n", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(v, { v = it }, valueRange = min.toFloat()..max.toFloat(), onValueChangeFinished = { onDone(v.toInt()) })
    }
}

/** "Speichern und teilen": format, searchable, quality, then where it goes (mockup item 4 A). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExportSheet(pages: List<ScanPage>, paper: PaperSize, name: String, editing: ScanStore.Saved?, auto: ScanExport.AutoResult?, onDismiss: () -> Unit, onSaved: (File?) -> Unit,
                        toSafe: ((List<File>) -> Unit)? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val set0 = Store.prefs.scan
    var format by remember { mutableStateOf(set0.startFormat()) }
    var searchable by remember { mutableStateOf(set0.searchable) }
    var quality by remember { mutableIntStateOf(set0.quality) }
    var busy by remember { mutableStateOf<String?>(null) }
    val title = name.trim().ifBlank { "Scan" }

    /** Keeps what was used, for "Wie zuletzt". */
    fun keepLast() {
        val p = Store.prefs
        setPrefs(p.copy(scan = p.scan.copy(lastFormat = format.name, lastPaper = paper.name, searchable = searchable, quality = quality,
            lastFilter = pages.firstOrNull()?.enhance?.preset?.name ?: p.scan.lastFilter)))
    }
    fun doWork(label: String, work: suspend () -> Unit) {
        if (busy != null) return
        busy = label
        scope.launch {
            runCatching { work() }.onFailure { toast(ctx, "Fehlgeschlagen: ${com.multiapp.data.ErrorText.of(it)}") }
            busy = null
        }
    }
    suspend fun files(f: ScanFormat = format) = withContext(Dispatchers.IO) { ScanExport.build(ctx, title, pages, paper, f, searchable, quality) }

    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) doWork("Speichere …") {
            val fs = files()
            val n = withContext(Dispatchers.IO) { ScanExport.saveToTree(ctx, uri, fs, format.mime) }
            keepLast(); toast(ctx, if (n > 0) "Gespeichert ($n ${if (n == 1) "Datei" else "Dateien"})" else "Speichern fehlgeschlagen")
        }
    }

    com.multiapp.ui.AppSheet({ if (busy == null) onDismiss() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState())) {
            Text("Speichern und teilen", style = MaterialTheme.typography.titleLarge)
            auto?.let { a -> Text("Schon automatisch gespeichert: ${a.where}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
            Text("Format", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ScanFormat.entries.forEach { f ->
                    FilterChip(format == f, { format = f }, { Text(f.label, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1) }, Modifier.weight(1f))
                }
            }
            if (format == ScanFormat.PDF) PrefSwitch("Durchsuchbar", "Der erkannte Text liegt unsichtbar im PDF: suchen und kopieren in jedem PDF-Programm", searchable) { searchable = it }
            if (format == ScanFormat.PDF || format == ScanFormat.JPG || format == ScanFormat.PNG) {
                Text("Qualität", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
                ChoiceRow(listOf("Klein", "Mittel", "Hoch"), quality) { quality = it }
            }
            if (format == ScanFormat.WORD) Text("Word enthält den erkannten Text zum Bearbeiten. Mit „Ordner wählen …“ oder „Teilen“ geht er so weiter.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            val where = when {
                format == ScanFormat.PDF && editing != null && set0.dir.isEmpty() -> "über „${editing.pdf.name}“"
                set0.dir.isNotEmpty() -> set0.dirName.ifBlank { "eigener Ordner" }
                else -> "Dokumente/Scans"
            }
            // picked together 13A: straight into the Tresor (encrypted, nothing stays outside)
            fun intoSafe(close: Boolean) = doWork("Bereite vor …") {
                keepLast()
                val fs = files()
                val out = withContext(Dispatchers.IO) {
                    val d = java.io.File(ctx.cacheDir, "to-safe/" + System.nanoTime()).apply { mkdirs() }
                    fs.map { f -> java.io.File(d, f.name).also { f.copyTo(it, overwrite = true) } }
                }
                if (toSafe != null) toSafe(out)
                else {
                    val n = com.multiapp.ui.NavHolder.nav
                    if (n == null) { toast(ctx, "Der Tresor ist gerade nicht erreichbar"); return@doWork }
                    n.jump(com.multiapp.ui.Mod.TRESOR, "addcopy:" + out.joinToString("\n") { it.absolutePath })
                }
                if (close) onSaved(null)
            }
            if (toSafe != null) {
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Dest(Icons.Rounded.Lock, "In den Tresor", "verschlüsselt") { intoSafe(true) }
                    Spacer(Modifier.weight(3f))
                }
            } else {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Dest(Icons.Rounded.Save, "Speichern", where) {
                    doWork("Speichere …") {
                        keepLast()
                        val hasAccess = FileOps.hasAccess()
                        val (side, jpeg) = ScanSet.QUALITY[quality]
                        if (format == ScanFormat.PDF && set0.dir.isEmpty()) {
                            // editing: save over the old PDF (under the new name if it was renamed)
                            // after "Automatisch speichern" the same PDF is saved over instead of a second copy
                            val old = editing?.pdf?.takeIf { it.exists() } ?: auto?.files?.firstOrNull()?.takeIf { it.extension == "pdf" && it.exists() }
                            val target = old?.let { o ->
                                val base = Pipeline.safeName(title)
                                if (base == o.nameWithoutExtension) o else Pipeline.freeFile(o.parentFile ?: Pipeline.scansDir, base, "pdf")
                            }
                            val f = withContext(Dispatchers.IO) {
                                Pipeline.savePdf(ctx, title, pages, paper, hasAccess, searchable, target, side, jpeg)?.also { saved ->
                                    if (old != null && saved != old) old.delete()
                                    runCatching { ScanStore.save(ctx, editing?.id ?: auto?.id, title, saved, paper, pages) }
                                    ScanStore.markLast(ctx, saved.absolutePath)
                                }
                            }
                            toast(ctx, if (editing != null) "Scan gespeichert" else "Als PDF gespeichert: Dokumente/Scans")
                            onSaved(f)
                        } else {
                            val fs = files()
                            val saved = withContext(Dispatchers.IO) { ScanExport.save(ctx, fs, format, set0, hasAccess).also { l -> l.firstOrNull()?.let { ScanStore.markLast(ctx, it.absolutePath) } } }
                            toast(ctx, "Gespeichert: $where")
                            onSaved(saved.firstOrNull())
                        }
                    }
                }
                Dest(Icons.Rounded.Share, "Teilen") { doWork("Bereite vor …") { keepLast(); ScanExport.share(ctx, files(), format.mime, title) } }
                Dest(Icons.Rounded.Print, "Drucken") { doWork("Bereite vor …") { ScanExport.print(ctx, files(ScanFormat.PDF).first(), title) } }
                Dest(Icons.Rounded.StickyNote2, "Als Notiz") {
                    doWork("Lese Text …") {
                        val t = withContext(Dispatchers.Default) { ScanExport.texts(pages).filter { it.isNotBlank() }.joinToString("\n\n") }
                        if (t.isBlank()) toast(ctx, "Kein Text erkannt") else { Store.upsertNote(com.multiapp.data.Note(title = title, body = t)); toast(ctx, "Als Notiz gespeichert") }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Dest(Icons.Rounded.FolderOpen, "Ordner wählen …") { folder.launch(null) }
                Dest(Icons.Rounded.Mail, "E-Mail") { doWork("Bereite vor …") { keepLast(); ScanExport.share(ctx, files(), format.mime, title, email = true) } }
                Dest(Icons.Rounded.ContentCopy, "Text kopieren") {
                    doWork("Lese Text …") {
                        val t = withContext(Dispatchers.Default) { ScanExport.texts(pages).filter { it.isNotBlank() }.joinToString("\n\n") }
                        if (t.isBlank()) toast(ctx, "Kein Text erkannt") else { ScanExport.copyText(ctx, t); com.multiapp.ui.copiedToast(ctx, "Text kopiert") }
                    }
                }
                Dest(Icons.Rounded.PhotoLibrary, "In Galerie") {
                    doWork("Speichere …") {
                        val f = if (format == ScanFormat.PNG) ScanFormat.PNG else ScanFormat.JPG
                        val n = withContext(Dispatchers.IO) { ScanExport.toGallery(ctx, files(f), f.mime) }
                        toast(ctx, "$n ${if (n == 1) "Bild" else "Bilder"} in Bilder/Scans")
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Dest(Icons.Rounded.Lock, "In den Tresor", "verschlüsselt") { intoSafe(true) }
                Spacer(Modifier.weight(3f))
            }
            }
            busy?.let { b ->
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)); Text(b)
                }
            }
        }
    }
}

/** One target in the sheet: a round symbol with its name below; the four of a row share the width. */
@Composable
private fun androidx.compose.foundation.layout.RowScope.Dest(icon: ImageVector, label: String, sub: String? = null, onClick: () -> Unit) {
    Column(Modifier.weight(1f).clip(rs(14)).clickable(onClick = onClick).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(shape = rs(16), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.size(52.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) }
        }
        Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(top = 4.dp))
        if (sub != null) Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
