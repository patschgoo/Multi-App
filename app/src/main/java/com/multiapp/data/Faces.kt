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
    /** nose tip sideways from the eye middle, in eye distances: also clearly turned faces (quality 2B; 0.3 = about 30° of turn) */
    private const val MAX_TURN = 0.5f
    /**
     * How faces are measured. 2: left and right eye the right way round (quality 1A). In 1 they were mixed up since the
     * change to YuNet, so faces from before and after did not match. Older files are read again once, see [upgrade].
     */
    private const val VERSION = 2

    data class Face(val photo: Long, val mtime: Long, val group: Int, val removed: Boolean = false)
    data class Group(val id: Int, val name: String = "", val centroid: FloatArray, val count: Int = 0)

    private val faces = mutableListOf<Face>()
    private val groups = HashMap<Int, Group>()
    /** photos already looked at: id → MediaStore date */
    private val done = HashMap<Long, Long>()
    private var next = 1
    private var loaded = false
    /** all photos are being read again for [VERSION]: old groups get their new pictures, at the end doubles are joined */
    private var upgrading = false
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
            upgrading = o.optBoolean("up")
            if (o.optInt("v", 1) < VERSION) upgrade()
        }
    }

    /**
     * The faces were measured the old way: every photo is read again, but groups, names, merges and photos taken out stay
     * as they are. A group's picture starts empty and is made anew from the faces in its own photos ([carry]).
     */
    private fun upgrade() {
        done.clear()
        groups.keys.toList().forEach { k -> groups[k] = groups.getValue(k).copy(centroid = FloatArray(W * H), count = 0) }
        upgrading = groups.isNotEmpty()
    }

    /** Reads faces.json again, e.g. after a backup was restored (re-check 3A). */
    @Synchronized
    fun reload(ctx: Context) {
        faces.clear(); groups.clear(); done.clear(); next = 1; upgrading = false; loaded = false; gen++
        load(ctx)
        version++
    }

    @Synchronized
    private fun save(ctx: Context) {
        // switched off meanwhile: nothing about faces is written (re-check 5A)
        if (!PhotoMore.load(ctx).faces) return
        val o = JSONObject().put("v", VERSION).put("next", next)
        if (upgrading) o.put("up", true)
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
        faces.clear(); groups.clear(); done.clear(); next = 1; upgrading = false; loaded = true; gen++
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
        val todo = synchronized(this) {
            val left = photos.filter { done[it.id] != it.time }.sortedByDescending { it.time }
            if (!upgrading) left else {
                // photos with one known face first: they show the groups' new pictures without doubt
                val known = faces.groupBy { it.photo }
                left.sortedBy { m -> known[m.id].let { l -> if (l == null) 2 else if (l.size == 1 && !l[0].removed) 0 else 1 } }
            }
        }
        if (todo.isEmpty()) {
            if (upgrading) { synchronized(this) { joinDoubles(); upgrading = false }; save(ctx) }
            return
        }
        val det = runCatching {
            if (!com.multiapp.data.scan.Pipeline.ensureCv()) return
            val model = Models.file(ctx, Models.YUNET) ?: return
            CvFaceDetectorYN.create(model.absolutePath, "", CvSize(320.0, 320.0), MIN_SCORE, 0.3f, 5000)
        }.getOrNull() ?: return
        var finished = true
        try {
            for ((i, m) in todo.withIndex()) {
                if (stop() || off()) { finished = false; break }
                PhotoIndex.reading = "Gesichter, ${thousands(photos.size - todo.size + i)} von ${thousands(photos.size)}"
                val found = runCatching { read(ctx, m, det) }.getOrDefault(emptyList())
                synchronized(this) {
                    if (off()) return
                    carry(m, found)
                    done[m.id] = m.time
                }
                if (i % 40 == 39 && !off()) save(ctx)
            }
        } finally { PhotoIndex.reading = null }
        if (off()) return
        synchronized(this) {
            if (finished && upgrading) { joinDoubles(); upgrading = false }
            // photos that are gone
            val ids = photos.mapTo(HashSet()) { it.id }
            done.keys.retainAll(ids)
            faces.removeAll { it.photo !in ids }
        }
        save(ctx)
    }

    private fun thousands(n: Int) = java.text.NumberFormat.getIntegerInstance(if (Tr.en) java.util.Locale.ENGLISH else java.util.Locale.GERMAN).format(n)

    /**
     * Puts the faces just found in [m] into groups. Read again without a change to the photo, its faces go back to the
     * groups they were in, and as many as were taken out by hand stay out. A face that is not found any more keeps its place.
     * Called with the lock held.
     */
    private fun carry(m: Media, found: List<Found>) {
        val before = faces.filter { it.photo == m.id && it.mtime == m.time }
        val mine = before.filter { !it.removed && it.group in groups }.map { it.group }
        val out = faces.count { it.photo == m.id && it.removed }
        faces.removeAll { it.photo == m.id && !it.removed }
        val plan = plan(found, mine.map { groups.getValue(it) }, out)
        found.forEachIndexed { i, f -> when (val t = plan[i]) {
            OUT -> {}
            NEW -> faces += Face(m.id, m.time, assign(f.v))
            else -> { join(mine[t], f.v); faces += Face(m.id, m.time, mine[t]) }
        } }
        mine.forEachIndexed { j, g -> if (j !in plan) faces += Face(m.id, m.time, g) }
    }

    /** a face as measured, and how far it is turned (see [turn]) */
    internal class Found(val v: FloatArray, val turn: Float)
    internal const val NEW = -1
    internal const val OUT = -2

    /**
     * Which face is which: for each of [found] the place in [mine] (the groups this photo was in), [NEW], or [OUT] for
     * [out] faces that were taken out by hand. One face and one group belong together without asking; else the most similar
     * pair first, and a group without a picture yet takes the face that is left.
     */
    internal fun plan(found: List<Found>, mine: List<Group>, out: Int): IntArray {
        val r = IntArray(found.size) { NEW }
        if (found.isEmpty()) return r
        val free = mine.indices.toMutableSet()
        val left = found.indices.toMutableSet()
        fun take(i: Int, j: Int) { r[i] = j; free -= j; left -= i }
        if (found.size == 1 && mine.size == 1 && out == 0) { take(0, 0); return r }
        found.indices.flatMap { i -> mine.indices.filter { mine[it].count > 0 }.map { j -> Triple(i, j, dot(found[i].v, mine[j].centroid)) } }
            .filter { it.third > LIKELY }.sortedByDescending { it.third }.forEach { (i, j, _) -> if (i in left && j in free) take(i, j) }
        // no picture of the group yet: the only face left, or the only one seen from the front (others were not read before)
        if (out == 0 && free.size == 1 && mine[free.first()].count == 0)
            (left.singleOrNull() ?: left.singleOrNull { found[it].turn <= FRONT })?.let { take(it, free.first()) }
        repeat(out) { left.firstOrNull()?.let { i -> r[i] = OUT; left -= i } }
        return r
    }

    /** how far a face could be turned before version 2 */
    private const val FRONT = 0.3f
    /** a photo's own groups are asked first and may be less similar than [SAME] */
    private const val LIKELY = 0.5f

    /**
     * After everything was read again: groups that only existed twice because the old faces did not match become one. An
     * unnamed group goes into the named (else bigger) one that looks the same; two named ones never do.
     */
    private fun joinDoubles() {
        move(homes(groups.values.toList(), faces))
        // a group without a name that nobody was found for: its photos are in the new groups already
        val seen = faces.filter { !it.removed && (groups[it.group]?.count ?: 0) > 0 }.mapTo(HashSet()) { it.photo }
        groups.values.filter { it.count == 0 && it.name.isBlank() }.map { it.id }.forEach { id ->
            faces.removeAll { it.group == id && it.photo in seen }
            if (faces.none { it.group == id }) groups.remove(id)
        }
        move(doubles(groups.values.toList()))
        val once = faces.distinct()
        faces.clear(); faces += once
    }

    /**
     * Groups whose photos all show several faces got no new picture, as it was unclear who is who. Now it is clearer: the
     * person is the new group seen in most of their photos. With a name only when one stands out (never two people under
     * one name by chance); without a name any of the best will do. from → into.
     */
    internal fun homes(all: List<Group>, faces: List<Face>): List<Pair<Int, Int>> {
        val by = all.associateBy { it.id }
        val live = faces.filter { !it.removed }
        val inPhoto = live.filter { (by[it.group]?.count ?: 0) > 0 && by.getValue(it.group).name.isBlank() }.groupBy({ it.photo }, { it.group })
        val used = HashSet<Int>()
        return all.filter { it.count == 0 }.sortedWith(compareBy<Group> { it.name.isBlank() }.thenBy { it.id }).mapNotNull { g ->
            val n = live.filter { it.group == g.id }.map { it.photo }.distinct().flatMap { inPhoto[it].orEmpty().distinct() }.filter { it !in used }
                .groupingBy { it }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
            val best = n.firstOrNull() ?: return@mapNotNull null
            if (g.name.isNotBlank() && n.size > 1 && n[1].value == best.value) return@mapNotNull null
            used += best.key
            best.key to g.id
        }
    }

    private fun move(moves: List<Pair<Int, Int>>) {
        moves.forEach { (from, into) ->
            val a = groups[into] ?: return@forEach
            val b = groups.remove(from) ?: return@forEach
            val n = (a.count + b.count).coerceAtLeast(1)
            groups[into] = a.copy(centroid = norm(FloatArray(a.centroid.size) { i -> (a.centroid[i] * a.count + b.centroid.getOrElse(i) { 0f } * b.count) / n }), count = a.count + b.count)
            faces.replaceAll { if (it.group == from) it.copy(group = into) else it }
        }
    }

    /** from → into, see [joinDoubles] */
    internal fun doubles(all: List<Group>): List<Pair<Int, Int>> {
        val order = all.filter { it.count > 0 }.sortedWith(compareBy<Group> { it.name.isBlank() }.thenByDescending { it.count }.thenBy { it.id })
        val keep = mutableListOf<Group>()
        val out = mutableListOf<Pair<Int, Int>>()
        order.forEach { g ->
            val best = if (g.name.isBlank()) keep.maxByOrNull { dot(g.centroid, it.centroid) }?.takeIf { dot(g.centroid, it.centroid) > SAME } else null
            if (best == null) keep += g else out += g.id to best.id
        }
        return out
    }

    /** [v] joins the group [id]: its picture is the middle of all its faces. */
    private fun join(id: Int, v: FloatArray) {
        val g = groups.getValue(id)
        val n = g.count + 1
        groups[id] = g.copy(centroid = norm(FloatArray(v.size) { i -> (g.centroid.getOrElse(i) { 0f } * g.count + v[i]) / n }), count = n)
    }

    /** The group a face belongs to (a new one if none is close enough). Called with the lock held. */
    private fun assign(v: FloatArray): Int {
        var best = -1; var bestSim = SAME
        groups.values.forEach { g -> val s = dot(v, g.centroid); if (s > bestSim) { bestSim = s; best = g.id } }
        if (best < 0) { best = next++; groups[best] = Group(best, "", v, 1); return best }
        join(best, v)
        return best
    }

    private fun read(ctx: Context, m: Media, det: CvFaceDetectorYN): List<Found> {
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
                // YuNet's landmark 0 is the eye on the left of the picture, 1 the one on the right. „l“ and „r“ are meant as in
                // the picture: [feature] turns the face so that r is on the right, else it would stand on its head
                val lx = row[4]; val ly = row[5]; val rx = row[6]; val ry = row[7]
                val turn = turn(lx, ly, rx, ry, row[8], row[9])
                if (turn > MAX_TURN) return@mapNotNull null
                feature(b, lx, ly, rx, ry)?.let { Found(it, turn) }
            }
        } finally { found.release(); img?.release(); b.recycle() }
    }

    /**
     * How far a face is turned to the side: YuNet has no angle, so it is guessed from how far the nose tip sits sideways
     * from the middle between the eyes, measured along the eye line, in eye distances. Faces over [MAX_TURN] are left out.
     */
    internal fun turn(lx: Float, ly: Float, rx: Float, ry: Float, nx: Float, ny: Float): Float {
        val ex = lx - rx; val ey = ly - ry
        val d = hypot(ex, ey)
        if (d < 1f) return Float.MAX_VALUE
        val side = ((nx - (lx + rx) / 2f) * ex + (ny - (ly + ry) / 2f) * ey) / (d * d)
        return kotlin.math.abs(side)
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
