package com.multiapp.data.net

import com.multiapp.data.NotifLook.look
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import com.multiapp.data.FileOps
import java.io.File
import java.security.SecureRandom

/**
 * Runs the FTP server ("Zugriff vom PC") and/or the browser transfer ("WLAN-Übertragung") while the
 * person has switched them on. Nothing listens otherwise; a notification shows it and has "Stoppen".
 */
class ShareService : Service() {
    /** Android 15 limits dataSync services to 6 hours a day: stop cleanly instead of crashing. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf()
    }

    companion object {
        var ftpOn by mutableStateOf(false)
        var webOn by mutableStateOf(false)
        var ftpPass by mutableStateOf("")
        var webPin by mutableStateOf("")
        var ip by mutableStateOf<String?>(null)
        var error by mutableStateOf<String?>(null)
        /** limit both servers to the Download folder */
        var downloadsOnly by mutableStateOf(false)
        /** Too many wrong passwords / codes: no more logins until switched off and on again. */
        var ftpLocked by mutableStateOf(false)
        var webLocked by mutableStateOf(false)

        /** Switches itself off after this long without any request from a PC or browser. */
        const val IDLE_MS = 30 * 60_000L
        @Volatile private var lastUse = System.currentTimeMillis()
        private val running = java.util.concurrent.atomic.AtomicInteger(0)

        /** Runs one request or command of a client; while any runs, and for [IDLE_MS] after, the servers stay on. */
        fun <T> busy(block: () -> T): T {
            running.incrementAndGet(); lastUse = System.currentTimeMillis()
            awake()
            try { return block() } finally { lastUse = System.currentTimeMillis(); running.decrementAndGet() }
        }

        // ---- awake while a PC or browser uses it: Wi-Fi and processor don't fall asleep with the screen off ----
        private var appCtx: Context? = null
        private var wifiLock: android.net.wifi.WifiManager.WifiLock? = null
        private var cpuLock: android.os.PowerManager.WakeLock? = null
        /** No request for this long: Wi-Fi and processor may sleep again (the servers stay on). */
        private const val AWAKE_MS = 2 * 60_000L

        @Synchronized private fun awake() {
            val ctx = appCtx ?: return
            if (cpuLock?.isHeld == true) return
            runCatching {
                if (cpuLock == null) cpuLock = ctx.getSystemService(android.os.PowerManager::class.java)
                    ?.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "multiapp:transfer")?.apply { setReferenceCounted(false) }
                cpuLock?.acquire(IDLE_MS + 60_000L)
            }
            runCatching {
                @Suppress("DEPRECATION")
                val mode = if (Build.VERSION.SDK_INT >= 29) android.net.wifi.WifiManager.WIFI_MODE_FULL_LOW_LATENCY else android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF
                if (wifiLock == null) wifiLock = ctx.getSystemService(android.net.wifi.WifiManager::class.java)
                    ?.createWifiLock(mode, "multiapp:transfer")?.apply { setReferenceCounted(false) }
                wifiLock?.acquire()
            }
        }

        @Synchronized private fun sleep() {
            runCatching { if (cpuLock?.isHeld == true) cpuLock?.release() }
            runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
        }

        /** True while a PC or browser is transferring (for „Bildschirm anlassen während Übertragung“). */
        fun inUse(): Boolean = running.get() > 0 || System.currentTimeMillis() - lastUse < AWAKE_MS

        private var ftp: FtpServer? = null
        private var web: WebServer? = null

        /**
         * The phone's address in a Wi-Fi network, or in its own hotspot; null on mobile data only.
         * Never the address of the mobile network, so the servers are only offered locally.
         */
        fun wifiIp(ctx: Context): String? {
            val cm = ctx.getSystemService(ConnectivityManager::class.java)
            if (cm != null) {
                for (n in cm.allNetworks) {
                    val caps = cm.getNetworkCapabilities(n) ?: continue
                    if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) continue
                    cm.getLinkProperties(n)?.linkAddresses?.map { it.address }?.firstOrNull { LocalNet.isLocalV4(it) }?.let { return it.hostAddress }
                }
            }
            // Hotspot (tethering): its interface is not a "network" of the phone itself
            return runCatching {
                java.net.NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                    .filter { i -> i.isUp && !i.isLoopback && HOTSPOT.any { i.name.startsWith(it) } }
                    .flatMap { i -> i.inetAddresses.toList() }
                    .firstOrNull { LocalNet.isLocalV4(it) }?.hostAddress
            }.getOrNull()
        }

        private val HOTSPOT = listOf("ap", "swlan", "softap", "wlan", "wigig", "bt-pan", "rndis", "usb", "eth")

        /** Text for the address, never "null". */
        fun address(scheme: String, port: Int): String = ip?.let { "$scheme://$it:$port" } ?: "Kein WLAN – Adresse erscheint, sobald verbunden"

        fun set(ctx: Context, ftpWanted: Boolean, webWanted: Boolean) {
            val i = Intent(ctx, ShareService::class.java).putExtra("ftp", ftpWanted).putExtra("web", webWanted)
            if (!ftpWanted && !webWanted) {
                // as a command after a start that may still be under way (see RecorderService.end)
                runCatching { ctx.startService(Intent(ctx, ShareService::class.java).setAction("stop")) }.onFailure { ctx.stopService(i) }
                return
            }
            ctx.startForegroundService(i)
        }

        private fun code(n: Int, chars: String): String { val r = SecureRandom(); return (1..n).map { chars[r.nextInt(chars.length)] }.joinToString("") }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        appCtx = applicationContext
        if (intent?.action == "stop") { stopSelf(); return START_NOT_STICKY }
        val wantFtp = intent?.getBooleanExtra("ftp", false) ?: false
        val wantWeb = intent?.getBooleanExtra("web", false) ?: false
        ip = wifiIp(this)
        startForeground(7, note(), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
        val root = if (downloadsOnly) File(FileOps.root, "Download") else FileOps.root
        error = null
        // Only in a Wi-Fi network or the phone's own hotspot, never over mobile data
        val starting = (wantFtp && ftp == null) || (wantWeb && web == null)
        if (starting && ip == null) error = "Nur im WLAN oder mit eingeschaltetem Hotspot möglich."
        else try {
            if (wantFtp && ftp == null) {
                ftpPass = code(8, "abcdefghjkmnpqrstuvwxyz23456789"); ftpLocked = false
                ftp = FtpServer(root, "multiapp", ftpPass) { ftpLocked = true; refresh() }.also { it.start() }
            }
            if (wantWeb && web == null) {
                webPin = code(6, "0123456789"); webLocked = false
                web = WebServer(root, webPin) { webLocked = true; refresh() }.also { it.start() }
            }
        } catch (e: Exception) {
            error = "Start fehlgeschlagen: ${com.multiapp.data.ErrorText.of(e)}"
        }
        if (!wantFtp) { ftp?.stop(); ftp = null }
        if (!wantWeb) { web?.stop(); web = null }
        ftpOn = ftp != null; webOn = web != null
        if (starting) lastUse = System.currentTimeMillis()
        watchNetwork()
        watchIdle()
        if (!ftpOn && !webOn) { stopSelf(); return START_NOT_STICKY }
        getSystemService(NotificationManager::class.java).notify(7, note())
        return START_NOT_STICKY
    }

    private fun note(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("share", "Dateiübertragung", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 1, Intent(this, ShareService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 2, com.multiapp.data.OwnIntents.sign(this, Intent(this, com.multiapp.MainActivity::class.java).putExtra("open", "DATEIEN").putExtra("action", "net")),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val lines = if (ip == null && (ftp != null || web != null)) listOf("Kein WLAN – Adresse erscheint, sobald verbunden") else listOfNotNull(
            ftp?.let { if (ftpLocked) "PC: zu viele falsche Passwörter – neu einschalten" else "PC: ftp://$ip:${it.port}" },
            web?.let { if (webLocked) "Browser: zu viele falsche Codes – neu einschalten" else "Browser: http://$ip:${it.port}" },
        )
        return NotificationCompat.Builder(this, "share")
            .look(com.multiapp.data.NotifLook.Kind.TRANSFER)
            .setContentTitle("Dateiübertragung ist an")
            .setSubText("Aus nach 30 Min. ohne Nutzung")
            .setContentText(lines.joinToString(" · ").ifEmpty { "Startet …" })
            .setOngoing(true).setContentIntent(open)
            .addAction(0, "Stoppen", stop)
            .build()
    }

    private var netCb: ConnectivityManager.NetworkCallback? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val idleCheck = object : Runnable {
        override fun run() {
            if (ftp == null && web == null) return
            if (running.get() == 0 && System.currentTimeMillis() - lastUse >= AWAKE_MS) sleep()
            if (running.get() == 0 && System.currentTimeMillis() - lastUse >= IDLE_MS) {
                stopSelf()
                runCatching {
                    getSystemService(NotificationManager::class.java).notify(8, NotificationCompat.Builder(this@ShareService, "share")
                        .look(com.multiapp.data.NotifLook.Kind.TRANSFER)
                        .setContentTitle("Dateiübertragung ausgeschaltet")
                        .setContentText("30 Minuten lang nicht benutzt. In Dateien › Netzwerk wieder einschalten.")
                        .setAutoCancel(true).build())
                }
                return
            }
            handler.postDelayed(this, 60_000L)
        }
    }

    /** Checks every minute whether the servers were used in the last 30 minutes. */
    private fun watchIdle() {
        handler.removeCallbacks(idleCheck)
        if (ftp != null || web != null) handler.postDelayed(idleCheck, 60_000L)
    }

    private fun refresh() { runCatching { getSystemService(NotificationManager::class.java).notify(7, note()) } }

    /** Keeps the shown address right when Wi-Fi comes, goes or changes (the servers keep running). */
    private fun watchNetwork() {
        if (netCb != null) return
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            fun update() { ip = wifiIp(this@ShareService); if (ftp != null || web != null) refresh() }
            override fun onAvailable(network: Network) = update()
            override fun onLost(network: Network) = update()
            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) = update()
        }
        val req = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        runCatching { cm.registerNetworkCallback(req, cb); netCb = cb }
    }

    override fun onDestroy() {
        handler.removeCallbacks(idleCheck)
        sleep()
        netCb?.let { cb -> runCatching { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb) } }
        netCb = null
        ftp?.stop(); ftp = null; web?.stop(); web = null
        ftpOn = false; webOn = false
        super.onDestroy()
    }
}
