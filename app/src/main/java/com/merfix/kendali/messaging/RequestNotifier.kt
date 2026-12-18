package com.merfix.kendali.messaging

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.merfix.kendali.MainActivity
import com.merfix.kendali.R
import com.merfix.kendali.data.AppRepository
import com.merfix.kendali.data.AppStatus

/**
 * Notifikasi permintaan di HP orang tua — tanpa Cloud Functions / FCM (tetap paket Spark gratis).
 *
 * HP orang tua sendiri yang mengecek Firestore:
 * - realtime saat aplikasi terbuka (dipicu perubahan `pendingApps` di daftar HP anak),
 * - berkala ±15 menit di latar belakang lewat [PendingRequestWorker].
 * Setiap permintaan hanya dinotifikasi sekali (dicatat di SharedPreferences).
 */
object RequestNotifier {
    const val CHANNEL_REQUESTS = "requests"
    private const val PREFS = "notified_requests"
    private const val KEY = "keys"

    fun ensureChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL_REQUESTS, "Permintaan dari anak", NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = "Permintaan install aplikasi dan izin lainnya" }
        )
    }

    /** Ambil semua permintaan install yang menunggu, tampilkan yang belum pernah dinotifikasi. */
    suspend fun check(context: Context, parentUid: String) {
        val pending = AppRepository().pendingRequests(parentUid)
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val notified = sp.getStringSet(KEY, emptySet()).orEmpty()
        val current = pending.map { "${it.deviceId}/${it.app.packageName}" }.toSet()

        pending.filter { "${it.deviceId}/${it.app.packageName}" !in notified }.forEach {
            showInstallRequest(context, it.deviceId, it.app.packageName, it.app.label, it.deviceName)
        }
        // Simpan hanya yang masih menunggu, supaya kalau dipasang ulang nanti dinotifikasi lagi.
        sp.edit().putStringSet(KEY, current).apply()
    }

    fun notificationId(deviceId: String, pkg: String) = "$deviceId/$pkg".hashCode()

    fun showInstallRequest(
        context: Context, deviceId: String, pkg: String, label: String, deviceName: String,
    ) {
        ensureChannel(context)
        val id = notificationId(deviceId, pkg)
        fun action(status: String, req: Int) = PendingIntent.getBroadcast(
            context, id * 4 + req,
            Intent(context, InstallDecisionReceiver::class.java)
                .putExtra(InstallDecisionReceiver.EXTRA_DEVICE, deviceId)
                .putExtra(InstallDecisionReceiver.EXTRA_PKG, pkg)
                .putExtra(InstallDecisionReceiver.EXTRA_STATUS, status),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = PendingIntent.getActivity(
            context, id, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_REQUESTS)
            .setSmallIcon(R.drawable.ic_stat_shield)
            .setContentTitle("$deviceName ingin memasang aplikasi")
            .setContentText("$label ($pkg)")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, "Izinkan", action(AppStatus.ALLOWED, 1))
            .addAction(0, "Tolak & hapus", action(AppStatus.REJECTED, 2))
            .build()
        runCatching { context.getSystemService(NotificationManager::class.java).notify(id, n) }
    }
}
