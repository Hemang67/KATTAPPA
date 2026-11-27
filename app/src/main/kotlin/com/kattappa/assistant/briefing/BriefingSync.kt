package com.kattappa.assistant.briefing

import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.FeatureGate
import kotlinx.coroutines.flow.first

/**
 * Makes the scheduled briefing job match reality: present while the briefing is enabled (switch on and its
 * permission still granted), absent otherwise. Run at start-up, when the owner changes the switch or the time,
 * and whenever Home or Settings comes back to the front (so a permission granted again in Android's settings
 * brings the job back without a process restart).
 */
class BriefingSync(
    private val gate: FeatureGate,
    private val settings: SettingsRepository,
    private val scheduler: BriefingScheduler,
) {
    /** [replace] is true only when the owner just changed the switch or the time; otherwise a pending job is kept. */
    suspend fun sync(replace: Boolean) {
        if (gate.isEnabled(AssistantFeature.Briefing)) {
            scheduler.schedule(settings.settings.first().briefingMinutes, if (replace) SchedulePolicy.Replace else SchedulePolicy.Keep)
        } else {
            scheduler.cancel()
        }
    }
}
