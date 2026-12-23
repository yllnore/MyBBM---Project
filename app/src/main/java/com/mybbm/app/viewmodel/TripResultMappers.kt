package com.mybbm.app.viewmodel

import com.mybbm.app.data.local.entity.RiwayatEntity
import com.mybbm.app.domain.model.CalculationResult
import com.mybbm.app.domain.model.FuelModel
import com.mybbm.app.domain.model.HistoryModel
import com.mybbm.app.domain.model.LatLng
import com.mybbm.app.domain.model.VehicleModel
import com.mybbm.app.domain.usecase.HitungBiayaUseCase
import java.util.UUID

/** Hasil hitungan baru; daftar SPBU menyusul setelah layar hasil terbuka. */
internal fun HitungBiayaUseCase.Output.toCalculationResult(
    originName: String,
    destinationName: String,
    vehicle: VehicleModel,
    fuel: FuelModel
) = CalculationResult(
    originName = originName,
    destinationName = destinationName,
    vehicleName = vehicle.name,
    fuelType = fuel.name,
    fuelEfficiency = vehicle.fuelEfficiency,
    pricePerLiter = fuel.pricePerLiter,
    distanceKm = distanceKm,
    totalLiters = totalLiters,
    totalCost = totalCost,
    routePoints = polylinePoints,
    nearbySpbu = emptyList(),
    isFallback = isFallback,
    isLoadingSpbu = true
)

/** Biaya dan jarak tetap 100% dari data historis asli; hanya garis rutenya yang baru. */
internal fun HistoryModel.toCalculationResult(
    vehicle: VehicleModel,
    fuel: FuelModel,
    routePoints: List<LatLng>,
    isFallback: Boolean
) = CalculationResult(
    originName = origin.ifBlank { "Lokasi Asal" },
    destinationName = destination.ifBlank { "Lokasi Tujuan" },
    vehicleName = vehicleName,
    fuelType = fuelName,
    fuelEfficiency = vehicle.fuelEfficiency,
    pricePerLiter = fuel.pricePerLiter,
    distanceKm = distanceKm,
    totalLiters = totalLiters,
    totalCost = totalCost,
    routePoints = routePoints,
    nearbySpbu = emptyList(),
    isFallback = isFallback,
    isLoadingSpbu = true
)

internal fun CalculationResult.toRiwayatEntity(originCoord: LatLng, destCoord: LatLng) = RiwayatEntity(
    id = UUID.randomUUID().toString(),
    lokasiAsal = originName,
    lokasiTujuan = destinationName,
    jarakKm = distanceKm.toDouble(),
    totalBiaya = totalCost.toDouble(),
    timestamp = System.currentTimeMillis(),
    totalLiter = totalLiters.toDouble(),
    namaKendaraan = vehicleName,
    namaBbm = fuelType,
    originLat = originCoord.lat,
    originLng = originCoord.lng,
    destLat = destCoord.lat,
    destLng = destCoord.lng
)
