package com.kattappa.assistant.integration.weather

import com.kattappa.assistant.core.common.WeatherPlace
import com.kattappa.assistant.domain.feature.WeatherReport
import com.kattappa.assistant.domain.feature.WeatherResult
import com.kattappa.assistant.domain.feature.WeatherSource
import kotlin.math.roundToInt

/**
 * Today's weather for the saved place. A fetched forecast is reused for an hour; after that it is fetched
 * again, and if that fails the answer is "unreachable", never the old forecast presented as current.
 */
class OpenMeteoWeatherSource(
    private val client: WeatherForecasts,
    private val place: suspend () -> WeatherPlace?,
    private val clock: () -> Long,
) : WeatherSource {

    private class Cached(val place: WeatherPlace, val fetchedAt: Long, val report: WeatherReport)

    @Volatile private var cached: Cached? = null

    override suspend fun today(): WeatherResult {
        val where = place() ?: return WeatherResult.NoLocation
        val now = clock()
        cached?.let { if (it.place == where && now - it.fetchedAt < MAX_AGE_MILLIS) return WeatherResult.Ok(it.report) }
        val f = client.forecast(where.latitude, where.longitude) ?: return WeatherResult.Unreachable
        val report = WeatherReport(
            temperatureC = f.temperatureC.roundToInt(),
            feelsLikeC = f.feelsLikeC.roundToInt(),
            code = f.code,
            highC = f.highC.roundToInt(),
            lowC = f.lowC.roundToInt(),
            rainChancePercent = f.rainChancePercent,
            placeName = where.name,
        )
        cached = Cached(where, now, report)
        return WeatherResult.Ok(report)
    }

    private companion object {
        const val MAX_AGE_MILLIS = 60 * 60_000L
    }
}
