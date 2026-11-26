package com.kattappa.assistant.domain.speech

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage.GUJARATI
import com.kattappa.assistant.domain.speech.SpeechAvailability.Downloading
import com.kattappa.assistant.domain.speech.SpeechAvailability.DownloadableOffline
import com.kattappa.assistant.domain.speech.SpeechAvailability.InstalledOffline
import com.kattappa.assistant.domain.speech.SpeechAvailability.NotSupported
import com.kattappa.assistant.domain.speech.SpeechAvailability.OnlineOnly
import com.kattappa.assistant.domain.speech.SpeechAvailability.Unknown
import org.junit.Test

class SpeechRouteTest {
    private fun route(a: SpeechAvailability, onDevice: Boolean = true, consent: Boolean = false) =
        speechRoute(GUJARATI, a, onDevice, consent)

    @Test fun installed_isOnDevice() = assertThat(route(InstalledOffline)).isEqualTo(SpeechRoute.OnDevice)
    @Test fun unknownOnAndroid12_triesOnDevice() = assertThat(route(Unknown)).isEqualTo(SpeechRoute.OnDevice)
    @Test fun downloadable_asksToDownload_evenWithConsent() =
        assertThat(route(DownloadableOffline, consent = true)).isEqualTo(SpeechRoute.NeedsDownload(GUJARATI))
    @Test fun downloading_withoutConsent_waitsForDownload() =
        assertThat(route(Downloading)).isEqualTo(SpeechRoute.NeedsDownload(GUJARATI))
    @Test fun downloading_withConsent_usesOnlineMeanwhile() =
        assertThat(route(Downloading, consent = true)).isEqualTo(SpeechRoute.Online)
    @Test fun onlineOnly_withoutConsent_asks() =
        assertThat(route(OnlineOnly)).isEqualTo(SpeechRoute.NeedsOnlineConsent(GUJARATI))
    @Test fun onlineOnly_withConsent_isOnline() = assertThat(route(OnlineOnly, consent = true)).isEqualTo(SpeechRoute.Online)
    @Test fun notSupported_isUnavailable_evenWithConsent() =
        assertThat(route(NotSupported, consent = true)).isEqualTo(SpeechRoute.Unavailable)
    @Test fun noOnDeviceRecognizer_withoutConsent_asks() =
        assertThat(route(InstalledOffline, onDevice = false)).isEqualTo(SpeechRoute.NeedsOnlineConsent(GUJARATI))
    @Test fun noOnDeviceRecognizer_withConsent_isOnline() =
        assertThat(route(Unknown, onDevice = false, consent = true)).isEqualTo(SpeechRoute.Online)

    @Test fun level_bounds() {
        assertThat(levelFromRms(-2f)).isEqualTo(0f)
        assertThat(levelFromRms(10f)).isEqualTo(1f)
        assertThat(levelFromRms(4f)).isEqualTo(0.5f)
        assertThat(levelFromRms(-50f)).isEqualTo(0f)
        assertThat(levelFromRms(40f)).isEqualTo(1f)
    }
}
