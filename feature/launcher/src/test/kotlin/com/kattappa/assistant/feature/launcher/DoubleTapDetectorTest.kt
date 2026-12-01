package com.kattappa.assistant.feature.launcher

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DoubleTapDetectorTest {
    private var now = 1_000L
    private val detector = DoubleTapDetector(clock = { now }, gapMillis = 350L)

    @Test fun twoQuickTaps_trigger_once() {
        assertThat(detector.onTap(inBottomStrip = false)).isFalse()
        now += 200
        assertThat(detector.onTap(inBottomStrip = false)).isTrue()
    }

    @Test fun afterATrigger_theCountStartsAgain() {
        detector.onTap(false)
        now += 100
        assertThat(detector.onTap(false)).isTrue()
        now += 100
        assertThat(detector.onTap(false)).isFalse()
        now += 100
        assertThat(detector.onTap(false)).isTrue()
    }

    @Test fun aSlowSecondTap_isTheFirstOfANewPair() {
        detector.onTap(false)
        now += 351
        assertThat(detector.onTap(false)).isFalse()
        now += 100
        assertThat(detector.onTap(false)).isTrue()
    }

    @Test fun aTapInTheBottomStrip_neverTriggers_andResetsTheCount() {
        assertThat(detector.onTap(false)).isFalse()
        now += 100
        assertThat(detector.onTap(true)).isFalse() // the strip tap in the middle of a pair
        now += 100
        assertThat(detector.onTap(false)).isFalse() // so this is a first tap again
    }

    @Test fun twoTapsInTheBottomStrip_doNotTrigger() {
        assertThat(detector.onTap(true)).isFalse()
        now += 100
        assertThat(detector.onTap(true)).isFalse()
    }

    @Test fun aClockThatJumpsBack_startsAgain() {
        detector.onTap(false)
        now -= 5_000
        assertThat(detector.onTap(false)).isFalse()
    }
}
