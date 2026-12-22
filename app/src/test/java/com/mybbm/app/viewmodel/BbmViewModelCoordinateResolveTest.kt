package com.mybbm.app.viewmodel

import com.mybbm.app.data.remote.location.LocationRepository
import com.mybbm.app.domain.model.FuelModel
import com.mybbm.app.domain.model.LatLng
import com.mybbm.app.domain.model.LocationSearchResult
import com.mybbm.app.domain.model.VehicleModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.math.BigDecimal
import java.util.concurrent.atomic.AtomicInteger

class BbmViewModelCoordinateResolveTest {

    @Test
    fun resolveCoordinateSmart_usesExistingCoordWithoutSearching() = runBlocking {
        val searchCalls = AtomicInteger(0)
        val existing = LatLng(-0.1234, 117.5678)

        val resolved = BbmViewModel.resolveCoordinateSmart(
            query = "Bandara APT Pranoto",
            existingCoord = existing,
            cachedResults = emptyList(),
            searchLocations = {
                searchCalls.incrementAndGet()
                emptyList()
            }
        )

        assertEquals(existing, resolved)
        assertEquals(0, searchCalls.get())
    }

    @Test
    fun resolveCoordinateSmart_prefersCachedAutocompleteMatchBeforeSearch() = runBlocking {
        val searchCalls = AtomicInteger(0)
        val cached = listOf(
            LocationSearchResult(
                name = "Bandara APT Pranoto Samarinda",
                displayName = "Sungai Siring, Samarinda",
                lat = -0.291389,
                lon = 117.251944
            )
        )

        val resolved = BbmViewModel.resolveCoordinateSmart(
            query = "Bandara APT Pranoto",
            existingCoord = null,
            cachedResults = cached,
            searchLocations = {
                searchCalls.incrementAndGet()
                emptyList()
            }
        )

        assertEquals(-0.291389, resolved!!.lat, 0.0001)
        assertEquals(117.251944, resolved.lng, 0.0001)
        assertEquals(0, searchCalls.get())
    }

    @Test
    fun resolveCoordinateSmart_resolvesOfflineKnownLandmarkInsteadOfSamarindaDefault() = runBlocking {
        val offlineClient = OkHttpClient.Builder()
            .addInterceptor { throw IOException("No network") }
            .build()
        val offlineLocationRepo = LocationRepository(offlineClient)

        val resolved = BbmViewModel.resolveCoordinateSmart(
            query = "Bandara APT Pranoto",
            existingCoord = null,
            cachedResults = emptyList(),
            searchLocations = { offlineLocationRepo.searchLocation(it) }
        )

        assertEquals(-0.291389, resolved!!.lat, 0.0001)
        assertEquals(117.251944, resolved.lng, 0.0001)
        assertFalse(
            "Tidak boleh jatuh ke default Samarinda (-0.502106)",
            kotlin.math.abs(resolved.lat - (-0.502106)) < 0.01
        )
    }

    @Test
    fun resolveCoordinateSmart_fallsBackToStaticDictionaryWhenSearchFails() = runBlocking {
        val resolvedOrigin = BbmViewModel.resolveCoordinateSmart(
            query = "Bontang",
            existingCoord = null,
            cachedResults = emptyList(),
            searchLocations = { throw IOException("Timeout") }
        )
        val unknown = BbmViewModel.resolveCoordinateSmart(
            query = "Lokasi Tidak Dikenal XYZ",
            existingCoord = null,
            cachedResults = emptyList(),
            searchLocations = { emptyList() }
        )

        assertEquals(0.133333, resolvedOrigin!!.lat, 0.0001)
        assertEquals(117.500000, resolvedOrigin.lng, 0.0001)
        assertNull("Lokasi tidak dikenal tidak boleh ditebak", unknown)
    }

    @Test
    fun resolveStaticCoordinate_onlyMatchesWholePlaceName() {
        assertNotNull(BbmViewModel.resolveStaticCoordinate("Kota Balikpapan"))
        assertEquals(-0.525, BbmViewModel.resolveStaticCoordinate("Samarinda Seberang")!!.lat, 0.0001)
        assertNull(BbmViewModel.resolveStaticCoordinate("Jalan Balikpapan, Jakarta"))
        assertNull(BbmViewModel.resolveStaticCoordinate(""))
    }

    @Test
    fun resolveCoordinateSmart_propagatesCancellation() {
        assertThrows(CancellationException::class.java) {
            runBlocking {
                BbmViewModel.resolveCoordinateSmart(
                    query = "Bontang",
                    existingCoord = null,
                    cachedResults = emptyList(),
                    searchLocations = { throw CancellationException("dibatalkan") }
                )
            }
        }
    }

    @Test
    fun tripInputError_requiresEveryFieldAndNeverSubstitutes() {
        val vehicle = VehicleModel("v", "HONDA BEAT", "Motor", BigDecimal("60"))
        val fuel = FuelModel("f", "PERTALITE", BigDecimal("10000"))

        assertTrue(BbmViewModel.tripInputError(" ", "B", vehicle, fuel)!!.contains("lokasi awal"))
        assertTrue(BbmViewModel.tripInputError("A", "", vehicle, fuel)!!.contains("lokasi tujuan"))
        assertTrue(BbmViewModel.tripInputError("A", "B", null, fuel)!!.contains("kendaraan"))
        assertTrue(BbmViewModel.tripInputError("A", "B", vehicle, null)!!.contains("BBM"))
        assertNull(BbmViewModel.tripInputError("A", "B", vehicle, fuel))
    }
}
