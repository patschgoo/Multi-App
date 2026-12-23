package com.multiapp.screens

import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.multiapp.data.Gallery
import com.multiapp.data.Media
import com.multiapp.data.cut.Cutter
import com.multiapp.data.cut.MovingSticker
import com.multiapp.data.cut.Stickers
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

/** A part of a video as a moving sticker (pick 14A+B). */
@Composable
internal fun MovingStickerPanel(m: Media, onClose: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val dur = m.duration.coerceAtLeast(1L).toFloat(); val most = Stickers.MOVING_MS.toFloat()
    var range by remember { mutableStateOf(0f..min(dur, 3000f)) }
    var cut by remember { mutableStateOf(false) }
    var place by remember { mutableFloatStateOf(.5f) }
    var prog by remember { mutableStateOf<Float?>(null) }
    var done by remember { mutableStateOf<ByteArray?>(null) }
    var view by remember { mutableStateOf<VideoView?>(null) }
    val stop = remember { AtomicBoolean(false) }
    remember { Stickers.load(ctx); true }
    BackHandler { if (prog != null) stop.set(true) else onClose() }
    LaunchedEffect(view, range) {
        val v = view ?: return@LaunchedEffect
        v.seekTo(range.start.toInt()); v.start()
        while (true) { if (v.currentPosition >= range.endInclusive || !v.isPlaying) { v.seekTo(range.start.toInt()); v.start() }; delay(80) }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (prog != null) stop.set(true) else onClose() }) { Icon(Icons.Rounded.Close, "Schließen", tint = Color.White) }
            Text("Bewegter Sticker", color = Color.White, fontSize = 18.sp, modifier = Modifier.weight(1f))
            Button(enabled = prog == null, onClick = {
                prog = 0f; stop.set(false)
                scope.launch {
                    val b = withContext(Dispatchers.Default) { MovingSticker.make(ctx, m.uri, range.start.toLong(), range.endInclusive.toLong(), cut, place, { stop.get() }) { prog = it } }
                    prog = null; Cutter.close()
                    if (b != null) done = b else toast(ctx, if (stop.get()) "Abgebrochen" else if (cut) "Kein Motiv gefunden. Versuch es ohne „Hintergrund weg“." else "Der Sticker konnte nicht erstellt werden. Versuch es kürzer.")
                }
            }, modifier = Modifier.padding(end = 8.dp)) { Text("Fertig") }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.aspectRatio(if (m.width > 0 && m.height > 0) m.width.toFloat() / m.height else 1f)) {
                AndroidView({ c -> VideoView(c).apply { setVideoURI(m.uri); setOnPreparedListener { p -> p.setVolume(0f, 0f) }; view = this } }, Modifier.fillMaxSize())
                // what becomes the sticker
                if (!cut) Canvas(Modifier.fillMaxSize()) {
                    val s = min(size.width, size.height); val x = (size.width - s) * place; val y = (size.height - s) * place; val dim = Color.Black.copy(alpha = .6f)
                    drawRect(dim, Offset.Zero, Size(if (x > 0) x else size.width, if (x > 0) size.height else y))
                    drawRect(dim, Offset(if (size.width > s) x + s else 0f, if (size.width > s) 0f else y + s), Size(if (size.width > s) size.width - x - s else size.width, if (size.width > s) size.height else size.height - y - s))
                    drawRoundRect(Color.White, Offset(x, y), Size(s, s), CornerRadius(s * .085f), Stroke(2.dp.toPx()))
                }
            }
            prog?.let { p -> Column(Modifier.background(Color.Black.copy(alpha = .7f)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Sticker wird erstellt … ${(p * 100).toInt()} %", color = Color.White); Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth(.6f)); TextButton(onClick = { stop.set(true) }) { Text("Abbrechen") }
            } }
        }
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)).navigationBarsPadding().padding(vertical = 10.dp)) {
            RangeSlider(range, { r ->
                // at most ten seconds: the other end comes along
                val left = r.start != range.start
                range = if (r.endInclusive - r.start <= most) r else if (left) r.start..(r.start + most) else (r.endInclusive - most)..r.endInclusive
            }, Modifier.padding(horizontal = 16.dp), valueRange = 0f..dur)
            val len = (range.endInclusive - range.start) / 1000f
            Text(Gallery.duration(range.start.toLong()) + " · " + "%.1f s".format(len) + " · höchstens 10 s und 500 kB", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodySmall)
            SwitchLine("Hintergrund weg", cut, "In jedem Bild wird das Motiv freigestellt, das dauert länger") { cut = it }
            if (!cut && m.width != m.height) SlideRow("Ausschnitt", place, 0f..1f, "${(place * 100).toInt()} %") { place = it }
        }
    }
    done?.let { b -> PackSheet(true, { done = null }) { p ->
        done = null
        scope.launch {
            val s = withContext(Dispatchers.IO) { runCatching { Stickers.makeMoving(ctx, b).also { Stickers.toAlbum(ctx, it) } }.getOrNull() }
            if (s == null) toast(ctx, "Der Sticker konnte nicht gespeichert werden")
            else { Stickers.place(ctx, p, s); toast(ctx, "Sticker in „${Stickers.pack(p)?.name}“ gespeichert"); onClose(); CutStudio.open(CutStudio.Kind.PACKS) }
        }
    } }
}
