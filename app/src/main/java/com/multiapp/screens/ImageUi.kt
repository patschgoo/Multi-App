package com.multiapp.screens

import com.multiapp.ui.anz

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.multiapp.data.ErrorText
import com.multiapp.data.Gallery
import com.multiapp.data.Media
import com.multiapp.data.ImageOps
import com.multiapp.data.ToolFiles
import com.multiapp.ui.Nav
import com.multiapp.ui.fmtSize
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal val ImgBlue = Color(0xFF0277BD)

private class Pic(val file: File, val mime: String, val info: ImageOps.Info)

/** Picture tools for one or several pictures. [handover] = a picture path from Dateien. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImageTools(nav: Nav, handover: String?, onHandled: () -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pics = remember { mutableStateListOf<Pic>() }
    var saved by remember { mutableStateOf<List<ToolFiles.Saved>>(emptyList()) }
    var busy by remember { mutableStateOf<String?>(null) }
    // edit settings
    var turn by remember { mutableIntStateOf(0) }
    var crop by remember { mutableStateOf<FloatArray?>(null) }
    var aspect by remember { mutableStateOf<Float?>(null) }
    var cropOn by remember { mutableStateOf(false) }
    var sizeChoice by remember { mutableIntStateOf(0) }
    var format by remember { mutableStateOf<ImageOps.Format?>(null) }
    var quality by remember { mutableFloatStateOf(85f) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    // Mehr (picked 13A): format, text, pixelate, side by side
    var extra by remember { mutableStateOf<ImageExtra?>(null) }
    var extraFromGallery by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }

    suspend fun addFiles(files: List<Pair<File, String>>) {
        val l = withContext(Dispatchers.IO) { files.mapNotNull { (f, m) -> runCatching { Pic(f, m, ImageOps.info(f)) }.getOrNull() } }
        pics.addAll(l)
    }
    // copies the chosen pictures in, then [then] (one tool of the bar under the photos)
    fun loadUris(l: List<Uri>, then: () -> Unit = {}) {
        if (l.isNotEmpty()) scope.launch {
            busy = "Bilder werden geladen …"
            val got = withContext(Dispatchers.IO) {
                l.mapNotNull { u -> runCatching { val f = ToolFiles.copyIn(ctx, u, "bild"); f to ToolFiles.mime(ctx, u, f.name) }.getOrNull() }
            }
            addFiles(got); busy = null
            if (got.isEmpty()) toast(ctx, "Die Bilder konnten nicht gelesen werden") else then()
        }
    }
    // own choosers (picked 1B, 2A): photos like the Galerie, or pictures from Dateien
    val pickPhotos = rememberMediaPicker(Pickers.Kind.IMAGES, 100) { loadUris(it) }
    val pickFiles = rememberFilePicker("Bilder wählen", listOf("image/*")) { loadUris(it) }
    // Werkzeuge › Bilder shows the newest photos right away (picked 5A) when Multi-App may read them
    var granted by remember { mutableStateOf(Gallery.hasPermission(ctx)) }
    val askPhotos = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted = Gallery.hasPermission(ctx) }
    var chosen by remember { mutableStateOf(listOf<Media>()) }
    val useChosen = { then: () -> Unit ->
        val l = chosen.map { it.uri }
        chosen = emptyList()
        loadUris(l, then)
    }
    LaunchedEffect(handover) {
        val p = handover ?: return@LaunchedEffect
        onHandled()
        val src = File(p)
        if (src.isFile) {
            val f = withContext(Dispatchers.IO) { runCatching {
                File(ToolFiles.workDir(ctx, "bild"), System.nanoTime().toString()).apply { mkdirs() }.let { d -> src.copyTo(File(d, src.name)) }
            }.getOrNull() }
            if (f != null) addFiles(listOf(f to (android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "image/*")))
        }
    }
    val one = pics.singleOrNull()
    LaunchedEffect(one, turn) {
        preview = one?.let { p -> withContext(Dispatchers.IO) { runCatching { ImageOps.turn(ImageOps.decode(p.file, 1400), turn) }.getOrNull() } }
        crop = null
    }

    fun job(): ImageOps.Job {
        val f = format ?: one?.let { p -> ImageOps.Format.entries.firstOrNull { it.mime == p.mime } } ?: ImageOps.Format.JPEG
        val (maxSide, pct) = when (sizeChoice) { 1 -> 0 to 75; 2 -> 0 to 50; 3 -> 0 to 25; 4 -> 1080 to 100; 5 -> 1600 to 100; 6 -> 2048 to 100; else -> 0 to 100 }
        return ImageOps.Job(maxSide, pct, quality.toInt(), f, turn, if (cropOn) crop else null)
    }

    fun runAll(strip: Boolean?) {
        val list = pics.toList()
        busy = "Wird gespeichert …"
        scope.launch {
            val out = mutableListOf<ToolFiles.Saved>()
            var failed = 0
            val j = job()
            list.forEach { p ->
                runCatching {
                    withContext(Dispatchers.IO) {
                        if (strip != null) {
                            // only the metadata: same picture, same quality
                            if (ImageOps.canStripInPlace(p.mime)) {
                                val tmp = File(p.file.parentFile, "strip-" + p.file.name)
                                p.file.copyTo(tmp, overwrite = true)
                                try {
                                    ImageOps.stripInPlace(tmp, all = strip)
                                    ToolFiles.save(ctx, true, "", ImageOps.outName(p.file.name, if (strip) "ohne-daten" else "ohne-ort", null), p.mime, ToolFiles.EDITED) { o -> tmp.inputStream().use { it.copyTo(o) } }
                                } finally { tmp.delete() }
                            } else {
                                // other formats: saved again as JPG, which drops all metadata
                                ToolFiles.save(ctx, true, "", ImageOps.outName(p.file.name, "ohne-daten", ImageOps.Format.JPEG), "image/jpeg", ToolFiles.EDITED) { o ->
                                    ImageOps.process(p.file, ImageOps.Job(quality = 95), o)
                                }
                            }
                        } else ToolFiles.save(ctx, true, "", ImageOps.outName(p.file.name, "bearbeitet", j.format), j.format.mime, ToolFiles.EDITED) { o -> ImageOps.process(p.file, j, o) }
                    }
                }.onSuccess { out += it }.onFailure { failed++ }
            }
            busy = null
            if (failed > 0) toast(ctx, "${anz(failed, "Bild")} konnten nicht gespeichert werden")
            saved = out
        }
    }

    val gallery = pics.isEmpty() && granted
    if (more) ImageMoreSheet(chosen.size, onEdit = { useChosen { } }, uris = chosen.map { it.uri }, onPick = { e -> extraFromGallery = true; useChosen { extra = e } }) { more = false }
    extra?.let { e ->
        val leave = { if (extraFromGallery) { pics.clear(); extraFromGallery = false }; extra = null }
        ImageExtraPage(nav, e, pics.map { it.file }, onAdd = { pickPhotos() }, onBack = leave, onSaved = { saved = it; leave() })
        return
    }
    Scaffold(topBar = { ToolBar("Bilder", nav, onBack) }, bottomBar = {
        if (gallery && chosen.isNotEmpty() && busy == null) ChosenBar("${chosen.size} ausgewählt", { chosen = emptyList() }, listOf(
            ChosenAction(Icons.Rounded.PhotoSizeSelectLarge, "Verkleinern") { useChosen { sizeChoice = 2 } },
            ChosenAction(Icons.Rounded.Crop, "Zuschneiden") {
                if (chosen.size == 1) useChosen { cropOn = true } else toast(ctx, "Zuschneiden geht mit einem Bild")
            },
            ChosenAction(Icons.Rounded.RotateRight, "Drehen") {
                if (chosen.size == 1) useChosen { turn = 90 } else toast(ctx, "Drehen geht mit einem Bild")
            },
            ChosenAction(Icons.Rounded.LocationOff, "Standort weg") { useChosen { runAll(false) } },
            ChosenAction(Icons.Rounded.MoreHoriz, "Mehr") { more = true },
        ))
    }) { pad ->
        if (gallery) Column(Modifier.padding(pad).fillMaxSize()) {
            if (saved.isNotEmpty()) Box(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) { SavedCard(saved) { saved = emptyList() } }
            busy?.let { Box(Modifier.padding(horizontal = 12.dp)) { BusyRow(it) } }
            MediaChooser(Pickers.Kind.IMAGES, 100, chosen, { chosen = it }, Modifier.weight(1f), allLabel = "Neueste",
                chips = listOf(MediaChip.ALL, MediaChip.CAMERA, MediaChip.SHOTS, MediaChip.ALBUMS),
                header = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { FromFilesRow("Aus Dateien oder Cloud …") { pickFiles() }; ResumeRow() } })
        } else Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (saved.isNotEmpty()) SavedCard(saved) { saved = emptyList() }
            if (pics.isEmpty()) {
                ResumeRow()
                ToolAction(Icons.Rounded.AddPhotoAlternate, "Bilder wählen", "Ein Bild bearbeiten oder mehrere auf einmal verkleinern", ImgBlue) { pickPhotos() }
                ToolAction(Icons.Rounded.PhotoLibrary, "Fotos hier zeigen", "Erlauben, dass Multi-App die Fotos liest: dann stehen die neuesten gleich hier", ImgBlue) {
                    askPhotos.launch(Gallery.permissions())
                }
                Text("Verkleinern, komprimieren, zuschneiden, drehen und den Standort (GPS) oder alle Metadaten vor dem Teilen entfernen. Ergebnisse landen im Album „Bearbeitet“, das Original bleibt unverändert.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                busy?.let { BusyRow(it) }
                return@Column
            }
            // header: one picture with its facts, or the list of several
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (one != null) one.file.name else "${anz(pics.size, "Bild")}", Modifier.weight(1f), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                TextButton(onClick = { pickPhotos() }) { Text("Hinzufügen") }
                TextButton(onClick = { pics.clear(); saved = emptyList(); turn = 0; cropOn = false }) { Text("Leeren") }
            }
            if (one != null) {
                val i = one.info
                Text("${i.width} × ${i.height} Pixel · ${fmtSize(i.size)}" + if (i.hasGps) " · mit Standort" else "",
                    style = MaterialTheme.typography.bodySmall, color = if (i.hasGps) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                preview?.let { bm -> CropPreview(bm, cropOn, aspect, crop) { crop = it } }
            } else {
                val withGps = pics.count { it.info.hasGps }
                Text("Zusammen ${fmtSize(pics.sumOf { it.info.size })}" + if (withGps > 0) " · $withGps mit Standort" else "",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Text("Vor dem Teilen", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
            com.multiapp.ui.ButtonRow(listOf(
                com.multiapp.ui.Act("Standort entfernen", Icons.Rounded.LocationOff, enabled = busy == null) { runAll(false) },
                com.multiapp.ui.Act("Alle Daten", Icons.Rounded.CleaningServices, enabled = busy == null) { runAll(true) }))

            Text("Bearbeiten", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
            if (one != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { turn = (turn + 270) % 360 }) { Icon(Icons.Rounded.RotateLeft, "Links drehen") }
                    IconButton(onClick = { turn = (turn + 90) % 360 }) { Icon(Icons.Rounded.RotateRight, "Rechts drehen") }
                    Spacer(Modifier.weight(1f))
                    Text("Zuschneiden")
                    Switch(cropOn, { cropOn = it; if (!it) crop = null }, Modifier.padding(start = 8.dp))
                }
                if (cropOn) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf<Pair<String, Float?>>("Frei" to null, "1:1" to 1f, "4:3" to 4f / 3, "3:2" to 1.5f, "16:9" to 16f / 9, "9:16" to 9f / 16).forEach { (l, a) ->
                        FilterChip(aspect == a, { aspect = a; crop = null }, label = { Text(l) })
                    }
                }
            }
            Text("Freistellen und Sticker", style = MaterialTheme.typography.labelLarge)
            ToolListBody("Bilder", listOf(ToolGroup("Freistellen und Sticker", ToolPart.FREI.color,
                cutTools(ctx) { pics.map { Uri.fromFile(it.file) } })), heads = false)
            Text("Mehr", style = MaterialTheme.typography.labelLarge)
            // look 17B: in the look of Einstellungen › Werkzeuge › Werkzeug-Listen, like the PDF page
            ToolListBody("Bilder", listOf(ToolGroup("Mehr", ImgBlue,
                ImageExtra.entries.filter { e -> when (e) { ImageExtra.PIXEL -> pics.size == 1; ImageExtra.PAIR -> pics.size in 1..2; else -> true } }.map { e ->
                    ToolItem(e.icon(), e.title, e.text) { extraFromGallery = false; extra = e }
                })), heads = false)
            Text("Größe", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Original", "75 %", "50 %", "25 %", "max. 1080 px", "max. 1600 px", "max. 2048 px").forEachIndexed { i, l ->
                    FilterChip(sizeChoice == i, { sizeChoice = i }, label = { Text(l) })
                }
            }
            Text("Format", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(format == null, { format = null }, label = { Text("Wie Original") })
                ImageOps.Format.entries.forEach { f -> FilterChip(format == f, { format = f }, label = { Text(f.label) }) }
            }
            if (format != ImageOps.Format.PNG) {
                Text("Qualität ${quality.toInt()} % (weniger = kleinere Datei)", style = MaterialTheme.typography.labelLarge)
                Slider(quality, { quality = it }, valueRange = 30f..100f)
            }
            val b = busy
            if (b != null) BusyRow(b)
            else Button(onClick = { runAll(null) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (pics.size == 1) "Speichern" else "${anz(pics.size, "Bild")} speichern")
            }
            Text("Gespeicherte Bilder enthalten keine Metadaten (kein Standort, keine Kameradaten).",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * The picture with a crop frame: corners resize, inside moves. [crop] = left, top, right, bottom as fractions;
 * null = whole picture (or the largest centred frame of [aspect]).
 */
@Composable
internal fun CropPreview(bm: Bitmap, cropOn: Boolean, aspect: Float?, crop: FloatArray?, high: androidx.compose.ui.unit.Dp = 420.dp, onCrop: (FloatArray) -> Unit) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    val ratio = bm.width.toFloat() / bm.height
    val density = LocalDensity.current
    val handle = with(density) { 28.dp.toPx() }
    // aspect of the frame in picture fractions: (w/h of frame) / (w/h of picture)
    fun initial(): FloatArray {
        val a = aspect ?: return floatArrayOf(0f, 0f, 1f, 1f)
        val k = a / ratio
        return if (k <= 1f) floatArrayOf((1 - k) / 2, 0f, (1 + k) / 2, 1f) else floatArrayOf(0f, (1 - 1 / k) / 2, 1f, (1 + 1 / k) / 2)
    }
    val c = crop ?: initial()
    val latest by rememberUpdatedState(crop)
    LaunchedEffect(cropOn, aspect) { if (cropOn && crop == null) onCrop(initial()) }
    Box(Modifier.fillMaxWidth().heightIn(max = high), contentAlignment = Alignment.Center) {
        Box(Modifier.aspectRatio(ratio).clip(rs(8)).onSizeChanged { size = it }
            .then(if (!cropOn) Modifier else Modifier.pointerInput(aspect, size) {
                var mode = -1 // 0..3 corners (tl, tr, br, bl), 4 move
                var cur = c.copyOf()
                detectDragGestures(onDragStart = { p ->
                    cur = (latest ?: initial()).copyOf()
                    val w = size.width.toFloat(); val h = size.height.toFloat()
                    val corners = listOf(Offset(cur[0] * w, cur[1] * h), Offset(cur[2] * w, cur[1] * h), Offset(cur[2] * w, cur[3] * h), Offset(cur[0] * w, cur[3] * h))
                    mode = corners.indexOfFirst { (it - p).getDistance() < handle * 1.4f }
                    if (mode < 0 && p.x / w in cur[0]..cur[2] && p.y / h in cur[1]..cur[3]) mode = 4
                }) { ch, d ->
                    ch.consume()
                    if (size.width == 0 || mode < 0) return@detectDragGestures
                    val dx = d.x / size.width; val dy = d.y / size.height
                    val min = .08f
                    when (mode) {
                        4 -> {
                            val w = cur[2] - cur[0]; val h = cur[3] - cur[1]
                            val l = (cur[0] + dx).coerceIn(0f, 1f - w); val t = (cur[1] + dy).coerceIn(0f, 1f - h)
                            cur = floatArrayOf(l, t, l + w, t + h)
                        }
                        else -> {
                            var l = cur[0]; var t = cur[1]; var r = cur[2]; var b = cur[3]
                            when (mode) { 0 -> { l += dx; t += dy }; 1 -> { r += dx; t += dy }; 2 -> { r += dx; b += dy }; else -> { l += dx; b += dy } }
                            l = l.coerceIn(0f, r - min); r = r.coerceIn(l + min, 1f); t = t.coerceIn(0f, b - min); b = b.coerceIn(t + min, 1f)
                            if (aspect != null) {
                                // keep the ratio: height follows the width, anchored at the opposite corner
                                val k = aspect / ratio
                                val hNeed = (r - l) / k
                                if (mode == 0 || mode == 1) t = (b - hNeed).coerceAtLeast(0f) else b = (t + hNeed).coerceAtMost(1f)
                                val hGot = b - t
                                val wFit = hGot * k
                                if (mode == 0 || mode == 3) l = r - wFit else r = l + wFit
                            }
                            cur = floatArrayOf(l, t, r, b)
                        }
                    }
                    onCrop(cur)
                }
            })) {
            Image(bm.asImageBitmap(), "Vorschau", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            if (cropOn) Canvas(Modifier.fillMaxSize()) {
                val w = this.size.width; val h = this.size.height
                val l = c[0] * w; val t = c[1] * h; val r = c[2] * w; val b = c[3] * h
                val shade = Color.Black.copy(alpha = .5f)
                drawRect(shade, Offset.Zero, Size(w, t))
                drawRect(shade, Offset(0f, b), Size(w, h - b))
                drawRect(shade, Offset(0f, t), Size(l, b - t))
                drawRect(shade, Offset(r, t), Size(w - r, b - t))
                drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(2.dp.toPx()))
                listOf(Offset(l, t), Offset(r, t), Offset(r, b), Offset(l, b)).forEach { drawCircle(Color.White, 8.dp.toPx(), it) }
            }
        }
    }
}
