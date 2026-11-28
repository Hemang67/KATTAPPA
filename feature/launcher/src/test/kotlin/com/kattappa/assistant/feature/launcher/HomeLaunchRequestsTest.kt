package com.kattappa.assistant.feature.launcher

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Test

class HomeLaunchRequestsTest {
    private var now = 1_000L
    private val requests = HomeLaunchRequests().also { it.clock = { now } }

    @Test fun aFreshListenRequest_isDelivered() = runTest {
        requests.request(HomeRequest.Listen)
        now += 1_000
        assertThat(requests.requests.first()).isEqualTo(HomeRequest.Listen)
    }

    @Test fun aListenRequestThatWaitedTooLong_isDropped_soTheMicrophoneNeverOpensBySurprise() = runTest {
        requests.request(HomeRequest.Listen) // e.g. heard while Settings was open
        now += HomeLaunchRequests.LISTEN_TTL_MILLIS + 1
        requests.request(HomeRequest.Briefing)
        assertThat(requests.requests.first()).isEqualTo(HomeRequest.Briefing)
    }

    @Test fun aBriefingRequest_neverExpires() = runTest {
        requests.request(HomeRequest.Briefing)
        now += 10 * 60_000
        assertThat(withTimeoutOrNull(1_000) { requests.requests.first() }).isEqualTo(HomeRequest.Briefing)
    }
}
