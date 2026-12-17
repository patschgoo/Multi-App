package com.multiapp.data.net

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.os.Build
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import com.multiapp.data.FileOps
import java.io.File
import java.net.Inet4Address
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

        private var ftp: FtpServer? = null
        private var web: WebServer? = null

        fun wifiIp(ctx: Context): String? {
            val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return null
            val lp = cm.getLinkProperties(cm.activeNetwork) ?: return null
            return lp.linkAddresses.map { it.address }.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress
        }

        fun set(ctx: Context, ftpWanted: Boolean, webWanted: Boolean) {
            val i = Intent(ctx, ShareService::class.java).putExtra("ftp", ftpWanted).putExtra("web", webWanted)
            if (!ftpWanted && !webWanted) { ctx.stopService(i); return }
            ctx.startForegroundService(i)
        }

        private fun code(n: Int, chars: String): String { val r = SecureRandom(); return (1..n).map { chars[r.nextInt(chars.length)] }.joinToString("") }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") { stopSelf(); return START_NOT_STICKY }
        val wantFtp = intent?.getBooleanExtra("ftp", false) ?: false
        val wantWeb = intent?.getBooleanExtra("web", false) ?: false
        ip = wifiIp(this)
        startForeground(7, note(), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
        val root = if (downloadsOnly) File(FileOps.root, "Download") else FileOps.root
        error = null
        try {
            if (wantFtp && ftp == null) { ftpPass = code(8, "abcdefghjkmnpqrstuvwxyz23456789"); ftp = FtpServer(root, "multiapp", ftpPass).also { it.start() } }
            if (!wantFtp) { ftp?.stop(); ftp = null }
            if (wantWeb && web == null) { webPin = code(6, "0123456789"); web = WebServer(root, webPin).also { it.start() } }
            if (!wantWeb) { web?.stop(); web = null }
        } catch (e: Exception) {
            error = "Start fehlgeschlagen: ${e.message}"
        }
        ftpOn = ftp != null; webOn = web != null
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
        val lines = listOfNotNull(
            ftp?.let { "PC: ftp://$ip:${it.port}" },
            web?.let { "Browser: http://$ip:${it.port}" },
        )
        return NotificationCompat.Builder(this, "share")
            .setSmallIcon(com.multiapp.R.drawable.ic_stat_reminder)
            .setContentTitle("Dateiübertragung ist an")
            .setContentText(lines.joinToString(" · ").ifEmpty { "Startet …" })
            .setOngoing(true).setContentIntent(open)
            .addAction(0, "Stoppen", stop)
            .build()
    }

    override fun onDestroy() {
        ftp?.stop(); ftp = null; web?.stop(); web = null
        ftpOn = false; webOn = false
        super.onDestroy()
    }
}
