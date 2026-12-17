package com.multiapp.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.multiapp.data.net.Remote
import com.multiapp.data.net.Secret
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * A backup the person set up: app data and/or folders, copied to
 *  - [Target.FILE]   one ZIP file picked with the system file picker (Google Drive, Dropbox, OneDrive … through their apps), overwritten each run,
 *  - [Target.FOLDER] a folder picked with the system picker (SD card, USB stick, Nextcloud app …); folders are mirrored,
 *  - [Target.SERVER] a folder on a saved server (SFTP, SMB, FTP, WebDAV/Nextcloud); folders are mirrored.
 * Mirroring copies new and changed files only and never deletes anything at the target.
 * Nothing runs by itself unless the person picks "täglich" or "wöchentlich".
 */
data class BackupJob(
    val id: Long = System.currentTimeMillis(),
    val name: String,
    val appData: Boolean = true,
    val folders: List<String> = emptyList(),
    val target: Target = Target.FILE,
    /** content uri for FILE and FOLDER */
    val uri: String = "",
    /** display text of the target, e.g. "Drive · Multi-App.zip" */
    val where: String = "",
    val serverId: Long = 0,
    val path: String = "",
    /** 0 = nur von Hand, 1 = täglich, 2 = wöchentlich */
    val schedule: Int = 0,
    val wifiOnly: Boolean = true,
    /** sealed password for the app data (Keystore), empty = none */
    val pw: String = "",
    val lastRun: Long = 0,
    val lastOk: Boolean = true,
    val lastResult: String = "",
) {
    enum class Target { FILE, FOLDER, SERVER }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("app", appData)
        .put("folders", JSONArray(folders)).put("target", target.name).put("uri", uri).put("where", where)
        .put("server", serverId).put("path", path).put("schedule", schedule).put("wifi", wifiOnly).put("pw", pw)
        .put("lastRun", lastRun).put("lastOk", lastOk).put("lastResult", lastResult)

    companion object {
        fun from(o: JSONObject) = BackupJob(
            id = o.getLong("id"), name = o.optString("name"), appData = o.optBoolean("app", true),
            folders = o.optJSONArray("folders")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
            target = runCatching { Target.valueOf(o.optString("target")) }.getOrDefault(Target.FILE),
            uri = o.optString("uri"), where = o.optString("where"), serverId = o.optLong("server"), path = o.optString("path"),
            schedule = o.optInt("schedule"), wifiOnly = o.optBoolean("wifi", true), pw = o.optString("pw"),
            lastRun = o.optLong("lastRun"), lastOk = o.optBoolean("lastOk", true), lastResult = o.optString("lastResult"),
        )
    }
}

object CloudBackup {
    private const val WORK = "cloud-backup"
    /** jobs currently running (ids), for the UI */
    val running = androidx.compose.runtime.mutableStateListOf<Long>()

    fun scheduleLabel(s: Int) = when (s) { 1 -> "Täglich"; 2 -> "Wöchentlich"; else -> "Nur von Hand" }

    /** Runs a job now. Blocking: call on a background thread. Returns a short result text. */
    fun run(ctx: Context, job: BackupJob): String {
        val pw = job.pw.takeIf { it.isNotEmpty() }?.let { Secret.open(it) }?.takeIf { it.isNotEmpty() }
        return when (job.target) {
            BackupJob.Target.FILE -> toFile(ctx, job, pw)
            BackupJob.Target.FOLDER -> toTree(ctx, job, pw)
            BackupJob.Target.SERVER -> toServer(ctx, job, pw)
        }
    }

    /** Runs [job] and stores the outcome on it. */
    suspend fun runAndRecord(ctx: Context, job: BackupJob): Result<String> {
        withContext(Dispatchers.Main) { running.add(job.id) }
        val r = withContext(Dispatchers.IO) { runCatching { run(ctx, job) } }
        val text = r.fold({ it }, { it.message ?: it.javaClass.simpleName })
        withContext(Dispatchers.Main) {
            running.remove(job.id)
            val i = Store.backupJobs.indexOfFirst { it.id == job.id }
            if (i >= 0) { Store.backupJobs[i] = Store.backupJobs[i].copy(lastRun = System.currentTimeMillis(), lastOk = r.isSuccess, lastResult = text); Store.save() }
        }
        return r
    }

    // ---- targets ----

    private fun toFile(ctx: Context, job: BackupJob, pw: String?): String {
        val out = Backup.openTruncating(ctx, Uri.parse(job.uri))
            ?: throw IllegalStateException("Ziel-Datei nicht erreichbar. Bitte neu auswählen.")
        var files = 0
        out.use { o ->
            if (job.folders.isEmpty()) { o.write(Backup.bytes(ctx, pw)); return "App-Daten gesichert (${Backup.summary(pw)})" }
            ZipOutputStream(o).use { z ->
                if (job.appData) { z.putNextEntry(ZipEntry(Backup.NESTED)); z.write(Backup.bytes(ctx, pw)); z.closeEntry() }
                job.folders.forEach { f -> files += zipFolder(z, File(f)) }
            }
        }
        return listOfNotNull(if (job.appData) "App-Daten" else null, "$files Dateien").joinToString(" + ") + " gesichert"
    }

    private fun zipFolder(z: ZipOutputStream, root: File): Int {
        var n = 0
        val base = root.parentFile ?: root
        root.walkTopDown().filter { it.isFile && it.canRead() }.forEach { f ->
            z.putNextEntry(ZipEntry("Dateien/" + f.relativeTo(base).path).apply { time = f.lastModified() })
            f.inputStream().use { it.copyTo(z) }
            z.closeEntry(); n++
        }
        return n
    }

    private fun toTree(ctx: Context, job: BackupJob, pw: String?): String {
        val root = DocumentFile.fromTreeUri(ctx, Uri.parse(job.uri))?.takeIf { it.canWrite() }
            ?: throw IllegalStateException("Ziel-Ordner nicht erreichbar. Bitte neu auswählen.")
        fun write(dir: DocumentFile, name: String, mime: String, block: (OutputStream) -> Unit) {
            val f = dir.findFile(name) ?: dir.createFile(mime, name) ?: throw IllegalStateException("$name konnte nicht angelegt werden")
            (Backup.openTruncating(ctx, f.uri) ?: throw IllegalStateException("$name nicht schreibbar")).use(block)
        }
        if (job.appData) write(root, Backup.NESTED, "application/zip") { it.write(Backup.bytes(ctx, pw)) }
        var copied = 0; var same = 0
        job.folders.forEach { path ->
            val src = File(path)
            fun mirror(s: File, d: DocumentFile) {
                val existing = d.listFiles().associateBy { it.name }
                s.listFiles()?.forEach { c ->
                    if (c.isDirectory) {
                        val sub = existing[c.name]?.takeIf { it.isDirectory } ?: d.createDirectory(c.name) ?: return@forEach
                        mirror(c, sub)
                    } else if (c.canRead()) {
                        val e = existing[c.name]
                        if (e != null && e.length() == c.length() && e.lastModified() >= c.lastModified()) { same++; return@forEach }
                        write(d, c.name, "application/octet-stream") { o -> c.inputStream().use { it.copyTo(o) } }
                        copied++
                    }
                }
            }
            val top = root.findFile(src.name)?.takeIf { it.isDirectory } ?: root.createDirectory(src.name)
                ?: throw IllegalStateException("Ordner ${src.name} konnte nicht angelegt werden")
            mirror(src, top)
        }
        return result(job, copied, same)
    }

    private fun toServer(ctx: Context, job: BackupJob, pw: String?): String {
        val conf = Store.servers.firstOrNull { it.id == job.serverId } ?: throw IllegalStateException("Server wurde gelöscht")
        // The server key is checked before the password is sent; a server never opened before is learned and kept
        val (remote, learned) = Remote.open(conf, Secret.open(conf.pass), acceptNew = true)
        if (learned.hostKey != conf.hostKey) android.os.Handler(android.os.Looper.getMainLooper()).post {
            val i = Store.servers.indexOfFirst { it.id == conf.id }
            if (i >= 0 && Store.servers[i].hostKey == null) { Store.servers[i] = Store.servers[i].copy(hostKey = learned.hostKey); Store.save() }
        }
        var copied = 0; var same = 0
        remote.use { r ->
            val base = job.path.ifEmpty { r.home }
            runCatching { r.mkdir(base) }
            if (job.appData) Backup.bytes(ctx, pw).inputStream().use { r.upload(it, Remote.join(base, Backup.NESTED)) {} }
            job.folders.forEach { path ->
                val src = File(path)
                fun mirror(s: File, d: String) {
                    runCatching { r.mkdir(d) }
                    val existing = runCatching { r.list(d) }.getOrDefault(emptyList()).associateBy { it.name }
                    s.listFiles()?.forEach { c ->
                        val target = Remote.join(d, c.name)
                        if (c.isDirectory) mirror(c, target)
                        else if (c.canRead()) {
                            val e = existing[c.name]
                            if (e != null && !e.dir && e.size == c.length() && (e.time == 0L || e.time >= c.lastModified() - 2000)) { same++; return@forEach }
                            c.inputStream().use { r.upload(it, target) {} }
                            copied++
                        }
                    }
                }
                mirror(src, Remote.join(base, src.name))
            }
        }
        return result(job, copied, same)
    }

    private fun result(job: BackupJob, copied: Int, same: Int) = buildString {
        if (job.appData) append("App-Daten")
        if (job.folders.isNotEmpty()) {
            if (isNotEmpty()) append(" + ")
            append("$copied Dateien kopiert")
            if (same > 0) append(", $same unverändert")
        } else append(" gesichert")
    }

    // ---- automatic runs (only for jobs set to daily or weekly) ----

    fun schedule(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        if (Store.backupJobs.none { it.schedule > 0 }) { wm.cancelUniqueWork(WORK); return }
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<BackupWorker>(6, TimeUnit.HOURS).setInitialDelay(15, TimeUnit.MINUTES).build())
    }

    fun due(job: BackupJob, now: Long = System.currentTimeMillis()) = when (job.schedule) {
        1 -> now - job.lastRun > 23 * 3600_000L
        2 -> now - job.lastRun > 6 * 24 * 3600_000L + 23 * 3600_000L
        else -> false
    }

    fun onWifi(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }
}

class BackupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    private fun info(): androidx.work.ForegroundInfo {
        val nm = applicationContext.getSystemService(android.app.NotificationManager::class.java)
        nm.createNotificationChannel(android.app.NotificationChannel("backup", "Sicherung", android.app.NotificationManager.IMPORTANCE_LOW))
        val n = androidx.core.app.NotificationCompat.Builder(applicationContext, "backup")
            .setSmallIcon(com.multiapp.R.drawable.ic_stat_reminder).setContentTitle("Sicherung läuft").setOngoing(true).build()
        return androidx.work.ForegroundInfo(0x5AFE, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    override suspend fun doWork(): Result {
        withContext(Dispatchers.Main) { Store.load(applicationContext) }
        val wifi = CloudBackup.onWifi(applicationContext)
        val due = Store.backupJobs.toList().filter { CloudBackup.due(it) && (!it.wifiOnly || wifi) }
        if (due.isEmpty()) return Result.success()
        // Big folders can take longer than WorkManager's 10 minutes: run with a small notification.
        runCatching { setForeground(info()) }
        due.forEach { job -> CloudBackup.runAndRecord(applicationContext, job) }
        return Result.success()
    }
}
