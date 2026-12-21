package com.multiapp.data

import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import com.multiapp.R
import com.multiapp.ui.Accents
import com.multiapp.ui.Mod

/**
 * Own notification icons per kind, coloured (handling pick 11): the area's tile colour by default,
 * or the accent colour (Einstellungen › Aussehen › Farbe der Benachrichtigungen).
 */
object NotifLook {
    enum class Kind(val icon: Int, val area: Mod?, val own: Int = 0) {
        REMINDER(R.drawable.ic_n_bell, Mod.AUFGABEN),
        NOTE_REMINDER(R.drawable.ic_n_bell, Mod.NOTIZEN),
        EVENT(R.drawable.ic_n_bell, Mod.KALENDER),
        HABIT(R.drawable.ic_n_habit, Mod.AUFGABEN),
        ALARM(R.drawable.ic_n_alarm, Mod.UHR),
        TIMER(R.drawable.ic_n_timer, Mod.UHR),
        SLEEP(R.drawable.ic_n_sleep, Mod.UHR),
        READ(R.drawable.ic_n_read, null, 0xFF00897B.toInt()),
        MUSIC(R.drawable.ic_n_music, Mod.MUSIK),
        COPY(R.drawable.ic_n_copy, Mod.DATEIEN),
        DOWNLOAD(R.drawable.ic_n_download, Mod.EINSTELLUNGEN),
        BACKUP(R.drawable.ic_n_backup, Mod.EINSTELLUNGEN),
        TRANSFER(R.drawable.ic_n_transfer, Mod.DATEIEN),
    }

    /** The colour for [k]: the tile colour (as set in Aussehen) or the accent. */
    fun color(k: Kind): Int {
        if (Store.look.notifColor == 1) return accent()
        val area = k.area ?: return k.own
        Store.look.tileColors[area.name]?.let { return it }
        return area.color.toArgb()
    }

    private fun accent(): Int {
        val s = Store.settings
        return if (s.accent == Accents.size) s.customAccent else Accents.getOrElse(s.accent) { Accents[0] }.second.toArgb()
    }

    /** Small icon and colour for a notification of kind [k]. */
    fun NotificationCompat.Builder.look(k: Kind): NotificationCompat.Builder = setSmallIcon(k.icon).setColor(color(k))
}
