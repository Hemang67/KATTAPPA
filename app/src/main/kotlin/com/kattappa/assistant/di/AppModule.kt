package com.kattappa.assistant.di

import com.kattappa.assistant.BuildConfig
import com.kattappa.assistant.core.common.DeveloperTools
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.core.data.featureGate
import com.kattappa.assistant.domain.AssistantEngine
import com.kattappa.assistant.domain.command.AliasStore
import com.kattappa.assistant.domain.command.AppCatalog
import com.kattappa.assistant.domain.command.AppResolver
import com.kattappa.assistant.domain.command.ContactDirectory
import com.kattappa.assistant.domain.command.ContactResolver
import com.kattappa.assistant.domain.engine.AssistantSettingsView
import android.content.Context
import com.kattappa.assistant.briefing.BriefingNotice
import com.kattappa.assistant.briefing.BriefingNotifier
import com.kattappa.assistant.briefing.BriefingScheduler
import com.kattappa.assistant.briefing.FeatureSync
import com.kattappa.assistant.integration.wallpaper.AndroidWallpaperService
import com.kattappa.assistant.integration.wallpaper.AndroidWallpaperTarget
import com.kattappa.assistant.integration.wallpaper.WallpaperService
import com.kattappa.assistant.integration.wallpaper.screenSizeOf
import com.kattappa.assistant.voice.speaker.SherpaSpeakerEmbedder
import com.kattappa.assistant.voice.speaker.SpeakerModelStore
import com.kattappa.assistant.voice.speaker.Strictness
import com.kattappa.assistant.voice.speaker.VoiceCheckSupervisor
import com.kattappa.assistant.voice.speaker.VoicePrintStore
import com.kattappa.assistant.voice.wakeword.DownloadState
import com.kattappa.assistant.voice.wakeword.WakeWordDiagnostics
import com.kattappa.assistant.voice.wakeword.WakeWordRunner
import com.kattappa.assistant.voice.wakeword.WakeWordTrigger
import com.kattappa.assistant.wakeword.AppVisibility
import com.kattappa.assistant.wakeword.DetectionRouter
import com.kattappa.assistant.wakeword.WakeDetections
import com.kattappa.assistant.feature.launcher.HomeLaunchRequests
import com.kattappa.assistant.integration.assistant.SessionRegistry
import com.kattappa.assistant.wakeword.WakeWordController
import com.kattappa.assistant.domain.feature.FeatureResync
import com.kattappa.assistant.briefing.WorkManagerBriefingWork
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.BriefingSource
import com.kattappa.assistant.domain.feature.SpeakGuard
import com.kattappa.assistant.domain.feature.TimeSource
import com.kattappa.assistant.integration.system.AndroidSpeakGuard
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZonedDateTime
import com.kattappa.assistant.domain.feature.CalendarSource
import com.kattappa.assistant.domain.feature.DeviceLock
import com.kattappa.assistant.integration.system.FeatureRequirementsReader
import com.kattappa.assistant.domain.feature.FeatureGate
import com.kattappa.assistant.domain.feature.FeatureServices
import com.kattappa.assistant.integration.notifications.NotificationStore
import com.kattappa.assistant.integration.weather.OpenMeteoClient
import com.kattappa.assistant.integration.weather.OpenMeteoWeatherSource
import okhttp3.OkHttpClient
import com.kattappa.assistant.domain.engine.RuleAssistantEngine
import com.kattappa.assistant.domain.text.NameMatcher
import com.kattappa.assistant.domain.text.Transliterator
import com.kattappa.assistant.feature.launcher.Capabilities
import com.kattappa.assistant.feature.launcher.UpdateCheckRunner
import com.kattappa.assistant.updater.UpdateConfig
import com.kattappa.assistant.updater.UpdateController
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDateTime
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun updateConfig(): UpdateConfig = UpdateConfig(
        repo = BuildConfig.UPDATE_REPO,
        apiBaseUrl = BuildConfig.UPDATE_API_BASE,
        currentVersionName = BuildConfig.VERSION_NAME,
        currentVersionCode = BuildConfig.VERSION_CODE,
        pinnedCertSha256 = BuildConfig.UPDATE_CERT_SHA256.ifBlank { null },
    )

    /** The rule-based assistant: understands EN/HI/GU commands, asks when unsure, never guesses a call. */
    @Provides
    @Singleton
    fun assistantEngine(
        catalog: AppCatalog,
        directory: ContactDirectory,
        aliases: AliasStore,
        transliterator: Transliterator,
        settings: SettingsRepository,
        features: FeatureServices,
    ): AssistantEngine {
        val matcher = NameMatcher(transliterator)
        return RuleAssistantEngine(
            apps = AppResolver(catalog, aliases, matcher),
            contacts = ContactResolver(directory, aliases, matcher),
            aliases = aliases,
            matcher = matcher,
            settings = {
                val s = settings.settings.first()
                AssistantSettingsView(s.language, s.messagingApp, s.directCall)
            },
            clock = System::currentTimeMillis,
            today = { LocalDateTime.now() },
            features = features,
        )
    }

    /**
     * The five opt-in features, each following the real state of its requirement. The briefing source list is
     * still unbound (a later task).
     */
    @Provides
    fun featureGate(services: FeatureServices): FeatureGate = services.gate

    @Provides
    @Singleton
    fun featureServices(
        settings: SettingsRepository,
        http: OkHttpClient,
        requirements: FeatureRequirementsReader,
        calendar: CalendarSource,
        notifications: NotificationStore,
        lock: DeviceLock,
    ): FeatureServices = FeatureServices(
        gate = settings.featureGate { feature -> requirements.isMet(feature) },
        weather = OpenMeteoWeatherSource(OpenMeteoClient(http), place = { settings.settings.first().weatherPlace }, clock = System::currentTimeMillis),
        calendar = calendar,
        notifications = notifications,
        lock = lock,
        briefingSources = {
            settings.settings.first().briefingSources.mapNotNull { name -> BriefingSource.entries.firstOrNull { it.name == name } }.toSet()
        },
    )

    @Provides
    fun updateCheckRunner(updates: UpdateController): UpdateCheckRunner = UpdateCheckRunner { updates.checkNow() }

    @Provides
    @Singleton
    fun timeSource(): TimeSource = TimeSource { ZonedDateTime.now() }

    @Provides
    @Singleton
    fun speakGuard(@ApplicationContext context: Context): SpeakGuard = AndroidSpeakGuard(context)

    @Provides
    @Singleton
    fun briefingScheduler(@ApplicationContext context: Context, time: TimeSource): BriefingScheduler =
        BriefingScheduler(WorkManagerBriefingWork(context), time)

    @Provides
    @Singleton
    fun featureSync(gate: FeatureGate, settings: SettingsRepository, scheduler: BriefingScheduler, wakeWord: WakeWordRunner): FeatureSync =
        FeatureSync(gate, settings, scheduler, wakeWord)

    @Provides
    fun featureResync(sync: FeatureSync): FeatureResync = FeatureResync { visible -> sync.sync(replace = false, visible = visible) }

    @Provides
    @Singleton
    fun wakeWordRunner(@ApplicationContext context: Context): WakeWordRunner = WakeWordController(context)

    @Provides
    @Singleton
    fun appVisibility(): AppVisibility = AppVisibility()

    /** Heard while Home is up: Home listens. In the background: Android's assistant session opens the overlay. */
    @Provides
    @Singleton
    fun detectionRouter(visibility: AppVisibility, requests: HomeLaunchRequests): DetectionRouter =
        DetectionRouter(visibility::foreground, requests::request, SessionRegistry::show)

    /** The diagnostics "simulate a detection" button goes through the same router as a real detection. */
    @Provides
    fun wakeWordTrigger(router: DetectionRouter): WakeWordTrigger = WakeWordTrigger { router.onDetected() }

    /** Keeps "Only my voice" in step with the switch, the speaker model and the enrolment while the service runs. */
    @Provides
    @Singleton
    fun voiceCheckSupervisor(
        settings: SettingsRepository,
        model: SpeakerModelStore,
        prints: VoicePrintStore,
        diagnostics: WakeWordDiagnostics,
    ): VoiceCheckSupervisor = VoiceCheckSupervisor(
        switchOn = settings.settings.map { it.onlyMyVoiceOn }.distinctUntilChanged(),
        strictness = settings.settings.map { s -> Strictness.entries.firstOrNull { it.name == s.onlyMyVoiceStrictness } ?: Strictness.Medium }.distinctUntilChanged(),
        modelInstalled = model.state.map { it is DownloadState.Installed }.distinctUntilChanged(),
        prints = prints,
        embedderFactory = { SherpaSpeakerEmbedder.create(model.modelFile()) },
        diagnostics = diagnostics,
    )

    /** The lock-screen picture: touched only when the owner presses its button in Settings. */
    @Provides
    @Singleton
    fun wallpaperService(@ApplicationContext context: Context): WallpaperService =
        AndroidWallpaperService(AndroidWallpaperTarget(context), { screenSizeOf(context) })

    @Provides
    fun wakeDetections(router: DetectionRouter): WakeDetections = WakeDetections { router.onDetected() }

    @Provides
    @Singleton
    fun briefingNotice(@ApplicationContext context: Context): BriefingNotice = BriefingNotifier(context)

    /** Phase 2: tap-to-speak works; the wake word (phase 5) and power button (phase 4) don't yet. */
    @Provides
    fun capabilities(): Capabilities = Capabilities(voiceInput = true, wakeWord = false, powerButton = false)

    /** The phrase test and other developer tools exist only in debug builds. */
    @Provides
    fun developerTools(): DeveloperTools = DeveloperTools(enabled = BuildConfig.DEBUG)
}
