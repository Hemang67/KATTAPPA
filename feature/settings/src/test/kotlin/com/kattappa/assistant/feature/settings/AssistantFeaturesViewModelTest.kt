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
    private val status = SystemStatus(isDefaultHome = true, microphoneGranted = true, notificationsGranted = true, canInstallPackages = true)
    private val places = FakePlaces()
    private val location = FakeLocation()
    private var resyncs = 0

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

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
        FakeSpeechToTextEngine(), FakeTextToSpeechEngine(), DeveloperTools(enabled = false),
        settings.featureGate { it in met }, places, location, { visible -> if (visible) resyncs++ },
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
}
