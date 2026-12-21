package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class PhotoDatesTest {
    private fun at(name: String) = PhotoDates.fromName(name)

    @Test fun whatsApp() {
        val f = at("IMG-20240512-WA0001.jpg")!!
        assertEquals(LocalDateTime.of(2024, 5, 12, 12, 0), f.at)
        assertFalse(f.timeKnown)
        assertEquals(LocalDateTime.of(2024, 5, 12, 12, 0), at("VID-20240512-WA0003.mp4")!!.at)
    }

    @Test fun cameras() {
        assertEquals(LocalDateTime.of(2024, 5, 12, 15, 30, 12), at("IMG_20240512_153012.jpg")!!.at)
        assertEquals(LocalDateTime.of(2024, 5, 12, 15, 30, 12), at("VID_20240512_153012.mp4")!!.at)
        assertEquals(LocalDateTime.of(2024, 5, 12, 15, 30, 12), at("20240512_153012.jpg")!!.at)
        val px = at("PXL_20240512_153012123.MP.jpg")!!
        assertEquals(LocalDateTime.of(2024, 5, 12, 15, 30, 12), px.at)
        assertTrue(px.utc)
    }

    @Test fun screenshotsAndSignal() {
        assertEquals(LocalDateTime.of(2024, 5, 12, 15, 30, 12), at("Screenshot_2024-05-12-15-30-12.png")!!.at)
        assertEquals(LocalDateTime.of(2024, 5, 12, 15, 30, 12), at("Screenshot_2024-05-12-15-30-12-345_com.whatsapp.jpg")!!.at)
        assertEquals(LocalDateTime.of(2024, 5, 12, 15, 30, 12), at("Screenshot_20240512-153012_Chrome.png")!!.at)
        assertEquals(LocalDateTime.of(2024, 5, 12, 15, 30, 12), at("signal-2024-05-12-153012.jpg")!!.at)
        assertEquals(LocalDateTime.of(2024, 5, 12, 15, 30, 12), at("signal-2024-05-12-15-30-12-123.jpg")!!.at)
    }

    @Test fun nothing() {
        assertNull(at("Urlaub.jpg"))
        assertNull(at("IMG_1234.jpg"))
        assertNull(at("IMG_20241312_101010.jpg")) // month 13
        assertNull(at("DSC123456789012.jpg"))
    }

    @Test fun millis() {
        val z = ZoneId.of("Europe/Berlin")
        val f = at("IMG_20240512_153012.jpg")!!
        assertEquals(LocalDateTime.of(2024, 5, 12, 15, 30, 12).atZone(z).toInstant().toEpochMilli(), PhotoDates.toMillis(f, z))
        // Pixel: world time
        assertEquals(LocalDateTime.of(2024, 5, 12, 15, 30, 12).toInstant(ZoneOffset.UTC).toEpochMilli(), PhotoDates.toMillis(at("PXL_20240512_153012123.jpg")!!, z))
        // day only: keeps the old time of day
        val old = LocalDateTime.of(2025, 1, 3, 8, 45, 0).atZone(z).toInstant().toEpochMilli()
        assertEquals(LocalDateTime.of(2024, 5, 12, 8, 45, 0).atZone(z).toInstant().toEpochMilli(), PhotoDates.toMillis(at("IMG-20240512-WA0001.jpg")!!, z, old))
        assertEquals("2024:05:12 15:30:12", PhotoDates.exifText(PhotoDates.toMillis(f, z), z))
        assertEquals("+02:00", PhotoDates.exifOffset(PhotoDates.toMillis(f, z), z))
    }

    @Test fun typed() {
        val (d, t) = PhotoDates.parseTyped("12.05.2024", "18:31")!!
        assertEquals(java.time.LocalDate.of(2024, 5, 12), d)
        assertEquals(java.time.LocalTime.of(18, 31), t)
        assertNull(PhotoDates.parseTyped("12.05.2024", "")!!.second)
        assertEquals(java.time.LocalDate.of(2024, 5, 2), PhotoDates.parseTyped("2.5.24", "")!!.first)
        assertNull(PhotoDates.parseTyped("31.02.2024", ""))
        assertNull(PhotoDates.parseTyped("12.05.2024", "25:00"))
    }
}
