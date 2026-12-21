package com.multiapp.data

import android.content.Context
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.TagOptionSingleton
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.File
import java.util.logging.Level
import java.util.logging.Logger

/**
 * „Infos bearbeiten“ in Musik (picked features 22B): title, artist, album, track number, year and cover, written into
 * the files themselves (MP3, M4A, FLAC, OGG …) with jaudiotagger, so other players see the same. Several songs at once:
 * only the fields that were changed are written.
 */
object TagEdit {
    data class Info(
        val title: String = "", val artist: String = "", val album: String = "", val track: String = "", val year: String = "",
        val cover: ByteArray? = null,
    )

    /** What to write; null = leave as it is. [cover] empty = remove the picture. */
    data class Change(
        val title: String? = null, val artist: String? = null, val album: String? = null, val track: String? = null, val year: String? = null,
        val cover: ByteArray? = null, val coverMime: String = "image/jpeg",
    ) {
        val empty get() = title == null && artist == null && album == null && track == null && year == null && cover == null
    }

    private var ready = false
    private fun init() {
        if (ready) return
        ready = true
        runCatching { TagOptionSingleton.getInstance().setAndroid(true) }
        // jaudiotagger talks a lot on java.util.logging
        runCatching { Logger.getLogger("org.jaudiotagger").level = Level.OFF }
    }

    val formats = setOf("mp3", "m4a", "m4b", "mp4", "aac", "flac", "ogg", "oga", "opus", "wma", "wav", "aif", "aiff", "dsf")

    fun canEdit(f: File) = f.extension.lowercase() in formats

    /** The tags of one file (blocking). */
    fun read(f: File): Info? = runCatching {
        init()
        val tag = AudioFileIO.read(f).tag ?: return Info()
        fun g(k: FieldKey) = runCatching { tag.getFirst(k) }.getOrNull().orEmpty()
        Info(g(FieldKey.TITLE), g(FieldKey.ARTIST), g(FieldKey.ALBUM), g(FieldKey.TRACK), g(FieldKey.YEAR),
            runCatching { tag.firstArtwork?.binaryData }.getOrNull())
    }.getOrNull()

    /** Lyrics stored in the song (USLT, ©lyr, LYRICS), blank when there are none. */
    fun lyrics(f: File): String = runCatching {
        init()
        AudioFileIO.read(f).tag?.getFirst(FieldKey.LYRICS).orEmpty()
    }.getOrDefault("")

    /** Writes [c] into every file; returns how many worked. Blocking. Afterwards Android's index and the library are refreshed. */
    fun write(ctx: Context, files: List<File>, c: Change): Int {
        if (c.empty) return 0
        init()
        var ok = 0
        files.forEach { f ->
            val done = runCatching {
                val af = AudioFileIO.read(f)
                val tag = af.tagOrCreateAndSetDefault
                fun put(k: FieldKey, v: String?) {
                    if (v == null) return
                    if (v.isBlank()) runCatching { tag.deleteField(k) } else tag.setField(k, v.trim())
                }
                put(FieldKey.TITLE, c.title)
                put(FieldKey.ARTIST, c.artist)
                put(FieldKey.ALBUM, c.album)
                put(FieldKey.TRACK, c.track)
                put(FieldKey.YEAR, c.year)
                c.cover?.let { bytes ->
                    runCatching { tag.deleteArtworkField() }
                    if (bytes.isNotEmpty()) {
                        val art = ArtworkFactory.getNew()
                        art.binaryData = bytes
                        art.mimeType = c.coverMime
                        art.pictureType = 3 // front cover
                        tag.setField(art)
                    }
                }
                af.commit()
                true
            }.getOrDefault(false)
            if (done) ok++
        }
        if (ok > 0) refresh(ctx, files)
        return ok
    }

    /** Android's media index reads the new tags, then the music library. */
    fun refresh(ctx: Context, files: List<File>) {
        val app = ctx.applicationContext
        var left = files.size
        runCatching {
            android.media.MediaScannerConnection.scanFile(app, files.map { it.absolutePath }.toTypedArray(), null) { _, _ ->
                synchronized(this) { left-- }
                if (left <= 0) { AudioLib.scan(app); AudioLib.tagsChanged() }
            }
        }.onFailure { AudioLib.scan(app); AudioLib.tagsChanged() }
    }

    /** A picture from the phone as JPEG bytes, at most 1000 px (covers stay small inside the files). */
    fun coverFrom(ctx: Context, uri: android.net.Uri): ByteArray? = runCatching {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var s = 1
        while (o.outWidth / (s * 2) >= 1000 && o.outHeight / (s * 2) >= 1000) s *= 2
        val b = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
        val out = java.io.ByteArrayOutputStream()
        b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
        out.toByteArray()
    }.getOrNull()
}
