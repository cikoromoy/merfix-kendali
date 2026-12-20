package com.merfix.kendali.lock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.merfix.kendali.data.Col

/**
 * Memantau charger dicolok / dicabut di HP anak, lalu memberi tahu [LockController]
 * dan melaporkan status `charging` ke HP orang tua.
 * Didaftarkan oleh GuardService (broadcast ini tidak bisa diterima lewat manifest).
 */
object ChargingMonitor {
    private const val TAG = "ChargingMonitor"
    private var receiver: BroadcastReceiver? = null

    fun isCharging(context: Context): Boolean {
        val battery = ContextCompat.registerReceiver(
            context, null, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        ) ?: return false
        return battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    }

    fun register(context: Context) {
        if (receiver != null) return
        val app = context.applicationContext
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val nowCharging = when (intent.action) {
                    Intent.ACTION_POWER_CONNECTED -> true
                    Intent.ACTION_POWER_DISCONNECTED -> false
                    else -> return
                }
                LockController.onChargingChanged(app, nowCharging)
                report(nowCharging)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        ContextCompat.registerReceiver(app, r, filter, ContextCompat.RECEIVER_EXPORTED)
        receiver = r

        // Status awal (misalnya service baru menyala saat HP sudah tercolok).
        val now = isCharging(app)
        LockController.onChargingChanged(app, now)
        report(now)
    }

    private fun report(charging: Boolean) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        FirebaseFirestore.getInstance().collection(Col.DEVICES).document(uid)
            .update("charging", charging)
            .addOnFailureListener { Log.w(TAG, "lapor charging gagal", it) }
    }
}
