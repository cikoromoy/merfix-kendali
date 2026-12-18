package com.merfix.kendali.messaging

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import com.merfix.kendali.data.AppRepository
import com.merfix.kendali.data.AppStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Tombol Izinkan / Tolak langsung dari notifikasi di HP orang tua. */
class InstallDecisionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val deviceId = intent.getStringExtra(EXTRA_DEVICE) ?: return
        val pkg = intent.getStringExtra(EXTRA_PKG) ?: return
        val status = intent.getStringExtra(EXTRA_STATUS) ?: return
        context.getSystemService(NotificationManager::class.java)
            .cancel(KendaliMessagingService.notificationId(deviceId, pkg))

        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val result = runCatching { AppRepository().setStatus(deviceId, pkg, status) }
            withContext(Dispatchers.Main) {
                val msg = when {
                    result.isFailure -> "Gagal mengirim keputusan. Buka aplikasi lalu coba lagi."
                    status == AppStatus.ALLOWED -> "Aplikasi diizinkan."
                    else -> "Aplikasi ditolak dan akan dihapus."
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
            result.exceptionOrNull()?.let { Log.w("InstallDecision", "gagal", it) }
            pending.finish()
        }
    }

    companion object {
        const val EXTRA_DEVICE = "device"
        const val EXTRA_PKG = "pkg"
        const val EXTRA_STATUS = "status"
    }
}
