package com.merfix.kendali

import android.app.Application
import com.merfix.kendali.data.AppPrefs

class KendaliApp : Application() {
    lateinit var prefs: AppPrefs
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = AppPrefs(this)
    }
}
