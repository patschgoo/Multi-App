package com.multiapp.baselineprofile

import android.content.Intent
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Start page → Dateien → Kalender → Aufgaben → Notizen, with a scroll each (picked size 13A). */
@RunWith(AndroidJUnit4::class)
class StartProfile {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startAndMainAreas() = rule.collect(packageName = "com.multiapp", includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
        // First start shows the setup; skip through it if it is there
        repeat(3) {
            for (t in listOf("Weiter", "Rest überspringen", "Los geht's", "Später", "Nicht jetzt")) {
                device.findObject(By.text(t))?.let { o -> runCatching { o.click() }; device.waitForIdle() }
            }
        }
        device.wait(Until.hasObject(By.pkg(packageName).depth(0)), 5_000)
        for (area in listOf("DATEIEN", "KALENDER", "AUFGABEN", "NOTIZEN")) {
            val i = Intent().setClassName(packageName, "$packageName.MainActivity").putExtra("open", area)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivityAndWait(i)
            device.waitForIdle()
            device.findObject(By.scrollable(true))?.let { s ->
                runCatching { s.setGestureMargin(device.displayWidth / 5); s.fling(Direction.DOWN); s.fling(Direction.UP) }
            }
            device.waitForIdle()
        }
    }
}
