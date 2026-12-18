package com.merfix.kendali.ui.parent

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.merfix.kendali.data.AppRepository
import com.merfix.kendali.data.AppStatus
import com.merfix.kendali.data.ChildApp
import com.merfix.kendali.data.ChildDevice
import com.merfix.kendali.util.friendlyMessage
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

private enum class AppFilter(val label: String) { SEMUA("Semua"), MENUNGGU("Menunggu"), DIBLOKIR("Diblokir"), TOKO("Toko aplikasi") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(device: ChildDevice, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val repo = remember { AppRepository() }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val apps by remember(device.id) {
        repo.observeApps(device.id).catch { emit(emptyList()) }
    }.collectAsStateWithLifecycle(initialValue = null)

    var filter by remember { mutableStateOf(AppFilter.SEMUA) }
    var query by remember { mutableStateOf("") }

    fun decide(app: ChildApp, status: String) {
        scope.launch {
            runCatching { repo.setStatus(device.id, app.packageName, status) }
                .onFailure { snackbar.showSnackbar(it.friendlyMessage()) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Aplikasi")
                        Text(device.name, style = MaterialTheme.typography.bodySmall)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val all = apps
        if (all == null) {
            Box(Modifier.fillMaxSize().padding(padding)); return@Scaffold
        }
        val shown = all.filter { a ->
            val f = when (filter) {
                AppFilter.SEMUA -> true
                AppFilter.MENUNGGU -> a.status == AppStatus.PENDING
                AppFilter.DIBLOKIR -> a.status == AppStatus.BLOCKED || a.status == AppStatus.REJECTED
                AppFilter.TOKO -> a.isStore
            }
            f && (query.isBlank() || a.label.contains(query, true) || a.packageName.contains(query, true))
        }

        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                if (!device.isDeviceOwner) {
                    Text(
                        "Device Owner belum aktif di HP anak: blokir dan persetujuan install belum berfungsi.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    label = { Text("Cari aplikasi") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppFilter.entries.forEach { f ->
                        val count = when (f) {
                            AppFilter.MENUNGGU -> all.count { it.status == AppStatus.PENDING }
                            else -> null
                        }
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text(if (count != null && count > 0) "${f.label} ($count)" else f.label) },
                        )
                    }
                }
            }
            if (shown.isEmpty()) {
                item {
                    Text(
                        if (all.isEmpty()) "Belum ada data aplikasi. Pastikan HP anak online dan Merfix Kendali versi terbaru terpasang."
                        else "Tidak ada aplikasi di filter ini.",
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            }
            items(shown, key = { it.packageName }) { app ->
                if (app.status == AppStatus.PENDING) {
                    PendingAppCard(app, onAllow = { decide(app, AppStatus.ALLOWED) }, onReject = { decide(app, AppStatus.REJECTED) })
                } else {
                    AppRow(app, onToggle = { allowed -> decide(app, if (allowed) AppStatus.ALLOWED else AppStatus.BLOCKED) })
                }
            }
        }
    }
}

@Composable
private fun AppAvatar(label: String) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label.firstOrNull()?.uppercase() ?: "?",
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun PendingAppCard(app: ChildApp, onAllow: () -> Unit, onReject: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppAvatar(app.label)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(app.label, style = MaterialTheme.typography.titleMedium)
                    Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                    Text("Baru dipasang, menunggu persetujuan", style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onReject, modifier = Modifier.weight(1f)) { Text("Tolak & hapus") }
                Button(onClick = onAllow, modifier = Modifier.weight(1f)) { Text("Izinkan") }
            }
        }
    }
}

@Composable
private fun AppRow(app: ChildApp, onToggle: (Boolean) -> Unit) {
    Card {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            AppAvatar(app.label)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(app.label, style = MaterialTheme.typography.bodyLarge)
                val tags = buildList {
                    if (app.isStore) add("Toko aplikasi")
                    if (app.isSystem) add("Bawaan HP")
                    if (app.protected) add("Tidak bisa diblokir")
                    if (app.status == AppStatus.REJECTED) add("Sedang dihapus")
                }
                Text(
                    tags.joinToString(" · ").ifEmpty { app.packageName },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = app.status == AppStatus.ALLOWED,
                onCheckedChange = onToggle,
                enabled = !app.protected && app.status != AppStatus.REJECTED,
            )
        }
    }
}
