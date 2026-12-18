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
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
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
    var toLock by remember { mutableStateOf<ChildDevice?>(null) }

    fun sendLock(d: ChildDevice, locked: Boolean, reason: String?) {
        scope.launch {
            runCatching { deviceRepo.setLock(d.id, parentUid, locked, reason) }
                .onFailure { snackbar.showSnackbar(it.friendlyMessage()) }
        }
    }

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
                    DeviceCard(
                        d, now,
                        onLock = { toLock = d },
                        onUnlock = { sendLock(d, locked = false, reason = null) },
                        onRemove = { toRemove = d },
                    )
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

    toLock?.let { d ->
        LockReasonDialog(
            deviceName = d.name,
            onDismiss = { toLock = null },
            onConfirm = { reason ->
                toLock = null
                sendLock(d, locked = true, reason = reason)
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
private fun DeviceCard(
    d: ChildDevice,
    now: Long,
    onLock: () -> Unit,
    onUnlock: () -> Unit,
    onRemove: () -> Unit,
) {
    val lock = d.lock
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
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
                }
                IconButton(onClick = onRemove) { Icon(Icons.Filled.Delete, "Hapus") }
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = {},
                    label = { Text(if (d.isDeviceOwner) "Device Owner aktif" else "Device Owner belum aktif") },
                )
                AssistChip(
                    onClick = {},
                    leadingIcon = {
                        Icon(
                            if (lock.effectiveLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                            null, Modifier.size(18.dp),
                        )
                    },
                    label = { Text(if (lock.effectiveLocked) "Terkunci" else "Terbuka") },
                )
            }

            if (lock.pending) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (lock.locked) "Mengirim perintah kunci… (menunggu HP anak online)"
                        else "Mengirim perintah buka… (menunggu HP anak online)",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else if (lock.effectiveLocked && lock.reason != null) {
                Spacer(Modifier.height(4.dp))
                Text("Alasan: ${lock.reason}", style = MaterialTheme.typography.bodySmall)
            }

            Spacer(Modifier.height(12.dp))
            if (lock.locked) {
                FilledTonalButton(onClick = onUnlock, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.LockOpen, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Buka kunci")
                }
            } else {
                Button(onClick = onLock, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Lock, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Kunci sekarang")
                }
            }
        }
    }
}

@Composable
private fun LockReasonDialog(
    deviceName: String,
    onDismiss: () -> Unit,
    onConfirm: (String?) -> Unit,
) {
    var reason by remember { mutableStateOf("") }
    val presets = listOf("Waktunya belajar", "Waktunya tidur", "Waktunya makan", "Waktunya sholat")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kunci $deviceName?") },
        text = {
            Column {
                Text("Alasan (opsional, tampil di layar HP anak):")
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it.take(80) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                presets.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { p ->
                            SuggestionChip(onClick = { reason = p }, label = { Text(p) })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(reason) }) { Text("Kunci") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}
