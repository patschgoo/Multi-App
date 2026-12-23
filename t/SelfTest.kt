package io.github.patschgoo.docsplus

import android.app.Activity
import android.graphics.Bitmap
import android.os.Bundle
import io.github.patschgoo.docsplus.data.Enhance
import io.github.patschgoo.docsplus.data.Page
import io.github.patschgoo.docsplus.data.Preset
import io.github.patschgoo.docsplus.data.Pt
import io.github.patschgoo.docsplus.image.Detector
import io.github.patschgoo.docsplus.image.Pipeline
import io.github.patschgoo.docsplus.ocr.Ocr
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest

/** Measuring only: runs the app's own detector, clean-up and text recognition over test pictures and writes down every result. */
class SelfTest : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val rawConfigs = intent.getStringExtra("raw").orEmpty().split(",").toSet()
        Thread { runCatching { go(rawConfigs) }.onFailure { File(filesDir, "error.txt").writeText(it.stackTraceToString()) }; File(filesDir, "done").writeText("x") }.start()
    }

    private fun sha(b: Bitmap): String {
        val buf = ByteBuffer.allocate(b.byteCount); b.copyPixelsToBuffer(buf)
        return MessageDigest.getInstance("SHA-256").digest(buf.array()).take(12).joinToString("") { "%02x".format(it) }
    }
    private fun pts(p: List<Pt>?) = p?.joinToString(" ") { "%08x:%08x".format(it.x.toRawBits(), it.y.toRawBits()) } ?: "none"

    private fun go(raw: Set<String>) {
        val configs = linkedMapOf(
            "original" to Enhance(),
            "auto" to Enhance(preset = Preset.AUTO, magicClean = true, removeShadows = true),
            "shadows" to Enhance(removeShadows = true),
            "magic" to Enhance(magicClean = true),
            "gray" to Enhance(preset = Preset.GRAY),
            "bw" to Enhance(preset = Preset.BW),
            "bw+shadows" to Enhance(preset = Preset.BW, removeShadows = true),
            "color" to Enhance(preset = Preset.COLOR),
            "wrinkles" to Enhance(smoothWrinkles = true),
            "fingers" to Enhance(removeFingers = true),
            "bright+contrast" to Enhance(brightness = 20, contrast = 30),
            "sharp" to Enhance(sharpness = 60),
            "everything" to Enhance(Preset.COLOR, true, true, true, true, -10, 15, 40),
        )
        val out = JSONArray()
        val n = intent.getStringExtra("ocr")?.toInt() ?: 0
        if (n > 0) {   // only text recognition, the same pictures n times
            for (f in File("/data/local/tmp/in").listFiles()!!.sortedBy { it.name }) for (m in listOf("original", "auto")) {
                val b = Pipeline.decode(f); val c = Detector.detect(b); b.recycle()
                val res = Pipeline.render(f, Page("x", corners = c, enhance = configs[m]!!))
                repeat(n) {
                    val t = System.nanoTime(); val (txt, lines) = runBlocking { Ocr.recognize(res) }
                    out.put(JSONObject().put("pic", f.name + " " + m).put("input", sha(res)).put("text", txt).put("ms", (System.nanoTime() - t) / 1e6).put("boxes", lines.joinToString("|") { l -> "%.5f %.5f %.5f %.5f".format(l.l, l.t, l.r, l.b) }))
                }
                res.recycle()
            }
            File(filesDir, "result.json").writeText(out.toString(1)); return
        }
        for (f in File("/data/local/tmp/in").listFiles()!!.sortedBy { it.name }) {
            val o = JSONObject().put("name", f.name)
            val bmp = Pipeline.decode(f)
            o.put("size", "${bmp.width}x${bmp.height}").put("input", sha(bmp))
            var t = System.nanoTime()
            val c = Detector.detect(bmp)
            o.put("detectMs", (System.nanoTime() - t) / 1e6).put("corners", pts(c)).put("sane", Detector.isQuadSane(c))
            o.put("cornersF", c?.joinToString(" ") { "%.4f,%.4f".format(it.x, it.y) } ?: "none")
            c?.let { o.put("snap", pts(Detector.snap(bmp, it.map { p -> Pt(p.x + 0.03f, p.y - 0.02f) }))) }
            // The same steps the live camera view does with a frame, in all four phone directions.
            val s = 1280f / maxOf(bmp.width, bmp.height)
            val sm = Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true)
            bmp.recycle()
            val px = IntArray(sm.width * sm.height); sm.getPixels(px, 0, sm.width, 0, 0, sm.width, sm.height)
            val y = ByteArray(px.size) { val p = px[it]; (((p shr 16 and 255) * 77 + (p shr 8 and 255) * 150 + (p and 255) * 29) shr 8).toByte() }
            val live = JSONArray()
            t = System.nanoTime()
            for (r in intArrayOf(-1, Core.ROTATE_90_CLOCKWISE, Core.ROTATE_180, Core.ROTATE_90_COUNTERCLOCKWISE)) {
                val g = Mat(sm.height, sm.width, CvType.CV_8UC1); g.put(0, 0, y)
                val up = Mat()
                if (r < 0) g.copyTo(up) else Core.rotate(g, up, r)
                live.put(pts(Detector.detectGray(up))); g.release(); up.release()
            }
            o.put("liveMs", (System.nanoTime() - t) / 1e6).put("live", live)
            val r = JSONObject(); val ms = JSONObject()
            configs.entries.forEachIndexed { i, (n, e) ->
                val page = Page("x", corners = c, rotation = if (n == "original") 0 else (i % 4) * 90, enhance = e)
                t = System.nanoTime()
                val res = Pipeline.render(f, page)
                ms.put(n, (System.nanoTime() - t) / 1e6)
                r.put(n, sha(res) + " ${res.width}x${res.height}")
                if (n in raw) File(filesDir, "raw").apply { mkdirs() }.let { d -> File(d, "${f.name}.$n.png").outputStream().use { res.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                res.recycle()
            }
            o.put("render", r).put("renderMs", ms)
            val ocr = JSONObject()
            for (n in listOf("original", "auto")) {
                val res = Pipeline.render(f, Page("x", corners = c, enhance = configs[n]!!))
                t = System.nanoTime()
                val got = runCatching { runBlocking { Ocr.recognize(res) } }
                val e = JSONObject().put("ms", (System.nanoTime() - t) / 1e6)
                got.onSuccess { (txt, lines) -> e.put("text", txt).put("boxes", lines.joinToString("|") { l -> "%.5f %.5f %.5f %.5f".format(l.l, l.t, l.r, l.b) }) }.onFailure { e.put("error", it.toString()) }
                ocr.put(n, e); res.recycle()
            }
            o.put("ocr", ocr)
            out.put(o)
            File(filesDir, "result.json").writeText(out.toString(1))
        }
    }
}
