package com.multiapp.screens

import androidx.compose.foundation.combinedClickable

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
import androidx.compose.ui.geometry.Rect
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
    var showDesigns by remember { mutableStateOf(false) }
    var design by remember { mutableIntStateOf(com.multiapp.data.Store.prefs.qrDesign.coerceIn(0, QR_DESIGNS.lastIndex)) }
    val outerTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val outerBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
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
        BackHandler { if (showHistory) showHistory = false else if (showDesigns) showDesigns = false else close() }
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
            } else Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Für den Scanner braucht Multi-App die Kamera. Das Bild bleibt auf dem Handy.", color = Color.White, textAlign = TextAlign.Center)
                Button(onClick = { ask.launch(Manifest.permission.CAMERA) }, modifier = Modifier.padding(top = 16.dp)) { Text("Kamera erlauben") }
                TextButton(onClick = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Stattdessen ein Bild wählen", color = Color.White) }
            }
            // Insets: a dialog window does not always get them, so the app's own values count too
            val topPad = maxOf(outerTop, WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
            val bottomPad = maxOf(outerBottom, WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // free room between the title row and the buttons; the frame sits in its middle, the hint right below it
                val top = topPad + 64.dp
                val bottom = bottomPad + 124.dp
                val room = maxHeight - top - bottom
                val side = minOf(maxWidth * .72f, room - 56.dp).coerceAtLeast(120.dp)
                val frameTop = top + (room - side - 40.dp) / 2
                if (granted) {
                    val t by rememberInfiniteTransition(label = "qr").animateFloat(0f, 1f,
                        infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "qrT")
                    val accent = MaterialTheme.colorScheme.primary
                    Canvas(Modifier.fillMaxSize()) {
                        val l = (size.width - side.toPx()) / 2
                        drawQrFrame(design, Rect(Offset(l, frameTop.toPx()), Size(side.toPx(), side.toPx())), t, accent)
                    }
                    Text("Code in den Rahmen halten", color = Color.White, textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().padding(top = frameTop + side + 18.dp, start = 24.dp, end = 24.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = topPad).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { close() }) { Icon(Icons.Rounded.Close, "Schließen", tint = Color.White) }
                Text("QR- oder Barcode scannen", color = Color.White, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (granted) IconButton(onClick = { showDesigns = !showDesigns }) { Icon(Icons.Rounded.Palette, "Rahmen-Design", tint = Color.White) }
            }
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = bottomPad + 12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                RoundBtn(Icons.Rounded.PhotoLibrary, "Aus Bild") { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                if (granted) RoundBtn(if (torch) Icons.Rounded.FlashlightOff else Icons.Rounded.FlashlightOn, if (torch) "Licht aus" else "Licht", torch) { torch = !torch }
                RoundBtn(Icons.Rounded.History, "Verlauf") { showHistory = true }
            }
            if (showDesigns) DesignPicker(design, bottomPad, onPick = { d ->
                design = d
                com.multiapp.data.Store.prefs = com.multiapp.data.Store.prefs.copy(qrDesign = d); com.multiapp.data.Store.save()
            }) { showDesigns = false }
            if (showHistory) QrHistory(nav, onClose = { showHistory = false }) { close() }
        }
    }
}

/** Row of frame looks, each a small live preview. */
@Composable
private fun DesignPicker(current: Int, bottomPad: androidx.compose.ui.unit.Dp, onPick: (Int) -> Unit, onClose: () -> Unit) {
    val t by rememberInfiniteTransition(label = "qrPick").animateFloat(0f, 1f,
        infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "qrPickT")
    val accent = MaterialTheme.colorScheme.primary
    Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = onClose)) {
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(Color(0xF2121418)).clickable(interactionSource = null, indication = null) {}
            .padding(bottom = bottomPad + 12.dp, top = 14.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Rahmen-Design", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Text(QR_DESIGNS[current].let { "${it.first}: ${it.second}" }, color = Color.White.copy(alpha = .7f),
                        style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Check, "Fertig", tint = Color.White) }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(QR_DESIGNS) { i, (name, _) ->
                    val on = i == current
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(84.dp).clip(rs(16)).clickable { onPick(i) }.padding(4.dp)) {
                        Box(Modifier.size(76.dp).clip(rs(16))
                            .background(Brush.linearGradient(listOf(Color(0xFF59606E), Color(0xFF2A2E36))))
                            .then(if (on) Modifier.border(2.5.dp, accent, rs(16)) else Modifier)) {
                            Canvas(Modifier.fillMaxSize()) {
                                val side = size.minDimension * .62f
                                drawQrFrame(i, Rect(Offset((size.width - side) / 2, (size.height - side) / 2), Size(side, side)), t, accent, thick = 1.9f)
                            }
                        }
                        Text(name, color = if (on) accent else Color.White, style = MaterialTheme.typography.labelMedium,
                            maxLines = 1, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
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

/** Earlier scans: copy, share, open links, keep as a note. Tap = menu for one scan, long-press selects several. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun QrHistory(nav: Nav, onClose: () -> Unit, onLeave: () -> Unit) {
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(setOf<Long>()) }
    androidx.activity.compose.BackHandler(enabled = picked.isNotEmpty()) { picked = emptySet() }
    val pickedE = QrScanner.history.filter { it.time in picked }
    fun copy(text: String) {
        (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
            .setPrimaryClip(android.content.ClipData.newPlainText("QR", text))
        toast(ctx, "Kopiert")
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            if (picked.isNotEmpty()) com.multiapp.ui.SelTopBar(
                picked.size, onClose = { picked = emptySet() },
                onShare = { runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, pickedE.joinToString("\n") { it.raw }), "Teilen")) } },
                onSelectAll = { picked = QrScanner.history.map { it.time }.toSet() },
                onInvert = { picked = QrScanner.history.map { it.time }.toSet() - picked },
                onDelete = {
                    val gone = pickedE; picked = emptySet()
                    QrScanner.forget(ctx, gone)
                    com.multiapp.ui.Undo.show(if (gone.size == 1) "In den Papierkorb gelegt" else "${gone.size} Scans in den Papierkorb gelegt") { QrScanner.restore(ctx, gone) }
                },
            ) else
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Zurück zum Scanner") }
                Text("Verlauf", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (QrScanner.history.isNotEmpty()) TextButton(onClick = { confirm = true }) { Text("Leeren") }
            }
            if (QrScanner.history.isEmpty()) Text("Noch nichts gescannt. Die letzten 100 Codes erscheinen hier; sie bleiben nur auf diesem Handy.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp))
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(QrScanner.history.toList(), key = { it.time }) { e ->
                    var menu by remember { mutableStateOf(false) }
                    val url = e.raw.startsWith("http://", true) || e.raw.startsWith("https://", true)
                    val sel = e.time in picked
                    Surface(shape = rs(14), color = if (sel) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.clip(rs(14)).combinedClickable(onLongClick = { picked = if (sel) picked - e.time else picked + e.time }) {
                            if (picked.isNotEmpty()) picked = if (sel) picked - e.time else picked + e.time else menu = true
                        }) {
                        Box {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${e.kind} · ${fmtDate(e.time)} ${millisToTime(e.time).de()}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Text(e.raw, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                }
                                if (picked.isNotEmpty()) com.multiapp.ui.SelCircle(sel, Modifier.padding(start = 10.dp))
                            }
                            DropdownMenu(menu, { menu = false }) {
                                if (url) DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.OpenInNew, null) }, text = { Text("Öffnen") }, onClick = {
                                    menu = false
                                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(e.raw))) }.onFailure { toast(ctx, "Keine App gefunden") }
                                })
                                DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) }, text = { Text("Kopieren") }, onClick = {
                                    menu = false
                                    (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                                        .setPrimaryClip(android.content.ClipData.newPlainText("QR", e.raw))
                                    toast(ctx, "Kopiert")
                                })
                                DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Share, null) }, text = { Text("Teilen") }, onClick = {
                                    menu = false
                                    runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, e.raw), "Teilen")) }
                                })
                                DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.StickyNote2, null) }, text = { Text("Als Notiz speichern") }, onClick = { menu = false; onLeave(); nav.jump(Mod.NOTIZEN, "text:" + e.raw) })
                                DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Delete, null) }, text = { Text("Aus dem Verlauf löschen") }, onClick = {
                                    menu = false; QrScanner.forget(ctx, e)
                                    com.multiapp.ui.Undo.show("In den Papierkorb gelegt") { QrScanner.restore(ctx, listOf(e)) }
                                })
                            }
                        }
                    }
                }
            }
            if (picked.isNotEmpty()) com.multiapp.ui.SelBar(listOf(
                com.multiapp.ui.SelAction(Icons.Rounded.ContentCopy, "Kopieren") { copy(pickedE.joinToString("\n") { it.raw }); picked = emptySet() },
                com.multiapp.ui.SelAction(Icons.Rounded.StickyNote2, "Als Notiz") { val t = pickedE.joinToString("\n") { it.raw }; picked = emptySet(); onLeave(); nav.jump(Mod.NOTIZEN, "text:" + t) },
            ), title = if (pickedE.size == 1) pickedE[0].kind else "${pickedE.size} Scans", kind = "qr")
        }
    }
    if (confirm) com.multiapp.ui.ConfirmDialog("Verlauf leeren?", "Alle gespeicherten Scans werden gelöscht.", onDismiss = { confirm = false }) { QrScanner.clearHistory(ctx) }
}
