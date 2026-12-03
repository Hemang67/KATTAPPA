package com.kattappa.assistant.voice.stt

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.domain.speech.SpeechToTextEngine
import com.kattappa.assistant.domain.speech.SttError
import com.kattappa.assistant.domain.speech.SttEvent
import com.kattappa.assistant.domain.speech.levelFromRms
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Android's SpeechRecognizer. Offline turns use the on-device recogniser; the default
 * recogniser (which may send audio to its provider) is used only when the caller passes
 * online = true, i.e. for a language the owner allowed. All calls run on the main thread.
 */
class AndroidSpeechEngine(
    private val context: Context,
    private val cache: AvailabilityCache = AvailabilityCache(ttlMillis = 10 * 60 * 1000L, clock = System::currentTimeMillis),
) : SpeechToTextEngine {

    override fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    override fun hasOnDeviceRecognizer(): Boolean = SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    override suspend fun availability(language: AppLanguage): SpeechAvailability {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return SpeechAvailability.Unknown
        cache.get(language)?.let { return it }
        return checkAvailability(language).also { cache.put(language, it) }
    }

    private suspend fun checkAvailability(language: AppLanguage): SpeechAvailability {
        return withContext(Dispatchers.Main) {
            val onDevice = hasOnDeviceRecognizer()
            val first = supportFrom(newRecognizer(online = !onDevice), language)
            // An on-device recogniser always reports an empty online list, so a language it lacks may
            // still work through the default (online) recogniser: ask that one too.
            if (onDevice && first == SpeechAvailability.NotSupported && isAvailable()) {
                when (supportFrom(newRecognizer(online = true), language)) {
                    SpeechAvailability.NotSupported -> SpeechAvailability.NotSupported
                    SpeechAvailability.Unknown -> SpeechAvailability.Unknown
                    else -> SpeechAvailability.OnlineOnly
                }
            } else {
                first
            }
        }
    }

    private suspend fun supportFrom(recognizer: SpeechRecognizer, language: AppLanguage): SpeechAvailability = try {
        withTimeoutOrNull(SUPPORT_TIMEOUT_MS) { checkSupport(recognizer, language) } ?: SpeechAvailability.Unknown
    } finally {
        recognizer.destroy()
    }

    override fun requestOfflineDownload(language: AppLanguage) {
        cache.invalidate(language)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !hasOnDeviceRecognizer()) return
        val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        try {
            recognizer.triggerModelDownload(recognitionIntent(language, online = false))
        } finally {
            recognizer.destroy()
        }
    }

    override fun listen(language: AppLanguage, online: Boolean): Flow<SttEvent> = callbackFlow {
        if (!online && !hasOnDeviceRecognizer()) {
            trySend(SttEvent.Error(SttError.LanguageNotSupported))
            close()
            awaitClose()
            return@callbackFlow
        }
        val recognizer = newRecognizer(online)
        var detected: AppLanguage? = null
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                trySend(SttEvent.Ready)
            }

            override fun onRmsChanged(rmsdB: Float) {
                trySend(SttEvent.Level(levelFromRms(rmsdB)))
            }

            override fun onPartialResults(partialResults: Bundle?) {
                texts(partialResults).firstOrNull()?.let { trySend(SttEvent.Partial(it)) }
            }

            override fun onResults(results: Bundle?) {
                val alternatives = texts(results)
                trySend(if (alternatives.isEmpty()) SttEvent.Error(SttError.NoMatch) else SttEvent.Final(alternatives, detected))
                close()
            }

            override fun onError(error: Int) {
                trySend(SttEvent.Error(sttErrorOf(error)))
                close()
            }

            override fun onLanguageDetection(results: Bundle) {
                // Android calls this only on 14+ (API 34), where DETECTED_LANGUAGE exists.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
                detected = languageOfTag(results.getString(SpeechRecognizer.DETECTED_LANGUAGE)) ?: detected
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        recognizer.startListening(recognitionIntent(language, online))
        awaitClose {
            recognizer.cancel()
            recognizer.destroy()
        }
    }.flowOn(Dispatchers.Main)

    private fun newRecognizer(online: Boolean): SpeechRecognizer =
        if (online) SpeechRecognizer.createSpeechRecognizer(context) else SpeechRecognizer.createOnDeviceSpeechRecognizer(context)

    private fun recognitionIntent(language: AppLanguage, online: Boolean) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.tag)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, MAX_ALTERNATIVES)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, !online)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        // Wait for the end of a sentence: by default a short breath ("Call... Papa") ends the turn and cuts the command off.
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, COMPLETE_SILENCE_MS)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, POSSIBLY_COMPLETE_SILENCE_MS)
        // English only: no language detection, so the recogniser never wanders into another language mid-sentence.
    }

    private suspend fun checkSupport(recognizer: SpeechRecognizer, language: AppLanguage): SpeechAvailability =
        suspendCancellableCoroutine { continuation ->
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                continuation.resume(SpeechAvailability.Unknown)
                return@suspendCancellableCoroutine
            }
            recognizer.checkRecognitionSupport(
                recognitionIntent(language, online = false),
                ContextCompat.getMainExecutor(context),
                object : RecognitionSupportCallback {
                    override fun onSupportResult(support: RecognitionSupport) {
                        if (!continuation.isActive) return
                        continuation.resume(
                            availabilityOf(
                                language.tag,
                                installed = support.installedOnDeviceLanguages,
                                supported = support.supportedOnDeviceLanguages,
                                pending = support.pendingOnDeviceLanguages,
                                online = support.onlineLanguages,
                            ),
                        )
                    }

                    override fun onError(error: Int) {
                        if (continuation.isActive) continuation.resume(SpeechAvailability.Unknown)
                    }
                },
            )
        }

    private fun texts(bundle: Bundle?): List<String> =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().map { it.trim() }.filter { it.isNotEmpty() }

    private companion object {
        const val MAX_ALTERNATIVES = 5
        const val SUPPORT_TIMEOUT_MS = 3000L
        const val COMPLETE_SILENCE_MS = 1800L
        const val POSSIBLY_COMPLETE_SILENCE_MS = 1500L
    }
}
