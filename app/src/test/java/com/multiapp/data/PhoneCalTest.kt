package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** „Handy-Kalender mitsichern“: the copy of the phone calendars keeps everything on its way through a Sicherung. */
class PhoneCalTest {
    private val series = IcsEvent("Sport; „Halle“", "Köln", "Zeile 1\nZeile 2", 1_798_000_000_000, 1_798_003_600_000, false, "Europe/Berlin",
        "FREQ=WEEKLY", "abc@google.com", listOf(1_798_604_800_000), listOf(10, 1440), -12345)
    private val day = IcsEvent("Geburtstag", "", "", 1_798_070_400_000, 1_798_156_800_000, true, "UTC", null)

    @Test fun keepsEveryPartOfAnEvent() {
        val back = PhoneCal.read(PhoneCal.write(listOf(PhoneCal.Source("Arbeit", "ich@example.com", listOf(series, day)))))
        assertEquals(listOf("Arbeit"), back.map { it.name })
        assertEquals("ich@example.com", back[0].account)
        assertEquals(listOf(series, day), back[0].events)
    }

    @Test fun travelsInTheBackupFile() {
        val text = PhoneCal.write(listOf(PhoneCal.Source("Privat", "", listOf(day))))
        val out = ByteArrayOutputStream()
        Backup.write(out, "geheim", """{"v":2,"tasks":[]}""", null, null, emptyList(), mapOf(PhoneCal.FILE to text))
        val c = Backup.parse(ByteArrayInputStream(out.toByteArray()), "geheim", null)
        assertEquals(text, c.extras[PhoneCal.FILE])
        assertTrue(Backup.contents(c).any { it.second == "1" })
    }

    @Test fun damagedTextGivesNothing() {
        assertTrue(PhoneCal.read("{kaputt").isEmpty())
        assertTrue(PhoneCal.read("""{"cals":[{"n":"Leer","e":[{"t":"ohne Zeit"}]}]}""").isEmpty())
    }
}
