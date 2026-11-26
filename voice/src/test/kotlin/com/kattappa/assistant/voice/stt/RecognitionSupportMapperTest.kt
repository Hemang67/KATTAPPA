package com.kattappa.assistant.voice.stt

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.SpeechAvailability
import org.junit.Test

class RecognitionSupportMapperTest {
    private fun of(
        installed: List<String> = emptyList(),
        supported: List<String> = emptyList(),
        pending: List<String> = emptyList(),
        online: List<String> = emptyList(),
    ) = availabilityOf("gu-IN", installed, supported, pending, online)

    @Test fun installed() =
        assertThat(of(installed = listOf("gu-IN"), supported = listOf("gu-IN"))).isEqualTo(SpeechAvailability.InstalledOffline)

    @Test fun pending() =
        assertThat(of(supported = listOf("gu-IN"), pending = listOf("gu-IN"))).isEqualTo(SpeechAvailability.Downloading)

    @Test fun downloadable() = assertThat(of(supported = listOf("gu-IN"))).isEqualTo(SpeechAvailability.DownloadableOffline)

    @Test fun onlineOnly() = assertThat(of(online = listOf("gu-IN"))).isEqualTo(SpeechAvailability.OnlineOnly)

    @Test fun notSupported() = assertThat(of(installed = listOf("en-US"))).isEqualTo(SpeechAvailability.NotSupported)

    @Test fun matchesOnLanguagePart_caseInsensitive() =
        assertThat(of(installed = listOf("GU"))).isEqualTo(SpeechAvailability.InstalledOffline)

    @Test fun requestedTagCaseDoesNotMatter() =
        assertThat(availabilityOf("HI-in", listOf("hi-IN"), emptyList(), emptyList(), emptyList()))
            .isEqualTo(SpeechAvailability.InstalledOffline)

    @Test fun languageOfTag_knownAndUnknown() {
        assertThat(languageOfTag("hi-IN")).isEqualTo(AppLanguage.HINDI)
        assertThat(languageOfTag("gu")).isEqualTo(AppLanguage.GUJARATI)
        assertThat(languageOfTag("en-US")).isEqualTo(AppLanguage.ENGLISH)
        assertThat(languageOfTag("fr-FR")).isNull()
        assertThat(languageOfTag(null)).isNull()
    }
}
