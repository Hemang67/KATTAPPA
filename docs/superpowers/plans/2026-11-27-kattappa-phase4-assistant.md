# Phase 4 Assistant Features (all opt-in) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add the power-button assistant, notification reading, calendar, weather and a morning briefing to KATTAPPA, each one off until the owner sets it up and switches it on.

**Architecture:** One `FeatureGate` in `:domain` decides `enabled = switchOn && requirementMet` for each feature and every entry point (engine commands, background job, notification listener, assistant session) asks it first. Data comes through small source interfaces in `:domain` (`WeatherSource`, `CalendarSource`, `NotificationSource`, `DeviceLock`) with Android implementations in `:integration` and fakes in `:core:testing`. Settings (`:feature:settings`) owns the switches and the setup flows; the briefing job and auto-speak live in `:app` and `:feature:launcher`.

**Tech Stack:** Kotlin, Jetpack Compose, DataStore, WorkManager, Hilt, OkHttp 5.5.1 plus kotlinx-serialization (already in the version catalog), Open-Meteo (free, no key), `NotificationListenerService`, `VoiceInteractionService`, Robolectric, Truth, Turbine.

**Spec:** `docs/superpowers/specs/2026-11-27-kattappa-phase4-assistant-design.md` (approved), on top of `docs/superpowers/specs/2026-11-25-kattappa-design.md` sections 6 to 9. Phase 3 plan for style: `docs/superpowers/plans/2026-11-27-kattappa-phase3-actions.md`.

## Global Constraints

- Every one of the five features is **off by default** and does nothing, asks for no permission and runs no background work until its switch is on **and** its requirement is met right now.
- A switch shows the real state: stored choice AND requirement (permission, special access, role, saved location). A revoked permission shows as off.
- No paid API keys. Weather uses Open-Meteo only.
- Notification text is held in memory only (the last 50 non-ongoing, non-silent notifications, never KATTAPPA's own), never written to disk or logs, cleared when notification reading goes off or access is lost.
- Calendar events and notification text are spoken only when the phone is unlocked. Date, time and weather work while locked.
- Replies exist in English, Hindi and Gujarati (`Phrases`). Hindi and Gujarati drafts are added to `docs/phase3-wording-review.md`'s generator output (regenerate it) for owner review.
- minSdk 31, targetSdk 36; every API above 31 is version-checked; lint stays at 0 errors; no `QUERY_ALL_PACKAGES`.
- Setup (first-run steps) requests nothing for these features; it only points to Settings.
- Briefing auto-speak is a separate switch, off until turned on.
- Tests: JUnit4, Truth, `runTest`; Robolectric `@Config(sdk = [35])` (and `[31]` where an API differs). Gradle reliability: if `Could not get file mode` or `FileNotFoundException` appears, run `./gradlew --stop` and retry; run test, lint and `assembleRelease` as separate invocations.
- Commit messages end with `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>`. Do not stage the tracked `*/bin/*` build leftovers.

## Review Focus

1. **Permission revoked after switching on.** Calendar or notification access taken away in system settings: the switch reads off, the engine answers "off", the briefing job does nothing and is cancelled. Tested in Tasks 2, 5, 6, 8.
2. **No network or no saved place for weather.** KATTAPPA says it could not reach the weather service, or that no place is set; it never speaks a cached forecast older than one hour as if current. Tested in Tasks 3 and 4.
3. **Locked phone.** "What is on my calendar" and "read my notifications" ask the owner to unlock first and read nothing; the briefing while locked gives date and weather and names what it skipped. Tested in Tasks 5, 6, 7.
4. **Briefing with nothing to say.** Briefing on but every source off, denied or failing: it still speaks the date and names each skipped source with its reason; it never says "all clear". Tested in Task 7.
5. **Notification content leaks.** Ongoing, silent, group-summary and KATTAPPA's own notifications are excluded; the list never exceeds 50; switching reading off empties it; nothing is logged. Tested in Task 6.
6. **Assistant role held while its switch is off.** The owner picked KATTAPPA in system settings but the switch is off: holding the power button does nothing visible. Tested in Task 9.

---

## File Structure

| Area | Files (new unless marked) |
|---|---|
| `:core:data` | `AssistantSettings.kt` (modify), `SettingsRepository.kt` (modify), `DataStoreSettingsRepository.kt` (modify), `InMemorySettingsRepository.kt` (modify) |
| `:domain` feature | `feature/AssistantFeature.kt`, `feature/FeatureGate.kt`, `feature/Sources.kt`, `feature/BriefingBuilder.kt`, `feature/BriefingSchedule.kt` |
| `:domain` engine | `command/Command.kt`, `Lexicon.kt`, `CommandParser.kt` (modify), `Phrases.kt` (modify), `engine/RuleAssistantEngine.kt` (modify), `conversation/ConversationController.kt` (modify: `present`) |
| `:core:testing` | `FakeWeatherSource.kt`, `FakeCalendarSource.kt`, `FakeNotificationSource.kt`, `FakeDeviceLock.kt` |
| `:integration` | `weather/OpenMeteoClient.kt`, `weather/CityGeocoder.kt`, `weather/DeviceLocation.kt`, `weather/OpenMeteoWeatherSource.kt`, `calendar/AndroidCalendarSource.kt`, `notifications/NotificationStore.kt`, `notifications/KattappaNotificationListener.kt`, `system/AndroidDeviceLock.kt`, `system/FeatureRequirementsReader.kt`, `assistant/KattappaVoiceInteractionService.kt`, `assistant/KattappaSessionService.kt`, `assistant/KattappaSession.kt`, `di/IntegrationModule.kt` (modify), manifest (modify) |
| `:app` | `briefing/BriefingWorker.kt`, `briefing/BriefingScheduler.kt`, `briefing/BriefingNotifier.kt`, `di/AppModule.kt` (modify), `KattappaApp.kt` (modify), `HomeActivity.kt` (modify: intents) |
| `:feature:launcher` | `HomeViewModel.kt` (modify: briefing and listen entry points) |
| `:feature:settings` | `AssistantFeaturesPanel.kt`, `FeatureSetupSheets.kt`, `SettingsViewModel.kt` (modify), `SettingsUiState.kt` (modify), `SettingsScreen.kt` (modify) |
| `:feature:onboarding` | `OnboardingStep.kt`, `OnboardingScreen.kt` (modify: Extras step) |
| Docs | `CHANGELOG.md`, `README.md`, `docs/phase4-device-check.md`, `docs/decisions.md`, `gradle.properties` |

---

### Task 1: Settings for the five switches

**Files:**
- Modify `core/data/src/main/kotlin/com/kattappa/assistant/core/data/AssistantSettings.kt`, `SettingsRepository.kt`, `DataStoreSettingsRepository.kt`, `InMemorySettingsRepository.kt`.
- Test: the existing repository tests in `core/data/src/test/...` (one class per repository; add the cases below to both, or to a shared abstract test if one exists).

**Interfaces:**
- Produces, in `:core:data`:
  - `data class WeatherPlace(val name: String, val latitude: Double, val longitude: Double)`
  - New `AssistantSettings` fields, all defaulting to the value shown: `weatherOn: Boolean = false`, `calendarOn: Boolean = false`, `briefingOn: Boolean = false`, `notificationsOn: Boolean = false`, `powerButtonOn: Boolean = false`, `weatherPlace: WeatherPlace? = null`, `briefingMinutes: Int = 480` (minutes after midnight, 08:00), `briefingSources: Set<String> = setOf("Weather", "Calendar", "Notifications")` (names of `BriefingSource`, kept as strings so `:core:data` does not depend on `:domain`), `briefingSpeak: Boolean = false`, `lastBriefingDay: String? = null` (ISO `yyyy-MM-dd`).
  - `SettingsRepository` gains: `suspend fun setFeatureOn(feature: String, on: Boolean)` where `feature` is an `AssistantFeature` name (`"Weather" | "Calendar" | "Briefing" | "Notifications" | "PowerButton"`; any other value throws `IllegalArgumentException`), `setWeatherPlace(place: WeatherPlace?)`, `setBriefingMinutes(minutes: Int)` (clamped 0..1439), `setBriefingSources(sources: Set<String>)`, `setBriefingSpeak(on: Boolean)`, `setLastBriefingDay(day: String?)`.

- [ ] **Step 1: Write failing tests** (both repositories):
  - `featuresDefaultOff`: a fresh repository has all five `…On` false, `weatherPlace` null, `briefingMinutes` 480, `briefingSpeak` false, `lastBriefingDay` null, `briefingSources` = all three.
  - `setFeatureOn_persists_each_independently`: turning `"Weather"` on leaves the other four false; turning it off again restores false.
  - `setFeatureOn_unknownName_throws`.
  - `weatherPlace_roundTrips_andClears`: set `WeatherPlace("Ahmedabad", 23.02, 72.57)` and read it back exactly; `setWeatherPlace(null)` clears it.
  - `briefingMinutes_isClampedTo_0_1439`: -5 becomes 0, 2000 becomes 1439.
  - `briefingSources_andSpeak_andLastDay_roundTrip`.
- [ ] **Step 2:** Run `./gradlew :core:data:testDebugUnitTest`. Expected: FAIL (compile errors).
- [ ] **Step 3:** Implement in all four files. DataStore keys: `feature_weather`, `feature_calendar`, `feature_briefing`, `feature_notifications`, `feature_power_button`, `weather_place` (stored as `name|lat|lon`, malformed values read as null), `briefing_minutes`, `briefing_sources` (string set), `briefing_speak`, `last_briefing_day`.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit `feat(data): opt-in switches and settings for assistant features`.

---

### Task 2: The feature gate, source interfaces, fakes and a safe default wiring

**Files:**
- Create `domain/src/main/kotlin/com/kattappa/assistant/domain/feature/AssistantFeature.kt`, `FeatureGate.kt`, `Sources.kt`.
- Create `core/testing/src/main/kotlin/com/kattappa/assistant/core/testing/FakeWeatherSource.kt`, `FakeCalendarSource.kt`, `FakeNotificationSource.kt`, `FakeDeviceLock.kt`.
- Modify `domain/.../engine/RuleAssistantEngine.kt` (constructor only), `app/.../di/AppModule.kt` (off-by-default bindings), `Phrases.kt` (`featureOff`).
- Test: `domain/src/test/kotlin/.../feature/FeatureGateTest.kt`; add to `PhrasesTest` (or the existing phrase tests) for `featureOff`; update `RuleAssistantEngineTest` construction.

**Interfaces:**
- Produces in `com.kattappa.assistant.domain.feature`:
  - `enum class AssistantFeature { Weather, Calendar, Briefing, Notifications, PowerButton }`
  - `enum class BriefingSource { Weather, Calendar, Notifications }`
  - `data class FeatureState(val switchOn: Boolean, val requirementMet: Boolean) { val enabled: Boolean }` (true only when both are true).
  - `class FeatureGate(switchedOn: suspend () -> Set<AssistantFeature>, requirementMet: (AssistantFeature) -> Boolean)` with `suspend fun state(f: AssistantFeature): FeatureState`, `suspend fun isEnabled(f: AssistantFeature): Boolean`, `suspend fun states(): Map<AssistantFeature, FeatureState>`.
  - `data class WeatherReport(val temperatureC: Int, val feelsLikeC: Int, val code: Int, val highC: Int, val lowC: Int, val rainChancePercent: Int, val placeName: String)`; `sealed interface WeatherResult { data class Ok(val report: WeatherReport); data object NoLocation; data object Unreachable }`; `fun interface WeatherSource { suspend fun today(): WeatherResult }`.
  - `data class CalendarEvent(val title: String, val startMillis: Long, val endMillis: Long, val allDay: Boolean)`; `fun interface CalendarSource { suspend fun today(): List<CalendarEvent> }`.
  - `data class NotificationItem(val appLabel: String, val sender: String?, val text: String, val postedAtMillis: Long)`; `fun interface NotificationSource { fun recent(): List<NotificationItem> }` (newest first).
  - `fun interface DeviceLock { fun isLocked(): Boolean }`.
  - `class FeatureServices(val gate: FeatureGate, val weather: WeatherSource, val calendar: CalendarSource, val notifications: NotificationSource, val lock: DeviceLock, val briefingSources: suspend () -> Set<BriefingSource>)`.
  - `Phrases.featureOff(feature: AssistantFeature, l: AppLanguage): String`, for example English Weather: "Weather is off. You can turn it on in Settings."
  - `RuleAssistantEngine(apps, contacts, aliases, matcher, settings, clock, today, features: FeatureServices)` (new last parameter).
- Fakes: `FakeWeatherSource(var result: WeatherResult)`, `FakeCalendarSource(var events: List<CalendarEvent>)`, `FakeNotificationSource(var items: List<NotificationItem>)`, `FakeDeviceLock(var locked: Boolean = false)`, plus a helper `fakeFeatures(on: Set<AssistantFeature> = emptySet(), requirement: (AssistantFeature) -> Boolean = { true }, …sources…): FeatureServices` in `:core:testing`.
- Consumes: nothing from earlier tasks.

- [ ] **Step 1: Write failing tests** in `FeatureGateTest`:
  - `switchOffAndRequirementMet_isNotEnabled`, `switchOnButRequirementMissing_isNotEnabled` (the revoked-permission case), `bothTrue_isEnabled`.
  - `states_coversAllFiveFeatures`.
  - `switchesAreReadEveryTime_soAChangeAppliesAtOnce` (flip the lambda's set between two calls).
  - `Phrases.featureOff` returns a non-empty, language-specific string for every feature and language, and the English text names the feature.
  - Existing engine tests compile with `fakeFeatures()` (nothing on).
- [ ] **Step 2:** Run `./gradlew :domain:test`. Expected: FAIL.
- [ ] **Step 3:** Implement the types above; add the engine constructor parameter (stored, unused yet). In `AppModule`, build `FeatureServices` with `gate = FeatureGate({ emptySet() }, { false })` and sources that return `WeatherResult.NoLocation`, an empty list, an empty list and `DeviceLock { true }`, so the app builds and everything is inert until later tasks bind real ones.
- [ ] **Step 4:** Run `./gradlew :domain:test :feature:launcher:testDebugUnitTest :app:compileDebugKotlin`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(domain): feature gate, source interfaces and fakes for opt-in features`.

---

### Task 3: Weather, understood and spoken (domain)

**Files:**
- Modify `command/Command.kt` (add `data object Weather : Command`; **remove** `ComingLater` and the `Upcoming` enum), `Lexicon.kt`, `CommandParser.kt`, `Phrases.kt`, `engine/RuleAssistantEngine.kt`.
- Test: `CommandParserTest`, `PhrasesTest`, `RuleAssistantEngineTest`.

**Interfaces:**
- Consumes: Task 2 types.
- Produces: `Command.Weather`; `Phrases.weatherNow(r: WeatherReport, l: AppLanguage): String`, `Phrases.weatherCondition(code: Int, l: AppLanguage): String` (WMO codes 0, 1-3, 45/48, 51-57, 61-67, 71-77, 80-82, 85-86, 95-99 each map to a phrase; unknown codes map to a neutral phrase), `Phrases.weatherNoLocation(l)`, `Phrases.weatherUnreachable(l)`.
- English `weatherNow` reads like: "In Ahmedabad it is 31 degrees and clear. Feels like 33. Today's high is 34, low 24, with a 10 percent chance of rain."

- [ ] **Step 1: Write failing tests:**
  - Parser: `what's the weather` → `Command.Weather`; `मौसम कैसा है` → `Weather`; `હવામાન કેવું છે` → `Weather`; `temperature` → `Weather`.
  - Phrases: `weatherCondition(0, ENGLISH)` is "clear"; every code in the list above returns a non-blank string in all three languages; `weatherNow` contains the place name and the temperature digits.
  - Engine (using `fakeFeatures`):
    - `weather_whenOff_saysOff_andNeverAsksTheSource` (the fake source records its calls: zero).
    - `weather_whenSwitchOnButRequirementMissing_saysOff`.
    - `weather_whenOn_speaksTheReport`.
    - `weather_noPlace_saysNoPlaceIsSet` (`WeatherResult.NoLocation`).
    - `weather_unreachable_saysCouldNotReach_andSpeaksNoForecast`.
    - `weather_whileLocked_stillWorks`.
- [ ] **Step 2:** Run `./gradlew :domain:test`. Expected: FAIL.
- [ ] **Step 3:** Implement. The engine's `Command.Weather` branch: if `!gate.isEnabled(Weather)` return `featureOff`; else map `WeatherResult` to the phrases. Remove the `ComingLater` branch for weather; Briefing and Notifications keep a temporary `Phrases.featureOff` reply until Tasks 6 and 7 (the parser must still recognise them: keep returning a `Command.Briefing` / `Command.ReadNotifications` placeholder added in those tasks; for this task introduce both as `data object Briefing : Command` and `data class ReadNotifications(val from: String?) : Command` with the engine answering `featureOff` for each until implemented).
- [ ] **Step 4:** Run `./gradlew :domain:test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(domain): weather command with honest off, no-place and unreachable answers`.

---

### Task 4: Weather from Open-Meteo (integration)

**Files:**
- Modify `integration/build.gradle.kts` (add `api(libs.okhttp)`, `implementation(libs.kotlinx.serialization.json)`, apply `libs.plugins.kotlin.serialization`, `implementation(libs.kotlinx.coroutines.android)`, `testImplementation(libs.okhttp.mockwebserver)`, `testImplementation(libs.kotlinx.coroutines.test)`).
- Create `integration/.../weather/OpenMeteoClient.kt`, `CityGeocoder.kt`, `DeviceLocation.kt`, `OpenMeteoWeatherSource.kt`.
- Modify `integration/src/main/AndroidManifest.xml` (`ACCESS_COARSE_LOCATION`), `integration/.../di/IntegrationModule.kt`, `app/.../di/AppModule.kt`.
- Test: `OpenMeteoClientTest`, `CityGeocoderTest`, `OpenMeteoWeatherSourceTest` (MockWebServer), `DeviceLocationTest` (Robolectric).

**Interfaces:**
- Consumes: `WeatherReport`, `WeatherResult`, `WeatherSource` (Task 2); `WeatherPlace` (Task 1).
- Produces:
  - `class OpenMeteoClient(http: OkHttpClient, baseUrl: String = "https://api.open-meteo.com")` with `suspend fun forecast(lat: Double, lon: Double): ForecastResponse?` (null on any network or parse failure; never throws).
  - `class CityGeocoder(http: OkHttpClient, baseUrl: String = "https://geocoding-api.open-meteo.com")` with `suspend fun search(city: String): List<WeatherPlace>` (empty on failure or blank input; at most 5).
  - `interface DeviceLocation { suspend fun coarse(): Pair<Double, Double>? }` and `class AndroidDeviceLocation(context: Context)` (needs `ACCESS_COARSE_LOCATION`; uses `LocationManager.getCurrentLocation` on API 30+; null when permission missing or no fix).
  - `class OpenMeteoWeatherSource(client: OpenMeteoClient, place: suspend () -> WeatherPlace?, clock: () -> Long) : WeatherSource` with a one-hour in-memory cache keyed by place.

- [ ] **Step 1: Write failing tests:**
  - `forecast_parsesCurrentAndDailyFields` (a canned Open-Meteo JSON body: `current` temperature, apparent temperature, weather code; `daily` max, min, precipitation probability).
  - `forecast_onServerError_orMalformedJson_orTimeout_returnsNull`.
  - `geocoder_returnsNamedPlaces_andEmptyOnBlankOrFailure`.
  - Source: `noSavedPlace_isNoLocation`; `okResponse_isOk_withRoundedValues`; `networkFailure_isUnreachable`; `secondCallWithinAnHour_usesCache_noSecondRequest`; `callAfterAnHour_fetchesAgain`; `failureAfterAnHour_isUnreachable_notTheOldForecast` (Review Focus 2); `changingThePlace_bypassesTheCache`.
  - `DeviceLocationTest`: without the permission returns null and never touches `LocationManager`.
- [ ] **Step 2:** Run `./gradlew :integration:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement. Requests use a 10-second timeout; coroutines use `Dispatchers.IO`; parse with `kotlinx.serialization` `ignoreUnknownKeys = true`. In `AppModule`, bind `WeatherSource` to `OpenMeteoWeatherSource` reading the place from `SettingsRepository`, replacing the Task 2 placeholder; provide a shared `OkHttpClient` if none exists.
- [ ] **Step 4:** Run `./gradlew :integration:testDebugUnitTest :app:compileDebugKotlin`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(integration): Open-Meteo weather with one-hour cache, city search and coarse location`.

---

### Task 5: Calendar, understood and read (domain and Android)

**Files:**
- Modify `command/Command.kt` (add `data object CalendarToday : Command`), `Lexicon.kt` (`calendarWords`: "calendar", "schedule", "agenda", "meetings", "events", "appointments" and Hindi/Gujarati equivalents including `कैलेंडर`, `કેલેન્ડર`), `CommandParser.kt`, `Phrases.kt`, `RuleAssistantEngine.kt`.
- Create `integration/.../calendar/AndroidCalendarSource.kt`, `integration/.../system/AndroidDeviceLock.kt`, `integration/.../system/FeatureRequirementsReader.kt`.
- Modify `integration/src/main/AndroidManifest.xml` (`READ_CALENDAR`), `IntegrationModule.kt`, `AppModule.kt`.
- Test: `CommandParserTest`, `PhrasesTest`, `RuleAssistantEngineTest`, `AndroidCalendarSourceTest`, `FeatureRequirementsReaderTest`.

**Interfaces:**
- Consumes: Tasks 2 types; `FakeCalendarSource`, `FakeDeviceLock`.
- Produces: `Command.CalendarToday`; `Phrases.calendarToday(events: List<CalendarEvent>, l: AppLanguage, zone: ZoneId): String`, `Phrases.calendarEmpty(l)`, `Phrases.needUnlock(l)`; `class AndroidCalendarSource(context: Context, clock: () -> Long, zone: () -> ZoneId) : CalendarSource` (reads `CalendarContract.Instances` for the local day, ordered by start, at most 10, empty list without `READ_CALENDAR`); `class AndroidDeviceLock(context: Context) : DeviceLock` (`KeyguardManager.isDeviceLocked`); `class FeatureRequirementsReader(context: Context)` with `fun isMet(feature: AssistantFeature): Boolean` for Calendar (`READ_CALENDAR` granted), Notifications (this app's package is in `NotificationManagerCompat.getEnabledListenerPackages`), PowerButton (`RoleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)`), Briefing (`POST_NOTIFICATIONS` granted on Android 13+, always true below) and Weather (always true here; the saved place is checked by the gate wiring in Task 10).

- [ ] **Step 1: Write failing tests:**
  - Parser: `what's on my calendar`, `आज का कैलेंडर`, `મારું કેલેન્ડર` → `CalendarToday`.
  - Engine: `calendar_whenOff_saysOff_andNeverReadsEvents`; `calendar_switchOnButPermissionRevoked_saysOff` (Review Focus 1); `calendar_whileLocked_asksToUnlock_andReadsNothing` (Review Focus 3); `calendar_unlocked_listsEventsWithTimes`; `calendar_noEvents_saysNothingScheduled`.
  - Phrases: English `calendarToday` for two events reads "You have 2 events today. Standup at 9:30 AM, then Dentist at 4 PM."; all-day events say "all day"; every language is non-blank.
  - `AndroidCalendarSourceTest` with a fake calendar provider (same approach as `FakeContactsProvider`): returns only today's instances, sorted, capped at 10; returns empty without permission.
  - `FeatureRequirementsReaderTest`: each feature's requirement flips with the corresponding Robolectric permission or shadow state.
- [ ] **Step 2:** Run `./gradlew :domain:test :integration:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement; bind `CalendarSource`, `DeviceLock` and the gate's requirement lambda (`FeatureRequirementsReader::isMet`, with Weather's requirement `true` for now) in `AppModule`/`IntegrationModule`; the gate's `switchedOn` lambda reads the five switches from `SettingsRepository` (`firstOrNull` of the settings flow).
- [ ] **Step 4:** Run the same command plus `:app:compileDebugKotlin`. Expected: PASS.
- [ ] **Step 5:** Commit `feat: calendar by voice, only when switched on and permitted`.

---

### Task 6: Notification reading (domain and Android)

**Files:**
- Modify `command/Command.kt` (the `ReadNotifications(from: String?)` command already exists from Task 3), `Lexicon.kt`, `CommandParser.kt`, `Phrases.kt`, `RuleAssistantEngine.kt`.
- Create `integration/.../notifications/NotificationStore.kt`, `KattappaNotificationListener.kt`.
- Modify `integration/src/main/AndroidManifest.xml` (listener service with `android.permission.BIND_NOTIFICATION_LISTENER_SERVICE`, `exported="true"`, intent filter `android.service.notification.NotificationListenerService`), `IntegrationModule.kt`, `AppModule.kt`.
- Test: `CommandParserTest`, `PhrasesTest`, `RuleAssistantEngineTest`, `NotificationStoreTest`, `KattappaNotificationListenerTest` (Robolectric).

**Interfaces:**
- Consumes: Task 2 types; `NotificationSource`, `FeatureGate`.
- Produces:
  - `@Singleton class NotificationStore : NotificationSource` with `fun add(item: NotificationItem)`, `fun remove(key: String)`, `fun clear()`, `override fun recent(): List<NotificationItem>` (newest first, at most 50). `add` takes a `key` too: `fun add(key: String, item: NotificationItem)` so updates replace and removals match.
  - `KattappaNotificationListener : NotificationListenerService` (Hilt `@AndroidEntryPoint`): on `onNotificationPosted` it does nothing unless `gate.isEnabled(Notifications)`; it skips `FLAG_ONGOING_EVENT`, group summaries, `IMPORTANCE_LOW` or lower, and its own package; sender comes from the `MessagingStyle` last message when present, else the title; on `onNotificationRemoved` it removes the key; on `onListenerDisconnected` and whenever the gate is off it clears the store. It never logs notification content.
  - Parser: `ReadNotifications(from)`; `Phrases.notificationsSummary(items: List<NotificationItem>, l: AppLanguage): String`, `Phrases.notificationsFrom(sender: String, texts: List<String>, l)`, `Phrases.noNotifications(l)`, `Phrases.noNotificationsFrom(sender: String, l)`.

- [ ] **Step 1: Write failing tests:**
  - Parser: `what messages arrived` → `ReadNotifications(null)`; `read messages from harsh` → `ReadNotifications("harsh")`; `read harsh's message` → `ReadNotifications("harsh")`; Hindi `हर्ष का मैसेज पढ़ो` → `ReadNotifications("हर्ष")`; `send a message to harsh` is still `Message`, not `ReadNotifications`.
  - Store: `capsAt50_dropsOldest`; `sameKeyReplaces`; `removeByKey`; `clear`; `newestFirst`.
  - Listener (Robolectric, posting `StatusBarNotification` instances to the service with a fake gate): `switchOff_storesNothing`; `ongoing_isExcluded`; `groupSummary_isExcluded`; `silent_isExcluded`; `ownPackage_isExcluded`; `messagingStyle_usesTheSenderName`; `removed_leavesStore`; `gateTurnsOff_clearsTheStore` (Review Focus 5).
  - Engine: `notifications_whenOff_saysOff_andReadsNothing`; `notifications_accessRevoked_saysOff` (Review Focus 1); `notifications_whileLocked_asksToUnlock` (Review Focus 3); `notifications_summary_countsPerApp` ("You have 3 notifications: 2 from WhatsApp, 1 from Gmail."); `notifications_fromSender_readsTheirLatestText` (matcher decides the sender, so "harsj" still finds Harsh through `NameMatcher.exact`); `notifications_none_saysNone`; `notifications_fromSenderWithNone_saysNoneFromThem`.
- [ ] **Step 2:** Run `./gradlew :domain:test :integration:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement; bind `NotificationSource` to the singleton `NotificationStore` in `IntegrationModule` (replacing the Task 2 placeholder).
- [ ] **Step 4:** Run the same command plus `:app:compileDebugKotlin`. Expected: PASS.
- [ ] **Step 5:** Commit `feat: read notifications by voice, in memory only, only when switched on`.

---

### Task 7: The briefing, built from the enabled sources (domain)

**Files:**
- Create `domain/.../feature/BriefingBuilder.kt`, `BriefingSchedule.kt`.
- Modify `Lexicon.kt`/`CommandParser.kt` (the `Command.Briefing` already exists), `Phrases.kt`, `RuleAssistantEngine.kt`, `conversation/ConversationController.kt`.
- Test: `BriefingBuilderTest`, `BriefingScheduleTest`, `RuleAssistantEngineTest`, `CommandParserTest`, `ConversationControllerTest`.

**Interfaces:**
- Consumes: `FeatureServices` (Task 2), the weather, calendar and notification phrases (Tasks 3, 5, 6).
- Produces:
  - `class BriefingBuilder(private val services: FeatureServices, private val today: () -> LocalDateTime, private val zone: ZoneId)` with `suspend fun build(language: AppLanguage): String`. Rules: the date line is always first. For each source in `services.briefingSources()`: skipped with a spoken reason when its feature is not enabled (`Off`), the phone is locked and the source is Calendar or Notifications (`Locked`), or Weather is `Unreachable`/`NoLocation` (`Failed`); otherwise its text is added. Skipped sources are named at the end: "I skipped your calendar because it is off."
  - `Phrases.briefingIntro(date: LocalDate, l)`, `Phrases.briefingSkipped(source: BriefingSource, reason: SkipReason, l)`; `enum class SkipReason { Off, Locked, Failed }`.
  - `fun nextBriefingTime(now: ZonedDateTime, minutesOfDay: Int): ZonedDateTime` in `BriefingSchedule.kt`: today at that time if it is still in the future, else tomorrow, correct across DST changes.
  - `fun shouldAutoSpeak(now: ZonedDateTime, briefingMinutes: Int, lastSpokenDay: String?, autoSpeakOn: Boolean, ringerNormal: Boolean, inCall: Boolean): Boolean`: true only when auto-speak is on, it is past today's briefing time, `lastSpokenDay` is not today, the ringer is normal and no call is active.
  - `ConversationController.present(text: String, speak: Boolean)`: shows `text` as the reply line and speaks it only when `speak` is true (used for the briefing when the phone is silent).

- [ ] **Step 1: Write failing tests:**
  - Builder: `dateAlwaysFirst`; `allSourcesEnabled_includesWeatherCalendarNotifications_inThatOrder`; `locked_givesDateAndWeather_namesCalendarAndNotificationsAsSkippedLocked` (Review Focus 3); `weatherUnreachable_isSkippedWithFailedReason`; `everySourceOff_stillSpeaksTheDate_andNamesEachSkip` (Review Focus 4); `onlySelectedSources_areUsed` (`briefingSources` = {Weather}: the calendar fake records zero calls); `nothingIsSpoken_thatWasNotFetched`.
  - Schedule: `nextBriefingTime_laterToday_isToday`; `…_alreadyPassed_isTomorrow`; `…_exactlyNow_isTomorrow`; `…_acrossDstSpringForward_stays0800Local` (use `Europe/London` and a date around the clock change); `shouldAutoSpeak` table: all conditions true → true; each single condition false (switch off, before the time, already spoken today, ringer not normal, in call) → false.
  - Engine: `briefing_whenBriefingSwitchOff_saysOff`; `briefing_whenOn_returnsBuilderText`; parser: `give me today's briefing`, `ब्रीफिंग`, `બ્રીફિંગ` → `Command.Briefing`.
  - Controller: `present_withSpeakFalse_showsTextAndNeverSpeaks`; `present_withSpeakTrue_speaksIt`.
- [ ] **Step 2:** Run `./gradlew :domain:test`. Expected: FAIL.
- [ ] **Step 3:** Implement. The engine's `Command.Briefing` branch checks `gate.isEnabled(Briefing)` then returns `BriefingBuilder.build`.
- [ ] **Step 4:** Run `./gradlew :domain:test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(domain): morning briefing built only from enabled sources, with honest skips`.

---

### Task 8: The briefing job, notification and auto-speak (Android)

**Files:**
- Create `app/src/main/kotlin/com/kattappa/assistant/briefing/BriefingWorker.kt`, `BriefingScheduler.kt`, `BriefingNotifier.kt`; `integration/.../system/AndroidSpeakGuard.kt`.
- Modify `app/.../KattappaApp.kt`, `app/.../HomeActivity.kt`, `app/src/main/AndroidManifest.xml` (deep link `kattappa://briefing`), `feature/launcher/.../HomeViewModel.kt`, `app/.../di/AppModule.kt`.
- Test: `BriefingSchedulerTest` (WorkManager test helpers), `BriefingWorkerTest`, `AndroidSpeakGuardTest`, `HomeViewModelTest` additions.

**Interfaces:**
- Consumes: `nextBriefingTime`, `shouldAutoSpeak`, `BriefingBuilder`, `FeatureGate` (Tasks 2 and 7); `SettingsRepository` fields (Task 1).
- Produces:
  - `class BriefingScheduler(context: Context, clock: () -> ZonedDateTime)` with `fun schedule(minutesOfDay: Int)` (a unique one-time `BriefingWorker` request named `"kattappa-briefing"` with the initial delay from `nextBriefingTime`, replacing any earlier one) and `fun cancel()`.
  - `@HiltWorker class BriefingWorker : CoroutineWorker`: re-checks `gate.isEnabled(Briefing)`; when not enabled it posts nothing and does **not** reschedule; when enabled it posts the notification "Good morning, your briefing is ready" (language from settings) via `BriefingNotifier`, then reschedules the next day. The notification's tap opens `kattappa://briefing`. The worker never builds or stores the briefing content.
  - `interface SpeakGuard { fun ringerNormal(): Boolean; fun inCall(): Boolean }` in `:domain` (`AudioManager.ringerMode == RINGER_MODE_NORMAL`; `AudioManager.mode` is `MODE_IN_CALL`, `MODE_IN_COMMUNICATION` or `MODE_RINGTONE`) with `AndroidSpeakGuard` in `:integration`.
  - `KattappaApp` observes settings: schedule when `briefingOn` and `gate.isEnabled(Briefing)`, else `cancel()`.
  - `HomeViewModel.onBriefingRequested()`: builds and presents the briefing through `ConversationController.present` (speaking it only if `ringerNormal() && !inCall()`), then stores `lastBriefingDay`. `HomeViewModel.onResume()` additionally calls this automatically when `shouldAutoSpeak(...)` is true.

- [ ] **Step 1: Write failing tests:**
  - Scheduler: `schedule_enqueuesOneUniqueRequest_withTheRightDelay`; `scheduleTwice_replacesTheFirst`; `cancel_removesIt`.
  - Worker: `gateOff_postsNothing_andDoesNotReschedule` (Review Focus 1); `gateOn_postsOneNotification_andReschedulesTomorrow`; `notificationText_isTheLocalisedGoodMorning`; `noBriefingContent_isStoredAnywhere`.
  - `AndroidSpeakGuardTest`: ringer modes and audio modes map correctly.
  - `HomeViewModelTest`: `autoSpeak_firstResumeAfterTheTime_speaksOnce_thenNotAgainToday`; `autoSpeakOff_neverSpeaksOnResume`; `silentRinger_showsTheTextButDoesNotSpeak`; `briefingNotificationTap_presentsTheBriefing`; `briefingSwitchOff_onResume_doesNothing`.
- [ ] **Step 2:** Run `./gradlew :app:testDebugUnitTest :feature:launcher:testDebugUnitTest :integration:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement. The notification channel `briefing` is created only when the first briefing is posted. `HomeActivity` forwards the `kattappa://briefing` intent to `HomeViewModel.onBriefingRequested()`.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit `feat: morning briefing notification and auto-speak, only while switched on`.

---

### Task 9: The power-button assistant (Android)

**Files:**
- Create `integration/.../assistant/KattappaVoiceInteractionService.kt`, `KattappaSessionService.kt`, `KattappaSession.kt`; `integration/src/main/res/xml/voice_interaction_service.xml`.
- Modify `integration/src/main/AndroidManifest.xml` (both services with `android.permission.BIND_VOICE_INTERACTION`, the `android.service.voice.VoiceInteractionService` intent filter and meta-data), `app/.../HomeActivity.kt` (handle action `com.kattappa.assistant.LISTEN`), `feature/launcher/.../HomeViewModel.kt` (`onAssistLaunched()`), `integration/.../system/SystemIntents.kt` (`defaultAssistantSettings()`).
- Test: `KattappaSessionTest` (Robolectric), `SystemIntentsTest`, `HomeViewModelTest` addition.

**Interfaces:**
- Consumes: `FeatureGate` (Task 2); the assistant requirement in `FeatureRequirementsReader` (Task 5).
- Produces:
  - `KattappaSession(context, gate)`: `onShow` starts `HomeActivity` with action `com.kattappa.assistant.LISTEN` through `startAssistantActivity`, but **only if** `gate.isEnabled(PowerButton)`; otherwise it calls `hide()` and `finish()` without any UI.
  - `SystemIntents.defaultAssistantSettings(): Intent` → `Settings.ACTION_VOICE_INPUT_SETTINGS`.
  - `HomeViewModel.onAssistLaunched()`: if idle, behaves like a core tap (starts listening).

- [ ] **Step 1: Write failing tests:**
  - `switchOn_roleHeld_onShow_startsHomeWithListenAction`.
  - `switchOff_roleHeld_onShow_startsNothing_andFinishes` (Review Focus 6).
  - `switchOn_roleNotHeld_isNotEnabled` (via the gate; the service is never invoked, the switch reads off).
  - `HomeViewModel`: `onAssistLaunched_whileIdle_startsListening`; `…_whileSpeaking_stopsSpeechAndListens`; `…_whenMicDenied_showsThePermissionPrompt`.
  - `defaultAssistantSettings_actionIsVoiceInputSettings`.
- [ ] **Step 2:** Run `./gradlew :integration:testDebugUnitTest :feature:launcher:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement; sensitive actions already need unlock through the engine's lock checks, so no extra lock handling is added here. Note in `docs/decisions.md` that Nothing OS behaviour is verified on the phone and the fallback is an `ACTION_ASSIST` activity.
- [ ] **Step 4:** Run the same command, then `./gradlew lintDebug` for the manifest. Expected: PASS, 0 lint errors.
- [ ] **Step 5:** Commit `feat(integration): power-button assistant session, inert unless switched on`.

---

### Task 10: Settings: the Assistant features section and setup flows

**Files:**
- Create `feature/settings/.../AssistantFeaturesPanel.kt`, `FeatureSetupSheets.kt`.
- Modify `SettingsViewModel.kt`, `SettingsUiState.kt`, `SettingsScreen.kt`, `app/.../di/AppModule.kt` (gate requirement for Weather = saved place exists).
- Test: `SettingsViewModelTest` additions, `FeatureSetupTest`.

**Interfaces:**
- Consumes: `FeatureGate`, `FeatureState` (Task 2); settings fields and setters (Task 1); `CityGeocoder`, `DeviceLocation` (Task 4); `SystemIntents` (Tasks 5 and 9); `FeatureRequirementsReader`.
- Produces:
  - `SettingsUiState.features: List<FeatureRow>` with `data class FeatureRow(val feature: AssistantFeature, val state: FeatureState, val detail: String?)` (detail examples: "Ahmedabad", "08:00", "Notifications access needed").
  - `SettingsViewModel`: `onFeatureToggle(feature, on)`: off → `setFeatureOn(feature, false)`; on with the requirement already met → stores true; on with the requirement missing → emits a `FeatureSetupEvent` (`RequestPermission(permission)`, `OpenSystemScreen(intent)`, `ChooseWeatherPlace`, `ChooseBriefingOptions`) and remembers the feature as `pending`; `onFeaturePermissionResult(granted)` and `onResume()` re-read the real requirement and, if met and a feature is `pending`, store it as on and clear `pending`; a denied permission clears `pending` and leaves the switch off. Plus `searchCity(query)`, `choosePlace(place)`, `useMyLocation()`, `setBriefingTime(minutes)`, `toggleBriefingSource(source)`, `setBriefingSpeak(on)`.
  - UI: a panel per feature in the existing HUD style; weather shows the place and a "Change place" action; briefing shows the time, three source checkboxes and the "Speak it aloud" switch; notification reading and power-button rows show a short instruction ("Open notification access, find KATTAPPA, switch it on; if it is greyed out choose Allow restricted settings") and a button to the right system screen.

- [ ] **Step 1: Write failing tests:**
  - `allFiveSwitches_startOff`.
  - `toggleOn_whenRequirementMet_turnsOnImmediately` (Calendar with permission granted in the fake status).
  - `toggleOn_whenPermissionMissing_asksForIt_andStaysOffUntilGranted`; `permissionDenied_staysOff_andClearsPending`.
  - `notificationsOn_sendsToAccessScreen_thenTurnsOnOnResumeOnceGranted`; `…_notGrantedOnResume_staysOff`.
  - `powerButton_sendsToDefaultAssistantScreen_thenOnResumeOnceRoleHeld`.
  - `weather_choosingAPlace_savesIt_andTurnsOn`; `weather_useMyLocation_needsLocationPermission_savesTheReading`; `weather_citySearchWithNoResults_showsNoMatches`.
  - `briefing_needsNotificationPermission_thenAsksTimeAndSources`; `briefingTime_isSaved`; `briefingSources_canBeToggled_butNotAllRemovedWithoutWarning` (removing the last source is allowed and shown as "date only").
  - `switchReadsOff_whenRequirementIsRevoked_evenIfStoredOn` (Review Focus 1).
  - `turningAFeatureOff_storesOff_immediately`.
- [ ] **Step 2:** Run `./gradlew :feature:settings:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run `./gradlew :feature:settings:testDebugUnitTest :app:testDebugUnitTest`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(settings): Assistant features section with guided, opt-in setup`.

---

### Task 11: Setup "Extras" step

**Files:**
- Modify `feature/onboarding/.../OnboardingStep.kt` (add `Extras` after `Contacts`), `OnboardingScreen.kt`, `OnboardingViewModel.kt`.
- Test: `OnboardingViewModelTest` updates.

**Interfaces:**
- Produces: `OnboardingStep.Extras`; `isSatisfied(Extras, …)` is always false (it requests nothing); the screen explains weather, calendar, notification reading, the morning briefing and the power button, says "All off until you turn them on in Settings", and offers only Continue. Summary adds no rows for these features.

- [ ] **Step 1: Write failing tests:** `stepOrder` now lists `Extras` right after `Contacts`; `extras_isNeverSatisfied`; `extras_requestsNoPermission` (the screen's grant callback for this step is a no-op); `summary_unchanged` (still six rows).
- [ ] **Step 2:** Run `./gradlew :feature:onboarding:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit `feat(onboarding): optional Extras step that requests nothing`.

---

### Task 12: Version 0.4.0, wording, checks and device guide

**Files:**
- Modify `gradle.properties` (`kattappa.versionName=0.4.0`), `CHANGELOG.md` (`## [0.4.0]`), `README.md` (status table and capability paragraph), `docs/decisions.md`, the wording-review generator output (`docs/phase3-wording-review.md`, regenerated) so the new Phase 4 phrases appear.
- Create `docs/phase4-device-check.md`.

- [ ] **Step 1:** Write the changelog and README text: all five features are opt-in; list what each needs; state notification text is memory-only; the briefing auto-speak switch is separate. `docs/phase4-device-check.md` lists, for the Nothing Phone (2a): each switch on and off; permission denied and later revoked; weather with Wi-Fi off; calendar while locked; notification reading with and without "Allow restricted settings"; the briefing at a time two minutes ahead; auto-speak with the ringer on and silent; holding the power button with the switch on, off, and with the role held but the switch off; confirmation that nothing runs while off (no listener binding, no scheduled work: `adb shell dumpsys jobscheduler` shows no KATTAPPA briefing job).
- [ ] **Step 2:** Run `./gradlew testDebugUnitTest :core:common:test :domain:test`; if it fails once with a Robolectric flake, rerun the failing module alone and report both results. Expected: all pass.
- [ ] **Step 3:** Run `./gradlew lintDebug`. Expected: 0 errors.
- [ ] **Step 4:** Run `./gradlew assembleRelease`; verify the APK with `apksigner verify --print-certs` (the SHA-256 must equal `kattappa.releaseCertSha256`) and `aapt2 dump badging` (versionName 0.4.0, versionCode 400).
- [ ] **Step 5:** Emulator (typed commands via the long-press field): "what's the weather" with weather off (must say it is off, with no network call and no permission dialog), then turn Weather on in Settings and pick a typed city; "what's on my calendar" off and on; Settings shows all five switches off on a fresh install; screenshots into `docs/screenshots/phase4/`; record results in `docs/phase4-device-check.md`.
- [ ] **Step 6:** Commit `build: version 0.4.0`; fast-forward `main` with `git fetch . phase-4-assistant:main`.
