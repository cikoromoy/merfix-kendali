package com.merfix.kendali.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/** Dipakai HP orang tua untuk melihat dan mengatur aplikasi di HP anak. */
class AppRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    private fun col(deviceId: String) =
        db.collection(Col.DEVICES).document(deviceId).collection(Col.APPS)

    fun observeApps(deviceId: String): Flow<List<ChildApp>> = callbackFlow {
        val reg = col(deviceId).addSnapshotListener { snap, err ->
            if (err != null) {
                close(err); return@addSnapshotListener
            }
            val list = snap?.documents.orEmpty().map { d ->
                ChildApp(
                    packageName = d.id,
                    label = d.getString("label") ?: d.id,
                    versionName = d.getString("versionName") ?: "",
                    status = d.getString("status") ?: AppStatus.ALLOWED,
                    isSystem = d.getBoolean("isSystem") ?: false,
                    isStore = d.getBoolean("isStore") ?: false,
                    protected = d.getBoolean("protected") ?: false,
                    requestedAt = d.getTimestamp("requestedAt"),
                )
            }.sortedWith(compareBy({ it.status != AppStatus.PENDING }, { it.label.lowercase() }))
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    /** status: allowed | blocked | rejected (rejected = uninstall otomatis di HP anak). */
    suspend fun setStatus(deviceId: String, pkg: String, status: String) {
        col(deviceId).document(pkg).update(
            mapOf("status" to status, "decidedAt" to FieldValue.serverTimestamp())
        ).await()
    }

    /** Semua permintaan install yang menunggu, dari semua HP anak milik orang tua ini. */
    suspend fun pendingRequests(parentUid: String): List<PendingRequest> {
        val devices = db.collection(Col.DEVICES).whereEqualTo("parentUid", parentUid).get().await()
        return devices.documents.flatMap { d ->
            val name = d.getString("name") ?: "HP anak"
            col(d.id).whereEqualTo("status", AppStatus.PENDING).get().await().documents.map { a ->
                PendingRequest(
                    deviceId = d.id,
                    deviceName = name,
                    app = ChildApp(
                        packageName = a.id,
                        label = a.getString("label") ?: a.id,
                        versionName = a.getString("versionName") ?: "",
                        status = AppStatus.PENDING,
                        isSystem = a.getBoolean("isSystem") ?: false,
                        isStore = a.getBoolean("isStore") ?: false,
                        protected = a.getBoolean("protected") ?: false,
                        requestedAt = a.getTimestamp("requestedAt"),
                    ),
                )
            }
        }
    }
}

data class PendingRequest(val deviceId: String, val deviceName: String, val app: ChildApp)
