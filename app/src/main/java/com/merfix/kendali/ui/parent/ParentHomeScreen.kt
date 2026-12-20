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
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.UserManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Apps
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.merfix.kendali.messaging.PendingRequestWorker
import com.merfix.kendali.messaging.RequestNotifier
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.OutlinedButton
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

    // Tahap 4: notifikasi permintaan (tanpa Cloud Functions) + izin notifikasi Android 13+.
    val context = LocalContext.current
    val notifPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(parentUid) {
        RequestNotifier.ensureChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        PendingRequestWorker.schedule(context)
    }
    // Realtime selama aplikasi terbuka: cek begitu jumlah permintaan di salah satu HP anak berubah.
    val pendingTotal = devices?.sumOf { it.pendingApps } ?: 0
    LaunchedEffect(parentUid, pendingTotal) {
        if (pendingTotal > 0) runCatching { RequestNotifier.check(context, parentUid) }
    }

    var appsFor by remember { mutableStateOf<String?>(null) }
    val appsDevice = devices?.firstOrNull { it.id == appsFor }
    if (appsDevice != null) {
        AppsScreen(appsDevice, onBack = { appsFor = null })
        return
    }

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
                        Text("Peralatan")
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
                        onApps = { appsFor = d.id },
                        onLockWhileCharging = { enabled ->
                            scope.launch {
                                runCatching { deviceRepo.setLockWhileCharging(d.id, parentUid, enabled) }
                                    .onFailure { snackbar.showSnackbar(it.friendlyMessage()) }
                            }
                        },
                        onLightMode = { light ->
                            scope.launch {
                                runCatching { deviceRepo.setLightMode(d.id, parentUid, light) }
                                    .onSuccess {
                                        snackbar.showSnackbar(
                                            if (light) "${d.name}: Mode Ringan (hanya kunci)."
                                            else "${d.name}: Mode Lengkap."
                                        )
                                    }
                                    .onFailure { snackbar.showSnackbar(it.friendlyMessage()) }
                            }
                        },
                        onRequestUpdate = {
                            scope.launch {
                                runCatching { deviceRepo.requestUpdate(d.id, parentUid) }
                                    .onSuccess { snackbar.showSnackbar("Perintah update dikirim ke ${d.name}.") }
                                    .onFailure { snackbar.showSnackbar(it.friendlyMessage()) }
                            }
                        },
                        onAppsControlAllowance = { minutes ->
                            scope.launch {
                                runCatching { deviceRepo.setAppsControlAllowance(d.id, parentUid, minutes) }
                                    .onSuccess {
                                        snackbar.showSnackbar(
                                            if (minutes > 0) "Kelola aplikasi diizinkan $minutes menit."
                                            else "Izin kelola aplikasi dicabut."
                                        )
                                    }
                                    .onFailure { snackbar.showSnackbar(it.friendlyMessage()) }
                            }
                        },
                        onDebugAllowance = { minutes ->
                            scope.launch {
                                runCatching { deviceRepo.setDebugAllowance(d.id, parentUid, minutes) }
                                    .onSuccess {
                                        snackbar.showSnackbar(
                                            if (minutes > 0) "USB debugging diizinkan $minutes menit."
                                            else "Izin USB debugging dicabut."
                                        )
                                    }
                                    .onFailure { snackbar.showSnackbar(it.friendlyMessage()) }
                            }
                        },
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
    onApps: () -> Unit,
    onDebugAllowance: (minutes: Int) -> Unit,
    onAppsControlAllowance: (minutes: Int) -> Unit,
    onLockWhileCharging: (Boolean) -> Unit,
    onRequestUpdate: () -> Unit,
    onLightMode: (Boolean) -> Unit,
) {
    val lock = d.lock
    val online = d.isOnline(now)
    var showSecurity by remember { mutableStateOf(false) }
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
                    leadingIcon = {
                        Icon(
                            if (online) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                            null, Modifier.size(18.dp),
                        )
                    },
                    label = { Text(if (online) "Online" else "Offline") },
                )
                AssistChip(
                    onClick = {},
                    leadingIcon = {
                        Icon(
                            if (lock.effectiveLocked || d.lockedByCharging) Icons.Filled.Lock else Icons.Filled.LockOpen,
                            null, Modifier.size(18.dp),
                        )
                    },
                    label = {
                        Text(
                            when {
                                lock.effectiveLocked -> "Terkunci"
                                d.lockedByCharging -> "Terkunci (di-charge)"
                                else -> "Terbuka"
                            }
                        )
                    },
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

            Spacer(Modifier.height(12.dp))
            Text("Mode", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !d.lightMode,
                    onClick = { if (d.lightMode) onLightMode(false) },
                    label = { Text("Lengkap") },
                )
                FilterChip(
                    selected = d.lightMode,
                    onClick = { if (!d.lightMode) onLightMode(true) },
                    label = { Text("Ringan") },
                )
            }
            Text(
                if (d.lightMode) "Hanya kunci (manual & saat charge). Aplikasi dan Setelan bebas seperti HP biasa."
                else "Semua pengawasan aktif: persetujuan install, kunci, dan perlindungan Setelan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.BatteryChargingFull, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Kunci saat di-charge", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (d.charging) "HP anak sedang di-charge" else "Terbuka lagi otomatis saat charger dicabut",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = d.lockWhileCharging, onCheckedChange = onLockWhileCharging)
            }

            if (!d.lightMode) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onApps, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Apps, null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (d.pendingApps > 0) "Aplikasi · ${d.pendingApps} menunggu persetujuan"
                    else "Aplikasi"
                )
            }

            }

            TextButton(onClick = { showSecurity = !showSecurity }) {
                Icon(if (showSecurity) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
                Spacer(Modifier.width(4.dp))
                Text("Keamanan")
            }
            if (showSecurity) SecuritySection(d, now, onDebugAllowance, onAppsControlAllowance, onRequestUpdate)
        }
    }
}

@Composable
private fun SecuritySection(
    d: ChildDevice,
    now: Long,
    onDebugAllowance: (Int) -> Unit,
    onAppsControlAllowance: (Int) -> Unit,
    onRequestUpdate: () -> Unit,
) {
    val sec = d.security
    var pickFor by remember { mutableStateOf<String?>(null) } // "debug" | "apps"
    val hhmm = remember { java.text.SimpleDateFormat("HH:mm", java.util.Locale("id")) }

    Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
        if (!sec.reported) {
            Text(
                "Belum ada laporan dari HP anak. Pastikan aplikasi versi terbaru sudah terpasang.",
                style = MaterialTheme.typography.bodySmall,
            )
            return@Column
        }
        if (d.lightMode) {
            Text(
                "Mode Ringan: hanya safe mode dan penghapusan aplikasi Peralatan yang diblokir.",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(4.dp))
        }
        CheckRow("Device Owner", d.isDeviceOwner)
        CheckRow("Aplikasi tidak bisa di-uninstall", sec.uninstallBlocked)
        CheckRow("Reset pabrik dari Setelan diblokir", sec.has(UserManager.DISALLOW_FACTORY_RESET))
        CheckRow("Safe mode diblokir", sec.has(UserManager.DISALLOW_SAFE_BOOT))
        CheckRow("Install APK dari luar Play Store diblokir", sec.has(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES))
        CheckRow("Tambah pengguna baru diblokir", sec.has(UserManager.DISALLOW_ADD_USER))
        CheckRow("Ubah tanggal & jam diblokir", sec.has(UserManager.DISALLOW_CONFIG_DATE_TIME))
        CheckRow("Optimasi baterai dikecualikan", sec.batteryUnrestricted)

        // --- Kelola aplikasi (hapus data / force stop / uninstall) ---
        val appsUntil = sec.appsControlAllowedUntil
        val appsLabel = if (appsUntil != null && appsUntil > now)
            "Kelola aplikasi diizinkan sampai ${hhmm.format(java.util.Date(appsUntil))}"
        else "Hapus data / force stop / uninstall aplikasi diblokir"
        CheckRow(appsLabel, sec.has(UserManager.DISALLOW_APPS_CONTROL))

        // --- USB debugging ---
        val debugUntil = sec.debuggingAllowedUntil
        val debugLabel = when {
            !sec.debuggingAllowed -> "USB debugging diblokir"
            debugUntil != null && debugUntil > now ->
                "USB debugging diizinkan sampai ${hhmm.format(java.util.Date(debugUntil))}"
            else -> "USB debugging masih terbuka (build debug)"
        }
        CheckRow(debugLabel, !sec.debuggingAllowed)

        // --- Update aplikasi tanpa kabel ---
        Spacer(Modifier.height(12.dp))
        val up = d.update
        Button(
            onClick = onRequestUpdate,
            // Kalau proses macet lebih dari 30 menit, boleh diminta ulang.
            enabled = d.isDeviceOwner &&
                (!up.inProgress || (up.at?.toDate()?.time ?: 0L) < now - 30 * 60_000L),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (up.inProgress) "Sedang update…" else "Update aplikasi ke versi terbaru") }
        Text(
            when (up.state) {
                null -> "HP anak mengunduh dan memasang versi terbaru sendiri. Versi sekarang: v${d.appVersion}."
                "done" -> "Update selesai: ${up.message ?: ""} (${up.at.relativeId(now)})"
                "failed" -> "Update gagal: ${up.message ?: "-"} (${up.at.relativeId(now)})"
                else -> up.message ?: "Sedang diproses…"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (up.state == "failed") MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (!d.lightMode) {
            Spacer(Modifier.height(12.dp))
            AllowanceButton(
                active = d.appsControlAllowedUntil?.toDate()?.time?.let { it > now } == true,
                allowText = "Izinkan kelola aplikasi…",
                revokeText = "Cabut izin kelola aplikasi",
                hint = "Sementara membuka hapus data, force stop, dan uninstall aplikasi di HP anak.",
                onAllow = { pickFor = "apps" },
                onRevoke = { onAppsControlAllowance(0) },
            )
        }
        Spacer(Modifier.height(8.dp))
        AllowanceButton(
            active = d.debugAllowedUntil?.toDate()?.time?.let { it > now } == true,
            allowText = "Izinkan update aplikasi…",
            revokeText = "Cabut izin update aplikasi",
            hint = "Sementara membuka USB debugging supaya APK baru bisa dipasang lewat ADB.",
            onAllow = { pickFor = "debug" },
            onRevoke = { onDebugAllowance(0) },
        )
    }

    pickFor?.let { which ->
        DurationDialog(
            title = if (which == "apps") "Izinkan kelola aplikasi" else "Izinkan update aplikasi",
            onDismiss = { pickFor = null },
            onPick = { minutes ->
                pickFor = null
                if (which == "apps") onAppsControlAllowance(minutes) else onDebugAllowance(minutes)
            },
        )
    }
}

@Composable
private fun AllowanceButton(
    active: Boolean,
    allowText: String,
    revokeText: String,
    hint: String,
    onAllow: () -> Unit,
    onRevoke: () -> Unit,
) {
    OutlinedButton(onClick = if (active) onRevoke else onAllow, modifier = Modifier.fillMaxWidth()) {
        Text(if (active) revokeText else allowText)
    }
    Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Pilihan durasi izin sementara. Maksimal 60 menit (aturan Firestore membatasi 2 jam). */
@Composable
private fun DurationDialog(title: String, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val options = listOf(5, 10, 15, 30, 60)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text("Berapa lama?")
                Spacer(Modifier.height(8.dp))
                options.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { m ->
                            SuggestionChip(onClick = { onPick(m) }, label = { Text("$m menit") })
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Setelah waktunya habis, otomatis terkunci lagi.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

@Composable
private fun CheckRow(label: String, ok: Boolean) {
    Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (ok) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
            null,
            Modifier.size(18.dp),
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall)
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
