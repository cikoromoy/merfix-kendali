package com.merfix.kendali

import android.app.Application
import com.google.firebase.auth.FirebaseAuth
import com.merfix.kendali.data.AppPrefs
import com.merfix.kendali.lock.LockController

class KendaliApp : Application() {
    lateinit var prefs: AppPrefs
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = AppPrefs(this)
        LockController.init(this, prefs)

        // Di HP anak yang sudah dipasangkan: dengarkan perintah dari orang tua selama proses hidup.
        FirebaseAuth.getInstance().addAuthStateListener { auth ->
            val uid = auth.currentUser?.uid
            if (prefs.isChildPaired && uid != null) LockController.startListening(this, uid)
        }
    }

    /** Dipanggil tepat setelah pairing berhasil. */
    fun onChildPaired() {
        FirebaseAuth.getInstance().currentUser?.uid?.let { LockController.startListening(this, it) }
    }
}
