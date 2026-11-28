package com.kattappa.assistant.feature.launcher

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Something other than a tap asked Home to do: a notification tap (Briefing), the wake word heard while Home is up (Listen). */
enum class HomeRequest { Briefing, Listen }

/**
 * A one-way mailbox from the activity (which sees the intents) to Home. A request made before Home is showing
 * (a cold start from a notification) waits here until it is. A [HomeRequest.Listen] only waits a few seconds: a
 * wake word heard while another screen was open must not open the microphone minutes later, by surprise.
 */
@Singleton
class HomeLaunchRequests @Inject constructor() {
    private class Pending(val request: HomeRequest, val at: Long)

    private val channel = Channel<Pending>(Channel.BUFFERED)

    /** Replaced in tests. */
    @Volatile var clock: () -> Long = System::currentTimeMillis

    val requests: Flow<HomeRequest> = channel.receiveAsFlow()
        .filter { it.request != HomeRequest.Listen || clock() - it.at <= LISTEN_TTL_MILLIS }
        .map { it.request }

    fun request(request: HomeRequest) {
        channel.trySend(Pending(request, clock()))
    }

    companion object {
        const val LISTEN_TTL_MILLIS = 5_000L
    }
}
