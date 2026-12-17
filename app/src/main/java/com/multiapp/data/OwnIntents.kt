package com.multiapp.data

import android.content.Context
import android.content.Intent
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * MainActivity is open to other apps (launcher, .ics files, sharing). Its internal commands ("open" + "action"
 * extras) are only followed when the intent carries this install's secret token, which only Multi-App's own
 * widgets, tiles, notifications and shortcuts add ([sign]). Other apps may only open an area.
 */
object OwnIntents {
    const val EXTRA = "multiapp.token"
    private const val PREFS = "intents"
    @Volatile private var cached: String? = null

    fun token(ctx: Context): String {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val t = p.getString("token", null) ?: ByteArray(16).also { SecureRandom().nextBytes(it) }
                .joinToString("") { "%02x".format(it) }.also { p.edit().putString("token", it).commit() }
            cached = t
            return t
        }
    }

    /** Marks an intent as coming from Multi-App itself. */
    fun sign(ctx: Context, i: Intent): Intent = i.putExtra(EXTRA, token(ctx))

    fun isOwn(ctx: Context, i: Intent): Boolean {
        val got = i.getStringExtra(EXTRA) ?: return false
        return MessageDigest.isEqual(got.toByteArray(), token(ctx).toByteArray())
    }

    /**
     * Which "action" to follow for an intent. Own intents: any. From outside: none, except a folder shortcut pinned
     * by an older version ("dir:" inside shared storage, never the app's private folders).
     */
    fun allowedAction(action: String?, own: Boolean, canonical: (String) -> String? = { runCatching { File(it).canonicalPath }.getOrNull() }): String? {
        if (action == null || own) return action
        if (action.startsWith("dir:")) {
            val c = canonical(action.removePrefix("dir:")) ?: return null
            return if (c.startsWith("/storage/")) "dir:$c" else null
        }
        return null
    }

    /**
     * An .ics opened from outside: never a file in the app's own data folder or from the app's own FileProvider
     * (another app could otherwise make Multi-App read its private files).
     */
    fun icsAllowed(scheme: String?, authority: String?, path: String?, pkg: String, dataDirs: List<String>,
                   canonical: (String) -> String? = { runCatching { File(it).canonicalPath }.getOrNull() }): Boolean = when (scheme?.lowercase()) {
        "content" -> authority != "$pkg.files"
        "file" -> {
            val c = path?.let(canonical)
            c != null && !c.contains("/$pkg/") && !c.endsWith("/$pkg") && dataDirs.none { d -> c == d || c.startsWith("$d/") }
        }
        else -> false
    }
}
