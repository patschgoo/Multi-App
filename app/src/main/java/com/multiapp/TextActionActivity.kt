package com.multiapp

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.Calc
import com.multiapp.data.DateParse
import com.multiapp.data.Note
import com.multiapp.data.Store
import com.multiapp.data.Task

/**
 * Multi-App in the text menu of other apps (Zusammenspiel 12A): „Ausrechnen“, „Als Aufgabe“ and „In Notiz“.
 * One activity behind three entries (activity-aliases in the manifest); which one was tapped is in the component name.
 * Nothing opens: „Ausrechnen“ shows a small box over the other app (Kopieren, Ersetzen), the other two save and say so.
 * Each entry can be switched off in Einstellungen › Startseite › Im Textmenü anderer Apps.
 */
class TextActionActivity : ComponentActivity() {
    override fun attachBaseContext(base: android.content.Context) { super.attachBaseContext(base); com.multiapp.data.Tr.dress(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = intent?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim().orEmpty()
        val readOnly = intent?.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false) ?: true
        if (text.isEmpty()) { finish(); return }
        Store.load(this)
        val cls = intent?.component?.className.orEmpty()
        when {
            cls.endsWith(".TextCalc") -> calc(text, readOnly, savedInstanceState == null)
            cls.endsWith(".TextTask") -> { if (savedInstanceState == null) addTask(this, text); finish() }
            cls.endsWith(".TextNote") -> { if (savedInstanceState == null) addNote(this, text); finish() }
            else -> finish()
        }
    }

    private fun calc(text: String, readOnly: Boolean, @Suppress("UNUSED_PARAMETER") first: Boolean) {
        val res = TextActions.calc(text)
        setContent {
            MaterialTheme(colorScheme = com.multiapp.ui.currentScheme()) {
                AlertDialog(
                    onDismissRequest = { finish() },
                    title = { Text("Multi-App · Ausrechnen") },
                    text = {
                        Column {
                            Text(text.take(200), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(if (res != null) "= $res" else "Das lässt sich nicht ausrechnen.", Modifier.padding(top = 8.dp),
                                fontSize = if (res != null) 28.sp else 16.sp, fontWeight = if (res != null) FontWeight.Medium else FontWeight.Normal)
                        }
                    },
                    confirmButton = {
                        if (res != null && !readOnly) TextButton(onClick = {
                            setResult(RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, res)); finish()
                        }) { Text("Ersetzen") }
                        else TextButton(onClick = { finish() }) { Text("Schließen") }
                    },
                    dismissButton = {
                        if (res != null) TextButton(onClick = {
                            getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Ergebnis", res))
                            finish()
                        }) { Text("Kopieren") }
                    },
                )
            }
        }
    }

    companion object {
        fun addTask(ctx: Context, text: String) {
            val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val first = lines.firstOrNull()?.take(300) ?: return
            // the date in the text counts like when typing a task („morgen 9 Uhr“), unless switched off
            val p = if (Store.prefs.dateParse == 1) DateParse.parse(first, listOf(Task.DEFAULT_LIST) + Store.taskLists) else null
            val day = p?.date ?: p?.time?.let { java.time.LocalDate.now() }
            val at = if (day != null && p?.time != null) day.atTime(p.time).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() else null
            val t = Task(title = (p?.title ?: first).ifBlank { first }, list = p?.list ?: Task.DEFAULT_LIST, note = lines.drop(1).joinToString("\n"),
                due = day?.toEpochDay(), reminder = at?.takeIf { it > System.currentTimeMillis() }, important = p?.important == true, repeat = p?.repeat)
            Store.upsertTask(t); Store.save()
            if (t.reminder != null) runCatching { com.multiapp.data.Reminders.schedule(ctx, t) }
            com.multiapp.ui.toast(ctx, "Aufgabe angelegt: ${t.title.take(60)}")
        }

        fun addNote(ctx: Context, text: String) {
            val n = Note(body = text.take(100_000))
            Store.upsertNote(n); Store.save()
            com.multiapp.ui.toast(ctx, "Als Notiz gespeichert")
        }
    }
}

/** The text-menu entries and their switches (Zusammenspiel 12A). */
object TextActions {
    data class Entry(val alias: String, val label: String, val sub: String)

    val entries = listOf(
        Entry("TextCalc", "Ausrechnen", "Rechnet markierte Zahlen aus, z. B. (37,50 + 12,40) ÷ 3"),
        Entry("TextTask", "Als Aufgabe", "Markierter Text wird eine Aufgabe, ein Datum darin zählt mit"),
        Entry("TextNote", "In Notiz", "Markierter Text wird eine neue Notiz"),
    )

    private fun cn(ctx: Context, e: Entry) = ComponentName(ctx.packageName, "com.multiapp." + e.alias)

    /** On unless switched off (the manifest has them on). */
    fun isOn(ctx: Context, e: Entry): Boolean = runCatching {
        ctx.packageManager.getComponentEnabledSetting(cn(ctx, e)) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    }.getOrDefault(true)

    fun set(ctx: Context, e: Entry, on: Boolean) {
        runCatching {
            ctx.packageManager.setComponentEnabledSetting(cn(ctx, e),
                if (on) PackageManager.COMPONENT_ENABLED_STATE_DEFAULT else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
    }

    /** The result of a marked calculation in German notation („16,63“), or null when it is none. */
    fun calc(text: String): String? {
        val cleaned = text.replace(Regex("[€$£¥]|EUR|Euro", RegexOption.IGNORE_CASE), "").trim().trimEnd('=', ' ').trim()
        val raw = Calc.fromPaste(cleaned, Store.look.decimalPoint) ?: return null
        val v = (Calc.calc(raw) as? Calc.Out.Ok)?.v ?: return null
        return Calc.show(Calc.group(Calc.result(v)))
    }
}
