package com.kattappa.assistant.domain.feature

/** Today's weather for the saved place. [temperatureC] and friends are whole degrees. */
data class WeatherReport(
    val temperatureC: Int,
    val feelsLikeC: Int,
    /** WMO weather code. */
    val code: Int,
    val highC: Int,
    val lowC: Int,
    val rainChancePercent: Int,
    val placeName: String,
)

sealed interface WeatherResult {
    data class Ok(val report: WeatherReport) : WeatherResult

    /** No place has been chosen yet. */
    data object NoLocation : WeatherResult

    /** The weather service could not be reached; nothing is guessed. */
    data object Unreachable : WeatherResult
}

fun interface WeatherSource {
    suspend fun today(): WeatherResult
}

data class CalendarEvent(val title: String, val startMillis: Long, val endMillis: Long, val allDay: Boolean)

fun interface CalendarSource {
    /** Today's events in the phone's time zone, earliest first. Empty without permission. */
    suspend fun today(): List<CalendarEvent>
}

/** One notification, held in memory only. [sender] is the person for messaging notifications. */
data class NotificationItem(val appLabel: String, val sender: String?, val text: String, val postedAtMillis: Long)

fun interface NotificationSource {
    /** Newest first. */
    fun recent(): List<NotificationItem>
}

fun interface DeviceLock {
    fun isLocked(): Boolean
}

/** Everything the engine and the briefing need from the five opt-in features. */
class FeatureServices(
    val gate: FeatureGate,
    val weather: WeatherSource,
    val calendar: CalendarSource,
    val notifications: NotificationSource,
    val lock: DeviceLock,
    /** The sources the owner ticked for the briefing. */
    val briefingSources: suspend () -> Set<BriefingSource>,
    /** The phone's time zone, for saying event times. */
    val zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
)
