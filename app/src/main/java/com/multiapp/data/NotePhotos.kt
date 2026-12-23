package com.multiapp.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.File

/**
 * Note photos: taken with the camera at full size or picked from the gallery, stored in files/images as JPEG
 * (long side at most [MAX_SIDE], turned upright). Locked notes keep them encrypted (see [NoteVault.sealFiles]).
 */
object NotePhotos {
    private const val MAX_SIDE = 2560

    fun dir(ctx: Context) = File(ctx.filesDir, "images").apply { mkdirs() }

    /** A temp file in the cache for the camera app to write the full photo into, and its content Uri. */
    fun cameraTarget(ctx: Context): Pair<File, Uri> {
        val d = File(ctx.cacheDir, "picked").apply { mkdirs() }
        val f = File(d, "camera_${System.currentTimeMillis()}.jpg")
        return f to FileOps.uri(ctx, f)
    }

    /** Copies a photo into the note photos, smaller and upright. Null when it could not be read. Not on the main thread. */
    fun import(ctx: Context, uri: Uri): String? = runCatching {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        save(ctx, bytes)
    }.getOrNull()

    /** Same as [import] for a file (the camera's temp file), which is deleted afterwards. */
    fun importFile(ctx: Context, f: File): String? = runCatching {
        if (!f.isFile || f.length() == 0L) return null
        save(ctx, f.readBytes())
    }.getOrNull().also { f.delete() }

    /** A sticker as it is, see-through and small, among the note photos (pick 19B). Not on the main thread. */
    fun sticker(ctx: Context, f: File): String? = runCatching {
        f.copyTo(File(dir(ctx), "sticker_${System.currentTimeMillis()}_${(1000..9999).random()}.webp")).absolutePath
    }.getOrNull()

    private fun save(ctx: Context, bytes: ByteArray): String? {
        val bmp = decode(bytes, MAX_SIDE) ?: return null
        val out = File(dir(ctx), "photo_${System.currentTimeMillis()}_${(1000..9999).random()}.jpg")
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        bmp.recycle()
        return out.absolutePath
    }

    /** Decodes [bytes] with its long side about [maxSide] or a bit more, turned upright by its EXIF data. */
    fun decode(bytes: ByteArray, maxSide: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var sample = 1
        while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= maxSide) sample *= 2
        var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val long = maxOf(bmp.width, bmp.height)
        if (long > maxSide) {
            val s = maxSide.toFloat() / long
            bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt().coerceAtLeast(1), (bmp.height * s).toInt().coerceAtLeast(1), true)
        }
        val deg = runCatching {
            when (ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        if (deg != 0f) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg) }, true)
        return bmp
    }

    /** A note photo for showing, decrypted when the note is locked and open; null when not possible. Not on the main thread. */
    fun load(noteId: Long, path: String, maxSide: Int): Bitmap? =
        NoteVault.readFile(noteId, path)?.let { runCatching { decode(it, maxSide) }.getOrNull() }
}
