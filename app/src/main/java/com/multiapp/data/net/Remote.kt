package com.multiapp.data.net

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.mssmb2.SMBApiException
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.SftpProgressMonitor
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.io.OutputStream
import java.net.URI
import java.util.EnumSet
import java.util.concurrent.TimeUnit

data class RFile(val name: String, val path: String, val dir: Boolean, val size: Long, val time: Long)

/** One open connection to a server. All calls block: use them on a background thread. */
interface Remote : AutoCloseable {
    /** folder shown first */
    val home: String
    fun list(path: String): List<RFile>
    fun download(path: String, out: OutputStream, progress: (Long) -> Unit)
    /** Reads [path] from byte [from] on; close it before the next call. */
    fun openAt(path: String, from: Long): InputStream
    /** false once a half-read file left the connection in an unclear state */
    val reusable: Boolean get() = true
    /** [size] in bytes when known (-1 = unknown) */
    fun upload(input: InputStream, path: String, size: Long = -1, progress: (Long) -> Unit)
    fun mkdir(path: String)
    fun delete(f: RFile)
    /** Renames a file in the same folder; the target name must not exist yet. */
    fun rename(from: String, to: String)
    /** the server's files travel encrypted (shown for Windows shares, which can do both) */
    val encrypted: Boolean get() = false
    /** „Bild.jpg“ and „bild.JPG“ are the same file there (Windows shares) */
    val ignoreCase: Boolean get() = false

    companion object {
        /**
         * Connects; for SFTP the returned conf may carry the newly seen host key to save. An SFTP server without a
         * saved key throws [NewHostKey] (before the password is sent) unless [acceptNew] (scheduled backups learn the key).
         */
        fun open(c: ServerConf, pw: String, acceptNew: Boolean = false): Pair<Remote, ServerConf> = when (c.proto) {
            Proto.SFTP -> SftpRemote.connect(c, pw, acceptNew)
            Proto.FTP -> FtpRemote(c, pw) to c
            Proto.SMB -> SmbRemote(c, pw) to c
            Proto.WEBDAV -> DavRemote(c, pw) to c
        }

        fun join(dir: String, name: String) = (if (dir.endsWith("/")) dir else "$dir/") + name
        fun parent(p: String): String = p.trimEnd('/').substringBeforeLast('/', "").ifEmpty { "/" }
    }
}

private class CountingOut(val o: OutputStream, val cb: (Long) -> Unit) : OutputStream() {
    var n = 0L
    override fun write(b: Int) { o.write(b); n++; cb(n) }
    override fun write(b: ByteArray, off: Int, len: Int) { o.write(b, off, len); n += len; cb(n) }
    override fun flush() = o.flush()
    override fun close() = o.close()
}

private class CountingIn(val i: InputStream, val cb: (Long) -> Unit) : InputStream() {
    var n = 0L
    override fun read(): Int = i.read().also { if (it >= 0) { n++; cb(n) } }
    override fun read(b: ByteArray, off: Int, len: Int): Int = i.read(b, off, len).also { if (it > 0) { n += it; cb(n) } }
    override fun close() = i.close()
}

// ---------------- SFTP (Raspberry Pi, Linux, NAS with SSH) ----------------
class SftpRemote private constructor(private val session: com.jcraft.jsch.Session, private val ch: ChannelSftp, start: String) : Remote {
    override val home: String = start.ifBlank { runCatching { ch.pwd() }.getOrDefault("/") }

    companion object {
        fun connect(c: ServerConf, pw: String, acceptNew: Boolean = false): Pair<Remote, ServerConf> {
            val jsch = JSch()
            // Trust on first use, checked during the handshake, i.e. before the password is sent:
            // a known server must show the saved key, an unknown one is first shown to the person.
            val keys = PinnedKey(jsch, c.hostKey, acceptNew)
            jsch.hostKeyRepository = keys
            val s = jsch.getSession(c.user, c.host, c.port)
            s.setPassword(pw)
            s.setConfig("StrictHostKeyChecking", "yes")
            s.setConfig("PreferredAuthentications", "password,keyboard-interactive")
            // a server that goes away without a word: give up after about a minute instead of waiting for ever
            s.serverAliveInterval = 20_000
            s.serverAliveCountMax = 3
            try {
                s.connect(15000)
            } catch (e: com.jcraft.jsch.JSchException) {
                runCatching { s.disconnect() }
                val seen = keys.seen
                when {
                    seen != null && c.hostKey == null && !acceptNew -> throw NewHostKey(seen)
                    seen != null && c.hostKey != null && seen != c.hostKey ->
                        error("Der Schlüssel des Servers hat sich geändert. Wenn das Gerät neu aufgesetzt wurde, Verbindung löschen und neu anlegen.")
                    else -> throw e
                }
            }
            val fp = keys.seen ?: s.hostKey.getFingerPrint(jsch)
            val ch = s.openChannel("sftp") as ChannelSftp
            ch.connect(15000)
            return SftpRemote(s, ch, c.start) to c.copy(hostKey = fp)
        }
    }

    override fun list(path: String): List<RFile> {
        @Suppress("UNCHECKED_CAST")
        val v = ch.ls(path) as java.util.Vector<ChannelSftp.LsEntry>
        return v.filter { it.filename != "." && it.filename != ".." }.map {
            RFile(it.filename, Remote.join(path, it.filename), it.attrs.isDir, it.attrs.size, it.attrs.mTime * 1000L)
        }
    }

    private fun mon(cb: (Long) -> Unit) = object : SftpProgressMonitor {
        var n = 0L
        override fun init(op: Int, src: String?, dest: String?, max: Long) {}
        override fun count(c: Long): Boolean { n += c; cb(n); return true }
        override fun end() {}
    }

    override fun download(path: String, out: OutputStream, progress: (Long) -> Unit) = ch.get(path, out, mon(progress))
    override fun openAt(path: String, from: Long): InputStream = ch.get(path, null as SftpProgressMonitor?, from)
    // JSch still has answers under way after an early end
    override val reusable get() = session.isConnected && ch.isConnected
    override fun upload(input: InputStream, path: String, size: Long, progress: (Long) -> Unit) = ch.put(input, path, mon(progress))
    override fun mkdir(path: String) = ch.mkdir(path)
    override fun delete(f: RFile) { if (f.dir) ch.rmdir(f.path) else ch.rm(f.path) }
    override fun rename(from: String, to: String) = ch.rename(from, to)
    override fun close() { runCatching { ch.disconnect() }; runCatching { session.disconnect() } }
}

/** First connection to an SFTP server: [fingerprint] must be confirmed before the password is sent. */
class NewHostKey(val fingerprint: String) : Exception("Neuer Server – Fingerabdruck prüfen")

/** Accepts only the saved key of the server (or, with [acceptNew], a server without one); remembers the key it saw. */
private class PinnedKey(private val jsch: JSch, private val pinned: String?, private val acceptNew: Boolean) : com.jcraft.jsch.HostKeyRepository {
    @Volatile var seen: String? = null

    override fun check(host: String?, key: ByteArray?): Int {
        val fp = runCatching { com.jcraft.jsch.HostKey(host, key).getFingerPrint(jsch) }.getOrNull() ?: return com.jcraft.jsch.HostKeyRepository.CHANGED
        seen = fp
        return when {
            pinned == null -> if (acceptNew) com.jcraft.jsch.HostKeyRepository.OK else com.jcraft.jsch.HostKeyRepository.NOT_INCLUDED
            pinned == fp -> com.jcraft.jsch.HostKeyRepository.OK
            else -> com.jcraft.jsch.HostKeyRepository.CHANGED
        }
    }
    override fun add(hostkey: com.jcraft.jsch.HostKey?, ui: com.jcraft.jsch.UserInfo?) {}
    override fun remove(host: String?, type: String?) {}
    override fun remove(host: String?, type: String?, key: ByteArray?) {}
    override fun getKnownHostsRepositoryID(): String = "multiapp"
    override fun getHostKey(): Array<com.jcraft.jsch.HostKey> = emptyArray()
    override fun getHostKey(host: String?, type: String?): Array<com.jcraft.jsch.HostKey> = emptyArray()
}

// ---------------- FTP ----------------
class FtpRemote(c: ServerConf, pw: String) : Remote {
    private val ftp = FTPClient().apply {
        controlEncoding = "UTF-8"
        connectTimeout = 15000
        connect(c.host, c.port)
        // Wi-Fi gone in the middle: give up after a minute instead of waiting for ever
        soTimeout = 60_000
        setDataTimeout(java.time.Duration.ofSeconds(60))
        setControlKeepAliveTimeout(java.time.Duration.ofSeconds(30))
        if (!login(c.user.ifBlank { "anonymous" }, pw)) { runCatching { disconnect() }; error("Anmeldung abgelehnt") }
        enterLocalPassiveMode()
        setFileType(FTP.BINARY_FILE_TYPE)
    }
    override val home: String = c.start.ifBlank { ftp.printWorkingDirectory() ?: "/" }

    override fun list(path: String) = ftp.listFiles(path).filter { it.name != "." && it.name != ".." }.map {
        RFile(it.name, Remote.join(path, it.name), it.isDirectory, it.size, it.timestamp?.timeInMillis ?: 0)
    }
    override fun download(path: String, out: OutputStream, progress: (Long) -> Unit) {
        if (!ftp.retrieveFile(path, CountingOut(out, progress))) error(ftp.replyString.trim())
    }
    override fun openAt(path: String, from: Long): InputStream {
        // a transfer that is stopped half-way leaves the answers of the server out of step: one connection for each read
        reusable = false
        ftp.restartOffset = from
        return ftp.retrieveFileStream(path) ?: error(ftp.replyString.trim())
    }
    override var reusable = true
        private set
    override fun upload(input: InputStream, path: String, size: Long, progress: (Long) -> Unit) {
        if (!ftp.storeFile(path, CountingIn(input, progress))) error(ftp.replyString.trim())
    }
    override fun mkdir(path: String) { if (!ftp.makeDirectory(path)) error(ftp.replyString.trim()) }
    override fun delete(f: RFile) { if (!(if (f.dir) ftp.removeDirectory(f.path) else ftp.deleteFile(f.path))) error(ftp.replyString.trim()) }
    override fun rename(from: String, to: String) { if (!ftp.rename(from, to)) error(ftp.replyString.trim()) }
    override fun close() { runCatching { ftp.logout() }; runCatching { ftp.disconnect() } }
}

// ---------------- SMB (Windows shares, FRITZ!NAS, Synology, Samba on a Pi) ----------------
class SmbRemote(c: ServerConf, pw: String) : Remote {
    /**
     * Encrypted whenever the server can (SMB 3; quality 8 A+B), which also opens servers that insist on it; older servers and guests
     * go on without. And never a kept list: smbj would keep folder lists, so a deleted file could still be shown (quality 6A).
     */
    private var client = newClient(encrypt = true)
    private val conn: Connection
    private val session: Session
    init {
        val (a, b) = try { login(c, pw) } catch (e: Exception) {
            runCatching { client.close() }
            // the server answered but can't agree on a cipher: once more without. A refused login or no answer stays an error.
            if (e is SMBApiException || e.cause is SMBApiException || e is java.io.IOException) throw e
            client = newClient(encrypt = false)
            try { login(c, pw) } catch (x: Exception) { runCatching { client.close() }; throw x }
        }
        conn = a; session = b
    }
    private fun newClient(encrypt: Boolean) = SMBClient(SmbConfig.builder().withEncryptData(encrypt).withDirectoryLeasingEnabled(false).build())
    private fun login(c: ServerConf, pw: String): Pair<Connection, Session> {
        val n = client.connect(c.host, c.port)
        return n to n.authenticate(
            if (c.user.isBlank()) AuthenticationContext.anonymous()
            else AuthenticationContext(c.user.substringAfter('\\'), pw.toCharArray(), c.user.substringBefore('\\', "")),
        )
    }
    override val encrypted: Boolean = runCatching { session.shouldEncryptData() }.getOrDefault(false)
    private val share: DiskShare = session.connectShare(c.share.ifBlank { error("Bitte eine Freigabe angeben") }) as DiskShare
    override val home: String = c.start.ifBlank { "/" }
    override val ignoreCase get() = true

    private fun p(path: String) = path.trim('/').replace('/', '\\')

    override fun list(path: String) = share.list(p(path)).filter { it.fileName != "." && it.fileName != ".." }.map {
        RFile(it.fileName, Remote.join(path, it.fileName), it.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value != 0L,
            it.endOfFile, it.lastWriteTime.toEpochMillis())
    }
    override fun download(path: String, out: OutputStream, progress: (Long) -> Unit) {
        share.openFile(p(path), EnumSet.of(AccessMask.GENERIC_READ), null, SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null).use { f ->
            f.inputStream.use { it.copyTo(CountingOut(out, progress), 1 shl 16) }
        }
    }
    override fun openAt(path: String, from: Long): InputStream {
        val f = share.openFile(p(path), EnumSet.of(AccessMask.GENERIC_READ), null, SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null)
        return object : InputStream() {
            var at = from
            override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 255 }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (len == 0) return 0
                val n = f.read(b, at, off, len)
                if (n <= 0) return -1
                at += n
                return n
            }
            override fun close() = f.close()
        }
    }
    override val reusable get() = conn.isConnected
    override fun upload(input: InputStream, path: String, size: Long, progress: (Long) -> Unit) {
        share.openFile(p(path), EnumSet.of(AccessMask.GENERIC_WRITE), null, SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OVERWRITE_IF, null).use { f ->
            f.outputStream.use { o -> CountingIn(input, progress).copyTo(o, 1 shl 16) }
        }
    }
    override fun mkdir(path: String) = share.mkdir(p(path))
    override fun delete(f: RFile) { if (f.dir) share.rmdir(p(f.path), true) else share.rm(p(f.path)) }
    override fun rename(from: String, to: String) {
        share.open(p(from), EnumSet.of(AccessMask.DELETE, AccessMask.GENERIC_READ), null, SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null)
            .use { it.rename(p(to)) }
    }
    override fun close() { runCatching { share.close() }; runCatching { session.close() }; runCatching { conn.close() }; runCatching { client.close() } }
}

// ---------------- WebDAV (Nextcloud, ownCloud, NAS) ----------------
class DavRemote(c: ServerConf, pw: String) : Remote {
    private val base = c.host.trimEnd('/').let { if (it.startsWith("http")) it else "https://$it" }
    private val basePath = URI(base).rawPath.trimEnd('/')
    init {
        // http:// sends the password readable: only inside the home network (picked 17B)
        if (base.startsWith("http://", ignoreCase = true) && !LocalNet.isLocalHost(URI(base).host))
            error("Außerhalb deines Heimnetzes nur mit https://. Über http:// wäre das Passwort unterwegs lesbar.")
    }
    private val auth = Credentials.basic(c.user, pw)
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    override val home: String = c.start.ifBlank { "/" }

    private fun url(path: String) = base + path.split('/').joinToString("/") { android.net.Uri.encode(it) }
    private fun req(path: String) = Request.Builder().url(url(path)).header("Authorization", auth)

    init { list(home) } // fails early on wrong password or URL

    override fun list(path: String): List<RFile> {
        val body = """<?xml version="1.0"?><d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/><d:getcontentlength/><d:getlastmodified/></d:prop></d:propfind>"""
        val r = http.newCall(req(if (path.endsWith("/")) path else "$path/").header("Depth", "1")
            .method("PROPFIND", body.toRequestBody("application/xml".toMediaType())).build()).execute()
        r.use {
            if (!it.isSuccessful) error("Server antwortet ${it.code}")
            val x = android.util.Xml.newPullParser()
            x.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            x.setInput(it.body!!.charStream())
            val out = mutableListOf<RFile>()
            var href = ""; var dir = false; var size = 0L; var time = 0L; var tag = ""
            while (x.next() != XmlPullParser.END_DOCUMENT) {
                when (x.eventType) {
                    XmlPullParser.START_TAG -> { tag = x.name; if (x.name == "response") { href = ""; dir = false; size = 0; time = 0 }; if (x.name == "collection") dir = true }
                    XmlPullParser.TEXT -> when (tag) {
                        "href" -> href += x.text.trim()
                        "getcontentlength" -> size = x.text.trim().toLongOrNull() ?: 0
                        "getlastmodified" -> time = runCatching { java.time.ZonedDateTime.parse(x.text.trim(), java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrDefault(0)
                    }
                    XmlPullParser.END_TAG -> {
                        tag = ""
                        if (x.name == "response") {
                            val hp = android.net.Uri.decode(URI(href).rawPath ?: href).removePrefix(android.net.Uri.decode(basePath)).trimEnd('/').ifEmpty { "/" }
                            if (hp.trimEnd('/') != path.trimEnd('/').ifEmpty { "/" } && hp != "/") out += RFile(hp.substringAfterLast('/'), hp, dir, size, time)
                        }
                    }
                }
            }
            return out
        }
    }

    override fun download(path: String, out: OutputStream, progress: (Long) -> Unit) {
        http.newCall(req(path).get().build()).execute().use { r ->
            if (!r.isSuccessful) error("Server antwortet ${r.code}")
            r.body!!.byteStream().copyTo(CountingOut(out, progress), 1 shl 16)
        }
    }

    override fun openAt(path: String, from: Long): InputStream {
        val r = http.newCall(req(path).get().apply { if (from > 0) header("Range", "bytes=$from-") }.build()).execute()
        if (!r.isSuccessful) { r.close(); error("Server antwortet ${r.code}") }
        val s = r.body!!.byteStream()
        // a server without „from there on“ sends everything: skip up to the place
        if (from > 0 && r.code != 206) {
            var left = from
            while (left > 0) { val n = s.skip(left); if (n <= 0) { if (s.read() < 0) { r.close(); error("Dateiende") }; left-- } else left -= n }
        }
        return object : java.io.FilterInputStream(s) { override fun close() { r.close() } }
    }

    override fun upload(input: InputStream, path: String, size: Long, progress: (Long) -> Unit) {
        val body = object : RequestBody() {
            override fun contentType() = "application/octet-stream".toMediaType()
            override fun contentLength() = size
            // the stream can only be read once: OkHttp must not send it a second time (that would arrive empty)
            override fun isOneShot() = true
            override fun writeTo(sink: BufferedSink) { CountingIn(input, progress).copyTo(sink.outputStream(), 1 shl 16) }
        }
        http.newCall(req(path).put(body).build()).execute().use { if (!it.isSuccessful) error("Server antwortet ${it.code}") }
    }

    override fun mkdir(path: String) { http.newCall(req(path).method("MKCOL", null).build()).execute().use { if (!it.isSuccessful) error("Server antwortet ${it.code}") } }
    override fun delete(f: RFile) { http.newCall(req(f.path).delete().build()).execute().use { if (!it.isSuccessful) error("Server antwortet ${it.code}") } }
    override fun rename(from: String, to: String) {
        http.newCall(req(from).header("Destination", url(to)).header("Overwrite", "F").method("MOVE", null).build()).execute()
            .use { if (!it.isSuccessful) error("Server antwortet ${it.code}") }
    }
    override fun close() {}
}
