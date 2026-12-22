package com.multiapp.screens

import com.multiapp.ui.anz

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.multiapp.data.Cat
import com.multiapp.data.CatQuery
import com.multiapp.data.Docs
import com.multiapp.data.Library
import com.multiapp.data.Reading
import com.multiapp.data.Store
import com.multiapp.ui.fmtDate
import com.multiapp.ui.fmtSize
import com.multiapp.ui.rs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.material.icons.rounded.Description

/**
 * What is selected in the Bibliothek (picked 8A: long-press selects, like every list): series by key, documents by path.
 * Kept here so covers and rows can show their circle without passing it through every row.
 */
object LibSel {
    var series by androidx.compose.runtime.mutableStateOf(setOf<String>())
    var docs by androidx.compose.runtime.mutableStateOf(setOf<String>())
    val on: Boolean get() = series.isNotEmpty() || docs.isNotEmpty()
    fun toggleSeries(k: String) { series = if (k in series) series - k else series + k }
    fun toggleDoc(f: File) { val p = f.absolutePath; docs = if (p in docs) docs - p else docs + p }
    fun clear() { series = emptySet(); docs = emptySet() }
}

/** A document as the library shows it: tidy name, and whether its text must stay hidden (passwords, keys). */
data class LibDoc(val f: File, val name: String, val hide: Boolean) {
    val time: Long get() = maxOf(Docs.user.recent[f.absolutePath] ?: 0L, Reading.get(f)?.time ?: 0L)
}

/** The documents on the phone for the library's "Dokumente" part; kept while the app runs, refreshed in the background. */
object LibDocs {
    @Volatile var cache: List<LibDoc>? = null

    fun load(ctx: android.content.Context): List<LibDoc> {
        Docs.load(ctx)
        val show = Store.prefs.showSensitive
        return CatQuery.files(ctx, Cat.DOCS, limit = 5000).filter { it.length() > 0L }.map { f ->
            val sens = (runCatching { Docs.sensitiveReason(f) }.getOrNull() != null || f.absolutePath in Docs.user.markedSensitive) &&
                f.absolutePath !in Docs.user.notSensitive
            LibDoc(f, Docs.tidyName(f.name), sens && !show)
        }.also { cache = it }
    }

    /** Opened or read last first, then the newest. */
    fun sorted(l: List<LibDoc>): List<LibDoc> = l.sortedWith(compareByDescending<LibDoc> { it.time }.thenByDescending { it.f.lastModified() })

    /** Documents begun but not finished, for "Weiterlesen". */
    fun reading(l: List<LibDoc>): List<LibDoc> = l.filter { d -> Reading.get(d.f)?.let { it.total > 0 && it.pos > 0 && !it.finished } == true }
        .sortedByDescending { Reading.get(it.f)?.time ?: 0L }
}

@Composable
fun rememberLibDocs(on: Boolean): List<LibDoc>? {
    val ctx = LocalContext.current
    val docs by produceState(LibDocs.cache, on) {
        if (on) value = withContext(Dispatchers.IO) { runCatching { LibDocs.load(ctx) }.getOrNull() } ?: value
    }
    return docs
}

private fun docSub(d: LibDoc): String {
    val st = Reading.get(d.f)
    val read = st?.takeIf { it.total > 0 && it.pos > 0 }?.let { if (it.finished) "Gelesen" else "${(it.progress * 100).toInt()} %" }
    return listOfNotNull(Docs.badge(d.f), read ?: fmtSize(d.f.length()), fmtDate(d.f.lastModified())).joinToString(" · ")
}

/** Bibliothek › Dokumente: a grid of first pages or a list, switched with the icon in the header line. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibDocsView(list: List<LibDoc>?, onOpen: (File) -> Unit, onLong: (File) -> Unit) {
    val ctx = LocalContext.current
    val asList = Library.user.docsList
    if (list == null) { Text("Suche Dokumente …", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    val l = LibDocs.sorted(list)
    @Composable fun header(start: Dp = 18.dp) = Row(Modifier.fillMaxWidth().padding(start = start, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${anz(l.size, "Dokument")}", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        IconButton(onClick = { Library.changeUser(ctx, Library.user.copy(docsList = !asList)) }) {
            Icon(if (asList) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.List, if (asList) "Als Raster" else "Als Liste")
        }
    }
    if (l.isEmpty()) { header(); com.multiapp.ui.EmptyState(androidx.compose.material.icons.Icons.Rounded.Description, MaterialTheme.colorScheme.primary, "Keine Dokumente gefunden", "Mit einem anderen Filter oder Suchwort versuchen."); return }
    val row = rowLook(com.multiapp.data.RowArea.DOCS)
    if (asList) PinchRows(com.multiapp.data.RowArea.DOCS, Modifier.fillMaxSize()) {
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        item { header() }
        items(l, key = { it.f.absolutePath }) { d ->
            val sel = d.f.absolutePath in LibSel.docs
            Row(Modifier.fillMaxWidth().combinedClickable(onClick = { onOpen(d.f) }, onLongClick = { onLong(d.f) })
                .then(if (sel) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier).padding(horizontal = 16.dp, vertical = row.pad(6)),
                verticalAlignment = Alignment.CenterVertically) {
                DocPage(d.f, row.icon(40), row.icon(54), badge = false, hidden = d.hide)
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(d.name, maxLines = if (row.big) 2 else 1, overflow = TextOverflow.Ellipsis, style = row.title)
                    if (!row.compact) Text(docSub(d), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (LibSel.on) com.multiapp.ui.SelCircle(sel, Modifier.padding(start = 10.dp))
            }
        }
    }
    } else BoxWithConstraints(Modifier.fillMaxSize()) {
        // the pages fill the width evenly
        val cols = gridCols(com.multiapp.data.GridArea.DOCS)
        val w = (maxWidth - 28.dp - 10.dp * (cols - 1)) / cols
        PinchGrid(com.multiapp.data.GridArea.DOCS) {
        LazyVerticalGrid(GridCells.Fixed(cols), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) { header(4.dp) }
            items(l.size, key = { l[it].f.absolutePath }) { i -> DocCard(l[i], w, onOpen, onLong) }
        }
        }
    }
}

/** One document as a cover: its first page, a thin progress bar, the name and type. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DocCard(d: LibDoc, w: Dp, onOpen: (File) -> Unit, onLong: (File) -> Unit) {
    val p = Reading.get(d.f)?.takeIf { it.total > 0 && it.pos > 0 }?.progress ?: 0f
    val sel = d.f.absolutePath in LibSel.docs
    Column(Modifier.width(w).clip(rs(10)).combinedClickable(onClick = { onOpen(d.f) }, onLongClick = { onLong(d.f) })) {
        Box(Modifier.width(w).height(w * 1.5f)) { com.multiapp.ui.SelShrink(sel, Modifier.fillMaxSize()) {
            DocPage(d.f, w, w * 1.5f, badge = true, hidden = d.hide)
            if (p > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.Black.copy(alpha = .5f))) {
                Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).height(4.dp).background(MaterialTheme.colorScheme.primary))
            }
        }
            if (LibSel.on) com.multiapp.ui.SelCircle(sel, Modifier.align(Alignment.TopEnd).padding(5.dp), size = 22.dp, onDark = true)
        }
        Text(d.name, Modifier.padding(top = 5.dp), style = MaterialTheme.typography.bodySmall, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
        Text(docSub(d), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A "Dokumente" row on Alle: first pages that scroll sideways. */
@Composable
fun DocsShelfRow(title: String, list: List<LibDoc>, onAll: () -> Unit, onOpen: (File) -> Unit, onLong: (File) -> Unit) {
    val w = shelfWidth(com.multiapp.data.ShelfArea.BOOKS, 100)
    Column(Modifier.padding(top = 6.dp, bottom = 6.dp)) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onAll).padding(start = 18.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text("Alle ${list.size} ›", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list.take(30), key = { it.f.absolutePath }) { d -> DocCard(d, w, onOpen, onLong) }
        }
    }
}
