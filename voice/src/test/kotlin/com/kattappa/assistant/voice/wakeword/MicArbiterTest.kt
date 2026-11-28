package com.kattappa.assistant.voice.wakeword

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

private class FakeListener(private val releasesOnPause: Boolean = true) : PausableListener {
    override val state = MutableStateFlow<ListenerState>(ListenerState.Listening)
    var pauses = 0
    var resumes = 0

    override fun pause() {
        pauses++
        if (releasesOnPause) state.value = ListenerState.Paused(PauseReason.Conversation)
    }

    override fun resume() {
        resumes++
        state.value = ListenerState.Listening
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class MicArbiterTest {
    private val arbiter = MicArbiter()

    @Test fun pauseThenResume_resumesTheListener() = runTest {
        val l = FakeListener()
        arbiter.attach(l)
        arbiter.pause()
        assertThat(l.pauses).isEqualTo(1)
        arbiter.resume()
        assertThat(l.resumes).isEqualTo(1)
    }

    @Test fun pause_returnsOnlyOnceTheListenerHasLetGoOfTheMicrophone() = runTest {
        val l = FakeListener()
        arbiter.attach(l)
        arbiter.pause()
        assertThat(l.state.value).isInstanceOf(ListenerState.Paused::class.java)
    }

    @Test fun pause_doesNotWaitForeverForAStuckListener() = runTest {
        val l = FakeListener(releasesOnPause = false)
        arbiter.attach(l)
        arbiter.pause()
        assertThat(currentTime).isAtMost(MicArbiter.RELEASE_WAIT_MILLIS + 50)
    }

    @Test fun twoOverlappingPauses_resumeOnlyAfterBoth() = runTest {
        val l = FakeListener()
        arbiter.attach(l)
        arbiter.pause()
        arbiter.pause()
        arbiter.resume()
        assertThat(l.resumes).isEqualTo(0)
        arbiter.resume()
        assertThat(l.resumes).isEqualTo(1)
    }

    @Test fun resumeWithoutPause_isIgnored() = runTest {
        val l = FakeListener()
        arbiter.attach(l)
        arbiter.resume()
        assertThat(l.resumes).isEqualTo(0)
        arbiter.pause()
        arbiter.resume()
        arbiter.resume() // a stray extra resume
        assertThat(l.resumes).isEqualTo(1)
        arbiter.pause()
        assertThat(l.pauses).isEqualTo(2)
    }

    @Test fun attachWhilePaused_pausesTheNewListener() = runTest {
        arbiter.pause()
        val l = FakeListener()
        arbiter.attach(l)
        assertThat(l.pauses).isEqualTo(1)
        arbiter.resume()
        assertThat(l.resumes).isEqualTo(1)
    }

    @Test fun attachWhileFree_doesNotPause() = runTest {
        val l = FakeListener()
        arbiter.attach(l)
        assertThat(l.pauses).isEqualTo(0)
    }

    @Test fun pauseWithNoListener_isHarmless_andCountsSoALaterListenerStaysPaused() = runTest {
        arbiter.pause()
        arbiter.resume()
        val l = FakeListener()
        arbiter.attach(l)
        assertThat(l.pauses).isEqualTo(0)
    }

    @Test fun detach_thenResume_doesNotTouchTheOldListener() = runTest {
        val l = FakeListener()
        arbiter.attach(l)
        arbiter.pause()
        arbiter.attach(null)
        arbiter.resume()
        assertThat(l.resumes).isEqualTo(0)
    }

    @Test fun isHeld_reflectsTheCount() = runTest {
        assertThat(arbiter.held).isFalse()
        arbiter.pause()
        assertThat(arbiter.held).isTrue()
        arbiter.resume()
        assertThat(arbiter.held).isFalse()
    }

    @Test fun aPauseThatIsCancelledWhileWaiting_givesItsHoldBack() = runTest {
        val l = FakeListener(releasesOnPause = false)
        arbiter.attach(l)
        val job = launch { arbiter.pause() }
        runCurrent()
        job.cancel()
        advanceUntilIdle()
        assertThat(arbiter.held).isFalse()
        assertThat(l.resumes).isEqualTo(1) // the wake word is not left paused forever
    }
}
