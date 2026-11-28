package com.kattappa.assistant.voice.wakeword

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.feature.WakeWordPause
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Test

class PronunciationRulesTest {
    private val spellable: (String) -> Boolean = { true }

    @Test fun aShortTranscript_becomesASpelling() {
        assertThat(PronunciationRules.spellingFrom("cut a pa", "KATTAPPA", spellable)).isEqualTo("CUT A PA")
    }

    @Test fun whatTheModelCannotSpell_isRejected() {
        assertThat(PronunciationRules.spellingFrom("cut a pa", "KATTAPPA") { false }).isNull()
    }

    @Test fun blankOrNothingHeard_isRejected() {
        assertThat(PronunciationRules.spellingFrom("", "KATTAPPA", spellable)).isNull()
        assertThat(PronunciationRules.spellingFrom("   ", "KATTAPPA", spellable)).isNull()
    }

    @Test fun anythingThatIsNotLettersAndSpaces_isRejected() {
        assertThat(PronunciationRules.spellingFrom("call 911", "KATTAPPA", spellable)).isNull()
        assertThat(PronunciationRules.spellingFrom("hey, kattappa", "KATTAPPA", spellable)).isNull()
    }

    @Test fun aLongSentence_isRejected_itWasAConversationNotThePhrase() {
        assertThat(PronunciationRules.spellingFrom("i think that was about right today", "KATTAPPA", spellable)).isNull()
        // A one-word phrase may be heard as up to three words, a two-word phrase as up to four.
        assertThat(PronunciationRules.spellingFrom("cut a pa pa", "KATTAPPA", spellable)).isNull()
        assertThat(PronunciationRules.spellingFrom("hey cut a pa", "HEY KATTAPPA", spellable)).isEqualTo("HEY CUT A PA")
    }

    @Test fun whatIsAlreadyThePhrase_isNotLearnedAgain() {
        assertThat(PronunciationRules.spellingFrom("kattappa", "KATTAPPA", spellable)).isNull()
    }
}

class LearnedVariantsTest {
    @Test fun learnedSpellings_comeRightAfterThePhrase_andSurviveTheCap() {
        val variants = PhraseVariants.of("KATTAPPA", learned = listOf("cut a pa", "kut apa"))
        assertThat(variants.take(3)).containsExactly("KATTAPPA", "CUT A PA", "KUT APA").inOrder()
        assertThat(variants.size).isAtMost(12)
    }

    @Test fun learnedSpellings_forAPhraseWithoutBuiltIns_areAdded() {
        assertThat(PhraseVariants.of("OK JARVIS", learned = listOf("okay jarvis"))).contains("OKAY JARVIS")
    }

    @Test fun noLearnedSpellings_changesNothing() {
        assertThat(PhraseVariants.of("KATTAPPA", learned = emptyList())).isEqualTo(PhraseVariants.of("KATTAPPA"))
    }

    @Test fun learnedSpellingsOfOtherPhrases_areNotMixedIn() {
        val encoder = PhraseEncoder(
            UnigramTokenizer(listOf(SentencePiece("<blk>", 0f, SentencePiece.USER_DEFINED), SentencePiece("▁", -3f, SentencePiece.NORMAL), SentencePiece("A", -3f, SentencePiece.NORMAL), SentencePiece("B", -3f, SentencePiece.NORMAL))),
            setOf("▁", "A", "B"),
        )
        val encoded = encoder.encode("A", learned = listOf("B"))
        assertThat(encoded.map { it.first }.toSet()).containsExactly("A") // the label stays the phrase
        assertThat(encoded.size).isEqualTo(2)
    }
}

private class ScriptedSource(val ok: Boolean = true, val fail: Boolean = false) : AudioSource {
    var closed = false
    var reads = 0
    override val silenced = false
    override fun start() = ok
    override fun read(buffer: ShortArray): Int {
        if (fail) throw IllegalStateException("boom")
        reads++
        buffer.fill(1_000)
        return buffer.size
    }
    override fun close() {
        closed = true
    }
}

private class ScriptedTranscriber(var text: String = "cut a pa") : Transcriber {
    var heardSamples = 0
    var closed = false
    override fun transcribe(samples: FloatArray, sampleRate: Int): String {
        heardSamples = samples.size
        return text
    }
    override fun close() {
        closed = true
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class PronunciationTrainerTest {
    private val log = mutableListOf<String>()
    private val pause = object : WakeWordPause {
        override suspend fun pause() { log += "pause" }
        override fun resume() { log += "resume" }
    }
    private var source = ScriptedSource()
    private val transcriber = ScriptedTranscriber()
    private var modelThere = true
    private var transcriberFails = false

    private fun trainer() = PronunciationTrainer(
        sourceFactory = { source },
        transcriber = { if (transcriberFails) Result.failure(IllegalStateException("bad model")) else Result.success(transcriber) },
        canSpell = { _, _ -> true },
        pause = pause,
        modelPresent = { modelThere },
    )

    @Test fun hearsThreeSecondsOfAudio_pausingTheWakeWordAroundIt() = runTest {
        val result = trainer().hear("KATTAPPA")
        assertThat(result).isEqualTo(HearResult.Heard("cut a pa", "CUT A PA"))
        assertThat(transcriber.heardSamples).isEqualTo(PronunciationTrainer.RECORD_SAMPLES)
        assertThat(log).containsExactly("pause", "resume").inOrder()
        assertThat(source.closed).isTrue()
        assertThat(transcriber.closed).isTrue()
    }

    @Test fun noModel_isReported_andTheMicrophoneIsNeverTouched() = runTest {
        modelThere = false
        assertThat(trainer().hear("KATTAPPA")).isEqualTo(HearResult.NoModel)
        assertThat(log).isEmpty()
        assertThat(source.reads).isEqualTo(0)
    }

    @Test fun noMicrophone_isReported_andTheWakeWordIsResumed() = runTest {
        source = ScriptedSource(ok = false)
        assertThat(trainer().hear("KATTAPPA")).isEqualTo(HearResult.NoMicrophone)
        assertThat(log).containsExactly("pause", "resume").inOrder()
        assertThat(source.closed).isTrue()
    }

    @Test fun aBrokenModel_isReported_notACrash() = runTest {
        transcriberFails = true
        assertThat(trainer().hear("KATTAPPA")).isInstanceOf(HearResult.Failed::class.java)
        assertThat(log).containsExactly("pause", "resume").inOrder()
    }

    @Test fun aReadFailure_isReported_andEverythingIsReleased() = runTest {
        source = ScriptedSource(fail = true)
        assertThat(trainer().hear("KATTAPPA")).isInstanceOf(HearResult.Failed::class.java)
        assertThat(source.closed).isTrue()
        assertThat(transcriber.closed).isTrue()
        assertThat(log).containsExactly("pause", "resume").inOrder()
    }

    @Test fun whatWasHeardButIsNotUsable_isShown_withoutASpelling() = runTest {
        transcriber.text = "call 911"
        assertThat(trainer().hear("KATTAPPA")).isEqualTo(HearResult.Heard("call 911", null))
    }

    @Test fun cancelling_releasesTheMicrophone_andResumesTheWakeWord() = runTest {
        val job = launch { trainer().hear("KATTAPPA") }
        job.cancel(CancellationException("stop"))
        advanceUntilIdle()
        assertThat(log.count { it == "pause" }).isEqualTo(log.count { it == "resume" })
        assertThat(source.closed || source.reads == 0).isTrue()
    }
}
