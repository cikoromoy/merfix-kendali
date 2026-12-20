package com.merfix.kendali.guard

import android.content.Context
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.merfix.kendali.apps.AppGuard
import com.merfix.kendali.data.AppPrefs
import com.merfix.kendali.data.Col
import com.merfix.kendali.lock.LockController
import com.merfix.kendali.update.SelfUpdater

/**
 * Satu snapshot listener ke devices/{childUid} yang membagikan perintah ke
 * [LockController] (field `lock`) dan [PolicyEnforcer] (field `policy`),
 * plus listener subkoleksi `apps` untuk [AppGuard].
 * Dijalankan oleh [GuardService].
 */
object CommandListener {
    private const val TAG = "CommandListener"
    private var registration: ListenerRegistration? = null
    private var appsRegistration: ListenerRegistration? = null
    private var uid: String? = null

    @Synchronized
    fun start(context: Context, prefs: AppPrefs, childUid: String) {
        if (uid == childUid && registration != null) return
        registration?.remove()
        uid = childUid
        val app = context.applicationContext
        val ref = FirebaseFirestore.getInstance().collection(Col.DEVICES).document(childUid)
        registration = ref.addSnapshotListener { snap, err ->
            if (err != null) {
                Log.w(TAG, "listener error", err); return@addSnapshotListener
            }
            if (snap == null || !snap.exists() || snap.metadata.hasPendingWrites()) return@addSnapshotListener
            LockController.handle(app, ref, snap)
            PolicyEnforcer.handle(app, prefs, snap)
            SelfUpdater.handle(app, prefs, snap)
        }
        // Tahap 4: keputusan orang tua per aplikasi.
        appsRegistration?.remove()
        appsRegistration = ref.collection(Col.APPS).addSnapshotListener { snap, err ->
            if (err != null) {
                Log.w(TAG, "apps listener error", err); return@addSnapshotListener
            }
            if (snap == null || snap.metadata.hasPendingWrites()) return@addSnapshotListener
            AppGuard.applyStatuses(app, childUid, snap)
        }
    }

    @Synchronized
    fun stop() {
        registration?.remove()
        registration = null
        appsRegistration?.remove()
        appsRegistration = null
        uid = null
    }
}
