package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Test

class TrashIndexTest {
    @Test fun roundTripKeepsOddNames() {
        val e = listOf(
            TrashIndex.Entry("Urlaub 2025", 1000L, "/storage/emulated/0/DCIM/Urlaub 2025"),
            TrashIndex.Entry("a\tb\\c", 2000L, "/storage/1234-ABCD/x\ny/a\tb\\c"),
        )
        assertEquals(e, TrashIndex.decode(TrashIndex.encode(e)))
    }

    @Test fun brokenLinesAreSkipped() {
        assertEquals(listOf(TrashIndex.Entry("ok", 5L, "/p")), TrashIndex.decode("kaputt\nok\t5\t/p\nx\tnozahl\t/q\n"))
    }

    @Test fun reconcileAddsUnknownFilesAndDropsMissingOnes() {
        val entries = listOf(TrashIndex.Entry("weg.jpg", 1L, "/a/weg.jpg"), TrashIndex.Entry("da.jpg", 2L, "/a/da.jpg"))
        val r = TrashIndex.reconcile(entries, listOf("da.jpg", "fremd.pdf", ".nomedia", TrashIndex.FILE), now = 99L)
        assertEquals(listOf(TrashIndex.Entry("da.jpg", 2L, "/a/da.jpg"), TrashIndex.Entry("fremd.pdf", 99L, "")), r)
    }

    @Test fun onlyOldItemsExpire() {
        val day = 86_400_000L
        val now = 100 * day
        val e = listOf(TrashIndex.Entry("alt", now - 31 * day, ""), TrashIndex.Entry("neu", now - 29 * day, ""))
        assertEquals(listOf("alt"), TrashIndex.expired(e, now, 30).map { it.name })
    }
}
