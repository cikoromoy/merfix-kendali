package com.merfix.kendali.guard

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.merfix.kendali.KendaliApp
import com.merfix.kendali.MainActivity
import com.merfix.kendali.R
import com.merfix.kendali.apps.AppGuard
import com.merfix.kendali.lock.ChargingMonitor
import com.merfix.kendali.data.DeviceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Layanan yang selalu hidup di HP anak:
 * - menjalankan [CommandListener] (perintah kunci & kebijakan dari orang tua),
 * - menerapkan ulang [PolicyEnforcer] tiap menit (juga mencabut izin debugging yang kedaluwarsa),
 * - mengirim heartbeat + laporan keamanan + sinkron daftar aplikasi tiap 15 menit,
 * - memantau install/uninstall aplikasi secara realtime ([AppGuard]).
 * Dinyalakan ulang otomatis oleh [BootReceiver], START_STICKY, dan onTaskRemoved.
 */
class GuardService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null
    private val repo = DeviceRepository()
    private var authListener: FirebaseAuth.AuthStateListener? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = (application as KendaliApp).prefs
        if (!prefs.isChildPaired) {
            stopSelf(); return START_NOT_STICKY
        }
        ensureListener()
        AppGuard.registerPackageReceiver(this, prefs) { FirebaseAuth.getInstance().currentUser?.uid }
        ChargingMonitor.register(this)
        if (loop?.isActive != true) loop = scope.launch { runLoop() }
        return START_STICKY
    }

    private fun ensureListener() {
        val prefs = (application as KendaliApp).prefs
        val auth = FirebaseAuth.getInstance()
        auth.currentUser?.uid?.let { CommandListener.start(this, prefs, it); return }
        // Saat boot, sesi Firebase kadang baru siap sesaat kemudian.
        if (authListener == null) {
            authListener = FirebaseAuth.AuthStateListener { a ->
                a.currentUser?.uid?.let { CommandListener.start(this, prefs, it) }
            }.also(auth::addAuthStateListener)
        }
    }

    private suspend fun runLoop() {
        val prefs = (application as KendaliApp).prefs
        var minute = 0
        while (scope.isActive) {
            runCatching { PolicyEnforcer.apply(this, prefs) }
                .onFailure { Log.w(TAG, "apply gagal", it) }
            if (minute % HEARTBEAT_EVERY_MIN == 0) {
                FirebaseAuth.getInstance().currentUser?.uid?.let { uid ->
                    runCatching { AppGuard.fullSync(this, prefs, uid) }
                        .onFailure { Log.w(TAG, "sinkron aplikasi gagal", it) }
                    runCatching { repo.heartbeat(this, uid) }
                        .onFailure { Log.w(TAG, "heartbeat gagal", it) }
                }
            }
            minute++
            delay(60_000)
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        start(this)
    }

    override fun onDestroy() {
        authListener?.let { FirebaseAuth.getInstance().removeAuthStateListener(it) }
        scope.cancel()
        super.onDestroy()
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Perlindungan", NotificationManager.IMPORTANCE_MIN).apply {
                setShowBadge(false)
                setSound(null, null)
            }
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_shield)
            .setContentTitle("Merfix Kendali aktif")
            .setContentText("HP ini diawasi orang tua.")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(open)
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIF_ID, notification, type)
    }

    companion object {
        private const val TAG = "GuardService"
        private const val CHANNEL = "guard"
        private const val NOTIF_ID = 1001
        private const val HEARTBEAT_EVERY_MIN = 15

        /** Nyalakan layanan kalau HP ini HP anak yang sudah dipasangkan. */
        fun start(context: Context) {
            val prefs = (context.applicationContext as KendaliApp).prefs
            if (!prefs.isChildPaired) return
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, GuardService::class.java))
            }.onFailure { Log.w(TAG, "Tidak bisa menyalakan GuardService", it) }
        }
    }
}
