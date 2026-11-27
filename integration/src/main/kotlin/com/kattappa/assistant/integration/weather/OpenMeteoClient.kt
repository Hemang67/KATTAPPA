package com.kattappa.assistant.integration.weather

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** Today's weather as Open-Meteo reports it, in degrees Celsius. */
data class ForecastResponse(
    val temperatureC: Double,
    val feelsLikeC: Double,
    val code: Int,
    val highC: Double,
    val lowC: Double,
    val rainChancePercent: Int,
)

fun interface WeatherForecasts {
    /** null on any failure: no network, a server error, or an answer that cannot be read. Never throws. */
    suspend fun forecast(lat: Double, lon: Double): ForecastResponse?
}

internal val lenientJson = Json { ignoreUnknownKeys = true }

/** Open-Meteo: free, no API key. Only the saved place's coordinates are sent. */
class OpenMeteoClient(
    http: OkHttpClient,
    private val baseUrl: String = "https://api.open-meteo.com",
) : WeatherForecasts {
    private val http = http.newBuilder().callTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS).build()

    override suspend fun forecast(lat: Double, lon: Double): ForecastResponse? = withContext(Dispatchers.IO) {
        try {
            val url = "$baseUrl/v1/forecast".toHttpUrl().newBuilder()
                .addQueryParameter("latitude", lat.toString())
                .addQueryParameter("longitude", lon.toString())
                .addQueryParameter("current", "temperature_2m,apparent_temperature,weather_code")
                .addQueryParameter("daily", "temperature_2m_max,temperature_2m_min,precipitation_probability_max")
                .addQueryParameter("timezone", "auto")
                .addQueryParameter("forecast_days", "1")
                .build()
            http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) return@use null
                parse(response.body.string())
            }
        } catch (_: Exception) {
            null // no network, a timeout, a bad URL: the caller says "could not reach the weather service"
        }
    }

    private fun parse(body: String): ForecastResponse? {
        val r = lenientJson.decodeFromString<Reply>(body)
        val current = r.current ?: return null
        val daily = r.daily ?: return null
        return ForecastResponse(
            temperatureC = current.temperature ?: return null,
            feelsLikeC = current.apparent ?: return null,
            code = current.code ?: return null,
            highC = daily.max?.firstOrNull() ?: return null,
            lowC = daily.min?.firstOrNull() ?: return null,
            rainChancePercent = daily.rain?.firstOrNull() ?: 0,
        )
    }

    @Serializable
    private data class Reply(val current: Current? = null, val daily: Daily? = null)

    @Serializable
    private data class Current(
        @kotlinx.serialization.SerialName("temperature_2m") val temperature: Double? = null,
        @kotlinx.serialization.SerialName("apparent_temperature") val apparent: Double? = null,
        @kotlinx.serialization.SerialName("weather_code") val code: Int? = null,
    )

    @Serializable
    private data class Daily(
        @kotlinx.serialization.SerialName("temperature_2m_max") val max: List<Double>? = null,
        @kotlinx.serialization.SerialName("temperature_2m_min") val min: List<Double>? = null,
        @kotlinx.serialization.SerialName("precipitation_probability_max") val rain: List<Int>? = null,
    )

    private companion object {
        const val TIMEOUT_SECONDS = 10L
    }
}
