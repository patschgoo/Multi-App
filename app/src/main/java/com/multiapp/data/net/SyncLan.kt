package com.multiapp.data.net

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.multiapp.data.Sync
import com.multiapp.data.SyncBox
import com.multiapp.data.SyncRoom
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Abgleich directly in the same Wi-Fi (long-run 14C). While the app is open it listens on a free port and tells the Wi-Fi
 * its random name; nothing else. A device that asks must prove it has the key of the Abgleich before it gets an answer:
 * every question is encrypted with it and holds the number this device just made up. The files themselves are the
 * same encrypted ones as on a server.
 */
object SyncLan {
    private const val TYPE = "_multiapp-ab._tcp."
    private const val HELLO = "MAB1"
    private const val MAX_FRAME = 4 shl 20
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pool = Executors.newFixedThreadPool(4)
    private val open = java.util.concurrent.atomic.AtomicInteger()

    private var server: ServerSocket? = null
    private var reg: NsdManager.RegistrationListener? = null
    private val name = "ma-" + Sync.random(5)
    private val port get() = server?.localPort ?: 0

    // ---- listening ----

    @Synchronized fun start(ctx: Context) {
        if (server != null || Sync.rooms.none { it.lan }) return
        val app = ctx.applicationContext
        val s = runCatching { ServerSocket(0) }.getOrNull() ?: return
        server = s
        Thread {
            while (!s.isClosed) {
                val c = try { s.accept() } catch (_: Exception) { break }
                // a handful at once is enough; more would only be someone knocking
                if (open.incrementAndGet() > 8) { open.decrementAndGet(); runCatching { c.close() }; continue }
                pool.execute { try { c.use { answer(app, it) } } catch (_: Exception) { } finally { open.decrementAndGet() } }
            }
        }.apply { isDaemon = true; name = "sync-lan" }.start()
        val nsd = app.getSystemService(NsdManager::class.java) ?: return
        val l = object : NsdManager.RegistrationListener {
            override fun onRegistrationFailed(i: NsdServiceInfo?, e: Int) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo?, e: Int) {}
            override fun onServiceRegistered(i: NsdServiceInfo?) {}
            override fun onServiceUnregistered(i: NsdServiceInfo?) {}
        }
        reg = l
        runCatching { nsd.registerService(NsdServiceInfo().apply { serviceName = this@SyncLan.name; serviceType = TYPE; port = s.localPort }, NsdManager.PROTOCOL_DNS_SD, l) }
            .onFailure { reg = null }
        appRef = app
    }
    private var appRef: Context? = null

    @Synchronized fun stop() {
        runCatching { server?.close() }; server = null
        val l = reg; reg = null
        if (l != null) runCatching { appRef?.getSystemService(NsdManager::class.java)?.unregisterService(l) }
    }

    /** A switch was changed while the app is open. */
    fun refresh(ctx: Context) { if (Sync.rooms.none { it.lan }) stop() else start(ctx) }

    // ---- the talk ----

    private fun seal(key: SecretKeySpec, o: JSONObject): ByteArray {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        return iv + Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv)); updateAAD(HELLO.toByteArray()) }.doFinal(o.toString().toByteArray())
    }

    private fun unseal(key: SecretKeySpec, b: ByteArray): JSONObject =
        JSONObject(String(Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, b, 0, 12)); updateAAD(HELLO.toByteArray()) }.doFinal(b, 12, b.size - 12)))

    private fun DataOutputStream.frame(b: ByteArray) { writeInt(b.size); write(b); flush() }
    private fun DataInputStream.frame(): ByteArray { val n = readInt(); if (n < 28 || n > MAX_FRAME) throw IOException("Unerwartete Antwort"); return ByteArray(n).also { readFully(it) } }

    private fun answer(ctx: Context, c: Socket) {
        c.soTimeout = 15_000
        val i = DataInputStream(c.getInputStream().buffered()); val o = DataOutputStream(c.getOutputStream().buffered())
        val head = ByteArray(HELLO.length + 16).also { i.readFully(it) }
        if (String(head, 0, HELLO.length) != HELLO) return
        val room = Sync.rooms.toList().firstOrNull { it.lan && it.id == String(head, HELLO.length, 16) } ?: return
        val key = Sync.keyOf(room) ?: return
        val nonce = Sync.random(16)
        o.write(nonce.toByteArray()); o.flush()
        var files: Map<String, () -> File>? = null
        var n = 0
        while (true) {
            val b = try { i.frame() } catch (_: java.io.EOFException) { return }
            val q = unseal(key, b)
            if (q.optString("n") != nonce || q.optInt("i") != n) return
            n++
            // „d“ tells an answer from a question, so neither can be sent back as the other
            val re = JSONObject().put("n", q.optString("m")).put("i", n - 1).put("d", 1)
            when (q.optString("c")) {
                "list" -> { files = kotlinx.coroutines.runBlocking { Sync.offer(ctx, room) }; o.frame(seal(key, re.put("l", JSONArray(files.keys.toList())))) }
                "get" -> {
                    val f = runCatching { files?.get(q.optString("f"))?.invoke() }.getOrNull()?.takeIf { it.isFile }
                    if (f == null) o.frame(seal(key, re.put("s", -1L))) else {
                        val size = f.length()
                        o.frame(seal(key, re.put("s", size)))
                        f.inputStream().use { x -> val buf = ByteArray(1 shl 16); var left = size; while (left > 0) { val r = x.read(buf, 0, minOf(buf.size.toLong(), left).toInt()); if (r < 0) throw IOException("Datei geändert"); o.write(buf, 0, r); left -= r } }
                        o.flush()
                    }
                }
                // „I have yours now, come and get mine“
                "pull" -> {
                    o.frame(seal(key, re))
                    val at = InetSocketAddress(c.inetAddress, q.optInt("p").coerceIn(1, 65535))
                    scope.launch { delay(300); runCatching { Peer(room, key, at, 0).use { Sync.run(ctx, room.id, by = it) } } }
                    return
                }
                else -> return
            }
        }
    }

    /** Another device, read like a folder. Closing it asks the other one to fetch from here too. */
    private class Peer(room: SyncRoom, private val key: SecretKeySpec, at: InetSocketAddress, private val back: Int) : SyncBox {
        private val s = Socket()
        private val i: DataInputStream
        private val o: DataOutputStream
        private val nonce: String
        private val mine = Sync.random(16)
        private var n = 0
        private var good = false
        override val readOnly get() = true

        init {
            try {
                s.connect(at, 4000); s.soTimeout = 20_000
                i = DataInputStream(s.getInputStream().buffered()); o = DataOutputStream(s.getOutputStream().buffered())
                o.write((HELLO + room.id).toByteArray()); o.flush()
                nonce = String(ByteArray(32).also { i.readFully(it) })
            } catch (e: Throwable) { runCatching { s.close() }; throw e }
        }

        private fun ask(q: JSONObject): JSONObject {
            o.frame(seal(key, q.put("n", nonce).put("m", mine).put("i", n)))
            val a = unseal(key, i.frame())
            if (a.optString("n") != mine || a.optInt("i") != n || a.optInt("d") != 1) throw IOException("Unerwartete Antwort")
            n++
            return a
        }

        override fun list(): List<SyncBox.Item> {
            val l = ask(JSONObject().put("c", "list")).getJSONArray("l")
            good = true
            return (0 until l.length()).map { SyncBox.Item(l.getString(it), 0L) }
        }

        override fun get(item: SyncBox.Item, to: File) {
            var left = ask(JSONObject().put("c", "get").put("f", item.name)).optLong("s", -1)
            if (left < 0) throw IOException("${item.name} nicht lesbar")
            to.outputStream().use { w -> val b = ByteArray(1 shl 16); while (left > 0) { val r = i.read(b, 0, minOf(b.size.toLong(), left).toInt()); if (r < 0) throw IOException("Verbindung abgebrochen"); w.write(b, 0, r); left -= r } }
        }

        override fun put(name: String, f: File) = Unit
        override fun delete(item: SyncBox.Item) = Unit
        override fun close() {
            if (good && back > 0) runCatching { ask(JSONObject().put("c", "pull").put("p", back)) }
            runCatching { s.close() }
        }
    }

    // ---- looking for others ----

    /** Devices of [room] that answer in this Wi-Fi within [ms]. */
    suspend fun peers(ctx: Context, room: SyncRoom, ms: Long): List<SyncBox> {
        val key = Sync.keyOf(room) ?: return emptyList()
        val here = port
        return find(ctx.applicationContext, ms).mapNotNull { at -> runCatching { Peer(room, key, at, here) as SyncBox }.getOrNull() }
    }

    @Suppress("DEPRECATION")
    private suspend fun find(ctx: Context, ms: Long): List<InetSocketAddress> {
        val nsd = ctx.getSystemService(NsdManager::class.java) ?: return emptyList()
        val seen = ConcurrentHashMap<String, NsdServiceInfo>()
        val l = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(t: String?, e: Int) {}
            override fun onStopDiscoveryFailed(t: String?, e: Int) {}
            override fun onDiscoveryStarted(t: String?) {}
            override fun onDiscoveryStopped(t: String?) {}
            override fun onServiceFound(i: NsdServiceInfo) { if (i.serviceName.startsWith("ma-") && i.serviceName != this@SyncLan.name) seen[i.serviceName] = i }
            override fun onServiceLost(i: NsdServiceInfo) { seen.remove(i.serviceName) }
        }
        if (runCatching { nsd.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, l) }.isFailure) return emptyList()
        val out = ArrayList<InetSocketAddress>()
        try {
            // a short while longer once the first one is there
            val end = System.currentTimeMillis() + ms
            while (System.currentTimeMillis() < end && seen.isEmpty()) delay(200)
            if (seen.isNotEmpty()) delay(500)
            for (s in seen.values.toList().take(8)) {
                val got = CompletableDeferred<InetSocketAddress?>()
                // Android resolves one at a time
                runCatching { nsd.resolveService(s, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(i: NsdServiceInfo?, e: Int) { got.complete(null) }
                    override fun onServiceResolved(i: NsdServiceInfo) { got.complete((i.host as InetAddress?)?.let { InetSocketAddress(it, i.port) }) }
                }) }.onFailure { got.complete(null) }
                withTimeoutOrNull(3000) { got.await() }?.let { out += it }
            }
        } finally { runCatching { nsd.stopServiceDiscovery(l) } }
        return out
    }
}
