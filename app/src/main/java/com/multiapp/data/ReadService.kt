package com.multiapp.data

import com.multiapp.data.NotifLook.look
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.multiapp.MainActivity
import java.time.LocalDate
import java.time.ZoneId

/**
 * Keeps reading aloud with the screen off: a quiet notification with Zurück / Pause / Weiter / Stopp,
 * tied to [Speaker]'s media session so the lock screen and headset buttons control it too.
 * Action "day" (the 🔊 in „Plane deinen Tag“) reads the Heute card.
 */
class ReadService : Service() {
    companion object {
        const val ID = 0x3A5
        const val CH = "read"

        private fun pi(ctx: Context, action: String, code: Int) = PendingIntent.getService(ctx, code,
            Intent(ctx, ReadService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        fun channel(ctx: Context) {
            ctx.getSystemService(NotificationManager::class.java)
                ?.createNotificationChannel(NotificationChannel(CH, "Vorlesen", NotificationManager.IMPORTANCE_LOW))
        }

        fun note(ctx: Context): Notification {
            val open = PendingIntent.getActivity(ctx, 0x3A6, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val on = Speaker.playing
            val n = Speaker.pieces.size
            return NotificationCompat.Builder(ctx, CH)
                .look(com.multiapp.data.NotifLook.Kind.READ)
                .setContentTitle(Speaker.title.ifBlank { "Vorlesen" })
                .setContentText(if (n == 0) "Vorlesen …" else "Satz ${Speaker.index + 1} von $n")
                .setOngoing(on).setOnlyAlertOnce(true).setSilent(true).setContentIntent(open)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .addAction(android.R.drawable.ic_media_previous, "Zurück", pi(ctx, "prev", 1))
                .addAction(if (on) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play, if (on) "Pause" else "Weiter lesen", pi(ctx, "toggle", 2))
                .addAction(android.R.drawable.ic_media_next, "Weiter", pi(ctx, "next", 3))
                .addAction(0, "Stopp", pi(ctx, "stop", 4))
                .setStyle(androidx.media.app.NotificationCompat.MediaStyle().setShowActionsInCompactView(0, 1, 2)
                    .also { st -> Speaker.session?.sessionToken?.let { st.setMediaSession(it) } })
                .build()
        }

        /** New state in the notification (the service is already in the foreground). */
        fun update(ctx: Context) {
            if (!Speaker.active) return
            runCatching { NotificationManagerCompat.from(ctx).notify(ID, note(ctx)) }
        }
    }

    private val main = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") { Speaker.stop(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY }
        // Android needs startForeground soon after startForegroundService, even when there is nothing left to read.
        channel(this)
        startForeground(ID, note(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        when (intent?.action) {
            "toggle" -> Speaker.toggle()
            "next" -> Speaker.next()
            "prev" -> Speaker.previous()
            "day" -> { readDay(); return START_NOT_STICKY }
        }
        if (!Speaker.active) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY }
        startForeground(ID, note(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        return START_NOT_STICKY
    }

    /** The 🔊 in the morning notification: the Heute card read aloud (the calendar is read off the main thread). */
    private fun readDay() {
        val ctx = applicationContext
        Store.load(ctx); Voice.load(ctx)
        Thread {
            val text = runCatching { DayRead.text(ctx) }.getOrNull()
            main.post {
                if (text == null) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return@post }
                Speaker.read(ctx, text, "Dein Tag", "day", fromService = true)
                if (!Speaker.active) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() } else update(ctx)
            }
        }.start()
    }

    override fun onDestroy() {
        super.onDestroy()
        // swiped away from recent apps or stopped by the system: stop reading too
        if (Speaker.active) Speaker.stop(keepService = true)
    }
}

/** Gathers what the Heute card shows and turns it into the spoken text ([DaySummary]). */
object DayRead {
    /** Text for the card's own data (the start page already has the Termine and the countdown). */
    fun text(ctx: Context, events: List<Ev>, countdown: List<Countdown.Item>): String {
        val s = Store.settings
        val zone = ZoneId.systemDefault()
        return DaySummary.text(DaySummary.Input(
            date = LocalDate.now(),
            order = Store.look.cardOrder,
            showCountdown = s.cardCountdown, showEvents = s.cardEvents, showTasks = s.cardTasks,
            events = events.map { e ->
                val t = java.time.Instant.ofEpochMilli(e.begin).atZone(zone).toLocalTime()
                DaySummary.Event(e.title, e.allDay, t.hour, t.minute)
            },
            tasks = Store.tasks.filter { it.forToday && !it.done }.sortedByDescending { it.important }.map { it.title },
            countdown = if (s.cardCountdown) countdown.map { DaySummary.Count(it.ev.title, it.label) } else emptyList(),
            calendarMissing = !CalendarRepo.canRead(ctx) && events.isEmpty() && !CalendarRepo.offlineOnly(ctx),
        ))
    }

    /** Reads the calendar itself: not on the main thread. With Sperre „Ganze App“ nothing personal is said. */
    fun text(ctx: Context): String {
        if (AppLock.hidesAll(ctx)) return "Multi-App ist gesperrt. Öffne die App, um deinen Tag zu hören."
        return textInApp(ctx)
    }

    /** As [text], for the open (unlocked) app. Not on the main thread. */
    fun textInApp(ctx: Context): String {
        val today = LocalDate.now()
        val events = runCatching { CalendarRepo.events(ctx, today, today.plusDays(1)) }.getOrDefault(emptyList())
        val s = Store.settings
        val cd = if (!s.cardCountdown) emptyList() else runCatching { Countdown.items(ctx, s.countdownIds) }.getOrDefault(emptyList())
        return text(ctx, events, cd)
    }

    private const val PREFS = "voice"

    /** „Beim ersten Öffnen am Morgen vorlesen“: due now? (on, morning, not yet today, phone not silent) */
    fun autoDue(ctx: Context): Boolean {
        if (!Voice.dayAuto || Speaker.active) return false
        val now = java.time.LocalTime.now()
        if (now.hour < 4 || now.hour >= 12) return false
        val last = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("dayAutoDay", -1)
        if (last == LocalDate.now().toEpochDay()) return false
        return !Speaker.quiet(ctx)
    }

    fun markAuto(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("dayAutoDay", LocalDate.now().toEpochDay()).apply()
    }
}
