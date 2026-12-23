package com.mybbm.app.viewmodel

import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.mybbm.app.data.local.DeletedDefaults
import com.mybbm.app.data.local.WalkthroughPreferences
import com.mybbm.app.data.local.database.AppDatabase
import com.mybbm.app.data.local.entity.toFuelModel
import com.mybbm.app.data.local.entity.toHistoryModel
import com.mybbm.app.data.local.entity.toVehicleModel
import com.mybbm.app.data.remote.location.LocationRepository
import com.mybbm.app.data.remote.routing.OsrmRouteRepository
import com.mybbm.app.data.remote.spbu.SpbuRepository
import com.mybbm.app.domain.model.CalculationResult
import com.mybbm.app.domain.model.FuelModel
import com.mybbm.app.domain.model.HistoryModel
import com.mybbm.app.domain.model.LatLng
import com.mybbm.app.domain.model.LocationSearchResult
import com.mybbm.app.domain.model.SearchSuggestionItem
import com.mybbm.app.domain.model.VehicleModel
import com.mybbm.app.domain.usecase.HitungBiayaUseCase
import com.mybbm.app.util.DeviceLocationHelper
import com.mybbm.app.widget.TripCalculatorWidgetProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Locale

class BbmViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {

    // 1. Offline Storage (Room Database - Cache Supabase + Data Pengguna)
    private val db = AppDatabase.getInstance(application)
    private val kendaraanKustomDao = db.kendaraanKustomDao()
    private val bbmKustomDao = db.bbmKustomDao()
    private val riwayatDao = db.riwayatDao()

    // Layanan remote & domain lainnya
    private val hitungBiayaUseCase = HitungBiayaUseCase()
    private val locationRepository = LocationRepository()
    private val osrmRouteRepository = OsrmRouteRepository()
    private val spbuRepository = SpbuRepository()

    private val _isDetectingLocation = MutableStateFlow(false)
    val isDetectingLocation: StateFlow<Boolean> = _isDetectingLocation.asStateFlow()

    // Navigation State
    private val navigator = ScreenNavigator()
    val currentScreen: StateFlow<AppScreen> = navigator.currentScreen

    // App Walkthrough State (muncul 1x pada pemakaian pertama)
    private val _showWalkthrough = MutableStateFlow(false)
    val showWalkthrough: StateFlow<Boolean> = _showWalkthrough.asStateFlow()

    fun triggerFirstTimeWalkthroughIfNeeded() {
        val appContext = getApplication<Application>()
        if (!WalkthroughPreferences.hasSeenWalkthrough(appContext)) {
            _showWalkthrough.value = true
        }
    }

    fun completeWalkthrough() {
        _showWalkthrough.value = false
        WalkthroughPreferences.setHasSeenWalkthrough(getApplication(), true)
    }

    // Form Input State
    private val _origin = MutableStateFlow("")
    val origin: StateFlow<String> = _origin.asStateFlow()
    val lokasiAwal: StateFlow<String> get() = origin

    private val _destination = MutableStateFlow("")
    val destination: StateFlow<String> = _destination.asStateFlow()
    val lokasiTujuan: StateFlow<String> get() = destination

    private val _selectedVehicle = MutableStateFlow<VehicleModel?>(null)
    val selectedVehicle: StateFlow<VehicleModel?> = _selectedVehicle.asStateFlow()

    private val _selectedFuel = MutableStateFlow<FuelModel?>(null)
    val selectedFuel: StateFlow<FuelModel?> = _selectedFuel.asStateFlow()

    // Bertambah setiap kali form dikosongkan, agar beranda ikut mengosongkan teks di kolomnya
    private val _formResets = MutableStateFlow(0)
    val formResets: StateFlow<Int> = _formResets.asStateFlow()

    // Map Camera Persistence Across Navigation
    private val _homeMapCenter = MutableStateFlow<LatLng?>(null)
    val homeMapCenter: StateFlow<LatLng?> = _homeMapCenter.asStateFlow()

    private val _homeMapZoom = MutableStateFlow<Double?>(null)
    val homeMapZoom: StateFlow<Double?> = _homeMapZoom.asStateFlow()

    private val _resultMapCenter = MutableStateFlow<LatLng?>(null)
    val resultMapCenter: StateFlow<LatLng?> = _resultMapCenter.asStateFlow()

    private val _resultMapZoom = MutableStateFlow<Double?>(null)
    val resultMapZoom: StateFlow<Double?> = _resultMapZoom.asStateFlow()

    fun updateHomeMapCamera(center: LatLng, zoom: Double) {
        _homeMapCenter.value = center
        _homeMapZoom.value = zoom
    }

    fun updateResultMapCamera(center: LatLng, zoom: Double) {
        _resultMapCenter.value = center
        _resultMapZoom.value = zoom
    }

    // Koordinat Asal & Tujuan untuk peta OSM
    private val _originCoord = MutableStateFlow<LatLng?>(null)
    val originCoord: StateFlow<LatLng?> = _originCoord.asStateFlow()

    private val _destinationCoord = MutableStateFlow<LatLng?>(null)
    val destinationCoord: StateFlow<LatLng?> = _destinationCoord.asStateFlow()

    // Rute polyline points untuk digambar di peta & estimasi jarak OSRM
    private val _routePoints = MutableStateFlow<List<LatLng>>(emptyList())
    val routePoints: StateFlow<List<LatLng>> = _routePoints.asStateFlow()

    private val _estimatedDistanceKm = MutableStateFlow<BigDecimal?>(null)
    val estimatedDistanceKm: StateFlow<BigDecimal?> = _estimatedDistanceKm.asStateFlow()

    private val routePreview =
        RoutePreview(viewModelScope, osrmRouteRepository, _routePoints, _estimatedDistanceKm)

    // Job handles untuk mencegah race condition / overwrite state oleh request lama
    private var spbuFetchJob: Job? = null
    private var originResolveJob: Job? = null
    private var destResolveJob: Job? = null
    private var calculationJob: Job? = null
    private var restoreJob: Job? = null
    private var pickLocationJob: Job? = null
    private var detectLocationJob: Job? = null

    // True selama lokasi dari form sedang dicari sebelum layar hasil dibuka
    private val _isCalculating = MutableStateFlow(false)
    val isCalculating: StateFlow<Boolean> = _isCalculating.asStateFlow()

    private fun cancelCalculation() {
        calculationJob?.cancel()
        _isCalculating.value = false
    }

    // Calculation Result
    private val _calculationResult = MutableStateFlow<CalculationResult?>(null)
    val calculationResult: StateFlow<CalculationResult?> = _calculationResult.asStateFlow()

    // Toast message
    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    // Map Location Picker Mode State
    private val _mapPickMode = MutableStateFlow(MapPickMode.NONE)
    val mapPickMode: StateFlow<MapPickMode> = _mapPickMode.asStateFlow()

    fun startPickingLocation(mode: MapPickMode) {
        pickLocationJob?.cancel()
        _mapPickMode.value = mode
    }

    fun cancelPickingLocation() {
        pickLocationJob?.cancel()
        _mapPickMode.value = MapPickMode.NONE
    }

    fun confirmPickedLocation(latLng: LatLng, addressName: String) {
        val mode = _mapPickMode.value
        if (mode == MapPickMode.ORIGIN) {
            cancelLocationDetection()
            _origin.value = addressName
            _originCoord.value = latLng
            checkAndCalculateOsrmRoute()
        } else if (mode == MapPickMode.DESTINATION) {
            _destination.value = addressName
            _destinationCoord.value = latLng
            checkAndCalculateOsrmRoute()
        }
        _mapPickMode.value = MapPickMode.NONE
    }

    fun confirmPickedLocationWithReverseGeocode(latLng: LatLng, context: Context) {
        val mode = _mapPickMode.value
        if (mode == MapPickMode.NONE) return

        // Nama jalan dicari lewat internet; membatalkan pilih lokasi ikut menghentikan pencarian ini
        pickLocationJob?.cancel()
        pickLocationJob = viewModelScope.launch {
            val address = locationRepository.reverseGeocode(latLng.lat, latLng.lng)

            val fallbackName = if (mode == MapPickMode.ORIGIN) "Lokasi Asal Dipilih" else "Lokasi Tujuan Dipilih"
            val finalName = address ?: fallbackName

            confirmPickedLocation(latLng, finalName)
            showToast("Lokasi berhasil dipilih!")
        }
    }

    // 2. Flow Data Kendaraan dari Room Database (Cache Supabase + Kustom Pengguna)
    val vehicles: StateFlow<List<VehicleModel>> = kendaraanKustomDao.getAllKendaraan()
        .map { list ->
            list.map { it.toVehicleModel() }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // 3. Flow Data Jenis BBM dari Room Database (Cache Supabase + Kustom Pengguna)
    val fuels: StateFlow<List<FuelModel>> = bbmKustomDao.getAllBbm()
        .map { list ->
            list.map { it.toFuelModel() }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Riwayat Perjalanan (100% Offline Room)
    val histories: StateFlow<List<HistoryModel>> = riwayatDao.getAllRiwayat()
        .map { list ->
            val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id", "ID"))
            list.map { it.toHistoryModel(sdf) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Saran autocomplete (Lokasi, Kendaraan, atau BBM)
    private val suggestionSearch = SuggestionSearch(
        scope = viewModelScope,
        locationRepository = locationRepository,
        vehicles = vehicles,
        fuels = fuels,
        selectedVehicle = selectedVehicle,
        selectedFuel = selectedFuel
    )
    val searchResults: StateFlow<List<LocationSearchResult>> = suggestionSearch.searchResults
    val activeSearchList: StateFlow<List<SearchSuggestionItem>> = suggestionSearch.activeSearchList
    val isSearchingLocation: StateFlow<Boolean> = suggestionSearch.isSearchingLocation

    private val deletedVehicles = DeletedDefaults(application, DeletedDefaults.VEHICLES)
    private val deletedFuels = DeletedDefaults(application, DeletedDefaults.FUELS)

    // CRUD data pengguna & dialog state
    private val userDataEditor = UserDataEditor(
        scope = viewModelScope,
        kendaraanKustomDao = kendaraanKustomDao,
        bbmKustomDao = bbmKustomDao,
        riwayatDao = riwayatDao,
        deletedVehicles = deletedVehicles,
        deletedFuels = deletedFuels,
        fuels = fuels,
        selectedVehicle = _selectedVehicle,
        selectedFuel = _selectedFuel,
        showToast = this::showToast
    )
    val showAddVehicleDialog: MutableStateFlow<Boolean> = userDataEditor.showAddVehicleDialog
    val showEditVehicleDialog: MutableStateFlow<Boolean> = userDataEditor.showEditVehicleDialog
    val showDeleteVehicleDialog: MutableStateFlow<Boolean> = userDataEditor.showDeleteVehicleDialog
    val vehicleToEditOrDelete: MutableStateFlow<VehicleModel?> = userDataEditor.vehicleToEditOrDelete

    val showAddFuelDialog: MutableStateFlow<Boolean> = userDataEditor.showAddFuelDialog
    val showEditFuelDialog: MutableStateFlow<Boolean> = userDataEditor.showEditFuelDialog
    val showDeleteFuelDialog: MutableStateFlow<Boolean> = userDataEditor.showDeleteFuelDialog
    val fuelToEditOrDelete: MutableStateFlow<FuelModel?> = userDataEditor.fuelToEditOrDelete

    val showDeleteHistoryDialog: MutableStateFlow<Boolean> = userDataEditor.showDeleteHistoryDialog
    val historyToDelete: MutableStateFlow<HistoryModel?> = userDataEditor.historyToDelete
    val showDeleteAllHistoryDialog: MutableStateFlow<Boolean> = userDataEditor.showDeleteAllHistoryDialog

    // Data bawaan (seed lokal + Supabase)
    private val defaultDataLoader = DefaultDataLoader(
        scope = viewModelScope,
        context = application,
        kendaraanKustomDao = kendaraanKustomDao,
        bbmKustomDao = bbmKustomDao,
        deletedVehicles = deletedVehicles,
        deletedFuels = deletedFuels
    )

    init {
        restoreTripForm()
        savedStateHandle.setSavedStateProvider(KEY_TRIP_FORM) { currentTripForm().toBundle() }
        loadDefaultDatasetsFromSupabase()
        suggestionSearch.start()
        keepSelectionUpToDate()
    }

    /**
     * Memperbarui kendaraan dan BBM terpilih saat datanya berubah, misalnya harga baru dari Supabase.
     * Nama dipakai untuk data bawaan karena id seed lokal berganti setelah sinkronisasi pertama.
     */
    private fun keepSelectionUpToDate() {
        viewModelScope.launch {
            vehicles.collect { list ->
                val selected = _selectedVehicle.value ?: return@collect
                val latest = list.find { it.id == selected.id }
                    ?: list.find { selected.isDefault && it.isDefault && it.name == selected.name }
                if (latest != null) _selectedVehicle.value = latest
            }
        }
        viewModelScope.launch {
            fuels.collect { list ->
                val selected = _selectedFuel.value ?: return@collect
                val latest = list.find { it.id == selected.id }
                    ?: list.find { selected.isDefault && it.isDefault && it.name == selected.name }
                if (latest != null) _selectedFuel.value = latest
            }
        }
    }

    private fun currentTripForm() = TripFormSnapshot(
        origin = _origin.value,
        destination = _destination.value,
        originCoord = _originCoord.value,
        destinationCoord = _destinationCoord.value,
        vehicleId = _selectedVehicle.value?.id,
        fuelId = _selectedFuel.value?.id,
        passedSplash = currentScreen.value != AppScreen.SPLASH
    )

    /** Mengembalikan isian form jika Android sempat menutup aplikasi di latar belakang. */
    private fun restoreTripForm() {
        val saved = savedStateHandle.get<Bundle>(KEY_TRIP_FORM)?.let(TripFormSnapshot::fromBundle) ?: return
        _origin.value = saved.origin
        _destination.value = saved.destination
        _originCoord.value = saved.originCoord
        _destinationCoord.value = saved.destinationCoord
        // Hasil hitungan tidak ikut disimpan, jadi layar mana pun kembali ke beranda dengan form terisi
        if (saved.passedSplash) navigator.restoreScreen(AppScreen.HOME)

        restoreJob = viewModelScope.launch {
            val vehicle = kendaraanKustomDao.getAllKendaraanList().find { it.id == saved.vehicleId }
            val fuel = bbmKustomDao.getAllBbmList().find { it.id == saved.fuelId }
            if (_selectedVehicle.value == null) _selectedVehicle.value = vehicle?.toVehicleModel()
            if (_selectedFuel.value == null) _selectedFuel.value = fuel?.toFuelModel()
        }
        checkAndCalculateOsrmRoute()
    }

    /** Mengisi seed lokal bila Room masih kosong, lalu menyinkronkan data bawaan dari Supabase. */
    fun loadDefaultDatasetsFromSupabase() = defaultDataLoader.load()

    fun navigateTo(screen: AppScreen) = navigator.navigateTo(screen)

    fun navigateBack() = navigator.navigateBack()

    /**
     * Mengosongkan seluruh form input kalkulasi perjalanan (Lokasi Awal, Lokasi Tujuan,
     * Kendaraan, Jenis BBM, koordinat rute, dan hasil kalkulasi) sehingga pengguna
     * memulai dari awal saat kembali ke beranda.
     */
    fun resetTripForm() {
        restoreJob?.cancel()
        cancelCalculation()
        spbuFetchJob?.cancel()
        originResolveJob?.cancel()
        destResolveJob?.cancel()
        _origin.value = ""
        _destination.value = ""
        _selectedVehicle.value = null
        _selectedFuel.value = null
        _originCoord.value = null
        _destinationCoord.value = null
        routePreview.clear()
        _calculationResult.value = null
        suggestionSearch.reset()
        cancelLocationDetection()
        cancelPickingLocation()
        _formResets.value++
        _resultMapCenter.value = null
        _resultMapZoom.value = null
    }

    fun setOrigin(value: String) {
        val trimmed = value.trim()
        val changed = _origin.value != value
        _origin.value = value
        originResolveJob?.cancel()
        if (trimmed.isBlank()) {
            _originCoord.value = null
            routePreview.clear()
            return
        }
        if (changed) {
            cancelLocationDetection()
            _originCoord.value = null
            routePreview.clear()
        }
        if (_originCoord.value != null) {
            updateRoutePreview()
            return
        }
        val cachedSnapshot = suggestionSearch.resultsFor(trimmed)
        originResolveJob = viewModelScope.launch {
            val resolved = resolveCoordinateSmart(
                query = trimmed,
                existingCoord = null,
                cachedResults = cachedSnapshot
            )
            if (_origin.value.trim() == trimmed) {
                _originCoord.value = resolved
                updateRoutePreview()
            }
        }
    }

    fun setOriginText(value: String) {
        val changed = _origin.value != value
        _origin.value = value
        if (value.isBlank() || changed) {
            cancelLocationDetection()
            originResolveJob?.cancel()
            _originCoord.value = null
            routePreview.clear()
        }
    }

    /**
     * Memilih lokasi asal langsung dari hasil pencarian Nominatim.
     * Mengambil lat & lon, menyimpannya ke state, dan jika kedua koordinat terisi
     * otomatis memanggil kalkulasi rute OSRM untuk mendapatkan jarak (km).
     */
    fun selectOriginResult(result: LocationSearchResult) {
        originResolveJob?.cancel()
        cancelLocationDetection()
        _origin.value = result.title
        _originCoord.value = LatLng(result.lat, result.lon)
        clearSearchResults()
        checkAndCalculateOsrmRoute()
    }

    /**
     * Memilih lokasi asal secara eksplisit dengan nama dan koordinat.
     */
    fun selectOrigin(name: String, coord: LatLng) {
        originResolveJob?.cancel()
        cancelLocationDetection()
        _origin.value = name
        _originCoord.value = coord
        clearSearchResults()
        checkAndCalculateOsrmRoute()
    }

    fun setDestination(value: String) {
        val trimmed = value.trim()
        val changed = _destination.value != value
        _destination.value = value
        destResolveJob?.cancel()
        if (trimmed.isBlank()) {
            _destinationCoord.value = null
            routePreview.clear()
            return
        }
        if (changed) {
            _destinationCoord.value = null
            routePreview.clear()
        }
        if (_destinationCoord.value != null) {
            updateRoutePreview()
            return
        }
        val cachedSnapshot = suggestionSearch.resultsFor(trimmed)
        destResolveJob = viewModelScope.launch {
            val resolved = resolveCoordinateSmart(
                query = trimmed,
                existingCoord = null,
                cachedResults = cachedSnapshot
            )
            if (_destination.value.trim() == trimmed) {
                _destinationCoord.value = resolved
                updateRoutePreview()
            }
        }
    }

    fun setDestinationText(value: String) {
        val changed = _destination.value != value
        _destination.value = value
        if (value.isBlank() || changed) {
            destResolveJob?.cancel()
            _destinationCoord.value = null
            routePreview.clear()
        }
    }

    /**
     * Memilih lokasi tujuan langsung dari hasil pencarian Nominatim.
     * Mengambil lat & lon, menyimpannya ke state, dan jika kedua koordinat terisi
     * otomatis memanggil kalkulasi rute OSRM untuk mendapatkan jarak (km).
     */
    fun selectDestinationResult(result: LocationSearchResult) {
        destResolveJob?.cancel()
        _destination.value = result.title
        _destinationCoord.value = LatLng(result.lat, result.lon)
        clearSearchResults()
        checkAndCalculateOsrmRoute()
    }

    /**
     * Memilih lokasi tujuan secara eksplisit dengan nama dan koordinat.
     */
    fun selectDestination(name: String, coord: LatLng) {
        destResolveJob?.cancel()
        _destination.value = name
        _destinationCoord.value = coord
        clearSearchResults()
        checkAndCalculateOsrmRoute()
    }

    fun showToast(message: String) {
        _toastMessage.value = message
    }

    /**
     * Mengambil koordinat GPS fisik pengguna saat ini dan melakukan
     * reverse geocoding via OpenStreetMap Nominatim untuk mendapatkan nama jalan/wilayah riil.
     */
    fun useCurrentLocation(
        context: Context,
        onLocationResolved: (String, LatLng) -> Unit = { _, _ -> },
        onLocationFailed: (String) -> Unit = {}
    ) {
        if (_isDetectingLocation.value) return
        _isDetectingLocation.value = true
        detectLocationJob = viewModelScope.launch {
            try {
                val latLng = DeviceLocationHelper.getCurrentLocation(context)
                if (latLng != null) {
                    val roadAddress = locationRepository.reverseGeocode(latLng.lat, latLng.lng)
                    val locationTitle = roadAddress ?: "Lokasi Saat Ini"

                    _origin.value = locationTitle
                    _originCoord.value = latLng
                    clearSearchResults()
                    checkAndCalculateOsrmRoute()
                    onLocationResolved(locationTitle, latLng)
                } else {
                    val msg = "Tidak dapat mendeteksi lokasi GPS. Pastikan GPS aktif dan sinyal tersedia."
                    showToast(msg)
                    onLocationFailed(msg)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = "Gagal mendeteksi lokasi saat ini."
                showToast(msg)
                onLocationFailed(msg)
            }
            _isDetectingLocation.value = false
        }
    }

    /** Dipanggil saat lokasi awal diisi dengan cara lain, agar hasil GPS yang terlambat tidak menimpanya. */
    private fun cancelLocationDetection() {
        detectLocationJob?.cancel()
        _isDetectingLocation.value = false
    }

    /**
     * Memanggil pencarian lokasi ke OpenStreetMap Nominatim API menggunakan Flow debounce 500ms.
     */
    fun searchLocation(query: String) = suggestionSearch.searchLocation(query)

    /**
     * Memfilter daftar kendaraan lokal dan mengisi state tunggal `activeSearchList`.
     */
    fun filterVehicles(query: String) = suggestionSearch.filterVehicles(query)

    /**
     * Memfilter daftar jenis BBM lokal dan mengisi state tunggal `activeSearchList`.
     */
    fun filterFuels(query: String) = suggestionSearch.filterFuels(query)

    fun clearSearchResults() = suggestionSearch.clearSearchResults()

    /**
     * Menghitung rute & jarak OSRM secara otomatis jika koordinat asal & tujuan telah lengkap.
     */
    fun checkAndCalculateOsrmRoute() {
        val o = _originCoord.value ?: return
        val d = _destinationCoord.value ?: return
        routePreview.load(o, d)
    }

    fun updateRoutePreview() {
        checkAndCalculateOsrmRoute()
    }

    fun selectVehicle(vehicle: VehicleModel?) {
        _selectedVehicle.value = vehicle
    }

    fun selectFuel(fuel: FuelModel?) {
        _selectedFuel.value = fuel
    }

    fun setVehicleQuery(name: String) {
        val trimmed = name.trim()
        val match = vehicles.value.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }
        _selectedVehicle.value = match
    }

    fun setFuelQuery(name: String) {
        val trimmed = name.trim()
        val match = fuels.value.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }
        _selectedFuel.value = match
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    private suspend fun resolveCoordinateSmart(
        query: String,
        existingCoord: LatLng?,
        cachedResults: List<LocationSearchResult>
    ): LatLng? = TripInputResolver.resolveCoordinateSmart(
        query = query,
        existingCoord = existingCoord,
        cachedResults = cachedResults,
        searchLocations = { locationRepository.searchLocation(it) }
    )

    /**
     * Menjalankan kalkulasi rute via OSRM API dan menghitung estimasi biaya BBM.
     * Hasil kalkulasi disimpan ke Room Database (Offline RiwayatEntity).
     *
     * Jika input belum lengkap atau lokasi tidak ditemukan, pengguna tetap di beranda
     * dan mendapat pesan; tidak ada nilai pengganti yang dipakai diam-diam.
     */
    fun calculateTripCost() {
        if (_isCalculating.value) return

        val vehicle = _selectedVehicle.value
        val fuel = _selectedFuel.value
        val inputError = TripInputResolver.tripInputError(_origin.value, _destination.value, vehicle, fuel)
        if (inputError != null || vehicle == null || fuel == null) {
            inputError?.let { showToast(it) }
            return
        }

        val originQuery = _origin.value
        val destQuery = _destination.value
        val existingOriginCoord = _originCoord.value
        val existingDestCoord = _destinationCoord.value
        val cachedOrigin = suggestionSearch.resultsFor(originQuery)
        val cachedDest = suggestionSearch.resultsFor(destQuery)

        originResolveJob?.cancel()
        destResolveJob?.cancel()
        spbuFetchJob?.cancel()
        cancelCalculation()
        cancelLocationDetection()
        _calculationResult.value = null
        _isCalculating.value = true

        calculationJob = viewModelScope.launch {
            val originCoord = resolveCoordinateSmart(originQuery, existingOriginCoord, cachedOrigin)
            val destCoord = if (originCoord == null) null
                else resolveCoordinateSmart(destQuery, existingDestCoord, cachedDest)
            _isCalculating.value = false

            // Abaikan jika pengguna sudah pindah layar atau mengubah form selama pencarian
            // (harga atau konsumsi yang baru disinkronkan bukan perubahan form; nilai terbarunya dipakai)
            val latestVehicle = _selectedVehicle.value
            val latestFuel = _selectedFuel.value
            if (currentScreen.value != AppScreen.HOME ||
                _origin.value != originQuery || _destination.value != destQuery ||
                latestVehicle == null || latestVehicle.name != vehicle.name ||
                latestFuel == null || latestFuel.name != fuel.name
            ) return@launch

            if (originCoord == null) {
                showToast(TripInputResolver.locationNotFoundMessage("awal"))
                return@launch
            }
            if (destCoord == null) {
                showToast(TripInputResolver.locationNotFoundMessage("tujuan"))
                return@launch
            }
            _originCoord.value = originCoord
            _destinationCoord.value = destCoord

            routePreview.cancel()

            // Buka layar hasil lebih dulu; menekan kembali akan membatalkan proses ini
            navigateTo(AppScreen.RESULT)

            val output = hitungBiayaUseCase.execute(
                origin = originCoord,
                destination = destCoord,
                fuelEfficiencyKmPerL = latestVehicle.fuelEfficiency,
                pricePerLiter = latestFuel.pricePerLiter
            )

            _routePoints.value = output.polylinePoints

            val result = output.toCalculationResult(originQuery, destQuery, latestVehicle, latestFuel)
            _calculationResult.value = result
            TripCalculatorWidgetProvider.updateLatestTrip(getApplication(), result)

            // Simpan otomatis ke Room Riwayat (100% Offline) dengan koordinat presisi asli
            riwayatDao.insertRiwayat(result.toRiwayatEntity(originCoord, destCoord))

            loadNearbySpbu(result)
        }
    }

    /**
     * Memilih item riwayat dari layar Histori dan menampilkan hasilnya
     * secara langsung di Result Screen.
     */
    fun selectHistoryItem(item: HistoryModel) {
        restoreJob?.cancel()
        cancelCalculation()
        originResolveJob?.cancel()
        destResolveJob?.cancel()
        spbuFetchJob?.cancel()
        cancelLocationDetection()

        _origin.value = item.origin
        _destination.value = item.destination

        // Reset saved map camera agar ResultScreen melakukan animasi zoom-out/zoom-in auto-fit mencakup kedua pin
        _resultMapCenter.value = null
        _resultMapZoom.value = null

        // Gunakan koordinat asli yang tersimpan presisi di riwayat (tanpa tebak-tebakan)
        val originCoord = LatLng(item.originLat, item.originLng)
        val destCoord = LatLng(item.destLat, item.destLng)
        _originCoord.value = originCoord
        _destinationCoord.value = destCoord

        // Cari kendaraan dan jenis BBM yang sesuai dengan riwayat
        val matchingVehicle = vehicles.value.find { it.name.equals(item.vehicleName, true) }
            ?: VehicleModel("hist", item.vehicleName, "Mobil", BigDecimal("15.0"))

        val matchingFuel = fuels.value.find { it.name.equals(item.fuelName, true) }
            ?: FuelModel("hist", item.fuelName, if (item.totalLiters > BigDecimal.ZERO) item.totalCost.divide(item.totalLiters, 0, RoundingMode.HALF_UP) else BigDecimal("10000"))

        _selectedVehicle.value = matchingVehicle
        _selectedFuel.value = matchingFuel

        // Buka layar hasil lebih dulu; menekan kembali akan membatalkan pemuatan rute
        routePreview.clear()
        _calculationResult.value = null
        navigateTo(AppScreen.RESULT)

        calculationJob = viewModelScope.launch {
            // Ambil rute OSRM riil agar kedua pin (asal & tujuan) serta garis rute muncul sempurna di peta
            val route = try {
                osrmRouteRepository.getDrivingRoute(originCoord, destCoord)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }

            val routePts = route?.polylinePoints?.ifEmpty { listOf(originCoord, destCoord) } ?: listOf(originCoord, destCoord)
            _routePoints.value = routePts

            // Gunakan 100% data historis asli untuk biaya dan jarak, dengan routePoints yang lengkap
            val result = item.toCalculationResult(
                vehicle = matchingVehicle,
                fuel = matchingFuel,
                routePoints = routePts,
                isFallback = route?.isFallback ?: true
            )
            _calculationResult.value = result

            loadNearbySpbu(result)
        }
    }

    /** Mengambil daftar SPBU terdekat di sepanjang rute; diabaikan jika hasil di layar sudah berganti. */
    private fun loadNearbySpbu(result: CalculationResult) {
        spbuFetchJob = viewModelScope.launch(Dispatchers.IO) {
            val realSpbuList = try {
                spbuRepository.getSpbuAlongRoute(result.routePoints)
            } catch (_: Exception) {
                emptyList()
            }
            if (_calculationResult.value === result) {
                _calculationResult.value = result.copy(
                    nearbySpbu = realSpbuList,
                    isLoadingSpbu = false
                )
            }
        }
    }

    // CRUD Vehicle (Room Database)
    fun addVehicle(name: String, type: String, efficiency: BigDecimal) =
        userDataEditor.addVehicle(name, type, efficiency)

    fun updateVehicle(id: String, name: String, type: String, efficiency: BigDecimal) =
        userDataEditor.updateVehicle(id, name, type, efficiency)

    fun deleteVehicle(id: String) = userDataEditor.deleteVehicle(id)

    // CRUD Fuel (Room Database)
    fun addFuel(name: String, price: BigDecimal) = userDataEditor.addFuel(name, price)

    fun updateFuel(id: String, name: String, price: BigDecimal) = userDataEditor.updateFuel(id, name, price)

    fun deleteFuel(id: String) = userDataEditor.deleteFuel(id)

    // CRUD History (100% Offline via Room)
    fun deleteHistory(id: String) = userDataEditor.deleteHistory(id)

    fun confirmDeleteAllHistory() = userDataEditor.confirmDeleteAllHistory()

    private companion object {
        const val KEY_TRIP_FORM = "trip_form"
    }
}
