package com.multiapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import com.multiapp.data.Store
import com.multiapp.data.AppLock
import com.multiapp.screens.LockScreen
import com.multiapp.screens.LockSetupDialog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.multiapp.screens.AppsScreen
import com.multiapp.screens.ArchiveScreen
import com.multiapp.screens.CalculatorScreen
import com.multiapp.screens.CalendarScreen
import com.multiapp.screens.FilesScreen
import com.multiapp.screens.HomeScreen
import com.multiapp.screens.NotesScreen
import com.multiapp.screens.SettingsScreen
import com.multiapp.screens.TasksScreen
import com.multiapp.ui.Mod
import com.multiapp.ui.MultiTheme
import com.multiapp.ui.Nav
import com.multiapp.ui.SwitcherSheet

class MainActivity : androidx.fragment.app.FragmentActivity() {
    private val nav = Nav()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Store.load(this)
        com.multiapp.data.Updater.onAppStart(this)
        AppLock.load(this)
        com.multiapp.data.Setup.init(this)
        com.multiapp.data.CloudBackup.schedule(this)
        Thread { runCatching { com.multiapp.data.FileOps.purgeTrash(applicationContext) } }.start()
        handle(intent)
        setContent {
            MultiTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val n = remember { nav }
                    BackHandler(enabled = n.current != null) { n.home() }
                    AnimatedContent(n.current, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "module") { m ->
                        when (m) {
                            null -> HomeScreen(n)
                            Mod.KALENDER -> CalendarScreen(n)
                            Mod.AUFGABEN -> TasksScreen(n)
                            Mod.NOTIZEN -> NotesScreen(n)
                            Mod.DATEIEN -> FilesScreen(n)
                            Mod.RECHNER -> CalculatorScreen(n)
                            Mod.ARCHIVE -> ArchiveScreen(n)
                            Mod.APPS -> AppsScreen(n)
                            Mod.EINSTELLUNGEN -> SettingsScreen(n)
                        }
                    }
                    SwitcherSheet(n)
                    com.multiapp.data.QrScanner.result?.let { com.multiapp.screens.QrResultDialog(it, n) }
                    if (AppLock.blocks(notes = n.current == Mod.NOTIZEN))
                        LockScreen(if (AppLock.scope == AppLock.Scope.NOTES) "Notizen sind gesperrt" else "Multi-App ist gesperrt")
                    if (com.multiapp.data.Help.show) com.multiapp.screens.HelpScreen { com.multiapp.data.Help.show = false }
                    // First-start setup (also shown once after updating from a version without it)
                    if (com.multiapp.data.Setup.show && !AppLock.blocks(notes = false))
                        com.multiapp.screens.SetupWizard { com.multiapp.data.Setup.finish(this@MainActivity) }
                }
            }
        }
    }

    override fun onStart() { super.onStart(); AppLock.onForeground() }
    override fun onStop() { super.onStop(); AppLock.onBackground() }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: android.content.Intent?) {
        if (i == null) return
        i.getStringExtra("open")?.let { name ->
            if (name == "QR") { com.multiapp.data.QrScanner.start(this) { m -> android.widget.Toast.makeText(this, m, android.widget.Toast.LENGTH_SHORT).show() }; return@let }
            Mod.entries.firstOrNull { it.name == name }?.let { nav.open(it, i.getStringExtra("action")) }
        }
        when (i.action) {
            android.content.Intent.ACTION_SEND -> {
                val text = i.getStringExtra(android.content.Intent.EXTRA_TEXT)?.trim().orEmpty()
                if (text.isEmpty()) return
                val cls = i.component?.className.orEmpty()
                when {
                    cls.endsWith("ShareAsNote") -> nav.open(Mod.NOTIZEN, "text:$text")
                    cls.endsWith("ShareAsEvent") -> {
                        val subject = i.getStringExtra(android.content.Intent.EXTRA_SUBJECT)?.trim().orEmpty()
                        com.multiapp.data.EventDraft.pending = com.multiapp.data.BookingParser.parse(if (subject.isNotEmpty()) "$subject\n$text" else text)
                        nav.open(Mod.KALENDER, "draft")
                    }
                    else -> nav.open(Mod.AUFGABEN, "import:$text")
                }
            }
            android.content.Intent.ACTION_VIEW -> i.data?.let { nav.open(Mod.KALENDER, "ics:$it") }
            android.content.Intent.ACTION_INSERT -> {
                com.multiapp.data.EventDraft.pending = com.multiapp.data.EventDraft.fromInsertIntent(i)
                nav.open(Mod.KALENDER, "draft")
            }
        }
    }
}
