package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SpeechCutTest {
    /** seconds of tone (true) or near silence, as [rate] Hz sound */
    private fun sound(rate: Int, ch: Int, vararg p: Pair<Boolean, Double>): ShortArray {
        val out = ArrayList<Short>(); var t = 0
        for ((on, s) in p) repeat((s * rate).toInt()) {
            val v = (if (on) 6000 * sin(2 * PI * 300 * t / rate) else 30 * sin(2 * PI * 50 * t / rate)).toInt().toShort(); t++
            repeat(ch) { out += v }
        }
        return out.toShortArray()
    }
    private fun run(rate: Int, ch: Int, vararg p: Pair<Boolean, Double>, start: Long = 0): List<Pair<Long, Double>> {
        val got = ArrayList<Pair<Long, Double>>()
        val c = SpeechCut(rate, ch, start) { at, pcm -> got += at to pcm.size / 16000.0 }
        sound(rate, ch, *p).toList().chunked(5000 * ch).forEach { c.feed(it.toShortArray()) }
        c.end()
        return got
    }
    private fun near(a: Double, b: Double, d: Double = .35) = assertTrue("$a ~ $b", kotlin.math.abs(a - b) <= d)

    @Test fun cutsAtPauses() {
        val r = run(44100, 1, false to 1.0, true to 5.0, false to 2.0, true to 3.0, false to 1.0)
        assertEquals(2, r.size)
        near(r[0].first / 1000.0, .8); near(r[1].first / 1000.0, 7.8)
        near(r[0].second, 5.8, .6)
    }
    @Test fun stereoAndRate() { val r = run(48000, 2, false to .5, true to 4.0, false to 2.0); assertEquals(1, r.size); near(r[0].second, 5.0, .7) }
    @Test fun silenceGivesNothing() = assertEquals(0, run(16000, 1, false to 30.0).size)
    @Test fun clicksAreIgnored() = assertEquals(0, run(16000, 1, false to 1.0, true to .1, false to 3.0).size)
    @Test fun neverTooLong() {
        val r = run(16000, 1, true to 70.0)
        assertTrue(r.size >= 3); assertTrue(r.all { it.second <= 28.1 }); near(r.sumOf { it.second }, 70.0, .5)
    }
    @Test fun goesOnFromALaterPlace() = near(run(16000, 1, false to 1.0, true to 3.0, false to 2.0, start = 60_000)[0].first / 1000.0, 60.8)

    private val t = RecText(listOf(0L to "Also das Bad kommt zuerst dran.", 14_000L to "Fliesen sind bestellt, Lieferung am zwölften. Der Elektriker muss vorher noch rein.", 31_000L to "Müssen wir das?"))
    @Test fun finds() {
        assertEquals(14_000L to "Fliesen sind bestellt, Lieferung am zwölften. Der Elektriker muss…", t.find("fliesen"))
        assertEquals(null, t.find("Dach"))
        assertEquals(1, t.indexAt(20_000)); assertEquals(0, t.indexAt(0))
    }
    @Test fun findsTasks() = assertEquals(listOf(14_000L to "Der Elektriker muss vorher noch rein"), RecText.tasks(t.parts))
}
