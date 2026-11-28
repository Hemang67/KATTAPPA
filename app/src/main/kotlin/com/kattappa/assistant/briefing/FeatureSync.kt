package com.kattappa.assistant.briefing

import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.FeatureGate
import com.kattappa.assistant.voice.wakeword.WakeWordRunner
import kotlinx.coroutines.flow.first

/**
 * Makes the background work match reality: the scheduled briefing job exists while the briefing is enabled
 * (switch on and its permission still granted), and the wake-word service runs while the wake word is enabled
 * (switch on, role, permissions and model all still there) **and KATTAPPA is on screen**. Run at start-up, when
 * the owner changes a switch or the time, and whenever Home or Settings comes back to the front (so a permission
 * granted again in Android's settings brings things back without a process restart).
 */
class FeatureSync(
    private val gate: FeatureGate,
    private val settings: SettingsRepository,
    private val scheduler: BriefingScheduler,
    private val wakeWord: WakeWordRunner,
) {
    /**
     * [replace] is true only when the owner just changed the switch or the time; otherwise a pending job is kept.
     * [visible] is true when KATTAPPA is on screen, the only time the microphone service may be started.
     */
    suspend fun sync(replace: Boolean, visible: Boolean = false) {
        syncBriefing(replace)
        syncWakeWord(visible)
    }

    suspend fun syncBriefing(replace: Boolean) {
        if (gate.isEnabled(AssistantFeature.Briefing)) {
            scheduler.schedule(settings.settings.first().briefingMinutes, if (replace) SchedulePolicy.Replace else SchedulePolicy.Keep)
        } else {
            scheduler.cancel()
        }
    }

    /** Starts the service only while enabled and visible; stops it the moment it is not enabled (visible or not). */
    suspend fun syncWakeWord(visible: Boolean) {
        if (gate.isEnabled(AssistantFeature.WakeWord)) {
            if (visible && !wakeWord.running) wakeWord.start()
        } else if (wakeWord.running) {
            wakeWord.stop()
        }
    }
}
