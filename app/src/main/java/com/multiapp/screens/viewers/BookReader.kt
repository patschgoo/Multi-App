package com.multiapp.screens.viewers

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.multiapp.data.FileOps
import com.multiapp.data.Highlight
import com.multiapp.data.Speaker
import com.multiapp.data.Voice
import com.multiapp.data.ReadMark
import com.multiapp.data.ReaderPrefs
import com.multiapp.data.Reading
import com.multiapp.data.formats.Book
import com.multiapp.data.formats.Xml
import com.multiapp.data.formats.resolvePath
import com.multiapp.ui.toast
import java.io.ByteArrayInputStream
import java.io.File

/** Colours of the reading themes: background, text, links. */
private val THEMES = listOf(Triple(0xFFFFFFFF, 0xFF1B1B1F, 0xFF3654C2), Triple(0xFFF4ECD8, 0xFF3B2F1E, 0xFF8A4B12), Triple(0xFF111111, 0xFFD6D6D6, 0xFF8AB4F8))

private fun hex(c: Long) = "#%06X".format(c and 0xFFFFFF)

private fun css(p: ReaderPrefs, day: Boolean): String {
    val (bg, fg, link) = THEMES[p.theme.coerceIn(0, 2)]
    val colours = if (p.theme == 0 && day) "" else "*{color:inherit !important;background-color:transparent !important;border-color:#8886 !important}"
    return """
        html,body{background:${hex(bg)} !important;color:${hex(fg)} !important}
        body{margin:0 !important;padding:20px ${p.margin}px 24px !important;line-height:${p.lineHeight} !important;
             font-family:${if (p.serif) "Georgia,'Noto Serif',serif" else "Roboto,'Noto Sans',sans-serif"} !important;overflow-wrap:break-word;-webkit-text-size-adjust:none}
        p,li,div,blockquote,td{line-height:inherit !important}
        p,li,div,blockquote,td,span,h1,h2,h3,h4,h5,h6{font-family:inherit}
        $colours
        a{color:${hex(link)} !important}
        img,svg,video,image{max-width:100% !important;height:auto !important}
        table{border-collapse:collapse;max-width:100%} td,th{border:1px solid #8886;padding:4px 6px;vertical-align:top}
        pre{white-space:pre-wrap} code{font-size:.92em}
        .slide{border:1px solid #8886;border-radius:12px;padding:4px 14px 12px;margin:14px 0}
        .slideno{font-size:1.05em;opacity:.8}
        .notes{opacity:.75;font-size:.9em;border-top:1px dashed #8886;margin-top:8px;padding-top:6px}
        .ma-next{display:block;margin:36px auto 12px;padding:12px 20px;border-radius:24px;border:1px solid ${hex(link)};color:${hex(link)};background:transparent;font-size:1em}
    """.trimIndent()
}

private fun script(nextTitle: String?) = """
(function(){
  var t=0;
  function h(){return Math.max(1,document.documentElement.scrollHeight-innerHeight);}
  function rep(){MA.pos(document.documentElement.scrollHeight<=innerHeight+2?1:scrollY/h());}
  addEventListener('scroll',function(){clearTimeout(t);t=setTimeout(rep,200);});
  addEventListener('click',function(e){if(e.target.closest&&e.target.closest('a,button'))return;MA.tap(e.clientX/innerWidth);});
  window.maGo=function(f){scrollTo(0,f*h());rep();};
  window.maAnchor=function(a){var e=document.getElementById(a)||document.getElementsByName(a)[0];if(e){e.scrollIntoView();}rep();};
  window.maPage=function(d){
    if(d>0&&scrollY>=h()-2){MA.edge(1);return;}
    if(d<0&&scrollY<=2){MA.edge(-1);return;}
    scrollBy(0,d*(innerHeight-48));
  };
  document.addEventListener('DOMContentLoaded',function(){
    ${if (nextTitle != null) "var b=document.createElement('button');b.className='ma-next';b.textContent=${org.json.JSONObject.quote("Weiter: $nextTitle")};b.onclick=function(){MA.edge(1)};document.body.appendChild(b);" else ""}
    rep();
  });
})();
"""

private fun mime(p: String): String = when (p.substringAfterLast('.').lowercase()) {
    "xhtml", "xht" -> "application/xhtml+xml"
    "html", "htm" -> "text/html"
    "css" -> "text/css"
    "svg" -> "image/svg+xml"
    "jpg", "jpeg" -> "image/jpeg"
    "png" -> "image/png"
    "gif" -> "image/gif"
    "webp" -> "image/webp"
    "ttf" -> "font/ttf"
    "otf" -> "font/otf"
    "woff" -> "font/woff"
    "woff2" -> "font/woff2"
    "js" -> "text/javascript"
    else -> "application/octet-stream"
}

/** Something to run in the page once a chapter has loaded (jump to a search hit). */
private class Js(val code: String)

/**
 * EPUB, MOBI/AZW3, FB2, Markdown, text and office documents: one chapter at a time, with contents, bookmarks, font size,
 * sepia and night; highlights with notes, search through the whole book and reading aloud (reader 3A/4A).
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BookReader(file: File, o: Open, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val res = loadResult(file) { Book.open(file) }
    BackHandler { onClose() }
    val book = res?.getOrNull()
    DisposableEffect(book) { onDispose { book?.close() } }
    if (res == null) { ViewerScaffold(file.name, onBack = onClose) { m -> Loading(m) }; return }
    if (book == null) { ViewerScaffold(file.name, onBack = onClose) { m -> OpenError(file, errText(res.exceptionOrNull()!!), o, m) }; return }
    KeepScreenOn()

    val saved = remember { Reading.get(file) }
    val ext = file.extension.lowercase()
    val isWord = ext in setOf("docx", "odt", "rtf")
    val isSlides = ext in setOf("pptx", "odp")
    val isText = ext in setOf("txt", "md", "markdown")
    val isDoc = isWord || isSlides || isText
    var pageView by remember { mutableStateOf(isWord && com.multiapp.data.Docs.run { load(ctx); user.wordPage }) }
    /** 0 one slide, 1 all slides, 2 full-screen show */
    var slideMode by remember { mutableIntStateOf(if (isSlides) 0 else 1) }
    var slideIdx by remember { mutableIntStateOf(-1) }
    var slideCount by remember { mutableIntStateOf(0) }
    val slideTitles = remember { mutableStateListOf<String>() }
    var pageNo by remember { mutableStateOf(0 to 0) }
    var words by remember { mutableStateOf<Int?>(null) }
    var info by remember { mutableStateOf(isDoc) }
    // read by the WebView's own thread when a chapter is served
    val pageRef = remember { booleanArrayOf(pageView) }
    val shownTitle = remember(book) {
        if (isDoc && (book.title.isBlank() || book.title == file.nameWithoutExtension))
            com.multiapp.data.Docs.tidyName(file.name, if (isText) runCatching { com.multiapp.data.Docs.firstLine(file) }.getOrNull() else null)
        else book.title
    }
    LaunchedEffect(book) {
        if (isDoc) words = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { book.chapters.sumOf { c -> wordCount(String(book.resource(c.path) ?: ByteArray(0), Charsets.UTF_8)) } }.getOrNull()
        }
    }
    var chapter by remember { mutableIntStateOf((saved?.pos ?: 0).coerceIn(0, book.chapters.lastIndex)) }
    var frac by remember { mutableFloatStateOf(saved?.frac ?: 0f) }
    var chrome by remember { mutableStateOf(saved == null || isDoc) }
    var toc by remember { mutableStateOf(false) }
    var looks by remember { mutableStateOf(false) }
    var marksSheet by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf<String?>(null) }
    var hits by remember { mutableStateOf(0 to 0) }
    var bookSearch by remember { mutableStateOf<String?>(null) }
    var hlSheet by remember { mutableStateOf(false) }
    /** the highlight whose small card is open, and the one whose note is being written */
    var hlCard by remember { mutableStateOf<Highlight?>(null) }
    var hlNote by remember { mutableStateOf<Highlight?>(null) }
    var lastColor by remember { mutableIntStateOf(0) }
    // reading aloud: which chapter the player reads; set while a chapter's text is asked for
    remember { Voice.load(ctx) }
    val aloudSrc = remember(file) { "book:" + Reading.key(file) }
    var aloudChapter by remember { mutableIntStateOf(-1) }
    val aloud = remember { BooleanArray(2) } // [0] text asked for, [1] read from the top once the next chapter is there
    val alive = remember { booleanArrayOf(true) }
    var pageLoads by remember { mutableIntStateOf(0) }
    val reading = Speaker.active && (Speaker.source == aloudSrc || Speaker.source == "$aloudSrc#text")
    val prefs = Reading.prefs
    val day = !com.multiapp.ui.isAppDark()
    var web by remember { mutableStateOf<WebView?>(null) }
    // where to go once a chapter has loaded: an anchor or a part of the page
    val pending = remember { arrayOf<Any?>(saved?.frac ?: 0f) }
    Immersive((!chrome && search == null) || slideMode == 2)
    BackHandler(enabled = slideMode == 2) { slideMode = 0; web?.evaluateJavascript("maMode('one')", null) }
    // Back closes the search bar first
    BackHandler(enabled = search != null) { search = null }
    val main = remember { Handler(Looper.getMainLooper()) }

    fun load(i: Int, at: Any? = 0f) {
        val w = web ?: return
        chapter = i.coerceIn(0, book.chapters.lastIndex)
        pending[0] = at
        w.loadUrl("https://book.local/" + book.chapters[chapter].path)
    }
    LaunchedEffect(chapter, frac) { Reading.savePos(file, "book", chapter, frac, book.chapters.size, book.title) }

    fun chapterMarks(i: Int) = Reading.get(file)?.highlights?.filter { it.chapter == i } ?: emptyList()
    fun applyMarks() { web?.evaluateJavascript("window.maMarks&&maMarks(${marksJson(chapterMarks(chapter))})", null) }

    /** Reads the next chapter aloud once it is there; without a web page (rare, e.g. stopped in the background) as plain text. */
    fun nextAloud() {
        if (!alive[0]) { Speaker.stop(); return }
        val next = aloudChapter + 1
        if (next > book.chapters.lastIndex) { Speaker.stop(); return }
        aloud[0] = true; aloud[1] = true
        load(next, 0f)
        main.postDelayed({
            if (aloud[0] && chapter == next && alive[0] && Speaker.active && (Speaker.source == aloudSrc || Speaker.source == "$aloudSrc#text")) {
                aloud[0] = false; aloud[1] = false
                aloudChapter = next
                val t = runCatching { chapterText(book, next) }.getOrDefault("")
                Speaker.read(ctx, t, shownTitle, "$aloudSrc#text", onEnd = { nextAloud() })
            }
        }, 6000)
    }

    /** The page's text came back (MA.aloud): read it from [at]. */
    fun startAloud(text: String, at: Int) {
        if (!aloud[0]) return
        aloud[0] = false
        aloudChapter = chapter
        Speaker.read(ctx, text, shownTitle, aloudSrc, startAt = at, onEnd = { nextAloud() })
    }

    fun toggleAloud() {
        if (reading) { Speaker.stop(); return }
        aloud[0] = true; aloud[1] = false
        web?.evaluateJavascript("window.maText&&maText(false)", null)
    }

    fun newHighlight(sel: Sel, withNote: Boolean) {
        val h = Highlight(chapter = chapter, start = sel.start, end = sel.end, text = sel.text, color = lastColor)
        Reading.putHighlight(file, h, book.title)
        if (withNote) hlNote = h else hlCard = h
    }

    // highlights changed (added, colour, note, removed): draw them again
    LaunchedEffect(Reading.version, pageLoads) { applyMarks() }
    // the sentence being read
    LaunchedEffect(Speaker.index, Speaker.source, Speaker.pieces, pageLoads, aloudChapter, chapter) {
        val p = Speaker.current
        if (Speaker.source == aloudSrc && aloudChapter == chapter && p != null && p.start >= 0) web?.evaluateJavascript("window.maSay&&maSay(${p.start},${p.end})", null)
        else web?.evaluateJavascript("window.maSay&&maSay(-1,-1)", null)
        // read as plain text (no page): remember the place by the sentence
        if (Speaker.source == "$aloudSrc#text" && p != null && aloudChapter >= 0) {
            val len = Speaker.pieces.lastOrNull()?.end?.coerceAtLeast(1) ?: 1
            frac = (p.start.coerceAtLeast(0).toFloat() / len).coerceIn(0f, 1f)
        }
    }
    DisposableEffect(reading) { BookAloud.covering = reading; onDispose { BookAloud.covering = false } }
    DisposableEffect(Unit) { onDispose { alive[0] = false } }
    val marks = remember(Reading.version) { Reading.get(file)?.marks ?: emptyList() }
    val highlights = remember(Reading.version) { Reading.get(file)?.highlights ?: emptyList() }
    val here = marks.firstOrNull { it.pos == chapter && kotlin.math.abs(it.frac - frac) < .02f }

    val (bg, fg, _) = THEMES[prefs.theme.coerceIn(0, 2)]
    Box(Modifier.fillMaxSize().background(Color(bg))) {
        AndroidView(factory = { c ->
            BookWebView(c).apply {
                onPick = { id, json ->
                    val sel = parseSel(json)
                    if (sel == null) toast(ctx, "Nichts ausgewählt")
                    else when (id) {
                        BookWebView.ID_MARK -> newHighlight(sel, withNote = false)
                        BookWebView.ID_NOTE -> newHighlight(sel, withNote = true)
                        else -> lookUp(ctx, sel.text)
                    }
                }
                setBackgroundColor(bg.toInt())
                settings.javaScriptEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.textZoom = prefs.fontSize
                settings.builtInZoomControls = pageView
                settings.displayZoomControls = false
                isVerticalScrollBarEnabled = true
                addJavascriptInterface(object {
                    @JavascriptInterface fun pos(f: Float) { main.post { if (!isSlides || slideMode == 1) frac = f.coerceIn(0f, 1f) } }
                    @JavascriptInterface fun page(k: Int, n: Int) { main.post { pageNo = k to n } }
                    @JavascriptInterface fun slides(json: String) {
                        main.post {
                            val a = runCatching { org.json.JSONArray(json) }.getOrNull() ?: return@post
                            slideTitles.clear(); for (i in 0 until a.length()) slideTitles += a.optString(i)
                            slideCount = a.length()
                            if (slideIdx < 0) slideIdx = if (slideCount > 1) (frac * (slideCount - 1) + .5f).toInt() else 0
                        }
                    }
                    @JavascriptInterface fun slide(i: Int, n: Int) {
                        main.post { slideIdx = i; slideCount = n; if (slideMode != 1) frac = if (n > 1) i.toFloat() / (n - 1) else 0f }
                    }
                    @JavascriptInterface fun tap(x: Float) {
                        main.post {
                            when {
                                isSlides && slideMode != 1 && x < .3f -> evaluateJavascript("maSlide(${slideIdx - 1})", null)
                                isSlides && slideMode != 1 && (x > .7f || slideMode == 2) -> evaluateJavascript("maSlide(${slideIdx + 1})", null)
                                Reading.prefs.tapZones && x < .25f -> evaluateJavascript("maPage(-1)", null)
                                Reading.prefs.tapZones && x > .75f -> evaluateJavascript("maPage(1)", null)
                                else -> chrome = !chrome
                            }
                        }
                    }
                    @JavascriptInterface fun aloud(t: String, at: Int) { main.post { startAloud(t, at) } }
                    @JavascriptInterface fun mark(id: String) {
                        main.post { hlCard = Reading.get(file)?.highlights?.firstOrNull { it.id.toString() == id } }
                    }
                    @JavascriptInterface fun edge(d: Int) {
                        main.post {
                            if (d > 0 && chapter < book.chapters.lastIndex) load(chapter + 1, 0f)
                            else if (d < 0 && chapter > 0) load(chapter - 1, 1f)
                        }
                    }
                }, "MA")
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse {
                        val u = req.url
                        if (u.host != "book.local") return WebResourceResponse("text/plain", "utf-8", 404, "Offline", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                        val path = Uri.decode(u.encodedPath ?: "").trimStart('/')
                        val idx = book.chapters.indexOfFirst { it.path == path }
                        var bytes = book.resource(path) ?: return WebResourceResponse("text/plain", "utf-8", 404, "Fehlt", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                        if (idx >= 0) {
                            val p = Reading.prefs
                            val next = book.chapters.getOrNull(idx + 1)?.title
                            val (pbg, pfg, _) = THEMES[p.theme.coerceIn(0, 2)]
                            val desk = when (p.theme) { 1 -> "#B3A88F"; 2 -> "#000000"; else -> if (day) "#8A8D93" else "#000000" }
                            val extra = when {
                                isWord && pageRef[0] -> "<style>${pageCss(hex(pbg), hex(pfg), desk)}</style><script>//<![CDATA[\n$PAGE_JS\n//]]></script>"
                                isSlides -> "<style>${slideCss(desk)}</style><script>//<![CDATA[\n$SLIDE_JS\n//]]></script>"
                                else -> ""
                            }
                            val inject = "<style id=\"ma-style\">${css(p, day)}</style><script>//<![CDATA[\n${script(next)}\n$MARK_JS\n//]]></script>$extra"
                            var s = String(bytes, Charsets.UTF_8)
                            val head = Regex("<head[^>]*>", RegexOption.IGNORE_CASE).find(s)
                            s = if (head != null) s.substring(0, head.range.last + 1) + inject + s.substring(head.range.last + 1)
                                else Regex("<html[^>]*>", RegexOption.IGNORE_CASE).find(s)?.let { h -> s.substring(0, h.range.last + 1) + "<head>$inject</head>" + s.substring(h.range.last + 1) }
                                    ?: "<html><head>$inject</head><body>$s</body></html>"
                            bytes = s.toByteArray(Charsets.UTF_8)
                        }
                        val type = if (idx >= 0 && !(mime(path) == "application/xhtml+xml" || String(bytes, 0, minOf(bytes.size, 100), Charsets.UTF_8).trimStart().startsWith("<?xml"))) "text/html" else mime(path)
                        return WebResourceResponse(type, "utf-8", ByteArrayInputStream(bytes))
                    }

                    override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                        val u = req.url
                        if (u.host == "book.local") {
                            val cur = book.chapters[chapter].path
                            val path = resolvePath("", Uri.decode(u.encodedPath ?: "").trimStart('/'))
                            val i = book.chapters.indexOfFirst { it.path == path }.takeIf { it >= 0 } ?: book.chapters.indexOfFirst { it.path == resolvePath(cur, path) }
                            if (i >= 0) { if (i == chapter && u.fragment != null) view.evaluateJavascript("maAnchor(${org.json.JSONObject.quote(u.fragment)})", null) else load(i, u.fragment ?: 0f) }
                            return true
                        }
                        // links out of the book open in the browser only when tapped
                        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        return true
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        pageLoads++
                        // reading aloud goes on with this chapter from its start
                        if (aloud[0] && aloud[1]) { aloud[1] = false; view.evaluateJavascript("window.maText&&maText(true)", null) }
                        if (isSlides) {
                            val m = when (slideMode) { 0 -> "one"; 2 -> "show"; else -> "all" }
                            view.evaluateJavascript("maMode('$m')", null)
                            if (slideMode != 1) { view.evaluateJavascript("maSlide(${slideIdx.coerceAtLeast(0)})", null); pending[0] = null; return }
                        }
                        fun go() {
                            when (val at = pending[0]) {
                                is String -> view.evaluateJavascript("maAnchor(${org.json.JSONObject.quote(at)})", null)
                                is Float -> view.evaluateJavascript("maGo($at)", null)
                                is Js -> view.evaluateJavascript(at.code, null)
                            }
                        }
                        go()
                        // pictures can still change the height: once more a moment later
                        view.postDelayed({ go(); pending[0] = null }, 350)
                    }
                }
                web = this
                loadUrl("https://book.local/" + book.chapters[chapter].path)
            }
        }, update = { w -> w.settings.textZoom = prefs.fontSize; w.settings.builtInZoomControls = pageView; w.settings.displayZoomControls = false }, modifier = Modifier.fillMaxSize().then(if (chrome) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier))

        // reapply colours and fonts without losing the place
        LaunchedEffect(prefs.theme, prefs.serif, prefs.lineHeight, prefs.margin, day) {
            web?.evaluateJavascript("(function(){var s=document.getElementById('ma-style');if(s)s.textContent=${org.json.JSONObject.quote(css(prefs, day))};})()", null)
            web?.setBackgroundColor(bg.toInt())
        }

        if ((chrome || search != null) && slideMode != 2) {
            val onBar = Color(fg)
            Surface(color = Color(bg).copy(alpha = .96f), shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.statusBarsPadding()) {
                    Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = onBar) }
                        Column(Modifier.weight(1f)) {
                            Text(shownTitle, color = onBar, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                            val sub = when {
                                isWord && pageView && pageNo.second > 0 -> "Seite ${pageNo.first} von ${pageNo.second}"
                                isSlides && slideMode != 1 && slideCount > 0 -> "Folie ${slideIdx + 1} von $slideCount"
                                book.chapters.size == 1 -> file.name
                                else -> book.chapters[chapter].title
                            }
                            Text(sub, color = onBar.copy(alpha = .7f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (isText) IconButton(onClick = { o.switchTo(VK.TEXT) }) { Icon(Icons.Rounded.Edit, "Bearbeiten", tint = onBar) }
                        IconButton(onClick = { search = if (search == null) "" else null; if (search == null) web?.clearMatches() }) { Icon(Icons.Rounded.Search, "Im Kapitel suchen", tint = onBar) }
                        IconButton(onClick = {
                            val added = Reading.toggleMark(file, "book", ReadMark(chapter, frac, "${book.chapters[chapter].title} · ${(frac * 100).toInt()} %"))
                            toast(ctx, if (added) "Lesezeichen gesetzt" else "Lesezeichen entfernt")
                        }) { Icon(if (here != null) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, "Lesezeichen", tint = onBar) }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr", tint = onBar) }
                            DropdownMenu(menu, { menu = false }) {
                                com.multiapp.ui.MenuLine("Lesezeichen (${marks.size})", Icons.Rounded.Bookmark) { menu = false; marksSheet = true }
                                com.multiapp.ui.MenuLine("Markierungen (${highlights.size})", Icons.Rounded.BorderColor) { menu = false; hlSheet = true }
                                com.multiapp.ui.MenuLine("Im ganzen Buch suchen", Icons.Rounded.Search) { menu = false; bookSearch = search ?: "" }
                                if (file.extension.lowercase() in setOf("txt", "md", "markdown")) com.multiapp.ui.MenuLine("Als Text bearbeiten", Icons.Rounded.Edit) { menu = false; o.switchTo(VK.TEXT) }
                                com.multiapp.ui.MenuLine("Teilen", Icons.Rounded.Share) { menu = false; FileOps.share(ctx, listOf(file)) }
                                com.multiapp.ui.MenuLine("In anderer App öffnen", Icons.AutoMirrored.Rounded.OpenInNew) { menu = false; FileOps.open(ctx, file) }
                            }
                        }
                    }
                    if (isWord || isSlides) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isWord) {
                            listOf("Seite" to true, "Lesen" to false).forEach { (l, v) ->
                                FilterChip(pageView == v, {
                                    if (pageView != v) {
                                        pageView = v; pageRef[0] = v; pageNo = 0 to 0
                                        com.multiapp.data.Docs.change(ctx) { u -> u.copy(wordPage = v) }
                                        pending[0] = frac; web?.reload()
                                    }
                                }, { Text(l) }, Modifier.weight(1f))
                            }
                        } else {
                            listOf("Folie", "Alle", "Vorführen").forEachIndexed { i, l ->
                                FilterChip(slideMode == i, {
                                    slideMode = i
                                    if (i == 2) chrome = false
                                    web?.evaluateJavascript("maMode('${listOf("one", "all", "show")[i]}')", null)
                                }, { Text(l) }, Modifier.weight(1f))
                            }
                        }
                    }
                    if (info && isDoc && search == null) DocInfoCard(
                        title = shownTitle,
                        facts = listOfNotNull(
                            if (isWord && pageView && pageNo.second > 0) "${pageNo.second} ${if (pageNo.second == 1) "Seite" else "Seiten"}" else null,
                            if (isSlides && slideCount > 0) "$slideCount Folien" else null,
                            words?.let { "%,d Wörter".format(java.util.Locale.GERMAN, it) },
                            words?.let { "etwa ${readingMinutes(it)} Min. Lesezeit" },
                            com.multiapp.ui.fmtSize(file.length()),
                        ),
                        last = saved?.takeIf { it.pos > 0 || it.frac > .02f }?.let { s ->
                            val overall = ((s.pos + s.frac) / book.chapters.size.coerceAtLeast(1) * 100).toInt().coerceIn(0, 100)
                            "Zuletzt bei $overall % · " + android.text.format.DateUtils.getRelativeTimeSpanString(s.time, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS)
                        },
                        fg = onBar,
                        onStart = { info = false; if (isSlides && slideMode != 1) web?.evaluateJavascript("maSlide(0)", null) else load(0, 0f) },
                        onClose = { info = false },
                    )
                    search?.let { q ->
                        Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 4.dp)) {
                            // the app's one search field (picked 7A), over the whole width; its ✕ closes the search (second check 23)
                            com.multiapp.ui.SearchBox(q, { v ->
                                search = v
                                web?.setFindListener { a, n, _ -> hits = (if (n > 0) a + 1 else 0) to n }
                                if (v.isBlank()) web?.clearMatches() else web?.findAllAsync(v)
                            }, "Im Kapitel suchen", onSearch = { web?.findNext(true) },
                                suffix = { if (q.isNotBlank()) Text("${hits.first}/${hits.second}") }, outer = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp),
                                trailing = { IconButton(onClick = { search = null; web?.clearMatches() }) { Icon(Icons.Rounded.Close, "Suche schließen") } })
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                if (book.chapters.size > 1) FilterChip(false, { bookSearch = q }, { Text("Ganzes Buch") })
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { web?.findNext(false) }, enabled = hits.second > 0) { Icon(Icons.Rounded.KeyboardArrowUp, "Vorheriger Treffer", tint = onBar.copy(alpha = if (hits.second > 0) 1f else .4f)) }
                                IconButton(onClick = { web?.findNext(true) }, enabled = hits.second > 0) { Icon(Icons.Rounded.KeyboardArrowDown, "Nächster Treffer", tint = onBar.copy(alpha = if (hits.second > 0) 1f else .4f)) }
                            }
                        }
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
        hlCard?.let { h0 ->
            val h = highlights.firstOrNull { it.id == h0.id } ?: h0
            HighlightCard(h,
                onColor = { c -> lastColor = c; Reading.putHighlight(file, h.copy(color = c), book.title) },
                onNote = { hlNote = h; hlCard = null },
                onCopy = { com.multiapp.ui.copyText(ctx, h.text, "Zitat"); hlCard = null },
                onLookUp = { lookUp(ctx, h.text); hlCard = null },
                onDelete = { Reading.removeHighlight(file, h.id); hlCard = null; com.multiapp.ui.Undo.show("Markierung entfernt") { Reading.putHighlight(file, h, book.title) } },
                onClose = { hlCard = null },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp).then(if (!chrome) Modifier.navigationBarsPadding() else Modifier))
        }
        if (reading && slideMode != 2) AloudPanel(book.chapters.getOrNull(aloudChapter.coerceAtLeast(0))?.title ?: "", Color(bg), Color(fg),
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().then(if (!chrome) Modifier.navigationBarsPadding() else Modifier))
        if (isSlides && slideMode == 0 && slideCount > 1) SlideStrip(slideTitles, slideIdx, Color(bg), Color(fg), chrome) { i -> web?.evaluateJavascript("maSlide($i)", null) }
        if (chrome && slideMode != 2) {
            val onBar = Color(fg)
            Surface(color = Color(bg).copy(alpha = .96f), shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.navigationBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp)) {
                    val overall = ((chapter + frac) / book.chapters.size).coerceIn(0f, 1f)
                    LinearProgressIndicator(progress = { overall }, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                        IconButton(enabled = chapter > 0, onClick = { load(chapter - 1, 0f) }) { Icon(Icons.Rounded.ChevronLeft, "Voriges Kapitel", tint = onBar) }
                        IconButton(onClick = { toc = true }) { Icon(Icons.AutoMirrored.Rounded.List, "Inhalt", tint = onBar) }
                        // ▶ „Vorlesen“ (only when switched on in Einstellungen › Sprache und Vorlesen)
                        if (Voice.readAloud) IconButton(onClick = { toggleAloud() }) {
                            Icon(Icons.Rounded.RecordVoiceOver, if (reading) "Vorlesen beenden" else "Vorlesen", tint = if (reading) MaterialTheme.colorScheme.primary else onBar)
                        }
                        Text("${(overall * 100).toInt()} % · ${chapter + 1}/${book.chapters.size}", color = onBar, fontSize = 13.sp)
                        IconButton(onClick = { looks = true }) { Icon(Icons.Rounded.FormatSize, "Schrift und Farben", tint = onBar) }
                        IconButton(enabled = chapter < book.chapters.lastIndex, onClick = { load(chapter + 1, 0f) }) { Icon(Icons.Rounded.ChevronRight, "Nächstes Kapitel", tint = onBar) }
                    }
                }
            }
        }
        }
    }

    if (toc) com.multiapp.ui.AppSheet(onDismissRequest = { toc = false }) {
        Text("Inhalt", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp))
        if (book.author.isNotBlank()) Text(book.author, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp))
        LazyColumn(Modifier.padding(bottom = 24.dp)) {
            itemsIndexed(book.toc) { _, t ->
                val cur = t.chapter == chapter
                Text(t.title, Modifier.fillMaxWidth().clickable { toc = false; load(t.chapter, t.anchor ?: 0f) }
                    .padding(start = (20 + t.depth * 16).dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
                    fontWeight = if (cur) FontWeight.Bold else FontWeight.Normal, color = if (cur) MaterialTheme.colorScheme.primary else Color.Unspecified)
            }
        }
    }
    if (looks) com.multiapp.ui.AppSheet(onDismissRequest = { looks = false }) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Schrift und Farben", style = MaterialTheme.typography.titleLarge)
            Text("Schriftgröße ${prefs.fontSize} %")
            Slider(prefs.fontSize.toFloat(), { Reading.changePrefs(Reading.prefs.copy(fontSize = (it / 5).toInt() * 5)) }, valueRange = 70f..250f)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Tag", "Sepia", "Nacht").forEachIndexed { i, l -> FilterChip(prefs.theme == i, { Reading.changePrefs(Reading.prefs.copy(theme = i)) }, { Text(l) }, Modifier.weight(1f)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(prefs.serif, { Reading.changePrefs(Reading.prefs.copy(serif = true)) }, { Text("Mit Serifen") }, Modifier.weight(1f))
                FilterChip(!prefs.serif, { Reading.changePrefs(Reading.prefs.copy(serif = false)) }, { Text("Ohne Serifen") }, Modifier.weight(1f))
            }
            Text("Zeilenabstand %.1f".format(prefs.lineHeight))
            Slider(prefs.lineHeight, { Reading.changePrefs(Reading.prefs.copy(lineHeight = (it * 10).toInt() / 10f)) }, valueRange = 1.1f..2.2f)
            Text("Rand ${prefs.margin} dp")
            Slider(prefs.margin.toFloat(), { Reading.changePrefs(Reading.prefs.copy(margin = it.toInt())) }, valueRange = 0f..48f)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tippen am Rand blättert", Modifier.weight(1f))
                Switch(prefs.tapZones, { Reading.changePrefs(Reading.prefs.copy(tapZones = it)) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Bildschirm bleibt an", Modifier.weight(1f))
                Switch(prefs.keepScreenOn, { Reading.changePrefs(Reading.prefs.copy(keepScreenOn = it)) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("„Weiterlesen“ auf der Heute-Karte", Modifier.weight(1f))
                Switch(prefs.onToday, { Reading.changePrefs(Reading.prefs.copy(onToday = it)) })
            }
        }
    }
    if (marksSheet) MarksSheet(marks, { "Kapitel ${it.pos + 1}" }, onPick = { m -> marksSheet = false; load(m.pos, m.frac) }, onDelete = { Reading.removeMark(file, "book", it) }) { marksSheet = false }
    if (hlSheet) HighlightsSheet(book, highlights,
        onPick = { h ->
            hlSheet = false
            val jump = "window.maMarks&&maMarks(${marksJson(chapterMarks(h.chapter))});window.maShowMark&&maShowMark('${h.id}')"
            if (h.chapter == chapter) web?.evaluateJavascript(jump, null) else load(h.chapter, Js(jump))
        },
        onEdit = { h -> hlSheet = false; hlNote = h },
        onDelete = { h -> Reading.removeHighlight(file, h.id); com.multiapp.ui.Undo.show("Markierung entfernt") { Reading.putHighlight(file, h, book.title) } },
        onExport = { hlSheet = false; exportHighlights(ctx, book, shownTitle, highlights) },
    ) { hlSheet = false }
    hlNote?.let { h ->
        HighlightNoteDialog(h, onSave = { t -> Reading.putHighlight(file, h.copy(note = t), book.title); hlNote = null; if (t.isNotBlank()) toast(ctx, "Notiz gespeichert") }) { hlNote = null }
    }
    bookSearch?.let { start ->
        BookSearchSheet(book, start, onPick = { hit, q ->
            bookSearch = null
            val jump = "window.maFind&&maFind(${org.json.JSONObject.quote(q)},${hit.nth})"
            if (hit.chapter == chapter) web?.evaluateJavascript(jump, null) else load(hit.chapter, Js(jump))
        }) { bookSearch = null }
    }
}
