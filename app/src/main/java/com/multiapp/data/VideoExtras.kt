package com.multiapp.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileDescriptor
import java.nio.ByteBuffer

/**
 * More video tools (picked 14A, offline): sound as M4A, without sound, smaller, turned.
 * Everything but „Verkleinern“ copies the data as it is (no quality loss, fast).
 */
object VideoExtras {
    class Problem(msg: String) : Exception(msg)

    private fun rotation(ctx: Context, uri: Uri): Int = runCatching {
        val r = MediaMetadataRetriever(); r.setDataSource(ctx, uri)
        (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0).also { r.release() }
    }.getOrDefault(0)

    /** Copies the chosen tracks of [src] into [out] as MP4; [turn] is added to the video's own rotation. */
    private fun remux(ctx: Context, src: Uri, out: FileDescriptor, video: Boolean, audio: Boolean, turn: Int, onProgress: (Float) -> Unit) {
        val ex = MediaExtractor()
        ex.setDataSource(ctx, src, null)
        val mux = MediaMuxer(out, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            val map = HashMap<Int, Int>()
            var bufSize = 1 shl 20
            var dur = 0L
            for (t in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(t)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                val isV = mime.startsWith("video/"); val isA = mime.startsWith("audio/")
                if (!(isV && video) && !(isA && audio)) continue
                if (isA && !video && mime != MediaFormat.MIMETYPE_AUDIO_AAC)
                    throw Problem("Der Ton dieses Videos (${mime.removePrefix("audio/")}) lässt sich nicht ohne Umwandeln als M4A speichern")
                ex.selectTrack(t)
                map[t] = mux.addTrack(f)
                if (f.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) bufSize = maxOf(bufSize, f.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                if (f.containsKey(MediaFormat.KEY_DURATION)) dur = maxOf(dur, f.getLong(MediaFormat.KEY_DURATION))
            }
            if (map.isEmpty()) throw Problem(if (!video) "Dieses Video hat keinen Ton" else "Keine Videospur gefunden")
            if (video) mux.setOrientationHint(((rotation(ctx, src) + turn) % 360 + 360) % 360)
            mux.start()
            val buf = ByteBuffer.allocate(bufSize)
            val info = MediaCodec.BufferInfo()
            var n = 0
            while (true) {
                info.offset = 0
                info.size = ex.readSampleData(buf, 0)
                if (info.size < 0) break
                info.presentationTimeUs = ex.sampleTime.coerceAtLeast(0)
                info.flags = if ((ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                map[ex.sampleTrackIndex]?.let { mux.writeSampleData(it, buf, info) }
                if (++n % 200 == 0 && dur > 0) onProgress((info.presentationTimeUs.toFloat() / dur).coerceIn(0f, 1f))
                ex.advance()
            }
            mux.stop()
        } finally {
            runCatching { mux.release() }
            ex.release()
        }
    }

    /** A new pending audio file in Music/Multi-App. */
    private fun insertAudio(ctx: Context, name: String): Uri? {
        val v = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "audio/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/Multi-App/")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        return runCatching { ctx.contentResolver.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v) }.getOrNull()
    }

    private fun write(ctx: Context, out: Uri, job: (FileDescriptor) -> Unit): Uri {
        try {
            (ctx.contentResolver.openFileDescriptor(out, "rw") ?: throw Problem("Speichern nicht möglich")).use { job(it.fileDescriptor) }
            Gallery.publish(ctx, out)
            return out
        } catch (e: Throwable) {
            runCatching { ctx.contentResolver.delete(out, null, null) }
            throw e
        }
    }

    /** Only the sound, as M4A in Musik/Multi-App (AAC is copied as it is). */
    fun sound(ctx: Context, m: Media, onProgress: (Float) -> Unit): Uri {
        val out = insertAudio(ctx, m.name.substringBeforeLast('.') + ".m4a") ?: throw Problem("Speichern nicht möglich")
        return write(ctx, out) { remux(ctx, m.uri, it, video = false, audio = true, turn = 0, onProgress) }
    }

    /** The video without its sound, next to the original. */
    fun mute(ctx: Context, m: Media, onProgress: (Float) -> Unit): Uri {
        val out = Gallery.insert(ctx, Gallery.editedName(m.name, "ohne-ton", "mp4"), "video/mp4", Gallery.copyPath(m), true) ?: throw Problem("Speichern nicht möglich")
        return write(ctx, out) { remux(ctx, m.uri, it, video = true, audio = false, turn = 0, onProgress) }
    }

    /** The video turned by [deg] (90, 180, 270), only the orientation mark changes. */
    fun rotate(ctx: Context, m: Media, deg: Int, onProgress: (Float) -> Unit): Uri {
        val out = Gallery.insert(ctx, Gallery.editedName(m.name, "gedreht", "mp4"), "video/mp4", Gallery.copyPath(m), true) ?: throw Problem("Speichern nicht möglich")
        return write(ctx, out) { remux(ctx, m.uri, it, video = true, audio = true, turn = deg, onProgress) }
    }

    /** Short side in pixels and bit rate for „Verkleinern“. */
    class Size(val label: String, val short: Int, val bitrate: Int)
    val SIZES = listOf(Size("1080p", 1080, 6_000_000), Size("720p", 720, 2_500_000), Size("480p", 480, 1_000_000))

    /** Rough size of the result in bytes (video + ~128 kbit/s sound). */
    fun estimate(durMs: Long, s: Size): Long = durMs / 1000 * (s.bitrate + 128_000L) / 8

    /**
     * A smaller copy (H.264, AAC) with Media3 Transformer, next to the original. Runs on the main thread (Transformer needs
     * a looper) and copies the result in on an IO thread. Cancelling the coroutine stops it.
     */
    @OptIn(UnstableApi::class)
    suspend fun smaller(ctx: Context, m: Media, s: Size, onProgress: (Float) -> Unit): Uri {
        val dir = File(ctx.cacheDir, "tools/video").apply { mkdirs() }
        val tmp = File(dir, "${System.nanoTime()}.mp4")
        // the visible picture: portrait when the frame is tall, or when it is turned by 90°
        val (w, h, rot) = withContext(Dispatchers.IO) {
            runCatching {
                val r = MediaMetadataRetriever(); r.setDataSource(ctx, m.uri)
                val x = listOf(
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0,
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0,
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0)
                r.release(); x
            }.getOrDefault(listOf(0, 0, 0))
        }
        val (vw, vh) = if (rot == 90 || rot == 270) h to w else w to h
        try {
            withContext(Dispatchers.Main) {
                val done = CompletableDeferred<Unit>()
                val enc = DefaultEncoderFactory.Builder(ctx)
                    .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(s.bitrate).build())
                    .build()
                val t = Transformer.Builder(ctx)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setEncoderFactory(enc)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) { done.complete(Unit) }
                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            done.completeExceptionally(exportException)
                        }
                    })
                    .build()
                val effects = if (vw > 0 && vh > 0 && minOf(vw, vh) > s.short) {
                    val k = s.short.toFloat() / minOf(vw, vh)
                    val ow = ((vw * k).toInt() / 2) * 2; val oh = ((vh * k).toInt() / 2) * 2
                    Effects(emptyList(), listOf(Presentation.createForWidthAndHeight(ow, oh, Presentation.LAYOUT_SCALE_TO_FIT)))
                } else Effects.EMPTY
                t.start(EditedMediaItem.Builder(MediaItem.fromUri(m.uri)).setEffects(effects).build(), tmp.path)
                val ph = ProgressHolder()
                try {
                    while (!done.isCompleted) {
                        if (t.getProgress(ph) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(ph.progress / 100f)
                        delay(250)
                    }
                    done.await()
                } catch (e: CancellationException) {
                    t.cancel(); throw e
                }
            }
            return withContext(Dispatchers.IO) {
                if (!tmp.isFile || tmp.length() == 0L) throw Problem("Das Video konnte nicht verkleinert werden")
                val out = Gallery.insert(ctx, Gallery.editedName(m.name, s.label, "mp4"), "video/mp4", Gallery.copyPath(m), true)
                    ?: throw Problem("Speichern nicht möglich")
                try {
                    (ctx.contentResolver.openOutputStream(out) ?: throw Problem("Speichern nicht möglich")).use { o -> tmp.inputStream().use { it.copyTo(o) } }
                    Gallery.publish(ctx, out); out
                } catch (e: Throwable) { runCatching { ctx.contentResolver.delete(out, null, null) }; throw e }
            }
        } finally { tmp.delete() }
    }
}
