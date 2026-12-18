package com.multiapp.data

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock

/** „Wecker stellen“ and „Timer stellen“ from other apps and the assistant (android.intent.action.SET_ALARM …). */
object ClockIntents {
    /** [open]: action for the Uhr area (null = don't open), [toast]: what was done, [finish]: nothing to show. */
    class Result(val open: String?, val toast: String?, val finish: Boolean = false)

    fun handle(ctx: Context, i: Intent): Result {
        Clock.load(ctx)
        val skipUi = i.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false)
        return when (i.action) {
            AlarmClock.ACTION_SHOW_ALARMS -> Result("tab:0", null)
            AlarmClock.ACTION_SHOW_TIMERS -> Result("tab:2", null)
            AlarmClock.ACTION_SET_ALARM -> {
                if (!i.hasExtra(AlarmClock.EXTRA_HOUR)) return Result("newalarm", null)
                val h = i.getIntExtra(AlarmClock.EXTRA_HOUR, -1)
                val m = i.getIntExtra(AlarmClock.EXTRA_MINUTES, 0)
                if (h !in 0..23 || m !in 0..59) return Result("tab:0", "Ungültige Uhrzeit")
                // Calendar.SUNDAY = 1 … SATURDAY = 7 → 1 = Monday … 7 = Sunday
                val days = i.getIntegerArrayListExtra(AlarmClock.EXTRA_DAYS)?.mapNotNull { d -> if (d in 1..7) (d + 5) % 7 + 1 else null }?.toSet() ?: emptySet()
                val label = i.getStringExtra(AlarmClock.EXTRA_MESSAGE)?.take(80).orEmpty()
                val vib = i.getBooleanExtra(AlarmClock.EXTRA_VIBRATE, true)
                val sound = i.getStringExtra(AlarmClock.EXTRA_RINGTONE)?.let { if (it == AlarmClock.VALUE_RINGTONE_SILENT) "" else it }
                // the same alarm again: switched on instead of a second one
                val same = Clock.alarms.firstOrNull { it.hour == h && it.minute == m && it.days == days && it.date == null && it.label == label }
                val a = same?.copy(on = true, snoozeUntil = null, skip = null) ?: Alarm(Clock.newId(), h, m, days, label = label, vibrate = vib, sound = sound)
                Clock.upsert(ctx, a)
                val txt = Clock.nextMillis(a)?.let { "Wecker ${a.time} · klingelt " + Clock.inText(it - System.currentTimeMillis()) } ?: "Wecker ${a.time} gestellt"
                Result(if (skipUi) null else "tab:0", txt, finish = skipUi)
            }
            AlarmClock.ACTION_SET_TIMER -> {
                val sec = i.getIntExtra(AlarmClock.EXTRA_LENGTH, 0)
                if (sec !in 1..86_400) return Result("newtimer", null)
                val t = ClockTimer(Clock.newId(), i.getStringExtra(AlarmClock.EXTRA_MESSAGE)?.take(40).orEmpty(), sec * 1000L)
                ClockAlarms.startTimer(ctx, t)
                Result(if (skipUi) null else "tab:2", "Timer " + Clock.fmtDuration(sec * 1000L) + " läuft", finish = skipUi)
            }
            else -> Result(null, null)
        }
    }
}
