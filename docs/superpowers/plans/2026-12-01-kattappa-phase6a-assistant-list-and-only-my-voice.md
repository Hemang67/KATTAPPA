# Phase 6a: assistant list fix and a visible "Only my voice" Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** KATTAPPA appears under Android's "Default digital assistant app", and "Only my voice" is its own always-visible Settings section.

**Architecture:** Add one exported `ACTION_ASSIST` activity in `:integration` that forwards to the existing listening overlay through the existing `AssistRouter` gate (so it does nothing unless the owner switched the trigger on and holds the role). Move the `OnlyMyVoice` composable out of the Wake word panel into its own Settings panel, with a short guide when the wake word is not set up yet.

**Tech Stack:** Kotlin, Compose, Hilt entry points, Robolectric/JUnit/Truth, an emulator (`test_device` AVD).

**Spec:** `docs/superpowers/specs/2026-12-01-kattappa-phase6-sci-fi-redesign-design.md` (section 9, "The two bugs"; section 11, phase 6a).

## Global Constraints

- minSdk 31, targetSdk 36, compileSdk 37.2; lint stays at 0 errors.
- Every capability stays off until the owner switches it on (`FeatureGate`); a new entry point must route through `AssistRouter`/`FeatureGate`, never straight to the overlay.
- The assistant role keeps naming NO recognition service (`voice_interaction_service.xml` is not touched): it must not change the phone's default speech recogniser. After this phase `adb shell settings get secure voice_recognition_service` must be unchanged.
- Private details of how the owner operates KATTAPPA are never written in `docs/`, the README, CHANGELOG, app text or commit messages.
- Run Android tools with `ANDROID_USER_HOME=D:\.android ANDROID_EMULATOR_HOME=D:\.android ANDROID_AVD_HOME=D:\.android\avd`; do not set `ANDROID_SDK_HOME`.
- Commit only when the owner has said so; each task ends with a checkpoint, and the commit step is skipped until they do.

## Review Focus

1. The assist entry is started while the owner's switch is off or the role is lost: it must show nothing and finish (covered by `AssistRouterTest` plus Task 1's manifest test: translucent, no history, not in recents, so no flash).
2. Only my voice is enrolled but the wake word was later turned off: its controls (Delete my voice, Re-enrol) must stay reachable, not be replaced by the guide.
3. Only my voice switch is on and the wake word goes off: the "not checking right now" warning must still show.
4. Neither the wake word nor Only my voice is set up: the panel shows a guide and one button that starts the wake-word setup walk, not a dead switch.
5. Everything is on: the panel looks and behaves exactly as the old nested one did.

---

### Task 1: An `ACTION_ASSIST` entry so KATTAPPA is listed as an assistant

**Files:**
- Create: `integration/src/main/kotlin/com/kattappa/assistant/integration/assistant/AssistEntryActivity.kt`
- Modify: `integration/src/main/AndroidManifest.xml` (inside `<application>`, next to the voice interaction service)
- Test: `integration/src/test/kotlin/com/kattappa/assistant/integration/assistant/AssistEntryManifestTest.kt`
- Modify (evidence, filled in during the task): `docs/phase6a-device-check.md` (created in Task 3; keep notes until then)

**Interfaces:**
- Consumes: `AssistAccess.router(): AssistRouter` and `AssistRouter.route(trigger: AssistTrigger): Intent?` from `KattappaAssistantServices.kt` / `AssistRouter.kt`; `AssistTrigger.PowerButton`.
- Produces: `class AssistEntryActivity : android.app.Activity`, exported, handling `android.intent.action.ASSIST`.

- [ ] **Step 1: Reproduce the bug on the emulator before changing anything.** Boot `test_device` with the three `ANDROID_*` variables, `./gradlew :app:installDebug`, then `adb shell am start -a android.settings.VOICE_INPUT_SETTINGS`, `adb shell uiautomator dump /sdcard/ui.xml`, `adb pull /sdcard/ui.xml`. Expected: the dump lists other assistants (or none) but no "KATTAPPA". Also run `adb logcat -d | grep -i "VoiceInteractionServiceInfo\|sessionService\|recognitionService"` and note any parse error. Write what you saw (and the Android version of the image) in the task notes. If KATTAPPA IS already listed on the emulator, stop and report: the bug is then phone-specific and the owner must be asked for the Nothing OS behaviour before going further.

- [ ] **Step 2: Write the failing manifest test** `AssistEntryManifestTest` (plain JUnit, reads `src/main/AndroidManifest.xml` from the module directory, same style as `AssistantOverlayManifestTest`). Take the text of the `<activity` element whose `android:name` is `.assistant.AssistEntryActivity`. Tests and assertions:
  - `declaresTheAssistAction`: element contains `android.intent.action.ASSIST` and `android.intent.category.DEFAULT`.
  - `isExported_butLeavesNoTrace`: contains `android:exported="true"`, `android:excludeFromRecents="true"`, `android:noHistory="true"`, `android:theme="@android:style/Theme.Translucent.NoTitleBar"`.
  - `doesNotNameARecognitionService`: the file `integration/src/main/res/xml/voice_interaction_service.xml` does not contain `recognitionService`.

- [ ] **Step 3: Run it to see it fail.** Run: `./gradlew :integration:testDebugUnitTest --tests "*AssistEntryManifestTest*"`. Expected: the first two tests FAIL (element not found); the third passes.

- [ ] **Step 4: Implement `AssistEntryActivity`** in the file above: no layout, no `setContentView`. In `onCreate` it gets `router()` through `EntryPointAccessors.fromApplication(applicationContext, AssistAccess::class.java)`, runs `router.route(AssistTrigger.PowerButton)` in a `CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)` (cancelled in `onDestroy`), starts the returned intent inside `runCatching`, and calls `finish()` in every outcome (null intent, started, or exception). Declare it in the manifest with the attributes the test asserts plus `android:label="KATTAPPA"` and a single intent-filter (ASSIST + DEFAULT).

- [ ] **Step 5: Run the test and lint.** Run: `./gradlew :integration:testDebugUnitTest --tests "*AssistEntryManifestTest*" :integration:lintDebug`. Expected: all three tests PASS, lint 0 errors.

- [ ] **Step 6: Verify on the emulator.** `./gradlew :app:installDebug`; repeat the Step 1 dump. Expected: "KATTAPPA" now appears in the list. Then `adb shell settings get secure voice_recognition_service` before and after choosing KATTAPPA must be identical. With the Power-button switch off, `adb shell am start -n com.kattappa.assistant/com.kattappa.assistant.integration.assistant.AssistEntryActivity` shows nothing and the activity is gone (`adb shell dumpsys activity activities | grep AssistEntry` finds nothing). If KATTAPPA is STILL not listed, do not guess: capture the logcat lines from Step 1's grep and `adb shell cmd role add-role-holder --user 0 android.app.role.ASSISTANT com.kattappa.assistant` output, and report both to the owner.

- [ ] **Step 7: Checkpoint.** Show `git diff --stat`; commit (`fix: list KATTAPPA under Default digital assistant app`) only if the owner has asked for commits.

---

### Task 2: "Only my voice" as its own Settings section

**Files:**
- Create: `feature/settings/src/main/kotlin/com/kattappa/assistant/feature/settings/OnlyMyVoicePanel.kt`
- Modify: `feature/settings/src/main/kotlin/com/kattappa/assistant/feature/settings/WakeWordPanel.kt` (remove the nested `OnlyMyVoice` call at line 61, the private `OnlyMyVoice` composable at 155-222, and the "Delete my voice" block at 70-73; keep every other part)
- Modify: `feature/settings/src/main/kotlin/com/kattappa/assistant/feature/settings/SettingsScreen.kt` (one new `item { OnlyMyVoicePanel(state, featureActions) }` after `items(state.features)` and before `WallpaperPanel`)
- Test: `feature/settings/src/test/kotlin/com/kattappa/assistant/feature/settings/OnlyMyVoiceLeadTest.kt`

**Interfaces:**
- Consumes: `FeatureActions.onToggle: (AssistantFeature, Boolean) -> Unit`, `FeatureActions.onOnlyMyVoice` and the other existing `FeatureActions` members; `SettingsUiState` fields `onlyMyVoiceOn`, `onlyMyVoiceEnabled`, `onlyMyVoiceMissing`, `onlyMyVoiceStrictness`, `speakerModelState`, `enrolled`, `enrol`, `wakeWordMessage`, `wakeWordPhrases`, `features`; `HudPanel`, `HudButton`, `HudSwitch` from the design system.
- Produces: `enum class OnlyMyVoiceLead { NeedsWakeWord, Controls }`; `fun onlyMyVoiceLead(wakeWordEnabled: Boolean, switchOn: Boolean, enrolled: Boolean): OnlyMyVoiceLead`; `fun SettingsUiState.wakeWordEnabled(): Boolean` (true when the `AssistantFeature.WakeWord` row in `features` has `state.enabled`); `@Composable internal fun OnlyMyVoicePanel(state: SettingsUiState, actions: FeatureActions)`.

- [ ] **Step 1: Write the failing test** `OnlyMyVoiceLeadTest`:
  - `neverSetUp_showsTheGuide`: `onlyMyVoiceLead(wakeWordEnabled = false, switchOn = false, enrolled = false)` is `NeedsWakeWord`.
  - `wakeWordOn_showsTheControls`: `(true, false, false)` is `Controls`.
  - `switchOnButWakeWordOff_stillShowsTheControlsAndTheirWarning`: `(false, true, false)` is `Controls`.
  - `enrolledButWakeWordOff_keepsDeleteMyVoiceReachable`: `(false, false, true)` is `Controls`.
  - `everythingOn_showsTheControls`: `(true, true, true)` is `Controls`.

- [ ] **Step 2: Run it to see it fail.** Run: `./gradlew :feature:settings:testDebugUnitTest --tests "*OnlyMyVoiceLeadTest*"`. Expected: FAIL to compile (`onlyMyVoiceLead` undefined).

- [ ] **Step 3: Implement the pure function and the extension** in `OnlyMyVoicePanel.kt`: `Controls` when any of the three flags is true, else `NeedsWakeWord`.

- [ ] **Step 4: Run the test.** Same command. Expected: 5 tests PASS.

- [ ] **Step 5: Implement `OnlyMyVoicePanel`.** Move the existing private `OnlyMyVoice` composable body unchanged into it, wrapped in a `HudPanel` titled "Only my voice" with icon `Icons.Filled.RecordVoiceOver`. When `onlyMyVoiceLead(...)` is `NeedsWakeWord`, show instead: one sentence ("Only your voice can start KATTAPPA by the wake word. It needs the wake word set up first.") and a `HudButton("Set up the wake word") { actions.onToggle(AssistantFeature.WakeWord, true) }`. In both cases show `state.wakeWordMessage` in the warning colour when it is not null. Copy the small private `Info` helper locally (or make the one in `WakeWordPanel.kt` `internal` and reuse it).

- [ ] **Step 6: Remove the old nested pieces** from `WakeWordPanel.kt` as listed under Files, and add the panel item in `SettingsScreen.kt`. Keep the closing `Info("The wake word is a convenience, not a lock …")` line in the Wake word panel.

- [ ] **Step 7: Full module checks.** Run: `./gradlew :feature:settings:testDebugUnitTest :feature:settings:lintDebug`. Expected: all tests PASS (including the existing `SettingsViewModelTest`, `WakeWordSetupTest`), lint 0 errors.

- [ ] **Step 8: Look at it on the emulator.** `./gradlew :app:installDebug`, open Settings, scroll to "Only my voice" with the wake word OFF. Expected: the guide and the "Set up the wake word" button (pressing it starts the wake-word steps). Take screenshots (`adb exec-out screencap -p > …`) for `docs/screenshots/phase6a/`. Then with the wake word on, expected: the switch, strictness and buttons as before, and no duplicate "Only my voice" inside the Wake word panel.

- [ ] **Step 9: Checkpoint.** `git diff --stat`; commit (`feat(settings): Only my voice is its own always-visible section`) only if the owner has asked for commits.

---

### Task 3: Notes, changelog, version, and the whole-build check

**Files:**
- Create: `docs/phase6a-device-check.md`
- Modify: `CHANGELOG.md` (new `## [1.0.2] - 2026-12-01` section above 1.0.1), `gradle.properties:10` (`kattappa.versionName=1.0.2`), `docs/decisions.md` (one new row)

**Interfaces:**
- Consumes: Task 1's emulator evidence and Task 2's screenshots.
- Produces: nothing later tasks use.

- [ ] **Step 1: Write `docs/phase6a-device-check.md`** in the style of `phase5b-device-check.md`: status line (emulator checks done / phone check pending), then a table for the phone: (1) Settings › Wake word step 3 opens "Default digital assistant app" and KATTAPPA is in the list; (2) choose it, hold the power button with the Power-button switch on → the listening overlay opens; with the switch off → nothing visible; (3) `adb shell settings get secure voice_recognition_service` unchanged; (4) Settings › "Only my voice" visible with the wake word off, and the button starts the wake-word steps; (5) with everything on it behaves as in 0.6.0. Put the Task 1 reproduction result in an "Emulator results" section. Do not write about any hidden shortcut.

- [ ] **Step 2: Changelog, version and decision row.** CHANGELOG 1.0.2: "KATTAPPA now shows up under Default digital assistant app (needed for the power button and the wake word). 'Only my voice' has its own section in Settings instead of hiding inside the Wake word panel." `docs/decisions.md` row dated 2026-12-01: an exported `ACTION_ASSIST` entry was added because Android's assistant role lists only apps that also have one; it routes through the same switch-and-role gate as the power button; the recognition service is still not named. Edit the row to match what Task 1 Step 1 actually found.

- [ ] **Step 3: Run everything CI runs.** Run: `./gradlew testDebugUnitTest :core:common:test :domain:test lintDebug assembleDebug --console=plain`. Expected: BUILD SUCCESSFUL, lint 0 errors.

- [ ] **Step 4: Checkpoint.** `git status`; commit (`release: 1.0.2` style, then tag and push only on the owner's instruction, since the release workflow publishes to GitHub).
