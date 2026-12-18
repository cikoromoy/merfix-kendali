package com.merfix.kendali.data

import com.google.firebase.Timestamp

/**
 * Struktur Firestore:
 *
 * pairings/{kode6digit}
 *   parentUid: String, claimedBy: String?, createdAt, expiresAt: Timestamp
 *
 * devices/{childUid}          (childUid = UID anonim HP anak)
 *   parentUid, pairingCode, name, model, androidVersion,
 *   isDeviceOwner: Boolean, appVersion, lastSeen: Timestamp, pairedAt: Timestamp
 */
data class ChildDevice(
    val id: String,
    val name: String,
    val model: String,
    val androidVersion: String,
    val isDeviceOwner: Boolean,
    val appVersion: String,
    val lastSeen: Timestamp?,
)

object Col {
    const val PAIRINGS = "pairings"
    const val DEVICES = "devices"
}
