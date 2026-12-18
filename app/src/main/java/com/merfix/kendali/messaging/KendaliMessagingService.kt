package com.merfix.kendali.messaging

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import androidx.core.app.NotificationCompat
import com.merfix.kendali.KendaliApp
import com.merfix.kendali.MainActivity
import com.merfix.kendali.R
import com.merfix.kendali.data.AppMode
import com.merfix.kendali.data.AppRepository
import com.merfix.kendali.data.AppStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Menerima pesan FCM di HP orang tua (dikirim Cloud Function `onAppInstallRequest`)
 * dan menampilkan notifikasi dengan tombol Izinkan / Tolak.
 */
class KendaliMessagingService : FirebaseMessagingService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        val prefs = (application as KendaliApp).prefs
        val uid = FirebaseAuth.getInstance().currentUser?.takeIf { !it.isAnonymous }?.uid ?: return
        if (prefs.mode != AppMode.PARENT) return
        scope.launch { runCatching { AppRepository().registerFcmToken(uid, token) } }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val prefs = (application as KendaliApp).prefs
        if (prefs.mode != AppMode.PARENT) return
        val data = message.data
        when (data["type"]) {
            "install_request" -> showInstallRequest(
                this,
                deviceId = data["deviceId"] ?: return,
                pkg = data["pkg"] ?: return,
                label = data["label"] ?: data["pkg"]!!,
                deviceName = data["deviceName"] ?: "HP anak",
            )
        }
    }

    companion object {
        const val CHANNEL_REQUESTS = "requests"

        fun ensureChannels(context: Context) {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(
                    CHANNEL_REQUESTS, "Permintaan dari anak", NotificationManager.IMPORTANCE_HIGH,
                ).apply { description = "Permintaan install aplikasi dan izin lainnya" }
            )
        }

        fun notificationId(deviceId: String, pkg: String) = "$deviceId/$pkg".hashCode()

        fun showInstallRequest(
            context: Context, deviceId: String, pkg: String, label: String, deviceName: String,
        ) {
            ensureChannels(context)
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
}
