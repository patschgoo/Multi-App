package com.multiapp.screens

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.multiapp.data.AppLock
import com.multiapp.data.NoteWidget
import com.multiapp.data.Store
import com.multiapp.data.TaskListWidget
import com.multiapp.data.TasksWidget
import com.multiapp.data.WCfg
import com.multiapp.data.WTasks
import com.multiapp.data.Widgets

/**
 * Asked when a widget is added on Android 10/11, and from „Einstellungen“ when it is held (Android 12+; there a new
 * widget appears at once in the look of Einstellungen › Widgets, pick 2C): which list a task widget shows and how
 * (features 1A/1C), which note a Notiz widget shows (3A), Digital/Analog/Groß for the Uhr (7B), and the look of this
 * one widget with a live preview (picks 2C, 3).
 */
class WidgetSetupActivity : ComponentActivity() {
    override fun attachBaseContext(base: android.content.Context) { super.attachBaseContext(base); com.multiapp.data.Tr.dress(this) }

    private var id = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        val m = AppWidgetManager.getInstance(this)
        val info = if (id != AppWidgetManager.INVALID_APPWIDGET_ID) runCatching { m.getAppWidgetInfo(id) }.getOrNull() else null
        // only Multi-App's own widgets
        if (info == null || info.provider.packageName != packageName) { finish(); return }
        Store.load(this)
        val cls = info.provider.className
        val c = runCatching { Class.forName(cls) }.getOrNull()
        if (c == null) { finish(); return }
        setContent {
            Themed {
                if (c in com.multiapp.data.AppTiles.classes) TileSetup(c) else when (cls) {
                    TasksWidget::class.java.name, TaskListWidget::class.java.name -> TaskSetup(c, cls == TaskListWidget::class.java.name)
                    NoteWidget::class.java.name -> NoteSetup(c)
                    else -> LookOnly(c)
                }
            }
        }
    }

    private fun done() {
        val m = AppWidgetManager.getInstance(this)
        val c = runCatching { Class.forName(m.getAppWidgetInfo(id).provider.className) }.getOrNull()
        if (c != null) {
            val app = applicationContext
            val wid = id
            Thread { runCatching { Widgets.update(app, m, c, intArrayOf(wid)) } }.start()
        }
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        finish()
    }

    @Composable
    private fun Themed(content: @Composable () -> Unit) {
        MaterialTheme(colorScheme = com.multiapp.ui.currentScheme()) { content() }
    }

    @Composable
    private fun Choice(label: String, on: Boolean, onClick: () -> Unit) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(on, onClick)
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    /** The current choice with „Ändern“, which opens the choice sheet (re-check 15A). */
    @Composable
    private fun PickRow(label: String, onClick: () -> Unit) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Ändern", color = MaterialTheme.colorScheme.primary)
        }
    }

    @Composable
    private fun SwitchRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f))
            Switch(on, onChange)
        }
    }

    @Composable
    private fun TaskSetup(c: Class<*>, scrolling: Boolean) {
        val ctx = this
        val look = rememberLook()
        var sel by remember { mutableStateOf(WCfg.str(ctx, id, "list") ?: WTasks.MYDAY) }
        var showDone by remember { mutableStateOf(WCfg.bool(ctx, id, "done", false)) }
        var showDue by remember { mutableStateOf(WCfg.bool(ctx, id, "due", true)) }
        var pickList by remember { mutableStateOf(false) }
        if (pickList) com.multiapp.ui.ChoiceSheet(
            title = "Welche Liste?",
            options = WTasks.choices().map { c -> com.multiapp.ui.Choice(c, WTasks.label(c)) },
            selected = sel,
            onDismiss = { pickList = false },
        ) { c -> sel = c }
        AlertDialog(
            onDismissRequest = { finish() },
            title = { Text(if (scrolling) "Aufgabenliste" else "Aufgaben") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Preview(c, look.value)
                    Text("Welche Liste?", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    // re-check 15A: the list is picked in the choice sheet from the bottom
                    PickRow(WTasks.label(sel)) { pickList = true }
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    Text("Aussehen", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    SwitchRow("Erledigte von heute zeigen", showDone) { showDone = it }
                    if (scrolling) SwitchRow("Fälligkeit zeigen", showDue) { showDue = it }
                    LookSection(look)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    WCfg.put(ctx, id, "list", sel); WCfg.put(ctx, id, "done", showDone); WCfg.put(ctx, id, "due", showDue)
                    saveLook(look.value)
                    done()
                }) { Text("Fertig") }
            },
            dismissButton = { TextButton(onClick = { finish() }) { Text("Abbrechen") } },
        )
    }

    /** A 1 × 1 app widget: what a tap does and its look (picked 1 A+B+D, 3 A+B). */
    @Composable
    private fun TileSetup(c: Class<*>) {
        val ctx = this
        val m = com.multiapp.data.AppTiles.mods[c]
        // „Einzelnes Werkzeug“: which one (picked 2026-12-23)
        val asks = c == com.multiapp.data.OneToolTile::class.java
        var tool by remember { mutableStateOf(WCfg.str(ctx, id, "tl.tool")) }
        val title = if (asks) "Einzelnes Werkzeug" else m?.title ?: com.multiapp.data.ToolTiles.tool(c, null).title
        var tap by remember { mutableStateOf(WCfg.str(ctx, id, "tl.tap")) }
        var look by remember { mutableStateOf(WCfg.int(ctx, id, "tl.look", -1)) }
        val taps = m?.let { com.multiapp.data.AppTiles.taps(it) }.orEmpty()
        AlertDialog(
            onDismissRequest = { finish() },
            title = { Text(title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    com.multiapp.screens.TilePreview(listOf(c), look.takeIf { it >= 0 } ?: Store.look.wTile, tool)
                    if (asks) {
                        Text("Welches Werkzeug?", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                        val now = com.multiapp.data.ToolTiles.tool(c, tool).key
                        com.multiapp.data.ToolTiles.all.forEach { t -> Choice(t.title, now == t.key) { tool = t.key } }
                    }
                    if (taps.isNotEmpty()) {
                        Text("Beim Antippen", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                        Choice("$title öffnen", taps.none { it.key == tap }) { tap = null }
                        taps.forEach { t -> Choice(t.label, tap == t.key) { tap = t.key } }
                    }
                    Text("Aussehen", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                    Choice("Wie Einstellungen › Widgets", look < 0) { look = -1 }
                    TILE_LOOKS.forEach { (k, n) -> Choice(n, look == k) { look = k } }
                    Text("Hell oder dunkel gilt für alle: Einstellungen › Widgets.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (asks) WCfg.put(ctx, id, "tl.tool", com.multiapp.data.ToolTiles.tool(c, tool).key)
                    WCfg.put(ctx, id, "tl.tap", tap); WCfg.put(ctx, id, "tl.look", look.takeIf { it >= 0 })
                    done()
                }) { Text("Fertig") }
            },
            dismissButton = { TextButton(onClick = { finish() }) { Text("Abbrechen") } },
        )
    }

    @Composable
    private fun NoteSetup(c: Class<*>) {
        val ctx = this
        val look = rememberLook()
        // with the Sperre on notes, this window (outside the locked app) lists no note titles
        val hidden = AppLock.hidesNotes(ctx)
        val notes = if (hidden) emptyList() else Store.notes.filter { !it.locked && !it.archived }.sortedByDescending { it.modified }
        var sel by remember { mutableLongStateOf(WCfg.long(ctx, id, "note", 0L)) }
        var pickNote by remember { mutableStateOf(false) }
        if (pickNote) com.multiapp.ui.ChoiceSheet(
            title = "Welche Notiz?",
            options = listOf(com.multiapp.ui.Choice(0L, "Neueste angeheftete (wie bisher)")) +
                notes.map { n -> com.multiapp.ui.Choice(n.id, (if (n.checklist) "☑ " else "") + n.displayTitle) },
            selected = sel,
            onDismiss = { pickNote = false },
        ) { v -> sel = v }
        AlertDialog(
            onDismissRequest = { finish() },
            title = { Text("Welche Notiz?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Preview(c, look.value)
                    PickRow(notes.firstOrNull { it.id == sel }?.displayTitle ?: "Neueste angeheftete (wie bisher)") { pickNote = true }
                    if (hidden) Text("Die Notizen sind gesperrt. Eine bestimmte Notiz legst du in der Notiz über ⋮ › „Auf Startbildschirm“ hierher.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    LookSection(look)
                }
            },
            confirmButton = { TextButton(onClick = { WCfg.put(ctx, id, "note", sel.takeIf { it != 0L }); saveLook(look.value); done() }) { Text("Fertig") } },
            dismissButton = { TextButton(onClick = { finish() }) { Text("Abbrechen") } },
        )
    }

    // ---------------------------------------------------------------- look of this one widget

    /** The look being set; null = follows Einstellungen › Widgets. */
    private class LookState(val value: Widgets.WLook?, val set: (Widgets.WLook?) -> Unit)

    @Composable
    private fun rememberLook(): LookState {
        val ctx = this
        var l by remember { mutableStateOf(if (Widgets.hasOwnLook(ctx, id)) Widgets.lookOf(ctx, id) else null) }
        return LookState(l) { l = it }
    }

    private fun saveLook(l: Widgets.WLook?) = Widgets.saveLook(this, id, l)

    private val names = listOf("Glas", "Fläche", "Ohne", "Kontur", "Hintergrund")
    private val styleOf = listOf(1, 0, 2, 3, 4)
    /** Corners (notes pick 1A): like Einstellungen › Aussehen › Ecken (default), or square, a little round, round. */
    private val cornerNames = listOf("Wie die App", "Eckig", "Leicht", "Rund")
    private val cornerOf = listOf(-1, 0, 2, 4)

    @Composable
    private fun LookSection(state: LookState) {
        val ctx = this
        val own = state.value
        val l = own ?: Widgets.defaultLook()
        fun set(n: Widgets.WLook) = state.set(n)
        Text("Aussehen", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        SwitchRow("Wie Einstellungen › Widgets", own == null) { on -> state.set(if (on) null else Widgets.defaultLook()) }
        if (own != null) {
            val styles = if (android.os.Build.VERSION.SDK_INT >= 31) names else names.dropLast(1)
            ChoiceRow(styles, styleOf.indexOf(l.style).coerceAtLeast(0)) { set(l.copy(style = styleOf[it])) }
            if (l.style == 0 || l.style == 1 || l.style == 4)
                LookSlider("Deckkraft", l.alpha, 0f..1f, "${(l.alpha * 100).toInt()} %") { set(l.copy(alpha = it)) }
            if (l.style == 0 || l.style == 1) {
                ChoiceRow(listOf("Wie die App", "Klassisch blau"), l.colors) { set(l.copy(colors = it)) }
                ChoiceRow(listOf(if (l.colors == 0) "Wie App" else "Wie Handy", "Hell", "Dunkel"), l.theme) { set(l.copy(theme = it)) }
            }
            LookSlider("Textgröße", l.text, .8f..1.4f, "${(l.text * 100).toInt()} %", steps = 5) { set(l.copy(text = (it * 10).toInt() / 10f)) }
            Text("Ecken", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ChoiceRow(cornerNames, cornerOf.indexOf(l.corner).coerceAtLeast(0)) { set(l.copy(corner = cornerOf[it])) }
            TextButton(onClick = {
                setLook(Store.look.copy(wStyle = l.style, wAlpha = l.alpha, wColors = l.colors, wTheme = l.theme, wText = l.text, wCorner = l.corner))
                Widgets.requestUpdate(ctx); Widgets.publishPreviews(ctx)
                state.set(null)
            }) { Text("Als Standard für alle übrigen Widgets") }
        }
    }

    /** The widget with example content in the look being set, on a wallpaper-like background. */
    @Composable
    private fun Preview(c: Class<*>, l: Widgets.WLook?) {
        val ctx = this
        val look = l ?: Widgets.defaultLook()
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxWidth().height(170.dp).padding(bottom = 8.dp)
                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF8FB4DC), Color(0xFFE3CF98), Color(0xFF4C6B52))),
                    androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                .padding(12.dp)
        ) {
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { android.widget.FrameLayout(it) },
                modifier = Modifier.fillMaxSize(),
                update = { frame ->
                    frame.removeAllViews()
                    val rv = runCatching { Widgets.forWidget(0) { Widgets.example(ctx, c, look) } }.getOrNull()
                    rv?.let { r -> runCatching { frame.addView(r.apply(ctx, frame)) } }
                },
            )
        }
    }

    /** Widgets without a list or note: only the look (and Digital/Analog/Groß for the Uhr). */
    @Composable
    private fun LookOnly(c: Class<*>) {
        val ctx = this
        val look = rememberLook()
        val clock = c == com.multiapp.data.ClockWidget::class.java
        var kind by remember { mutableStateOf(com.multiapp.data.ClockWidget.kind(ctx, id)) }
        val extra = remember { Extra(c) }
        AlertDialog(
            onDismissRequest = { finish() },
            title = { Text(extra.title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Preview(c, look.value)
                    if (clock) {
                        Text("Uhr", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        ChoiceRow(listOf("Digital", "Analog", "Groß"), kind) { kind = it }
                        HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    }
                    if (extra.ExtraUi()) HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    LookSection(look)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (clock) WCfg.put(ctx, id, "clock", kind)
                    extra.save()
                    saveLook(look.value); done()
                }) { Text("Fertig") }
            },
            dismissButton = { TextButton(onClick = { finish() }) { Text("Abbrechen") } },
        )
    }

    /**
     * The own choices of the widgets that have no list or note: Lesezeichen and Scanner look (notes pick 3A),
     * which folders, Countdown target, Timer lengths, Fotorahmen album, Schnellstart actions.
     */
    private inner class Extra(val c: Class<*>) {
        val ctx = this@WidgetSetupActivity
        val title = when (c) {
            com.multiapp.data.BookmarksWidget::class.java -> "Lesezeichen"
            com.multiapp.data.scan.ScanWidget::class.java -> "Scanner"
            com.multiapp.data.CountdownWidget::class.java -> "Countdown"
            com.multiapp.data.TimerWidget::class.java -> "Timer"
            com.multiapp.data.PhotoWidget::class.java -> "Fotorahmen"
            com.multiapp.data.LaunchWidget::class.java -> "Schnellstart"
            com.multiapp.data.CardWidget::class.java -> "Karte"
            com.multiapp.data.ClockWidget::class.java -> "Uhr"
            else -> "Widget einrichten"
        }
        var bmLook by mutableStateOf(WCfg.int(ctx, id, "bmlook", 0))
        val bmAll = Store.prefs.bookmarks.filterNot { it.startsWith("net:") }
        var bmSel by mutableStateOf(Widgets.bookmarksFor(ctx, id).toSet())
        var scanLook by mutableStateOf(WCfg.int(ctx, id, "scanlook", 0))
        // Countdown: 0 = next one (like the start page), event id, or own date
        var cdEv by mutableLongStateOf(WCfg.long(ctx, id, "cd.ev", 0L))
        var cdOwn by mutableStateOf(WCfg.long(ctx, id, "cd.day", Long.MIN_VALUE) != Long.MIN_VALUE)
        var cdTitle by mutableStateOf(WCfg.str(ctx, id, "cd.title") ?: "")
        var cdDate by mutableStateOf(WCfg.long(ctx, id, "cd.day", Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }
            ?.let { java.time.LocalDate.ofEpochDay(it).format(dmy) } ?: "")
        var tm by mutableStateOf(com.multiapp.data.ExtraWidgets.lengthsOf(ctx, id).joinToString(", "))
        var album by mutableLongStateOf(WCfg.long(ctx, id, "ph.album", 0L))
        var phName by mutableStateOf(WCfg.bool(ctx, id, "ph.name", true))
        var albums by mutableStateOf<List<Pair<Long, String>>>(emptyList())
        var cardId by mutableLongStateOf(WCfg.long(ctx, id, "card", 0L))
        var launch by mutableStateOf(com.multiapp.data.ExtraWidgets.launchKeys(ctx, id))

        init {
            if (c == com.multiapp.data.PhotoWidget::class.java && com.multiapp.data.Gallery.hasPermission(ctx)) Thread {
                val l = runCatching {
                    com.multiapp.data.Gallery.albums(com.multiapp.data.Gallery.load(ctx)).filter { a -> a.items.any { !it.video } }.map { it.id to it.name }
                }.getOrDefault(emptyList())
                runOnUiThread { albums = l }
            }.start()
        }

        @Composable
        private fun Label(t: String) = Text(t, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

        /** Shows the choices; false when this widget has none. */
        @Composable
        fun ExtraUi(): Boolean {
            when (c) {
                com.multiapp.data.BookmarksWidget::class.java -> {
                    Label("Darstellung")
                    ChoiceRow(listOf("Symbole", "Text"), bmLook) { bmLook = it }
                    Label("Welche Ordner?")
                    if (bmAll.isEmpty()) Text("Noch keine Lesezeichen. In Dateien einen Ordner mit ☆ merken.", style = MaterialTheme.typography.bodySmall)
                    bmAll.forEach { path ->
                        Row(Modifier.fillMaxWidth().clickable { bmSel = if (path in bmSel) bmSel - path else bmSel + path }, verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Checkbox(path in bmSel, { on -> bmSel = if (on) bmSel + path else bmSel - path })
                            Text(Widgets.bookmarkName(path), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                com.multiapp.data.scan.ScanWidget::class.java -> {
                    Label("Darstellung")
                    ChoiceRow(listOf("Symbole", "Text"), scanLook) { scanLook = it }
                    Text("Symbole: der letzte Scan als kleines Bild auf seinem Knopf.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                com.multiapp.data.CountdownWidget::class.java -> {
                    // the appointments of the next year are read in the background, not while the dialog opens (speed 2A)
                    val cdItems by produceState<List<com.multiapp.data.Countdown.Item>?>(null) {
                        value = if (AppLock.hidesAll(ctx)) emptyList() else withContext(Dispatchers.IO) {
                            runCatching { com.multiapp.data.Countdown.items(ctx, Store.settings.countdownIds, 20) }.getOrDefault(emptyList())
                        }
                    }
                    Label("Zählt bis")
                    Choice("Nächster Countdown (wie Startseite)", !cdOwn && cdEv == 0L) { cdOwn = false; cdEv = 0L }
                    if (cdItems == null) Text("Lädt …", Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    cdItems.orEmpty().forEach { it2 -> Choice("${it2.ev.title} · ${it2.label}", !cdOwn && cdEv == it2.ev.id) { cdOwn = false; cdEv = it2.ev.id } }
                    Choice("Eigenes Datum", cdOwn) { cdOwn = true }
                    if (cdOwn) {
                        androidx.compose.material3.OutlinedTextField(cdTitle, { cdTitle = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
                        androidx.compose.material3.OutlinedTextField(cdDate, { cdDate = it }, Modifier.fillMaxWidth(), label = { Text("Datum (TT.MM.JJJJ)") },
                            singleLine = true, isError = cdDate.isNotBlank() && parseDate(cdDate) == null)
                    }
                }
                com.multiapp.data.TimerWidget::class.java -> {
                    Label("Timer-Knöpfe")
                    androidx.compose.material3.OutlinedTextField(tm, { tm = it }, Modifier.fillMaxWidth(), label = { Text("Minuten, bis zu 4 (z. B. 1, 5, 10, 15)") }, singleLine = true)
                    Text("Der fünfte Knopf startet den zuletzt benutzten Timer.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                com.multiapp.data.PhotoWidget::class.java -> {
                    Label("Fotos aus")
                    Choice("Allen Fotos", album == 0L) { album = 0L }
                    if (!com.multiapp.data.Gallery.hasPermission(ctx)) Text("Öffne einmal die Galerie und erlaube Fotos, dann erscheinen hier die Alben.",
                        style = MaterialTheme.typography.bodySmall)
                    albums.forEach { (aid, name) -> Choice(name, album == aid) { album = aid } }
                    SwitchRow("Albumname zeigen", phName) { phName = it }
                }
                com.multiapp.data.CardWidget::class.java -> {
                    Label("Welche Karte?")
                    val cards = remember { if (AppLock.hidesAll(ctx)) emptyList() else { com.multiapp.data.Cards.load(ctx); com.multiapp.data.Cards.sorted() } }
                    Choice("Die zuletzt gezeigte", cardId == 0L) { cardId = 0L }
                    cards.forEach { k -> Choice(k.name.ifBlank { "Karte" }, cardId == k.id) { cardId = k.id } }
                }
                com.multiapp.data.LaunchWidget::class.java -> {
                    Label("Knöpfe (bis zu 8, in dieser Reihenfolge)")
                    com.multiapp.data.ExtraWidgets.actions.forEach { a ->
                        val i = launch.indexOf(a.key)
                        Row(Modifier.fillMaxWidth().clickable {
                            launch = if (i >= 0) launch - a.key else if (launch.size < 8) launch + a.key else launch
                        }, verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Checkbox(i >= 0, { on -> launch = if (!on) launch - a.key else if (launch.size < 8) launch + a.key else launch })
                            Text((if (i >= 0) "${i + 1}. " else "") + a.label, Modifier.weight(1f))
                        }
                    }
                }
                else -> return false
            }
            return true
        }

        fun save() {
            when (c) {
                com.multiapp.data.BookmarksWidget::class.java -> {
                    WCfg.put(ctx, id, "bmlook", bmLook)
                    WCfg.put(ctx, id, "bm", if (bmSel.containsAll(bmAll)) null else bmAll.filter { it in bmSel }.joinToString("\n"))
                }
                com.multiapp.data.scan.ScanWidget::class.java -> WCfg.put(ctx, id, "scanlook", scanLook)
                com.multiapp.data.CountdownWidget::class.java -> {
                    val d = if (cdOwn) parseDate(cdDate) else null
                    WCfg.put(ctx, id, "cd.day", d?.toEpochDay())
                    WCfg.put(ctx, id, "cd.title", if (d != null) cdTitle.trim().ifBlank { "Countdown" } else null)
                    WCfg.put(ctx, id, "cd.ev", if (d == null) cdEv.takeIf { it != 0L } else null)
                }
                com.multiapp.data.TimerWidget::class.java -> {
                    val l = tm.split(',', ';', ' ').mapNotNull { it.trim().toIntOrNull()?.takeIf { m -> m in 1..1440 } }.take(4)
                    WCfg.put(ctx, id, "tm", l.takeIf { it.isNotEmpty() }?.joinToString(","))
                }
                com.multiapp.data.PhotoWidget::class.java -> {
                    WCfg.put(ctx, id, "ph.album", album.takeIf { it != 0L }); WCfg.put(ctx, id, "ph.name", phName)
                }
                com.multiapp.data.CardWidget::class.java -> WCfg.put(ctx, id, "card", cardId.takeIf { it != 0L })
                com.multiapp.data.LaunchWidget::class.java -> WCfg.put(ctx, id, "ln", launch.joinToString(",").ifEmpty { null })
            }
        }
    }

    private val dmy = java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private fun parseDate(t: String): java.time.LocalDate? = runCatching {
        java.time.LocalDate.parse(t.trim(), java.time.format.DateTimeFormatter.ofPattern("d.M.yyyy"))
    }.getOrNull()
}
