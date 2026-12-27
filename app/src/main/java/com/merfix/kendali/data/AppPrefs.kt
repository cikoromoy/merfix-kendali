package com.merfix.kendali.data

import android.content.Context

/** Mode aplikasi di HP ini. Disimpan lokal dan tidak berubah setelah HP anak dipasangkan. */
enum class AppMode { NONE, PARENT, CHILD }

class AppPrefs(context: Context) {
    private val sp = context.getSharedPreferences("kendali", Context.MODE_PRIVATE)

    var mode: AppMode
        get() = runCatching { AppMode.valueOf(sp.getString(KEY_MODE, null) ?: "NONE") }
            .getOrDefault(AppMode.NONE)
        set(value) = sp.edit().putString(KEY_MODE, value.name).apply()

    /** UID orang tua yang memasangkan HP anak ini (hanya terisi di mode anak). */
    var parentUid: String?
        get() = sp.getString(KEY_PARENT_UID, null)
        set(value) = sp.edit().putString(KEY_PARENT_UID, value).apply()

    val isChildPaired: Boolean get() = mode == AppMode.CHILD && parentUid != null

    /** Status kunci terakhir dari orang tua. Disimpan supaya tetap berlaku saat offline / restart. */
    var locked: Boolean
        get() = sp.getBoolean(KEY_LOCKED, false)
        set(value) {
            sp.edit().putBoolean(KEY_LOCKED, value).commit()
        }

    var lockReason: String?
        get() = sp.getString(KEY_LOCK_REASON, null)
        set(value) = sp.edit().putString(KEY_LOCK_REASON, value).apply()

    /** Batas waktu izin USB debugging sementara dari orang tua (epoch ms, 0 = tidak ada). */
    var debugAllowedUntil: Long
        get() = sp.getLong(KEY_DEBUG_UNTIL, 0L)
        set(value) = sp.edit().putLong(KEY_DEBUG_UNTIL, value).apply()

    /** Sudah pernah sinkron daftar aplikasi awal (aplikasi lama otomatis diizinkan). */
    var appsBaselineDone: Boolean
        get() = sp.getBoolean(KEY_APPS_BASELINE, false)
        set(value) = sp.edit().putBoolean(KEY_APPS_BASELINE, value).apply()

    /** Perintah orang tua: kunci otomatis selama HP di-charge. */
    var lockWhileCharging: Boolean
        get() = sp.getBoolean(KEY_LOCK_CHARGING, false)
        set(value) {
            sp.edit().putBoolean(KEY_LOCK_CHARGING, value).commit()
        }

    /** Batas waktu izin kelola aplikasi (hapus data/force stop/uninstall) dari orang tua (epoch ms). */
    var appsControlAllowedUntil: Long
        get() = sp.getLong(KEY_APPS_CONTROL_UNTIL, 0L)
        set(value) = sp.edit().putLong(KEY_APPS_CONTROL_UNTIL, value).apply()

    /** `policy.updateRequestedAt` terakhir yang sudah diproses (epoch ms). */
    var updateHandledAt: Long
        get() = sp.getLong(KEY_UPDATE_HANDLED, 0L)
        set(value) {
            sp.edit().putLong(KEY_UPDATE_HANDLED, value).commit()
        }

    /**
     * Mode Ringan: hanya kunci (manual & saat charge) yang berlaku.
     * Persetujuan install & pembatasan lain dimatikan. Diatur dari HP orang tua (`policy.mode`).
     */
    var lightMode: Boolean
        get() = sp.getBoolean(KEY_LIGHT_MODE, false)
        set(value) {
            sp.edit().putBoolean(KEY_LIGHT_MODE, value).commit()
        }

    /** Aplikasi yang dibekukan karena HP sedang terkunci (dibuka lagi saat kunci dilepas). */
    var lockFrozen: Set<String>
        get() = sp.getStringSet(KEY_LOCK_FROZEN, emptySet()).orEmpty().toSet()
        set(value) {
            sp.edit().putStringSet(KEY_LOCK_FROZEN, value).commit()
        }

    /**
     * Selama update aplikasi sendiri berlangsung, larangan "install dari luar Play Store" dibuka
     * sebentar (sampai waktu ini, epoch ms). Setelah lewat, PolicyEnforcer memasangnya lagi.
     */
    var selfUpdateUntil: Long
        get() = sp.getLong(KEY_SELF_UPDATE_UNTIL, 0L)
        set(value) {
            sp.edit().putLong(KEY_SELF_UPDATE_UNTIL, value).commit()
        }

    private companion object {
        const val KEY_MODE = "mode"
        const val KEY_PARENT_UID = "parent_uid"
        const val KEY_LOCKED = "locked"
        const val KEY_LOCK_REASON = "lock_reason"
        const val KEY_DEBUG_UNTIL = "debug_until"
        const val KEY_APPS_BASELINE = "apps_baseline"
        const val KEY_LOCK_CHARGING = "lock_charging"
        const val KEY_APPS_CONTROL_UNTIL = "apps_control_until"
        const val KEY_UPDATE_HANDLED = "update_handled"
        const val KEY_LIGHT_MODE = "light_mode"
        const val KEY_LOCK_FROZEN = "lock_frozen"
        const val KEY_SELF_UPDATE_UNTIL = "self_update_until"
    }
}
