package com.mybbm.app.data.remote.location

import android.app.Application
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ReverseGeocodeTest {

    @Test
    fun usesTownWhenAddressHasNoCity() = runBlocking {
        val name = repositoryReturning(
            """{"display_name":"12, Jalan Danau Aji, Melayu, Tenggarong","name":"","address":{"road":"Jalan Danau Aji","town":"Tenggarong"}}"""
        ).reverseGeocode(-0.41, 116.98)

        assertEquals("Jalan Danau Aji, Tenggarong", name)
    }

    @Test
    fun prefersCityWhenAvailable() = runBlocking {
        val name = repositoryReturning(
            """{"display_name":"Jalan Juanda, Samarinda","name":"Jalan Juanda","address":{"road":"Jalan Juanda","city":"Samarinda","town":"Lain"}}"""
        ).reverseGeocode(-0.48, 117.13)

        assertEquals("Jalan Juanda, Samarinda", name)
    }

    private fun repositoryReturning(json: String) = LocationRepository(
        OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(json.toResponseBody("application/json".toMediaType())).build()
        }.build()
    )
}
