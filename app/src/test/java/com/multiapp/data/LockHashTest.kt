package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockHashTest {
    @Test fun newFormatRoundTrip() {
        val h = LockHash.make("geheim1", iterations = 1_000)
        assertTrue(h.startsWith("pbkdf2$1000$"))
        assertTrue(LockHash.verify("geheim1", h))
        assertFalse(LockHash.verify("geheim2", h))
    }

    @Test fun saltMakesEachHashDifferent() {
        val a = LockHash.make("abcd", iterations = 1_000)
        val b = LockHash.make("abcd", iterations = 1_000)
        assertTrue(a != b)
        assertTrue(LockHash.verify("abcd", a) && LockHash.verify("abcd", b))
    }

    @Test fun oldSha256HashStillAcceptedAndMarkedForUpgrade() {
        val old = LockHash.legacy("1234")
        assertEquals(64, old.length)
        assertTrue(LockHash.verify("1234", old))
        assertFalse(LockHash.verify("12345", old))
        assertTrue(LockHash.needsUpgrade(old))
        assertFalse(LockHash.needsUpgrade(LockHash.make("1234")))
        assertTrue(LockHash.needsUpgrade(LockHash.make("1234", iterations = 1_000)))
    }

    @Test fun brokenValuesNeverMatch() {
        assertFalse(LockHash.verify("x", null))
        assertFalse(LockHash.verify("x", ""))
        assertFalse(LockHash.verify("x", "pbkdf2\$abc\$\$"))
        assertFalse(LockHash.verify("x", "pbkdf2\$1000\$!!\$!!"))
    }

    @Test fun waitGrowsAfterFiveWrongTries() {
        assertEquals(0L, LockHash.delayAfter(4))
        assertEquals(30_000L, LockHash.delayAfter(5))
        assertEquals(60_000L, LockHash.delayAfter(6))
        assertEquals(120_000L, LockHash.delayAfter(7))
        assertEquals(30 * 60_000L, LockHash.delayAfter(50))
    }
}
