package com.merfix.kendali.util

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

object QrCode {
    /** Isi QR untuk pairing. Diberi awalan supaya QR lain tidak ikut terbaca sebagai kode. */
    private const val PREFIX = "merfix-kendali:"

    fun payloadFor(code: String) = PREFIX + code

    /** Ambil kode 6 digit dari hasil scan, atau null kalau bukan QR Kendali. */
    fun parse(scanned: String?): String? {
        val raw = scanned?.trim() ?: return null
        val code = if (raw.startsWith(PREFIX)) raw.removePrefix(PREFIX) else raw
        return code.takeIf { it.length == 6 && it.all(Char::isDigit) }
    }

    fun render(content: String, size: Int = 512): ImageBitmap {
        val matrix = QRCodeWriter().encode(
            content, BarcodeFormat.QR_CODE, size, size,
            mapOf(EncodeHintType.MARGIN to 1),
        )
        val pixels = IntArray(size * size) { i ->
            if (matrix[i % size, i / size]) Color.BLACK else Color.WHITE
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}
