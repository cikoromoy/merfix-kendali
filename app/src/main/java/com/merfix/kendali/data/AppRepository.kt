package com.merfix.kendali.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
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

    /** Simpan token FCM HP orang tua supaya Cloud Function bisa mengirim notifikasi. */
    suspend fun registerFcmToken(parentUid: String, token: String? = null) {
        val t = token ?: FirebaseMessaging.getInstance().token.await()
        db.collection(Col.USERS).document(parentUid)
            .set(mapOf("fcmTokens" to FieldValue.arrayUnion(t)), com.google.firebase.firestore.SetOptions.merge())
            .await()
    }
}
