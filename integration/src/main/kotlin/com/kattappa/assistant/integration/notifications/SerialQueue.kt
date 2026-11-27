package com.kattappa.assistant.integration.notifications

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Runs submitted jobs one at a time, in the order they were submitted, even when an earlier job suspends.
 * Notification callbacks arrive in order on Android's side; without this a quick "posted" then "removed"
 * could finish the other way round and leave a dismissed notification in memory.
 */
class SerialQueue(scope: CoroutineScope) {
    private val jobs = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        scope.launch {
            for (job in jobs) {
                try {
                    job()
                } catch (_: Exception) {
                    // One failed job must not stop the ones after it.
                }
            }
        }
    }

    fun submit(job: suspend () -> Unit) {
        jobs.trySend(job)
    }
}
