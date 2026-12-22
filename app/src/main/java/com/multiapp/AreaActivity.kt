package com.multiapp

import android.app.Activity
import android.content.ComponentName
import android.os.Bundle
import com.multiapp.data.AreaIcons
import com.multiapp.data.AreaWin

/** One area in its own window, like an app of its own ([AreaWin]); everything else is as in [MainActivity]. */
class AreaActivity : MainActivity()

/** The areas' own symbols in the phone's app list ([AreaIcons]): opens the area's window and is gone at once. */
class AreaIconActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val name = (intent.component ?: ComponentName(this, javaClass)).className
        runCatching { startActivity(AreaWin.intent(this, AreaIcons.modOf(name)?.name ?: AreaWin.START)) }
        finish()
    }
}
