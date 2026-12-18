package com.merfix.kendali.ui.parent

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.merfix.kendali.util.QrCode
import kotlinx.coroutines.delay

@Composable
fun PairingQrDialog(code: String, onDismiss: () -> Unit, validSeconds: Int = 600) {
    val qr = remember(code) { QrCode.render(QrCode.payloadFor(code)) }
    var left by remember(code) { mutableIntStateOf(validSeconds) }
    LaunchedEffect(code) {
        while (left > 0) { delay(1000); left-- }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pasangkan HP anak") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Di HP anak, pilih \"HP Anak\" lalu scan QR ini atau ketik kodenya.")
                Spacer(Modifier.height(16.dp))
                Image(qr, "QR pairing", Modifier.size(220.dp))
                Spacer(Modifier.height(12.dp))
                Text(
                    code.chunked(3).joinToString(" "),
                    style = MaterialTheme.typography.headlineMedium,
                    fontFamily = FontFamily.Monospace,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (left > 0) "Berlaku %d:%02d lagi".format(left / 60, left % 60)
                    else "Kode kedaluwarsa, tutup lalu buat lagi.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
    )
}
