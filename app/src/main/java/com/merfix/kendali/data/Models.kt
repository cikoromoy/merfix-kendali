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
 *   lock: { locked: Boolean, reason: String?, by: String, at: Timestamp }   (ditulis orang tua)
 *   lockApplied: Boolean, lockAppliedAt: Timestamp                          (ditulis HP anak)
 *   policy: { allowDebuggingUntil: Timestamp?, allowAppsControlUntil: Timestamp?,
 *             lockWhileCharging: Boolean,
 *             by: String, at: Timestamp }                                  (ditulis orang tua)
 *   charging: Boolean                                                      (ditulis HP anak)
 *   policy.updateRequestedAt: Timestamp   → perintah update aplikasi dari orang tua
 *   policy.mode: "full" | "light"         → Mode Lengkap / Ringan (default full)
 *   updateStatus: { state, message, at }  → laporan proses update dari HP anak
 *   security: { deviceOwner, restrictions: [String], uninstallBlocked,
 *               debuggingAllowed, debuggingAllowedUntil: Long?, batteryUnrestricted } (ditulis HP anak)
 *   pendingApps: Int                                                       (ditulis HP anak)
 *
 * devices/{childUid}/apps/{packageName}
 *   label, versionName, installedAt: Long, isSystem, isStore, protected,
 *   status: allowed|blocked|pending|rejected, requestedAt, decidedAt
 *   (HP anak membuat dokumen; hanya orang tua yang boleh mengubah status)
 */
data class ChildDevice(
    val id: String,
    val name: String,
    val model: String,
    val androidVersion: String,
    val isDeviceOwner: Boolean,
    val appVersion: String,
    val lastSeen: Timestamp?,
    val lock: LockInfo,
    val security: SecurityInfo,
    /** Izin USB debugging sementara yang diberikan orang tua (perintah). */
    val debugAllowedUntil: Timestamp?,
    /** Izin kelola aplikasi sementara yang diberikan orang tua (perintah). */
    val appsControlAllowedUntil: Timestamp?,
    val pendingApps: Int,
    val lockWhileCharging: Boolean,
    val charging: Boolean,
    val update: UpdateInfo,
    /** Mode Ringan: hanya kunci yang berlaku, aplikasi & Setelan bebas. */
    val lightMode: Boolean,
) {
    /** HP anak sedang terkunci karena di-charge (dan tidak sedang dikunci manual). */
    val lockedByCharging: Boolean get() = lockWhileCharging && charging && !lock.effectiveLocked

    /** Dianggap offline kalau tidak ada kabar lebih dari 30 menit (heartbeat tiap 15 menit). */
    fun isOnline(now: Long): Boolean =
        lastSeen != null && now - lastSeen.toDate().time < 30 * 60_000L
}

data class UpdateInfo(
    val requestedAt: Timestamp?,
    /** queued | downloading | installing | done | failed (null = belum pernah) */
    val state: String?,
    val message: String?,
    val at: Timestamp?,
) {
    val inProgress: Boolean get() = state in setOf("queued", "downloading", "installing")
}

data class SecurityInfo(
    val reported: Boolean,
    val restrictions: List<String>,
    val uninstallBlocked: Boolean,
    val debuggingAllowed: Boolean,
    val debuggingAllowedUntil: Long?,
    val appsControlAllowedUntil: Long?,
    val batteryUnrestricted: Boolean,
) {
    fun has(restriction: String) = restriction in restrictions
}

data class LockInfo(
    /** Perintah terakhir dari orang tua. */
    val locked: Boolean,
    val reason: String?,
    val commandAt: Timestamp?,
    /** Konfirmasi dari HP anak. */
    val applied: Boolean,
    val appliedAt: Timestamp?,
) {
    /** Perintah sudah dikirim tapi HP anak belum mengonfirmasi. */
    val pending: Boolean
        get() = commandAt != null && (appliedAt == null || appliedAt < commandAt)

    /** Status yang benar-benar berlaku di HP anak saat ini. */
    val effectiveLocked: Boolean get() = if (pending) applied else locked
}

object Col {
    const val PAIRINGS = "pairings"
    const val DEVICES = "devices"
    const val APPS = "apps"
}

object AppStatus {
    const val ALLOWED = "allowed"
    const val BLOCKED = "blocked"
    const val PENDING = "pending"
    const val REJECTED = "rejected"
}

data class ChildApp(
    val packageName: String,
    val label: String,
    val versionName: String,
    val status: String,
    val isSystem: Boolean,
    val isStore: Boolean,
    val protected: Boolean,
    val requestedAt: Timestamp?,
)
