package com.merfix.kendali.ui.child

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.merfix.kendali.KendaliApp
import com.merfix.kendali.admin.DeviceOwnerHelper
import com.merfix.kendali.guard.GuardService
import com.merfix.kendali.guard.PolicyEnforcer
import com.merfix.kendali.data.DeviceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val heartbeatScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

@Composable
fun ChildHomeScreen(childUid: String?) {
    val context = LocalContext.current
    val repo = remember { DeviceRepository() }
    var refresh by remember { mutableIntStateOf(0) }
    var isOwner by remember { mutableStateOf(DeviceOwnerHelper.isDeviceOwner(context)) }
    var syncError by remember { mutableStateOf<String?>(null) }
    var batteryOk by remember { mutableStateOf(PolicyEnforcer.isBatteryUnrestricted(context)) }
    val prefs = remember { (context.applicationContext as KendaliApp).prefs }

    // Setiap layar dibuka: cek status Device Owner dan laporkan ke Firestore.
    LifecycleResumeEffect(childUid, refresh) {
        isOwner = DeviceOwnerHelper.isDeviceOwner(context)
        batteryOk = PolicyEnforcer.isBatteryUnrestricted(context)
        PolicyEnforcer.apply(context, prefs)
        GuardService.start(context)
        if (childUid != null) {
            heartbeatScope.launch {
                syncError = runCatching { repo.heartbeat(context, childUid) }
                    .exceptionOrNull()?.localizedMessage
            }
        }
        onPauseOrDispose { }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
        ) {
            Text("Merfix Kendali", style = MaterialTheme.typography.headlineSmall)
            Text(
                "HP ini diawasi oleh orang tua.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))

            StatusCard(
                ok = childUid != null && syncError == null,
                title = if (childUid == null) "Belum masuk ke server" else "Terhubung ke HP orang tua",
                body = syncError ?: "Status HP ini dikirim ke orang tua setiap aplikasi dibuka.",
            )
            Spacer(Modifier.height(12.dp))
            StatusCard(
                ok = isOwner,
                title = if (isOwner) "Device Owner aktif" else "Device Owner belum aktif",
                body = if (isOwner) "Aplikasi ini terlindungi dan siap menerima perintah."
                else "Aktifkan dari komputer lewat ADB (lihat langkah di bawah).",
            )

            Spacer(Modifier.height(12.dp))
            StatusCard(
                ok = batteryOk,
                title = if (batteryOk) "Berjalan di latar belakang" else "Masih dibatasi optimasi baterai",
                body = if (batteryOk) "Perintah dari orang tua diterima walau aplikasi tidak dibuka."
                else "Tekan tombol di bawah lalu pilih \"Izinkan\" / \"Tidak dibatasi\".",
            )
            if (!batteryOk) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:${context.packageName}"),
                                )
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Izinkan berjalan di latar belakang") }
                Text(
                    "Di HP Xiaomi/Oppo/Vivo, aktifkan juga \"Mulai otomatis\" (Autostart) untuk Merfix Kendali.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!isOwner) {
                Spacer(Modifier.height(20.dp))
                Text("Cara mengaktifkan Device Owner", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    "1. Hapus semua akun di HP ini (Setelan › Akun), termasuk akun Google.\n" +
                        "2. Nyalakan USB debugging, sambungkan ke komputer.\n" +
                        "3. Jalankan perintah ini di komputer:",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    SelectionContainer {
                        Text(
                            DeviceOwnerHelper.ADB_SET_OWNER,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "4. Tambahkan lagi akun Google, lalu tekan \"Periksa lagi\".",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Spacer(Modifier.height(24.dp))
            OutlinedButton(onClick = { refresh++ }, modifier = Modifier.fillMaxWidth()) {
                Text("Periksa lagi")
            }
        }
    }
}

@Composable
private fun StatusCard(ok: Boolean, title: String, body: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Icon(
                if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                null,
                tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
