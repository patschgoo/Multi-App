package com.multiapp.data

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.ContentUris
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.security.MessageDigest

/**
 * One picture cache for the whole app (picked 8C): previews in Dateien, covers in Bibliothek and Musik, app icons,
 * the gallery grid. Sized in bytes (1/8 of what Android gives the app), emptied when Android asks for memory.
 * Each area uses its own [area] name, so one area can be emptied without the others.
 */
object ImageCache {
    @Volatile private var lru: LruCache<String, Bitmap>? = null
    @Volatile private var registered = false

    private fun cache(): LruCache<String, Bitmap> = lru ?: synchronized(this) {
        lru ?: run {
            val mb = runCatching { Store.app.getSystemService(ActivityManager::class.java).memoryClass }
                .getOrElse { (Runtime.getRuntime().maxMemory() / (1024 * 1024)).toInt() }.coerceAtLeast(32)
            object : LruCache<String, Bitmap>(mb * 1024 * 1024 / 8) {
                override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount.coerceAtLeast(1)
            }.also { lru = it }
        }
    }

    /** Listens for Android's memory warnings (once per process). */
    fun register(ctx: Context) {
        if (registered) return
        registered = true
        ctx.applicationContext.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                val c = lru ?: return
                // UI hidden: keep half; in the background or memory low: empty
                if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND || level == 10 /* RUNNING_LOW */ || level == 15 /* RUNNING_CRITICAL */) c.evictAll()
                else if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) c.trimToSize(c.maxSize() / 2)
            }
            override fun onConfigurationChanged(newConfig: Configuration) {}
            @Deprecated("Deprecated in Java")
            override fun onLowMemory() { lru?.evictAll() }
        })
    }

    fun clear() { lru?.evictAll() }

    /** One area's part of the cache (Bitmaps). */
    class Area(private val name: String) {
        private fun k(key: String) = "$name|$key"
        fun get(key: String): Bitmap? = cache().get(k(key))
        fun put(key: String, b: Bitmap) { cache().put(k(key), b) }
        fun evictAll() { val c = cache(); c.snapshot().keys.filter { it.startsWith("$name|") }.forEach { c.remove(it) } }
    }

    /** The same for Compose pictures. */
    class Images(name: String) {
        private val a = Area(name)
        fun get(key: String): ImageBitmap? = a.get(key)?.asImageBitmap()
        fun put(key: String, b: ImageBitmap) = a.put(key, b.asAndroidBitmap())
        fun evictAll() = a.evictAll()
    }

    fun area(name: String) = Area(name)
    fun images(name: String) = Images(name)

    // ------------------------------------------------------------------ previews for files

    /** Android's own preview for a file it has indexed (pictures, videos); null when it isn't in the media index. */
    fun mediaThumb(ctx: Context, f: File, video: Boolean, px: Int): Bitmap? = runCatching {
        val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        @Suppress("DEPRECATION")
        val id = ctx.contentResolver.query(base, arrayOf(MediaStore.MediaColumns._ID), "${MediaStore.MediaColumns.DATA}=?", arrayOf(f.absolutePath), null)
            ?.use { c -> if (c.moveToFirst()) c.getLong(0) else null } ?: return null
        ctx.contentResolver.loadThumbnail(ContentUris.withAppendedId(base, id), Size(px, px), null)
    }.getOrNull()

    private const val VTHUMB_MAX = 100L * 1024 * 1024
    @Volatile private var lastTrim = 0L

    private fun vthumbFile(ctx: Context, f: File, px: Int): File {
        val h = MessageDigest.getInstance("SHA-1").digest("${f.absolutePath}|${f.lastModified()}|${f.length()}|$px".toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(File(ctx.cacheDir, "vthumbs").apply { mkdirs() }, "$h.jpg")
    }

    /**
     * A frame of a video as a small picture, kept on disk in cacheDir/vthumbs (at most 100 MB, oldest go first), so a
     * folder of videos doesn't have to be read again every time. Blocking.
     */
    fun videoThumb(ctx: Context, f: File, px: Int): Bitmap? {
        val disk = vthumbFile(ctx, f, px)
        if (disk.isFile) {
            BitmapFactory.decodeFile(disk.path)?.let { disk.setLastModified(System.currentTimeMillis()); return it }
        }
        val b = mediaThumb(ctx, f, true, px)
            ?: runCatching { android.media.ThumbnailUtils.createVideoThumbnail(f, Size(px, px), null) }.getOrNull()
            ?: return null
        runCatching {
            val tmp = File(disk.parentFile, disk.name + ".tmp")
            tmp.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            tmp.renameTo(disk)
        }
        trimDisk(disk.parentFile ?: return b)
        return b
    }

    private fun trimDisk(dir: File) {
        val now = System.currentTimeMillis()
        if (now - lastTrim < 60_000L) return
        lastTrim = now
        runCatching {
            val files = dir.listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() } ?: return
            var total = files.sumOf { it.length() }
            for (f in files) { if (total <= VTHUMB_MAX) break; total -= f.length(); f.delete() }
        }
    }
}
