package com.multiapp.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.multiapp.ui.LongChip
import com.multiapp.ui.Nav
import com.multiapp.ui.rs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Listens to one sensor while the composable is shown. */
@Composable
private fun SensorListen(type: Int, onValues: (FloatArray) -> Unit): Boolean {
    val ctx = LocalContext.current
    val sm = remember { ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    val sensor = remember(type) { sm.getDefaultSensor(type) }
    val cb by rememberUpdatedState(onValues)
    DisposableEffect(sensor) {
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { cb(e.values.clone()) }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (sensor != null) sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(l) }
    }
    return sensor != null
}

@Composable
private fun NoSensor(what: String) = Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
    Text("Dieses Handy hat keinen $what.", color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Werkzeuge › Messen (picked 16A): Wasserwaage, Lineal, Kompass, Lupe. */
@Composable
fun MeasureTool(nav: Nav, onBack: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("Wasserwaage", "Lineal", "Kompass", "Lupe")
    Scaffold(topBar = { ToolBar("Messen", nav, onBack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            LazyRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tabs.forEachIndexed { i, t -> item(t) { LongChip(tab == i, t) { tab = i } } }
            }
            Box(Modifier.fillMaxSize()) {
                when (tab) {
                    0 -> SpiritLevel()
                    1 -> Ruler()
                    2 -> Compass()
                    else -> Magnifier()
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ Wasserwaage

@Composable
private fun SpiritLevel() {
    var g by remember { mutableStateOf(floatArrayOf(0f, 0f, 9.81f)) }
    var zero by rememberSaveable { mutableStateOf(listOf(0f, 0f)) }
    val has = SensorListen(Sensor.TYPE_ACCELEROMETER) { v ->
        val a = 0.15f
        g = floatArrayOf(g[0] + a * (v[0] - g[0]), g[1] + a * (v[1] - g[1]), g[2] + a * (v[2] - g[2]))
    }
    if (!has) { NoSensor("Beschleunigungssensor"); return }
    val deg = 57.29578f
    // flat: tilt left/right and forward/back; upright (phone on its edge): the angle of the edge
    val flat = abs(g[2]) > 6f
    val rollRaw = atan2(g[0], g[2]) * deg
    val pitchRaw = atan2(g[1], g[2]) * deg
    val edgeRaw = atan2(g[0], g[1]) * deg
    val x = (if (flat) rollRaw else edgeRaw) - zero[0]
    val y = (if (flat) pitchRaw else 0f) - zero[1]
    val level = abs(x) < 0.5f && abs(y) < 0.5f
    val ok = com.multiapp.ui.Status.GUT.fg(); val accent = MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(if (flat) "Flach hinlegen: Fläche prüfen" else "Auf die Kante stellen: Kante prüfen",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Canvas(Modifier.size(280.dp)) {
            val r = size.minDimension / 2; val c = Offset(size.width / 2, size.height / 2)
            drawCircle(if (level) ok.copy(alpha = .25f) else Color(0x22888888), r, c)
            drawCircle(Color(0x66888888), r, c, style = Stroke(3f))
            drawCircle(Color(0x66888888), r * 0.18f, c, style = Stroke(3f))
            drawLine(Color(0x44888888), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 2f)
            drawLine(Color(0x44888888), Offset(c.x, c.y - r), Offset(c.x, c.y + r), 2f)
            // bubble moves opposite to the tilt, up to 20°
            val bx = (-x / 20f).coerceIn(-1f, 1f) * r * 0.82f
            val by = (y / 20f).coerceIn(-1f, 1f) * r * 0.82f
            drawCircle(if (level) ok else accent, r * 0.15f, Offset(c.x + bx, c.y + by))
        }
        Text(if (flat) "${fmt1(x)}°  ·  ${fmt1(y)}°" else "${fmt1(x)}°", fontSize = 40.sp, fontWeight = FontWeight.SemiBold,
            color = if (level) ok else MaterialTheme.colorScheme.onSurface)
        com.multiapp.ui.WrapRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { zero = listOf(if (flat) rollRaw else edgeRaw, if (flat) pitchRaw else 0f) }) { Text("Hier auf 0 setzen") }
            if (zero != listOf(0f, 0f)) OutlinedButton(onClick = { zero = listOf(0f, 0f) }) { Text("Zurücksetzen") }
        }
    }
}

private fun fmt1(f: Float) = String.format(java.util.Locale.GERMANY, "%.1f", f)

// ------------------------------------------------------------------------------------------------ Lineal

@Composable
private fun Ruler() {
    val dm = LocalContext.current.resources.displayMetrics
    val pxPerMm = dm.ydpi / 25.4f
    val onSurf = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    var mark by remember { mutableFloatStateOf(-1f) }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize().pointerTap { y -> mark = y }) {
            val p = android.graphics.Paint().apply { color = android.graphics.Color.argb(255, (onSurf.red * 255).toInt(), (onSurf.green * 255).toInt(), (onSurf.blue * 255).toInt()); textSize = 30f; isAntiAlias = true }
            // left: centimetres; right: inches
            var mm = 0
            while (mm * pxPerMm < size.height) {
                val y = mm * pxPerMm
                val len = when { mm % 10 == 0 -> 70f; mm % 5 == 0 -> 48f; else -> 28f }
                drawLine(onSurf, Offset(0f, y), Offset(len, y), if (mm % 10 == 0) 3f else 1.5f)
                if (mm % 10 == 0 && mm > 0) drawContext.canvas.nativeCanvas.drawText("${mm / 10}", 80f, y + 10f, p)
                mm++
            }
            val pxPerIn = dm.ydpi
            var s = 0
            while (s * pxPerIn / 8f < size.height) {
                val y = s * pxPerIn / 8f
                val len = when { s % 8 == 0 -> 70f; s % 4 == 0 -> 48f; s % 2 == 0 -> 34f; else -> 22f }
                drawLine(onSurf, Offset(size.width - len, y), Offset(size.width, y), if (s % 8 == 0) 3f else 1.5f)
                if (s % 8 == 0 && s > 0) drawContext.canvas.nativeCanvas.drawText("${s / 8}", size.width - 110f, y + 10f, p)
                s++
            }
            if (mark >= 0f) drawLine(accent, Offset(0f, mark), Offset(size.width, mark), 4f)
        }
        Column(Modifier.align(Alignment.Center).background(MaterialTheme.colorScheme.surfaceContainer, rs(16)).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (mark >= 0f) {
                val mmv = mark / pxPerMm
                Text("${fmt1(mmv / 10f)} cm", fontSize = 34.sp, fontWeight = FontWeight.SemiBold)
                Text("${String.format(java.util.Locale.GERMANY, "%.2f", mark / dm.ydpi)} Zoll", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else Text("Gegenstand an die obere Kante legen\nund beim Ende tippen", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("links cm · rechts Zoll · Genauigkeit hängt vom Bildschirm ab", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp))
    }
}

/** Tap and drag anywhere: reports the y position in px (from the top of the canvas). */
private fun Modifier.pointerTap(onY: (Float) -> Unit): Modifier = this.then(
    Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            onY(down.position.y)
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull() ?: break
                if (!ch.pressed) break
                onY(ch.position.y); ch.consume()
            }
        }
    })

// ------------------------------------------------------------------------------------------------ Kompass

@Composable
private fun Compass() {
    var heading by remember { mutableFloatStateOf(0f) }
    val rot = remember { FloatArray(9) }; val ori = remember { FloatArray(3) }
    fun update(az: Float) {
        // smooth across the 0/360 jump
        var d = az - heading
        if (d > 180) d -= 360f; if (d < -180) d += 360f
        heading = (heading + d * 0.2f + 360f) % 360f
    }
    val hasRv = SensorListen(Sensor.TYPE_ROTATION_VECTOR) { v ->
        SensorManager.getRotationMatrixFromVector(rot, v)
        SensorManager.getOrientation(rot, ori)
        update(((Math.toDegrees(ori[0].toDouble()).toFloat()) + 360f) % 360f)
    }
    if (!hasRv) { NoSensor("Kompass-Sensor"); return }
    val names = listOf("N", "NO", "O", "SO", "S", "SW", "W", "NW")
    val dir = names[(((heading + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)]
    val onSurf = MaterialTheme.colorScheme.onSurface
    val red = Color(0xFFE53935)
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("${heading.roundToInt()}° $dir", fontSize = 44.sp, fontWeight = FontWeight.SemiBold)
        Canvas(Modifier.size(300.dp)) {
            val r = size.minDimension / 2; val c = Offset(size.width / 2, size.height / 2)
            // fixed pointer at the top = where the phone points
            val tri = Path().apply { moveTo(c.x, c.y - r - 4f); lineTo(c.x - 18f, c.y - r + 30f); lineTo(c.x + 18f, c.y - r + 30f); close() }
            drawPath(tri, onSurf)
            rotate(-heading, c) {
                drawCircle(Color(0x33888888), r * 0.92f, c, style = Stroke(4f))
                val p = android.graphics.Paint().apply { textSize = 46f; isAntiAlias = true; textAlign = android.graphics.Paint.Align.CENTER; isFakeBoldText = true }
                for (dg in 0 until 360 step 10) {
                    val long = dg % 30 == 0
                    rotate(dg.toFloat(), c) { drawLine(if (dg == 0) red else onSurf, Offset(c.x, c.y - r * 0.92f), Offset(c.x, c.y - r * (if (long) 0.80f else 0.86f)), if (long) 4f else 2f) }
                }
                listOf("N" to 0f, "O" to 90f, "S" to 180f, "W" to 270f).forEach { (t, a) ->
                    rotate(a, c) {
                        p.color = if (t == "N") android.graphics.Color.rgb(229, 57, 53) else android.graphics.Color.argb(255, (onSurf.red * 255).toInt(), (onSurf.green * 255).toInt(), (onSurf.blue * 255).toInt())
                        drawContext.canvas.nativeCanvas.drawText(t, c.x, c.y - r * 0.62f, p)
                    }
                }
                val needle = Path().apply { moveTo(c.x, c.y - r * 0.45f); lineTo(c.x - 16f, c.y); lineTo(c.x + 16f, c.y); close() }
                drawPath(needle, red)
                val tail = Path().apply { moveTo(c.x, c.y + r * 0.45f); lineTo(c.x - 16f, c.y); lineTo(c.x + 16f, c.y); close() }
                drawPath(tail, Color(0x88888888))
            }
        }
        Text("Zeigt magnetisch Nord. Handy flach halten, fern von Magneten und Metall. Springt die Anzeige, das Handy in einer liegenden 8 bewegen.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ------------------------------------------------------------------------------------------------ Lupe

@Composable
private fun Magnifier() {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
    if (!granted) {
        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("Die Lupe braucht die Kamera.", Modifier.padding(bottom = 12.dp))
            Button(onClick = { ask.launch(Manifest.permission.CAMERA) }) { Text("Kamera erlauben") }
        }
        return
    }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var view by remember { mutableStateOf<PreviewView?>(null) }
    var zoom by rememberSaveable { mutableFloatStateOf(0.5f) }
    var torch by rememberSaveable { mutableStateOf(false) }
    var frozen by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(zoom, camera) { camera?.cameraControl?.setLinearZoom(zoom) }
    LaunchedEffect(torch, camera) { camera?.cameraControl?.enableTorch(torch) }
    DisposableEffect(Unit) { onDispose { runCatching { ProcessCameraProvider.getInstance(ctx).get().unbindAll() } } }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { c ->
            PreviewView(c).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }.also { pv ->
                view = pv
                val f = ProcessCameraProvider.getInstance(c)
                f.addListener({
                    val provider = f.get()
                    val preview = Preview.Builder().build().also { it.setSurfaceProvider(pv.surfaceProvider) }
                    runCatching { provider.unbindAll(); camera = provider.bindToLifecycle(lifecycle, CameraSelector.DEFAULT_BACK_CAMERA, preview) }
                }, ContextCompat.getMainExecutor(c))
            }
        }, modifier = Modifier.fillMaxSize())
        frozen?.let { Image(it.asImageBitmap(), "Standbild", Modifier.fillMaxSize()) }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x99000000)).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${(1 + zoom * 9).roundToInt()}×", color = Color.White, modifier = Modifier.padding(end = 8.dp))
                Slider(zoom, { zoom = it }, Modifier.weight(1f), enabled = frozen == null)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                FilledTonalIconButton(onClick = { torch = !torch }) { Icon(if (torch) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff, "Licht") }
                FilledTonalIconButton(onClick = { frozen = if (frozen == null) view?.bitmap else null }) {
                    Icon(if (frozen == null) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (frozen == null) "Anhalten" else "Weiter")
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ Lautstärke

/** Werkzeuge › Lautstärke (picked 16A): sound level from the microphone; asks first, nothing is recorded or saved. */
@android.annotation.SuppressLint("MissingPermission")
@Composable
fun SoundMeterTool(nav: Nav, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var running by rememberSaveable { mutableStateOf(true) }
    var now by remember { mutableFloatStateOf(0f) }
    var min by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    var max by remember { mutableFloatStateOf(0f) }
    var sum by remember { mutableStateOf(0.0) }
    var n by remember { mutableIntStateOf(0) }
    val hist = remember { mutableStateListOf<Float>() }
    fun reset() { min = Float.MAX_VALUE; max = 0f; sum = 0.0; n = 0; hist.clear() }

    LaunchedEffect(granted, running) {
        if (!granted || !running) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val rate = 44100
            val buf = maxOf(android.media.AudioRecord.getMinBufferSize(rate, android.media.AudioFormat.CHANNEL_IN_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT), 4096)
            val rec = runCatching {
                android.media.AudioRecord(android.media.MediaRecorder.AudioSource.MIC, rate, android.media.AudioFormat.CHANNEL_IN_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT, buf)
            }.getOrNull() ?: return@withContext
            try {
                if (rec.state != android.media.AudioRecord.STATE_INITIALIZED) return@withContext
                rec.startRecording()
                val data = ShortArray(rate / 8)
                var smooth = 0f
                while (isActive) {
                    val got = rec.read(data, 0, data.size)
                    if (got <= 0) continue
                    var s = 0.0
                    for (i in 0 until got) { val v = data[i].toDouble(); s += v * v }
                    val rms = sqrt(s / got).coerceAtLeast(1.0)
                    // dBFS + 90 ≈ dB(A) for most phone microphones (not calibrated)
                    val db = (20 * log10(rms / 32768.0) + 90).toFloat().coerceIn(0f, 130f)
                    smooth = if (smooth == 0f) db else smooth + 0.4f * (db - smooth)
                    val v = smooth
                    withContext(Dispatchers.Main) {
                        now = v
                        if (v < min) min = v
                        if (v > max) max = v
                        sum += v; n++
                        hist.add(v); if (hist.size > 120) hist.removeAt(0)
                    }
                }
            } finally { runCatching { rec.stop() }; rec.release() }
        }
    }

    Scaffold(topBar = { ToolBar("Lautstärke", nav, onBack) }) { pad ->
        if (!granted) {
            Column(Modifier.padding(pad).fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("Zum Messen der Lautstärke braucht Multi-App das Mikrofon. Es wird nichts aufgenommen oder gespeichert, nur der Pegel angezeigt.",
                    Modifier.padding(bottom = 16.dp))
                Button(onClick = { ask.launch(Manifest.permission.RECORD_AUDIO) }) { Text("Mikrofon erlauben") }
            }
            return@Scaffold
        }
        val level = when { now < 40 -> "Sehr leise"; now < 55 -> "Leise"; now < 70 -> "Gespräch"; now < 85 -> "Laut"; now < 100 -> "Sehr laut, Gehörschutz ab 85 dB"; else -> "Schmerzhaft laut" }
        val col = when { now < 70 -> com.multiapp.ui.Status.GUT; now < 85 -> com.multiapp.ui.Status.ACHTUNG; else -> com.multiapp.ui.Status.FEHLER }.fg()
        Column(Modifier.padding(pad).fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("${now.roundToInt()} dB", fontSize = 64.sp, fontWeight = FontWeight.Bold, color = col)
            Text(level, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Min" to (if (n == 0) 0f else min), "Ø" to (if (n == 0) 0f else (sum / n).toFloat()), "Max" to max).forEach { (l, v) ->
                    Surface(shape = rs(14), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.weight(1f)) {
                        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${v.roundToInt()}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                            Text(l, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            val grid = MaterialTheme.colorScheme.outlineVariant
            Canvas(Modifier.fillMaxWidth().height(140.dp).background(MaterialTheme.colorScheme.surfaceContainerLowest, rs(14)).padding(8.dp)) {
                listOf(40f, 70f, 100f).forEach { d -> val y = size.height * (1 - d / 120f); drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.5f) }
                if (hist.size > 1) {
                    val step = size.width / 119f
                    val path = Path()
                    hist.forEachIndexed { i, v -> val pt = Offset(i * step, size.height * (1 - v / 120f)); if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y) }
                    drawPath(path, col, style = Stroke(4f))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton(onClick = { running = !running }) { Icon(if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (running) "Anhalten" else "Weiter") }
                FilledTonalIconButton(onClick = { reset() }) { Icon(Icons.Rounded.RestartAlt, "Zurücksetzen") }
            }
            Text("Ungefähre Werte: Handy-Mikrofone sind nicht geeicht. Nichts wird aufgenommen oder gespeichert.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
