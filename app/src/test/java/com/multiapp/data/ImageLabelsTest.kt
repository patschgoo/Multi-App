package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageLabelsTest {
    @Test fun tableHasEveryClass() {
        assertEquals(1000, ImageLabels.words.size)
        ImageLabels.words.forEachIndexed { i, w -> assertTrue("class $i has no word", w.isNotEmpty()) }
        // a few fixed points of the ImageNet order
        assertTrue("Fisch" in ImageLabels.words[0])          // tench
        assertTrue("Hund" in ImageLabels.words[207])         // golden retriever
        assertTrue("Golden Retriever" in ImageLabels.words[207])
        assertTrue("Katze" in ImageLabels.words[281])        // tabby
        assertTrue("Auto" in ImageLabels.words[817])         // sports car
        assertTrue("Pizza" in ImageLabels.words[963])
        assertTrue("Essen" in ImageLabels.words[963])
        assertTrue("Klopapier" !in ImageLabels.words[999] && "Toilettenpapier" in ImageLabels.words[999])
    }

    @Test fun animalsAreAnimals() {
        assertTrue("Hund" in ImageLabels.animals)
        assertTrue("Katze" in ImageLabels.animals)
        assertTrue("Vogel" in ImageLabels.animals)
        assertTrue("Auto" !in ImageLabels.animals)
        assertTrue("Essen" !in ImageLabels.animals)
    }

    @Test fun breedsAddUpToDog() {
        val p = FloatArray(1000)
        // unsure between three breeds, sure it is a dog
        p[207] = 0.2f; p[208] = 0.2f; p[222] = 0.15f; p[963] = 0.1f
        val l = ImageLabels.labels(p).toMap()
        assertEquals(0.55f, l.getValue("Hund"), 1e-4f)
        assertEquals(0.55f, l.getValue("Haustier"), 1e-4f)
        assertTrue("Golden Retriever" !in l)   // 0.2 alone is not sure enough
        assertTrue("Pizza" !in l)
    }

    @Test fun bestFirstAndAtMostEight() {
        val p = FloatArray(1000)
        p[963] = 0.9f
        val l = ImageLabels.labels(p)
        assertEquals(listOf("Pizza", "Essen"), l.map { it.first })
        val many = FloatArray(1000) { 1f }
        assertEquals(ImageLabels.MAX, ImageLabels.labels(many).size)
    }

    @Test fun softmaxSumsToOne() {
        val s = ImageLabels.softmax(floatArrayOf(1f, 2f, 3f, 100f))
        assertEquals(1f, s.sum(), 1e-5f)
        assertTrue(s[3] > 0.99f)
    }

    @Test fun parse() {
        assertEquals(listOf(listOf("A", "B"), emptyList()), ImageLabels.parse("x\tA, B\ny\t\n"))
    }
}
