package com.multiapp.data

import android.content.Context
import java.io.File

/**
 * „Vor jedem Update sichern“ (long run 2C): one complete backup inside the app, made right before an update is
 * installed, so a bad version can't cost data. The Tresor isn't in it: an update never touches it, and copying it each
 * time could fill the phone. Only the newest one is kept.
 */
object UpdateBackup {
    private val NAME = Regex("""vor-update-(.+)\.zip""")

    class Kept(val file: File, val time: Long, /** the version it was made with */ val version: String)

    private fun dir(ctx: Context) = File(ctx.filesDir, "update-backup")

    fun last(ctx: Context): Kept? = dir(ctx).listFiles().orEmpty().mapNotNull { f ->
        NAME.matchEntire(f.name)?.let { Kept(f, f.lastModified(), it.groupValues[1]) }
    }.maxByOrNull { it.time }

    /** Makes the backup; throws when it could not be made completely (the one before stays then). Not on the main thread. */
    fun make(ctx: Context): Kept {
        val tmp = Backup.build(ctx, null, tresor = false, keepPrivate = true, phoneCal = false, sound = false)
        try {
            val d = dir(ctx).apply { mkdirs() }
            val to = File(d, "vor-update-${Updater.currentName(ctx)}.zip")
            val part = File(d, "neu.part")
            tmp.inputStream().use { i -> java.io.FileOutputStream(part).use { o -> i.copyTo(o); o.fd.sync() } }
            if (!part.renameTo(to)) throw java.io.IOException("Die Sicherung konnte nicht gespeichert werden")
            d.listFiles()?.filter { it != to }?.forEach { it.delete() }
            return last(ctx) ?: throw java.io.IOException("Die Sicherung konnte nicht gespeichert werden")
        } finally { tmp.delete() }
    }
}
