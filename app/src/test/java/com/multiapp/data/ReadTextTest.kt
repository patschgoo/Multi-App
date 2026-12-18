package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadTextTest {
    private fun parts(t: String) = ReadText.split(t).map { t.substring(it.start, it.end) }

    @Test fun splitsAtSentenceEndsAndLineBreaks() {
        assertEquals(listOf("Hallo Welt.", "Wie geht's?", "Gut!"), parts("Hallo Welt. Wie geht's? Gut!"))
        assertEquals(listOf("Eier", "Milch", "Brot"), parts("Eier\nMilch\n\n  Brot  "))
        assertEquals(listOf("Wirklich?!", "Ja…", "Gut."), parts("Wirklich?! Ja… Gut."))
        assertEquals(listOf("Er sagte: „Komm.“", "Dann ging er."), parts("Er sagte: „Komm.“ Dann ging er."))
    }

    @Test fun keepsAbbreviationsAndOrdinals() {
        assertEquals(listOf("Am 18. Dezember kommt z. B. Oma.", "Danach Nr. 5."), parts("Am 18. Dezember kommt z. B. Oma. Danach Nr. 5."))
        assertEquals(listOf("Es kostet 12.50 Euro."), parts("Es kostet 12.50 Euro."))
        assertEquals(listOf("Wir waren 3.", "Dann kam einer."), parts("Wir waren 3.\nDann kam einer."))
    }

    @Test fun positionsPointIntoTheText() {
        val t = "  Eins. Zwei.  "
        val s = ReadText.split(t)
        assertEquals(ReadText.Seg(2, 7), s[0])
        assertEquals("Zwei.", t.substring(s[1].start, s[1].end))
    }

    @Test fun dropsEmptyAndPunctuationOnlyPieces() {
        assertEquals(emptyList<String>(), parts(""))
        assertEquals(emptyList<String>(), parts(" \n - \n ... "))
        assertEquals(listOf("Text"), parts("---\nText"))
    }

    @Test fun cutsVeryLongSentencesAtASpace() {
        val t = (1..50).joinToString(" ") { "wort$it" }
        val s = ReadText.split(t, max = 40)
        s.forEach { assert(it.end - it.start <= 40) }
        assertEquals(t.split(" "), s.flatMap { t.substring(it.start, it.end).split(" ") })
    }

    @Test fun numbersForSpeaking() {
        assertEquals("1321 Komma 5", ReadText.number("1.321,5"))
        assertEquals("minus 3", ReadText.number("-3"))
        assertEquals("minus 0 Komma 2 5", ReadText.number("−0,25"))
        assertEquals("1 Komma 5 mal zehn hoch 20", ReadText.number("1,5E20"))
        assertEquals("2 mal zehn hoch minus 12", ReadText.number("2E-12"))
        assertEquals("1000000", ReadText.number("1.000.000"))
        assertEquals("Fehler", ReadText.number("Fehler"))
    }
}
