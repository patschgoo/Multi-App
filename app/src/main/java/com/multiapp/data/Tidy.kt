package com.multiapp.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.multiapp.data.NotifLook.look
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Aufräum-Regeln (Zusammenspiel 17A): Dateien tidies up by itself, only while the phone is charging. Everything goes into
 * the Papierkorb (30 days, with „Wiederherstellen“), nothing is deleted at once. All rules start switched off.
 * Settings and the running total in filesDir/tidy.json (part of the Sicherung).
 */
object Tidy {
    const val FILE = "tidy.json"
    private const val WORK = "tidy"
    private const val NOW = "tidy-now"
    private const val CH = "tidy"
    private const val DAY = 86_400_000L

    data class Rules(
        /** screenshots older than [shotDays] days → Papierkorb */
        val shots: Boolean = false,
        val shotDays: Int = 30,
        /** installers (APK …) in Download whose app is installed in this or a newer version → Papierkorb */
        val installers: Boolean = false,
        /** files right in Download go into sub-folders by type (Bilder, PDFs, Archive …) */
        val sortDownloads: Boolean = false,
        /** once a week a notification „1,2 GB aufgeräumt“ (only when something was tidied) */
        val weekly: Boolean = false,
    ) {
        val any get() = shots || installers || sortDownloads
        fun toJson(): JSONObject = JSONObject().put("shots", shots).put("shotDays", shotDays).put("installers", installers)
            .put("sortDownloads", sortDownloads).put("weekly", weekly)
        companion object {
            fun fromJson(o: JSONObject?) = if (o == null) Rules() else Rules(o.optBoolean("shots"), o.optInt("shotDays", 30).coerceIn(1, 3650),
                o.optBoolean("installers"), o.optBoolean("sortDownloads"), o.optBoolean("weekly"))
        }
    }

    /** What the last runs did: files moved to the Papierkorb, bytes freed, files sorted (since the last weekly summary). */
    data class Stats(val trashed: Int = 0, val bytes: Long = 0, val sorted: Int = 0, val lastRun: Long = 0, val lastSummary: Long = 0,
                     val totalBytes: Long = 0) {
        fun toJson(): JSONObject = JSONObject().put("trashed", trashed).put("bytes", bytes).put("sorted", sorted).put("lastRun", lastRun)
            .put("lastSummary", lastSummary).put("totalBytes", totalBytes)
        companion object {
            fun fromJson(o: JSONObject?) = if (o == null) Stats() else Stats(o.optInt("trashed"), o.optLong("bytes"), o.optInt("sorted"),
                o.optLong("lastRun"), o.optLong("lastSummary"), o.optLong("totalBytes"))
        }
    }

    var rules by mutableStateOf(Rules())
        private set
    var stats by mutableStateOf(Stats())
        private set
    private var file: File? = null

    @Synchronized
    fun load(ctx: Context) {
        if (file != null) return
        val f = File(ctx.filesDir, FILE)
        file = f
        val o = SideFiles.readObject(f, "Aufräum-Regeln", ctx) ?: return
        rules = Rules.fromJson(o.optJSONObject("rules"))
        stats = Stats.fromJson(o.optJSONObject("stats"))
    }

    fun reload(ctx: Context) { synchronized(this) { file = null }; load(ctx); schedule(ctx) }

    @Synchronized
    private fun save() {
        val f = file ?: return
        SideFiles.write(f, JSONObject().put("rules", rules.toJson()).put("stats", stats.toJson()).toString())
    }

    fun set(ctx: Context, r: Rules) {
        load(ctx)
        rules = r
        Thread { save() }.start()
        schedule(ctx)
    }

    /** Once a day while charging (and the battery isn't low), only when a rule is on. */
    fun schedule(ctx: Context) {
        load(ctx)
        val wm = WorkManager.getInstance(ctx)
        if (!rules.any) { wm.cancelUniqueWork(WORK); return }
        val c = Constraints.Builder().setRequiresCharging(true).setRequiresBatteryNotLow(true).build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<TidyWorker>(1, TimeUnit.DAYS).setInitialDelay(1, TimeUnit.HOURS).setConstraints(c).build())
    }

    /** „Jetzt aufräumen“: right away, but still only while charging. */
    fun runSoon(ctx: Context) {
        val c = Constraints.Builder().setRequiresCharging(true).build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<TidyWorker>().setConstraints(c).build())
    }

    /** One file of what a rule would move, with the reason. */
    data class Hit(val file: File, val rule: String)

    private fun shotsToTrash(ctx: Context, r: Rules, now: Long): List<Hit> =
        if (!r.shots) emptyList() else CatQuery.files(ctx, Cat.SCREENSHOTS)
            .filter { it.lastModified() < now - r.shotDays * DAY }.map { Hit(it, "Screenshot") }

    private fun installersToTrash(ctx: Context, r: Rules, now: Long): List<Hit> {
        if (!r.installers) return emptyList()
        val dl = ArchiveOps.downloads.absolutePath + "/"
        // only in Download, a day old at least, and only when that app is already installed (same or newer version)
        return CatQuery.files(ctx, Cat.INSTALL).filter { it.absolutePath.startsWith(dl) && it.lastModified() < now - DAY }
            .filter { f -> Installers.info(ctx, f)?.status.let { it == ApkInfo.Status.SAME || it == ApkInfo.Status.OLDER } }
            .map { Hit(it, "Installer") }
    }

    /** Download sub-folder for a file, or null to leave it where it is. */
    internal fun sortFolder(name: String): String? {
        val e = name.substringAfterLast('.', "").lowercase()
        if (e.isEmpty()) return null
        return when {
            e in listOf("crdownload", "part", "tmp", "download", "partial") -> null
            e == "pdf" -> "PDFs"
            e in listOf("jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "avif", "bmp", "svg") -> "Bilder"
            e in listOf("mp4", "mkv", "webm", "3gp", "mov", "avi", "m4v") -> "Videos"
            e in listOf("mp3", "m4a", "aac", "ogg", "opus", "wav", "flac") -> "Musik"
            e in Cat.ARCHIVE_EXT || e == "rar" -> "Archive"
            e in Cat.INSTALL_EXT -> "Apps"
            e in Cat.BOOK_EXT -> "E-Books"
            e in Cat.DOC_EXT -> "Dokumente"
            else -> null
        }
    }

    /** Files right in Download (not hidden, an hour old at least so no download is still running) → their sub-folder. */
    private fun toSort(r: Rules, now: Long): List<Pair<File, File>> {
        if (!r.sortDownloads) return emptyList()
        val dl = ArchiveOps.downloads
        return dl.listFiles()?.filter { it.isFile && !it.name.startsWith(".") && it.lastModified() < now - 3_600_000L }
            ?.mapNotNull { f -> sortFolder(f.name)?.let { f to File(dl, it) } }.orEmpty()
    }

    /** What the rules would do now (for the count on the page). Reads files: not on the main thread. */
    fun preview(ctx: Context, r: Rules = rules): Triple<Int, Long, Int> {
        if (!FileOps.hasAccess()) return Triple(0, 0L, 0)
        val now = System.currentTimeMillis()
        val t = shotsToTrash(ctx, r, now) + installersToTrash(ctx, r, now)
        return Triple(t.size, t.sumOf { it.file.length() }, toSort(r, now).size)
    }

    /** Runs the rules that are on. Not on the main thread. */
    fun run(ctx: Context) {
        load(ctx)
        val r = rules
        if (!r.any && !r.weekly) return
        if (!FileOps.hasAccess()) return
        val now = System.currentTimeMillis()
        var trashed = 0; var bytes = 0L; var sorted = 0
        for (h in shotsToTrash(ctx, r, now) + installersToTrash(ctx, r, now)) {
            val size = h.file.length()
            if (runCatching { FileTrash.moveToTrash(ctx, h.file) }.getOrDefault(false)) { trashed++; bytes += size }
        }
        val moved = mutableListOf<Pair<File, File>>()
        for ((f, dir) in toSort(r, now)) {
            if (!dir.isDirectory && !dir.mkdirs()) continue
            val dest = ArchiveOps.uniqueFile(dir, f.name)
            if (f.renameTo(dest)) { sorted++; moved += f to dest }
        }
        if (moved.isNotEmpty()) {
            runCatching { android.media.MediaScannerConnection.scanFile(ctx, moved.flatMap { listOf(it.first.absolutePath, it.second.absolutePath) }.toTypedArray(), null, null) }
            android.os.Handler(android.os.Looper.getMainLooper()).post { moved.forEach { (a, b) -> runCatching { Links.moved(ctx, a, b) } } }
        }
        synchronized(this) {
            val s = stats
            stats = s.copy(trashed = s.trashed + trashed, bytes = s.bytes + bytes, sorted = s.sorted + sorted, lastRun = now,
                totalBytes = s.totalBytes + bytes, lastSummary = if (s.lastSummary == 0L) now else s.lastSummary)
            save()
        }
        if (r.weekly) weekly(ctx, now)
    }

    /** The weekly summary: once seven days have passed, and only when something was tidied meanwhile. */
    private fun weekly(ctx: Context, now: Long) {
        val s = stats
        if (now - s.lastSummary < 7 * DAY) return
        if (s.trashed > 0 || s.sorted > 0) {
            val title = if (s.bytes > 0) "${android.text.format.Formatter.formatShortFileSize(ctx, s.bytes)} aufgeräumt" else "Downloads sortiert"
            val parts = listOfNotNull(
                s.trashed.takeIf { it > 0 }?.let { "${com.multiapp.ui.anz(it, "Datei")} im Papierkorb" },
                s.sorted.takeIf { it > 0 }?.let { "${com.multiapp.ui.anz(it, "Datei")} in Ordner sortiert" },
            )
            notify(ctx, title, parts.joinToString(" · "))
        }
        synchronized(this) { stats = stats.copy(trashed = 0, bytes = 0, sorted = 0, lastSummary = now); save() }
    }

    private fun notify(ctx: Context, title: String, text: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CH, "Aufräumen", NotificationManager.IMPORTANCE_LOW))
        val open = Intent(ctx, com.multiapp.MainActivity::class.java).putExtra("open", "DATEIEN").putExtra("action", "trash")
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP).let { OwnIntents.sign(ctx, it) }
        val b = NotificationCompat.Builder(ctx, CH).look(NotifLook.Kind.COPY)
            .setContentTitle(title).setContentText(text).setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(ctx, 77, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        runCatching { NotificationManagerCompat.from(ctx).notify(4717, b.build()) }
    }
}

class TidyWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        runCatching { Tidy.run(applicationContext) }
        return Result.success()
    }
}
