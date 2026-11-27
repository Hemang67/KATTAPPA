package com.kattappa.assistant.core.testing

import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.BriefingSource
import com.kattappa.assistant.domain.feature.CalendarEvent
import com.kattappa.assistant.domain.feature.CalendarSource
import com.kattappa.assistant.domain.feature.DeviceLock
import com.kattappa.assistant.domain.feature.FeatureGate
import com.kattappa.assistant.domain.feature.FeatureServices
import com.kattappa.assistant.domain.feature.NotificationItem
import com.kattappa.assistant.domain.feature.NotificationSource
import com.kattappa.assistant.domain.feature.WeatherReport
import com.kattappa.assistant.domain.feature.WeatherResult
import com.kattappa.assistant.domain.feature.WeatherSource

/** Answers [result] and counts how often it was asked, so tests can prove an "off" feature never fetched. */
class FakeWeatherSource(var result: WeatherResult = WeatherResult.NoLocation) : WeatherSource {
    var calls = 0
        private set

    override suspend fun today(): WeatherResult {
        calls++
        return result
    }
}

class FakeCalendarSource(var events: List<CalendarEvent> = emptyList()) : CalendarSource {
    var calls = 0
        private set

    override suspend fun today(): List<CalendarEvent> {
        calls++
        return events
    }
}

class FakeNotificationSource(var items: List<NotificationItem> = emptyList()) : NotificationSource {
    var calls = 0
        private set

    override fun recent(): List<NotificationItem> {
        calls++
        return items
    }
}

class FakeDeviceLock(var locked: Boolean = false) : DeviceLock {
    override fun isLocked(): Boolean = locked
}

class FakeSpeakGuard(var ringerNormal: Boolean = true, var inCall: Boolean = false) : com.kattappa.assistant.domain.feature.SpeakGuard {
    override fun ringerNormal(): Boolean = ringerNormal
    override fun inCall(): Boolean = inCall
}

/** A weather report that reads naturally in tests. */
fun sampleWeather(place: String = "Ahmedabad") = WeatherReport(
    temperatureC = 31, feelsLikeC = 33, code = 0, highC = 34, lowC = 24, rainChancePercent = 10, placeName = place,
)

/**
 * [FeatureServices] for tests. [on] are the switches that are on; [requirement] says which requirements are met.
 * Mutable so a test can flip them between two questions.
 */
class FakeFeatures(
    val on: MutableSet<AssistantFeature> = mutableSetOf(),
    var requirementMet: (AssistantFeature) -> Boolean = { true },
    val weather: FakeWeatherSource = FakeWeatherSource(),
    val calendar: FakeCalendarSource = FakeCalendarSource(),
    val notifications: FakeNotificationSource = FakeNotificationSource(),
    val lock: FakeDeviceLock = FakeDeviceLock(),
    val briefingSources: MutableSet<BriefingSource> = BriefingSource.entries.toMutableSet(),
) {
    val services = FeatureServices(
        gate = FeatureGate({ on.toSet() }, { requirementMet(it) }),
        weather = weather,
        calendar = calendar,
        notifications = notifications,
        lock = lock,
        briefingSources = { briefingSources.toSet() },
        zone = java.time.ZoneOffset.UTC,
    )
}

fun fakeFeatures(vararg on: AssistantFeature) = FakeFeatures(on = on.toMutableSet())
