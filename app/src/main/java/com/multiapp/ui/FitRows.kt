package com.multiapp.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.RowFit

/*
 * Rows of buttons, tabs and choices that keep to one line with whole words (visual check, 2026-12-22): every such row
 * goes through one of these, so no screen has to count letters itself. tools/ci/fitcheck.py looks for rows that don't.
 */

/** How a button of a [ButtonRow] looks. */
enum class BtnLook { FILLED, TONAL, OUTLINED, TEXT }

/** One button of a [ButtonRow], [SymbolRow] or [DialogButtons]. [color]: its own background (or text) colour, [onColor] the text on it. */
class Act(val label: String, val icon: ImageVector? = null, val look: BtnLook = BtnLook.TONAL, val enabled: Boolean = true,
          val color: Color? = null, val onColor: Color = Color.White, val onClick: () -> Unit)

private val ICON = 18.dp
private val ICON_GAP = 6.dp

@Composable
private fun ActButton(a: Act, look: BtnLook, modifier: Modifier, pad: Dp, style: TextStyle) {
    val inside: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        if (a.icon != null) { Icon(a.icon, null, Modifier.size(ICON)); Spacer(Modifier.width(ICON_GAP)) }
        Text(a.label, style = style, textAlign = TextAlign.Center)
    }
    val space = PaddingValues(horizontal = pad, vertical = 8.dp)
    when (look) {
        BtnLook.FILLED -> Button(a.onClick, modifier, a.enabled, contentPadding = space, content = inside,
            colors = if (a.color != null) ButtonDefaults.buttonColors(containerColor = a.color, contentColor = a.onColor) else ButtonDefaults.buttonColors())
        BtnLook.TONAL -> FilledTonalButton(a.onClick, modifier, a.enabled, contentPadding = space, content = inside)
        BtnLook.OUTLINED -> OutlinedButton(a.onClick, modifier, a.enabled, contentPadding = space, content = inside)
        BtnLook.TEXT -> TextButton(a.onClick, modifier, a.enabled, contentPadding = space, content = inside,
            colors = if (a.color != null) ButtonDefaults.textButtonColors(contentColor = a.color) else ButtonDefaults.textButtonColors())
    }
}

/**
 * Two or three buttons side by side, equally wide (visual check 3A). Long words, large text or a narrow window: less
 * space inside, then slightly smaller text, then one below the other. A word is never cut or broken.
 */
@Composable
fun ButtonRow(acts: List<Act>, modifier: Modifier = Modifier, height: Dp = 40.dp, gap: Dp = 8.dp) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val d = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val plan = with(d) {
            val icon = if (acts.any { it.icon != null }) (ICON + ICON_GAP).toPx() else 0f
            RowFit.buttons(acts.map { measurer.measure(it.label, style, softWrap = false, maxLines = 1).size.width + icon }, icon,
                maxWidth.toPx(), gap.toPx(), listOf(20.dp.toPx(), 14.dp.toPx(), 8.dp.toPx()))
        }
        val pad = with(d) { plan.pad.toDp() }
        val st = if (plan.scale < 1f) style.copy(fontSize = style.fontSize * plan.scale) else style
        if (plan.stacked) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
            acts.forEach { ActButton(it, it.look, Modifier.fillMaxWidth().heightIn(min = height), pad, st) }
        } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            acts.forEach { ActButton(it, it.look, Modifier.weight(1f).heightIn(min = height), pad, st) }
        }
    }
}

/**
 * The answers of a question (AlertDialog, as its confirmButton): side by side when they fit on one line, else one below
 * the other over the full width with the usual answer on top (visual check 5A). [acts]: the usual answer first, Abbrechen last.
 */
@Composable
fun DialogButtons(vararg acts: Act) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val d = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val line = with(d) {
            RowFit.oneLine(acts.map { measurer.measure(it.label, style, softWrap = false, maxLines = 1).size.width.toFloat() }, maxWidth.toPx(), 4.dp.toPx(), 12.dp.toPx())
        }
        if (line) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)) {
            acts.reversed().forEach { ActButton(it, BtnLook.TEXT, Modifier, 12.dp, style) }
        } else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            acts.forEachIndexed { i, a ->
                ActButton(a, if (i == 0) BtnLook.FILLED else if (i == acts.lastIndex) BtnLook.TEXT else BtnLook.TONAL, Modifier.fillMaxWidth(), 12.dp, style)
            }
        }
    }
}

/** Three or four actions with the symbol above the word, equally wide (visual check 4A); all words share one size. */
@Composable
fun SymbolRow(acts: List<Act>, modifier: Modifier = Modifier) {
    val fit = rememberFitGroup()
    Row(modifier.fillMaxWidth()) {
        acts.forEach { a ->
            val c = (a.color ?: MaterialTheme.colorScheme.primary).copy(alpha = if (a.enabled) 1f else .38f)
            Column(Modifier.weight(1f).clip(rs(12)).clickable(enabled = a.enabled, role = Role.Button, onClick = a.onClick).heightIn(min = 48.dp)
                .padding(horizontal = 2.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (a.icon != null) Icon(a.icon, null, Modifier.size(24.dp), tint = c)
                FitText(a.label, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp), color = c, group = fit)
            }
        }
    }
}

/**
 * Tabs without the wide space Android puts inside each one (visual check 2): the words get the room, and all of them
 * share one size when it is still too little. [icons]: a symbol above each word.
 */
@Composable
fun FitTabs(names: List<String>, selected: Int, modifier: Modifier = Modifier, icons: List<ImageVector>? = null, onPick: (Int) -> Unit) {
    val fit = rememberFitGroup()
    TabRow(selected.coerceIn(0, names.lastIndex), modifier, containerColor = Color.Transparent) {
        names.forEachIndexed { i, n ->
            Tab(selected == i, { onPick(i) }, Modifier.height(if (icons != null) 60.dp else 48.dp), unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant) {
                icons?.getOrNull(i)?.let { Icon(it, null, Modifier.size(24.dp)) }
                FitText(n, Modifier.padding(horizontal = 1.dp, vertical = if (icons != null) 2.dp else 0.dp),
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = if (icons != null) 12.5.sp else 14.sp), group = fit)
            }
        }
    }
}

/** One choice out of a few in a joined row (visual check 1A): no space inside the parts, so the words keep their size. */
@Composable
fun FitSegments(names: List<String>, selected: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val fit = rememberFitGroup()
    val cs = MaterialTheme.colorScheme
    val shape = rs(20)
    Row(modifier.fillMaxWidth().heightIn(min = 40.dp).height(40.dp).clip(shape).border(BorderStroke(1.dp, cs.outline), shape).selectableGroup()) {
        names.forEachIndexed { i, n ->
            if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(cs.outline))
            val on = i == selected
            Box(Modifier.weight(1f).fillMaxHeight().background(if (on) cs.secondaryContainer else Color.Transparent)
                .selectable(on, role = Role.RadioButton) { onPick(i) }.padding(horizontal = 1.dp), contentAlignment = Alignment.Center) {
                FitText(n, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp), color = if (on) cs.onSecondaryContainer else cs.onSurface, group = fit)
            }
        }
    }
}

/** The parts of an area as one row of names that slides sideways when it is longer than the screen (visual check 2B, Rechner). */
@Composable
fun ScrollTabs(names: List<String>, selected: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    // the chosen name comes into view: the row's ends show the first and the last one
    LaunchedEffect(selected, scroll.maxValue) {
        if (scroll.maxValue in 1 until Int.MAX_VALUE) scroll.animateScrollTo(scroll.maxValue * selected / names.lastIndex.coerceAtLeast(1))
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        Row(Modifier.horizontalScroll(scroll).widthIn(min = maxWidth).padding(horizontal = 16.dp).selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween) {
            names.forEachIndexed { i, n ->
                val on = i == selected
                Surface(shape = rs(18), color = if (on) cs.secondaryContainer else Color.Transparent, contentColor = if (on) cs.onSecondaryContainer else cs.onSurfaceVariant,
                    border = if (on) null else BorderStroke(1.dp, cs.outlineVariant), modifier = Modifier.padding(end = if (i == names.lastIndex) 0.dp else 6.dp)) {
                    Box(Modifier.selectable(on, role = Role.Tab) { onPick(i) }.heightIn(min = 38.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        Text(n, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

/** A row of buttons as wide as their words; what doesn't fit goes to the next line instead of being squeezed. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun WrapRow(modifier: Modifier = Modifier, horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
            content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    androidx.compose.foundation.layout.FlowRow(modifier, horizontalArrangement = horizontalArrangement) { content() }
}
