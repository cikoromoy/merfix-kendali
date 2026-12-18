package com.merfix.kendali.ui.parent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.merfix.kendali.data.ChildDevice
import com.merfix.kendali.data.DeviceRepository
import com.merfix.kendali.data.PairingRepository
import com.merfix.kendali.util.friendlyMessage
import com.merfix.kendali.util.relativeId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentHomeScreen(parentUid: String, email: String, onLogout: () -> Unit) {
    val deviceRepo = remember { DeviceRepository() }
    val pairingRepo = remember { PairingRepository() }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val devices by remember(parentUid) {
        deviceRepo.observeDevices(parentUid).catch { emit(emptyList()) }
    }.collectAsStateWithLifecycle(initialValue = null)

    var pairingCode by remember { mutableStateOf<String?>(null) }
    var toRemove by remember { mutableStateOf<ChildDevice?>(null) }

    // Jam untuk memperbarui teks "x menit lalu".
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) { delay(30_000); now = System.currentTimeMillis() }
    }

    // Tutup dialog QR otomatis saat HP anak baru muncul.
    var countWhenPairing by remember { mutableStateOf(0) }
    LaunchedEffect(devices?.size, pairingCode) {
        val size = devices?.size ?: return@LaunchedEffect
        if (pairingCode != null && size > countWhenPairing) {
            pairingCode = null
            snackbar.showSnackbar("HP anak berhasil dipasangkan.")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Merfix Kendali")
                        Text(email, style = MaterialTheme.typography.bodySmall)
                    }
                },
                actions = {
                    IconButton(onClick = onLogout) {
                        Icon(Icons.AutoMirrored.Filled.Logout, "Keluar")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    scope.launch {
                        runCatching { pairingRepo.createPairing(parentUid) }
                            .onSuccess {
                                countWhenPairing = devices?.size ?: 0
                                pairingCode = it
                            }
                            .onFailure { snackbar.showSnackbar(it.friendlyMessage()) }
                    }
                },
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text("Tambah HP anak") },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val list = devices
        when {
            list == null -> Box(Modifier.fillMaxSize().padding(padding))
            list.isEmpty() -> Box(
                Modifier.fillMaxSize().padding(padding).padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Belum ada HP anak.\nTekan \"Tambah HP anak\" lalu scan QR-nya dari HP anak.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(list, key = { it.id }) { d ->
                    DeviceCard(d, now, onRemove = { toRemove = d })
                }
            }
        }
    }

    pairingCode?.let { code ->
        PairingQrDialog(
            code = code,
            onDismiss = {
                pairingCode = null
                scope.launch { pairingRepo.deletePairing(code) }
            },
        )
    }

    toRemove?.let { d ->
        AlertDialog(
            onDismissRequest = { toRemove = null },
            title = { Text("Hapus ${d.name}?") },
            text = { Text("HP ini tidak akan muncul lagi di daftar. Aplikasi di HP anak tetap terpasang sampai dicabut lewat ADB.") },
            confirmButton = {
                TextButton(onClick = {
                    toRemove = null
                    scope.launch {
                        runCatching { deviceRepo.removeDevice(d.id) }
                            .onFailure { snackbar.showSnackbar(it.friendlyMessage()) }
                    }
                }) { Text("Hapus") }
            },
            dismissButton = { TextButton(onClick = { toRemove = null }) { Text("Batal") } },
        )
    }
}

@Composable
private fun DeviceCard(d: ChildDevice, now: Long, onRemove: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.PhoneAndroid, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(d.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Android ${d.androidVersion} · aplikasi v${d.appVersion}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "Terakhir aktif: ${d.lastSeen.relativeId(now)}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(6.dp))
                AssistChip(
                    onClick = {},
                    label = {
                        Text(if (d.isDeviceOwner) "Device Owner aktif" else "Device Owner belum aktif")
                    },
                )
            }
            IconButton(onClick = onRemove) { Icon(Icons.Filled.Delete, "Hapus") }
        }
    }
}
