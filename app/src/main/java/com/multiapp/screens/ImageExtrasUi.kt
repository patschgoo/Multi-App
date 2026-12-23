package com.multiapp.screens

import android.net.Uri
import com.multiapp.ui.anz

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.multiapp.data.ErrorText
import com.multiapp.data.ImageExtras
import com.multiapp.data.ImageOps
import com.multiapp.data.ToolFiles
import com.multiapp.ui.Nav
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The extra picture tools of Werkzeuge › Bilder › Mehr (picked 13A). */
enum class ImageExtra(val title: String, val text: String) {
    CONVERT("Format umwandeln", "z. B. HEIC oder WebP → JPG, PNG → JPG"),
    TEXT("Text, Wasserzeichen", "Text oder © auf das Bild, auch über das ganze Bild"),
    PIXEL("Verpixeln", "Gesichter, Kennzeichen oder Namen unkenntlich machen"),
    PAIR("Nebeneinander", "Zwei Bilder zu einem, neben- oder untereinander"),
}

fun ImageExtra.icon() = when (this) {
    ImageExtra.CONVERT -> Icons.Rounded.Transform
    ImageExtra.TEXT -> Icons.Rounded.TextFields
    ImageExtra.PIXEL -> Icons.Rounded.BlurOn
    ImageExtra.PAIR -> Icons.Rounded.ViewColumn
}

/** „Mehr“ for chosen pictures: the usual editor or one of the extra tools. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImageMoreSheet(count: Int, uris: List<Uri>, onEdit: () -> Unit, onPick: (ImageExtra) -> Unit, onDismiss: () -> Unit) {
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss) {
        // look 17B: the tools in the look of Einstellungen › Werkzeuge › Werkzeug-Listen, like the PDF page
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
            val items = listOf(ToolItem(Icons.Rounded.Tune, "Bearbeiten", "Größe, Zuschneiden, Drehen, Format, Qualität") { onDismiss(); onEdit() }) +
                // tools that don't fit the choice stay hidden (like the selection bars)
                ImageExtra.entries.filter { e -> when (e) { ImageExtra.PIXEL -> count == 1; ImageExtra.PAIR -> count in 1..2; else -> true } }
                    .map { e -> ToolItem(e.icon(), e.title, e.text) { onDismiss(); onPick(e) } }
            val cut = cutTools(LocalContext.current) { uris }.map { t -> ToolItem(t.icon, t.title, t.text) { onDismiss(); t.onClick() } }
            ToolListBody("Bilder", listOf(ToolGroup("Freistellen und Sticker", ToolPart.FREI.color, cut), ToolGroup("Mehr", ImgBlue, items)), heads = true)
        }
    }
}

/** Shown instead of the editor while an extra tool is open. [files] = the chosen pictures (work copies). */
@Composable
internal fun ImageExtraPage(nav: Nav, tool: ImageExtra, files: List<File>, onAdd: () -> Unit, onBack: () -> Unit, onSaved: (List<ToolFiles.Saved>) -> Unit) {
    BackHandler { onBack() }
    when (tool) {
        ImageExtra.CONVERT -> ConvertPage(nav, files, onBack, onSaved)
        ImageExtra.TEXT -> TextPage(nav, files, onBack, onSaved)
        ImageExtra.PIXEL -> PixelPage(nav, files.first(), onBack, onSaved)
        ImageExtra.PAIR -> PairPage(nav, files, onAdd, onBack, onSaved)
    }
}

private fun mimeOf(f: File) = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "image/jpeg"

/** Keeps PNG as PNG (sharp edges, transparency), everything else becomes JPG. */
private fun outFormat(f: File) = if (mimeOf(f) == "image/png") ImageOps.Format.PNG else ImageOps.Format.JPEG

private suspend fun saveBitmap(ctx: android.content.Context, src: File, tag: String, bm: Bitmap, fmt: ImageOps.Format = outFormat(src)) =
    withContext(Dispatchers.IO) {
        ToolFiles.save(ctx, true, "", ImageOps.outName(src.name, tag, fmt), fmt.mime, ToolFiles.EDITED) { bm.compress(fmt.cf, if (fmt == ImageOps.Format.PNG) 100 else 92, it) }
    }

@Composable
private fun PageFrame(title: String, nav: Nav, onBack: () -> Unit, busy: String?, button: String, enabled: Boolean, onGo: () -> Unit,
                      content: @Composable ColumnScope.() -> Unit) {
    Scaffold(topBar = { ToolBar(title, nav, onBack) }, bottomBar = {
        Surface(tonalElevation = 3.dp) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)) {
                if (busy != null) BusyRow(busy) else Button(onClick = onGo, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text(button) }
            }
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
private fun Preview(bm: Bitmap?) {
    if (bm == null) { Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return }
    Box(Modifier.fillMaxWidth().heightIn(max = 400.dp), contentAlignment = Alignment.Center) {
        Image(bm.asImageBitmap(), "Vorschau", Modifier.aspectRatio(bm.width.toFloat() / bm.height).clip(rs(8)), contentScale = ContentScale.Fit)
    }
}

// ---------- convert ----------
@Composable
private fun ConvertPage(nav: Nav, files: List<File>, onBack: () -> Unit, onSaved: (List<ToolFiles.Saved>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var fmt by remember { mutableIntStateOf(0) }
    var quality by remember { mutableFloatStateOf(90f) }
    var busy by remember { mutableStateOf<String?>(null) }
    val f = ImageOps.Format.entries[fmt]
    PageFrame("Format umwandeln", nav, onBack, busy, if (files.size == 1) "Als ${f.label} speichern" else "${anz(files.size, "Bild")} als ${f.label} speichern", true, onGo = {
        busy = "Wird umgewandelt …"
        scope.launch {
            val out = mutableListOf<ToolFiles.Saved>(); var failed = 0
            files.forEach { src ->
                runCatching { withContext(Dispatchers.IO) {
                    ToolFiles.save(ctx, true, "", ImageOps.outName(src.name, f.ext, f), f.mime, ToolFiles.EDITED) { o -> ImageOps.process(src, ImageOps.Job(quality = quality.toInt(), format = f), o) }
                } }.onSuccess { out += it }.onFailure { failed++ }
            }
            busy = null
            if (failed > 0) toast(ctx, "${anz(failed, "Bild")} konnten nicht umgewandelt werden")
            if (out.isNotEmpty()) onSaved(out)
        }
    }) {
        Text(if (files.size == 1) files[0].name else "${anz(files.size, "Bild")}", style = MaterialTheme.typography.titleSmall)
        val from = files.map { it.extension.uppercase().ifEmpty { "?" } }.distinct().joinToString(", ")
        Text("Jetzt: $from", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("In", style = MaterialTheme.typography.labelLarge)
        ChoiceRow(ImageOps.Format.entries.map { it.label }, fmt) { fmt = it }
        if (f != ImageOps.Format.PNG) {
            Text("Qualität ${quality.toInt()} %", style = MaterialTheme.typography.labelLarge)
            Slider(quality, { quality = it }, valueRange = 40f..100f)
        }
        Text("JPG öffnet überall. PNG behält scharfe Kanten und Transparenz, ist aber größer. WebP ist am kleinsten. " +
            "Metadaten (Standort, Kamera) werden dabei entfernt.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------- text / watermark ----------
@Composable
private fun TextPage(nav: Nav, files: List<File>, onBack: () -> Unit, onSaved: (List<ToolFiles.Saved>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("© ") }
    var pos by remember { mutableIntStateOf(8) }
    var size by remember { mutableFloatStateOf(5f) }
    var white by remember { mutableStateOf(true) }
    var alpha by remember { mutableFloatStateOf(.75f) }
    var base by remember { mutableStateOf<Bitmap?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { base = withContext(Dispatchers.IO) { runCatching { ImageOps.decode(files.first(), 1200) }.getOrNull() } }
    LaunchedEffect(base, text, pos, size, white, alpha) {
        val b = base ?: return@LaunchedEffect
        delay(120)
        val m = ImageExtras.Mark(text, pos, size, white, alpha)
        preview = withContext(Dispatchers.Default) { ImageExtras.text(b.copy(Bitmap.Config.ARGB_8888, true), m) }
    }
    PageFrame("Text, Wasserzeichen", nav, onBack, busy, if (files.size == 1) "Speichern" else "${anz(files.size, "Bild")} speichern", text.isNotBlank(), onGo = {
        val m = ImageExtras.Mark(text, pos, size, white, alpha)
        busy = "Wird gespeichert …"
        scope.launch {
            val out = mutableListOf<ToolFiles.Saved>(); var failed = 0
            files.forEach { src ->
                runCatching {
                    val bm = withContext(Dispatchers.IO) { ImageExtras.text(ImageOps.decode(src, 4096), m) }
                    try { saveBitmap(ctx, src, "text", bm) } finally { bm.recycle() }
                }.onSuccess { out += it }.onFailure { failed++ }
            }
            busy = null
            if (failed > 0) toast(ctx, "${anz(failed, "Bild")} konnten nicht gespeichert werden")
            if (out.isNotEmpty()) onSaved(out)
        }
    }) {
        Preview(preview ?: base)
        OutlinedTextField(text, { text = it.take(60) }, label = { Text("Text") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Wo", style = MaterialTheme.typography.labelLarge)
        // 3×3 places plus „Über das ganze Bild“
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (r in 0..2) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (c in 0..2) {
                    val i = r * 3 + c
                    FilterChip(pos == i, { pos = i }, label = { Text(listOf("↖", "↑", "↗", "←", "•", "→", "↙", "↓", "↘")[i]) }, modifier = Modifier.width(56.dp))
                }
            }
        }
        FilterChip(pos == ImageExtras.TILE, { pos = ImageExtras.TILE }, label = { Text("Über das ganze Bild (schräg, wiederholt)") })
        Text("Größe", style = MaterialTheme.typography.labelLarge)
        Slider(size, { size = it }, valueRange = 2f..14f)
        ChoiceRow(listOf("Weiß", "Schwarz"), if (white) 0 else 1) { white = it == 0 }
        Text("Deckkraft ${(alpha * 100).toInt()} %", style = MaterialTheme.typography.labelLarge)
        Slider(alpha, { alpha = it }, valueRange = .15f..1f)
        if (files.size > 1) Text("Der Text kommt auf alle ${anz(files.size, "Bild")}, an dieselbe Stelle.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------- pixelate ----------
@Composable
private fun PixelPage(nav: Nav, file: File, onBack: () -> Unit, onSaved: (List<ToolFiles.Saved>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val areas = remember { mutableStateListOf<FloatArray>() }
    var drawing by remember { mutableStateOf<FloatArray?>(null) }
    var block by remember { mutableIntStateOf(1) }
    var base by remember { mutableStateOf<Bitmap?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    val blockPct = listOf(1.5f, 3f, 5f)[block]
    LaunchedEffect(Unit) { base = withContext(Dispatchers.IO) { runCatching { ImageOps.decode(file, 1400) }.getOrNull() } }
    LaunchedEffect(base, areas.size, block) {
        val b = base ?: return@LaunchedEffect
        val l = areas.toList()
        preview = withContext(Dispatchers.Default) { ImageExtras.pixelate(b.copy(Bitmap.Config.ARGB_8888, true), l, blockPct) }
    }
    PageFrame("Verpixeln", nav, onBack, busy, "Speichern", areas.isNotEmpty(), onGo = {
        val l = areas.toList()
        busy = "Wird gespeichert …"
        scope.launch {
            runCatching {
                val bm = withContext(Dispatchers.IO) { ImageExtras.pixelate(ImageOps.decode(file, 4096), l, blockPct) }
                try { saveBitmap(ctx, file, "verpixelt", bm) } finally { bm.recycle() }
            }.onSuccess { onSaved(listOf(it)) }.onFailure { toast(ctx, "Fehler: " + ErrorText.of(it)) }
            busy = null
        }
    }) {
        Text("Mit dem Finger Rechtecke über das ziehen, was unkenntlich werden soll.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        val bm = preview ?: base
        if (bm == null) Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else {
            var size by remember { mutableStateOf(IntSize.Zero) }
            Box(Modifier.fillMaxWidth().heightIn(max = 440.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.aspectRatio(bm.width.toFloat() / bm.height).clip(rs(8)).onSizeChanged { size = it }.pointerInput(Unit) {
                    var start = Offset.Zero
                    detectDragGestures(
                        onDragStart = { p -> start = p; drawing = null },
                        onDragEnd = { drawing?.let { a -> if (a[2] - a[0] > .01f && a[3] - a[1] > .01f) areas.add(a) }; drawing = null },
                        onDragCancel = { drawing = null },
                    ) { ch, _ ->
                        ch.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f); val h = size.height.toFloat().coerceAtLeast(1f)
                        val p = ch.position
                        drawing = floatArrayOf(
                            (minOf(start.x, p.x) / w).coerceIn(0f, 1f), (minOf(start.y, p.y) / h).coerceIn(0f, 1f),
                            (maxOf(start.x, p.x) / w).coerceIn(0f, 1f), (maxOf(start.y, p.y) / h).coerceIn(0f, 1f))
                    }
                }) {
                    Image(bm.asImageBitmap(), "Vorschau", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    Canvas(Modifier.fillMaxSize()) {
                        val w = this.size.width; val h = this.size.height
                        (areas + listOfNotNull(drawing)).forEach { a ->
                            drawRect(Color.White, Offset(a[0] * w, a[1] * h), Size((a[2] - a[0]) * w, (a[3] - a[1]) * h), style = Stroke(1.5.dp.toPx()))
                        }
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${areas.size} Bereiche", Modifier.weight(1f))
            TextButton(enabled = areas.isNotEmpty(), onClick = { areas.removeAt(areas.lastIndex) }) { Icon(Icons.Rounded.Undo, null); Text(" Rückgängig") }
            TextButton(enabled = areas.isNotEmpty(), onClick = { areas.clear() }) { Text("Alle weg") }
        }
        Text("Kästchen", style = MaterialTheme.typography.labelLarge)
        ChoiceRow(listOf("Fein", "Mittel", "Grob"), block) { block = it }
    }
}

// ---------- side by side ----------
@Composable
private fun PairPage(nav: Nav, files: List<File>, onAdd: () -> Unit, onBack: () -> Unit, onSaved: (List<ToolFiles.Saved>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var vertical by remember { mutableStateOf(false) }
    var gap by remember { mutableIntStateOf(1) }
    var white by remember { mutableStateOf(true) }
    var swap by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    val two = files.size >= 2
    val gapPct = listOf(0f, 1f, 3f)[gap]
    val pair = if (two) (if (swap) listOf(files[1], files[0]) else files.take(2)) else emptyList()
    LaunchedEffect(pair, vertical, gap, white) {
        if (!two) return@LaunchedEffect
        preview = withContext(Dispatchers.IO) {
            runCatching {
                val a = ImageOps.decode(pair[0], 700); val b = ImageOps.decode(pair[1], 700)
                ImageExtras.combine(a, b, vertical, gapPct, white, 1200).also { a.recycle(); b.recycle() }
            }.getOrNull()
        }
    }
    PageFrame("Nebeneinander", nav, onBack, busy, "Speichern", two, onGo = {
        busy = "Wird gespeichert …"
        scope.launch {
            runCatching {
                val bm = withContext(Dispatchers.IO) {
                    val a = ImageOps.decode(pair[0], 3000); val b = ImageOps.decode(pair[1], 3000)
                    ImageExtras.combine(a, b, vertical, gapPct, white).also { a.recycle(); b.recycle() }
                }
                try { saveBitmap(ctx, pair[0], "zusammen", bm, ImageOps.Format.JPEG) } finally { bm.recycle() }
            }.onSuccess { onSaved(listOf(it)) }.onFailure { toast(ctx, "Fehler: " + ErrorText.of(it)) }
            busy = null
        }
    }) {
        if (!two) {
            Text("Noch ein zweites Bild wählen.", style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.AddPhotoAlternate, null); Spacer(Modifier.width(6.dp)); Text("Zweites Bild wählen") }
            return@PageFrame
        }
        Preview(preview)
        ChoiceRow(listOf("Nebeneinander", "Untereinander"), if (vertical) 1 else 0) { vertical = it == 1 }
        Text("Abstand", style = MaterialTheme.typography.labelLarge)
        ChoiceRow(listOf("Keiner", "Schmal", "Breit"), gap) { gap = it }
        if (gap > 0) ChoiceRow(listOf("Weiß", "Schwarz"), if (white) 0 else 1) { white = it == 0 }
        OutlinedButton(onClick = { swap = !swap }) { Icon(Icons.Rounded.SwapHoriz, null); Spacer(Modifier.width(6.dp)); Text("Tauschen") }
        if (files.size > 2) Text("Es werden die ersten zwei Bilder verwendet.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
