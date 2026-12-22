package com.multiapp.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import androidx.compose.runtime.mutableStateListOf
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** A named place (Zuhause, Postfiliale) with its circle. */
data class Spot(val id: Long, val name: String, val lat: Double, val lon: Double, val radius: Int = 150)

/** Reminds of a task when something happens instead of at a time (long-run 17A+B). [what]: place id, Bluetooth address or Wi-Fi name. */
data class Trigger(val id: Long, val task: Long, val kind: Kind, val what: String, val name: String, val always: Boolean = false, val since: Long = System.currentTimeMillis()) {
    enum class Kind(val key: String, val label: String) {
        ARRIVE("in", "Wenn ich ankomme"), LEAVE("out", "Wenn ich gehe"),
        BT_ON("bt", "Wenn sich verbindet"), BT_OFF("btx", "Wenn sich trennt"), WIFI("wifi", "Wenn ich im WLAN bin");
        val place get() = this == ARRIVE || this == LEAVE
        val bt get() = this == BT_ON || this == BT_OFF
    }
}

/**
 * Reminders at a place, with a Bluetooth device or a Wi-Fi. Everything stays on the phone: Android itself watches the
 * circles (Google Play services where there are any, else Android's own proximity alerts) and wakes the app. Nothing
 * is watched while no task has such a reminder.
 */
object Triggers {
    const val FILE = "triggers.json"
    val places = mutableStateListOf<Spot>()
    val list = mutableStateListOf<Trigger>()
    private var loaded = false

    @Synchronized fun load(ctx: Context) {
        if (loaded || DirectBoot.locked(ctx)) return
        loaded = true
        val o = SideFiles.readObject(File(ctx.filesDir, FILE), "Orte", ctx) ?: return
        o.optJSONArray("places")?.let { a -> for (i in 0 until a.length()) runCatching { a.getJSONObject(i).let { places += Spot(it.getLong("id"), it.optString("n"), it.getDouble("a"), it.getDouble("o"), it.optInt("r", 150)) } } }
        o.optJSONArray("on")?.let { a -> for (i in 0 until a.length()) runCatching { a.getJSONObject(i).let { x ->
            val k = Trigger.Kind.entries.first { it.key == x.getString("k") }
            list += Trigger(x.getLong("id"), x.getLong("t"), k, x.getString("w"), x.optString("n"), x.optBoolean("e"), x.optLong("s"))
        } } }
    }
    fun reload(ctx: Context) { places.clear(); list.clear(); loaded = false; load(ctx); arm(ctx) }

    private fun save(ctx: Context) {
        val o = JSONObject().put("places", JSONArray(places.map { JSONObject().put("id", it.id).put("n", it.name).put("a", it.lat).put("o", it.lon).put("r", it.radius) }))
            .put("on", JSONArray(list.map { JSONObject().put("id", it.id).put("t", it.task).put("k", it.kind.key).put("w", it.what).put("n", it.name).put("e", it.always).put("s", it.since) }))
        SideFiles.write(File(ctx.filesDir, FILE), o.toString())
    }

    fun of(task: Long): List<Trigger> = list.filter { it.task == task }
    fun place(t: Trigger): Spot? = t.what.toLongOrNull()?.let { id -> places.firstOrNull { it.id == id } }

    /** „Wenn ich ankomme: Postfiliale“ */
    fun text(t: Trigger): String = when (t.kind) {
        Trigger.Kind.ARRIVE -> "Wenn ich ankomme: ${place(t)?.name ?: t.name}"
        Trigger.Kind.LEAVE -> "Wenn ich gehe: ${place(t)?.name ?: t.name}"
        Trigger.Kind.BT_ON -> "Wenn sich „${t.name}“ verbindet"
        Trigger.Kind.BT_OFF -> "Wenn sich „${t.name}“ trennt"
        Trigger.Kind.WIFI -> "Wenn ich im WLAN „${t.name}“ bin"
    }

    fun put(ctx: Context, t: Trigger) {
        load(ctx)
        val v = if (t.id == 0L) t.copy(id = System.nanoTime(), since = System.currentTimeMillis()) else t
        val i = list.indexOfFirst { it.id == v.id }
        if (i >= 0) list[i] = v else list += v
        save(ctx); arm(ctx)
    }
    fun remove(ctx: Context, id: Long) { list.removeAll { it.id == id }; save(ctx); arm(ctx) }
    fun putPlace(ctx: Context, p: Spot): Spot {
        load(ctx)
        val v = if (p.id == 0L) p.copy(id = System.nanoTime()) else p
        val i = places.indexOfFirst { it.id == v.id }
        if (i >= 0) places[i] = v else places += v
        save(ctx)
        if (list.any { it.kind.place && it.what == v.id.toString() }) arm(ctx)
        return v
    }
    /** Also takes away the reminders at this place. */
    fun removePlace(ctx: Context, id: Long) { places.removeAll { it.id == id }; list.removeAll { it.kind.place && it.what == id.toString() }; save(ctx); arm(ctx) }

    /** The next one of a repeating task keeps its reminders. */
    fun copy(ctx: Context, from: Long, to: Long) {
        load(ctx)
        val l = of(from); if (l.isEmpty()) return
        l.forEachIndexed { i, t -> list += t.copy(id = System.nanoTime() + i, task = to, since = System.currentTimeMillis()) }
        save(ctx); arm(ctx)
    }

    // ---------------------------------------------------------------- permissions

    fun has(ctx: Context, p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    fun hasLocation(ctx: Context) = has(ctx, Manifest.permission.ACCESS_FINE_LOCATION)
    fun hasBackground(ctx: Context) = hasLocation(ctx) && has(ctx, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    fun hasBt(ctx: Context) = Build.VERSION.SDK_INT < 31 || has(ctx, Manifest.permission.BLUETOOTH_CONNECT)
    fun locationOn(ctx: Context) = ctx.getSystemService(LocationManager::class.java)?.isLocationEnabled == true

    // ---------------------------------------------------------------- watching

    /** Open tasks only; a ticked task's reminders rest until it is open again. */
    private fun active(): List<Trigger> {
        val open = Store.tasks.filter { !it.done }.map { it.id }.toHashSet()
        return list.filter { it.task in open }
    }

    private fun pi(ctx: Context, what: String, code: Int = 0): PendingIntent = PendingIntent.getBroadcast(ctx, 0x7710 + code,
        Intent(ctx, TriggerReceiver::class.java).setAction("com.multiapp.TRIGGER_$what"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("triggers", Context.MODE_PRIVATE)

    /**
     * Tells Android what to watch; called after every change, app start and restart of the phone. Circles that Android
     * already watches are left alone unless [fresh] (it forgets them on a restart): setting one again while standing in
     * it would swallow the arrival.
     */
    @Synchronized fun arm(ctx: Context, fresh: Boolean = false) {
        load(ctx)
        val app = ctx.applicationContext
        val on = active()
        // nothing to do and nothing was set before: Google Play services aren't even asked
        val was = prefs(app).getStringSet("armed", emptySet()).orEmpty()
        val now = buildSet { if (on.any { it.kind.place }) add("place"); if (on.any { it.kind.bt }) add("bt"); if (on.any { it.kind == Trigger.Kind.WIFI }) add("wifi") }
        val sig = on.filter { it.kind.place }.mapNotNull { t -> place(t)?.let { "${t.id},${t.kind.key},${it.lat},${it.lon},${it.radius}" } }.sorted().joinToString(";") + hasBackground(app)
        if (("place" in was || "place" in now) && (fresh || sig != prefs(app).getString("sig", null))) {
            prefs(app).edit().putString("sig", sig).apply()
            runCatching { armPlaces(app, on.filter { it.kind.place }) }
        }
        val pm = app.packageManager
        val state = if ("bt" in now) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        if ("bt" in was || "bt" in now) runCatching { pm.setComponentEnabledSetting(ComponentName(app, BluetoothTriggerReceiver::class.java), state, PackageManager.DONT_KILL_APP) }
        if ("wifi" in now) runCatching { armWifi(app) }
        else if ("wifi" in was) { runCatching { app.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(pi(app, "WIFI", 2)) }; WorkManager.getInstance(app).cancelUniqueWork(WIFI_WORK) }
        prefs(app).edit().putStringSet("armed", now).apply()
    }

    @SuppressLint("MissingPermission")
    private fun armPlaces(ctx: Context, on: List<Trigger>) {
        val p = pi(ctx, "PLACE", 1)
        val fences = on.mapNotNull { t -> place(t)?.let { t to it } }
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return
        // Android's own alerts carry the reminder in the link itself; the ones set last time are taken back first
        fun own(id: String): PendingIntent = PendingIntent.getBroadcast(ctx, 0x7715,
            Intent(ctx, TriggerReceiver::class.java).setAction("com.multiapp.TRIGGER_NEAR").setData(android.net.Uri.parse("multiapp://near/$id")), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        if (hasLocation(ctx)) prefs(ctx).getStringSet("near", emptySet()).orEmpty().forEach { runCatching { lm.removeProximityAlert(own(it)) } }
        prefs(ctx).edit().remove("near").apply()
        fun nativeAlerts() {
            if (!hasLocation(ctx)) return
            fences.forEach { (t, x) -> runCatching { lm.addProximityAlert(x.lat, x.lon, x.radius.toFloat(), -1, own(t.id.toString())) } }
            prefs(ctx).edit().putStringSet("near", fences.map { it.first.id.toString() }.toSet()).apply()
        }
        val google = runCatching { ctx.packageManager.getPackageInfo("com.google.android.gms", 0) }.isSuccess
        if (!google) { nativeAlerts(); return }
        val client = LocationServices.getGeofencingClient(ctx)
        client.removeGeofences(p).addOnCompleteListener {
            if (fences.isEmpty() || !hasLocation(ctx)) return@addOnCompleteListener
            val req = GeofencingRequest.Builder().setInitialTrigger(0).addGeofences(fences.take(100).map { (t, x) ->
                Geofence.Builder().setRequestId(t.id.toString()).setCircularRegion(x.lat, x.lon, x.radius.toFloat())
                    .setTransitionTypes(if (t.kind == Trigger.Kind.ARRIVE) Geofence.GEOFENCE_TRANSITION_ENTER else Geofence.GEOFENCE_TRANSITION_EXIT)
                    .setExpirationDuration(Geofence.NEVER_EXPIRE).setNotificationResponsiveness(60_000).build()
            }).build()
            runCatching { client.addGeofences(req, p).addOnFailureListener { nativeAlerts() } }
        }
    }

    private const val WIFI_WORK = "wifi-trigger"

    /** Android tells once when a Wi-Fi is there; [wifiSeen] asks again later, so nothing runs while there is none. */
    private fun armWifi(ctx: Context) {
        val req = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        ctx.getSystemService(ConnectivityManager::class.java)?.registerNetworkCallback(req, pi(ctx, "WIFI", 2))
    }

    @Suppress("DEPRECATION")
    fun ssid(ctx: Context): String? = runCatching {
        ctx.applicationContext.getSystemService(WifiManager::class.java)?.connectionInfo?.ssid?.trim('"')?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
    }.getOrNull()

    /** A Wi-Fi is or was connected: reminds when it is a new one, then looks again in a quarter of an hour. */
    fun wifiSeen(ctx: Context) {
        load(ctx)
        if (active().none { it.kind == Trigger.Kind.WIFI }) return
        val now = ssid(ctx)
        val p = prefs(ctx)
        if (now != null && now != p.getString("ssid", null)) active().filter { it.kind == Trigger.Kind.WIFI && it.what == now }.forEach { fire(ctx, it) }
        p.edit().putString("ssid", now).apply()
        // connected, but Android doesn't say to which one (location off): asking again at once would never end
        if (now == null && !onWifi(ctx)) runCatching { armWifi(ctx) }
        else WorkManager.getInstance(ctx).enqueueUniqueWork(WIFI_WORK, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<WifiTriggerWorker>().setInitialDelay(15, TimeUnit.MINUTES).build())
    }

    @Suppress("DEPRECATION")
    private fun onWifi(ctx: Context): Boolean = runCatching {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return@runCatching false
        cm.allNetworks.any { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
    }.getOrDefault(true)

    /** Location was switched off: Android dropped the circles, the next start sets them again. */
    fun lost(ctx: Context) { prefs(ctx).edit().remove("sig").apply() }

    /** The reminder „Wenn ich zuhause bin“ set at home waits for the next time. */
    fun noteWifi(ctx: Context) { prefs(ctx).edit().putString("ssid", ssid(ctx)).apply() }

    fun btSeen(ctx: Context, address: String, on: Boolean) {
        load(ctx)
        active().filter { it.what == address && it.kind == (if (on) Trigger.Kind.BT_ON else Trigger.Kind.BT_OFF) }.forEach { fire(ctx, it) }
    }

    fun placeSeen(ctx: Context, id: Long, entered: Boolean) {
        load(ctx)
        val t = active().firstOrNull { it.id == id } ?: return
        if (t.kind == (if (entered) Trigger.Kind.ARRIVE else Trigger.Kind.LEAVE)) fire(ctx, t)
    }

    /** Shows the task like any reminder (also „Wie ein Wecker“ and read aloud), then it is done with, unless it counts every time. */
    private fun fire(ctx: Context, t: Trigger) {
        // just set while already there (Android reports that at once)
        if (System.currentTimeMillis() - t.since < 60_000L) return
        if (!t.always) { list.removeAll { it.id == t.id }; save(ctx); arm(ctx) }
        else { val i = list.indexOfFirst { it.id == t.id }; if (i >= 0) { list[i] = t.copy(since = System.currentTimeMillis()); save(ctx) } }
        val task = Store.tasks.firstOrNull { it.id == t.task } ?: return
        ctx.sendBroadcast(Intent(ctx, ReminderReceiver::class.java).putExtra("kind", "task").putExtra("id", task.id).putExtra("title", task.title))
    }

    /** Where the phone is right now; asks for a fresh fix when the last one is old. Null without permission or signal. */
    @SuppressLint("MissingPermission")
    suspend fun here(ctx: Context): Location? {
        if (!hasLocation(ctx)) return null
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return null
        val all = lm.getProviders(true)
        val last = all.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.filter { System.currentTimeMillis() - it.time < 120_000L }.minByOrNull { it.accuracy }
        if (last != null && last.accuracy < 60) return last
        val fresh = kotlinx.coroutines.withTimeoutOrNull(20_000L) {
            kotlinx.coroutines.suspendCancellableCoroutine<Location?> { c ->
                val got = java.util.concurrent.atomic.AtomicBoolean(false)
                val l = object : android.location.LocationListener {
                    override fun onLocationChanged(x: Location) { if (x.accuracy < 80 && got.compareAndSet(false, true)) { runCatching { lm.removeUpdates(this) }; c.resumeWith(Result.success(x)) } }
                    override fun onProviderDisabled(provider: String) {}
                    override fun onProviderEnabled(provider: String) {}
                }
                val use = all.filter { it == LocationManager.GPS_PROVIDER || it == LocationManager.NETWORK_PROVIDER || it == "fused" }
                use.forEach { runCatching { lm.requestLocationUpdates(it, 1000L, 0f, l, android.os.Looper.getMainLooper()) } }
                c.invokeOnCancellation { runCatching { lm.removeUpdates(l) } }
            }
        }
        return fresh ?: last
    }
}

/** Android's word that a circle was entered or left, or that a Wi-Fi is there. */
class TriggerReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (DirectBoot.locked(ctx)) return
        Store.load(ctx)
        when (intent.action) {
            "com.multiapp.TRIGGER_PLACE" -> {
                val e = GeofencingEvent.fromIntent(intent) ?: return
                if (e.hasError()) { Triggers.lost(ctx); return }
                val enter = e.geofenceTransition == Geofence.GEOFENCE_TRANSITION_ENTER
                e.triggeringGeofences?.mapNotNull { it.requestId.toLongOrNull() }?.forEach { Triggers.placeSeen(ctx, it, enter) }
            }
            "com.multiapp.TRIGGER_NEAR" -> intent.data?.lastPathSegment?.toLongOrNull()?.let {
                Triggers.placeSeen(ctx, it, intent.getBooleanExtra(LocationManager.KEY_PROXIMITY_ENTERING, true))
            }
            "com.multiapp.TRIGGER_WIFI" -> Triggers.wifiSeen(ctx)
        }
        Store.flushSync()
    }
}

/** A known Bluetooth device connects or goes (car, headphones). Switched on in the manifest only while a task waits for one. */
class BluetoothTriggerReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(ctx: Context, intent: Intent) {
        if (DirectBoot.locked(ctx)) return
        val on = when (intent.action) {
            android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED -> true
            android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED -> false
            else -> return
        }
        val d = intent.getParcelableExtra<android.bluetooth.BluetoothDevice>(android.bluetooth.BluetoothDevice.EXTRA_DEVICE) ?: return
        Store.load(ctx)
        Triggers.btSeen(ctx, d.address, on)
        Store.flushSync()
    }
}

class WifiTriggerWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): ListenableWorker.Result {
        if (!DirectBoot.locked(applicationContext)) { Store.load(applicationContext); Triggers.wifiSeen(applicationContext) }
        return ListenableWorker.Result.success()
    }
}
