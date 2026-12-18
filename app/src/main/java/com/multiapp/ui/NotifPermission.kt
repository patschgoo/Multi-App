package com.multiapp.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** The settings hint is shown at most once per app start, so setting several reminders doesn't nag. */
private var hintShown = false

/** True when Multi-App may show notifications (permission on Android 13+ and not switched off in the phone settings). */
fun notificationsAllowed(ctx: Context): Boolean =
    (Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
        NotificationManagerCompat.from(ctx).areNotificationsEnabled()

/** Opens the phone's notification settings for Multi-App. */
fun openNotificationSettings(ctx: Context) {
    val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { ctx.startActivity(i) }.onFailure {
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

/**
 * Returns a function to call the moment a reminder is set (note, offline calendar, "Plane deinen Tag", task).
 * The first time it asks Android for the notification permission (Android 13+); if that was refused before,
 * or notifications are off in the phone settings, it offers a link to the phone settings instead.
 */
@Composable
fun rememberNotificationAsk(): () -> Unit {
    val ctx = LocalContext.current
    var hint by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    if (hint) AlertDialog(
        onDismissRequest = { hint = false },
        title = { Text("Benachrichtigungen sind aus") },
        text = { Text("Ohne Benachrichtigungen kommen keine Erinnerungen. Du kannst sie in den Handy-Einstellungen für Multi-App einschalten.") },
        confirmButton = { TextButton(onClick = { hint = false; openNotificationSettings(ctx) }) { Text("Einstellungen öffnen") } },
        dismissButton = { TextButton(onClick = { hint = false }) { Text("Später") } },
    )
    return remember(ctx) {
        {
            if (!notificationsAllowed(ctx)) {
                val sp = ctx.getSharedPreferences("perm", Context.MODE_PRIVATE)
                val granted = Build.VERSION.SDK_INT < 33 ||
                    ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                if (!granted && !sp.getBoolean("notifAsked", false)) {
                    sp.edit().putBoolean("notifAsked", true).apply()
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else if (!hintShown) {
                    hintShown = true
                    hint = true
                }
            }
        }
    }
}
