package com.merfix.kendali.data

import android.content.Context
import android.os.Build
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
import com.merfix.kendali.BuildConfigInfo
import com.merfix.kendali.admin.DeviceOwnerHelper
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

    suspend fun removeDevice(deviceId: String) {
        db.collection(Col.DEVICES).document(deviceId).delete().await()
    }

    /** Dipanggil HP anak: perbarui status dan waktu terakhir aktif. */
    suspend fun heartbeat(context: Context, childUid: String) {
        db.collection(Col.DEVICES).document(childUid).set(
            mapOf(
                "isDeviceOwner" to DeviceOwnerHelper.isDeviceOwner(context),
                "appVersion" to BuildConfigInfo.versionName(context),
                "androidVersion" to Build.VERSION.RELEASE,
                "lastSeen" to FieldValue.serverTimestamp(),
            ),
            SetOptions.merge(),
        ).await()
    }

    companion object {
        fun deviceInfo(context: Context): Map<String, Any?> = mapOf(
            "name" to "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
            "model" to Build.MODEL,
            "androidVersion" to Build.VERSION.RELEASE,
            "isDeviceOwner" to DeviceOwnerHelper.isDeviceOwner(context),
            "appVersion" to BuildConfigInfo.versionName(context),
        )
    }
}
