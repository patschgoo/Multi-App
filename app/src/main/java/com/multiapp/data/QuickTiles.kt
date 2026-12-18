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
