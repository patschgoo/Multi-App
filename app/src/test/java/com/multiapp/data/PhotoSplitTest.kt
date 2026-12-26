package com.multiapp.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PhotoSplitTest {
    private val today = LocalDate.of(2026, 12, 26) // a Saturday

    private fun week(d: LocalDate) = PhotoSplit.WEEKS.title(PhotoSplit.WEEKS.start(d), today)

    @Test fun partsStartWhereTheyShould() {
        assertEquals(today, PhotoSplit.DAYS.start(today))
        assertEquals(LocalDate.of(2026, 12, 21), PhotoSplit.WEEKS.start(today))
        assertEquals(LocalDate.of(2026, 12, 21), PhotoSplit.WEEKS.start(LocalDate.of(2026, 12, 21)))
        assertEquals(LocalDate.of(2026, 12, 1), PhotoSplit.MONTHS.start(today))
        assertEquals(LocalDate.of(2026, 1, 1), PhotoSplit.YEARS.start(today))
    }

    @Test fun headings() {
        assertEquals("Diese Woche", week(today))
        assertEquals("Letzte Woche · 14.–20. Dez.", week(LocalDate.of(2026, 12, 20)))
        assertEquals("7.–13. Dez.", week(LocalDate.of(2026, 12, 7)))
        assertEquals("30. Nov. – 6. Dez.", week(LocalDate.of(2026, 12, 1)))
        assertEquals("22.–28. Dez. 2025", week(LocalDate.of(2025, 12, 24)))
        assertEquals("Dezember 2026", PhotoSplit.MONTHS.title(LocalDate.of(2026, 12, 1), today))
        assertEquals("2025", PhotoSplit.YEARS.title(LocalDate.of(2025, 1, 1), today))
        assertEquals("Dez. 2026", PhotoSplit.shortMonth(today))
    }

    @Test fun aMonthIsMarkedOnce() {
        val days = listOf(today, today.minusDays(3), LocalDate.of(2026, 11, 30), LocalDate.of(2025, 11, 30), LocalDate.of(2025, 11, 2))
        assertEquals(setOf(0, 2, 3), PhotoSplit.monthStarts(days))
        assertEquals(emptySet<Int>(), PhotoSplit.monthStarts(emptyList()))
    }

    @Test fun orderedByTime() {
        assertTrue(PhotoSplit.inOrder(listOf(5L, 5L, 3L))); assertTrue(PhotoSplit.inOrder(listOf(1L, 2L))); assertTrue(PhotoSplit.inOrder(emptyList()))
        assertFalse(PhotoSplit.inOrder(listOf(5L, 2L, 3L)))
    }

    @Test fun anAlbumsOwnSplitWins() {
        val v = Views(photoSplit = PhotoSplit.NONE, albumSplit = mapOf("album:/a" to PhotoSplit.WEEKS))
        assertEquals(PhotoSplit.WEEKS, v.split("album:/a")); assertEquals(PhotoSplit.NONE, v.split("album:/b")); assertEquals(PhotoSplit.NONE, v.split(null))
        // the album changes only itself, an album without a choice changes all
        assertEquals(PhotoSplit.NONE, v.withSplit(PhotoSplit.DAYS, "album:/a").photoSplit)
        assertEquals(PhotoSplit.DAYS, v.withSplit(PhotoSplit.DAYS, "album:/b").photoSplit)
    }

    @Test fun theButtonRemembersTheLastSplit() {
        val v = Views().withSplit(PhotoSplit.MONTHS, null).withSplit(PhotoSplit.NONE, null)
        assertEquals(PhotoSplit.NONE, v.photoSplit); assertEquals(PhotoSplit.MONTHS, v.splitLast)
        assertEquals(PhotoSplit.MONTHS, v.withSplit(PhotoSplit.NONE, null).splitLast)
    }

    @Test fun savedAndLoaded() {
        val v = Views(photoSplit = PhotoSplit.YEARS, albumSplit = mapOf("album:/a" to PhotoSplit.NONE), splitLast = PhotoSplit.WEEKS,
            dateScroll = false, datePhoto = true, dateHandle = false, splitChoosing = true)
        assertEquals(v, Views.fromJson(JSONObject(v.toJson().toString())))
        assertEquals(PhotoSplit.DAYS, Views.fromJson(JSONObject()).photoSplit)
        assertEquals(PhotoSplit.DAYS, Views.fromJson(JSONObject("""{"splitLast":"none"}""")).splitLast)
    }
}
