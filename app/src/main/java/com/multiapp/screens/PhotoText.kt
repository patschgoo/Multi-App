package com.multiapp.screens

import androidx.compose.ui.unit.sp
import android.graphics.Bitmap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.multiapp.data.BookingParser
import com.multiapp.data.EventDraft
import com.multiapp.data.scan.Ocr
import com.multiapp.ui.Mod
import com.multiapp.ui.Nav
import com.multiapp.ui.copyText
import com.multiapp.ui.rs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reading is still running, nothing found, or the lines. */
private sealed interface Read { data object Busy : Read; data object Failed : Read; data class Done(val lines: List<String>) : Read }

/**
 * „Text“ in the photo viewer and for one selected screenshot (picked together 3A): the photo's text read on the
 * phone (no internet), lines to tap and copy, and Als Notiz / Als Aufgabe / Als Termin. Without [nav] (the
 * Galerie opened by another app) only copying is offered.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoTextSheet(load: suspend () -> Bitmap?, nav: Nav?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val read by produceState<Read>(Read.Busy) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                val b = load() ?: return@runCatching Read.Failed
                val page = Ocr.read(b)
                b.recycle()
                val lines = page.lines.sortedWith(compareBy({ it.box.top / 24 }, { it.box.left })).map { it.text.trim() }.filter { it.isNotEmpty() }
                if (lines.isEmpty()) Read.Done(emptyList()) else Read.Done(lines)
            }.getOrDefault(Read.Failed)
        }
    }
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = rs(28)) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Text("Text im Foto", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 4.dp))
            when (val r = read) {
                Read.Busy -> Row(Modifier.fillMaxWidth().padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("Text wird gelesen …", Modifier.padding(start = 12.dp))
                }
                Read.Failed -> Text("Das Foto konnte nicht gelesen werden.", Modifier.padding(24.dp))
                is Read.Done -> if (r.lines.isEmpty()) Text("Kein Text gefunden.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else {
                    val all = r.lines.joinToString("\n")
                    Text("Tippen kopiert eine Zeile.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 24.dp, bottom = 6.dp))
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                        itemsIndexed(r.lines) { i, l ->
                            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
                            Box(Modifier.fillMaxWidth().clickable { copyText(ctx, l, "Text im Foto") }.padding(horizontal = 24.dp, vertical = 10.dp)) {
                                Text(l, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                    val fit = com.multiapp.ui.rememberFitGroup()
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextAct(Icons.Rounded.ContentCopy, "Alles kopieren", fit) { copyText(ctx, all, "Text im Foto") }
                        if (nav != null) {
                            TextAct(Icons.Rounded.StickyNote2, "Als Notiz", fit) { onDismiss(); nav.jump(Mod.NOTIZEN, "text:$all") }
                            TextAct(Icons.Rounded.AddTask, "Als Aufgabe", fit) { onDismiss(); nav.jump(Mod.AUFGABEN, "convert:$all") }
                            TextAct(Icons.Rounded.EventAvailable, "Als Termin", fit) {
                                EventDraft.pending = BookingParser.parse(all)
                                onDismiss(); nav.jump(Mod.KALENDER, "draft")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.TextAct(icon: ImageVector, label: String, fit: com.multiapp.ui.FitGroup, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 8.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, Modifier.size(20.dp))
            com.multiapp.ui.FitText(label, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), group = fit)
        }
    }
}
