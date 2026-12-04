package com.kattappa.assistant

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.kattappa.assistant.briefing.FeatureSync
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.integration.notifications.NotificationListenerControl
import com.kattappa.assistant.integration.notifications.NotificationRecorder
import com.kattappa.assistant.updater.UpdateConfig
import com.kattappa.assistant.voice.wakeword.MicArbiter
import com.kattappa.assistant.voice.asr.OwnEngineSwitch
import com.kattappa.assistant.voice.asr.OwnSpeechEngine
import com.kattappa.assistant.voice.wakeword.WakeWordDiagnostics
import com.kattappa.assistant.voice.wakeword.WakeWordModelStore
import com.kattappa.assistant.domain.feature.FeatureGate
import com.kattappa.assistant.wakeword.AppVisibility
import com.kattappa.assistant.wakeword.Foreground
import com.kattappa.assistant.wakeword.WakeDetections
import com.kattappa.assistant.wakeword.WakeWordDeps
import com.kattappa.assistant.wakeword.WakeWordDepsProvider
import com.kattappa.assistant.updater.cancelDailyUpdateCheck
import com.kattappa.assistant.updater.scheduleDailyUpdateCheck
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class KattappaApp : Application(), Configuration.Provider, WakeWordDepsProvider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var updateConfig: UpdateConfig
    @Inject lateinit var notificationRecorder: NotificationRecorder
    @Inject lateinit var featureSync: FeatureSync
    @Inject lateinit var gate: FeatureGate
    @Inject lateinit var micArbiter: MicArbiter
    @Inject lateinit var wakeWordModel: WakeWordModelStore
    @Inject lateinit var wakeDetections: WakeDetections
    @Inject lateinit var visibility: AppVisibility
    @Inject lateinit var diagnostics: WakeWordDiagnostics
    @Inject lateinit var ownEngineSwitch: OwnEngineSwitch
    @Inject lateinit var ownSpeechEngine: OwnSpeechEngine

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun wakeWordDeps() = WakeWordDeps(
        gate = gate,
        settings = settings,
        arbiter = micArbiter,
        modelStore = wakeWordModel,
        onDetected = wakeDetections::onDetected,
        diagnostics = diagnostics,
    )

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(visibility)
        appScope.launch(Dispatchers.IO) { LegacyVoiceData.removeFrom(filesDir) }
        // Commands are heard by KATTAPPA's own engine only while the owner has it switched on in Settings.
        appScope.launch { settings.settings.map { it.ownVoiceEngineOn }.distinctUntilChanged().collect { on ->
            ownEngineSwitch.on = on
            if (!on) ownSpeechEngine.release()
        } }
        // A loaded recognition model takes memory: let it go when no command has used it for a while.
        appScope.launch {
            while (true) {
                delay(60_000)
                ownSpeechEngine.releaseIfIdle(OwnSpeechEngine.IDLE_RELEASE_MILLIS)
            }
        }
        // The morning briefing job exists only while its switch is on and its permission is still granted.
        appScope.launch {
            settings.settings.map { it.briefingOn to it.briefingMinutes }.distinctUntilChanged().withIndex().collect { (index, _) ->
                // The first emission is just app start-up: keep any job that is already pending.
                featureSync.syncBriefing(replace = index > 0)
            }
        }
        // The wake-word service follows its switch: turned off (also from the notification's button) it stops at
        // once. It is never started from here, because the app may be in the background; Home starts it.
        appScope.launch {
            settings.settings.map { it.wakeWordOn }.distinctUntilChanged().collect {
                // Switched on while KATTAPPA is on screen (the setup ends in Settings): start it now, not at the next resume.
                featureSync.syncWakeWord(visible = visibility.foreground() != Foreground.None)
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
