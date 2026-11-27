package com.kattappa.assistant.integration.weather

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.WeatherPlace
import com.kattappa.assistant.domain.feature.WeatherReport
import com.kattappa.assistant.domain.feature.WeatherResult
import kotlinx.coroutines.test.runTest
import org.junit.Test

class OpenMeteoWeatherSourceTest {
    private val place = WeatherPlace("Ahmedabad", 23.03, 72.58)
    private var saved: WeatherPlace? = place
    private var now = 1_000_000L
    private var response: ForecastResponse? = ForecastResponse(30.6, 33.4, 3, 34.5, 24.4, 10)
    private val asked = mutableListOf<Pair<Double, Double>>()

    private val client = WeatherForecasts { lat, lon ->
        asked += lat to lon
        response
    }
    private val source = OpenMeteoWeatherSource(client, place = { saved }, clock = { now })

    @Test fun noSavedPlace_isNoLocation_andAsksNothing() = runTest {
        saved = null
        assertThat(source.today()).isEqualTo(WeatherResult.NoLocation)
        assertThat(asked).isEmpty()
    }

    @Test fun okResponse_isOk_withRoundedValues() = runTest {
        assertThat(source.today()).isEqualTo(WeatherResult.Ok(WeatherReport(31, 33, 3, 35, 24, 10, "Ahmedabad")))
        assertThat(asked).containsExactly(23.03 to 72.58)
    }

    @Test fun networkFailure_isUnreachable() = runTest {
        response = null
        assertThat(source.today()).isEqualTo(WeatherResult.Unreachable)
    }

    @Test fun secondCallWithinAnHour_usesCache_noSecondRequest() = runTest {
        source.today()
        now += 59 * 60_000L
        source.today()
        assertThat(asked).hasSize(1)
    }

    @Test fun callAfterAnHour_fetchesAgain() = runTest {
        source.today()
        now += 60 * 60_000L + 1
        response = ForecastResponse(20.0, 19.0, 0, 25.0, 15.0, 0)
        val r = source.today() as WeatherResult.Ok
        assertThat(asked).hasSize(2)
        assertThat(r.report.temperatureC).isEqualTo(20)
    }

    @Test fun failureAfterAnHour_isUnreachable_notTheOldForecast() = runTest {
        source.today()
        now += 2 * 60 * 60_000L
        response = null
        assertThat(source.today()).isEqualTo(WeatherResult.Unreachable)
    }

    @Test fun changingThePlace_bypassesTheCache() = runTest {
        source.today()
        saved = WeatherPlace("Pune", 18.52, 73.86)
        val r = source.today() as WeatherResult.Ok
        assertThat(r.report.placeName).isEqualTo("Pune")
        assertThat(asked).hasSize(2)
    }

    @Test fun aFailedFetch_isNotCached() = runTest {
        response = null
        source.today()
        response = ForecastResponse(30.0, 30.0, 0, 31.0, 20.0, 0)
        assertThat(source.today()).isInstanceOf(WeatherResult.Ok::class.java)
    }
}
