package com.mybbm.app.viewmodel

import android.content.Context
import com.mybbm.app.data.local.dao.BbmKustomDao
import com.mybbm.app.data.local.dao.KendaraanKustomDao
import com.mybbm.app.data.local.seed.OfflineSeedHelper
import com.mybbm.app.data.remote.supabase.SupabaseDefaultRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Mengisi Room dengan data bawaan kendaraan dan BBM, dari seed lokal maupun Supabase. */
internal class DefaultDataLoader(
    private val scope: CoroutineScope,
    private val context: Context,
    private val kendaraanKustomDao: KendaraanKustomDao,
    private val bbmKustomDao: BbmKustomDao
) {
    // Online Repository (Supabase Realtime Hybrid Cache)
    private val supabaseDefaultRepository = SupabaseDefaultRepository()

    /**
     * Mengambil data riil dari Supabase (tabel `kendaraan` dan `harga_bbm`)
     * dan menyimpannya ke cache lokal Room Database.
     * Jika database lokal masih kosong (pertama kali install / offline / Supabase tidak tersedia),
     * langsung mengisi seed lokal dari [OfflineSeedHelper] (`assets/seed_reference.json` + 10 kendaraan populer)
     * agar aplikasi langsung siap pakai secara offline.
     */
    fun load() {
        scope.launch(Dispatchers.IO) {
            // 1. Offline-First: isi segera jika Room masih kosong agar pengguna tidak menunggu jaringan
            ensureLocalSeedDataPresent()

            // 2. Coba sinkronisasi online dari Supabase (mengganti data is_default = 1 bila berhasil)
            try {
                supabaseDefaultRepository.syncKendaraan(kendaraanKustomDao)
                supabaseDefaultRepository.syncBbm(bbmKustomDao)
            } catch (e: Exception) {
                android.util.Log.e("BbmViewModel", "Gagal sinkronisasi data dari Supabase: ${e.message}", e)
            }

            // 3. Fallback defensif: pastikan database tidak pernah kosong setelah upaya sinkronisasi
            ensureLocalSeedDataPresent()
        }
    }

    private suspend fun ensureLocalSeedDataPresent() {
        try {
            if (kendaraanKustomDao.getAllKendaraanList().isEmpty()) {
                kendaraanKustomDao.insertAll(OfflineSeedHelper.getDefaultVehicles())
            }
            if (bbmKustomDao.getAllBbmList().isEmpty()) {
                bbmKustomDao.insertAll(OfflineSeedHelper.getDefaultFuels(context))
            }
        } catch (e: Exception) {
            android.util.Log.e("BbmViewModel", "Gagal memuat seed lokal offline: ${e.message}", e)
        }
    }
}
