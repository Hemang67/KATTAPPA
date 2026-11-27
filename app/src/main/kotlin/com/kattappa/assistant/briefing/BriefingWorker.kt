package com.kattappa.assistant.briefing

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.FeatureGate
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/**
 * Runs at the briefing time. If the feature is no longer enabled (switched off, or its permission gone) it does
 * nothing and does not schedule itself again. Otherwise it posts one greeting and queues tomorrow's job. It
 * never builds, keeps or sends the briefing: that happens only when the owner opens or asks for it.
 */
@HiltWorker
class BriefingWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val gate: FeatureGate,
    private val settings: SettingsRepository,
    private val notice: BriefingNotice,
    private val scheduler: BriefingScheduler,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!gate.isEnabled(AssistantFeature.Briefing)) return Result.success()
        val s = settings.settings.first()
        notice.postReady(s.language)
        scheduler.schedule(s.briefingMinutes, SchedulePolicy.Append)
        return Result.success()
    }
}
