package com.mybbm.app.viewmodel

import android.app.Application
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.mybbm.app.data.local.database.AppDatabase
import com.mybbm.app.data.local.entity.BbmKustomEntity
import com.mybbm.app.data.local.entity.toFuelModel
import com.mybbm.app.domain.model.LatLng
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TripFormStateTest {

    @get:Rule
    val database = AppDatabaseRule()

    private val app: Application = ApplicationProvider.getApplicationContext()

    /** Harga baru dari Supabase harus dipakai walau BBM sudah telanjur dipilih. */
    @Test
    fun selectedFuel_followsPriceUpdate() {
        val dao = AppDatabase.getInstance(app).bbmKustomDao()
        val old = BbmKustomEntity(id = "bbm-uji", nama = "BBM UJI", harga = 10000.0)
        runBlocking { dao.insertBbm(old) }
        val viewModel = BbmViewModel(app, SavedStateHandle())
        waitUntil { viewModel.fuels.value.any { it.id == "bbm-uji" } }
        viewModel.selectFuel(old.toFuelModel())

        runBlocking { dao.insertBbm(old.copy(harga = 12000.0)) }
        waitUntil { viewModel.fuels.value.any { it.id == "bbm-uji" && it.pricePerLiter.toInt() == 12000 } }
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(12000, viewModel.selectedFuel.value?.pricePerLiter?.toInt())
    }

    /** Pengguna membatalkan pilih lokasi saat nama jalannya masih dicari. */
    @Test
    fun cancelledMapPick_changesNothing() {
        val viewModel = BbmViewModel(app, SavedStateHandle())
        viewModel.startPickingLocation(MapPickMode.ORIGIN)
        viewModel.confirmPickedLocationWithReverseGeocode(LatLng(-0.5, 117.1), app)
        viewModel.cancelPickingLocation()
        viewModel.startPickingLocation(MapPickMode.DESTINATION)

        pump(5_000) { viewModel.toastMessage.value != null || viewModel.destination.value.isNotEmpty() }

        assertEquals("Titik asal tidak boleh masuk ke tujuan", "", viewModel.destination.value)
        assertNull(viewModel.destinationCoord.value)
        assertNull(viewModel.toastMessage.value)
    }

    private fun waitUntil(condition: () -> Boolean) {
        pump(10_000, condition)
        assertTrue("Batas waktu terlampaui", condition())
    }

    private fun pump(maxMillis: Long, stop: () -> Boolean) {
        val deadline = System.currentTimeMillis() + maxMillis
        while (!stop() && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
    }
}
