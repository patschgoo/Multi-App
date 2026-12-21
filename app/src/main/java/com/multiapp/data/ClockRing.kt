package com.multiapp.data

import com.multiapp.data.NotifLook.look
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.multiapp.AlarmActivity
import com.multiapp.MainActivity
import com.multiapp.R
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Sets the alarms, timers and Schlafenszeit with Android and keeps their notifications up to date. */
object ClockAlarms {
    const val CH_ALARM = "clock_alarm2"
    const val CH_TIMER = "clock_timer"
    const val CH_PRE = "clock_pre"
    const val CH_MISSED = "clock_missed"
    const val CH_BED = "clock_bed"
    const val RING_ID = 0x7A10
    private const val PRE_HOURS = 2L

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        // The alarm sound is played by RingService itself, the channel stays silent
        nm.createNotificationChannel(NotificationChannel(CH_ALARM, "Wecker und abgelaufene Timer", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null); enableVibration(false); lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        })
        nm.createNotificationChannel(NotificationChannel(CH_TIMER, "Laufende Timer und Stoppuhr", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_PRE, "Bevorstehende Wecker", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_MISSED, "Verpasste Wecker", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_BED, "Schlafenszeit", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun am(ctx: Context) = ctx.getSystemService(AlarmManager::class.java)

    fun broadcast(ctx: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(ctx, code, Intent(ctx, ClockReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun code(prefix: Int, id: Long) = prefix xor (id % 0x0FFFFFFF).toInt()

    private fun ringPi(ctx: Context, id: Long) = broadcast(ctx, "alarm:$id", code(0x10000000, id))
    private fun prePi(ctx: Context, id: Long) = broadcast(ctx, "pre:$id", code(0x20000000, id))
    private fun timerPi(ctx: Context, id: Long) = broadcast(ctx, "timer:$id", code(0x30000000, id))

    /** Opens the Uhr area (for the alarm icon in the status bar and taps on notifications). */
    fun openPi(ctx: Context, action: String? = null, code: Int = 0x7A00): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).putExtra("open", "UHR").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .setData(Uri.parse("multiapp://clock/$code"))
        if (action != null) i.putExtra("action", action)
        // before the first unlock the app's key can't be read: the tap then just opens the app
        return PendingIntent.getActivity(ctx, code, if (DirectBoot.locked(ctx)) i else OwnIntents.sign(ctx, i), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Exact wake-up at a [Clock.mono] time (timers): counted from boot, so a changed clock doesn't move it. */
    private fun exactMono(ctx: Context, at: Long, p: PendingIntent) {
        val am = am(ctx) ?: return
        am.cancel(p)
        WakeAt.set(am, AlarmManager.ELAPSED_REALTIME_WAKEUP, Clock.toElapsed(at), p)
    }

    private fun exact(ctx: Context, at: Long, p: PendingIntent) {
        val am = am(ctx) ?: return
        am.cancel(p)
        WakeAt.set(am, AlarmManager.RTC_WAKEUP, at, p)
    }

    // ---------------------------------------------------------------- alarms

    /** [fresh]: just set or changed by the person, so a ring within 2 hours shows its notice at once. */
    fun schedule(ctx: Context, a: Alarm, fresh: Boolean = true) {
        val am = am(ctx) ?: return
        if (a.noVacation) Away.refresh(ctx)
        val ring = ringPi(ctx, a.id)
        val pre = prePi(ctx, a.id)
        am.cancel(ring); am.cancel(pre)
        if (fresh) NotificationManagerCompat.from(ctx).cancel("pre", a.id.toInt())
        val at = Clock.nextMillis(a) ?: return
        // As an alarm clock: exact, allowed while the phone sleeps, shown with the alarm symbol in the status bar
        runCatching { am.setAlarmClock(AlarmManager.AlarmClockInfo(at, openPi(ctx, "tab:0")), ring) }
            .onFailure { exact(ctx, at, ring) }
        if (Clock.preNotify && a.snoozeUntil == null) {
            val preAt = at - PRE_HOURS * 3_600_000L
            val now = System.currentTimeMillis()
            if (preAt > now) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, preAt, pre)
            else if (fresh) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, now + 2_000L, pre)
        }
    }

    fun cancel(ctx: Context, a: Alarm) {
        am(ctx)?.cancel(ringPi(ctx, a.id)); am(ctx)?.cancel(prePi(ctx, a.id))
        NotificationManagerCompat.from(ctx).cancel("pre", a.id.toInt())
    }

    /** Nothing extra: each alarm is its own alarm clock with Android, which shows the next one. */
    fun refreshSystem(ctx: Context) { Widgets.requestUpdate(ctx, setOf(Widgets.Kind.CLOCK)) }

    /** After a restart, a restore or a changed clock: all alarms, timers and Schlafenszeit again. */
    fun rescheduleAll(ctx: Context) {
        Clock.load(ctx)
        if (Clock.alarms.any { it.noVacation }) Away.refresh(ctx, force = true)
        val now = System.currentTimeMillis()
        // A snooze that passed while the phone was off is dropped
        for (i in Clock.alarms.indices) {
            val a = Clock.alarms[i]
            if (a.snoozeUntil != null && a.snoozeUntil < now) Clock.alarms[i] = a.copy(snoozeUntil = null)
        }
        Clock.alarms.forEach { schedule(ctx, it, fresh = false) }
        val m = Clock.mono()
        Clock.timers.filter { it.running }.forEach { t -> exactMono(ctx, t.endAt!!.coerceAtLeast(m + 1000), timerPi(ctx, t.id)) }
        scheduleBed(ctx)
        Clock.save(ctx)
        updateOngoing(ctx)
        // Fokus (features 12B)
        runCatching { Focus.rearm(ctx); Focus.ongoing(ctx) }
    }

    // ---------------------------------------------------------------- „Bist du wach?“ (features 15A)

    private fun awakePi(ctx: Context, id: Long) = broadcast(ctx, "awake:$id", code(0x40000000, id))
    private fun awake2Pi(ctx: Context, id: Long) = broadcast(ctx, "awake2:$id", code(0x50000000, id))

    /** 3 minutes after „Aus“ the question comes. */
    fun awakeLater(ctx: Context, id: Long) = exact(ctx, System.currentTimeMillis() + 3 * 60_000L, awakePi(ctx, id))

    /** „Bist du wach?“ with „Ja, wach“; without an answer the alarm rings again after one minute. */
    fun awakeAsk(ctx: Context, id: Long) {
        channels(ctx)
        val n = NotificationCompat.Builder(ctx, CH_ALARM)
            .look(com.multiapp.data.NotifLook.Kind.ALARM)
            .setContentTitle("Bist du wach?")
            .setContentText("Tippe auf „Ja, wach“, sonst klingelt der Wecker in einer Minute noch einmal.")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setContentIntent(broadcast(ctx, "awakeok:$id", code(0x60000000, id)))
            .addAction(0, "Ja, wach", broadcast(ctx, "awakeok:$id", code(0x60000000, id)))
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify("awake", id.toInt(), n) }
        exact(ctx, System.currentTimeMillis() + 60_000L, awake2Pi(ctx, id))
    }

    fun awakeOk(ctx: Context, id: Long) {
        am(ctx)?.cancel(awake2Pi(ctx, id))
        NotificationManagerCompat.from(ctx).cancel("awake", id.toInt())
    }

    fun awakeRing(ctx: Context, id: Long) {
        NotificationManagerCompat.from(ctx).cancel("awake", id.toInt())
        RingService.start(ctx, "alarm", id, again = true)
    }

    fun showPre(ctx: Context, a: Alarm) {
        channels(ctx)
        val at = Clock.next(a) ?: return
        val n = NotificationCompat.Builder(ctx, CH_PRE)
            .look(com.multiapp.data.NotifLook.Kind.ALARM)
            .setContentTitle("Bevorstehender Wecker")
            .setContentText(at.toLocalTime().toString().take(5) + (if (a.label.isNotBlank()) " · ${a.label}" else "") +
                (if (at.toLocalDate() != LocalDate.now()) " (morgen)" else ""))
            .setContentIntent(openPi(ctx, "tab:0"))
            .setAutoCancel(true)
            .addAction(0, if (a.days.isEmpty() && a.date == null) "Ausschalten" else "Nur diesmal überspringen",
                broadcast(ctx, "skip:${a.id}", code(0x40000000, a.id)))
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify("pre", a.id.toInt(), n) }
    }

    /** Skips the next ring of [a] (one-time alarms are switched off). */
    fun skipNext(ctx: Context, a: Alarm) {
        val next = Clock.next(a)
        val upd = if (a.days.isEmpty() || a.date != null || next == null) a.copy(on = false, snoozeUntil = null)
            else a.copy(skip = next.toLocalDate().toEpochDay(), snoozeUntil = null)
        Clock.upsert(ctx, upd)
        NotificationManagerCompat.from(ctx).cancel("pre", a.id.toInt())
    }

    /** Called when [a] has just rung: one-time alarms switch off, repeating ones are set for the next day. */
    fun afterRing(ctx: Context, a: Alarm) {
        val oneTime = a.days.isEmpty() || a.date != null
        // (snoozing switches it on again; a skip for a later day stays)
        val keepSkip = a.skip?.takeIf { it > LocalDate.now().toEpochDay() }
        val upd = if (oneTime) a.copy(on = false, date = null, skip = null, snoozeUntil = null) else a.copy(snoozeUntil = null, skip = keepSkip)
        val i = Clock.alarms.indexOfFirst { it.id == a.id }
        if (i >= 0) Clock.alarms[i] = upd
        Clock.save(ctx)
        // the next time is looked for from one minute on, so an alarm that fired a moment early never rings twice
        val am = am(ctx) ?: return
        val at = Clock.next(upd, LocalDateTime.now().plusMinutes(1))?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
        if (at != null) {
            runCatching { am.setAlarmClock(AlarmManager.AlarmClockInfo(at, openPi(ctx, "tab:0")), ringPi(ctx, a.id)) }
            if (Clock.preNotify) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, (at - PRE_HOURS * 3_600_000L).coerceAtLeast(System.currentTimeMillis() + 60_000L), prePi(ctx, a.id))
        }
    }

    fun snooze(ctx: Context, id: Long) {
        Clock.load(ctx)
        val a = Clock.alarm(id) ?: return
        Clock.upsert(ctx, a.copy(on = true, snoozeUntil = System.currentTimeMillis() + Clock.snoozeMin * 60_000L))
    }

    // ---------------------------------------------------------------- timers

    fun startTimer(ctx: Context, t: ClockTimer) {
        // a timer started from the beginning is „the last one“ for the Timer tile and the app-icon shortcut (Zusammenspiel 10A)
        if (!t.running && (t.done || t.left >= t.total)) lastTimer(ctx, t.total)
        val now = Clock.mono()
        val left = if (t.done || t.left <= 0) t.total else t.left
        val r = t.copy(endAt = now + left, left = left, done = false)
        putTimer(ctx, r)
        exactMono(ctx, r.endAt!!, timerPi(ctx, r.id))
        updateOngoing(ctx)
    }

    /** Length of the timer started last (10 minutes until one was started); [set] keeps a new one. */
    fun lastTimer(ctx: Context, set: Long? = null): Long {
        val sp = ctx.getSharedPreferences("clock_quick", Context.MODE_PRIVATE)
        if (set != null && set > 0) sp.edit().putLong("lastTimer", set).apply()
        return sp.getLong("lastTimer", 10 * 60_000L)
    }

    /** Starts a new timer with the length used last (tile, app-icon shortcut). Returns its length. */
    fun startLastTimer(ctx: Context): Long {
        Clock.load(ctx)
        val ms = lastTimer(ctx)
        startTimer(ctx, ClockTimer(Clock.newId(), "", ms))
        return ms
    }

    fun pauseTimer(ctx: Context, t: ClockTimer) {
        am(ctx)?.cancel(timerPi(ctx, t.id))
        putTimer(ctx, t.copy(left = t.remaining().coerceAtLeast(0), endAt = null))
        updateOngoing(ctx)
    }

    fun resetTimer(ctx: Context, t: ClockTimer) {
        am(ctx)?.cancel(timerPi(ctx, t.id))
        putTimer(ctx, t.copy(left = t.total, endAt = null, done = false))
        updateOngoing(ctx)
    }

    fun addMinute(ctx: Context, t: ClockTimer) {
        if (t.running) {
            val r = t.copy(endAt = t.endAt!! + 60_000L, total = t.total + 60_000L)
            putTimer(ctx, r); exactMono(ctx, r.endAt!!, timerPi(ctx, r.id))
        } else if (t.done) {
            startTimer(ctx, t.copy(left = 60_000L, total = t.total + 60_000L, done = false))
            return
        } else putTimer(ctx, t.copy(left = t.left + 60_000L, total = t.total + 60_000L))
        updateOngoing(ctx)
    }

    fun deleteTimer(ctx: Context, t: ClockTimer) {
        am(ctx)?.cancel(timerPi(ctx, t.id))
        Clock.timers.removeAll { it.id == t.id }
        Clock.save(ctx)
        NotificationManagerCompat.from(ctx).cancel("timer", t.id.toInt())
        updateOngoing(ctx)
    }

    private fun putTimer(ctx: Context, t: ClockTimer) {
        val i = Clock.timers.indexOfFirst { it.id == t.id }
        if (i >= 0) Clock.timers[i] = t else Clock.timers += t
        Clock.save(ctx)
    }

    /** Time is up: the timer rings. */
    fun timerDone(ctx: Context, id: Long) {
        val t = Clock.timers.firstOrNull { it.id == id } ?: return
        if (!t.running) return
        putTimer(ctx, t.copy(endAt = null, left = 0, done = true))
        updateOngoing(ctx)
        RingService.start(ctx, "timer", id)
    }

    // ---------------------------------------------------------------- stopwatch

    fun swStart(ctx: Context) { if (Clock.swStart == null) { Clock.swStart = Clock.mono(); Clock.save(ctx) }; updateOngoing(ctx) }
    fun swPause(ctx: Context) {
        Clock.swStart?.let { s -> Clock.swAcc += (Clock.mono() - s).coerceAtLeast(0); Clock.swStart = null; Clock.save(ctx) }
        updateOngoing(ctx)
    }
    fun swLap(ctx: Context) { if (Clock.swStart != null) { Clock.laps += Clock.swElapsed(); Clock.save(ctx); updateOngoing(ctx) } }
    fun swReset(ctx: Context) { Clock.swStart = null; Clock.swAcc = 0; Clock.laps.clear(); Clock.save(ctx); updateOngoing(ctx) }

    // ---------------------------------------------------------------- ongoing notifications

    /** One notification per running or paused timer, one for the stopwatch; removed when they are reset. */
    fun updateOngoing(ctx: Context) {
        channels(ctx)
        val nm = NotificationManagerCompat.from(ctx)
        val sys = ctx.getSystemService(NotificationManager::class.java)
        val now = System.currentTimeMillis()
        val keep = mutableSetOf<Int>()
        Clock.timers.filter { (it.running || it.left < it.total) && !it.done }.forEach { t ->
            val nid = t.id.toInt(); keep += nid
            val b = NotificationCompat.Builder(ctx, CH_TIMER)
                .look(com.multiapp.data.NotifLook.Kind.TIMER)
                .setContentTitle(t.label.ifBlank { "Timer " + Clock.fmtDuration(t.total) })
                .setContentIntent(openPi(ctx, "tab:2", 0x7A02))
                .setOnlyAlertOnce(true).setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            if (t.running) {
                val wallEnd = Clock.toWall(t.endAt!!)
                b.setOngoing(true).setUsesChronometer(true).setChronometerCountDown(true).setWhen(wallEnd).setShowWhen(true)
                    .setContentText("Läuft · fertig um " + java.time.Instant.ofEpochMilli(wallEnd).atZone(ZoneId.systemDefault()).toLocalTime().toString().take(5))
                    .addAction(0, "Pause", broadcast(ctx, "tpause:${t.id}", code(0x50000000, t.id)))
                    .addAction(0, "+1 Min.", broadcast(ctx, "tadd:${t.id}", code(0x51000000, t.id)))
            } else {
                b.setOngoing(false).setShowWhen(false).setContentText("Pausiert · noch " + Clock.fmtDuration(t.left))
                    .addAction(0, "Weiter", broadcast(ctx, "tstart:${t.id}", code(0x52000000, t.id)))
            }
            b.addAction(0, "Zurücksetzen", broadcast(ctx, "treset:${t.id}", code(0x53000000, t.id)))
            runCatching { nm.notify("timer", nid, b.build()) }
        }
        runCatching { sys?.activeNotifications?.filter { it.tag == "timer" && it.id !in keep }?.forEach { nm.cancel("timer", it.id) } }

        val sw = Clock.swElapsed()
        if (Clock.swStart != null || sw > 0) {
            val running = Clock.swStart != null
            val b = NotificationCompat.Builder(ctx, CH_TIMER)
                .look(com.multiapp.data.NotifLook.Kind.TIMER)
                .setContentTitle("Stoppuhr")
                .setContentIntent(openPi(ctx, "tab:3", 0x7A03))
                .setOnlyAlertOnce(true).setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            if (running) b.setOngoing(true).setUsesChronometer(true).setWhen(System.currentTimeMillis() - sw).setShowWhen(true)
                .setContentText(if (Clock.laps.isEmpty()) "Läuft" else "Runde ${Clock.laps.size + 1}")
                .addAction(0, "Pause", broadcast(ctx, "swpause", 0x7A21))
                .addAction(0, "Runde", broadcast(ctx, "swlap", 0x7A22))
            else b.setOngoing(false).setShowWhen(false).setContentText("Pausiert · " + Clock.fmtDuration(sw, tenths = true))
                .addAction(0, "Weiter", broadcast(ctx, "swstart", 0x7A23))
                .addAction(0, "Zurücksetzen", broadcast(ctx, "swreset", 0x7A24))
            runCatching { nm.notify("sw", 1, b.build()) }
        } else nm.cancel("sw", 1)
    }

    // ---------------------------------------------------------------- Schlafenszeit

    /** Next bedtime after [now] on one of the chosen days. */
    fun nextBed(now: LocalDateTime = LocalDateTime.now(), time: Int = Clock.bedTime, days: Set<Int> = Clock.bedDays): LocalDateTime? {
        if (days.isEmpty()) return null
        var d = now.toLocalDate()
        repeat(8) {
            val t = d.atTime(time / 60, time % 60)
            if (t.isAfter(now) && d.dayOfWeek.value in days) return t
            d = d.plusDays(1)
        }
        return null
    }

    private fun ms(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun scheduleBed(ctx: Context) {
        val am = am(ctx) ?: return
        val remind = broadcast(ctx, "bed:remind", 0x7A31)
        val start = broadcast(ctx, "bed:start", 0x7A32)
        am.cancel(remind); am.cancel(start)
        if (!Clock.bedOn) return
        val now = LocalDateTime.now()
        nextBed(now.plusMinutes(Clock.bedRemind.toLong()))?.let { bed -> exact(ctx, ms(bed.minusMinutes(Clock.bedRemind.toLong())), remind) }
        if (Clock.bedDnd) nextBed(now)?.let { exact(ctx, ms(it), start) }
    }

    fun bedRemindNow(ctx: Context) {
        channels(ctx)
        val bed = nextBed(LocalDateTime.now().minusMinutes(1)) ?: return
        val wake = Clock.alarm(Clock.wakeAlarm)?.let { Clock.next(it, bed) }
        val sleep = wake?.let { java.time.Duration.between(bed, it) }
        // the first appointment of the next morning and whether any alarm rings before it (picked together 8A)
        val day = if (bed.hour < 12) bed.toLocalDate() else bed.toLocalDate().plusDays(1)
        val first = (if (DirectBoot.locked(ctx)) null else runCatching { CalendarRepo.events(ctx, day, day.plusDays(1)) }.getOrNull()).orEmpty()
            .filter { !it.allDay && it.startDate == day && it.begin > System.currentTimeMillis() }.minByOrNull { it.begin }
        val firstT = first?.let { java.time.Instant.ofEpochMilli(it.begin).atZone(ZoneId.systemDefault()).toLocalDateTime() }
        val ringsBefore = firstT?.let { t -> Clock.alarms.mapNotNull { Clock.next(it, bed) }.filter { it.isBefore(t) }.minOrNull() }
        // before the first unlock nothing private can be read (re-check 1): no Sperre, no calendar
        val boot = DirectBoot.locked(ctx)
        val hide = boot || AppLock.hidesAll(ctx)
        val firstText = if (first != null && firstT != null) "Morgen ${hm(firstT)} " + (if (hide) "Termin" else first.title) else null
        val text = when {
            firstText != null && ringsBefore != null -> "$firstText · Wecker ${hm(ringsBefore)} an"
            wake != null && sleep != null -> "Wecker ${wake.toLocalTime().toString().take(5)} · ${sleep.toHours()} Std. ${sleep.toMinutesPart()} Min. Schlaf"
            else -> "Zeit, langsam zur Ruhe zu kommen"
        }
        val n = NotificationCompat.Builder(ctx, CH_BED)
            .look(com.multiapp.data.NotifLook.Kind.ALARM)
            .setContentTitle(if (Clock.bedRemind == 0) "Schlafenszeit" else "Schlafenszeit um ${bed.toLocalTime().toString().take(5)}")
            .setContentText(text)
            .setContentIntent(openPi(ctx, "tab:4", 0x7A04))
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify("bed", 1, n) }
        // no alarm before the first appointment: warn, with a one-tap alarm an hour before it
        if (firstText != null && firstT != null && ringsBefore == null) {
            val suggest = firstT.minusHours(1).let { if (it.isBefore(bed)) firstT.minusMinutes(30) else it }
            val code = (suggest.toLocalDate().toEpochDay() * 1440 + suggest.hour * 60 + suggest.minute)
            val w = NotificationCompat.Builder(ctx, CH_BED)
                .look(com.multiapp.data.NotifLook.Kind.ALARM)
                .setContentTitle("Kein Wecker vor deinem ersten Termin")
                .setContentText(firstText)
                .setContentIntent(openPi(ctx, "tab:0", 0x7A05))
                .setAutoCancel(true)
                .addAction(0, "Wecker ${hm(suggest)} stellen", broadcast(ctx, "setwake:$code", 0x7A06))
                .build()
            runCatching { NotificationManagerCompat.from(ctx).notify("bedwarn", 1, w) }
        }
    }

    private fun hm(t: LocalDateTime) = "%d:%02d".format(t.hour, t.minute)

    /** „Wecker 6:30 stellen“ from the bedtime warning: a one-time alarm at that minute ([code]: epochDay * 1440 + minute of day). */
    fun setWake(ctx: Context, code: Long) {
        val day = LocalDate.ofEpochDay(code / 1440)
        val m = (code % 1440).toInt()
        val a = Alarm(Clock.newId(), m / 60, m % 60, date = day.toEpochDay(), label = "Vor dem ersten Termin")
        Clock.upsert(ctx, a)
        NotificationManagerCompat.from(ctx).cancel("bedwarn", 1)
        com.multiapp.ui.toast(ctx, "Wecker ${a.time} gestellt")
    }

    /** Nicht stören on at bedtime (only alarms get through), off again after the wake-up alarm. */
    fun bedStart(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (!Clock.bedDnd || !nm.isNotificationPolicyAccessGranted) return
        if (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
            Clock.flags(ctx)?.edit()?.putBoolean("dndByUs", true)?.apply()
        }
        // ends with the wake-up alarm, or after 9 hours when there is none
        val wake = Clock.alarm(Clock.wakeAlarm)?.let { Clock.nextMillis(it) }
        exact(ctx, wake ?: (System.currentTimeMillis() + 9 * 3_600_000L), broadcast(ctx, "bed:end", 0x7A33))
    }

    fun bedEnd(ctx: Context) {
        val sp = Clock.flags(ctx) ?: return
        if (!sp.getBoolean("dndByUs", false)) return
        sp.edit().putBoolean("dndByUs", false).apply()
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.isNotificationPolicyAccessGranted && nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALARMS)
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
    }
}

/** Alarms going off, timers ending and the buttons in the clock notifications. */
class ClockReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val act = intent.action ?: return
        // awake until the ring service plays (released there, or after 60 s at the latest)
        if (act.startsWith("alarm:") || act.startsWith("timer:")) RingWake.hold(ctx)
        // before the first unlock after a restart only the Uhr's own file can be read (Store waits by itself)
        Store.load(ctx)
        Clock.load(ctx)
        val id = act.substringAfter(':', "").toLongOrNull() ?: 0L
        when (act.substringBefore(':')) {
            "alarm" -> {
                val a = Clock.alarm(id) ?: return
                if (!a.on) return
                RingService.start(ctx, "alarm", id)
                ClockAlarms.afterRing(ctx, a)
                NotificationManagerCompat.from(ctx).cancel("pre", id.toInt())
                if (Clock.wakeAlarm == id) ClockAlarms.bedEnd(ctx)
            }
            "pre" -> Clock.alarm(id)?.let { a ->
                val at = Clock.nextMillis(a) ?: return
                if (a.on && at - System.currentTimeMillis() <= 2 * 3_600_000L + 120_000L) ClockAlarms.showPre(ctx, a)
            }
            "skip" -> Clock.alarm(id)?.let { ClockAlarms.skipNext(ctx, it) }
            "setwake" -> ClockAlarms.setWake(ctx, act.substringAfter(':').toLongOrNull() ?: return)
            "timer" -> ClockAlarms.timerDone(ctx, id)
            "tpause" -> Clock.timers.firstOrNull { it.id == id }?.let { ClockAlarms.pauseTimer(ctx, it) }
            "tstart" -> Clock.timers.firstOrNull { it.id == id }?.let { ClockAlarms.startTimer(ctx, it) }
            "tadd" -> Clock.timers.firstOrNull { it.id == id }?.let { ClockAlarms.addMinute(ctx, it) }
            "treset" -> Clock.timers.firstOrNull { it.id == id }?.let { ClockAlarms.resetTimer(ctx, it) }
            "swpause" -> ClockAlarms.swPause(ctx)
            "swstart" -> ClockAlarms.swStart(ctx)
            "swlap" -> ClockAlarms.swLap(ctx)
            "swreset" -> ClockAlarms.swReset(ctx)
            "bed" -> when (act.substringAfter(':')) {
                "remind" -> { ClockAlarms.bedRemindNow(ctx); ClockAlarms.scheduleBed(ctx) }
                "start" -> { ClockAlarms.bedStart(ctx); ClockAlarms.scheduleBed(ctx) }
                "end" -> ClockAlarms.bedEnd(ctx)
            }
            // buttons of the ringing notification
            "ring" -> RingService.command(ctx, act.substringAfter(':'))
            // Fokus (features 12B) and „Bist du wach?“ (15A)
            "focus" -> Focus.onAction(ctx, act.substringAfter(':'))
            "awake" -> { RingWake.hold(ctx); ClockAlarms.awakeAsk(ctx, id) }
            "awake2" -> { RingWake.hold(ctx); ClockAlarms.awakeRing(ctx, id) }
            "awakeok" -> ClockAlarms.awakeOk(ctx, id)
        }
    }
}

/**
 * Plays the alarm or timer sound (as an alarm, so it rings on silent too), vibrates and shows the full-screen
 * page. Stops by itself after Clock.silenceMin minutes.
 */
class RingService : Service() {
    /** [kind]: alarm, timer, or task / event (a reminder set to „Wie ein Wecker erinnern“, features 13A); [again]: rung by „Bist du wach?“ */
    data class Ringing(val kind: String, val id: Long, val title: String, val sub: String, val since: Long, val again: Boolean = false) {
        val reminder get() = kind == "task" || kind == "event"
    }

    companion object {
        var current by mutableStateOf<Ringing?>(null)
            private set

        fun start(ctx: Context, kind: String, id: Long, again: Boolean = false) {
            val i = Intent(ctx, RingService::class.java).setAction("ring").putExtra("kind", kind).putExtra("id", id).putExtra("again", again)
            runCatching { if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i) }
        }

        /** snooze, dismiss or add1 for what rings now. [fromPage]: from the full-screen page, which shows „Guten Morgen“ itself. */
        fun command(ctx: Context, what: String, fromPage: Boolean = false) {
            val r = current
            if (r == null) {
                // the service is gone (e.g. the app was closed): do the change without it
                return
            }
            runCatching { ctx.startService(Intent(ctx, RingService::class.java).setAction(what).putExtra("fromPage", fromPage)) }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vib: Vibrator? = null
    private var focus: AudioFocusRequest? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Store.load(this); Clock.load(this)
        if (intent?.action != "ring") RingWake.release()
        when (intent?.action) {
            "ring" -> ring(intent.getStringExtra("kind") ?: "alarm", intent.getLongExtra("id", 0L), intent.getBooleanExtra("again", false))
            "snooze" -> current?.let { r -> if (r.kind == "alarm") ClockAlarms.snooze(this, r.id) else if (r.reminder) snoozeReminder(r); stopRing() } ?: stopIfIdle()
            "dismiss" -> current?.let { r ->
                if (r.kind == "timer") Clock.timers.firstOrNull { it.id == r.id }?.let { ClockAlarms.resetTimer(this, it) }
                else if (r.kind == "task") Store.tasks.firstOrNull { it.id == r.id }?.let { t ->
                    // „Erledigt“ on the ringing page of a task reminder
                    Store.upsertTask(t.copy(done = true, doneAt = System.currentTimeMillis())); Reminders.cancel(this, t); Store.flushSync()
                }
                else if (r.kind == "event") Unit
                else Clock.alarm(r.id)?.let { a ->
                    if (a.snoozeUntil != null) Clock.upsert(this, a.copy(snoozeUntil = null))
                    afterDismiss(a, intent?.getBooleanExtra("fromPage", false) == true)
                    // „Bist du wach?“ 3 minutes later (not again after the second ring)
                    if (a.awake && !r.again) ClockAlarms.awakeLater(this, a.id)
                }
                stopRing()
            } ?: stopIfIdle()
            "add1" -> current?.let { r ->
                if (r.kind == "timer") Clock.timers.firstOrNull { it.id == r.id }?.let { ClockAlarms.addMinute(this, it) }
                stopRing()
            } ?: stopIfIdle()
            else -> stopIfIdle()
        }
        return START_NOT_STICKY
    }

    private fun stopIfIdle() { if (current == null) { stopForegroundCompat(); stopSelf() } }

    /** A reminder ringing like an alarm, snoozed: back after the first snooze button's time (features 13A). */
    private fun snoozeReminder(r: Ringing) {
        TaskMore.ensure(this)
        Reminders.snoozeAt(this, r.kind, r.id, r.title, TaskMore.at(TaskMore.snooze.first()))
    }

    /** „Nach dem Ausschalten“ of the alarm (picked together 7): show the day or read it aloud. */
    private fun afterDismiss(a: Alarm, fromPage: Boolean) {
        when (a.after) {
            2 -> {
                // a moment later, so the alarm sound has stopped (this service is gone by then)
                val app = applicationContext
                Handler(Looper.getMainLooper()).postDelayed({
                    runCatching { app.startForegroundService(Intent(app, ReadService::class.java).setAction("day")) }
                }, 600)
            }
            1 -> if (!fromPage || (DirectBoot.locked(this) && !Clock.morningLocked)) {
                // switched off in the notification, or before the first unlock (re-check 1A): the day comes as a notification that opens the page
                val open = PendingIntent.getActivity(this, 0x7A44, Intent(this, AlarmActivity::class.java).putExtra("morning", true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val n = NotificationCompat.Builder(this, ClockAlarms.CH_BED)
                    .look(com.multiapp.data.NotifLook.Kind.ALARM)
                    .setContentTitle("Guten Morgen")
                    .setContentText("Dein Tag: Termine, Aufgaben und Gewohnheiten")
                    .setContentIntent(open).setAutoCancel(true)
                    .build()
                runCatching { NotificationManagerCompat.from(this).notify("morning", 1, n) }
            }
        }
    }

    private fun ring(kind: String, id: Long, again: Boolean = false) {
        // Something else still rings: it counts as dismissed (a timer) or snoozed (an alarm or reminder), the new one takes over
        current?.let { old -> if (old.kind == "alarm") ClockAlarms.snooze(this, old.id) else if (old.reminder) snoozeReminder(old)
            else Clock.timers.firstOrNull { it.id == old.id }?.let { ClockAlarms.resetTimer(this, it) } }
        stopSound()
        ClockAlarms.channels(this)
        val alarm = if (kind == "alarm") Clock.alarm(id) else null
        val timer = if (kind == "timer") Clock.timers.firstOrNull { it.id == id } else null
        // before the first unlock the Sperre can't be read: names stay hidden then
        val hide = DirectBoot.locked(this) || AppLock.hidesAll(this)
        val reminder = kind == "task" || kind == "event"
        val title = when {
            alarm != null -> if (alarm.label.isNotBlank() && !hide) alarm.label else "Wecker"
            timer != null -> if (timer.label.isNotBlank() && !hide) timer.label else "Timer"
            kind == "task" -> if (hide) "Aufgabe" else Store.tasks.firstOrNull { it.id == id }?.plainTitle ?: "Aufgabe"
            kind == "event" -> if (hide) "Termin" else LocalCal.find(id)?.title?.ifBlank { null } ?: "Termin"
            else -> "Wecker"
        }
        val sub = if (timer != null) "Zeit abgelaufen · " + Clock.fmtDuration(timer.total)
            else if (reminder) (if (kind == "task") "Erinnerung · " else "Termin · ") + java.time.LocalTime.now().toString().take(5)
            else java.time.LocalTime.now().toString().take(5)
        val r = Ringing(kind, id, title, sub, System.currentTimeMillis(), again)
        current = r

        val full = PendingIntent.getActivity(this, 0x7A40, Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, ClockAlarms.CH_ALARM)
            .look(if (kind == "timer") com.multiapp.data.NotifLook.Kind.TIMER else if (reminder) com.multiapp.data.NotifLook.Kind.REMINDER else com.multiapp.data.NotifLook.Kind.ALARM)
            .setContentTitle(title)
            .setContentText(sub)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .apply {
                if (kind == "alarm") {
                    addAction(0, "Schlummern", ClockAlarms.broadcast(this@RingService, "ring:snooze", 0x7A41))
                    // with a wake-up task „Aus“ only works on the ringing page (features 15A)
                    if ((alarm?.wake ?: 0) == 0) addAction(0, "Aus", ClockAlarms.broadcast(this@RingService, "ring:dismiss", 0x7A42))
                } else if (reminder) {
                    addAction(0, "Schlummern", ClockAlarms.broadcast(this@RingService, "ring:snooze", 0x7A41))
                    addAction(0, if (kind == "task") "Erledigt" else "Aus", ClockAlarms.broadcast(this@RingService, "ring:dismiss", 0x7A42))
                } else {
                    addAction(0, "+1 Min.", ClockAlarms.broadcast(this@RingService, "ring:add1", 0x7A43))
                    addAction(0, "Stopp", ClockAlarms.broadcast(this@RingService, "ring:dismiss", 0x7A42))
                }
            }
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(ClockAlarms.RING_ID, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(ClockAlarms.RING_ID, n)

        val sound = if (alarm != null) alarm.sound else if (reminder) null else Clock.timerSound
        val vibrate = alarm?.vibrate ?: (reminder || Clock.timerVibrate)
        val rise = alarm?.rise ?: false
        // awake while it rings (also when it only vibrates), then the short start lock of the receiver can go
        holdAwake()
        play(sound, rise)
        if (vibrate) vibrate()
        RingWake.release()
        if (Clock.silenceMin > 0) handler.postDelayed({ timeout() }, Clock.silenceMin * 60_000L)
    }

    private fun play(sound: String?, rise: Boolean) {
        if (sound == "") return
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        val am = getSystemService(AudioManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attrs).build().also { am?.requestAudioFocus(it) }
        }
        val uris = listOfNotNull(
            sound?.let { Uri.parse(it) },
            RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
        )
        for (u in uris) {
            val p = runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(attrs)
                    setWakeMode(applicationContext, android.os.PowerManager.PARTIAL_WAKE_LOCK)
                    setDataSource(this@RingService, u)
                    isLooping = true
                    prepare()
                }
            }.getOrNull() ?: continue
            player = p
            if (rise) {
                var v = 0.08f
                p.setVolume(v, v)
                val step = object : Runnable {
                    override fun run() {
                        v = (v + 0.05f).coerceAtMost(1f)
                        runCatching { player?.setVolume(v, v) }
                        if (v < 1f) handler.postDelayed(this, 3_000L)
                    }
                }
                handler.postDelayed(step, 3_000L)
            }
            p.start()
            return
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrate() {
        val v = if (Build.VERSION.SDK_INT >= 31) getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator else getSystemService(Vibrator::class.java)
        vib = v
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0)
        if (Build.VERSION.SDK_INT >= 33) v?.vibrate(effect, android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_ALARM))
        else v?.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
    }

    /** Rang too long without a tap: stops and leaves a note. */
    private fun timeout() {
        val r = current ?: return
        ClockAlarms.channels(this)
        val n = NotificationCompat.Builder(this, ClockAlarms.CH_MISSED)
            .look(com.multiapp.data.NotifLook.Kind.ALARM)
            .setContentTitle(if (r.kind == "alarm") "Verpasster Wecker" else if (r.reminder) "Verpasste Erinnerung" else "Verpasster Timer")
            .setContentText("${r.title} · ${java.time.Instant.ofEpochMilli(r.since).atZone(ZoneId.systemDefault()).toLocalTime().toString().take(5)}, nach ${Clock.silenceMin} Min. stumm geschaltet")
            .setContentIntent(ClockAlarms.openPi(this, if (r.kind == "timer") "tab:2" else "tab:0", 0x7A05))
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(this).notify("missed", r.id.toInt(), n) }
        if (r.kind == "timer") Clock.timers.firstOrNull { it.id == r.id }?.let { ClockAlarms.resetTimer(this, it) }
        stopRing()
    }

    private var awake: android.os.PowerManager.WakeLock? = null

    private fun holdAwake() {
        val pm = getSystemService(android.os.PowerManager::class.java) ?: return
        if (awake == null) awake = pm.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "multiapp:ringing").apply { setReferenceCounted(false) }
        val max = (if (Clock.silenceMin > 0) Clock.silenceMin else 60) * 60_000L + 60_000L
        runCatching { awake?.acquire(max) }
    }

    private fun stopSound() {
        handler.removeCallbacksAndMessages(null)
        runCatching { if (awake?.isHeld == true) awake?.release() }
        runCatching { player?.stop() }; runCatching { player?.release() }; player = null
        runCatching { vib?.cancel() }; vib = null
        if (Build.VERSION.SDK_INT >= 26) focus?.let { f -> getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(f) }
        focus = null
    }

    private fun stopRing() {
        stopSound()
        current = null
        stopForegroundCompat()
        stopSelf()
    }

    @Suppress("DEPRECATION")
    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else stopForeground(true)
    }

    override fun onDestroy() {
        stopSound()
        RingWake.release()
        current = null
        super.onDestroy()
    }
}
