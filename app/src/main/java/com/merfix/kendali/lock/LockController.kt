package com.merfix.kendali.lock

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.Build
import android.util.Log
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.merfix.kendali.admin.DeviceOwnerHelper
import com.merfix.kendali.admin.KendaliAdminReceiver
import com.merfix.kendali.apps.AppGuard
import com.merfix.kendali.data.AppPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LockState(val locked: Boolean, val reason: String?, val byCharging: Boolean = false)

/**
 * Pusat logika kunci di HP anak. HP terkunci kalau salah satu berlaku:
 * - kunci manual dari orang tua (field `lock` di devices/{childUid}), atau
 * - "Kunci saat di-charge" aktif (`policy.lockWhileCharging`) dan HP sedang di-charge.
 *
 * Status terakhir disimpan di AppPrefs, jadi tetap berlaku saat offline / restart.
 * [LockActivity] dibuka saat terkunci dan menutup diri saat terbuka.
 */
object LockController {
    private const val TAG = "LockController"
    const val TITLE_CHARGING = "HP terkunci."
    const val REASON_CHARGING = "HP sedang di charge tidak boleh digunakan. Agar baterai awet tunggu sampai penuh."

    private lateinit var prefs: AppPrefs
    private val _state = MutableStateFlow(LockState(false, null))
    val state: StateFlow<LockState> = _state.asStateFlow()

    @Volatile private var charging = false

    fun init(context: Context, prefs: AppPrefs) {
        this.prefs = prefs
        charging = ChargingMonitor.isCharging(context)
        recompute(context, startActivity = false)
        allowLockTask(context)
    }

    /** Dipanggil [com.merfix.kendali.guard.CommandListener] setiap dokumen perangkat berubah. */
    fun handle(context: Context, ref: DocumentReference, snap: DocumentSnapshot) {
        val lock = snap.get("lock") as? Map<*, *>
        val locked = lock?.get("locked") as? Boolean ?: false
        val reason = (lock?.get("reason") as? String)?.takeIf { it.isNotBlank() }
        val commandAt = lock?.get("at") as? Timestamp

        prefs.locked = locked
        prefs.lockReason = reason
        prefs.lockWhileCharging = snap.getBoolean("policy.lockWhileCharging") ?: false
        recompute(context)

        // Konfirmasi ke orang tua, sekali per perintah kunci manual.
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

    /** Dipanggil [ChargingMonitor] saat charger dicolok / dicabut. */
    fun onChargingChanged(context: Context, isCharging: Boolean) {
        if (charging == isCharging) return
        charging = isCharging
        recompute(context)
    }

    private fun recompute(context: Context, startActivity: Boolean = true) {
        if (!::prefs.isInitialized) return
        val manual = prefs.locked
        val byCharging = prefs.lockWhileCharging && charging && prefs.isChildPaired
        val newState = when {
            manual -> LockState(true, prefs.lockReason)
            byCharging -> LockState(true, REASON_CHARGING, byCharging = true)
            else -> LockState(false, null)
        }
        val wasLocked = _state.value.locked
        _state.value = newState
        if (newState.locked && startActivity) LockActivity.start(context)

        // Bekukan semua aplikasi selama terkunci; buka lagi saat kunci dilepas.
        if (prefs.isChildPaired) {
            if (newState.locked && (!wasLocked || prefs.lockFrozen.isEmpty())) {
                AppGuard.freezeForLock(context, prefs)
            } else if (!newState.locked && (wasLocked || prefs.lockFrozen.isNotEmpty())) {
                AppGuard.unfreezeAfterLock(context, prefs)
            }
        }
    }

    /** Dipanggil saat aplikasi dibuka / kembali ke depan: kalau seharusnya terkunci, kunci lagi. */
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
