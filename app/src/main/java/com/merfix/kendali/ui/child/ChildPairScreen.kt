package com.merfix.kendali.ui.child

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.merfix.kendali.data.DeviceRepository
import com.merfix.kendali.data.PairingRepository
import com.merfix.kendali.util.QrCode
import com.merfix.kendali.util.friendlyMessage
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun ChildPairScreen(onBack: () -> Unit, onPaired: (parentUid: String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pairingRepo = remember { PairingRepository() }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit(c: String) {
        if (c.length != 6) { error = "Kode harus 6 angka."; return }
        scope.launch {
            busy = true; error = null
            runCatching {
                val auth = FirebaseAuth.getInstance()
                val user = auth.currentUser ?: auth.signInAnonymously().await().user
                    ?: throw IllegalStateException("Gagal masuk ke server.")
                pairingRepo.claimPairing(c, user.uid, DeviceRepository.deviceInfo(context))
            }.onSuccess(onPaired)
                .onFailure { error = it.friendlyMessage() }
            busy = false
        }
    }

    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        val parsed = QrCode.parse(result.contents)
        when {
            result.contents == null -> Unit // dibatalkan
            parsed == null -> error = "QR ini bukan kode Merfix Kendali."
            else -> { code = parsed; submit(parsed) }
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .safeDrawingPadding()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text("Pasangkan HP anak", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                "Di HP orang tua, tekan \"Tambah HP anak\", lalu scan QR yang muncul.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = {
                    scanner.launch(
                        ScanOptions()
                            .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                            .setPrompt("Arahkan ke QR di HP orang tua")
                            .setBeepEnabled(false)
                            .setOrientationLocked(false)
                    )
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            ) {
                Icon(Icons.Filled.QrCodeScanner, null)
                Spacer(Modifier.padding(4.dp))
                Text("Scan QR")
            }
            Spacer(Modifier.height(20.dp))
            Text("atau ketik kodenya:", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = code,
                onValueChange = { v -> code = v.filter(Char::isDigit).take(6) },
                label = { Text("Kode 6 angka") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(16.dp))
            if (busy) {
                CircularProgressIndicator()
            } else {
                OutlinedButton(onClick = { submit(code) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Pasangkan")
                }
            }
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = onBack, enabled = !busy) { Text("Kembali") }
        }
    }
}
