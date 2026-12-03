package com.kattappa.assistant.feature.launcher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.designsystem.theme.KattappaTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The listening screen shows the same two lines as Home, and nothing else. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xxhdpi")
class OverlayScreenTest {
    @get:Rule val compose = createComposeRule()

    @Before fun animationsOff() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        android.provider.Settings.Global.putFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    }

    private fun texts() = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)

    @Test fun showsWhatWasSaidAndTheReply() {
        compose.setContent { KattappaTheme { OverlayScreen(OverlayUiState(userLine = "what time is it", replyLine = "It is ten past nine."), {}, {}) } }
        texts().assertCountEquals(2)
        compose.onNodeWithText("what time is it", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("It is ten past nine.", useUnmergedTree = true).assertExists()
    }

    @Test fun withNothingSaid_showsNoText() {
        compose.setContent { KattappaTheme { OverlayScreen(OverlayUiState(), {}, {}) } }
        texts().assertCountEquals(0)
    }

    // ---- when the voice was not recognised: one tap on the ring listens again

    @Test fun aTapOnTheCore_listensAgain_andDoesNotClose() {
        var taps = 0
        var closes = 0
        compose.setContent { KattappaTheme { OverlayScreen(OverlayUiState(), { taps++ }, { closes++ }) } }
        compose.onNodeWithTag("overlayCore", useUnmergedTree = true).performTouchInput { click() }
        compose.waitForIdle()
        assertThat(taps).isEqualTo(1)
        assertThat(closes).isEqualTo(0)
    }

    @Test fun aTapElsewhere_stillCloses() {
        var taps = 0
        var closes = 0
        compose.setContent { KattappaTheme { OverlayScreen(OverlayUiState(), { taps++ }, { closes++ }) } }
        compose.onRoot().performTouchInput { click(Offset(width * 0.5f, height * 0.08f)) }
        compose.waitForIdle()
        assertThat(taps).isEqualTo(0)
        assertThat(closes).isEqualTo(1)
    }
}
