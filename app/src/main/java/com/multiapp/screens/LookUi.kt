package com.multiapp.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.multiapp.data.Design
import com.multiapp.data.Look
import kotlin.math.roundToInt
import com.multiapp.data.Store
import com.multiapp.ui.Accents
import com.multiapp.ui.fontFamily
import com.multiapp.ui.rs
import com.multiapp.ui.toast

fun setLook(l: Look) { Store.look = l; Store.save() }

/** One row of equally wide choice chips that fills the width (person's rule: no wasted space). [byText]: a longer label gets more room, so all stay larger (check 0102, 10A). */
@Composable
fun ChoiceRow(options: List<String>, selected: Int, modifier: Modifier = Modifier, byText: Boolean = false, onPick: (Int) -> Unit) {
    // Chips with little padding; all labels of the row shrink together to one size when space is short
    val group = com.multiapp.ui.rememberFitGroup()
    val cs = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { i, o ->
            val on = selected == i
            Surface(selected = on, onClick = { onPick(i) }, modifier = Modifier.weight(if (byText) o.length + 3f else 1f).heightIn(min = 32.dp),
                shape = MaterialTheme.shapes.small, color = if (on) cs.secondaryContainer else Color.Transparent,
                contentColor = if (on) cs.onSecondaryContainer else cs.onSurfaceVariant,
                border = if (on) null else androidx.compose.foundation.BorderStroke(1.dp, cs.outlineVariant)) {
                Box(Modifier.padding(horizontal = 4.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                    com.multiapp.ui.FitText(o, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelLarge, group = group)
                }
            }
        }
    }
}

@Composable
fun Label(t: String, top: Int = 10) = Text(t, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = top.dp, bottom = 2.dp))

@Composable
fun LookSlider(title: String, value: Float, range: ClosedFloatingPointRange<Float>, shown: String, steps: Int = 0, onChange: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(title, Modifier.weight(1f))
        Text(shown, color = MaterialTheme.colorScheme.primary)
    }
    Slider(value, onChange, valueRange = range, steps = steps)
}

/** Einstellungen › Aussehen, below the accent colours: wallpaper colours, style, see-through, gradient, corners, font, text size. */
@Composable
fun LookExtras() {
    val l = Store.look
    if (Build.VERSION.SDK_INT >= 31)
        PrefSwitch("Farben vom Hintergrundbild", "Material You: die App nimmt die Farben deines Wallpapers", l.dynamic, def = com.multiapp.data.Look().dynamic) { setLook(l.copy(dynamic = it)) }
    Label("Farbstil")
    ChoiceRow(listOf("Lebhaft", "Pastell", "Neutral", "Mono"), l.colorStyle) { setLook(l.copy(colorStyle = it)) }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val cs = MaterialTheme.colorScheme
        listOf(cs.primary, cs.primaryContainer, cs.secondaryContainer, cs.surfaceContainerHigh, cs.onPrimaryContainer).forEach { c ->
            Box(Modifier.weight(1f).height(16.dp).clip(rs(6)).background(c))
        }
    }
    HorizontalDivider(Modifier.padding(vertical = 8.dp))
    PrefSwitch("Durchsichtig", "Das Hintergrundbild deines Handys scheint durch die App", l.seeThrough, def = com.multiapp.data.Look().seeThrough) { setLook(l.copy(seeThrough = it)) }
    if (l.seeThrough) {
        val amount = l.seeAmount.coerceIn(.1f, Look.SEE_MAX)
        LookSlider("Wie viel durchscheint", amount, .1f..Look.SEE_MAX, "${(amount * 100).roundToInt()} %") { setLook(Store.look.copy(seeAmount = it)) }
        PrefSwitch("Milchglas", if (android.os.Build.VERSION.SDK_INT >= 31) "Seiten und Auswahlen über der App zeigen den Hintergrund verschwommen. Aus: deckend"
            else "Braucht Android 12. Auf diesem Handy sind Seiten und Auswahlen über der App deckend", l.frost, def = com.multiapp.data.Look().frost) { setLook(Store.look.copy(frost = it)) }
    }
    PrefSwitch("Farbverlauf auf der Startseite", "Sanfter Verlauf in deiner Akzentfarbe oben", l.gradient, def = com.multiapp.data.Look().gradient) { setLook(l.copy(gradient = it)) }
    HorizontalDivider(Modifier.padding(vertical = 8.dp))
    LookSlider("Ecken", l.corners.toFloat(), 0f..32f, when { l.corners < 6 -> "Eckig"; l.corners < 16 -> "Leicht rund"; l.corners < 26 -> "Rund"; else -> "Sehr rund" }) {
        setLook(Store.look.copy(corners = it.toInt()))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf(4, 12, 20, 30).forEach { r ->
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(r.dp)).background(if (kotlin.math.abs(l.corners - r) < 5) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable { setLook(l.copy(corners = r)) }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(20.dp))
            }
        }
    }
    Text("Gilt für Kacheln, Karten und Dialoge", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    HorizontalDivider(Modifier.padding(vertical = 8.dp))
    Label("Schrift", 0)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("System", "Rund", "Serif", "Mono").forEachIndexed { i, n ->
            val on = l.font == i
            Column(Modifier.weight(1f).clip(rs(12)).background(if (on) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                .border(1.dp, if (on) Color.Transparent else MaterialTheme.colorScheme.outlineVariant, rs(12))
                .clickable { setLook(l.copy(font = i)) }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Aa", fontFamily = fontFamily(i), style = MaterialTheme.typography.titleLarge)
                Text(n, fontFamily = fontFamily(i), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    TextSizePref()
}

/** Text size of the app; also on the „Einfach“ page of Aussehen. */
@Composable
internal fun TextSizePref() {
    val l = Store.look
    LookSlider("Textgröße", l.textScale, .8f..1.4f, "${(l.textScale * 100).toInt()} %", steps = 11) { setLook(Store.look.copy(textScale = (it * 20).toInt() / 20f)) }
}

/** Einstellungen › Designs: built-in designs, your own, share and load. */
@Composable
fun DesignsSection() {
    val ctx = LocalContext.current
    var saving by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    val l = Store.look
    Text("Ein Tipp stellt Hintergrund, Farbe, Ecken und Schrift zusammen um.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (l.designs.isNotEmpty()) Text("Eigene Designs: lange drücken zum Umbenennen, Teilen oder Löschen.", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
    val all = Design.builtins.map { it to false } + l.designs.map { it to true }
    all.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (d, own) -> DesignCard(d, own, Modifier.weight(1f)) }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    com.multiapp.ui.SymbolRow(listOf(
        com.multiapp.ui.Act("Speichern", Icons.Rounded.Add) { saving = true },
        com.multiapp.ui.Act("Teilen", Icons.Rounded.Share) {
            val code = currentDesign("Mein Design").code()
            ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                .putExtra(android.content.Intent.EXTRA_TEXT, code), "Design teilen"))
        },
        com.multiapp.ui.Act("Laden", Icons.Rounded.ContentPaste) { loading = true }), Modifier.padding(top = 10.dp))
    if (saving) {
        var name by remember { mutableStateOf("Mein Design") }
        AlertDialog(onDismissRequest = { saving = false }, title = { Text("Aktuelles Design speichern") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name") }) },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { setLook(Store.look.copy(designs = Store.look.designs + currentDesign(name.trim()))); saving = false }) { Text("Speichern") } },
            dismissButton = { TextButton(onClick = { saving = false }) { Text("Abbrechen") } })
    }
    if (loading) {
        var code by remember { mutableStateOf("") }
        val d = Design.fromCode(code)
        AlertDialog(onDismissRequest = { loading = false }, title = { Text("Design laden") },
            text = {
                Column {
                    OutlinedTextField(code, { code = it }, label = { Text("Code „MA-THEME-…“") }, isError = code.isNotBlank() && d == null, maxLines = 4)
                    if (d != null) Text("Gefunden: ${d.name}", color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp))
                }
            },
            confirmButton = { TextButton(enabled = d != null, onClick = {
                d?.let { applyDesign(it); setLook(Store.look.copy(designs = Store.look.designs + it)); toast(ctx, "„${it.name}“ übernommen") }
                loading = false
            }) { Text("Übernehmen") } },
            dismissButton = { TextButton(onClick = { loading = false }) { Text("Abbrechen") } })
    }
}

private fun currentDesign(name: String): Design {
    val s = Store.settings; val l = Store.look
    val accent = if (s.accent == Accents.size) s.customAccent else (Accents.getOrNull(s.accent)?.second?.toArgb() ?: 0xFF3755C3.toInt())
    return Design(name, accent, s.black, l.bg, l.colorStyle, l.corners, l.font, l.tileStyle, l.gradient)
}

fun applyDesign(d: Design) {
    val idx = Accents.indexOfFirst { it.second.toArgb() == d.accent }
    Store.settings = Store.settings.copy(accent = if (idx >= 0) idx else Accents.size, customAccent = if (idx >= 0) Store.settings.customAccent else d.accent, black = d.black)
    setLook(Store.look.copy(dynamic = false, bg = d.bg, colorStyle = d.colorStyle, corners = d.corners, font = d.font, tileStyle = d.tileStyle, gradient = d.gradient))
}

/** Deletes an own design with „Design gelöscht · Rückgängig“ (bugs 18A); Rückgängig puts it back at its place. */
private fun deleteDesign(d: Design) {
    val before = Store.look.designs
    val i = before.indexOf(d)
    if (i < 0) return
    setLook(Store.look.copy(designs = before - d))
    com.multiapp.ui.Undo.show("Design „${d.name}“ gelöscht") {
        val now = Store.look.designs
        if (d !in now) setLook(Store.look.copy(designs = now.toMutableList().apply { add(i.coerceAtMost(size), d) }))
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun DesignCard(d: Design, own: Boolean, modifier: Modifier) {
    val ctx = LocalContext.current
    val bg = if (d.bg != 0) Color(d.bg) else if (d.black) Color.Black else Color(0xFF121318)
    val acc = Color(d.accent)
    val card = Color(androidx.core.graphics.ColorUtils.blendARGB(if (d.bg != 0) d.bg else 0xFF121318.toInt(), 0xFFFFFFFF.toInt(), .07f))
    val selected = currentDesign(d.name).copy(name = d.name) == d
    // own designs: long-press opens Anwenden, Umbenennen, Teilen, Löschen, like the tile styles (bugs 18A; no more 28 dp bin)
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    if (renaming) {
        var name by remember { mutableStateOf(d.name) }
        AlertDialog(onDismissRequest = { renaming = false }, title = { Text("Design umbenennen") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name") }) },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = {
                val n = d.copy(name = name.trim())
                setLook(Store.look.copy(designs = Store.look.designs.map { if (it == d) n else it }))
                renaming = false
            }) { Text("Speichern") } },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Abbrechen") } })
    }
    Box(modifier) {
    androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
        androidx.compose.material3.DropdownMenuItem(text = { Text("Anwenden") }, onClick = { menu = false; applyDesign(d) })
        androidx.compose.material3.DropdownMenuItem(text = { Text("Umbenennen") }, onClick = { menu = false; renaming = true })
        androidx.compose.material3.DropdownMenuItem(text = { Text("Teilen") }, onClick = {
            menu = false
            ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                .putExtra(android.content.Intent.EXTRA_TEXT, d.code()), "Design teilen"))
        })
        androidx.compose.material3.DropdownMenuItem(text = { Text("Löschen") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menu = false; deleteDesign(d) })
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
        .combinedClickable(onLongClick = if (own) ({ menu = true }) else null, onLongClickLabel = if (own) "Menü" else null) { applyDesign(d) }) {
        Column(Modifier.fillMaxWidth().background(bg).padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf(Icons.Rounded.CalendarMonth, Icons.Rounded.TaskAlt).forEach {
                    Box(Modifier.weight(1f).height(26.dp).clip(RoundedCornerShape((d.corners / 3).dp)).background(card), contentAlignment = Alignment.Center) { Icon(it, null, Modifier.size(15.dp), tint = acc) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.weight(1f).height(26.dp).clip(RoundedCornerShape((d.corners / 3).dp)).background(card), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.StickyNote2, null, Modifier.size(15.dp), tint = acc) }
                Box(Modifier.weight(1f).height(26.dp).clip(RoundedCornerShape((d.corners / 3).dp)).background(acc))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
            Text(d.name, Modifier.weight(1f).padding(start = 2.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, fontFamily = fontFamily(d.font))
        }
    }
    }
}

/** Einstellungen › App-Symbol: ready-made icons first, then shape, background and colour to build your own. */
@Composable
fun IconSection() {
    val ctx = LocalContext.current
    val l = Store.look
    var own by remember { mutableStateOf(false) }
    fun set(g: Int, b: Int, c: Int) = com.multiapp.data.AppIcons.set(ctx, g, b, c)
    Text("So erscheint Multi-App auf dem Startbildschirm. Der Startbildschirm braucht ein paar Sekunden für das neue Symbol.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Label("Fertige Symbole")
    com.multiapp.data.AppIcons.gallery.chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            row.forEach { (g, b, c) ->
                IconPreview(g, b, c, g == l.iconShape && b == l.iconStyle && c == l.iconColor, 56.dp) { set(g, b, c) }
            }
        }
    }
    Surface(onClick = { own = !own }, shape = rs(14), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Tune, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("Eigenes Symbol zusammenstellen")
                Text("Form, Hintergrund und Farbe selbst wählen", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(if (own) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
        }
    }
    if (!own) return
    // Big preview, round and with corners, as launchers differ
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        IconPreview(l.iconShape, l.iconStyle, l.iconColor, false, 96.dp)
        Spacer(Modifier.width(18.dp))
        IconPreview(l.iconShape, l.iconStyle, l.iconColor, false, 56.dp, shape = rs(16))
    }
    Label("Form")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        com.multiapp.data.AppIcons.shapes.forEachIndexed { g, name ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconPreview(g, l.iconStyle, l.iconColor, g == l.iconShape, 46.dp) { set(g, l.iconStyle, l.iconColor) }
                com.multiapp.ui.FitText(name, Modifier.width(58.dp).padding(top = 2.dp), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    Label("Hintergrund")
    com.multiapp.data.AppIcons.backgrounds.indices.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            row.forEach { b ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    IconPreview(l.iconShape, b, l.iconColor, b == l.iconStyle, 46.dp) { set(l.iconShape, b, l.iconColor) }
                    Text(com.multiapp.data.AppIcons.backgrounds[b], style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    }
    Label("Farbe")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Accents.forEachIndexed { i, (n, c) ->
            Box(Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).background(c)
                .border(if (l.iconColor == i) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                .clickable { set(l.iconShape, l.iconStyle, i) }, contentAlignment = Alignment.Center) {
                if (l.iconColor == i) Icon(Icons.Rounded.Check, n, tint = Color.White)
            }
        }
    }
    TextButton(onClick = { set(l.iconShape, l.iconStyle, Store.settings.accent.coerceIn(0, Accents.lastIndex)) }) { Text("Wie Akzentfarbe") }
}

/** Einstellungen › App-Symbol: a symbol of its own in the phone's app list for each area (picked 5A, 2026-12-22). */
@Composable
fun AreaIconSection() {
    val ctx = LocalContext.current
    val on = Store.prefs.areaIcons
    Text("Zeigt einen Bereich zusätzlich als eigene App in der App-Liste, auch für Ordner und die untere Leiste. Er öffnet sich in seinem eigenen Fenster, Zurück beendet ihn.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
    orderedTiles(Store.settings).filter { it in com.multiapp.data.AreaIcons.mods }.forEach { m ->
        fun set(v: Boolean) = com.multiapp.data.AreaIcons.set(ctx, m, v)
        Row(Modifier.fillMaxWidth().clip(rs(12)).clickable { set(m.name !in on) }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            com.multiapp.ui.IconTile(m.icon, m.color, 36.dp)
            Text(m.title, Modifier.weight(1f).padding(horizontal = 14.dp))
            androidx.compose.material3.Switch(m.name in on, { set(it) })
        }
    }
}

/** One app icon as the launcher shows it: background plus the generated foreground, cut to [shape]. */
@Composable
private fun IconPreview(g: Int, b: Int, color: Int, selected: Boolean, size: androidx.compose.ui.unit.Dp,
                        shape: androidx.compose.ui.graphics.Shape = CircleShape, onClick: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val c = Accents.getOrElse(color) { Accents[0] }.second
    val bg = when (b) {
        1 -> Brush.linearGradient(listOf(Color(0xFF1B1C22), Color(0xFF1B1C22)))
        2 -> Brush.linearGradient(listOf(Color.White, Color.White))
        3 -> Brush.linearGradient(listOf(c, Color(androidx.core.graphics.ColorUtils.blendARGB(c.toArgb(), 0xFFFF4081.toInt(), .6f))))
        4 -> Brush.linearGradient(listOf(Color(0xFF0B0B10), Color(0xFF0B0B10)))
        5 -> Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
        else -> Brush.linearGradient(listOf(c, c))
    }
    val fg = remember(g, b, color) { com.multiapp.data.AppIcons.foreground(ctx, g, b, color) }
    Box(Modifier.size(size + 8.dp).border(if (selected) 3.dp else 0.dp, if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent, shape)
        .clip(shape).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).clip(shape).background(bg), contentAlignment = Alignment.Center) {
            // The foreground is 108 units with the visible part in the middle 72, so draw it 1.5 times as big
            if (fg != 0) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(fg), null, Modifier.requiredSize(size * 1.5f))
        }
    }
}

/** Looks of the 1 × 1 app widgets, the default first. */
internal val TILE_LOOKS = listOf(2 to "Rund, durchsichtig", 0 to "Farbige Kachel, Name darunter", 1 to "Name in der Kachel")

/** 1 × 1 app widgets as they look on the home screen, on a wallpaper-like background. */
@Composable
internal fun TilePreview(classes: List<Class<*>>, look: Int, tool: String? = null) {
    val ctx = LocalContext.current
    // drawn again when something they show changes
    val key = listOf(look, tool, Store.look.wTileTheme, Store.settings.themeMode, Store.look.tileColors, Store.look.tileIcons)
    Row(Modifier.fillMaxWidth().clip(rs(18)).background(Brush.linearGradient(listOf(Color(0xFF8FB4DC), Color(0xFFE3CF98), Color(0xFF4C6B52)))).padding(12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly) {
        classes.forEach { c ->
            androidx.compose.runtime.key(c, key) {
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { x ->
                        android.widget.FrameLayout(x).also { f -> runCatching { f.addView(com.multiapp.data.AppTiles.views(ctx, c, 0, look, tool = tool).apply(ctx, f)) } }
                    },
                    modifier = Modifier.width(76.dp).height(88.dp),
                )
            }
        }
    }
}

/** Einstellungen › Widgets: the look of the 1 × 1 app widgets, dark or light (picked 2A: like the app by default). */
@Composable
fun AppTilesSection() {
    val ctx = LocalContext.current
    val l = Store.look
    fun set(n: Look) { setLook(n); com.multiapp.data.Widgets.requestUpdate(ctx); com.multiapp.data.Widgets.publishPreviews(ctx) }
    TilePreview(com.multiapp.data.AppTiles.classes.take(4), l.wTile)
    PrefChoice("Aussehen", "Für jede App und jedes Werkzeug gibt es ein kleines Widget: Startbildschirm lange drücken › Widgets › Multi-App", TILE_LOOKS.map { it.second },
        TILE_LOOKS.indexOfFirst { it.first == l.wTile }.coerceAtLeast(0), def = 0) { set(l.copy(wTile = TILE_LOOKS[it].first)) }
    PrefChoice("Hell oder dunkel", "Gilt auch für App-Widgets, die schon auf dem Startbildschirm sind", listOf("Wie die App", "Immer dunkel", "Immer hell"),
        when (l.wTileTheme) { 2 -> 1; 1 -> 2; else -> 0 }, def = 0) { set(l.copy(wTileTheme = when (it) { 1 -> 2; 2 -> 1; else -> 0 })) }
}

/**
 * Einstellungen › Widgets: the look of every widget that has no look of its own (a widget gets its own by holding it
 * › Einstellungen), with a live preview of a real widget: style (default Glas, pick 3), Deckkraft, colours, text size.
 */
@Composable
fun WidgetLookSection() {
    val ctx = LocalContext.current
    val l = Store.look
    fun set(n: Look) { setLook(n); com.multiapp.data.Widgets.requestUpdate(ctx); com.multiapp.data.Widgets.publishPreviews(ctx) }
    val wl = com.multiapp.data.Widgets.WLook(l.wStyle, l.wAlpha, l.wColors, l.wTheme, l.wText, l.wCorner)
    Box(Modifier.fillMaxWidth().clip(rs(18)).background(Brush.linearGradient(listOf(Color(0xFF8FB4DC), Color(0xFFE3CF98), Color(0xFF4C6B52)))).padding(14.dp)) {
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { android.widget.FrameLayout(it) },
            modifier = Modifier.fillMaxWidth().height(150.dp),
            update = { frame ->
                frame.removeAllViews()
                val rv = runCatching { com.multiapp.data.Widgets.forWidget(0) { com.multiapp.data.Widgets.example(ctx, com.multiapp.data.TodayWidget::class.java, wl) } }.getOrNull()
                rv?.let { r -> runCatching { frame.addView(r.apply(ctx, frame)) } }
            },
        )
    }
    Label("Stil", 0)
    val names = if (android.os.Build.VERSION.SDK_INT >= 31) listOf("Glas", "Fläche", "Ohne", "Kontur", "Hintergrund") else listOf("Glas", "Fläche", "Ohne", "Kontur")
    val styleOf = listOf(1, 0, 2, 3, 4)
    ChoiceRow(names, styleOf.indexOf(l.wStyle).coerceAtLeast(0)) { set(l.copy(wStyle = styleOf[it])) }
    if (l.wStyle == 0 || l.wStyle == 1 || l.wStyle == 4)
        LookSlider("Deckkraft", l.wAlpha, 0f..1f, "${(l.wAlpha * 100).toInt()} %") { set(Store.look.copy(wAlpha = it)) }
    if (l.wStyle == 0 || l.wStyle == 1) {
        Label("Farben", 0)
        ChoiceRow(listOf("Wie die App", "Klassisch blau"), l.wColors) { set(l.copy(wColors = it)) }
        ChoiceRow(listOf(if (l.wColors == 0) "Wie App" else "Wie Handy", "Hell", "Dunkel"), l.wTheme) { set(l.copy(wTheme = it)) }
    }
    LookSlider("Textgröße", l.wText, .8f..1.4f, "${(l.wText * 100).toInt()} %", steps = 5) { set(Store.look.copy(wText = (it * 10).toInt() / 10f)) }
    // corners (notes pick 1A): like the app's Ecken, or square / a little round / round
    Text("Ecken", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    ChoiceRow(listOf("Wie die App", "Eckig", "Leicht", "Rund"), listOf(-1, 0, 2, 4).indexOf(l.wCorner).coerceAtLeast(0)) {
        set(Store.look.copy(wCorner = listOf(-1, 0, 2, 4)[it]))
    }
    Text("Gilt für alle Widgets ohne eigenes Aussehen. Ein Widget einzeln ändern: auf dem Startbildschirm gedrückt halten › Einstellungen.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
}


/** Einstellungen › Aussehen: size of all grids, Listen-Stil (Flach / Karten) and the colour of notifications. */
@Composable
fun ListAndNotifLook() {
    val l = Store.look
    GridSizeRow()
    AllRowsSize()
    Label("Listen-Stil")
    ChoiceRow(listOf("Flach", "Karten"), l.listStyle) { setLook(Store.look.copy(listStyle = it)) }
    Text(if (l.listStyle == 0) "Zeilen über die ganze Breite mit dünnen Linien dazwischen" else "Aufgaben, Termine, Wecker und Gewohnheiten als Karten mit Abstand",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Label("Farbe der Benachrichtigungen")
    ChoiceRow(listOf("Bereichsfarbe", "Akzentfarbe"), l.notifColor) { setLook(Store.look.copy(notifColor = it)) }
    Text(if (l.notifColor == 0) "Uhr blau, Aufgaben grün, Musik lila, Dateien orange …" else "Alle Benachrichtigungen in deiner Akzentfarbe",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Einstellungen › Bedienung: animations, vibration, swiping between areas, confetti. */
@Composable
fun FeelSection() {
    val l = Store.look
    Label("Animationen", 0)
    ChoiceRow(listOf("Aus", "Schnell", "Normal", "Verspielt"), l.anim) { setLook(l.copy(anim = it)) }
    PrefSwitch("Vibration bei Aktionen", "Abhaken, Löschen, Speichern", l.haptics, def = com.multiapp.data.Look().haptics) { setLook(l.copy(haptics = it)) }
    if (l.haptics) ChoiceRow(listOf("Leicht", "Mittel", "Stark"), l.hapticStrength) { setLook(l.copy(hapticStrength = it)) }
    PrefSwitch("Wischen zwischen Bereichen", "Nach links oder rechts zum nächsten Bereich der Startseite", l.swipeModules, def = com.multiapp.data.Look().swipeModules) { setLook(l.copy(swipeModules = it)) }
    PrefSwitch("Konfetti", "Wenn alle Aufgaben einer Liste erledigt sind", l.confetti, def = com.multiapp.data.Look().confetti) { setLook(l.copy(confetti = it)) }
    val p = Store.prefs
    PrefSwitch("Zurück aus Dateien-Bereichen zur Startseite", "Audio, Dokumente, E-Books … gehen mit Zurück direkt zur Startseite statt zu Dateien", p.catBackStart, def = com.multiapp.data.Prefs().catBackStart) {
        setPrefs(p.copy(catBackStart = it))
    }
    PrefSwitch("Letzten Tab merken", "Uhr und Rechner öffnen auf dem Tab, den du zuletzt benutzt hast", p.lastTabs, def = com.multiapp.data.Prefs().lastTabs) { setPrefs(p.copy(lastTabs = it)) }
    SwitcherSetting()
}

/** Einstellungen › Rechner: keys, vibration, sound, decimal separator and places. */
@Composable
fun CalcPrefs() {
    val l = Store.look
    Label("Tasten", 0)
    ChoiceRow(listOf("Rund", "Eckig", "Flach"), l.keyStyle) { setLook(l.copy(keyStyle = it)) }
    PrefSwitch("Vibration beim Tippen", null, l.keyVibrate, def = com.multiapp.data.Look().keyVibrate) { setLook(l.copy(keyVibrate = it)) }
    PrefSwitch("Tastenton", null, l.keySound, def = com.multiapp.data.Look().keySound) { setLook(l.copy(keySound = it)) }
    Label("Dezimalzeichen")
    ChoiceRow(listOf(", (Komma)", ". (Punkt)"), if (l.decimalPoint) 1 else 0) { setLook(l.copy(decimalPoint = it == 1)) }
    Label("Nachkommastellen")
    val opts = listOf(0, 2, 4, 10)
    ChoiceRow(listOf("Auto", "2", "4", "10"), opts.indexOf(l.decimals).coerceAtLeast(0)) { setLook(l.copy(decimals = opts[it])) }
    // picked 24A and 24B: both off at the start, the Rechner stays as it was
    Label("Mehr")
    PrefSwitch("Brüche", "Ergebnisse wie ½ oder 1 ¾ statt 0,5. Taste „a/b“ oder Tippen aufs Ergebnis wechselt zur Kommazahl.",
        Store.prefs.calcFrac, def = false) { setPrefs(Store.prefs.copy(calcFrac = it)) }
    PrefSwitch("Tab „Programmierer“", "Ganze Zahlen in HEX, DEC, OCT und BIN, mit AND, OR, XOR, NOT und Verschieben.",
        Store.prefs.calcProg, def = false) { setPrefs(Store.prefs.copy(calcProg = it)) }
}
