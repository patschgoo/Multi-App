package com.multiapp.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.multiapp.ui.Mod

/**
 * Own symbols of the areas in the phone's app list (picked 5A, 2026-12-22), all off at first. Each is an alias in the
 * manifest (.Area_<name>, made by tools/gen_area_icons.py) that is switched on or off.
 */
object AreaIcons {
    private const val PRE = "com.multiapp.Area_"

    /** Not Einstellungen: the phone's own app has the same name. */
    val mods: List<Mod> = Mod.entries.filter { it != Mod.EINSTELLUNGEN }

    fun modOf(cls: String): Mod? = AreaWin.byName(cls.substringAfter(PRE, "")).takeIf { it in mods }

    fun set(ctx: Context, m: Mod, on: Boolean) {
        val l = Store.prefs.areaIcons
        Store.prefs = Store.prefs.copy(areaIcons = if (on) l + m.name else l - m.name); Store.save()
        apply(ctx, m, on)
    }

    fun clear(ctx: Context) = mods.filter { it.name in Store.prefs.areaIcons }.forEach { set(ctx, it, false) }

    /** After a restore or an update: the app list follows the setting again. Does nothing when it already does. */
    fun ensure(ctx: Context) = mods.forEach { m -> apply(ctx, m, m.name in Store.prefs.areaIcons) }

    private fun apply(ctx: Context, m: Mod, on: Boolean) {
        val pm = ctx.packageManager
        val cn = ComponentName(ctx.packageName, PRE + m.name)
        // off in the manifest, so „default“ is off
        val want = if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        if (pm.getComponentEnabledSetting(cn) != want) pm.setComponentEnabledSetting(cn, want, PackageManager.DONT_KILL_APP)
    }
}
