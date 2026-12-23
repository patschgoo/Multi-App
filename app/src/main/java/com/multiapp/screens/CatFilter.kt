package com.multiapp.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** One group in the filter sheet: the first option means "no filter". */
class FilterSection(val title: String, val options: List<String>, val selected: String,
                    /** text of an option when it is more than its name, e.g. „.jar 3“ */
                    val label: (String) -> String = { it }, val onSelect: (String) -> Unit) {
    val active: Boolean get() = selected != options.firstOrNull()
}

/**
 * The one-row filter: a „Filter“ chip that opens a sheet with every group (storage, type, size …), followed by a chip for each
 * active filter (tap ✕ to drop it). [lead] adds own chips in front (e.g. „Bibliothek“).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterBar(sections: List<FilterSection>, modifier: Modifier = Modifier, tail: LazyListScope.() -> Unit = {}, lead: LazyListScope.() -> Unit = {}) {
    var open by remember { mutableStateOf(false) }
    val active = sections.filter { it.active }
    LazyRow(modifier, contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        lead()
        item {
            FilterChip(active.isNotEmpty(), { open = true }, label = { Text(if (active.isEmpty()) "Filter" else "Filter · ${active.size}") },
                leadingIcon = { Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp)) })
        }
        items(active, key = { it.title }) { s ->
            InputChip(true, { s.onSelect(s.options.first()) }, label = { Text(s.selected) },
                trailingIcon = { Icon(Icons.Rounded.Close, "Filter ${s.title} entfernen", Modifier.size(16.dp)) })
        }
        tail()
    }
    if (open) FilterSheet(sections) { open = false }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterSheet(sections: List<FilterSection>, onDismiss: () -> Unit) {
    val active = sections.filter { it.active }
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filter", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                if (active.isNotEmpty()) TextButton(onClick = { sections.forEach { it.onSelect(it.options.first()) } }) { Text("Zurücksetzen") }
            }
            sections.forEach { s ->
                Text(s.title, Modifier.padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    s.options.forEach { o -> FilterChip(s.selected == o, { s.onSelect(o) }, label = { Text(s.label(o)) }) }
                }
            }
        }
    }
}

/** "Alle", "Intern" or a volume name for a file. */
fun storageName(f: java.io.File, vols: List<com.multiapp.data.Volume>): String {
    val v = vols.filter { f.absolutePath.startsWith(it.root.absolutePath) }.maxByOrNull { it.root.absolutePath.length }
    return if (v == null || !v.removable) "Intern" else v.name
}

fun storageOptions(vols: List<com.multiapp.data.Volume>): List<String> = listOf("Alle", "Intern") + vols.filter { it.removable }.map { it.name }.distinct()
