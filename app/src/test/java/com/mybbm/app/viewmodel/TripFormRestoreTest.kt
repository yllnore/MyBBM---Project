package com.mybbm.app.viewmodel

import android.app.Application
import android.os.Bundle
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.mybbm.app.data.local.database.AppDatabase
import com.mybbm.app.data.local.entity.BbmKustomEntity
import com.mybbm.app.data.local.entity.KendaraanKustomEntity
import com.mybbm.app.data.local.entity.toFuelModel
import com.mybbm.app.data.local.entity.toVehicleModel
import com.mybbm.app.domain.model.LatLng
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Meniru Android yang menutup aplikasi di latar belakang lalu membuat ViewModel baru. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TripFormRestoreTest {

    @get:Rule
    val database = AppDatabaseRule()

    private val app: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun snapshot_survivesBundleRoundTrip() {
        val full = TripFormSnapshot("Polnes", "Bontang", LatLng(-0.53, 117.12), LatLng(0.13, 117.5), "v", "f", true)
        val empty = TripFormSnapshot("", "", null, null, null, null, false)

        assertEquals(full, TripFormSnapshot.fromBundle(full.toBundle()))
        assertEquals(empty, TripFormSnapshot.fromBundle(empty.toBundle()))
    }

    @Test
    fun formIsRestoredAfterProcessDeath() {
        val vehicle = KendaraanKustomEntity(id = "user-v", nama = "HONDA JAZZ", tipe = "Mobil", rasioKonsumsi = 15.5)
        val fuel = BbmKustomEntity(id = "user-f", nama = "BBM ECERAN", harga = 12000.0)
        runBlocking {
            val db = AppDatabase.getInstance(app)
            db.kendaraanKustomDao().insertKendaraan(vehicle)
            db.bbmKustomDao().insertBbm(fuel)
        }

        val handle = SavedStateHandle()
        BbmViewModel(app, handle).apply {
            navigateTo(AppScreen.HOME)
            selectOrigin("Polnes", LatLng(-0.5365, 117.1285))
            setDestinationText("Bontang")
            selectVehicle(vehicle.toVehicleModel())
            selectFuel(fuel.toFuelModel())
        }
        handle.savedStateProvider().saveState()
        val saved = checkNotNull(handle.get<Bundle>("trip_form"))

        val restored = BbmViewModel(app, SavedStateHandle(mapOf("trip_form" to saved)))
        waitUntil { restored.selectedVehicle.value != null && restored.selectedFuel.value != null }

        assertEquals(AppScreen.HOME, restored.currentScreen.value)
        assertEquals("Polnes", restored.origin.value)
        assertEquals(LatLng(-0.5365, 117.1285), restored.originCoord.value)
        assertEquals("Bontang", restored.destination.value)
        assertNull(restored.destinationCoord.value)
        assertEquals("HONDA JAZZ", restored.selectedVehicle.value?.name)
        assertEquals("BBM ECERAN", restored.selectedFuel.value?.name)
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!condition() && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
    }
}
