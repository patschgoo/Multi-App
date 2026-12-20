package com.multiapp.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.multiapp.data.Store
import com.multiapp.data.Task

/** Task lists with their colour, emoji and group (picked 5B). Everything lives in [com.multiapp.data.Prefs] (data.json, backup). */
object TaskListMeta {
    val COLORS = listOf(0xFFE53935, 0xFFFB8C00, 0xFFFDD835, 0xFF43A047, 0xFF00897B, 0xFF039BE5, 0xFF3949AB, 0xFF8E24AA, 0xFFD81B60, 0xFF6D4C41, 0xFF757575)
        .map { it.toInt() }
    val EMOJIS = listOf("🛒", "🏠", "💼", "🎁", "📚", "✈️", "💊", "🧹", "💡", "⭐", "🎉", "🐾", "🚗", "💰", "🌱", "🏋️")

    fun emoji(list: String) = Store.prefs.listEmoji[list]
    fun color(list: String) = Store.prefs.listColor[list]

    /** The list name with its emoji in front. */
    fun label(list: String) = emoji(list)?.let { "$it $list" } ?: list

    /** Group of a list, null = none (or a group that no longer exists). */
    fun group(list: String): String? = Store.prefs.listGroup[list]?.takeIf { it in Store.prefs.taskGroups }

    fun all(): List<String> = (listOf(Task.DEFAULT_LIST) + Store.taskLists).distinct()

    /** Lists without a group first, then each group with its lists: (group or null, lists). */
    fun grouped(): List<Pair<String?, List<String>>> {
        val l = all()
        return listOf<Pair<String?, List<String>>>(null to l.filter { group(it) == null }) +
            Store.prefs.taskGroups.distinct().map { g -> g to l.filter { group(it) == g } }
    }

    fun setStyle(list: String, color: Int?, emoji: String?) {
        val p = Store.prefs
        setPrefs(p.copy(
            listColor = if (color == null) p.listColor - list else p.listColor + (list to color),
            listEmoji = if (emoji.isNullOrBlank()) p.listEmoji - list else p.listEmoji + (list to emoji.trim()),
        ))
    }

    fun setGroup(list: String, group: String?) {
        val p = Store.prefs
        val groups = if (group != null && group !in p.taskGroups) p.taskGroups + group else p.taskGroups
        setPrefs(p.copy(listGroup = if (group == null) p.listGroup - list else p.listGroup + (list to group), taskGroups = groups))
    }

    /** A list got a new name: its colour, emoji, group and sort go with it. */
    fun rename(old: String, new: String) {
        val p = Store.prefs
        fun <V> Map<String, V>.moved(): Map<String, V> = this[old]?.let { (this - old) + (new to it) } ?: this
        setPrefs(p.copy(listColor = p.listColor.moved(), listEmoji = p.listEmoji.moved(), listGroup = p.listGroup.moved(), taskSort = p.taskSort.moved()))
    }

    fun renameGroup(old: String, new: String) {
        val p = Store.prefs
        if (new in p.taskGroups) return
        setPrefs(p.copy(taskGroups = p.taskGroups.map { if (it == old) new else it }, listGroup = p.listGroup.mapValues { (_, g) -> if (g == old) new else g }))
    }

    /** The group goes, its lists stay (without a group). */
    fun dissolve(group: String) {
        val p = Store.prefs
        setPrefs(p.copy(taskGroups = p.taskGroups - group, listGroup = p.listGroup.filterValues { it != group }))
    }
}

/** A list chip: emoji, name and a dot in the list's colour; hold for its menu. Same look as the other chips. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ListChip(selected: Boolean, label: String, color: Int?, folder: Boolean = false, open: Boolean = false,
             onLong: (() -> Unit)? = null, menu: @Composable () -> Unit = {}, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box {
        Surface(
            shape = shape,
            color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
            contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            border = if (selected) null else BorderStroke(1.dp, if (folder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
            modifier = Modifier.height(32.dp).clip(shape).combinedClickable(onClick = onClick, onLongClick = onLong),
        ) {
            Row(Modifier.padding(start = if (selected || folder || color != null) 8.dp else 16.dp, end = 16.dp).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                when {
                    selected -> { Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
                    folder -> { Icon(if (open) Icons.Rounded.FolderOpen else Icons.Rounded.Folder, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(8.dp)) }
                    color != null -> { Box(Modifier.size(10.dp).clip(CircleShape).background(Color(color))); Spacer(Modifier.width(8.dp)) }
                }
                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, fontWeight = if (folder) FontWeight.Medium else null)
            }
        }
        menu()
    }
}

/** „Farbe und Symbol …“ of a list. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListStyleDialog(list: String, onDismiss: () -> Unit) {
    var color by remember { mutableStateOf(TaskListMeta.color(list)) }
    var emoji by remember { mutableStateOf(TaskListMeta.emoji(list).orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Farbe und Symbol") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text((if (emoji.isNotBlank()) "$emoji " else "") + list, style = MaterialTheme.typography.titleMedium,
                    color = color?.let { Color(it) } ?: MaterialTheme.colorScheme.onSurface)
                Text("Farbe", Modifier.padding(top = 12.dp, bottom = 6.dp), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(34.dp).clip(CircleShape).border(2.dp, if (color == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { color = null }, contentAlignment = Alignment.Center) { Text("–") }
                    TaskListMeta.COLORS.forEach { c ->
                        Box(Modifier.size(34.dp).clip(CircleShape).background(Color(c))
                            .border(if (color == c) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape).clickable { color = c },
                            contentAlignment = Alignment.Center) { if (color == c) Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = Color.White) }
                    }
                }
                Text("Symbol", Modifier.padding(top = 14.dp, bottom = 6.dp), style = MaterialTheme.typography.labelLarge)
                OutlinedTextField(emoji, { v -> emoji = firstSymbol(v.trim()) }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Emoji eintippen oder unten wählen") })
                FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TaskListMeta.EMOJIS.forEach { e ->
                        Text(e, Modifier.clip(RoundedCornerShape(8.dp)).clickable { emoji = e }
                            .then(if (emoji == e) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier).padding(6.dp),
                            style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { TaskListMeta.setStyle(list, color, emoji); onDismiss() }) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

/** „In Gruppe …“: put a list into a group (folder of lists), take it out, or make a new group. */
@Composable
fun ListGroupDialog(list: String, onDismiss: () -> Unit) {
    var newGroup by remember { mutableStateOf(false) }
    val cur = TaskListMeta.group(list)
    if (newGroup) {
        NameDialog("Neue Gruppe", "") { name ->
            val n = name?.trim()
            if (!n.isNullOrBlank()) TaskListMeta.setGroup(list, n)
            onDismiss()
        }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("„${TaskListMeta.label(list)}“ in Gruppe") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                (listOf<String?>(null) + Store.prefs.taskGroups).forEach { g ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { TaskListMeta.setGroup(list, g); onDismiss() }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(cur == g, null)
                        if (g != null) Icon(Icons.Rounded.Folder, null, Modifier.padding(start = 8.dp).size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(g ?: "Keine Gruppe", Modifier.padding(start = 8.dp))
                    }
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { newGroup = true }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CreateNewFolder, null, Modifier.padding(start = 12.dp).size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Neue Gruppe …", Modifier.padding(start = 12.dp), color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

/** The first symbol a person sees (a whole emoji, also 👨‍👩‍👧 or 🇩🇪), never half of one. */
internal fun firstSymbol(v: String): String {
    if (v.isEmpty()) return v
    val bi = android.icu.text.BreakIterator.getCharacterInstance()
    bi.setText(v)
    val end = bi.next()
    return if (end == android.icu.text.BreakIterator.DONE) v else v.substring(0, end)
}
