package com.kattappa.assistant.integration.weather

import com.kattappa.assistant.core.common.WeatherPlace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** Finds places by name; a seam so Settings can be tested without a network. */
fun interface PlaceSearch {
    /** At most five matches; empty for blank input or on any failure. */
    suspend fun search(city: String): List<WeatherPlace>
}

/** Turns a typed city into places the owner can choose from. Only the typed text is sent. */
class CityGeocoder(
    http: OkHttpClient,
    private val baseUrl: String = "https://geocoding-api.open-meteo.com",
) : PlaceSearch {
    private val http = http.newBuilder().callTimeout(10, TimeUnit.SECONDS).build()

    override suspend fun search(city: String): List<WeatherPlace> {
        val name = city.trim()
        if (name.isEmpty()) return emptyList()
        return withContext(Dispatchers.IO) {
            try {
                val url = "$baseUrl/v1/search".toHttpUrl().newBuilder()
                    .addQueryParameter("name", name)
                    .addQueryParameter("count", MAX_RESULTS.toString())
                    .addQueryParameter("language", "en")
                    .addQueryParameter("format", "json")
                    .build()
                http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    if (!response.isSuccessful) return@use emptyList()
                    lenientJson.decodeFromString<Reply>(response.body.string()).results.orEmpty()
                        .take(MAX_RESULTS)
                        .map { WeatherPlace(it.label(), it.latitude, it.longitude) }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    @Serializable
    private data class Reply(val results: List<Result>? = null)

    @Serializable
    private data class Result(
        val name: String,
        val latitude: Double,
        val longitude: Double,
        @SerialName("admin1") val region: String? = null,
        val country: String? = null,
    ) {
        /** "Ahmedabad, Gujarat": the region (or country) tells same-named places apart. */
        fun label(): String = listOfNotNull(name, region ?: country).joinToString(", ")
    }

    private companion object {
        const val MAX_RESULTS = 5
    }
}
