package com.merfix.kendali.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.telecom.TelecomManager

/** Satu aplikasi yang bisa dibuka anak dari launcher. */
data class InstalledApp(
    val packageName: String,
    val label: String,
    val versionName: String,
    val installedAt: Long,
    val isSystem: Boolean,
)

object AppInventory {

    /** Toko aplikasi yang dikenal, ditandai di HP orang tua supaya mudah diblokir. */
    val STORE_PACKAGES = setOf(
        "com.android.vending",            // Google Play Store
        "com.xiaomi.mipicks",             // Xiaomi GetApps
        "com.xiaomi.market",
        "com.heytap.market",              // Oppo / Realme App Market
        "com.oppo.market",
        "com.bbk.appstore",               // Vivo App Store
        "com.sec.android.app.samsungapps",// Galaxy Store
        "com.huawei.appmarket",           // AppGallery
        "com.transsion.phoenix",          // Palm Store (Infinix/Tecno)
    )

    /** Semua aplikasi yang punya ikon di launcher (kecuali aplikasi ini sendiri). */
    fun launchable(context: Context): Map<String, InstalledApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION") pm.queryIntentActivities(intent, 0)
        }
        return activities
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
            .mapNotNull { pkg -> info(context, pkg) }
            .associateBy { it.packageName }
    }

    fun info(context: Context, pkg: String): InstalledApp? = runCatching {
        val pm = context.packageManager
        val pi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION") pm.getPackageInfo(pkg, 0)
        }
        val ai = pi.applicationInfo ?: return null
        InstalledApp(
            packageName = pkg,
            label = pm.getApplicationLabel(ai).toString(),
            versionName = pi.versionName ?: "",
            installedAt = pi.firstInstallTime,
            isSystem = ai.flags and ApplicationInfo.FLAG_SYSTEM != 0,
        )
    }.getOrNull()

    fun isLaunchable(context: Context, pkg: String): Boolean =
        context.packageManager.getLaunchIntentForPackage(pkg) != null

    /**
     * Aplikasi yang tidak boleh dibekukan: aplikasi ini sendiri, launcher, dan aplikasi telepon
     * (supaya anak tetap bisa menelepon dan HP tetap bisa dipakai saat darurat).
     */
    fun protectedPackages(context: Context): Set<String> {
        val pm = context.packageManager
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val launcher = pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        val dialer = runCatching {
            context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        }.getOrNull()
        return setOfNotNull(context.packageName, launcher, dialer)
    }
}
