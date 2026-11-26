package com.kattappa.assistant.core.testing

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.domain.speech.SpeechToTextEngine
import com.kattappa.assistant.domain.speech.SttEvent
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Scripted recogniser. Each listen() call takes the next list from [script]; a call with no
 * script (or a script without a Final/Error) keeps "listening" until cancelled.
 */
class FakeSpeechToTextEngine(
    var available: Boolean = true,
    var onDevice: Boolean = true,
    var availabilityOf: (AppLanguage) -> SpeechAvailability = { SpeechAvailability.InstalledOffline },
) : SpeechToTextEngine {
    val script = mutableListOf<List<SttEvent>>()
    val listenCalls = mutableListOf<Pair<AppLanguage, Boolean>>()
    val downloads = mutableListOf<AppLanguage>()
    var activeCollectors = 0
        private set

    override fun isAvailable() = available
    override fun hasOnDeviceRecognizer() = onDevice
    override suspend fun availability(language: AppLanguage) = availabilityOf(language)
    override fun requestOfflineDownload(language: AppLanguage) {
        downloads += language
    }

    override fun listen(language: AppLanguage, online: Boolean): Flow<SttEvent> = flow {
        listenCalls += language to online
        activeCollectors++
        try {
            val events = if (script.isEmpty()) emptyList() else script.removeAt(0)
            events.forEach { emit(it) }
            if (events.none { it is SttEvent.Final || it is SttEvent.Error }) awaitCancellation()
        } finally {
            activeCollectors--
        }
    }
}
