package com.multiapp.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.multiapp.data.Store

/*
 * List rows (handling pick 9): Einstellungen › Aussehen › Listen-Stil.
 * "Flach" (default): rows run the full width with a thin line between them, a selected row is tinted edge to edge.
 * "Karten": things (tasks, appointments, alarms, habits, servers) are equal cards; file rows stay flat but get a
 * rounded tint when selected.
 */

/** true when lists show cards (Listen-Stil "Karten"). */
fun listCards(): Boolean = Store.look.listStyle == 1

/** Outer spacing of a "thing" row: 12 dp margin and 6 dp gap as cards, nothing when flat. */
fun Modifier.thingOuter(): Modifier = if (listCards()) this.padding(horizontal = 12.dp, vertical = 3.dp) else this

@Composable
fun thingShape(): Shape = if (listCards()) rs(16) else RectangleShape

@Composable
fun thingColor(selected: Boolean): Color = when {
    selected -> MaterialTheme.colorScheme.secondaryContainer
    listCards() -> MaterialTheme.colorScheme.surfaceContainerLowest
    else -> Color.Transparent
}

/**
 * The surface of one "thing" row. Clicks, swipes and semantics go into [modifier]; the content is the row itself.
 * Flat rows get a thin line underneath, inset like the text.
 */
@Composable
fun ThingSurface(selected: Boolean, modifier: Modifier = Modifier, color: Color = thingColor(selected), min: Dp = 56.dp, content: @Composable () -> Unit) {
    val shape = thingShape()
    Column {
        Surface(shape = shape, color = color, modifier = Modifier.fillMaxWidth().heightIn(min = min).clip(shape).then(modifier)) { content() }
        if (!listCards()) HorizontalDivider(Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .7f))
    }
}

/** Background of a selected "file" row (Dateien, Apps, Musik, Dokumente, Papierkorb): edge to edge when flat, rounded and inset as cards. */
@Composable
fun Modifier.fileSelected(selected: Boolean): Modifier {
    if (!selected) return this
    val c = MaterialTheme.colorScheme.secondaryContainer
    return if (listCards()) this.padding(horizontal = 8.dp).clip(RoundedCornerShape(12.dp)).background(c) else this.background(c)
}

/** One section header everywhere: labelLarge, medium, primary, 20 dp from the left, optional count on the right. */
@Composable
fun SectionHeader(text: String, count: Int? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp).semantics { heading() },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
        if (count != null) Text("$count", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
