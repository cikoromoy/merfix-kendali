package com.merfix.kendali.lock

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.merfix.kendali.admin.DeviceOwnerHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Layar kunci penuh di HP anak. Saat Device Owner aktif, layar ini masuk mode kiosk (lock task):
 * Home, Recent, notifikasi, dan menu power tidak bisa dipakai. Tidak ada tombol keluar;
 * satu-satunya jalan keluar adalah perintah "Buka" dari HP orang tua.
 */
class LockActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)

        // Tombol Back tidak melakukan apa-apa.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })

        // Tutup sendiri begitu orang tua membuka kunci.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                LockController.state.collect { if (!it.locked) unlockAndFinish() }
            }
        }

        setContent {
            val state by LockController.state.collectAsStateWithLifecycle()
            LockScreen(
                title = if (state.byCharging) LockController.TITLE_CHARGING else "HP dikunci oleh orang tua",
                reason = state.reason,
                fullLock = DeviceOwnerHelper.isDeviceOwner(this),
            )
        }
    }

    private var focusRequest: AudioFocusRequest? = null

    override fun onResume() {
        super.onResume()
        if (LockController.state.value.locked) {
            enterLockTask()
            takeAudioFocus()
        }
    }

    /** Ambil alih audio supaya musik/suara game otomatis berhenti selama terkunci. */
    private fun takeAudioFocus() {
        if (focusRequest != null) return
        val am = getSystemService(AudioManager::class.java)
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_UNKNOWN)
                    .build()
            )
            .setOnAudioFocusChangeListener { }
            .build()
        runCatching { am.requestAudioFocus(req) }
        focusRequest = req
    }

    private fun releaseAudioFocus() {
        val req = focusRequest ?: return
        runCatching { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(req) }
        focusRequest = null
    }

    override fun onDestroy() {
        releaseAudioFocus()
        super.onDestroy()
    }

    private fun enterLockTask() {
        val am = getSystemService(ActivityManager::class.java)
        if (am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE) return
        // Tanpa Device Owner, Android akan menampilkan dialog "sematkan layar" yang bisa dilewati anak.
        if (!DeviceOwnerHelper.isDeviceOwner(this)) return
        LockController.allowLockTask(this)
        runCatching { startLockTask() }.onFailure { Log.w(TAG, "startLockTask gagal", it) }
    }

    private fun unlockAndFinish() {
        releaseAudioFocus()
        val am = getSystemService(ActivityManager::class.java)
        if (am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE) {
            runCatching { stopLockTask() }.onFailure { Log.w(TAG, "stopLockTask gagal", it) }
        }
        finishAndRemoveTask()
    }

    companion object {
        private const val TAG = "LockActivity"

        fun start(context: Context) {
            val intent = Intent(context, LockActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
            runCatching { context.startActivity(intent) }
                .onFailure { Log.w(TAG, "Tidak bisa membuka layar kunci", it) }
        }
    }
}

@Composable
private fun LockScreen(title: String, reason: String?, fullLock: Boolean) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) { now = Date(); delay(1000) }
    }
    val time = remember(now) { SimpleDateFormat("HH:mm", Locale("id")).format(now) }
    val date = remember(now) { SimpleDateFormat("EEEE, d MMMM yyyy", Locale("id")).format(now) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0B1020))
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(time, color = Color.White, fontSize = 64.sp)
        Text(date, color = Color(0xFFB8C0D9))
        Spacer(Modifier.height(48.dp))
        Icon(Icons.Filled.Lock, null, tint = Color(0xFF9DB6FF), modifier = Modifier.size(72.dp))
        Spacer(Modifier.height(16.dp))
        Text(
            title,
            color = Color.White,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        if (reason != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                reason,
                color = Color(0xFFDDE3F5),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
        if (!fullLock) {
            Spacer(Modifier.height(32.dp))
            Text(
                "Device Owner belum aktif: kunci belum penuh.",
                color = Color(0xFFFFB4AB),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
