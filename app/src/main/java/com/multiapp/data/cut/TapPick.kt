package com.multiapp.data.cut

/** What „Genauer antippen“ takes from the model's three answers (part, thing, whole), and how it cleans the choice up. */
object TapPick {
    private const val N = 65536
    private const val SURE = .88f

    /** The largest answer the model is sure of, else the surest one. [v] = 3 × 256 × 256 values, above 0 = belongs to it. */
    fun best(v: FloatArray, sure: FloatArray, x: Int, y: Int): Int? {
        val at = y.coerceIn(0, 255) * 256 + x.coerceIn(0, 255)
        val area = IntArray(3) { p -> var n = 0; for (i in p * N until (p + 1) * N) if (v[i] > 0) n++; n }
        val ok = (0..2).filter { area[it] > 0 }
        if (ok.isEmpty()) return null
        return ok.filter { sure[it] >= SURE && v[it * N + at] > 0 }.maxByOrNull { area[it] } ?: ok.maxByOrNull { sure[it] }
    }

    /**
     * [g] = [w] × [h] values of one answer, tapped at [x], [y]: loose crumbs go (under a tenth of the main part), holes
     * close when they are tiny or the model was unsure there (a real opening is clearly below 0), and the faint haze
     * away from the edge goes, so only the edge itself stays soft.
     */
    fun tidy(g: FloatArray, w: Int, h: Int, x: Int, y: Int) {
        fun flat(on: (Float) -> Boolean) = MaskOps.regions(Mask(w, h, ByteArray(g.size) { if (on(g[it])) -1 else 0 }))
        val (id, parts) = flat { it > 0 }
        val main = parts.maxOfOrNull { it.area } ?: return
        val own = id[y.coerceIn(0, h - 1) * w + x.coerceIn(0, w - 1)]
        val gone = parts.filter { it.area < main / 10f && it.id != own }.map { it.id }.toHashSet()
        for (i in id.indices) if (id[i] in gone) g[i] = -FAR
        val (hid, holes) = flat { it <= 0 }
        val sum = HashMap<Int, Double>(); for (i in hid.indices) if (hid[i] != 0) sum[hid[i]] = (sum[hid[i]] ?: 0.0) + g[i]
        val shut = holes.filter { it.l > 0 && it.t > 0 && it.r < w && it.b < h && (it.area < main / 300f || sum[it.id]!! / it.area > -2.5) }.map { it.id }.toHashSet()
        for (i in hid.indices) if (hid[i] in shut) g[i] = FAR
        val on = BooleanArray(g.size) { g[it] > 0 }
        for (v in 0 until h) for (u in 0 until w) {
            val i = v * w + u
            var same = true
            for (b in maxOf(0, v - 1)..minOf(h - 1, v + 1)) for (a in maxOf(0, u - 1)..minOf(w - 1, u + 1)) if (on[b * w + a] != on[i]) same = false
            if (same) g[i] = if (on[i]) maxOf(g[i], FAR) else minOf(g[i], -FAR)
        }
    }
    private const val FAR = 4f
}
