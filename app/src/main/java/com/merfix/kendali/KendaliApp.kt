package com.merfix.kendali

import android.app.Application
import com.merfix.kendali.data.AppPrefs
import com.merfix.kendali.guard.GuardService
import com.merfix.kendali.lock.LockController

class KendaliApp : Application() {
    lateinit var prefs: AppPrefs
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = AppPrefs(this)
        LockController.init(this, prefs)
        // HP anak: layanan penjaga yang menjalankan listener perintah & kebijakan.
        GuardService.start(this)
    }

    /** Dipanggil tepat setelah pairing berhasil. */
    fun onChildPaired() {
        GuardService.start(this)
    }
}
