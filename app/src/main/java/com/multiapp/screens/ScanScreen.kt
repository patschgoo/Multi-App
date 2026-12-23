package com.multiapp.screens

import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CoPresent
import androidx.compose.material.icons.rounded.ContactPage
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import com.multiapp.data.scan.Enhance
import com.multiapp.data.scan.PaperSize
import com.multiapp.data.scan.ScanMode
import com.multiapp.data.scan.ScanStore
import com.multiapp.data.Store
import com.multiapp.data.scan.Pipeline
import com.multiapp.data.scan.Preset
import com.multiapp.data.scan.Pt
import com.multiapp.data.scan.ScanPage
import com.multiapp.ui.toast
import com.multiapp.ui.Undo
import com.multiapp.ui.anz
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
 * Opens the scanner on a saved scan ("Scan bearbeiten" in the PDF viewer). MainActivity shows it over everything while set.
 */
object ScanEdit {
    var id by mutableStateOf<String?>(null)
}

/**
 * „Scan verworfen · Rückgängig“ (bugs 1B): the pages of a discarded scan are kept for the 6 s of the message bar,
 * „Rückgängig“ opens the scanner with them again (MainActivity shows it while [reopen] is set).
 */
object ScanUndo {
    class Held(val pages: List<ScanPage>, val paper: PaperSize, val name: String)
    var reopen by mutableStateOf<Held?>(null)
    private var held: Held? = null
    private val main by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }

    private fun keepDir(ctx: android.content.Context) = File(ctx.cacheDir, "scan-undo")

    /** Moves the photos out of the scanner's folder (which is emptied on close) and offers „Rückgängig“. */
    fun discard(ctx: android.content.Context, pages: List<ScanPage>, paper: PaperSize, name: String) {
        val keep = keepDir(ctx)
        // an older discarded scan, not taken back, goes now
        held = null
        keep.deleteRecursively()
        keep.mkdirs()
        val moved = pages.map { p ->
            val t = File(keep, p.original.name)
            if (p.original.renameTo(t)) p.copy(original = t) else p
        }
        val h = Held(moved, paper, name)
        held = h
        Undo.show("Scan verworfen (${anz(pages.size, "Seite")})") { if (held === h) { held = null; reopen = h } }
        // a bit longer than the bar, then the photos are really gone
        main.postDelayed({
            if (held === h) { held = null; runCatching { keep.deleteRecursively() } }
        }, 7000L)
    }

    /** Puts the photos back into the scanner's folder, so they are cleaned up like new ones. */
    fun take(dir: File, h: Held): List<ScanPage> {
        return h.pages.mapNotNull { p ->
            val t = File(dir, p.original.name)
            when {
                p.original.renameTo(t) -> p.copy(original = t)
                p.original.exists() -> p
                else -> null
            }
        }
    }
}

/**
 * Document scanner (camera with live page outline, auto capture, modes, crop, clean-up, text, save and share).
 * Detection and clean-up come from Docs+. [editId] opens a saved scan to change it.
 * [toText] opens the review on the Text tab ("Scan zu Text" shortcut).
 * [onSaved] gets the saved file (null when saved via MediaStore or Android's folder access).
 */
@Composable
fun ScanScreen(onClose: () -> Unit, editId: String? = null, toText: Boolean = false, photos: List<File> = emptyList(),
               toSafe: ((List<File>) -> Unit)? = null, restored: ScanUndo.Held? = null, onSaved: (File?) -> Unit) {
    val ctx = LocalContext.current
    val set = Store.prefs.scan
    val editing = remember(editId) { editId?.let { ScanStore.load(ctx, it) } }
    val dir = remember { File(ctx.cacheDir, "scan").apply { mkdirs() } }
    // a scan taken back with „Rückgängig“ (bugs 1B)
    val back = remember { restored?.let { ScanUndo.take(dir, it) }.orEmpty() }
    val pages = remember { mutableStateListOf<ScanPage>().apply { editing?.let { addAll(it.pages) }; addAll(back) } }
    var stage by remember { mutableStateOf(if (pages.isNotEmpty()) "review" else if (photos.isNotEmpty()) "load" else "camera") }
    var cropIndex by remember { mutableIntStateOf(-1) }
    var paper by remember { mutableStateOf(editing?.paper ?: restored?.paper ?: set.startPaper(Store.prefs.holCountry)) }
    var mode by remember { mutableStateOf(set.startMode()) }
    val startName = remember { editing?.name ?: restored?.name ?: ("Scan " + SimpleDateFormat("yyyy-MM-dd HH.mm", Locale.GERMANY).format(Date())) }
    // ✕ with pages asks first (bugs 1A), then „Scan verworfen · Rückgängig“ (1B); a saved scan being changed just closes
    var askDiscard by remember { mutableStateOf(false) }
    fun close() {
        if (editing == null && pages.isNotEmpty()) askDiscard = true else onClose()
    }
    if (askDiscard) {
        val n = pages.size
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { askDiscard = false },
            title = { androidx.compose.material3.Text("${anz(n, "Seite")} verwerfen?") },
            text = { androidx.compose.material3.Text(if (n == 1) "Die gescannte Seite wird nicht gespeichert." else "Die gescannten Seiten werden nicht gespeichert.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    askDiscard = false
                    // in the Tresor the photos are deleted at once: nothing of it waits outside for „Rückgängig“
                    if (toSafe == null) ScanUndo.discard(ctx, pages.toList(), paper, startName)
                    onClose()
                }) { androidx.compose.material3.Text("Verwerfen") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { askDiscard = false }) { androidx.compose.material3.Text("Weiter scannen") } },
        )
    }
    DisposableEffect(Unit) {
        Pipeline.ensureCv()
        runCatching { ScanStore.purge(ctx) }
        onDispose { dir.listFiles()?.forEach { it.delete() } }
    }
    LaunchedEffect(editId) { if (editId != null && editing == null) { toast(ctx, "Die Fotos dieses Scans sind nicht mehr da"); onClose() } }

    /** New pages get the look of the pages already there, else the start filter from the settings. */
    fun newEnhance(m: ScanMode): Enhance = when {
        m == ScanMode.BOARD -> Enhance.of(Preset.COLOR)
        else -> pages.lastOrNull { !it.card }?.enhance ?: Enhance.of(set.startPreset())
    }

    // photos shared into Multi-App (picked together 1A „Wie Scan verbessern“): pages like pictures from the gallery
    LaunchedEffect(photos) {
        if (photos.isEmpty() || stage != "load") return@LaunchedEffect
        val e = newEnhance(ScanMode.DOC)
        val got = withContext(Dispatchers.Default) {
            photos.mapNotNull { src ->
                runCatching {
                    val b = loadBitmap(ctx, Uri.fromFile(src)) ?: return@runCatching null
                    val id = System.nanoTime()
                    val f = File(dir, "$id.jpg")
                    f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                    b.recycle()
                    val small = Pipeline.decode(f, 1600)
                    val c = runCatching { Detector.detect(small) }.getOrNull()
                    small.recycle()
                    ScanPage(id, f, c, enhance = e)
                }.getOrNull()
            }.also { photos.forEach { it.delete() } }
        }
        pages.addAll(got)
        if (got.isEmpty()) { toast(ctx, "Die Fotos konnten nicht gelesen werden"); onClose() } else stage = "review"
    }

    when {
        stage == "load" -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
            androidx.compose.material3.CircularProgressIndicator()
        }
        stage == "crop" && cropIndex in pages.indices -> {
            BackHandler { stage = "review" }
            CropView(pages[cropIndex], onBack = { stage = "review" }) { c -> pages[cropIndex] = pages[cropIndex].copy(corners = c, text = null); stage = "review" }
        }
        stage == "review" && pages.isNotEmpty() -> {
            BackHandler { if (editing != null) onClose() else stage = "camera" }
            ReviewView(pages, paper, onPaper = { paper = it }, startName = startName, editing = editing,
                onAddMore = { stage = "camera" }, onCrop = { cropIndex = it; stage = "crop" }, onClose = { close() },
                onSaved = { f -> onSaved(f) }, startTab = if (toText) 1 else 0, toSafe = toSafe)
        }
        else -> {
            BackHandler { if (pages.isNotEmpty()) stage = "review" else onClose() }
            CameraView(dir, pages.size, pages.count { it.card }, mode, set.auto,
                onMode = { m -> mode = m; val p = Store.prefs; setPrefs(p.copy(scan = p.scan.copy(lastMode = m.name))) },
                newEnhance = { newEnhance(it) }, onClose = { close() }, onDone = { stage = "review" }) { pages.addAll(it) }
        }
    }
}

@Composable
private fun CameraView(
    dir: File, count: Int, cards: Int, mode: ScanMode, autoStart: Boolean, onMode: (ScanMode) -> Unit, newEnhance: (ScanMode) -> Enhance,
    onClose: () -> Unit, onDone: () -> Unit, onPages: (List<ScanPage>) -> Unit,
) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) askPermission.launch(Manifest.permission.CAMERA) }

    var auto by remember { mutableStateOf(autoStart) }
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

    // „Visitenkarte“ (features 8B): the card is read on the phone and offered as a new contact, no page is added
    var bizCard by remember { mutableStateOf<com.multiapp.data.scan.BizCard.Info?>(null) }
    bizCard?.let { info -> BizCardDialog(info, onAgain = { bizCard = null }, onDismiss = { bizCard = null }) }

    suspend fun addPhoto(photo: Bitmap, hint: List<Pt>?) {
        if (mode == ScanMode.CARD) {
            val info = withContext(Dispatchers.Default) {
                runCatching {
                    val id = System.nanoTime()
                    val f = File(dir, "$id.jpg")
                    f.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                    val small = Pipeline.decode(f, 1600)
                    val c = pickCorners(runCatching { Detector.detect(small) }.getOrNull(), hint)
                    small.recycle()
                    val cut = Pipeline.render(ScanPage(id, f, c, enhance = Enhance.of(Preset.ORIGINAL)), 2200)
                    val text = com.multiapp.data.scan.Ocr.read(cut).text
                    cut.recycle(); f.delete()
                    com.multiapp.data.scan.BizCard.parse(text)
                }.getOrNull()
            }
            if (info == null) toast(ctx, "Die Karte konnte nicht gelesen werden") else bizCard = info
            return
        }
        val page = withContext(Dispatchers.Default) {
            val id = System.nanoTime()
            val f = File(dir, "$id.jpg")
            f.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            val small = Pipeline.decode(f, 1600)
            val full = runCatching { Detector.detect(small) }.getOrNull()
            small.recycle()
            val c = pickCorners(full, hint)
            val e = newEnhance(mode)
            when {
                // an open book: left and right page from one photo
                mode == ScanMode.BOOK && c != null -> splitBook(c).let { (l, r) -> listOf(ScanPage(id, f, l, enhance = e), ScanPage(id + 1, f, r, enhance = e)) }
                mode == ScanMode.ID -> listOf(ScanPage(id, f, c, enhance = e, card = true))
                else -> listOf(ScanPage(id, f, c, enhance = e))
            }
        }
        onPages(page)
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

    val pickImages = rememberMediaPicker(Pickers.Kind.IMAGES, 30) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberMediaPicker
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
        if (steady >= 1f && bizCard == null) { cooldownUntil = now + 2500; steady = 0f; anchor = null; shoot() }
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
                    if (mode == ScanMode.BOOK) drawLine(ScanAccent, (pts[0] + pts[1]) / 2f, (pts[3] + pts[2]) / 2f, 2.5.dp.toPx(),
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(18f, 12f)))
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
            IconButton({ pickImages() }) {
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
            quad == null -> when (mode) { ScanMode.ID -> "Suche nach dem Ausweis…"; ScanMode.BOOK -> "Suche nach dem Buch…"; ScanMode.BOARD -> "Suche nach dem Whiteboard…"; else -> "Suche nach einer Seite…" }
            mode == ScanMode.CARD -> "Visitenkarte: Auslöser tippen"
            mode == ScanMode.ID -> if (cards % 2 == 0) "Vorderseite. Danach die Rückseite" else "Jetzt die Rückseite"
            mode == ScanMode.BOOK && !auto -> "Buch: 2 Seiten. Auslöser tippen"
            mode == ScanMode.BOOK -> "Buch: 2 Seiten gefunden. Ruhig halten"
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

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            // Dokument, Buch, Ausweis, Whiteboard: what the next photos are
            // symbol above the word, so all five are visible (picked 2026-12-23, 4A)
            val fit = com.multiapp.ui.rememberFitGroup()
            Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = .45f)).padding(horizontal = 4.dp).selectableGroup()) {
                ScanMode.entries.forEach { m ->
                    val on = m == mode
                    Column(Modifier.weight(1f).clip(com.multiapp.ui.rs(12)).selectable(on, role = androidx.compose.ui.semantics.Role.RadioButton) { onMode(m) }.padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.width(48.dp).clip(CircleShape).background(if (on) Color.White else Color.Transparent).padding(vertical = 2.dp), contentAlignment = Alignment.Center) {
                            Icon(modeIcon(m), null, Modifier.size(22.dp), tint = if (on) Color.Black else Color.White)
                        }
                        com.multiapp.ui.FitText(m.label, Modifier.fillMaxWidth().padding(top = 2.dp),
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp, letterSpacing = 0.sp), color = Color.White, group = fit)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = .55f)).navigationBarsPadding().height(110.dp)) {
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
}

/** Left and right half of an open book (from Docs+). */
private fun splitBook(c: List<Pt>): Pair<List<Pt>, List<Pt>> {
    val topMid = Pt((c[0].x + c[1].x) / 2, (c[0].y + c[1].y) / 2)
    val botMid = Pt((c[3].x + c[2].x) / 2, (c[3].y + c[2].y) / 2)
    return listOf(c[0], topMid, botMid, c[3]) to listOf(topMid, c[1], c[2], botMid)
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
                title = { com.multiapp.ui.TitleText("Ränder anpassen") },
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

private fun modeIcon(m: ScanMode) = when (m) {
    ScanMode.DOC -> Icons.Rounded.Description
    ScanMode.BOOK -> Icons.Rounded.MenuBook
    ScanMode.ID -> Icons.Rounded.Badge
    ScanMode.BOARD -> Icons.Rounded.CoPresent
    ScanMode.CARD -> Icons.Rounded.ContactPage
}
