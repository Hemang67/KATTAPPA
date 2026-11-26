package com.kattappa.assistant.voice.stt

import android.speech.SpeechRecognizer
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.speech.SttError
import org.junit.Test

class RecognizerErrorsTest {
    @Test fun everyCodeMapsToTheRightError() {
        val expected = mapOf(
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT to SttError.NoSpeech,
            SpeechRecognizer.ERROR_NO_MATCH to SttError.NoMatch,
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS to SttError.MicPermission,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE to SttError.LanguageUnavailable,
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED to SttError.LanguageNotSupported,
            SpeechRecognizer.ERROR_NETWORK to SttError.Network,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT to SttError.Network,
            SpeechRecognizer.ERROR_SERVER to SttError.Network,
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED to SttError.Network,
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY to SttError.Busy,
            SpeechRecognizer.ERROR_TOO_MANY_REQUESTS to SttError.Busy,
            SpeechRecognizer.ERROR_CLIENT to SttError.Other,
            99 to SttError.Other,
        )
        expected.forEach { (code, error) -> assertThat(sttErrorOf(code)).isEqualTo(error) }
    }
}
