package com.kattappa.assistant.voice.stt

import android.speech.SpeechRecognizer
import com.kattappa.assistant.domain.speech.SttError

/** Maps Android's SpeechRecognizer error codes to what KATTAPPA tells the owner. */
fun sttErrorOf(code: Int): SttError = when (code) {
    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SttError.NoSpeech
    SpeechRecognizer.ERROR_NO_MATCH -> SttError.NoMatch
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SttError.MicPermission
    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> SttError.LanguageUnavailable
    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> SttError.LanguageNotSupported
    SpeechRecognizer.ERROR_NETWORK,
    SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
    SpeechRecognizer.ERROR_SERVER,
    SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
    -> SttError.Network
    SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> SttError.Busy
    else -> SttError.Other
}
