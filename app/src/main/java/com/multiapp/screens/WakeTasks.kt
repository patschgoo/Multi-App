package com.multiapp.screens

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.multiapp.data.Alarm
import com.multiapp.ui.rs
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt
import kotlin.random.Random

/** Names of the wake-up tasks (features 15A), index = [Alarm.wake]. */
val WAKE_TASKS = listOf("Keine", "Rechnen", "QR-Code", "Schütteln")

/**
 * The task on the ringing page before „Aus“ works (features 15A): a maths problem, scanning the code that was
 * set up (e.g. a QR code in the bathroom), or shaking the phone. Without camera permission the QR task falls
 * back to maths. Dark, big, on the alarm page.
 */
@Composable
fun WakeChallenge(a: Alarm, onSolved: () -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val camOk = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var kind by remember { mutableIntStateOf(if (a.wake == 2 && (!camOk || a.wakeCode.isBlank())) 1 else a.wake) }
    Column(Modifier.fillMaxSize().background(Color(0xFF0E1015)).systemBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Zum Ausschalten", color = Color(0xFFC5C6D0), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 24.dp))
        when (kind) {
            2 -> {
                Text("Scanne deinen Code", color = Color.White, fontSize = 28.sp, textAlign = TextAlign.Center)
                Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(rs(24))) {
                    WakeQrCamera { code -> if (code == a.wakeCode) onSolved() }
                }
                TextButton(onClick = { kind = 1 }) { Text("Geht nicht? Stattdessen rechnen", color = Color(0xFFC5C6D0)) }
            }
            3 -> ShakeTask(onSolved)
            else -> MathTask(onSolved)
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onBack) { Text("Zurück", color = Color(0xFFC5C6D0)) }
    }
}

@Composable
private fun MathTask(onSolved: () -> Unit) {
    // a × b + c with two-digit results, new numbers after a wrong answer
    fun make() = Triple(Random.nextInt(6, 20), Random.nextInt(3, 10), Random.nextInt(1, 30))
    var q by remember { mutableStateOf(make()) }
    var answer by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(q) { runCatching { focus.requestFocus() } }
    fun check() {
        if (answer.trim().toIntOrNull() == q.first * q.second + q.third) onSolved()
        else { wrong = true; answer = ""; q = make() }
    }
    Icon(Icons.Rounded.Calculate, null, tint = Color.White, modifier = Modifier.size(40.dp))
    Text("${q.first} × ${q.second} + ${q.third} = ?", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Light)
    OutlinedTextField(answer, { v -> answer = v.filter { it.isDigit() }.take(5); wrong = false }, Modifier.fillMaxWidth().focusRequester(focus),
        singleLine = true, isError = wrong, textStyle = MaterialTheme.typography.headlineMedium.copy(color = Color.White, textAlign = TextAlign.Center),
        supportingText = { if (wrong) Text("Falsch, hier ist eine neue Aufgabe") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { check() }))
    Button(onClick = { check() }, enabled = answer.isNotBlank(), modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Ausschalten", fontSize = 18.sp) }
}

@Composable
private fun ShakeTask(onSolved: () -> Unit) {
    val ctx = LocalContext.current
    val need = 25
    var shakes by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(SensorManager::class.java)
        val acc = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var last = 0L
        var fired = false
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val (x, y, z) = Triple(e.values[0], e.values[1], e.values[2])
                val g = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
                val now = System.currentTimeMillis()
                if (g > 2.2f && now - last > 220) {
                    last = now; shakes++
                    if (shakes >= need && !fired) { fired = true; onSolved() }
                }
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (acc != null) sm.registerListener(l, acc, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm?.unregisterListener(l) }
    }
    val noSensor = remember { ctx.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) == null }
    if (noSensor) { MathTask(onSolved); return }
    Icon(Icons.Rounded.Vibration, null, tint = Color.White, modifier = Modifier.size(56.dp))
    Text("Schüttle das Handy", color = Color.White, fontSize = 30.sp)
    LinearProgressIndicator(progress = { (shakes.toFloat() / need).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(10.dp).clip(rs(5)))
    Text("$shakes von $need", color = Color(0xFFC5C6D0))
}

/** A small camera view that reports every code it reads (back camera, ML Kit on the phone). */
@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
@Composable
fun WakeQrCamera(onCode: (String) -> Unit) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
    val scanner = remember { BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS).build()) }
    val exec = remember { Executors.newSingleThreadExecutor() }
    val busy = remember { AtomicBoolean(false) }
    DisposableEffect(Unit) { onDispose { runCatching { scanner.close() }; exec.shutdown() } }
    if (!granted) {
        Box(Modifier.fillMaxSize().background(Color(0xFF22252C)), contentAlignment = Alignment.Center) {
            TextButton(onClick = { ask.launch(Manifest.permission.CAMERA) }) { Text("Kamera erlauben") }
        }
        return
    }
    AndroidView(factory = { c ->
        val view = PreviewView(c).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
        val pf = ProcessCameraProvider.getInstance(c)
        pf.addListener({
            val provider = pf.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(exec) { img ->
                val media = img.image
                if (media == null || !busy.compareAndSet(false, true)) { img.close(); return@setAnalyzer }
                scanner.process(InputImage.fromMediaImage(media, img.imageInfo.rotationDegrees))
                    .addOnSuccessListener { l -> l.firstOrNull { !it.rawValue.isNullOrEmpty() }?.rawValue?.let { v -> ContextCompat.getMainExecutor(c).execute { onCode(v) } } }
                    .addOnCompleteListener { img.close(); busy.set(false) }
            }
            runCatching {
                provider.unbindAll()
                provider.bindToLifecycle(lifecycle, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }
        }, ContextCompat.getMainExecutor(c))
        view
    }, modifier = Modifier.fillMaxSize(), onRelease = { runCatching { ProcessCameraProvider.getInstance(it.context).get().unbindAll() } })
}

/** Wake-up task of an alarm in the alarm sheet: chips, and for QR the code to scan, set up once. */
@Composable
fun WakeTaskRow(a: Alarm, onChange: (Alarm) -> Unit) {
    var setup by remember { mutableStateOf(false) }
    Text("Aufgabe zum Ausschalten", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        WAKE_TASKS.forEachIndexed { i, l ->
            FilterChip(a.wake == i, {
                if (i == 2 && a.wakeCode.isBlank()) setup = true else onChange(a.copy(wake = i))
            }, { com.multiapp.ui.FitText(l) }, modifier = Modifier.weight(1f))
        }
    }
    Text(when (a.wake) {
        1 -> "„Aus“ erst nach einer kleinen Rechenaufgabe."
        2 -> "„Aus“ erst, wenn du deinen Code scannst (z. B. ein QR-Code im Bad). " + "Code: " + a.wakeCode.take(24) + if (a.wakeCode.length > 24) "…" else ""
        3 -> "„Aus“ erst nach kräftigem Schütteln."
        else -> "„Aus“ schaltet sofort aus."
    }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (a.wake == 2) TextButton(onClick = { setup = true }) { Icon(Icons.Rounded.QrCodeScanner, null); Text("  Anderen Code scannen") }
    if (setup) AlertDialog(
        onDismissRequest = { setup = false },
        title = { Text("Code festlegen") },
        text = {
            Column {
                Text("Scanne einen QR- oder Barcode, der nicht am Bett liegt. Beim Klingeln musst du genau diesen scannen.",
                    style = MaterialTheme.typography.bodyMedium)
                Box(Modifier.padding(top = 12.dp).fillMaxWidth().aspectRatio(1f).clip(rs(18))) {
                    WakeQrCamera { code -> onChange(a.copy(wake = 2, wakeCode = code)); setup = false }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { setup = false }) { Text("Abbrechen") } },
    )
}
