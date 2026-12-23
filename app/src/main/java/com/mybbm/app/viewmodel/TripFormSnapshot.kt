package com.mybbm.app.viewmodel

import android.os.Bundle
import androidx.core.os.bundleOf
import com.mybbm.app.domain.model.LatLng

/**
 * Isian form perjalanan yang disimpan saat Android menutup aplikasi di latar belakang.
 * Kendaraan dan BBM hanya disimpan id-nya agar harga dan konsumsi tetap dibaca dari database.
 */
internal data class TripFormSnapshot(
    val origin: String,
    val destination: String,
    val originCoord: LatLng?,
    val destinationCoord: LatLng?,
    val vehicleId: String?,
    val fuelId: String?,
    val passedSplash: Boolean
) {
    fun toBundle(): Bundle = bundleOf(
        "origin" to origin,
        "destination" to destination,
        "originCoord" to originCoord?.toArray(),
        "destinationCoord" to destinationCoord?.toArray(),
        "vehicleId" to vehicleId,
        "fuelId" to fuelId,
        "passedSplash" to passedSplash
    )

    companion object {
        fun fromBundle(bundle: Bundle) = TripFormSnapshot(
            origin = bundle.getString("origin").orEmpty(),
            destination = bundle.getString("destination").orEmpty(),
            originCoord = bundle.getDoubleArray("originCoord")?.toLatLng(),
            destinationCoord = bundle.getDoubleArray("destinationCoord")?.toLatLng(),
            vehicleId = bundle.getString("vehicleId"),
            fuelId = bundle.getString("fuelId"),
            passedSplash = bundle.getBoolean("passedSplash")
        )

        private fun LatLng.toArray() = doubleArrayOf(lat, lng)
        private fun DoubleArray.toLatLng() = LatLng(this[0], this[1])
    }
}
