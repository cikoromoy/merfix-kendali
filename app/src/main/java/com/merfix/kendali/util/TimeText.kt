package com.merfix.kendali.util

import com.google.firebase.Timestamp

/** "baru saja", "5 menit lalu", dst. */
fun Timestamp?.relativeId(now: Long = System.currentTimeMillis()): String {
    if (this == null) return "belum pernah"
    val diff = (now - toDate().time).coerceAtLeast(0) / 1000
    return when {
        diff < 60 -> "baru saja"
        diff < 3600 -> "${diff / 60} menit lalu"
        diff < 86_400 -> "${diff / 3600} jam lalu"
        else -> "${diff / 86_400} hari lalu"
    }
}

/** Ambil pesan yang ramah dari exception (termasuk yang dibungkus Firestore). */
fun Throwable.friendlyMessage(): String {
    var t: Throwable? = this
    while (t != null) {
        if (t is com.merfix.kendali.data.PairingException) return t.message ?: "Gagal."
        t = t.cause
    }
    return localizedMessage ?: "Terjadi kesalahan."
}
