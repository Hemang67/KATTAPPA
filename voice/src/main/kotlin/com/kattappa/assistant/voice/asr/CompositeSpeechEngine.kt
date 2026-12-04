package com.kattappa.assistant.voice.asr

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.domain.speech.SpeechToTextEngine
import com.kattappa.assistant.domain.speech.SttError
import com.kattappa.assistant.domain.speech.SttEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformWhile

/** Whether the owner switched KATTAPPA's own voice engine on (set from Settings, read on every command). */
class OwnEngineSwitch {
    @Volatile var on: Boolean = false
}

/**
 * Uses KATTAPPA's own voice engine while the owner has it switched on and its model is installed, and the phone's
 * speech recogniser otherwise. If the own engine cannot even start, the phone's takes over for that command, so
 * switching it on can never leave the owner without a working microphone path.
 */
class CompositeSpeechEngine(
    private val own: SpeechToTextEngine,
    private val phone: SpeechToTextEngine,
    private val useOwn: () -> Boolean,
    private val ownReady: () -> Boolean,
) : SpeechToTextEngine {
    private fun ownSelected() = useOwn() && ownReady()

    override fun isAvailable(): Boolean = if (ownSelected()) true else phone.isAvailable()

    override fun hasOnDeviceRecognizer(): Boolean = if (ownSelected()) true else phone.hasOnDeviceRecognizer()

    override suspend fun availability(language: AppLanguage): SpeechAvailability =
        if (ownSelected()) SpeechAvailability.InstalledOffline else phone.availability(language)

    override fun requestOfflineDownload(language: AppLanguage) = phone.requestOfflineDownload(language)

    override fun listen(language: AppLanguage, online: Boolean): Flow<SttEvent> {
        if (!ownSelected()) return phone.listen(language, online)
        return flow {
            var first = true
            var failedToStart = false
            own.listen(language, false).transformWhile { event ->
                if (first) {
                    first = false
                    if (event is SttEvent.Error && event.error == SttError.ServiceMissing) {
                        failedToStart = true
                        return@transformWhile false
                    }
                }
                emit(event)
                true
            }.collect { emit(it) }
            if (failedToStart) emitAll(phone.listen(language, online))
        }
    }
}
