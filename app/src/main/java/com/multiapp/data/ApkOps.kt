package com.multiapp.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class AppItem(
    val pkg: String,
    val label: String,
    val version: String,
    val size: Long,
    val parts: Int,
    val installed: Long,
    val updated: Long,
    val system: Boolean,
    val base: String,
    val splits: List<String>,
)

object ApkOps {
    const val FOLDER = "Apps apks"

    fun load(ctx: Context): List<AppItem> {
        val pm = ctx.packageManager
        return pm.getInstalledPackages(0).mapNotNull { pi ->
            val ai = pi.applicationInfo ?: return@mapNotNull null
            val splits = ai.splitSourceDirs?.toList() ?: emptyList()
            val files = listOf(ai.sourceDir) + splits
            AppItem(
                pkg = pi.packageName,
                label = runCatching { ai.loadLabel(pm).toString() }.getOrDefault(pi.packageName),
                version = pi.versionName ?: "",
                size = files.sumOf { File(it).length() },
                parts = files.size,
                installed = pi.firstInstallTime,
                updated = pi.lastUpdateTime,
                system = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 && (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0,
                base = ai.sourceDir,
                splits = splits,
            )
        }
    }

    private fun safe(s: String) = s.replace(Regex("[^\\p{L}\\p{N}._+ -]"), "_").trim()

    fun fileName(a: AppItem, bundle: Boolean) = safe("${a.label}_${a.version}") + if (bundle && a.splits.isNotEmpty()) ".apks" else ".apk"

    /** The folder chosen in Apps ⋮ › „Zielordner wählen“ (picked 11A), or null for Download/Apps apks. */
    fun ownDir(): File? = Store.prefs.apkDir.takeIf { it.isNotEmpty() }?.let { File(it) }

    /** Where exports go, as shown under „Ziel:“. */
    fun targetLabel(): String = ownDir()?.let { d ->
        val root = FileOps.root.absolutePath
        if (d.absolutePath.startsWith(root)) d.absolutePath.removePrefix(root).trimStart('/').ifEmpty { "Interner Speicher" } else d.absolutePath
    } ?: "Download/$FOLDER"

    /** Writes the APK (or .apks bundle with all split APKs) to the chosen folder or Download/Apps apks. Returns the shown path. */
    fun export(ctx: Context, a: AppItem, bundle: Boolean): String {
        val name = fileName(a, bundle)
        ownDir()?.let { dir ->
            // own folder: written directly (needs „Zugriff auf alle Dateien“, which Dateien asks for anyway)
            if (dir.isDirectory || dir.mkdirs()) {
                val f = com.multiapp.data.ArchiveOps.uniqueFile(dir, name)
                runCatching { f.outputStream().use { write(a, bundle, it) } }.onFailure { f.delete(); throw it }
                android.media.MediaScannerConnection.scanFile(ctx, arrayOf(f.absolutePath), null, null)
                return targetLabel() + "/" + f.name
            }
        }
        val v = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, if (name.endsWith(".apks")) "application/zip" else "application/vnd.android.package-archive")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
        }
        val uri: Uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)
            ?: throw IllegalStateException("Speichern nicht möglich")
        ctx.contentResolver.openOutputStream(uri)?.use { write(a, bundle, it) } ?: throw IllegalStateException("Speichern nicht möglich")
        return "Download/$FOLDER/$name"
    }

    private fun write(a: AppItem, bundle: Boolean, out: OutputStream) {
        if (bundle && a.splits.isNotEmpty()) {
            ZipOutputStream(out).use { z ->
                (listOf(a.base) + a.splits).forEach { p ->
                    val f = File(p)
                    z.putNextEntry(ZipEntry(if (p == a.base) "base.apk" else f.name))
                    f.inputStream().use { it.copyTo(z) }
                    z.closeEntry()
                }
            }
        } else File(a.base).inputStream().use { it.copyTo(out) }
    }

    /** Copies into the cache so it can be shared through the FileProvider. */
    fun shareFile(ctx: Context, a: AppItem): File {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, fileName(a, true))
        f.outputStream().use { write(a, true, it) }
        return f
    }

    fun appInfo(ctx: Context, pkg: String) {
        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun uninstall(ctx: Context, pkg: String) {
        @Suppress("DEPRECATION")
        ctx.startActivity(Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun icon(ctx: Context, pkg: String) = runCatching { ctx.packageManager.getApplicationIcon(pkg) }.getOrNull()
}
