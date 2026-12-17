package com.multiapp.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.multiapp.MainActivity

object Reminders {
    private const val CHANNEL = "reminders"

    private fun pi(ctx: Context, t: Task): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).putExtra("id", t.id).putExtra("title", t.title)
        return PendingIntent.getBroadcast(ctx, (t.id % Int.MAX_VALUE).toInt(), i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun schedule(ctx: Context, t: Task) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(pi(ctx, t))
        val at = t.reminder ?: return
        if (t.done || at < System.currentTimeMillis()) return
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(ctx, t))
    }

    fun cancel(ctx: Context, t: Task) {
        ctx.getSystemService(AlarmManager::class.java)?.cancel(pi(ctx, t))
    }

    fun show(ctx: Context, id: Long, title: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Erinnerungen", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).putExtra("open", "AUFGABEN"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText("Erinnerung aus deinen Aufgaben")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify((id % Int.MAX_VALUE).toInt(), n) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Reminders.show(ctx, intent.getLongExtra("id", 0), intent.getStringExtra("title") ?: "Aufgabe")
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        Store.load(ctx)
        Store.tasks.filter { it.reminder != null && !it.done }.forEach { Reminders.schedule(ctx, it) }
    }
}
