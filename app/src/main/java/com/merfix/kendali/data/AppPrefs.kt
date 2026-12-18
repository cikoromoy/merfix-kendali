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

    private companion object {
        const val KEY_MODE = "mode"
        const val KEY_PARENT_UID = "parent_uid"
    }
}
