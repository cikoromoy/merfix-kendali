package com.merfix.kendali.guard

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.UserManager
import android.util.Log
import com.google.firebase.firestore.DocumentSnapshot
import com.merfix.kendali.BuildConfig
import com.merfix.kendali.admin.DeviceOwnerHelper
import com.merfix.kendali.admin.KendaliAdminReceiver
import com.merfix.kendali.data.AppPrefs
import com.merfix.kendali.lock.LockController

/** Hasil penerapan kebijakan, dilaporkan ke HP orang tua (field `security`). */
data class SecurityReport(
    val deviceOwner: Boolean,
    val restrictions: List<String>,
    val uninstallBlocked: Boolean,
    val debuggingAllowed: Boolean,
    val debuggingAllowedUntil: Long,
    val batteryUnrestricted: Boolean,
    val appsControlAllowedUntil: Long = 0,
    val lightMode: Boolean = false,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "deviceOwner" to deviceOwner,
        "restrictions" to restrictions,
        "uninstallBlocked" to uninstallBlocked,
        "debuggingAllowed" to debuggingAllowed,
        "debuggingAllowedUntil" to debuggingAllowedUntil.takeIf { it > 0 },
        "batteryUnrestricted" to batteryUnrestricted,
        "appsControlAllowedUntil" to appsControlAllowedUntil.takeIf { it > System.currentTimeMillis() },
        "lightMode" to lightMode,
    )
}

/**
 * Menerapkan restriction Device Owner supaya aplikasi tidak bisa dimatikan atau diakali.
 * Aman dipanggil berulang (idempoten); GuardService memanggilnya tiap menit.
 */
object PolicyEnforcer {
    private const val TAG = "PolicyEnforcer"

    /** Restriction yang hanya aktif di Mode Lengkap. */
    private val FULL_RESTRICTIONS = buildList {
        add(UserManager.DISALLOW_FACTORY_RESET)
        add(UserManager.DISALLOW_ADD_USER)
        add(UserManager.DISALLOW_REMOVE_USER)
        add(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            add(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY)
        }
        add(UserManager.DISALLOW_CONFIG_DATE_TIME)    // supaya jadwal (Tahap 5) tidak diakali ganti jam
    }

    /** Larangan install yang perlu dibuka sebentar saat aplikasi ini meng-update dirinya. */
    val INSTALL_RESTRICTIONS: Set<String> = buildSet {
        add(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            add(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY)
        }
    }

    /** Buka larangan install selama [minutes] menit untuk update aplikasi ini sendiri. */
    fun pauseInstallRestrictionsForSelfUpdate(context: Context, prefs: AppPrefs, minutes: Int = 3) {
        prefs.selfUpdateUntil = System.currentTimeMillis() + minutes * 60_000L
        apply(context, prefs)
    }

    /** Pasang lagi larangan install (misalnya setelah update gagal). */
    fun resumeInstallRestrictions(context: Context, prefs: AppPrefs) {
        prefs.selfUpdateUntil = 0L
        apply(context, prefs)
    }

    /** Restriction yang aktif di semua mode (melindungi aplikasi ini sendiri). */
    private val ALWAYS_RESTRICTIONS = listOf(
        UserManager.DISALLOW_SAFE_BOOT,               // safe mode mematikan semua aplikasi tambahan
    )

    @Volatile
    var lastReport: SecurityReport? = null
        private set

    /** Baca perintah `policy` dari dokumen perangkat, simpan, lalu terapkan. */
    fun handle(context: Context, prefs: AppPrefs, snap: DocumentSnapshot) {
        val until = snap.getTimestamp("policy.allowDebuggingUntil")?.toDate()?.time ?: 0L
        val appsUntil = snap.getTimestamp("policy.allowAppsControlUntil")?.toDate()?.time ?: 0L
        val light = snap.getString("policy.mode") == "light"
        val modeChanged = light != prefs.lightMode
        if (until != prefs.debugAllowedUntil || appsUntil != prefs.appsControlAllowedUntil || modeChanged) {
            prefs.debugAllowedUntil = until
            prefs.appsControlAllowedUntil = appsUntil
            prefs.lightMode = light
            apply(context, prefs)
            if (modeChanged) com.merfix.kendali.apps.AppGuard.reapply(context)
        }
    }

    fun apply(context: Context, prefs: AppPrefs): SecurityReport {
        val battery = isBatteryUnrestricted(context)
        if (!DeviceOwnerHelper.isDeviceOwner(context)) {
            return SecurityReport(false, emptyList(), false, true, 0, battery).also { lastReport = it }
        }

        val dpm = DeviceOwnerHelper.dpm(context)
        val admin = KendaliAdminReceiver.component(context)
        val applied = mutableListOf<String>()

        val light = prefs.lightMode
        ALWAYS_RESTRICTIONS.forEach { r ->
            runCatching { dpm.addUserRestriction(admin, r); applied += r }
                .onFailure { Log.w(TAG, "gagal $r", it) }
        }
        // Mode Lengkap: pasang; Mode Ringan: lepas (supaya HP terasa normal).
        val selfUpdating = System.currentTimeMillis() < prefs.selfUpdateUntil
        FULL_RESTRICTIONS.forEach { r ->
            runCatching {
                // Saat aplikasi ini sedang meng-update dirinya, larangan install dibuka sebentar.
                val pausedForUpdate = selfUpdating && r in INSTALL_RESTRICTIONS
                if (light || pausedForUpdate) dpm.clearUserRestriction(admin, r)
                else { dpm.addUserRestriction(admin, r); applied += r }
            }.onFailure { Log.w(TAG, "gagal $r", it) }
        }

        // USB debugging: di build debug selalu boleh (supaya Device Owner bisa dicabut saat pengembangan).
        // Di build release hanya boleh selama izin sementara dari orang tua masih berlaku.
        val until = prefs.debugAllowedUntil
        val allowDebug = BuildConfig.DEBUG || System.currentTimeMillis() < until
        runCatching {
            if (allowDebug) dpm.clearUserRestriction(admin, UserManager.DISALLOW_DEBUGGING_FEATURES)
            else {
                dpm.addUserRestriction(admin, UserManager.DISALLOW_DEBUGGING_FEATURES)
                applied += UserManager.DISALLOW_DEBUGGING_FEATURES
            }
        }

        // Kelola aplikasi (hapus data / force stop / uninstall aplikasi lain):
        // diblokir, kecuali selama izin sementara dari orang tua masih berlaku.
        val appsUntil = prefs.appsControlAllowedUntil
        val allowApps = light || System.currentTimeMillis() < appsUntil
        runCatching {
            if (allowApps) dpm.clearUserRestriction(admin, UserManager.DISALLOW_APPS_CONTROL)
            else {
                dpm.addUserRestriction(admin, UserManager.DISALLOW_APPS_CONTROL)
                applied += UserManager.DISALLOW_APPS_CONTROL
            }
        }

        val uninstallBlocked = runCatching {
            dpm.setUninstallBlocked(admin, context.packageName, true)
            dpm.isUninstallBlocked(admin, context.packageName)
        }.getOrDefault(false)

        // Izin notifikasi untuk foreground service, tanpa dialog.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                dpm.setPermissionGrantState(
                    admin, context.packageName, Manifest.permission.POST_NOTIFICATIONS,
                    DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED,
                )
            }
        }

        LockController.allowLockTask(context)

        return SecurityReport(
            deviceOwner = true,
            restrictions = applied,
            uninstallBlocked = uninstallBlocked,
            debuggingAllowed = allowDebug,
            debuggingAllowedUntil = if (BuildConfig.DEBUG) 0 else until,
            batteryUnrestricted = battery,
            appsControlAllowedUntil = if (!light && allowApps) appsUntil else 0,
            lightMode = light,
        ).also { lastReport = it }
    }

    fun isBatteryUnrestricted(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(context.packageName)
}
