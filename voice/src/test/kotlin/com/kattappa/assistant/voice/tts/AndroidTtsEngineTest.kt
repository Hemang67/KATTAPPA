package com.kattappa.assistant.voice.tts

import android.content.Context
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.SpeakResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidTtsEngineTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val engine = AndroidTtsEngine(context)
    private val scope = CoroutineScope(Job() + Dispatchers.Main)

    @After fun tearDown() {
        scope.cancel()
        ShadowTextToSpeech.reset()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun hindiVoice(name: String) =
        Voice(name, Locale.forLanguageTag("hi-IN"), Voice.QUALITY_HIGH, Voice.LATENCY_NORMAL, false, emptySet())

    /** Starts speak(), completes the engine's initialisation, and returns the shadow + utterance id. */
    private fun startSpeaking(results: MutableList<SpeakResult>, voiceId: String? = null): Pair<ShadowTextToSpeech, String?> {
        scope.launch { results += engine.speak("नमस्ते", AppLanguage.HINDI, voiceId, 0.5f) }
        idle()
        val shadow = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
        shadow.onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        return shadow to ShadowTextToSpeech.getLastParams()?.getString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID)
    }

    @Test fun speak_usesTheChosenVoice_andReturnsDoneWhenFinished() {
        ShadowTextToSpeech.addVoice(hindiVoice("hi-in-x-hia-local"))
        ShadowTextToSpeech.addVoice(hindiVoice("hi-in-x-hie-local"))
        val results = mutableListOf<SpeakResult>()
        val (shadow, id) = startSpeaking(results, voiceId = "hi-in-x-hie-local")
        assertThat(shadow.lastSpokenText).isEqualTo("नमस्ते")
        assertThat(shadow.currentVoice.name).isEqualTo("hi-in-x-hie-local")
        assertThat(id).isNotNull()
        shadow.utteranceProgressListener.onDone(id)
        idle()
        assertThat(results).containsExactly(SpeakResult.Done)
    }

    @Test fun stop_whileSpeaking_isInterrupted() {
        ShadowTextToSpeech.addVoice(hindiVoice("hi-in-x-hie-local"))
        val results = mutableListOf<SpeakResult>()
        scope.launch { results += engine.speak("नमस्ते", AppLanguage.HINDI, null, 0.9f) }
        idle()
        val shadow = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
        shadow.onInitListener.onInit(TextToSpeech.SUCCESS)
        // Robolectric finishes every utterance on the next looper pass, so step until speak() has
        // been called and interrupt before the queued onDone runs.
        val looper = shadowOf(Looper.getMainLooper())
        var steps = 0
        while (shadow.lastSpokenText == null && steps++ < 50) looper.runOneTask()
        val id = ShadowTextToSpeech.getLastParams()!!.getString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID)
        engine.stop()
        assertThat(shadow.isStopped).isTrue()
        shadow.utteranceProgressListener.onStop(id, true) // what Android reports after stop()
        idle()
        assertThat(results).containsExactly(SpeakResult.Interrupted)
    }

    @Test fun noVoiceAndNoLanguageData_isNoVoice() {
        val results = mutableListOf<SpeakResult>()
        startSpeaking(results)
        idle()
        assertThat(results).containsExactly(SpeakResult.NoVoice)
    }

    @Test fun voices_areListedWithOurLabels() {
        ShadowTextToSpeech.addVoice(hindiVoice("hi-in-x-hie-local"))
        val listed = mutableListOf<String>()
        scope.launch { listed += engine.voices(AppLanguage.HINDI).map { it.label } }
        idle()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        assertThat(listed).containsExactly("Voice 1 · Hindi · offline")
    }
}
