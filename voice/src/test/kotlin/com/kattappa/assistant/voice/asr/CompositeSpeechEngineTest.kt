package com.kattappa.assistant.voice.asr

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.domain.speech.SpeechToTextEngine
import com.kattappa.assistant.domain.speech.SttError
import com.kattappa.assistant.domain.speech.SttEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test

private class FakeEngine(
    val name: String,
    var available: Boolean = true,
    var onDevice: Boolean = true,
    var availability: SpeechAvailability = SpeechAvailability.InstalledOffline,
    var events: List<SttEvent> = listOf(SttEvent.Ready, SttEvent.Final(listOf(name), null)),
) : SpeechToTextEngine {
    var listens = 0
    var downloads = 0
    override fun isAvailable() = available
    override fun hasOnDeviceRecognizer() = onDevice
    override suspend fun availability(language: AppLanguage) = availability
    override fun requestOfflineDownload(language: AppLanguage) { downloads++ }
    override fun listen(language: AppLanguage, online: Boolean): Flow<SttEvent> { listens++; return flowOf(*events.toTypedArray()) }
}

class CompositeSpeechEngineTest {
    private val own = FakeEngine("own")
    private val phone = FakeEngine("phone", availability = SpeechAvailability.DownloadableOffline)
    private var on = true
    private var ready = true
    private fun engine() = CompositeSpeechEngine(own, phone, useOwn = { on }, ownReady = { ready })

    private suspend fun heard(e: CompositeSpeechEngine = engine()) =
        (e.listen(AppLanguage.ENGLISH, false).toList().last() as SttEvent.Final).alternatives.single()

    @Test fun withTheOwnEngineOnAndInstalled_itListens() = runTest {
        assertThat(heard()).isEqualTo("own")
        assertThat(phone.listens).isEqualTo(0)
    }

    @Test fun withTheSwitchOff_thePhonesEngineListens() = runTest {
        on = false
        assertThat(heard()).isEqualTo("phone")
        assertThat(own.listens).isEqualTo(0)
    }

    @Test fun switchedOnButNotInstalled_thePhonesEngineListens() = runTest {
        ready = false
        assertThat(heard()).isEqualTo("phone")
    }

    @Test fun ifTheOwnEngineCannotStart_thePhonesEngineTakesOverWithoutTheOwnerSeeingAnError() = runTest {
        own.events = listOf(SttEvent.Error(SttError.ServiceMissing))
        val events = engine().listen(AppLanguage.ENGLISH, false).toList()
        assertThat(events.filterIsInstance<SttEvent.Error>()).isEmpty()
        assertThat((events.last() as SttEvent.Final).alternatives).containsExactly("phone")
    }

    @Test fun otherOwnErrors_arePassedOn_notRetriedOnThePhone() = runTest {
        own.events = listOf(SttEvent.Ready, SttEvent.Error(SttError.NoSpeech))
        assertThat(engine().listen(AppLanguage.ENGLISH, false).toList().last()).isEqualTo(SttEvent.Error(SttError.NoSpeech))
        assertThat(phone.listens).isEqualTo(0)
    }

    @Test fun availability_followsTheEngineInUse() = runTest {
        assertThat(engine().availability(AppLanguage.ENGLISH)).isEqualTo(SpeechAvailability.InstalledOffline)
        on = false
        assertThat(engine().availability(AppLanguage.ENGLISH)).isEqualTo(SpeechAvailability.DownloadableOffline)
    }

    @Test fun isAvailable_withTheOwnEngineIsTrue_evenWithoutAPhoneRecogniser() {
        phone.available = false
        phone.onDevice = false
        val e = engine()
        assertThat(e.isAvailable()).isTrue()
        assertThat(e.hasOnDeviceRecognizer()).isTrue()
        on = false
        assertThat(e.isAvailable()).isFalse()
    }

    @Test fun offlineDownloadRequests_alwaysGoToThePhone() {
        engine().requestOfflineDownload(AppLanguage.ENGLISH)
        assertThat(phone.downloads).isEqualTo(1)
        assertThat(own.downloads).isEqualTo(0)
    }
}
