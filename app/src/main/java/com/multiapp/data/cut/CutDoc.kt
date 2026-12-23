package com.multiapp.data.cut

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.multiapp.data.ImageOps
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Bitmap helpers of the cut-out tools. */
object CutBitmaps {
    /** [m] as a see-through picture without colour, for drawing with. */
    fun of(m: Mask): Bitmap = Bitmap.createBitmap(m.w, m.h, Bitmap.Config.ALPHA_8).also { put(m, it) }

    /** Writes [m] into [b] (made by [of]); quick enough while the finger moves. */
    fun put(m: Mask, b: Bitmap) {
        if (b.rowBytes == m.w) { b.copyPixelsFromBuffer(ByteBuffer.wrap(m.a)); return }
        val r = ByteArray(b.rowBytes * m.h)
        for (y in 0 until m.h) System.arraycopy(m.a, y * m.w, r, y * b.rowBytes, m.w)
        b.copyPixelsFromBuffer(ByteBuffer.wrap(r))
    }

    fun pixels(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }

    /** The alpha of [b] as a mask, or null when it has none. */
    fun alpha(b: Bitmap): Mask? {
        if (!b.hasAlpha()) return null
        val m = Mask(b.width, b.height); val row = IntArray(b.width); var any = false
        for (y in 0 until b.height) {
            b.getPixels(row, 0, b.width, 0, y, b.width, 1)
            for (x in row.indices) { val a = row[x] ushr 24; if (a < 250) any = true; m.a[y * b.width + x] = a.toByte() }
        }
        return if (any) m else null
    }

    fun scaled(b: Bitmap, max: Int): Bitmap {
        val s = max.toFloat() / max(b.width, b.height)
        return if (max <= 0 || s >= 1f) b else Bitmap.createScaledBitmap(b, max(1, (b.width * s).roundToInt()), max(1, (b.height * s).roundToInt()), true)
    }

    fun png(b: Bitmap, f: File) { val t = File(f.path + ".tmp"); t.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; f.delete(); t.renameTo(f) }

    /**
     * [src] with [m] applied; the mask may be smaller than the picture. It takes away what is not in the mask: drawing
     * into a bitmap, Android uses an ALPHA_8 picture as a stencil, and DST_IN through a stencil changes nothing at all.
     */
    fun cut(src: Bitmap, m: Mask): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out); val a = of(Mask(m.w, m.h, ByteArray(m.a.size) { (255 - (m.a[it].toInt() and 255)).toByte() }))
        c.drawBitmap(src, 0f, 0f, null)
        c.drawBitmap(a, null, RectF(0f, 0f, src.width.toFloat(), src.height.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) })
        a.recycle()
        return out
    }

    /** Only the part that shows, with [air] (share of its long side) around it; the picture itself when nothing is empty. */
    fun trim(b: Bitmap, air: Float = .01f): Bitmap {
        val r = alpha(b)?.let { MaskOps.bounds(it) } ?: return b
        val g = (max(r[2] - r[0], r[3] - r[1]) * air).roundToInt()
        val l = max(0, r[0] - g); val t = max(0, r[1] - g); val rr = min(b.width, r[2] + g); val bb = min(b.height, r[3] + g)
        if (l == 0 && t == 0 && rr == b.width && bb == b.height) return b
        return Bitmap.createBitmap(b, l, t, rr - l, bb - t)
    }
}

/**
 * One picture being cut out: the (cropped) photo, what stays of it, the edge settings, undo and redo. It lives in a
 * folder of its own, so „Weitermachen“ (pick 17B) can go on later; [Sessions] keeps the last ten.
 */
class CutDoc private constructor(val dir: File, var name: String, val src: Bitmap, val mask: Mask) {
    val id: String get() = dir.name
    val w get() = src.width
    val h get() = src.height
    val px: IntArray by lazy { CutBitmaps.pixels(src) }
    /** the mask as the screen draws it */
    val view: Bitmap = CutBitmaps.of(mask)
    /** goes up with every change, so the screen draws again */
    var version by mutableIntStateOf(0)
    var soft by mutableIntStateOf(12)
    var grow by mutableIntStateOf(0)
    var fringe by mutableStateOf(true)
    /** something was changed since it was opened */
    var changed = false
    /** The things found so far („Behalten“): the mask of each and whether it stays (pick 6B+C). */
    class Thing(val z: ByteArray, val thumb: Bitmap, val on: Boolean)
    var things by mutableStateOf(listOf<Thing>())

    private class Step(val z: ByteArray, val things: List<Thing>)
    private val undo = ArrayDeque<Step>(); private val redo = ArrayDeque<Step>()
    var canUndo by mutableStateOf(false); private set
    var canRedo by mutableStateOf(false); private set

    /** Call before a change. */
    fun remember() {
        undo.addLast(Step(mask.pack(), things)); if (undo.size > STEPS) undo.removeFirst()
        redo.clear(); flags()
    }
    /** Takes the last [remember] back without „Wiederholen“ (a second finger came down while drawing). */
    fun forget() { val z = undo.removeLastOrNull() ?: return; set(z); flags() }
    fun undo() { val z = undo.removeLastOrNull() ?: return; redo.addLast(Step(mask.pack(), things)); set(z); changed = true; flags() }
    fun redo() { val z = redo.removeLastOrNull() ?: return; undo.addLast(Step(mask.pack(), things)); set(z); changed = true; flags() }
    private fun set(s: Step) { Mask.unpack(w, h, s.z).a.copyInto(mask.a); things = s.things; show() }
    private fun flags() { canUndo = undo.isNotEmpty(); canRedo = redo.isNotEmpty() }

    fun show() { CutBitmaps.put(mask, view); version++ }

    /** What stays with the chosen edges, at working size. */
    fun edged(): Mask = MaskOps.edges(mask, soft, grow)

    /** The cut-out at working size: exactly what is saved, only smaller. */
    fun preview(): Bitmap = render(src, edged())

    /** The cut-out with the photo's own size (or at most [max] pixels on the long side), not trimmed. */
    fun result(max: Int = 0): Bitmap {
        val big = BitmapFactory.decodeFile(photo(dir).path)?.let { CutBitmaps.scaled(it, max) } ?: src
        return render(big, edged())
    }

    private fun render(big: Bitmap, m: Mask): Bitmap {
        if (!fringe) return CutBitmaps.cut(big, m)
        // new colours for the edge are worked out at working size and laid over the big picture only there
        val fixed = px.copyOf(); MaskOps.defringe(fixed, m)
        for (i in fixed.indices) fixed[i] = if (fixed[i] == px[i]) fixed[i] and 0xFFFFFF else fixed[i] or (0xFF shl 24)
        val over = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); over.setPixels(fixed, 0, w, 0, 0, w, h)
        val base = Bitmap.createBitmap(big.width, big.height, Bitmap.Config.ARGB_8888)
        Canvas(base).apply { drawBitmap(big, 0f, 0f, null); drawBitmap(over, null, Rect(0, 0, big.width, big.height), Paint(Paint.FILTER_BITMAP_FLAG)) }
        over.recycle()
        return CutBitmaps.cut(base, m).also { base.recycle() }
    }

    /** Writes the state, for „Weitermachen“. Background thread. */
    @Synchronized
    fun save() = runCatching {
        File(dir, "mask.tmp").let { it.writeBytes(mask.pack()); File(dir, "mask.z").delete(); it.renameTo(File(dir, "mask.z")) }
        File(dir, "meta.json").writeText(JSONObject().put("name", name).put("w", w).put("h", h).put("soft", soft).put("grow", grow).put("fringe", fringe)
            .put("t", System.currentTimeMillis()).toString())
        val t = CutBitmaps.scaled(CutBitmaps.cut(src, mask), 360); CutBitmaps.png(t, File(dir, "thumb.png"))
    }

    companion object {
        private const val STEPS = 40
        /** Long side while working. */
        private const val WORK = 1800
        /** Long side of the kept photo: „Original“ saves at this size at most. */
        private const val KEEP = 4096

        private fun photo(dir: File) = File(dir, "src.png").takeIf { it.isFile } ?: File(dir, "src.jpg")

        /** A new one from the picture [f], cut to [crop] (left, top, right, bottom as shares) after [turn]. Background thread. */
        fun create(ctx: Context, f: File, name: String, crop: FloatArray? = null, turn: Int = 0): CutDoc {
            var b = ImageOps.turn(ImageOps.decode(f, KEEP), turn)
            crop?.let { c ->
                val l = (c[0] * b.width).roundToInt().coerceIn(0, b.width - 1); val t = (c[1] * b.height).roundToInt().coerceIn(0, b.height - 1)
                val r = (c[2] * b.width).roundToInt().coerceIn(l + 1, b.width); val bt = (c[3] * b.height).roundToInt().coerceIn(t + 1, b.height)
                if (r - l < b.width || bt - t < b.height) b = Bitmap.createBitmap(b, l, t, r - l, bt - t)
            }
            return of(ctx, CutBitmaps.scaled(b, KEEP), name)
        }

        /** A new one from a picture in memory (what was held in the Galerie, a cut-out of another tool). */
        fun of(ctx: Context, b: Bitmap, name: String): CutDoc {
            val dir = Sessions.fresh(ctx)
            // an already cut-out PNG keeps what it has: its empty part is empty here as well
            val alpha = CutBitmaps.alpha(b)
            File(dir, if (alpha != null) "src.png" else "src.jpg").outputStream().use {
                b.compress(if (alpha != null) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, it)
            }
            val s = CutBitmaps.scaled(b, WORK).let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) }
            val m = if (alpha == null) Mask.full(s.width, s.height) else MaskOps.resize(alpha, s.width, s.height)
            return CutDoc(dir, name, s, m)
        }

        fun open(dir: File): CutDoc? = runCatching {
            val o = JSONObject(File(dir, "meta.json").readText())
            val w = o.getInt("w"); val h = o.getInt("h")
            val b = BitmapFactory.decodeFile(photo(dir).path)
            val s = (if (b.width == w && b.height == h) b else Bitmap.createScaledBitmap(b, w, h, true)).let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) }
            CutDoc(dir, o.optString("name", "Bild"), s, Mask.unpack(w, h, File(dir, "mask.z").readBytes())).apply {
                soft = o.optInt("soft", 12); grow = o.optInt("grow", 0); fringe = o.optBoolean("fringe", true)
            }
        }.getOrNull()
    }
}

/** „Weitermachen“: the last ten pictures that were worked on (pick 17B). They stay on the phone only, not in the backup. */
object Sessions {
    const val MAX = 10
    class Entry(val dir: File, val name: String, val time: Long, val thumb: File)

    /** goes up when something is added or removed */
    var version by mutableIntStateOf(0)

    private fun root(ctx: Context) = File(ctx.filesDir, "cut").apply { mkdirs() }

    internal fun fresh(ctx: Context): File {
        val d = File(root(ctx), System.currentTimeMillis().toString(36) + "-" + (0..999).random()).apply { mkdirs() }
        list(ctx).drop(MAX - 1).forEach { it.dir.deleteRecursively() }
        // begun but never saved, from an app that was closed in the first second
        root(ctx).listFiles()?.filter { it != d && !File(it, "meta.json").isFile && it.lastModified() < System.currentTimeMillis() - 86_400_000L }?.forEach { it.deleteRecursively() }
        return d
    }

    fun list(ctx: Context): List<Entry> = root(ctx).listFiles().orEmpty().mapNotNull { d ->
        runCatching { JSONObject(File(d, "meta.json").readText()).let { Entry(d, it.optString("name", "Bild"), it.optLong("t"), File(d, "thumb.png")) } }.getOrNull()
    }.sortedByDescending { it.time }

    fun delete(e: Entry) { e.dir.deleteRecursively(); version++ }
}
