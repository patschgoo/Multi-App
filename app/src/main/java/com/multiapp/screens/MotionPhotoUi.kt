package com.multiapp.screens

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MotionPhotosOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.multiapp.data.Gallery
import com.multiapp.data.Media
import com.multiapp.data.formats.MotionPhoto
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer

/**
 * Motion photos (picked feature 13A): finds the short video inside a photo, copies it into the cache to play it,
 * and saves it as an own video. Results are kept per photo, so swiping back and forth reads each file once.
 */
object MotionClips {
    private val found = java.util.concurrent.ConcurrentHashMap<String, Any>()
    private val NONE = Any()

    private fun key(m: Media) = "${m.id}:${m.path}:${m.size}:${m.time}"

    /** Only pictures a camera writes as motion photos. */
    fun mayBe(m: Media) = !m.video && (m.mime == "image/jpeg" || m.mime == "image/jpg" || m.mime == "image/heic" || m.mime == "image/heif")

    /** Cheap guess from the name alone (Pixel „….MP.jpg“, older „MVIMG_…“), for the small mark in the grid. */
    fun nameHint(name: String) = name.contains(".MP.", true) || name.endsWith(".MP", true) || name.startsWith("MVIMG_", true)

    /** The video's place in [m], or null. Reads the file: not on the main thread. */
    fun find(ctx: Context, m: Media): MotionPhoto.Clip? {
        if (!mayBe(m)) return null
        found[key(m)]?.let { return it as? MotionPhoto.Clip }
        val c = runCatching { withChannel(ctx, m) { ch -> MotionPhoto.locate(ch.size()) { pos, len -> readAt(ch, pos, len) } } }.getOrNull()
        found[key(m)] = c ?: NONE
        return c
    }

    fun cached(m: Media): MotionPhoto.Clip? = found[key(m)] as? MotionPhoto.Clip

    private fun readAt(ch: java.nio.channels.FileChannel, pos: Long, len: Int): ByteArray? {
        if (pos < 0 || len <= 0) return null
        val buf = ByteBuffer.allocate(len)
        var p = pos
        while (buf.hasRemaining()) { val n = ch.read(buf, p); if (n <= 0) break; p += n }
        return if (buf.position() == 0) null else buf.array().copyOf(buf.position())
    }

    private fun <T> withChannel(ctx: Context, m: Media, block: (java.nio.channels.FileChannel) -> T): T? {
        val f = File(m.path)
        if (m.path.isNotEmpty() && f.canRead()) return FileInputStream(f).use { block(it.channel) }
        val uri = runCatching { android.provider.MediaStore.setRequireOriginal(m.uri) }.getOrDefault(m.uri)
        val pfd = runCatching { ctx.contentResolver.openFileDescriptor(uri, "r") }.getOrNull() ?: ctx.contentResolver.openFileDescriptor(m.uri, "r") ?: return null
        return pfd.use { FileInputStream(it.fileDescriptor).use { s -> block(s.channel) } }
    }

    private fun copyClip(ctx: Context, m: Media, c: MotionPhoto.Clip, out: java.io.OutputStream): Boolean = withChannel(ctx, m) { ch ->
        var left = c.length
        var pos = c.offset
        val buf = ByteBuffer.allocate(256 * 1024)
        while (left > 0) {
            buf.clear(); if (left < buf.capacity()) buf.limit(left.toInt())
            val n = ch.read(buf, pos); if (n <= 0) break
            out.write(buf.array(), 0, n); pos += n; left -= n
        }
        left == 0L
    } ?: false

    /** The video as a file in the cache (made once). Not on the main thread. */
    fun extract(ctx: Context, m: Media): File? {
        val c = find(ctx, m) ?: return null
        val dir = File(ctx.cacheDir, "motion").apply { mkdirs() }
        val f = File(dir, "${key(m).hashCode().toUInt()}.mp4")
        if (f.length() == c.length) return f
        // keep the cache small: only the last few clips
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(6)?.forEach { it.delete() }
        val ok = runCatching { f.outputStream().use { copyClip(ctx, m, c, it) } }.getOrDefault(false)
        return if (ok) f else { f.delete(); null }
    }

    /** „Video speichern“: the clip as a new video next to the photo. Not on the main thread. */
    fun save(ctx: Context, m: Media): Boolean {
        val c = find(ctx, m) ?: return false
        val name = m.name.substringBeforeLast('.').removeSuffix(".MP").removeSuffix(".mp") + "_Bewegung.mp4"
        val out = Gallery.insert(ctx, name, "video/mp4", Gallery.copyPath(m), true) ?: return false
        val ok = runCatching { ctx.contentResolver.openOutputStream(out)!!.use { copyClip(ctx, m, c, it) } }.getOrDefault(false)
        if (ok) Gallery.publish(ctx, out) else runCatching { ctx.contentResolver.delete(out, null, null) }
        return ok
    }
}

/** The small „Bewegt“ mark on the photo; a tap plays the clip, a second tap stops it. */
@Composable
fun MotionBadge(playing: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.clip(com.multiapp.ui.rs(14)).background(Color.Black.copy(alpha = .6f)).clickable(onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.MotionPhotosOn, null, tint = Color.White, modifier = Modifier.size(18.dp))
        Text("Bewegt", color = Color.White, fontSize = 13.sp)
        Icon(if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, if (playing) "Bewegung anhalten" else "Bewegung abspielen",
            tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

/** Plays [file] once over the photo, without controls (the app's ExoPlayer); [onEnd] when it's over. */
@OptIn(UnstableApi::class)
@Composable
fun MotionClipView(file: File, modifier: Modifier = Modifier, onEnd: () -> Unit) {
    val ctx = LocalContext.current
    val player = remember(file) {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file)))
            prepare(); playWhenReady = true
        }
    }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) onEnd() }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) { onEnd() }
        }
        player.addListener(l)
        onDispose { player.removeListener(l); player.release() }
    }
    AndroidView({ c ->
        PlayerView(c).apply {
            this.player = player
            useController = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
    }, modifier.fillMaxSize())
}
