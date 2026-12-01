package com.kattappa.assistant.voice.tts

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.VoiceOption
import org.junit.Test

class VoiceOptionsTest {
    private val voices = listOf(
        VoiceInfo("hi-in-x-hid-network", "hi-IN", networkRequired = true, notInstalled = false),
        VoiceInfo("hi-in-x-hie-local", "hi-IN", networkRequired = false, notInstalled = false),
        VoiceInfo("hi-in-x-hic-local", "hi-IN", networkRequired = false, notInstalled = true),
        VoiceInfo("en-us-x-sfg-local", "en-US", networkRequired = false, notInstalled = false),
        VoiceInfo("en-in-x-ene-local", "en-IN", networkRequired = false, notInstalled = false),
        VoiceInfo("gu-in-x-guf-local", "gu-IN", networkRequired = false, notInstalled = false),
    )

    @Test fun english_isIndianEnglishOnly() {
        assertThat(voiceOptions(voices, AppLanguage.ENGLISH).map { it.id }).containsExactly("en-in-x-ene-local")
    }

    @Test fun noVoices() = assertThat(voiceOptions(emptyList(), AppLanguage.ENGLISH)).isEmpty()
}
