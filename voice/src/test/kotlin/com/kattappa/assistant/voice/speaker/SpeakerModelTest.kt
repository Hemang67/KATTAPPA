package com.kattappa.assistant.voice.speaker

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SpeakerModelTest {
    @Test fun specIsPinned() {
        val s = SpeakerModel.spec
        assertThat(s.url).startsWith("https://github.com/k2-fsa/sherpa-onnx/releases/download/")
        assertThat(s.url).endsWith(SpeakerModel.FILE)
        assertThat(s.sizeBytes).isGreaterThan(1_000_000L)
        assertThat(s.sha256).matches("[0-9a-f]{64}")
        assertThat(s.keep).containsExactly(SpeakerModel.FILE)
        assertThat(s.singleFile).isEqualTo(SpeakerModel.FILE)
    }

    @Test fun thresholdsAreOrdered_andCoverEveryStrictness() {
        val t = SpeakerModel.defaultThresholds
        assertThat(t.keys).containsExactlyElementsIn(Strictness.entries)
        assertThat(t.getValue(Strictness.Low)).isLessThan(t.getValue(Strictness.Medium))
        assertThat(t.getValue(Strictness.Medium)).isLessThan(t.getValue(Strictness.High))
        assertThat(t.values.all { it in 0f..1f }).isTrue()
    }
}
