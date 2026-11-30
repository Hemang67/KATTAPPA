package com.kattappa.assistant.feature.launcher

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TripleTapDetectorTest {
    private var now = 10_000L
    private val detector = TripleTapDetector(clock = { now })

    private fun tap(after: Long = 0): Boolean {
        now += after
        return detector.onTap()
    }

    @Test fun threeQuickTaps_triggerOnTheThird() {
        assertThat(tap()).isFalse()
        assertThat(tap(200)).isFalse()
        assertThat(tap(200)).isTrue()
    }

    @Test fun twoTaps_doNothing() {
        assertThat(tap()).isFalse()
        assertThat(tap(200)).isFalse()
    }

    @Test fun aSlowGap_startsTheCountAgain() {
        tap()
        tap(200)
        assertThat(tap(1_500)).isFalse() // too late: this is tap 1 of a new run
        assertThat(tap(200)).isFalse()
        assertThat(tap(200)).isTrue()
    }

    @Test fun afterATrigger_theNextTapStartsFresh_soItDoesNotFireAgainAtOnce() {
        tap()
        tap(100)
        assertThat(tap(100)).isTrue()
        assertThat(tap(100)).isFalse()
        assertThat(tap(100)).isFalse()
        assertThat(tap(100)).isTrue() // a second full triple
    }

    @Test fun theGapIsMeasuredBetweenTaps_notFromTheFirst() {
        tap()
        tap(500)
        assertThat(tap(500)).isTrue() // 1 s since the first tap, but never more than the gap between two
    }

    @Test fun aTapExactlyAtTheLimit_stillCounts_andOneMillisecondOverDoesNot() {
        tap()
        tap(TripleTapDetector.DEFAULT_GAP_MILLIS)
        assertThat(tap(TripleTapDetector.DEFAULT_GAP_MILLIS)).isTrue()
        tap()
        tap(100)
        assertThat(tap(TripleTapDetector.DEFAULT_GAP_MILLIS + 1)).isFalse()
    }

    @Test fun aClockThatGoesBackwards_neverTriggers() {
        tap()
        tap(100)
        assertThat(tap(-5_000)).isFalse()
    }
}
