package com.multiapp.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.multiapp.data.Note
import com.multiapp.data.NoteExtras
import com.multiapp.data.NoteMarkup
import com.multiapp.data.Store
import com.multiapp.ui.rs

/**
 * The formatting bar over the keyboard (features 6A, 6C). 6A: fett, kursiv, Überschrift, Liste, Nummern, Häkchen,
 * [[Verweis]]. „Volle Formatierung“ (6C, Einstellungen › Notizen) adds unterstrichen, Farbe and Größe.
 */
@Composable
fun NoteFormatBar(v: TextFieldValue, fg: Color, onChange: (TextFieldValue) -> Unit) {
    val rich = NoteExtras.format == 1
    var colors by remember { mutableStateOf(false) }
    var sizes by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().background(fg.copy(alpha = .08f)).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically) {
        @Composable fun B(icon: ImageVector, label: String, onClick: () -> Unit) {
            Box(Modifier.size(44.dp).clip(rs(10)).clickable(onClick = onClick), contentAlignment = Alignment.Center) { Icon(icon, label, tint = fg) }
        }
        B(Icons.Rounded.FormatBold, "Fett") { onChange(NoteMarkup.wrap(v, "**")) }
        B(Icons.Rounded.FormatItalic, "Kursiv") { onChange(NoteMarkup.wrap(v, "*")) }
        B(Icons.Rounded.Title, "Überschrift") { onChange(NoteMarkup.linePrefix(v, "# ")) }
        B(Icons.AutoMirrored.Rounded.FormatListBulleted, "Liste") { onChange(NoteMarkup.linePrefix(v, "- ")) }
        B(Icons.Rounded.FormatListNumbered, "Nummern") { onChange(NoteMarkup.linePrefix(v, "1. ")) }
        B(Icons.Rounded.CheckBox, "Häkchen") { onChange(NoteMarkup.linePrefix(v, "[ ] ")) }
        B(Icons.Rounded.Link, "Verweis auf Notiz") { onChange(NoteMarkup.wrap(v, "[[", "]]")) }
        if (rich) {
            B(Icons.Rounded.FormatUnderlined, "Unterstrichen") { onChange(NoteMarkup.wrap(v, "<u>", "</u>")) }
            B(Icons.Rounded.FormatStrikethrough, "Durchgestrichen") { onChange(NoteMarkup.wrap(v, "~~")) }
            Box {
                B(Icons.Rounded.FormatColorText, "Farbe") { colors = true }
                DropdownMenu(colors, { colors = false }) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NoteMarkup.Colors.forEach { hex ->
                            Box(Modifier.size(28.dp).clip(CircleShape).background(Color(android.graphics.Color.parseColor(hex)))
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                .clickable { colors = false; onChange(NoteMarkup.wrap(v, "<f $hex>", "</f>")) })
                        }
                    }
                }
            }
            Box {
                B(Icons.Rounded.FormatSize, "Größe") { sizes = true }
                DropdownMenu(sizes, { sizes = false }) {
                    DropdownMenuItem(text = { Text("Groß") }, onClick = { sizes = false; onChange(NoteMarkup.wrap(v, "<big>", "</big>")) })
                    DropdownMenuItem(text = { Text("Klein") }, onClick = { sizes = false; onChange(NoteMarkup.wrap(v, "<small>", "</small>")) })
                }
            }
        }
    }
}

/** Notes this note links to with [[Titel]], and „Verlinkt von“ (features 7A). Tap opens; a missing note can be made. */
@Composable
fun NoteLinksPanel(n: Note, body: String, fg: Color, onOpen: (Long) -> Unit, onCreate: (String) -> Unit) {
    if (n.locked) return
    val out = remember(body) { NoteMarkup.links(body) }
    val title = n.title.trim()
    val from = if (title.isEmpty()) emptyList() else Store.notes.filter { o ->
        o.id != n.id && !o.locked && !o.checklist && NoteMarkup.links(o.body).any { it.equals(title, ignoreCase = true) }
    }
    if (out.isEmpty() && from.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        if (out.isNotEmpty()) {
            Text("Verweise", style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = .7f))
            out.forEach { t ->
                val target = Store.notes.firstOrNull { it.title.trim().equals(t, ignoreCase = true) && !it.archived }
                    ?: Store.notes.firstOrNull { it.title.trim().equals(t, ignoreCase = true) }
                LinkLine(if (target == null) "$t (neu anlegen)" else t, fg, target == null) { if (target != null) onOpen(target.id) else onCreate(t) }
            }
        }
        if (from.isNotEmpty()) {
            Spacer(Modifier.size(6.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(fg.copy(alpha = .15f)))
            Text("Verlinkt von", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = .7f))
            from.forEach { o -> LinkLine(o.displayTitle, fg, false) { onOpen(o.id) } }
        }
    }
}

@Composable
private fun LinkLine(t: String, fg: Color, faint: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(rs(10)).clickable(onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.StickyNote2, null, Modifier.size(18.dp), tint = fg.copy(alpha = .7f))
        Spacer(Modifier.width(10.dp))
        Text(t, color = if (faint) fg.copy(alpha = .6f) else MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
    }
}

/** #tags of all open notes with their counts, most used first (features 7A: chips next to the folders). */
fun noteTagCounts(): List<Pair<String, Int>> {
    val m = HashMap<String, Int>()
    Store.notes.forEach { n -> if (!n.locked && !n.archived) NoteMarkup.tags(n.body + "\n" + n.title).forEach { t -> m[t] = (m[t] ?: 0) + 1 } }
    return m.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key to it.value }
}

/** Does the note have this #tag (lower case, without #)? */
fun Note.hasTag(tag: String): Boolean = !locked && tag in NoteMarkup.tags(body + "\n" + title)
