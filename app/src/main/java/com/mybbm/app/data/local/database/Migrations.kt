package com.mybbm.app.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Versi 3 -> 4: menandai data bawaan/Supabase lewat kolom `is_default`.
 * Semua baris versi 3 dibiarkan bernilai 0 (data pengguna) agar tidak dihapus saat sinkronisasi.
 *
 * Build awal versi 3 belum punya kolom koordinat di `riwayat`, jadi kolom itu ditambahkan bila belum ada.
 * Lokasi aslinya tidak pernah tersimpan, sehingga diisi nilai bawaan `RiwayatEntity` saat itu.
 */
internal val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumnIfMissing("kendaraan_kustom", "is_default", "INTEGER NOT NULL DEFAULT 0")
        db.addColumnIfMissing("bbm_kustom", "is_default", "INTEGER NOT NULL DEFAULT 0")
        db.addColumnIfMissing("riwayat", "origin_lat", "REAL NOT NULL DEFAULT -0.502106")
        db.addColumnIfMissing("riwayat", "origin_lng", "REAL NOT NULL DEFAULT 117.153709")
        db.addColumnIfMissing("riwayat", "dest_lat", "REAL NOT NULL DEFAULT -1.265386")
        db.addColumnIfMissing("riwayat", "dest_lng", "REAL NOT NULL DEFAULT 116.8312")
    }
}

/** Database ini dimulai dari versi 3; versi 1 dan 2 tidak pernah ada dengan nama file yang sama. */
internal val ALL_MIGRATIONS = arrayOf(MIGRATION_3_4)

private fun SupportSQLiteDatabase.addColumnIfMissing(table: String, column: String, definition: String) {
    val exists = query("PRAGMA table_info(`$table`)").use { cursor ->
        val nameIndex = cursor.getColumnIndexOrThrow("name")
        generateSequence { if (cursor.moveToNext()) cursor.getString(nameIndex) else null }.any { it == column }
    }
    if (!exists) execSQL("ALTER TABLE `$table` ADD COLUMN `$column` $definition")
}
