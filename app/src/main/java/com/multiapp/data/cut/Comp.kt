package com.multiapp.data.cut

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A cut-out thing in the picture: its middle ([cx], [cy]) as shares of the picture, [scale] = its width as a share of the picture's width. */
class Layer(val bmp: Bitmap, val file: File, name: String, cx: Float = .5f, cy: Float = .5f, scale: Float = 1f, turn: Float = 0f) {
    var name by mutableStateOf(name)
    var cx by mutableFloatStateOf(cx); var cy by mutableFloatStateOf(cy)
    var scale by mutableFloatStateOf(scale); var turn by mutableFloatStateOf(turn)
    var visible by mutableStateOf(true)
    var shadow by mutableStateOf(false)
    /** the shape without colour, blurred: drawn black under the thing */
    val shade: Pair<Bitmap, IntArray> by lazy {
        val off = IntArray(2)
        val r = max(2f, max(bmp.width, bmp.height) / 45f)
        bmp.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL) }, off) to off
    }
}

/** What lies behind the cut-outs (pick 9). */
enum class Back(val label: String) { NONE("Ohne"), COLOR("Farbe"), GRAD("Verlauf"), BLUR("Unscharf"), PHOTO("Foto") }

/**
 * A new picture of one or several cut-outs on a background (pick 9C). The same [draw] makes the screen and the saved
 * file. [ratio] = width / height; the first cut-out keeps the place it had in its photo.
 */
class Comp(val dir: File, ratio: Float) {
    var ratio by mutableFloatStateOf(ratio)
    val layers = mutableStateListOf<Layer>()
    var back by mutableStateOf(Back.NONE)
    var color by mutableIntStateOf(0xFFFFFFFF.toInt())
    var grad by mutableIntStateOf(0)
    /** 0..100 */
    var blur by mutableIntStateOf(50)
    /** the photo the first cut-out came from, for „Unscharf“, and the one picked for „Foto“ */
    var own: Bitmap? = null
    var photo by mutableStateOf<Bitmap?>(null)
    private var photoSaved: Bitmap? = null
    private var blurred: Bitmap? = null; private var blurredAt = -1

    fun backPicture(): Bitmap? = when (back) {
        Back.PHOTO -> photo
        Back.BLUR -> own?.let { o -> if (blurredAt != blur || blurred == null) { blurred = blurOf(o, blur); blurredAt = blur }; blurred }
        else -> null
    }

    /** [w] × [h] is the whole picture. */
    fun draw(c: Canvas, w: Float, h: Float) {
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        when (back) {
            Back.NONE -> {}
            Back.COLOR -> c.drawRect(0f, 0f, w, h, Paint().apply { color = this@Comp.color })
            Back.GRAD -> { val g = GRADS[grad.coerceIn(GRADS.indices)]; c.drawRect(0f, 0f, w, h, Paint(Paint.DITHER_FLAG).apply { shader = LinearGradient(0f, 0f, w * .3f, h, g.first, g.second, Shader.TileMode.CLAMP) }) }
            else -> backPicture()?.let { b ->
                // fills the picture, the overhang is cut off
                val k = max(w / b.width, h / b.height)
                c.save(); c.clipRect(0f, 0f, w, h)
                c.drawBitmap(b, Matrix().apply { postScale(k, k); postTranslate((w - b.width * k) / 2, (h - b.height * k) / 2) }, p)
                c.restore()
            }
        }
        c.save(); c.clipRect(0f, 0f, w, h)
        for (l in layers) if (l.visible) {
            val m = matrix(l, w, h)
            if (l.shadow) {
                val (s, off) = l.shade
                val drop = max(l.bmp.width, l.bmp.height) / 40f
                c.drawBitmap(s, Matrix(m).apply { preTranslate(off[0].toFloat(), off[1] + drop) }, Paint(Paint.FILTER_BITMAP_FLAG).apply { color = 0x8C000000.toInt() })
            }
            c.drawBitmap(l.bmp, m, p)
        }
        c.restore()
    }

    fun matrix(l: Layer, w: Float, h: Float) = Matrix().apply {
        val k = l.scale * w / l.bmp.width
        postTranslate(-l.bmp.width / 2f, -l.bmp.height / 2f); postScale(k, k); postRotate(l.turn); postTranslate(l.cx * w, l.cy * h)
    }

    /** The topmost visible thing under a point (shares of the picture), or -1. Its empty parts don't count. */
    fun at(x: Float, y: Float): Int {
        val w = 1000f; val h = w / ratio
        for (i in layers.indices.reversed()) {
            val l = layers[i]; if (!l.visible) continue
            val inv = Matrix(); if (!matrix(l, w, h).invert(inv)) continue
            val q = floatArrayOf(x * w, y * h); inv.mapPoints(q)
            val u = q[0].toInt(); val v = q[1].toInt()
            if (u in 0 until l.bmp.width && v in 0 until l.bmp.height && l.bmp.getPixel(u, v) ushr 24 > 40) return i
        }
        return -1
    }

    /** The finished picture with [side] pixels on the long side. */
    fun render(side: Int): Bitmap {
        val w = if (ratio >= 1f) side else max(1, (side * ratio).roundToInt()); val h = if (ratio >= 1f) max(1, (side / ratio).roundToInt()) else side
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        draw(Canvas(out), w.toFloat(), h.toFloat())
        return out
    }

    /** „Original“: the size at which the biggest cut-out is not enlarged, at most 4096. */
    fun naturalSide(): Int {
        val w = layers.filter { it.visible }.maxOfOrNull { it.bmp.width / it.scale } ?: 1600f
        return max(w, w / ratio).roundToInt().coerceIn(320, 4096)
    }

    fun save() = runCatching {
        photo?.let { p -> val f = File(dir, "back.jpg"); if (photoSaved !== p) { photoSaved = p; f.outputStream().use { p.compress(Bitmap.CompressFormat.JPEG, 92, it) } } }
        File(dir, "comp.json").writeText(JSONObject().put("ratio", ratio.toDouble()).put("back", back.name).put("color", color).put("grad", grad).put("blur", blur)
            .put("layers", JSONArray(layers.map { l -> JSONObject().put("f", l.file.name).put("n", l.name).put("x", l.cx.toDouble()).put("y", l.cy.toDouble())
                .put("s", l.scale.toDouble()).put("r", l.turn.toDouble()).put("v", l.visible).put("sh", l.shadow) })).toString())
    }

    /** Puts [b] (a cut-out) into the picture, trimmed; [whole] = it covers the picture as it does in its photo. */
    fun add(b: Bitmap, name: String, whole: Boolean): Layer {
        val m = CutBitmaps.alpha(b)?.let { MaskOps.bounds(it) } ?: intArrayOf(0, 0, b.width, b.height)
        val t = if (m[2] - m[0] == b.width && m[3] - m[1] == b.height) b else Bitmap.createBitmap(b, m[0], m[1], m[2] - m[0], m[3] - m[1])
        val f = File(dir, "layer-${System.nanoTime().toString(36)}.png"); CutBitmaps.png(t, f)
        val l = if (whole) Layer(t, f, name, (m[0] + m[2]) / 2f / b.width, (m[1] + m[3]) / 2f / b.height, t.width.toFloat() / b.width)
        else { val k = min(.55f, .55f / ratio * t.width / t.height); Layer(t, f, name, .5f, .5f, k) }
        layers += l
        return l
    }

    /** Layers that are gone also lose their file. */
    fun remove(l: Layer) { layers.remove(l); l.file.delete() }

    companion object {
        /** colours of the gradients, top to bottom */
        val GRADS = listOf(0xFF7C5CFF.toInt() to 0xFFFF7AC0.toInt(), 0xFF36D1DC.toInt() to 0xFF5B86E5.toInt(), 0xFFFFB347.toInt() to 0xFFFF5F6D.toInt(),
            0xFF56AB2F.toInt() to 0xFFA8E063.toInt(), 0xFF232526.toInt() to 0xFF6B7480.toInt(), 0xFFFDFCFB.toInt() to 0xFFD9C8B4.toInt())

        /** Blurred by making it small, softening and enlarging: quick for any size. */
        fun blurOf(b: Bitmap, amount: Int): Bitmap {
            val side = (360 - 3.2f * amount.coerceIn(1, 100)).roundToInt().coerceAtLeast(36)
            var s = CutBitmaps.scaled(b, side)
            val px = CutBitmaps.pixels(s); val w = s.width; val h = s.height
            val ch = Array(3) { k -> MaskOps.blur(Mask(w, h, ByteArray(px.size) { (px[it] shr (16 - 8 * k)).toByte() }), 3f) }
            for (i in px.indices) px[i] = (0xFF shl 24) or (ch[0].a[i].toInt() and 255 shl 16) or (ch[1].a[i].toInt() and 255 shl 8) or (ch[2].a[i].toInt() and 255)
            s = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
            // enlarged in two smooth steps, so no squares show
            return Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(s, w * 3, h * 3, true), w * 9, h * 9, true)
        }

        /** Takes away what an earlier background page left in [dir]. */
        fun clear(dir: File) { dir.listFiles()?.filter { it.name == "comp.json" || it.name == "back.jpg" || it.name.startsWith("layer-") }?.forEach { it.delete() } }

        fun load(dir: File): Comp? = runCatching {
            val o = JSONObject(File(dir, "comp.json").readText())
            Comp(dir, o.getDouble("ratio").toFloat()).apply {
                back = Back.entries.firstOrNull { it.name == o.optString("back") } ?: Back.NONE
                color = o.optInt("color", color); grad = o.optInt("grad"); blur = o.optInt("blur", 50)
                photo = File(dir, "back.jpg").takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.path) }
                val a = o.getJSONArray("layers")
                for (i in 0 until a.length()) {
                    val l = a.getJSONObject(i); val f = File(dir, File(l.getString("f")).name)
                    val b = BitmapFactory.decodeFile(f.path) ?: continue
                    layers += Layer(b, f, l.optString("n"), l.getDouble("x").toFloat(), l.getDouble("y").toFloat(), l.getDouble("s").toFloat(), l.optDouble("r", 0.0).toFloat())
                        .also { it.visible = l.optBoolean("v", true); it.shadow = l.optBoolean("sh") }
                }
                if (layers.isEmpty()) error("leer")
            }
        }.getOrNull()
    }
}
