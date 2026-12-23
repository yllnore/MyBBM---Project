package com.mybbm.app.data.local

import android.content.Context

/**
 * Mengingat data bawaan yang dihapus pengguna, agar tidak muncul lagi saat sinkronisasi berikutnya.
 * Nama ikut dicatat karena id di seed lokal berbeda dengan id di Supabase.
 */
class DeletedDefaults(context: Context, private val kind: String) {
    private val preferences = context.getSharedPreferences("deleted_defaults", Context.MODE_PRIVATE)

    fun remember(id: String, name: String, isDefault: Boolean) {
        // Data yang pernah diedit tidak lagi bertanda bawaan, tetapi id-nya tetap sama dengan aslinya
        val names = if (isDefault) read(KEY_NAMES) + normalize(name) else read(KEY_NAMES)
        preferences.edit()
            .putStringSet("$kind.$KEY_IDS", read(KEY_IDS) + id)
            .putStringSet("$kind.$KEY_NAMES", names)
            .apply()
    }

    fun contains(id: String, name: String): Boolean = id in read(KEY_IDS) || normalize(name) in read(KEY_NAMES)

    private fun read(key: String): Set<String> = preferences.getStringSet("$kind.$key", null).orEmpty().toSet()

    private fun normalize(name: String) = name.trim().uppercase()

    companion object {
        const val VEHICLES = "vehicles"
        const val FUELS = "fuels"
        private const val KEY_IDS = "ids"
        private const val KEY_NAMES = "names"
    }
}
