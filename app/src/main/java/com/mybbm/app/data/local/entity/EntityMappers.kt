package com.mybbm.app.data.local.entity

import com.mybbm.app.domain.model.FuelModel
import com.mybbm.app.domain.model.HistoryModel
import com.mybbm.app.domain.model.VehicleModel
import com.mybbm.app.util.FuelIconResolver
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date

fun KendaraanKustomEntity.toVehicleModel(): VehicleModel {
    return VehicleModel(
        id = id,
        name = nama,
        type = tipe,
        fuelEfficiency = BigDecimal.valueOf(rasioKonsumsi),
        isDefault = isDefault
    )
}

fun BbmKustomEntity.toFuelModel(): FuelModel {
    val iconRes = FuelIconResolver.resolveIcon(nama)
    val colorHex = warnaHex ?: when {
        nama.contains("PERTALITE", ignoreCase = true) -> "#10B981"
        nama.contains("TURBO", ignoreCase = true) -> "#EF4444"
        nama.contains("PERTAMAX", ignoreCase = true) -> "#7542EF"
        nama.contains("BIOSOLAR", ignoreCase = true) || nama.contains("SOLAR", ignoreCase = true) -> "#4B5563"
        nama.contains("DEXLITE", ignoreCase = true) -> "#059669"
        nama.contains("PERTAMINA DEX", ignoreCase = true) -> "#2563EB"
        else -> "#7542EF"
    }
    return FuelModel(
        id = id,
        name = nama,
        pricePerLiter = BigDecimal.valueOf(harga),
        iconResId = iconRes,
        colorHex = colorHex,
        isDefault = isDefault
    )
}

fun RiwayatEntity.toHistoryModel(dateFormat: SimpleDateFormat): HistoryModel {
    return HistoryModel(
        id = id,
        origin = lokasiAsal,
        destination = lokasiTujuan,
        distanceKm = BigDecimal.valueOf(jarakKm),
        totalCost = BigDecimal.valueOf(totalBiaya),
        totalLiters = BigDecimal.valueOf(totalLiter),
        fuelName = namaBbm,
        vehicleName = namaKendaraan,
        formattedDate = dateFormat.format(Date(timestamp)),
        originLat = originLat,
        originLng = originLng,
        destLat = destLat,
        destLng = destLng
    )
}
