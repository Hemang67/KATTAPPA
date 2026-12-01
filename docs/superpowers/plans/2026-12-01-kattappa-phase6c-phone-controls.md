# Phase 6c: phone controls and double-tap lock Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans (native) to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax.

**Goal:** KATTAPPA can lock the phone (by voice and by a double-tap on Home) and obeys a set of everyday phone commands: brightness, media keys, battery level, screenshot, quick settings, notification shade, and opening the right Settings screen for hotspot, Wi-Fi, Bluetooth, airplane mode, NFC and location.

**Architecture:** One new opt-in feature, `AssistantFeature.PhoneLock` ("Phone lock"), switched on in Settings and satisfied only while KATTAPPA's accessibility service is enabled. The service does nothing but call `performGlobalAction` (lock screen, screenshot, notification shade, quick settings); it declares no event types and cannot read the screen. All other commands run through the existing `ActionExecutor`.

**Tech Stack:** Kotlin, Compose, Hilt, Robolectric/JUnit/Truth, the `test_device` emulator.

**Spec:** `docs/superpowers/specs/2026-12-01-kattappa-phase6-sci-fi-redesign-design.md` (section 7, phase "6c"). Android cannot flip hotspot, Wi-Fi, Bluetooth, airplane mode, NFC or location for an app: those commands open the matching Settings screen and KATTAPPA says so, never "hotspot on".

## Global Constraints

- minSdk 31 (accessibility `GLOBAL_ACTION_LOCK_SCREEN` needs API 28, screenshot API 28); lint 0 errors; English only.
- Off means off: `PhoneLock` follows `FeatureGate` (switch on AND service enabled, read on every call). Brightness asks for "Modify system settings" only when first used, never at install.
- Reply wording never claims more than happened ("Opening hotspot settings.", never "Hotspot on.").
- Locked phone: harmless tweaks (brightness, media, battery) run; anything that opens a screen or needs the unlocked phone says "unlock first" (`LockPolicy`, exhaustive `when`).
- The accessibility service declares `android:canRetrieveWindowContent="false"` and no event types; it has no label text that suggests reading the screen.
- Nothing in docs/, README, CHANGELOG or app text describes private owner gestures. The double-tap is "lock the phone" in plain words only.
- No commits until the owner asks.

## Review Focus

1. Double-tap in the excluded area (agreed privately with the owner) must not lock the phone (Task 4 test).
2. A hold on the core, a single tap, or a swipe must not lock it (Task 4).
3. PhoneLock off or the service not enabled: "lock my phone" and the double-tap do nothing and the reply says what to switch on (Tasks 1, 3).
4. Brightness without the "Modify system settings" access: the reply asks for it and opens the right screen, nothing changes (Task 3).
5. A hotspot request never claims success (Task 1 phrase test).

---

### Task 1: Commands, actions, phrases and the lock policy (domain)

**Files:**
- Modify: `domain/.../command/Command.kt`, `Lexicon.kt`, `CommandParser.kt`, `domain/.../AssistantEngine.kt` (`AssistantAction`), `domain/.../Phrases.kt`, `domain/.../engine/RuleAssistantEngine.kt`, `domain/.../engine/LockPolicy.kt`, `domain/.../feature/AssistantFeature.kt`
- Test: `CommandParserTest.kt`, `RuleAssistantEngineTest.kt`, `LockPolicyTest.kt`, `PhrasesTest.kt` (add cases)

**Interfaces:**
- Produces: `enum class SystemPanel { Main, WiFi, Bluetooth, Hotspot, Airplane, Nfc, Location }`; `enum class BrightnessChange { Up, Down, Max, Min }`; `enum class MediaKey { PlayPause, Next, Previous }`; `enum class GlobalPhoneAction { Lock, Screenshot, Notifications, QuickSettings }`; `Command.Brightness(change)`, `Command.Media(key)`, `Command.BatteryLevel`, `Command.PhoneAction(action: GlobalPhoneAction)`; matching `AssistantAction.Brightness`, `.Media`, `.BatteryLevel`, `.PhoneAction`; `AssistantFeature.PhoneLock`; `ActionResult.NeedsPermission("write_settings")` for brightness; `Phrases` functions for each reply.

- [ ] **Step 1: Write failing tests.** Parser: "lock my phone", "lock the phone", "lock screen" → `PhoneAction(Lock)`; "brightness up", "increase brightness", "make it brighter" → `Brightness(Up)`; "brightness down", "dim the screen" → `Down`; "maximum brightness" → `Max`; "minimum brightness" → `Min`; "pause", "pause the music", "play" , "play the music", "resume music" → `Media(PlayPause)`; "next song" → `Media(Next)`; "previous song" → `Media(Previous)`; "battery level", "how much battery" → `BatteryLevel`; "take a screenshot" → `PhoneAction(Screenshot)`; "open quick settings" → `QuickSettings`; "show notifications"/"pull down the notification shade" → `Notifications` (and "what messages arrived" stays `ReadNotifications`); "turn on hotspot", "hotspot settings", "open hotspot" → `OpenSystemSettings(Hotspot)`; "airplane mode" → `Airplane`; "turn on NFC" → `Nfc`; "location settings" → `Location`; "turn off wifi" → `WiFi` (existing words keep working); "volume up" and "open call of duty" still parse as before. Engine: `PhoneLock` off → "lock my phone" replies `Phrases.featureOff(PhoneLock)` and returns no action; on → action `PhoneAction(Lock)`. Hotspot reply (after the executor hands off) is exactly "Opening hotspot settings." and never contains "on" as a state. LockPolicy: Brightness, Media, BatteryLevel allowed while locked; `PhoneAction(Screenshot|Notifications|QuickSettings)` and every `OpenSystemSettings` not.
- [ ] **Step 2: Run to see failure.** `./gradlew :domain:test`. Expected: compile errors.
- [ ] **Step 3: Implement** the types, lexicon words, parser branches (placed before `settings`/`flashlight`/`volume` where words overlap: "notification shade"/"quick settings"/"hotspot"/"airplane"/"nfc"/"location" before the generic settings branch; "play"/"pause"/"next"/"previous" only with a media noun or alone), engine branches and phrases; classify in `LockPolicy`.
- [ ] **Step 4: Run.** `./gradlew :domain:test`. Expected: PASS.

---

### Task 2: The "Phone lock" feature switch and the accessibility service

**Files:**
- Create: `integration/.../phone/PhoneControl.kt` (interface + registry), `integration/.../phone/KattappaAccessibilityService.kt`, `integration/src/main/res/xml/accessibility_service_config.xml`, `integration/src/main/res/values/strings.xml`
- Modify: `integration/src/main/AndroidManifest.xml`, `integration/.../system/FeatureRequirementsReader.kt` (+ `isAccessibilityEnabled`), `core/data/.../AssistantSettings.kt`, `FeatureGateWiring.kt`, `DataStoreSettingsRepository.kt`, `InMemorySettingsRepository.kt` (feature name `PhoneLock`), `feature/settings/.../SettingsViewModel.kt`, `AssistantFeaturesPanel.kt`, `SettingsScreen.kt`, `Phrases.featureOff`
- Test: `integration/src/test/.../phone/PhoneControlTest.kt`, `AccessibilityManifestTest.kt`, `FeatureGateWiringTest`, `AssistantFeaturesViewModelTest` (add cases)

**Interfaces:**
- Produces: `interface PhoneControl { fun lockScreen(): Boolean; fun screenshot(): Boolean; fun notifications(): Boolean; fun quickSettings(): Boolean; fun isConnected(): Boolean }`; `object PhoneControlRegistry : PhoneControl` that forwards to the connected service (false / not connected when none); `FeatureSetupEvent.OpenAccessibilitySettings`.

- [ ] **Step 1: Failing tests.** `PhoneControlTest`: with no service every call returns false and `isConnected()` false; with a registered fake `GlobalActionPerformer`, `lockScreen()` performs `GLOBAL_ACTION_LOCK_SCREEN`, `screenshot()` `GLOBAL_ACTION_TAKE_SCREENSHOT`, `notifications()` `GLOBAL_ACTION_NOTIFICATIONS`, `quickSettings()` `GLOBAL_ACTION_QUICK_SETTINGS`; unregistering disconnects. Manifest test: the service is exported with `android.permission.BIND_ACCESSIBILITY_SERVICE`, the accessibility-service intent filter, and its config has `canRetrieveWindowContent="false"`, `accessibilityEventTypes` empty/`typeNone`, no `accessibilityFlags` that read content. Gate/settings: `PhoneLock` appears in the feature rows; turning it on without the service enabled raises `OpenAccessibilitySettings` and stays off; after the service is enabled and the screen resumes, it turns on; turning it off works; `FeatureGate.isEnabled(PhoneLock)` is false whenever the service is not enabled even with the switch on.
- [ ] **Step 2: Run to see failure.** Expected: compile errors.
- [ ] **Step 3: Implement.** The service holds a `GlobalActionPerformer` (the service itself) in the registry between `onServiceConnected` and `onUnbind`/`onDestroy`; `isAccessibilityEnabled(context)` reads `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES` for this service's component; `FeatureRequirementsReader.isMet(PhoneLock)` uses it. Settings row: title "Phone lock", subtitle "Lock the phone by voice, and by double-tapping the home screen", note explaining Android's Accessibility screen (and "Allow restricted settings" in KATTAPPA's App info when the switch is greyed out), saying the service only presses the lock-screen button and cannot read the screen.
- [ ] **Step 4: Run.** `./gradlew :integration:testDebugUnitTest :core:data:testDebugUnitTest :feature:settings:testDebugUnitTest`. Expected: PASS.

---

### Task 3: Carrying out the commands (executor)

**Files:**
- Modify: `integration/.../actions/AndroidActionExecutor.kt`, `integration/.../system/SystemIntents.kt`, `integration/src/main/AndroidManifest.xml` (`WRITE_SETTINGS`), `app/.../di/AppModule.kt` / `IntegrationModule.kt` if the executor needs `PhoneControl`
- Test: `integration/src/test/.../actions/AndroidActionExecutorTest.kt` (add cases)

**Interfaces:** Consumes `PhoneControl`, the new `AssistantAction`s. `Brightness` without `Settings.System.canWrite` → `ActionResult.NeedsPermission("write_settings")` after opening `ACTION_MANAGE_WRITE_SETTINGS` for KATTAPPA; with it, sets `SCREEN_BRIGHTNESS` in steps of 20% (Up/Down), 100% (Max), 5% (Min), switching `SCREEN_BRIGHTNESS_MODE` to manual. `Media` dispatches `KEYCODE_MEDIA_PLAY_PAUSE`/`NEXT`/`PREVIOUS` down+up via `AudioManager.dispatchMediaKeyEvent`. `BatteryLevel` reads `BatteryManager.BATTERY_PROPERTY_CAPACITY` and reports via the reply. `PhoneAction` → `PhoneControl` result (false → `Unavailable`). Panels: `Hotspot` → `com.android.settings/.TetherSettings` with fallback `ACTION_WIRELESS_SETTINGS`; `Airplane` → `ACTION_AIRPLANE_MODE_SETTINGS`; `Nfc` → `ACTION_NFC_SETTINGS`; `Location` → `ACTION_LOCATION_SOURCE_SETTINGS`.

- [ ] **Step 1: Failing tests** (Robolectric): brightness steps, clamped 0..255 with a minimum of 5%; without write access nothing is written and a settings intent is started; media key events reach the `AudioManager` shadow; every panel starts an intent with the expected action; `PhoneAction` with no service returns `Unavailable`; with a fake `PhoneControl` returns `Done`.
- [ ] **Step 2: Run to see failure.** `./gradlew :integration:testDebugUnitTest --tests "*AndroidActionExecutorTest*"`.
- [ ] **Step 3: Implement.** Engine `describe` maps results to the Task 1 phrases (including "Allow KATTAPPA to change settings first" for the permission case and "Turn on Phone lock in Settings" for `Unavailable` lock).
- [ ] **Step 4: Run.** Expected: PASS.

---

### Task 4: Double-tap lock on Home

**Files:**
- Create: `feature/launcher/.../DoubleTapDetector.kt`
- Modify: `feature/launcher/.../HomeScreen.kt`, `HomeViewModel.kt`
- Test: `DoubleTapDetectorTest.kt`, `HomeLayoutTest.kt`, `HomeQuietTest.kt` (add cases)

**Interfaces:** `class DoubleTapDetector(clock: () -> Long, gapMillis: Long = 350L) { fun onTap(inExcludedArea: Boolean): Boolean }` (true on the second tap of a pair; a tap in the excluded area resets the count and never triggers); `HomeScreen(..., onDoubleTapLock: () -> Unit = {})`; `HomeViewModel.onDoubleTapLock()`: if `PhoneLock` is enabled, calls `PhoneControl.lockScreen()` (a haptic `double()` on success); otherwise does nothing.

- [ ] **Step 1: Failing tests.** Detector: two taps within the gap → true once, then the count restarts; a slow second tap → false; an excluded-area tap in between resets; two taps there → false. Layout: `performTouchInput { doubleClick(...) }` in the middle area (on the core) calls `onDoubleTapLock` once; in the excluded area never; a single tap never; a hold never. ViewModel: switch on + service → lock requested; off → not.
- [ ] **Step 2: Run to see failure.** `./gradlew :feature:launcher:testDebugUnitTest`.
- [ ] **Step 3: Implement.** A pointer-input on the Home content box that reads taps (down and up within the touch slop and under the long-press timeout, `requireUnconsumed = false`) with the y position, so it works over the core as well; no label, no click action.
- [ ] **Step 4: Run.** Expected: PASS.

---

### Task 5: Notes, version and the whole-build check

**Files:** `docs/phase6c-device-check.md`, `CHANGELOG.md`, `docs/decisions.md`.

- [ ] **Step 1:** Device-check table for the phone: the Accessibility switch walk; "lock my phone"; double-tap; brightness (including the first-use permission); media keys with a music app; battery; screenshot; quick settings; each panel opens the right screen; locked-phone behaviour. Changelog entry. Decision rows (accessibility service scope; panels are opened, never flipped).
- [ ] **Step 2:** `./gradlew testDebugUnitTest :core:common:test :domain:test lintDebug assembleDebug --console=plain`. Expected: BUILD SUCCESSFUL, lint 0 errors.
