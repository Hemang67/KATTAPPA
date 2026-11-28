package com.kattappa.assistant.domain.feature

import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * The next moment the briefing should be ready: today at [minutesOfDay] if that is still ahead, otherwise
 * tomorrow. The wall-clock time is resolved on the target date, so a daylight-saving change never shifts it.
 */
fun nextBriefingTime(now: ZonedDateTime, minutesOfDay: Int): ZonedDateTime {
    fun on(day: LocalDate): ZonedDateTime = day.atTime(minutesOfDay / 60, minutesOfDay % 60).atZone(now.zone)
    val today = on(now.toLocalDate())
    return if (today.isAfter(now)) today else on(now.toLocalDate().plusDays(1))
}

/**
 * Reconciles background work (the briefing job, the wake-word service) with what is really enabled right now.
 * [visible] is true when KATTAPPA is on screen: the wake-word service may only be started then (Android 14+
 * refuses to start a microphone service from the background).
 */
fun interface FeatureResync {
    suspend fun resync(visible: Boolean)
}

/** The current moment in the phone's own time zone; injected so time-dependent code can be tested. */
fun interface TimeSource {
    fun now(): ZonedDateTime
}

/** What decides whether KATTAPPA may speak right now: a silent phone or a call must never be talked over. */
interface SpeakGuard {
    fun ringerNormal(): Boolean
    fun inCall(): Boolean
}

/** Today's briefing time has passed and it was not already presented today. */
fun briefingDue(now: ZonedDateTime, briefingMinutes: Int, lastPresentedDay: String?): Boolean =
    lastPresentedDay != now.toLocalDate().toString() && now.hour * 60 + now.minute >= briefingMinutes

/**
 * Whether Home should speak the briefing now: only when the owner turned auto-speak on, today's briefing
 * time has passed, it was not already presented today, the ringer is normal and no call is active.
 */
fun shouldAutoSpeak(
    now: ZonedDateTime,
    briefingMinutes: Int,
    lastSpokenDay: String?,
    autoSpeakOn: Boolean,
    ringerNormal: Boolean,
    inCall: Boolean,
): Boolean {
    if (!autoSpeakOn || !ringerNormal || inCall) return false
    return briefingDue(now, briefingMinutes, lastSpokenDay)
}
