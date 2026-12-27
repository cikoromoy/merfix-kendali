package com.merfix.kendali.guard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.merfix.kendali.lock.LockController
import com.merfix.kendali.update.SelfUpdater

/** Menyalakan GuardService setelah HP dinyalakan ulang atau aplikasi di-update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            -> {
                GuardService.start(context)
                LockController.enforce(context)
            }
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                GuardService.start(context)
                LockController.enforce(context)
                val prefs = (context.applicationContext as com.merfix.kendali.KendaliApp).prefs
                if (prefs.isChildPaired) {
                    SelfUpdater.onPackageReplaced(context)
                    PolicyEnforcer.resumeInstallRestrictions(context, prefs)
                }
            }
        }
    }
}
