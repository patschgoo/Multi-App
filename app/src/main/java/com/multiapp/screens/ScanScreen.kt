package com.multiapp.screens

import com.multiapp.ui.rs
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.multiapp.data.FileOps
import com.multiapp.data.scan.Detector
import com.multiapp.data.scan.Pipeline
import com.multiapp.data.scan.Preset
import com.multiapp.data.scan.Pt
import com.multiapp.data.scan.ScanPage
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

private val ScanAccent = Color(0xFFA98BFF)

/**
 * Document scanner (camera with live page outline, auto capture, crop, clean-up, PDF).
 * Detection and clean-up come from Docs+. [onSaved] gets the PDF file (null when saved via MediaStore).
 */
@Composable
fun ScanScreen(onClose: () -> Unit, onSaved: (File?) -> Unit) {
    val ctx = LocalContext.current
    val pages = remember { mutableStateListOf<ScanPage>() }
    var stage by remember { mutableStateOf("camera") }
    var cropIndex by remember { mutableIntStateOf(-1) }
    var preset by remember { mutableStateOf(Preset.AUTO) }
    var a4 by remember { mutableStateOf(true) }
    val dir = remember { File(ctx.cacheDir, "scan").apply { mkdirs() } }
    var keepFiles by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        Pipeline.ensureCv()
        onDispose { if (!keepFiles) dir.listFiles()?.forEach { it.delete() } }
    }

    // The X never throws scanned pages away without asking
    var askDiscard by remember { mutableStateOf(false) }
    fun close() { if (pages.isNotEmpty()) askDiscard = true else onClose() }
    if (askDiscard) androidx.compose.material3.AlertDialog(
        onDismissRequest = { askDiscard = false },
        title = { Text("${pages.size} ${if (pages.size == 1) "Seite" else "Seiten"} verwerfen?") },
        text = { Text("Die gescannten Seiten sind noch nicht gespeichert.") },
        confirmButton = { TextButton(onClick = { askDiscard = false; onClose() }) { Text("Verwerfen") } },
        dismissButton = { TextButton(onClick = { askDiscard = false }) { Text("Weiter scannen") } },
    )

    when {
        stage == "crop" && cropIndex in pages.indices -> {
            BackHandler { stage = "review" }
            CropView(pages[cropIndex], onBack = { stage = "review" }) { c -> pages[cropIndex] = pages[cropIndex].copy(corners = c); stage = "review" }
        }
        stage == "review" && pages.isNotEmpty() -> {
            BackHandler { stage = "camera" }
            ReviewView(pages, preset, a4, onPreset = { preset = it }, onA4 = { a4 = it },
                onAddMore = { stage = "camera" }, onCrop = { cropIndex = it; stage = "crop" }, onClose = { close() },
                onSaved = { f -> onSaved(f) })
        }
        else -> {
            BackHandler { if (pages.isNotEmpty()) stage = "review" else close() }
            CameraView(dir, pages.size, onClose = { close() }, onDone = { stage = "review" }) { pages.add(it) }
        }
    }
}

@Composable
private fun CameraView(dir: File, count: Int, onClose: () -> Unit, onDone: () -> Unit, onPage: (ScanPage) -> Unit) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) askPermission.launch(Manifest.permission.CAMERA) }

    var auto by remember { mutableStateOf(true) }
    var torch by remember { mutableStateOf(false) }
    var quad by remember { mutableStateOf<List<Pt>?>(null) }
    var frameAspect by remember { mutableFloatStateOf(3f / 4f) }
    var steady by remember { mutableFloatStateOf(0f) }
    var busy by remember { mutableStateOf(false) }
    var flash by remember { mutableStateOf(false) }
    val camera = remember { mutableStateOf<Camera?>(null) }
    val selector = remember { ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build() }
    val capture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).setResolutionSelector(selector).build() }
    val analysisExec = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { analysisExec.shutdown() } }

    suspend fun addPhoto(photo: Bitmap, hint: List<Pt>?) {
        val page = withContext(Dispatchers.Default) {
            val id = System.nanoTime()
            val f = File(dir, "$id.jpg")
            f.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            val small = Pipeline.decode(f, 1600)
            val full = runCatching { Detector.detect(small) }.getOrNull()
            small.recycle()
            ScanPage(id, f, pickCorners(full, hint))
        }
        onPage(page)
    }

    fun shoot() {
        if (busy) return
        busy = true; flash = true
        val hint = quad
        capture.takePicture(ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val rot = image.imageInfo.rotationDegrees
                val raw = image.toBitmap()
                image.close()
                scope.launch {
                    val bmp = withContext(Dispatchers.Default) {
                        if (rot == 0) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(rot.toFloat()) }, true)
                    }
                    addPhoto(bmp, hint)
                    busy = false; steady = 0f
                }
            }
            override fun onError(exception: ImageCaptureException) { busy = false; toast(ctx, "Foto fehlgeschlagen") }
        })
    }

    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            uris.forEach { u -> withContext(Dispatchers.IO) { loadBitmap(ctx, u) }?.let { addPhoto(it, null) } }
            busy = false
            onDone()
        }
    }

    // Auto capture: the same page held still for 1.2 seconds takes the photo.
    var steadySince by remember { mutableStateOf(0L) }
    var anchor by remember { mutableStateOf<List<Pt>?>(null) }
    var cooldownUntil by remember { mutableStateOf(0L) }
    LaunchedEffect(quad, auto) {
        val q = quad
        val now = System.currentTimeMillis()
        if (!auto || q == null || busy || now < cooldownUntil) { steady = 0f; anchor = null; return@LaunchedEffect }
        val a = anchor
        val moved = a == null || q.zip(a).any { (p, r) -> abs(p.x - r.x) > 0.03f || abs(p.y - r.y) > 0.03f }
        if (moved) { anchor = q; steadySince = now; steady = 0f; return@LaunchedEffect }
        steady = ((now - steadySince) / 1200f).coerceAtMost(1f)
        if (steady >= 1f) { cooldownUntil = now + 2500; steady = 0f; anchor = null; shoot() }
    }
    LaunchedEffect(torch, camera.value) { camera.value?.cameraControl?.enableTorch(torch) }
    LaunchedEffect(flash) { if (flash) { delay(120); flash = false } }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) {
            AndroidView(
                factory = { c ->
                    val view = PreviewView(c).apply { scaleType = PreviewView.ScaleType.FIT_CENTER }
                    val providerF = ProcessCameraProvider.getInstance(c)
                    providerF.addListener({
                        val provider = providerF.get()
                        val preview = Preview.Builder().setResolutionSelector(selector).build().also { it.setSurfaceProvider(view.surfaceProvider) }
                        val analysis = ImageAnalysis.Builder().setResolutionSelector(selector)
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                        analysis.setAnalyzer(analysisExec) { img ->
                            val (q, aspect) = analyze(img)
                            img.close()
                            ContextCompat.getMainExecutor(c).execute { quad = smoothQuad(quad, q); frameAspect = aspect }
                        }
                        runCatching {
                            provider.unbindAll()
                            camera.value = provider.bindToLifecycle(lifecycle, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture, analysis)
                        }.onFailure { toast(c, "Kamera nicht verfügbar") }
                    }, ContextCompat.getMainExecutor(c))
                    view
                },
                modifier = Modifier.fillMaxSize(),
            )
            Canvas(Modifier.fillMaxSize()) {
                val vw = size.width; val vh = size.height
                val fw: Float; val fh: Float
                if (vw / vh > frameAspect) { fh = vh; fw = vh * frameAspect } else { fw = vw; fh = vw / frameAspect }
                val ox = (vw - fw) / 2; val oy = (vh - fh) / 2
                quad?.let { q ->
                    val pts = q.map { Offset(ox + it.x * fw, oy + it.y * fh) }
                    val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }
                    drawPath(path, ScanAccent.copy(alpha = .18f))
                    drawPath(path, ScanAccent, style = Stroke(4.dp.toPx()))
                    pts.forEach { drawCircle(Color.White, 8.dp.toPx(), it); drawCircle(ScanAccent, 8.dp.toPx(), it, style = Stroke(3.dp.toPx())) }
                }
                if (flash) drawRect(Color.White.copy(alpha = .6f))
            }
        } else {
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Zum Scannen braucht Multi-App die Kamera.", color = Color.White)
                Spacer(Modifier.height(12.dp))
                Button({ askPermission.launch(Manifest.permission.CAMERA) }) { Text("Kamera erlauben") }
            }
        }

        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(Icons.Rounded.Close, "Schließen", tint = Color.White) }
            Spacer(Modifier.weight(1f))
            IconButton({ torch = !torch }) { Icon(if (torch) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff, "Licht", tint = Color.White) }
            IconButton({ pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Icon(Icons.Rounded.PhotoLibrary, "Fotos importieren", tint = Color.White)
            }
            Row(
                Modifier.clip(CircleShape).background(if (auto) ScanAccent else Color.Black.copy(alpha = .45f))
                    .clickable { auto = !auto }.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (auto) Icons.Rounded.AutoAwesome else Icons.Rounded.TouchApp, null, Modifier.size(18.dp), tint = if (auto) Color(0xFF21005D) else Color.White)
                Spacer(Modifier.width(6.dp))
                Text(if (auto) "Auto" else "Manuell", color = if (auto) Color(0xFF21005D) else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }

        val status = when {
            !granted -> null
            busy -> "Aufnahme…"
            quad == null -> "Suche nach einer Seite…"
            auto && steady > 0f -> "Ruhig halten…"
            auto -> "Seite gefunden. Ruhig halten"
            else -> "Seite gefunden. Auslöser tippen"
        }
        if (status != null) Row(
            Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp).clip(CircleShape)
                .background(Color(0xD0141620)).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (auto && (steady > 0f || busy)) {
                CircularProgressIndicator(progress = { if (busy) 1f else steady }, Modifier.size(18.dp), color = ScanAccent, strokeWidth = 2.5.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(status, color = Color.White, fontSize = 14.sp)
        }

        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = .55f)).navigationBarsPadding().height(110.dp)) {
            if (count > 0) Text("$count ${if (count == 1) "Seite" else "Seiten"}", Modifier.align(Alignment.CenterStart).padding(start = 24.dp), color = Color.White)
            Box(
                Modifier.align(Alignment.Center).size(76.dp).border(4.dp, Color.White, CircleShape).padding(8.dp)
                    .clip(CircleShape).background(if (busy) Color.Gray else Color.White).clickable(enabled = granted && !busy) { shoot() },
            )
            if (count > 0) Button(
                onClick = onDone,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 24.dp),
            ) { Text("Fertig") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewView(
    pages: MutableList<ScanPage>, preset: Preset, a4: Boolean, onPreset: (Preset) -> Unit, onA4: (Boolean) -> Unit,
    onAddMore: () -> Unit, onCrop: (Int) -> Unit, onClose: () -> Unit, onSaved: (File?) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var sel by remember { mutableIntStateOf(pages.lastIndex) }
    if (sel !in pages.indices) sel = pages.lastIndex.coerceAtLeast(0)
    var name by remember { mutableStateOf("Scan " + SimpleDateFormat("yyyy-MM-dd HH.mm", Locale.GERMANY).format(Date())) }
    var saving by remember { mutableStateOf(false) }
    val page = pages.getOrNull(sel)
    var nameEdited by remember { mutableStateOf(false) }
    var textOf by remember { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf(false) }
    // read the first page in the background to suggest a file name like "Rechnung Telekom 2026-12"
    val firstPage = pages.firstOrNull()
    val suggestion by produceState<String?>(null, firstPage?.id, firstPage?.rotation, firstPage?.corners) {
        val p0 = firstPage ?: return@produceState
        value = withContext(Dispatchers.Default) {
            runCatching { com.multiapp.data.scan.Ocr.suggestName(com.multiapp.data.scan.Ocr.read(Pipeline.render(p0, Preset.entries.first(), 1800)).text) }.getOrNull()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${pages.size} ${if (pages.size == 1) "Seite" else "Seiten"}") },
                navigationIcon = { IconButton(onClose) { Icon(Icons.Rounded.Close, "Verwerfen") } },
                actions = { IconButton(onAddMore) { Icon(Icons.Rounded.AddAPhoto, "Seite hinzufügen") } },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                if (page != null) {
                    val img by produceState<ImageBitmap?>(null, page, preset) {
                        value = withContext(Dispatchers.Default) { runCatching { Pipeline.render(page, preset, 1400).asImageBitmap() }.getOrNull() }
                    }
                    val i = img
                    if (i == null) CircularProgressIndicator()
                    else Image(i, null, Modifier.fillMaxSize().padding(16.dp), contentScale = ContentScale.Fit)
                }
            }
            LazyRow(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)) {
                itemsIndexed(pages, key = { _, p -> p.id }) { i, p ->
                    val th by produceState<ImageBitmap?>(null, p, preset) {
                        value = withContext(Dispatchers.Default) { runCatching { Pipeline.render(p, preset, 300).asImageBitmap() }.getOrNull() }
                    }
                    Box(Modifier.size(48.dp, 64.dp).clip(rs(6))
                        .border(if (i == sel) 3.dp else 1.dp, if (i == sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, rs(6))
                        .background(Color.White).clickable { sel = i }) {
                        th?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                        Text("${i + 1}", Modifier.align(Alignment.BottomStart).padding(2.dp).background(Color(0x99000000), rs(3)).padding(horizontal = 3.dp),
                            color = Color.White, fontSize = 10.sp)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton(onClick = { onCrop(sel) }) { Icon(Icons.Rounded.Crop, null, Modifier.size(18.dp)); Text(" Ränder") }
                TextButton(onClick = { page?.let { pages[sel] = it.copy(rotation = (it.rotation + 90) % 360) } }) {
                    Icon(Icons.Rounded.RotateRight, null, Modifier.size(18.dp)); Text(" Drehen")
                }
                TextButton(enabled = !reading, onClick = {
                    val pg = page ?: return@TextButton
                    reading = true
                    scope.launch {
                        val t = withContext(Dispatchers.Default) { runCatching { com.multiapp.data.scan.Ocr.read(Pipeline.render(pg, preset, 2200)).text }.getOrNull() }
                        reading = false
                        if (t.isNullOrBlank()) toast(ctx, "Kein Text erkannt") else textOf = t
                    }
                }) { Icon(Icons.Rounded.TextFields, null, Modifier.size(18.dp)); Text(if (reading) " Lese …" else " Text") }
                TextButton(onClick = {
                    if (page != null) { pages.removeAt(sel); page.original.delete(); if (pages.isEmpty()) onAddMore() }
                }) { Icon(Icons.Rounded.Delete, null, Modifier.size(18.dp)); Text(" Löschen") }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Preset.entries.forEach { p -> FilterChip(p == preset, { onPreset(p) }, { Text(p.label) }) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Seite:", style = MaterialTheme.typography.bodyMedium)
                FilterChip(a4, { onA4(true) }, { Text("A4") })
                FilterChip(!a4, { onA4(false) }, { Text("Wie gescannt") })
            }
            val sug = suggestion
            if (sug != null && sug != name && !nameEdited) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Vorschlag:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                androidx.compose.material3.SuggestionChip(onClick = { name = sug; nameEdited = true }, label = { Text(sug, maxLines = 1) },
                    modifier = Modifier.padding(start = 8.dp))
            }
            Row(Modifier.fillMaxWidth().padding(12.dp).navigationBarsPadding(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(name, { name = it; nameEdited = true }, Modifier.weight(1f), label = { Text("Name") }, singleLine = true)
                Spacer(Modifier.width(10.dp))
                Button(enabled = !saving && pages.isNotEmpty(), onClick = {
                    saving = true
                    scope.launch {
                        val r = withContext(Dispatchers.IO) {
                            runCatching { Pipeline.savePdf(ctx, name, pages.toList(), preset, a4, FileOps.hasAccess()) }
                        }
                        saving = false
                        r.onSuccess { f -> toast(ctx, "Als durchsuchbares PDF gespeichert: Dokumente/Scans"); onSaved(f) }
                            .onFailure { toast(ctx, "Speichern fehlgeschlagen: ${com.multiapp.data.ErrorText.of(it)}") }
                    }
                }) {
                    if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("PDF speichern")
                }
            }
        }
    }
    textOf?.let { t ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { textOf = null },
            title = {
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Erkannter Text", Modifier.weight(1f))
                    ReadAloudButton("scan", title = { name.trim().ifBlank { "Erkannter Text" } }) { t }
                }
            },
            text = {
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(t, Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val n = com.multiapp.data.Note(title = name.trim(), body = t)
                    com.multiapp.data.Store.upsertNote(n); toast(ctx, "Als Notiz gespeichert"); textOf = null
                }) { Text("Als Notiz") }
            },
            dismissButton = {
                TextButton(onClick = {
                    val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                    cm?.setPrimaryClip(android.content.ClipData.newPlainText("Scan", t)); toast(ctx, "Kopiert"); textOf = null
                }) { Text("Kopieren") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CropView(page: ScanPage, onBack: () -> Unit, onDone: (List<Pt>) -> Unit) {
    val scope = rememberCoroutineScope()
    var img by remember { mutableStateOf<ImageBitmap?>(null) }
    var src by remember { mutableStateOf<Bitmap?>(null) }
    var corners by remember { mutableStateOf(page.corners ?: Pipeline.FULL) }
    var drag by remember { mutableStateOf<Int?>(null) } // 0..3 corner, 4..7 edge
    var touch by remember { mutableStateOf<Offset?>(null) }
    LaunchedEffect(page.id) {
        val b = withContext(Dispatchers.IO) { Pipeline.decode(page.original, 2000) }
        src = b; img = b.asImageBitmap()
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ränder anpassen") },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") } },
                actions = {
                    TextButton({ corners = page.corners ?: Pipeline.FULL }) { Text("Zurücksetzen") }
                    IconButton({ onDone(corners) }) { Icon(Icons.Rounded.Check, "Fertig") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().background(Color(0xFF1D1E22))) {
                val image = img
                val density = LocalDensity.current
                if (image != null) {
                    val m = with(density) { 24.dp.toPx() }
                    val cw = with(density) { maxWidth.toPx() } - 2 * m
                    val ch = with(density) { maxHeight.toPx() } - 2 * m
                    val sc = minOf(cw / image.width, ch / image.height)
                    val dw = image.width * sc; val dh = image.height * sc
                    val ox = (cw - dw) / 2 + m
                    val oy = (ch - dh) / 2 + m
                    fun toScreen(p: Pt) = Offset(ox + p.x * dw, oy + p.y * dh)
                    fun toImg(o: Offset) = Pt(((o.x - ox) / dw).coerceIn(0f, 1f), ((o.y - oy) / dh).coerceIn(0f, 1f))
                    val handleR = with(density) { 26.dp.toPx() }
                    Canvas(
                        Modifier.fillMaxSize().pointerInput(ox, oy, dw, dh) {
                            detectDragGestures(
                                onDragStart = { o ->
                                    val pts = corners.map { toScreen(it) }
                                    val mids = (0..3).map { i -> (pts[i] + pts[(i + 1) % 4]) / 2f }
                                    val all = pts + mids
                                    val best = all.indices.minByOrNull { (all[it] - o).getDistance() }
                                    drag = best?.takeIf { (all[it] - o).getDistance() < handleR * 1.6f }
                                    touch = o
                                },
                                onDragEnd = { drag = null; touch = null },
                                onDragCancel = { drag = null; touch = null },
                                onDrag = { change, d ->
                                    change.consume()
                                    touch = change.position
                                    val k = drag ?: return@detectDragGestures
                                    corners = if (k < 4) corners.mapIndexed { i, p -> if (i == k) toImg(toScreen(p) + d) else p }
                                    else {
                                        val a = k - 4; val b = (a + 1) % 4
                                        corners.mapIndexed { i, p -> if (i == a || i == b) toImg(toScreen(p) + d) else p }
                                    }
                                },
                            )
                        },
                    ) {
                        drawImage(image, dstOffset = IntOffset(ox.toInt(), oy.toInt()), dstSize = IntSize(dw.toInt(), dh.toInt()))
                        val pts = corners.map { toScreen(it) }
                        val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }
                        drawPath(path, ScanAccent.copy(alpha = .15f))
                        drawPath(path, ScanAccent, style = Stroke(2.dp.toPx()))
                        pts.forEachIndexed { i, p ->
                            drawCircle(if (drag == i) ScanAccent else Color.White, 12.dp.toPx(), p)
                            drawCircle(ScanAccent, 12.dp.toPx(), p, style = Stroke(3.dp.toPx()))
                        }
                        for (i in 0..3) {
                            val mid = (pts[i] + pts[(i + 1) % 4]) / 2f
                            drawCircle(if (drag == 4 + i) ScanAccent else Color.White, 8.dp.toPx(), mid)
                            drawCircle(ScanAccent, 8.dp.toPx(), mid, style = Stroke(2.5.dp.toPx()))
                        }
                        // Magnifier: the photo under the finger, enlarged.
                        val t = touch
                        val dk = drag
                        if (t != null && dk != null) {
                            val r = 60.dp.toPx()
                            val onLeft = t.x > size.width / 2 || t.y > r * 3
                            val c = Offset(if (onLeft) r + 16.dp.toPx() else size.width - r - 16.dp.toPx(), r + 16.dp.toPx())
                            val zoom = 2.5f
                            val focus = if (dk < 4) pts[dk] else (pts[dk - 4] + pts[(dk - 3) % 4]) / 2f
                            val srcHalf = r / zoom / sc
                            val ix = ((focus.x - ox) / sc - srcHalf).toInt()
                            val iy = ((focus.y - oy) / sc - srcHalf).toInt()
                            val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }
                            clipPath(circle) {
                                drawRect(Color(0xFF333333), topLeft = c - Offset(r, r), size = androidx.compose.ui.geometry.Size(r * 2, r * 2))
                                val sx = ix.coerceIn(0, image.width - 1); val sy = iy.coerceIn(0, image.height - 1)
                                val sw = (srcHalf * 2).toInt().coerceAtMost(image.width - sx).coerceAtLeast(1)
                                val sh = (srcHalf * 2).toInt().coerceAtMost(image.height - sy).coerceAtLeast(1)
                                val k = (r * 2) / (srcHalf * 2)
                                drawImage(
                                    image, srcOffset = IntOffset(sx, sy), srcSize = IntSize(sw, sh),
                                    dstOffset = IntOffset((c.x - r + (sx - ix) * k).toInt(), (c.y - r + (sy - iy) * k).toInt()),
                                    dstSize = IntSize((sw * k).toInt(), (sh * k).toInt()),
                                )
                                drawLine(ScanAccent, Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1.5.dp.toPx())
                                drawLine(ScanAccent, Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1.5.dp.toPx())
                            }
                            drawCircle(Color.White, r, c, style = Stroke(3.dp.toPx()))
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(12.dp, 12.dp, 12.dp, 24.dp).navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                AssistChip({ src?.let { b -> scope.launch { corners = withContext(Dispatchers.Default) { Detector.detect(b) } ?: corners } } },
                    { Text("Neu erkennen") }, leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(18.dp)) })
                AssistChip({ corners = Pipeline.FULL }, { Text("Ganzes Foto") }, leadingIcon = { Icon(Icons.Rounded.CropFree, null, Modifier.size(18.dp)) })
            }
        }
    }
}

/** Finds the page in one camera frame. Returns the corners (upright frame) and the frame's width/height ratio. */
private fun analyze(img: ImageProxy): Pair<List<Pt>?, Float> {
    val rot = img.imageInfo.rotationDegrees
    val plane = img.planes[0]
    val w = img.width; val h = img.height
    val buf = plane.buffer
    val row = plane.rowStride
    val bytes = ByteArray(w * h)
    if (row == w) buf.get(bytes, 0, w * h) else for (y in 0 until h) { buf.position(y * row); buf.get(bytes, y * w, w) }
    val gray = Mat(h, w, CvType.CV_8UC1)
    gray.put(0, 0, bytes)
    val up = Mat()
    when (rot) {
        90 -> Core.rotate(gray, up, Core.ROTATE_90_CLOCKWISE)
        180 -> Core.rotate(gray, up, Core.ROTATE_180)
        270 -> Core.rotate(gray, up, Core.ROTATE_90_COUNTERCLOCKWISE)
        else -> gray.copyTo(up)
    }
    gray.release()
    val aspect = up.cols().toFloat() / up.rows()
    val q = runCatching { Detector.detectGray(up) }.getOrNull()
    up.release()
    return q to aspect
}

/** The live outline the user held steady wins; full-resolution detection only refines it when both agree. */
private fun pickCorners(full: List<Pt>?, hint: List<Pt>?): List<Pt>? {
    if (hint == null) return full
    if (full == null) return hint
    val agree = full.zip(hint).all { (a, b) -> abs(a.x - b.x) < 0.05f && abs(a.y - b.y) < 0.05f }
    return if (agree) full else hint
}

/** Calms the live outline: small jitter is averaged out, a real move or a lost page shows at once. */
private fun smoothQuad(prev: List<Pt>?, next: List<Pt>?): List<Pt>? {
    if (prev == null || next == null) return next
    val near = next.zip(prev).all { (a, b) -> abs(a.x - b.x) < 0.04f && abs(a.y - b.y) < 0.04f }
    return if (!near) next else next.zip(prev).map { (a, b) -> Pt(b.x + (a.x - b.x) * 0.5f, b.y + (a.y - b.y) * 0.5f) }
}

private fun loadBitmap(ctx: android.content.Context, uri: Uri): Bitmap? = runCatching {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val m = maxOf(info.size.width, info.size.height)
        if (m > 4000) d.setTargetSampleSize((m + 3999) / 4000)
    }
}.getOrNull()
