package com.multiapp.data

import com.multiapp.data.NotifLook.look
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.multiapp.data.net.RFile
import com.multiapp.data.net.Remote
import com.multiapp.data.net.Secret
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * A backup the person set up: app data and/or folders, copied to
 *  - [Target.FILE]   one ZIP file picked with the system file picker (Google Drive, Dropbox, OneDrive … through their apps), replaced each run
 *                    (the new backup is built and checked first, so a failed run leaves the last one as it was),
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
    /** automatic runs only while the phone is charging */
    val chargeOnly: Boolean = false,
    /** also runs when a USB stick or SD card is put in (picked 4A), for a target on that stick or any other */
    val onUsb: Boolean = false,
    /** sealed password for the app data (Keystore), empty = none */
    val pw: String = "",
    val lastRun: Long = 0,
    val lastOk: Boolean = true,
    val lastResult: String = "",
) {
    enum class Target { FILE, FOLDER, SERVER }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("app", appData)
        .put("folders", JSONArray(folders)).put("target", target.name).put("uri", uri).put("where", where)
        .put("server", serverId).put("path", path).put("schedule", schedule).put("wifi", wifiOnly).put("charge", chargeOnly).put("usb", onUsb).put("pw", pw)
        .put("lastRun", lastRun).put("lastOk", lastOk).put("lastResult", lastResult)

    companion object {
        fun from(o: JSONObject) = BackupJob(
            id = o.getLong("id"), name = o.optString("name"), appData = o.optBoolean("app", true),
            folders = o.optJSONArray("folders")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
            target = runCatching { Target.valueOf(o.optString("target")) }.getOrDefault(Target.FILE),
            uri = o.optString("uri"), where = o.optString("where"), serverId = o.optLong("server"), path = o.optString("path"),
            schedule = o.optInt("schedule"), wifiOnly = o.optBoolean("wifi", true), chargeOnly = o.optBoolean("charge", false), onUsb = o.optBoolean("usb", false), pw = o.optString("pw"),
            lastRun = o.optLong("lastRun"), lastOk = o.optBoolean("lastOk", true), lastResult = o.optString("lastResult"),
        )
    }
}

object CloudBackup {
    private const val WORK = "cloud-backup"
    /** jobs currently running (ids), for the UI */
    val running = androidx.compose.runtime.mutableStateListOf<Long>()

    fun scheduleLabel(s: Int) = when (s) { 1 -> "Täglich"; 2 -> "Wöchentlich"; else -> "Nur von Hand" }

    /** Result of a job whose stored password can't be opened (e.g. after moving to a new phone). */
    const val PW_LOST = "Passwort der Sicherung neu eingeben"
    private const val CANCELLED = "Abgebrochen, wird beim nächsten Lauf wiederholt"

    /** Runs a job now. Blocking: call on a background thread. Returns a short result text. */
    fun run(ctx: Context, job: BackupJob): String {
        // A protected job is never written without its password: stop instead.
        val pw = if (job.pw.isEmpty()) null else Secret.open(job.pw).also { if (it.isEmpty()) throw IllegalStateException(PW_LOST) }
        return when (job.target) {
            BackupJob.Target.FILE -> toFile(ctx, job, pw)
            BackupJob.Target.FOLDER -> toTree(ctx, job, pw)
            BackupJob.Target.SERVER -> toServer(ctx, job, pw)
        }
    }

    /** Runs [job] and stores the outcome on it. */
    suspend fun runAndRecord(ctx: Context, job: BackupJob): Result<String> {
        withContext(Dispatchers.Main) { running.add(job.id) }
        var r: Result<String>? = null
        try {
            r = withContext(Dispatchers.IO) { runCatching { run(ctx, job) } }
        } finally {
            // Also when the run was stopped (e.g. by Android): then the job counts as not done and is tried again.
            val res = r
            withContext(NonCancellable + Dispatchers.Main) {
                running.remove(job.id)
                val i = Store.backupJobs.indexOfFirst { it.id == job.id }
                if (i >= 0) {
                    Store.backupJobs[i] = if (res == null) Store.backupJobs[i].copy(lastOk = false, lastResult = CANCELLED)
                    else Store.backupJobs[i].copy(lastRun = System.currentTimeMillis(), lastOk = res.isSuccess,
                        lastResult = res.fold({ it }, { ErrorText.of(it) }))
                    Store.save()
                }
                if (res?.isSuccess == true) HomeExtras.backedUp(ctx)
            }
        }
        return r ?: Result.failure(IllegalStateException(CANCELLED))
    }

    // ---- targets ----

    private fun toFile(ctx: Context, job: BackupJob, pw: String?): String {
        // Build and check the whole new backup first; the old file at the target is only replaced after that.
        var files = 0
        val tmp = if (job.folders.isEmpty()) Backup.build(ctx, pw) else {
            val f = File.createTempFile("ordner", ".zip", Backup.workDir(ctx))
            try {
                ZipOutputStream(FileOutputStream(f).buffered()).use { z ->
                    if (job.appData) {
                        val inner = Backup.build(ctx, pw)
                        try { z.putNextEntry(ZipEntry(Backup.NESTED)); inner.inputStream().use { it.copyTo(z) }; z.closeEntry() } finally { inner.delete() }
                    }
                    job.folders.forEach { p -> files += zipFolder(z, File(p)) }
                }
                ZipFile(f).use { zf -> if (job.appData && zf.getEntry(Backup.NESTED) == null) throw IllegalStateException("Sicherung unvollständig") }
            } catch (e: Throwable) { f.delete(); throw e }
            f
        }
        try {
            val target = Uri.parse(job.uri)
            val out = Backup.openTruncating(ctx, target)
                ?: throw IllegalStateException("Ziel-Datei nicht erreichbar. Bitte neu auswählen.")
            out.use { o -> tmp.inputStream().use { it.copyTo(o) } }
            // p17 4A: a single picked file can't get a second file next to it, so at least the size is checked
            val got = sizeOf(ctx, target)
            if (got != null && got > 0 && got != tmp.length())
                throw IllegalStateException("Hochladen unvollständig ($got von ${tmp.length()} Bytes). Bitte erneut sichern; ein Ziel-Ordner behält zusätzlich die vorige Sicherung.")
        } finally { tmp.delete() }
        if (job.folders.isEmpty()) return "App-Daten gesichert (${Backup.summary(pw)})"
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
        var swapNote = ""
        val root = DocumentFile.fromTreeUri(ctx, Uri.parse(job.uri))?.takeIf { it.canWrite() }
            ?: throw IllegalStateException("Ziel-Ordner nicht erreichbar. Bitte neu auswählen.")
        fun write(dir: DocumentFile, name: String, mime: String, block: (OutputStream) -> Unit) {
            val f = dir.findFile(name) ?: dir.createFile(mime, name) ?: throw IllegalStateException("$name konnte nicht angelegt werden")
            (Backup.openTruncating(ctx, f.uri) ?: throw IllegalStateException("$name nicht schreibbar")).use(block)
        }
        if (job.appData) {
            // New backup built and checked first, written next to the old one, and only then put in its place.
            val tmp = Backup.build(ctx, pw)
            try { swapNote = putTree(ctx, root, tmp) } finally { tmp.delete() }
        }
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
        return result(job, copied, same) + swapNote
    }

    private fun toServer(ctx: Context, job: BackupJob, pw: String?): String {
        var swapNote = ""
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
            if (job.appData) {
                // Built and checked before anything is sent.
                val tmp = Backup.build(ctx, pw)
                try { swapNote = putServer(r, base, tmp) } finally { tmp.delete() }
            }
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
        return result(job, copied, same) + swapNote
    }

    // ---- p17 4A: the last good backup is never written over ----
    /** Name of the new backup while it is being uploaded. */
    const val NEW_NAME = "Multi-App-Sicherung.neu.zip"
    /** The backup before the last one, kept at the target. */
    const val PREV_NAME = "Multi-App-Sicherung.vorher.zip"

    private fun sizeOf(ctx: Context, uri: Uri): Long? = runCatching {
        ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        }
    }.getOrNull()

    /**
     * Folder target: uploads as [NEW_NAME], checks the size, keeps the current one as [PREV_NAME] and renames the new
     * one into place. Where the provider can't rename, the new file is also written under the normal name and the
     * complete copy stays as [NEW_NAME]; the returned note says so.
     */
    private fun putTree(ctx: Context, root: DocumentFile, tmp: File): String {
        root.findFile(NEW_NAME)?.delete()
        val nf = root.createFile("application/zip", NEW_NAME) ?: throw IllegalStateException("$NEW_NAME konnte nicht angelegt werden")
        (Backup.openTruncating(ctx, nf.uri) ?: throw IllegalStateException("$NEW_NAME nicht schreibbar")).use { o -> tmp.inputStream().use { it.copyTo(o) } }
        val got = root.findFile(NEW_NAME)?.length() ?: nf.length()
        if (got > 0 && got != tmp.length()) { nf.delete(); throw IllegalStateException("Hochladen unvollständig ($got von ${tmp.length()} Bytes). Die vorige Sicherung ist unverändert.") }
        val old = root.findFile(Backup.NESTED)
        if (old != null) {
            root.findFile(PREV_NAME)?.delete()
            old.renameTo(PREV_NAME)
        }
        // an old leftover of the earlier way of swapping
        val swapped = root.findFile(Backup.NESTED) == null && nf.renameTo(Backup.NESTED)
        if (swapped) { root.findFile("Multi-App-Sicherung-neu.zip")?.delete(); return if (old != null) " (vorige als $PREV_NAME)" else "" }
        // the provider can't rename: written once more under the normal name, the checked copy stays
        val f = root.findFile(Backup.NESTED) ?: root.createFile("application/zip", Backup.NESTED)
            ?: throw IllegalStateException("${Backup.NESTED} konnte nicht angelegt werden")
        (Backup.openTruncating(ctx, f.uri) ?: throw IllegalStateException("${Backup.NESTED} nicht schreibbar")).use { o -> tmp.inputStream().use { it.copyTo(o) } }
        return " (Ziel kann nicht umbenennen: vollständige Kopie zusätzlich als $NEW_NAME)"
    }

    /** Server target: the same as [putTree] with the server's own rename. */
    private fun putServer(r: Remote, base: String, tmp: File): String {
        val neu = Remote.join(base, NEW_NAME)
        val cur = Remote.join(base, Backup.NESTED)
        val prev = Remote.join(base, PREV_NAME)
        tmp.inputStream().use { r.upload(it, neu) {} }
        val listed = runCatching { r.list(base) }.getOrDefault(emptyList())
        val got = listed.firstOrNull { it.name == NEW_NAME }?.size
        if (got != null && got > 0 && got != tmp.length()) {
            runCatching { r.delete(RFile(NEW_NAME, neu, false, got, 0)) }
            throw IllegalStateException("Hochladen unvollständig ($got von ${tmp.length()} Bytes). Die vorige Sicherung ist unverändert.")
        }
        val hadOld = listed.any { it.name == Backup.NESTED }
        if (hadOld) {
            listed.firstOrNull { it.name == PREV_NAME }?.let { runCatching { r.delete(it) } }
            runCatching { r.rename(cur, prev) }
        }
        val swapped = runCatching { r.rename(neu, cur) }.isSuccess
        if (swapped) return if (hadOld) " (vorige als $PREV_NAME)" else ""
        tmp.inputStream().use { r.upload(it, cur) {} }
        return " (Server kann nicht umbenennen: vollständige Kopie zusätzlich als $NEW_NAME)"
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

    private const val CATCH_UP = "cloud-backup-catchup"

    /** Conditions every automatic run needs (picked 6B): enough battery and storage; a network when a job goes to a server. */
    private fun conditions(jobs: List<BackupJob>, charging: Boolean = false): Constraints {
        val net = when {
            jobs.none { it.target == BackupJob.Target.SERVER } -> NetworkType.NOT_REQUIRED
            jobs.filter { it.target == BackupJob.Target.SERVER }.all { it.wifiOnly } -> NetworkType.UNMETERED
            else -> NetworkType.CONNECTED
        }
        return Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .setRequiresStorageNotLow(true)
            .setRequiredNetworkType(net)
            .setRequiresCharging(charging)
            .build()
    }

    fun schedule(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        val auto = Store.backupJobs.filter { it.schedule > 0 }
        if (auto.isEmpty()) { wm.cancelUniqueWork(WORK); wm.cancelUniqueWork(CATCH_UP); return }
        // UPDATE so changed conditions reach a run that is already planned; due() makes a missed day run at the next chance.
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<BackupWorker>(6, TimeUnit.HOURS).setInitialDelay(15, TimeUnit.MINUTES)
                .setConstraints(conditions(auto)).build())
    }

    /** A due job had to wait (not charging, no Wi-Fi): run again as soon as that changes instead of up to 6 hours later. */
    fun catchUp(ctx: Context, waiting: List<BackupJob>) {
        if (waiting.isEmpty()) return
        val c = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .setRequiresStorageNotLow(true)
            .setRequiredNetworkType(if (waiting.all { it.wifiOnly }) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresCharging(waiting.all { it.chargeOnly })
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(CATCH_UP, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<BackupWorker>().setConstraints(c).build())
    }

    fun charging(ctx: Context): Boolean {
        val bm = ctx.getSystemService(android.os.BatteryManager::class.java) ?: return false
        return bm.isCharging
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
            .look(com.multiapp.data.NotifLook.Kind.BACKUP).setContentTitle("Sicherung läuft").setOngoing(true).build()
        return androidx.work.ForegroundInfo(0x5AFE, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    override suspend fun doWork(): Result {
        withContext(Dispatchers.Main) { Store.load(applicationContext) }
        // a USB stick or SD card was put in: the jobs waiting for it, at most once an hour each
        if (inputData.getBoolean(USB, false)) {
            val usb = Store.backupJobs.toList().filter { it.onUsb && System.currentTimeMillis() - it.lastRun > 3600_000L }
            if (usb.isEmpty()) return Result.success()
            runCatching { setForeground(info()) }
            usb.forEach { job -> record(job) }
            withContext(Dispatchers.Main) { Store.flush() }
            return Result.success()
        }
        val wifi = CloudBackup.onWifi(applicationContext)
        val charging = CloudBackup.charging(applicationContext)
        val dueAll = Store.backupJobs.toList().filter { CloudBackup.due(it) }
        val due = dueAll.filter { (!it.wifiOnly || wifi) && (!it.chargeOnly || charging) }
        // Jobs that are due but must wait for Wi-Fi or the charger run as soon as that is there.
        CloudBackup.catchUp(applicationContext, dueAll - due.toSet())
        if (due.isEmpty()) return Result.success()
        // Big folders can take longer than WorkManager's 10 minutes: run with a small notification.
        runCatching { setForeground(info()) }
        due.forEach { job -> record(job) }
        withContext(Dispatchers.Main) { Store.flush() }
        return Result.success()
    }

    /** Runs [job]; when it fails, a notification says why (picked 4A). */
    private suspend fun record(job: BackupJob) {
        val r = CloudBackup.runAndRecord(applicationContext, job)
        r.exceptionOrNull()?.let { e -> HomeExtras.notifyFailed(applicationContext, job, ErrorText.of(e)) }
    }

    companion object { const val USB = "usb" }
}
