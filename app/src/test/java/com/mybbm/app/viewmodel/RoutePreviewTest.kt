package com.mybbm.app.viewmodel

import com.mybbm.app.data.remote.routing.OsrmRouteRepository
import com.mybbm.app.domain.model.LatLng
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.math.BigDecimal
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Tanpa jaringan, repositori memakai garis lurus sehingga ujung rutenya sama dengan titik yang diminta. */
class RoutePreviewTest {

    private val samarinda = LatLng(-0.50, 117.15)
    private val bontang = LatLng(0.13, 117.50)
    private val balikpapan = LatLng(-1.26, 116.83)

    private val points = MutableStateFlow<List<LatLng>>(emptyList())
    private val distance = MutableStateFlow<BigDecimal?>(null)
    private val firstRequest = CompletableDeferred<Unit>()
    private val slowServer = CountDownLatch(1)

    private val repository = OsrmRouteRepository(
        OkHttpClient.Builder().addInterceptor { chain ->
            if (chain.request().url.toString().contains("117.5,0.13")) {
                firstRequest.complete(Unit)
                slowServer.await(5, TimeUnit.SECONDS)
            }
            throw IOException("offline")
        }.build()
    )

    @Test
    fun lateRouteForOldDestination_doesNotReplaceNewRoute() = runBlocking {
        val preview = RoutePreview(this, repository, points, distance)
        preview.load(samarinda, bontang)
        firstRequest.await()

        preview.load(samarinda, balikpapan)
        withTimeout(5_000) { points.first { it.isNotEmpty() } }
        finishSlowRequest()

        assertEquals(balikpapan, points.value.last())
    }

    @Test
    fun clearedForm_staysEmptyWhenOldRouteArrives() = runBlocking {
        val preview = RoutePreview(this, repository, points, distance)
        preview.load(samarinda, bontang)
        firstRequest.await()

        preview.clear()
        finishSlowRequest()

        assertTrue(points.value.isEmpty())
        assertNull(distance.value)
    }

    private suspend fun CoroutineScope.finishSlowRequest() {
        slowServer.countDown()
        coroutineContext.job.children.forEach { it.join() }
    }
}
