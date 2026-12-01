package com.kattappa.assistant.feature.settings

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.SpeechAvailability
import org.junit.Test

/** Home shows no words, so Settings is where the owner reads exactly what needs fixing. */
class SettingsStatusTest {
    private fun speech(availability: SpeechAvailability, consent: Boolean = false) =
        listOf(LanguageSpeech(AppLanguage.ENGLISH, availability, consent))

    private fun status(
        home: Boolean = true,
        mic: Boolean = true,
        speech: List<LanguageSpeech> = speech(SpeechAvailability.InstalledOffline),
    ) = settingsStatus(home, mic, speech)

    @Test fun everythingFine_listsNothing() {
        assertThat(status()).isEmpty()
    }

    @Test fun notTheHomeApp() {
        assertThat(status(home = false)).containsExactly(StatusItem.HomeApp)
    }

    @Test fun microphoneMissing() {
        assertThat(status(mic = false)).containsExactly(StatusItem.Microphone)
    }

    @Test fun offlineSpeechDataCanBeDownloaded() {
        assertThat(status(speech = speech(SpeechAvailability.DownloadableOffline))).containsExactly(StatusItem.SpeechData)
    }

    @Test fun onlineOnly_withoutConsent_asksForConsent() {
        assertThat(status(speech = speech(SpeechAvailability.OnlineOnly, consent = false))).containsExactly(StatusItem.OnlineConsent)
    }

    @Test fun onlineOnly_withConsent_isFine() {
        assertThat(status(speech = speech(SpeechAvailability.OnlineOnly, consent = true))).isEmpty()
    }

    @Test fun androidThatCannotTell_doesNotNag() {
        assertThat(status(speech = speech(SpeechAvailability.Unknown))).isEmpty()
    }

    @Test fun stillChecking_doesNotNag() {
        assertThat(status(speech = emptyList())).isEmpty()
    }

    @Test fun severalProblems_areListedOnce_inTheEnumsOrder() {
        assertThat(status(home = false, mic = false, speech = speech(SpeechAvailability.DownloadableOffline)))
            .containsExactly(StatusItem.HomeApp, StatusItem.Microphone, StatusItem.SpeechData).inOrder()
    }
}
