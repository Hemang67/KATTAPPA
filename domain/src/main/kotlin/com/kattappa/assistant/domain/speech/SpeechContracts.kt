package com.kattappa.assistant.domain.speech

import com.kattappa.assistant.core.common.AppLanguage
import kotlinx.coroutines.flow.Flow

/** What the phone reports about recognising one language (Android 13+ support check). */
enum class SpeechAvailability { InstalledOffline, DownloadableOffline, Downloading, OnlineOnly, NotSupported, Unknown }

/** One recognition session, as it happens. */
sealed interface SttEvent {
    data object Ready : SttEvent
    /** Microphone level, 0..1. */
    data class Level(val level: Float) : SttEvent
    data class Partial(val text: String) : SttEvent
    /** Best hypotheses first; [detectedLanguage] is set when the recogniser identified the language. */
    data class Final(val alternatives: List<String>, val detectedLanguage: AppLanguage?) : SttEvent
    data class Error(val error: SttError) : SttEvent
}

enum class SttError { NoSpeech, NoMatch, MicPermission, LanguageUnavailable, LanguageNotSupported, Network, Busy, ServiceMissing, Other }

interface SpeechToTextEngine {
    /** Any speech recognition service on the phone at all. */
    fun isAvailable(): Boolean

    /** An on-device recogniser (audio stays on the phone). */
    fun hasOnDeviceRecognizer(): Boolean

    suspend fun availability(language: AppLanguage): SpeechAvailability

    /** Asks Android to download the offline pack for [language]. */
    fun requestOfflineDownload(language: AppLanguage)

    /**
     * Cold flow: collecting starts listening; cancelling stops it and releases the microphone.
     * [online] = true uses the default recogniser, which may send audio to its provider;
     * callers pass it only for languages the owner allowed.
     */
    fun listen(language: AppLanguage, online: Boolean): Flow<SttEvent>
}

/** A voice the owner can pick; [label] is our own neutral name, never a character's. */
data class VoiceOption(val id: String, val label: String, val language: AppLanguage, val offline: Boolean)

sealed interface SpeakResult {
    data object Done : SpeakResult
    data object Interrupted : SpeakResult
    data object NoVoice : SpeakResult
    data class Failed(val reason: String) : SpeakResult
}

interface TextToSpeechEngine {
    suspend fun voices(language: AppLanguage): List<VoiceOption>

    /** Suspends until the utterance finishes, is stopped, or fails. */
    suspend fun speak(text: String, language: AppLanguage, voiceId: String?, pitch: Float, loud: Boolean = false): SpeakResult

    fun stop()
}
