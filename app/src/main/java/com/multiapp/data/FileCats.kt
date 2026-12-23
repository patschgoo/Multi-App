package com.multiapp.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.storage.StorageManager
import android.provider.MediaStore
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipFile

/** A storage on the phone: internal, SD card or USB stick. */
data class Volume(val root: File, val name: String, val removable: Boolean, val usb: Boolean, val label: String = "") {
    val total get() = runCatching { android.os.StatFs(root.path).totalBytes }.getOrDefault(0L)
    val free get() = runCatching { android.os.StatFs(root.path).availableBytes }.getOrDefault(0L)
}

/** Every mounted storage: internal, each SD card and each USB stick or card reader (OTG, hubs). */
object Volumes {
    fun all(ctx: Context): List<Volume> {
        val sm = ctx.getSystemService(StorageManager::class.java) ?: return listOf(internal())
        val out = mutableListOf<Volume>()
        sm.storageVolumes.forEach { v ->
            if (v.state != android.os.Environment.MEDIA_MOUNTED && v.state != android.os.Environment.MEDIA_MOUNTED_READ_ONLY) return@forEach
            val dir = if (Build.VERSION.SDK_INT >= 30) v.directory else runCatching {
                v.javaClass.getMethod("getPathFile").invoke(v) as File
            }.getOrNull()
            dir ?: return@forEach
            if (v.isPrimary) { out.add(0, internal()); return@forEach }
            if (out.any { it.root == dir }) return@forEach
            val desc = v.getDescription(ctx) ?: ""
            val usb = desc.contains("USB", true) || desc.contains("Stick", true) || desc.contains("OTG", true)
            out += Volume(dir, desc.ifBlank { if (usb) "USB-Stick" else "SD-Karte" }, v.isRemovable, usb, v.uuid ?: dir.name)
        }
        if (out.none { !it.removable }) out.add(0, internal())
        // Two cards or sticks with the same name: "SD-Karte (1234-ABCD)"
        val dup = out.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys
        return out.map { if (it.removable && it.name in dup) it.copy(name = "${it.name} (${it.label})") else it }
    }

    private fun internal() = Volume(FileOps.root, "Interner Speicher", false, false)

    /** The volume a file is on. */
    fun of(ctx: Context, f: File): Volume? = all(ctx).filter { f.absolutePath.startsWith(it.root.absolutePath) }.maxByOrNull { it.root.absolutePath.length }
}

/** File categories on the Dateien start page; each is one MediaStore query over all storages. */
enum class Cat(val title: String) {
    IMAGES("Bilder"), VIDEOS("Videos"), AUDIO("Audio"), DOCS("Dokumente"), INSTALL("Installierbar"), ARCHIVES("Archive"),
    EBOOKS("E-Books"), SCREENSHOTS("Screenshots"), NEW("Neu"), LARGE("Groß"),
    /** the Download folder (and its sub-folders), newest first; not a MediaStore query */
    DOWNLOADS("Downloads"),
    /** what WhatsApp keeps in its own folders ([ChatFiles]); not a MediaStore query. Its tile is hidden until switched on (picked 3A) */
    WHATSAPP("WhatsApp");

    companion object {
        val DOC_EXT = listOf("pdf", "doc", "docx", "odt", "rtf", "txt", "md", "xls", "xlsx", "ods", "csv", "ppt", "pptx", "odp")
        val BOOK_EXT = listOf("epub", "mobi", "azw", "azw3", "fb2", "fbz", "cbz", "cbr", "cb7", "cbt", "djvu", "djv")
        val INSTALL_EXT = listOf("apk", "apks", "xapk", "apkm")
        val ARCHIVE_EXT = listOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "iso", "cab")
        const val LARGE_BYTES = 100L * 1024 * 1024
    }
}

object CatQuery {
    @Suppress("DEPRECATION") private val DATA = MediaStore.Files.FileColumns.DATA
    private val TYPE = MediaStore.Files.FileColumns.MEDIA_TYPE

    private fun ext(l: List<String>) = l.joinToString(" OR ", "(", ")") { "$DATA LIKE ?" } to l.map { "%.$it" }

    private fun where(c: Cat): Pair<String, List<String>> = when (c) {
        Cat.IMAGES -> "$TYPE=?" to listOf("${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}")
        Cat.VIDEOS -> "$TYPE=?" to listOf("${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO}")
        Cat.AUDIO -> "$TYPE=?" to listOf("${MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO}")
        Cat.DOCS -> ext(Cat.DOC_EXT)
        Cat.INSTALL -> ext(Cat.INSTALL_EXT)
        Cat.ARCHIVES -> ext(Cat.ARCHIVE_EXT)
        Cat.EBOOKS -> ext(Cat.BOOK_EXT)
        Cat.SCREENSHOTS -> "($TYPE=? AND $DATA LIKE ?)" to listOf("${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}", "%/Screenshots/%")
        Cat.NEW -> "(${MediaStore.Files.FileColumns.DATE_ADDED} >= ? AND ${MediaStore.Files.FileColumns.MIME_TYPE} IS NOT NULL)" to
            listOf("${System.currentTimeMillis() / 1000 - 7 * 86400}")
        Cat.LARGE -> "${MediaStore.Files.FileColumns.SIZE} >= ?" to listOf("${Cat.LARGE_BYTES}")
        Cat.DOWNLOADS, Cat.WHATSAPP -> "0" to emptyList()
    }

    /** Files in Download and up to two folders below, newest first (hidden files left out). All of them are sorted, then cut. */
    private fun downloads(limit: Int): List<File> =
        ArchiveOps.downloads.walkTopDown().maxDepth(3).onEnter { !it.name.startsWith(".") }
            .filter { it.isFile && !it.name.startsWith(".") }.toList()
            .map { it to it.lastModified() }.sortedByDescending { it.second }.take(limit).map { it.first }

    /** Files of a category, newest first (largest first for [Cat.LARGE]). App-private folders are left out. All of them unless [limit] (picked 3A). */
    fun files(ctx: Context, c: Cat, limit: Int = Int.MAX_VALUE): List<File> {
        if (c == Cat.DOWNLOADS) return runCatching { downloads(limit) }.getOrDefault(emptyList())
        if (c == Cat.WHATSAPP) return newest(ChatFiles.whatsApp()).take(limit)
        val (sel, args) = where(c)
        val order = if (c == Cat.LARGE) "${MediaStore.Files.FileColumns.SIZE} DESC" else "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
        val out = mutableListOf<File>()
        runCatching {
            ctx.contentResolver.query(MediaStore.Files.getContentUri("external"), arrayOf(DATA), sel, args.toTypedArray(), order)?.use { cur ->
                while (cur.moveToNext() && out.size < limit) {
                    val p = cur.getString(0) ?: continue
                    if (p.contains("/Android/data/") || p.contains("/Android/obb/") || p.contains("/.Papierkorb-MultiApp/")) continue
                    val f = File(p)
                    if (f.isFile) out += f
                }
            }
        }
        // chat apps' documents, which Android's index can miss (picked 2A)
        val more = when (c) {
            Cat.NEW -> { val since = System.currentTimeMillis() - 7 * 86_400_000L; ChatFiles.others().filter { it.lastModified() >= since } }
            Cat.LARGE -> ChatFiles.others().filter { it.length() >= Cat.LARGE_BYTES }
            else -> emptyList()
        }
        val have = out.mapTo(HashSet()) { it.absolutePath }
        val add = more.filter { it.absolutePath !in have }
        if (add.isEmpty()) return out
        return (if (c == Cat.LARGE) (out + add).map { it to it.length() }.sortedByDescending { it.second }.map { it.first } else newest(out + add)).take(limit)
    }

    /** Newest first; each date is read once. */
    private fun newest(l: List<File>) = l.map { it to it.lastModified() }.sortedByDescending { it.second }.map { it.first }

    fun count(ctx: Context, c: Cat): Int {
        if (c == Cat.DOWNLOADS) return runCatching { downloads(Int.MAX_VALUE).size }.getOrDefault(0)
        if (c == Cat.WHATSAPP) return ChatFiles.whatsApp().size
        if (c == Cat.NEW || c == Cat.LARGE) return files(ctx, c).size
        val (sel, args) = where(c)
        return runCatching {
            ctx.contentResolver.query(MediaStore.Files.getContentUri("external"), arrayOf(MediaStore.Files.FileColumns._ID),
                "$sel AND $DATA NOT LIKE ? AND $DATA NOT LIKE ?", (args + listOf("%/Android/data/%", "%/.Papierkorb-MultiApp/%")).toTypedArray(), null)
                ?.use { it.count } ?: 0
        }.getOrDefault(0)
    }

    /** Filter chips inside a category: storage chips for all, plus type chips for documents and APKs. */
    fun chips(c: Cat, vols: List<Volume>): List<String> {
        val v = listOf("Alle", "Intern") + vols.filter { it.removable }.map { it.name }.distinct()
        return when (c) {
            Cat.INSTALL -> v + listOf("Nicht installiert", "Updates")
            Cat.DOCS -> v + listOf("PDF", "Word", "Excel", "PowerPoint", "Text")
            Cat.EBOOKS -> v + listOf("Bücher", "Comics")
            Cat.DOWNLOADS -> v + listOf("Apps", "PDF", "Bilder", "Bücher")
            else -> v
        }
    }

    /** Type filters inside a category (shown in the filter sheet). */
    fun types(c: Cat): List<String> = when (c) {
        Cat.INSTALL -> listOf("Nicht installiert", "Updates")
        Cat.DOCS -> listOf("PDF", "Word", "Tabellen", "Folien", "Text")
        Cat.EBOOKS -> listOf("Bücher", "Comics")
        Cat.ARCHIVES -> listOf("ZIP", "RAR", "7z", "TAR", "Andere")
        Cat.DOWNLOADS -> listOf("Apps", "PDF", "Bilder", "Videos", "Musik", "Bücher", "Archive")
        Cat.NEW, Cat.LARGE -> listOf("Apps", "PDF", "Bilder", "Videos", "Musik", "Bücher", "Archive")
        else -> emptyList()
    }

    fun matchesType(chip: String, f: File): Boolean {
        if (Endings.isEnding(chip)) return f.name.endsWith(chip, true)
        val e = f.extension.lowercase()
        return when (chip) {
            in ChatFiles.SECTIONS - setOf("Bilder", "Videos") -> ChatFiles.section(f) == chip
            "PDF" -> e == "pdf"
            "Word" -> e in listOf("doc", "docx", "odt", "rtf")
            "Excel", "Tabellen" -> e in listOf("xls", "xlsx", "ods", "csv")
            "PowerPoint", "Folien" -> e in listOf("ppt", "pptx", "odp")
            "Text" -> e in listOf("txt", "md")
            "Bücher" -> e in listOf("epub", "mobi", "azw", "azw3", "fb2", "fbz", "djvu", "djv")
            "Comics" -> e in listOf("cbz", "cbr", "cb7", "cbt")
            "Apps" -> e in Cat.INSTALL_EXT
            "Bilder" -> FileOps.kind(f) == Kind.IMAGE
            "Videos" -> FileOps.kind(f) == Kind.VIDEO
            "Musik" -> FileOps.kind(f) == Kind.AUDIO
            "Archive" -> e in Cat.ARCHIVE_EXT
            "ZIP" -> e == "zip"
            "RAR" -> e == "rar"
            "7z" -> e == "7z"
            "TAR" -> e in listOf("tar", "gz", "tgz", "bz2", "xz") || f.name.lowercase().contains(".tar.")
            "Andere" -> e !in listOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz")
            else -> true
        }
    }
}

/** What an installer file contains compared with what is installed. */
data class ApkInfo(val pkg: String, val label: String?, val version: String?, val code: Long, val status: Status) {
    enum class Status(val text: String) { NOT_INSTALLED("Nicht installiert"), NEWER("Neuer als installiert"), SAME("Installiert"), OLDER("Älter als installiert") }
}

object Installers {
    private val cache = java.util.concurrent.ConcurrentHashMap<String, ApkInfo>()

    fun info(ctx: Context, f: File): ApkInfo? {
        val key = f.absolutePath + ":" + f.lastModified()
        cache[key]?.let { return it.withStatus(ctx) }
        val r = runCatching { read(ctx, f) }.getOrNull() ?: return null
        cache[key] = r
        return r
    }

    private fun ApkInfo.withStatus(ctx: Context) = copy(status = status(ctx, pkg, code))

    private fun status(ctx: Context, pkg: String, code: Long): ApkInfo.Status {
        val pi = runCatching { ctx.packageManager.getPackageInfo(pkg, 0) }.getOrNull() ?: return ApkInfo.Status.NOT_INSTALLED
        val have = pi.longVersionCode
        return when { code > have -> ApkInfo.Status.NEWER; code < have -> ApkInfo.Status.OLDER; else -> ApkInfo.Status.SAME }
    }

    private fun read(ctx: Context, f: File): ApkInfo? {
        val pm = ctx.packageManager
        fun fromApk(apk: File): ApkInfo? {
            val pi = pm.getPackageArchiveInfo(apk.path, 0) ?: return null
            pi.applicationInfo?.let { it.sourceDir = apk.path; it.publicSourceDir = apk.path }
            val label = runCatching { pi.applicationInfo?.loadLabel(pm)?.toString() }.getOrNull()
            return ApkInfo(pi.packageName, label, pi.versionName, pi.longVersionCode, status(ctx, pi.packageName, pi.longVersionCode))
        }
        return when (f.extension.lowercase()) {
            "apk" -> fromApk(f)
            else -> ZipFile(f).use { z ->
                // XAPK: manifest.json, APKM: info.json; otherwise look at base.apk
                val meta = (z.getEntry("manifest.json") ?: z.getEntry("info.json"))?.let { e -> z.getInputStream(e).use { JSONObject(it.readBytes().decodeToString()) } }
                val pkg = meta?.optString("package_name")?.ifBlank { null } ?: meta?.optString("pname")?.ifBlank { null }
                val code = meta?.optLong("version_code", -1)?.takeIf { it >= 0 } ?: meta?.optLong("versioncode", -1)?.takeIf { it >= 0 }
                if (meta != null && pkg != null && code != null) return@use ApkInfo(pkg, meta.optString("name").ifBlank { meta.optString("app_name").ifBlank { null } },
                    meta.optString("version_name").ifBlank { meta.optString("release_version").ifBlank { null } }, code, status(ctx, pkg, code))
                val base = z.getEntry("base.apk") ?: z.entries().asSequence().firstOrNull { it.name.endsWith(".apk") && !it.name.contains("split", true) }
                    ?: return@use null
                val tmp = File(ctx.cacheDir, "apkinfo.apk")
                z.getInputStream(base).use { i -> tmp.outputStream().use { i.copyTo(it) } }
                fromApk(tmp).also { tmp.delete() }
            }
        }
    }

    private val icons = ImageCache.area("apk")

    /** The app's own icon from the installer file (APK, or base.apk / icon.png inside a bundle). Blocking. */
    fun icon(ctx: Context, f: File): android.graphics.Bitmap? {
        val key = f.absolutePath + ":" + f.lastModified()
        icons.get(key)?.let { return it }
        val pm = ctx.packageManager
        fun fromApk(apk: File): android.graphics.Bitmap? {
            val pi = pm.getPackageArchiveInfo(apk.path, 0) ?: return null
            val ai = pi.applicationInfo ?: return null
            ai.sourceDir = apk.path; ai.publicSourceDir = apk.path
            return androidx.core.graphics.drawable.DrawableCompat.wrap(ai.loadIcon(pm)).let {
                val px = 144
                val b = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
                val c = android.graphics.Canvas(b)
                it.setBounds(0, 0, px, px); it.draw(c); b
            }
        }
        val b = runCatching {
            when (f.extension.lowercase()) {
                "apk" -> fromApk(f)
                else -> ZipFile(f).use { z ->
                    z.getEntry("icon.png")?.let { e -> z.getInputStream(e).use { android.graphics.BitmapFactory.decodeStream(it) } }
                        ?: run {
                            val base = z.getEntry("base.apk") ?: z.entries().asSequence().firstOrNull { it.name.endsWith(".apk") && !it.name.contains("split", true) }
                                ?: return@run null
                            val tmp = File(ctx.cacheDir, "apkicon.apk")
                            z.getInputStream(base).use { i -> tmp.outputStream().use { i.copyTo(it) } }
                            fromApk(tmp).also { tmp.delete() }
                        }
                }
            }
        }.getOrNull() ?: return null
        icons.put(key, b)
        return b
    }

    /** Opens the installed app, if it has a start screen. */
    fun launch(ctx: Context, pkg: String): Boolean {
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
    }

    /** .apk: Android's installer. .apks/.xapk/.apkm: all split APKs inside go into one install session. */
    fun install(ctx: Context, f: File): String? {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return "Bitte erlaube Multi-App, Apps zu installieren, dann noch einmal tippen."
        }
        if (f.extension.equals("apk", true)) return if (FileOps.open(ctx, f)) null else "Kein Installer gefunden"
        return runCatching {
            val pi = ctx.packageManager.packageInstaller
            val id = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
            pi.openSession(id).use { s ->
                ZipFile(f).use { z ->
                    val apks = z.entries().asSequence().filter { !it.isDirectory && it.name.endsWith(".apk") }.toList()
                    if (apks.isEmpty()) error("Keine APK-Dateien im Paket")
                    apks.forEach { e ->
                        s.openWrite(File(e.name).name, 0, e.size).use { out -> z.getInputStream(e).use { it.copyTo(out) }; s.fsync(out) }
                    }
                    // XAPK may carry OBB data: copy it to Android/obb, but only into Android/obb/<folder>/ (a crafted
                    // name like "Android/obb/../../DCIM/x.jpg" must not overwrite other files); written under a temporary name first
                    val obbRoot = File(FileOps.root, "Android/obb")
                    z.entries().asSequence().filter { !it.isDirectory && it.name.startsWith("Android/obb/") }.forEach { e ->
                        val dest = File(FileOps.root, e.name)
                        val pkgDir = dest.canonicalFile.parentFile ?: return@forEach
                        if (!SafeName.inside(obbRoot, dest) || pkgDir.canonicalPath == obbRoot.canonicalPath) return@forEach
                        pkgDir.mkdirs()
                        val part = File(pkgDir, ".${dest.name}.part")
                        z.getInputStream(e).use { i -> part.outputStream().use { i.copyTo(it) } }
                        if (!part.renameTo(dest.canonicalFile)) { dest.canonicalFile.delete(); part.renameTo(dest.canonicalFile) }
                    }
                }
                val intent = Intent(ctx, UpdateReceiver::class.java).setAction("install-bundle")
                s.commit(PendingIntent.getBroadcast(ctx, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)).intentSender)
            }
            null
        }.getOrElse { "Installation fehlgeschlagen: ${ErrorText.of(it)}" }
    }
}
