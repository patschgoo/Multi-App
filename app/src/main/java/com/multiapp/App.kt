package com.multiapp

import android.app.Application
import android.content.Context

class App : Application() {
    /** Before anything else of the app exists: texts need the language. */
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        com.multiapp.data.Tr.start(base)
    }
}
