package com.multiapp.screens

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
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
 * Asked when a widget is added (and from „Einstellungen“ when it is held, Android 12+): which list a task widget shows
 * and how (features 1A/1C), which note a Notiz widget shows (3A). Other widgets need nothing and close at once.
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
            TasksWidget::class.java.name, TaskListWidget::class.java.name -> setContent { Themed { TaskSetup(cls == TaskListWidget::class.java.name) } }
            NoteWidget::class.java.name -> setContent { Themed { NoteSetup() } }
            else -> done()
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
    private fun TaskSetup(scrolling: Boolean) {
        val ctx = this
        var sel by remember { mutableStateOf(WCfg.str(ctx, id, "list") ?: WTasks.MYDAY) }
        var showDone by remember { mutableStateOf(WCfg.bool(ctx, id, "done", false)) }
        var showDue by remember { mutableStateOf(WCfg.bool(ctx, id, "due", true)) }
        AlertDialog(
            onDismissRequest = { finish() },
            title = { Text(if (scrolling) "Aufgabenliste" else "Aufgaben") },
            text = {
                Column {
                    Text("Welche Liste?", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    LazyColumn(Modifier.heightIn(max = 300.dp)) {
                        items(WTasks.choices()) { c -> Choice(WTasks.label(c), sel == c) { sel = c } }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    Text("Aussehen", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    SwitchRow("Erledigte von heute zeigen", showDone) { showDone = it }
                    if (scrolling) SwitchRow("Fälligkeit zeigen", showDue) { showDue = it }
                    Text("Farben und Textgröße: Einstellungen › Widgets", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    WCfg.put(ctx, id, "list", sel); WCfg.put(ctx, id, "done", showDone); WCfg.put(ctx, id, "due", showDue)
                    done()
                }) { Text("Fertig") }
            },
            dismissButton = { TextButton(onClick = { finish() }) { Text("Abbrechen") } },
        )
    }

    @Composable
    private fun NoteSetup() {
        val ctx = this
        // with the Sperre on notes, this window (outside the locked app) lists no note titles
        val hidden = AppLock.hidesNotes(ctx)
        val notes = if (hidden) emptyList() else Store.notes.filter { !it.locked && !it.archived }.sortedByDescending { it.modified }
        var sel by remember { mutableLongStateOf(WCfg.long(ctx, id, "note", 0L)) }
        AlertDialog(
            onDismissRequest = { finish() },
            title = { Text("Welche Notiz?") },
            text = {
                Column {
                    Choice("Neueste angeheftete (wie bisher)", sel == 0L) { sel = 0L }
                    if (hidden) Text("Die Notizen sind gesperrt. Eine bestimmte Notiz legst du in der Notiz über ⋮ › „Auf Startbildschirm“ hierher.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(notes, key = { it.id }) { n -> Choice((if (n.checklist) "☑ " else "") + n.displayTitle, sel == n.id) { sel = n.id } }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { WCfg.put(ctx, id, "note", sel.takeIf { it != 0L }); done() }) { Text("Fertig") } },
            dismissButton = { TextButton(onClick = { finish() }) { Text("Abbrechen") } },
        )
    }

}
