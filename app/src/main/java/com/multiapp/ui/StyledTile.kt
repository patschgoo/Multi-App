package com.multiapp.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.multiapp.data.InfoPos
import com.multiapp.data.StartArrangement
import com.multiapp.data.SymbolStyle
import com.multiapp.data.TileColor
import com.multiapp.data.TileShape
import com.multiapp.data.TileStyle

/*
 * StyledTile: one tile drawn in the Kachel-Stil (data/TileStyle.kt). Used by the start page, Werkzeuge,
 * and (next) Dateien, Einstellungen and the other reworked pages.
 *
 *   StyledTile(icon, color, title, Modifier.weight(1f).fillMaxHeight(), info = "…", onClick = { … })
 *
 * - layout: STACK (symbol and name in a row, info under it; the Werkzeuge look), SIDE (symbol left, text right),
 *   COLUMN (symbol above the name, for 3 per row)
 * - lines: live lines with small symbols (shown instead of [info] when not empty); body: own content for the info area
 * - top: a row above the content (e.g. arrange buttons); overlay: drawn over the tile (progress bars, play button)
 * - fade: below 1 for a hidden tile while arranging
 * - press: a pointerInput that must see the touch before the click (long-press drag on the start page)
 * Spacing helpers: TileStyle.gap, TileStyle.pagePad, TileStyle.tileShape(base corner).
 */

/** A page can draw its tiles in another style than the start page (Dateien, picked 2B); null = TileStyle.current. */
val LocalTileStyle = androidx.compose.runtime.compositionLocalOf<TileStyle?> { null }

/** Draws [content] in the Kachel-Stil of the area [p] (its own look when „Alle Bereiche gleich“ is off). */
@Composable
fun InPart(p: com.multiapp.data.TilePart, content: @Composable () -> Unit) =
    androidx.compose.runtime.CompositionLocalProvider(LocalTileStyle provides TileStyle.forPart(p), content = content)

/** The style the tiles here are drawn in. */
@Composable
fun tileStyleHere(): TileStyle = LocalTileStyle.current ?: TileStyle.current

/** Gap between tiles in this style. */
val TileStyle.gap: Dp get() = spacing.gapDp.dp

/** Padding at the page edge in this style. */
val TileStyle.pagePad: Dp get() = spacing.padDp.dp

/** Corner of a tile whose base corner is [base] dp (tight smaller, airy rounder; follows Aussehen › Ecken). */
fun TileStyle.tileShape(base: Int = 22): Shape = rs(spacing.corner(base))

/** A live line on a tile: small symbol and one line of text. */
class TileLine(val icon: ImageVector, val text: String)

enum class TileLayout { STACK, SIDE, COLUMN }

/** True when the app shows dark colours (the tiles' muted symbols need other mixes in light mode). */
@Composable
fun darkSurface(): Boolean = MaterialTheme.colorScheme.surface.luminance() < .5f

/** The colour of small symbols and live-line symbols: the tile colour, lighter in dark mode. */
@Composable
fun liteOf(color: Color): Color = if (darkSurface()) lerp(color, Color.White, .52f) else color

/** The small symbol in the style's form: muted square, filled square or filled circle. */
@Composable
fun StyleSymbol(icon: ImageVector, color: Color, size: Dp = 40.dp, style: SymbolStyle = tileStyleHere().symbol) {
    val dark = darkSurface()
    when (style) {
        SymbolStyle.FILLED -> Box(Modifier.size(size).clip(RoundedCornerShape(size * .3f)).background(color), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * .58f))
        }
        SymbolStyle.CIRCLE -> Box(Modifier.size(size).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * .55f))
        }
        SymbolStyle.MUTED -> Box(
            Modifier.size(size).clip(RoundedCornerShape(size * .3f))
                .background(if (dark) lerp(Color(0xFF17171E), color, .34f) else lerp(Color.White, color, .2f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = if (dark) lerp(Color.White, color, .48f) else lerp(Color.Black, color, .8f), modifier = Modifier.size(size * .575f)) }
    }
}

/** True when a line ends inside a word („Einstellunge|n“). Very long ones (file names, links) may break. */
private fun splitsWord(r: androidx.compose.ui.text.TextLayoutResult): Boolean {
    val t = r.layoutInput.text.text
    return (0 until r.lineCount - 1).any { l ->
        val e = r.getLineEnd(l)
        if (e !in 1 until t.length || !t[e - 1].isLetter() || !t[e].isLetter()) return@any false
        val from = t.substring(0, e).indexOfLast { !it.isLetter() } + 1
        val to = (e until t.length).firstOrNull { !t[it].isLetter() } ?: t.length
        to - from <= 24
    }
}

/** Text that keeps all of [text] within [lines] lines: the font gets smaller (down to 9 sp) instead of cutting it or splitting a word. */
@Composable
fun ShrinkText(text: String, style: TextStyle, lines: Int, weight: FontWeight? = null, color: Color = Color.Unspecified, modifier: Modifier = Modifier) {
    val base = if (style.fontSize.isSpecified) style.fontSize else 14.sp
    var size by remember(text, base) { mutableStateOf(base) }
    Text(text, modifier, style = style, fontSize = size, lineHeight = size * 1.2f, fontWeight = weight, color = color, maxLines = lines,
        overflow = TextOverflow.Clip, softWrap = lines > 1,
        onTextLayout = { r -> if ((r.hasVisualOverflow || r.didOverflowWidth || splitsWord(r)) && size.value > 9f) size = (size.value * 0.92f).sp })
}

/** Background and outline of a tile in [style]: outline (thin line in the colour), dark see-through, or soft tint. */
@Composable
fun Modifier.tileBack(color: Color, shape: Shape, style: TileStyle = tileStyleHere()): Modifier {
    val dark = darkSurface()
    val base = MaterialTheme.colorScheme.surfaceContainerLowest
    return when (style.color) {
        TileColor.OUTLINE -> this.background(base, shape)
            .border(1.5.dp, lerp(if (dark) Color(0xFF2A2A33) else Color(0xFFD9D9E2), color, .7f), shape)
        TileColor.DARK -> this.background((if (dark) Color(0xFF16161E) else MaterialTheme.colorScheme.surfaceContainer).copy(alpha = .84f * base.alpha), shape)
        TileColor.TINT -> {
            val b = base.copy(alpha = 1f)
            val a = base.alpha
            this.background(Brush.linearGradient(
                0f to lerp(b, color, .38f).copy(alpha = a), .62f to lerp(b, color, .12f).copy(alpha = a), 1f to b.copy(alpha = a)), shape)
        }
    }
}

/**
 * With large text a line that has no room is left out instead of being sliced: [need] is the height it takes at least,
 * null = its full height. In the normal size nothing changes.
 */
@Composable
private fun Modifier.wholeOrGone(need: TextUnit? = null): Modifier {
    if (textGrow() <= 1.1f) return this
    return this.layout { m, c ->
        val min = need?.roundToPx() ?: m.maxIntrinsicHeight(c.maxWidth)
        if (c.hasBoundedHeight && c.maxHeight < min) layout(0, 0) {}
        else m.measure(c).let { layout(it.width, it.height) { it.place(0, 0) } }
    }
}

/** The colour of a header or side strip. */
@Composable
fun stripColor(color: Color): Color = if (darkSurface()) lerp(Color(0xFF16161D), color, .82f) else color

/**
 * One tile in the current Kachel-Stil. See the note at the top of this file.
 * [nameSize], [infoSize], [symbolSize], [pad], [corner] and [markSize] are the base sizes; the style changes form and colours.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StyledTile(
    icon: ImageVector,
    color: Color,
    title: String,
    modifier: Modifier = Modifier,
    info: String = "",
    lines: List<TileLine> = emptyList(),
    layout: TileLayout = TileLayout.STACK,
    style: TileStyle = tileStyleHere(),
    nameSize: TextUnit = 17.sp,
    infoSize: TextUnit = 14.sp,
    symbolSize: Dp = 40.dp,
    pad: Dp = 12.dp,
    corner: Int = 22,
    markSize: Dp = 92.dp,
    nameLines: Int = 2,
    infoLines: Int = 5,
    elevated: Boolean = false,
    fade: Float = 1f,
    onLongClick: (() -> Unit)? = null,
    press: Modifier = Modifier,
    top: (@Composable () -> Unit)? = null,
    body: (@Composable () -> Unit)? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
    /** drawn instead of the symbol where there is room for it (tile folders) */
    symbol: (@Composable (Dp) -> Unit)? = null,
    onClick: () -> Unit,
) {
    val sym: @Composable () -> Unit = { if (symbol != null) symbol(symbolSize) else StyleSymbol(icon, color, symbolSize, style.symbol) }
    val shape = style.tileShape(corner)
    val onVar = MaterialTheme.colorScheme.onSurfaceVariant
    val lite = liteOf(color)
    val dark = darkSurface()
    val strip = stripColor(color)
    val info2: @Composable () -> Unit = {
        when {
            body != null -> body()
            lines.isNotEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                lines.forEach { l ->
                    Row(Modifier.wholeOrGone(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(l.icon, null, tint = lite, modifier = Modifier.size(15.dp))
                        Text(l.text, style = MaterialTheme.typography.bodySmall.copy(fontSize = infoSize * .92f), color = onVar,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
            info.isNotEmpty() -> ShrinkText(info, MaterialTheme.typography.bodyMedium.copy(fontSize = infoSize), infoLines, color = onVar,
                modifier = Modifier.wholeOrGone(11.sp)) // one line in the smallest size ShrinkText goes to
        }
    }
    val name: @Composable (Color) -> Unit = { c ->
        ShrinkText(title, MaterialTheme.typography.titleMedium.copy(fontSize = nameSize), nameLines, FontWeight.SemiBold, color = c)
    }
    // header strip in STACK/COLUMN, side strip in STACK/SIDE; other combinations fall back to the plain form
    val useHeader = style.shape == TileShape.HEADER && layout != TileLayout.SIDE
    val useSide = style.shape == TileShape.SIDE && layout != TileLayout.COLUMN
    val showMark = style.shape == TileShape.BASE && layout != TileLayout.SIDE
    Box(
        modifier
            .alpha(fade)
            .then(if (elevated) Modifier.shadow(8.dp, shape) else Modifier)
            .tileBack(color, shape, style)
            .clip(shape)
            .combinedClickable(onLongClick = onLongClick, onClick = onClick)
            .then(press),
    ) {
        if (showMark) Icon(icon, null,
            tint = if (dark) lerp(color, Color.White, .4f).copy(alpha = .13f) else color.copy(alpha = .10f),
            modifier = Modifier.align(Alignment.BottomEnd).offset(x = 14.dp, y = 18.dp).size(markSize).rotate(-10f))
        when {
            useHeader -> Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().height(symbolSize * .85f).background(strip).padding(horizontal = pad * .85f),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = Color.White, modifier = Modifier.size(symbolSize * .52f))
                    Box(Modifier.padding(start = 7.dp).weight(1f)) {
                        ShrinkText(title, MaterialTheme.typography.titleMedium.copy(fontSize = nameSize * .85f), 1, FontWeight.SemiBold, color = Color.White)
                    }
                }
                top?.let { Box(Modifier.padding(horizontal = pad * .5f)) { it() } }
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = pad, vertical = pad * .5f),
                    contentAlignment = if (style.infoPos == InfoPos.UNDER) Alignment.TopStart else Alignment.CenterStart) { info2() }
            }
            useSide -> Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(symbolSize + 2.dp).fillMaxHeight().background(strip), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = Color.White, modifier = Modifier.size(symbolSize * .62f))
                }
                Column(Modifier.weight(1f).fillMaxHeight().padding(start = 9.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalArrangement = if (style.infoPos == InfoPos.UNDER) Arrangement.Top else Arrangement.Center) {
                    top?.invoke()
                    if (style.infoPos == InfoPos.UNDER) Spacer(Modifier.height(pad * .5f))
                    name(Color.Unspecified)
                    Spacer(Modifier.height(3.dp))
                    info2()
                }
            }
            layout == TileLayout.SIDE -> Row(Modifier.fillMaxSize().padding(start = pad, end = pad * .7f), verticalAlignment = Alignment.CenterVertically) {
                sym()
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    top?.invoke()
                    name(Color.Unspecified)
                    Spacer(Modifier.height(2.dp))
                    info2()
                }
            }
            else -> {
                val head: @Composable () -> Unit = {
                    if (layout == TileLayout.COLUMN) Column {
                        sym()
                        Box(Modifier.padding(top = 6.dp)) { name(Color.Unspecified) }
                    } else Row(verticalAlignment = Alignment.CenterVertically) {
                        sym()
                        Box(Modifier.padding(start = 9.dp).weight(1f)) { name(Color.Unspecified) }
                    }
                }
                Column(Modifier.fillMaxSize().padding(start = pad, end = pad, top = pad, bottom = (pad - 3.dp).coerceAtLeast(2.dp)),
                    verticalArrangement = if (style.infoPos == InfoPos.MIDDLE) Arrangement.Center else Arrangement.Top) {
                    top?.invoke()
                    head()
                    when (style.infoPos) {
                        InfoPos.CENTRED -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) { info2() }
                        InfoPos.UNDER -> Box(Modifier.fillMaxWidth().padding(top = 5.dp)) { info2() }
                        InfoPos.MIDDLE -> Box(Modifier.fillMaxWidth().padding(top = 5.dp)) { info2() }
                    }
                }
            }
        }
        overlay()
    }
}

/**
 * A small sketch of [style] for the preset cards: the start page arrangement with six mini tiles
 * in the style's shape, colour and symbol form (no text).
 */
@Composable
fun TileStylePreview(style: TileStyle, modifier: Modifier = Modifier) {
    val colors = listOf(Mod.AUFGABEN, Mod.NOTIZEN, Mod.KALENDER, Mod.UHR, Mod.RECHNER, Mod.DATEIEN, Mod.TRESOR, Mod.GALERIE, Mod.MUSIK)
    val classic = style.start == StartArrangement.TODAY
    val cols = if (style.start == StartArrangement.D) 3 else 2
    val count = if (cols == 3) 9 else 6
    val g = (style.spacing.gapDp / 2f).coerceAtLeast(1.5f).dp
    val dark = darkSurface()
    Column(modifier.background(MaterialTheme.colorScheme.background, RoundedCornerShape(10.dp)).padding(4.dp), verticalArrangement = Arrangement.spacedBy(g)) {
        if (style.start == StartArrangement.B) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.primary))
        }
        colors.take(count).chunked(cols).forEach { row ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(g)) {
                row.forEach { m ->
                    val c = m.color
                    val shape = RoundedCornerShape((style.spacing.corner(22) / 3.5f).dp)
                    val back = if (classic) Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, shape) else Modifier.tileBack(c, shape, style)
                    Box(Modifier.weight(1f).fillMaxHeight().then(back).clip(shape)) {
                        when {
                            classic -> Box(Modifier.align(Alignment.CenterStart).padding(start = 3.dp).size(7.dp).clip(RoundedCornerShape(2.dp)).background(c))
                            style.shape == TileShape.HEADER && style.start != StartArrangement.C ->
                                Box(Modifier.fillMaxWidth().height(6.dp).background(stripColor(c)))
                            style.shape == TileShape.SIDE && style.start != StartArrangement.D ->
                                Box(Modifier.width(6.dp).fillMaxHeight().background(stripColor(c)))
                            else -> {
                                val sym = when (style.symbol) {
                                    SymbolStyle.FILLED -> Modifier.clip(RoundedCornerShape(2.dp)).background(c)
                                    SymbolStyle.CIRCLE -> Modifier.clip(CircleShape).background(c)
                                    SymbolStyle.MUTED -> Modifier.clip(RoundedCornerShape(2.dp)).background(if (dark) lerp(Color(0xFF17171E), c, .5f) else lerp(Color.White, c, .35f))
                                }
                                val al = when {
                                    style.start == StartArrangement.C -> Alignment.CenterStart
                                    style.infoPos == InfoPos.MIDDLE -> Alignment.CenterStart
                                    else -> Alignment.TopStart
                                }
                                Box(Modifier.align(al).padding(3.dp).size(7.dp).then(sym))
                                if (style.shape == TileShape.BASE && style.start != StartArrangement.C)
                                    Box(Modifier.align(Alignment.BottomEnd).offset(x = 2.dp, y = 2.dp).size(12.dp).clip(RoundedCornerShape(3.dp))
                                        .background(c.copy(alpha = .16f)))
                            }
                        }
                    }
                }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (style.start == StartArrangement.A) Row(Modifier.fillMaxWidth().height(7.dp), horizontalArrangement = Arrangement.spacedBy(g)) {
            Box(Modifier.weight(1f).fillMaxHeight().border(0.8.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp)))
            Box(Modifier.size(7.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.primary))
        }
    }
}
