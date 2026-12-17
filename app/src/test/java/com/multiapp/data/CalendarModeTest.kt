package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarModeTest {
    @Test fun storedChoiceWins() {
        // "Nur in Multi-App" stays offline even when calendar access exists
        assertEquals(1, CalendarRepo.mode(1, lastCalLocal = true, canRead = true))
        assertEquals(0, CalendarRepo.mode(0, lastCalLocal = true, canRead = true))
        assertEquals(2, CalendarRepo.mode(2, lastCalLocal = false, canRead = false))
    }

    @Test fun derivedForUpgraders() {
        assertEquals(2, CalendarRepo.mode(-1, lastCalLocal = true, canRead = true))
        assertEquals(1, CalendarRepo.mode(-1, lastCalLocal = true, canRead = false))
        assertEquals(0, CalendarRepo.mode(-1, lastCalLocal = false, canRead = true))
        assertEquals(0, CalendarRepo.mode(-1, lastCalLocal = false, canRead = false))
    }
}
