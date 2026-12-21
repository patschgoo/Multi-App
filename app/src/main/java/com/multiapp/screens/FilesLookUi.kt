package com.multiapp.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.FilesArrangement
import com.multiapp.data.Store
import com.multiapp.data.TileStyle
import com.multiapp.data.TilePart
import com.multiapp.ui.Mod
import com.multiapp.ui.tileBack

/*
 * The look of the Dateien overview, chosen in Dateien itself (picked 2B + 2C, 2026-12-21):
 * Einstellungen › Dateien shows [FilesLookPicker] inline, and Dateien › ⋮ › „Ansicht …“ opens [FilesLookSheet].
 * The arrangement (Bisher, Kacheln, Speicher, Leicht) is a page layout (TileStyle.setLayout);
 * the tile look can follow the main style or use any preset or own style (TileStyle.setPart, area FILES).
 */

private val ARR = listOf(FilesArrangement.TODAY to "Bisher", FilesArrangement.A to "Kacheln", FilesArrangement.B to "Speicher", FilesArrangement.C to "Leicht")
private val SAMPLE = listOf(Mod.GALERIE, Mod.MUSIK, Mod.KALENDER, Mod.DATEIEN, Mod.AUFGABEN, Mod.TRESOR)

@Composable
fun FilesLookPicker() {
    val cur = TileStyle.current
    val files = TileStyle.forPart(TilePart.FILES)
    Text("Aussehen der Übersicht", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        ARR.forEach { (a, label) ->
            val on = cur.files == a
            val cs = MaterialTheme.colorScheme
            val shape = RoundedCornerShape(12.dp)
            Column(Modifier.weight(1f).clip(shape).border(if (on) 2.dp else 1.dp, if (on) cs.primary else cs.outlineVariant, shape)
                .clickable { TileStyle.setLayout { copy(files = a) } }.padding(6.dp)) {
                ArrPreview(a, files, Modifier.fillMaxWidth().height(46.dp))
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontWeight = if (on) FontWeight.SemiBold else null)
                    if (on) Icon(Icons.Rounded.CheckCircle, null, Modifier.size(14.dp), tint = cs.primary)
                }
            }
        }
    }
    Text("Kachel-Look für Dateien", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp, bottom = 2.dp))
    val key = TileStyle.partKey(TilePart.FILES)
    fun pick(k: String) = TileStyle.setPart(TilePart.FILES, k)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(key.isEmpty(), { pick("") }, { Text("Wie Haupt-Stil") })
        TileStyle.mine.forEach { o -> FilterChip(key == "own:${o.name}", { pick("own:${o.name}") }, { Text(o.name) }) }
        TileStyle.PRESETS.forEach { p -> FilterChip(key == p.preset, { pick(p.preset) }, { Text(p.preset) }) }
    }
    Text(if (key.isEmpty()) "Dateien nutzt den Haupt-Stil (${cur.shownName})." else "Nur Dateien nutzt diesen Look. „Alle Bereiche gleich“ (Aussehen und Designs › Kachel-Stil) ist dafür aus.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
}

/** Small drawing of one Dateien arrangement in the style [s]. */
@Composable
private fun ArrPreview(a: FilesArrangement, s: TileStyle, modifier: Modifier) {
    val g = 3.dp
    val shape = RoundedCornerShape(4.dp)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(g, Alignment.CenterVertically)) {
        when (a) {
            FilesArrangement.TODAY -> {
                Box(Modifier.fillMaxWidth().height(11.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, shape))
                SAMPLE.chunked(3).forEach { r -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(g)) {
                    r.forEach { m -> Box(Modifier.weight(1f).height(9.dp).background(m.color, RoundedCornerShape(3.dp))) } } }
            }
            FilesArrangement.A -> SAMPLE.chunked(2).forEach { r -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(g)) {
                r.forEach { m -> Box(Modifier.weight(1f).height(10.dp).tileBack(m.color, shape, s)) } } }
            FilesArrangement.B -> {
                Box(Modifier.fillMaxWidth().height(14.dp).tileBack(Mod.DATEIEN.color, shape, s))
                SAMPLE.chunked(3).forEach { r -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(g)) {
                    r.forEach { m -> Box(Modifier.weight(1f).height(9.dp).tileBack(m.color, shape, s)) } } }
            }
            FilesArrangement.C -> SAMPLE.take(4).forEach { m ->
                Row(Modifier.fillMaxWidth().height(8.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(3.dp))) {
                    Box(Modifier.width(8.dp).height(8.dp).background(m.color, RoundedCornerShape(3.dp)))
                }
            }
        }
    }
}

/** Dateien › ⋮ › „Ansicht …“ (picked 2C). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesLookSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding()) {
            Text("Ansicht der Übersicht", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
            FilesLookPicker()
        }
    }
}

