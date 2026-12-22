package com.multiapp.screens

import com.multiapp.ui.anz

import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Wallpaper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.Conflict
import com.multiapp.data.FileOps
import com.multiapp.data.Kind
import com.multiapp.data.Music
import com.multiapp.ui.fmtSize
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Text files the built-in editor opens. */
val TEXT_EXT = setOf("txt", "log", "json", "csv", "md", "xml", "ini", "cfg", "conf", "yml", "yaml", "properties", "srt", "html", "css", "js", "kt", "java", "py", "sh", "gradle", "toml")

/** Which built-in viewer fits [f]: "image", "text", "audio" or null (open in another app). */
fun ownViewer(f: File): String? = when {
    !com.multiapp.data.Store.prefs.ownViewers -> null
    FileOps.kind(f) == Kind.IMAGE && f.extension.lowercase() != "heic" -> "image"
    FileOps.kind(f) == Kind.AUDIO -> "audio"
    f.extension.lowercase() in TEXT_EXT && f.length() < 5_000_000 -> "text"
    else -> null
}

private fun decode(f: File, max: Int = 2048): Bitmap? = runCatching {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.absolutePath, o)
    var s = 1
    while (o.outWidth / s > max || o.outHeight / s > max) s *= 2
    BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = s })
}.getOrNull()

// ------------------------------------------------------------------------------------------------ pictures

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageViewer(start: File, onClose: (changed: Boolean) -> Unit) {
    val ctx = LocalContext.current
    val files = remember(start) {
        mutableStateListOf<File>().apply {
            addAll(start.parentFile?.listFiles()?.filter { it.isFile && FileOps.kind(it) == Kind.IMAGE && !it.name.startsWith(".") }
                ?.sortedBy { it.name.lowercase() } ?: listOf(start))
        }
    }
    val pager = rememberPagerState(files.indexOf(start).coerceAtLeast(0)) { files.size }
    var chrome by remember { mutableStateOf(true) }
    var slideshow by remember { mutableStateOf(false) }
    var changed by remember { mutableStateOf(false) }
    var rotation by remember { mutableStateOf(mapOf<Int, Float>()) }
    var menu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    BackHandler { onClose(changed) }
    LaunchedEffect(slideshow) {
        while (slideshow) { delay(3000); if (files.isNotEmpty()) pager.animateScrollToPage((pager.currentPage + 1) % files.size) }
    }
    if (files.isEmpty()) { LaunchedEffect(Unit) { onClose(true) }; return }
    val cur = files.getOrNull(pager.currentPage) ?: files.first()

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { files.getOrNull(it)?.absolutePath ?: it }) { page ->
            val f = files[page]
            // still pictures (also HEIC, AVIF, SVG, RAW previews) or animated GIF/WebP
            val img by produceState<Any?>(null, f) {
                value = withContext(Dispatchers.IO) { com.multiapp.data.formats.Images.animated(f) ?: com.multiapp.data.formats.Images.decode(f) }
            }
            val bmp = img as? Bitmap
            var scale by remember(f) { mutableFloatStateOf(1f) }
            var ox by remember(f) { mutableFloatStateOf(0f) }
            var oy by remember(f) { mutableFloatStateOf(0f) }
            var box by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
            val imgNow by androidx.compose.runtime.rememberUpdatedState(img)
            val turnNow by androidx.compose.runtime.rememberUpdatedState(rotation[page] ?: 0f)
            // the picture as drawn at 1× (fitted, turned), to keep its edges at the screen border while zoomed (picked 7B)
            fun fitted(): androidx.compose.ui.geometry.Size {
                val full = androidx.compose.ui.geometry.Size(box.width.toFloat(), box.height.toFloat())
                val (w, h) = when (val i = imgNow) {
                    is Bitmap -> i.width to i.height
                    is android.graphics.drawable.Drawable -> i.intrinsicWidth to i.intrinsicHeight
                    else -> return full
                }
                if (box.width == 0 || box.height == 0 || w <= 0 || h <= 0) return full
                val k = minOf(box.width.toFloat() / w, box.height.toFloat() / h)
                val turned = ((turnNow / 90f).toInt() % 2) != 0
                return if (turned) androidx.compose.ui.geometry.Size(h * k, w * k) else androidx.compose.ui.geometry.Size(w * k, h * k)
            }
            fun clamp() {
                val fz = fitted()
                val mx = ((fz.width * scale - box.width) / 2f).coerceAtLeast(0f)
                val my = ((fz.height * scale - box.height) / 2f).coerceAtLeast(0f)
                ox = ox.coerceIn(-mx, mx); oy = oy.coerceIn(-my, my)
            }
            fun zoomAt(z: Float, c: androidx.compose.ui.geometry.Offset) {
                val ns = (scale * z).coerceIn(.7f, 8f)
                val cx = c.x - box.width / 2f; val cy = c.y - box.height / 2f
                ox = cx - (cx - ox) * (ns / scale); oy = cy - (cy - oy) * (ns / scale)
                scale = ns
                if (scale >= 1f) clamp()
            }
            fun toFit(ms: Int) {
                val s0 = scale; val x0 = ox; val y0 = oy
                scope.launch {
                    androidx.compose.animation.core.animate(0f, 1f, animationSpec = androidx.compose.animation.core.tween(ms)) { t, _ ->
                        scale = s0 + (1f - s0) * t; ox = x0 * (1f - t); oy = y0 * (1f - t)
                    }
                }
            }
            fun settle() { if (scale >= 1f) clamp() else toFit(180) }
            Box(Modifier.fillMaxSize().onSizeChanged { box = it }
                .pointerInput(f) { detectTapGestures(onTap = { chrome = !chrome }, onDoubleTap = { p -> if (scale > 1f) toFit(200) else zoomAt(2f, p) }) }
                .then(if (scale > 1f) Modifier.pointerInput(f, true) {
                    // zoomed: one finger moves the picture (up to its edges), two fingers zoom where they are
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val e = awaitPointerEvent()
                            val z = e.calculateZoom(); val pan = e.calculatePan()
                            if (z != 1f) zoomAt(z, e.calculateCentroid(useCurrent = false))
                            if (pan != androidx.compose.ui.geometry.Offset.Zero) { ox += pan.x; oy += pan.y; if (scale >= 1f) clamp() }
                            e.changes.forEach { if (it.positionChanged()) it.consume() }
                        } while (e.changes.any { it.pressed })
                        settle()
                    }
                } else Modifier.pointerInput(f, false) {
                    // not zoomed: only pinching is taken, so a swipe still turns the page
                    awaitEachGesture2(onZoom = { z, c -> zoomAt(z, c) }, onEnd = { settle() })
                }), contentAlignment = Alignment.Center) {
                bmp?.let {
                    Image(it.asImageBitmap(), f.name, Modifier.fillMaxSize().graphicsLayer {
                        scaleX = scale; scaleY = scale; translationX = ox; translationY = oy; rotationZ = rotation[page] ?: 0f
                    }, contentScale = ContentScale.Fit)
                }
                (img as? android.graphics.drawable.AnimatedImageDrawable)?.let { d ->
                    androidx.compose.ui.viewinterop.AndroidView(factory = { c ->
                        android.widget.ImageView(c).apply { scaleType = android.widget.ImageView.ScaleType.FIT_CENTER; setImageDrawable(d); d.start() }
                    }, modifier = Modifier.fillMaxSize().graphicsLayer {
                        scaleX = scale; scaleY = scale; translationX = ox; translationY = oy; rotationZ = rotation[page] ?: 0f
                    })
                }
                if (img == null) androidx.compose.material3.CircularProgressIndicator(color = Color.White.copy(alpha = .6f))
            }
        }
        if (chrome) {
            Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = .55f)).statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onClose(changed) }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(cur.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${pager.currentPage + 1} von ${files.size} · ${fmtSize(cur.length())}", color = Color.White.copy(alpha = .7f), fontSize = 12.sp)
                }
                IconButton(onClick = { slideshow = !slideshow; chrome = !slideshow }) { Icon(Icons.Rounded.Slideshow, "Diashow", tint = if (slideshow) MaterialTheme.colorScheme.primary else Color.White) }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr", tint = Color.White) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Wallpaper, null) }, text = { Text("Als Hintergrund / Kontaktbild …") }, onClick = {
                            menu = false
                            runCatching {
                                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_ATTACH_DATA).setDataAndType(FileOps.uri(ctx, cur), "image/*")
                                    .putExtra("mimeType", "image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Bild verwenden als"))
                            }
                        })
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.OpenInNew, null) }, text = { Text("In anderer App öffnen") }, onClick = { menu = false; FileOps.open(ctx, cur) })
                    }
                }
            }
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = .55f)).navigationBarsPadding().padding(6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly) {
                IconButton(onClick = { FileOps.share(ctx, listOf(cur)) }) { Icon(Icons.Rounded.Share, "Teilen", tint = Color.White) }
                IconButton(onClick = { val p = pager.currentPage; rotation = rotation + (p to ((rotation[p] ?: 0f) + 90f) % 360f) }) {
                    Icon(Icons.Rounded.RotateRight, "Drehen", tint = Color.White)
                }
                IconButton(onClick = {
                    // like every Dateien delete: no question, „Rückgängig“ instead (picked 9A)
                    val f = cur; val at = files.indexOf(f)
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { FileOps.moveToTrash(ctx, f) }
                        if (!ok) { toast(ctx, "Konnte nicht in den Papierkorb legen"); return@launch }
                        files.remove(f); changed = true
                        com.multiapp.ui.Undo.show("In den Papierkorb gelegt") {
                            scope.launch {
                                withContext(Dispatchers.IO) { com.multiapp.data.FileTrash.restorePaths(ctx, listOf(f.absolutePath)) }
                                if (f.exists() && f !in files) files.add(at.coerceIn(0, files.size), f)
                            }
                        }
                    }
                }) { Icon(Icons.Rounded.Delete, "In den Papierkorb", tint = Color.White) }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ text

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextEditor(file: File, onRead: (() -> Unit)? = null, onClose: (changed: Boolean) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf<String?>(null) }
    var value by remember { mutableStateOf(TextFieldValue("")) }
    var savedText by remember { mutableStateOf("") }
    val undo = remember { mutableStateListOf<TextFieldValue>() }
    val redo = remember { mutableStateListOf<TextFieldValue>() }
    var lastSnap by remember { mutableStateOf("") }
    var search by remember { mutableStateOf<String?>(null) }
    var hit by remember { mutableIntStateOf(0) }
    var ask by remember { mutableStateOf(false) }
    var wrap by remember { mutableStateOf(true) }
    // the file's own encoding (UTF-8, UTF-16 or Windows-1252), so saving keeps umlauts intact
    var codec by remember { mutableStateOf<com.multiapp.data.TextCodec.Decoded?>(null) }
    // a file that can't be read is never shown as empty (saving would overwrite it): error + "Erneut versuchen"
    var readError by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(file, attempt) {
        readError = null
        val r = withContext(Dispatchers.IO) { runCatching { com.multiapp.data.TextCodec.decode(file.readBytes()) } }
        val d = r.getOrNull()
        if (d == null) { readError = com.multiapp.data.ErrorText.of(r.exceptionOrNull()); return@LaunchedEffect }
        val t = d.text
        codec = d; loaded = t; savedText = t; lastSnap = t; value = TextFieldValue(t)
    }
    LaunchedEffect(value.text) {
        delay(700)
        if (loaded != null && value.text != lastSnap) {
            undo.add(TextFieldValue(lastSnap)); redo.clear(); lastSnap = value.text
            // bounded undo: at most 100 steps and about 4 million characters in all (large files)
            while (undo.size > 100 || (undo.size > 1 && undo.sumOf { it.text.length } > 4_000_000)) undo.removeAt(0)
        }
    }
    val dirty = loaded != null && value.text != savedText
    // „Speichern unter“ for a file whose own place can't be written: text, bytes, what comes after
    var pending by remember { mutableStateOf<Triple<String, ByteArray, () -> Unit>?>(null) }
    val saveAs = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/plain")) { u ->
        val (t, bytes, then) = pending ?: return@rememberLauncherForActivityResult
        pending = null
        if (u == null) { toast(ctx, "Nicht gespeichert"); return@rememberLauncherForActivityResult }
        scope.launch {
            if (withContext(Dispatchers.IO) { com.multiapp.data.EditBack.write(ctx, u, bytes) }) {
                com.multiapp.data.EditBack.moveTo(file, u)
                savedText = t; toast(ctx, "Gespeichert"); then()
            } else toast(ctx, "Speichern fehlgeschlagen")
        }
    }
    fun save(then: () -> Unit = {}) {
        val t = value.text
        scope.launch {
            val d = codec ?: com.multiapp.data.TextCodec.decode(ByteArray(0))
            val r = withContext(Dispatchers.IO) {
                runCatching { com.multiapp.data.TextCodec.encode(t, d).also { (bytes, _) -> com.multiapp.data.TextCodec.writeAtomically(file, bytes) } }.getOrNull()
            }
            // opened from another app: into the real file too; when that isn't allowed, ask where to save (second check 2A)
            if (r != null && com.multiapp.data.EditBack.isCopy(file) && !withContext(Dispatchers.IO) { com.multiapp.data.EditBack.push(ctx, file, r.first) }) {
                pending = Triple(t, r.first, then)
                toast(ctx, "Hier lässt sich die Datei nicht ändern. Bitte wählen, wo sie gespeichert wird.")
                runCatching { saveAs.launch(file.name) }.onFailure { toast(ctx, "Speichern fehlgeschlagen") }
                return@launch
            }
            if (r != null) {
                savedText = t
                if (r.second != d.charset) { codec = com.multiapp.data.TextCodec.decode(r.first); toast(ctx, "Gespeichert (als UTF-8, weil neue Zeichen nicht in die alte Kodierung passen)") }
                else toast(ctx, "Gespeichert")
                then()
            } else toast(ctx, "Speichern fehlgeschlagen")
        }
    }
    BackHandler { if (search != null) search = null else if (dirty) ask = true else onClose(false) }
    val q = search.orEmpty()
    val hits = remember(value.text, q) {
        if (q.isBlank()) emptyList() else Regex(Regex.escape(q), RegexOption.IGNORE_CASE).findAll(value.text).map { it.range }.toList()
    }
    fun jump(i: Int) {
        if (hits.isEmpty()) return
        hit = ((i % hits.size) + hits.size) % hits.size
        value = value.copy(selection = TextRange(hits[hit].first, hits[hit].last + 1))
    }
    val hlColor = MaterialTheme.colorScheme.tertiaryContainer
    // colours for JSON, XML/HTML and log files (only for files up to ~300 KB, so typing stays fast)
    val syntax = remember(file, value.text.length > 300_000) { if (value.text.length > 300_000) null else com.multiapp.screens.viewers.Syntax.kind(file) }
    val hl = com.multiapp.screens.viewers.Syntax.palette(com.multiapp.ui.isAppDark())
    // „Vorlesen“: the sentence being read is marked too
    val readRange = com.multiapp.data.Speaker.highlight("file:${file.path}")
    val readColor = MaterialTheme.colorScheme.secondaryContainer
    Scaffold(topBar = {
        TopAppBar(
            title = { Column { com.multiapp.ui.TitleText(file.name); if (dirty) Text("Nicht gespeichert", fontSize = 12.sp, color = MaterialTheme.colorScheme.error) } },
            navigationIcon = { IconButton(onClick = { if (dirty) ask = true else onClose(false) }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") } },
            actions = {
                IconButton(enabled = undo.isNotEmpty(), onClick = { redo.add(value); val p = undo.removeAt(undo.lastIndex); lastSnap = p.text; value = p }) { Icon(Icons.AutoMirrored.Rounded.Undo, "Rückgängig") }
                IconButton(enabled = redo.isNotEmpty(), onClick = { undo.add(value); val p = redo.removeAt(redo.lastIndex); lastSnap = p.text; value = p }) { Icon(Icons.AutoMirrored.Rounded.Redo, "Wiederholen") }
                IconButton(onClick = { search = if (search == null) "" else null }) { Icon(Icons.Rounded.Search, "Suchen") }
                IconButton(enabled = dirty, onClick = { save() }) { Icon(Icons.Rounded.Save, "Speichern") }
                Box {
                    var m by remember { mutableStateOf(false) }
                    IconButton(onClick = { m = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                    DropdownMenu(m, { m = false }) {
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.FormatListNumbered, null) }, text = { Text(if (wrap) "Zeilennummern (ohne Umbruch)" else "Zeilen umbrechen") }, onClick = { m = false; wrap = !wrap })
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.OpenInNew, null) }, text = { Text("In anderer App öffnen") }, onClick = { m = false; FileOps.open(ctx, file) })
                        if (onRead != null && !dirty && file.extension.lowercase() in setOf("txt", "md", "markdown"))
                            DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.AutoStories, null) }, text = { Text("Im Lesemodus öffnen") }, onClick = { m = false; onRead() })
                        if (file.extension.lowercase() == "json") DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.DataObject, null) }, text = { Text("JSON übersichtlich formatieren") }, onClick = {
                            m = false
                            val t = value.text.trim()
                            runCatching { if (t.startsWith("[")) org.json.JSONArray(t).toString(2) else org.json.JSONObject(t).toString(2) }
                                .onSuccess { value = TextFieldValue(it.replace("\\/", "/")) }.onFailure { toast(ctx, "Kein gültiges JSON: ${it.message ?: ""}") }
                        })
                        if (com.multiapp.data.Voice.readAloud) {
                            val reading = com.multiapp.data.Speaker.active && com.multiapp.data.Speaker.source == "file:${file.path}"
                            DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.RecordVoiceOver, null) }, text = { Text(if (reading) "Vorlesen beenden" else "Vorlesen") }, onClick = {
                                m = false
                                if (reading) com.multiapp.data.Speaker.stop() else com.multiapp.data.Speaker.read(ctx, value.text, file.name, "file:${file.path}")
                            })
                        }
                    }
                }
            },
        )
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().imePadding()) {
            search?.let { s ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    // the app's one search field (picked 7A), with the hit count at its end
                    com.multiapp.ui.SearchBox(s, { search = it; hit = 0 }, "Suchen", Modifier.weight(1f), onSearch = { jump(hit + 1) },
                        suffix = { Text(if (hits.isEmpty()) "0" else "${hit + 1}/${hits.size}") },
                        outer = androidx.compose.foundation.layout.PaddingValues(start = 6.dp, top = 4.dp, bottom = 4.dp))
                    IconButton(onClick = { jump(hit - 1) }) { Icon(Icons.Rounded.KeyboardArrowUp, "Vorheriger") }
                    IconButton(onClick = { jump(hit + 1) }) { Icon(Icons.Rounded.KeyboardArrowDown, "Nächster") }
                }
            }
            readError?.let { err ->
                Column(Modifier.padding(20.dp)) {
                    Text("Die Datei konnte nicht gelesen werden.", style = MaterialTheme.typography.titleMedium)
                    Text(err, Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    androidx.compose.material3.Button(onClick = { attempt++ }, modifier = Modifier.padding(top = 12.dp)) { Text("Erneut versuchen") }
                }
                return@Column
            }
            if (loaded == null) { Text("Lädt …", Modifier.padding(20.dp)); return@Column }
            val lines = value.text.count { it == '\n' } + 1
            val style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurface)
            val vs = rememberScrollState()
            Row(Modifier.fillMaxSize().verticalScroll(vs)) {
                // line numbers (exact when lines don't wrap; with wrapping they mark where each line starts)
                if (!wrap) Text((1..lines).joinToString("\n"), style = style.copy(color = MaterialTheme.colorScheme.outline, fontSize = 12.sp),
                    modifier = Modifier.padding(start = 6.dp, end = 8.dp, top = 8.dp))
                val hs = rememberScrollState()
                BasicTextField(value = value, onValueChange = { value = it },
                    modifier = Modifier.weight(1f).padding(8.dp).then(if (!wrap) Modifier.horizontalScroll(hs) else Modifier),
                    textStyle = style, cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                    visualTransformation = androidx.compose.ui.text.input.VisualTransformation { t: AnnotatedString ->
                        if (hits.isEmpty() && readRange == null && syntax == null) TransformedText(t, OffsetMapping.Identity)
                        else TransformedText(buildAnnotatedString {
                            append(t)
                            syntax?.let { h -> com.multiapp.screens.viewers.Syntax.spans(h, t.text, hl).forEach { (st, r) -> addStyle(st, r.first, r.last + 1) } }
                            readRange?.let { r -> if (r.last < t.length) addStyle(SpanStyle(background = readColor), r.first, r.last + 1) }
                            hits.forEach { r -> if (r.last < t.length) addStyle(SpanStyle(background = hlColor), r.first, r.last + 1) }
                        }, OffsetMapping.Identity)
                    })
            }
        }
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text("Änderungen speichern?") },
        text = { Text("„${file.name}“ wurde geändert.") },
        confirmButton = { TextButton(onClick = { ask = false; save { onClose(true) } }) { Text("Speichern") } },
        dismissButton = { Row {
            TextButton(onClick = { ask = false; onClose(false) }) { Text("Verwerfen") }
            TextButton(onClick = { ask = false }) { Text("Abbrechen") }
        } },
    )
}

// ------------------------------------------------------------------------------------------------ music

/** Small player shown at the bottom of Dateien while music plays. */
@Composable
fun MusicBar() = MiniPlayer()


// ------------------------------------------------------------------------------------------------ copy conflicts

/** Asks what to do with each name that already exists; "Für alle" applies the choice to the rest. */
@Composable
fun ConflictDialog(conflicts: List<File>, dir: File, onCancel: () -> Unit, onDone: (Map<String, Conflict>) -> Unit) {
    var i by remember { mutableIntStateOf(0) }
    var all by remember { mutableStateOf(false) }
    val chosen = remember { mutableMapOf<String, Conflict>() }
    val f = conflicts.getOrNull(i) ?: return
    val existing = File(dir, f.name)
    val fmt = remember { DateTimeFormatter.ofPattern("d.M.yyyy HH:mm", Locale.GERMAN) }
    fun info(x: File) = (if (x.isDirectory) "Ordner" else fmtSize(x.length())) + " · " +
        Instant.ofEpochMilli(x.lastModified()).atZone(ZoneId.systemDefault()).format(fmt)
    fun pick(c: Conflict) {
        if (all) conflicts.drop(i).forEach { chosen[it.name] = c } else chosen[f.name] = c
        if (all || i >= conflicts.lastIndex) onDone(chosen.toMap()) else i++
    }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("„${f.name}“ gibt es schon") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Neu: ${info(f)}", style = MaterialTheme.typography.bodySmall)
                Text("Vorhanden: ${info(existing)}", style = MaterialTheme.typography.bodySmall)
                if (f.lastModified() > existing.lastModified()) Text("Die neue Datei ist neuer.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary)
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                // Folders are merged, never replaced as a whole; a replaced file goes to the Papierkorb
                val folder = f.isDirectory || existing.isDirectory
                Text(if (folder) "Zusammenführen: Der Inhalt kommt dazu, gleichnamige Dateien werden ersetzt (die alten kommen in den Papierkorb)."
                    else "Beim Ersetzen kommt die vorhandene Datei in den Papierkorb.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                (if (folder) Conflict.forFolder else Conflict.forFile).forEach { c ->
                    OutlinedButton(onClick = { pick(c) }, modifier = Modifier.fillMaxWidth()) { Text(c.label) }
                }
                if (conflicts.size - i > 1) Row(Modifier.clickable { all = !all }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(all, { all = it })
                    Text("Für alle ${conflicts.size - i} übernehmen")
                }
            }
        },
        confirmButton = { TextButton(onClick = onCancel) { Text("Abbrechen") } },
    )
}

// ------------------------------------------------------------------------------------------------ properties

private fun hash(f: File, algo: String): String {
    val md = MessageDigest.getInstance(algo)
    f.inputStream().use { s -> val b = ByteArray(1 shl 16); while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) } }
    return md.digest().joinToString("") { "%02x".format(it) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PropertiesSheet(f: File, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val fmt = remember { DateTimeFormatter.ofPattern("EEE, d. MMMM yyyy, HH:mm", Locale.GERMAN) }
    fun date(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(fmt)
    val stats by produceState<Triple<Long, Int, Int>?>(null, f) {
        value = withContext(Dispatchers.IO) {
            if (f.isFile) Triple(f.length(), 1, 0)
            else { var s = 0L; var files = 0; var dirs = 0; f.walkTopDown().forEach { if (it.isFile) { files++; s += it.length() } else if (it != f) dirs++ }; Triple(s, files, dirs) }
        }
    }
    val created = remember(f) {
        runCatching { java.nio.file.Files.readAttributes(f.toPath(), java.nio.file.attribute.BasicFileAttributes::class.java).creationTime().toMillis() }.getOrNull()
    }
    var md5 by remember { mutableStateOf<String?>(null) }
    var sha by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun copy(label: String, s: String) {
        com.multiapp.ui.copyText(ctx, s, label, msg = "$label kopiert")
    }
    ModalBottomSheet(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f), onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(f.name, style = MaterialTheme.typography.titleLarge)
            @Composable fun kv(k: String, v: String, onCopy: (() -> Unit)? = null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(k, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(v, fontFamily = if (k.startsWith("MD5") || k.startsWith("SHA")) FontFamily.Monospace else null, fontSize = if (v.length > 40) 12.sp else 15.sp)
                    }
                    if (onCopy != null) IconButton(onClick = onCopy) { Icon(Icons.Rounded.ContentCopy, "Kopieren") }
                }
            }
            kv("Pfad", f.absolutePath) { copy("Pfad", f.absolutePath) }
            kv("Art", if (f.isDirectory) "Ordner" else (f.extension.uppercase().ifBlank { "Datei" } + " · " + FileOps.mime(f)))
            val st = stats
            kv("Größe", when {
                st == null -> "wird berechnet …"
                f.isDirectory -> "${fmtSize(st.first)} · ${anz(st.second, "Datei")}, ${st.third} Ordner"
                else -> "${fmtSize(st.first)} (${"%,d".format(Locale.GERMAN, st.first)} Bytes)"
            })
            kv("Geändert", date(f.lastModified()))
            created?.let { kv("Erstellt", date(it)) }
            if (f.isFile) {
                HorizontalDivider()
                if (md5 == null && sha == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        md5 = "wird berechnet …"; sha = "wird berechnet …"
                        scope.launch {
                            md5 = withContext(Dispatchers.IO) { runCatching { hash(f, "MD5") }.getOrElse { "Fehler" } }
                            sha = withContext(Dispatchers.IO) { runCatching { hash(f, "SHA-256") }.getOrElse { "Fehler" } }
                        }
                    }) { Text("Prüfsummen berechnen (MD5, SHA-256)") }
                }
                md5?.let { m -> kv("MD5", m, if (m.length == 32) ({ copy("MD5", m) }) else null) }
                sha?.let { s -> kv("SHA-256", s, if (s.length == 64) ({ copy("SHA-256", s) }) else null) }
            }
        }
    }
}
