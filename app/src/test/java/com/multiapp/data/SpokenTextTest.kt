package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SpokenTextTest {
    @Test fun punctuationWords() {
        assertEquals("Ausflug im Januar, 8 € pro Kind.", SpokenText.append("", "Ausflug im Januar Komma 8 € pro Kind Punkt"))
        assertEquals("Kommst du mit?", SpokenText.convert("Kommst du mit Fragezeichen"))
        assertEquals("Achtung! Heiß", SpokenText.convert("Achtung Ausrufezeichen heiß"))
        assertEquals("Liste: Brot", SpokenText.convert("Liste Doppelpunkt Brot"))
        assertEquals("erste\nZweite", SpokenText.convert("erste neue Zeile zweite"))
        assertEquals("eins\n\nZwei", SpokenText.convert("eins neuer Absatz zwei"))
        assertEquals("Es kostet 8,5 Euro", SpokenText.convert("Es kostet 8 Komma 5 Euro"))
    }

    @Test fun wordsInsideOtherWordsStay() {
        assertEquals("Doppelpunktlinie und Kommandant", SpokenText.convert("Doppelpunktlinie und Kommandant"))
        assertEquals("Treffpunkt am Bahnhof", SpokenText.convert("Treffpunkt am Bahnhof"))
    }

    @Test fun joiningPieces() {
        var t = SpokenText.append("", "einkaufen gehen Punkt")
        assertEquals("Einkaufen gehen.", t)
        t = SpokenText.append(t, "danach kochen")
        assertEquals("Einkaufen gehen. Danach kochen", t)
        t = SpokenText.append(t, "Komma dann essen")
        assertEquals("Einkaufen gehen. Danach kochen, dann essen", t)
        t = SpokenText.append(t, "neue Zeile morgen frei")
        assertEquals("Einkaufen gehen. Danach kochen, dann essen\nMorgen frei", t)
        assertEquals("abc", SpokenText.append("abc", "   "))
    }

    @Test fun chips() {
        assertEquals("Hallo. ", SpokenText.insertMark("Hallo ", "."))
        assertEquals("Hallo\n", SpokenText.insertMark("Hallo ", "\n"))
        assertEquals("Hallo. Welt", SpokenText.append(SpokenText.insertMark("Hallo", "."), "welt"))
    }
}
