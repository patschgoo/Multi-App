package com.multiapp.data

/**
 * How a row of equally wide buttons fits its place (visual check 3A): first with less space inside, then a little
 * smaller text, and below each other when that isn't enough either. Pure numbers in one unit (px), unit-tested;
 * tools/ci/fitcheck.py uses the same steps for the check at every build.
 */
object RowFit {
    /** [pad] space at each side inside a button, [scale] text size (1 = normal), [stacked] one button per line. */
    data class Plan(val pad: Float, val scale: Float, val stacked: Boolean)

    /** Text never gets smaller than this in a button; below each other is easier to read. */
    const val MIN_SCALE = .88f

    /**
     * [need]: width of each button's text at full size plus its symbol; [fixed]: the part of it that doesn't shrink (symbol
     * and its gap); [pads]: spaces to try, widest first.
     */
    fun buttons(need: List<Float>, fixed: Float, width: Float, gap: Float, pads: List<Float>): Plan {
        if (need.isEmpty() || pads.isEmpty()) return Plan(pads.firstOrNull() ?: 0f, 1f, false)
        val cell = (width - gap * (need.size - 1)) / need.size
        val widest = need.max()
        pads.firstOrNull { widest + 2 * it <= cell }?.let { return Plan(it, 1f, false) }
        val room = cell - 2 * pads.last() - fixed
        val s = room / (widest - fixed).coerceAtLeast(1f)
        return if (s >= MIN_SCALE) Plan(pads.last(), s, false) else Plan(pads.first(), 1f, true)
    }

    /** The answers of a question side by side, each as wide as its text? Else they go below each other (visual check 5A). */
    fun oneLine(texts: List<Float>, width: Float, gap: Float, pad: Float) =
        texts.sumOf { (it + 2 * pad).toDouble() } + gap * (texts.size - 1) <= width
}
