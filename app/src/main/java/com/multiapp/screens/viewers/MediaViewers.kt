package com.multiapp.screens.viewers

import com.multiapp.ui.anz

import android.content.Context
import android.content.pm.ActivityInfo
import android.net.Uri
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.sp
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.VideoSize
import com.multiapp.data.VideoBg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

/** One way to make a video player, the same in Dateien and in the Galerie (features 6A): music pauses for it. */
@OptIn(UnstableApi::class)
internal fun newVideoPlayer(ctx: Context): ExoPlayer {
    // music stops for the video
    if (Music.playing) Music.toggle()
    return ExoPlayer.Builder(ctx)
        .setAudioAttributes(androidx.media3.common.AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
        .setHandleAudioBecomingNoisy(true)
        // „Nur Ton weiterspielen“ with the screen off (features 7C)
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .build()
}

/** ±[ms] within the video. */
private fun ExoPlayer.seekByMs(ms: Long) {
    val d = duration
    seekTo((currentPosition + ms).coerceIn(0L, if (d > 0) d else Long.MAX_VALUE))
}

/** Video picture on or off (off while only the sound plays in the background: no decoding for nothing). */
@OptIn(UnstableApi::class)
private fun ExoPlayer.videoOn(on: Boolean) {
    val p = trackSelectionParameters
    if (p.disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO) == !on) return
    trackSelectionParameters = p.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !on).build()
}

/**
 * Picture-in-picture and „Nur Ton weiterspielen“ for [player] (features 7C): Home while the video plays makes it a
 * small window (Einstellungen › Dateien › „Bild im Bild“, on by default); leaving the screen otherwise pauses it,
 * unless the sound plays on in the background. Puts [VideoBg.inPip] for the screens to hide their buttons.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun VideoLeave(player: ExoPlayer) {
    val ctx = LocalContext.current
    val act = remember { ctx.activity() as? ComponentActivity }
    val canPip = remember { act != null && ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) }
    var isPlaying by remember { mutableStateOf(player.isPlaying) }
    var ratio by remember { mutableStateOf<Rational?>(null) }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val w = (videoSize.width * videoSize.pixelWidthHeightRatio).toInt().coerceAtLeast(1)
                    // Android takes only 1:2.39 … 2.39:1
                    val k = w.toFloat() / videoSize.height
                    ratio = when { k > 2.39f -> Rational(239, 100); k < 1 / 2.39f -> Rational(100, 239); else -> Rational(w, videoSize.height) }
                }
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    fun params(auto: Boolean): PictureInPictureParams {
        val b = PictureInPictureParams.Builder()
        ratio?.let { b.setAspectRatio(it) }
        if (Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(auto).setSeamlessResizeEnabled(true)
        return b.build()
    }
    val want = canPip && isPlaying && !VideoBg.audioOnly && VideoBg.pipOn(ctx)
    // Android 12+: goes into the small window by itself when Home is pressed
    LaunchedEffect(want, ratio) { if (canPip && Build.VERSION.SDK_INT >= 31) runCatching { act?.setPictureInPictureParams(params(want)) } }
    val wantNow by rememberUpdatedState(want)
    DisposableEffect(act) {
        val a = act ?: return@DisposableEffect onDispose { }
        // Android 10 and 11: on leaving with Home
        val leave = Runnable { if (Build.VERSION.SDK_INT < 31 && wantNow) runCatching { a.enterPictureInPictureMode(params(false)) } }
        val mode = androidx.core.util.Consumer<androidx.core.app.PictureInPictureModeChangedInfo> { VideoBg.inPip = it.isInPictureInPictureMode }
        a.addOnUserLeaveHintListener(leave)
        a.addOnPictureInPictureModeChangedListener(mode)
        onDispose {
            a.removeOnUserLeaveHintListener(leave); a.removeOnPictureInPictureModeChangedListener(mode)
            VideoBg.inPip = false
            // the rest of the app must not go small on Home
            if (canPip && Build.VERSION.SDK_INT >= 31) runCatching { a.setPictureInPictureParams(PictureInPictureParams.Builder().setAutoEnterEnabled(false).build()) }
        }
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, player) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                // in the small window it plays on; closing the window stops the activity
                Lifecycle.Event.ON_PAUSE -> if (!VideoBg.audioOnly && act?.isInPictureInPictureMode != true) player.pause()
                Lifecycle.Event.ON_STOP -> if (VideoBg.audioOnly) player.videoOn(false) else player.pause()
                Lifecycle.Event.ON_START -> player.videoOn(true)
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
}

/** „« 10 s“ / „10 s »“ for a moment after a double tap. */
@Composable
private fun SeekFlash(dir: Int, key: Int) {
    if (dir == 0) return
    var shown by remember(key) { mutableStateOf(true) }
    LaunchedEffect(key) { kotlinx.coroutines.delay(650); shown = false }
    if (!shown) return
    Box(Modifier.fillMaxSize(), contentAlignment = if (dir < 0) Alignment.CenterStart else Alignment.CenterEnd) {
        Row(Modifier.padding(horizontal = 36.dp).clip(CircleShape).background(Color.Black.copy(alpha = .5f)).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(if (dir < 0) Icons.Rounded.Replay10 else Icons.Rounded.Forward10, null, tint = Color.White)
            Text(if (dir < 0) " « 10 s" else " 10 s »", color = Color.White)
        }
    }
}

/** Saves the frame at the current place (features 6A: „Bild speichern“). */
private fun saveFrame(ctx: Context, scope: kotlinx.coroutines.CoroutineScope, uri: Uri, pos: Long, name: String) {
    scope.launch {
        val s = withContext(Dispatchers.IO) { runCatching { VideoBg.saveFrame(ctx, uri, pos, name) }.getOrNull() }
        com.multiapp.ui.toast(ctx, if (s != null) "Bild gespeichert in ${s.where}" else "Bild konnte nicht gespeichert werden")
    }
}

/** Turns the screen between landscape and as it was („Drehen“). */
private fun rotate(act: android.app.Activity?, landscape: Boolean) {
    act?.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
}

/**
 * Video player (MP4, MKV, WebM, …) with subtitles from the video itself and from SRT/VTT/ASS files next to it,
 * the folder as a playlist, speed and track choice, and the place where you stopped. Double tap left/right:
 * ±10 s; „Drehen“, „Bild speichern“, picture-in-picture and „Nur Ton weiterspielen“ (features 6A, 7C).
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayer(file: File, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val act = remember { ctx.activity() }
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(file.name) }
    var landscape by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var flash by remember { mutableIntStateOf(0) }
    var flashKey by remember { mutableIntStateOf(0) }
    val siblings = remember(file) {
        file.parentFile?.listFiles()?.filter { it.isFile && it.extension.lowercase() in Viewers.VIDEO && !it.name.startsWith(".") }
            ?.sortedWith { a, b -> naturalOrder.compare(a.name, b.name) }?.takeIf { file in it } ?: listOf(file)
    }
    val player = remember {
        newVideoPlayer(ctx).apply {
            setMediaItems(siblings.map { item(it) }, siblings.indexOf(file).coerceAtLeast(0), (Reading.get(file)?.pos ?: 0).toLong().let { if (it > 5_000) it - 2_000 else 0L })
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
        VideoBg.register(player, file.name)
        val l = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                mediaItem?.mediaId?.let { id -> title = File(id).name; VideoBg.title = title; Reading.get(File(id))?.pos?.takeIf { it > 5_000 }?.let { player.seekTo(it - 2_000L) } }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { if (!isPlaying) save() }
        }
        player.addListener(l)
        onDispose { save(); player.removeListener(l); VideoBg.release(ctx, player); player.release(); act?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
    VideoLeave(player)
    BackHandler { onClose() }
    KeepScreenOn(true)
    var controls by remember { mutableStateOf(true) }
    val pip = VideoBg.inPip
    Immersive(!controls || pip)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { c ->
            PlayerView(c).apply {
                this.player = player
                setShowSubtitleButton(true)
                setShowNextButton(siblings.size > 1); setShowPreviousButton(siblings.size > 1)
                setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v -> controls = v == android.view.View.VISIBLE })
                setFullscreenButtonClickListener { full ->
                    landscape = full
                    rotate(act, full)
                }
                // double tap on the left or right half: 10 s back or on; the single tap still shows and hides the buttons
                val gd = android.view.GestureDetector(c, object : android.view.GestureDetector.SimpleOnGestureListener() {
                    override fun onDoubleTap(e: android.view.MotionEvent): Boolean {
                        val back = e.x < width / 2f
                        player.seekByMs(if (back) -10_000 else 10_000)
                        flash = if (back) -1 else 1; flashKey++
                        return true
                    }
                })
                @Suppress("ClickableViewAccessibility")
                setOnTouchListener { _, e -> gd.onTouchEvent(e); false }
                keepScreenOn = true
            }
        }, update = { v -> v.useController = !pip }, modifier = Modifier.fillMaxSize())
        SeekFlash(flash, flashKey)
        if (controls && !pip) Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = .45f)).statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", tint = Color.White) }
            Text(title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            IconButton(onClick = { landscape = !landscape; rotate(act, landscape) }) { Icon(Icons.Rounded.ScreenRotation, "Drehen", tint = Color.White) }
            IconButton(onClick = {
                val id = player.currentMediaItem?.mediaId ?: file.absolutePath
                saveFrame(ctx, scope, Uri.fromFile(File(id)), player.currentPosition, File(id).name)
            }) { Icon(Icons.Rounded.PhotoCamera, "Bild speichern", tint = Color.White) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr", tint = Color.White) }
                DropdownMenu(menu, { menu = false }) { AudioOnlyItem { menu = false } }
            }
        }
    }
}

/** „Nur Ton weiterspielen“ in a ⋮ menu, or „Ton im Hintergrund aus“ while it is on (features 7C). */
@Composable
fun AudioOnlyItem(onDone: () -> Unit) {
    val ctx = LocalContext.current
    if (VideoBg.player == null) return
    if (!VideoBg.audioOnly) DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Headphones, null) }, text = { Text("Nur Ton weiterspielen") }, onClick = {
        onDone()
        ctx.activity()?.let { VideoBg.startAudioOnly(it) }
        com.multiapp.ui.toast(ctx, "Der Ton spielt weiter, wenn du die App verlässt. Steuerung in der Benachrichtigung.")
    })
    else DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Headphones, null) }, text = { Text("Ton im Hintergrund aus") }, onClick = {
        onDone(); VideoBg.stopAudioOnly(ctx)
    })
}

/**
 * The Galerie's video (features 6A): the same ExoPlayer as in Dateien, with its own buttons so that swiping to the
 * next photo still works. Double tap ±10 s, Tempo, Untertitel, Drehen, „Bild speichern“, Ton; picture-in-picture
 * and „Nur Ton weiterspielen“ as in Dateien. [file] is the video's path when it can be read (for subtitle files).
 */
@OptIn(UnstableApi::class)
@Composable
fun GalleryVideo(uri: Uri, file: File?, name: String, chrome: Boolean, startAt: Long, onPos: (Long) -> Unit, onTap: () -> Unit) {
    val ctx = LocalContext.current
    val act = remember { ctx.activity() }
    val scope = rememberCoroutineScope()
    var playing by remember { mutableStateOf(true) }
    var pos by remember { mutableLongStateOf(startAt) }
    var dur by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    var muted by remember { mutableStateOf(false) }
    var landscape by remember { mutableStateOf(false) }
    var flash by remember { mutableIntStateOf(0) }
    var flashKey by remember { mutableIntStateOf(0) }
    var speedSheet by remember { mutableStateOf(false) }
    var subSheet by remember { mutableStateOf(false) }
    var texts by remember { mutableStateOf<List<androidx.media3.common.Tracks.Group>>(emptyList()) }
    val player = remember {
        newVideoPlayer(ctx).apply {
            setMediaItem(if (file != null) item(file, uri) else MediaItem.Builder().setUri(uri).build(), startAt)
            prepare(); playWhenReady = true
        }
    }
    DisposableEffect(player) {
        VideoBg.register(player, name)
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying || (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING) }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) dur = player.duration.coerceAtLeast(0)
                if (state == Player.STATE_ENDED) { playing = false; pos = dur }
            }
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) { texts = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT } }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) { com.multiapp.ui.toast(ctx, "Video kann nicht abgespielt werden"); playing = false }
        }
        player.addListener(l)
        onDispose { onPos(player.currentPosition); player.removeListener(l); VideoBg.release(ctx, player); player.release(); act?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
    LaunchedEffect(playing) { while (playing) { if (dragging == null) pos = player.currentPosition; kotlinx.coroutines.delay(200) } }
    VideoLeave(player)
    KeepScreenOn(playing)
    val pip = VideoBg.inPip
    Box(Modifier.fillMaxSize()) {
        AndroidView({ c -> PlayerView(c).apply { useController = false; this.player = player } }, Modifier.fillMaxSize().padding(vertical = 1.dp))
        // taps: one shows/hides the buttons, two on the left or right half jump 10 s (swipes still go to the pager)
        Box(Modifier.fillMaxSize().pointerInput(player) {
            detectTapGestures(onTap = { onTap() }, onDoubleTap = { o ->
                val back = o.x < size.width / 2f
                player.seekByMs(if (back) -10_000 else 10_000); pos = player.currentPosition
                flash = if (back) -1 else 1; flashKey++
            })
        })
        SeekFlash(flash, flashKey)
        if (!playing && chrome && !pip) Box(Modifier.align(Alignment.Center).size(72.dp).clip(CircleShape).background(Color.Black.copy(alpha = .5f))
            .clickable { if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L); player.play(); playing = true }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PlayArrow, "Video abspielen", tint = Color.White, modifier = Modifier.size(44.dp))
        }
        if (chrome && !pip) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(start = 8.dp, end = 8.dp, bottom = 72.dp)
            .clip(com.multiapp.ui.rs(16)).background(Color.Black.copy(alpha = .5f)).padding(horizontal = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (playing) { player.pause(); playing = false } else { if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L); player.play(); playing = true } }) {
                    Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Video anhalten" else "Video abspielen", tint = Color.White)
                }
                Text(mmssV((dragging?.toLong() ?: pos)), color = Color.White, fontSize = 12.sp)
                Slider((dragging ?: pos.toFloat()).coerceIn(0f, dur.coerceAtLeast(1).toFloat()), { dragging = it },
                    Modifier.weight(1f).padding(horizontal = 8.dp), valueRange = 0f..dur.coerceAtLeast(1).toFloat(),
                    onValueChangeFinished = { dragging?.let { player.seekTo(it.toLong()); pos = it.toLong() }; dragging = null },
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White))
                Text(mmssV(dur), color = Color.White, fontSize = 12.sp)
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                VideoTool(Icons.Rounded.Speed, "%.2f×".format(player.playbackParameters.speed).replace(".", ",").replace(",00×", ",0×")) { speedSheet = true }
                if (texts.isNotEmpty()) VideoTool(Icons.Rounded.Subtitles, "Untertitel") { subSheet = true }
                VideoTool(Icons.Rounded.ScreenRotation, "Drehen") { landscape = !landscape; rotate(act, landscape) }
                VideoTool(Icons.Rounded.PhotoCamera, "Bild speichern") { saveFrame(ctx, scope, uri, player.currentPosition, name) }
                VideoTool(if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, "Ton") {
                    muted = !muted; player.volume = if (muted) 0f else 1f
                }
            }
        }
    }
    if (speedSheet) {
        val speeds = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
        com.multiapp.ui.ChoiceSheet("Tempo", speeds.map { com.multiapp.ui.Choice(it, "%.2f×".format(it).replace(".", ",")) }, player.playbackParameters.speed,
            onDismiss = { speedSheet = false }) { player.setPlaybackSpeed(it) }
    }
    if (subSheet) {
        val sel = texts.indexOfFirst { it.isSelected }
        val off = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
        com.multiapp.ui.ChoiceSheet("Untertitel", listOf(com.multiapp.ui.Choice(-1, "Aus")) + texts.mapIndexed { i, g ->
            val f = g.getTrackFormat(0)
            com.multiapp.ui.Choice(i, f.label ?: f.language?.let { java.util.Locale(it).displayLanguage } ?: "Untertitel ${i + 1}")
        }, if (off || sel < 0) -1 else sel, onDismiss = { subSheet = false }) { i ->
            val b = player.trackSelectionParameters.buildUpon()
            player.trackSelectionParameters = if (i < 0) b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
            else b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setOverrideForType(TrackSelectionOverride(texts[i].mediaTrackGroup, 0)).build()
        }
    }
}

private fun mmssV(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

@Composable
private fun VideoTool(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(Modifier.clip(com.multiapp.ui.rs(12)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
        Text(label, color = Color.White, fontSize = 11.sp, maxLines = 1)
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
