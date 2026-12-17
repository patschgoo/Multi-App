package com.multiapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** First-start setup: shown once (also once to people updating from an older version), again from Einstellungen. */
object Setup {
    private const val PREFS = "setup"
    var show by mutableStateOf(false)

    fun init(ctx: Context) {
        show = !ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("done", false)
    }

    fun isDone(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("done", false)

    /** From a Sicherung: the setup was done before (it is not shown again on the next start). */
    fun markDone(ctx: Context) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("done", true).apply() }

    fun finish(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("done", true).apply()
        AppLock.setAsked(ctx)
        show = false
    }
}
