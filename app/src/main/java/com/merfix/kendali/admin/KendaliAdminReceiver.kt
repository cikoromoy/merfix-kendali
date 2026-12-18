package com.merfix.kendali.admin

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import com.merfix.kendali.KendaliApp
import com.merfix.kendali.guard.GuardService
import com.merfix.kendali.guard.PolicyEnforcer

/**
 * Receiver Device Admin. Menjadi Device Owner lewat:
 *   adb shell dpm set-device-owner com.merfix.kendali/.admin.KendaliAdminReceiver
 */
class KendaliAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        Log.i(TAG, "Device admin aktif")
        // Begitu jadi Device Owner (lewat dpm set-device-owner), langsung pasang perlindungan.
        val prefs = (context.applicationContext as KendaliApp).prefs
        PolicyEnforcer.apply(context, prefs)
        GuardService.start(context)
    }

    override fun onDisabled(context: Context, intent: Intent) {
        Log.w(TAG, "Device admin dinonaktifkan")
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Fitur pengawasan orang tua akan berhenti. Minta izin orang tua dulu."

    companion object {
        private const val TAG = "KendaliAdmin"
        fun component(context: Context) = ComponentName(context, KendaliAdminReceiver::class.java)
    }
}
