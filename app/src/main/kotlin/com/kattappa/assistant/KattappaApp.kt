package com.kattappa.assistant

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.kattappa.assistant.briefing.BriefingScheduler
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.FeatureGate
import com.kattappa.assistant.integration.notifications.NotificationRecorder
import com.kattappa.assistant.updater.UpdateConfig
import com.kattappa.assistant.updater.cancelDailyUpdateCheck
import com.kattappa.assistant.updater.scheduleDailyUpdateCheck
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class KattappaApp : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var updateConfig: UpdateConfig
    @Inject lateinit var notificationRecorder: NotificationRecorder
    @Inject lateinit var briefingScheduler: BriefingScheduler
    @Inject lateinit var featureGate: FeatureGate

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        // The morning briefing job exists only while its switch is on and its permission is still granted.
        appScope.launch {
            settings.settings.map { it.briefingOn to it.briefingMinutes }.distinctUntilChanged().collect { (on, minutes) ->
                if (on && featureGate.isEnabled(AssistantFeature.Briefing)) briefingScheduler.schedule(minutes) else briefingScheduler.cancel()
            }
        }
        // Notification text is forgotten the moment the owner switches notification reading off.
        appScope.launch {
            settings.settings.map { it.notificationsOn }.distinctUntilChanged().collect { notificationRecorder.syncWithGate() }
        }
        // The daily update check follows the "Check every day" setting; no source configured → nothing scheduled.
        appScope.launch {
            settings.settings.map { it.updateAutoCheck }.distinctUntilChanged().collect { autoCheck ->
                if (autoCheck && updateConfig.isConfigured) {
                    scheduleDailyUpdateCheck(this@KattappaApp)
                } else {
                    cancelDailyUpdateCheck(this@KattappaApp)
                }
            }
        }
    }
}
