package com.multiapp.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.multiapp.data.FileOps
import com.multiapp.data.Gallery
import com.multiapp.ui.rs

/**
 * Android 14+ „Nur ausgewählte Fotos und Videos erlauben“ (picked 6A): only the allowed ones can be shown.
 * The hint says so; „Mehr erlauben“ opens Android's question again, where more photos or all can be allowed.
 */
object PartialMedia {
    fun active(ctx: android.content.Context): Boolean {
        if (Build.VERSION.SDK_INT < 34 || FileOps.hasAccess()) return false
        fun ok(p: String) = ctx.checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED
        return ok("android.permission.READ_MEDIA_VISUAL_USER_SELECTED") &&
            !ok("android.permission.READ_MEDIA_IMAGES") && !ok("android.permission.READ_MEDIA_VIDEO")
    }
}

@Composable
fun PartialMediaBanner(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var check by remember { mutableIntStateOf(0) }
    // looked at again whenever the screen comes back (the person may have changed it in Android's settings)
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { check++ } }
    val partial = remember(check) { PartialMedia.active(ctx) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { check++; Gallery.version++ }
    if (!partial) return
    Surface(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), shape = rs(14), color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Info, null)
            Text("Nur ausgewählte Fotos und Videos sichtbar", Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { ask.launch(Gallery.permissions()) }) { Text("Mehr erlauben") }
        }
    }
}
