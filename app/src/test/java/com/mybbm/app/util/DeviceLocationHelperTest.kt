package com.mybbm.app.util

import android.Manifest
import android.app.Application
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.mybbm.app.domain.model.LatLng
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DeviceLocationHelperTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val manager = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shadowOf(manager).setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
    }

    /** Di dalam gedung GPS sering tidak mendapat sinyal, padahal jaringan sudah tahu posisinya. */
    @Test
    fun usesNetworkLocationWhenGpsHasNoSignal() {
        assertEquals(LatLng(-0.5, 117.1), locate { simulate(LocationManager.NETWORK_PROVIDER, -0.5, 117.1) })
    }

    @Test
    fun prefersGpsWhenBothAnswer() {
        val result = locate {
            simulate(LocationManager.NETWORK_PROVIDER, -0.5, 117.1)
            simulate(LocationManager.GPS_PROVIDER, -0.6, 117.2)
        }
        assertEquals(LatLng(-0.6, 117.2), result)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun locate(simulateProviders: () -> Unit): LatLng? {
        val result = CoroutineScope(Dispatchers.Main.immediate).async { DeviceLocationHelper.getCurrentLocation(app) }
        simulateProviders()
        shadowOf(Looper.getMainLooper()).idleFor(5, TimeUnit.SECONDS)
        assertTrue("Pencarian lokasi harus selesai", result.isCompleted)
        return result.getCompleted()
    }

    private fun simulate(provider: String, lat: Double, lng: Double) {
        shadowOf(manager).simulateLocation(Location(provider).apply {
            latitude = lat
            longitude = lng
            time = System.currentTimeMillis()
            elapsedRealtimeNanos = 1L
            accuracy = 10f
        })
    }
}
