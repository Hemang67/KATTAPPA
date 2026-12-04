package com.kattappa.assistant.wakeword

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.kattappa.assistant.HomeActivity
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.domain.Phrases
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.FeatureGate
import com.kattappa.assistant.domain.feature.WakeWordSensitivity
import com.kattappa.assistant.voice.wakeword.AndroidAudioSource
import com.kattappa.assistant.voice.wakeword.AudioSource
import com.kattappa.assistant.voice.wakeword.DownloadState
import com.kattappa.assistant.voice.wakeword.KeywordDetectorFactory
import com.kattappa.assistant.voice.wakeword.MicArbiter
import com.kattappa.assistant.voice.wakeword.SherpaKeywordDetectorFactory
import com.kattappa.assistant.voice.wakeword.SpeechGate
import com.kattappa.assistant.voice.wakeword.WakeWordDiagnostics
import com.kattappa.assistant.voice.wakeword.WakeWordListener
import com.kattappa.assistant.voice.wakeword.WakeWordModelStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Everything the wake-word service needs, handed over by the application (so the service itself needs no DI framework). */
class WakeWordDeps(
    val gate: FeatureGate,
    val settings: SettingsRepository,
    val arbiter: MicArbiter,
    val modelStore: WakeWordModelStore,
    /** Called with the phrase when the wake word is heard (the detection router opens KATTAPPA). */
    val onDetected: (String) -> Unit,
    val audioSource: (Context) -> AudioSource = { AndroidAudioSource(it) },
    val detectorFactory: KeywordDetectorFactory = SherpaKeywordDetectorFactory(),
    val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    val readDispatcher: CoroutineDispatcher = Dispatchers.IO,
    val chunkDelayMillis: Long = 0,
    val diagnostics: WakeWordDiagnostics = WakeWordDiagnostics(),
    /** Keeps the processor awake while listening; the real one is created from the service, a fake in tests. */
    val wakeLock: ListeningWakeLock? = null,
    /** Keeps the detector idle in a quiet room; null from this factory means it hears every chunk (tests). */
    val speechGate: () -> SpeechGate? = { SpeechGate() },
)

interface WakeWordDepsProvider {
    fun wakeWordDeps(): WakeWordDeps
}

private data class Listening(val phrases: List<String>, val sensitivity: String, val learned: Map<String, List<String>>, val language: AppLanguage)

/** Settings store the sensitivity as a name; an unknown name falls back to the middle setting. */
fun sensitivityOf(name: String): WakeWordSensitivity = WakeWordSensitivity.entries.firstOrNull { it.name == name } ?: WakeWordSensitivity.Medium

/**
 * Keeps the wake word listening while the screen is off or another app is open. It is a foreground service of type
 * "microphone" with an ongoing notification (Android requires it) that has a button to switch the wake word off.
 * It is started only while the feature is enabled and KATTAPPA is visible, and stops itself the moment the feature
 * is disabled. If Android kills it, it is not restarted until Home is shown again (START_NOT_STICKY).
 */
class WakeWordService : Service() {

    private lateinit var deps: WakeWordDeps
    private val wakeLock: ListeningWakeLock by lazy { deps.wakeLock ?: AndroidListeningWakeLock(this) }
    private lateinit var scope: CoroutineScope
    private var listener: WakeWordListener? = null
    private var begun = false

    @Volatile private var phrases: List<String> = emptyList()
    @Volatile private var sensitivity: WakeWordSensitivity = WakeWordSensitivity.Medium
    @Volatile private var learned: Map<String, List<String>> = emptyMap()

    override fun onCreate() {
        super.onCreate()
        deps = (application as WakeWordDepsProvider).wakeWordDeps()
        scope = CoroutineScope(SupervisorJob() + deps.dispatcher)
        running = true
        deps.diagnostics.serviceStarted()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            // The notification's button: switch the wake word off for good, then go away.
            if (!enterForeground(AppLanguage.ENGLISH)) return START_NOT_STICKY
            scope.launch {
                deps.settings.setFeatureOn(AssistantFeature.WakeWord.name, false)
                stopSelf()
            }
            return START_NOT_STICKY
        }
        if (!enterForeground(AppLanguage.ENGLISH)) return START_NOT_STICKY
        if (!begun) {
            begun = true
            scope.launch {
                // A start that raced with the switch being turned off (or the role/permission being lost) ends at once.
                if (!deps.gate.isEnabled(AssistantFeature.WakeWord)) {
                    stopSelf()
                } else {
                    begin()
                }
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun begin() {
        val first = deps.settings.settings.first()
        phrases = first.wakeWordPhrases
        sensitivity = sensitivityOf(first.wakeWordSensitivity)
        learned = first.wakeWordLearned
        val audio = getSystemService(AudioManager::class.java)
        val wake = WakeWordListener(
            sourceFactory = { deps.audioSource(this) },
            detectorFactory = deps.detectorFactory,
            modelDir = { deps.modelStore.modelDir() },
            phrases = { phrases },
            sensitivity = { sensitivity },
            callGuard = { audio != null && audio.mode != AudioManager.MODE_NORMAL },
            clock = System::currentTimeMillis,
            onDetected = deps.onDetected,
            modelPresent = { deps.modelStore.state.value is DownloadState.Installed },
            learned = { learned },
            readContext = deps.readDispatcher,
            chunkDelayMillis = deps.chunkDelayMillis,
            gate = deps.speechGate(),
        )
        listener = wake
        deps.arbiter.attach(wake)
        scope.launch {
            deps.settings.settings.map { Listening(it.wakeWordPhrases, it.wakeWordSensitivity, it.wakeWordLearned, it.language) }.distinctUntilChanged().collect { (p, s, l, language) ->
                phrases = p
                sensitivity = sensitivityOf(s)
                learned = l
                notify(notification(language))
            }
        }
        scope.launch { combine(wake.state, wake.stats) { s, st -> s to st }.collect { (s, st) -> deps.diagnostics.report(s, st) } }
        scope.launch { keepAwakeAsChosen() }
        scope.launch { wake.run() }
        scope.launch {
            // Losing the assistant role (or anything else the gate needs) while KATTAPPA is in the background must not
            // leave the microphone and the notification up: look again every so often.
            while (true) {
                delay(GATE_RECHECK_MILLIS)
                keepAwakeAsChosen() // refreshed only while the service really is alive
                if (!deps.gate.isEnabled(AssistantFeature.WakeWord)) {
                    stopSelf()
                    break
                }
            }
        }
    }

    /** Holds the processor awake for listening with the screen off, unless the owner switched that off to save battery. */
    private suspend fun keepAwakeAsChosen() {
        if (deps.settings.settings.first().listenWithScreenOff) wakeLock.hold(WAKE_LOCK_TIMEOUT_MILLIS) else wakeLock.release()
    }

    /** False when Android refused (for example the microphone permission was just taken away): the service then ends. */
    private fun enterForeground(language: AppLanguage): Boolean {
        ensureChannel()
        return try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(language), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            true
        } catch (_: RuntimeException) {
            stopSelf()
            false
        }
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Wake word", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun notification(language: AppLanguage): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("KATTAPPA")
            .setContentText(Phrases.wakeWordListening(language))
            .setContentIntent(open)
            .addAction(0, Phrases.wakeWordStop(language), stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun notify(notification: Notification) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
    }

    override fun onDestroy() {
        // The listener closes the microphone and the detector when its coroutine is cancelled.
        wakeLock.release()
        deps.arbiter.attach(null)
        listener = null
        scope.cancel()
        running = false
        deps.diagnostics.serviceStopped()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.kattappa.assistant.wakeword.STOP"
        const val CHANNEL_ID = "wakeword"
        private const val NOTIFICATION_ID = 2002

        /** How often a running service looks again at whether the wake word is still allowed. */
        const val GATE_RECHECK_MILLIS = 15_000L

        /** The wake lock is always taken for this long and refreshed every recheck, so a dead service cannot hold it. */
        const val WAKE_LOCK_TIMEOUT_MILLIS = 60_000L

        /** True while the service exists in this process. */
        @Volatile var running = false
            private set
    }
}
