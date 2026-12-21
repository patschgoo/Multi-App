package com.multiapp.data

import com.multiapp.data.NotifLook.look
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate

/**
 * „Fokus“ in the Uhr (features 12B): work rounds ([Clock.focusWork] min) and breaks ([Clock.focusBreak] min),
 * [Clock.focusRounds] times, not tied to tasks. The next phase starts by itself; each change rings shortly.
 * Optional Nicht stören during work rounds (only when Android allows it, switched back afterwards).
 */
object Focus {
    const val CH = "clock_focus"
    private const val NOTE_ID = 0x7A60
    private const val PI_CODE = 0x7A61

    fun running() = Clock.focusEnd != null

    fun remaining(now: Long = Clock.mono()): Long = Clock.focusEnd?.let { it - now } ?: Clock.focusLeft

    private fun phaseMs(phase: Int) = (if (phase == 2) Clock.focusBreak else Clock.focusWork) * 60_000L

    private fun pi(ctx: Context) = ClockAlarms.broadcast(ctx, "focus:end", PI_CODE)

    private fun channel(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CH, "Fokus", NotificationManager.IMPORTANCE_HIGH).apply { description = "Ende einer Fokus-Runde oder Pause" })
    }

    private fun arm(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val p = pi(ctx)
        am.cancel(p)
        val end = Clock.focusEnd ?: return
        WakeAt.set(am, AlarmManager.ELAPSED_REALTIME_WAKEUP, Clock.toElapsed(end), p)
    }

    private fun countDay() {
        val today = LocalDate.now().toEpochDay()
        if (Clock.focusDay != today) { Clock.focusDay = today; Clock.focusToday = 0 }
    }

    /** Start (from idle: round 1 work) or go on after a pause. */
    fun start(ctx: Context) {
        Clock.load(ctx)
        if (Clock.focusPhase == 0) { Clock.focusPhase = 1; Clock.focusRound = 1; Clock.focusLeft = phaseMs(1) }
        val left = if (Clock.focusLeft > 0) Clock.focusLeft else phaseMs(Clock.focusPhase)
        Clock.focusEnd = Clock.mono() + left
        Clock.save(ctx)
        arm(ctx)
        dnd(ctx, Clock.focusPhase == 1)
        ongoing(ctx)
    }

    fun pause(ctx: Context) {
        val end = Clock.focusEnd ?: return
        Clock.focusLeft = (end - Clock.mono()).coerceAtLeast(1000L)
        Clock.focusEnd = null
        Clock.save(ctx)
        ctx.getSystemService(AlarmManager::class.java)?.cancel(pi(ctx))
        dnd(ctx, false)
        ongoing(ctx)
    }

    fun reset(ctx: Context) {
        Clock.focusEnd = null; Clock.focusPhase = 0; Clock.focusRound = 1; Clock.focusLeft = 0
        Clock.save(ctx)
        ctx.getSystemService(AlarmManager::class.java)?.cancel(pi(ctx))
        dnd(ctx, false)
        NotificationManagerCompat.from(ctx).cancel(NOTE_ID)
    }

    /** Jumps to the next phase now (also used when the time is up). */
    fun next(ctx: Context, byTime: Boolean = false) {
        Clock.load(ctx)
        if (Clock.focusPhase == 0) return
        if (Clock.focusPhase == 1) {
            countDay()
            // a finished (or skipped) work round counts with the minutes it ran
            val ran = phaseMs(1) - (if (byTime) 0L else remaining().coerceAtLeast(0L))
            Clock.focusToday += (ran / 60_000L).toInt()
            if (Clock.focusRound >= Clock.focusRounds) {
                tell(ctx, "Fokus geschafft", "${com.multiapp.ui.anz(Clock.focusRounds, "Runde")} · heute ${Clock.focusToday} Min.")
                reset(ctx); return
            }
            Clock.focusPhase = 2
            if (byTime) tell(ctx, "Pause", "${Clock.focusBreak} Min. Pause · Runde ${Clock.focusRound} von ${Clock.focusRounds} geschafft")
        } else {
            Clock.focusPhase = 1
            Clock.focusRound += 1
            if (byTime) tell(ctx, "Weiter geht's", "Runde ${Clock.focusRound} von ${Clock.focusRounds} · ${Clock.focusWork} Min.")
        }
        Clock.focusLeft = phaseMs(Clock.focusPhase)
        val wasRunning = byTime || Clock.focusEnd != null
        Clock.focusEnd = null
        if (wasRunning) start(ctx) else { Clock.save(ctx); dnd(ctx, false); ongoing(ctx) }
    }

    /** Nicht stören on for a work round (when switched on and allowed), off again otherwise (only if it was ours). */
    private fun dnd(ctx: Context, on: Boolean) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val sp = Clock.flags(ctx) ?: return
        if (on && Clock.focusDnd && nm.isNotificationPolicyAccessGranted) {
            if (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
                runCatching { nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY) }
                sp.edit().putBoolean("focusDndByUs", true).apply()
            }
        } else if (sp.getBoolean("focusDndByUs", false)) {
            sp.edit().putBoolean("focusDndByUs", false).apply()
            if (nm.isNotificationPolicyAccessGranted && nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                runCatching { nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL) }
        }
    }

    /** A short ringing notice when a phase ends. */
    private fun tell(ctx: Context, title: String, text: String) {
        channel(ctx)
        val n = NotificationCompat.Builder(ctx, CH)
            .look(NotifLook.Kind.TIMER)
            .setContentTitle(title).setContentText(text)
            .setContentIntent(ClockAlarms.openPi(ctx, "tab:5", 0x7A62))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(NOTE_ID + 1, n) }
    }

    /** The quiet notification while a phase runs or is paused. */
    fun ongoing(ctx: Context) {
        if (Clock.focusPhase == 0) { NotificationManagerCompat.from(ctx).cancel(NOTE_ID); return }
        ClockAlarms.channels(ctx)
        val end = Clock.focusEnd
        val what = if (Clock.focusPhase == 1) "Fokus" else "Pause"
        val b = NotificationCompat.Builder(ctx, ClockAlarms.CH_TIMER)
            .look(NotifLook.Kind.TIMER)
            .setContentTitle("$what · Runde ${Clock.focusRound} von ${Clock.focusRounds}")
            .setContentIntent(ClockAlarms.openPi(ctx, "tab:5", 0x7A63))
            .setOngoing(end != null)
            .setOnlyAlertOnce(true)
            .setSilent(true)
        if (end != null) {
            b.setUsesChronometer(true).setChronometerCountDown(true).setWhen(Clock.toWall(end)).setShowWhen(true)
                .setContentText("läuft")
                .addAction(0, "Pause", ClockAlarms.broadcast(ctx, "focus:pause", 0x7A64))
        } else {
            b.setContentText("Pausiert · noch " + Clock.fmtDuration(Clock.focusLeft))
                .addAction(0, "Weiter", ClockAlarms.broadcast(ctx, "focus:start", 0x7A65))
        }
        b.addAction(0, "Beenden", ClockAlarms.broadcast(ctx, "focus:reset", 0x7A66))
        runCatching { NotificationManagerCompat.from(ctx).notify(NOTE_ID, b.build()) }
    }

    /** From [ClockReceiver]: "focus:end", "focus:pause", "focus:start", "focus:reset". */
    fun onAction(ctx: Context, what: String) {
        when (what) {
            "end" -> if (Clock.focusEnd != null && remaining() <= 2_000L) next(ctx, byTime = true) else if (Clock.focusEnd != null) arm(ctx)
            "pause" -> pause(ctx)
            "start" -> start(ctx)
            "reset" -> reset(ctx)
        }
    }

    /** After a restart: the alarm of a running phase is set again (a phase that ended meanwhile goes on now). */
    fun rearm(ctx: Context) {
        if (Clock.focusEnd == null) return
        if (remaining() <= 0) next(ctx, byTime = true) else arm(ctx)
    }
}
