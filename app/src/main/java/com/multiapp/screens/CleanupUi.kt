package com.multiapp.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.Cleanup
import com.multiapp.ui.IconTile
import com.multiapp.ui.anz
import com.multiapp.ui.fmtDate
import com.multiapp.ui.fmtSize
import com.multiapp.ui.rs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private data class CleanLook(val icon: ImageVector, val color: Color, val title: String, val sub: (Cleanup.Group) -> String)

private fun lookOf(k: Cleanup.Kind) = when (k) {
    Cleanup.Kind.EMPTY_DIRS -> CleanLook(Icons.Rounded.FolderOff, Color(0xFF6B6C74), "Leere Ordner") { g -> anz(g.files.size, "Ordner") }
    Cleanup.Kind.WHATSAPP -> CleanLook(Icons.Rounded.Chat, Color(0xFF25A244), "WhatsApp-Medien älter als 1 Jahr") { g -> anz(g.files.size, "Datei") }
    Cleanup.Kind.DOWNLOADS -> CleanLook(Icons.Rounded.Download, Color(0xFF1E66D0), "Alte Downloads") { g -> "${anz(g.files.size, "Datei")} · über ${Cleanup.DL_DAYS} Tage" }
    Cleanup.Kind.APPS -> CleanLook(Icons.Rounded.Apps, Color(0xFF8C4BC4), "3 Monate nicht benutzte Apps") { g ->
        if (g.needsAccess) "braucht Nutzungszugriff" else anz(g.apps.size, "App") }
    Cleanup.Kind.VIDEOS -> CleanLook(Icons.Rounded.Movie, Color(0xFFD23F3F), "Große Videos") { g -> "${anz(g.files.size, "Video")} über ${Cleanup.VIDEO_MB} MB" }
}

/**
 * „Aufräumen“ (features 20A): one page with everything that could go and the space it frees. A card opens its list
 * (all ticked); „In den Papierkorb“ moves the ticked ones there with „Rückgängig“. Apps only get „Deinstallieren“.
 */
@Composable
fun CleanupPage(refresh: Int, onFile: (File) -> Unit, onDuplicates: () -> Unit, onRules: () -> Unit) {
    val ctx = LocalContext.current
    var again by remember { mutableIntStateOf(0) }
    val groups by produceState<List<Cleanup.Group>?>(null, refresh, again) { value = null; value = withContext(Dispatchers.IO) { Cleanup.scan(ctx) } }
    var open by remember { mutableStateOf<Cleanup.Kind?>(null) }
    // unticked entries (everything starts ticked)
    var off by remember { mutableStateOf(setOf<String>()) }
    val gs = groups
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        item {
            val total = gs?.sumOf { it.bytes } ?: 0L
            Text(if (gs == null) "Suche, was weg kann …" else if (total > 0) "Bis zu ${fmtSize(total)} frei machen" else "Alles schon aufgeräumt",
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        gs?.forEach { g ->
            val lk = lookOf(g.kind)
            val count = if (g.kind == Cleanup.Kind.APPS) g.apps.size else g.files.size
            item(key = g.kind.name) {
                Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp)) {
                    Column {
                        Row(Modifier.fillMaxWidth().clickable(enabled = count > 0 || g.needsAccess) {
                            if (g.needsAccess) com.multiapp.data.ShotIndex.usageSettings(ctx) else open = if (open == g.kind) null else g.kind
                        }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconTile(lk.icon, lk.color, 40.dp)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(lk.title)
                                Text(if (count == 0 && !g.needsAccess) "Nichts gefunden" else lk.sub(g), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (g.bytes > 0) Text(fmtSize(g.bytes), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            if (g.needsAccess) TextButton(onClick = { com.multiapp.data.ShotIndex.usageSettings(ctx) }) { Text("Erlauben") }
                            else if (count > 0) Icon(if (open == g.kind) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                        }
                        if (open == g.kind) {
                            if (g.kind == Cleanup.Kind.APPS) {
                                g.apps.take(60).forEach { a ->
                                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text((if (a.lastUsed > 0) "zuletzt ${fmtDate(a.lastUsed)}" else "lange nicht benutzt") + if (a.bytes > 0) " · ${fmtSize(a.bytes)}" else "",
                                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        TextButton(onClick = {
                                            runCatching { ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:" + a.pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                        }) { Text("Deinstallieren") }
                                    }
                                }
                                TextButton(onClick = { again++ }, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp)) { Text("Neu prüfen") }
                            } else {
                                val shown = g.files.take(200)
                                shown.forEach { f ->
                                    val key = f.absolutePath
                                    Row(Modifier.fillMaxWidth().clickable { if (f.isFile) onFile(f) }.padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(key !in off, { on -> off = if (on) off - key else off + key })
                                        Column(Modifier.weight(1f)) {
                                            Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(listOfNotNull(f.parentFile?.name, if (f.isFile) fmtSize(f.length()) else null, fmtDate(f.lastModified())).joinToString(" · "),
                                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                                if (g.files.size > shown.size) Text("… und ${g.files.size - shown.size} weitere (kommen mit)", Modifier.padding(start = 16.dp),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                val picked = g.files.filter { it.absolutePath !in off }
                                com.multiapp.ui.ButtonRow(listOf(
                                    com.multiapp.ui.Act("In den Papierkorb (${fmtSize(Cleanup.size(picked)).takeIf { Cleanup.size(picked) > 0 } ?: anz(picked.size, "Ordner")})",
                                        look = com.multiapp.ui.BtnLook.FILLED, enabled = picked.isNotEmpty()) {
                                        open = null
                                        com.multiapp.ui.trashWithUndo(ctx, picked) { again++ }
                                    },
                                    com.multiapp.ui.Act(if (picked.isEmpty()) "Alle auswählen" else "Keine auswählen", look = com.multiapp.ui.BtnLook.OUTLINED) {
                                        val all = g.files.map { it.absolutePath }.toSet()
                                        off = if (all.all { it in off }) off - all else off + all
                                    }), Modifier.padding(12.dp))
                            }
                        }
                    }
                }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                TextButton(onClick = onDuplicates) { Icon(Icons.Rounded.ContentCopy, null); Text("  Doppelte Dateien") }
                TextButton(onClick = onRules) { Icon(Icons.Rounded.Rule, null); Text("  Aufräum-Regeln (beim Aufladen)") }
            }
        }
    }
}
