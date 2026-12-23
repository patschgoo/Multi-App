package com.multiapp.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.Build
import android.widget.RemoteViews
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import com.multiapp.R
import com.multiapp.ui.Mod
import com.multiapp.ui.symbol
import com.multiapp.ui.tint

/**
 * A small 1 × 1 widget for every app of the start page (picked 2026-12-22: looks A, B, D ★D; dark or light as the app
 * or fixed; a tap opens the app or starts something). Symbol and colour are the ones of the start page's tile.
 */
object AppTiles {
    /** The widgets in the start page's order. */
    val mods: Map<Class<*>, Mod> = linkedMapOf(
        TasksAppTile::class.java to Mod.AUFGABEN, NotesAppTile::class.java to Mod.NOTIZEN, CalendarAppTile::class.java to Mod.KALENDER,
        ClockAppTile::class.java to Mod.UHR, CalcAppTile::class.java to Mod.RECHNER, FilesAppTile::class.java to Mod.DATEIEN,
        SafeAppTile::class.java to Mod.TRESOR, GalleryAppTile::class.java to Mod.GALERIE, LibraryAppTile::class.java to Mod.BIBLIOTHEK,
        MusicAppTile::class.java to Mod.MUSIK, ArchiveAppTile::class.java to Mod.ARCHIVE, ToolsAppTile::class.java to Mod.WERKZEUGE,
        AppsAppTile::class.java to Mod.APPS, HabitsAppTile::class.java to Mod.GEWOHNHEITEN, SettingsAppTile::class.java to Mod.EINSTELLUNGEN,
    )
    val classes: List<Class<*>> = mods.keys.toList() + ToolTiles.classes

    const val BELOW = 0
    const val INSIDE = 1
    const val ROUND = 2

    /** the Downloads folder of the phone, put in when the button is made */
    private const val DOWNLOADS = "downloads"

    /** What a tap can start instead of opening the app: [open] and [action] as in MainActivity.handle; „toggle“ of Musik goes to the player. */
    class Tap(val key: String, val label: String, val open: String, val action: String?)

    fun taps(m: Mod): List<Tap> = when (m) {
        Mod.AUFGABEN -> listOf(Tap("new", "Neue Aufgabe", m.name, "new"), Tap("plan", "Mein Tag planen", m.name, "plan"), Tap("habits", "Gewohnheiten", m.name, "habits"))
        Mod.NOTIZEN -> listOf(Tap("new", "Neue Notiz", m.name, "new"), Tap("check", "Neue Checkliste", m.name, "newcheck"), Tap("photo", "Foto-Notiz", m.name, "photo"))
        Mod.KALENDER -> listOf(Tap("new", "Neuer Termin", m.name, "new"))
        Mod.UHR -> listOf(Tap("alarm", "Neuer Wecker", m.name, "newalarm"), Tap("timer", "Neuer Timer", m.name, "newtimer"), Tap("last", "Timer wie zuletzt starten", m.name, "lasttimer"))
        Mod.DATEIEN -> listOf(Tap("down", "Downloads", m.name, DOWNLOADS), Tap("scan", "Dokument scannen", m.name, "scan"),
            Tap("net", "Netzwerk", m.name, "net"), Tap("bin", "Papierkorb", m.name, "trash"))
        Mod.BIBLIOTHEK -> listOf(Tap("read", "Weiterlesen", m.name, "continue"))
        Mod.MUSIK -> listOf(Tap("play", "Abspielen und Pause", m.name, "toggle"))
        Mod.WERKZEUGE -> listOf(Tap("scan", "Dokument scannen", Mod.DATEIEN.name, "scan"), Tap("qr", "QR-Code scannen", "QR", null),
            Tap("pdf", "PDF", m.name, "pdf"), Tap("rec", "Aufnahme starten", m.name, "aufnahmen:rec"))
        Mod.GEWOHNHEITEN -> listOf(Tap("new", "Neue Gewohnheit", m.name, "new"))
        Mod.EINSTELLUNGEN -> listOf(Tap("backup", "Sicherung", m.name, "set:backup"), Tap("look", "Aussehen", m.name, "set:look"))
        else -> emptyList()
    }

    /** The look of one widget: its own, else the one of Einstellungen › Widgets. */
    fun lookOf(ctx: Context, id: Int): Int = WCfg.int(ctx, id, "tl.look", -1).takeIf { id > 0 && it in 0..2 } ?: Store.look.wTile

    /** null = follows the phone's dark mode (the app does too), so both colours are handed over. */
    private fun dark(): Boolean? = when (Store.look.wTileTheme) {
        1 -> false
        2 -> true
        else -> when (Store.settings.themeMode) { 1 -> false; 2 -> true; else -> null }
    }

    /** Tile and symbol colour from the tile's [tint]. */
    internal fun colors(tint: Int, dark: Boolean, round: Boolean): Pair<Int, Int> {
        val bg = if (round) (if (dark) 0xFF12131A.toInt() else 0xFFFFFFFF.toInt()) else if (dark) ColorMath.tone(tint, .17f, .6f) else ColorMath.tone(tint, .90f)
        // grey tiles stay grey; the symbol always reads on its tile
        return bg to if (dark) ColorMath.readableTone(tint, .74f, bg, darker = false, satMul = .8f) else ColorMath.readableTone(tint, .32f, bg)
    }

    fun views(ctx: Context, c: Class<*>, id: Int, look: Int = lookOf(ctx, id), tap: String? = WCfg.str(ctx, id, "tl.tap"),
              tool: String? = WCfg.str(ctx, id, "tl.tool")): RemoteViews {
        // an app of the start page, or one tool of Werkzeuge
        val m = mods[c]
        val one = if (m == null) ToolTiles.tool(c, tool) else null
        val title = m?.title ?: one!!.title
        val v = RemoteViews(ctx.packageName, if (look == INSIDE) R.layout.widget_app_in else R.layout.widget_app)
        if (look != INSIDE) v.setImageViewResource(R.id.tile, if (look == ROUND) R.drawable.widget_tile_round else R.drawable.widget_tile_square)
        v.setInt(R.id.tile, "setImageAlpha", if (look == ROUND) 0xA8 else 0xFF)
        val t = (m?.tint() ?: one!!.color).toArgb()
        val night = dark()
        fun set(d: Boolean) {
            val (bg, fg) = colors(t, d, look == ROUND)
            v.setInt(R.id.tile, "setColorFilter", bg); v.setInt(R.id.symbol, "setColorFilter", fg)
            if (look == INSIDE) v.setTextColor(R.id.label, if (d) 0xFFF0EFF6.toInt() else 0xFF1B1C22.toInt())
        }
        if (night == null && Build.VERSION.SDK_INT >= 31) {
            val (lb, lf) = colors(t, false, look == ROUND)
            val (db, df) = colors(t, true, look == ROUND)
            v.setColorInt(R.id.tile, "setColorFilter", lb, db)
            v.setColorInt(R.id.symbol, "setColorFilter", lf, df)
            if (look == INSIDE) v.setColorInt(R.id.label, "setTextColor", 0xFF1B1C22.toInt(), 0xFFF0EFF6.toInt())
        } else set(night ?: ((ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES))
        v.setImageViewBitmap(R.id.symbol, bitmap(m?.symbol() ?: one!!.icon, if (look == INSIDE) 1f else .5f))
        val act = m?.let { taps(it) }?.firstOrNull { it.key == tap }
        v.setTextViewText(R.id.label, title)
        v.setContentDescription(R.id.root, act?.label ?: "$title öffnen")
        v.setOnClickPendingIntent(R.id.root, if (m == Mod.MUSIK && act?.action == "toggle")
            PendingIntent.getForegroundService(ctx, 0x70000 + (id and 0xFFFF), Intent(ctx, MusicService::class.java).setAction("toggle"),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        else if (one != null) Widgets.open(ctx, 0x70000 + (id and 0xFFFF), one.open.first, one.open.second)
        else Widgets.open(ctx, 0x70000 + (id and 0xFFFF), act?.open ?: m!!.name, if (act?.action == DOWNLOADS) "dir:" + java.io.File(FileOps.root, "Download").path else act?.action))
        return v
    }

    /** Name, symbol and colour of an area's own window for „Letzte Apps“ ([AreaWin]): the tile's colour with the white symbol. */
    fun taskCard(m: Mod): android.app.ActivityManager.TaskDescription {
        val px = 144f
        val t = m.tint().toArgb() or (0xFF shl 24)
        val b = Bitmap.createBitmap(px.toInt(), px.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawCircle(px / 2, px / 2, px / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = t })
        c.drawBitmap(bitmap(m.symbol(), .56f), 0f, 0f, null)
        @Suppress("DEPRECATION")
        return android.app.ActivityManager.TaskDescription(m.title, b, t)
    }

    /** The symbol in white on nothing, [part] of the picture's width; the widget colours it. */
    private fun bitmap(v: ImageVector, part: Float): Bitmap {
        val px = 144
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val s = px * part / maxOf(v.viewportWidth, v.viewportHeight)
        c.translate((px - v.viewportWidth * s) / 2, (px - v.viewportHeight * s) / 2)
        c.scale(s, s)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        fun draw(g: VectorGroup) {
            c.save()
            c.translate(g.translationX + g.pivotX, g.translationY + g.pivotY)
            c.rotate(g.rotation); c.scale(g.scaleX, g.scaleY)
            c.translate(-g.pivotX, -g.pivotY)
            for (n in g) when (n) {
                is VectorGroup -> draw(n)
                is VectorPath -> {
                    val path = PathParser().addPathNodes(n.pathData).toPath().asAndroidPath()
                    path.fillType = if (n.pathFillType == PathFillType.EvenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
                    if (n.fill != null) { p.style = Paint.Style.FILL; p.alpha = (n.fillAlpha * 255).toInt(); c.drawPath(path, p) }
                    if (n.stroke != null && n.strokeLineWidth > 0f) {
                        p.style = Paint.Style.STROKE; p.strokeWidth = n.strokeLineWidth; p.alpha = (n.strokeAlpha * 255).toInt(); c.drawPath(path, p)
                    }
                }
            }
            c.restore()
        }
        draw(v.root)
        return b
    }
}

class TasksAppTile : ExtraWidget(TasksAppTile::class.java)
class NotesAppTile : ExtraWidget(NotesAppTile::class.java)
class CalendarAppTile : ExtraWidget(CalendarAppTile::class.java)
class ClockAppTile : ExtraWidget(ClockAppTile::class.java)
class CalcAppTile : ExtraWidget(CalcAppTile::class.java)
class FilesAppTile : ExtraWidget(FilesAppTile::class.java)
class SafeAppTile : ExtraWidget(SafeAppTile::class.java)
class GalleryAppTile : ExtraWidget(GalleryAppTile::class.java)
class LibraryAppTile : ExtraWidget(LibraryAppTile::class.java)
class MusicAppTile : ExtraWidget(MusicAppTile::class.java)
class ArchiveAppTile : ExtraWidget(ArchiveAppTile::class.java)
class ToolsAppTile : ExtraWidget(ToolsAppTile::class.java)
class AppsAppTile : ExtraWidget(AppsAppTile::class.java)
class HabitsAppTile : ExtraWidget(HabitsAppTile::class.java)
class SettingsAppTile : ExtraWidget(SettingsAppTile::class.java)
