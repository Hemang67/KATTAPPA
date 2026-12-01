package com.kattappa.assistant.feature.settings.phrasetest

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.data.AssistantSettings
import com.kattappa.assistant.core.data.InMemorySettingsRepository
import com.kattappa.assistant.core.testing.FakeSpeechToTextEngine
import com.kattappa.assistant.domain.speech.PhraseScore
import com.kattappa.assistant.domain.speech.PhraseTestSet
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.domain.speech.SttError
import com.kattappa.assistant.domain.speech.SttEvent
import com.kattappa.assistant.domain.speech.score
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class PhraseTestViewModelTest {
    @get:Rule val tmp = TemporaryFolder()
    private val dispatcher = UnconfinedTestDispatcher()
    private val stt = FakeSpeechToTextEngine()
    private var settings = InMemorySettingsRepository()
    private val written = mutableListOf<Pair<AppLanguage, PhraseScore>>()
    private val writer = object : PhraseResultWriter {
        override fun append(language: AppLanguage, score: PhraseScore) {
            written += language to score
        }
        override fun location(language: AppLanguage): String? = null
    }

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = PhraseTestViewModel(stt, settings, writer)

    @Test fun startsAtTheFirstPhraseOfTheSelectedLanguage() = runTest(dispatcher) {
        settings = InMemorySettingsRepository(AssistantSettings(language = AppLanguage.ENGLISH))
        val s = viewModel().state.value
        assertThat(s.language).isEqualTo(AppLanguage.ENGLISH)
        assertThat(s.index).isEqualTo(0)
        assertThat(s.total).isEqualTo(30)
        assertThat(s.phrase).isEqualTo(PhraseTestSet.en.first())
    }

    @Test fun listen_scores_writes_andNextAdvances() = runTest(dispatcher) {
        stt.script += listOf(SttEvent.Final(listOf("Open WhatsApp."), null))
        val vm = viewModel()
        vm.listen()
        assertThat(vm.state.value.lastScore!!.exact).isTrue()
        assertThat(written.single().second.expected).isEqualTo("open WhatsApp")
        assertThat(vm.state.value.summary.attempted).isEqualTo(1)
        assertThat(vm.state.value.summary.exact).isEqualTo(1)
        vm.next()
        assertThat(vm.state.value.index).isEqualTo(1)
        assertThat(vm.state.value.phrase).isEqualTo(PhraseTestSet.en[1])
        assertThat(vm.state.value.lastScore).isNull()
    }

    @Test fun recognitionError_isShown_nothingWritten() = runTest(dispatcher) {
        stt.script += listOf(SttEvent.Error(SttError.NoSpeech))
        val vm = viewModel()
        vm.listen()
        assertThat(vm.state.value.message).isEqualTo("No result (NoSpeech). Try again or skip.")
        assertThat(written).isEmpty()
        assertThat(vm.state.value.listening).isFalse()
    }

    @Test fun languageNotReady_explainsWhere_doesNotListen() = runTest(dispatcher) {
        stt.availabilityOf = { SpeechAvailability.OnlineOnly }
        val vm = viewModel()
        vm.listen()
        assertThat(vm.state.value.message).isEqualTo("Speech for English isn't ready. Open Settings › Speech & Privacy.")
        assertThat(stt.listenCalls).isEmpty()
    }

    @Test fun selectLanguage_restarts() = runTest(dispatcher) {
        stt.script += listOf(SttEvent.Final(listOf("open WhatsApp"), null))
        val vm = viewModel()
        vm.listen()
        vm.selectLanguage(AppLanguage.ENGLISH)
        assertThat(vm.state.value.index).isEqualTo(0)
        assertThat(vm.state.value.phrase).isEqualTo(PhraseTestSet.en.first())
        assertThat(vm.state.value.summary.attempted).isEqualTo(0)
    }

    @Test fun afterTheLastPhrase_theTestIsFinished() = runTest(dispatcher) {
        val vm = viewModel()
        repeat(30) { vm.skip() }
        assertThat(vm.state.value.phrase).isNull()
        assertThat(vm.state.value.index).isEqualTo(30)
    }

    @Test fun csvLine_quotesFieldsWithCommas() {
        val line = csvLine(score("call papa", listOf("call papa", "call, papa")))
        assertThat(line).isEqualTo("call papa,call papa,\"call, papa\",,true,1.000")
    }

    @Test fun csvWriter_writesHeaderOnceAndAppends() {
        val writer = CsvPhraseResultWriter(tmp.root)
        writer.append(AppLanguage.ENGLISH, score("हाँ", listOf("हां")))
        writer.append(AppLanguage.ENGLISH, score("नहीं", listOf("नहीं")))
        val file = java.io.File(writer.location(AppLanguage.ENGLISH)!!)
        assertThat(file.name).matches("""en-IN-\d{8}-\d{4}\.csv""")
        val lines = file.readLines()
        assertThat(lines.first()).isEqualTo("expected,heard_1,heard_2,heard_3,exact,similarity")
        assertThat(lines).hasSize(3)
    }
}
