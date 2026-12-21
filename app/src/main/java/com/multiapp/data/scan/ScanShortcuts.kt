package com.multiapp.data.scan

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.widget.RemoteViews
import com.multiapp.MainActivity
import com.multiapp.R
import com.multiapp.data.OwnIntents
import com.multiapp.data.Widgets
import java.io.File

/**
 * From Docs+ (p6 item 10): shortcuts when holding the app icon (Scannen, Scan zu Text, Letzter Scan, QR-Code)
 * and a home screen widget with three buttons. Dynamic shortcuts, so they follow whichever app icon is chosen.
 */
object ScanShortcuts {
    private fun intent(ctx: Context, open: String, action: String?): Intent =
        Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_VIEW)
            .putExtra("open", open).also { if (action != null) it.putExtra("action", action) }
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .let { OwnIntents.sign(ctx, it) }

    /** Called when the app starts; cheap, and keeps the shortcuts after an icon change. */
    fun publish(ctx: Context) {
        val sm = ctx.getSystemService(ShortcutManager::class.java) ?: return
        // Only when something changed: the shortcuts are fixed per app version, so after an update or when they are gone
        val sig = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        val sp = ctx.getSharedPreferences("scan_shortcuts", Context.MODE_PRIVATE)
        val have = runCatching { sm.dynamicShortcuts.map { it.id }.toSet() }.getOrDefault(emptySet())
        if (sp.getLong("sig", -1L) == sig && have == setOf("scan", "scantext", "lastscan", "qr")) return
        fun sc(id: String, short: String, long: String, icon: Int, open: String, action: String?, rank: Int) =
            ShortcutInfo.Builder(ctx, id).setShortLabel(short).setLongLabel(long)
                .setIcon(Icon.createWithResource(ctx, icon)).setIntent(intent(ctx, open, action)).setRank(rank).build()
        val list = listOf(
            sc("scan", "Scannen", "Dokument scannen", R.drawable.ic_shortcut_scan, "DATEIEN", "scan", 0),
            sc("scantext", "Scan zu Text", "Scan zu Text", R.drawable.ic_shortcut_text, "DATEIEN", "scantext", 1),
            sc("lastscan", "Letzter Scan", "Letzten Scan öffnen", R.drawable.ic_shortcut_last, "DATEIEN", "lastscan", 2),
            sc("qr", "QR-Code", "QR-Code scannen", R.drawable.ic_shortcut_qr, "QR", null, 3),
        )
        runCatching { sm.setDynamicShortcuts(list) }.onSuccess { sp.edit().putLong("sig", sig).apply() }
    }

    /** The widget's three buttons. */
    fun views(ctx: Context): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.widget_scan)
        v.setOnClickPendingIntent(R.id.scan_new, Widgets.open(ctx, 71, "DATEIEN", "scan"))
        v.setOnClickPendingIntent(R.id.scan_text, Widgets.open(ctx, 72, "DATEIEN", "scantext"))
        v.setOnClickPendingIntent(R.id.scan_last, Widgets.open(ctx, 73, "DATEIEN", "lastscan"))
        return Widgets.styled(ctx, v, listOf(R.id.scan_new to 13f, R.id.scan_text to 13f, R.id.scan_last to 13f) to 0,
            chips = listOf(R.id.scan_new, R.id.scan_text, R.id.scan_last))
    }

    /**
     * "Letzter Scan": a file is opened in Multi-App ([onFile]); a scan saved through Android's folder access opens in
     * the app Android picks. Says so when there is none yet.
     */
    fun openLast(ctx: Context, onFile: (File) -> Unit) {
        val last = ScanStore.last(ctx)
        when {
            last == null -> com.multiapp.ui.toast(ctx, "Noch kein Scan gespeichert")
            last.startsWith("content://") -> runCatching {
                val u = Uri.parse(last)
                ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, ctx.contentResolver.getType(u))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { com.multiapp.ui.toast(ctx, "Der letzte Scan ist nicht mehr da") }
            File(last).isFile -> onFile(File(last))
            else -> com.multiapp.ui.toast(ctx, "Der letzte Scan ist nicht mehr da")
        }
    }
}

class ScanWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.updateAsync(this, ctx, m, ScanWidget::class.java, ids)
}
