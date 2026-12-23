package com.multiapp.data

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddReaction
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.multiapp.screens.ToolPart
import com.multiapp.ui.Mod

/**
 * One small widget for every single tool of Werkzeuge (picked 2026-12-23): each has its own place in the phone's
 * widget list, and [OneToolTile] is one entry where the tool is chosen while placing it. Look and colours are the ones
 * of the app widgets ([AppTiles]).
 */
object ToolTiles {
    /** [key] as in [ToolPart]; „erase“ and „sticker“ belong to the page Freistellen. */
    class Tool(val key: String, val title: String, val icon: ImageVector, val color: Color) {
        /** what opens: an area and its action, as in MainActivity.handle */
        val open: Pair<String, String?> get() = when (key) {
            ToolPart.SCAN.key -> Mod.DATEIEN.name to "scan"
            ToolPart.QR.key -> "QR" to null
            else -> Mod.WERKZEUGE.name to "tool:$key"
        }
    }
    private fun of(p: ToolPart, title: String = p.title) = Tool(p.key, title, p.icon, p.color)

    val byClass: Map<Class<*>, Tool> = linkedMapOf(
        CutToolTile::class.java to of(ToolPart.FREI),
        EraseToolTile::class.java to Tool("erase", "Entfernen", Icons.Rounded.AutoFixNormal, ToolPart.FREI.color),
        StickerToolTile::class.java to Tool("sticker", "Sticker", Icons.Rounded.AddReaction, ToolPart.FREI.color),
        PdfToolTile::class.java to of(ToolPart.PDF),
        PicToolTile::class.java to of(ToolPart.BILD),
        ScanToolTile::class.java to of(ToolPart.SCAN, "Scannen"),
        QrToolTile::class.java to of(ToolPart.QR),
        VideoToolTile::class.java to of(ToolPart.VIDEO),
        TextToolTile::class.java to of(ToolPart.TEXT),
        QrMakeToolTile::class.java to of(ToolPart.QRMAKE),
        MeasureToolTile::class.java to of(ToolPart.MESSEN),
        NoiseToolTile::class.java to of(ToolPart.LAUT),
        RecordToolTile::class.java to of(ToolPart.AUFNAHMEN),
        ExpenseToolTile::class.java to of(ToolPart.AUSGABEN),
        CardToolTile::class.java to of(ToolPart.KARTEN),
        RecentToolTile::class.java to of(ToolPart.RECENT, "Zuletzt"),
    )
    val all: List<Tool> = byClass.values.toList()
    val classes: List<Class<*>> = byClass.keys.toList() + OneToolTile::class.java

    /** The tool of a widget; [chosen] = the key picked for [OneToolTile]. */
    fun tool(c: Class<*>, chosen: String?): Tool = byClass[c] ?: all.firstOrNull { it.key == chosen } ?: all.first()
}

/** „Einzelnes Werkzeug“: asks which one. */
class OneToolTile : ExtraWidget(OneToolTile::class.java)
class CutToolTile : ExtraWidget(CutToolTile::class.java)
class EraseToolTile : ExtraWidget(EraseToolTile::class.java)
class StickerToolTile : ExtraWidget(StickerToolTile::class.java)
class PdfToolTile : ExtraWidget(PdfToolTile::class.java)
class PicToolTile : ExtraWidget(PicToolTile::class.java)
class ScanToolTile : ExtraWidget(ScanToolTile::class.java)
class QrToolTile : ExtraWidget(QrToolTile::class.java)
class VideoToolTile : ExtraWidget(VideoToolTile::class.java)
class TextToolTile : ExtraWidget(TextToolTile::class.java)
class QrMakeToolTile : ExtraWidget(QrMakeToolTile::class.java)
class MeasureToolTile : ExtraWidget(MeasureToolTile::class.java)
class NoiseToolTile : ExtraWidget(NoiseToolTile::class.java)
class RecordToolTile : ExtraWidget(RecordToolTile::class.java)
class ExpenseToolTile : ExtraWidget(ExpenseToolTile::class.java)
class CardToolTile : ExtraWidget(CardToolTile::class.java)
class RecentToolTile : ExtraWidget(RecentToolTile::class.java)
