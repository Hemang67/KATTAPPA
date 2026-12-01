package com.kattappa.assistant.voice.tts

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.SpeakResult
import com.kattappa.assistant.domain.speech.TextToSpeechEngine
import com.kattappa.assistant.domain.speech.VoiceOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Opens Android's "install voice data" screen for the system TTS engine. */
fun installVoiceDataIntent(): Intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)

/**
 * Android's TextToSpeech. Prefers the owner's chosen voice, then any offline voice for the
 * language. Speech goes to the assistant audio stream at rate 0.95 and the owner's depth.
 */
class AndroidTtsEngine(private val context: Context) : TextToSpeechEngine {

    private var tts: TextToSpeech? = null
    private var initialised: CompletableDeferred<Boolean>? = null
    private val utterances = ConcurrentHashMap<String, CompletableDeferred<SpeakResult>>()

    private val progress = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit
        override fun onDone(utteranceId: String?) = finish(utteranceId, SpeakResult.Done)
        override fun onStop(utteranceId: String?, interrupted: Boolean) = finish(utteranceId, SpeakResult.Interrupted)

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) = finish(utteranceId, SpeakResult.Failed("The voice engine reported an error."))

        override fun onError(utteranceId: String?, errorCode: Int) =
            finish(utteranceId, SpeakResult.Failed("The voice engine reported error $errorCode."))
    }

    override suspend fun voices(language: AppLanguage): List<VoiceOption> = withContext(Dispatchers.Main) {
        val engine = engine() ?: return@withContext emptyList()
        voiceOptions(engine.voices.orEmpty().map(::info), language)
    }

    override suspend fun speak(text: String, language: AppLanguage, voiceId: String?, pitch: Float, loud: Boolean): SpeakResult =
        withContext(Dispatchers.Main) {
            val engine = engine() ?: return@withContext SpeakResult.Failed("Text-to-speech isn't available.")
            val voice = chooseVoice(engine, language, voiceId)
            if (voice != null) {
                engine.voice = voice
            } else {
                val status = engine.setLanguage(Locale.forLanguageTag(language.tag))
                if (status == TextToSpeech.LANG_MISSING_DATA || status == TextToSpeech.LANG_NOT_SUPPORTED) {
                    return@withContext SpeakResult.NoVoice
                }
            }
            engine.setPitch(pitch.coerceIn(MIN_PITCH, MAX_PITCH))
            engine.setSpeechRate(SPEECH_RATE)

            val id = UUID.randomUUID().toString()
            val done = CompletableDeferred<SpeakResult>().also { utterances[id] = it }
            val params = Bundle().apply { putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, id) }
            val restoreVolume = if (loud) raiseMediaVolume() else null
            if (engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, id) != TextToSpeech.SUCCESS) {
                utterances.remove(id)
                restoreVolume?.invoke()
                return@withContext SpeakResult.Failed("Couldn't start speaking.")
            }
            try {
                done.await()
            } catch (e: CancellationException) {
                engine.stop() // the turn was cancelled: don't keep talking
                throw e
            } finally {
                utterances.remove(id)
                restoreVolume?.invoke()
            }
        }

    /**
     * Brings the media volume up to [LOUD_FRACTION] of its maximum for one utterance (never lowering a higher one) and
     * returns what puts it back, or null when nothing was changed or Android would not allow it.
     */
    private fun raiseMediaVolume(): (() -> Unit)? {
        val audio = context.getSystemService(AudioManager::class.java) ?: return null
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val before = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val wanted = kotlin.math.ceil(max * LOUD_FRACTION).toInt()
        if (before >= wanted) return null
        return try {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, wanted, 0)
            val putBack: () -> Unit = { runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, before, 0) } }
            putBack
        } catch (e: SecurityException) {
            null
        }
    }

    override fun stop() {
        tts?.stop()
    }

    private suspend fun engine(): TextToSpeech? {
        val ready = initialised ?: CompletableDeferred<Boolean>().also { deferred ->
            initialised = deferred
            tts = TextToSpeech(context) { status -> deferred.complete(status == TextToSpeech.SUCCESS) }.apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                setOnUtteranceProgressListener(progress)
            }
        }
        return if (ready.await()) tts else null
    }

    private fun chooseVoice(engine: TextToSpeech, language: AppLanguage, voiceId: String?): Voice? {
        val all = engine.voices.orEmpty()
        val options = voiceOptions(all.map(::info), language)
        val chosen = options.firstOrNull { it.id == voiceId } ?: options.firstOrNull { it.offline } ?: return null
        return all.firstOrNull { it.name == chosen.id }
    }

    private fun finish(utteranceId: String?, result: SpeakResult) {
        utteranceId?.let { utterances[it]?.complete(result) }
    }

    private fun info(voice: Voice) = VoiceInfo(
        name = voice.name,
        localeTag = voice.locale.toLanguageTag(),
        networkRequired = voice.isNetworkConnectionRequired,
        notInstalled = TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED in voice.features.orEmpty(),
    )

    private companion object {
        const val MIN_PITCH = 0.8f
        const val LOUD_FRACTION = 0.7f
        const val MAX_PITCH = 1.0f
        const val SPEECH_RATE = 0.95f
    }
}
