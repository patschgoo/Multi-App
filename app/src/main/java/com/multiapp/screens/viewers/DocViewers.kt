package com.multiapp.screens.viewers

import android.annotation.SuppressLint
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.multiapp.data.FileOps
import com.multiapp.data.formats.Attachment
import com.multiapp.data.formats.Mails
import com.multiapp.data.formats.Sheets
import com.multiapp.ui.fmtSize
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File

// ------------------------------------------------------------------------------------------------ tables

/** A table with column letters and row numbers; scrolls both ways, long cells are cut (tap shows all). */
@Composable
fun TableGrid(rows: List<List<String>>, header: List<String>? = null, modifier: Modifier = Modifier, footer: (@Composable () -> Unit)? = null) {
    val cols = maxOf(rows.maxOfOrNull { it.size } ?: 0, header?.size ?: 0)
    val h: ScrollState = rememberScrollState()
    var shown by remember { mutableStateOf<String?>(null) }
    val line = MaterialTheme.colorScheme.outlineVariant
    val headBg = MaterialTheme.colorScheme.surfaceContainerHigh
    @Composable fun cell(t: String, w: Int, head: Boolean = false, onClick: (() -> Unit)? = null) {
        Text(t, Modifier.width(w.dp).height(34.dp).border(0.5.dp, line).then(if (head) Modifier.background(headBg) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 6.dp, vertical = 7.dp),
            maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, fontWeight = if (head) FontWeight.Medium else FontWeight.Normal)
    }
    // column widths from the first 200 rows
    val widths = remember(rows, header) {
        (0 until cols).map { c ->
            val len = maxOf(header?.getOrNull(c)?.length ?: 0, rows.take(200).maxOfOrNull { it.getOrNull(c)?.length ?: 0 } ?: 0)
            (len * 8 + 16).coerceIn(56, 260)
        }
    }
    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 80.dp)) {
        item {
            Row(Modifier.horizontalScroll(h)) {
                cell("", 44, true)
                for (c in 0 until cols) cell(header?.getOrNull(c) ?: Sheets.colName(c), widths[c], true)
            }
        }
        itemsIndexed(rows) { i, r ->
            Row(Modifier.horizontalScroll(h)) {
                cell("${i + 1}", 44, true)
                for (c in 0 until cols) { val v = r.getOrNull(c) ?: ""; cell(v, widths[c], onClick = if (v.length > 12) ({ shown = v }) else null) }
            }
        }
        footer?.let { f -> item { f() } }
    }
    shown?.let { t ->
        androidx.compose.material3.AlertDialog(onDismissRequest = { shown = null }, confirmButton = { TextButton(onClick = { shown = null }) { Text("Schließen") } },
            text = { SelectionContainer { Text(t, Modifier.verticalScroll(rememberScrollState())) } })
    }
}

/** Excel, OpenDocument and CSV tables: every sheet (tabs at the bottom), frozen top row and first column, or each row as a card. */
@Composable
fun SheetViewer(file: File, o: Open, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val res = loadResult(file) { Sheets.open(file) }
    var sheet by remember { mutableIntStateOf(0) }
    var q by remember { mutableStateOf<String?>(null) }
    var headerSet by remember { mutableStateOf<Boolean?>(null) }
    var freeze by remember { mutableStateOf(true) }
    var cards by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val sheets = res?.getOrNull()
    val cur = sheets?.getOrNull(sheet)
    // a first row of words above rows with numbers is most likely the column titles
    val guess = remember(cur) {
        val r = cur?.rows ?: emptyList()
        r.size > 1 && r[0].count { it.isNotBlank() } >= maxOf(1, r[0].size / 2) && r[0].none { isNumberCell(it) }
    }
    val headerRow = headerSet ?: guess
    ViewerScaffold(file.name, cur?.let { "${it.rows.size} Zeilen · ${it.cols} Spalten" + if (it.rows.size >= Sheets.MAX_ROWS) " (gekürzt)" else "" }, { if (q != null) q = null else onClose() }, actions = {
        IconButton(onClick = { q = if (q == null) "" else null }) { Icon(Icons.Rounded.Search, "Suchen") }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(text = { Text(if (headerRow) "Erste Zeile ist normale Zeile" else "Erste Zeile als Überschrift") }, onClick = { menu = false; headerSet = !headerRow })
                DropdownMenuItem(text = { Text(if (freeze) "Erste Spalte mitscrollen" else "Erste Spalte festhalten") }, onClick = { menu = false; freeze = !freeze })
                if (file.extension.lowercase() in setOf("csv", "tsv")) DropdownMenuItem(text = { Text("Als Text bearbeiten") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                    onClick = { menu = false; o.switchTo(VK.TEXT) })
                DropdownMenuItem(text = { Text("Teilen") }, onClick = { menu = false; FileOps.share(ctx, listOf(file)) })
                DropdownMenuItem(text = { Text("In anderer App öffnen") }, onClick = { menu = false; FileOps.open(ctx, file) })
            }
        }
    }) { m ->
        when {
            res == null -> Loading(m)
            sheets == null -> OpenError(file, errText(res.exceptionOrNull()!!), o, m)
            else -> Column(m) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!cards, { cards = false }, { Text("Tabelle") }, Modifier.weight(1f))
                    FilterChip(cards, { cards = true }, { Text("Karten") }, Modifier.weight(1f))
                }
                q?.let { s -> OutlinedTextField(s, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), singleLine = true,
                    placeholder = { Text("Zeilen mit … zeigen") }) }
                val rows0 = cur?.rows ?: emptyList()
                val header = if (headerRow) rows0.firstOrNull() else null
                val body = if (headerRow) rows0.drop(1) else rows0
                val filtered = remember(body, q) { val t = q.orEmpty().trim(); if (t.isEmpty()) body else body.filter { r -> r.any { it.contains(t, true) } } }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (rows0.isEmpty()) Text("Diese Tabelle ist leer.", Modifier.padding(20.dp))
                    else if (cards) SheetCards(filtered, header, Modifier.fillMaxSize())
                    else SheetGrid(filtered, header, freeze, Modifier.fillMaxSize())
                }
                // sheet tabs at the bottom, like in a spreadsheet app
                if (sheets.size > 1) Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    LazyRow(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        itemsIndexed(sheets) { i, s -> FilterChip(sheet == i, { sheet = i }, { Text(s.name) }) }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ SQLite

/** SQLite databases (many apps' data): tables and views, read-only; your own SELECT queries work too. */
@Composable
fun SqliteViewer(file: File, o: Open, onClose: () -> Unit) {
    val ctx = LocalContext.current
    // a copy in the cache is opened, so the original (and its journal) is never touched
    val res = loadResult(file) {
        val dir = File(ctx.cacheDir, "sqlite-view").apply { deleteRecursively(); mkdirs() }
        if (file.length() > 512L * 1024 * 1024) error("Die Datenbank ist zu groß (über 512 MB).")
        val copy = File(dir, "db.sqlite")
        file.copyTo(copy, true)
        listOf("-wal", "-shm", "-journal").forEach { s -> File(file.path + s).takeIf { it.isFile }?.copyTo(File(copy.path + s), true) }
        val db = SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READONLY)
        val tables = db.rawQuery("SELECT name, type FROM sqlite_master WHERE type IN ('table','view') AND name NOT LIKE 'sqlite_%' ORDER BY type, name", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0) to c.getString(1)) }
        }
        val counts = tables.associate { (n, _) -> n to runCatching { db.rawQuery("SELECT COUNT(*) FROM \"${n.replace("\"", "\"\"")}\"", null).use { c -> c.moveToFirst(); c.getLong(0) } }.getOrNull() }
        Triple(db, tables, counts)
    }
    val data = res?.getOrNull()
    DisposableEffect(data) { onDispose { data?.first?.close() } }
    var table by remember { mutableStateOf<String?>(null) }
    var sql by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<Pair<List<String>, List<List<String>>>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var limit by remember { mutableIntStateOf(300) }
    fun query(s: String, max: Int) {
        val db = data?.first ?: return
        err = null
        runCatching {
            db.rawQuery(s, null).use { c ->
                val names = c.columnNames.toList()
                val rows = ArrayList<List<String>>()
                while (c.moveToNext() && rows.size < max) {
                    rows += (0 until c.columnCount).map { i ->
                        when (c.getType(i)) {
                            android.database.Cursor.FIELD_TYPE_NULL -> "NULL"
                            android.database.Cursor.FIELD_TYPE_BLOB -> "[Daten, ${fmtSize(c.getBlob(i).size.toLong())}]"
                            else -> c.getString(i) ?: ""
                        }
                    }
                }
                result = names to rows
            }
        }.onFailure { err = "Die Abfrage geht so nicht. Technisch: ${it.message.orEmpty().take(200)}"; result = null }
    }
    androidx.compose.runtime.LaunchedEffect(table, limit) { table?.let { t -> query("SELECT * FROM \"${t.replace("\"", "\"\"")}\"", limit) } }
    androidx.activity.compose.BackHandler(enabled = table != null || sql != null) { table = null; sql = null; result = null; limit = 300 }
    ViewerScaffold(table ?: file.name, if (table == null) "Datenbank · nur lesen" else data?.third?.get(table)?.let { "$it Zeilen" }, {
        if (table != null || sql != null) { table = null; sql = null; result = null; limit = 300 } else onClose()
    }, actions = {
        IconButton(onClick = { table = null; result = null; sql = sql ?: "SELECT * FROM " }) { Icon(Icons.Rounded.Edit, "Eigene Abfrage") }
    }) { m ->
        when {
            res == null -> Loading(m)
            data == null -> OpenError(file, errText(res.exceptionOrNull()!!), o, m)
            sql != null -> Column(m) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(sql!!, { sql = it }, Modifier.weight(1f), textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        label = { Text("SQL (nur lesen)") }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { query(sql!!, 2000) }))
                    IconButton(onClick = { query(sql!!, 2000) }) { Icon(Icons.Rounded.PlayArrow, "Ausführen") }
                }
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 12.dp)) }
                result?.let { (h, r) -> TableGrid(r, h, Modifier.fillMaxSize()) }
            }
            table != null -> Box(m) {
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
                result?.let { (h, r) ->
                    TableGrid(r, h, Modifier.fillMaxSize(), footer = if (r.size >= limit) ({
                        TextButton(onClick = { limit += 1000 }, modifier = Modifier.padding(8.dp)) { Text("Mehr laden") }
                    }) else null)
                }
            }
            else -> LazyColumn(m) {
                if (data.second.isEmpty()) item { Text("Die Datenbank hat keine Tabellen.", Modifier.padding(20.dp)) }
                items(data.second) { (n, type) ->
                    Row(Modifier.fillMaxWidth().clickable { table = n }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(n, fontWeight = FontWeight.Medium)
                            Text((if (type == "view") "Ansicht" else "Tabelle") + (data.third[n]?.let { " · $it Zeilen" } ?: ""), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ web pages

/** Saved web pages (HTML, MHT): shown offline, scripts off, nothing loaded from the internet. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebFileViewer(file: File, o: Open, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    ViewerScaffold(file.name, "Offline · ohne Skripte", onClose, actions = {
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
            DropdownMenu(menu, { menu = false }) {
                if (!file.extension.lowercase().startsWith("mht")) DropdownMenuItem(text = { Text("Quelltext bearbeiten") }, onClick = { menu = false; o.switchTo(VK.TEXT) })
                DropdownMenuItem(text = { Text("Im Browser öffnen") }, onClick = { menu = false; FileOps.open(ctx, file) })
            }
        }
    }) { m ->
        AndroidView(factory = { c ->
            WebView(c).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = true
                settings.blockNetworkLoads = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                        val u = req.url
                        // links to other saved pages stay here, links to the internet open in the browser
                        if (u.scheme == "file") return false
                        runCatching { c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, u).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        return true
                    }
                }
                loadUrl(Uri.fromFile(file).toString())
            }
        }, modifier = m)
    }
}

// ------------------------------------------------------------------------------------------------ e-mail

/** E-mails saved as .eml or Outlook .msg: sender, recipients, text and attachments. Pictures from the internet are not loaded. */
@Composable
fun MailViewer(file: File, o: Open, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val res = loadResult(file) { Mails.open(file) }
    val mail = res?.getOrNull()
    var plain by remember { mutableStateOf(false) }
    fun saveAtt(a: Attachment, open: Boolean) {
        val name = com.multiapp.data.SafeName.of(a.name, "Anhang")
        if (open) {
            val dir = File(ctx.cacheDir, "mail-att").apply { mkdirs() }
            val f = File(dir, name).apply { writeBytes(a.bytes) }
            o.file(f)
        } else {
            val dest = com.multiapp.data.ArchiveOps.uniqueFile(com.multiapp.data.ArchiveOps.downloads, name)
            runCatching { dest.writeBytes(a.bytes) }.onSuccess { toast(ctx, "Gespeichert unter Download/${dest.name}") }.onFailure { toast(ctx, "Speichern fehlgeschlagen") }
        }
    }
    ViewerScaffold(mail?.subject?.ifBlank { null } ?: file.name, "E-Mail", onClose) { m ->
        when {
            res == null -> Loading(m)
            mail == null -> OpenError(file, errText(res.exceptionOrNull()!!), o, m)
            else -> Column(m) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                    SelectionContainer {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (mail.subject.isNotBlank()) Text(mail.subject, style = MaterialTheme.typography.titleMedium)
                            @Composable fun line(k: String, v: String) { if (v.isNotBlank()) Text("$k: $v", style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis) }
                            line("Von", mail.from); line("An", mail.to); line("Cc", mail.cc); line("Datum", mail.date)
                        }
                    }
                }
                val atts = mail.attachments.filter { it.cid == null || mail.html?.contains("cid:${it.cid}") != true }
                if (atts.isNotEmpty()) LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(atts) { a ->
                        var am by remember { mutableStateOf(false) }
                        Box {
                            AssistChip(onClick = { am = true }, label = { Text("${a.name} · ${fmtSize(a.bytes.size.toLong())}", maxLines = 1) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.InsertDriveFile, null) })
                            DropdownMenu(am, { am = false }) {
                                DropdownMenuItem(text = { Text("Öffnen") }, onClick = { am = false; saveAtt(a, true) })
                                DropdownMenuItem(text = { Text("In Download speichern") }, onClick = { am = false; saveAtt(a, false) })
                            }
                        }
                    }
                }
                if (mail.html != null && mail.text != null) Row(Modifier.padding(horizontal = 12.dp)) {
                    FilterChip(!plain, { plain = false }, { Text("Formatiert") })
                    FilterChip(plain, { plain = true }, { Text("Nur Text") }, Modifier.padding(start = 8.dp))
                }
                HorizontalDivider()
                val html = mail.html
                if (html != null && !plain) {
                    val cids = mail.attachments.filter { it.cid != null }.associateBy { it.cid!! }
                    val page = html.replace(Regex("(?i)cid:([^\"'\\s>)]+)")) { "https://mail.local/cid/" + Uri.encode(it.groupValues[1]) }
                    AndroidView(factory = { c ->
                        WebView(c).apply {
                            settings.javaScriptEnabled = false
                            settings.allowFileAccess = false
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse {
                                    val u = req.url
                                    if (u.host == "mail.local" && u.path?.startsWith("/cid/") == true) {
                                        cids[Uri.decode(u.path!!.removePrefix("/cid/"))]?.let { a -> return WebResourceResponse(a.mime, null, ByteArrayInputStream(a.bytes)) }
                                    }
                                    // no tracking pixels or pictures from the internet
                                    return WebResourceResponse("text/plain", "utf-8", 404, "Blockiert", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                                }
                                override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                                    runCatching { c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, req.url).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                    return true
                                }
                            }
                            loadDataWithBaseURL("https://mail.local/", page, "text/html", "utf-8", null)
                        }
                    }, modifier = Modifier.fillMaxSize())
                } else SelectionContainer {
                    Text(mail.text ?: html?.replace(Regex("<[^>]+>"), " ") ?: "(kein Text)", Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp))
                }
            }
        }
    }
}
