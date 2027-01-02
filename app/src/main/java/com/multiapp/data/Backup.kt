package com.multiapp.data

import com.multiapp.ui.anz
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** All Multi-App data (tasks, notes, settings, note history, note photos) in one ZIP file. */
object Backup {
    private const val DATA = "multiapp-data.json"
    private const val VERSIONS = "multiapp-versions.json"
    private const val SETTINGS = "multiapp-settings.json"
    private const val IMAGES = "images/"
    /** Smaller data files next to data.json (p17 2A), merged into the phone's ones on restore. */
    private const val EXTRA = "extra/"
    /** Own covers of series and albums, and (only with a password) the saved PDF signature (second check 7A). */
    private const val PICS = "pics/"
    private val PIC = Regex("(libcovers|audiocovers|stickers)/[^/]+|signature\\.png")
    /** The sound of Werkzeuge › Aufnahmen, only with „Aufnahmen mitsichern“ (check 0102, 11B). */
    private const val SOUND = "recordings/"
    /** The Tresor, as it is on the phone: encrypted, opened by its own password (p17 1A). */
    private const val TRESOR = "tresor/"
    /** filesDir files that go along as [EXTRA] entries; "qr-history.json" is the QR history from its preferences. */
    val EXTRAS = listOf("library.json", "reading.json", "audio.json", "docs.json", "opened.json", "tool_recent.json", "music_last.json",
        // Verknüpfungen (Zusammenspiel 14A) and Aufräum-Regeln (17A)
        Links.FILE, Tidy.FILE,
        // Notizen: Formatierung und Text aus Fotos (Funktionen 6, 8)
        NoteExtras.FILE,
        // features 10C/13A: own task views, snooze buttons, „Wie ein Wecker erinnern“
        TaskMore.FILE,
        // abonnierte Kalender (features 14B) and the photo switches (16A, 17C, 18)
        CalSubs.FILE, PhotoMore.FILE, OwnDates.FILE,
        // Aufnahmen marks (features 23A); lyrics.json is only the lrclib.net cache and stays out (re-check 19A)
        Recordings.FILE,
        // what was said in them (picked 11)
        RecTexts.FILE,
        // Ausgaben (15A) and Karten (16A)
        Expenses.FILE, Cards.FILE, Podcasts.FILE, com.multiapp.data.net.BookServers.FILE,
        // places and reminders at a place (17A+B)
        Triggers.FILE,
        // Meine Sticker, their pictures are in [PICS]
        com.multiapp.data.cut.Stickers.FILE)
    /** Names and face data of „Gleiche Person“: only in backups with a password (re-check 18B) */
    val PRIVATE_EXTRAS = listOf(Faces.FILE)
    const val QR_HISTORY = "qr-history.json"
    /** Old protected backups (ENC1) are decrypted in memory; anything bigger is not one of ours. */
    private const val MAX_ENCRYPTED = 256L * 1024 * 1024

    /** Start of an old password-protected backup: magic + one AES-GCM block (see Crypto). Still read. */
    private val MAGIC = "MULTIAPP-ENC1\n".toByteArray()
    /** Start of a password-protected backup since p6 5A: magic + salt + AES-GCM pieces of 1 MB, so there is no size limit. */
    private val MAGIC2 = "MULTIAPP-ENC2\n".toByteArray()

    class NeedPassword : Exception("Diese Sicherung ist mit einem Passwort geschützt")

    /**
     * A backup that was read: the app data, the note history and the phone settings (when the backup has them),
     * and the note photos unpacked into the folder [images] (null when not unpacked).
     */
    class Content(
        val json: String, val versions: String?, val settings: String?, val images: File?,
        /** extra data files by name ([EXTRAS], [QR_HISTORY]) */
        val extras: Map<String, String> = emptyMap(),
        /** the Tresor unpacked into the cache (null = the backup has none) */
        val tresor: File? = null,
        /** own covers and the signature, unpacked (null = none) */
        val pics: File? = null,
        /** recordings, unpacked (null = none) */
        val sound: File? = null,
    ) {
        /** encrypted files of the Tresor in this backup */
        val tresorFiles: Int get() = tresor?.listFiles()?.count { it.isFile && Regex("""\d+\.bin""").matches(it.name) } ?: 0
    }

    /** What a read backup holds, in words and counts, shown before it is restored (second check 7B). */
    fun contents(c: Content): List<Pair<String, String>> {
        val o = runCatching { org.json.JSONObject(c.json) }.getOrNull() ?: return emptyList()
        fun n(k: String) = o.optJSONArray(k)?.length() ?: 0
        val photos = c.images?.listFiles()?.size ?: 0
        val covers = c.pics?.walkTopDown()?.count { it.isFile && it.name != "signature.png" && it.parentFile?.name != com.multiapp.data.cut.Stickers.DIR } ?: 0
        fun extra(name: String, key: String) = c.extras[name]?.let { runCatching { org.json.JSONObject(it).optJSONArray(key)?.length() }.getOrNull() } ?: 0
        return listOf("Aufgaben" to n("tasks"), "Notizen" to n("notes"), "Termine im Multi-App-Kalender" to n("localEvents"),
            "Termine im Handy-Kalender (Kopie)" to (c.extras[PhoneCal.FILE]?.let { t -> PhoneCal.read(t).sumOf { it.events.size } } ?: 0), "Gewohnheiten" to n("habits"),
            "Bilder und Anhänge" to photos, "Lese-Positionen" to extra("reading.json", "items"), "Playlists" to extra("audio.json", "playlists"),
            "Verknüpfungen" to extra(Links.FILE, "links"), "Eigene Cover" to covers,
            "Sticker" to (c.pics?.let { File(it, com.multiapp.data.cut.Stickers.DIR).listFiles()?.count { f -> f.name.endsWith(".webp") } } ?: 0), "Aufnahmen" to (c.sound?.listFiles()?.size ?: 0), "Dateien im Tresor" to c.tresorFiles)
            .filter { it.second > 0 }.map { it.first to "${it.second}" } +
            listOfNotNull(("Einstellungen" to "ja").takeIf { c.settings != null }, ("Unterschrift für PDFs" to "ja").takeIf { File(c.pics ?: File(""), "signature.png").isFile })
    }

    private fun pics(ctx: Context, withPrivate: Boolean): List<Pair<String, File>> =
        listOf("libcovers", "audiocovers", com.multiapp.data.cut.Stickers.DIR).flatMap { d -> File(ctx.filesDir, d).listFiles()?.filter { it.isFile }.orEmpty().map { "$d/${it.name}" to it } } +
            listOfNotNull(("signature.png" to File(ctx.filesDir, "signature.png")).takeIf { withPrivate && it.second.isFile })

    /** Writes the backup (encrypted when [pw] is given); returns how many notes, tasks and events it holds, and on a second line what became of the phone calendars. */
    fun export(ctx: Context, uri: Uri, pw: String? = null): String {
        // Built and checked completely first; the chosen file is only written once that worked.
        val tmp = build(ctx, pw)
        try {
            (openTruncating(ctx, uri) ?: throw IllegalStateException("Datei konnte nicht geschrieben werden"))
                .use { o -> tmp.inputStream().use { it.copyTo(o) } }
        } finally { tmp.delete() }
        runCatching { HomeExtras.backedUp(ctx) }
        return summary(pw) + "\n" + lastPhone.let { if (it == null) "Ohne Termine aus dem Handy-Kalender" else "Dazu eine Kopie aus dem Handy-Kalender: ${anz(it, "Termin")}" }
    }

    /** Events of the phone calendars in the backup that was built last; null = they aren't in it. */
    @Volatile private var lastPhone: Int? = null

    /** "wt" (truncate) where the provider supports it, otherwise "w" (some cloud apps only know "w"). */
    fun openTruncating(ctx: Context, uri: Uri): java.io.OutputStream? =
        runCatching { ctx.contentResolver.openOutputStream(uri, "wt") }.getOrNull() ?: ctx.contentResolver.openOutputStream(uri, "w")

    fun summary(pw: String?) = "${anz(Store.notes.size, "Notiz")}, ${anz(Store.tasks.size, "Aufgabe")}, ${anz(Store.localEvents.size, "Termin")}" + if (pw.isNullOrEmpty()) "" else ", mit Passwort"

    /** One part of the Sicherung, as listed in Einstellungen › Sicherung (p17 2A). */
    data class Part(val icon: String, val text: String, val count: String, /** small line below */ val sub: String? = null)

    /** What the next Sicherung holds, with counts. Reads files: call off the main thread. */
    fun parts(ctx: Context): List<Part> {
        fun obj(n: String) = File(ctx.filesDir, n).takeIf { it.isFile }?.let { runCatching { org.json.JSONObject(it.readText()) }.getOrNull() }
        val out = mutableListOf(Part("note", "Notizen", "${Store.notes.size}"), Part("checklist", "Aufgaben", "${Store.tasks.size}"),
            Part("event", "Termine im Multi-App-Kalender", "${Store.localEvents.size}"),
            // said plainly, so „0 Termine“ doesn't look like a fault (picked 2026-12-23, 9A)
            Part("phonecal", "Termine im Handy-Kalender", if (!Store.prefs.backupCal) "nicht dabei" else PhoneCal.count(ctx)?.let { "$it als Kopie" } ?: "kein Zugriff", "z. B. Google"))
        obj("library.json")?.optJSONObject("user")?.let { u ->
            out += Part("auto_stories", "Bibliothek: Regale, Favoriten", "${u.optJSONArray("shelves")?.length() ?: 0} Regale")
        }
        obj("reading.json")?.let { out += Part("bookmark", "Lese-Positionen, Lesezeichen", "${it.optJSONArray("items")?.length() ?: 0} Bücher") }
        obj("audio.json")?.let { out += Part("queue_music", "Playlists, Hörbuch-Stellen", "${it.optJSONArray("playlists")?.length() ?: 0} Playlists") }
        obj("docs.json")?.let { out += Part("description", "Dokumente: Schlagwörter, Favoriten", "${it.optJSONObject("tags")?.length() ?: 0} Schlagwörter") }
        val qr = qrHistory(ctx)?.let { runCatching { org.json.JSONArray(it).length() }.getOrNull() } ?: 0
        if (qr > 0) out += Part("qr_code", "QR-Verlauf", "$qr")
        if (File(ctx.filesDir, "opened.json").isFile || File(ctx.filesDir, "tool_recent.json").isFile) out += Part("history", "Zuletzt geöffnet, Werkzeuge", "")
        obj(Links.FILE)?.optJSONArray("links")?.length()?.takeIf { it > 0 }?.let { out += Part("link", "Verknüpfungen", "$it") }
        val covers = pics(ctx, false).count { !it.first.startsWith(com.multiapp.data.cut.Stickers.DIR) }
        val stickers = com.multiapp.data.cut.Stickers.read(ctx).sumOf { it.stickers.size }
        if (stickers > 0) out += Part("add_reaction", "Sticker", "$stickers")
        if (covers > 0) out += Part("image", "Eigene Cover", "$covers")
        // said plainly when the sound stays here (check 0102, 11A)
        val rec = runCatching { Recordings.files(ctx) }.getOrDefault(emptyList())
        if (rec.isNotEmpty()) out += Part("mic", "Aufnahmen", android.text.format.Formatter.formatShortFileSize(ctx, rec.sumOf { it.length() }) + " · " + if (Store.prefs.backupRec) "${rec.size}" else "nicht dabei")
        val t = Safe.fileCount(ctx)
        if (t > 0) out += Part("lock", "Tresor (bleibt verschlüsselt)", "$t ${if (t == 1) "Datei" else "Dateien"} · ${android.text.format.Formatter.formatShortFileSize(ctx, Safe.diskSize(ctx))}")
        return out
    }

    private fun qrHistory(ctx: Context): String? =
        ctx.getSharedPreferences("qr", Context.MODE_PRIVATE).getString("history", null)

    /** The extra data files as they are on the phone now (name → text). */
    private fun extras(ctx: Context, withPrivate: Boolean = false): Map<String, String> {
        val m = LinkedHashMap<String, String>()
        (if (withPrivate) EXTRAS + PRIVATE_EXTRAS else EXTRAS).forEach { n -> File(ctx.filesDir, n).takeIf { it.isFile }?.let { f -> runCatching { f.readText() }.getOrNull()?.let { m[n] = it } } }
        qrHistory(ctx)?.let { m[QR_HISTORY] = it }
        return m
    }

    /** Folder in the app's cache for backups being built or read. */
    fun workDir(ctx: Context) = File(ctx.cacheDir, "backup").apply { mkdirs() }

    /**
     * Builds the backup into a temp file and reads it back to check it. The caller deletes the file.
     * Throws (and leaves nothing behind) when it could not be built completely.
     * [tresor] false leaves the Tresor out; [keepPrivate] also takes what only goes into protected files (signature, faces).
     */
    fun build(ctx: Context, pw: String?, tresor: Boolean = true, keepPrivate: Boolean = !pw.isNullOrEmpty(), phoneCal: Boolean = true,
              sound: Boolean = Store.prefs.backupRec): File {
        val f = File.createTempFile("sicherung", ".zip", workDir(ctx))
        try {
            // „Handy-Kalender mitsichern“; a calendar that doesn't answer must not cost the rest of the backup, the message says it is missing
            val phone = if (phoneCal) runCatching { PhoneCal.forBackup(ctx) }.getOrNull() else null
            lastPhone = phone?.let { t -> PhoneCal.read(t).sumOf { it.events.size } }
            FileOutputStream(f).use { o ->
                write(o, pw, Store.jsonForBackup(), runCatching { NoteVersions.backupText(ctx) }.getOrNull(),
                    runCatching { DeviceSettings.json(ctx) }.getOrNull(),
                    File(ctx.filesDir, "images").listFiles()?.filter { it.isFile &&
                        // „Anhänge mitsichern“ (p6 5A)
                        (Store.prefs.backupAtt || !it.name.startsWith(Attachments.PREFIX)) }.orEmpty(),
                    extras(ctx, withPrivate = keepPrivate) + (if (phone != null) mapOf(PhoneCal.FILE to phone) else emptyMap()), if (tresor) Safe.backupFiles(ctx) else emptyList(), pics(ctx, withPrivate = keepPrivate),
                    if (sound) Recordings.files(ctx) else emptyList())
                o.fd.sync()
            }
            verify(f, pw)
            return f
        } catch (e: Throwable) {
            f.delete()
            throw e
        }
    }

    /** Reads a built backup back; throws when it is damaged. */
    fun verify(f: File, pw: String?) {
        val c = f.inputStream().use { parse(it, pw, null) }
        org.json.JSONObject(c.json)
    }

    /**
     * Writes a backup ZIP to [out] (not closed): app data, note history, phone settings, photos.
     * With [pw] the ZIP is encrypted (MAGIC + salt | iv | AES-GCM), the same format as always.
     */
    fun write(out: OutputStream, pw: String?, json: String, versions: String?, settings: String?, images: List<File>,
              extras: Map<String, String> = emptyMap(), tresor: List<File> = emptyList(), pics: List<Pair<String, File>> = emptyList(),
              sound: List<File> = emptyList()) {
        if (pw.isNullOrEmpty()) { zip(out, json, versions, settings, images, extras, tresor, pics, sound); return }
        // written piece by piece, never the whole backup in memory (p6 5A)
        val salt = Crypto.newSalt()
        out.write(MAGIC2); out.write(salt)
        val enc = ChunkOut(out, Crypto.key(pw, salt))
        zip(enc, json, versions, settings, images, extras, tresor, pics, sound)
        enc.finish()
        out.flush()
    }

    /** Plain size of one encrypted piece. */
    private const val CHUNK = 1 shl 20

    /** Additional data of piece [i]: its number and whether it is the last one, so pieces can't be swapped or cut off. */
    private fun aad(i: Long, last: Boolean) = java.nio.ByteBuffer.allocate(9).putLong(i).put(if (last) 1 else 0).array()

    /** Encrypts everything written into pieces: last flag (1) | length (4) | iv (12) | ciphertext+tag. */
    private class ChunkOut(private val out: OutputStream, private val key: javax.crypto.spec.SecretKeySpec) : OutputStream() {
        private val buf = ByteArray(CHUNK)
        private var n = 0
        private var index = 0L
        private var done = false
        override fun write(b: Int) { if (n == buf.size) emit(false); buf[n++] = b.toByte() }
        override fun write(b: ByteArray, off: Int, len: Int) {
            var o = off; var l = len
            while (l > 0) {
                if (n == buf.size) emit(false)
                val k = minOf(l, buf.size - n)
                System.arraycopy(b, o, buf, n, k); n += k; o += k; l -= k
            }
        }
        private fun emit(last: Boolean) {
            val iv = ByteArray(12).also { java.security.SecureRandom().nextBytes(it) }
            val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            c.init(javax.crypto.Cipher.ENCRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
            c.updateAAD(aad(index++, last))
            val ct = c.doFinal(buf, 0, n)
            out.write(if (last) 1 else 0)
            out.write(java.nio.ByteBuffer.allocate(4).putInt(ct.size).array())
            out.write(iv); out.write(ct)
            n = 0
        }
        /** Writes the last piece (also when empty). The ZIP stream on top must be finished first. */
        fun finish() { if (!done) { done = true; emit(true) } }
        override fun flush() { out.flush() }
        override fun close() { finish() }
    }

    /** Reads what [ChunkOut] wrote. The first piece that doesn't open means a wrong password. */
    private class ChunkIn(private val input: InputStream, private val key: javax.crypto.spec.SecretKeySpec) : InputStream() {
        private var cur = ByteArray(0)
        private var pos = 0
        private var index = 0L
        private var ended = false
        private fun readFully(b: ByteArray) {
            var got = 0
            while (got < b.size) { val r = input.read(b, got, b.size - got); if (r < 0) throw IllegalStateException("Die Sicherung ist unvollständig"); got += r }
        }
        private fun next(): Boolean {
            if (ended) return false
            val flag = input.read()
            if (flag < 0) throw IllegalStateException("Die Sicherung ist unvollständig")
            val lenB = ByteArray(4).also { readFully(it) }
            val len = java.nio.ByteBuffer.wrap(lenB).int
            if (len < 16 || len > CHUNK + 16) throw IllegalStateException("Die Sicherung ist beschädigt")
            val iv = ByteArray(12).also { readFully(it) }
            val ct = ByteArray(len).also { readFully(it) }
            val first = index == 0L
            cur = runCatching {
                val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
                c.init(javax.crypto.Cipher.DECRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
                c.updateAAD(aad(index, flag == 1))
                c.doFinal(ct)
            }.getOrElse { if (first) throw NeedPassword() else throw IllegalStateException("Die Sicherung ist beschädigt") }
            index++; pos = 0
            if (flag == 1) ended = true
            return true
        }
        override fun read(): Int {
            while (pos >= cur.size) if (!next()) return -1
            return cur[pos++].toInt() and 0xFF
        }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (pos >= cur.size) if (!next()) return -1
            val k = minOf(len, cur.size - pos)
            System.arraycopy(cur, pos, b, off, k); pos += k
            return k
        }
    }

    private fun zip(out: OutputStream, json: String, versions: String?, settings: String?, images: List<File>,
                    extras: Map<String, String>, tresor: List<File>, pics: List<Pair<String, File>>, sound: List<File>) {
        val z = ZipOutputStream(out)
        z.putNextEntry(ZipEntry(DATA)); z.write(json.toByteArray()); z.closeEntry()
        if (versions != null) { z.putNextEntry(ZipEntry(VERSIONS)); z.write(versions.toByteArray()); z.closeEntry() }
        if (settings != null) { z.putNextEntry(ZipEntry(SETTINGS)); z.write(settings.toByteArray()); z.closeEntry() }
        images.forEach { f ->
            z.putNextEntry(ZipEntry(IMAGES + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
        }
        pics.forEach { (n, f) -> z.putNextEntry(ZipEntry(PICS + n)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
        extras.forEach { (n, text) -> z.putNextEntry(ZipEntry(EXTRA + n)); z.write(text.toByteArray()); z.closeEntry() }
        // sound is packed already
        if (sound.isNotEmpty()) {
            z.setLevel(java.util.zip.Deflater.NO_COMPRESSION)
            sound.forEach { f -> z.putNextEntry(ZipEntry(SOUND + f.name).apply { time = f.lastModified() }); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
            z.setLevel(java.util.zip.Deflater.DEFAULT_COMPRESSION)
        }
        // the Tresor is encrypted already: stored without packing, which would only cost time
        if (tresor.isNotEmpty()) {
            z.setLevel(java.util.zip.Deflater.NO_COMPRESSION)
            tresor.forEach { f -> z.putNextEntry(ZipEntry(TRESOR + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
            z.setLevel(java.util.zip.Deflater.DEFAULT_COMPRESSION)
        }
        // scan pages for "Scan bearbeiten" (p6 item 11)
        runCatching { com.multiapp.data.scan.ScanStore.toZip(z) }
        z.finish()
        z.flush()
    }

    /**
     * Reads a backup piece by piece (also very large cloud backups with folders): only the app data is kept in memory,
     * photos are unpacked into the cache. Throws [NeedPassword] for a protected backup without (or with a wrong) [pw].
     */
    fun read(ctx: Context, uri: Uri, pw: String? = null): Content {
        val stage = File(workDir(ctx), "restore").apply { deleteRecursively(); mkdirs() }
        val ins = ctx.contentResolver.openInputStream(uri) ?: throw IllegalStateException("Datei nicht lesbar")
        return ins.use { parse(it, pw, stage) }
    }

    /** Name of the app data inside a cloud backup ZIP that also holds folders. */
    const val NESTED = "Multi-App-Sicherung.zip"

    /**
     * Reads a backup from [input] (which is not closed). Photos are written to [stage]/images when [stage] is given,
     * otherwise skipped. Folder files of a cloud backup ("Dateien/…") are skipped without keeping them.
     */
    fun parse(input: InputStream, pw: String?, stage: File?): Content {
        val b = BufferedInputStream(input, 64 * 1024)
        b.mark(MAGIC.size + 1)
        val head = ByteArray(MAGIC.size)
        var got = 0
        while (got < head.size) { val r = b.read(head, got, head.size - got); if (r < 0) break; got += r }
        val zipIn: InputStream = if (got == head.size && head.contentEquals(MAGIC2)) {
            if (pw.isNullOrEmpty()) throw NeedPassword()
            val salt = ByteArray(16)
            var s = 0
            while (s < salt.size) { val r = b.read(salt, s, salt.size - s); if (r < 0) throw IllegalStateException("Die Sicherung ist unvollständig"); s += r }
            ChunkIn(b, Crypto.key(pw, salt))
        } else if (got == head.size && head.contentEquals(MAGIC)) {
            if (pw.isNullOrEmpty()) throw NeedPassword()
            val raw = readLimited(b, MAX_ENCRYPTED)
            java.io.ByteArrayInputStream(Crypto.decrypt(pw, raw) ?: throw NeedPassword())
        } else { b.reset(); b }
        var json: String? = null
        var versions: String? = null
        var settings: String? = null
        var nested: Content? = null
        val extras = LinkedHashMap<String, String>()
        var tresorDir: File? = null
        var picDir: File? = null
        var soundDir: File? = null
        val imgDir = stage?.let { File(it, "images").apply { mkdirs() } }
        val z = ZipInputStream(zipIn)
        while (true) {
            val e = z.nextEntry ?: break
            when {
                e.name == DATA -> json = z.readBytes().toString(Charsets.UTF_8)
                e.name == VERSIONS -> versions = z.readBytes().toString(Charsets.UTF_8)
                e.name == SETTINGS -> settings = z.readBytes().toString(Charsets.UTF_8)
                e.name == NESTED && json == null && nested == null -> nested = parse(KeepOpen(z), pw, stage)
                e.name.startsWith(com.multiapp.data.scan.ScanStore.ZIP) && !e.isDirectory && stage != null ->
                    com.multiapp.data.scan.ScanStore.fromZip(z, e.name, stage)
                e.name.startsWith(EXTRA) && !e.isDirectory -> {
                    val n = e.name.removePrefix(EXTRA)
                    if (n in EXTRAS || n in PRIVATE_EXTRAS || n == QR_HISTORY || n == PhoneCal.FILE) extras[n] = z.readBytes().toString(Charsets.UTF_8)
                }
                e.name.startsWith(PICS) && !e.isDirectory && stage != null -> {
                    val n = e.name.removePrefix(PICS)
                    if (PIC.matches(n) && ".." !in n) {
                        val f = File(picDir ?: File(stage, "pics").also { picDir = it }, n)
                        f.parentFile?.mkdirs()
                        FileOutputStream(f).use { z.copyTo(it) }
                    }
                }
                e.name.startsWith(SOUND) && !e.isDirectory && stage != null -> {
                    val n = e.name.removePrefix(SOUND)
                    if ('/' !in n && '\\' !in n && Recordings.isSound(n)) {
                        val f = File(soundDir ?: File(stage, "recordings").apply { mkdirs() }.also { soundDir = it }, n)
                        FileOutputStream(f).use { z.copyTo(it) }
                        if (e.time > 0) f.setLastModified(e.time)
                    }
                }
                e.name.startsWith(TRESOR) && !e.isDirectory && stage != null -> {
                    val n = e.name.removePrefix(TRESOR)
                    if (n.isNotEmpty() && !n.contains('/') && !n.contains("..")) {
                        val d = tresorDir ?: File(stage, "tresor").apply { deleteRecursively(); mkdirs() }.also { tresorDir = it }
                        FileOutputStream(File(d, n)).use { z.copyTo(it) }
                    }
                }
                e.name.startsWith(IMAGES) && !e.isDirectory && imgDir != null -> {
                    val name = File(e.name).name
                    if (name.isNotEmpty() && name != "." && name != "..") FileOutputStream(File(imgDir, name)).use { z.copyTo(it) }
                }
            }
        }
        if (json == null) nested?.let { return it }
        return Content(json ?: throw IllegalStateException("Das ist keine Multi-App-Sicherung"), versions, settings, imgDir, extras, tresorDir, picDir, soundDir)
    }

    private fun readLimited(i: InputStream, max: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val r = i.read(buf)
            if (r < 0) break
            total += r
            if (total > max) throw IllegalStateException("Die Sicherung ist zu groß")
            out.write(buf, 0, r)
        }
        return out.toByteArray()
    }

    /** Reading a ZIP inside a ZIP must not close the outer one. */
    private class KeepOpen(i: InputStream) : FilterInputStream(i) { override fun close() {} }

    /**
     * Puts a read backup in place: photos, then app data, note history and phone settings. Says how many
     * entries of the app data could not be read (0 = all) and what became of the Tresor.
     */
    suspend fun apply(ctx: Context, c: Content, replaceTresor: Boolean = true): Applied {
        var tresor: Safe.Import? = null
        withContext(Dispatchers.IO) {
            // own covers and the signature: before the lists that name them; what is on the phone already stays
            c.pics?.walkTopDown()?.filter { it.isFile }?.forEach { f ->
                val to = File(ctx.filesDir, f.relativeTo(c.pics).path)
                if (!to.exists()) runCatching { to.parentFile?.mkdirs(); SafeFile.copy(f, to) }
            }
            c.sound?.let { d -> runCatching { Recordings.putBack(ctx, d.listFiles().orEmpty().toList()) }; d.deleteRecursively() }
            // extra files: merged into the phone's ones (what is on the phone stays, p17 2A), then read again
            c.extras.forEach { (n, text) -> if (n != PhoneCal.FILE) runCatching { mergeExtra(ctx, n, text) } }
            if (c.extras.isNotEmpty()) reloadExtras(ctx, c.extras.keys)
            // the Tresor (p17 1A): into an empty one always, over one with files only when the person said so;
            // the old one stays aside until the new one was opened once
            c.tresor?.let { t ->
                if (Safe.fileCount(ctx) == 0 || replaceTresor) tresor = runCatching { Safe.install(ctx, t, keepOld = Safe.fileCount(ctx) > 0) }.getOrDefault(Safe.Import.INCOMPLETE)
                t.deleteRecursively()
            }
            val dir = File(ctx.filesDir, "images").apply { mkdirs() }
            c.images?.listFiles()?.forEach { f ->
                val d = File(dir, f.name)
                if (!f.renameTo(d)) { f.copyTo(d, overwrite = true); f.delete() }
            }
            c.images?.parentFile?.let { runCatching { com.multiapp.data.scan.ScanStore.restore(ctx, it) } }
            // event attachments find their events by identity, not by this phone's numbers (p17 6A)
            if (File(ctx.filesDir, "images").listFiles()?.any { it.name.startsWith(Attachments.PREFIX) } == true) Attachments.markRestored(ctx)
        }
        val result = withContext(Dispatchers.Main) {
            val bad = Store.restore(c.json)
            c.versions?.let { NoteVersions.restore(ctx, it) }
            c.settings?.let { DeviceSettings.apply(ctx, it) }
            if (QR_HISTORY in c.extras) runCatching { QrScanner.reloadHistory(ctx) }
            Reminders.rescheduleAll(ctx)
            // the person says in which calendar the copies go, or that they aren't needed
            c.extras[PhoneCal.FILE]?.let { t -> PhoneCal.waiting = PhoneCal.read(t).ifEmpty { null } }
            bad
        }
        // the calendar of a new phone may still be syncing: whatever isn't found now is tried again at each start
        withContext(Dispatchers.IO) { runCatching { Attachments.remap(ctx) } }
        return Applied(result, tresor)
    }

    /** [bad]: entries that could not be read. [tresor]: null = none taken over, OK, or why it is not there. */
    class Applied(val bad: Int, val tresor: Safe.Import?)

    /** The covers lie in this phone's own folder, whatever the path was on the old one (another user, a second profile). */
    fun herePaths(json: String, filesDir: String): String =
        json.replace(Regex("\"[^\"]*?/(libcovers|audiocovers)(\\\\?/)")) { m -> "\"" + filesDir.replace("/", m.groupValues[2]) + m.groupValues[2] + m.groupValues[1] + m.groupValues[2] }

    /** Merges one extra file of a backup into the phone's file. */
    private fun mergeExtra(ctx: Context, name: String, raw: String) {
        val text = if (name == "library.json" || name == "audio.json") herePaths(raw, ctx.filesDir.absolutePath) else raw
        if (name == QR_HISTORY) {
            val p = ctx.getSharedPreferences("qr", Context.MODE_PRIVATE)
            p.edit().putString("history", JsonMerge.mergeText(p.getString("history", null), text)).commit()
            return
        }
        val f = File(ctx.filesDir, name)
        val phone = if (f.isFile) runCatching { f.readText() }.getOrNull() else null
        // the music queue is one state, not a list of things: only taken when the phone has none
        val merged = when (name) {
            "music_last.json" -> phone ?: text
            // the face groups are one state: only taken when the phone has none
            Faces.FILE -> phone ?: text
            // subscriptions get their own numbers (re-check 8A)
            CalSubs.FILE -> CalSubs.mergeText(phone, text)
            else -> JsonMerge.mergeText(phone, text)
        }
        SideFiles.write(f, merged)
    }

    /** Lets the parts that keep these files in memory read them again. */
    private fun reloadExtras(ctx: Context, names: Set<String>) {
        if ("library.json" in names) runCatching { Library.reload(ctx) }
        if ("reading.json" in names) runCatching { Reading.reload(ctx) }
        if ("audio.json" in names) runCatching { AudioLib.reload(ctx) }
        if ("docs.json" in names) runCatching { Docs.reload(ctx) }
        if ("opened.json" in names) runCatching { Opened.reload(ctx) }
        if (Links.FILE in names) runCatching { Links.reload(ctx) }
        if (Tidy.FILE in names) runCatching { Tidy.reload(ctx) }
        if (TaskMore.FILE in names) runCatching { TaskMore.reload(ctx) }
        // re-check 3A: these keep their file in memory too
        if (NoteExtras.FILE in names) runCatching { NoteExtras.load(ctx) }
        if (CalSubs.FILE in names) runCatching { CalSubs.reload(ctx) }
        if (OwnDates.FILE in names) runCatching { OwnDates.reload(ctx) }
        if (PhotoMore.FILE in names) runCatching { PhotoMore.reload(ctx) }
        if (RecTexts.FILE in names) runCatching { RecTexts.reload() }
        if (Expenses.FILE in names) runCatching { Expenses.reload(ctx) }
        if (Triggers.FILE in names) runCatching { Triggers.reload(ctx) }
        if (Cards.FILE in names) runCatching { Cards.reload(ctx) }
        if (com.multiapp.data.cut.Stickers.FILE in names) runCatching { com.multiapp.data.cut.Stickers.reload(ctx) }
        if (Podcasts.FILE in names) runCatching { Podcasts.reload(ctx) }
        if (com.multiapp.data.net.BookServers.FILE in names) runCatching { com.multiapp.data.net.BookServers.reload(ctx) }
        if (Faces.FILE in names) runCatching { Faces.reload(ctx) }
    }
}
