package com.multiapp.data

import android.app.usage.UsageStatsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.provider.MediaStore
import java.io.File

/**
 * „Aufräumen“ in Dateien › Speicheranalyse (features 20A): everything that could go, each group with the space it
 * frees. Files and folders go to the Papierkorb (with „Rückgängig“); apps are only offered for uninstalling.
 * Read off the main thread; nothing is deleted here.
 */
object Cleanup {
    enum class Kind { EMPTY_DIRS, WHATSAPP, DOWNLOADS, APPS, VIDEOS }

    data class AppHit(val pkg: String, val label: String, val lastUsed: Long, val bytes: Long)

    data class Group(val kind: Kind, val files: List<File> = emptyList(), val apps: List<AppHit> = emptyList(), val bytes: Long = 0, val needsAccess: Boolean = false)

    const val WA_DAYS = 365
    const val DL_DAYS = 90
    const val APP_DAYS = 90
    const val VIDEO_MB = 100L

    private val SKIP_TOP = setOf("Android", FileTrash.DIR)

    /** Folders that hold nothing (also none whose sub-folders are all empty); the top-most of each such tree. */
    fun emptyDirs(root: File = FileOps.root, limit: Int = 500): List<File> {
        val out = mutableListOf<File>()
        // returns true when [d] is empty all the way down
        fun walk(d: File, depth: Int): Boolean {
            if (out.size >= limit) return false
            val kids = d.listFiles() ?: return false
            if (kids.isEmpty()) return true
            if (depth > 12) return false
            val emptyKids = mutableListOf<File>()
            var all = true
            for (k in kids) {
                if (k.isFile) { all = false; continue }
                if (depth == 0 && k.name in SKIP_TOP) { all = false; continue }
                if (k.name.startsWith(".")) { all = false; continue }
                if (walk(k, depth + 1)) emptyKids += k else all = false
            }
            if (!all || depth == 0) out += emptyKids
            return all
        }
        walk(root, 0)
        return out.take(limit)
    }

    private fun olderFiles(dirs: List<File>, days: Int): List<File> {
        val cut = System.currentTimeMillis() - days * 86_400_000L
        return dirs.filter { it.isDirectory }.flatMap { d ->
            d.walkTopDown().maxDepth(6).onEnter { !it.name.startsWith(".") || it == d }
                .filter { it.isFile && it.name != ".nomedia" && it.lastModified() in 1 until cut }.toList()
        }
    }

    /** WhatsApp (and WhatsApp Business) media older than a year; the chats themselves stay untouched. */
    fun whatsapp(days: Int = WA_DAYS): List<File> {
        val r = FileOps.root
        val dirs = listOf("Android/media/com.whatsapp/WhatsApp/Media", "Android/media/com.whatsapp.w4b/WhatsApp Business/Media", "WhatsApp/Media")
            .map { File(r, it) }
        return olderFiles(dirs, days)
    }

    /** Files in Download not changed for [days] days. */
    fun downloads(days: Int = DL_DAYS): List<File> {
        val cut = System.currentTimeMillis() - days * 86_400_000L
        return ArchiveOps.downloads.walkTopDown().maxDepth(4).onEnter { !it.name.startsWith(".") || it == ArchiveOps.downloads }
            .filter { it.isFile && it.lastModified() in 1 until cut }.toList()
    }

    fun bigVideos(ctx: Context, mb: Long = VIDEO_MB): List<File> {
        val out = mutableListOf<File>()
        runCatching {
            ctx.contentResolver.query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Video.Media.DATA, MediaStore.Video.Media.SIZE),
                "${MediaStore.Video.Media.SIZE} > ?", arrayOf("${mb * 1024 * 1024}"), "${MediaStore.Video.Media.SIZE} DESC")?.use { c ->
                while (c.moveToNext() && out.size < 200) { val f = File(c.getString(0) ?: continue); if (f.isFile) out += f }
            }
        }
        return out
    }

    /** Apps you installed that were not opened for [days] days. Needs „Nutzungszugriff“ (null without it). */
    fun unusedApps(ctx: Context, days: Int = APP_DAYS): List<AppHit>? {
        if (!ShotIndex.usageAllowed(ctx)) return null
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val since = now - days * 86_400_000L
        // last use over the last two years, per package
        val used = runCatching { usm.queryAndAggregateUsageStats(now - 730L * 86_400_000L, now) }.getOrNull().orEmpty()
        val pm = ctx.packageManager
        val ssm = ctx.getSystemService(StorageStatsManager::class.java)
        val me = ctx.packageName
        return runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList())
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != me && pm.getLaunchIntentForPackage(it.packageName) != null }
            .mapNotNull { ai ->
                val installed = runCatching { pm.getPackageInfo(ai.packageName, 0).firstInstallTime }.getOrDefault(0L)
                val last = used[ai.packageName]?.lastTimeUsed ?: 0L
                // freshly installed apps are not „unused“
                if (last >= since || installed >= since) return@mapNotNull null
                val bytes = runCatching { ssm?.queryStatsForUid(ai.storageUuid, ai.uid)?.let { it.appBytes + it.dataBytes + it.cacheBytes } ?: 0L }.getOrDefault(0L)
                AppHit(ai.packageName, pm.getApplicationLabel(ai).toString(), last, bytes)
            }.sortedByDescending { it.bytes }
    }

    fun size(files: List<File>): Long = files.sumOf { if (it.isFile) it.length() else 0L }

    /** All groups at once (slow: background thread). */
    fun scan(ctx: Context): List<Group> {
        val g = mutableListOf<Group>()
        runCatching { emptyDirs() }.getOrNull()?.let { g += Group(Kind.EMPTY_DIRS, it, bytes = 0) }
        runCatching { whatsapp() }.getOrNull()?.let { g += Group(Kind.WHATSAPP, it, bytes = size(it)) }
        runCatching { downloads() }.getOrNull()?.let { g += Group(Kind.DOWNLOADS, it, bytes = size(it)) }
        val apps = runCatching { unusedApps(ctx) }.getOrNull()
        g += if (apps == null) Group(Kind.APPS, needsAccess = true) else Group(Kind.APPS, apps = apps, bytes = apps.sumOf { it.bytes })
        runCatching { bigVideos(ctx) }.getOrNull()?.let { g += Group(Kind.VIDEOS, it, bytes = size(it)) }
        return g
    }
}
