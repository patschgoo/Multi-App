package com.multiapp.data

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * What the phone reads in photos while it charges (features 17C, all offline): the place from the photo's GPS data
 * (nearest town from a built-in list, GeoNames), the text in it (ML Kit text recognition), what is in it (MobileNetV2 and
 * the YuNet face finder, run by OpenCV, and ML Kit's labels; see [ImageLabeler]) and how sharp it is (for „Unscharfe Fotos“). Kept in files/photo_index.json; it can
 * always be read again, so it is not part of the backup.
 */
object PhotoIndex {
    private const val FILE = "photo_index.json"
    /** 2: labels from MobileNetV2 (German words) instead of ML Kit (English); 3: from both (quality 3A). Older ones are read again */
    private const val LABELS_VERSION = 3

    data class Info(
        /** MediaStore date of the photo when it was read (read again when it changes) */
        val mtime: Long,
        /** line of places.txt, -1 = no GPS */
        val place: Int = -1,
        val text: String = "",
        /** German words of [ImageLabels] with their score (English ML Kit labels in files from before version 2) */
        val labels: List<Pair<String, Float>> = emptyList(),
        /** variance of the Laplacian on a 320 px picture; -1 = not measured */
        val sharp: Float = -1f,
        /** text / labels were looked for (false = read while that switch was off: read again once it is on, re-check 7A) */
        val tx: Boolean = true,
        val lb: Boolean = true,
    )

    @Volatile private var map: HashMap<Long, Info>? = null
    var version by mutableIntStateOf(0)
        private set
    /** "120 von 4 300" while reading, else null; [Faces] writes „Gesichter, 1.480 von 3.260“ */
    var reading by mutableStateOf<String?>(null)
        internal set
    private val io = Executors.newSingleThreadExecutor()

    private fun file(ctx: Context) = File(ctx.filesDir, FILE)

    @Synchronized
    fun load(ctx: Context): Map<Long, Info> {
        map?.let { return it }
        val m = HashMap<Long, Info>()
        runCatching {
            val f = file(ctx)
            if (f.exists()) {
                val o = JSONObject(f.readText())
                val old = o.optInt("_v", 1) < LABELS_VERSION
                o.keys().forEach { k ->
                    if (k.startsWith("_")) return@forEach
                    val x = o.getJSONObject(k)
                    val labels = x.optString("l").split(';').filter { it.contains(':') }.map { it.substringBefore(':') to (it.substringAfter(':').toFloatOrNull() ?: 0f) }
                    // old labels stay findable until the photo is read again (only while charging, as always)
                    m[k.toLong()] = Info(x.optLong("m"), x.optInt("p", -1), x.optString("t"), labels, x.optDouble("s", -1.0).toFloat(), x.optBoolean("x", true), x.optBoolean("b", true) && !old)
                }
            }
        }
        map = m
        return m
    }

    fun info(ctx: Context, m: Media): Info? = load(ctx)[m.id]?.takeIf { it.mtime == m.time }

    @Synchronized
    private fun save(ctx: Context, keep: Set<Long>?) {
        val m = map ?: return
        if (keep != null) m.keys.retainAll(keep)
        val o = JSONObject().put("_v", LABELS_VERSION)
        m.forEach { (k, v) ->
            o.put(k.toString(), JSONObject().put("m", v.mtime).apply {
                if (v.place >= 0) put("p", v.place)
                if (v.text.isNotEmpty()) put("t", v.text)
                if (v.labels.isNotEmpty()) put("l", v.labels.joinToString(";") { "${it.first}:${"%.2f".format(Locale.ROOT, it.second)}" })
                if (v.sharp >= 0) put("s", v.sharp.toDouble())
                if (!v.tx) put("x", false)
                if (!v.lb) put("b", false)
            })
        }
        val text = o.toString()
        val f = file(ctx)
        io.execute { runCatching { SafeFile.write(f, text.toByteArray()) } }
        version++
    }

    /** „Text“ or „Dinge“ was switched on: photos read without it are read again (re-check 7A). */
    fun markUnread(ctx: Context, text: Boolean, labels: Boolean) {
        load(ctx)
        synchronized(this) {
            val mm = map ?: return
            for (k in mm.keys.toList()) { val v = mm.getValue(k); mm[k] = v.copy(tx = v.tx && !(text && v.text.isEmpty()), lb = v.lb && !(labels && v.labels.isEmpty())) }
        }
        save(ctx, null)
    }

    fun forget(ctx: Context) {
        synchronized(this) { map = HashMap() }
        io.execute { file(ctx).delete() }
        version++
    }

    /** how many of [items] are read already */
    fun doneCount(ctx: Context, items: List<Media>): Int { val m = load(ctx); return items.count { m[it.id]?.mtime == it.time } }

    // ------------------------------------------------------------------------------------------------ places

    private class Places(val names: Array<String>, val cc: Array<String>, val lat: FloatArray, val lon: FloatArray, val grid: Map<Int, IntArray>)
    @Volatile private var places: Places? = null

    private fun places(ctx: Context): Places {
        places?.let { return it }
        synchronized(this) {
            places?.let { return it }
            val names = ArrayList<String>(35_000); val cc = ArrayList<String>(35_000)
            val lat = ArrayList<Float>(35_000); val lon = ArrayList<Float>(35_000)
            runCatching {
                ctx.assets.open("places.txt").bufferedReader().useLines { lines ->
                    lines.forEach { l ->
                        if (l.startsWith("#") || l.isBlank()) return@forEach
                        val p = l.split('|')
                        if (p.size < 4) return@forEach
                        val la = p[1].toFloatOrNull() ?: return@forEach
                        val lo = p[2].toFloatOrNull() ?: return@forEach
                        names += p[0]; lat += la; lon += lo; cc += p[3]
                    }
                }
            }
            val g = HashMap<Int, MutableList<Int>>()
            for (i in names.indices) g.getOrPut(cell(lat[i], lon[i])) { mutableListOf() }.add(i)
            return Places(names.toTypedArray(), cc.toTypedArray(), lat.toFloatArray(), lon.toFloatArray(), g.mapValues { it.value.toIntArray() }).also { places = it }
        }
    }

    private fun cell(lat: Float, lon: Float) = (Math.floor(lat.toDouble()).toInt() + 90) * 400 + (Math.floor(lon.toDouble()).toInt() + 180)

    /** The nearest town (within about 60 km) for a GPS position, as a line of places.txt, or -1. */
    fun nearest(ctx: Context, la: Double, lo: Double): Int {
        val p = places(ctx)
        var best = -1; var bestD = Double.MAX_VALUE
        val cosLat = Math.cos(Math.toRadians(la))
        for (dy in -1..1) for (dx in -1..1) {
            val c = (Math.floor(la).toInt() + dy + 90) * 400 + (Math.floor(lo).toInt() + dx + 180)
            p.grid[c]?.forEach { i ->
                val y = p.lat[i] - la; val x = (p.lon[i] - lo) * cosLat
                val d = y * y + x * x
                if (d < bestD) { bestD = d; best = i }
            }
        }
        return if (best >= 0 && Math.sqrt(bestD) * 111.0 < 60.0) best else -1
    }

    /** "Palma, Spanien" */
    fun placeName(ctx: Context, i: Int): String? {
        if (i < 0) return null
        val p = places(ctx)
        if (i >= p.names.size) return null
        val country = Locale("", p.cc[i]).getDisplayCountry(Locale.GERMAN).takeIf { it.isNotBlank() && it != p.cc[i] }
        return listOfNotNull(p.names[i], country).joinToString(", ")
    }

    fun country(ctx: Context, i: Int): String? {
        if (i < 0) return null
        val p = places(ctx)
        return p.cc.getOrNull(i)?.let { Locale("", it).getDisplayCountry(Locale.GERMAN) }
    }

    // ------------------------------------------------------------------------------------------------ reading

    /** Reads the photos not read yet, newest first, until [stop] says so. */
    fun readAll(ctx: Context, all: List<Media>, stop: () -> Boolean) {
        val photos = all.filter { !it.video && !it.mime.contains("gif") }
        val m = load(ctx)
        val doText = PhotoMore.settings.text
        val doLabels = PhotoMore.settings.things
        // also photos read while „Text“ or „Dinge“ was off, once it is on (re-check 7A)
        val todo = photos.filter { p -> m[p.id].let { it == null || it.mtime != p.time || (doText && !it.tx) || (doLabels && !it.lb) } }
            .sortedByDescending { it.time }
        if (todo.isEmpty()) {
            save(ctx, photos.mapTo(HashSet()) { it.id })
            if (PhotoMore.settings.faces && !stop()) Faces.readAll(ctx, photos, stop)
            return
        }
        val labeler = if (doLabels) runCatching { ImageLabeler.open(ctx) }.getOrNull() else null
        try {
            var done = photos.size - todo.size
            for ((i, p) in todo.withIndex()) {
                if (stop()) break
                reading = "$done von ${photos.size}"
                // only the things are missing (older labels, or „Dinge“ was off): place, text and sharpness stay
                val old = m[p.id]?.takeIf { it.mtime == p.time && (it.tx || !doText) }
                val info = (runCatching { if (old != null) old.copy(labels = labelsOf(ctx, p, labeler)) else read(ctx, p, labeler.takeIf { doLabels }, doText) }.getOrNull() ?: old ?: Info(p.time)).copy(tx = doText || old?.tx == true, lb = doLabels)
                synchronized(this) { map?.put(p.id, info) }
                done++
                if (i % 40 == 39) save(ctx, null)
            }
            save(ctx, photos.mapTo(HashSet()) { it.id })
        } finally {
            reading = null
            labeler?.close()
        }
        // „Gleiche Person“ (17 follow-up B): faces after the rest, only when switched on
        if (PhotoMore.settings.faces && !stop()) runCatching { Faces.readAll(ctx, photos, stop) }
    }

    private fun labelsOf(ctx: Context, m: Media, labeler: ImageLabeler?): List<Pair<String, Float>> {
        val b = labeler?.let { Gallery.decode(ctx, m.uri, 1280) } ?: return emptyList()
        return try { labeler.labels(b) } finally { b.recycle() }
    }

    private fun read(ctx: Context, m: Media, labeler: ImageLabeler?, doText: Boolean): Info {
        val place = runCatching {
            val uri = runCatching { android.provider.MediaStore.setRequireOriginal(m.uri) }.getOrDefault(m.uri)
            (runCatching { ctx.contentResolver.openInputStream(uri) }.getOrNull() ?: ctx.contentResolver.openInputStream(m.uri))!!.use { st ->
                val e = androidx.exifinterface.media.ExifInterface(st)
                e.latLong?.let { ll -> nearest(ctx, ll[0], ll[1]) } ?: -1
            }
        }.getOrDefault(-1)
        // own small picture (not Gallery's thumbnail cache, which the grids need)
        val small = runCatching { ctx.contentResolver.loadThumbnail(m.uri, android.util.Size(320, 320), null) }.getOrNull()
        val sharp = small?.let { try { sharpness(it) } finally { it.recycle() } } ?: -1f
        var text = ""; var labels = emptyList<Pair<String, Float>>()
        if (doText || labeler != null) {
            val b = Gallery.decode(ctx, m.uri, 1280)
            if (b != null) try {
                if (doText) text = runCatching { com.multiapp.data.scan.Ocr.read(b).text }.getOrDefault("").replace(Regex("\\s+"), " ").trim().take(400)
                if (labeler != null) labels = runCatching { labeler.labels(b) }.getOrDefault(emptyList())
            } finally { b.recycle() }
        }
        return Info(m.time, place, text, labels, sharp)
    }

    /** Variance of the Laplacian on the grey picture: low = blurry. Pure maths on a small bitmap. */
    fun sharpness(b: Bitmap): Float {
        val w = b.width; val h = b.height
        if (w < 3 || h < 3) return -1f
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        val g = FloatArray(w * h) { i -> val c = px[i]; ((c shr 16 and 255) * 0.299f + (c shr 8 and 255) * 0.587f + (c and 255) * 0.114f) }
        var sum = 0.0; var sq = 0.0; var n = 0
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val l = g[i - 1] + g[i + 1] + g[i - w] + g[i + w] - 4 * g[i]
            sum += l; sq += l * l; n++
        }
        if (n == 0) return -1f
        val mean = sum / n
        return (sq / n - mean * mean).toFloat()
    }

    /** 64-bit difference hash of a small picture: few different bits = looks alike. */
    fun dHash(b: Bitmap): Long {
        val s = Bitmap.createScaledBitmap(b, 9, 8, true)
        var h = 0L
        for (y in 0 until 8) for (x in 0 until 8) {
            val a = s.getPixel(x, y); val c = s.getPixel(x + 1, y)
            val la = (a shr 16 and 255) + (a shr 8 and 255) + (a and 255)
            val lc = (c shr 16 and 255) + (c shr 8 and 255) + (c and 255)
            h = (h shl 1) or (if (la > lc) 1L else 0L)
        }
        if (s !== b) s.recycle()
        return h
    }

    private const val WORK = "photo-index"

    /** Reads new photos while the phone charges (at most every 6 hours), if switched on. */
    fun schedule(ctx: Context) {
        runCatching {
            val wm = WorkManager.getInstance(ctx)
            val s = PhotoMore.load(ctx)
            if (!s.places && !s.text && !s.things && !s.blurry && !s.faces) { wm.cancelUniqueWork(WORK); return }
            wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<PhotoIndexWorker>(6, TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiresCharging(true).build()).build())
        }
    }
}

class PhotoIndexWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (!Gallery.hasPermission(ctx)) return Result.success()
        PhotoMore.load(ctx)
        val until = System.currentTimeMillis() + 25 * 60_000L
        runCatching {
            val all = Gallery.cache.takeIf { it.isNotEmpty() } ?: Gallery.load(ctx)
            PhotoIndex.readAll(ctx, all) { isStopped || System.currentTimeMillis() > until }
        }
        return Result.success()
    }
}
