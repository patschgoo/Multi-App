package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ConvertTest {
    private val today = LocalDate.of(2026, 12, 17)

    @Test fun deadlineAfterKeyword() {
        assertEquals(LocalDate.of(2027, 1, 15), Convert.deadline("Rechnung Nr. 4711\nBetrag zahlbar bis 15.01.2027 ohne Abzug", today)?.date)
        assertEquals(LocalDate.of(2027, 2, 3), Convert.deadline("Die Unterlagen sind spätestens am 3. Februar einzureichen.", today)?.date)
    }

    @Test fun pastOrMissingDeadlineIsIgnored() {
        assertNull(Convert.deadline("Zahlbar bis 01.12.2026", today))
        assertNull(Convert.deadline("Rechnungsdatum 15.01.2027", today))
    }

    @Test fun labelPointsToNote() {
        assertEquals(123456789L, Convert.labelNote("Umzugskiste Küche\nMA-NOTIZ:123456789"))
        assertNull(Convert.labelNote("https://example.org"))
    }
}
