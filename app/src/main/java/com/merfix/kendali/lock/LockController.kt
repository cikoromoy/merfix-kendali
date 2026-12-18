package com.merfix.kendali.lock

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.Build
import android.util.Log
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.merfix.kendali.admin.DeviceOwnerHelper
import com.merfix.kendali.admin.KendaliAdminReceiver
import com.merfix.kendali.data.AppPrefs
import com.merfix.kendali.data.Col
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LockState(val locked: Boolean, val reason: String?)

/**
 * Pusat logika kunci di HP anak.
 * - Mendengarkan field `lock` di devices/{childUid} (realtime).
 * - Menyimpan status terakhir ke AppPrefs, jadi tetap terkunci saat offline / restart.
 * - Membuka [LockActivity] saat terkunci; LockActivity menutup diri saat dibuka.
 * - Mengirim konfirmasi `lockAppliedAt` ke Firestore setelah perintah dijalankan.
 *
 * Tahap 2: listener hidup selama proses aplikasi hidup. Tahap 3 memindahkannya ke foreground service.
 */
object LockController {
    private const val TAG = "LockController"

    private lateinit var prefs: AppPrefs
    private val _state = MutableStateFlow(LockState(false, null))
    val state: StateFlow<LockState> = _state.asStateFlow()

    private var registration: ListenerRegistration? = null
    private var listeningUid: String? = null

    fun init(context: Context, prefs: AppPrefs) {
        this.prefs = prefs
        _state.value = LockState(prefs.locked, prefs.lockReason)
        allowLockTask(context)
    }

    fun startListening(context: Context, childUid: String) {
        if (listeningUid == childUid && registration != null) return
        registration?.remove()
        listeningUid = childUid
        val app = context.applicationContext
        val ref = FirebaseFirestore.getInstance().collection(Col.DEVICES).document(childUid)

        registration = ref.addSnapshotListener { snap, err ->
            if (err != null) {
                Log.w(TAG, "listener error", err); return@addSnapshotListener
            }
            if (snap == null || !snap.exists() || snap.metadata.hasPendingWrites()) return@addSnapshotListener

            val lock = snap.get("lock") as? Map<*, *>
            val locked = lock?.get("locked") as? Boolean ?: false
            val reason = (lock?.get("reason") as? String)?.takeIf { it.isNotBlank() }
            val commandAt = lock?.get("at") as? Timestamp
            apply(app, LockState(locked, reason))

            // Konfirmasi ke orang tua, sekali per perintah.
            val appliedAt = snap.getTimestamp("lockAppliedAt")
            if (commandAt != null && (appliedAt == null || appliedAt < commandAt)) {
                ref.update(
                    mapOf(
                        "lockApplied" to locked,
                        "lockAppliedAt" to FieldValue.serverTimestamp(),
                        "lastSeen" to FieldValue.serverTimestamp(),
                    )
                ).addOnFailureListener { Log.w(TAG, "ack gagal", it) }
            }
        }
    }

    fun stopListening() {
        registration?.remove()
        registration = null
        listeningUid = null
    }

    private fun apply(context: Context, newState: LockState) {
        prefs.locked = newState.locked
        prefs.lockReason = newState.reason
        _state.value = newState
        if (newState.locked) LockActivity.start(context)
    }

    /** Dipanggil saat aplikasi dibuka / kembali ke depan: kalau status terakhir terkunci, kunci lagi. */
    fun enforce(context: Context) {
        if (::prefs.isInitialized && prefs.isChildPaired && _state.value.locked) {
            LockActivity.start(context)
        }
    }

    /**
     * Daftarkan aplikasi ini sebagai satu-satunya yang boleh jalan dalam mode kiosk,
     * dan matikan Home / Recent / notifikasi / menu power selama terkunci.
     */
    fun allowLockTask(context: Context) {
        if (!DeviceOwnerHelper.isDeviceOwner(context)) return
        val dpm = DeviceOwnerHelper.dpm(context)
        val admin = KendaliAdminReceiver.component(context)
        runCatching {
            dpm.setLockTaskPackages(admin, arrayOf(context.packageName))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                dpm.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_NONE)
            }
        }.onFailure { Log.w(TAG, "setLockTaskPackages gagal", it) }
    }
}
