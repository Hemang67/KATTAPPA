package com.kattappa.assistant.domain.speech

import com.kattappa.assistant.core.common.AppLanguage

/** How (or whether) to recognise speech in a language right now. */
sealed interface SpeechRoute {
    data object OnDevice : SpeechRoute
    data object Online : SpeechRoute
    data class NeedsDownload(val language: AppLanguage) : SpeechRoute
    data class NeedsOnlineConsent(val language: AppLanguage) : SpeechRoute
    data object Unavailable : SpeechRoute
}

/**
 * On-device first. The online recogniser is used only for a language the owner allowed, and
 * an offline pack that can be downloaded is always offered first (design spec §6.9).
 */
fun speechRoute(
    language: AppLanguage,
    availability: SpeechAvailability,
    onDeviceRecognizer: Boolean,
    onlineConsent: Boolean,
): SpeechRoute {
    if (!onDeviceRecognizer) return if (onlineConsent) SpeechRoute.Online else SpeechRoute.NeedsOnlineConsent(language)
    return when (availability) {
        SpeechAvailability.InstalledOffline, SpeechAvailability.Unknown -> SpeechRoute.OnDevice
        SpeechAvailability.DownloadableOffline -> SpeechRoute.NeedsDownload(language)
        SpeechAvailability.Downloading -> if (onlineConsent) SpeechRoute.Online else SpeechRoute.NeedsDownload(language)
        SpeechAvailability.OnlineOnly -> if (onlineConsent) SpeechRoute.Online else SpeechRoute.NeedsOnlineConsent(language)
        SpeechAvailability.NotSupported -> SpeechRoute.Unavailable
    }
}

/** Android reports microphone level in dB, roughly -2..10; the UI wants 0..1. */
fun levelFromRms(rmsDb: Float): Float = ((rmsDb + 2f) / 12f).coerceIn(0f, 1f)
