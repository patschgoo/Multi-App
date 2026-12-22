package com.multiapp.data

import com.multiapp.data.NotifLook.look
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.multiapp.data.net.RFile
import com.multiapp.data.net.Remote
import com.multiapp.data.net.SafeUpload
import com.multiapp.data.net.Secret
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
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
    /** folder path to its name at the target, so two „Bilder“ from different storages stay apart */
    val names: Map<String, String> = emptyMap(),
) {
    enum class Target { FILE, FOLDER, SERVER }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("app", appData)
        .put("folders", JSONArray(folders)).put("target", target.name).put("uri", uri).put("where", where)
        .put("server", serverId).put("path", path).put("schedule", schedule).put("wifi", wifiOnly).put("charge", chargeOnly).put("usb", onUsb).put("pw", pw)
        .put("lastRun", lastRun).put("lastOk", lastOk).put("lastResult", lastResult)
        .put("names", JSONObject(names))

    companion object {
        fun from(o: JSONObject) = BackupJob(
            id = o.getLong("id"), name = o.optString("name"), appData = o.optBoolean("app", true),
            folders = o.optJSONArray("folders")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
            target = runCatching { Target.valueOf(o.optString("target")) }.getOrDefault(Target.FILE),
            uri = o.optString("uri"), where = o.optString("where"), serverId = o.optLong("server"), path = o.optString("path"),
            schedule = o.optInt("schedule"), wifiOnly = o.optBoolean("wifi", true), chargeOnly = o.optBoolean("charge", false), onUsb = o.optBoolean("usb", false), pw = o.optString("pw"),
            lastRun = o.optLong("lastRun"), lastOk = o.optBoolean("lastOk", true), lastResult = o.optString("lastResult"),
            names = o.optJSONObject("names")?.let { n -> n.keys().asSequence().associateWith { n.getString(it) } } ?: emptyMap(),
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
    suspend fun runAndRecord(ctx: Context, asked: BackupJob): Result<String> {
        // the names of the folders at the target are fixed before the first copy
        val names = withContext(Dispatchers.IO) { BackupPlan.names(asked.folders, asked.names) { p -> Volumes.of(ctx, File(p))?.name ?: "Speicher" } }
        val job = asked.copy(names = names)
        withContext(Dispatchers.Main) {
            running.add(job.id)
            val i = Store.backupJobs.indexOfFirst { it.id == job.id }
            if (i >= 0 && Store.backupJobs[i].names != names) { Store.backupJobs[i] = Store.backupJobs[i].copy(names = names); Store.save() }
        }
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
                    job.folders.forEach { p -> files += zipFolder(z, File(p), job.names[p] ?: File(p).name) }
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
            if (!TreeKids.arrived(ctx, target, got, tmp.length()))
                throw IllegalStateException("Hochladen unvollständig (${got ?: 0} von ${tmp.length()} Bytes). Bitte erneut sichern; ein Ziel-Ordner behält zusätzlich die vorige Sicherung.")
        } finally { tmp.delete() }
        if (job.folders.isEmpty()) return "App-Daten gesichert (${Backup.summary(pw)})"
        return listOfNotNull(if (job.appData) "App-Daten" else null, com.multiapp.ui.anz(files, "Datei")).joinToString(" + ") + " gesichert"
    }

    private fun zipFolder(z: ZipOutputStream, root: File, name: String): Int {
        var n = 0
        root.walkTopDown().filter { it.isFile && it.canRead() }.forEach { f ->
            z.putNextEntry(ZipEntry("Dateien/" + name + "/" + f.relativeTo(root).path).apply { time = f.lastModified() })
            f.inputStream().use { it.copyTo(z) }
            z.closeEntry(); n++
        }
        return n
    }

    private fun toTree(ctx: Context, job: BackupJob, pw: String?): String {
        var swapNote = ""
        val root = DocumentFile.fromTreeUri(ctx, Uri.parse(job.uri))?.takeIf { it.canWrite() }
            ?: throw IllegalStateException("Ziel-Ordner nicht erreichbar. Bitte neu auswählen.")
        if (job.appData) {
            // New backup built and checked first, written next to the old one, and only then put in its place.
            val tmp = Backup.build(ctx, pw)
            try { swapNote = putTree(ctx, root, tmp) } finally { tmp.delete() }
        }
        var copied = 0; var same = 0
        val missing = mutableListOf<String>()
        job.folders.forEach { path ->
            val src = File(path)
            fun mirror(s: File, d: Uri) {
                val existing = TreeKids.list(ctx, d)
                val sent = LinkedHashMap<String, Long>()
                s.listFiles()?.forEach { c ->
                    // Android writes characters a card or stick can't hold as „_“: look for the file under that name
                    val name = BackupPlan.fatName(c.name)
                    if (c.isDirectory) mirror(c, existing[name]?.takeIf { it.dir }?.uri ?: TreeKids.mkdir(ctx, d, name))
                    else if (c.canRead()) {
                        val e = existing[name]
                        if (e != null && !e.dir && e.size == c.length() && e.time >= c.lastModified()) { same++; return@forEach }
                        val f = e?.takeIf { !it.dir }?.uri ?: TreeKids.create(ctx, d, name)
                        sent[name] = c.inputStream().use { TreeKids.write(ctx, f, it) }
                        copied++
                    }
                }
                // counted again at the target: what was sent must really lie there (second check 6B)
                if (sent.isNotEmpty()) {
                    val there = TreeKids.list(ctx, d)
                    missing += BackupPlan.missing(sent, there.mapValues { (n, k) ->
                        if (k.size == 0L && (sent[n] ?: 0L) > 0L && TreeKids.arrived(ctx, k.uri, 0L, sent[n]!!)) null else k.size })
                }
            }
            val name = job.names[path] ?: src.name
            val top = root.findFile(name)?.takeIf { it.isDirectory } ?: root.createDirectory(name)
                ?: throw IllegalStateException("Ordner $name konnte nicht angelegt werden")
            mirror(src, top.uri)
        }
        incomplete(missing, copied)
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
        val missing = mutableListOf<String>()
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
                    val existing = r.list(d).associateBy { it.name }
                    val sent = LinkedHashMap<String, Long>()
                    s.listFiles()?.forEach { c ->
                        val target = Remote.join(d, c.name)
                        if (c.isDirectory) mirror(c, target)
                        else if (c.canRead()) {
                            val e = existing[c.name]
                            if (e != null && !e.dir && e.size == c.length() && (e.time == 0L || e.time >= c.lastModified() - 2000)) { same++; return@forEach }
                            // the file already there stays until the new one has fully arrived
                            sent[c.name] = SafeUpload.put(r, d, c.name, e?.takeIf { !it.dir }, open = { c.inputStream() })
                            copied++
                        }
                    }
                    if (sent.isNotEmpty()) missing += BackupPlan.missing(sent, r.list(d).associate { it.name to it.size })
                }
                mirror(src, Remote.join(base, job.names[path] ?: src.name))
            }
        }
        incomplete(missing, copied)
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
        val got = TreeKids.list(ctx, root.uri)[NEW_NAME]?.size
        if (!TreeKids.arrived(ctx, nf.uri, got, tmp.length())) { nf.delete(); throw IllegalStateException("Hochladen unvollständig (${got ?: 0} von ${tmp.length()} Bytes). Die vorige Sicherung ist unverändert.") }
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
        tmp.inputStream().use { r.upload(it, neu, tmp.length()) {} }
        val listed = runCatching { r.list(base) }.getOrDefault(emptyList())
        val got = listed.firstOrNull { it.name == NEW_NAME }?.size
        if (got != null && got != tmp.length()) {
            runCatching { r.delete(RFile(NEW_NAME, neu, false, got, 0)) }
            throw IllegalStateException("Hochladen unvollständig (${got ?: 0} von ${tmp.length()} Bytes). Die vorige Sicherung ist unverändert.")
        }
        val hadOld = listed.any { it.name == Backup.NESTED }
        if (hadOld) {
            listed.firstOrNull { it.name == PREV_NAME }?.let { runCatching { r.delete(it) } }
            runCatching { r.rename(cur, prev) }
        }
        val swapped = runCatching { r.rename(neu, cur) }.isSuccess
        if (swapped) return if (hadOld) " (vorige als $PREV_NAME)" else ""
        tmp.inputStream().use { r.upload(it, cur, tmp.length()) {} }
        return " (Server kann nicht umbenennen: vollständige Kopie zusätzlich als $NEW_NAME)"
    }

    /** Fails with the names when files that were sent don't lie at the target in full. */
    private fun incomplete(missing: List<String>, copied: Int) {
        if (missing.isNotEmpty()) throw IllegalStateException(
            "${copied - missing.size} von ${com.multiapp.ui.anz(copied, "Datei")} angekommen. Es fehlen: ${BackupPlan.some(missing)}. Der nächste Lauf holt sie nach.")
    }

    private fun result(job: BackupJob, copied: Int, same: Int) = buildString {
        if (job.appData) append("App-Daten")
        if (job.folders.isNotEmpty()) {
            if (isNotEmpty()) append(" + ")
            append("${com.multiapp.ui.anz(copied, "Datei")} kopiert und geprüft")
            if (same > 0) append(", $same unverändert")
        } else append(" gesichert")
    }

    // ---- automatic runs (only for jobs set to daily or weekly) ----

    private const val CATCH_UP = "cloud-backup-catchup"
    private const val KEY_IDS = "ids"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("backup_work", Context.MODE_PRIVATE)
    private fun workOf(id: Long) = "backup-job-$id"

    /** What [job] needs to run by itself (picked 6B): battery and storage, and only its own Wi-Fi and charger wishes. */
    private fun conditions(job: BackupJob): Constraints = Constraints.Builder()
        .setRequiresBatteryNotLow(true)
        .setRequiresStorageNotLow(true)
        .setRequiredNetworkType(when {
            job.wifiOnly -> NetworkType.UNMETERED
            job.target == BackupJob.Target.SERVER -> NetworkType.CONNECTED
            else -> NetworkType.NOT_REQUIRED
        })
        .setRequiresCharging(job.chargeOnly)
        .build()

    /**
     * Every automatic job has its own plan with its own conditions: Android starts it as soon as they are met, and jobs
     * with different wishes can't wake each other. due() makes a missed day run at the next chance.
     */
    fun schedule(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        // the shared plan of earlier versions
        wm.cancelUniqueWork(WORK); wm.cancelUniqueWork(CATCH_UP)
        val auto = Store.backupJobs.filter { it.schedule > 0 }
        val ids = auto.map { it.id.toString() }.toSet()
        (prefs(ctx).getStringSet(KEY_IDS, emptySet()).orEmpty() - ids).forEach { id -> id.toLongOrNull()?.let { wm.cancelUniqueWork(workOf(it)) } }
        prefs(ctx).edit().putStringSet(KEY_IDS, ids).apply()
        auto.forEach { j ->
            wm.enqueueUniquePeriodicWork(workOf(j.id), ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<BackupWorker>(6, TimeUnit.HOURS).setInitialDelay(15, TimeUnit.MINUTES)
                    .setInputData(androidx.work.workDataOf(BackupWorker.JOB to j.id))
                    // a failed run is tried again after 1, 2, 4 … hours instead of after a whole period
                    .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 1, TimeUnit.HOURS)
                    .setConstraints(conditions(j)).build())
        }
    }

    fun due(job: BackupJob, now: Long = System.currentTimeMillis()) = BackupPlan.due(job.schedule, job.lastRun, job.lastOk, now)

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
        val job = Store.backupJobs.firstOrNull { it.id == inputData.getLong(JOB, 0L) } ?: return Result.success()
        if (!CloudBackup.due(job) || job.id in CloudBackup.running) return Result.success()
        // Big folders can take longer than WorkManager's 10 minutes: run with a small notification.
        runCatching { setForeground(info()) }
        val ok = record(job)
        withContext(Dispatchers.Main) { Store.flush() }
        return if (ok) Result.success() else Result.retry()
    }

    /** Runs [job]; the first failure after a good run says why in a notification (picked 4A), the retries stay quiet. */
    private suspend fun record(job: BackupJob): Boolean {
        val r = CloudBackup.runAndRecord(applicationContext, job)
        val e = r.exceptionOrNull() ?: return true
        val note = applicationContext.getSharedPreferences("backup_work", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (job.lastOk || now - note.getLong("told${job.id}", 0L) > 23 * 3600_000L) {
            note.edit().putLong("told${job.id}", now).apply()
            HomeExtras.notifyFailed(applicationContext, job, ErrorText.of(e))
        }
        // without its password it can't work: no use in trying again
        return e.message == CloudBackup.PW_LOST
    }

    companion object { const val USB = "usb"; const val JOB = "job" }
}
