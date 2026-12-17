package com.multiapp.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/** Home screen icon: one of the .Icon_s<style>_c<colour> aliases in the manifest is enabled. */
object AppIcons {
    val styles = listOf("Standard", "Dunkel", "Hell", "Verlauf")
    private const val COLORS = 8

    fun set(ctx: Context, style: Int, color: Int) {
        val s = style.coerceIn(0, styles.lastIndex); val c = color.coerceIn(0, COLORS - 1)
        val pm = ctx.packageManager
        // enable the new one first so the app always has a launcher entry
        pm.setComponentEnabledSetting(name(ctx, s, c), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        for (i in styles.indices) for (j in 0 until COLORS) if (i != s || j != c) {
            val cn = name(ctx, i, j)
            val want = if (i == 0 && j == 0) PackageManager.COMPONENT_ENABLED_STATE_DISABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            if (pm.getComponentEnabledSetting(cn) != want) pm.setComponentEnabledSetting(cn, want, PackageManager.DONT_KILL_APP)
        }
        Store.look = Store.look.copy(iconStyle = s, iconColor = c); Store.save()
    }

    private fun name(ctx: Context, s: Int, c: Int) = ComponentName(ctx.packageName, "com.multiapp.Icon_s${s}_c$c")
}
