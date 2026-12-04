package com.kattappa.assistant.feature.launcher

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.designsystem.theme.KattappaTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xxhdpi")
class HomeLayoutTest {
    @get:Rule val compose = createComposeRule()

    /** The theme animates forever, so the tests run with animations off: it draws one still frame and Compose can go idle. */
    @Before fun animationsOff() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        android.provider.Settings.Global.putFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    }

    private val state = HomeUiState(coreState = CoreState.Idle)

    private fun screen(
        state: HomeUiState = this.state,
        onListen: () -> Unit = {},
        onOpenList: () -> Unit = {},
    ) = compose.setContent {
        KattappaTheme { HomeScreen(state, onOwnerListen = onListen, onTypedSubmit = {}, onTypingDismiss = {}, onOpenAppList = onOpenList) }
    }

    // ---- Home only ever shows what was said and what KATTAPPA answered

    @Test fun home_withNothingSaid_hasNoTextAndNoLabels_inAnyState() {
        var current by androidx.compose.runtime.mutableStateOf(CoreState.Idle)
        compose.setContent { KattappaTheme { HomeScreen(state.copy(coreState = current, attention = current == CoreState.Attention), {}, {}, {}) } }
        for (core in CoreState.entries) {
            current = core
            compose.waitForIdle()
            compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).assertCountEquals(0)
            compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)).assertCountEquals(0)
        }
    }

    @Test fun home_showsWhatWasSaidAndTheReply_andNothingElse() {
        compose.setContent {
            KattappaTheme { HomeScreen(state.copy(userLine = "call papa", replyLine = "Calling Papa."), {}, {}, {}) }
        }
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).assertCountEquals(2)
        compose.onNodeWithText("call papa").assertExists()
        compose.onNodeWithText("Calling Papa.").assertExists()
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)).assertCountEquals(0)
    }

    @Test fun aBlankLine_isNotDrawn() {
        compose.setContent { KattappaTheme { HomeScreen(state.copy(userLine = "  ", replyLine = ""), {}, {}, {}) } }
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).assertCountEquals(0)
    }

    @Test fun theWords_sitBelowTheRing_andClearOfTheScreenBottom() {
        compose.setContent {
            KattappaTheme { HomeScreen(state.copy(userLine = "call papa", replyLine = "Calling Papa."), {}, {}, {}) }
        }
        val root = compose.onRoot().getBoundsInRoot()
        for (text in listOf("call papa", "Calling Papa.")) {
            val b = compose.onNodeWithText(text).getBoundsInRoot()
            assertThat(b.top.value).isAtLeast(root.bottom.value * 0.66f)
            assertThat(b.bottom.value).isAtMost(root.bottom.value * 0.9f)
        }
    }

    /** A briefing or a read-out message is several sentences: it is all there, scrolling in its own area. */
    @Test fun aLongReply_isNotCutOff_itScrollsInsideItsArea() {
        // One sentence per line: the test font has almost no width, so it would not wrap by itself.
        val long = List(20) { "Sentence number $it of the briefing." }.joinToString(10.toChar().toString())
        compose.setContent { KattappaTheme { HomeScreen(state.copy(replyLine = long), {}, {}, {}) } }
        val area = compose.onNodeWithTag("spokenWords")
        assertThat(area.fetchSemanticsNode().config.contains(SemanticsProperties.VerticalScrollAxisRange)).isTrue()
        val range = area.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        assertThat(range.maxValue()).isGreaterThan(0f)
        val root = compose.onRoot().getBoundsInRoot()
        assertThat(area.getBoundsInRoot().bottom.value).isAtMost(root.bottom.value * 0.9f)
    }

    // ---- listening by hand: one tap on the core

    @Test fun aTapOnTheCore_listens_once() {
        var listened = 0
        screen(onListen = { listened++ })
        compose.onNodeWithTag("coreZone").performClick()
        assertThat(listened).isEqualTo(1)
    }

    @Test fun aTapOutsideTheCore_doesNothing() {
        var listened = 0
        screen(onListen = { listened++ })
        compose.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.5f, height * 0.05f)) }
        assertThat(listened).isEqualTo(0)
    }

    @Test fun theCoreZoneHasNoLabelAndNoClickAction() {
        screen()
        val config = compose.onNodeWithTag("coreZone").fetchSemanticsNode().config
        assertThat(config.contains(SemanticsProperties.ContentDescription)).isFalse()
        assertThat(config.contains(SemanticsProperties.Text)).isFalse()
        assertThat(config.contains(SemanticsActions.OnClick)).isFalse()
        assertThat(config.contains(SemanticsActions.OnLongClick)).isFalse()
    }

    @Test fun theCoreZone_isCentred_andRound_onAPhoneWidthScreen() {
        screen()
        val root = compose.onRoot().getBoundsInRoot()
        val zone = compose.onNodeWithTag("coreZone").getBoundsInRoot()
        assertThat((zone.left + zone.right).value / 2).isWithin(2f).of((root.right - root.left).value / 2)
        assertThat((zone.right - zone.left).value).isWithin(1f).of((zone.bottom - zone.top).value)
    }

    // ---- the app list: two fingers swipe up (nothing on screen mentions it)

    private fun twoFingers(
        from: androidx.compose.ui.geometry.Offset.() -> Pair<androidx.compose.ui.geometry.Offset, androidx.compose.ui.geometry.Offset>,
        by: androidx.compose.ui.geometry.Offset,
        steps: Int = 8,
    ) {
        compose.onRoot().performTouchInput {
            val start = androidx.compose.ui.geometry.Offset(width * 0.5f, height * 0.75f)
            val (a, b) = start.from()
            down(0, a)
            down(1, b)
            repeat(steps) {
                moveTo(0, a + by * ((it + 1f) / steps))
                moveTo(1, b + by * ((it + 1f) / steps))
                advanceEventTime(16)
            }
            up(0)
            up(1)
        }
    }

    private val apart: androidx.compose.ui.geometry.Offset.() -> Pair<androidx.compose.ui.geometry.Offset, androidx.compose.ui.geometry.Offset> =
        { (this + androidx.compose.ui.geometry.Offset(-120f, 0f)) to (this + androidx.compose.ui.geometry.Offset(120f, 0f)) }

    @Test fun twoFingersSwipingUp_openTheAppList_once() {
        var opened = 0
        screen(onOpenList = { opened++ })
        twoFingers(apart, androidx.compose.ui.geometry.Offset(0f, -900f))
        assertThat(opened).isEqualTo(1)
    }

    @Test fun twoFingersSwipingUp_overTheCore_stillOpenThem_andDoNotListen() {
        var opened = 0
        var listened = 0
        screen(onListen = { listened++ }, onOpenList = { opened++ })
        compose.onRoot().performTouchInput {
            val c = center + androidx.compose.ui.geometry.Offset(0f, -height * 0.06f)
            down(0, c + androidx.compose.ui.geometry.Offset(-60f, 0f))
            down(1, c + androidx.compose.ui.geometry.Offset(60f, 0f))
            repeat(8) {
                moveBy(0, androidx.compose.ui.geometry.Offset(0f, -110f))
                moveBy(1, androidx.compose.ui.geometry.Offset(0f, -110f))
                advanceEventTime(16)
            }
            up(0)
            up(1)
        }
        assertThat(opened).isEqualTo(1)
        assertThat(listened).isEqualTo(0)
    }

    @Test fun oneFingerSwipingUp_doesNothing() {
        var opened = 0
        screen(onOpenList = { opened++ })
        compose.onRoot().performTouchInput { swipeUp() }
        assertThat(opened).isEqualTo(0)
    }

    @Test fun twoFingersSwipingDown_doNothing() {
        var opened = 0
        screen(onOpenList = { opened++ })
        twoFingers(apart, androidx.compose.ui.geometry.Offset(0f, 700f))
        assertThat(opened).isEqualTo(0)
    }

    @Test fun twoFingersSwipingSideways_doNothing() {
        var opened = 0
        screen(onOpenList = { opened++ })
        twoFingers(apart, androidx.compose.ui.geometry.Offset(700f, 0f))
        assertThat(opened).isEqualTo(0)
    }

    @Test fun twoFingersMovingOnlyALittle_doNothing() {
        var opened = 0
        screen(onOpenList = { opened++ })
        twoFingers(apart, androidx.compose.ui.geometry.Offset(0f, -60f))
        assertThat(opened).isEqualTo(0)
    }

    @Test fun twoFingersMovingInOppositeDirections_doNothing() {
        var opened = 0
        screen(onOpenList = { opened++ })
        compose.onRoot().performTouchInput {
            val c = center
            down(0, c + androidx.compose.ui.geometry.Offset(-120f, 0f))
            down(1, c + androidx.compose.ui.geometry.Offset(120f, 0f))
            repeat(8) {
                moveBy(0, androidx.compose.ui.geometry.Offset(0f, -110f))
                moveBy(1, androidx.compose.ui.geometry.Offset(0f, 110f))
                advanceEventTime(16)
            }
            up(0)
            up(1)
        }
        assertThat(opened).isEqualTo(0)
    }

    @Test fun tappingThreeTimesAnywhere_opensNothing() {
        var opened = 0
        screen(onOpenList = { opened++ })
        repeat(3) { compose.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.5f, height * 0.95f)) } }
        repeat(3) { compose.onNodeWithTag("coreZone").performClick() }
        assertThat(opened).isEqualTo(0)
    }

    @Test fun thereIsNoLabelledZoneAnywhere_soNothingAnnouncesTheGesture() {
        screen()
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).assertCountEquals(0)
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)).assertCountEquals(0)
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).assertCountEquals(0)
    }
}
