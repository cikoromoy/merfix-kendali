package com.merfix.kendali.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.merfix.kendali.BuildConfigInfo
import com.merfix.kendali.KendaliApp
import com.merfix.kendali.guard.PolicyEnforcer
import com.merfix.kendali.admin.DeviceOwnerHelper
import com.merfix.kendali.data.AppPrefs
import com.merfix.kendali.data.Col
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Update aplikasi di HP anak atas perintah HP orang tua (tanpa kabel).
 *
 * HP orang tua menulis `policy.updateRequestedAt`. HP anak mengunduh APK terbaru dari
 * GitHub Releases lalu memasangnya sendiri lewat PackageInstaller. Karena aplikasi ini
 * Device Owner, pemasangan berjalan tanpa dialog. Android hanya menerima APK dengan
 * tanda tangan yang sama, jadi APK lain tidak bisa dipasang lewat jalur ini.
 *
 * Status dilaporkan ke field `updateStatus { state, message, at }`:
 *   downloading → installing → done | failed
 */
object SelfUpdater {
    private const val TAG = "SelfUpdater"
    /** Halaman Releases repo yang mem-build APK ini (lihat app/build.gradle.kts). */
    val APK_URL: String = com.merfix.kendali.BuildConfig.UPDATE_URL
    private const val WORK_NAME = "self-update"

    /** Dipanggil CommandListener setiap dokumen perangkat berubah. */
    fun handle(context: Context, prefs: AppPrefs, snap: DocumentSnapshot) {
        val requestedAt = snap.getTimestamp("policy.updateRequestedAt")?.toDate()?.time ?: return
        if (requestedAt <= prefs.updateHandledAt) return
        prefs.updateHandledAt = requestedAt
        if (!DeviceOwnerHelper.isDeviceOwner(context)) {
            report("failed", "Device Owner belum aktif di HP anak.")
            return
        }
        val request = OneTimeWorkRequestBuilder<UpdateWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        report("queued", "Menunggu koneksi internet…")
    }

    fun report(state: String, message: String) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        FirebaseFirestore.getInstance().collection(Col.DEVICES).document(uid)
            .update(
                mapOf(
                    "updateStatus" to mapOf(
                        "state" to state,
                        "message" to message,
                        "at" to FieldValue.serverTimestamp(),
                    )
                )
            )
            .addOnFailureListener { Log.w(TAG, "lapor status update gagal", it) }
    }

    /** Dipanggil BootReceiver setelah aplikasi selesai diganti dengan versi baru. */
    fun onPackageReplaced(context: Context) {
        report("done", "Terpasang versi ${BuildConfigInfo.versionName(context)}.")
    }
}

class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val apk = File(applicationContext.cacheDir, "update.apk")
        return try {
            SelfUpdater.report("downloading", "Mengunduh versi terbaru…")
            withContext(Dispatchers.IO) { download(SelfUpdater.APK_URL, apk) }
            SelfUpdater.report("installing", "Memasang…")
            // Larangan "install dari luar Play Store" juga berlaku untuk update aplikasi ini sendiri,
            // jadi dibuka sebentar selama pemasangan, lalu otomatis terpasang lagi.
            val prefs = (applicationContext as KendaliApp).prefs
            PolicyEnforcer.pauseInstallRestrictionsForSelfUpdate(applicationContext, prefs)
            withContext(Dispatchers.IO) { install(apk) }
            Result.success()
        } catch (e: Exception) {
            Log.w("UpdateWorker", "update gagal", e)
            runCatching {
                PolicyEnforcer.resumeInstallRestrictions(
                    applicationContext, (applicationContext as KendaliApp).prefs,
                )
            }
            SelfUpdater.report("failed", e.message ?: "Gagal mengunduh atau memasang.")
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    private fun download(url: String, target: File) {
        var current = URL(url)
        // Ikuti redirect GitHub (github.com → objects.githubusercontent.com) secara manual.
        repeat(5) {
            val conn = (current.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 60_000
            }
            when (val code = conn.responseCode) {
                in 300..399 -> {
                    val next = conn.getHeaderField("Location") ?: error("Redirect tanpa tujuan")
                    conn.disconnect()
                    current = URL(current, next)
                }
                200 -> {
                    conn.inputStream.use { input -> target.outputStream().use { input.copyTo(it) } }
                    conn.disconnect()
                    if (target.length() < 1_000_000) error("File unduhan terlalu kecil")
                    return
                }
                else -> {
                    conn.disconnect()
                    error("Server menjawab HTTP $code")
                }
            }
        }
        error("Terlalu banyak redirect")
    }

    private fun install(apk: File) {
        val ctx = applicationContext
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("base.apk", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val result = PendingIntent.getBroadcast(
                ctx, sessionId, Intent(ctx, UpdateResultReceiver::class.java), flags,
            )
            session.commit(result.intentSender)
        }
        // Kalau berhasil, proses aplikasi ini akan diganti; status "done" dilaporkan oleh BootReceiver.
    }
}

/** Hasil pemasangan. Saat sukses, proses biasanya sudah diganti sebelum ini sempat jalan. */
class UpdateResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status != PackageInstaller.STATUS_SUCCESS) {
            val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "kode $status"
            SelfUpdater.report("failed", "Pemasangan ditolak: $msg")
            runCatching {
                PolicyEnforcer.resumeInstallRestrictions(context, (context.applicationContext as KendaliApp).prefs)
            }
        }
    }
}
