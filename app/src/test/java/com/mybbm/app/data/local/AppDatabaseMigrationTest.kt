package com.mybbm.app.data.local

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.mybbm.app.data.local.database.AppDatabase
import com.mybbm.app.data.local.entity.RiwayatEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Membuka file database versi lama dengan Room asli dan memastikan data pengguna tidak hilang.
 * Skema versi 3 disalin dari entity pada commit fc3de24 (tanpa koordinat) dan c4e0b31 (dengan koordinat).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AppDatabaseMigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dbName = "migration-test.db"

    @After
    fun tearDown() {
        context.deleteDatabase(dbName)
    }

    @Test
    fun version3WithCoordinates_keepsAllUserData() = runBlocking {
        createVersion3(hasCoordinates = true)

        val db = AppDatabase.build(context, dbName)
        try {
            assertUserDataKept(db)
            val trip = db.riwayatDao().getAllRiwayatList().single()
            assertEquals(0.13, trip.originLat, 0.0001)
            assertEquals(116.98, trip.destLng, 0.0001)
        } finally {
            db.close()
        }
    }

    @Test
    fun version3WithoutCoordinates_keepsAllUserData() = runBlocking {
        createVersion3(hasCoordinates = false)

        val db = AppDatabase.build(context, dbName)
        try {
            assertUserDataKept(db)
        } finally {
            db.close()
        }
    }

    @Test
    fun currentVersion_keepsDataWhenReopened() = runBlocking {
        val trip = RiwayatEntity(id = "r1", lokasiAsal = "A", lokasiTujuan = "B", jarakKm = 1.0, totalBiaya = 167.0)
        AppDatabase.build(context, dbName).apply { riwayatDao().insertRiwayat(trip) }.close()

        val db = AppDatabase.build(context, dbName)
        try {
            assertEquals(listOf(trip), db.riwayatDao().getAllRiwayatList())
        } finally {
            db.close()
        }
    }

    @Test
    fun missingMigration_failsInsteadOfDeletingData() {
        createVersion3(hasCoordinates = true, version = 2)

        val db = AppDatabase.build(context, dbName)
        try {
            assertThrows(IllegalStateException::class.java) {
                runBlocking { db.riwayatDao().getAllRiwayatList() }
            }
        } finally {
            db.close()
        }

        SQLiteDatabase.openDatabase(context.getDatabasePath(dbName).path, null, SQLiteDatabase.OPEN_READONLY).use {
            it.rawQuery("SELECT COUNT(*) FROM riwayat", null).use { cursor ->
                cursor.moveToFirst()
                assertEquals(1, cursor.getInt(0))
            }
        }
    }

    private suspend fun assertUserDataKept(db: AppDatabase) {
        val vehicle = db.kendaraanKustomDao().getAllKendaraanList().single()
        assertEquals("HONDA JAZZ", vehicle.nama)
        assertEquals(15.5, vehicle.rasioKonsumsi, 0.001)
        // Harus tetap dianggap data pengguna agar tidak dihapus saat sinkronisasi Supabase
        assertFalse(vehicle.isDefault)

        val fuel = db.bbmKustomDao().getAllBbmList().single()
        assertEquals("BBM ECERAN", fuel.nama)
        assertEquals(12000.0, fuel.harga, 0.001)
        assertFalse(fuel.isDefault)

        val trip = db.riwayatDao().getAllRiwayatList().single()
        assertEquals("Bontang", trip.lokasiAsal)
        assertEquals("Tenggarong", trip.lokasiTujuan)
        assertEquals(98000.0, trip.totalBiaya, 0.001)
        assertEquals(1700L, trip.timestamp)
    }

    private fun createVersion3(hasCoordinates: Boolean, version: Int = 3) {
        val file = context.getDatabasePath(dbName).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE `kendaraan_kustom` (`id` TEXT NOT NULL, `nama` TEXT NOT NULL, `tipe` TEXT NOT NULL, `rasio_konsumsi` REAL NOT NULL, `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE `bbm_kustom` (`id` TEXT NOT NULL, `nama` TEXT NOT NULL, `harga` REAL NOT NULL, `icon_res_id` INTEGER, `warna_hex` TEXT, `created_at` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            val coordinateColumns = if (hasCoordinates) {
                "`origin_lat` REAL NOT NULL, `origin_lng` REAL NOT NULL, `dest_lat` REAL NOT NULL, `dest_lng` REAL NOT NULL, "
            } else ""
            db.execSQL("CREATE TABLE `riwayat` (`id` TEXT NOT NULL, `lokasi_asal` TEXT NOT NULL, `lokasi_tujuan` TEXT NOT NULL, `jarak_km` REAL NOT NULL, `total_biaya` REAL NOT NULL, `timestamp` INTEGER NOT NULL, `total_liter` REAL NOT NULL, `nama_kendaraan` TEXT NOT NULL, `nama_bbm` TEXT NOT NULL, ${coordinateColumns}PRIMARY KEY(`id`))")

            db.execSQL("INSERT INTO kendaraan_kustom VALUES ('v1', 'HONDA JAZZ', 'Mobil', 15.5, 1500)")
            db.execSQL("INSERT INTO bbm_kustom VALUES ('f1', 'BBM ECERAN', 12000, NULL, NULL, 1600)")
            val coordinates = if (hasCoordinates) ", 0.13, 117.5, -0.41, 116.98" else ""
            db.execSQL("INSERT INTO riwayat VALUES ('t1', 'Bontang', 'Tenggarong', 120.5, 98000, 1700, 8.1, 'HONDA JAZZ', 'BBM ECERAN'$coordinates)")
            db.version = version
        }
    }
}
