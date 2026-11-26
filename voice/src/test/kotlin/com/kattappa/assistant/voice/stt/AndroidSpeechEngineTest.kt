package com.kattappa.assistant.voice.stt

import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.SttError
import com.kattappa.assistant.domain.speech.SttEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSpeechRecognizer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidSpeechEngineTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val engine = AndroidSpeechEngine(context)
    private val scope = CoroutineScope(Job() + Dispatchers.Main)
    private val events = mutableListOf<SttEvent>()

    @Before fun setUp() = ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)

    @After fun tearDown() {
        scope.cancel()
        ShadowSpeechRecognizer.reset()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun recognizer() = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())

    private fun startListening(language: AppLanguage = AppLanguage.HINDI, online: Boolean = false): Job {
        val job = scope.launch { engine.listen(language, online).collect { events += it } }
        idle()
        return job
    }

    private fun results(vararg texts: String) = Bundle().apply {
        putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(*texts))
    }

    @Test fun noRecognitionService_isNotAvailable() = assertThat(engine.isAvailable()).isFalse()

    @Test fun listen_asksForTheLanguageWithPartialsAndAlternatives() {
        startListening(AppLanguage.HINDI, online = false)
        val intent = recognizer().lastRecognizerIntent
        assertThat(intent.action).isEqualTo(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        assertThat(intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE)).isEqualTo("hi-IN")
        assertThat(intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL)).isEqualTo(RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        assertThat(intent.getBooleanExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)).isTrue()
        assertThat(intent.getIntExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 0)).isEqualTo(5)
        assertThat(intent.getBooleanExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)).isTrue()
        assertThat(intent.getBooleanExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, false)).isTrue()
        assertThat(intent.getStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES))
            .containsExactly("en-IN", "hi-IN", "gu-IN")
    }

    @Test fun online_doesNotPreferOffline() {
        startListening(online = true)
        assertThat(recognizer().lastRecognizerIntent.getBooleanExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)).isFalse()
    }

    @Test fun partialsLevelsAndResults_areEmitted_thenTheFlowEnds() {
        val job = startListening()
        val shadow = recognizer()
        shadow.triggerOnRmsChanged(4f)
        shadow.triggerOnPartialResults(results("पापा"))
        shadow.triggerOnResults(results("पापा को कॉल करो", "पापा को कॉल करें"))
        idle()
        assertThat(events).containsExactly(
            SttEvent.Level(0.5f),
            SttEvent.Partial("पापा"),
            SttEvent.Final(listOf("पापा को कॉल करो", "पापा को कॉल करें"), null),
        ).inOrder()
        assertThat(job.isCompleted).isTrue()
        assertThat(shadow.isDestroyed).isTrue()
    }

    @Test fun error_isMapped_thenTheFlowEnds() {
        val job = startListening()
        recognizer().triggerOnError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
        idle()
        assertThat(events).containsExactly(SttEvent.Error(SttError.NoSpeech))
        assertThat(job.isCompleted).isTrue()
    }

    @Test fun emptyResults_areNoMatch() {
        startListening()
        recognizer().triggerOnResults(results())
        idle()
        assertThat(events).containsExactly(SttEvent.Error(SttError.NoMatch))
    }

    /**
     * Found on the emulator: the on-device recogniser always reports an empty online list, so a
     * language without an offline pack looked "not supported" even though the default (online)
     * recogniser supports it — and Gujarati could never be used, even with consent.
     */
    @Test fun missingOnDevice_butSupportedOnline_isOnlineOnly() {
        val service = android.content.ComponentName("com.example.speech", "com.example.speech.Service")
        shadowOf(context.packageManager).addServiceIfNotPresent(service)
        shadowOf(context.packageManager).addIntentFilterForService(
            service,
            android.content.IntentFilter(android.speech.RecognitionService.SERVICE_INTERFACE),
        )
        var result: com.kattappa.assistant.domain.speech.SpeechAvailability? = null
        scope.launch { result = engine.availability(AppLanguage.GUJARATI) }
        idle()
        recognizer().triggerSupportResult(
            android.speech.RecognitionSupport.Builder().setInstalledOnDeviceLanguages(listOf("en-IN")).build(),
        )
        idle()
        recognizer().triggerSupportResult(
            android.speech.RecognitionSupport.Builder().setOnlineLanguages(listOf("gu-IN")).build(),
        )
        idle()
        assertThat(result).isEqualTo(com.kattappa.assistant.domain.speech.SpeechAvailability.OnlineOnly)
    }

    @Test fun cancellingTheCollector_releasesTheRecognizer() {
        val job = startListening()
        val shadow = recognizer()
        job.cancel()
        idle()
        assertThat(shadow.isDestroyed).isTrue()
    }
}
