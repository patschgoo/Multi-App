package com.multiapp.screens

import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.StickyNote2
import com.multiapp.data.Store
import androidx.compose.material.icons.rounded.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.QrCode
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.multiapp.data.Backup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun partIcon(name: String): ImageVector = when (name) {
    "note" -> Icons.Rounded.StickyNote2
    "event" -> Icons.Rounded.Event
    "phonecal" -> if (Store.prefs.backupCal) Icons.Rounded.EventAvailable else Icons.Rounded.EventBusy
    "auto_stories" -> Icons.Rounded.AutoStories
    "bookmark" -> Icons.Rounded.Bookmark
    "queue_music" -> Icons.Rounded.LibraryMusic
    "description" -> Icons.Rounded.Description
    "qr_code" -> Icons.Rounded.QrCode
    "history" -> Icons.Rounded.History
    "lock" -> Icons.Rounded.Lock
    "image" -> Icons.Rounded.Image
    "add_reaction" -> StickerIcon
    "link" -> Icons.Rounded.Link
    "mic" -> if (Store.prefs.backupRec) Icons.Rounded.Mic else Icons.Rounded.MicOff
    "cleaning" -> Icons.Rounded.CleaningServices
    else -> Icons.Rounded.Checklist
}

/** What a Sicherung (and the „Neues Handy“ file) takes along, one line per part with its count (p17 1A/2A). */
@Composable
fun BackupParts(modifier: Modifier = Modifier, tick: Int = 0) {
    val ctx = LocalContext.current
    val parts by produceState(emptyList<Backup.Part>(), Store.prefs.backupCal to Store.prefs.backupRec, Store.notes.size, Store.tasks.size, Store.localEvents.size, tick) {
        value = withContext(Dispatchers.IO) { runCatching { Backup.parts(ctx) }.getOrDefault(emptyList()) }
    }
    if (parts.isEmpty()) return
    Column(modifier) {
        Text("Was mitkommt", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        parts.forEach { p ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(partIcon(p.icon), null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(p.text, style = MaterialTheme.typography.bodyMedium)
                    if (p.sub != null) Text(p.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (p.count.isNotEmpty()) Text(p.count, Modifier.padding(start = 8.dp), maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
