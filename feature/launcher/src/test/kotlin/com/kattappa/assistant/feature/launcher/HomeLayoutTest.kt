package com.kattappa.assistant.feature.launcher

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.designsystem.theme.KattappaTheme
import com.kattappa.assistant.domain.conversation.ConversationPrompt
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Found on the emulator: the core + two waveforms were wider than a phone, pushing the core off-centre. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xxhdpi")
class HomeLayoutTest {
    @get:Rule val compose = createComposeRule()

    private val state = HomeUiState(
        coreState = CoreState.Attention,
        headline = "TAP TO SPEAK",
        hint = "Tap the core to speak",
        status = "READY TO ASSIST YOU",
        statusWarning = false,
        typing = false,
        userLine = null,
        replyLine = "This language isn't downloaded for offline use yet.",
        prompt = ConversationPrompt.Download(AppLanguage.ENGLISH),
    )

    @Test fun core_isCentred_andRound_onAPhoneWidthScreen() {
        compose.setContent { KattappaTheme { HomeScreen(state, {}, {}, {}, {}, {}) } }
        val root = compose.onRoot().getBoundsInRoot()
        val core = compose.onNodeWithContentDescription("KATTAPPA core").getBoundsInRoot()
        val coreCentre = (core.left + core.right).value / 2
        assertThat(coreCentre).isWithin(2f).of((root.right - root.left).value / 2)
        assertThat((core.right - core.left).value).isWithin(1f).of((core.bottom - core.top).value)
    }
}
