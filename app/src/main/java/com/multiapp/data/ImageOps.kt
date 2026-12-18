package com.multiapp.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.OutputStream
import kotlin.math.roundToInt

/** Picture tools (offline): resize, compress, crop, turn, and remove the location or all metadata. */
object ImageOps {
    enum class Format(val label: String, val ext: String, val mime: String, val cf: Bitmap.CompressFormat) {
        JPEG("JPG", "jpg", "image/jpeg", Bitmap.CompressFormat.JPEG),
        PNG("PNG", "png", "image/png", Bitmap.CompressFormat.PNG),
        @Suppress("DEPRECATION")
        WEBP("WebP", "webp", "image/webp", if (android.os.Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP),
    }

    /** What to do: [crop] as fractions (left, top, right, bottom) of the turned picture, [maxSide] 0 = keep size. */
    data class Job(
        val maxSide: Int = 0,
        val percent: Int = 100,
        val quality: Int = 85,
        val format: Format = Format.JPEG,
        val turn: Int = 0,
        val crop: FloatArray? = null,
    )

    data class Info(val width: Int, val height: Int, val size: Long, val hasGps: Boolean, val hasExif: Boolean, val orientation: Int, val gps: DoubleArray?)

    fun info(f: File): Info {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        val ex = runCatching { ExifInterface(f.path) }.getOrNull()
        val gps = ex?.latLong
        val rot = ex?.rotationDegrees ?: 0
        val (w, h) = if (rot == 90 || rot == 270) o.outHeight to o.outWidth else o.outWidth to o.outHeight
        val any = ex != null && listOf(ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_SOFTWARE).any { ex.getAttribute(it) != null }
        return Info(w, h, f.length(), gps != null, any, rot, gps)
    }

    /** The picture upright (EXIF orientation applied), decoded no larger than needed for [maxSide] (0 = full). */
    fun decode(f: File, maxSide: Int = 0): Bitmap {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var s = 1
        if (maxSide > 0) while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= maxSide) s *= 2
        // very large pictures: never more than ~48 MP in memory
        while (o.outWidth.toLong() * o.outHeight / (s.toLong() * s) > 48_000_000L) s *= 2
        val bm = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
            ?: throw IllegalArgumentException("Kein lesbares Bild")
        val rot = runCatching { ExifInterface(f.path).rotationDegrees }.getOrDefault(0)
        return turn(bm, rot)
    }

    fun turn(bm: Bitmap, deg: Int): Bitmap {
        val d = ((deg % 360) + 360) % 360
        if (d == 0) return bm
        val r = Bitmap.createBitmap(bm, 0, 0, bm.width, bm.height, Matrix().apply { postRotate(d.toFloat()) }, true)
        if (r !== bm) bm.recycle()
        return r
    }

    /** Applies [j] to the picture in [f] and writes it (without any metadata) to [out]. Returns the new size in pixels. */
    fun process(f: File, j: Job, out: OutputStream): Pair<Int, Int> {
        var bm = turn(decode(f), j.turn)
        j.crop?.let { c ->
            val l = (c[0] * bm.width).roundToInt().coerceIn(0, bm.width - 1)
            val t = (c[1] * bm.height).roundToInt().coerceIn(0, bm.height - 1)
            val r = (c[2] * bm.width).roundToInt().coerceIn(l + 1, bm.width)
            val b = (c[3] * bm.height).roundToInt().coerceIn(t + 1, bm.height)
            if (l > 0 || t > 0 || r < bm.width || b < bm.height) {
                val n = Bitmap.createBitmap(bm, l, t, r - l, b - t)
                if (n !== bm) bm.recycle()
                bm = n
            }
        }
        val scale = when {
            j.maxSide > 0 && maxOf(bm.width, bm.height) > j.maxSide -> j.maxSide.toFloat() / maxOf(bm.width, bm.height)
            j.maxSide == 0 && j.percent in 1..99 -> j.percent / 100f
            else -> 1f
        }
        if (scale < 1f) {
            val n = Bitmap.createScaledBitmap(bm, (bm.width * scale).roundToInt().coerceAtLeast(1), (bm.height * scale).roundToInt().coerceAtLeast(1), true)
            if (n !== bm) bm.recycle()
            bm = n
        }
        if (j.format == Format.JPEG && bm.hasAlpha()) {
            // JPG has no transparency: white behind it
            val n = Bitmap.createBitmap(bm.width, bm.height, Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(n).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(bm, 0f, 0f, null) }
            bm.recycle(); bm = n
        }
        val size = bm.width to bm.height
        bm.compress(j.format.cf, j.quality.coerceIn(1, 100), out)
        out.flush()
        bm.recycle()
        return size
    }

    private val GPS_TAGS = listOf(
        ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF, ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF, ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD, ExifInterface.TAG_GPS_AREA_INFORMATION, ExifInterface.TAG_GPS_SPEED, ExifInterface.TAG_GPS_SPEED_REF,
        ExifInterface.TAG_GPS_IMG_DIRECTION, ExifInterface.TAG_GPS_IMG_DIRECTION_REF, ExifInterface.TAG_GPS_DEST_BEARING, ExifInterface.TAG_GPS_DEST_BEARING_REF,
        ExifInterface.TAG_GPS_DEST_LATITUDE, ExifInterface.TAG_GPS_DEST_LATITUDE_REF, ExifInterface.TAG_GPS_DEST_LONGITUDE, ExifInterface.TAG_GPS_DEST_LONGITUDE_REF,
        ExifInterface.TAG_GPS_MAP_DATUM, ExifInterface.TAG_GPS_SATELLITES, ExifInterface.TAG_GPS_STATUS, ExifInterface.TAG_GPS_MEASURE_MODE,
        ExifInterface.TAG_GPS_DOP, ExifInterface.TAG_GPS_TRACK, ExifInterface.TAG_GPS_TRACK_REF, ExifInterface.TAG_GPS_DIFFERENTIAL,
        ExifInterface.TAG_GPS_H_POSITIONING_ERROR, ExifInterface.TAG_GPS_VERSION_ID,
    )

    /**
     * Removes the location from a copy of the picture without re-encoding it (same quality). [all] also removes camera,
     * date and the other EXIF data (the picture keeps its orientation). Only JPG, PNG and WebP can be changed this way.
     */
    fun stripInPlace(copy: File, all: Boolean) {
        val ex = ExifInterface(copy.path)
        val rot = ex.getAttribute(ExifInterface.TAG_ORIENTATION)
        if (all) {
            ALL_TAGS.forEach { ex.setAttribute(it, null) }
            rot?.let { ex.setAttribute(ExifInterface.TAG_ORIENTATION, it) }
        } else GPS_TAGS.forEach { ex.setAttribute(it, null) }
        ex.saveAttributes()
    }

    fun canStripInPlace(mime: String) = mime == "image/jpeg" || mime == "image/png" || mime == "image/webp"

    private val ALL_TAGS = GPS_TAGS + listOf(
        ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_SOFTWARE, ExifInterface.TAG_ARTIST, ExifInterface.TAG_COPYRIGHT,
        ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME, ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME, ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
        ExifInterface.TAG_IMAGE_DESCRIPTION, ExifInterface.TAG_USER_COMMENT, ExifInterface.TAG_CAMERA_OWNER_NAME, ExifInterface.TAG_BODY_SERIAL_NUMBER,
        ExifInterface.TAG_LENS_MAKE, ExifInterface.TAG_LENS_MODEL, ExifInterface.TAG_LENS_SERIAL_NUMBER, ExifInterface.TAG_IMAGE_UNIQUE_ID,
        ExifInterface.TAG_MAKER_NOTE, ExifInterface.TAG_XMP,
    )

    fun outName(name: String, suffix: String, fmt: Format?): String {
        val stem = name.substringBeforeLast('.')
        val ext = fmt?.ext ?: name.substringAfterLast('.', "jpg")
        return "$stem-$suffix.$ext"
    }
}
