package com.mybbm.app.viewmodel

import com.mybbm.app.data.remote.location.LocationRepository
import com.mybbm.app.domain.model.FuelModel
import com.mybbm.app.domain.model.LocationSearchResult
import com.mybbm.app.domain.model.SearchSuggestionItem
import com.mybbm.app.domain.model.VehicleModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

/** Saran autocomplete di beranda: lokasi dari Nominatim, kendaraan dan BBM dari data lokal. */
internal class SuggestionSearch(
    private val scope: CoroutineScope,
    private val locationRepository: LocationRepository,
    private val vehicles: StateFlow<List<VehicleModel>>,
    private val fuels: StateFlow<List<FuelModel>>,
    private val selectedVehicle: StateFlow<VehicleModel?>,
    private val selectedFuel: StateFlow<FuelModel?>
) {
    private val searchRequests = MutableSharedFlow<String>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    // Teks yang sedang dicari, dan teks pemilik isi _searchResults (kosong jika belum ada hasil)
    private var locationQuery = ""
    private var resultsQuery = ""

    private val _searchResults = MutableStateFlow<List<LocationSearchResult>>(emptyList())
    val searchResults: StateFlow<List<LocationSearchResult>> = _searchResults.asStateFlow()

    // State tunggal penampung seluruh hasil saran autocomplete (Lokasi, Kendaraan, atau BBM)
    private val _activeSearchList = MutableStateFlow<List<SearchSuggestionItem>>(emptyList())
    val activeSearchList: StateFlow<List<SearchSuggestionItem>> = _activeSearchList.asStateFlow()

    private val _isSearchingLocation = MutableStateFlow(false)
    val isSearchingLocation: StateFlow<Boolean> = _isSearchingLocation.asStateFlow()

    /** Mulai memantau kata kunci lokasi; dipanggil sekali saat ViewModel dibuat. */
    @OptIn(FlowPreview::class)
    fun start() {
        scope.launch {
            searchRequests
                .debounce(500L)
                .collectLatest { query ->
                    if (query.length < 2 || query != locationQuery || query == resultsQuery) return@collectLatest
                    val results = try {
                        locationRepository.searchLocation(query)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyList()
                    }
                    // Teks bisa berubah selama menunggu jaringan; hasil untuk teks lama dibuang
                    if (query == locationQuery) {
                        resultsQuery = query
                        showLocations(results)
                    }
                }
        }
    }

    /**
     * Mencari lokasi ke OpenStreetMap Nominatim setelah pengguna berhenti mengetik 500ms.
     */
    fun searchLocation(query: String) {
        locationQuery = query.trim()
        if (locationQuery.length < 2) {
            clearSearchResults()
            return
        }
        // Jeda 500ms ikut dihitung sebagai mencari, agar tidak tampil "tidak ditemukan" sebelum dicari
        _isSearchingLocation.value = locationQuery != resultsQuery
        searchRequests.tryEmit(locationQuery)
    }

    /** Hasil pencarian terakhir, hanya jika memang milik [query]. */
    fun resultsFor(query: String): List<LocationSearchResult> =
        if (query.trim() == resultsQuery) _searchResults.value else emptyList()

    private fun showLocations(results: List<LocationSearchResult>) {
        _searchResults.value = results
        _activeSearchList.value = _activeSearchList.value.filterNot { it is SearchSuggestionItem.Location } +
            results.map { SearchSuggestionItem.Location(it) }
        _isSearchingLocation.value = false
    }

    /**
     * Memfilter daftar kendaraan lokal dan mengisi state tunggal `activeSearchList`.
     */
    fun filterVehicles(query: String) {
        clearSearchResults()
        val allVehicles = vehicles.value
        val trimmed = query.trim()
        val filtered = if (trimmed.isBlank() || trimmed.equals(selectedVehicle.value?.name, ignoreCase = true)) {
            allVehicles
        } else {
            allVehicles.filter {
                it.name.contains(trimmed, ignoreCase = true) ||
                it.type.contains(trimmed, ignoreCase = true)
            }
        }
        _activeSearchList.value = filtered.map { SearchSuggestionItem.Vehicle(it) }
    }

    /**
     * Memfilter daftar jenis BBM lokal dan mengisi state tunggal `activeSearchList`.
     */
    fun filterFuels(query: String) {
        clearSearchResults()
        val allFuels = fuels.value
        val trimmed = query.trim()
        val filtered = if (trimmed.isBlank() || trimmed.equals(selectedFuel.value?.name, ignoreCase = true)) {
            allFuels
        } else {
            allFuels.filter {
                it.name.contains(trimmed, ignoreCase = true)
            }
        }
        _activeSearchList.value = filtered.map { SearchSuggestionItem.Fuel(it) }
    }

    fun clearSearchResults() {
        locationQuery = ""
        resultsQuery = ""
        showLocations(emptyList())
    }

    /** Mengosongkan semua saran, termasuk kendaraan dan BBM. */
    fun reset() {
        clearSearchResults()
        _activeSearchList.value = emptyList()
    }
}
