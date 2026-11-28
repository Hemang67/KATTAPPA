package com.kattappa.assistant.voice.speaker

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AudioRingTest {
    @Test fun keepsOnlyTheLastCapacitySamples() {
        val ring = AudioRing(5)
        ring.append(floatArrayOf(1f, 2f, 3f))
        ring.append(floatArrayOf(4f, 5f, 6f, 7f))
        assertThat(ring.last(100).toList()).containsExactly(3f, 4f, 5f, 6f, 7f).inOrder()
    }

    @Test fun lastNReturnsOldestFirst() {
        val ring = AudioRing(10)
        ring.append(floatArrayOf(1f, 2f, 3f, 4f))
        assertThat(ring.last(2).toList()).containsExactly(3f, 4f).inOrder()
    }

    @Test fun lastMoreThanHeldReturnsWhatThereIs() {
        val ring = AudioRing(10)
        ring.append(floatArrayOf(1f, 2f))
        assertThat(ring.last(8).toList()).containsExactly(1f, 2f).inOrder()
    }

    @Test fun aChunkBiggerThanTheCapacity_keepsItsTail() {
        val ring = AudioRing(3)
        ring.append(floatArrayOf(1f, 2f, 3f, 4f, 5f))
        assertThat(ring.last(3).toList()).containsExactly(3f, 4f, 5f).inOrder()
    }

    @Test fun wrapsAroundManyTimes() {
        val ring = AudioRing(4)
        repeat(25) { ring.append(floatArrayOf(it.toFloat())) }
        assertThat(ring.last(4).toList()).containsExactly(21f, 22f, 23f, 24f).inOrder()
    }

    @Test fun clearEmpties() {
        val ring = AudioRing(4)
        ring.append(floatArrayOf(1f, 2f))
        ring.clear()
        assertThat(ring.last(4)).isEmpty()
    }

    @Test fun lastOfZeroOrLess_isEmpty() {
        val ring = AudioRing(4)
        ring.append(floatArrayOf(1f))
        assertThat(ring.last(0)).isEmpty()
        assertThat(ring.last(-3)).isEmpty()
    }
}
