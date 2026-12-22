package com.multiapp.data

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Cuts a long recording into spoken pieces at its pauses, so each piece of text knows when it was said (picked 11A).
 * Takes 16-bit sound of any rate and channels, gives 16 kHz mono. Pure, unit-tested; fed bit by bit, so an hour
 * of sound never lies in memory.
 */
class SpeechCut(private val rate: Int, private val channels: Int, private val startMs: Long = 0, private val out: (atMs: Long, pcm: ShortArray) -> Unit) {
    companion object {
        const val RATE = 16_000
        private const val FRAME = RATE / 50 // 20 ms
        private const val LONGEST = 28_000 / 20 // frames
        private const val LEAD = 12 // frames kept before the first word
    }

    private val buf = ShortArray(FRAME)
    private var fill = 0
    /** 20 ms pieces of the running part and how loud each is */
    private val frames = ArrayList<ShortArray>()
    private val loud = ArrayList<Float>()
    private var frameNo = 0L
    private var firstNo = 0L
    /** how loud the room is when nobody speaks */
    private var floor = 0f
    private var spoken = 0
    private var quiet = 0

    // turning any rate into 16 kHz: the average of the sound that falls into each new sample
    private var pos = 0.0
    private var sum = 0.0
    private var n = 0
    private var last = 0.0

    fun feed(samples: ShortArray, count: Int = samples.size) {
        var i = 0
        val step = RATE.toDouble() / rate
        while (i + channels <= count) {
            var v = 0.0
            for (c in 0 until channels) v += samples[i + c]
            v /= channels
            i += channels
            last = v; sum += v; n++
            pos += step
            while (pos >= 1.0) { pos -= 1.0; push(if (n > 0) sum / n else last); sum = 0.0; n = 0 }
        }
    }

    private fun push(v: Double) {
        buf[fill++] = v.toInt().coerceIn(-32768, 32767).toShort()
        if (fill == FRAME) { fill = 0; frame(buf.copyOf()) }
    }

    private fun frame(f: ShortArray) {
        var e = 0.0
        for (s in f) e += s.toDouble() * s
        val l = sqrt(e / f.size).toFloat()
        // follows a quieter room at once, a louder one slowly
        floor = if (frameNo == 0L) min(l, 400f) else if (l < floor) floor * .8f + l * .2f else min(floor * 1.0015f + .05f, 1200f)
        val speaks = l > max(140f, floor * 2.6f)
        if (frames.isEmpty()) firstNo = frameNo
        frameNo++
        frames += f; loud += l
        if (speaks) { spoken++; quiet = 0 } else quiet++
        if (spoken == 0) { if (frames.size > LEAD) { frames.removeAt(0); loud.removeAt(0); firstNo++ }; return }
        val len = frames.size
        val pause = when { len < 200 -> 55; len < 600 -> 25; else -> 13 } // the longer the piece, the shorter the pause that ends it
        if (quiet >= pause) cut(len)
        else if (len >= LONGEST) {
            // nobody took a breath: the quietest place in the last seconds
            val at = (len - 300 until len).minBy { loud[it] } + 1
            cut(at)
        }
    }

    private fun cut(at: Int) {
        // under a fifth of a second is a click, a cough or a door
        if (spoken >= 10) {
            val keep = min(at, frames.size)
            val pcm = ShortArray(keep * FRAME)
            for (i in 0 until keep) frames[i].copyInto(pcm, i * FRAME)
            out(startMs + firstNo * 20, pcm)
        }
        val rest = frames.subList(min(at, frames.size), frames.size).toList(); val restLoud = loud.subList(min(at, loud.size), loud.size).toList()
        val from = firstNo + at
        frames.clear(); loud.clear(); spoken = 0; quiet = 0
        frames += rest; loud += restLoud; firstNo = from
        val limit = max(140f, floor * 2.6f)
        spoken = loud.count { it > limit }
        quiet = loud.size - 1 - loud.indexOfLast { it > limit }
    }

    fun end() { if (frames.isNotEmpty()) cut(frames.size) }
}

/** The text of a recording: pieces with the time they start at. [upTo]: how far it is done, in ms; null = finished. */
data class RecText(val parts: List<Pair<Long, String>>, val upTo: Long? = null, val at: Long = 0) {
    val done get() = upTo == null
    val plain: String get() = parts.joinToString("\n") { it.second }
    fun withTimes(clock: (Long) -> String): String = parts.joinToString("\n") { "${clock(it.first)}  ${it.second}" }

    /** The piece being said at [ms], -1 before the first. */
    fun indexAt(ms: Long): Int = parts.indexOfLast { it.first <= ms + 150 }

    /** Where [q] was said: time and the words around it. */
    fun find(q: String): Pair<Long, String>? {
        val (ms, t) = parts.firstOrNull { it.second.contains(q, true) } ?: return null
        val i = t.indexOf(q, ignoreCase = true)
        val from = if (i > 40) t.lastIndexOf(' ', i - 20).coerceAtLeast(0) else 0
        val to = if (i + q.length + 60 >= t.length) t.length else t.lastIndexOf(' ', i + q.length + 60).takeIf { it >= i + q.length } ?: (i + q.length)
        return ms to (if (from > 0) "…" else "") + t.substring(from, to).trim() + if (to < t.length) "…" else ""
    }

    companion object {
        private val sentence = Regex("(?<=[.!?])\\s+")
        // words that make a sentence something to do
        private val todo = Regex("(?<![\\p{L}])(muss|musst|müssen|müsst|müsste|müssten|soll|sollst|sollen|sollte|sollten|brauchen wir|brauche ich|bitte|nicht vergessen|denk(?:t|en)? (?:bitte )?(?:daran|dran)|" +
            "kümmer\\p{L}*|erledig\\p{L}*|besorg\\p{L}*|anrufen|rufst|bestellen|bestellst|abholen|schick(?:e|st|en)?|to-?do|aufgabe|need(?:s)? to|has to|have to|must|should|please|don't forget|remember to)(?![\\p{L}])", RegexOption.IGNORE_CASE)

        /** Sentences that sound like something to do, with the time they were said. */
        fun tasks(parts: List<Pair<Long, String>>): List<Pair<Long, String>> = parts.flatMap { (ms, t) ->
            t.split(sentence).map { it.trim() }.filter { s -> todo.containsMatchIn(s) && s.count { it == ' ' } >= 2 && !s.endsWith("?") }.map { ms to it.trimEnd('.', '!') }
        }.distinctBy { it.second.lowercase() }
    }
}
