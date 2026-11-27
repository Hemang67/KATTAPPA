package com.kattappa.assistant.domain

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.AppLanguage.ENGLISH
import com.kattappa.assistant.core.common.AppLanguage.GUJARATI
import com.kattappa.assistant.core.common.AppLanguage.HINDI
import kotlinx.coroutines.test.runTest
import org.junit.Test

class EchoAssistantEngineTest {
    private val engine = EchoAssistantEngine()
    private val openSettings = EngineReply("", AssistantAction.OpenSettings)

    private fun said(text: String, language: AppLanguage) = Utterance(listOf(text), language)

    @Test fun blankInput_isIgnored() = runTest {
        assertThat(engine.handle(said("  ", ENGLISH))).isNull()
        assertThat(engine.handle(said("", ENGLISH))).isNull()
        assertThat(engine.handle(Utterance(emptyList(), ENGLISH))).isNull()
    }

    @Test fun openSettings_english() = runTest {
        assertThat(engine.handle(said("open settings", ENGLISH))).isEqualTo(openSettings)
    }

    @Test fun settingsWord_anyLanguage_trimmedAndCaseInsensitive() = runTest {
        assertThat(engine.handle(said(" Settings ", ENGLISH))).isEqualTo(openSettings)
        assertThat(engine.handle(said("सेटिंग्स", HINDI))!!.action).isEqualTo(AssistantAction.OpenSettings)
        assertThat(engine.handle(said("સેટિંગ્સ", GUJARATI))!!.action).isEqualTo(AssistantAction.OpenSettings)
    }

    @Test fun firstNonBlankAlternative_isUsed() = runTest {
        assertThat(engine.handle(Utterance(listOf(" ", "settings"), ENGLISH))).isEqualTo(openSettings)
    }

    @Test fun anythingElse_isEchoed() = runTest {
        val reply = engine.handle(said("call papa", ENGLISH))!!
        assertThat(reply.text).isEqualTo(Phrases.heard("call papa", ENGLISH))
        assertThat(reply.action).isEqualTo(AssistantAction.None)
    }

    @Test fun hindi_echoIsInHindi() = runTest {
        assertThat(engine.handle(said("call papa", HINDI))!!.text).isEqualTo(Phrases.heard("call papa", HINDI))
    }

    @Test fun describeSettings_answersInTheLanguage() {
        assertThat(engine.describe(AssistantAction.OpenSettings, ActionResult.Done, GUJARATI))
            .isEqualTo(EngineReply(Phrases.openingSettings(GUJARATI)))
        assertThat(engine.describe(AssistantAction.None, ActionResult.Done, ENGLISH)).isEqualTo(EngineReply(""))
    }

    @Test fun longInput_quoteIsCutTo120CharsWithEllipsis() = runTest {
        val reply = engine.handle(said("a".repeat(600), ENGLISH))!!.text
        assertThat(reply).isEqualTo(Phrases.heard("a".repeat(120) + "…", ENGLISH))
    }
}
