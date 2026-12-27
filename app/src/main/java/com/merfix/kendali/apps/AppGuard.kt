package com.merfix.kendali.apps

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.QuerySnapshot
import com.merfix.kendali.admin.DeviceOwnerHelper
import com.merfix.kendali.admin.KendaliAdminReceiver
import com.merfix.kendali.data.AppPrefs
import com.merfix.kendali.data.AppStatus
import com.merfix.kendali.data.Col
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Collections

/**
 * Kontrol aplikasi di HP anak (Tahap 4).
 *
 * - Aplikasi yang sudah ada saat pertama kali sinkron → "allowed" (baseline).
 * - Aplikasi baru setelah itu → langsung dibekukan (suspend) dan dilaporkan "pending".
 * - Orang tua memutuskan: allowed (dibuka), blocked (dibekukan), rejected (di-uninstall otomatis).
 * - Status pembekuan disimpan oleh sistem Android, jadi tetap berlaku walau offline / restart.
 */
object AppGuard {
    private const val TAG = "AppGuard"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val db get() = FirebaseFirestore.getInstance()
    private val uninstalling = Collections.synchronizedSet(mutableSetOf<String>())
    private var lastPendingCount = -1
    private var lastSnap: QuerySnapshot? = null
    private var lastUid: String? = null

    private fun light(context: Context) =
        (context.applicationContext as com.merfix.kendali.KendaliApp).prefs.lightMode
    private var receiver: BroadcastReceiver? = null

    private fun appsCol(uid: String) =
        db.collection(Col.DEVICES).document(uid).collection(Col.APPS)

    // ---------- Sinkronisasi daftar aplikasi ----------

    /** Samakan daftar aplikasi terpasang dengan Firestore. Dipanggil saat service mulai & tiap 15 menit. */
    suspend fun fullSync(context: Context, prefs: AppPrefs, uid: String) {
        val installed = AppInventory.launchable(context)
        val protected = AppInventory.protectedPackages(context)
        val existing = runCatching { appsCol(uid).get().await() }
            .onFailure { Log.w(TAG, "gagal membaca daftar aplikasi", it) }
            .getOrNull() ?: return

        val baseline = !prefs.appsBaselineDone
        val known = existing.documents.associateBy { it.id }
        val batch = db.batch()
        val newPending = mutableListOf<String>()

        installed.values.forEach { app ->
            val doc = known[app.packageName]
            val ref = appsCol(uid).document(app.packageName)
            if (doc == null) {
                val status = if (baseline || prefs.lightMode || app.packageName in protected) AppStatus.ALLOWED
                else AppStatus.PENDING
                if (status == AppStatus.PENDING) newPending += app.packageName
                batch.set(ref, app.toFirestore(status, protected))
            } else if (doc.getString("versionName") != app.versionName) {
                batch.update(ref, mapOf("versionName" to app.versionName, "label" to app.label))
            }
        }
        known.keys.filter { it !in installed }.forEach { batch.delete(appsCol(uid).document(it)) }

        if (newPending.isNotEmpty()) setSuspended(context, newPending, true)
        runCatching { batch.commit().await() }
            .onSuccess { if (baseline) prefs.appsBaselineDone = true }
            .onFailure { Log.w(TAG, "commit sinkron gagal", it) }
    }

    private fun InstalledApp.toFirestore(status: String, protected: Set<String>) = mapOf(
        "label" to label,
        "versionName" to versionName,
        "installedAt" to installedAt,
        "isSystem" to isSystem,
        "isStore" to (packageName in AppInventory.STORE_PACKAGES),
        "protected" to (packageName in protected),
        "status" to status,
        "requestedAt" to FieldValue.serverTimestamp(),
    )

    // ---------- Event install / uninstall (realtime) ----------

    fun registerPackageReceiver(context: Context, prefs: AppPrefs, uidProvider: () -> String?) {
        if (receiver != null) return
        val app = context.applicationContext
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val pkg = intent.data?.schemeSpecificPart ?: return
                val replacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
                val uid = uidProvider()
                when (intent.action) {
                    Intent.ACTION_PACKAGE_ADDED -> if (!replacing) onInstalled(app, prefs, uid, pkg)
                    Intent.ACTION_PACKAGE_FULLY_REMOVED -> onRemoved(uid, pkg)
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_FULLY_REMOVED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(app, r, filter, ContextCompat.RECEIVER_EXPORTED)
        receiver = r
    }

    private fun onInstalled(context: Context, prefs: AppPrefs, uid: String?, pkg: String) {
        if (!prefs.appsBaselineDone) return // belum ada baseline: biar fullSync yang mengurus
        if (!AppInventory.isLaunchable(context, pkg)) return
        if (pkg in AppInventory.protectedPackages(context)) return

        // Mode Ringan: tidak perlu persetujuan, cukup dicatat sebagai diizinkan.
        val status = if (prefs.lightMode) AppStatus.ALLOWED else AppStatus.PENDING
        // Mode Lengkap: bekukan dulu, lapor kemudian (tetap terkunci walau sedang offline).
        if (status == AppStatus.PENDING) setSuspended(context, listOf(pkg), true)
        val info = AppInventory.info(context, pkg) ?: return
        if (uid == null) return
        scope.launch {
            runCatching {
                appsCol(uid).document(pkg)
                    .set(info.toFirestore(status, emptySet())).await()
            }.onFailure { Log.w(TAG, "lapor install gagal: $pkg", it) }
        }
    }

    private fun onRemoved(uid: String?, pkg: String) {
        uninstalling.remove(pkg)
        if (uid == null) return
        scope.launch { runCatching { appsCol(uid).document(pkg).delete().await() } }
    }

    // ---------- Menerapkan keputusan orang tua ----------

    /** Dipanggil CommandListener setiap subkoleksi apps berubah. */
    fun applyStatuses(context: Context, uid: String, snap: QuerySnapshot) {
        lastSnap = snap
        lastUid = uid
        val installed = AppInventory.launchable(context).keys
        val protected = AppInventory.protectedPackages(context)
        val suspend = mutableListOf<String>()
        val unsuspend = mutableListOf<String>()
        var pending = 0

        val lightMode = light(context)
        snap.documents.forEach { doc ->
            val pkg = doc.id
            if (pkg !in installed || pkg in protected) return@forEach
            // Mode Ringan: semua aplikasi bebas dipakai, keputusan lama diabaikan.
            if (lightMode) { unsuspend += pkg; return@forEach }
            when (doc.getString("status")) {
                AppStatus.ALLOWED -> unsuspend += pkg
                AppStatus.BLOCKED -> suspend += pkg
                AppStatus.PENDING -> { suspend += pkg; pending++ }
                AppStatus.REJECTED -> { suspend += pkg; uninstall(context, pkg) }
            }
        }
        if (suspend.isNotEmpty()) setSuspended(context, suspend, true)
        // Selama HP terkunci, semua aplikasi sengaja dibekukan; jangan dibuka di sini.
        val lockedNow = com.merfix.kendali.lock.LockController.state.value.locked
        if (unsuspend.isNotEmpty() && !lockedNow) setSuspended(context, unsuspend, false)

        if (pending != lastPendingCount) {
            lastPendingCount = pending
            db.collection(Col.DEVICES).document(uid).update("pendingApps", pending)
        }
    }

    /**
     * Saat HP terkunci: bekukan semua aplikasi yang bisa dibuka anak (kecuali launcher, Telepon,
     * dan aplikasi ini), supaya game/video langsung berhenti dan tidak bisa dipakai.
     */
    fun freezeForLock(context: Context, prefs: AppPrefs) {
        val pkgs = AppInventory.launchable(context).keys - AppInventory.protectedPackages(context)
        if (pkgs.isEmpty()) return
        setSuspended(context, pkgs.toList(), true)
        prefs.lockFrozen = prefs.lockFrozen + pkgs
    }

    /** Saat kunci dilepas: buka lagi yang dibekukan karena kunci, lalu terapkan ulang keputusan orang tua. */
    fun unfreezeAfterLock(context: Context, prefs: AppPrefs) {
        val frozen = prefs.lockFrozen
        if (frozen.isNotEmpty()) setSuspended(context, frozen.toList(), false)
        prefs.lockFrozen = emptySet()
        reapply(context) // aplikasi yang memang diblokir/menunggu persetujuan dibekukan lagi
    }

    /** Dipanggil saat mode Lengkap/Ringan berubah: terapkan ulang status terakhir. */
    fun reapply(context: Context) {
        val snap = lastSnap ?: return
        val uid = lastUid ?: return
        applyStatuses(context, uid, snap)
    }

    private fun setSuspended(context: Context, pkgs: List<String>, suspended: Boolean) {
        if (!DeviceOwnerHelper.isDeviceOwner(context)) return
        runCatching {
            val failed = DeviceOwnerHelper.dpm(context).setPackagesSuspended(
                KendaliAdminReceiver.component(context), pkgs.toTypedArray(), suspended,
            )
            if (failed.isNotEmpty()) Log.w(TAG, "tidak bisa (un)suspend: ${failed.joinToString()}")
        }.onFailure { Log.w(TAG, "setPackagesSuspended gagal", it) }
    }

    /** Uninstall senyap; hanya bisa tanpa dialog kalau aplikasi ini Device Owner. */
    private fun uninstall(context: Context, pkg: String) {
        if (!DeviceOwnerHelper.isDeviceOwner(context)) return
        if (!uninstalling.add(pkg)) return
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val result = PendingIntent.getBroadcast(
            context, pkg.hashCode(),
            Intent(context, UninstallResultReceiver::class.java).putExtra(UninstallResultReceiver.EXTRA_PKG, pkg),
            flags,
        )
        runCatching { context.packageManager.packageInstaller.uninstall(pkg, result.intentSender) }
            .onFailure {
                uninstalling.remove(pkg)
                Log.w(TAG, "uninstall gagal: $pkg", it)
            }
    }

    fun onUninstallFailed(pkg: String) {
        uninstalling.remove(pkg)
    }
}
