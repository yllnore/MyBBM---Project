package com.mybbm.app.viewmodel

import com.mybbm.app.data.remote.routing.OsrmRouteRepository
import com.mybbm.app.domain.model.LatLng
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.math.BigDecimal

/** Rute dan perkiraan jarak di beranda. Hanya permintaan terakhir yang boleh mengisi hasilnya. */
internal class RoutePreview(
    private val scope: CoroutineScope,
    private val routeRepository: OsrmRouteRepository,
    private val routePoints: MutableStateFlow<List<LatLng>>,
    private val estimatedDistanceKm: MutableStateFlow<BigDecimal?>
) {
    private var job: Job? = null

    fun load(origin: LatLng, destination: LatLng) {
        clear()
        job = scope.launch {
            val route = routeRepository.getDrivingRoute(origin, destination)
            routePoints.value = route.polylinePoints
            estimatedDistanceKm.value = route.distanceKm
        }
    }

    /** Menghentikan permintaan yang berjalan tanpa menghapus rute yang sudah tampil. */
    fun cancel() {
        job?.cancel()
    }

    fun clear() {
        cancel()
        routePoints.value = emptyList()
        estimatedDistanceKm.value = null
    }
}
