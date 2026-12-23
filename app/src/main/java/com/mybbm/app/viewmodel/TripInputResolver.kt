package com.mybbm.app.viewmodel

import com.mybbm.app.data.remote.location.LocationRepository
import com.mybbm.app.domain.model.FuelModel
import com.mybbm.app.domain.model.LatLng
import com.mybbm.app.domain.model.LocationSearchResult
import com.mybbm.app.domain.model.VehicleModel
import kotlinx.coroutines.CancellationException
import java.util.Locale

/**
 * Memvalidasi isian form dan mengubah nama lokasi menjadi koordinat.
 * Tidak bergantung pada Android sehingga bisa diuji langsung.
 */
internal object TripInputResolver {
    // Kamus koordinat kota dan titik penting di Kalimantan Timur
    private val locationCoordinates = mapOf(
        "polnes" to LatLng(-0.536500, 117.128500),
        "politeknik negeri samarinda" to LatLng(-0.536500, 117.128500),
        "samarinda" to LatLng(-0.502106, 117.153709),
        "samarinda seberang" to LatLng(-0.525000, 117.123000),
        "big mall" to LatLng(-0.520556, 117.120556),
        "jembatan mahakam" to LatLng(-0.518889, 117.128611),
        "unmul" to LatLng(-0.468889, 117.156111),
        "universitas mulawarman" to LatLng(-0.468889, 117.156111),
        "balikpapan" to LatLng(-1.265386, 116.831200),
        "bsb" to LatLng(-1.278333, 116.858333),
        "balikpapan superblock" to LatLng(-1.278333, 116.858333),
        "pantai manggar" to LatLng(-1.218889, 116.981944),
        "bandara sepinggan" to LatLng(-1.268333, 116.894444),
        "bontang" to LatLng(0.133333, 117.500000),
        "tenggarong" to LatLng(-0.416667, 116.983333),
        "penajam" to LatLng(-1.328333, 116.758333)
    )

    /** Mengembalikan null jika nama tidak persis ada di kamus, agar lokasi tidak ditebak. */
    fun resolveStaticCoordinate(input: String): LatLng? {
        val clean = input.trim().lowercase(Locale.ROOT).removePrefix("kota ").trim()
        return locationCoordinates[clean]
    }

    /** Pesan untuk input pertama yang belum valid, atau null jika form siap dihitung. */
    fun tripInputError(
        origin: String,
        destination: String,
        vehicle: VehicleModel?,
        fuel: FuelModel?
    ): String? = when {
        origin.isBlank() -> "Silakan tentukan lokasi awal terlebih dahulu"
        destination.isBlank() -> "Silakan tentukan lokasi tujuan terlebih dahulu"
        vehicle == null -> "Silakan pilih kendaraan dari daftar"
        fuel == null -> "Silakan pilih jenis BBM dari daftar"
        else -> null
    }

    fun locationNotFoundMessage(field: String): String =
        "Lokasi $field tidak ditemukan. Periksa ejaan atau koneksi internet."

    suspend fun resolveCoordinateSmart(
        query: String,
        existingCoord: LatLng?,
        cachedResults: List<LocationSearchResult>,
        searchLocations: suspend (String) -> List<LocationSearchResult>
    ): LatLng? {
        if (existingCoord != null) return existingCoord

        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            // 1. Nama yang sama persis: hasil autocomplete dulu, lalu kamus. Kamus didahulukan dari pencocokan
            //    sebagian agar "Samarinda" tidak berubah menjadi sembarang tempat yang alamatnya di Samarinda.
            val exactMatch = cachedResults.firstOrNull { item ->
                item.title.equals(trimmed, ignoreCase = true) ||
                    item.name.equals(trimmed, ignoreCase = true)
            }
            if (exactMatch != null) return LatLng(exactMatch.lat, exactMatch.lon)
            resolveStaticCoordinate(trimmed)?.let { return it }

            // 2. Hasil autocomplete yang memuat teks tersebut
            val cachedMatch = cachedResults.firstOrNull { item ->
                item.title.contains(trimmed, ignoreCase = true) ||
                    item.name.contains(trimmed, ignoreCase = true) ||
                    item.displayName.contains(trimmed, ignoreCase = true)
            }
            if (cachedMatch != null) {
                return LatLng(cachedMatch.lat, cachedMatch.lon)
            }

            // 3. Auto-resolve via LocationRepository (Nominatim online / KNOWN_LANDMARKS offline)
            val searched = try {
                searchLocations(trimmed).firstOrNull()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (searched != null) {
                return LatLng(searched.lat, searched.lon)
            }
        }

        return null
    }
}
