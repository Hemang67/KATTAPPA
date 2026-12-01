package com.kattappa.assistant.feature.onboarding

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.data.AssistantSettings
import com.kattappa.assistant.core.data.InMemorySettingsRepository
import com.kattappa.assistant.core.testing.FakeSpeechToTextEngine
import com.kattappa.assistant.core.testing.FakeTextToSpeechEngine
import com.kattappa.assistant.core.testing.Spoken
import com.kattappa.assistant.domain.Phrases
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.integration.system.SystemStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private var settings = InMemorySettingsRepository()
    private var status = SystemStatus(isDefaultHome = false, microphoneGranted = false, notificationsGranted = true, canInstallPackages = false)
    private val stt = FakeSpeechToTextEngine(availabilityOf = { SpeechAvailability.DownloadableOffline })
    private val tts = FakeTextToSpeechEngine()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = OnboardingViewModel(settings, { status }, stt, tts)

    private fun OnboardingViewModel.goTo(step: OnboardingStep) {
        while (state.value.step != step) next()
    }

    @Test fun stepOrder() = assertThat(OnboardingStep.entries).containsExactly(
        OnboardingStep.Language, OnboardingStep.Microphone, OnboardingStep.Speech, OnboardingStep.Voice,
        OnboardingStep.Contacts, OnboardingStep.Extras, OnboardingStep.Notifications, OnboardingStep.HomeApp, OnboardingStep.Updates, OnboardingStep.Summary,
    ).inOrder()

    @Test fun stepsRunInEnumOrder_andStopAtSummary() = runTest(dispatcher) {
        val vm = viewModel()
        val seen = mutableListOf(vm.state.value.step)
        repeat(OnboardingStep.entries.size - 1) {
            vm.next()
            seen += vm.state.value.step
        }
        assertThat(seen).containsExactlyElementsIn(OnboardingStep.entries).inOrder()
        vm.next()
        assertThat(vm.state.value.step).isEqualTo(OnboardingStep.Summary)
    }

    @Test fun skip_movesOnWithoutChangingSettings() = runTest(dispatcher) {
        val vm = viewModel()
        val before = settings.current
        vm.skip()
        assertThat(vm.state.value.step).isEqualTo(OnboardingStep.Microphone)
        assertThat(settings.current).isEqualTo(before)
    }

    @Test fun resume_afterGrant_marksStepSatisfied() = runTest(dispatcher) {
        val vm = viewModel()
        vm.goTo(OnboardingStep.Microphone)
        assertThat(vm.state.value.satisfied).isFalse()
        status = status.copy(microphoneGranted = true)
        vm.onResume()
        assertThat(vm.state.value.satisfied).isTrue()
    }

    @Test fun speechStep_notSatisfied_whileOnlyDownloadable() = runTest(dispatcher) {
        val vm = viewModel()
        vm.goTo(OnboardingStep.Speech)
        assertThat(vm.state.value.satisfied).isFalse()
        assertThat(vm.state.value.speechAvailability).isEqualTo(SpeechAvailability.DownloadableOffline)
    }

    @Test fun speechStep_satisfied_whenInstalled() = runTest(dispatcher) {
        stt.availabilityOf = { SpeechAvailability.InstalledOffline }
        val vm = viewModel()
        vm.goTo(OnboardingStep.Speech)
        assertThat(vm.state.value.satisfied).isTrue()
    }

    @Test fun speechStep_download_requestsThePack() = runTest(dispatcher) {
        val vm = viewModel()
        vm.goTo(OnboardingStep.Speech)
        vm.downloadSpeech()
        assertThat(stt.downloads).containsExactly(AppLanguage.ENGLISH)
    }

    @Test fun speechStep_consentSatisfies() = runTest(dispatcher) {
        stt.availabilityOf = { SpeechAvailability.OnlineOnly }
        settings = InMemorySettingsRepository(AssistantSettings(language = AppLanguage.ENGLISH))
        val vm = viewModel()
        vm.goTo(OnboardingStep.Speech)
        assertThat(vm.state.value.satisfied).isFalse()
        vm.allowOnlineSpeech()
        assertThat(settings.current.onlineSpeechConsent).containsExactly(AppLanguage.ENGLISH)
        assertThat(vm.state.value.satisfied).isTrue()
    }

    @Test fun voiceStep_preview_speaksSample() = runTest(dispatcher) {
        settings = InMemorySettingsRepository(AssistantSettings(language = AppLanguage.ENGLISH))
        val vm = viewModel()
        vm.goTo(OnboardingStep.Voice)
        vm.previewVoice()
        assertThat(tts.spoken).containsExactly(Spoken(Phrases.sample(AppLanguage.ENGLISH), AppLanguage.ENGLISH, null, 0.9f))
    }

    @Test fun finish_persistsCompleted() = runTest(dispatcher) {
        val vm = viewModel()
        vm.finish()
        assertThat(settings.current.onboardingCompleted).isTrue()
        assertThat(vm.finished.value).isTrue()
    }

    @Test fun back_fromLanguage_staysOnLanguage() = runTest(dispatcher) {
        val vm = viewModel()
        vm.back()
        assertThat(vm.state.value.step).isEqualTo(OnboardingStep.Language)
    }

    @Test fun back_returnsToPreviousStep() = runTest(dispatcher) {
        val vm = viewModel()
        vm.next()
        vm.next()
        vm.back()
        assertThat(vm.state.value.step).isEqualTo(OnboardingStep.Microphone)
    }

    @Test fun setLanguage_persists_andRechecksSpeech() = runTest(dispatcher) {
        stt.availabilityOf = { if (it == AppLanguage.ENGLISH) SpeechAvailability.OnlineOnly else SpeechAvailability.InstalledOffline }
        val vm = viewModel()
        vm.setLanguage(AppLanguage.ENGLISH)
        assertThat(settings.current.language).isEqualTo(AppLanguage.ENGLISH)
        assertThat(vm.state.value.language).isEqualTo(AppLanguage.ENGLISH)
        assertThat(vm.state.value.speechAvailability).isEqualTo(SpeechAvailability.OnlineOnly)
    }

    @Test fun summary_reflectsRealStatus_includingSpeech() = runTest(dispatcher) {
        val vm = viewModel()
        assertThat(vm.state.value.summary).containsExactly(
            "Microphone" to false,
            "Offline speech (English)" to false,
            "Contacts" to false,
            "Notifications" to true,
            "Home app" to false,
            "Install updates" to false,
        ).inOrder()
    }

    @Test fun extras_isNeverSatisfied_whateverIsGranted() {
        val everything = SystemStatus(isDefaultHome = true, microphoneGranted = true, notificationsGranted = true, canInstallPackages = true, contactsGranted = true, callPhoneGranted = true)
        assertThat(isSatisfied(OnboardingStep.Extras, everything, SpeechAvailability.InstalledOffline, true)).isFalse()
    }

    @Test fun extras_addsNoRowToTheSummary_andAsksForNothing() = runTest(dispatcher) {
        val vm = viewModel()
        vm.goTo(OnboardingStep.Extras)
        assertThat(vm.state.value.satisfied).isFalse()
        assertThat(vm.state.value.summary.map { it.first }).doesNotContain("Extras")
        assertThat(vm.state.value.summary).hasSize(6)
    }

    @Test fun isSatisfied_mapping() {
        val s = SystemStatus(isDefaultHome = true, microphoneGranted = true, notificationsGranted = false, canInstallPackages = true)
        fun sat(step: OnboardingStep, a: SpeechAvailability = SpeechAvailability.NotSupported, consent: Boolean = false) =
            isSatisfied(step, s, a, consent)
        assertThat(sat(OnboardingStep.Microphone)).isTrue()
        assertThat(sat(OnboardingStep.Notifications)).isFalse()
        assertThat(sat(OnboardingStep.HomeApp)).isTrue()
        assertThat(sat(OnboardingStep.Updates)).isTrue()
        assertThat(sat(OnboardingStep.Contacts)).isFalse()
        assertThat(isSatisfied(OnboardingStep.Contacts, s.copy(contactsGranted = true), SpeechAvailability.NotSupported, false)).isTrue()
        assertThat(sat(OnboardingStep.Language)).isFalse()
        assertThat(sat(OnboardingStep.Voice)).isFalse()
        assertThat(sat(OnboardingStep.Summary)).isFalse()
        assertThat(sat(OnboardingStep.Speech, SpeechAvailability.InstalledOffline)).isTrue()
        assertThat(sat(OnboardingStep.Speech, SpeechAvailability.Unknown)).isTrue()
        assertThat(sat(OnboardingStep.Speech, SpeechAvailability.OnlineOnly, consent = true)).isTrue()
        assertThat(sat(OnboardingStep.Speech, SpeechAvailability.DownloadableOffline)).isFalse()
    }
}
