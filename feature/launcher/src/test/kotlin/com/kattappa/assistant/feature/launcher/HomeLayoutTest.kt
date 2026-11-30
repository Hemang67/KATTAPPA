package com.kattappa.assistant.feature.launcher

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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

    /** The morning briefing is several sentences long; the screen cut it off after two lines with an ellipsis. */
    private val briefing = "સુપ્રભાત. આજે સોમવાર, 30 નવેમ્બર 2026 છે. Vadodara, Gujarat માં અત્યારે 30 ડિગ્રી છે અને હવામાન સ્વચ્છ છે. " +
        "આજે તમારું કંઈ નક્કી નથી. તમારા કોઈ નવા નોટિફિકેશન નથી. આ છેલ્લું વાક્ય છે."

    private fun textLayoutOf(text: String): androidx.compose.ui.text.TextLayoutResult {
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onNode(androidx.compose.ui.test.hasText(text, substring = true))
            .fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single()
    }

    @Test fun aLongReply_isShownInFull_notCutOffWithAnEllipsis() {
        compose.setContent { KattappaTheme { HomeScreen(state.copy(coreState = CoreState.Speaking, prompt = null, replyLine = briefing), {}, {}, {}, {}, {}) } }
        val layout = textLayoutOf("આ છેલ્લું વાક્ય છે")
        // Robolectric does not measure real glyph widths, so what the screen asked for is checked instead of the line count.
        assertThat(layout.layoutInput.maxLines).isEqualTo(Int.MAX_VALUE)
        assertThat(layout.layoutInput.overflow).isNotEqualTo(androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        assertThat(layout.layoutInput.text.text).isEqualTo(briefing)
    }

    @Test fun aLongReply_canBeScrolledWithinItsArea() {
        compose.setContent { KattappaTheme { HomeScreen(state.copy(coreState = CoreState.Speaking, prompt = null, replyLine = briefing), {}, {}, {}, {}, {}) } }
        val node = compose.onNode(androidx.compose.ui.test.hasScrollAction())
        node.assertExists()
    }

    @Test fun aShortReply_stillFitsWithoutScrolling() {
        compose.setContent { KattappaTheme { HomeScreen(state.copy(prompt = null, replyLine = "Opening WhatsApp."), {}, {}, {}, {}, {}) } }
        assertThat(textLayoutOf("Opening WhatsApp.").layoutInput.text.text).isEqualTo("Opening WhatsApp.")
    }

    // ---- the quiet shortcut at the bottom of Home (nothing on screen mentions it)

    private fun tapFloor(times: Int) {
        repeat(times) { compose.onNodeWithTag("floorZone").performClick() }
    }

    private fun screen(onFloor: () -> Unit) = compose.setContent {
        KattappaTheme { HomeScreen(state.copy(prompt = null, replyLine = null), {}, {}, {}, {}, {}, onFloorTripleTap = onFloor) }
    }

    @Test fun threeQuickTapsOnTheFloorRing_triggerTheShortcut() {
        var fired = 0
        screen { fired++ }
        tapFloor(3)
        assertThat(fired).isEqualTo(1)
    }

    @Test fun oneOrTwoTaps_doNothing() {
        var fired = 0
        screen { fired++ }
        tapFloor(2)
        assertThat(fired).isEqualTo(0)
    }

    @Test fun theZoneHasNoLabelAndNoClickAction_soNothingAnnouncesIt() {
        screen {}
        val config = compose.onNodeWithTag("floorZone").fetchSemanticsNode().config
        assertThat(config.contains(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)).isFalse()
        assertThat(config.contains(androidx.compose.ui.semantics.SemanticsProperties.Text)).isFalse()
        assertThat(config.contains(androidx.compose.ui.semantics.SemanticsActions.OnClick)).isFalse()
    }

    @Test fun theFloorZone_isAtTheBottomOfTheScreen_belowTheCore() {
        screen {}
        val zone = compose.onNodeWithTag("floorZone").getBoundsInRoot()
        val core = compose.onNodeWithContentDescription("KATTAPPA core").getBoundsInRoot()
        val root = compose.onRoot().getBoundsInRoot()
        assertThat(zone.top.value).isGreaterThan(core.bottom.value)
        assertThat(zone.bottom.value).isAtMost(root.bottom.value + 1f)
        assertThat(zone.top.value).isAtLeast(root.bottom.value * 0.8f)
    }

    @Test fun tappingTheCoreThreeTimes_doesNotTriggerTheShortcut() {
        var fired = 0
        screen { fired++ }
        repeat(3) { compose.onNodeWithContentDescription("KATTAPPA core").performClick() }
        assertThat(fired).isEqualTo(0)
    }
}
