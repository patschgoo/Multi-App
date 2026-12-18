package com.multiapp.screens.viewers

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.multiapp.data.FileOps
import com.multiapp.data.ReadMark
import com.multiapp.data.Reading
import com.multiapp.ui.toast
import java.io.ByteArrayInputStream
import java.io.File

/** DjVu (scanned books): rendered by djvu-rs, a WebAssembly decoder that ships with the app and runs offline. */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DjvuReader(file: File, o: Open, onClose: () -> Unit) {
    val ctx = LocalContext.current
    BackHandler { onClose() }
    KeepScreenOn()
    val saved = remember { Reading.get(file) }
    var count by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(saved?.pos ?: 0) }
    var error by remember { mutableStateOf<String?>(null) }
    var chrome by remember { mutableStateOf(true) }
    var night by remember { mutableStateOf(Reading.prefs.theme == 2) }
    var menu by remember { mutableStateOf(false) }
    var marksSheet by remember { mutableStateOf(false) }
    var searchSheet by remember { mutableStateOf(false) }
    var hits by remember { mutableStateOf<List<Pair<Int, String>>?>(null) }
    var web by remember { mutableStateOf<WebView?>(null) }
    val main = remember { Handler(Looper.getMainLooper()) }
    LaunchedEffect(page, count) { if (count > 0) Reading.savePos(file, "djvu", page, 0f, count) }
    LaunchedEffect(night) { web?.evaluateJavascript("window.maNight&&maNight($night)", null) }
    val marks = remember(Reading.version) { Reading.get(file)?.marks ?: emptyList() }
    Immersive(!chrome)
    if (error != null) { ViewerScaffold(file.name, onBack = onClose) { m -> OpenError(file, "Die DjVu-Datei kann nicht gelesen werden.", o, m) }; return }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { c ->
            WebView(c).apply {
                settings.javaScriptEnabled = true
                settings.allowFileAccess = false
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.useWideViewPort = true
                setBackgroundColor(0xFF6B6B6B.toInt())
                addJavascriptInterface(object {
                    @JavascriptInterface fun count(n: Int) { main.post { count = n } }
                    @JavascriptInterface fun page(i: Int) { main.post { page = i } }
                    @JavascriptInterface fun tap() { main.post { chrome = !chrome } }
                    @JavascriptInterface fun error(s: String) { main.post { error = s } }
                    @JavascriptInterface fun hits(json: String) {
                        val a = runCatching { org.json.JSONArray(json) }.getOrNull()
                        val l = a?.let { (0 until it.length()).map { k -> it.getJSONArray(k).let { x -> x.getInt(0) to x.getString(1) } } } ?: emptyList()
                        main.post { hits = l }
                    }
                }, "MA")
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse {
                        val u = req.url
                        val empty = WebResourceResponse("text/plain", "utf-8", 404, "Offline", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                        if (u.host != "app.local") return empty
                        val p = u.path ?: return empty
                        if (p == "/file") return WebResourceResponse("application/octet-stream", null, file.inputStream().buffered())
                        if (!p.startsWith("/djvu/") || p.contains("..")) return empty
                        val type = when { p.endsWith(".js") -> "text/javascript"; p.endsWith(".wasm") -> "application/wasm"; p.endsWith(".html") -> "text/html"; else -> "application/octet-stream" }
                        return runCatching { WebResourceResponse(type, "utf-8", 200, "OK", mapOf("Access-Control-Allow-Origin" to "*"), c.assets.open(p.removePrefix("/"))) }.getOrDefault(empty)
                    }
                    override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest) = true
                }
                web = this
                loadUrl("https://app.local/djvu/viewer.html?page=${saved?.pos ?: 0}&night=${if (night) 1 else 0}")
            }
        }, modifier = Modifier.fillMaxSize())

        if (chrome) Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = .96f), shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") }
                Column(Modifier.weight(1f)) {
                    Text(file.nameWithoutExtension, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (count == 0) "Wird geöffnet …" else "Seite ${page + 1} von $count", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(enabled = count > 0, onClick = { searchSheet = true }) { Icon(Icons.Rounded.Search, "Suchen") }
                IconButton(enabled = count > 0, onClick = {
                    val added = Reading.toggleMark(file, "djvu", ReadMark(page, 0f, "Seite ${page + 1}"))
                    toast(ctx, if (added) "Lesezeichen gesetzt" else "Lesezeichen entfernt")
                }) { Icon(if (marks.any { it.pos == page }) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, "Lesezeichen") }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("Lesezeichen (${marks.size})") }, onClick = { menu = false; marksSheet = true })
                        DropdownMenuItem(text = { Text(if (night) "Nachtmodus aus" else "Nachtmodus") }, onClick = { menu = false; night = !night })
                        DropdownMenuItem(text = { Text("In anderer App öffnen") }, onClick = { menu = false; FileOps.open(ctx, file) })
                    }
                }
            }
        }
    }
    if (marksSheet) MarksSheet(marks, { "Seite ${it.pos + 1}" }, onPick = { m -> marksSheet = false; web?.evaluateJavascript("maGo(${m.pos})", null) },
        onDelete = { Reading.removeMark(file, "djvu", it) }) { marksSheet = false }
    if (searchSheet) ModalBottomSheet(onDismissRequest = { searchSheet = false }) {
        var q by remember { mutableStateOf("") }
        Column(Modifier.padding(horizontal = 20.dp)) {
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Im Text der Seiten suchen") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (q.isNotBlank()) { hits = null; web?.evaluateJavascript("maFind(${org.json.JSONObject.quote(q.trim())})", null) } }))
            when (val h = hits) {
                null -> {}
                else -> Text(if (h.isEmpty()) "Nichts gefunden (manche DjVu-Dateien haben keinen Text)." else "${h.size} Treffer",
                    style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 8.dp))
            }
        }
        LazyColumn(Modifier.padding(bottom = 24.dp)) {
            items(hits ?: emptyList()) { (p, s) ->
                Column(Modifier.fillMaxWidth().clickable { searchSheet = false; web?.evaluateJavascript("maGo($p)", null) }.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text("Seite ${p + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text("… $s …", maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
