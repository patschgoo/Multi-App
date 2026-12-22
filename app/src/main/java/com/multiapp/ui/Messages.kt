package com.multiapp.ui

import android.os.Handler
import android.os.Looper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay

/** What a short message is about: picks its icon and colour in the message bar (picked 6C). */
enum class MsgKind { OK, WARN, ERR, INFO }

/**
 * The one in-app message bar (where „Rückgängig“ shows). [toast] goes here while the app is on screen;
 * only messages that come while the app is in the background stay Android toasts.
 */
object Msg {
    /** True while the bar's host is shown in a started activity. */
    @Volatile var hostActive = false
    private val main by lazy { Handler(Looper.getMainLooper()) }

    private val ERR = listOf("fehlgeschlagen", "fehler", "falsch", "nicht möglich", "konnte nicht", "kann nicht", "geht nicht", "hat nicht geklappt",
        "kein zugriff", "keine berechtigung", "beschädigt", "ungültig", "nicht gefunden", "nicht lesbar", "nicht gespeichert", "abgebrochen", "verweigert",
        "failed", "error", "wrong", "isn't possible", "could not", "couldn't", "can't", "doesn't work", "didn't work", "no access", "no permission", "damaged",
        "invalid", "not found", "not readable", "not saved", "cancelled", "denied", "missing")
    private val WARN = listOf("achtung", "zu groß", "zu lang", "zu viele", "bitte erst", "bitte zuerst", "erst ", "nur im wlan", "kein platz", "voll",
        "careful", "too big", "too long", "too many", "please first", "first, please", "please ", "only on wi-fi", "no room", "full")
    private val OK = listOf("gespeichert", "kopiert", "erstellt", "hinzugefügt", "erledigt", "gesichert", "wiederhergestellt", "verschoben", "exportiert",
        "importiert", "entpackt", "gepackt", "geändert", "umbenannt", "angelegt", "übernommen", "gelöscht", "gelegt", "fertig", "aktualisiert", "geleert",
        "geteilt", "eingefügt", "angeheftet", "gestellt", "geplant", "verkleinert", "gedreht", "zusammengefügt",
        "saved", "copied", "created", "added", "done", "backed up", "restored", "moved", "exported", "imported", "unpacked", "packed", "changed", "renamed",
        "taken over", "deleted", "finished", "updated", "emptied", "shared", "inserted", "pinned", "scheduled", "rotated", "merged", "dissolved", "archived")

    /** Guesses the kind from the words, so the ~300 existing messages need no change. */
    fun kindOf(text: String): MsgKind {
        val t = text.lowercase()
        return when {
            ERR.any { it in t } -> MsgKind.ERR
            WARN.any { it in t } -> MsgKind.WARN
            OK.any { it in t } -> MsgKind.OK
            else -> MsgKind.INFO
        }
    }

    fun show(text: String, kind: MsgKind = kindOf(text), action: String? = null, onAction: (() -> Unit)? = null) {
        val r = Runnable { Undo.showMessage(text, kind, action, onAction) }
        if (Looper.myLooper() == Looper.getMainLooper()) r.run() else main.post(r)
    }
}

/** Shown by the app's root, above bottom bars: one bar for Rückgängig and every short message. */
@Composable
fun MessageBar() {
    // the bar only takes over from Android toasts while this screen is started
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val lc = owner.lifecycle
        Msg.hostActive = lc.currentState.isAtLeast(Lifecycle.State.STARTED)
        val obs = LifecycleEventObserver { _, _ -> Msg.hostActive = lc.currentState.isAtLeast(Lifecycle.State.STARTED) }
        lc.addObserver(obs)
        onDispose { lc.removeObserver(obs); Msg.hostActive = false }
    }
    val cur = Undo.current
    // keeps the last item while the bar slides out
    val last = remember { arrayOfNulls<Undo.Item>(1) }
    if (cur != null) last[0] = cur
    LaunchedEffect(cur?.id) {
        val c = cur ?: return@LaunchedEffect
        val long = c.text.length > 70
        delay(if (c.action != null) 6000L else if (long) 4500L else 3000L)
        if (Undo.current?.id == c.id) Undo.dismiss()
    }
    Box(Modifier.fillMaxSize().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 84.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(cur != null,
            enter = slideInVertically(tween(200)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(160)) { it } + fadeOut(tween(160))) {
            val m = last[0] ?: return@AnimatedVisibility
            val cs = MaterialTheme.colorScheme
            val (icon, tint) = when (m.kind) {
                MsgKind.OK -> Icons.Rounded.CheckCircle to cs.inversePrimary
                MsgKind.WARN -> Icons.Rounded.Warning to Color(0xFFFFB84D)
                MsgKind.ERR -> Icons.Rounded.Error to Color(0xFFFF8A80)
                MsgKind.INFO -> Icons.Rounded.Info to cs.inverseOnSurface.copy(alpha = .8f)
            }
            Surface(shape = rs(14), color = cs.inverseSurface, shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).pointerInput(m.id) {
                    // swipe down to dismiss
                    var dy = 0f
                    detectVerticalDragGestures(onDragStart = { dy = 0f }, onDragEnd = { if (dy > 24f) Undo.dismiss() }) { _, d -> dy += d }
                }) {
                Row(Modifier.padding(start = 14.dp, end = if (m.action != null) 4.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    MsgIcon(icon, tint)
                    Text(m.text, Modifier.weight(1f).padding(start = 12.dp, top = 12.dp, bottom = 12.dp), color = cs.inverseOnSurface,
                        style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    val act = m.action
                    val run = m.undo
                    if (act != null && run != null) TextButton(onClick = { Undo.dismiss(); run() }) { Text(act, color = cs.inversePrimary) }
                }
            }
        }
    }
}

@Composable
private fun MsgIcon(icon: ImageVector, tint: Color) = Icon(icon, null, Modifier.size(20.dp), tint = tint)
