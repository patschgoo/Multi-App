package com.multiapp.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.multiapp.data.QrScanner
import com.multiapp.ui.Mod
import com.multiapp.ui.Nav
import com.multiapp.ui.fmtDate
import com.multiapp.ui.millisToTime
import com.multiapp.ui.de
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Multi-App's own QR and barcode scanner: camera, torch, from a picture, history. */
@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
fun QrScanScreen(nav: Nav) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { QrScanner.loadHistory(ctx); if (!granted) ask.launch(Manifest.permission.CAMERA) }
    var torch by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    val scanner = remember { BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS).build()) }
    val exec = remember { Executors.newSingleThreadExecutor() }
    val found = remember { AtomicBoolean(false) }
    DisposableEffect(Unit) { onDispose { runCatching { scanner.close() }; exec.shutdown() } }
    LaunchedEffect(torch, camera) { camera?.cameraControl?.enableTorch(torch) }
    fun close() { QrScanner.scanning = false }
    fun hit(b: Barcode) {
        if (!found.compareAndSet(false, true)) return
        com.multiapp.data.Feel.tick(ctx)
        QrScanner.remember(ctx, b)
        QrScanner.result = b
        close()
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u: Uri? ->
        if (u != null) runCatching {
            scanner.process(InputImage.fromFilePath(ctx, u))
                .addOnSuccessListener { l -> l.firstOrNull()?.let { hit(it) } ?: toast(ctx, "Kein Code in diesem Bild gefunden") }
                .addOnFailureListener { toast(ctx, "Bild konnte nicht gelesen werden") }
        }.onFailure { toast(ctx, "Bild konnte nicht gelesen werden") }
    }
    Dialog(onDismissRequest = { close() }, properties = DialogProperties(dismissOnBackPress = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler { if (showHistory) showHistory = false else close() }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (granted) {
                AndroidView(factory = { c ->
                    val view = PreviewView(c).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
                    val pf = ProcessCameraProvider.getInstance(c)
                    pf.addListener({
                        val provider = pf.get()
                        val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                        val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                        analysis.setAnalyzer(exec) { img ->
                            val media = img.image
                            if (media == null || found.get()) { img.close(); return@setAnalyzer }
                            scanner.process(InputImage.fromMediaImage(media, img.imageInfo.rotationDegrees))
                                .addOnSuccessListener { l -> l.firstOrNull { !it.rawValue.isNullOrEmpty() }?.let { b -> ContextCompat.getMainExecutor(c).execute { hit(b) } } }
                                .addOnCompleteListener { img.close() }
                        }
                        runCatching {
                            provider.unbindAll()
                            camera = provider.bindToLifecycle(lifecycle, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                        }.onFailure { toast(c, "Kamera nicht verfügbar") }
                    }, ContextCompat.getMainExecutor(c))
                    view
                }, modifier = Modifier.fillMaxSize(), onRelease = {
                    runCatching { ProcessCameraProvider.getInstance(it.context).get().unbindAll() }
                })
                // the frame to aim at
                Canvas(Modifier.fillMaxSize()) {
                    val side = minOf(size.width, size.height) * .68f
                    val tl = Offset((size.width - side) / 2, (size.height - side) / 2.3f)
                    drawRect(Color.Black.copy(alpha = .45f), Offset.Zero, Size(size.width, tl.y))
                    drawRect(Color.Black.copy(alpha = .45f), Offset(0f, tl.y + side), Size(size.width, size.height - tl.y - side))
                    drawRect(Color.Black.copy(alpha = .45f), Offset(0f, tl.y), Size(tl.x, side))
                    drawRect(Color.Black.copy(alpha = .45f), Offset(tl.x + side, tl.y), Size(size.width - tl.x - side, side))
                    drawRoundRect(Color.White, tl, Size(side, side), CornerRadius(24.dp.toPx()), style = Stroke(3.dp.toPx()))
                }
            } else Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Für den Scanner braucht Multi-App die Kamera. Das Bild bleibt auf dem Handy.", color = Color.White, textAlign = TextAlign.Center)
                Button(onClick = { ask.launch(Manifest.permission.CAMERA) }, modifier = Modifier.padding(top = 16.dp)) { Text("Kamera erlauben") }
                TextButton(onClick = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Stattdessen ein Bild wählen", color = Color.White) }
            }
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { close() }) { Icon(Icons.Rounded.Close, "Schließen", tint = Color.White) }
                Text("QR- oder Barcode scannen", color = Color.White, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Code in den Rahmen halten", color = Color.White.copy(alpha = .85f), modifier = Modifier.padding(bottom = 18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RoundBtn(Icons.Rounded.PhotoLibrary, "Aus Bild") { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    if (granted) RoundBtn(if (torch) Icons.Rounded.FlashlightOff else Icons.Rounded.FlashlightOn, if (torch) "Licht aus" else "Licht", torch) { torch = !torch }
                    RoundBtn(Icons.Rounded.History, "Verlauf") { showHistory = true }
                }
            }
            if (showHistory) QrHistory(nav, onClose = { showHistory = false }) { close() }
        }
    }
}

@Composable
private fun RoundBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean = false, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(rs(16)).clickable(onClick = onClick).padding(8.dp)) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(if (on) Color.White else Color.White.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (on) Color.Black else Color.White)
        }
        Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Earlier scans: copy, share, open links, keep as a note. */
@Composable
private fun QrHistory(nav: Nav, onClose: () -> Unit, onLeave: () -> Unit) {
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Zurück zum Scanner") }
                Text("Verlauf", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (QrScanner.history.isNotEmpty()) TextButton(onClick = { confirm = true }) { Text("Leeren") }
            }
            if (QrScanner.history.isEmpty()) Text("Noch nichts gescannt. Die letzten 100 Codes erscheinen hier; sie bleiben nur auf diesem Handy.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp))
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(QrScanner.history.toList(), key = { it.time }) { e ->
                    var menu by remember { mutableStateOf(false) }
                    val url = e.raw.startsWith("http://", true) || e.raw.startsWith("https://", true)
                    Surface(onClick = { menu = true }, shape = rs(14), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                        Box {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text("${e.kind} · ${fmtDate(e.time)} ${millisToTime(e.time).de()}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(e.raw, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                            DropdownMenu(menu, { menu = false }) {
                                if (url) DropdownMenuItem(text = { Text("Öffnen") }, onClick = {
                                    menu = false
                                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(e.raw))) }.onFailure { toast(ctx, "Keine App gefunden") }
                                })
                                DropdownMenuItem(text = { Text("Kopieren") }, onClick = {
                                    menu = false
                                    (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                                        .setPrimaryClip(android.content.ClipData.newPlainText("QR", e.raw))
                                    toast(ctx, "Kopiert")
                                })
                                DropdownMenuItem(text = { Text("Teilen") }, onClick = {
                                    menu = false
                                    runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, e.raw), "Teilen")) }
                                })
                                DropdownMenuItem(text = { Text("Als Notiz speichern") }, onClick = { menu = false; onLeave(); nav.open(Mod.NOTIZEN, "text:" + e.raw) })
                                DropdownMenuItem(text = { Text("Aus dem Verlauf löschen") }, onClick = { menu = false; QrScanner.forget(ctx, e) })
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirm) com.multiapp.ui.ConfirmDialog("Verlauf leeren?", "Alle gespeicherten Scans werden gelöscht.", onDismiss = { confirm = false }) { QrScanner.clearHistory(ctx) }
}
