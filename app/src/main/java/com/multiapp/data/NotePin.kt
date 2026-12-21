package com.multiapp.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.multiapp.MainActivity
import com.multiapp.data.NotifLook.look

/**
 * Note ⋮ › „In Statusleiste anheften“ (features 3A): the note stays as a quiet notification and follows every change.
 * Which notes are pinned is kept on this phone only; after a restart they come back.
 */
object NotePin {
    private const val PREFS = "note_pins"
    private const val CH = "pinned_notes"
    const val UNPIN = "com.multiapp.NOTE_UNPIN"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun ids(ctx: Context): Set<Long> = prefs(ctx).getStringSet("ids", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
    fun isPinned(ctx: Context, id: Long) = id in ids(ctx)

    fun set(ctx: Context, n: Note, on: Boolean) {
        val now = if (on) ids(ctx) + n.id else ids(ctx) - n.id
        prefs(ctx).edit().putStringSet("ids", now.map { it.toString() }.toSet()).apply()
        if (on) post(ctx, n) else cancel(ctx, n.id)
    }

    /** After a restore (re-check 20A): the pinned notes of the backup come back into the status bar. */
    fun restore(ctx: Context, more: Set<Long>) {
        if (more.isEmpty()) return
        prefs(ctx).edit().putStringSet("ids", (ids(ctx) + more).map { it.toString() }.toSet()).apply()
        refresh(ctx)
    }

    private fun nid(id: Long) = 0x6E000000 + (id % 100_000).toInt().let { if (it < 0) -it else it }

    fun cancel(ctx: Context, id: Long) { runCatching { NotificationManagerCompat.from(ctx).cancel(nid(id)) } }

    /** Shows every pinned note again as it is now (after a change, at start, after a restart). */
    fun refresh(ctx: Context) {
        val ids = ids(ctx)
        if (ids.isEmpty()) return
        val gone = mutableSetOf<Long>()
        ids.forEach { id ->
            val n = Store.notes.firstOrNull { it.id == id }
            if (n == null || n.locked) { gone += id; cancel(ctx, id) } else post(ctx, n)
        }
        if (gone.isNotEmpty() && Store.notes.isNotEmpty())
            prefs(ctx).edit().putStringSet("ids", (ids - gone).map { it.toString() }.toSet()).apply()
    }

    private fun post(ctx: Context, n: Note) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CH, "Angeheftete Notizen", NotificationManager.IMPORTANCE_LOW))
        val hidden = AppLock.hidesNotes(ctx)
        val text = when {
            hidden -> "Gesperrt – zum Öffnen tippen"
            n.checklist -> n.items.joinToString("\n") { (if (it.done) "☑ " else "☐ ") + it.title }
            else -> n.body
        }
        val open = PendingIntent.getActivity(ctx, nid(n.id), OwnIntents.sign(ctx, Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("open", "NOTIZEN").putExtra("action", "open:${n.id}")
            .setData(android.net.Uri.parse("multiapp://notepin/${n.id}"))), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val unpin = PendingIntent.getBroadcast(ctx, nid(n.id), Intent(ctx, NotePinReceiver::class.java).setAction(UNPIN).putExtra("id", n.id)
            .setData(android.net.Uri.parse("multiapp://notepin/${n.id}")), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(ctx, CH)
            .look(NotifLook.Kind.NOTE_REMINDER)
            .setContentTitle(if (hidden) "Notiz" else n.displayTitle)
            .setContentText(text.lineSequence().firstOrNull { it.isNotBlank() } ?: "")
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setShowWhen(false)
            .setContentIntent(open)
            .addAction(0, "Lösen", unpin)
        runCatching { NotificationManagerCompat.from(ctx).notify(nid(n.id), b.build()) }
    }
}

class NotePinReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != NotePin.UNPIN) return
        val id = intent.getLongExtra("id", 0L)
        Store.load(ctx)
        val n = Store.notes.firstOrNull { it.id == id }
        if (n != null) NotePin.set(ctx, n, false) else NotePin.cancel(ctx, id)
    }
}
