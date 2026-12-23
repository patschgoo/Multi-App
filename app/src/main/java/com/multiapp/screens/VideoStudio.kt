package com.multiapp.screens

import com.multiapp.ui.anz

import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.multiapp.data.Gallery
import com.multiapp.data.GifMaker
import com.multiapp.data.Media
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Video tools over the whole app (picked 6C/7B): Kürzen (a shorter copy, no re-encoding) and Als GIF
 * (a part of a video, or several photos as a slide show). Opened from selection bars, the video player and Werkzeuge › Videos.
 */
object VideoStudio {
    class Job(val items: List<Media>, val mode: String)
    var job by mutableStateOf<Job?>(null)
    /** "trim", "gif", "sticker" or "more" (Ton, Ohne Ton, Verkleinern, Drehen); photos always make a GIF */
    fun open(items: List<Media>, mode: String) { if (items.isNotEmpty()) job = Job(items, mode) }
}

@Composable
fun VideoStudioHost() {
    val j = VideoStudio.job ?: return
    val video = j.items.size == 1 && j.items[0].video
    var mode by remember(j) { mutableStateOf(if (video) j.mode else "gif") }
    val close = { VideoStudio.job = null }
    Surface(Modifier.fillMaxSize(), color = Color.Black) {
        // the status bar space once for everything below (the trimmer's own padding then adds nothing)
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (video) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                ChoiceRow(listOf("Kürzen", "Als GIF", "Sticker", "Mehr"), listOf("trim", "gif", "sticker", "more").indexOf(mode)) { mode = listOf("trim", "gif", "sticker", "more")[it] }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (video && mode == "more") VideoMorePanel(j.items[0]) { close() }
                else if (video && mode == "sticker") MovingStickerPanel(j.items[0]) { close() }
                else if (video && mode == "trim") VideoTrimmer(j.items[0]) { close() }
                else GifEditor(j.items, !video) { close() }
            }
        }
    }
}

/** From this size on the GIF editor warns before making it. */
private const val BIG_GIF = 15L * 1024 * 1024

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GifEditor(items: List<Media>, photos: Boolean, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val m = items[0]
    val dur = m.duration.coerceAtLeast(1L).toFloat()
    var range by remember { mutableStateOf(0f..minOf(dur, 5000f)) }
    var size by remember { mutableIntStateOf(1) }
    var fpsI by remember { mutableIntStateOf(1) }
    var speedI by remember { mutableIntStateOf(1) }
    var secI by remember { mutableIntStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var prog by remember { mutableFloatStateOf(0f) }
    var view by remember { mutableStateOf<VideoView?>(null) }
    // "Abbrechen" while the GIF is made; checked between frames
    val stop = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    BackHandler { if (busy) stop.set(true) else onClose() }
    val fps = listOf(10, 15, 20)[fpsI]
    val speed = listOf(.5f, 1f, 2f)[speedI]
    val sec = listOf(.5f, 1f, 2f)[secI]
    val w = GifMaker.WIDTHS[size]
    val h = if (m.width > 0 && m.height > 0) w * m.height / m.width else w * 9 / 16
    val frames = if (photos) items.size else (((range.endInclusive - range.start) / (1000f / fps * speed)).toInt().coerceIn(1, GifMaker.MAX_FRAMES))
    // the chosen part plays in a loop
    if (!photos) LaunchedEffect(view, range) {
        val v = view ?: return@LaunchedEffect
        v.seekTo(range.start.toInt()); v.start()
        while (true) {
            // also when the part ends at the video's end: the player stops there, so start it again
            if (v.currentPosition >= range.endInclusive || !v.isPlaying) { v.seekTo(range.start.toInt()); v.start() }
            delay(80)
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp).then(if (photos) Modifier.statusBarsPadding() else Modifier), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (busy) stop.set(true) else onClose() }) { Icon(Icons.Rounded.Close, "Schließen", tint = Color.White) }
            Text(if (photos) "GIF aus ${anz(items.size, "Foto")}" else "Als GIF", color = Color.White, fontSize = 18.sp, modifier = Modifier.weight(1f))
            Button(enabled = !busy, onClick = {
                busy = true; prog = 0f; stop.set(false)
                scope.launch {
                    val bytes = withContext(Dispatchers.IO) {
                        if (photos) GifMaker.fromPhotos(ctx, items.filter { !it.video }.map { it.uri }, w, sec, { stop.get() }) { prog = it }
                        else GifMaker.fromVideo(ctx, m.uri, range.start.toLong(), range.endInclusive.toLong(), w, fps, speed, { stop.get() }) { prog = it }
                    }
                    if (stop.get()) { busy = false; toast(ctx, "Abgebrochen"); return@launch }
                    val uri = bytes?.let { b -> withContext(Dispatchers.IO) { GifMaker.save(ctx, b, m.name.substringBeforeLast('.') + "_${System.currentTimeMillis() % 100000}.gif") } }
                    busy = false
                    toast(ctx, if (uri != null) "GIF in Bilder › GIFs gespeichert" else "GIF konnte nicht erstellt werden. Versuch es kleiner oder kürzer.")
                    if (uri != null) onClose()
                }
            }, modifier = Modifier.padding(end = 8.dp)) { Text("GIF erstellen") }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (!photos) AndroidView({ c -> VideoView(c).apply { setVideoURI(m.uri); setOnPreparedListener { p -> p.setVolume(0f, 0f) }; view = this } }, Modifier.fillMaxSize())
            else Text("${anz(items.size, "Foto")}, je ${if (sec < 1f) "½" else sec.toInt().toString()} s, in einer Schleife", color = Color.White)
            if (busy) Column(Modifier.background(Color.Black.copy(alpha = .6f)).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("GIF wird erstellt … ${(prog * 100).toInt()} %", color = Color.White)
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { prog }, modifier = Modifier.fillMaxWidth(.6f))
                androidx.compose.material3.TextButton(onClick = { stop.set(true) }) { Text("Abbrechen") }
            }
        }
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)).navigationBarsPadding().padding(16.dp)
            .verticalScroll(rememberScrollState())) {
            if (!photos) {
                RangeSlider(range, { r ->
                    val moved = if (r.start != range.start) r.start else r.endInclusive
                    range = r; view?.seekTo(moved.toInt())
                }, valueRange = 0f..dur)
                Row {
                    Text(Gallery.duration(range.start.toLong()), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.weight(1f))
                    Text(Gallery.duration(range.endInclusive.toLong()) + " · " + "%.1f s".format((range.endInclusive - range.start) / 1000f),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            Label("Größe")
            ChoiceRow(listOf("Klein", "Mittel", "Groß"), size) { size = it }
            if (!photos) {
                Label("Bilder pro Sekunde")
                ChoiceRow(listOf("10", "15", "20"), fpsI) { fpsI = it }
                Label("Tempo")
                ChoiceRow(listOf("½×", "1×", "2×"), speedI) { speedI = it }
            } else {
                Label("Sekunden pro Foto")
                ChoiceRow(listOf("½", "1", "2"), secI) { secI = it }
            }
            val est = GifMaker.estimate(frames, w, h)
            Text("${anz(frames, "Bild")}, ${w} px breit · etwa ${android.text.format.Formatter.formatShortFileSize(ctx, est)}" +
                if (frames >= GifMaker.MAX_FRAMES) " · höchstens ${anz(GifMaker.MAX_FRAMES, "Bild")}" else "",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            // a big GIF: say so before it is made, with the size a smaller choice would have
            if (est > BIG_GIF) {
                val smaller = if (size > 0) GifMaker.estimate(frames, GifMaker.WIDTHS[size - 1], GifMaker.WIDTHS[size - 1] * h / w.coerceAtLeast(1)) else null
                Surface(shape = com.multiapp.ui.rs(12), color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text("Etwa ${android.text.format.Formatter.formatShortFileSize(ctx, est)}. Das ist groß für ein GIF und dauert länger" +
                        (smaller?.let { "; „${listOf("Klein", "Mittel", "Groß")[size - 1]}“ wäre ca. ${android.text.format.Formatter.formatShortFileSize(ctx, it)}" } ?: "") + ".",
                        Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                }
            }
        }
    }
}
