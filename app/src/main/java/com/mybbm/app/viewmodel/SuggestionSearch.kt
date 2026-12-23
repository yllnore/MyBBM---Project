package com.mybbm.app.viewmodel

import com.mybbm.app.data.remote.location.LocationRepository
import com.mybbm.app.domain.model.FuelModel
import com.mybbm.app.domain.model.LocationSearchResult
import com.mybbm.app.domain.model.SearchSuggestionItem
import com.mybbm.app.domain.model.VehicleModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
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
    private val _locationQueryFlow = MutableStateFlow("")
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
            _locationQueryFlow
                .debounce(500L)
                .distinctUntilChanged()
                .collectLatest { query ->
                    val trimmed = query.trim()
                    if (trimmed.length < 2) {
                        _searchResults.value = emptyList()
                        _activeSearchList.value = _activeSearchList.value.filterNot { it is SearchSuggestionItem.Location }
                        _isSearchingLocation.value = false
                    } else {
                        _isSearchingLocation.value = true
                        try {
                            val results = locationRepository.searchLocation(trimmed)
                            if (_locationQueryFlow.value.trim().length >= 2) {
                                _searchResults.value = results
                                _activeSearchList.value = _activeSearchList.value.filterNot { it is SearchSuggestionItem.Location } + results.map { SearchSuggestionItem.Location(it) }
                            }
                        } catch (e: Exception) {
                            _searchResults.value = emptyList()
                            _activeSearchList.value = _activeSearchList.value.filterNot { it is SearchSuggestionItem.Location }
                        } finally {
                            _isSearchingLocation.value = false
                        }
                    }
                }
        }
    }

    /**
     * Memanggil pencarian lokasi ke OpenStreetMap Nominatim API menggunakan Flow debounce 500ms.
     */
    fun searchLocation(query: String) {
        _locationQueryFlow.value = query
    }

    /**
     * Memfilter daftar kendaraan lokal dan mengisi state tunggal `activeSearchList`.
     */
    fun filterVehicles(query: String) {
        _locationQueryFlow.value = ""
        _isSearchingLocation.value = false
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
        _locationQueryFlow.value = ""
        _isSearchingLocation.value = false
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
        _locationQueryFlow.value = ""
        _searchResults.value = emptyList()
        _activeSearchList.value = _activeSearchList.value.filterNot { it is SearchSuggestionItem.Location }
        _isSearchingLocation.value = false
    }

    /** Mengosongkan semua saran, termasuk kendaraan dan BBM. */
    fun reset() {
        _searchResults.value = emptyList()
        _activeSearchList.value = emptyList()
        _isSearchingLocation.value = false
    }
}
