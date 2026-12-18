package com.merfix.kendali.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.util.Date
import kotlin.random.Random

class PairingException(message: String) : Exception(message)

class PairingRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    /** Dipanggil di HP orang tua. Membuat kode 6 digit yang berlaku [validMinutes] menit. */
    suspend fun createPairing(parentUid: String, validMinutes: Int = 10): String {
        repeat(5) {
            val code = Random.nextInt(0, 1_000_000).toString().padStart(6, '0')
            val ref = db.collection(Col.PAIRINGS).document(code)
            val created = runCatching {
                db.runTransaction { tx ->
                    val snap = tx.get(ref)
                    // Kode lama milik orang lain yang masih aktif: coba kode lain.
                    if (snap.exists()) throw PairingException("dipakai")
                    tx.set(
                        ref, mapOf(
                            "parentUid" to parentUid,
                            "claimedBy" to null,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "expiresAt" to Timestamp(Date(System.currentTimeMillis() + validMinutes * 60_000L)),
                        )
                    )
                }.await()
            }.isSuccess
            if (created) return code
        }
        throw PairingException("Gagal membuat kode, coba lagi.")
    }

    /**
     * Dipanggil di HP anak (sudah login anonim). Mengklaim kode lalu mendaftarkan perangkat
     * dalam satu transaksi. Mengembalikan parentUid.
     */
    suspend fun claimPairing(
        code: String,
        childUid: String,
        deviceInfo: Map<String, Any?>,
    ): String {
        val pairingRef = db.collection(Col.PAIRINGS).document(code)
        val deviceRef = db.collection(Col.DEVICES).document(childUid)
        return db.runTransaction { tx ->
            val snap = tx.get(pairingRef)
            if (!snap.exists()) throw PairingException("Kode tidak ditemukan.")
            val expiresAt = snap.getTimestamp("expiresAt")
            if (expiresAt == null || expiresAt.toDate().before(Date())) {
                throw PairingException("Kode sudah kedaluwarsa. Buat kode baru di HP orang tua.")
            }
            if (snap.getString("claimedBy") != null) throw PairingException("Kode sudah dipakai.")
            val parentUid = snap.getString("parentUid") ?: throw PairingException("Kode tidak valid.")

            tx.update(pairingRef, "claimedBy", childUid)
            tx.set(
                deviceRef,
                deviceInfo + mapOf(
                    "parentUid" to parentUid,
                    "pairingCode" to code,
                    "pairedAt" to FieldValue.serverTimestamp(),
                    "lastSeen" to FieldValue.serverTimestamp(),
                )
            )
            parentUid
        }.await()
    }

    suspend fun deletePairing(code: String) {
        runCatching { db.collection(Col.PAIRINGS).document(code).delete().await() }
    }
}
