package com.kattappa.assistant.integration.weather

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Test

class OpenMeteoClientTest {
    private val server = MockWebServer()
    private lateinit var client: OpenMeteoClient

    @Before fun setUp() {
        server.start()
        client = OpenMeteoClient(OkHttpClient(), server.url("/").toString().trimEnd('/'))
    }

    @After fun tearDown() = server.close()

    private val body = """
        {"latitude":23.0,"longitude":72.5,
         "current":{"time":"2026-11-28T10:00","temperature_2m":30.6,"apparent_temperature":33.1,"weather_code":3},
         "daily":{"time":["2026-11-28"],"temperature_2m_max":[34.2],"temperature_2m_min":[24.4],"precipitation_probability_max":[10]}}
    """.trimIndent()

    @Test fun forecast_parsesCurrentAndDailyFields() = runTest {
        server.enqueue(MockResponse.Builder().body(body).build())
        val f = client.forecast(23.03, 72.58)!!
        assertThat(f.temperatureC).isEqualTo(30.6)
        assertThat(f.feelsLikeC).isEqualTo(33.1)
        assertThat(f.code).isEqualTo(3)
        assertThat(f.highC).isEqualTo(34.2)
        assertThat(f.lowC).isEqualTo(24.4)
        assertThat(f.rainChancePercent).isEqualTo(10)
    }

    @Test fun forecast_asksForTheRightPlaceAndFieldsInTheLocalTimeZone() = runTest {
        server.enqueue(MockResponse.Builder().body(body).build())
        client.forecast(23.03, 72.58)
        val url = server.takeRequest().url
        assertThat(url.encodedPath).isEqualTo("/v1/forecast")
        assertThat(url.queryParameter("latitude")).isEqualTo("23.03")
        assertThat(url.queryParameter("longitude")).isEqualTo("72.58")
        assertThat(url.queryParameter("timezone")).isEqualTo("auto")
        assertThat(url.queryParameter("current")).contains("weather_code")
        assertThat(url.queryParameter("daily")).contains("precipitation_probability_max")
    }

    @Test fun forecast_onServerError_returnsNull() = runTest {
        server.enqueue(MockResponse.Builder().code(500).build())
        assertThat(client.forecast(1.0, 2.0)).isNull()
    }

    @Test fun forecast_onMalformedJson_returnsNull() = runTest {
        server.enqueue(MockResponse.Builder().body("{not json").build())
        assertThat(client.forecast(1.0, 2.0)).isNull()
    }

    @Test fun forecast_onMissingFields_returnsNull() = runTest {
        server.enqueue(MockResponse.Builder().body("""{"current":{"temperature_2m":30.0}}""").build())
        assertThat(client.forecast(1.0, 2.0)).isNull()
    }

    @Test fun forecast_whenNothingIsListening_returnsNull() = runTest {
        server.close()
        assertThat(client.forecast(1.0, 2.0)).isNull()
    }
}
