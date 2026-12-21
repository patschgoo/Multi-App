package com.multiapp.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt
import org.opencv.core.Mat as CvMat
import org.opencv.core.Size as CvSize
import org.opencv.objdetect.FaceDetectorYN as CvFaceDetectorYN

/**
 * „Gleiche Person“ (follow-up to features 17, pick B): faces found on the phone (OpenCV's YuNet face detector, small
 * model in the APK, offline; pick 6B) are put into groups of the same person, and the person names a group once (Lea, Tom). Off until switched on
 * in Galerie-Einstellungen.
 *
 * There is no face-recognition model on the phone, so a face is compared by a small, aligned grey picture of it
 * (eyes level, same eye distance), normalised for light. That is rough: groups can be wrong, which is why a group can be
 * merged with another and photos can be taken out of it. Kept in files/faces.json (part of the backup).
 */
object Faces {
    const val FILE = "faces.json"
    /** size of the aligned face picture */
    private const val W = 24
    private const val H = 28
    /** cosine similarity from which a face joins a group */
    private const val SAME = 0.80f
    /** YuNet's score from which a face counts */
    private const val MIN_SCORE = 0.85f
    /** nose tip sideways from the eye middle, in eye distances; about 30° of turn */
    private const val MAX_TURN = 0.3f

    data class Face(val photo: Long, val mtime: Long, val group: Int, val removed: Boolean = false)
    data class Group(val id: Int, val name: String = "", val centroid: FloatArray, val count: Int = 0)

    private val faces = mutableListOf<Face>()
    private val groups = HashMap<Int, Group>()
    /** photos already looked at: id → MediaStore date */
    private val done = HashMap<Long, Long>()
    private var next = 1
    private var loaded = false
    /** bumped by [forget] and [reload]: a reading that started before writes nothing afterwards (re-check 5A) */
    @Volatile private var gen = 0
    var version by mutableIntStateOf(0)
        private set
    private val io = Executors.newSingleThreadExecutor()

    private fun file(ctx: Context) = File(ctx.filesDir, FILE)

    @Synchronized
    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        runCatching {
            val f = file(ctx)
            if (!f.exists()) return@runCatching
            val o = JSONObject(f.readText())
            next = o.optInt("next", 1)
            o.optJSONObject("done")?.let { d -> d.keys().forEach { k -> done[k.toLong()] = d.optLong(k) } }
            o.optJSONArray("faces")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { x ->
                faces += Face(x.optLong("p"), x.optLong("m"), x.optInt("g", -1), x.optBoolean("x"))
            } }
            o.optJSONObject("groups")?.let { g -> g.keys().forEach { k ->
                val x = g.getJSONObject(k)
                groups[k.toInt()] = Group(k.toInt(), x.optString("n"), decode(x.optString("c")), x.optInt("k"))
            } }
        }
    }

    /** Reads faces.json again, e.g. after a backup was restored (re-check 3A). */
    @Synchronized
    fun reload(ctx: Context) {
        faces.clear(); groups.clear(); done.clear(); next = 1; loaded = false; gen++
        load(ctx)
        version++
    }

    @Synchronized
    private fun save(ctx: Context) {
        // switched off meanwhile: nothing about faces is written (re-check 5A)
        if (!PhotoMore.load(ctx).faces) return
        val o = JSONObject().put("next", next)
        o.put("done", JSONObject().apply { done.forEach { (k, v) -> put(k.toString(), v) } })
        o.put("faces", JSONArray().apply { faces.forEach { f ->
            put(JSONObject().put("p", f.photo).put("m", f.mtime).put("g", f.group).apply { if (f.removed) put("x", true) })
        } })
        o.put("groups", JSONObject().apply { groups.values.forEach { g ->
            put(g.id.toString(), JSONObject().put("n", g.name).put("c", encode(g.centroid)).put("k", g.count))
        } })
        val text = o.toString()
        val f = file(ctx)
        io.execute { runCatching { SafeFile.write(f, text.toByteArray()) } }
        version++
    }

    /** Forget everything (switch off + „Gesichter vergessen“). Names go too. */
    @Synchronized
    fun forget(ctx: Context) {
        faces.clear(); groups.clear(); done.clear(); next = 1; loaded = true; gen++
        io.execute { file(ctx).delete() }
        version++
    }

    // ------------------------------------------------------------------------------------------------ what the UI asks

    /** A person: a group with its photos, biggest first. Unnamed groups with only one photo are left out. */
    data class Person(val id: Int, val name: String, val photos: List<Media>)

    fun people(ctx: Context, all: List<Media>): List<Person> {
        load(ctx)
        val byId = all.associateBy { it.id }
        val snap = synchronized(this) { faces.toList() to groups.values.toList() }
        val members = snap.first.filter { it.group >= 0 && !it.removed }.groupBy { it.group }
        return snap.second.mapNotNull { g ->
            val ph = members[g.id].orEmpty().mapNotNull { byId[it.photo]?.takeIf { m -> m.time == it.mtime } }.distinctBy { it.id }.sortedByDescending { it.time }
            if (ph.isEmpty() || (g.name.isBlank() && ph.size < 2)) null else Person(g.id, g.name, ph)
        }.sortedWith(compareBy<Person> { it.name.isBlank() }.thenByDescending { it.photos.size })
    }

    /** photo ids with at least one face (for the „Personen“ chip) */
    fun withFaces(ctx: Context): Set<Long> { load(ctx); return synchronized(this) { faces.mapTo(HashSet()) { it.photo } } }

    @Synchronized
    fun rename(ctx: Context, id: Int, name: String) {
        val g = groups[id] ?: return
        groups[id] = g.copy(name = name.trim())
        save(ctx)
    }

    /** [from] goes into [into]; the name of [into] stays, else the one of [from]. Returns how to undo it (re-check 14A). */
    @Synchronized
    fun merge(ctx: Context, into: Int, from: Int): (() -> Unit)? {
        if (into == from) return null
        val a = groups[into] ?: return null
        val b = groups[from] ?: return null
        val moved = faces.filter { it.group == from }.map { it.photo to it.mtime }.toSet()
        val n = (a.count + b.count).coerceAtLeast(1)
        val c = FloatArray(a.centroid.size) { i -> (a.centroid[i] * a.count + b.centroid.getOrElse(i) { 0f } * b.count) / n }
        groups[into] = a.copy(name = a.name.ifBlank { b.name }, centroid = norm(c), count = a.count + b.count)
        groups.remove(from)
        faces.replaceAll { if (it.group == from) it.copy(group = into) else it }
        save(ctx)
        return { unmerge(ctx, a, b, moved) }
    }

    /** Puts two merged groups back as they were. */
    @Synchronized
    private fun unmerge(ctx: Context, a: Group, b: Group, moved: Set<Pair<Long, Long>>) {
        groups[a.id] = a
        groups[b.id] = b
        faces.replaceAll { if (it.group == a.id && (it.photo to it.mtime) in moved) it.copy(group = b.id) else it }
        save(ctx)
    }

    /** Takes [photo] out of the group [id]; it is never put back by itself. */
    @Synchronized
    fun remove(ctx: Context, id: Int, photo: Long) {
        faces.replaceAll { if (it.group == id && it.photo == photo) it.copy(group = -1, removed = true) else it }
        groups[id]?.let { g -> groups[id] = g.copy(count = (g.count - 1).coerceAtLeast(0)) }
        save(ctx)
    }

    /** Puts a removed photo back (for „Rückgängig“). */
    @Synchronized
    fun restore(ctx: Context, id: Int, photo: Long) {
        faces.replaceAll { if (it.photo == photo && it.removed && it.group == -1) it.copy(group = id, removed = false) else it }
        groups[id]?.let { g -> groups[id] = g.copy(count = g.count + 1) }
        save(ctx)
    }

    // ------------------------------------------------------------------------------------------------ reading (while charging)

    /** Looks for faces in the photos not looked at yet, newest first, until [stop] says so. */
    fun readAll(ctx: Context, photos: List<Media>, stop: () -> Boolean) {
        load(ctx)
        val myGen = gen
        // stops as soon as „Gleiche Person“ is switched off or the data was forgotten/reloaded (re-check 5A)
        val off = { gen != myGen || !PhotoMore.settings.faces }
        val todo = synchronized(this) { photos.filter { done[it.id] != it.time } }.sortedByDescending { it.time }
        if (todo.isEmpty()) return
        val det = runCatching {
            if (!com.multiapp.data.scan.Pipeline.ensureCv()) return
            val model = Models.file(ctx, Models.YUNET) ?: return
            CvFaceDetectorYN.create(model.absolutePath, "", CvSize(320.0, 320.0), MIN_SCORE, 0.3f, 5000)
        }.getOrNull() ?: return
        for ((i, m) in todo.withIndex()) {
            if (stop() || off()) break
            val found = runCatching { read(ctx, m, det) }.getOrDefault(emptyList())
            synchronized(this) {
                if (off()) return
                faces.removeAll { it.photo == m.id && !it.removed }
                found.forEach { v -> faces += Face(m.id, m.time, assign(v)) }
                done[m.id] = m.time
            }
            if (i % 40 == 39 && !off()) save(ctx)
        }
        if (off()) return
        synchronized(this) {
            // photos that are gone
            val ids = photos.mapTo(HashSet()) { it.id }
            done.keys.retainAll(ids)
            faces.removeAll { it.photo !in ids }
        }
        save(ctx)
    }

    /** The group a face belongs to (a new one if none is close enough). Called with the lock held. */
    private fun assign(v: FloatArray): Int {
        var best = -1; var bestSim = SAME
        groups.values.forEach { g -> val s = dot(v, g.centroid); if (s > bestSim) { bestSim = s; best = g.id } }
        if (best < 0) { best = next++; groups[best] = Group(best, "", v, 1); return best }
        val g = groups.getValue(best)
        val n = g.count + 1
        groups[best] = g.copy(centroid = norm(FloatArray(v.size) { i -> (g.centroid.getOrElse(i) { 0f } * g.count + v[i]) / n }), count = n)
        return best
    }

    private fun read(ctx: Context, m: Media, det: CvFaceDetectorYN): List<FloatArray> {
        val b = Gallery.decode(ctx, m.uri, 1280) ?: return emptyList()
        val img = Models.mat(b)
        val found = CvMat()
        try {
            if (img == null) return emptyList()
            det.setInputSize(CvSize(img.cols().toDouble(), img.rows().toDouble()))
            det.detect(img, found)
            val row = FloatArray(15)
            return (0 until found.rows()).mapNotNull { r ->
                // a row: x, y, w, h, right eye, left eye, nose tip, right and left mouth corner (x, y each), score
                found.get(r, 0, row)
                // only faces big enough to compare (also ML Kit's minimum face size: a tenth of the picture)
                if (row[2] < 64f || row[2] < 0.1f * minOf(img.cols(), img.rows())) return@mapNotNull null
                // YuNet's landmark 0 is the person's right eye (left in the picture), 1 the left eye: same meaning as
                // ML Kit's RIGHT_EYE/LEFT_EYE before, so faces stay comparable with the groups made back then
                val rx = row[4]; val ry = row[5]; val lx = row[6]; val ly = row[7]
                if (!frontal(lx, ly, rx, ry, row[8], row[9])) return@mapNotNull null
                feature(b, lx, ly, rx, ry)
            }
        } finally { found.release(); img?.release(); b.recycle() }
    }

    /**
     * Only faces seen from the front (ML Kit's turn angle up to 30° before): YuNet has no angle, so it is guessed from how
     * far the nose tip sits sideways from the middle between the eyes, measured along the eye line, in eye distances.
     */
    internal fun frontal(lx: Float, ly: Float, rx: Float, ry: Float, nx: Float, ny: Float): Boolean {
        val ex = lx - rx; val ey = ly - ry
        val d = hypot(ex, ey)
        if (d < 1f) return false
        val side = ((nx - (lx + rx) / 2f) * ex + (ny - (ly + ry) / 2f) * ey) / (d * d)
        return kotlin.math.abs(side) <= MAX_TURN
    }

    /** Aligned grey face picture (eyes level, 10 px apart), light-normalised, as a unit vector. */
    private fun feature(b: Bitmap, lx: Float, ly: Float, rx: Float, ry: Float): FloatArray? {
        val d = hypot(rx - lx, ry - ly)
        if (d < 8f) return null
        val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val mx = Matrix().apply {
            postTranslate(-(lx + rx) / 2f, -(ly + ry) / 2f)
            postRotate(-Math.toDegrees(atan2((ry - ly).toDouble(), (rx - lx).toDouble())).toFloat())
            postScale(10f / d, 10f / d)
            postTranslate(W / 2f, H * 0.36f)
        }
        Canvas(out).drawBitmap(b, mx, Paint(Paint.FILTER_BITMAP_FLAG))
        val px = IntArray(W * H)
        out.getPixels(px, 0, W, 0, 0, W, H)
        out.recycle()
        val g = FloatArray(W * H) { i -> val c = px[i]; (c shr 16 and 255) * 0.299f + (c shr 8 and 255) * 0.587f + (c and 255) * 0.114f }
        val mean = g.average().toFloat()
        for (i in g.indices) g[i] -= mean
        return norm(g)
    }

    private fun norm(v: FloatArray): FloatArray {
        var s = 0.0
        for (x in v) s += x * x
        val l = sqrt(s).toFloat()
        if (l > 0f) for (i in v.indices) v[i] /= l
        return v
    }

    private fun dot(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size) return -1f
        var s = 0f
        for (i in a.indices) s += a[i] * b[i]
        return s
    }

    private fun encode(v: FloatArray): String {
        val bytes = ByteArray(v.size) { i -> (v[i] * 800f).toInt().coerceIn(-127, 127).toByte() }
        return android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
    }

    private fun decode(s: String): FloatArray = runCatching {
        val bytes = android.util.Base64.decode(s, android.util.Base64.NO_WRAP)
        norm(FloatArray(bytes.size) { i -> bytes[i] / 800f })
    }.getOrDefault(FloatArray(W * H))
}
