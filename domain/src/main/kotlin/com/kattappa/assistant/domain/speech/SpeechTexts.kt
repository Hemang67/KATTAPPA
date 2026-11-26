package com.kattappa.assistant.domain.speech

/** What the phone reports about recognising a language, in plain words (UI chrome is English). */
fun availabilityText(a: SpeechAvailability): String = when (a) {
    SpeechAvailability.InstalledOffline -> "Works offline"
    SpeechAvailability.DownloadableOffline -> "Offline pack available to download"
    SpeechAvailability.Downloading -> "Downloading offline pack…"
    SpeechAvailability.OnlineOnly -> "Needs Google's online recognition"
    SpeechAvailability.NotSupported -> "Not supported on this phone"
    SpeechAvailability.Unknown -> "Checked when you speak"
}
