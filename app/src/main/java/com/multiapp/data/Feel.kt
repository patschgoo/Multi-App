package com.multiapp.data

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue

/** Vibration, key clicks and confetti (Einstellungen › Bedienung and › Rechner). */
object Feel {
    /** time the last confetti burst started (0 = none) */
    var confettiAt by mutableLongStateOf(0L)

    private fun vibrator(ctx: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") ctx.getSystemService(Vibrator::class.java)

    private fun buzz(ctx: Context, ms: Long, amp: Int) {
        runCatching { vibrator(ctx)?.vibrate(VibrationEffect.createOneShot(ms, amp)) }
    }

    /** Short feedback for an action (tick off, delete, save) when switched on. */
    fun tick(ctx: Context) {
        val l = Store.look
        if (!l.haptics) return
        when (l.hapticStrength) { 0 -> buzz(ctx, 12, 60); 2 -> buzz(ctx, 30, 255); else -> buzz(ctx, 18, 140) }
    }

    /** Calculator key press: vibration and/or click sound as set. */
    fun key(ctx: Context) {
        val l = Store.look
        if (l.keyVibrate) buzz(ctx, 10, 90)
        if (l.keySound) runCatching { ctx.getSystemService(AudioManager::class.java)?.playSoundEffect(AudioManager.FX_KEY_CLICK, .6f) }
    }

    /** Starts a confetti burst if switched on. */
    fun celebrate() { if (Store.look.confetti) confettiAt = System.currentTimeMillis() }
}
