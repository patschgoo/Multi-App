package com.multiapp.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.PowerManager
import android.os.UserManager

/**
 * After a restart the phone is "locked" until the first unlock: the app's normal storage can't be read then.
 * Alarms must still ring, so the Uhr keeps its small file in device-protected storage (readable before
 * unlocking). Tasks, notes and everything else stay in normal (encrypted) storage and wait for the unlock.
 */
object DirectBoot {
    private const val FLAGS = "directboot"

    /** True while the phone hasn't been unlocked since it started. */
    fun locked(ctx: Context): Boolean =
        runCatching { ctx.getSystemService(UserManager::class.java)?.isUserUnlocked == false }.getOrDefault(false)

    private fun de(ctx: Context): Context = ctx.applicationContext.createDeviceProtectedStorageContext()

    /**
     * The Uhr's settings file [name] in device-protected storage. The first time (with the phone unlocked) the old
     * file is moved over. Null while locked and not moved yet (only right after updating, before the first unlock).
     */
    fun clockPrefs(ctx: Context, name: String): SharedPreferences? {
        val d = de(ctx)
        val flags = d.getSharedPreferences(FLAGS, Context.MODE_PRIVATE)
        if (!flags.getBoolean("moved_$name", false)) {
            if (locked(ctx)) return null
            runCatching { d.moveSharedPreferencesFrom(ctx.applicationContext, name) }
            flags.edit().putBoolean("moved_$name", true).commit()
        }
        return d.getSharedPreferences(name, Context.MODE_PRIVATE)
    }
}

/** Sets a wake-up alarm: exact when Android allows it, otherwise close to it, never silently not at all. */
object WakeAt {
    fun set(am: AlarmManager, type: Int, at: Long, p: PendingIntent) {
        val exact = Build.VERSION.SDK_INT < 31 || runCatching { am.canScheduleExactAlarms() }.getOrDefault(false)
        if (exact) {
            // the permission can be taken away between the check and the call
            if (runCatching { am.setExactAndAllowWhileIdle(type, at, p) }.isSuccess) return
        }
        runCatching { am.setAndAllowWhileIdle(type, at, p) }.onFailure { runCatching { am.set(type, at, p) } }
    }
}

/**
 * Keeps the processor awake for a short moment between "the alarm is due" (a broadcast) and "the sound plays"
 * (the ring service), so the phone can't fall asleep in between.
 */
object RingWake {
    private var lock: PowerManager.WakeLock? = null

    @Synchronized fun hold(ctx: Context) {
        val pm = ctx.getSystemService(PowerManager::class.java) ?: return
        if (lock == null) lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "multiapp:ring-start").apply { setReferenceCounted(false) }
        runCatching { lock?.acquire(60_000L) }
    }

    @Synchronized fun release() { runCatching { if (lock?.isHeld == true) lock?.release() } }
}
