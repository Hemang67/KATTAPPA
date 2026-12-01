package com.kattappa.assistant.wallpaper

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LiveWallpaperPolicyTest {
    @Test fun animates_whenVisible_andNothingSaysOtherwise() {
        assertThat(LiveWallpaperPolicy.shouldAnimate(visible = true, powerSave = false, animationsOff = false)).isTrue()
    }

    @Test fun stops_whenNotVisible_soAHiddenWallpaperCostsNothing() {
        assertThat(LiveWallpaperPolicy.shouldAnimate(visible = false, powerSave = false, animationsOff = false)).isFalse()
    }

    @Test fun draws_aStillFrame_inBatterySaver_orWhenAnimationsAreOff() {
        assertThat(LiveWallpaperPolicy.shouldAnimate(visible = true, powerSave = true, animationsOff = false)).isFalse()
        assertThat(LiveWallpaperPolicy.shouldAnimate(visible = true, powerSave = false, animationsOff = true)).isFalse()
    }

    @Test fun runsAtAboutThirtyFramesASecond() {
        assertThat(LiveWallpaperPolicy.FRAME_INTERVAL_NANOS).isAtLeast(30_000_000L)
        assertThat(LiveWallpaperPolicy.FRAME_INTERVAL_NANOS).isAtMost(36_000_000L)
    }

    @Test fun aFrameIsDueOnlyOnceTheIntervalHasPassed() {
        assertThat(LiveWallpaperPolicy.frameDue(lastFrameNanos = 0L, nowNanos = 5_000_000L)).isTrue() // the first frame
        assertThat(LiveWallpaperPolicy.frameDue(lastFrameNanos = 100_000_000L, nowNanos = 110_000_000L)).isFalse()
        assertThat(LiveWallpaperPolicy.frameDue(lastFrameNanos = 100_000_000L, nowNanos = 134_000_000L)).isTrue()
    }
}
