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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
        when (cls) {
        val c = runCatching { Class.forName(cls) }.getOrNull()
        if (c == null) { finish(); return }
        setContent {
            Themed {
                when (cls) {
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
        AlertDialog(
            onDismissRequest = { finish() },
            title = { Text(if (scrolling) "Aufgabenliste" else "Aufgaben") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Preview(c, look.value)
                    Text("Welche Liste?", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    LazyColumn(Modifier.heightIn(max = 300.dp)) {
                        items(WTasks.choices()) { c -> Choice(WTasks.label(c), sel == c) { sel = c } }
                    }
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

    @Composable
    private fun NoteSetup(c: Class<*>) {
        val ctx = this
        val look = rememberLook()
        // with the Sperre on notes, this window (outside the locked app) lists no note titles
        val hidden = AppLock.hidesNotes(ctx)
        val notes = if (hidden) emptyList() else Store.notes.filter { !it.locked && !it.archived }.sortedByDescending { it.modified }
        var sel by remember { mutableLongStateOf(WCfg.long(ctx, id, "note", 0L)) }
        AlertDialog(
            onDismissRequest = { finish() },
            title = { Text("Welche Notiz?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Preview(c, look.value)
                    Choice("Neueste angeheftete (wie bisher)", sel == 0L) { sel = 0L }
                    if (hidden) Text("Die Notizen sind gesperrt. Eine bestimmte Notiz legst du in der Notiz über ⋮ › „Auf Startbildschirm“ hierher.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyColumn(Modifier.heightIn(max = 260.dp)) {
                        items(notes, key = { it.id }) { n -> Choice((if (n.checklist) "☑ " else "") + n.displayTitle, sel == n.id) { sel = n.id } }
                    }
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
            TextButton(onClick = {
                setLook(Store.look.copy(wStyle = l.style, wAlpha = l.alpha, wColors = l.colors, wTheme = l.theme, wText = l.text))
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
        AlertDialog(
            onDismissRequest = { finish() },
            title = { Text("Widget einrichten") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Preview(c, look.value)
                    if (clock) {
                        Text("Uhr", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        ChoiceRow(listOf("Digital", "Analog", "Groß"), kind) { kind = it }
                        HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    }
                    LookSection(look)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (clock) WCfg.put(ctx, id, "clock", kind)
                    saveLook(look.value); done()
                }) { Text("Fertig") }
            },
            dismissButton = { TextButton(onClick = { finish() }) { Text("Abbrechen") } },
        )
    }
}
