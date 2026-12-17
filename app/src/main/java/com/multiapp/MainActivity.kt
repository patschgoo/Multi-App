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

class MainActivity : ComponentActivity() {
    private val nav = Nav()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Store.load(this)
        com.multiapp.data.Updater.onAppStart(this)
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
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: android.content.Intent?) {
        i?.getStringExtra("open")?.let { name -> Mod.entries.firstOrNull { it.name == name }?.let { nav.open(it) } }
    }
}
