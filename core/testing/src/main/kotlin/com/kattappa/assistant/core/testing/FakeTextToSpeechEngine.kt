package com.kattappa.assistant.core.testing

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.SpeakResult
import com.kattappa.assistant.domain.speech.TextToSpeechEngine
import com.kattappa.assistant.domain.speech.VoiceOption
import kotlinx.coroutines.CompletableDeferred

data class Spoken(val text: String, val language: AppLanguage, val voiceId: String?, val pitch: Float, val loud: Boolean = false)

/** Records what was spoken. With [hang], speak() lasts until stop() and then reports Interrupted. */
class FakeTextToSpeechEngine(
    var voices: Map<AppLanguage, List<VoiceOption>> = emptyMap(),
    var result: SpeakResult = SpeakResult.Done,
    var hang: Boolean = false,
) : TextToSpeechEngine {
    val spoken = mutableListOf<Spoken>()
    var stopCalls = 0
        private set
    private var speaking: CompletableDeferred<Unit>? = null

    override suspend fun voices(language: AppLanguage): List<VoiceOption> = voices[language].orEmpty()

    override suspend fun speak(text: String, language: AppLanguage, voiceId: String?, pitch: Float, loud: Boolean): SpeakResult {
        spoken += Spoken(text, language, voiceId, pitch, loud)
        if (!hang) return result
        val done = CompletableDeferred<Unit>().also { speaking = it }
        done.await()
        return SpeakResult.Interrupted
    }

    override fun stop() {
        stopCalls++
        speaking?.complete(Unit)
        speaking = null
    }
}
