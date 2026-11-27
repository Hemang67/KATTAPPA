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

/**
 * What to do when a briefing job already exists.
 * [Keep]: leave it (used at start-up and on resume, so a process that starts just after the briefing time
 * cannot cancel today's pending run). [Replace]: the owner changed the time. [Append]: the running job queues
 * tomorrow's after itself (replacing would cancel the job that is running).
 */
enum class SchedulePolicy { Keep, Replace, Append }

/** Where the briefing job is actually queued; a seam so the timing can be tested without WorkManager. */
interface BriefingWork {
    fun enqueue(delayMillis: Long, policy: SchedulePolicy)
    fun cancel()
}

/** One unique one-time job. WorkManager may run it a few minutes late; that is fine for a morning greeting. */
class WorkManagerBriefingWork(private val context: Context) : BriefingWork {
    override fun enqueue(delayMillis: Long, policy: SchedulePolicy) {
        val request = OneTimeWorkRequestBuilder<BriefingWorker>().setInitialDelay(delayMillis, TimeUnit.MILLISECONDS).build()
        val existing = when (policy) {
            SchedulePolicy.Keep -> ExistingWorkPolicy.KEEP
            SchedulePolicy.Replace -> ExistingWorkPolicy.REPLACE
            SchedulePolicy.Append -> ExistingWorkPolicy.APPEND_OR_REPLACE
        }
        WorkManager.getInstance(context).enqueueUniqueWork(BRIEFING_WORK_NAME, existing, request)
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
    fun schedule(minutesOfDay: Int, policy: SchedulePolicy = SchedulePolicy.Replace) {
        val now = time.now()
        work.enqueue(Duration.between(now, nextBriefingTime(now, minutesOfDay)).toMillis(), policy)
    }

    fun cancel() = work.cancel()
}
