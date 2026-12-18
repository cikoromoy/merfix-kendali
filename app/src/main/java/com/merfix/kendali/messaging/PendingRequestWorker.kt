package com.merfix.kendali.messaging

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.merfix.kendali.KendaliApp
import com.merfix.kendali.data.AppMode
import java.util.concurrent.TimeUnit

/**
 * Pengecekan berkala di HP orang tua (±15 menit, jeda minimum WorkManager).
 * Saat HP sedang hemat daya (Doze), Android bisa menundanya lebih lama.
 */
class PendingRequestWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val prefs = (applicationContext as KendaliApp).prefs
        if (prefs.mode != AppMode.PARENT) return Result.success()
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null || user.isAnonymous) return Result.success()
        return runCatching { RequestNotifier.check(applicationContext, user.uid) }
            .fold({ Result.success() }, { Result.retry() })
    }

    companion object {
        private const val NAME = "pending-requests"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<PendingRequestWorker>(15, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}
