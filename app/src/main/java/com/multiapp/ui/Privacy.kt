package com.multiapp.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf

/**
 * Screens that show secret content (Tresor, an unlocked locked note) call [SecureWhileShown]. While at least one
 * is on screen and the setting „Tresor und gesperrte Notizen schützen“ is on, MainActivity sets FLAG_SECURE:
 * no screenshots, no screen recording, a blank card in „Letzte Apps“. Everywhere else screenshots stay possible.
 */
object SecureScreen {
    /** counted per window (its [Nav]): one with secret content doesn't blank the others */
    private val by = mutableStateMapOf<Nav?, Int>()
    fun shownIn(n: Nav?): Boolean = (by[n] ?: 0) > 0
    internal fun add(n: Nav?, d: Int) { val c = (by[n] ?: 0) + d; if (c > 0) by[n] = c else by.remove(n) }
}

@Composable
fun SecureWhileShown() {
    val n = LocalNav.current
    DisposableEffect(n) {
        SecureScreen.add(n, 1)
        onDispose { SecureScreen.add(n, -1) }
    }
}

/**
 * Copies text. [sensitive]: marked as secret for Android 13+ (dots in the clipboard preview, keyboards don't keep it).
 * On Android 13+ the system shows its own confirmation, so the app's „Kopiert“ only appears on older versions.
 */
fun copyText(ctx: Context, text: String, label: String = "Text", sensitive: Boolean = false, msg: String = "Kopiert") {
    val clip = ClipData.newPlainText(label, text)
    if (sensitive) clip.description.extras = PersistableBundle().apply {
        // = ClipDescription.EXTRA_IS_SENSITIVE (Android 13+); older versions ignore it
        putBoolean("android.content.extra.IS_SENSITIVE", true)
    }
    ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
    if (Build.VERSION.SDK_INT < 33) toast(ctx, msg)
}

/** „Kopiert“ only where Android doesn't show its own confirmation (before Android 13). */
fun copiedToast(ctx: Context, msg: String = "Kopiert") { if (Build.VERSION.SDK_INT < 33) toast(ctx, msg) }
