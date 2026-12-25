package com.multiapp.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.multiapp.data.NotifLook.look
import com.multiapp.data.SwitchState.Status
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * „Umzug von alten Apps“ (picked 2026-12-25): finds the old apps on the phone, leads through them one after the other,
 * remembers what every take-over brought, can take it back, and helps to tidy the old apps up afterwards. All offline.
 */
object Switching {
    private const val FILE = "switch.json"
    private const val WORK = "switch"
    private const val CH = "switch"
    private const val NOTIF = 4718
    private const val DAY = 86_400_000L
    /** AreaWin action of the reminder */
    const val TIDY_ACTION = "switch:tidy"

    sealed interface Page {
        data object Overview : Page
        /** [going] false = the page that introduces the app */
        data class App(val pkg: String, val going: Boolean) : Page
        data object Files : Page
        data class Arrived(val move: Long) : Page
        data object Tidy : Page
    }

    /** The open pages of the guide, the shown one last; empty = closed. */
    var stack by mutableStateOf<List<Page>>(emptyList())
    /** An import window of another screen is open: the guide waits behind it. */
    var hold by mutableIntStateOf(0)
    var state by mutableStateOf(SwitchState())
        private set
    private var file: File? = null

    @Synchronized
    fun load(ctx: Context) {
        if (file != null) return
        val f = File(ctx.filesDir, FILE)
        SideFiles.readObject(f, "Umzug", ctx)?.let { o -> runCatching { state = SwitchState.from(o) } }
        file = f
    }

    /** Written at once: Android may close Multi-App while the old app is open. */
    @Synchronized
    private fun set(ctx: Context, change: (SwitchState) -> SwitchState) {
        load(ctx)
        state = change(state)
        file?.let { SideFiles.write(it, state.toJson().toString()) }
    }

    // ------------------------------------------------------------------------------------------------ pages

    fun start(ctx: Context) {
        set(ctx) { it.copy(started = if (it.started == 0L) System.currentTimeMillis() else it.started, cardOff = false) }
        stack = listOf(Page.Overview)
    }

    /** Ticked in the first setup: [take] of [all]; the guide opens once the setup is done ([planned]). */
    fun plan(ctx: Context, all: List<String>, take: Set<String>) {
        val now = System.currentTimeMillis()
        set(ctx) { s -> all.fold(s) { a, p -> a.with(p, if (p in take) Status.OPEN else Status.SKIPPED, now) } }
        planned = take.isNotEmpty()
    }
    private var planned = false

    fun afterSetup(ctx: Context) { if (planned) { planned = false; start(ctx) } }

    fun push(p: Page) { stack = stack + p }
    /** Shows [p] in place of the open page. */
    fun turn(p: Page) { stack = stack.dropLast(1) + p }
    fun back() { stack = stack.dropLast(1) }
    fun close() { stack = emptyList() }

    /** The next open app after the shown one, or the tidy-up page. */
    fun next(apps: List<Found>) {
        val open = apps.firstOrNull { it.app.way != OldWay.NOTHING && state.of(it.app.pkg) == Status.OPEN }
        stack = listOf(Page.Overview, if (open != null) Page.App(open.app.pkg, false) else Page.Tidy)
    }

    fun hideCard(ctx: Context) = set(ctx) { it.copy(cardOff = true) }
    fun mark(ctx: Context, pkg: String, s: Status) = set(ctx) { it.with(pkg, s, System.currentTimeMillis()) }

    /** After Android closed Multi-App while the old app was open: the guide goes on where it was. */
    fun resume(ctx: Context) {
        load(ctx)
        val w = state.wait ?: return
        val fresh = System.currentTimeMillis() - state.waitAt in 0..30 * 60_000L
        set(ctx) { it.copy(wait = null) }
        if (fresh && stack.isEmpty()) stack = listOf(Page.Overview, Page.App(w, true))
    }

    /** Back from the old app, with Multi-App still running. */
    fun returned(ctx: Context) { if (state.wait != null) set(ctx) { it.copy(wait = null) } }

    fun openApp(ctx: Context, a: OldApp): Boolean {
        val i = if (a.web != null) Intent(Intent.ACTION_VIEW, Uri.parse(a.web)) else ctx.packageManager.getLaunchIntentForPackage(a.pkg)
        set(ctx) { it.copy(wait = a.pkg, waitAt = System.currentTimeMillis()) }
        return i != null && runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    // ------------------------------------------------------------------------------------------------ the old apps

    /** An old app on this phone. [system]: came with the phone, so Android can only turn it off. */
    class Found(val app: OldApp, val system: Boolean)

    /** The known old apps that are installed, in the order of the areas. Not on the main thread. */
    fun apps(ctx: Context): List<Found> {
        val pm = ctx.packageManager
        fun info(pkg: String) = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()?.takeIf { it.enabled }
        val clocks = runCatching { AlarmImport.apps(ctx) }.getOrDefault(emptyList()).map { OldApps.clock(it.pkg, it.name) }
        return (OldApps.all + clocks).mapNotNull { a -> info(a.pkg)?.let { Found(a, it.flags and ApplicationInfo.FLAG_SYSTEM != 0) } }
            .sortedBy { it.app.area.ordinal }
    }

    /** Where the backup of [a] may lie: the newest file with its name, on every storage. Not on the main thread. */
    fun findBackup(ctx: Context, a: OldApp): File? {
        val name = a.file ?: return null
        if (!FileOps.hasAccess()) return null
        var best: File? = null
        var seen = 0
        fun walk(d: File, depth: Int) {
            for (f in d.listFiles() ?: return) {
                if (++seen > 40_000) return
                if (f.isDirectory) { if (depth < 5 && !(depth == 0 && f.name == "Android")) walk(f, depth + 1) }
                else if (name.matches(f.name) && f.length() > 0 && f.lastModified() > (best?.lastModified() ?: 0L)) best = f
            }
        }
        for (v in Volumes.all(ctx)) { walk(File(v.root, "Android/media/${a.pkg}"), 1); walk(v.root, 0) }
        return best
    }

    /** What Dateimanager+ still keeps in its hidden bin (picked 5B). */
    class OldBin(val dirs: List<File>, val files: Int, val bytes: Long)

    fun bin(ctx: Context): OldBin? {
        if (!FileOps.hasAccess()) return null
        val dirs = Volumes.all(ctx).map { File(it.root, ".\$recycle_bin\$") }.filter { it.isDirectory }
        var n = 0; var bytes = 0L
        dirs.forEach { d -> d.walkTopDown().filter { it.isFile && it.name != ".nomedia" }.forEach { n++; bytes += it.length() } }
        return if (n == 0) null else OldBin(dirs, n, bytes)
    }

    /** Deletes it for good (asked before). True when nothing is left. */
    fun emptyBin(b: OldBin): Boolean = b.dirs.map { d -> d.listFiles().orEmpty().map { it.deleteRecursively() }.all { it } }.all { it }

    // ------------------------------------------------------------------------------------------------ taking over

    /** Keeps the state before a take-over (7B), once for all lists sent within an hour. Throws when there is no room. */
    private suspend fun keepState(ctx: Context, name: String, again: Boolean = false) = withContext(Dispatchers.IO) {
        val dir = DailyCopies.dir(ctx.filesDir)
        if (!again || MoveCopies.list(dir).firstOrNull { it.app == name }.let { it == null || System.currentTimeMillis() - it.time > 3_600_000L })
            MoveCopies.keep(dir, name, Store.jsonForBackup())
    }

    private fun finish(ctx: Context, m: Move, pkgs: Collection<String>, s: Status = Status.DONE) {
        val now = System.currentTimeMillis()
        set(ctx) { st -> pkgs.fold(st.with(m)) { a, p -> a.with(p, s, now) } }
    }

    /** Notes and tasks out of a file; [pkg] null = found out from the file. Call on the main thread. */
    suspend fun takeFile(ctx: Context, h: Haul, pkg: String?, file: String): Move {
        val from = OldApps.bySource(h.sources)
        val app = from.firstOrNull { it.pkg == pkg } ?: from.firstOrNull() ?: OldApps.all.firstOrNull { it.pkg == pkg }
        val name = app?.name ?: h.sources.firstOrNull() ?: file
        keepState(ctx, name)
        val r = ForeignImport.apply(ctx, h)
        val m = Move(System.currentTimeMillis(), app?.pkg ?: "", name, file, ForeignImport.rows(h),
            h.locked.map { Move.Miss(it.ifEmpty { "Ohne Titel" }, "Dort mit Passwort gesperrt") } + h.skipped.map { Move.Miss("", it) }, r.twice,
            notes = Store.notes.filter { it.id in r.noteIds }.associate { it.id to Move.print(it) },
            tasks = Store.tasks.filter { it.id in r.taskIds }.associate { it.id to Move.print(it) },
            folders = r.folders, lists = r.lists)
        finish(ctx, m, (from.map { it.pkg } + listOfNotNull(app?.pkg)).distinct())
        return m
    }

    /** One list copied from Microsoft To Do; all lists together are one take-over. Returns how many tasks. Main thread. */
    suspend fun takeToDo(ctx: Context, copy: ToDoText.Copy, list: String, old: List<Task>): Int {
        val name = OldApps.all.first { it.pkg == OldApps.TODO }.name
        load(ctx)
        val now = state.move(OldApps.TODO)?.takeIf { state.of(OldApps.TODO) == Status.OPEN }
        keepState(ctx, name, again = now != null)
        old.forEach { Store.deleteTask(it.id) }
        val before = Store.tasks.map { it.id }.toSet()
        val lists = Store.taskLists.toSet()
        val n = Importers.addToDo(copy, list)
        val new = Store.tasks.filter { it.id !in before }
        val m = now ?: Move(System.currentTimeMillis(), OldApps.TODO, name)
        val rows = m.rows.toMutableList()
        new.groupBy { it.list }.forEach { (l, t) ->
            val i = rows.indexOfFirst { it.label == l }
            if (i >= 0) rows[i] = rows[i].copy(here = rows[i].here + t.size) else rows += Move.Row(l, null, t.size)
        }
        finish(ctx, m.copy(rows = rows, tasks = m.tasks + new.associate { it.id to Move.print(it) }, lists = m.lists + (Store.taskLists - lists)),
            listOf(OldApps.TODO), Status.OPEN)
        return n
    }

    /** Alarms read from the clock app [pkg], already added. */
    fun tookAlarms(ctx: Context, pkg: String, l: List<Alarm>, found: Int) {
        val name = runCatching { ctx.packageManager.let { pm -> pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() } }.getOrDefault("Uhr")
        finish(ctx, Move(System.currentTimeMillis(), pkg, name, rows = listOf(Move.Row("Wecker", found, l.size)),
            missing = if (found > l.size) listOf(Move.Miss("", "Nicht angehakt: schon da oder ausgelassen")) else emptyList(),
            alarms = l.associate { it.id to Move.print(it) }), listOf(pkg))
    }

    private fun key(title: String, start: Long, allDay: Boolean) = "$start|$allDay|${title.trim()}"

    /** Events whose repetition the offline calendar can't show. */
    fun refused(l: List<IcsEvent>) = l.filter { e -> e.rrule != null && LocalCal.normalizeRule(e.rrule, e.start, e.allDay) == null }

    /** Copies [cals] once into the calendar that lives only in Multi-App and hides them, so nothing shows twice (picked 4B). Main thread. */
    suspend fun copyCalendars(ctx: Context, cals: List<PhoneCal.Source>): Move {
        val name = OldApps.all.first { it.pkg == OldApps.CALENDAR }.name
        keepState(ctx, name)
        val before = Store.localEvents.map { it.id }.toSet()
        val there = Store.localEvents.map { key(it.title, it.begin, it.allDay) }.toHashSet()
        val rows = mutableListOf<Move.Row>(); val missing = mutableListOf<Move.Miss>(); var twice = 0
        for (c in cals) {
            val no = refused(c.events).toSet()
            val new = c.events.filter { it !in no && key(it.title, it.start, it.allDay) !in there }
            twice += c.events.size - no.size - new.size
            val r = Importers.insertEvents(ctx, LocalCal.ID, new)
            rows += Move.Row(c.name, c.events.size, c.events.size - no.size - (new.size - r.added - r.updated))
            no.forEach { missing += Move.Miss(it.title, LocalCal.UNSUPPORTED) }
        }
        val p = Store.prefs
        val hide = cals.map { it.id }.filter { it >= 0 && it !in p.calHidden }
        Store.prefs = p.copy(calHidden = p.calHidden + hide - LocalCal.ID, calMode = if (CalendarRepo.mode(ctx) == 0) 2 else p.calMode, evCalendar = LocalCal.ID)
        Store.save(); Store.calVersion++
        val m = Move(System.currentTimeMillis(), OldApps.CALENDAR, name, rows = rows, missing = missing, twice = twice,
            events = Store.localEvents.filter { it.id !in before }.associate { it.id to Move.print(it) }, cal = Move.CalBefore(hide, p.calMode, p.evCalendar))
        finish(ctx, m, listOf(OldApps.CALENDAR))
        return m
    }

    /** Undoes one take-over (picked 7A): what it brought goes to the Papierkorb, what was changed since stays. Returns (gone, kept). Main thread. */
    fun undo(ctx: Context, m: Move): Pair<Int, Int> {
        val now = System.currentTimeMillis()
        val (notes, n2) = Move.split(Store.notes.toList(), m.notes, { it.id }, { Move.print(it) })
        val (tasks, t2) = Move.split(Store.tasks.toList(), m.tasks, { it.id }, { Move.print(it) })
        val (events, e2) = Move.split(Store.localEvents.toList(), m.events, { it.id }, { Move.print(it) })
        val (alarms, a2) = Move.split(Clock.alarms.toList(), m.alarms, { it.id }, { Move.print(it) })
        notes.forEach { n ->
            Reminders.cancel(ctx, n)
            Store.notes.removeAll { it.id == n.id }
            // always to the Papierkorb, also when notes are otherwise deleted at once
            Store.noteTrash.add(0, n to now)
        }
        tasks.forEach { Store.deleteTask(it.id) }
        events.forEach { ItemTrash.put(it); LocalCal.delete(ctx, it.id) }
        alarms.forEach { Clock.delete(ctx, it) }
        Store.folders.removeAll { f -> f in m.folders && Store.notes.none { it.folder == f } }
        Store.taskLists.removeAll { l -> l in m.lists && Store.tasks.none { it.list == l } }
        m.cal?.let { c ->
            val p = Store.prefs
            Store.prefs = p.copy(calHidden = p.calHidden - c.hidden.toSet(), calMode = if (p.calMode == 2) c.mode else p.calMode,
                evCalendar = if (p.evCalendar == LocalCal.ID) c.newEvents else p.evCalendar)
            Store.calVersion++
        }
        Store.save()
        set(ctx) { it.with(m.copy(undone = true)).let { s -> if (m.pkg.isEmpty()) s else s.with(m.pkg, Status.OPEN, now) } }
        return notes.size + tasks.size + events.size + alarms.size to n2.size + t2.size + e2.size + a2.size
    }

    // ------------------------------------------------------------------------------------------------ the old apps afterwards

    enum class Tidy { GO, NOT_YET, KEEP }

    fun tidy(a: Found, bin: OldBin?): Tidy = when {
        a.app.keep != null -> Tidy.KEEP
        a.app.way == OldWay.CALENDAR && state.move(a.app.pkg)?.cal == null -> Tidy.KEEP
        a.app.pkg == OldApps.FILE_MANAGER && bin != null -> Tidy.NOT_YET
        a.app.way == OldWay.NOTHING || state.of(a.app.pkg) == Status.DONE -> Tidy.GO
        else -> Tidy.NOT_YET
    }

    fun setRemind(ctx: Context, on: Boolean) { set(ctx) { it.copy(remind = on, remindNext = 0) }; schedule(ctx) }

    /** One look a day, only while the reminder is on (picked 8B). */
    fun schedule(ctx: Context) {
        load(ctx)
        val wm = WorkManager.getInstance(ctx)
        if (!state.remind) { wm.cancelUniqueWork(WORK); return }
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<SwitchWorker>(1, TimeUnit.DAYS).setInitialDelay(1, TimeUnit.DAYS).build())
    }

    fun later(ctx: Context) {
        set(ctx) { it.copy(remindNext = System.currentTimeMillis() + SwitchState.DAYS * DAY) }
        NotificationManagerCompat.from(ctx).cancel(NOTIF)
    }

    /** Runs once a day in the background. */
    fun check(ctx: Context) {
        load(ctx)
        val now = System.currentTimeMillis()
        val s = state
        if (!s.remind || now < s.remindNext || !ShotIndex.usageAllowed(ctx)) return
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return
        val used = runCatching { usm.queryAndAggregateUsageStats(now - 60 * DAY, now) }.getOrNull() ?: return
        val bin = runCatching { bin(ctx) }.getOrNull()
        val old = apps(ctx).filter { !it.system && tidy(it, bin) == Tidy.GO }
            .filter { SwitchState.unused(s.since[it.app.pkg] ?: s.started, used[it.app.pkg]?.lastTimeUsed ?: 0L, now) }.map { it.app.name }
        if (old.isEmpty()) return
        val names = if (old.size == 1) old[0] else old.dropLast(1).take(3).joinToString(", ") + (if (old.size > 4) " …" else " und ${old.last()}")
        val text = "$names hast du seit ${SwitchState.DAYS} Tagen nicht geöffnet. Was sich übernehmen ließ, ist in Multi-App."
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CH, "Alte Apps aufräumen", NotificationManager.IMPORTANCE_LOW))
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(ctx, 78, AreaWin.startPage(ctx, TIDY_ACTION).also { it.identifier = "switch" }, flags)
        val wait = PendingIntent.getBroadcast(ctx, 79, Intent(ctx, SwitchReceiver::class.java), flags)
        val b = NotificationCompat.Builder(ctx, CH).look(NotifLook.Kind.BACKUP).setContentTitle("Alte Apps noch gebraucht?").setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setAutoCancel(true).setContentIntent(open)
            .addAction(0, "Ansehen", open).addAction(0, "In 14 Tagen", wait)
        runCatching { NotificationManagerCompat.from(ctx).notify(NOTIF, b.build()) }
        set(ctx) { it.copy(remindNext = now + SwitchState.DAYS * DAY) }
    }
}

class SwitchWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        runCatching { Store.load(applicationContext); Switching.check(applicationContext) }
        return Result.success()
    }
}

/** „In 14 Tagen“ on the reminder. */
class SwitchReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) { Switching.later(ctx) }
}
