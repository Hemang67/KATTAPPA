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

    private fun englishVoice(name: String) =
        Voice(name, Locale.forLanguageTag("en-IN"), Voice.QUALITY_HIGH, Voice.LATENCY_NORMAL, false, emptySet())

    /** Starts speak(), completes the engine's initialisation, and returns the shadow + utterance id. */
    private fun startSpeaking(results: MutableList<SpeakResult>, voiceId: String? = null, loud: Boolean = false): Pair<ShadowTextToSpeech, String?> {
        scope.launch { results += engine.speak("Hello", AppLanguage.ENGLISH, voiceId, 0.5f, loud) }
        idle()
        val shadow = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
        shadow.onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        return shadow to ShadowTextToSpeech.getLastParams()?.getString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID)
    }

    @Test fun speak_usesTheChosenVoice_andReturnsDoneWhenFinished() {
        ShadowTextToSpeech.addVoice(englishVoice("en-in-x-ena-local"))
        ShadowTextToSpeech.addVoice(englishVoice("en-in-x-enb-local"))
        val results = mutableListOf<SpeakResult>()
        val (shadow, id) = startSpeaking(results, voiceId = "en-in-x-enb-local")
        assertThat(shadow.lastSpokenText).isEqualTo("Hello")
        assertThat(shadow.currentVoice.name).isEqualTo("en-in-x-enb-local")
        assertThat(id).isNotNull()
        shadow.utteranceProgressListener.onDone(id)
        idle()
        assertThat(results).containsExactly(SpeakResult.Done)
    }

    @Test fun stop_whileSpeaking_isInterrupted() {
        ShadowTextToSpeech.addVoice(englishVoice("en-in-x-enb-local"))
        val results = mutableListOf<SpeakResult>()
        scope.launch { results += engine.speak("Hello", AppLanguage.ENGLISH, null, 0.9f) }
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
        ShadowTextToSpeech.addVoice(englishVoice("en-in-x-enb-local"))
        val listed = mutableListOf<String>()
        scope.launch { listed += engine.voices(AppLanguage.ENGLISH).map { it.label } }
        idle()
        shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance()).onInitListener.onInit(TextToSpeech.SUCCESS)
        idle()
        assertThat(listed).containsExactly("Voice 1 · English · offline")
    }

    private val audio get() = context.getSystemService(android.media.AudioManager::class.java)
    private val music = android.media.AudioManager.STREAM_MUSIC

    /** Starts speaking and stops the clock right after speak() was called, before Robolectric finishes the utterance. */
    private fun speakingNow(loud: Boolean): Pair<ShadowTextToSpeech, String?> {
        ShadowTextToSpeech.addVoice(englishVoice("en-in-x-ena-local"))
        scope.launch { engine.speak("Hello", AppLanguage.ENGLISH, null, 0.9f, loud) }
        idle()
        val shadow = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
        shadow.onInitListener.onInit(TextToSpeech.SUCCESS)
        val looper = shadowOf(Looper.getMainLooper())
        var steps = 0
        while (shadow.lastSpokenText == null && steps++ < 50) looper.runOneTask()
        return shadow to ShadowTextToSpeech.getLastParams()?.getString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID)
    }

    @Test fun loudSpeech_raisesTheMediaVolumeWhileSpeaking_thenPutsItBack() {
        val max = audio.getStreamMaxVolume(music)
        audio.setStreamVolume(music, 1, 0)
        val (shadow, id) = speakingNow(loud = true)
        assertThat(audio.getStreamVolume(music)).isAtLeast((max * 0.7).toInt())
        shadow.utteranceProgressListener.onDone(id)
        idle()
        assertThat(audio.getStreamVolume(music)).isEqualTo(1)
    }

    @Test fun loudSpeech_neverLowersAVolumeThatIsAlreadyHigher() {
        val max = audio.getStreamMaxVolume(music)
        audio.setStreamVolume(music, max, 0)
        val (shadow, id) = speakingNow(loud = true)
        assertThat(audio.getStreamVolume(music)).isEqualTo(max)
        shadow.utteranceProgressListener.onDone(id)
        idle()
        assertThat(audio.getStreamVolume(music)).isEqualTo(max)
    }

    @Test fun ordinarySpeech_leavesTheVolumeAlone() {
        audio.setStreamVolume(music, 1, 0)
        val (shadow, id) = speakingNow(loud = false)
        assertThat(audio.getStreamVolume(music)).isEqualTo(1)
        shadow.utteranceProgressListener.onDone(id)
        idle()
    }

    @Test fun loudSpeech_putsTheVolumeBackWhenItIsStopped() {
        audio.setStreamVolume(music, 1, 0)
        val (shadow, id) = speakingNow(loud = true)
        engine.stop()
        shadow.utteranceProgressListener.onStop(id, true)
        idle()
        assertThat(audio.getStreamVolume(music)).isEqualTo(1)
    }
}
