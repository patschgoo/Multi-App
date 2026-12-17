package com.multiapp.data

import android.content.Context
import org.json.JSONObject

/**
 * A Sicherung from somewhere else may contain automatic backup jobs that upload folders (photos …) to a server or
 * folder. They are not switched on silently: the restore dialog lists them and they stay paused unless the person agrees.
 */
object RestoreGuard {
    /** Automatic jobs in [json] that upload folders and are not already set up the same way on this phone. */
    fun newUploadJobs(json: String): List<BackupJob> = runCatching {
        val a = JSONObject(json).optJSONArray("backupJobs") ?: return emptyList()
        (0 until a.length()).mapNotNull { runCatching { BackupJob.from(a.getJSONObject(it)) }.getOrNull() }
    }.getOrDefault(emptyList()).filter { j ->
        j.schedule > 0 && j.folders.isNotEmpty() &&
            Store.backupJobs.none { o -> o.id == j.id && o.schedule == j.schedule && o.folders == j.folders && o.serverId == j.serverId && o.uri == j.uri }
    }

    /** After the restore: sets the given jobs to "Nur von Hand". */
    fun pause(ctx: Context, ids: Set<Long>) {
        if (ids.isEmpty()) return
        Store.backupJobs.indices.forEach { i -> if (Store.backupJobs[i].id in ids) Store.backupJobs[i] = Store.backupJobs[i].copy(schedule = 0) }
        Store.save()
        CloudBackup.schedule(ctx)
    }

    fun describe(j: BackupJob): String {
        val target = j.where.ifBlank { if (j.target == BackupJob.Target.SERVER) Store.servers.firstOrNull { it.id == j.serverId }?.name ?: "Server" else "Ordner" }
        return "„${j.name}“ (${CloudBackup.scheduleLabel(j.schedule)}): ${j.folders.size} Ordner nach $target"
    }
}
