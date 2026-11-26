package com.kattappa.assistant.feature.settings.phrasetest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.domain.speech.PhraseScore
import com.kattappa.assistant.domain.speech.PhraseTestSet
import com.kattappa.assistant.domain.speech.PhraseTestSummary
import com.kattappa.assistant.domain.speech.SpeechRoute
import com.kattappa.assistant.domain.speech.SpeechToTextEngine
import com.kattappa.assistant.domain.speech.SttEvent
import com.kattappa.assistant.domain.speech.score
import com.kattappa.assistant.domain.speech.speechRoute
import com.kattappa.assistant.domain.speech.summarize
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PhraseTestUiState(
    val language: AppLanguage,
    val index: Int,
    val total: Int,
    /** The phrase to read now; null once all phrases are done. */
    val phrase: String?,
    val listening: Boolean = false,
    val lastScore: PhraseScore? = null,
    val summary: PhraseTestSummary,
    val message: String? = null,
    val resultsFile: String? = null,
)

/** Debug-only: the owner reads each phrase aloud; recognition is scored and saved to CSV. */
@HiltViewModel
class PhraseTestViewModel @Inject constructor(
    private val stt: SpeechToTextEngine,
    private val settings: SettingsRepository,
    private val writer: PhraseResultWriter,
) : ViewModel() {

    private val scores = mutableListOf<PhraseScore>()
    private val mutable = MutableStateFlow(fresh(AppLanguage.ENGLISH))
    val state: StateFlow<PhraseTestUiState> = mutable.asStateFlow()
    private var listening: Job? = null

    init {
        viewModelScope.launch { selectLanguage(settings.settings.first().language) }
    }

    fun selectLanguage(l: AppLanguage) {
        stop()
        scores.clear()
        mutable.value = fresh(l)
    }

    fun listen() {
        val current = mutable.value
        val phrase = current.phrase ?: return
        if (current.listening) return
        listening = viewModelScope.launch {
            val l = current.language
            val s = settings.settings.first()
            val route = speechRoute(l, stt.availability(l), stt.hasOnDeviceRecognizer(), l in s.onlineSpeechConsent)
            if (route != SpeechRoute.OnDevice && route != SpeechRoute.Online) {
                mutable.update { it.copy(message = "Speech for ${englishName(l)} isn't ready. Open Settings › Speech & Privacy.") }
                return@launch
            }
            mutable.update { it.copy(listening = true, message = null, lastScore = null) }
            var heard: List<String>? = null
            var error: String? = null
            stt.listen(l, online = route == SpeechRoute.Online).collect { event ->
                when (event) {
                    is SttEvent.Final -> heard = event.alternatives
                    is SttEvent.Error -> error = event.error.name
                    else -> Unit
                }
            }
            val alternatives = heard
            if (alternatives == null) {
                mutable.update { it.copy(listening = false, message = "No result (${error ?: "NoMatch"}). Try again or skip.") }
                return@launch
            }
            val result = score(phrase, alternatives)
            writer.append(l, result)
            scores += result
            mutable.update {
                it.copy(listening = false, lastScore = result, summary = summarize(l, scores), resultsFile = writer.location(l))
            }
        }
    }

    fun next() {
        stop()
        mutable.update {
            val index = (it.index + 1).coerceAtMost(it.total)
            it.copy(index = index, phrase = PhraseTestSet.forLanguage(it.language).getOrNull(index), lastScore = null, message = null)
        }
    }

    fun skip() = next()

    /** Stops listening (e.g. the screen was left). */
    fun stop() {
        listening?.cancel()
        listening = null
        mutable.update { it.copy(listening = false) }
    }

    private fun fresh(l: AppLanguage): PhraseTestUiState {
        val phrases = PhraseTestSet.forLanguage(l)
        return PhraseTestUiState(
            language = l,
            index = 0,
            total = phrases.size,
            phrase = phrases.first(),
            summary = summarize(l, emptyList()),
            resultsFile = writer.location(l),
        )
    }

    private fun englishName(l: AppLanguage) = when (l) {
        AppLanguage.ENGLISH -> "English"
        AppLanguage.HINDI -> "Hindi"
        AppLanguage.GUJARATI -> "Gujarati"
    }
}
