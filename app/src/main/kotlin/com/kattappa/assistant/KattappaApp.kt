package com.kattappa.assistant

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.kattappa.assistant.briefing.BriefingSync
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.integration.notifications.NotificationListenerControl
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
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class KattappaApp : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var updateConfig: UpdateConfig
    @Inject lateinit var notificationRecorder: NotificationRecorder
    @Inject lateinit var briefingSync: BriefingSync

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        // The morning briefing job exists only while its switch is on and its permission is still granted.
        appScope.launch {
            settings.settings.map { it.briefingOn to it.briefingMinutes }.distinctUntilChanged().withIndex().collect { (index, _) ->
                // The first emission is just app start-up: keep any job that is already pending.
                briefingSync.sync(replace = index > 0)
            }
        }
        // Notification text is forgotten the moment the owner switches notification reading off.
        appScope.launch {
            settings.settings.map { it.notificationsOn }.distinctUntilChanged().collect {
                // Switched on with access already granted: ask Android to connect the listener so it reads the shade.
                if (notificationRecorder.syncWithGate()) NotificationListenerControl.rebind(this@KattappaApp)
            }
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
