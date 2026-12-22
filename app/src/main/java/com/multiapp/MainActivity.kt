package com.multiapp

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

import androidx.compose.ui.unit.dp
import com.multiapp.ui.clearSwipes
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import android.os.Bundle
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import com.multiapp.data.Store
import com.multiapp.data.AppLock
import com.multiapp.screens.LockScreen
import com.multiapp.screens.LockSetupDialog
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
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
    override fun attachBaseContext(base: android.content.Context) { super.attachBaseContext(base); com.multiapp.data.Tr.dress(this) }

    private val nav = Nav()

    /** True once the UI is set up (data.json read); intents that come earlier wait in [early]. */
    private var uiReady = false
    private val early = mutableListOf<android.content.Intent>()
    /** Whether this window was created with the see-through theme (wallpaper behind the app). */
    private var themeSee = false
    @Volatile private var dataReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // App start (picked 1B): Android's splash stays up only while data.json is read, on a background thread
        val splash = installSplashScreen()
        // „Durchsichtig“ (picked 4A): only then the window carries the wallpaper layer (a copy of the setting is kept
        // outside data.json, so the right window comes up before the data is read)
        themeSee = getSharedPreferences(WIN_PREFS, MODE_PRIVATE).getBoolean("see", false)
        if (themeSee) setTheme(R.style.Theme_MultiApp_SeeThrough)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // the phone got another language while the app was still in memory: its texts are built only once, so start anew
        if (com.multiapp.data.Tr.stale(this) && com.multiapp.data.Updater.working(applicationContext) == null) { com.multiapp.screens.restartApp(this); return }
        // offline crash reports (Einstellungen › Hilfe und Über › Fehlerberichte); nothing is sent
        com.multiapp.data.CrashLog.install(this)
        // one picture cache for the app, emptied when Android needs memory (picked 8C)
        com.multiapp.data.ImageCache.register(this)
        AppLock.load(this)
        if (Store.isLoaded) {
            // the app was still running: Uhr, Sprache and Einrichtung are normally read already (then this costs nothing)
            com.multiapp.data.Clock.load(this)
            com.multiapp.data.Voice.load(this)
            com.multiapp.data.Setup.init(this)
            val ctx = applicationContext
            Thread { runCatching { com.multiapp.data.Updater.onAppStart(ctx) } }.apply { priority = Thread.MIN_PRIORITY }.start()
            startUi(savedInstanceState)
        } else {
            dataReady = false
            splash.setKeepOnScreenCondition { !dataReady }
            Thread {
                // Before the first unlock after a restart, load() returns without data (as before); the UI starts anyway
                runCatching { Store.load(this) }
                // read here too, not on the main thread (speed 4A): ready before the first frame, as before
                val ctx = applicationContext
                runCatching { com.multiapp.data.Clock.load(ctx) }
                runCatching { com.multiapp.data.Updater.onAppStart(ctx) }
                runCatching { com.multiapp.data.Voice.load(ctx) }
                runCatching { com.multiapp.data.Setup.init(ctx) }
                runOnUiThread {
                    if (!isDestroyed) runCatching { startUi(savedInstanceState) }.onFailure { dataReady = true; throw it }
                    dataReady = true
                }
            }.start()
        }
    }

    /** Everything that needs data.json; runs on the main thread once it is read. */
    private fun startUi(savedInstanceState: Bundle?) {
        dataReady = true
        // Uhr, Updater, Sprache and Einrichtung were read before this (see onCreate), off the main thread
        // After the first frame, in the background: alarms, timers and all reminders set again (covers anything Android
        // dropped, e.g. after „Beenden“; reminders whose time passed meanwhile come as one „Verpasst“ notification), the
        // app icon, the icon shortcuts (only when changed), the last music queue (paused), backup jobs, and reading
        // positions and the library read ahead (they are also read the first time something needs them)
        val fresh = savedInstanceState == null
        val ctx = applicationContext
        if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) runCatching { com.multiapp.data.Sync.onForeground(ctx) }
        window.decorView.post {
            Thread {
                // „Vorlesen“ in other apps' text menus follows the setting (also after a restore)
                runCatching { com.multiapp.data.Speaker.syncSelectRead(ctx) }
                // the widget list's examples: once per app version and look (speed 1C)
                runCatching { com.multiapp.data.Widgets.publishPreviews(ctx) }
                if (com.multiapp.data.Tr.changed(ctx)) runCatching { com.multiapp.data.Widgets.requestUpdate(ctx) }
                if (fresh) {
                    runCatching { com.multiapp.data.Reminders.rescheduleAll(ctx) }
                    runCatching { com.multiapp.data.Reminders.checkMissed(ctx) }
                } else runCatching { com.multiapp.data.ClockAlarms.rescheduleAll(ctx) }
                runCatching { com.multiapp.data.AppIcons.ensure(ctx) }
                // shortcuts on the app icon (chosen in Einstellungen › Startseite; Aufgabe, Notiz, Termin, Timer at first)
                runCatching { com.multiapp.data.scan.ScanShortcuts.publish(ctx) }
                // Aufräum-Regeln run while charging, only when one is on (Zusammenspiel 17A)
                runCatching { com.multiapp.data.Tidy.schedule(ctx) }
                // the last queue, title and place come back paused, with the mini player (picked 17B)
                runCatching { com.multiapp.data.Podcasts.load(ctx) }
                runCatching { com.multiapp.data.Music.restore(ctx) }
                runCatching { com.multiapp.data.CloudBackup.schedule(ctx) }
                runCatching { com.multiapp.data.Reading.load(ctx) }
                runCatching { com.multiapp.data.Library.load(ctx) }
                runCatching { com.multiapp.data.FileOps.purgeTrash(ctx) }
                runCatching { com.multiapp.data.Recordings.rescue(ctx) }
                // recordings not written out yet (long ones only while charging)
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ runCatching { com.multiapp.data.RecTexts.auto(ctx) } }, 8000)
                // files with a reading place, playlist or link that got a new name in another app
                runCatching { com.multiapp.data.Moved.look(ctx) }
                // decrypted Tresor copies and tool work files never outlive an app start
                if (fresh) runCatching { com.multiapp.data.ToolFiles.clearWork(ctx); com.multiapp.data.Safe.openDir(ctx).listFiles()?.forEach { it.delete() } }
            }.apply { priority = Thread.MIN_PRIORITY }.start()
        }
        // Rotation, dark-mode switch or a restart after the app was closed in the background: back to the same area
        savedInstanceState?.getString(NAV_KEY)?.let { name -> Mod.entries.firstOrNull { it.name == name }?.let { nav.current = it } }
        // A launch intent (share, widget, tile, notification) is handled once: not again after a rotation
        // or when the app is reopened from the recent apps
        if (savedInstanceState == null && (intent.flags and android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) handle(intent)
        uiReady = true
        early.toList().also { early.clear() }.forEach { handle(it) }
        applyWallpaper(com.multiapp.data.Store.look.seeThrough)
        com.multiapp.ui.NavHolder.nav = nav
        setContent {
            MultiTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val n = remember { nav }
                    // Back gesture preview (picked 12A): while swiping, the area shrinks and the start page peeks out
                    // behind it; letting go leaves, pulling back springs back. The areas' own back steps (search,
                    // filters, folders …) come first, as before.
                    var backP by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
                    val shownP by androidx.compose.animation.core.animateFloatAsState(backP,
                        if (backP == 0f) androidx.compose.animation.core.spring<Float>() else androidx.compose.animation.core.snap<Float>(), label = "backPeek")
                    androidx.activity.compose.PredictiveBackHandler(enabled = n.current != null) { progress ->
                        try {
                            progress.collect { e -> backP = e.progress }
                            n.back()
                            backP = 0f
                        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                            backP = 0f
                            throw e
                        }
                    }
                    // Show the phone's wallpaper behind the app when "Durchsichtig" is on
                    val see = com.multiapp.data.Store.look.seeThrough
                    val darkWin = com.multiapp.ui.isAppDark()
                    androidx.compose.runtime.LaunchedEffect(see, darkWin, Store.settings.black) { applyWallpaper(see) }
                    val anim = com.multiapp.data.Store.look.anim
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    val swipe = com.multiapp.data.Store.look.swipeModules && n.current != null
                    // The setup replaces the app instead of covering it, so "Durchsichtig" shows only the wallpaper behind it
                    val setupOn = com.multiapp.data.Setup.show && !AppLock.blocks(notes = false)
                    // Locked: the modules (and their dialogs and sheets) leave the screen instead of staying under the lock
                    val appLocked = AppLock.blocks(notes = false)
                    if (!setupOn && !appLocked) {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().then(if (!swipe) Modifier else Modifier.pointerInput(n.current) {
                        // Swipe left/right to the next/previous area in the start page order
                        clearSwipes { drag ->
                            val limit = with(density) { 120.dp.toPx() }
                            if (kotlin.math.abs(drag) > limit) {
                                val s = com.multiapp.data.Store.settings
                                val order = com.multiapp.screens.orderedTiles(s).filter { it.name !in s.hiddenTiles }
                                val i = order.indexOf(n.current)
                                if (i >= 0) order.getOrNull(if (drag < 0) i + 1 else i - 1)?.let { n.open(it) }
                            }
                        }
                    })) {
                    val peek = shownP > 0.001f && n.current != null
                    // the start page behind the shrinking area (not with "Durchsichtig": it would shine through)
                    if (peek && n.from == null && !see) com.multiapp.ui.InPart(com.multiapp.data.TilePart.START) { HomeScreen(n) }
                    AnimatedContent(n.current, modifier = Modifier.graphicsLayer {
                        if (peek) {
                            val sc = 1f - 0.1f * shownP
                            scaleX = sc; scaleY = sc
                            shape = androidx.compose.foundation.shape.RoundedCornerShape((28 * shownP).dp)
                            clip = true
                        }
                    }.then(if (peek) Modifier.background(MaterialTheme.colorScheme.background) else Modifier), transitionSpec = {
                        when (anim) {
                            0 -> EnterTransition.None togetherWith ExitTransition.None
                            1 -> fadeIn(tween(110)) togetherWith fadeOut(tween(80))
                            3 -> (fadeIn(tween(260)) + scaleIn(spring(dampingRatio = .55f, stiffness = 300f), initialScale = .88f)) togetherWith
                                (fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 1.06f))
                            else -> fadeIn() togetherWith fadeOut()
                        }
                    }, label = "module") { m ->
                        when (m) {
                            null -> com.multiapp.ui.InPart(com.multiapp.data.TilePart.START) { HomeScreen(n) }
                            Mod.KALENDER -> CalendarScreen(n)
                            Mod.AUFGABEN -> TasksScreen(n)
                            Mod.GEWOHNHEITEN -> TasksScreen(n, habitsOnly = true)
                            Mod.NOTIZEN -> if (!AppLock.blocks(notes = true)) NotesScreen(n)
                            Mod.DATEIEN -> com.multiapp.ui.InPart(com.multiapp.data.TilePart.FILES) { FilesScreen(n) }
                            Mod.RECHNER -> CalculatorScreen(n)
                            Mod.UHR -> com.multiapp.screens.ClockScreen(n)
                            Mod.ARCHIVE -> com.multiapp.ui.InPart(com.multiapp.data.TilePart.FILES) { ArchiveScreen(n) }
                            Mod.APPS -> AppsScreen(n)
                            Mod.WERKZEUGE -> com.multiapp.ui.InPart(com.multiapp.data.TilePart.TOOLS) { com.multiapp.screens.ToolsScreen(n) }
                            Mod.TRESOR -> com.multiapp.screens.SafeScreen(n)
                            Mod.GALERIE -> com.multiapp.ui.InPart(com.multiapp.data.TilePart.ALBUMS) { com.multiapp.screens.GalleryScreen(n) }
                            Mod.EINSTELLUNGEN -> com.multiapp.ui.InPart(com.multiapp.data.TilePart.SETTINGS) { SettingsScreen(n) }
                            Mod.BIBLIOTHEK -> com.multiapp.screens.LibraryScreen(n)
                            Mod.MUSIK -> com.multiapp.screens.MusicScreen(n)
                        }
                    }
                    }
                    val lockOn = AppLock.blocks(notes = n.current == Mod.NOTIZEN)
                    if (!lockOn) com.multiapp.ui.InPart(com.multiapp.data.TilePart.SWITCHER) { SwitcherSheet(n) }
                    // counts openings for "Nach Nutzung sortieren" (does nothing while that is off)
                    androidx.compose.runtime.LaunchedEffect(n.current) { n.current?.let { com.multiapp.screens.recordTileUse(it) } }
                    }
                    com.multiapp.screens.Confetti()
                    val lockShown = AppLock.blocks(notes = n.current == Mod.NOTIZEN)
                    // „In den Papierkorb gelegt · Rückgängig“, the same in every area
                    if (!lockShown) com.multiapp.ui.UndoHost()
                    com.multiapp.screens.ByUseAsk.Host()
                    if (!lockShown) { com.multiapp.screens.MovedAsk(); com.multiapp.ui.DeleteAskHost() }
                    // Kürzen and Als GIF, over every screen
                    if (!lockShown) com.multiapp.screens.VideoStudioHost()
                    // own QR scanner (camera inside Multi-App), over every screen
                    if (!lockShown && com.multiapp.data.QrScanner.scanning) com.multiapp.screens.QrScanScreen(n)
                    // "Scan bearbeiten" from the PDF viewer: the scanner with the saved pages, over every screen
                    com.multiapp.screens.ScanEdit.id?.let { sid ->
                        if (!lockShown) com.multiapp.screens.ScanScreen(onClose = { com.multiapp.screens.ScanEdit.id = null }, editId = sid) { f ->
                            com.multiapp.screens.ScanEdit.id = null
                            f?.let { n.jump(Mod.DATEIEN, "open:" + it.path) }
                        }
                    }
                    if (!lockShown) com.multiapp.data.QrScanner.result?.let { com.multiapp.screens.QrResultDialog(it, n) }
                    // photos and files shared into Multi-App: where they go (picked together 1A)
                    if (!lockShown) com.multiapp.screens.ShareInHost(n)
                    if (!lockShown && com.multiapp.data.ShareIn.busy) androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                        androidx.compose.material3.CircularProgressIndicator()
                    }
                    // „Wie Scan verbessern“ for shared photos: the scanner with them as pages, over every screen
                    com.multiapp.screens.ScanPhotos.files?.let { fs ->
                        if (!lockShown) com.multiapp.screens.ScanScreen(onClose = { com.multiapp.screens.ScanPhotos.files = null }, photos = fs) { f ->
                            com.multiapp.screens.ScanPhotos.files = null
                            f?.let { n.jump(Mod.DATEIEN, "open:" + it.path) }
                        }
                    }
                    // „Scan verworfen · Rückgängig“: the scanner again with the discarded pages, over every screen
                    com.multiapp.screens.ScanUndo.reopen?.let { h ->
                        if (!lockShown) androidx.compose.runtime.key(h) {
                            com.multiapp.screens.ScanScreen(onClose = { com.multiapp.screens.ScanUndo.reopen = null }, restored = h) { f ->
                                com.multiapp.screens.ScanUndo.reopen = null
                                f?.let { n.jump(Mod.DATEIEN, "open:" + it.path) }
                            }
                        }
                    }
                    // own choosers for photos, videos and files, over every screen (also over sheets and dialogs)
                    if (!lockShown) com.multiapp.screens.PickerHost()
                    if (lockShown)
                        LockScreen(if (AppLock.scope == AppLock.Scope.NOTES) "Notizen sind gesperrt" else "Multi-App ist gesperrt")
                    if (com.multiapp.data.Help.show && !lockShown) com.multiapp.screens.HelpScreen(n) { com.multiapp.data.Help.show = false }
                    // „Vorlesen“: the small player over every screen (next to the + on the start page); never over the lock,
                    // and no sentence of a note while notes are locked
                    val sp = com.multiapp.data.Speaker
                    // (the book reader shows its own player while it reads aloud)
                    if (sp.active && !lockShown && !AppLock.blocks(notes = sp.source?.startsWith("note:") == true) && !setupOn &&
                        !com.multiapp.screens.viewers.BookAloud.covering)
                        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                            com.multiapp.screens.ReadPlayerBar(Modifier.align(androidx.compose.ui.Alignment.BottomStart).navigationBarsPadding().imePadding()
                                .padding(start = 16.dp, end = 88.dp, bottom = if (n.current == null) 16.dp else 76.dp))
                        }
                    // data.json could not be read completely: asked once what to do
                    com.multiapp.screens.DataProblemDialog()
                    // Recents shows a blank card while a lock is set up (screenshots stay possible)
                    androidx.compose.runtime.LaunchedEffect(AppLock.scope) {
                        if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(AppLock.scope == AppLock.Scope.OFF)
                    }
                    // last steps for a crash report: only which area is open, never content
                    androidx.compose.runtime.LaunchedEffect(nav.current) { com.multiapp.data.CrashLog.area = nav.current?.title ?: "Start"; com.multiapp.data.CrashLog.step(com.multiapp.data.CrashLog.area) }
                    // after a crash or hang: one message with „Bericht“
                    com.multiapp.screens.CrashNotice()
                    // Tresor content or an unlocked locked note on screen: no screenshots, blank card in „Letzte Apps“
                    val secure = com.multiapp.ui.SecureScreen.shown > 0 && Store.prefs.secureShots
                    androidx.compose.runtime.LaunchedEffect(secure) {
                        if (secure) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                        else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                    }
                    // a video whose sound went on over the lock comes back
                    if (!setupOn && !appLocked) com.multiapp.screens.viewers.KeptVideo()
                    // Intents that came in while locked run once unlocked
                    androidx.compose.runtime.LaunchedEffect(AppLock.locked) {
                        if (!AppLock.locked && waiting.isNotEmpty()) { val l = waiting.toList(); waiting.clear(); l.forEach { handle(it) } }
                    }
                    // First-start setup (also shown once after updating from a version without it)
                    if (setupOn)
                        com.multiapp.screens.SetupWizard { com.multiapp.data.Setup.finish(this@MainActivity) }
                }
            }
        }
    }

    /**
     * "Durchsichtig" (picked 4A): the wallpaper layer only exists while it is on. The window background changes at once;
     * when the setting itself changed, the window is made again once with the other theme (adding or clearing the
     * wallpaper flag on a running window was slow and on some phones did nothing).
     */
    private fun applyWallpaper(see: Boolean) {
        if (see) window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
        else window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(windowColor()))
        val sp = getSharedPreferences(WIN_PREFS, MODE_PRIVATE)
        if (sp.getBoolean("see", false) != see) sp.edit().putBoolean("see", see).commit()
        if (see != themeSee) { themeSee = see; recreate() }
    }

    /** Solid window colour in the app's own Hell/Dunkel choice, so a dark app never flashes light (start, keyboard). */
    private fun windowColor(): Int {
        val s = Store.settings
        val night = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val dark = when (s.themeMode) { 1 -> false; 2 -> true; else -> night }
        return when { !dark -> 0xFFFBF8FF.toInt(); s.black -> android.graphics.Color.BLACK; else -> 0xFF121318.toInt() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        nav.current?.let { outState.putString(NAV_KEY, it.name) }
    }

    private companion object { const val NAV_KEY = "nav.current"; const val WIN_PREFS = "window" }

    override fun onStart() {
        super.onStart(); AppLock.onForeground()
        // the Tresor closes after 30 s in the background, and whenever the app lock locks again
        com.multiapp.data.Safe.onForeground(this)
        if (AppLock.locked) com.multiapp.data.Safe.close(this)
        if (dataReady) runCatching { com.multiapp.data.Sync.onForeground(applicationContext) }
    }
    override fun onStop() { super.onStop(); AppLock.onBackground(); com.multiapp.data.Safe.onBackground(); com.multiapp.data.Sync.onBackground(); Store.flush() }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (!uiReady) { early.add(intent); return }
        handle(intent)
    }

    /** Copies shared photos and files into the cache (background), then shows the sheet with the targets. */
    private fun receiveShared(i: android.content.Intent, uris: List<android.net.Uri>) {
        val text = i.getStringExtra(android.content.Intent.EXTRA_TEXT)?.trim().orEmpty()
        val share = com.multiapp.data.ShareIn
        share.busy = true
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val (got, failed) = runCatching { share.receive(this@MainActivity, uris) }.getOrDefault(emptyList<com.multiapp.data.ShareIn.Item>() to uris.size)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                share.busy = false
                if (failed > 0) com.multiapp.ui.toast(this@MainActivity,
                    if (got.isEmpty()) "Das Geteilte konnte nicht gelesen werden" else "${com.multiapp.ui.anz(failed, "Datei")} konnten nicht gelesen werden")
                if (got.isNotEmpty()) { share.text = text; share.items = got }
            }
        }
    }

    /** A .txt file shared to „Als Aufgaben“, „Als Notiz“ or „Als Termin“: its text goes the same way as shared text. */
    private fun sharedTextFile(i: android.content.Intent) {
        val u = com.multiapp.data.ShareIn.uris(i).firstOrNull { com.multiapp.data.ShareIn.allowed(this, it) }
        if (u == null) { com.multiapp.ui.toast(this, "Da war kein Text dabei"); return }
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val text = runCatching {
                contentResolver.openInputStream(u)?.use { s -> val b = ByteArray(1_000_000); var n = 0; while (n < b.size) { val r = s.read(b, n, b.size - n); if (r < 0) break; n += r }; b.copyOf(n) }
                    ?.let { com.multiapp.data.TextCodec.decode(it).text.trim() }
            }.getOrNull().orEmpty()
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                if (text.isEmpty()) com.multiapp.ui.toast(this@MainActivity, "Die Datei ist leer oder kein Text")
                else handle(android.content.Intent(i).apply { removeExtra(android.content.Intent.EXTRA_STREAM); clipData = null; putExtra(android.content.Intent.EXTRA_TEXT, text) })
            }
        }
    }

    /** Intents that arrived while the lock covered their target; [handle]d again after unlocking. */
    private val waiting = mutableListOf<android.content.Intent>()

    private fun handle(i: android.content.Intent?) {
        if (i == null) return
        // Internal commands only from Multi-App's own widgets, tiles, notifications and shortcuts
        val own = com.multiapp.data.OwnIntents.isOwn(this, i)
        val open = i.getStringExtra("open")
        val forNotes = open == Mod.NOTIZEN.name ||
            (i.action == android.content.Intent.ACTION_SEND && i.component?.className.orEmpty().endsWith("ShareAsNote"))
        val acts = i.action == android.content.Intent.ACTION_SEND || i.action == android.content.Intent.ACTION_SEND_MULTIPLE ||
            i.action == android.content.Intent.ACTION_VIEW || i.action == android.content.Intent.ACTION_INSERT
        if ((open != null || acts) && AppLock.blocks(notes = forNotes)) {
            if (waiting.size >= 5) waiting.removeAt(0)
            waiting += i
            if (forNotes && AppLock.scope == AppLock.Scope.NOTES) nav.open(Mod.NOTIZEN)
            return
        }
        open?.let { name ->
            if (name == "QR") { if (own) com.multiapp.data.QrScanner.start(this) { m -> com.multiapp.ui.toast(this, m) }; return@let }
            // Quick-settings tile „Sprechen“: the start page listens and offers Aufgabe, Termin or Notiz
            if (name == "SPEAK") { if (own && com.multiapp.data.Voice.speakTile) { nav.home(); com.multiapp.screens.SpeakRequest.open = true }; return@let }
            Mod.entries.firstOrNull { it.name == name }?.let { nav.open(it, com.multiapp.data.OwnIntents.allowedAction(i.getStringExtra("action"), own)) }
        }
        when (i.action) {
            android.content.Intent.ACTION_SEND, android.content.Intent.ACTION_SEND_MULTIPLE -> {
                val cls = i.component?.className.orEmpty()
                // photos and files (picked together 1A): copied in, then the „Multi-App“ sheet asks where they go
                val streams = if (cls.endsWith("ShareFiles") || i.action == android.content.Intent.ACTION_SEND_MULTIPLE) com.multiapp.data.ShareIn.uris(i) else emptyList()
                // one calendar file goes straight to the question „Termine übernehmen?“ (second check 12B)
                if (streams.size == 1 && com.multiapp.data.ShareIn.allowed(this, streams[0]) && com.multiapp.data.ShareIn.isIcs(this, streams[0], i.type)) {
                    nav.open(Mod.KALENDER, "ics:${streams[0]}"); return
                }
                if (streams.isNotEmpty()) { receiveShared(i, streams); return }
                val text = i.getStringExtra(android.content.Intent.EXTRA_TEXT)?.trim().orEmpty()
                if (text.isEmpty()) { sharedTextFile(i); return }
                if (cls.endsWith("ShareFiles")) { nav.open(Mod.NOTIZEN, "text:$text"); return }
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
            android.content.Intent.ACTION_VIEW -> i.data?.let { u ->
                // Never the app's own private files (another app could otherwise make it read them)
                val dirs = listOfNotNull(applicationInfo.dataDir, dataDir.path, filesDir.parent).mapNotNull { d -> runCatching { java.io.File(d).canonicalPath }.getOrNull() }
                if (com.multiapp.data.OwnIntents.icsAllowed(u.scheme, u.authority, u.path, packageName, dirs)) nav.open(Mod.KALENDER, "ics:$u")
                else com.multiapp.ui.toast(this, "Diese Datei kann nicht geöffnet werden")
            }
            android.content.Intent.ACTION_INSERT -> {
                com.multiapp.data.EventDraft.pending = com.multiapp.data.EventDraft.fromInsertIntent(i)
                nav.open(Mod.KALENDER, "draft")
            }
            // Other apps and the assistant: „Wecker auf 7 Uhr“, „Timer 5 Minuten“ (only from the Uhr entry of the manifest)
            android.provider.AlarmClock.ACTION_SET_ALARM, android.provider.AlarmClock.ACTION_SET_TIMER,
            android.provider.AlarmClock.ACTION_SHOW_ALARMS, android.provider.AlarmClock.ACTION_SHOW_TIMERS -> {
                val r = com.multiapp.data.ClockIntents.handle(this, i)
                r.toast?.let { com.multiapp.ui.toast(this, it) }
                if (r.open != null) nav.open(Mod.UHR, r.open)
                else if (r.finish && isTaskRoot && nav.current == null) finish()
            }
        }
    }
}
