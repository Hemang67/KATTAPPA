package com.kattappa.assistant.briefing

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.kattappa.assistant.domain.feature.TimeSource
import com.kattappa.assistant.domain.feature.nextBriefingTime
import java.time.Duration
import java.util.concurrent.TimeUnit

internal const val BRIEFING_WORK_NAME = "kattappa-briefing"

/** Where the briefing job is actually queued; a seam so the timing can be tested without WorkManager. */
interface BriefingWork {
    fun enqueue(delayMillis: Long)
    fun cancel()
}

/** One unique one-time job. WorkManager may run it a few minutes late; that is fine for a morning greeting. */
class WorkManagerBriefingWork(private val context: Context) : BriefingWork {
    override fun enqueue(delayMillis: Long) {
        val request = OneTimeWorkRequestBuilder<BriefingWorker>().setInitialDelay(delayMillis, TimeUnit.MILLISECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork(BRIEFING_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    override fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(BRIEFING_WORK_NAME)
    }
}

/**
 * Schedules the "your briefing is ready" notification, and only while the Morning briefing switch is on. The
 * job is cancelled the moment the switch goes off, and the job itself re-checks before it posts anything.
 */
class BriefingScheduler(private val work: BriefingWork, private val time: TimeSource) {
    fun schedule(minutesOfDay: Int) {
        val now = time.now()
        work.enqueue(Duration.between(now, nextBriefingTime(now, minutesOfDay)).toMillis())
    }

    fun cancel() = work.cancel()
}
