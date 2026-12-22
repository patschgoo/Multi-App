package com.multiapp.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.media.MediaExtractor
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import java.io.File
import java.nio.ByteBuffer

/** One photo or video from the phone's media index (MediaStore). */
data class Media(
    val id: Long,
    val uri: Uri,
    val path: String,
    val name: String,
    val video: Boolean,
    /** taken (or else changed) in ms */
    val time: Long,
    val size: Long,
    val width: Int,
    val height: Int,
    /** video length in ms */
    val duration: Long,
    val bucketId: Long,
    val bucket: String,
    /** folder relative to the volume root, e.g. "DCIM/Camera/" */
    val relPath: String,
    val mime: String,
    /** trashed items: when Android deletes them for good (ms), else 0 */
    val expires: Long = 0,
) {
    val folder: String get() = path.substringBeforeLast('/', "")
}

/** A folder with photos or videos. */
data class Album(val id: Long, val name: String, val folder: String, val relPath: String, val items: List<Media>) {
    val cover: Media get() = items.first()
    val count: Int get() = items.size
    val size: Long get() = items.sumOf { it.size }
    val latest: Long get() = items.maxOf { it.time }
}

/**
 * Galerie: photos and videos from MediaStore, everything offline.
 * Writing (trash, delete, move, replace) goes through MediaStore's own requests on Android 11+, so the system asks once
 * per batch (no question at all with „Medien verwalten“); Android 10 uses the app's file Papierkorb.
 */
object Gallery {
    /** Bumped after every change, so screens load again. */
    /** Bumped on every change (new GIF, trimmed video, edit, trash …); the Galerie reloads when it changes. */
    private val versionState = androidx.compose.runtime.mutableLongStateOf(0L)
    var version: Long
        get() = versionState.longValue
        set(v) { versionState.longValue = v }

    /** The last full load, for the start page tile and quick reopen. */
    @Volatile var cache: List<Media> = emptyList()

    private val thumbs = ImageCache.area("gallery")

    fun hasPermission(ctx: Context): Boolean = FileOps.hasAccess() ||
        if (Build.VERSION.SDK_INT >= 33) granted(ctx, "android.permission.READ_MEDIA_IMAGES") || granted(ctx, "android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
        else granted(ctx, android.Manifest.permission.READ_EXTERNAL_STORAGE)

    private fun granted(ctx: Context, p: String) = ctx.checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Permissions to ask for when the gallery opens. */
    fun permissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf("android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VIDEO",
            "android.permission.READ_MEDIA_VISUAL_USER_SELECTED", "android.permission.ACCESS_MEDIA_LOCATION")
        Build.VERSION.SDK_INT >= 33 -> arrayOf("android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VIDEO", "android.permission.ACCESS_MEDIA_LOCATION")
        else -> arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE, "android.permission.ACCESS_MEDIA_LOCATION")
    }

    /** Android 12+: „Medien verwalten“ lets the app trash and move without asking each time. */
    fun canManageMedia(ctx: Context): Boolean = Build.VERSION.SDK_INT >= 31 && MediaStore.canManageMedia(ctx)

    fun manageMediaIntent(ctx: Context): Intent? = if (Build.VERSION.SDK_INT >= 31)
        Intent(android.provider.Settings.ACTION_REQUEST_MANAGE_MEDIA, Uri.parse("package:" + ctx.packageName)) else null

    // ------------------------------------------------------------------------------------------ reading

    private val COLS = arrayOf(
        MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DATA, MediaStore.Files.FileColumns.DISPLAY_NAME,
        MediaStore.Files.FileColumns.MEDIA_TYPE, MediaStore.MediaColumns.DATE_TAKEN, MediaStore.Files.FileColumns.DATE_MODIFIED,
        MediaStore.Files.FileColumns.SIZE, MediaStore.MediaColumns.WIDTH, MediaStore.MediaColumns.HEIGHT,
        MediaStore.MediaColumns.DURATION, MediaStore.MediaColumns.BUCKET_ID, MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
        MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.Files.FileColumns.MIME_TYPE, MediaStore.MediaColumns.ORIENTATION,
    )

    /** All photos and videos, newest first. [trashed]: only the ones in Android's Papierkorb (Android 11+). */
    fun load(ctx: Context, trashed: Boolean = false): List<Media> {
        if (trashed && Build.VERSION.SDK_INT < 30) return emptyList()
        val uri = MediaStore.Files.getContentUri("external")
        val sel = "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE},${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO})"
        val out = ArrayList<Media>()
        val own = OwnDates.all(ctx)
        val c = if (Build.VERSION.SDK_INT >= 30) {
            val cols = COLS + MediaStore.MediaColumns.DATE_EXPIRES
            val args = Bundle().apply {
                putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, sel)
                putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC")
                putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, if (trashed) MediaStore.MATCH_ONLY else MediaStore.MATCH_EXCLUDE)
                putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_EXCLUDE)
            }
            runCatching { ctx.contentResolver.query(uri, cols, args, null) }.getOrNull()
        } else runCatching { ctx.contentResolver.query(uri, COLS, sel, null, "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC") }.getOrNull()
        c?.use {
            val exp = if (Build.VERSION.SDK_INT >= 30) it.getColumnIndex(MediaStore.MediaColumns.DATE_EXPIRES) else -1
            while (it.moveToNext()) {
                val id = it.getLong(0)
                val path = it.getString(1) ?: continue
                val video = it.getInt(3) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                val taken = it.getLong(4)
                val time = own[path] ?: if (taken > 0) taken else it.getLong(5) * 1000
                val orient = it.getInt(14)
                var w = it.getInt(7); var h = it.getInt(8)
                if (orient == 90 || orient == 270) { val t = w; w = h; h = t }
                val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                out += Media(
                    id, ContentUris.withAppendedId(base, id), path, it.getString(2) ?: path.substringAfterLast('/'), video, time,
                    it.getLong(6), w, h, it.getLong(9), it.getLong(10), it.getString(11) ?: path.substringBeforeLast('/').substringAfterLast('/'),
                    it.getString(12) ?: "", it.getString(13) ?: if (video) "video/*" else "image/*",
                    if (exp >= 0) it.getLong(exp) * 1000 else 0,
                )
            }
        }
        out.sortByDescending { it.time }
        if (!trashed) cache = out
        return out
    }

    /** Folders, sorted: 0 zuletzt geändert, 1 Name A–Z, 2 Name Z–A, 3 Größe, 4 Anzahl. Camera and Screenshots first when by date. */
    fun albums(items: List<Media>, sort: Int = 0): List<Album> {
        val list = items.groupBy { it.bucketId }.map { (id, l) -> Album(id, l.first().bucket, l.first().folder, l.first().relPath, l) }
        return when (sort) {
            1 -> ByName.sort(list) { it.name }
            2 -> ByName.sort(list) { it.name }.reversed()
            3 -> list.sortedByDescending { it.size }
            4 -> list.sortedByDescending { it.count }
            else -> list.sortedWith(compareBy<Album>({ !isCamera(it) }, { -it.latest }))
        }
    }

    fun isCamera(a: Album) = a.relPath.equals("DCIM/Camera/", true) || a.folder.endsWith("/DCIM/Camera", true)
    fun isScreenshot(m: Media) = m.relPath.contains("Screenshot", true) || m.bucket.contains("Screenshot", true)

    /** Small picture for grids (cached). */
    fun thumb(ctx: Context, m: Media, px: Int = 320): Bitmap? {
        val key = "${m.id}:${m.time}:$px"
        thumbs.get(key)?.let { return it }
        val b = runCatching { ctx.contentResolver.loadThumbnail(m.uri, Size(px, px), null) }.getOrNull()
            ?: runCatching { if (m.video) null else decode(ctx, m.uri, px) }.getOrNull()
        if (b != null) thumbs.put(key, b)
        return b
    }

    fun cachedThumb(m: Media, px: Int = 320): Bitmap? = thumbs.get("${m.id}:${m.time}:$px")

    /** The picture at most [max] pixels on its long side, turned the right way. */
    fun decode(ctx: Context, uri: Uri, max: Int = 2560): Bitmap? = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
            val s = info.size
            val long = maxOf(s.width, s.height)
            if (long > max) { val f = max.toFloat() / long; d.setTargetSize((s.width * f).toInt().coerceAtLeast(1), (s.height * f).toInt().coerceAtLeast(1)) }
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            d.isMutableRequired = false
        }
    }.getOrNull() ?: runCatching { ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } }.getOrNull()

    // ------------------------------------------------------------------------------------------ favourites and hidden albums

    fun isFav(m: Media) = m.path in Store.prefs.galFav
    fun toggleFav(items: List<Media>, on: Boolean) {
        val p = Store.prefs
        Store.prefs = p.copy(galFav = if (on) p.galFav + items.map { it.path } else p.galFav - items.map { it.path }.toSet())
        Store.save()
    }

    /**
     * Renames an album's folder (picked 12A). Favourites and hidden folders follow; the media index learns the new paths.
     * Returns null when it worked, else the reason. Blocking.
     */
    fun renameAlbum(ctx: Context, folder: String, newName: String): String? {
        val dir = java.io.File(folder)
        val n = newName.trim()
        if (n.isEmpty() || n == dir.name) return null
        if (n.contains('/') || n == "." || n == "..") return "Der Name darf kein „/“ enthalten"
        val to = java.io.File(dir.parentFile ?: return "Ordner kann nicht umbenannt werden", n)
        if (to.exists() && !to.path.equals(dir.path, ignoreCase = true)) return "„$n“ gibt es hier schon"
        val old = dir.listFiles()?.filter { it.isFile }?.map { it.absolutePath }.orEmpty()
        if (!dir.renameTo(to)) return "Umbenennen ging nicht (Zugriff auf alle Dateien nötig?)"
        val fresh = old.map { to.absolutePath + "/" + it.substringAfterLast('/') }
        android.media.MediaScannerConnection.scanFile(ctx, (old + fresh).toTypedArray(), null, null)
        Moved.apply(ctx, listOf(dir to to))
        version++
        return null
    }

    fun setHidden(folder: String, hidden: Boolean) {
        val p = Store.prefs
        Store.prefs = p.copy(galHidden = if (hidden) p.galHidden + folder else p.galHidden - folder)
        Store.save()
    }

    // ------------------------------------------------------------------------------------------ writing

    /** What a change needs: done, or the system must ask first ([sender]); after a yes, call [after]. */
    sealed class Result {
        data class Done(val ok: Int, val failed: Int = 0) : Result()
        class Ask(val sender: IntentSender, val after: () -> Result) : Result()
    }

    private fun changed(ctx: Context, paths: List<String>) {
        version++
        if (paths.isNotEmpty()) runCatching { MediaScannerConnection.scanFile(ctx, paths.toTypedArray(), null, null) }
    }

    /**
     * True when the app may change other apps' photos directly (all-files access). Otherwise Android's request is used,
     * which asks once per batch, or not at all with „Medien verwalten“.
     */
    @Suppress("UNUSED_PARAMETER")
    fun mayWrite(ctx: Context) = FileOps.hasAccess()

    /** Runs [block] on every item directly; returns the count, or null when Android refused (then ask). */
    private fun direct(ctx: Context, items: List<Media>, block: (Media) -> Boolean): Result.Done? {
        if (!mayWrite(ctx)) return null
        var ok = 0
        try { items.forEach { if (block(it)) ok++ } } catch (e: SecurityException) { return if (ok == 0) null else Result.Done(ok, items.size - ok) }
        version++
        return Result.Done(ok, items.size - ok)
    }

    private fun setTrashed(ctx: Context, m: Media, on: Boolean): Boolean =
        ctx.contentResolver.update(m.uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_TRASHED, if (on) 1 else 0) }, null, null) > 0

    /**
     * Into the app's one Papierkorb (picked 10A), the same as Dateien, Dokumente and Audio: the Galerie's bin shows
     * the photos and videos in it. Only without all-files access (Android 11+) Android's own Papierkorb is used.
     */
    fun trash(ctx: Context, items: List<Media>): Result {
        if (items.isEmpty()) return Result.Done(0)
        if (FileOps.hasAccess()) {
            var ok = 0
            items.forEach { m -> if (m.path.isNotEmpty() && runCatching { FileOps.moveToTrash(ctx, File(m.path)) }.getOrDefault(false)) ok++ }
            changed(ctx, items.map { it.path })
            return Result.Done(ok, items.size - ok)
        }
        if (Build.VERSION.SDK_INT >= 30) {
            direct(ctx, items) { setTrashed(ctx, it, true) }?.let { return it }
            val pi = MediaStore.createTrashRequest(ctx.contentResolver, items.map { it.uri }, true)
            return Result.Ask(pi.intentSender) { version++; Result.Done(items.size) }
        }
        return Result.Done(0, items.size)
    }

    /** Items still in Android's own Papierkorb (from before, or deleted without all-files access) come back with this. */
    fun restore(ctx: Context, items: List<Media>): Result {
        if (items.isEmpty() || Build.VERSION.SDK_INT < 30) return Result.Done(0)
        direct(ctx, items) { setTrashed(ctx, it, false) }?.let { return it }
        val pi = MediaStore.createTrashRequest(ctx.contentResolver, items.map { it.uri }, false)
        return Result.Ask(pi.intentSender) { version++; Result.Done(items.size) }
    }

    fun deleteForever(ctx: Context, items: List<Media>): Result {
        if (items.isEmpty()) return Result.Done(0)
        if (Build.VERSION.SDK_INT >= 30) {
            direct(ctx, items) { ctx.contentResolver.delete(it.uri, null, null) > 0 }?.let { return it }
            val pi = MediaStore.createDeleteRequest(ctx.contentResolver, items.map { it.uri })
            return Result.Ask(pi.intentSender) { version++; Result.Done(items.size) }
        }
        var ok = 0
        items.forEach { m -> if (File(m.path).delete()) ok++ }
        changed(ctx, items.map { it.path })
        return Result.Done(ok, items.size - ok)
    }

    /** Folder for a new album: Pictures/<name>/ (relative path as MediaStore writes it). */
    fun newAlbumPath(name: String): String = Environment.DIRECTORY_PICTURES + "/" + SafeName.of(name.trim(), "Album") + "/"

    private fun pathOf(ctx: Context, uri: android.net.Uri): String? = runCatching {
        @Suppress("DEPRECATION")
        ctx.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()

    /** Moves into [relPath] (e.g. "Pictures/Urlaub/"). With file access directly, else with MediaStore's write request. */
    fun move(ctx: Context, items: List<Media>, relPath: String): Result {
        if (items.isEmpty()) return Result.Done(0)
        fun doMove(): Result.Done {
            var ok = 0
            val scan = ArrayList<String>()
            val went = ArrayList<Pair<File, File>>()
            items.forEach { m ->
                val done = if (FileOps.hasAccess() && Build.VERSION.SDK_INT < 30) {
                    val dest = free(File(volumeRoot(m.path), relPath), m.name)
                    dest.parentFile?.mkdirs()
                    File(m.path).renameTo(dest).also { if (it) { scan += m.path; scan += dest.path; went += File(m.path) to dest } }
                } else runCatching {
                    ctx.contentResolver.update(m.uri, ContentValues().apply { put(MediaStore.MediaColumns.RELATIVE_PATH, relPath) }, null, null) > 0
                }.getOrDefault(false).also { ok2 ->
                    // Android may give it another name when this one is taken: ask where it is now
                    if (ok2) went += File(m.path) to File(pathOf(ctx, m.uri) ?: File(File(volumeRoot(m.path), relPath), m.name).path)
                }
                if (done) ok++
            }
            Moved.apply(ctx, went)
            changed(ctx, scan)
            return Result.Done(ok, items.size - ok)
        }
        if (Build.VERSION.SDK_INT >= 30 && !mayWrite(ctx)) {
            val pi = MediaStore.createWriteRequest(ctx.contentResolver, items.map { it.uri })
            return Result.Ask(pi.intentSender) { doMove() }
        }
        return doMove()
    }

    /** Copies into [relPath] as new items (no question needed). */
    fun copy(ctx: Context, items: List<Media>, relPath: String): Result.Done {
        var ok = 0
        items.forEach { m ->
            val out = insert(ctx, m.name, m.mime, relPath, m.video) ?: return@forEach
            val done = runCatching {
                ctx.contentResolver.openInputStream(m.uri)!!.use { i -> ctx.contentResolver.openOutputStream(out)!!.use { o -> i.copyTo(o) } }
                publish(ctx, out); true
            }.getOrElse { ctx.contentResolver.delete(out, null, null); false }
            if (done) ok++
        }
        version++
        return Result.Done(ok, items.size - ok)
    }

    private fun volumeRoot(path: String): File {
        val ext = Environment.getExternalStorageDirectory().path
        if (path.startsWith(ext)) return File(ext)
        // /storage/XXXX-XXXX/…
        val parts = path.split('/')
        return if (parts.size > 3 && parts[1] == "storage") File("/storage/" + parts[2]) else File(ext)
    }

    private fun free(dir: File, name: String): File {
        var f = File(dir, name)
        var n = 1
        val base = name.substringBeforeLast('.'); val ext = name.substringAfterLast('.', "")
        while (f.exists()) { f = File(dir, "$base ($n)" + if (ext.isNotEmpty()) ".$ext" else ""); n++ }
        return f
    }

    /** A new pending item in MediaStore; [publish] makes it visible. */
    fun insert(ctx: Context, name: String, mime: String, relPath: String, video: Boolean): Uri? {
        val base = if (video) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val v = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relPath.ifEmpty { if (video) Environment.DIRECTORY_MOVIES + "/" else Environment.DIRECTORY_PICTURES + "/" })
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        return runCatching { ctx.contentResolver.insert(base, v) }.getOrNull()
    }

    fun publish(ctx: Context, uri: Uri) {
        ctx.contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        version++
    }

    /** Where a copy of [m] goes: the same folder on the internal storage, else Pictures/Multi-App. */
    fun copyPath(m: Media): String =
        if (m.path.startsWith(Environment.getExternalStorageDirectory().path) && m.relPath.isNotEmpty()) m.relPath
        else (if (m.video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES) + "/Multi-App/"

    /** A [Media] for a file or a picked uri (Dateien, Werkzeuge), so the video tools can work on it. */
    fun mediaOf(ctx: Context, uri: Uri, name: String, video: Boolean, path: String = ""): Media {
        var dur = 0L; var w = 0; var h = 0
        if (video) runCatching {
            val r = MediaMetadataRetriever(); r.setDataSource(ctx, uri)
            dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            r.release()
        }
        val root = Environment.getExternalStorageDirectory().path + "/"
        val rel = if (path.startsWith(root)) path.removePrefix(root).substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" } else ""
        return Media(0, uri, path, name, video, System.currentTimeMillis(), 0, w, h, dur, 0, "", rel, if (video) "video/mp4" else "image/jpeg")
    }

    fun mediaOf(ctx: Context, f: java.io.File): Media =
        mediaOf(ctx, Uri.fromFile(f), f.name, FileOps.kind(f) == Kind.VIDEO, f.absolutePath)

    /** "IMG_1234.jpg" -> "IMG_1234_bearbeitet.jpg" */
    fun editedName(name: String, tag: String = "bearbeitet", ext: String? = null): String {
        val base = name.substringBeforeLast('.')
        val e = ext ?: name.substringAfterLast('.', "jpg")
        return "${base}_$tag.$e"
    }

    /** Formats an edited picture can be written back in; others (HEIC, …) are saved as a JPEG copy instead. */
    fun keepsFormat(m: Media?) = (m?.mime ?: "") in setOf("image/jpeg", "image/jpg", "image/png", "image/webp")

    private fun formatOf(mime: String?): Bitmap.CompressFormat = when (mime) {
        "image/png" -> Bitmap.CompressFormat.PNG
        "image/webp" -> if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
        else -> Bitmap.CompressFormat.JPEG
    }

    /** Photo details kept when a picture is edited: date, place, camera. Orientation and size are set new. */
    private val EXIF_KEEP = listOf(
        androidx.exifinterface.media.ExifInterface.TAG_DATETIME, androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL,
        androidx.exifinterface.media.ExifInterface.TAG_DATETIME_DIGITIZED, androidx.exifinterface.media.ExifInterface.TAG_OFFSET_TIME,
        androidx.exifinterface.media.ExifInterface.TAG_OFFSET_TIME_ORIGINAL, androidx.exifinterface.media.ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
        androidx.exifinterface.media.ExifInterface.TAG_SUBSEC_TIME, androidx.exifinterface.media.ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
        androidx.exifinterface.media.ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
        androidx.exifinterface.media.ExifInterface.TAG_MAKE, androidx.exifinterface.media.ExifInterface.TAG_MODEL,
        androidx.exifinterface.media.ExifInterface.TAG_LENS_MAKE, androidx.exifinterface.media.ExifInterface.TAG_LENS_MODEL,
        androidx.exifinterface.media.ExifInterface.TAG_F_NUMBER, androidx.exifinterface.media.ExifInterface.TAG_EXPOSURE_TIME,
        androidx.exifinterface.media.ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, androidx.exifinterface.media.ExifInterface.TAG_FOCAL_LENGTH,
        androidx.exifinterface.media.ExifInterface.TAG_FLASH, androidx.exifinterface.media.ExifInterface.TAG_WHITE_BALANCE,
        androidx.exifinterface.media.ExifInterface.TAG_GPS_LATITUDE, androidx.exifinterface.media.ExifInterface.TAG_GPS_LATITUDE_REF,
        androidx.exifinterface.media.ExifInterface.TAG_GPS_LONGITUDE, androidx.exifinterface.media.ExifInterface.TAG_GPS_LONGITUDE_REF,
        androidx.exifinterface.media.ExifInterface.TAG_GPS_ALTITUDE, androidx.exifinterface.media.ExifInterface.TAG_GPS_ALTITUDE_REF,
        androidx.exifinterface.media.ExifInterface.TAG_GPS_TIMESTAMP, androidx.exifinterface.media.ExifInterface.TAG_GPS_DATESTAMP,
        androidx.exifinterface.media.ExifInterface.TAG_GPS_PROCESSING_METHOD, androidx.exifinterface.media.ExifInterface.TAG_IMAGE_DESCRIPTION,
        androidx.exifinterface.media.ExifInterface.TAG_ARTIST, androidx.exifinterface.media.ExifInterface.TAG_COPYRIGHT,
    )

    private fun readExif(ctx: Context, m: Media?): Map<String, String> {
        m ?: return emptyMap()
        return runCatching {
            (if (FileOps.hasAccess() && File(m.path).canRead()) File(m.path).inputStream() else ctx.contentResolver.openInputStream(m.uri)!!).use { inp ->
                val e = androidx.exifinterface.media.ExifInterface(inp)
                EXIF_KEEP.mapNotNull { t -> e.getAttribute(t)?.let { t to it } }.toMap()
            }
        }.getOrDefault(emptyMap())
    }

    /** Writes the kept photo details into the saved picture (JPEG, PNG, WebP); upright and with its new size. */
    private fun writeExif(ctx: Context, uri: Uri, file: File?, tags: Map<String, String>, w: Int, h: Int) {
        if (tags.isEmpty()) return
        runCatching {
            fun fill(e: androidx.exifinterface.media.ExifInterface) {
                tags.forEach { (k, v) -> e.setAttribute(k, v) }
                e.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL.toString())
                e.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_PIXEL_X_DIMENSION, w.toString())
                e.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_PIXEL_Y_DIMENSION, h.toString())
                e.saveAttributes()
            }
            if (file != null && file.canWrite()) fill(androidx.exifinterface.media.ExifInterface(file.path))
            else ctx.contentResolver.openFileDescriptor(uri, "rw")!!.use { fill(androidx.exifinterface.media.ExifInterface(it.fileDescriptor)) }
        }
    }

    /**
     * Saves [bmp] as a new picture next to [m] (or as a replacement when [replace] and allowed).
     * A replacement keeps the format and the photo details, and the old version goes into the Papierkorb first.
     */
    /**
     * Without all-files access the app's Papierkorb folder can't be written: the old version then goes into
     * Android's own Papierkorb (a copy the app owns, trashed at once), which the Galerie bin shows too.
     */
    private fun keepInSystemBin(ctx: Context, m: Media): Boolean {
        if (Build.VERSION.SDK_INT < 30) return false
        val out = insert(ctx, m.name, m.mime, copyPath(m), m.video) ?: return false
        val ok = runCatching {
            ctx.contentResolver.openInputStream(m.uri)!!.use { i -> ctx.contentResolver.openOutputStream(out)!!.use { i.copyTo(it) } }; true
        }.getOrDefault(false)
        if (!ok) { runCatching { ctx.contentResolver.delete(out, null, null) }; return false }
        return runCatching {
            ctx.contentResolver.update(out, ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0); put(MediaStore.MediaColumns.IS_TRASHED, 1)
            }, null, null) > 0
        }.getOrDefault(false).also { if (!it) runCatching { ctx.contentResolver.delete(out, null, null) } }
    }

    fun saveEdited(ctx: Context, m: Media?, bmp: Bitmap, replace: Boolean, name: String = "Bild.jpg", target: Uri? = null): Result {
        val fmt = formatOf(m?.mime)
        val exif = readExif(ctx, m)
        if (target != null) {
            return Result.Done(if (runCatching { ctx.contentResolver.openOutputStream(target, "wt")!!.use { bmp.compress(fmt, 95, it) } }.getOrDefault(false)) 1 else 0)
        }
        if (replace && m != null && keepsFormat(m)) {
            fun write(): Result.Done {
                val direct = FileOps.hasAccess() && Build.VERSION.SDK_INT < 30
                // the old version goes into the Papierkorb first; without that copy nothing is replaced
                val kept = runCatching {
                    (if (direct || (FileOps.hasAccess() && File(m.path).canRead())) File(m.path).inputStream() else ctx.contentResolver.openInputStream(m.uri)!!)
                        .use { FileTrash.keepCopy(ctx, it, m.path) }
                }.getOrDefault(false) || (!FileOps.hasAccess() && keepInSystemBin(ctx, m))
                if (!kept) return Result.Done(0, 1)
                val ok = runCatching {
                    if (direct) File(m.path).outputStream().use { bmp.compress(fmt, 95, it) }
                    else ctx.contentResolver.openOutputStream(m.uri, "wt")!!.use { bmp.compress(fmt, 95, it) }
                }.getOrDefault(false)
                if (ok) writeExif(ctx, m.uri, if (direct) File(m.path) else null, exif, bmp.width, bmp.height)
                // Rotation is in the pixels now
                if (ok) runCatching { ctx.contentResolver.update(m.uri, ContentValues().apply { put(MediaStore.MediaColumns.ORIENTATION, 0) }, null, null) }
                changed(ctx, listOf(m.path))
                return Result.Done(if (ok) 1 else 0, if (ok) 0 else 1)
            }
            if (Build.VERSION.SDK_INT >= 30 && !mayWrite(ctx)) {
                val pi = MediaStore.createWriteRequest(ctx.contentResolver, listOf(m.uri))
                return Result.Ask(pi.intentSender) { write() }
            }
            return write()
        }
        // a copy: same format as the original where possible (HEIC and others become JPEG)
        val keep = keepsFormat(m)
        val ext = when { !keep || m == null -> "jpg"; m.mime == "image/png" -> "png"; m.mime == "image/webp" -> "webp"; else -> "jpg" }
        val mime = when (ext) { "png" -> "image/png"; "webp" -> "image/webp"; else -> "image/jpeg" }
        val copyFmt = if (keep) fmt else Bitmap.CompressFormat.JPEG
        val out = insert(ctx, editedName(m?.name ?: name, ext = ext), mime,
            m?.let { copyPath(it) } ?: (Environment.DIRECTORY_PICTURES + "/Multi-App/"), false) ?: return Result.Done(0, 1)
        val ok = runCatching { ctx.contentResolver.openOutputStream(out)!!.use { bmp.compress(copyFmt, 95, it) }; true }
            .getOrElse { ctx.contentResolver.delete(out, null, null); false }
        if (ok && ext != "webp") writeExif(ctx, out, null, exif, bmp.width, bmp.height)
        if (ok) publish(ctx, out)
        return Result.Done(if (ok) 1 else 0, if (ok) 0 else 1)
    }

    // ------------------------------------------------------------------------------------------ date (picked feature 14C)

    /**
     * Sets when each photo was taken: EXIF DateTimeOriginal / DateTime / DateTimeDigitized (JPEG, PNG, WebP), the file's
     * time, and the media index (scanned again, which reads the new EXIF; DATE_TAKEN also set directly where allowed).
     * Without all-files access Android asks once for the whole batch (11+), like the other Galerie changes.
     */
    fun setDates(ctx: Context, all: List<Pair<Media, Long>>): Result {
        if (all.isEmpty()) return Result.Done(0)
        // HEIC, videos …: Android would read the old date from the file again, so Multi-App keeps the new one itself (second check 15)
        val (items, own) = all.partition { takesDate(it.first) }
        fun doIt(): Result.Done {
            var ok = 0
            val written = HashMap<String, Long?>()
            items.forEach { (m, t) -> if (runCatching { writeDate(ctx, m, t) }.getOrDefault(false)) { ok++; written[m.path] = null } }
            own.forEach { (m, t) -> if (m.path.isNotEmpty()) { ok++; written[m.path] = t } }
            OwnDates.set(ctx, written)
            changed(ctx, items.mapNotNull { it.first.path.takeIf { p -> p.isNotEmpty() } })
            return Result.Done(ok, all.size - ok)
        }
        if (items.isEmpty()) return doIt()
        if (Build.VERSION.SDK_INT >= 30 && !mayWrite(ctx)) {
            val pi = MediaStore.createWriteRequest(ctx.contentResolver, items.map { it.first.uri })
            return Result.Ask(pi.intentSender) { doIt() }
        }
        return doIt()
    }

    /** The date can be written into the file itself (EXIF); otherwise only Multi-App remembers it. */
    fun takesDate(m: Media): Boolean = !m.video && m.mime.lowercase() in EXIF_WRITABLE

    /** Shown again, e.g. after a restore. */
    fun touch() { version++ }

    private val EXIF_WRITABLE = setOf("image/jpeg", "image/jpg", "image/png", "image/webp")

    private fun writeDate(ctx: Context, m: Media, t: Long): Boolean {
        val f = File(m.path)
        val direct = m.path.isNotEmpty() && FileOps.hasAccess() && f.canWrite()
        var done = false
        if (takesDate(m)) {
            val text = PhotoDates.exifText(t); val off = PhotoDates.exifOffset(t)
            fun fill(e: androidx.exifinterface.media.ExifInterface) {
                e.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL, text)
                e.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME, text)
                e.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_DIGITIZED, text)
                e.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_OFFSET_TIME_ORIGINAL, off)
                e.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_OFFSET_TIME, off)
                e.saveAttributes()
            }
            done = runCatching {
                if (direct) fill(androidx.exifinterface.media.ExifInterface(f.path))
                else ctx.contentResolver.openFileDescriptor(m.uri, "rw")!!.use { fill(androidx.exifinterface.media.ExifInterface(it.fileDescriptor)) }
                true
            }.getOrDefault(false)
        }
        // the file's own time (needs file access; Android 11+ without it keeps the time of the write)
        if (direct && f.setLastModified(t)) done = true
        // the index; MediaStore may refuse DATE_TAKEN, the scan afterwards reads the new EXIF anyway
        if (m.id >= 0) runCatching {
            if (ctx.contentResolver.update(m.uri, ContentValues().apply { put(MediaStore.Images.ImageColumns.DATE_TAKEN, t) }, null, null) > 0) done = true
        }
        return done
    }

    // ------------------------------------------------------------------------------------------ share, use as, pdf, collage

    fun share(ctx: Context, items: List<Media>) {
        if (items.isEmpty()) return
        val uris = ArrayList(items.map { it.uri })
        val i = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0]).setType(items[0].mime)
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            .setType(if (items.all { !it.video }) "image/*" else if (items.all { it.video }) "video/*" else "*/*")
        i.clipData = android.content.ClipData.newRawUri("", uris[0]).apply { uris.drop(1).forEach { addItem(android.content.ClipData.Item(it)) } }
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, "Teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun useAs(ctx: Context, m: Media) = runCatching {
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_ATTACH_DATA).setDataAndType(m.uri, m.mime).putExtra("mimeType", m.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Verwenden als").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    fun editElsewhere(ctx: Context, m: Media) = runCatching {
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_EDIT).setDataAndType(m.uri, m.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION), "Bearbeiten in").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    /** One PDF page per photo (A4 width, page as tall as the photo needs), in the cache for sharing. */
    fun pdf(ctx: Context, items: List<Media>): File? = runCatching {
        val doc = PdfDocument()
        items.filter { !it.video }.forEachIndexed { i, m ->
            val b = decode(ctx, m.uri, 2000) ?: return@forEachIndexed
            val w = 595; val h = (w * b.height.toFloat() / b.width).toInt().coerceIn(1, 14400)
            val page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, i + 1).create())
            page.canvas.drawBitmap(b, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
            doc.finishPage(page)
            b.recycle()
        }
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, "Fotos-${java.time.LocalDate.now()}.pdf")
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        f
    }.getOrNull()

    /** 2 to 9 photos in a grid (2048 px wide), saved to Pictures/Collagen. Returns the new item's uri. */
    fun collage(ctx: Context, items: List<Media>): Uri? {
        val pics = items.filter { !it.video }.take(9)
        if (pics.size < 2) return null
        val n = pics.size
        val cols = when (n) { 2, 3, 4 -> 2; else -> 3 }
        val rows = (n + cols - 1) / cols
        val size = 2048; val gap = 12
        val cell = (size - gap * (cols + 1)) / cols
        val out = Bitmap.createBitmap(size, gap + rows * (cell + gap), Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        pics.forEachIndexed { i, m ->
            val b = decode(ctx, m.uri, cell * 2) ?: return@forEachIndexed
            val r = i / cols
            // A last row with fewer photos is centred
            val inRow = if (r == rows - 1) n - r * cols else cols
            val off = (cols - inRow) * (cell + gap) / 2
            val x = gap + off + (i % cols) * (cell + gap); val y = gap + r * (cell + gap)
            // centre crop to a square
            val s = minOf(b.width, b.height)
            val src = Rect((b.width - s) / 2, (b.height - s) / 2, (b.width + s) / 2, (b.height + s) / 2)
            c.drawBitmap(b, src, Rect(x, y, x + cell, y + cell), p)
            b.recycle()
        }
        val uri = insert(ctx, "Collage_${System.currentTimeMillis()}.jpg", "image/jpeg", Environment.DIRECTORY_PICTURES + "/Collagen/", false) ?: return null
        return runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { out.compress(Bitmap.CompressFormat.JPEG, 92, it) }; publish(ctx, uri); uri }
            .getOrElse { ctx.contentResolver.delete(uri, null, null); null }.also { out.recycle() }
    }

    // ------------------------------------------------------------------------------------------ video

    /** Cuts [from]..[to] (ms) into a new video next to the original, without re-encoding (starts at the key frame before [from]). */
    fun trimVideo(ctx: Context, m: Media, from: Long, to: Long): Boolean {
        val out = insert(ctx, editedName(m.name, "geschnitten", "mp4"), "video/mp4", copyPath(m), true) ?: return false
        val ok = runCatching {
            ctx.contentResolver.openFileDescriptor(out, "rw")!!.use { pfd ->
                val ex = MediaExtractor()
                ex.setDataSource(ctx, m.uri, null)
                val mux = MediaMuxer(pfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                val map = HashMap<Int, Int>()
                var bufSize = 1 shl 20
                for (t in 0 until ex.trackCount) {
                    val f = ex.getTrackFormat(t)
                    val mime = f.getString(android.media.MediaFormat.KEY_MIME) ?: continue
                    if (!mime.startsWith("video/") && !mime.startsWith("audio/")) continue
                    ex.selectTrack(t)
                    map[t] = mux.addTrack(f)
                    if (f.containsKey(android.media.MediaFormat.KEY_MAX_INPUT_SIZE)) bufSize = maxOf(bufSize, f.getInteger(android.media.MediaFormat.KEY_MAX_INPUT_SIZE))
                }
                runCatching {
                    val r = MediaMetadataRetriever(); r.setDataSource(ctx, m.uri)
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull()?.let { mux.setOrientationHint(it) }
                    r.release()
                }
                mux.start()
                val buf = ByteBuffer.allocate(bufSize)
                val info = android.media.MediaCodec.BufferInfo()
                ex.seekTo(from * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                val start = ex.sampleTime.coerceAtLeast(0)
                while (true) {
                    info.offset = 0
                    info.size = ex.readSampleData(buf, 0)
                    if (info.size < 0) break
                    val t = ex.sampleTime
                    if (t > to * 1000) break
                    info.presentationTimeUs = t - start
                    info.flags = if ((ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                    map[ex.sampleTrackIndex]?.let { mux.writeSampleData(it, buf, info) }
                    ex.advance()
                }
                mux.stop(); mux.release(); ex.release()
            }
            publish(ctx, out); true
        }.getOrElse { runCatching { ctx.contentResolver.delete(out, null, null) }; false }
        return ok
    }

    /** "1:05" or "1:02:05" */
    fun duration(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }
}
