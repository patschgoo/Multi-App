package com.multiapp.data

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/**
 * Recordings that survive a crash or an empty battery (second check 4B): while recording, the sound goes piece by piece
 * into a hidden .aac file that is playable at every moment. Only when the recording ends it becomes the usual .m4a.
 */
object RawRec {
    private val RAW = Regex("""\.(.+)\.rec\.aac""")

    fun rawOf(target: File) = File(target.parentFile, ".${target.nameWithoutExtension}.rec.aac")
    fun targetOf(raw: File): File? = RAW.matchEntire(raw.name)?.let { File(raw.parentFile, it.groupValues[1] + ".m4a") }
    /** A thrown-away recording waiting for its „Rückgängig“: never brought back by [leftovers]. */
    fun thrown(raw: File) = File(raw.parentFile, raw.name.removeSuffix(".rec.aac") + ".weg.aac")

    /** Unfinished recordings in [dir]; thrown-away ones are cleaned up. */
    fun leftovers(dir: File): List<File> {
        val l = dir.listFiles()?.filter { it.isFile && it.name.startsWith(".") } ?: return emptyList()
        l.filter { it.name.endsWith(".weg.aac") || it.name.endsWith(".rec.m4a") }.forEach { it.delete() }
        return l.filter { RAW.matches(it.name) }.filter { it.length() > 0 || !it.delete() }
    }

    /**
     * Puts the sound of [raw] into [target] (.m4a, same quality, nothing is encoded again) and removes [raw].
     * If that fails the sound is kept as .aac. Returns the finished file, null when there is no sound in it.
     */
    fun finish(raw: File, target: File): File? {
        if (!raw.isFile) return null
        val tmp = File(target.parentFile, ".${target.nameWithoutExtension}.rec.m4a")
        val frames = runCatching { remux(raw, tmp) }.getOrElse { -1 }
        if (frames > 0 && tmp.length() > 0 && tmp.renameTo(target)) { raw.delete(); return target }
        tmp.delete()
        if (frames == 0 || raw.length() < 200) { raw.delete(); return null }
        return File(target.parentFile, target.nameWithoutExtension + ".aac").takeIf { raw.renameTo(it) }
    }

    private fun remux(from: File, to: File): Int {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(from.path)
            if (ex.trackCount == 0) return 0
            ex.selectTrack(0)
            val mux = MediaMuxer(to.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var n = 0
            try {
                val track = mux.addTrack(ex.getTrackFormat(0))
                mux.start()
                val buf = ByteBuffer.allocateDirect(1 shl 17)
                val info = MediaCodec.BufferInfo()
                while (true) {
                    val size = ex.readSampleData(buf, 0)
                    if (size < 0) break
                    info.set(0, size, ex.sampleTime, MediaCodec.BUFFER_FLAG_KEY_FRAME)
                    mux.writeSampleData(track, buf, info)
                    n++
                    if (!ex.advance()) break
                }
                if (n > 0) mux.stop()
            } finally { runCatching { mux.release() } }
            return n
        } finally { ex.release() }
    }
}
