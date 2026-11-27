package com.kattappa.assistant.feature.launcher

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Something other than a tap asked Home to do: a notification tap (Briefing), the power button (Listen). */
enum class HomeRequest { Briefing, Listen }

/**
 * A one-way mailbox from the activity (which sees the intents) to Home. A request made before Home is showing
 * (a cold start from a notification) waits here until it is.
 */
@Singleton
class HomeLaunchRequests @Inject constructor() {
    private val channel = Channel<HomeRequest>(Channel.BUFFERED)
    val requests: Flow<HomeRequest> = channel.receiveAsFlow()

    fun request(request: HomeRequest) {
        channel.trySend(request)
    }
}
