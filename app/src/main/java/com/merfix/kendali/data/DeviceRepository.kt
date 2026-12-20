package com.merfix.kendali.data

import android.content.Context
import android.os.Build
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
import com.merfix.kendali.BuildConfigInfo
import com.merfix.kendali.admin.DeviceOwnerHelper
import com.merfix.kendali.guard.PolicyEnforcer
import com.google.firebase.Timestamp
import java.util.Date
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class DeviceRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    /** Daftar HP anak milik orang tua ini, realtime. */
    fun observeDevices(parentUid: String): Flow<List<ChildDevice>> = callbackFlow {
        val reg = db.collection(Col.DEVICES)
            .whereEqualTo("parentUid", parentUid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err); return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().map { d ->
                    ChildDevice(
                        id = d.id,
                        name = d.getString("name") ?: "HP Anak",
                        model = d.getString("model") ?: "-",
                        androidVersion = d.getString("androidVersion") ?: "-",
                        isDeviceOwner = d.getBoolean("isDeviceOwner") ?: false,
                        appVersion = d.getString("appVersion") ?: "-",
                        lastSeen = d.getTimestamp("lastSeen"),
                        lock = LockInfo(
                            locked = d.getBoolean("lock.locked") ?: false,
                            reason = d.getString("lock.reason"),
                            commandAt = d.getTimestamp("lock.at", ESTIMATE),
                            applied = d.getBoolean("lockApplied") ?: false,
                            appliedAt = d.getTimestamp("lockAppliedAt"),
                        ),
                        security = SecurityInfo(
                            reported = d.contains("security"),
                            restrictions = (d.get("security.restrictions") as? List<*>)
                                ?.filterIsInstance<String>().orEmpty(),
                            uninstallBlocked = d.getBoolean("security.uninstallBlocked") ?: false,
                            debuggingAllowed = d.getBoolean("security.debuggingAllowed") ?: true,
                            debuggingAllowedUntil = d.getLong("security.debuggingAllowedUntil"),
                            appsControlAllowedUntil = d.getLong("security.appsControlAllowedUntil"),
                            batteryUnrestricted = d.getBoolean("security.batteryUnrestricted") ?: false,
                        ),
                        debugAllowedUntil = d.getTimestamp("policy.allowDebuggingUntil"),
                        appsControlAllowedUntil = d.getTimestamp("policy.allowAppsControlUntil"),
                        pendingApps = d.getLong("pendingApps")?.toInt() ?: 0,
                        lockWhileCharging = d.getBoolean("policy.lockWhileCharging") ?: false,
                        charging = d.getBoolean("charging") ?: false,
                        lightMode = d.getString("policy.mode") == "light",
                        update = UpdateInfo(
                            requestedAt = d.getTimestamp("policy.updateRequestedAt", ESTIMATE),
                            state = d.getString("updateStatus.state"),
                            message = d.getString("updateStatus.message"),
                            at = d.getTimestamp("updateStatus.at"),
                        ),
                    )
                }.sortedBy { it.name }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    /** Dipanggil HP orang tua: kirim perintah kunci / buka. */
    suspend fun setLock(deviceId: String, parentUid: String, locked: Boolean, reason: String?) {
        db.collection(Col.DEVICES).document(deviceId).update(
            "lock", mapOf(
                "locked" to locked,
                "reason" to reason?.trim()?.takeIf { it.isNotEmpty() },
                "by" to parentUid,
                "at" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    /**
     * Dipanggil HP orang tua: izinkan USB debugging di HP anak selama [minutes] menit
     * (untuk memasang update aplikasi). [minutes] = 0 mencabut izin.
     */
    suspend fun setDebugAllowance(deviceId: String, parentUid: String, minutes: Int) {
        val until = if (minutes > 0) Timestamp(Date(System.currentTimeMillis() + minutes * 60_000L)) else null
        db.collection(Col.DEVICES).document(deviceId).update(
            mapOf(
                "policy.allowDebuggingUntil" to until,
                "policy.by" to parentUid,
                "policy.at" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    /**
     * Dipanggil HP orang tua: izinkan kelola aplikasi di HP anak (hapus data, force stop,
     * uninstall aplikasi lain) selama [minutes] menit. [minutes] = 0 mencabut izin.
     */
    suspend fun setAppsControlAllowance(deviceId: String, parentUid: String, minutes: Int) {
        val until = if (minutes > 0) Timestamp(Date(System.currentTimeMillis() + minutes * 60_000L)) else null
        db.collection(Col.DEVICES).document(deviceId).update(
            mapOf(
                "policy.allowAppsControlUntil" to until,
                "policy.by" to parentUid,
                "policy.at" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    /** Dipanggil HP orang tua: minta HP anak mengunduh & memasang versi terbaru aplikasi. */
    suspend fun requestUpdate(deviceId: String, parentUid: String) {
        db.collection(Col.DEVICES).document(deviceId).update(
            mapOf(
                "policy.updateRequestedAt" to FieldValue.serverTimestamp(),
                "policy.by" to parentUid,
                "policy.at" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    /** Dipanggil HP orang tua: ganti Mode Lengkap / Ringan untuk satu HP anak. */
    suspend fun setLightMode(deviceId: String, parentUid: String, light: Boolean) {
        db.collection(Col.DEVICES).document(deviceId).update(
            mapOf(
                "policy.mode" to if (light) "light" else "full",
                "policy.by" to parentUid,
                "policy.at" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    /** Dipanggil HP orang tua: kunci otomatis HP anak selama di-charge. */
    suspend fun setLockWhileCharging(deviceId: String, parentUid: String, enabled: Boolean) {
        db.collection(Col.DEVICES).document(deviceId).update(
            mapOf(
                "policy.lockWhileCharging" to enabled,
                "policy.by" to parentUid,
                "policy.at" to FieldValue.serverTimestamp(),
            )
        ).await()
    }

    suspend fun removeDevice(deviceId: String) {
        db.collection(Col.DEVICES).document(deviceId).delete().await()
    }

    /** Dipanggil HP anak: perbarui status dan waktu terakhir aktif. */
    suspend fun heartbeat(context: Context, childUid: String) {
        val security = PolicyEnforcer.lastReport ?: PolicyEnforcer.apply(context, appPrefs(context))
        db.collection(Col.DEVICES).document(childUid).set(
            mapOf(
                "security" to security.toMap(),
                "charging" to com.merfix.kendali.lock.ChargingMonitor.isCharging(context),
                "isDeviceOwner" to DeviceOwnerHelper.isDeviceOwner(context),
                "appVersion" to BuildConfigInfo.versionName(context),
                "androidVersion" to Build.VERSION.RELEASE,
                "lastSeen" to FieldValue.serverTimestamp(),
            ),
            SetOptions.merge(),
        ).await()
    }

    companion object {
        private fun appPrefs(context: Context) =
            (context.applicationContext as com.merfix.kendali.KendaliApp).prefs

        fun deviceInfo(context: Context): Map<String, Any?> = mapOf(
            "name" to "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
            "model" to Build.MODEL,
            "androidVersion" to Build.VERSION.RELEASE,
            "isDeviceOwner" to DeviceOwnerHelper.isDeviceOwner(context),
            "appVersion" to BuildConfigInfo.versionName(context),
        )
    }
}
