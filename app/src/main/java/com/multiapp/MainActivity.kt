package com.multiapp

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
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
        runCatching { com.multiapp.data.AppIcons.ensure(this) }
        com.multiapp.data.Setup.init(this)
        com.multiapp.data.CloudBackup.schedule(this)
        Thread { runCatching { com.multiapp.data.FileOps.purgeTrash(applicationContext) } }.start()
        // Rotation, dark-mode switch or a restart after the app was closed in the background: back to the same area
        savedInstanceState?.getString(NAV_KEY)?.let { name -> Mod.entries.firstOrNull { it.name == name }?.let { nav.current = it } }
        // A launch intent (share, widget, tile, notification) is handled once: not again after a rotation
        // or when the app is reopened from the recent apps
        if (savedInstanceState == null && (intent.flags and android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) handle(intent)
        applyWallpaper(com.multiapp.data.Store.look.seeThrough)
        setContent {
            MultiTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val n = remember { nav }
                    BackHandler(enabled = n.current != null) { n.home() }
                    // Show the phone's wallpaper behind the app when "Durchsichtig" is on
                    val see = com.multiapp.data.Store.look.seeThrough
                    androidx.compose.runtime.LaunchedEffect(see) { applyWallpaper(see) }
                    val anim = com.multiapp.data.Store.look.anim
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    var drag by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
                    val swipe = com.multiapp.data.Store.look.swipeModules && n.current != null
                    // The setup replaces the app instead of covering it, so "Durchsichtig" shows only the wallpaper behind it
                    val setupOn = com.multiapp.data.Setup.show && !AppLock.blocks(notes = false)
                    if (!setupOn) {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().then(if (!swipe) Modifier else Modifier.pointerInput(n.current) {
                        // Swipe left/right to the next/previous area in the start page order
                        detectHorizontalDragGestures(onDragStart = { drag = 0f }, onDragEnd = {
                            val limit = with(density) { 120.dp.toPx() }
                            if (kotlin.math.abs(drag) > limit) {
                                val s = com.multiapp.data.Store.settings
                                val order = com.multiapp.screens.orderedTiles(s).filter { it.name !in s.hiddenTiles }
                                val i = order.indexOf(n.current)
                                if (i >= 0) order.getOrNull(if (drag < 0) i + 1 else i - 1)?.let { n.open(it) }
                            }
                        }) { _, d -> drag += d }
                    })) {
                    AnimatedContent(n.current, transitionSpec = {
                        when (anim) {
                            0 -> EnterTransition.None togetherWith ExitTransition.None
                            1 -> fadeIn(tween(110)) togetherWith fadeOut(tween(80))
                            3 -> (fadeIn(tween(260)) + scaleIn(spring(dampingRatio = .55f, stiffness = 300f), initialScale = .88f)) togetherWith
                                (fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 1.06f))
                            else -> fadeIn() togetherWith fadeOut()
                        }
                    }, label = "module") { m ->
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
                    }
                    SwitcherSheet(n)
                    }
                    com.multiapp.screens.Confetti()
                    com.multiapp.data.QrScanner.result?.let { com.multiapp.screens.QrResultDialog(it, n) }
                    if (AppLock.blocks(notes = n.current == Mod.NOTIZEN))
                        LockScreen(if (AppLock.scope == AppLock.Scope.NOTES) "Notizen sind gesperrt" else "Multi-App ist gesperrt")
                    if (com.multiapp.data.Help.show) com.multiapp.screens.HelpScreen(n) { com.multiapp.data.Help.show = false }
                    // First-start setup (also shown once after updating from a version without it)
                    if (setupOn)
                        com.multiapp.screens.SetupWizard { com.multiapp.data.Setup.finish(this@MainActivity) }
                }
            }
        }
    }

    /** "Durchsichtig": the wallpaper shows where the window background is transparent. */
    private fun applyWallpaper(see: Boolean) {
        // The wallpaper flag stays on all the time (set in the theme): adding or clearing it makes the system
        // rebuild the window, which was slow and on some phones did nothing. Only the window background changes,
        // which takes effect at once.
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        if (see) window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
        else window.setBackgroundDrawableResource(R.color.bg)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        nav.current?.let { outState.putString(NAV_KEY, it.name) }
    }

    private companion object { const val NAV_KEY = "nav.current" }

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
