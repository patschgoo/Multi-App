package com.multiapp.screens.viewers

import com.multiapp.ui.anz

import android.content.Context
import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.multiapp.data.FileOps
import com.multiapp.data.Kind
import com.multiapp.data.Music
import com.multiapp.data.Reading
import com.multiapp.data.formats.naturalOrder
import java.io.File

/** Subtitle files next to a video: "Film.srt", "Film.de.srt", "Film.ass" … */
fun subtitlesFor(video: File): List<File> {
    val base = video.nameWithoutExtension.lowercase()
    return video.parentFile?.listFiles()?.filter { s ->
        val e = s.extension.lowercase()
        e in setOf("srt", "vtt", "ass", "ssa", "ttml") && s.nameWithoutExtension.lowercase().let { it == base || it.startsWith("$base.") }
    }?.sortedBy { it.name.lowercase() } ?: emptyList()
}

private fun subMime(f: File) = when (f.extension.lowercase()) {
    "vtt" -> MimeTypes.TEXT_VTT
    "ass", "ssa" -> MimeTypes.TEXT_SSA
    "ttml" -> MimeTypes.APPLICATION_TTML
    else -> MimeTypes.APPLICATION_SUBRIP
}

@OptIn(UnstableApi::class)
private fun item(v: File, uri: Uri = Uri.fromFile(v)): MediaItem = MediaItem.Builder().setUri(uri).setMediaId(v.absolutePath)
    .setSubtitleConfigurations(subtitlesFor(v).mapIndexed { i, s ->
        val lang = s.nameWithoutExtension.substringAfterLast('.', "").takeIf { it.length in 2..3 && s.nameWithoutExtension.contains('.') }
        MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(s)).setMimeType(subMime(s)).setLanguage(lang).setLabel(s.name)
            .setSelectionFlags(if (i == 0) C.SELECTION_FLAG_DEFAULT else 0).build()
    }).build()

/**
 * Video player (MP4, MKV, WebM, …) with subtitles from the video itself and from SRT/VTT/ASS files next to it,
 * the folder as a playlist, speed and track choice, and the place where you stopped.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayer(file: File, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val act = remember { ctx.activity() }
    var title by remember { mutableStateOf(file.name) }
    var landscape by remember { mutableStateOf(false) }
    val siblings = remember(file) {
        file.parentFile?.listFiles()?.filter { it.isFile && it.extension.lowercase() in Viewers.VIDEO && !it.name.startsWith(".") }
            ?.sortedWith { a, b -> naturalOrder.compare(a.name, b.name) }?.takeIf { file in it } ?: listOf(file)
    }
    val player = remember {
        // music stops for the video
        if (Music.playing) Music.toggle()
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItems(siblings.map { item(it) }, siblings.indexOf(file).coerceAtLeast(0), (Reading.get(file)?.pos ?: 0).toLong().let { if (it > 5_000) it - 2_000 else 0L })
            setAudioAttributes(androidx.media3.common.AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            prepare(); playWhenReady = true
        }
    }
    fun save() {
        val id = player.currentMediaItem?.mediaId ?: return
        val f = File(id)
        val d = player.duration
        if (d > 0) Reading.savePos(f, "video", player.currentPosition.toInt().let { if (d - it < 10_000) 0 else it }, 0f, d.toInt())
    }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                mediaItem?.mediaId?.let { id -> title = File(id).name; Reading.get(File(id))?.pos?.takeIf { it > 5_000 }?.let { player.seekTo(it - 2_000L) } }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { if (!isPlaying) save() }
        }
        player.addListener(l)
        onDispose { save(); player.removeListener(l); player.release(); act?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) player.pause() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    BackHandler { onClose() }
    KeepScreenOn(true)
    var controls by remember { mutableStateOf(true) }
    Immersive(!controls)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { c ->
            PlayerView(c).apply {
                this.player = player
                setShowSubtitleButton(true)
                setShowNextButton(siblings.size > 1); setShowPreviousButton(siblings.size > 1)
                setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v -> controls = v == android.view.View.VISIBLE })
                setFullscreenButtonClickListener { full ->
                    landscape = full
                    act?.requestedOrientation = if (full) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
                keepScreenOn = true
            }
        }, modifier = Modifier.fillMaxSize())
        if (controls) Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = .45f)).statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White) }
            Text(title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
    }
}

/** Playlists (.m3u, .m3u8, .pls): the files they list play in the music player. */
object Playlists {
    fun read(f: File): List<File> {
        val dir = f.parentFile
        val text = com.multiapp.data.TextCodec.decode(f.readBytes()).text
        val entries = if (f.extension.equals("pls", true)) Regex("(?im)^File\\d+=(.+)$").findAll(text).map { it.groupValues[1].trim() }.toList()
            else text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        return entries.mapNotNull { e ->
            if (e.contains("://") && !e.startsWith("file://")) return@mapNotNull null
            val p = Uri.decode(e.removePrefix("file://")).replace('\\', '/')
            val x = File(p).let { if (it.isAbsolute) it else File(dir, p) }
            x.takeIf { it.isFile && FileOps.kind(it) == Kind.AUDIO }
        }
    }

    fun play(ctx: Context, f: File) {
        val l = runCatching { read(f) }.getOrDefault(emptyList())
        if (l.isEmpty()) { com.multiapp.ui.toast(ctx, "Keine Lieder aus dieser Playlist gefunden (Internet-Adressen werden nicht abgespielt)"); return }
        Music.playQueue(ctx, l, 0)
        com.multiapp.ui.toast(ctx, "${anz(l.size, "Lied")} aus „${f.nameWithoutExtension}“")
    }
}
