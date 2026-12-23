package com.mybbm.app.ui.screens

import com.mybbm.app.domain.model.FuelModel
import com.mybbm.app.domain.model.VehicleModel
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class HomeSuggestionsTest {

    private val beat = VehicleModel("1", "HONDA BEAT", "Motor", BigDecimal("60"))
    private val avanza = VehicleModel("2", "TOYOTA AVANZA", "Mobil", BigDecimal("14"))
    private val pertalite = FuelModel("1", "PERTALITE", BigDecimal("10000"))
    private val solar = FuelModel("2", "BIOSOLAR", BigDecimal("6800"))

    private fun titles(mode: ActiveInputMode, query: String, selected: VehicleModel? = null) = filterSuggestions(
        activeMode = mode,
        activeSearchList = emptyList(),
        vehicles = listOf(beat, avanza),
        fuels = listOf(pertalite, solar),
        vehicleQuery = query,
        fuelQuery = query,
        selectedVehicle = selected,
        selectedFuel = null
    ).map { it.title }

    @Test
    fun vehicles_matchNameOrType() {
        assertEquals(listOf(beat.name), titles(ActiveInputMode.VEHICLE, "beat"))
        assertEquals(listOf(avanza.name), titles(ActiveInputMode.VEHICLE, "mobil"))
    }

    @Test
    fun selectedVehicle_showsWholeList() {
        assertEquals(listOf(beat.name, avanza.name), titles(ActiveInputMode.VEHICLE, "honda beat", selected = beat))
    }

    @Test
    fun fuels_matchName_andInactiveFieldShowsNothing() {
        assertEquals(listOf(solar.name), titles(ActiveInputMode.FUEL, "solar"))
        assertEquals(emptyList<String>(), titles(ActiveInputMode.NONE, ""))
    }
}
