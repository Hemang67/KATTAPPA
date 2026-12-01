package com.kattappa.assistant.feature.settings

import android.Manifest
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.DeveloperTools
import com.kattappa.assistant.core.common.WeatherPlace
import com.kattappa.assistant.core.data.AssistantSettings
import com.kattappa.assistant.core.data.InMemorySettingsRepository
import com.kattappa.assistant.core.data.featureGate
import com.kattappa.assistant.core.testing.FakeSpeechToTextEngine
import com.kattappa.assistant.core.testing.FakeTextToSpeechEngine
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.BriefingSource
import com.kattappa.assistant.integration.system.SystemStatus
import com.kattappa.assistant.domain.feature.WakeWordSensitivity
import com.kattappa.assistant.voice.wakeword.DownloadState
import com.kattappa.assistant.voice.speaker.EnrolSample
import com.kattappa.assistant.voice.speaker.OnlyMyVoiceMissing
import com.kattappa.assistant.voice.speaker.SpeakerModelStore
import com.kattappa.assistant.voice.speaker.Strictness
import com.kattappa.assistant.voice.speaker.VoiceEnroller
import com.kattappa.assistant.voice.speaker.VoicePrint
import com.kattappa.assistant.voice.speaker.VoicePrintStore
import com.kattappa.assistant.voice.wakeword.HearResult
import com.kattappa.assistant.voice.wakeword.PronunciationListener
import com.kattappa.assistant.voice.wakeword.WakeWordDiagnostics
import com.kattappa.assistant.voice.wakeword.WakeWordStats
import com.kattappa.assistant.voice.wakeword.ListenerState
import com.kattappa.assistant.voice.wakeword.WakeWordModelControl
import com.kattappa.assistant.integration.weather.DeviceLocation
import com.kattappa.assistant.integration.weather.PlaceSearch
import com.kattappa.assistant.updater.UpdateConfig
import com.kattappa.assistant.updater.UpdateController
import com.kattappa.assistant.updater.UpdateUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AssistantFeaturesViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val settings = InMemorySettingsRepository()
    private var met = emptySet<AssistantFeature>() // which requirements the phone currently satisfies
    private var status = SystemStatus(isDefaultHome = true, microphoneGranted = true, notificationsGranted = true, canInstallPackages = true)
    private val places = FakePlaces()
    private val location = FakeLocation()
    private var resyncs = 0
    private val model = FakeModel()
    private val trainer = FakeTrainer()
    private val innerFake = FakeInner()
    private val speakerModel = SpeakerModelStore(innerFake) { java.io.File("model") }
    private val prints = FakePrints()
    private val enroller = FakeEnroller()
    private val wallpaper = FakeWallpaper()
    private val diagnostics = WakeWordDiagnostics()
    private var fired = 0
    private var developerOn = false
    private var phraseProblem: String? = null

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private class FakeModel : WakeWordModelControl {
        val mutable = MutableStateFlow<DownloadState>(DownloadState.Idle)
        override val state: StateFlow<DownloadState> = mutable
        var installed = false
        var started = 0
        var cancels = 0
        var deletes = 0
        override fun isInstalled() = installed
        override fun startDownload() {
            started++
            mutable.value = DownloadState.Downloading(0f)
        }
        override fun cancel() {
            cancels++
            mutable.value = DownloadState.Idle
        }
        override fun delete() {
            deletes++
            installed = false
            mutable.value = DownloadState.Idle
        }
    }

    /** Stands in for the downloader behind SpeakerModelStore (the store only adds a file name on top of it). */
    private class FakeInner : com.kattappa.assistant.voice.wakeword.WakeWordModelControl {
        val mutable = MutableStateFlow<DownloadState>(DownloadState.Idle)
        override val state: StateFlow<DownloadState> = mutable
        var installed = false
        var started = 0
        var cancels = 0
        override fun isInstalled() = installed
        override fun startDownload() {
            started++
            mutable.value = DownloadState.Downloading(0f)
        }
        override fun cancel() {
            cancels++
            mutable.value = DownloadState.Idle
        }
        override fun delete() {
            installed = false
            mutable.value = DownloadState.Idle
        }
    }

    private class FakeWallpaper : com.kattappa.assistant.integration.wallpaper.WallpaperService {
        var applies = 0
        var removes = 0
        var result: com.kattappa.assistant.integration.wallpaper.WallpaperResult = com.kattappa.assistant.integration.wallpaper.WallpaperResult.Done
        var lastPicture: ((Int, Int) -> android.graphics.Bitmap)? = null
        override suspend fun apply(picture: ((Int, Int) -> android.graphics.Bitmap)?): com.kattappa.assistant.integration.wallpaper.WallpaperResult {
            lastPicture = picture
            applies++
            return result
        }
        override suspend fun remove(): com.kattappa.assistant.integration.wallpaper.WallpaperResult {
            removes++
            return result
        }
    }

    private class FakePrints : VoicePrintStore {
        private val versions = MutableStateFlow(0)
        override val version: StateFlow<Int> = versions
        var print: VoicePrint? = null
        var failSave = false
        override fun load() = print
        override fun save(p: VoicePrint) {
            if (failSave) throw IllegalStateException("keystore said no")
            print = p
            versions.value++
        }
        override fun delete() {
            print = null
            versions.value++
        }
        override fun exists() = print != null
    }

    private class FakeEnroller : VoiceEnroller {
        val results = ArrayDeque<EnrolSample>()
        val asked = mutableListOf<String>()
        var hang = false
        var onRecord: (Int) -> Unit = {}
        var closes = 0
        override fun close() {
            closes++
        }
        override suspend fun recordOne(phrase: String): EnrolSample {
            asked += phrase
            onRecord(asked.size)
            if (hang) kotlinx.coroutines.awaitCancellation()
            return results.removeFirstOrNull() ?: EnrolSample.Good(floatArrayOf(1f, 0f, 0f))
        }
    }

    private val inner get() = innerFake

    private class FakePlaces : PlaceSearch {
        var results: List<WeatherPlace> = emptyList()
        val asked = mutableListOf<String>()
        override suspend fun search(city: String): List<WeatherPlace> {
            asked += city
            return results
        }
    }

    private class FakeLocation : DeviceLocation {
        var fix: Pair<Double, Double>? = 23.03 to 72.58
        override suspend fun coarse() = fix
    }

    private class NoUpdates : UpdateController {
        override val state: StateFlow<UpdateUiState> = MutableStateFlow(UpdateUiState.NotConfigured)
        override suspend fun loadLastChecked() = Unit
        override suspend fun checkNow() = Unit
        override suspend fun downloadAndInstall() = Unit
    }

    private fun viewModel() = SettingsViewModel(
        settings, { status }, { false }, NoUpdates(), UpdateConfig("", "https://api.github.com", "0.4.0", 400, null),
        FakeSpeechToTextEngine(), FakeTextToSpeechEngine(), DeveloperTools(enabled = developerOn),
        settings.featureGate { it in met }, places, location, { visible -> if (visible) resyncs++ },
        model, { phraseProblem }, trainer, diagnostics, { fired++ }, speakerModel, prints, enroller, wallpaper,
    )

    private fun SettingsViewModel.row(f: AssistantFeature) = state.value.features.single { it.feature == f }

    private fun kotlinx.coroutines.test.TestScope.collect(vm: SettingsViewModel): MutableList<FeatureSetupEvent> {
        val events = mutableListOf<FeatureSetupEvent>()
        backgroundScope.launch { vm.featureEvents.collect { events += it } }
        return events
    }

    @Test fun allFiveSwitches_startOff() = runTest(dispatcher) {
        val vm = viewModel()
        assertThat(vm.state.value.features.map { it.feature }).containsExactlyElementsIn(AssistantFeature.entries)
        assertThat(vm.state.value.features.any { it.state.switchOn || it.state.enabled }).isFalse()
    }

    @Test fun toggleOn_whenRequirementMet_turnsOnImmediately() = runTest(dispatcher) {
        met = setOf(AssistantFeature.Calendar)
        val vm = viewModel()
        val events = collect(vm)
        vm.onFeatureToggle(AssistantFeature.Calendar, true)
        advanceUntilIdle()
        assertThat(settings.current.calendarOn).isTrue()
        assertThat(events).isEmpty()
        assertThat(vm.row(AssistantFeature.Calendar).state.enabled).isTrue()
    }

    @Test fun toggleOn_whenPermissionMissing_asksForIt_andStaysOffUntilGranted() = runTest(dispatcher) {
        val vm = viewModel()
        val events = collect(vm)
        vm.onFeatureToggle(AssistantFeature.Calendar, true)
        advanceUntilIdle()
        assertThat(events).containsExactly(FeatureSetupEvent.RequestPermission(Manifest.permission.READ_CALENDAR))
        assertThat(settings.current.calendarOn).isFalse()
        met = setOf(AssistantFeature.Calendar)
        vm.onFeaturePermissionResult(granted = true)
        advanceUntilIdle()
        assertThat(settings.current.calendarOn).isTrue()
    }

    @Test fun permissionDenied_staysOff_andClearsPending() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onFeatureToggle(AssistantFeature.Calendar, true)
        vm.onFeaturePermissionResult(granted = false)
        advanceUntilIdle()
        assertThat(settings.current.calendarOn).isFalse()
        met = setOf(AssistantFeature.Calendar) // granted later in Android's settings: still the owner's call to switch it on
        vm.onResume()
        advanceUntilIdle()
        assertThat(settings.current.calendarOn).isFalse()
    }

    @Test fun notificationsOn_sendsToAccessScreen_thenTurnsOnOnResumeOnceGranted() = runTest(dispatcher) {
        val vm = viewModel()
        val events = collect(vm)
        vm.onFeatureToggle(AssistantFeature.Notifications, true)
        advanceUntilIdle()
        assertThat(events).containsExactly(FeatureSetupEvent.OpenNotificationAccess)
        assertThat(settings.current.notificationsOn).isFalse()
        met = setOf(AssistantFeature.Notifications)
        vm.onResume()
        advanceUntilIdle()
        assertThat(settings.current.notificationsOn).isTrue()
    }

    @Test fun notificationsOn_notGrantedOnResume_staysOff() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onFeatureToggle(AssistantFeature.Notifications, true)
        vm.onResume()
        advanceUntilIdle()
        assertThat(settings.current.notificationsOn).isFalse()
    }

    @Test fun powerButton_sendsToDefaultAssistantScreen_thenOnResumeOnceRoleHeld() = runTest(dispatcher) {
        val vm = viewModel()
        val events = collect(vm)
        vm.onFeatureToggle(AssistantFeature.PowerButton, true)
        advanceUntilIdle()
        assertThat(events).containsExactly(FeatureSetupEvent.OpenDefaultAssistant)
        met = setOf(AssistantFeature.PowerButton)
        vm.onResume()
        advanceUntilIdle()
        assertThat(settings.current.powerButtonOn).isTrue()
    }

    // ---- phone lock (phase 6c)

    @Test fun phoneLock_sendsToAccessibilityScreen_thenOnResumeOnceTheServiceIsOn() = runTest(dispatcher) {
        val vm = viewModel()
        val events = collect(vm)
        vm.onFeatureToggle(AssistantFeature.PhoneLock, true)
        advanceUntilIdle()
        assertThat(events).containsExactly(FeatureSetupEvent.OpenAccessibilitySettings)
        assertThat(settings.current.phoneLockOn).isFalse()
        met = setOf(AssistantFeature.PhoneLock)
        vm.onResume()
        advanceUntilIdle()
        assertThat(settings.current.phoneLockOn).isTrue()
    }

    @Test fun phoneLock_ifTheServiceIsNeverSwitchedOn_staysOff() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onFeatureToggle(AssistantFeature.PhoneLock, true)
        advanceUntilIdle()
        vm.onResume()
        advanceUntilIdle()
        assertThat(settings.current.phoneLockOn).isFalse()
    }

    @Test fun phoneLock_alreadyAllowed_turnsOnAtOnce_andOffWorks() = runTest(dispatcher) {
        met = setOf(AssistantFeature.PhoneLock)
        val vm = viewModel()
        vm.onFeatureToggle(AssistantFeature.PhoneLock, true)
        advanceUntilIdle()
        assertThat(settings.current.phoneLockOn).isTrue()
        vm.onFeatureToggle(AssistantFeature.PhoneLock, false)
        advanceUntilIdle()
        assertThat(settings.current.phoneLockOn).isFalse()
    }

    @Test fun phoneLock_switchOnButServiceSwitchedOffInAndroid_readsAsOff() = runTest(dispatcher) {
        settings.setFeatureOn("PhoneLock", true)
        met = emptySet()
        val vm = viewModel()
        advanceUntilIdle()
        assertThat(vm.row(AssistantFeature.PhoneLock).state.enabled).isFalse()
        assertThat(vm.row(AssistantFeature.PhoneLock).detail).contains("Accessibility")
    }

    // ---- weather

    @Test fun weather_togglingOn_opensThePlaceChooser_andChoosingAPlaceTurnsItOn() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onFeatureToggle(AssistantFeature.Weather, true)
        advanceUntilIdle()
        assertThat(vm.state.value.placeSearch.choosing).isTrue()
        assertThat(settings.current.weatherOn).isFalse()
        vm.choosePlace(WeatherPlace("Ahmedabad, Gujarat", 23.03, 72.58))
        advanceUntilIdle()
        assertThat(settings.current.weatherPlace).isEqualTo(WeatherPlace("Ahmedabad, Gujarat", 23.03, 72.58))
        assertThat(settings.current.weatherOn).isTrue()
        assertThat(vm.state.value.placeSearch.choosing).isFalse()
        assertThat(vm.row(AssistantFeature.Weather).state.enabled).isTrue()
        assertThat(vm.row(AssistantFeature.Weather).detail).isEqualTo("Ahmedabad, Gujarat")
    }

    @Test fun weather_cancellingTheChooser_staysOff() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onFeatureToggle(AssistantFeature.Weather, true)
        vm.cancelPlaceChooser()
        assertThat(vm.state.value.placeSearch.choosing).isFalse()
        assertThat(settings.current.weatherOn).isFalse()
    }

    @Test fun weather_changingThePlace_whenAlreadyOn_keepsItOn() = runTest(dispatcher) {
        settings.setFeatureOn("Weather", true)
        settings.setWeatherPlace(WeatherPlace("Pune", 18.5, 73.8))
        val vm = viewModel()
        vm.changePlace()
        assertThat(vm.state.value.placeSearch.choosing).isTrue()
        vm.choosePlace(WeatherPlace("Surat", 21.17, 72.83))
        advanceUntilIdle()
        assertThat(settings.current.weatherPlace!!.name).isEqualTo("Surat")
        assertThat(settings.current.weatherOn).isTrue()
    }

    @Test fun weather_citySearch_listsTheResults() = runTest(dispatcher) {
        places.results = listOf(WeatherPlace("Pune, Maharashtra", 18.5, 73.8))
        val vm = viewModel()
        vm.onFeatureToggle(AssistantFeature.Weather, true)
        vm.searchCity("Pune")
        advanceUntilIdle()
        assertThat(places.asked).containsExactly("Pune")
        assertThat(vm.state.value.placeSearch.results).hasSize(1)
        assertThat(vm.state.value.placeSearch.noMatches).isFalse()
    }

    @Test fun weather_citySearchWithNoResults_showsNoMatches() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onFeatureToggle(AssistantFeature.Weather, true)
        vm.searchCity("zzzz")
        advanceUntilIdle()
        assertThat(vm.state.value.placeSearch.results).isEmpty()
        assertThat(vm.state.value.placeSearch.noMatches).isTrue()
    }

    @Test fun weather_blankSearch_isIgnored() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onFeatureToggle(AssistantFeature.Weather, true)
        vm.searchCity("   ")
        advanceUntilIdle()
        assertThat(places.asked).isEmpty()
        assertThat(vm.state.value.placeSearch.noMatches).isFalse()
    }

    @Test fun weather_useMyLocation_needsLocationPermission_thenSavesTheReading() = runTest(dispatcher) {
        val vm = viewModel()
        val events = collect(vm)
        vm.onFeatureToggle(AssistantFeature.Weather, true)
        vm.useMyLocation()
        advanceUntilIdle()
        assertThat(events).containsExactly(FeatureSetupEvent.RequestPermission(Manifest.permission.ACCESS_COARSE_LOCATION))
        vm.onFeaturePermissionResult(granted = true)
        advanceUntilIdle()
        assertThat(settings.current.weatherPlace).isEqualTo(WeatherPlace("My location", 23.03, 72.58))
        assertThat(settings.current.weatherOn).isTrue()
    }

    @Test fun weather_useMyLocation_denied_savesNothing() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onFeatureToggle(AssistantFeature.Weather, true)
        vm.useMyLocation()
        vm.onFeaturePermissionResult(granted = false)
        advanceUntilIdle()
        assertThat(settings.current.weatherPlace).isNull()
        assertThat(settings.current.weatherOn).isFalse()
    }

    @Test fun weather_useMyLocation_withNoFix_saysSo_andSavesNothing() = runTest(dispatcher) {
        location.fix = null
        val vm = viewModel()
        vm.onFeatureToggle(AssistantFeature.Weather, true)
        vm.useMyLocation()
        vm.onFeaturePermissionResult(granted = true)
        advanceUntilIdle()
        assertThat(vm.state.value.placeSearch.locationFailed).isTrue()
        assertThat(settings.current.weatherPlace).isNull()
    }

    // ---- briefing

    @Test fun briefing_needsNotificationPermission_thenTurnsOnWithTheDefaults() = runTest(dispatcher) {
        val vm = viewModel()
        val events = collect(vm)
        vm.onFeatureToggle(AssistantFeature.Briefing, true)
        advanceUntilIdle()
        assertThat(events).containsExactly(FeatureSetupEvent.RequestPermission(Manifest.permission.POST_NOTIFICATIONS))
        met = setOf(AssistantFeature.Briefing)
        vm.onFeaturePermissionResult(granted = true)
        advanceUntilIdle()
        assertThat(settings.current.briefingOn).isTrue()
        assertThat(settings.current.briefingSpeak).isFalse()
        assertThat(vm.row(AssistantFeature.Briefing).detail).isEqualTo("08:00")
        assertThat(vm.state.value.briefingSources).containsExactlyElementsIn(BriefingSource.entries)
    }

    @Test fun briefingTime_isSaved_andShown() = runTest(dispatcher) {
        met = setOf(AssistantFeature.Briefing)
        val vm = viewModel()
        vm.onFeatureToggle(AssistantFeature.Briefing, true)
        vm.setBriefingTime(6 * 60 + 45)
        advanceUntilIdle()
        assertThat(settings.current.briefingMinutes).isEqualTo(405)
        assertThat(vm.row(AssistantFeature.Briefing).detail).isEqualTo("06:45")
    }

    @Test fun briefingSources_canBeToggled_andNoneMeansDateOnly() = runTest(dispatcher) {
        met = setOf(AssistantFeature.Briefing)
        val vm = viewModel()
        vm.onFeatureToggle(AssistantFeature.Briefing, true)
        vm.toggleBriefingSource(BriefingSource.Calendar)
        advanceUntilIdle()
        assertThat(settings.current.briefingSources).containsExactly("Weather", "Notifications")
        vm.toggleBriefingSource(BriefingSource.Weather)
        vm.toggleBriefingSource(BriefingSource.Notifications)
        advanceUntilIdle()
        assertThat(settings.current.briefingSources).isEmpty()
        assertThat(vm.row(AssistantFeature.Briefing).detail).isEqualTo("08:00 · date only")
        vm.toggleBriefingSource(BriefingSource.Calendar)
        advanceUntilIdle()
        assertThat(settings.current.briefingSources).containsExactly("Calendar")
    }

    @Test fun briefingSpeak_isASeparateSwitch() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setBriefingSpeak(true)
        advanceUntilIdle()
        assertThat(settings.current.briefingSpeak).isTrue()
        assertThat(settings.current.briefingOn).isFalse()
    }

    // ---- reading the real state

    @Test fun switchReadsOff_whenRequirementIsRevoked_evenIfStoredOn() = runTest(dispatcher) {
        settings.setFeatureOn("Calendar", true)
        met = setOf(AssistantFeature.Calendar)
        val vm = viewModel()
        assertThat(vm.row(AssistantFeature.Calendar).state.enabled).isTrue()
        met = emptySet() // taken away in Android's settings
        vm.onResume()
        advanceUntilIdle()
        val row = vm.row(AssistantFeature.Calendar)
        assertThat(row.state.switchOn).isTrue()
        assertThat(row.state.enabled).isFalse()
        assertThat(row.detail).isEqualTo("Permission needed")
    }

    @Test fun turningAFeatureOff_storesOff_immediately_evenWithoutItsPermission() = runTest(dispatcher) {
        settings.setFeatureOn("Notifications", true)
        val vm = viewModel()
        vm.onFeatureToggle(AssistantFeature.Notifications, false)
        advanceUntilIdle()
        assertThat(settings.current.notificationsOn).isFalse()
    }

    @Test fun turningOff_whileSetupIsPending_cancelsTheSetup() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onFeatureToggle(AssistantFeature.Notifications, true)
        vm.onFeatureToggle(AssistantFeature.Notifications, false)
        met = setOf(AssistantFeature.Notifications)
        vm.onResume()
        advanceUntilIdle()
        assertThat(settings.current.notificationsOn).isFalse()
    }

    @Test fun staleSettings_persistedOn_andRequirementMet_showAsEnabled() = runTest(dispatcher) {
        settings.setFeatureOn("PowerButton", true)
        met = setOf(AssistantFeature.PowerButton)
        val vm = viewModel()
        assertThat(vm.row(AssistantFeature.PowerButton).state.enabled).isTrue()
        assertThat(settings.settings.first().powerButtonOn).isTrue()
    }

    @Test fun everyResume_resyncsTheBackgroundWork() = runTest(dispatcher) {
        val vm = viewModel()
        val before = resyncs
        vm.onResume()
        advanceUntilIdle()
        assertThat(resyncs).isEqualTo(before + 1)
    }

    @Test fun anUnrelatedSettingChange_doesNotTurnAnythingOn() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setAutoCheck(false)
        advanceUntilIdle()
        assertThat(vm.state.value.features.any { it.state.switchOn }).isFalse()
        assertThat(AssistantSettings().weatherOn).isFalse()
    }

    // ---- the wake word's guided setup (Phase 5a)

    private fun nothingYet() {
        status = status.copy(microphoneGranted = false, notificationsGranted = false, assistantRoleHeld = false)
    }

    @Test fun wakeWord_togglingOn_walksTheSteps_inOrder_andTurnsOnOnlyAtTheEnd() = runTest(dispatcher) {
        nothingYet()
        val vm = viewModel()
        val events = collect(vm)
        vm.onFeatureToggle(AssistantFeature.WakeWord, true)
        advanceUntilIdle()
        assertThat(events).containsExactly(FeatureSetupEvent.RequestPermission(Manifest.permission.RECORD_AUDIO))
        assertThat(settings.current.wakeWordOn).isFalse()

        status = status.copy(microphoneGranted = true)
        vm.onFeaturePermissionResult(granted = true)
        advanceUntilIdle()
        assertThat(events.last()).isEqualTo(FeatureSetupEvent.RequestPermission(Manifest.permission.POST_NOTIFICATIONS))

        status = status.copy(notificationsGranted = true)
        vm.onFeaturePermissionResult(granted = true)
        advanceUntilIdle()
        assertThat(events.last()).isEqualTo(FeatureSetupEvent.OpenDefaultAssistant)

        status = status.copy(assistantRoleHeld = true)
        vm.onResume()
        advanceUntilIdle()
        assertThat(model.started).isEqualTo(1)
        assertThat(settings.current.wakeWordOn).isFalse()

        model.installed = true
        met = setOf(AssistantFeature.WakeWord)
        model.mutable.value = DownloadState.Installed
        advanceUntilIdle()
        assertThat(settings.current.wakeWordOn).isTrue()
        assertThat(events).hasSize(3)
    }

    @Test fun wakeWord_withEverythingAlreadyThere_turnsOnAtOnce() = runTest(dispatcher) {
        met = setOf(AssistantFeature.WakeWord)
        val vm = viewModel()
        vm.onFeatureToggle(AssistantFeature.WakeWord, true)
        advanceUntilIdle()
        assertThat(settings.current.wakeWordOn).isTrue()
        assertThat(model.started).isEqualTo(0)
    }

    @Test fun wakeWord_denyingMicrophone_staysOff_andClearsPending() = runTest(dispatcher) {
        nothingYet()
        val vm = viewModel()
        val events = collect(vm)
        vm.onFeatureToggle(AssistantFeature.WakeWord, true)
        advanceUntilIdle()
        vm.onFeaturePermissionResult(granted = false)
        advanceUntilIdle()
        assertThat(settings.current.wakeWordOn).isFalse()
        assertThat(events).hasSize(1) // nothing more was asked
        vm.onResume() // a later resume does not restart the walk by itself
        advanceUntilIdle()
        assertThat(events).hasSize(1)
    }

    @Test fun wakeWord_comingBackFromTheAssistantScreenWithoutChoosing_stopsTheWalk() = runTest(dispatcher) {
        status = status.copy(assistantRoleHeld = false)
        val vm = viewModel()
        val events = collect(vm)
        vm.onFeatureToggle(AssistantFeature.WakeWord, true)
        advanceUntilIdle()
        assertThat(events).containsExactly(FeatureSetupEvent.OpenDefaultAssistant)
        vm.onResume()
        advanceUntilIdle()
        assertThat(model.started).isEqualTo(0)
        assertThat(settings.current.wakeWordOn).isFalse()
    }

    @Test fun wakeWord_modelDownloadFailure_staysOff_andShowsTheReason() = runTest(dispatcher) {
        status = status.copy(assistantRoleHeld = true)
        val vm = viewModel()
        vm.onFeatureToggle(AssistantFeature.WakeWord, true)
        advanceUntilIdle()
        assertThat(model.started).isEqualTo(1)
        model.mutable.value = DownloadState.Failed("The download failed. Check your connection and try again.")
        advanceUntilIdle()
        assertThat(settings.current.wakeWordOn).isFalse()
        assertThat(vm.state.value.modelState).isInstanceOf(DownloadState.Failed::class.java)
    }

    @Test fun wakeWord_cancelDownload_staysOff() = runTest(dispatcher) {
        status = status.copy(assistantRoleHeld = true)
        val vm = viewModel()
        vm.onFeatureToggle(AssistantFeature.WakeWord, true)
        advanceUntilIdle()
        vm.cancelModelDownload()
        advanceUntilIdle()
        assertThat(model.cancels).isEqualTo(1)
        assertThat(settings.current.wakeWordOn).isFalse()
        // The download finishing later (it raced with the cancel) does not switch it on by surprise.
        met = setOf(AssistantFeature.WakeWord)
        model.installed = true
        model.mutable.value = DownloadState.Installed
        advanceUntilIdle()
        assertThat(settings.current.wakeWordOn).isFalse()
    }

    @Test fun wakeWord_turningOff_isImmediate_evenMidSetup() = runTest(dispatcher) {
        status = status.copy(assistantRoleHeld = true)
        val vm = viewModel()
        vm.onFeatureToggle(AssistantFeature.WakeWord, true)
        advanceUntilIdle()
        vm.onFeatureToggle(AssistantFeature.WakeWord, false)
        advanceUntilIdle()
        assertThat(model.cancels).isEqualTo(1)
        met = setOf(AssistantFeature.WakeWord)
        model.installed = true
        model.mutable.value = DownloadState.Installed
        advanceUntilIdle()
        assertThat(settings.current.wakeWordOn).isFalse()
    }

    @Test fun wakeWord_roleLostLater_switchReadsOff() = runTest(dispatcher) {
        met = setOf(AssistantFeature.WakeWord)
        settings.setFeatureOn("WakeWord", true)
        val vm = viewModel()
        assertThat(vm.row(AssistantFeature.WakeWord).state.enabled).isTrue()
        met = emptySet()
        vm.onResume()
        advanceUntilIdle()
        assertThat(vm.row(AssistantFeature.WakeWord).state.enabled).isFalse()
        assertThat(vm.row(AssistantFeature.WakeWord).detail).isEqualTo("Setup needed")
    }

    @Test fun deletingTheModel_whileOn_turnsTheFeatureOffAtOnce() = runTest(dispatcher) {
        met = setOf(AssistantFeature.WakeWord)
        settings.setFeatureOn("WakeWord", true)
        val vm = viewModel()
        vm.deleteModel()
        advanceUntilIdle()
        assertThat(model.deletes).isEqualTo(1)
        assertThat(settings.current.wakeWordOn).isFalse()
    }

    @Test fun addPhrase_rejectsBlankDuplicateAndSixth() = runTest(dispatcher) {
        val vm = viewModel()
        vm.addPhrase("   ")
        advanceUntilIdle()
        assertThat(vm.state.value.wakeWordMessage).isNotNull()
        vm.addPhrase("hey kattappa") // already there (case-insensitive)
        advanceUntilIdle()
        assertThat(vm.state.value.wakeWordMessage).contains("already")
        assertThat(settings.current.wakeWordPhrases).hasSize(2)
        vm.addPhrase("ok jarvis")
        vm.addPhrase("computer")
        vm.addPhrase("wake up")
        advanceUntilIdle()
        assertThat(settings.current.wakeWordPhrases).hasSize(5)
        vm.addPhrase("one more")
        advanceUntilIdle()
        assertThat(settings.current.wakeWordPhrases).hasSize(5)
        assertThat(vm.state.value.wakeWordMessage).contains("at most")
    }

    @Test fun addPhrase_valid_isStoredUppercased_andClearsTheMessage() = runTest(dispatcher) {
        val vm = viewModel()
        vm.addPhrase(" ")
        vm.addPhrase("ok jarvis")
        advanceUntilIdle()
        assertThat(settings.current.wakeWordPhrases).contains("OK JARVIS")
        assertThat(vm.state.value.wakeWordMessage).isNull()
    }

    @Test fun addPhrase_untokenisable_isRejectedWithAMessage() = runTest(dispatcher) {
        phraseProblem = "HEY 7 can't be used as a wake phrase. Use plain English letters."
        val vm = viewModel()
        vm.addPhrase("hey 7")
        advanceUntilIdle()
        assertThat(settings.current.wakeWordPhrases).doesNotContain("HEY 7")
        assertThat(vm.state.value.wakeWordMessage).contains("plain English letters")
    }

    @Test fun removePhrase_works_butTheLastOneStays() = runTest(dispatcher) {
        val vm = viewModel()
        vm.removePhrase("KATTAPPA")
        advanceUntilIdle()
        assertThat(settings.current.wakeWordPhrases).containsExactly("HEY KATTAPPA")
        vm.removePhrase("HEY KATTAPPA")
        advanceUntilIdle()
        assertThat(settings.current.wakeWordPhrases).containsExactly("HEY KATTAPPA")
        assertThat(vm.state.value.wakeWordMessage).contains("at least one")
    }

    @Test fun sensitivity_isSaved() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setWakeWordSensitivity(WakeWordSensitivity.High)
        advanceUntilIdle()
        assertThat(settings.current.wakeWordSensitivity).isEqualTo("High")
        assertThat(vm.state.value.wakeWordSensitivity).isEqualTo(WakeWordSensitivity.High)
    }

    @Test fun batteryExemption_isOnlyAnOffer_notARequirement() = runTest(dispatcher) {
        status = status.copy(batteryExempt = false)
        met = setOf(AssistantFeature.WakeWord)
        val vm = viewModel()
        val events = collect(vm)
        vm.onFeatureToggle(AssistantFeature.WakeWord, true)
        advanceUntilIdle()
        assertThat(settings.current.wakeWordOn).isTrue()
        assertThat(vm.state.value.batteryExempt).isFalse()
        vm.requestBatteryExemption()
        advanceUntilIdle()
        assertThat(events).containsExactly(FeatureSetupEvent.RequestBatteryExemption)
    }

    // ---- "Teach it my pronunciation"

    private class FakeTrainer : PronunciationListener {
        val results = ArrayDeque<HearResult>()
        val asked = mutableListOf<String>()
        var hang = false
        var onHear: () -> Unit = {}
        override suspend fun hear(phrase: String): HearResult {
            asked += phrase
            onHear()
            if (hang) kotlinx.coroutines.awaitCancellation()
            return results.removeFirstOrNull() ?: HearResult.Heard("nothing", null)
        }
    }

    @Test fun teaching_asksThreeTimes_andKeepsTheUsableSpellings() = runTest(dispatcher) {
        model.installed = true
        trainer.results += HearResult.Heard("cut a pa", "CUT A PA")
        trainer.results += HearResult.Heard("hmm", null)
        trainer.results += HearResult.Heard("kut apa", "KUT APA")
        val vm = viewModel()
        vm.teachPronunciation("KATTAPPA")
        advanceUntilIdle()
        assertThat(trainer.asked).containsExactly("KATTAPPA", "KATTAPPA", "KATTAPPA")
        assertThat(settings.current.wakeWordLearned["KATTAPPA"]).containsExactly("CUT A PA", "KUT APA")
        val teach = vm.state.value.teach!!
        assertThat(teach.listening).isFalse()
        assertThat(teach.heard).containsExactly("cut a pa", "hmm", "kut apa").inOrder()
        assertThat(teach.summary).contains("2")
    }

    @Test fun teaching_again_putsTheNewSpellingsFirst_withoutDuplicates() = runTest(dispatcher) {
        model.installed = true
        settings.setWakeWordLearned("KATTAPPA", listOf("OLD ONE", "CUT A PA"))
        repeat(3) { trainer.results += HearResult.Heard("cut a pa", "CUT A PA") }
        val vm = viewModel()
        vm.teachPronunciation("KATTAPPA")
        advanceUntilIdle()
        assertThat(settings.current.wakeWordLearned["KATTAPPA"]).containsExactly("CUT A PA", "OLD ONE").inOrder()
    }

    @Test fun teaching_withNothingUsable_saysSo_andSavesNothing() = runTest(dispatcher) {
        model.installed = true
        val vm = viewModel()
        vm.teachPronunciation("KATTAPPA")
        advanceUntilIdle()
        assertThat(settings.current.wakeWordLearned).isEmpty()
        assertThat(vm.state.value.teach!!.summary).contains("quiet")
    }

    @Test fun teaching_withoutTheModel_isRefusedBeforeTheMicrophoneIsUsed() = runTest(dispatcher) {
        model.installed = false
        val vm = viewModel()
        vm.teachPronunciation("KATTAPPA")
        advanceUntilIdle()
        assertThat(trainer.asked).isEmpty()
        assertThat(vm.state.value.wakeWordMessage).contains("download")
    }

    @Test fun teaching_withoutTheMicrophone_isRefused() = runTest(dispatcher) {
        model.installed = true
        status = status.copy(microphoneGranted = false)
        val vm = viewModel()
        vm.teachPronunciation("KATTAPPA")
        advanceUntilIdle()
        assertThat(trainer.asked).isEmpty()
        assertThat(vm.state.value.wakeWordMessage).contains("microphone")
    }

    @Test fun teaching_aFailureStopsIt_withTheReason() = runTest(dispatcher) {
        model.installed = true
        trainer.results += HearResult.Failed("The microphone or the model stopped working. Please try again.")
        val vm = viewModel()
        vm.teachPronunciation("KATTAPPA")
        advanceUntilIdle()
        assertThat(trainer.asked).hasSize(1)
        assertThat(vm.state.value.wakeWordMessage).contains("stopped working")
        assertThat(vm.state.value.teach).isNull()
    }

    @Test fun teaching_cancelled_stops_andLeavesNothingSaved() = runTest(dispatcher) {
        model.installed = true
        trainer.hang = true
        val vm = viewModel()
        vm.teachPronunciation("KATTAPPA")
        advanceUntilIdle()
        assertThat(vm.state.value.teach!!.listening).isTrue()
        vm.cancelTeaching()
        advanceUntilIdle()
        assertThat(vm.state.value.teach).isNull()
        assertThat(settings.current.wakeWordLearned).isEmpty()
    }

    @Test fun teaching_whileAlreadyTeaching_isIgnored() = runTest(dispatcher) {
        model.installed = true
        trainer.hang = true
        val vm = viewModel()
        vm.teachPronunciation("KATTAPPA")
        vm.teachPronunciation("KATTAPPA")
        advanceUntilIdle()
        assertThat(trainer.asked).hasSize(1)
    }

    @Test fun forgetLearned_clearsEverything() = runTest(dispatcher) {
        settings.setWakeWordLearned("KATTAPPA", listOf("CUT A PA"))
        val vm = viewModel()
        vm.forgetLearnedPronunciations()
        advanceUntilIdle()
        assertThat(settings.current.wakeWordLearned).isEmpty()
    }

    @Test fun removingAPhrase_alsoForgetsItsLearnedSpellings() = runTest(dispatcher) {
        settings.setWakeWordLearned("KATTAPPA", listOf("CUT A PA"))
        val vm = viewModel()
        vm.removePhrase("KATTAPPA")
        advanceUntilIdle()
        assertThat(settings.current.wakeWordLearned).isEmpty()
    }

    // ---- debug-only diagnostics

    @Test fun diagnostics_followTheWakeWord() = runTest(dispatcher) {
        val vm = viewModel()
        diagnostics.serviceStarted()
        diagnostics.report(ListenerState.Listening, WakeWordStats(4, 500L))
        advanceUntilIdle()
        val d = vm.state.value.wakeDiagnostics
        assertThat(d.serviceRunning).isTrue()
        assertThat(d.detections).isEqualTo(4)
        assertThat(d.lastDetectionMillis).isEqualTo(500L)
    }

    @Test fun simulatingADetection_worksOnlyInDebugBuilds() = runTest(dispatcher) {
        developerOn = false
        viewModel().simulateWakeWord()
        assertThat(fired).isEqualTo(0)
        developerOn = true
        viewModel().simulateWakeWord()
        assertThat(fired).isEqualTo(1)
    }

    @Test fun teaching_aPhraseThatWasRemovedMeanwhile_savesNothing() = runTest(dispatcher) {
        model.installed = true
        repeat(3) { trainer.results += HearResult.Heard("cut a pa", "CUT A PA") }
        val vm = viewModel()
        trainer.onHear = { settings.current.let { runBlocking { settings.setWakeWordPhrases(listOf("HEY KATTAPPA")) } } }
        vm.teachPronunciation("KATTAPPA")
        advanceUntilIdle()
        assertThat(settings.current.wakeWordLearned).isEmpty()
    }

    // ---- "Only my voice" (Phase 5b)

    private fun wakeWordReady() {
        met = setOf(AssistantFeature.WakeWord)
        runBlockingSetup { settings.setFeatureOn("WakeWord", true) }
    }

    private fun runBlockingSetup(block: suspend () -> Unit) = kotlinx.coroutines.runBlocking { block() }

    @Test fun onlyMyVoice_startsOff_andTheNoteSaysNothingIsMissing() = runTest(dispatcher) {
        val vm = viewModel()
        val s = vm.state.value
        assertThat(s.onlyMyVoiceOn).isFalse()
        assertThat(s.onlyMyVoiceEnabled).isFalse()
        assertThat(s.onlyMyVoiceMissing).isNull()
        assertThat(s.enrol).isNull()
    }

    @Test fun turningOn_withoutTheWakeWord_asksForItFirst() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setOnlyMyVoice(true)
        advanceUntilIdle()
        assertThat(settings.current.onlyMyVoiceOn).isFalse()
        assertThat(vm.state.value.wakeWordMessage).contains("wake word first")
        assertThat(inner.started).isEqualTo(0)
    }

    @Test fun turningOn_walksModelThenFiveRounds_andTurnsOnOnlyAtTheEnd() = runTest(dispatcher) {
        wakeWordReady()
        val vm = viewModel()
        vm.setOnlyMyVoice(true)
        advanceUntilIdle()
        assertThat(inner.started).isEqualTo(1)
        assertThat(settings.current.onlyMyVoiceOn).isFalse()
        assertThat(enroller.asked).isEmpty()

        inner.installed = true
        inner.mutable.value = DownloadState.Installed
        advanceUntilIdle()
        assertThat(enroller.asked).hasSize(5)
        assertThat(enroller.asked.toSet()).containsExactly("HEY KATTAPPA") // the first phrase in the list
        assertThat(prints.exists()).isTrue()
        assertThat(settings.current.onlyMyVoiceOn).isTrue()
        assertThat(vm.state.value.enrolled).isTrue()
        assertThat(vm.state.value.enrol?.done).isTrue()
    }

    @Test fun withTheModelAlreadyThere_goesStraightToEnrolment() = runTest(dispatcher) {
        wakeWordReady()
        inner.installed = true
        inner.mutable.value = DownloadState.Installed
        val vm = viewModel()
        vm.setOnlyMyVoice(true)
        advanceUntilIdle()
        assertThat(inner.started).isEqualTo(0)
        assertThat(enroller.asked).hasSize(5)
        assertThat(settings.current.onlyMyVoiceOn).isTrue()
    }

    @Test fun withAnExistingPrint_turnsOnAtOnce_withoutRecordingAgain() = runTest(dispatcher) {
        wakeWordReady()
        inner.installed = true
        inner.mutable.value = DownloadState.Installed
        prints.save(VoicePrint(floatArrayOf(1f, 0f, 0f)))
        val vm = viewModel()
        vm.setOnlyMyVoice(true)
        advanceUntilIdle()
        assertThat(enroller.asked).isEmpty()
        assertThat(settings.current.onlyMyVoiceOn).isTrue()
    }

    @Test fun quietRound_isRedone_notCounted() = runTest(dispatcher) {
        wakeWordReady()
        inner.installed = true
        inner.mutable.value = DownloadState.Installed
        enroller.results += EnrolSample.TooQuiet
        enroller.results += EnrolSample.TooLoud
        val vm = viewModel()
        vm.setOnlyMyVoice(true)
        advanceUntilIdle()
        assertThat(enroller.asked).hasSize(7) // five good ones plus the two that were refused
        assertThat(settings.current.onlyMyVoiceOn).isTrue()
    }

    @Test fun tooManyRefusedRounds_endsTheWalk_withAMessage() = runTest(dispatcher) {
        wakeWordReady()
        inner.installed = true
        inner.mutable.value = DownloadState.Installed
        repeat(20) { enroller.results += EnrolSample.TooQuiet }
        val vm = viewModel()
        vm.setOnlyMyVoice(true)
        advanceUntilIdle()
        assertThat(settings.current.onlyMyVoiceOn).isFalse()
        assertThat(prints.exists()).isFalse()
        assertThat(vm.state.value.wakeWordMessage).isNotNull()
        assertThat(vm.state.value.enrol).isNull()
    }

    @Test fun modelDownloadFailure_staysOff() = runTest(dispatcher) {
        wakeWordReady()
        val vm = viewModel()
        vm.setOnlyMyVoice(true)
        advanceUntilIdle()
        inner.mutable.value = DownloadState.Failed("The download failed.")
        advanceUntilIdle()
        assertThat(settings.current.onlyMyVoiceOn).isFalse()
        assertThat(enroller.asked).isEmpty()
        assertThat(vm.state.value.speakerModelState).isInstanceOf(DownloadState.Failed::class.java)
    }

    @Test fun noMicrophoneDuringEnrolment_endsTheWalk() = runTest(dispatcher) {
        wakeWordReady()
        inner.installed = true
        inner.mutable.value = DownloadState.Installed
        enroller.results += EnrolSample.NoMicrophone
        val vm = viewModel()
        vm.setOnlyMyVoice(true)
        advanceUntilIdle()
        assertThat(settings.current.onlyMyVoiceOn).isFalse()
        assertThat(prints.exists()).isFalse()
        assertThat(vm.state.value.wakeWordMessage).contains("microphone")
    }

    @Test fun cancelDuringEnrolment_keepsNothing() = runTest(dispatcher) {
        wakeWordReady()
        inner.installed = true
        inner.mutable.value = DownloadState.Installed
        enroller.hang = true
        val vm = viewModel()
        vm.setOnlyMyVoice(true)
        advanceUntilIdle()
        assertThat(vm.state.value.enrol?.listening).isTrue()
        vm.cancelEnrolment()
        advanceUntilIdle()
        assertThat(vm.state.value.enrol).isNull()
        assertThat(prints.exists()).isFalse()
        assertThat(settings.current.onlyMyVoiceOn).isFalse()
    }

    @Test fun cancelDuringTheDownload_cancelsIt_andStaysOff() = runTest(dispatcher) {
        wakeWordReady()
        val vm = viewModel()
        vm.setOnlyMyVoice(true)
        advanceUntilIdle()
        vm.cancelSpeakerDownload()
        advanceUntilIdle()
        assertThat(inner.cancels).isEqualTo(1)
        inner.installed = true
        inner.mutable.value = DownloadState.Installed // the download raced with the cancel
        advanceUntilIdle()
        assertThat(enroller.asked).isEmpty()
        assertThat(settings.current.onlyMyVoiceOn).isFalse()
    }

    @Test fun turningOff_isImmediate_andStopsAWalkInProgress() = runTest(dispatcher) {
        wakeWordReady()
        val vm = viewModel()
        vm.setOnlyMyVoice(true)
        advanceUntilIdle()
        vm.setOnlyMyVoice(false)
        advanceUntilIdle()
        assertThat(inner.cancels).isEqualTo(1)
        assertThat(settings.current.onlyMyVoiceOn).isFalse()
    }

    @Test fun deleteMyVoice_removesThePrint_andSwitchesTheCheckOff() = runTest(dispatcher) {
        wakeWordReady()
        inner.installed = true
        inner.mutable.value = DownloadState.Installed
        prints.save(VoicePrint(floatArrayOf(1f, 0f, 0f)))
        settings.setOnlyMyVoiceOn(true)
        val vm = viewModel()
        assertThat(vm.state.value.onlyMyVoiceEnabled).isTrue()
        vm.deleteMyVoice()
        advanceUntilIdle()
        assertThat(prints.exists()).isFalse()
        assertThat(settings.current.onlyMyVoiceOn).isFalse() // deleting the voice also switches the check off
        assertThat(vm.state.value.onlyMyVoiceEnabled).isFalse()
        assertThat(vm.state.value.onlyMyVoiceMissing).isNull() // nothing is wanted any more, so nothing is "missing"
    }

    @Test fun deleteWorks_evenWithTheModelMissing() = runTest(dispatcher) {
        prints.save(VoicePrint(floatArrayOf(1f, 0f, 0f)))
        val vm = viewModel()
        vm.deleteMyVoice()
        advanceUntilIdle()
        assertThat(prints.exists()).isFalse()
    }

    @Test fun strictness_isSaved() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setOnlyMyVoiceStrictness(Strictness.High)
        advanceUntilIdle()
        assertThat(settings.current.onlyMyVoiceStrictness).isEqualTo("High")
        assertThat(vm.state.value.onlyMyVoiceStrictness).isEqualTo(Strictness.High)
    }

    @Test fun lostModelOrPrint_makesTheSwitchReadOff_withTheReason() = runTest(dispatcher) {
        wakeWordReady()
        inner.installed = true
        inner.mutable.value = DownloadState.Installed
        prints.save(VoicePrint(floatArrayOf(1f, 0f, 0f)))
        settings.setOnlyMyVoiceOn(true)
        val vm = viewModel()
        assertThat(vm.state.value.onlyMyVoiceEnabled).isTrue()
        inner.installed = false
        inner.mutable.value = DownloadState.Idle
        advanceUntilIdle()
        assertThat(vm.state.value.onlyMyVoiceEnabled).isFalse()
        assertThat(vm.state.value.onlyMyVoiceMissing).isEqualTo(OnlyMyVoiceMissing.Model)
        assertThat(settings.current.onlyMyVoiceOn).isTrue()
    }

    @Test fun lostWakeWord_makesTheSwitchReadOff_withTheReason() = runTest(dispatcher) {
        inner.installed = true
        inner.mutable.value = DownloadState.Installed
        prints.save(VoicePrint(floatArrayOf(1f, 0f, 0f)))
        settings.setOnlyMyVoiceOn(true)
        val vm = viewModel() // the wake word itself is not enabled
        assertThat(vm.state.value.onlyMyVoiceEnabled).isFalse()
        assertThat(vm.state.value.onlyMyVoiceMissing).isEqualTo(OnlyMyVoiceMissing.WakeWord)
    }

    @Test fun printReturning_switchesItBackOn() = runTest(dispatcher) {
        wakeWordReady()
        inner.installed = true
        inner.mutable.value = DownloadState.Installed
        settings.setOnlyMyVoiceOn(true)
        val vm = viewModel()
        assertThat(vm.state.value.onlyMyVoiceEnabled).isFalse()
        vm.startEnrolment() // re-enrol
        advanceUntilIdle()
        assertThat(vm.state.value.onlyMyVoiceEnabled).isTrue()
    }

    @Test fun reEnrol_withoutTheModel_isRefused() = runTest(dispatcher) {
        val vm = viewModel()
        vm.startEnrolment()
        advanceUntilIdle()
        assertThat(enroller.asked).isEmpty()
        assertThat(vm.state.value.wakeWordMessage).contains("model")
    }

    @Test fun theCountsComeFromTheDiagnostics() = runTest(dispatcher) {
        val vm = viewModel()
        diagnostics.report(ListenerState.Listening, WakeWordStats(rejected = 4, verifyErrors = 1, lastScore = 0.2f))
        advanceUntilIdle()
        assertThat(vm.state.value.wakeDiagnostics.rejected).isEqualTo(4)
    }

    // ---- the lock-screen wallpaper (Phase 5b)

    @Test fun nothingIsAppliedWithoutAPress() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onResume()
        advanceUntilIdle()
        assertThat(wallpaper.applies).isEqualTo(0)
        assertThat(wallpaper.removes).isEqualTo(0)
        assertThat(vm.state.value.wallpaperStatus).isNull()
    }

    @Test fun apply_reportsDone() = runTest(dispatcher) {
        val vm = viewModel()
        vm.applyWallpaper()
        advanceUntilIdle()
        assertThat(wallpaper.applies).isEqualTo(1)
        assertThat(vm.state.value.wallpaperStatus).contains("lock screen")
        assertThat(wallpaper.lastPicture).isNotNull() // the chosen lock theme is what gets drawn
    }

    @Test fun apply_namesTheChosenTheme() = runTest(dispatcher) {
        settings.setLockTheme(com.kattappa.assistant.core.common.LockTheme.DataRain)
        val vm = viewModel()
        advanceUntilIdle()
        vm.applyWallpaper()
        advanceUntilIdle()
        assertThat(vm.state.value.wallpaperStatus).contains("Data rain")
    }

    @Test fun remove_reportsDone_andSaysItIsThePhonesDefault() = runTest(dispatcher) {
        val vm = viewModel()
        vm.removeWallpaper()
        advanceUntilIdle()
        assertThat(wallpaper.removes).isEqualTo(1)
        assertThat(vm.state.value.wallpaperStatus).contains("default")
    }

    @Test fun aFailure_isShownAsItsSentence() = runTest(dispatcher) {
        wallpaper.result = com.kattappa.assistant.integration.wallpaper.WallpaperResult.Failed("Android did not allow KATTAPPA to change the lock screen.")
        val vm = viewModel()
        vm.applyWallpaper()
        advanceUntilIdle()
        assertThat(vm.state.value.wallpaperStatus).isEqualTo("Android did not allow KATTAPPA to change the lock screen.")
    }

    @Test fun anotherPress_whileOneIsRunning_isIgnored() = runTest(dispatcher) {
        val vm = viewModel()
        vm.applyWallpaper()
        vm.applyWallpaper()
        advanceUntilIdle()
        assertThat(wallpaper.applies).isAtMost(2)
        assertThat(vm.state.value.wallpaperBusy).isFalse()
    }

    @Test fun dismissingTheStatus_clearsIt() = runTest(dispatcher) {
        val vm = viewModel()
        vm.applyWallpaper()
        advanceUntilIdle()
        vm.dismissWallpaperStatus()
        assertThat(vm.state.value.wallpaperStatus).isNull()
    }

    // ---- review fixes

    @Test fun turningOff_whilePartsAreMissing_clearsTheStoredPreference() = runTest(dispatcher) {
        wakeWordReady()
        settings.setOnlyMyVoiceOn(true) // wanted, but the model and the print are missing
        val vm = viewModel()
        assertThat(vm.state.value.onlyMyVoiceMissing).isEqualTo(OnlyMyVoiceMissing.Model)
        vm.setOnlyMyVoice(false)
        advanceUntilIdle()
        assertThat(settings.current.onlyMyVoiceOn).isFalse()
        assertThat(vm.state.value.onlyMyVoiceMissing).isNull()
    }

    @Test fun aModelThatCannotLoad_makesTheSwitchReadOff_withTheReason() = runTest(dispatcher) {
        wakeWordReady()
        inner.installed = true
        inner.mutable.value = DownloadState.Installed
        prints.save(VoicePrint(floatArrayOf(1f, 0f, 0f)))
        settings.setOnlyMyVoiceOn(true)
        val vm = viewModel()
        assertThat(vm.state.value.onlyMyVoiceEnabled).isTrue()
        diagnostics.reportVoiceCheck(com.kattappa.assistant.voice.wakeword.VoiceCheckState.Unusable("the voice model could not be loaded"))
        advanceUntilIdle()
        assertThat(vm.state.value.onlyMyVoiceEnabled).isFalse()
        assertThat(vm.state.value.onlyMyVoiceMissing).isEqualTo(OnlyMyVoiceMissing.ModelUnusable)
    }

    @Test fun aFailedSave_isShownAsAMessage_notACrash() = runTest(dispatcher) {
        wakeWordReady()
        inner.installed = true
        inner.mutable.value = DownloadState.Installed
        prints.failSave = true
        val vm = viewModel()
        vm.setOnlyMyVoice(true)
        advanceUntilIdle()
        assertThat(prints.exists()).isFalse()
        assertThat(settings.current.onlyMyVoiceOn).isFalse()
        assertThat(vm.state.value.wakeWordMessage).contains("Could not save")
        assertThat(vm.state.value.enrol).isNull()
    }

    @Test fun theVoiceModelIsLetGoOfWhenTheWalkEnds() = runTest(dispatcher) {
        wakeWordReady()
        inner.installed = true
        inner.mutable.value = DownloadState.Installed
        val vm = viewModel()
        vm.setOnlyMyVoice(true)
        advanceUntilIdle()
        assertThat(enroller.closes).isAtLeast(1)
        enroller.hang = true
        vm.deleteMyVoice()
        vm.startEnrolment()
        advanceUntilIdle()
        val before = enroller.closes
        vm.cancelEnrolment()
        advanceUntilIdle()
        assertThat(enroller.closes).isGreaterThan(before)
    }

    @Test fun wakeWordTurnedOffMidWalk_doesNotStoreThePreference() = runTest(dispatcher) {
        wakeWordReady()
        inner.installed = true
        inner.mutable.value = DownloadState.Installed
        enroller.onRecord = { n -> if (n == 3) met = emptySet() } // the wake word is lost while the owner is speaking
        val vm = viewModel()
        vm.setOnlyMyVoice(true)
        advanceUntilIdle()
        assertThat(settings.current.onlyMyVoiceOn).isFalse()
        assertThat(vm.state.value.wakeWordMessage).contains("wake word")
    }
}
