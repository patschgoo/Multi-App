package com.multiapp.data

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.multiapp.MainActivity

/** Quick settings tiles: each opens one part of the app from the notification shade. */
abstract class QuickTile(private val module: String, private val action: String?, private val code: Int) : TileService() {
    override fun onStartListening() {
        qsTile?.apply { state = Tile.STATE_INACTIVE; updateTile() }
    }

    override fun onClick() {
        if (isLocked) unlockAndRun { open() } else open()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open() {
        val i = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("open", module)
        if (action != null) i.putExtra("action", action)
        com.multiapp.data.OwnIntents.sign(this, i)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(i)
        }
    }
}

class NoteTile : QuickTile("NOTIZEN", "new", 41)
class TaskTile : QuickTile("AUFGABEN", "new", 42)
class CalcTile : QuickTile("RECHNER", null, 43)
class ScanTile : QuickTile("DATEIEN", "scan", 44)
class QrTile : QuickTile("QR", null, 45)

/**
 * „Sprechen“: one sentence becomes an Aufgabe, Termin or Notiz (Einstellungen › Sprache und Vorlesen).
 * Android always lists the tile; while the switch is off it is greyed out and says so.
 */
class SpeakTile : TileService() {
    override fun onStartListening() {
        Voice.load(this)
        qsTile?.apply {
            state = if (Voice.speakTile) Tile.STATE_INACTIVE else Tile.STATE_UNAVAILABLE
            if (Build.VERSION.SDK_INT >= 29) subtitle = if (Voice.speakTile) null else "Aus"
            updateTile()
        }
    }

    override fun onClick() {
        Voice.load(this)
        if (!Voice.speakTile) return
        if (isLocked) unlockAndRun { open() } else open()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open() {
        val i = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("open", "SPEAK")
        OwnIntents.sign(this, i)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 46, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(i)
        }
    }
}

/**
 * „PC-Zugriff“ (FTP) and „WLAN-Übertragung“ (browser) as switches in the quick settings (Zusammenspiel 10A).
 * On shows the address; when Android doesn't let the server start from the shade, the Netzwerk page opens instead.
 */
abstract class ServerTile(private val ftp: Boolean, private val code: Int) : TileService() {
    private fun on() = if (ftp) com.multiapp.data.net.ShareService.ftpOn else com.multiapp.data.net.ShareService.webOn

    override fun onStartListening() = show()

    private fun show() {
        qsTile?.apply {
            state = if (on()) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= 29) subtitle = if (on()) {
                com.multiapp.data.net.ShareService.ip?.let { "An · $it" } ?: "An"
            } else "Aus"
            updateTile()
        }
    }

    override fun onClick() {
        if (isLocked) unlockAndRun { toggle() } else toggle()
    }

    private fun toggle() {
        val s = com.multiapp.data.net.ShareService
        val want = !on()
        val ok = runCatching { if (ftp) s.set(this, want, s.webOn) else s.set(this, s.ftpOn, want) }.isSuccess
        if (!ok || (want && s.wifiIp(this) == null)) openNet() else show()
        // the server needs a moment; the tile shows its state again shortly after
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ runCatching { show() } }, 800)
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openNet() {
        val i = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("open", "DATEIEN").putExtra("action", "net")
        OwnIntents.sign(this, i)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(i)
        }
    }
}

class FtpTile : ServerTile(true, 47)
class WebTile : ServerTile(false, 48)

/** „Timer“: starts the length used last at once (Zusammenspiel 10A); the tile says which. */
class TimerTile : TileService() {
    override fun onStartListening() {
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            val ms = ClockAlarms.lastTimer(this@TimerTile)
            if (Build.VERSION.SDK_INT >= 29) subtitle = Clock.fmtDuration(ms)
            updateTile()
        }
    }

    override fun onClick() {
        val ms = ClockAlarms.startLastTimer(this)
        android.widget.Toast.makeText(this, "Timer ${Clock.fmtDuration(ms)} läuft", android.widget.Toast.LENGTH_SHORT).show()
    }
}
