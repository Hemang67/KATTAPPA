package com.kattappa.assistant.domain.feature

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.Phrases
import java.time.LocalDateTime
import java.time.ZoneId

/** Why a briefing source was left out; spoken so the owner is never told "all clear" when something was skipped. */
enum class SkipReason { Off, Locked, Failed }

/**
 * Builds the morning briefing from the sources the owner ticked, each only if it is enabled right now:
 * the date first, then weather, calendar and notifications in that order. A source that cannot run is named
 * with its reason at the end. Nothing is said that was not actually fetched.
 */
class BriefingBuilder(
    private val services: FeatureServices,
    private val today: () -> LocalDateTime,
    private val zone: ZoneId,
) {
    /** [sources] overrides the owner's ticked sources (the voice "today's briefing" uses weather and calendar only). */
    suspend fun build(l: AppLanguage, sources: Set<BriefingSource>? = null): String {
        val chosen = sources ?: services.briefingSources()
        val parts = mutableListOf(Phrases.briefingIntro(today().toLocalDate(), l))
        val skipped = mutableListOf<Pair<BriefingSource, SkipReason>>()

        for (source in BriefingSource.entries.filter { it in chosen }) {
            when (val outcome = read(source, l)) {
                is Outcome.Said -> parts += outcome.text
                is Outcome.Skipped -> skipped += source to outcome.reason
            }
        }
        skipped.forEach { (source, reason) -> parts += Phrases.briefingSkipped(source, reason, l) }
        return parts.joinToString(" ")
    }

    private sealed interface Outcome {
        data class Said(val text: String) : Outcome
        data class Skipped(val reason: SkipReason) : Outcome
    }

    private suspend fun read(source: BriefingSource, l: AppLanguage): Outcome {
        val feature = when (source) {
            BriefingSource.Weather -> AssistantFeature.Weather
            BriefingSource.Calendar -> AssistantFeature.Calendar
            BriefingSource.Notifications -> AssistantFeature.Notifications
        }
        if (!services.gate.isEnabled(feature)) return Outcome.Skipped(SkipReason.Off)
        // Private information is never read aloud from a locked phone.
        if (source != BriefingSource.Weather && services.lock.isLocked()) return Outcome.Skipped(SkipReason.Locked)
        return when (source) {
            BriefingSource.Weather -> when (val r = services.weather.today()) {
                is WeatherResult.Ok -> Outcome.Said(Phrases.weatherNow(r.report, l))
                WeatherResult.NoLocation, WeatherResult.Unreachable -> Outcome.Skipped(SkipReason.Failed)
            }
            BriefingSource.Calendar -> {
                val events = services.calendar.today()
                Outcome.Said(if (events.isEmpty()) Phrases.calendarEmpty(l) else Phrases.calendarToday(events, l, zone))
            }
            BriefingSource.Notifications -> {
                val items = services.notifications.recent()
                Outcome.Said(if (items.isEmpty()) Phrases.noNotifications(l) else Phrases.notificationsSummary(items, l))
            }
        }
    }
}
