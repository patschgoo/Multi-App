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
import com.multiapp.R
import com.multiapp.data.Widgets
import java.io.File

/**
 * Shortcuts when holding the app icon (Zusammenspiel 10A: chosen in Einstellungen › Startseite, Aufgabe, Notiz, Termin and
 * Timer at first) and a home screen widget with three scan buttons (Docs+, p6 item 10). Dynamic shortcuts, so they follow
 * whichever app icon is chosen.
 */
object ScanShortcuts {
    private fun intent(ctx: Context, open: String, action: String?): Intent =
        com.multiapp.data.AreaWin.intent(ctx, open, action).also { if (it.action == null) it.action = Intent.ACTION_VIEW }

    /** One entry that can be held on the app icon (Zusammenspiel 10A). */
    class Entry(val key: String, val short: String, val long: String, val icon: Int, val open: String, val action: String?)

    /** Everything the app icon can offer, in the default order. */
    val entries = listOf(
        Entry("task", "Aufgabe", "Neue Aufgabe", R.drawable.ic_shortcut_task, "AUFGABEN", "new"),
        Entry("note", "Notiz", "Neue Notiz", R.drawable.ic_shortcut_note, "NOTIZEN", "new"),
        Entry("event", "Termin", "Neuer Termin", R.drawable.ic_shortcut_event, "KALENDER", "new"),
        Entry("timer", "Timer", "Timer wie zuletzt starten", R.drawable.ic_shortcut_timer, "UHR", "lasttimer"),
        Entry("scan", "Scannen", "Dokument scannen", R.drawable.ic_shortcut_scan, "DATEIEN", "scan"),
        Entry("alarm", "Wecker", "Neuer Wecker", R.drawable.ic_shortcut_alarm, "UHR", "newalarm"),
        Entry("qr", "QR-Code", "QR-Code scannen", R.drawable.ic_shortcut_qr, "QR", null),
        Entry("scantext", "Scan zu Text", "Scan zu Text", R.drawable.ic_shortcut_text, "DATEIEN", "scantext"),
        Entry("lastscan", "Letzter Scan", "Letzten Scan öffnen", R.drawable.ic_shortcut_last, "DATEIEN", "lastscan"),
    )

    /** Launchers show about four; more than that are cut off by most of them. */
    const val MAX = 4
    private val DEFAULT = listOf("task", "note", "event", "timer")

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("scan_shortcuts", Context.MODE_PRIVATE)

    /** The keys shown on the app icon, in order. */
    fun shown(ctx: Context): List<String> =
        prefs(ctx).getString("shown", null)?.split(',')?.filter { k -> entries.any { it.key == k } }?.take(MAX) ?: DEFAULT

    fun setShown(ctx: Context, keys: List<String>) {
        prefs(ctx).edit().putString("shown", keys.distinct().take(MAX).joinToString(",")).apply()
        val app = ctx.applicationContext
        Thread { runCatching { publish(app) } }.start()
    }

    /** Called when the app starts; cheap, and keeps the shortcuts after an icon change. */
    fun publish(ctx: Context) {
        val sm = ctx.getSystemService(ShortcutManager::class.java) ?: return
        val want = shown(ctx)
        // Only when something changed: after an update, a change of the chosen entries, or when they are gone
        val sig = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime }.getOrDefault(0L) + if (com.multiapp.data.Tr.en) 1 else 0
        val sp = prefs(ctx)
        // on Multi-App's own symbol, not on one of the areas' (AreaIcons); „2“: they open the areas' own windows
        val on = com.multiapp.data.AppIcons.current(ctx)
        val shownNow = "2|${on.shortClassName}|" + want.joinToString(",")
        val have = runCatching { sm.dynamicShortcuts.map { it.id } }.getOrDefault(emptyList())
        if (sp.getLong("sig", -1L) == sig && have.toSet() == want.toSet() && sp.getString("published", null) == shownNow) return
        val list = want.mapIndexedNotNull { rank, k ->
            val e = entries.firstOrNull { it.key == k } ?: return@mapIndexedNotNull null
            ShortcutInfo.Builder(ctx, e.key).setActivity(on).setShortLabel(e.short).setLongLabel(e.long)
                .setIcon(Icon.createWithResource(ctx, e.icon)).setIntent(intent(ctx, e.open, e.action)).setRank(rank).build()
        }
        runCatching { sm.setDynamicShortcuts(list) }.onSuccess { sp.edit().putLong("sig", sig).putString("published", shownNow).apply() }
    }

    /**
     * The widget's three buttons (notes pick 3A): „Symbole“ (default) shows the last scan as a small picture on its button,
     * „Text“ only the words. Chosen per widget (hold the widget › Einstellungen).
     */
    fun views(ctx: Context, id: Int = 0): RemoteViews {
        val v = Widgets.rv(ctx, R.layout.widget_scan)
        val text = com.multiapp.data.WCfg.int(ctx, id, "scanlook", 0) == 1
        v.setOnClickPendingIntent(R.id.scan_new, Widgets.open(ctx, 71, "DATEIEN", "scan"))
        v.setOnClickPendingIntent(R.id.scan_text, Widgets.open(ctx, 72, "DATEIEN", "scantext"))
        v.setOnClickPendingIntent(R.id.scan_last, Widgets.open(ctx, 73, "DATEIEN", "lastscan"))
        v.setOnClickPendingIntent(R.id.scan_pic, Widgets.open(ctx, 73, "DATEIEN", "lastscan"))
        if (text) {
            listOf(R.id.scan_new, R.id.scan_text, R.id.scan_last).forEach { v.setTextViewCompoundDrawables(it, 0, 0, 0, 0) }
        } else {
            // no picture of a paper on the home screen while the whole app is locked
            val pic = if (com.multiapp.data.AppLock.hidesAll(ctx)) null else runCatching { lastPicture(ctx) }.getOrNull()
            if (pic != null) {
                v.setImageViewBitmap(R.id.scan_pic, pic)
                v.setViewVisibility(R.id.scan_pic, android.view.View.VISIBLE)
                v.setViewVisibility(R.id.scan_last, android.view.View.GONE)
            }
        }
        return Widgets.styled(ctx, v, listOf(R.id.scan_new to 13f, R.id.scan_text to 13f, R.id.scan_last to 13f) to 0,
            chips = listOf(R.id.scan_new, R.id.scan_text, R.id.scan_last))
    }

    /** A small picture of the last scan (first page of a PDF), or null when there is none. */
    private fun lastPicture(ctx: Context): android.graphics.Bitmap? {
        val last = ScanStore.last(ctx) ?: return null
        val size = android.util.Size(240, 240)
        if (last.startsWith("content://")) return ctx.contentResolver.loadThumbnail(Uri.parse(last), size, null)
        val f = File(last)
        if (!f.isFile) return null
        if (f.name.endsWith(".pdf", true)) {
            android.os.ParcelFileDescriptor.open(f, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                android.graphics.pdf.PdfRenderer(pfd).use { r ->
                    if (r.pageCount == 0) return null
                    r.openPage(0).use { pg ->
                        val w = 200; val h = (w * pg.height / pg.width.coerceAtLeast(1)).coerceIn(50, 320)
                        val b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
                        b.eraseColor(android.graphics.Color.WHITE)
                        pg.render(b, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        return b
                    }
                }
            }
        }
        return android.media.ThumbnailUtils.createImageThumbnail(f, size, null)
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
    override fun onDeleted(ctx: Context, ids: IntArray) = com.multiapp.data.WCfg.forget(ctx, ids)
}
