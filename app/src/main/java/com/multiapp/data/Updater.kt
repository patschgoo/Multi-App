package com.multiapp.data

import com.multiapp.data.NotifLook.look
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/** A GitHub release of this app. */
data class Release(val code: Int, val name: String, val notes: String, val url: String, val size: Long,
    /** when it was published (ms), 0 = unknown */
    val at: Long = 0)

/**
 * Updates from GitHub releases of patschgoo/Multi-App. Every merge to main publishes
 * "v1.0.<n>" with a signed APK; versionCode is <n>. Installs go through PackageInstaller,
 * so on Android 12+ updates after the first one need no tap.
 */
object Updater {
    private const val API = "https://api.github.com/repos/patschgoo/Multi-App/releases/latest"
    private const val PREFS = "update"
    private const val WORK = "app-update-check"
    private const val CHANNEL = "updates"

    /** Newest release found that is newer than the installed version, or null. */
    var available by mutableStateOf<Release?>(null)
    /** Download progress 0..1 while an update is loading, else null. */
    var progress by mutableStateOf<Float?>(null)
    var checking by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var lastCheck by mutableStateOf(0L)
    /** An automatic update that waits because something runs: "1.0.274 · Kopieren läuft noch". */
    var waiting by mutableStateOf<String?>(null)
    /** Android refused the last update because the app's developer isn't registered (long run 1C): shows the guide. */
    var blocked by mutableStateOf(false)
    /** Set once after the app was updated: the release that is now installed. */
    var justUpdated by mutableStateOf<Release?>(null)

    fun currentCode(ctx: Context): Int =
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode.toInt()

    fun currentName(ctx: Context): String =
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "1.0"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Online, so off until the person turns it on (Einrichtung or Einstellungen). */
    fun autoEnabled(ctx: Context) = prefs(ctx).getBoolean("auto", false)
    /** check interval in hours: 12, 24 or 168 */
    fun hours(ctx: Context) = prefs(ctx).getInt("hours", 12)
    fun wifiOnly(ctx: Context) = prefs(ctx).getBoolean("wifi", true)
    /** „Ruhig“ (long run 2A): an automatic update only once [CALM_DAYS] days passed without a newer version */
    fun calmOnly(ctx: Context) = prefs(ctx).getBoolean("calm", false)
    /** „Vor jedem Update sichern“ (long run 2C) */
    fun backupFirst(ctx: Context) = prefs(ctx).getBoolean("backup", true)

    const val CALM_DAYS = 2

    /** Whether [rel] may come by itself now: always, or with „Ruhig“ once it is [CALM_DAYS] days old (nothing newer came since). */
    fun ripe(rel: Release, calm: Boolean, now: Long): Boolean = !calm || rel.at <= 0 || now - rel.at >= CALM_DAYS * 86_400_000L

    /** The update offered on the start page; with „Ruhig“ only once it is ripe (Einstellungen always shows it). */
    val offered: Release? get() = available?.takeIf { ripe(it, calm, System.currentTimeMillis()) }

    /** Compose mirror of [autoEnabled], [hours], [wifiOnly], [calmOnly], [backupFirst] */
    var auto by mutableStateOf(false)
    var every by mutableStateOf(12)
    var wifi by mutableStateOf(true)
    var calm by mutableStateOf(false)
    var backup by mutableStateOf(true)

    fun setCalm(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("calm", on).apply(); calm = on }
    fun setBackup(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("backup", on).apply(); backup = on }

    /** The steps of the guide „Damit Updates weiter gehen“ the person ticked. */
    fun guideSteps(ctx: Context): Set<Int> = prefs(ctx).getStringSet("guide", null).orEmpty().mapNotNull { it.toIntOrNull() }.toSet()
    fun setGuideSteps(ctx: Context, s: Set<Int>) { prefs(ctx).edit().putStringSet("guide", s.map { "$it" }.toSet()).apply() }

    fun setAuto(ctx: Context, on: Boolean, hours: Int = this.every, wifi: Boolean = this.wifi) {
        prefs(ctx).edit().putBoolean("auto", on).putInt("hours", hours).putBoolean("wifi", wifi).apply()
        auto = on; every = hours; this.wifi = wifi
        schedule(ctx)
    }

    fun everyLabel(h: Int) = when (h) { 24 -> "Täglich"; 168 -> "Wöchentlich"; else -> "Zweimal täglich" }

    /** Call when the app starts: notices a finished update and schedules background checks. */
    fun onAppStart(ctx: Context) {
        val p = prefs(ctx)
        lastCheck = p.getLong("lastCheck", 0)
        auto = autoEnabled(ctx); every = hours(ctx); wifi = wifiOnly(ctx); calm = calmOnly(ctx); backup = backupFirst(ctx)
        blocked = p.getInt("blockedCode", 0) > currentCode(ctx)
        val now = currentCode(ctx)
        val before = p.getInt("seenCode", 0)
        if (before in 1 until now) {
            justUpdated = Release(now, currentName(ctx), p.getString("notes_$now", "") ?: "", "", 0)
        }
        p.edit().putInt("seenCode", now).apply()
        waiting = p.getString("waiting", null)?.takeIf { p.getInt("waitingCode", 0) > now }
        schedule(ctx)
    }

    fun schedule(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        if (!autoEnabled(ctx)) { wm.cancelUniqueWork(WORK); return }
        wm.enqueueUniquePeriodicWork(
            WORK, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<UpdateWorker>(hours(ctx).toLong(), TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(if (wifiOnly(ctx)) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
                .setInitialDelay(10, TimeUnit.MINUTES)
                .build(),
        )
    }

    /**
     * What an automatic install would interrupt right now, or null when nothing runs. Installing ends the app,
     * so it waits for copying, packing, a backup, music, reading aloud, a ringing alarm, a timer or the open app.
     */
    fun working(ctx: Context): String? {
        if (CopyJob.running) return "Kopieren läuft noch"
        if (ArchiveJob.running) return "Packen läuft noch"
        if (CloudBackup.running.isNotEmpty()) return "Sicherung läuft noch"
        if (RingService.current != null) return "Ein Wecker klingelt"
        if (Music.playing) return "Musik läuft"
        if (Speaker.playing) return "Vorlesen läuft"
        if (Recordings.active || VoiceMemo.recording) return "Eine Aufnahme läuft"
        if (SleepSound.playing != null) return "Einschlafgeräusche laufen"
        if (VideoBg.audioOnly) return "Der Ton eines Videos läuft"
        if (SafeImport.busy != null) return "Dateien kommen gerade in den Tresor"
        if (com.multiapp.data.net.ShareService.ftpOn || com.multiapp.data.net.ShareService.webOn) return "PC-Zugriff ist an"
        Clock.load(ctx)
        if (Clock.timers.any { it.running }) return "Ein Timer läuft"
        return null
    }

    /** Like [working], and also while the app is open. */
    fun busy(ctx: Context): String? {
        working(ctx)?.let { return it }
        val inFront = runCatching {
            android.app.ActivityManager.RunningAppProcessInfo().also { android.app.ActivityManager.getMyMemoryState(it) }.importance <=
                android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        }.getOrDefault(false)
        if (inFront) return "Die App ist geöffnet"
        return null
    }

    /** Waits with an automatic update and tries again in an hour. */
    fun postpone(ctx: Context, rel: Release, why: String) {
        val text = "${rel.name} · $why"
        prefs(ctx).edit().putString("waiting", text).putInt("waitingCode", rel.code).apply()
        android.os.Handler(android.os.Looper.getMainLooper()).post { waiting = text }
        WorkManager.getInstance(ctx).enqueueUniqueWork(WORK + "-retry", androidx.work.ExistingWorkPolicy.REPLACE,
            androidx.work.OneTimeWorkRequestBuilder<UpdateWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(if (wifiOnly(ctx)) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
                .setInitialDelay(1, TimeUnit.HOURS)
                .build())
    }

    private fun clearWaiting(ctx: Context) {
        prefs(ctx).edit().remove("waiting").remove("waitingCode").apply()
        android.os.Handler(android.os.Looper.getMainLooper()).post { waiting = null }
    }

    /** Asks GitHub for the latest release. Updates [available]; returns it if newer. */
    suspend fun check(ctx: Context): Release? = withContext(Dispatchers.IO) {
        withContext(Dispatchers.Main) { checking = true; error = null }
        val r = runCatching {
            val c = URL(API).openConnection() as HttpURLConnection
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.connectTimeout = 15000; c.readTimeout = 15000
            try {
                if (c.responseCode == 404) return@runCatching null
                if (c.responseCode != 200) throw IllegalStateException("GitHub antwortet mit ${c.responseCode}")
                val o = JSONObject(c.inputStream.bufferedReader().readText())
                val tag = o.getString("tag_name")
                val code = tag.substringAfterLast('.').toIntOrNull() ?: return@runCatching null
                val assets = o.getJSONArray("assets")
                val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                    .firstOrNull { it.getString("name").endsWith(".apk") } ?: return@runCatching null
                Release(code, tag.removePrefix("v"), o.optString("body").trim(),
                    apk.getString("browser_download_url"), apk.optLong("size"),
                    runCatching { java.time.Instant.parse(o.getString("published_at")).toEpochMilli() }.getOrDefault(0L))
            } finally { c.disconnect() }
        }
        val rel = r.getOrNull()?.takeIf { it.code > currentCode(ctx) }
        val now = System.currentTimeMillis()
        rel?.let { prefs(ctx).edit().putString("notes_${it.code}", it.notes).apply() }
        prefs(ctx).edit().putLong("lastCheck", now).apply()
        withContext(Dispatchers.Main) {
            checking = false
            lastCheck = now
            available = rel
            error = r.exceptionOrNull()?.let { "Keine Verbindung zu GitHub" }
        }
        rel
    }

    /** True if Android lets this app install packages; otherwise opens the setting for it. */
    fun ensureInstallAllowed(ctx: Context): Boolean {
        if (ctx.packageManager.canRequestPackageInstalls()) return true
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        return false
    }

    /** Downloads [rel] and hands it to PackageInstaller. The app closes when Android installs it. */
    suspend fun downloadAndInstall(ctx: Context, rel: Release, background: Boolean = false) = withContext(Dispatchers.IO) {
        val file = File(ctx.cacheDir, "update.apk")
        try {
            withContext(Dispatchers.Main) { progress = 0f; error = null }
            val c = URL(rel.url).openConnection() as HttpURLConnection
            c.connectTimeout = 15000; c.readTimeout = 30000
            try {
                val total = c.contentLengthLong.takeIf { it > 0 } ?: rel.size
                c.inputStream.use { inp ->
                    file.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        var lastShown = 0f
                        while (true) {
                            val n = inp.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0) {
                                val p = done.toFloat() / total
                                if (p - lastShown >= 0.01f) { lastShown = p; withContext(Dispatchers.Main) { progress = p } }
                            }
                        }
                    }
                }
            } finally { c.disconnect() }
            withContext(Dispatchers.Main) { progress = 1f }
            // something started while loading (only for the automatic update; the button is pressed in the open app)
            if (background) busy(ctx)?.let { why -> withContext(Dispatchers.Main) { progress = null }; postpone(ctx, rel, why); return@withContext }
            // „Vor jedem Update sichern“: without a complete backup the update doesn't start
            if (backupFirst(ctx)) runCatching { UpdateBackup.make(ctx) }.onFailure { e ->
                withContext(Dispatchers.Main) { progress = null; error = "Update nicht gestartet, die Sicherung davor ging nicht: ${ErrorText.of(e)}" }
                if (background) postpone(ctx, rel, "Die Sicherung davor ging nicht")
                return@withContext
            }
            clearWaiting(ctx)
            prefs(ctx).edit().putInt("installing", rel.code).apply()
            install(ctx, file)
        } catch (e: Exception) {
            withContext(Dispatchers.Main) { progress = null; error = "Update fehlgeschlagen: ${ErrorText.of(e)}" }
        }
    }

    fun install(ctx: Context, apk: File) {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(ctx.packageName)
        if (Build.VERSION.SDK_INT >= 31)
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("update.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val status = PendingIntent.getBroadcast(ctx, id,
                    Intent(ctx, UpdateReceiver::class.java).setAction("${ctx.packageName}.UPDATE_STATUS"), flags)
                session.commit(status.intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    /** Android's reason in a failed install result: true when it is the rule about registered developers. */
    internal fun developerBlocked(intent: Intent): Boolean {
        // the constant exists since Android 16 QPR2 only, so it is looked up by name
        val key = runCatching { PackageInstaller::class.java.getField("EXTRA_DEVELOPER_VERIFICATION_FAILURE_REASON").get(null) as String }.getOrNull()
        if (key != null && intent.hasExtra(key)) return true
        return intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty().contains("VERIFICATION", ignoreCase = true) &&
            intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty().contains("DEVELOPER", ignoreCase = true)
    }

    internal fun noteBlocked(ctx: Context) {
        prefs(ctx).edit().putInt("blockedCode", prefs(ctx).getInt("installing", 0)).apply()
        blocked = true
    }

    internal fun notify(ctx: Context, title: String, text: String, intent: Intent?) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "App-Updates", NotificationManager.IMPORTANCE_DEFAULT))
        val b = NotificationCompat.Builder(ctx, CHANNEL)
            .look(com.multiapp.data.NotifLook.Kind.DOWNLOAD)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
        intent?.let {
            b.setContentIntent(PendingIntent.getActivity(ctx, 7, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        }
        runCatching { NotificationManagerCompat.from(ctx).notify(4711, b.build()) }
    }
}

/** Gets the result of an install session. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // First update after switching, or Android < 12: show Android's confirm box.
                @Suppress("DEPRECATION")
                val confirm = (if (Build.VERSION.SDK_INT >= 33)
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else intent.getParcelableExtra(Intent.EXTRA_INTENT)) ?: return
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                // In the background Android blocks starting the box silently (no error), so only try it while
                // Multi-App is on screen; otherwise offer it as a notification.
                val inFront = runCatching {
                    android.app.ActivityManager.RunningAppProcessInfo().also { android.app.ActivityManager.getMyMemoryState(it) }.importance <=
                        android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
                }.getOrDefault(false)
                val shown = inFront && runCatching { ctx.startActivity(confirm) }.isSuccess
                if (!shown) {
                    Updater.notify(ctx, if (intent.action == "install-bundle") "Installation bereit" else "Update bereit",
                        if (intent.action == "install-bundle") "Tippen, um die App zu installieren" else "Tippen, um Multi-App zu aktualisieren", confirm)
                    if (intent.action != "install-bundle") Updater.error = "Update wartet auf Bestätigung"
                }
            }
            PackageInstaller.STATUS_SUCCESS -> if (intent.action == "install-bundle")
                com.multiapp.ui.toast(ctx, "App installiert")
            else -> if (intent.action == "install-bundle") {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "abgebrochen"
                com.multiapp.ui.toast(ctx, "Installation: $msg")
            } else {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Installation abgebrochen"
                Updater.progress = null
                if (Updater.developerBlocked(intent)) {
                    Updater.noteBlocked(ctx)
                    Updater.error = "Android hat das Update nicht erlaubt"
                    Updater.notify(ctx, "Android hat das Update nicht erlaubt", "Tippen für die Schritte, damit Updates weiter gehen",
                        OwnIntents.sign(ctx, Intent(ctx, com.multiapp.MainActivity::class.java).putExtra("open", "EINSTELLUNGEN").putExtra("action", "set:about")))
                } else Updater.error = "Update fehlgeschlagen: $msg"
            }
        }
    }
}

/** Background check (twice a day on Wi-Fi) that downloads and installs a newer release. */
class UpdateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (!Updater.autoEnabled(ctx)) return Result.success()
        val rel = Updater.check(ctx) ?: return Result.success()
        // „Ruhig“: a newer version may still follow; the next check asks again
        if (!Updater.ripe(rel, Updater.calmOnly(ctx), System.currentTimeMillis())) return Result.success()
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            Updater.notify(ctx, "Update ${rel.name} verfügbar", "Tippen, um es in Multi-App zu installieren",
                Intent(ctx, com.multiapp.MainActivity::class.java))
            return Result.success()
        }
        // never in the middle of copying, music, an alarm … (picked 10A): again in an hour
        Updater.busy(ctx)?.let { why -> Updater.postpone(ctx, rel, why); return Result.success() }
        Updater.downloadAndInstall(ctx, rel, background = true)
        return Result.success()
    }
}
