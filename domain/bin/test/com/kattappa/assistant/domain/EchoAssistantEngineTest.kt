package com.kattappa.assistant.domain

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage.ENGLISH
import com.kattappa.assistant.core.common.AppLanguage.GUJARATI
import com.kattappa.assistant.core.common.AppLanguage.HINDI
import kotlinx.coroutines.test.runTest
import org.junit.Test

class EchoAssistantEngineTest {
    private val engine = EchoAssistantEngine()
    private val openSettings = AssistantReply("Opening settings.", AssistantAction.OpenSettings)

    @Test fun blankInput_isIgnored() = runTest {
        assertThat(engine.handle("  ", ENGLISH)).isNull()
        assertThat(engine.handle("", ENGLISH)).isNull()
    }

    @Test fun openSettings_english() = runTest {
        assertThat(engine.handle("open settings", ENGLISH)).isEqualTo(openSettings)
    }

    @Test fun settingsWord_anyLanguage_trimmedAndCaseInsensitive() = runTest {
        assertThat(engine.handle(" Settings ", ENGLISH)).isEqualTo(openSettings)
        assertThat(engine.handle("सेटिंग्स", HINDI)!!.action).isEqualTo(AssistantAction.OpenSettings)
        assertThat(engine.handle("સેટિંગ્સ", GUJARATI)!!.action).isEqualTo(AssistantAction.OpenSettings)
    }

    @Test fun anythingElse_isEchoedAndLabelledAsStub() = runTest {
        assertThat(engine.handle("call papa", ENGLISH)!!.text)
            .isEqualTo("I heard: \"call papa\". Understanding commands arrives in phase 3.")
        assertThat(engine.handle("call papa", ENGLISH)!!.action).isEqualTo(AssistantAction.None)
    }

    @Test fun hindi_echoIsInHindi() = runTest {
        assertThat(engine.handle("call papa", HINDI)!!.text).isEqualTo(Phrases.heard("call papa", HINDI))
    }

    @Test fun settings_inGujarati_answersInGujarati() = runTest {
        assertThat(engine.handle("settings", GUJARATI))
            .isEqualTo(AssistantReply(Phrases.openingSettings(GUJARATI), AssistantAction.OpenSettings))
    }

    @Test fun longInput_quoteIsCutTo120CharsWithEllipsis() = runTest {
        val reply = engine.handle("a".repeat(600), ENGLISH)!!.text
        assertThat(reply).isEqualTo("I heard: \"" + "a".repeat(120) + "…\". Understanding commands arrives in phase 3.")
    }
}
