package com.multiapp.data.net

import android.media.MediaDataSource
import android.net.Uri
import com.multiapp.data.Store
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Files on a server, opened directly (long-run 13A). Player, queue and playing place all work with [File]; a file on a
 * server is written as „/multiapp-server/<server id>/<path there>“, so it fits everywhere a path does. It never exists on
 * the phone: whoever plays it asks [uri] and reads through [RemoteRead].
 */
object RemoteFiles {
    private const val ROOT = "/multiapp-server/"
    const val SCHEME = "multiapp-server"

    /** Sizes as listed, so the player knows the length without asking again. */
    private val sizes = ConcurrentHashMap<String, Long>()
    /** Passwords typed for this run only (servers without a saved one). */
    private val typed = ConcurrentHashMap<Long, String>()

    fun fileOf(server: Long, f: RFile): File = File(ROOT + server + "/" + f.path.trimStart('/')).also { if (!f.dir) sizes[it.path] = f.size }
    fun isRemote(f: File) = f.path.startsWith(ROOT)
    fun remember(server: Long, pw: String) { typed[server] = pw }

    /** Server id and path there. */
    fun split(path: String): Pair<Long, String>? {
        if (!path.startsWith(ROOT)) return null
        val r = path.removePrefix(ROOT)
        val id = r.substringBefore('/').toLongOrNull() ?: return null
        return id to "/" + r.substringAfter('/', "")
    }

    fun uri(f: File): Uri = if (isRemote(f)) Uri.Builder().scheme(SCHEME).authority("s").path(f.path).build() else Uri.fromFile(f)

    fun serverName(f: File): String? = split(f.path)?.let { (id, _) -> Store.servers.firstOrNull { it.id == id }?.name }

    // ---------------------------------------------------------------- connections, kept for a minute for the next part

    private class Idle(val server: Long, val r: Remote, val since: Long)
    private val idle = ArrayList<Idle>()
    private val sweeper = Executors.newSingleThreadScheduledExecutor { Thread(it, "server-idle").apply { isDaemon = true } }

    private fun take(server: Long): Remote? = synchronized(idle) { idle.indexOfLast { it.server == server }.takeIf { it >= 0 }?.let { idle.removeAt(it).r } }

    private fun give(server: Long, r: Remote) {
        synchronized(idle) { idle += Idle(server, r, System.nanoTime()) }
        sweeper.schedule({
            val old = synchronized(idle) { idle.filter { System.nanoTime() - it.since > 55_000_000_000L }.also { idle.removeAll(it.toSet()) } }
            old.forEach { runCatching { it.r.close() } }
        }, 60, TimeUnit.SECONDS)
    }

    private fun connect(server: Long): Remote {
        val c = Store.servers.firstOrNull { it.id == server } ?: throw IOException("Diesen Server gibt es nicht mehr")
        val pw = Secret.open(c.pass).ifEmpty { typed[server].orEmpty() }
        return Remote.open(c, pw).first
    }

    /** One file being read from some place on; [close] keeps the connection for the next read when it is still good. */
    class Read(private val server: Long, private val remote: Remote, private val inp: InputStream, private val good: () -> Boolean) : InputStream() {
        private var bad = false
        private var done = false
        override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 255 }
        override fun read(b: ByteArray, off: Int, len: Int): Int = try { inp.read(b, off, len) } catch (e: Throwable) { bad = true; throw if (e is IOException) e else IOException(e) }
        override fun close() {
            if (done) return
            done = true
            if (runCatching { inp.close() }.isFailure) bad = true
            if (bad || !good()) runCatching { remote.close() } else give(server, remote)
        }
    }

    /** Opens [path] („/multiapp-server/…“) at [from]. Blocks: background thread. */
    fun open(path: String, from: Long): Read {
        val (id, p) = split(path) ?: throw IOException("Kein Server-Pfad")
        // a kept connection may have died in the meantime: then once more with a new one
        take(id)?.let { r ->
            runCatching { r.openAt(p, from) }.onSuccess { return Read(id, r, it) { r.reusable } }
            runCatching { r.close() }
        }
        val r = try { connect(id) } catch (e: Exception) { throw if (e is IOException) e else IOException(com.multiapp.data.ErrorText.of(e), e) }
        try { return Read(id, r, r.openAt(p, from)) { r.reusable } } catch (e: Throwable) { runCatching { r.close() }; throw if (e is IOException) e else IOException(e) }
    }

    /** Length of the file, asked once from the server when it isn't known; -1 = unknown. */
    fun size(path: String): Long {
        sizes[path]?.let { return it }
        val (id, p) = split(path) ?: return -1
        val r = take(id) ?: connect(id)
        return try {
            val s = r.list(Remote.parent(p)).firstOrNull { it.name == p.substringAfterLast('/') }?.size ?: -1
            give(id, r)
            if (s >= 0) sizes[path] = s
            s
        } catch (e: Throwable) { runCatching { r.close() }; -1 }
    }

    /** For Android's own readers (a picture out of a film). */
    class Media(private val path: String) : MediaDataSource() {
        private val len: Long = RemoteFiles.size(path)
        private var at = -1L
        private var cur: Read? = null
        override fun getSize(): Long = len
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (size == 0) return 0
            if (len in 0..position) return -1
            if (cur == null || at != position) { cur?.close(); cur = open(path, position); at = position }
            val n = cur!!.read(buffer, offset, size)
            if (n > 0) at += n
            return n
        }
        override fun close() { cur?.close(); cur = null }
    }
}
