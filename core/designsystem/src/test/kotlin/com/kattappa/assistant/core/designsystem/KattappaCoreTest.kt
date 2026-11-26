package com.kattappa.assistant.core.designsystem

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.designsystem.component.KattappaCore
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.designsystem.theme.KattappaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KattappaCoreTest {
    @get:Rule val compose = createComposeRule()

    private var taps = 0
    private var longPresses = 0

    private fun show(state: CoreState) = compose.setContent {
        KattappaTheme {
            KattappaCore(state = state, level = 0f, onTap = { taps++ }, onLongPress = { longPresses++ })
        }
    }

    @Test fun tap_callsOnTapOnce() {
        show(CoreState.Idle)
        compose.onNodeWithContentDescription("KATTAPPA core").performClick()
        assertThat(taps).isEqualTo(1)
        assertThat(longPresses).isEqualTo(0)
    }

    @Test fun longPress_callsOnLongPressOnce() {
        show(CoreState.Idle)
        compose.onNodeWithContentDescription("KATTAPPA core").performTouchInput { longClick() }
        assertThat(longPresses).isEqualTo(1)
        assertThat(taps).isEqualTo(0)
    }

    @Test fun stateDescription_namesTheState() {
        show(CoreState.Listening)
        compose.onNodeWithContentDescription("KATTAPPA core")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Listening"))
    }
}
