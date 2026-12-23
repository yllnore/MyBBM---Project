package com.mybbm.app.viewmodel

import android.app.Application
import android.os.Looper
import com.mybbm.app.data.remote.location.LocationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Jaringan ditiru: setiap pencarian mengembalikan satu lokasi bernama sama dengan kata kuncinya. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SuggestionSearchTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val requestStarted = CountDownLatch(1)
    private val networkGate = CountDownLatch(1)

    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        requestStarted.countDown()
        networkGate.await(10, TimeUnit.SECONDS)
        val query = chain.request().url.queryParameter("q")
        val body = """[{"display_name":"$query, Samarinda, Indonesia","name":"$query","lat":"-0.5","lon":"117.1"}]"""
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body(body.toResponseBody("application/json".toMediaType())).build()
    }.build()

    private val search = SuggestionSearch(
        scope = scope,
        locationRepository = LocationRepository(client),
        vehicles = MutableStateFlow(emptyList()),
        fuels = MutableStateFlow(emptyList()),
        selectedVehicle = MutableStateFlow(null),
        selectedFuel = MutableStateFlow(null)
    ).apply { start() }

    @After
    fun tearDown() {
        networkGate.countDown()
        scope.cancel()
    }

    @Test
    fun resetWhileSearching_doesNotBringSuggestionsBack() {
        search.searchLocation("Bukuan")
        waitForRequest()

        search.reset()
        networkGate.countDown()
        idleFor(800)

        assertTrue(search.activeSearchList.value.isEmpty())
        assertFalse(search.isSearchingLocation.value)
    }

    @Test
    fun typing_isShownAsSearchingBeforeTheRequestStarts() {
        search.searchLocation("Bukuan")
        assertTrue("Jeda sebelum pencarian tidak boleh terlihat sebagai \"tidak ditemukan\"", search.isSearchingLocation.value)

        networkGate.countDown()
        waitUntil { search.searchResults.value.isNotEmpty() }
        assertFalse(search.isSearchingLocation.value)
        assertEquals("Bukuan", search.searchResults.value.single().name)
    }

    @Test
    fun resultsOfOlderQuery_areNotShownForNewerQuery() {
        search.searchLocation("Bukuan")
        waitForRequest()
        search.searchLocation("Palaran")
        networkGate.countDown()

        waitUntil { search.searchResults.value.isNotEmpty() }
        assertEquals("Palaran", search.searchResults.value.single().name)
    }

    @Test
    fun sameQueryAfterClearing_isSearchedAgain() {
        networkGate.countDown()
        search.searchLocation("Bukuan")
        waitUntil { search.searchResults.value.isNotEmpty() }

        search.clearSearchResults()
        search.searchLocation("Bukuan")
        waitUntil { search.searchResults.value.isNotEmpty() }

        assertEquals("Bukuan", search.searchResults.value.single().name)
    }

    private fun waitForRequest() = waitUntil { requestStarted.count == 0L }

    private fun idleFor(millis: Long) {
        val end = System.currentTimeMillis() + millis
        while (System.currentTimeMillis() < end) step()
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (!condition() && System.currentTimeMillis() < deadline) step()
        assertTrue("Batas waktu terlampaui", condition())
    }

    private fun step() {
        shadowOf(Looper.getMainLooper()).idleFor(20, TimeUnit.MILLISECONDS)
        Thread.sleep(20)
    }
}
