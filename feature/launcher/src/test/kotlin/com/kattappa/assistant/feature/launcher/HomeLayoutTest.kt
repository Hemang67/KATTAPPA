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
        onFloor: () -> Unit = {},
    ) = compose.setContent {
        KattappaTheme { HomeScreen(state, onOwnerListen = onListen, onTypedSubmit = {}, onTypingDismiss = {}, onFloorTripleTap = onFloor) }
    }

    // ---- nothing on Home says anything

    @Test fun home_hasNoTextAndNoLabels_inAnyState() {
        var current by androidx.compose.runtime.mutableStateOf(CoreState.Idle)
        compose.setContent { KattappaTheme { HomeScreen(state.copy(coreState = current, attention = current == CoreState.Attention), {}, {}, {}) } }
        for (core in CoreState.entries) {
            current = core
            compose.waitForIdle()
            compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).assertCountEquals(0)
            compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)).assertCountEquals(0)
        }
    }

    // ---- the quiet gestures (nothing on screen mentions them)

    private fun hold(millis: Long) {
        compose.onNodeWithTag("coreZone").performTouchInput {
            down(center)
            advanceEventTime(millis)
            up()
        }
    }

    @Test fun holdingTheCore_listens_once() {
        var listened = 0
        screen(onListen = { listened++ })
        hold(1_100)
        assertThat(listened).isEqualTo(1)
    }

    @Test fun aShortTouchOrATap_doesNothing() {
        var listened = 0
        screen(onListen = { listened++ })
        hold(300)
        compose.onNodeWithTag("coreZone").performClick()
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

    private fun tapFloor(times: Int) {
        repeat(times) { compose.onNodeWithTag("floorZone").performClick() }
    }

    @Test fun threeQuickTapsAtTheBottom_triggerTheShortcut() {
        var fired = 0
        screen(onFloor = { fired++ })
        tapFloor(3)
        assertThat(fired).isEqualTo(1)
    }

    @Test fun oneOrTwoTaps_doNothing() {
        var fired = 0
        screen(onFloor = { fired++ })
        tapFloor(2)
        assertThat(fired).isEqualTo(0)
    }

    @Test fun theFloorZoneHasNoLabelAndNoClickAction_soNothingAnnouncesIt() {
        screen()
        val config = compose.onNodeWithTag("floorZone").fetchSemanticsNode().config
        assertThat(config.contains(SemanticsProperties.ContentDescription)).isFalse()
        assertThat(config.contains(SemanticsProperties.Text)).isFalse()
        assertThat(config.contains(SemanticsActions.OnClick)).isFalse()
    }

    @Test fun theFloorZone_isAtTheBottomOfTheScreen_belowTheCore() {
        screen()
        val zone = compose.onNodeWithTag("floorZone").getBoundsInRoot()
        val core = compose.onNodeWithTag("coreZone").getBoundsInRoot()
        val root = compose.onRoot().getBoundsInRoot()
        assertThat(zone.top.value).isGreaterThan(core.bottom.value)
        assertThat(zone.bottom.value).isAtMost(root.bottom.value + 1f)
        assertThat(zone.top.value).isAtLeast(root.bottom.value * 0.8f)
    }

    @Test fun tappingTheCoreThreeTimes_doesNotTriggerTheBottomShortcut() {
        var fired = 0
        screen(onFloor = { fired++ })
        repeat(3) { compose.onNodeWithTag("coreZone").performClick() }
        assertThat(fired).isEqualTo(0)
    }

    // ---- double-tap: lock the phone (nothing on screen mentions it)

    private fun withLock(onLock: () -> Unit) = compose.setContent {
        KattappaTheme { HomeScreen(state, onOwnerListen = {}, onTypedSubmit = {}, onTypingDismiss = {}, onDoubleTapLock = onLock) }
    }

    @Test fun doubleTapOnTheCore_locks_once() {
        var locks = 0
        withLock { locks++ }
        compose.onNodeWithTag("coreZone").performTouchInput { doubleClick() }
        assertThat(locks).isEqualTo(1)
    }

    @Test fun doubleTapOnTheOpenScreen_locks() {
        var locks = 0
        withLock { locks++ }
        compose.onRoot().performTouchInput { doubleClick(androidx.compose.ui.geometry.Offset(width * 0.5f, height * 0.12f)) }
        assertThat(locks).isEqualTo(1)
    }

    @Test fun doubleTapInTheBottomStrip_doesNotLock() {
        var locks = 0
        withLock { locks++ }
        compose.onNodeWithTag("floorZone").performTouchInput { doubleClick() }
        assertThat(locks).isEqualTo(0)
    }

    @Test fun aSingleTap_doesNotLock() {
        var locks = 0
        withLock { locks++ }
        compose.onNodeWithTag("coreZone").performClick()
        assertThat(locks).isEqualTo(0)
    }

    @Test fun holdingTheCore_doesNotLock() {
        var locks = 0
        withLock { locks++ }
        compose.onNodeWithTag("coreZone").performTouchInput {
            down(center)
            advanceEventTime(1_100)
            up()
        }
        assertThat(locks).isEqualTo(0)
    }

    @Test fun aSwipe_doesNotLock() {
        var locks = 0
        withLock { locks++ }
        compose.onRoot().performTouchInput { swipeUp() }
        assertThat(locks).isEqualTo(0)
    }

    @Test fun threeQuickTapsAtTheBottom_stillOnlyTheirOwnShortcut_neverLock() {
        var locks = 0
        var fired = 0
        compose.setContent {
            KattappaTheme { HomeScreen(state, onOwnerListen = {}, onTypedSubmit = {}, onTypingDismiss = {}, onFloorTripleTap = { fired++ }, onDoubleTapLock = { locks++ }) }
        }
        repeat(3) { compose.onNodeWithTag("floorZone").performClick() }
        assertThat(fired).isEqualTo(1)
        assertThat(locks).isEqualTo(0)
    }
}
