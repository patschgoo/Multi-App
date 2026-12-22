package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class IcsZonesTest {
    @Test fun names() {
        assertEquals("America/New_York", IcsZones.of("Eastern Standard Time")!!.id)
        assertEquals("Europe/Berlin", IcsZones.of("W. Europe Standard Time")!!.id)
        assertEquals("Europe/Berlin", IcsZones.of("/freeassociation.sourceforge.net/Europe/Berlin")!!.id)
        assertEquals("+01:00", IcsZones.of("(UTC+01:00) Amsterdam, Berlin, Rom")!!.id)
        assertNull(IcsZones.of("Meine Zeit"))
    }

    @Test fun outlookTimeIsRight() {
        val e = Ics.parse("BEGIN:VCALENDAR\nBEGIN:VEVENT\nSUMMARY:Call\nDTSTART;TZID=Eastern Standard Time:20260115T150000\nDTEND;TZID=Eastern Standard Time:20260115T160000\nEND:VEVENT\nEND:VCALENDAR").single()
        assertEquals("2026-01-15T20:00:00Z", Instant.ofEpochMilli(e.start).toString())
    }
}
