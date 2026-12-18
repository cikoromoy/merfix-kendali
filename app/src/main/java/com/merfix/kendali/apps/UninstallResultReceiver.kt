package com.merfix.kendali.apps

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log

/** Menerima hasil uninstall otomatis dari [AppGuard]. */
class UninstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pkg = intent.getStringExtra(EXTRA_PKG) ?: return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_SUCCESS) {
            Log.i(TAG, "Aplikasi ditolak orang tua sudah dihapus: $pkg")
        } else {
            Log.w(TAG, "Uninstall $pkg gagal: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
            AppGuard.onUninstallFailed(pkg)
        }
    }

    companion object {
        private const val TAG = "UninstallResult"
        const val EXTRA_PKG = "pkg"
    }
}
