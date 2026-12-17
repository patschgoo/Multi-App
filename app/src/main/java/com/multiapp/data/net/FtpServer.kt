package com.multiapp.data.net

import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Small FTP server for "Zugriff vom PC": type ftp://<phone>:2121 into Windows Explorer or Finder.
 * One user with a random password, passive and active mode, files limited to [root].
 */
class FtpServer(private val root: File, private val user: String, private val pass: String, val port: Int = 2121) {
    private var server: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()
    @Volatile var clients = 0
        private set

    fun start() {
        val s = ServerSocket()
        s.reuseAddress = true
        s.bind(InetSocketAddress(port))
        server = s
        pool.execute {
            while (!s.isClosed) {
                val c = runCatching { s.accept() }.getOrNull() ?: break
                pool.execute { runCatching { Session(c).run() }; runCatching { c.close() } }
            }
        }
    }

    fun stop() { runCatching { server?.close() }; pool.shutdownNow() }

    private inner class Session(val sock: Socket) {
        val inp = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
        val out = OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8)
        var cwd = "/"
        var authed = false
        var userOk = false
        var pasv: ServerSocket? = null
        var active: InetSocketAddress? = null
        var renameFrom: File? = null
        var restart = 0L

        fun reply(s: String) { out.write(s + "\r\n"); out.flush() }

        fun resolve(arg: String?): File? {
            val a = arg?.trim().orEmpty()
            val virt = if (a.startsWith("/")) a else (if (cwd.endsWith("/")) cwd else "$cwd/") + a
            val f = File(root, virt).canonicalFile
            return if (f.path == root.canonicalPath || f.path.startsWith(root.canonicalPath + "/")) f else null
        }
        fun virt(f: File) = f.canonicalPath.removePrefix(root.canonicalPath).ifEmpty { "/" }

        fun data(): Socket {
            // Only the logged-in client may open the data connection (no hijacking from other devices).
            pasv?.let { p ->
                p.soTimeout = 20000
                try {
                    while (true) {
                        val c = p.accept()
                        if (c.inetAddress == sock.inetAddress) return c
                        runCatching { c.close() }
                    }
                } finally { runCatching { p.close() }; pasv = null }
            }
            active?.let { a -> return Socket().apply { connect(a, 10000) }.also { active = null } }
            error("no data connection")
        }

        fun run() {
            clients++
            try {
                reply("220 Multi-App FTP bereit")
                while (true) {
                    val line = inp.readLine() ?: break
                    val cmd = line.substringBefore(' ').uppercase(Locale.ROOT)
                    val arg = line.substringAfter(' ', "").ifEmpty { null }
                    if (!authed && cmd !in setOf("USER", "PASS", "QUIT", "FEAT", "SYST", "OPTS", "AUTH")) { reply("530 Bitte anmelden"); continue }
                    try {
                        if (!handle(cmd, arg)) break
                    } catch (e: Exception) { reply("550 ${e.message ?: "Fehler"}") }
                }
            } finally { clients--; runCatching { pasv?.close() } }
        }

        fun handle(cmd: String, arg: String?): Boolean {
            when (cmd) {
                "USER" -> { userOk = arg == user; reply("331 Passwort bitte") }
                "PASS" -> if (userOk && arg == pass) { authed = true; reply("230 Angemeldet") } else { Thread.sleep(800); reply("530 Falsches Passwort") }
                "AUTH" -> reply("502 Kein TLS")
                "SYST" -> reply("215 UNIX Type: L8")
                "FEAT" -> { reply("211-Features:"); listOf("UTF8", "SIZE", "MDTM", "PASV", "EPSV", "REST STREAM", "MLSD").forEach { reply(" $it") }; reply("211 End") }
                "OPTS", "TYPE", "MODE", "STRU", "ALLO" -> reply("200 OK")
                "NOOP" -> reply("200 OK")
                "PWD", "XPWD" -> reply("257 \"$cwd\"")
                "CWD", "XCWD" -> { val f = resolve(arg); if (f != null && f.isDirectory) { cwd = virt(f); reply("250 OK") } else reply("550 Ordner nicht gefunden") }
                "CDUP", "XCUP" -> { val f = resolve(".."); if (f != null) cwd = virt(f); reply("250 OK") }
                "PASV" -> {
                    val p = ServerSocket(0); pasv = p
                    val ip = (sock.localAddress as? java.net.Inet4Address ?: InetAddress.getByName("127.0.0.1")).hostAddress!!.replace('.', ',')
                    reply("227 Entering Passive Mode ($ip,${p.localPort / 256},${p.localPort % 256})")
                }
                "EPSV" -> { val p = ServerSocket(0); pasv = p; reply("229 Entering Extended Passive Mode (|||${p.localPort}|)") }
                "PORT" -> {
                    val n = arg?.split(',')?.mapNotNull { it.trim().toIntOrNull() } ?: emptyList()
                    val host = n.take(4).joinToString(".")
                    // Data may only go back to the client itself (blocks FTP bounce to other hosts).
                    if (n.size != 6 || runCatching { InetAddress.getByName(host) }.getOrNull() != sock.inetAddress) reply("500 PORT nur zur eigenen Adresse")
                    else { active = InetSocketAddress(host, n[4] * 256 + n[5]); reply("200 OK") }
                }
                "LIST", "NLST", "MLSD" -> {
                    val path = arg?.split(' ')?.lastOrNull { !it.startsWith("-") }
                    val dir = resolve(path) ?: return true.also { reply("550 Nicht gefunden") }
                    reply("150 Liste folgt")
                    data().use { d ->
                        val w = OutputStreamWriter(d.getOutputStream(), Charsets.UTF_8)
                        (dir.listFiles()?.toList() ?: listOf(dir)).forEach { f ->
                            w.write(when (cmd) { "NLST" -> f.name; "MLSD" -> mlsd(f); else -> unixLine(f) } + "\r\n")
                        }
                        w.flush()
                    }
                    reply("226 Fertig")
                }
                "REST" -> { restart = arg?.toLongOrNull() ?: 0; reply("350 OK") }
                "RETR" -> {
                    val f = resolve(arg)?.takeIf { it.isFile } ?: return true.also { reply("550 Datei nicht gefunden") }
                    reply("150 Sende ${f.name}")
                    data().use { d -> f.inputStream().use { i -> if (restart > 0) i.skip(restart); i.copyTo(d.getOutputStream(), 1 shl 16) } }
                    restart = 0
                    reply("226 Fertig")
                }
                "STOR", "APPE" -> {
                    val f = resolve(arg) ?: return true.also { reply("553 Nicht erlaubt") }
                    reply("150 Empfange ${f.name}")
                    data().use { d -> java.io.FileOutputStream(f, cmd == "APPE" || restart > 0).use { o -> d.getInputStream().copyTo(o, 1 shl 16) } }
                    restart = 0
                    android.media.MediaScannerConnection.scanFile(com.multiapp.data.Store.app, arrayOf(f.path), null, null)
                    reply("226 Gespeichert")
                }
                "DELE" -> reply(if (resolve(arg)?.takeIf { it.isFile }?.delete() == true) "250 Gelöscht" else "550 Nicht gelöscht")
                "MKD", "XMKD" -> { val f = resolve(arg); reply(if (f != null && f.mkdirs()) "257 \"${virt(f)}\" angelegt" else "550 Nicht angelegt") }
                "RMD", "XRMD" -> reply(if (resolve(arg)?.takeIf { it != root.canonicalFile }?.deleteRecursively() == true) "250 Gelöscht" else "550 Nicht gelöscht")
                "RNFR" -> { renameFrom = resolve(arg)?.takeIf { it.exists() }; reply(if (renameFrom != null) "350 OK" else "550 Nicht gefunden") }
                "RNTO" -> { val t = resolve(arg); reply(if (t != null && renameFrom?.renameTo(t) == true) "250 Umbenannt" else "550 Fehler"); renameFrom = null }
                "SIZE" -> { val f = resolve(arg); if (f != null && f.isFile) reply("213 ${f.length()}") else reply("550 Nicht gefunden") }
                "MDTM" -> { val f = resolve(arg); if (f != null && f.exists()) reply("213 " + mdtm.format(Date(f.lastModified()))) else reply("550 Nicht gefunden") }
                "ABOR" -> reply("226 OK")
                "QUIT" -> { reply("221 Tschüss"); return false }
                else -> reply("502 Nicht unterstützt")
            }
            return true
        }
    }

    private val mdtm = SimpleDateFormat("yyyyMMddHHmmss", Locale.ROOT).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
    private val recent = SimpleDateFormat("MMM dd HH:mm", Locale.ENGLISH)
    private val old = SimpleDateFormat("MMM dd  yyyy", Locale.ENGLISH)

    private fun unixLine(f: File): String {
        val t = f.lastModified()
        val date = if (System.currentTimeMillis() - t < 180L * 86_400_000) recent.format(Date(t)) else old.format(Date(t))
        return "%s 1 owner group %13d %s %s".format(Locale.ROOT, if (f.isDirectory) "drwxr-xr-x" else "-rw-r--r--", if (f.isDirectory) 0 else f.length(), date, f.name)
    }

    private fun mlsd(f: File) = "type=${if (f.isDirectory) "dir" else "file"};size=${f.length()};modify=${mdtm.format(Date(f.lastModified()))}; ${f.name}"
}
