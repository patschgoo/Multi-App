package com.multiapp

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.multiapp.data.Speaker
import com.multiapp.data.Store
import com.multiapp.data.Voice
import com.multiapp.screens.ReadPlayerBar

/**
 * „Vorlesen“ in the text menu of other apps (ACTION_PROCESS_TEXT): no screen of its own, only the small player
 * over the other app. Disabled in the manifest; Einstellungen › Sprache und Vorlesen turns it on.
 * Reading goes on with the screen off; tapping outside the player closes it, the reading continues
 * in the notification.
 */
class ReadTextActivity : ComponentActivity() {
    override fun attachBaseContext(base: android.content.Context) { super.attachBaseContext(base); com.multiapp.data.Tr.dress(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.load(this)
        Voice.load(this)
        val text = intent?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
        if (!Voice.selectRead || text.isBlank()) { finish(); return }
        if (savedInstanceState == null) Speaker.read(this, text, "Markierter Text", "select")
        setContent {
            // the app's colours, but no page background: the other app stays visible
            androidx.compose.material3.MaterialTheme(colorScheme = com.multiapp.ui.currentScheme()) {
                Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { finish() }) {
                    ReadPlayerBar(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp).fillMaxWidth()) { finish() }
                }
                LaunchedEffect(Speaker.active) { if (!Speaker.active) { kotlinx.coroutines.delay(300); if (!Speaker.active) finish() } }
            }
        }
    }
}
