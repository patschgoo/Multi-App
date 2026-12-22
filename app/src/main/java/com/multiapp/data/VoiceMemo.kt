package com.multiapp.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/**
 * Voice memos in notes: an .m4a next to the note photos (files/images), so backups, the note Papierkorb and the
 * clean-up of left-over files treat it like a photo. On locked notes it is encrypted like the photos (NoteVault.sealFiles).
 */
object VoiceMemo {
    /** note that should start recording when it opens („Nur Sprachaufnahme“ in the Notizen + menu) */
    @Volatile var startFor: Long? = null
    /** a memo is being recorded right now (an update waits for it) */
    @Volatile var recording = false
        private set

    fun dir(ctx: Context) = File(ctx.filesDir, "images").apply { mkdirs() }

    fun newFile(ctx: Context) = File(dir(ctx), "memo_${System.currentTimeMillis()}.m4a")

    /** Length in milliseconds, 0 when unknown. */
    fun durationMs(path: String): Long = runCatching {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(path)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally { runCatching { r.release() } }
    }.getOrDefault(0L)

    /** Length of a recording held in memory (a decrypted memo of a locked note). */
    fun durationMs(bytes: ByteArray): Long = runCatching {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(Source(bytes))
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally { runCatching { r.release() } }
    }.getOrDefault(0L)

    /** Plays or reads a recording from memory, so a decrypted memo never touches the disk. */
    class Source(private val data: ByteArray) : android.media.MediaDataSource() {
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position >= data.size) return -1
            val n = minOf(size.toLong(), data.size - position).toInt()
            System.arraycopy(data, position.toInt(), buffer, offset, n)
            return n
        }
        override fun getSize(): Long = data.size.toLong()
        override fun close() {}
    }

    fun clock(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }

    /** One recording. Needs the microphone permission. */
    class Recorder(ctx: Context, val file: File) {
        private val rec: MediaRecorder =
            if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
        private var started = false
        val startedAt = System.currentTimeMillis()

        /** Starts recording; false when the microphone could not be used. */
        fun start(): Boolean = runCatching {
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            // speech: mono, 16 kHz is what the recogniser works with
            rec.setAudioChannels(1)
            rec.setAudioSamplingRate(16_000)
            rec.setAudioEncodingBitRate(48_000)
            rec.setMaxDuration(60 * 60 * 1000)
            rec.setOutputFile(file.absolutePath)
            rec.prepare()
            rec.start()
            started = true; recording = true
            true
        }.getOrElse { runCatching { rec.release() }; file.delete(); false }

        /** Loudness 0..1 since the last call. */
        fun level(): Float = if (!started) 0f else runCatching { (rec.maxAmplitude / 20_000f).coerceIn(0f, 1f) }.getOrDefault(0f)

        /** Stops; true when a usable file was written. */
        fun stop(): Boolean {
            if (!started) return false
            started = false; recording = false
            val ok = runCatching { rec.stop(); true }.getOrDefault(false)
            runCatching { rec.release() }
            if (!ok || file.length() == 0L) { file.delete(); return false }
            return true
        }

        /** Stops and throws the recording away. */
        fun cancel() {
            if (started) runCatching { rec.stop() }
            started = false; recording = false
            runCatching { rec.release() }
            file.delete()
        }
    }
}
