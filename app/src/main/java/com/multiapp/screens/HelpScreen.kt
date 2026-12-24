package com.multiapp.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.multiapp.data.Help
import com.multiapp.data.HelpTopic
import com.multiapp.data.Updater
import com.multiapp.ui.IconTile
import androidx.compose.material.icons.rounded.RecordVoiceOver
import com.multiapp.ui.Mod
import com.multiapp.ui.Nav
import com.multiapp.ui.rs
import com.multiapp.ui.symbol
import com.multiapp.ui.tint

/** Symbol and colour of the help chapters that are no area of their own. */
private val topicLook: Map<String, Pair<ImageVector, Color>> = mapOf(
    "start" to (Icons.Rounded.Home to Color(0xFF3755C3)),
    "notizenansicht" to (Icons.Rounded.Dashboard to Color(0xFFB07D00)),
    "netzwerk" to (Icons.Rounded.Lan to Color(0xFF3D8BD9)),
    "scanner" to (Icons.Rounded.DocumentScanner to Color(0xFF26A69A)),
    "sicherung" to (Icons.Rounded.Backup to Color(0xFF00838F)),
    "sprache" to (Icons.Rounded.RecordVoiceOver to Color(0xFF7B1FA2)),
    "lesen" to (Icons.AutoMirrored.Rounded.MenuBook to Color(0xFFA0522D)),
    "dokumente" to (Icons.Rounded.Description to Color(0xFF4B7F2F)),
    "ausgaben" to (Icons.AutoMirrored.Rounded.ReceiptLong to Color(0xFF2E7D5B)),
    "karten" to (Icons.Rounded.CreditCard to Color(0xFFC7672B)),
    "abgleich" to (Icons.Rounded.SyncAlt to Color(0xFF3F6F8F)),
    "widgets" to (Icons.Rounded.Widgets to Color(0xFFB08A00)),
    "einstellungen" to (Icons.Rounded.Palette to Color(0xFF6A3FB5)),
)

/** The area a chapter belongs to; Gewohnheiten shares its chapter with Aufgaben, which has the say. */
private val topicMod: Map<String, Mod> = Mod.entries.filter { it != Mod.GEWOHNHEITEN }
    .mapNotNull { m -> Help.forModule[m.name]?.let { it to m } }.toMap()

/**
 * An area's chapter looks like its start tile, with the symbol and colour set there (picked 1A, 2B);
 * the chapter „Aussehen und Einstellungen“ keeps its palette until the tile Einstellungen gets its own look.
 */
private fun look(key: String): Pair<ImageVector, Color> {
    val std = topicLook[key]
    val m = topicMod[key] ?: return std ?: (Icons.Rounded.Lightbulb to Color(0xFF5D5E67))
    val own = com.multiapp.data.Store.look
    return (if (std != null && m.name !in own.tileIcons) std.first else m.symbol()) to
        (if (std != null && m.name !in own.tileColors) std.second else m.tint())
}

private val inlineIcons: Map<String, ImageVector> = mapOf(
    "add" to Icons.Rounded.Add, "apps" to Icons.Rounded.Apps, "search" to Icons.Rounded.Search,
    "eye" to Icons.Rounded.Visibility, "tune" to Icons.Rounded.Tune, "more" to Icons.Rounded.MoreVert, "palette" to Icons.Rounded.Palette,
)

/** Tip text with {symbol} marks drawn as small button icons, and [highlight] marked. */
private fun rich(text: String, highlight: String, mark: SpanStyle): AnnotatedString = buildAnnotatedString {
    val parts = Help.SYMBOL.split(text)
    val names = Help.SYMBOL.findAll(text).map { it.groupValues[1] }.toList()
    parts.forEachIndexed { i, part ->
        val h = highlight.trim()
        if (h.isEmpty()) append(part) else {
            var at = 0
            while (true) {
                val j = part.indexOf(h, at, ignoreCase = true)
                if (j < 0) { append(part.substring(at)); break }
                append(part.substring(at, j))
                withStyle(mark) { append(part.substring(j, j + h.length)) }
                at = j + h.length
            }
        }
        names.getOrNull(i)?.let { n -> if (n in inlineIcons) appendInlineContent(n, Help.symbolWords[n] ?: n) }
    }
}

@Composable
private fun inlineMap(): Map<String, InlineTextContent> {
    val bg = MaterialTheme.colorScheme.surfaceContainerHighest
    val fg = MaterialTheme.colorScheme.primary
    return inlineIcons.mapValues { (_, icon) ->
        InlineTextContent(Placeholder(1.6.em, 1.4.em, PlaceholderVerticalAlign.TextCenter)) {
            Box(Modifier.fillMaxSize().padding(horizontal = 1.dp).clip(rs(7)).background(bg), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.fillMaxSize(.75f), tint = fg)
            }
        }
    }
}

/** Einstellungen › Hilfe (and "Hilfe zu …" in every area): topics, search with single hits, steps and jump buttons. */
@Composable
fun HelpScreen(nav: Nav, onClose: () -> Unit) {
    var q by remember { mutableStateOf(Help.query) }
    var topic by remember { mutableStateOf(Help.topic) }
    BackHandler { if (topic != null && Help.topic == null) topic = null else { Help.topic = null; onClose() } }
    val chapter = Help.topics.firstOrNull { it.key == topic }
    fun go(target: String) {
        Help.topic = null; onClose()
        when {
            target.startsWith("set:") -> { SettingsNav.page = target.removePrefix("set:"); nav.jump(Mod.EINSTELLUNGEN) }
            target.startsWith("mod:") -> runCatching { Mod.valueOf(target.removePrefix("mod:")) }.getOrNull()?.let { nav.jump(it) }
        }
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background.copy(alpha = 1f)) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (chapter != null && Help.topic == null) topic = null else { Help.topic = null; onClose() } }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück")
                }
                Text(chapter?.title ?: "Hilfe", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            }
            if (chapter != null) { Chapter(chapter, ::go); return@Column }
            TextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 14.dp), singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null) }, placeholder = { Text("Was möchtest du tun?") },
                trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Rounded.Close, "Leeren") } },
                shape = rs(28), colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh))
            if (q.isNotBlank()) { Hits(q, ::go) { topic = it }; return@Column }
            LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 24.dp)) {
                item { NewsCard() }
                item {
                    Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
                        Column {
                            Help.topics.forEachIndexed { i, t ->
                                if (i > 0) androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
                                TopicRow(t) { topic = t.key }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopicRow(t: HelpTopic, onClick: () -> Unit) {
    val (icon, color) = look(t.key)
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, color, 38.dp)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(t.title, style = MaterialTheme.typography.bodyLarge)
            Text(t.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("${t.tips.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clip(rs(10)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

/** "Neu in Version …": the latest changes, folded to three lines. */
@Composable
private fun NewsCard() {
    var all by remember { mutableStateOf(false) }
    val version = Updater.currentName(LocalContext.current)
    Surface(shape = rs(20), color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Column(Modifier.clickable { all = !all }.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.NewReleases, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                Text("Neu in Version $version", Modifier.weight(1f).padding(start = 10.dp), fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer)
                Text(if (all) "Weniger" else "Alle", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onTertiaryContainer)
            }
            (if (all) Help.news else Help.news.take(3)).forEach {
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onTertiaryContainer))
                    Text(it, Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
                }
            }
        }
    }
}

/** One result per tip: area chip, highlighted words and a jump button where there is one. */
@Composable
private fun Hits(q: String, go: (String) -> Unit, openTopic: (String) -> Unit) {
    val hits = Help.hits(q)
    val mark = SpanStyle(background = MaterialTheme.colorScheme.tertiaryContainer, color = MaterialTheme.colorScheme.onTertiaryContainer)
    val inline = inlineMap()
    LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 24.dp)) {
        item {
            Text(if (hits.isEmpty()) "Nichts gefunden. Versuch ein anderes Wort." else "${hits.size} ${if (hits.size == 1) "Treffer" else "Treffer"}",
                Modifier.padding(start = 12.dp, bottom = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(hits) { h ->
            val (_, color) = look(h.topic.key)
            val jump = Help.jumps["${h.topic.key}/${h.title}"]
            Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.clickable { openTopic(h.topic.key) }.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(h.topic.title, style = MaterialTheme.typography.labelSmall, color = Color.White,
                            modifier = Modifier.clip(rs(6)).background(color).padding(horizontal = 7.dp, vertical = 1.dp))
                        Text(rich(h.title, q, mark), Modifier.padding(start = 8.dp), fontWeight = FontWeight.Medium)
                    }
                    Text(rich(h.body, q, mark), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, inlineContent = inline, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    if (jump != null) OutlinedButton(onClick = { go(jump.second) }, Modifier.padding(top = 8.dp)) {
                        Text(jump.first); Spacer(Modifier.width(6.dp)); Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

/** A chapter: coloured header, then every tip as a card with inline symbols, steps and "Hinführen". */
@Composable
private fun Chapter(t: HelpTopic, go: (String) -> Unit) {
    val (icon, color) = look(t.key)
    val inline = inlineMap()
    val none = SpanStyle()
    LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp)) {
        item {
            Box(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(rs(22))
                .background(Brush.linearGradient(listOf(color, color.copy(alpha = .55f).compositeOverDark())))) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(icon, Color.White.copy(alpha = .18f), 52.dp)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(t.title, style = MaterialTheme.typography.titleLarge, color = Color.White)
                        Text("${t.tips.size} Tipps · ${t.summary}", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = .85f))
                    }
                }
            }
        }
        items(t.tips) { (title, body) ->
            val k = "${t.key}/$title"
            val steps = Help.steps[k]
            val jump = Help.jumps[k]
            Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                        Text(title, Modifier.padding(start = 10.dp).weight(1f), fontWeight = FontWeight.Medium, style = MaterialTheme.typography.titleSmall)
                        // „Vorlesen“: the tip with its steps ({symbol} marks said as words)
                        ReadAloudButton("help:$k", title = { title }, size = 36.dp, intro = { title }) {
                            fun said(x: String) = Help.SYMBOL.replace(x) { m -> Help.symbolWords[m.groupValues[1]] ?: "" }
                            said(body) + (steps?.let { st -> "\nSo geht's:\n" + st.mapIndexed { i, x -> "Schritt ${i + 1}: ${said(x)}" }.joinToString("\n") } ?: "")
                        }
                    }
                    Text(rich(body, "", none), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, inlineContent = inline)
                    if (steps != null) {
                        Text("So geht's:", Modifier.padding(top = 10.dp, bottom = 2.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        steps.forEachIndexed { i, s ->
                            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(22.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                                    Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                                Text(rich(s, "", none), Modifier.padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium, inlineContent = inline)
                            }
                        }
                    }
                    if (jump != null) FilledTonalButton(onClick = { go(jump.second) }, Modifier.padding(top = 10.dp)) {
                        Text("Hinführen"); Spacer(Modifier.width(6.dp)); Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

private fun Color.compositeOverDark(): Color = Color(red * alpha, green * alpha, blue * alpha, 1f)

/** "Hilfe zu …" entry for an area's ⋮ menu: always the last row, after a line. */
@Composable
fun HelpMenuItem(mod: Mod, onDone: () -> Unit) {
    androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 4.dp))
    androidx.compose.material3.DropdownMenuItem(
        text = { Text("Hilfe zu ${mod.title}") },
        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.HelpOutline, null) },
        onClick = { onDone(); Help.open(Help.forModule[mod.name]) },
    )
}
