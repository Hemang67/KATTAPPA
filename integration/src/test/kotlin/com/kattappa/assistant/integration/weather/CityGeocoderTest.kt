package com.kattappa.assistant.integration.weather

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.WeatherPlace
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Test

class CityGeocoderTest {
    private val server = MockWebServer()
    private lateinit var geocoder: CityGeocoder

    @Before fun setUp() {
        server.start()
        geocoder = CityGeocoder(OkHttpClient(), server.url("/").toString().trimEnd('/'))
    }

    @After fun tearDown() = server.close()

    @Test fun search_returnsNamedPlaces_withRegionForClarity() = runTest {
        server.enqueue(
            MockResponse.Builder().body(
                """{"results":[{"name":"Ahmedabad","latitude":23.03,"longitude":72.58,"admin1":"Gujarat","country":"India"},
                    {"name":"Ahmedabad","latitude":22.0,"longitude":73.0,"country":"India"}]}""",
            ).build(),
        )
        assertThat(geocoder.search("Ahmedabad")).containsExactly(
            WeatherPlace("Ahmedabad, Gujarat", 23.03, 72.58),
            WeatherPlace("Ahmedabad, India", 22.0, 73.0),
        ).inOrder()
        val url = server.takeRequest().url
        assertThat(url.encodedPath).isEqualTo("/v1/search")
        assertThat(url.queryParameter("name")).isEqualTo("Ahmedabad")
        assertThat(url.queryParameter("count")).isEqualTo("5")
    }

    @Test fun search_withNoResultsKey_isEmpty() = runTest {
        server.enqueue(MockResponse.Builder().body("{}").build())
        assertThat(geocoder.search("zzzz")).isEmpty()
    }

    @Test fun search_blankInput_isEmpty_andMakesNoRequest() = runTest {
        assertThat(geocoder.search("   ")).isEmpty()
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test fun search_onFailure_isEmpty() = runTest {
        server.enqueue(MockResponse.Builder().code(503).build())
        assertThat(geocoder.search("Pune")).isEmpty()
        server.enqueue(MockResponse.Builder().body("<html>").build())
        assertThat(geocoder.search("Pune")).isEmpty()
    }

    @Test fun search_isCappedAtFive() = runTest {
        val many = (1..9).joinToString(",") { """{"name":"C$it","latitude":$it.0,"longitude":$it.0}""" }
        server.enqueue(MockResponse.Builder().body("""{"results":[$many]}""").build())
        assertThat(geocoder.search("c")).hasSize(5)
    }
}
