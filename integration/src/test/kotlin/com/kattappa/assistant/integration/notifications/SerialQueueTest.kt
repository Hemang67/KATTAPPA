package com.kattappa.assistant.integration.notifications

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SerialQueueTest {
    @Test fun jobsRunOneAtATime_inTheOrderTheyWereSubmitted_evenWhenAnEarlierOneSuspends() = runTest {
        val queue = SerialQueue(backgroundScope)
        val log = mutableListOf<String>()
        val firstMayFinish = CompletableDeferred<Unit>()
        queue.submit {
            log += "post:start"
            firstMayFinish.await() // e.g. waiting on the gate's DataStore read
            log += "post:end"
        }
        queue.submit { log += "remove" } // a quick cancel right after: must not overtake the post
        runCurrent()
        assertThat(log).containsExactly("post:start")
        firstMayFinish.complete(Unit)
        runCurrent()
        assertThat(log).containsExactly("post:start", "post:end", "remove").inOrder()
    }

    @Test fun aFailingJob_doesNotStopTheJobsAfterIt() = runTest {
        val queue = SerialQueue(backgroundScope)
        val log = mutableListOf<String>()
        queue.submit { error("boom") }
        queue.submit { log += "next" }
        runCurrent()
        assertThat(log).containsExactly("next")
    }
}
