package com.multiapp.data.cut

import android.content.Context
import android.graphics.Bitmap
import com.multiapp.data.Models
import org.opencv.core.Core as CvCore
import org.opencv.core.CvType
import org.opencv.core.Mat as CvMat
import org.opencv.core.Rect as CvRect
import org.opencv.core.Scalar as CvScalar
import org.opencv.core.Size as CvSize
import org.opencv.dnn.Dnn as CvDnn
import org.opencv.dnn.Net as CvNet
import org.opencv.imgproc.Imgproc as CvImgproc
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Finds the subject of a picture and fills holes, on the phone and offline (OpenCV dnn, like the Galerie search):
 * U²-Net-p („Schnell“, built in), IS-Net („Fein“, loaded once on demand, [FineModel]), MI-GAN (filling), GrabCut (frame),
 * MobileSAM („Genauer antippen“, loaded once on demand, [TapModel]).
 * Everything here takes a moment: background thread. One model at a time stays in memory; [close] lets it go.
 */
object Cutter {
    private const val FAST = "u2netp.mapk"
    private const val FILL = "migan.mapk"

    private var net: CvNet? = null
    private var netName = ""

    @Synchronized
    fun close() { net = null; netName = ""; tapNet = null; seen = null; seenOf = null }

    /** The packed model as a normal ONNX file in the cache (written again after an app update). */
    private fun unpacked(ctx: Context, name: String, open: () -> java.io.InputStream): File {
        val dir = File(ctx.cacheDir, "models").apply { mkdirs() }
        val stamp = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        val f = File(dir, "$name.onnx")
        if (f.isFile && f.length() > 0 && f.lastModified() >= stamp) return f
        val tmp = File(dir, "$name.tmp")
        try {
            open().buffered(1 shl 16).use { i -> tmp.outputStream().buffered(1 shl 16).use { o -> PackedModel.unpack(i, o) } }
            f.delete(); check(tmp.renameTo(f))
        } finally { tmp.delete() }
        return f
    }

    private fun load(ctx: Context, name: String): CvNet {
        net?.let { if (netName == name) return it }
        close()
        check(com.multiapp.data.scan.Pipeline.ensureCv()) { "OpenCV fehlt" }
        val fine = name == FineModel.name
        val f = unpacked(ctx, name) { if (fine) FineModel.file(ctx).inputStream() else ctx.assets.open("models/$name") }
        val n = try { CvDnn.readNetFromONNX(f.absolutePath) } finally { if (fine) f.delete() } // 178 MB unpacked: not kept
        check(!n.empty()) { "Modell nicht lesbar" }
        // the faster convolutions keep a second copy of all weights; without them „Fein“ needs half the memory at the same speed
        n.enableWinograd(false)
        net = n; netName = name
        return n
    }

    // ---- subject ----

    /** Auto: the subject of [b] as a mask of the same size. */
    @Synchronized
    fun subject(ctx: Context, b: Bitmap, fine: Boolean = false): Mask {
        val rgb = Models.mat(b, rgb = true) ?: error("OpenCV fehlt")
        try { return seg(ctx, rgb, fine).also { MaskOps.clean(it) } } finally { rgb.release() }
    }

    private fun seg(ctx: Context, rgb: CvMat, fine: Boolean): Mask {
        val n = load(ctx, if (fine) FineModel.name else FAST)
        val side = if (fine) 1024.0 else 320.0
        val small = CvMat(); val f = CvMat(); var blob: CvMat? = null; var out: CvMat? = null; var flat: CvMat? = null
        val big = CvMat()
        try {
            CvImgproc.resize(rgb, small, CvSize(side, side), 0.0, 0.0, CvImgproc.INTER_AREA)
            small.convertTo(f, CvType.CV_32FC3, 1.0 / 255.0)
            if (fine) CvCore.subtract(f, CvScalar(.5, .5, .5), f)
            else { CvCore.subtract(f, CvScalar(.485, .456, .406), f); CvCore.divide(f, CvScalar(.229, .224, .225), f) }
            blob = CvDnn.blobFromImage(f)
            n.setInput(blob)
            out = n.forward()
            flat = out.reshape(1, side.toInt())
            CvImgproc.resize(flat, big, CvSize(rgb.cols().toDouble(), rgb.rows().toDouble()), 0.0, 0.0, CvImgproc.INTER_CUBIC)
            val v = FloatArray(big.cols() * big.rows()); big.get(0, 0, v)
            // a faint haze goes, an almost full middle gets full
            return Mask(big.cols(), big.rows(), ByteArray(v.size) { (((v[it] - .06f) / .88f).coerceIn(0f, 1f) * 255).roundToInt().toByte() })
        } finally { small.release(); f.release(); blob?.release(); out?.release(); flat?.release(); big.release() }
    }

    /**
     * Tapping a thing (pick 6C, without a model of its own): the subject model looks at squares of growing size round
     * the finger; the square whose thing lies best inside it wins. Finds it none, similar colours round the finger count.
     */
    @Synchronized
    fun tap(ctx: Context, b: Bitmap, x: Int, y: Int): Mask? {
        CutPrefs.load(ctx)
        if (CutPrefs.exact && TapModel.ready(ctx)) runCatching { exact(ctx, b, x, y) }.getOrNull()?.let { return it }
        val rgb = Models.mat(b, rgb = true) ?: return null
        try {
            val w = rgb.cols(); val h = rgb.rows(); val long = max(w, h)
            if (x !in 0 until w || y !in 0 until h) return null
            var best = .55f; var out: Mask? = null
            for (part in floatArrayOf(.22f, .32f, .46f, .66f, 1f)) {
                val s = (long * part).toInt()
                val cw = min(s, w); val ch = min(s, h)
                if (cw < 24 || ch < 24) continue
                val x0 = (x - cw / 2).coerceIn(0, w - cw); val y0 = (y - ch / 2).coerceIn(0, h - ch)
                val cut = rgb.submat(CvRect(x0, y0, cw, ch))
                val m = try { seg(ctx, cut, false) } finally { cut.release() }
                val (id, list) = MaskOps.regions(m)
                val no = id[(y - y0).coerceIn(0, ch - 1) * cw + (x - x0).coerceIn(0, cw - 1)]
                val r = list.firstOrNull { it.id == no } ?: continue
                var sum = 0L; for (i in id.indices) if (id[i] == no) sum += m.a[i].toInt() and 255
                // cut off by the square (not by the picture): there is more of the thing outside
                var edge = 0
                if (x0 > 0) for (v in 0 until ch) if (id[v * cw] == no) edge++
                if (y0 > 0) for (u in 0 until cw) if (id[u] == no) edge++
                if (x0 + cw < w) for (v in 0 until ch) if (id[v * cw + cw - 1] == no) edge++
                if (y0 + ch < h) for (u in 0 until cw) if (id[(ch - 1) * cw + u] == no) edge++
                val area = r.area.toFloat() / (cw * ch)
                val score = sum / 255f / r.area - 2f * edge / (2 * (r.r - r.l + r.b - r.t)) - (if (area < .04f) .35f else 0f) - (if (area > .85f) .4f else 0f) + (if (part < 1f) .06f else 0f)
                if (score > best) {
                    best = score
                    val full = Mask(w, h)
                    // with the soft edge round the part, without other parts
                    val near = MaskOps.blur(Mask(cw, ch, ByteArray(id.size) { if (id[it] == no) -1 else 0 }), 6f)
                    for (v in 0 until ch) for (u in 0 until cw) if ((near.a[v * cw + u].toInt() and 255) > 8) full.a[(y0 + v) * w + x0 + u] = m.a[v * cw + u]
                    out = full
                }
            }
            return out ?: colours(rgb, x, y)
        } finally { rgb.release() }
    }

    // „Genauer antippen“: the picture is looked at once ([seen]), every tap in it is then quick
    private var tapNet: CvNet? = null
    private var seen: CvMat? = null
    private var seenOf: java.lang.ref.WeakReference<Bitmap>? = null

    private fun half(ctx: Context, first: Boolean): CvNet {
        val f = File(File(ctx.cacheDir, "models").apply { mkdirs() }, "tap.onnx")
        try {
            java.io.DataInputStream(TapModel.file(ctx).inputStream().buffered(1 shl 16)).use { i ->
                var skip = Integer.reverseBytes(i.readInt()).toLong()
                if (first) while (skip > 0) { val n = i.skip(skip); check(n > 0) { "Modell unvollständig" }; skip -= n }
                f.outputStream().buffered(1 shl 16).use { o -> PackedModel.unpack(i, o) }
            }
            return CvDnn.readNetFromONNX(f.absolutePath).also { check(!it.empty()) { "Modell nicht lesbar" }; it.enableWinograd(false) }
        } finally { f.delete() }
    }

    private fun exact(ctx: Context, b: Bitmap, x: Int, y: Int): Mask? {
        if (x !in 0 until b.width || y !in 0 until b.height) return null
        val k = 1024.0 / max(b.width, b.height)
        val sw = (b.width * k).roundToInt().coerceIn(1, 1024); val sh = (b.height * k).roundToInt().coerceIn(1, 1024)
        if (seen == null || seenOf?.get() !== b) {
            net = null; netName = "" // both at once would be a lot of memory
            seen = null
            val rgb = Models.mat(b, rgb = true) ?: return null
            val small = CvMat(); val f = CvMat(); val pic = CvMat.zeros(1024, 1024, CvType.CV_32FC3); var blob: CvMat? = null
            try {
                CvImgproc.resize(rgb, small, CvSize(sw.toDouble(), sh.toDouble()), 0.0, 0.0, if (k < 1) CvImgproc.INTER_AREA else CvImgproc.INTER_LINEAR)
                small.convertTo(f, CvType.CV_32FC3)
                CvCore.subtract(f, CvScalar(123.675, 116.28, 103.53), f); CvCore.divide(f, CvScalar(58.395, 57.12, 57.375), f)
                val at = pic.submat(CvRect(0, 0, sw, sh)); f.copyTo(at); at.release()
                blob = CvDnn.blobFromImage(pic)
                val n = half(ctx, first = true)
                n.setInput(blob)
                val out = n.forward(); seen = out.clone(); out.release()
                seenOf = java.lang.ref.WeakReference(b)
            } finally { rgb.release(); small.release(); f.release(); pic.release(); blob?.release() }
        }
        val n = tapNet ?: half(ctx, first = false).also { tapNet = it }
        val p = CvMat(1, 2, CvType.CV_32F); p.put(0, 0, floatArrayOf((x * k).toFloat(), (y * k).toFloat()))
        n.setInput(seen, "e"); n.setInput(p, "p")
        val outs = ArrayList<CvMat>(); n.forward(outs, listOf("m", "i"))
        val v = FloatArray(3 * 65536); val sure = FloatArray(4); val big = CvMat()
        try {
            outs[0].get(intArrayOf(0, 0, 0, 0), v); outs[1].get(0, 0, sure)
            val part = TapPick.best(v, sure.copyOfRange(1, 4), (x * k / 4).toInt(), (y * k / 4).toInt()) ?: return null
            // only the part of the square that holds the picture; the edge is soft over about one step of the small mask
            val gw = (sw / 4f).roundToInt().coerceAtLeast(1); val gh = (sh / 4f).roundToInt().coerceAtLeast(1)
            val g = FloatArray(gw * gh) { v[part * 65536 + it / gw * 256 + it % gw] }
            TapPick.tidy(g, gw, gh, (x * k / 4).toInt(), (y * k / 4).toInt())
            val s = CvMat(gh, gw, CvType.CV_32F); s.put(0, 0, g)
            CvImgproc.resize(s, big, CvSize(b.width.toDouble(), b.height.toDouble()), 0.0, 0.0, CvImgproc.INTER_CUBIC); s.release()
            val a = FloatArray(b.width * b.height); big.get(0, 0, a)
            val m = Mask(b.width, b.height, ByteArray(a.size) { ((a[it] / 2f + .5f).coerceIn(0f, 1f) * 255).roundToInt().toByte() })
            return m.takeIf { it.share() > .0002f }
        } finally { p.release(); big.release(); outs.forEach { it.release() } }
    }

    /** Without a hit of the model: GrabCut grows from the colours round the finger. */
    private fun colours(rgb: CvMat, x: Int, y: Int): Mask? = grab(rgb) { m, k ->
        val p = org.opencv.core.Point(x * k, y * k); val l = max(m.cols(), m.rows())
        m.setTo(CvScalar(CvImgproc.GC_BGD.toDouble()))
        CvImgproc.circle(m, p, (.27 * l).toInt(), CvScalar(CvImgproc.GC_PR_BGD.toDouble()), -1)
        CvImgproc.circle(m, p, (.14 * l).toInt(), CvScalar(CvImgproc.GC_PR_FGD.toDouble()), -1)
        CvImgproc.circle(m, p, max(2, (.03 * l).toInt()), CvScalar(CvImgproc.GC_FGD.toDouble()), -1)
        p
    }

    /** The thing inside a drawn frame (pick 6B): first the subject model on that part, else GrabCut. */
    @Synchronized
    fun frame(ctx: Context, b: Bitmap, l: Int, t: Int, r: Int, bt: Int): Mask? {
        val rgb = Models.mat(b, rgb = true) ?: return null
        try {
            val w = rgb.cols(); val h = rgb.rows()
            val l0 = l.coerceIn(0, w - 1); val t0 = t.coerceIn(0, h - 1); val r0 = r.coerceIn(l0 + 1, w); val b0 = bt.coerceIn(t0 + 1, h)
            if (r0 - l0 < 12 || b0 - t0 < 12) return null
            // a little air round the frame, the model likes to see the surroundings
            val px = ((r0 - l0) * .12f).toInt(); val py = ((b0 - t0) * .12f).toInt()
            val x0 = max(0, l0 - px); val y0 = max(0, t0 - py); val x1 = min(w, r0 + px); val y1 = min(h, b0 + py)
            val cut = rgb.submat(CvRect(x0, y0, x1 - x0, y1 - y0))
            val m = try { seg(ctx, cut, false) } finally { cut.release() }
            val full = Mask(w, h)
            for (v in t0 until b0) for (u in l0 until r0) full.a[v * w + u] = m.a[(v - y0) * m.w + u - x0]
            MaskOps.clean(full)
            val share = full.share() * w * h / ((r0 - l0).toFloat() * (b0 - t0))
            if (share in .12f..(.97f)) return full
            return grab(rgb) { g, k ->
                g.setTo(CvScalar(CvImgproc.GC_BGD.toDouble()))
                val a = org.opencv.core.Point(l0 * k, t0 * k); val z = org.opencv.core.Point(r0 * k - 1, b0 * k - 1)
                CvImgproc.rectangle(g, a, z, CvScalar(CvImgproc.GC_PR_FGD.toDouble()), -1)
                null
            }
        } finally { rgb.release() }
    }

    /** GrabCut on a small copy; [seed] marks the mask (at the scale it is given) and may name the point whose part stays. */
    private fun grab(rgb: CvMat, seed: (CvMat, Double) -> org.opencv.core.Point?): Mask? {
        val k = min(1.0, 420.0 / max(rgb.cols(), rgb.rows()))
        val s = CvMat(); val bg = CvMat(); val fg = CvMat()
        CvImgproc.resize(rgb, s, CvSize(max(8.0, rgb.cols() * k), max(8.0, rgb.rows() * k)), 0.0, 0.0, CvImgproc.INTER_AREA)
        val m = CvMat(s.rows(), s.cols(), CvType.CV_8UC1)
        try {
            val p = seed(m, k)
            CvImgproc.grabCut(s, m, CvRect(), bg, fg, 5, CvImgproc.GC_INIT_WITH_MASK)
            val v = ByteArray(m.cols() * m.rows()); m.get(0, 0, v)
            val sm = Mask(m.cols(), m.rows(), ByteArray(v.size) { if (v[it].toInt() and 1 == 1) -1 else 0 })
            if (p != null) {
                val (id, _) = MaskOps.regions(sm)
                val no = id[p.y.toInt().coerceIn(0, sm.h - 1) * sm.w + p.x.toInt().coerceIn(0, sm.w - 1)]
                if (no == 0) return null
                for (i in id.indices) if (id[i] != no) sm.a[i] = 0
            }
            MaskOps.clean(sm)
            if (MaskOps.bounds(sm) == null) return null
            return MaskOps.resize(MaskOps.blur(sm, 1.2f), rgb.cols(), rgb.rows())
        } finally { s.release(); m.release(); bg.release(); fg.release() }
    }

    // ---- erasing from photos (pick 10B) ----

    /**
     * Fills where [m] is marked: small spots with a piece from next to them ([Heal]), bigger areas with MI-GAN, which
     * sees the area with its surroundings at 512 × 512. Returns a new picture; [b] stays as it is.
     */
    @Synchronized
    fun fill(ctx: Context, b: Bitmap, m: Mask, progress: (Float) -> Unit = {}): Bitmap {
        val w = b.width; val h = b.height
        val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
        // a little wider than painted: the thing's own edge and shadow line go too
        val wide = Mask(w, h, m.a.copyOf()).also { x -> val d = MaskOps.distance(x); val g = max(w, h) / 220f + 1f; for (i in d.indices) x.a[i] = if (d[i] > -g) -1 else 0 }
        val (_, parts) = MaskOps.regions(wide)
        val big = ArrayList<MaskOps.Region>()
        for (r in parts) if (!Heal.small(wide, r) || !Heal.fill(px, wide, r)) big += r
        // things close to each other are filled together, or one would be drawn into the other
        val groups = ArrayList<IntArray>()
        for (r in big) {
            var g = intArrayOf(r.l, r.t, r.r, r.b)
            while (true) {
                val o = groups.firstOrNull { q -> val s = max(g[2] - g[0], g[3] - g[1]) / 2; q[0] < g[2] + s && q[2] > g[0] - s && q[1] < g[3] + s && q[3] > g[1] - s } ?: break
                groups -= o; g = intArrayOf(min(g[0], o[0]), min(g[1], o[1]), max(g[2], o[2]), max(g[3], o[3]))
            }
            groups += g
        }
        groups.forEachIndexed { i, g -> progress(i.toFloat() / groups.size); area(ctx, px, w, h, wide, g) }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun area(ctx: Context, px: IntArray, w: Int, h: Int, m: Mask, g: IntArray) {
        val n = load(ctx, FILL)
        // a square of at least twice the area's size, inside the picture as far as possible
        val side = max(256, (max(g[2] - g[0], g[3] - g[1]) * 2.2f).toInt())
        val cw = min(w, side); val ch = min(h, side)
        val x0 = ((g[0] + g[2]) / 2 - cw / 2).coerceIn(0, w - cw); val y0 = ((g[1] + g[3]) / 2 - ch / 2).coerceIn(0, h - ch)
        val rgb = CvMat(ch, cw, CvType.CV_8UC3); val row = ByteArray(cw * 3)
        for (y in 0 until ch) {
            for (x in 0 until cw) { val c = px[(y0 + y) * w + x0 + x]; row[3 * x] = (c shr 16).toByte(); row[3 * x + 1] = (c shr 8).toByte(); row[3 * x + 2] = c.toByte() }
            rgb.put(y, 0, row)
        }
        val small = CvMat(); var out: CvMat? = null
        val hole = Mask(cw, ch); for (y in 0 until ch) System.arraycopy(m.a, (y0 + y) * w + x0, hole.a, y * cw, cw)
        try {
            CvImgproc.resize(rgb, small, CvSize(S.toDouble(), S.toDouble()), 0.0, 0.0, if (cw > S) CvImgproc.INTER_AREA else CvImgproc.INTER_CUBIC)
            val pic = ByteArray(S * S * 3); small.get(0, 0, pic)
            val hs = MaskOps.resize(hole, S, S)
            val x = FloatArray(4 * S * S)
            for (i in 0 until S * S) {
                val keep = if ((hs.a[i].toInt() and 255) > 0) 0f else 1f
                x[i] = keep - .5f
                for (c in 0..2) x[(c + 1) * S * S + i] = ((pic[3 * i + c].toInt() and 255) / 127.5f - 1f) * keep
            }
            val blob = CvMat(intArrayOf(1, 4, S, S), CvType.CV_32F)
            blob.put(intArrayOf(0, 0, 0, 0), x)
            n.setInput(blob)
            out = n.forward(); blob.release()
            val f = FloatArray(3 * S * S); out.get(intArrayOf(0, 0, 0, 0), f)
            val res = ByteArray(S * S * 3)
            for (i in 0 until S * S) for (c in 0..2) res[3 * i + c] = ((f[c * S * S + i] + 1f) * 127.5f).roundToInt().coerceIn(0, 255).toByte()
            small.put(0, 0, res)
            CvImgproc.resize(small, rgb, CvSize(cw.toDouble(), ch.toDouble()), 0.0, 0.0, if (cw > S) CvImgproc.INTER_CUBIC else CvImgproc.INTER_AREA)
        } finally { small.release(); out?.release() }
        // soft seam: just outside the marked area both pictures mix
        val soft = MaskOps.blur(hole, max(2f, side / 120f))
        for (y in 0 until ch) {
            rgb.get(y, 0, row)
            for (xx in 0 until cw) {
                val i = (y0 + y) * w + x0 + xx
                val k = max(hole.a[y * cw + xx].toInt() and 255, min(255, (soft.a[y * cw + xx].toInt() and 255) * 2))
                if (k == 0) continue
                val c = px[i]
                fun mix(s: Int, v: Byte) = (((c shr s and 255) * (255 - k) + (v.toInt() and 255) * k) / 255) shl s
                px[i] = (0xFF shl 24) or mix(16, row[3 * xx]) or mix(8, row[3 * xx + 1]) or mix(0, row[3 * xx + 2])
            }
        }
        rgb.release()
    }
    private const val S = 512
}
