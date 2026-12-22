package com.multiapp.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** „Ruhig“: an update comes by itself only once two days passed without a newer version. */
class UpdateCalmTest {
    private val day = 86_400_000L
    private fun rel(at: Long) = Release(400, "1.0.400", "", "", 0, at)

    @Test fun sofortTakesEverything() = assertTrue(Updater.ripe(rel(10 * day), calm = false, now = 10 * day))

    @Test fun ruhigWaitsTwoDays() {
        assertFalse(Updater.ripe(rel(10 * day), calm = true, now = 11 * day))
        assertFalse(Updater.ripe(rel(10 * day), calm = true, now = 12 * day - 1))
        assertTrue(Updater.ripe(rel(10 * day), calm = true, now = 12 * day))
    }

    /** GitHub didn't say when it came out: better an update than none ever. */
    @Test fun unknownDateDoesNotBlock() = assertTrue(Updater.ripe(rel(0), calm = true, now = 12 * day))
}
