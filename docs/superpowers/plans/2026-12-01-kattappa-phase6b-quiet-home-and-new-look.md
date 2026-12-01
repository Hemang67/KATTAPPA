# Phase 6b: quiet Home and the new look Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Home, the splash screen and the listening overlay carry no text; Home shows one of seven animated themes the owner picks in Settings; the Glitch K is the logo and Zen Dots the heading font.

**Architecture:** Each theme is a "painter" (drawn on `android.graphics.Canvas` from the time and the core state) in `:core:designsystem`, hosted in Compose by one `ThemedBackground`. Home keeps only an invisible interaction layer; everything that used to be a line of text becomes a core reaction, a spoken line, a vibration, or an item in a new Settings Status section.

**Tech Stack:** Kotlin, Compose, Hilt, DataStore, Robolectric/JUnit/Truth, the `test_device` emulator.

**Spec:** `docs/superpowers/specs/2026-12-01-kattappa-phase6-sci-fi-redesign-design.md` (sections 2, 6, 10, 11 "6b"). Picture reference for every theme and the logo: `docs/superpowers/specs/2026-12-01-phase6-samples/` (`index.html`: Home A, B; `more.html`: D, E; `round3.html`: H, I, K and logo 9 in `LOGOS`).

## Global Constraints

- minSdk 31, targetSdk 36; lint 0 errors; Kotlin/Compose/Hilt and the existing modules only; no new network use.
- Themes (owner's final picks, in this order): `ReactorCore` (A), `HexRadar` (B), `NeuralNet` (D), `HologramGlobe` (E), `VoiceRing` (H), `Telemetry` (I), `DoubleHelix` (K). Default `ReactorCore`.
- Logo: Glitch K (three slices that slip sideways plus a violet ghost), wordmark font Zen Dots (SIL OFL, licence file shipped and listed on the Licences screen). Body font stays Exo 2.
- Home, splash and overlay draw no `Text`, no buttons, no `contentDescription`, no click/semantics labels. Nothing in docs/, the README, CHANGELOG, app text or commit messages describes any owner-only gesture or hidden zone; the owner's listening gesture is implemented from the owner's private notes, not from this file.
- Respect `rememberReducedMotion()`: draw one still frame and never loop. Animation clocks stop when the screen is not resumed.
- Existing gesture handling on Home stays exactly as it is.
- Commit only when the owner has asked; each task ends with a checkpoint.

## Review Focus

1. Reduced motion on: the host draws once and schedules no frames (Task 2 test).
2. A stored theme name that no longer exists, or none: Home uses `ReactorCore` (Task 1 test).
3. Tiny and very large screens (1×1, 4000×8000), and every core state: no painter throws or draws NaN (Task 2 smoke tests, run for every painter).
4. Microphone missing, speech data missing or the Home role lost: Home shows no words yet the owner can tell something is wrong (amber core), and Settings Status lists exactly what is missing (Tasks 12, 13 tests).
5. The animation clock must not advance while the screen is paused (Task 2 test), so a backgrounded KATTAPPA costs no battery.

---

### Task 1: `HomeTheme` and its stored choice

**Files:**
- Create: `core/common/src/main/kotlin/com/kattappa/assistant/core/common/HomeTheme.kt`
- Modify: `core/data/src/main/kotlin/com/kattappa/assistant/core/data/AssistantSettings.kt`, `SettingsRepository.kt`, `DataStoreSettingsRepository.kt`, `InMemorySettingsRepository.kt`
- Test: `core/common/src/test/kotlin/com/kattappa/assistant/core/common/HomeThemeTest.kt`, `core/data/src/test/kotlin/com/kattappa/assistant/core/data/DataStoreSettingsRepositoryTest.kt` (add cases)

**Interfaces:**
- Produces: `enum class HomeTheme(val label: String) { ReactorCore("Reactor core"), HexRadar("Hex radar"), NeuralNet("Neural net"), HologramGlobe("Hologram globe"), VoiceRing("Voice ring"), Telemetry("Telemetry"), DoubleHelix("Double helix") }` with `companion fun fromName(name: String?): HomeTheme` (unknown or null → `ReactorCore`); `AssistantSettings.homeTheme: HomeTheme = HomeTheme.ReactorCore`; `SettingsRepository.setHomeTheme(theme: HomeTheme)`.

- [ ] **Step 1: Write failing tests.** `HomeThemeTest`: `entries` equals the seven above in that order; `fromName("HexRadar")` is `HexRadar`; `fromName("Blue")` and `fromName(null)` are `ReactorCore`. Repository tests: `homeTheme_defaultsToReactorCore`, `setHomeTheme_persistsAcrossReopen` (set `DoubleHelix`, reopen, read it), `unknownStoredTheme_readsAsReactorCore` (write the string "Gone" under the key `home_theme`), `inMemoryRepository_homeTheme_behavesTheSame`.
- [ ] **Step 2: Run to see them fail.** Run: `./gradlew :core:common:test :core:data:testDebugUnitTest`. Expected: compile errors (symbols undefined).
- [ ] **Step 3: Implement** the enum, the settings field, the repository method and the DataStore key `home_theme` (store the enum `name`; read with `fromName`).
- [ ] **Step 4: Run the same command.** Expected: PASS.
- [ ] **Step 5: Checkpoint.** `git diff --stat`; commit (`feat: stored Home theme choice`) only if the owner asked.

---

### Task 2: Painter contract, host composable, smoke-test harness

**Files:**
- Create: `core/designsystem/src/main/kotlin/com/kattappa/assistant/core/designsystem/theme/ThemePainter.kt`, `.../component/ThemedBackground.kt`, `.../theme/ThemePainters.kt` (registry), `.../theme/ThemeClock.kt`
- Modify: `core/designsystem/build.gradle.kts` (add `api(project(":core:common"))` if missing)
- Test: `core/designsystem/src/test/kotlin/com/kattappa/assistant/core/designsystem/ThemePaintersTest.kt`, `ThemeClockTest.kt`

**Interfaces:**
- Produces: `data class ThemeFrame(val state: CoreState, val level: Float)`; `fun interface ThemePainter { fun draw(canvas: android.graphics.Canvas, width: Float, height: Float, timeSeconds: Float, frame: ThemeFrame) }`; `fun painterFor(theme: HomeTheme): ThemePainter` (until Tasks 3-9 land it returns the Reactor painter for every theme); `class ThemeClock { val seconds: Float; fun advance(deltaSeconds: Float); var running: Boolean }` (does not advance while `running` is false); `@Composable fun ThemedBackground(theme: HomeTheme, state: CoreState, level: Float, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit)` — a full-size Box that draws the painter each frame (frame loop via `withFrameNanos`, only while the lifecycle is RESUMED), draws exactly one frame at `timeSeconds = 0` when `rememberReducedMotion()` is true, then shows `content`.

- [ ] **Step 1: Write failing tests.** `ThemeClockTest`: `advance` while running adds the delta; while not running adds nothing. `ThemePaintersTest` (Robolectric, draws into `Canvas(Bitmap)`): for every `HomeTheme` × every `CoreState` × sizes (1×1, 360×640, 1080×2340, 4000×8000) × times (0, 1.3, 600) `painterFor(theme).draw(...)` does not throw; for sizes ≥ 360×640 the bitmap contains no fully transparent surprise (at least one non-transparent pixel); for every theme except none, drawing at time 0 and 1.3 s in `Idle` produces bitmaps that differ in at least one pixel (it animates).
- [ ] **Step 2: Run to see failure.** Run: `./gradlew :core:designsystem:testDebugUnitTest --tests "*ThemeClockTest*" --tests "*ThemePaintersTest*"`. Expected: compile errors.
- [ ] **Step 3: Implement** the contract, clock, registry (placeholder painter: a plain vertical gradient with a single circle, enough for the smoke tests) and `ThemedBackground`. The host owns one `ThemeClock`, sets `running` from the lifecycle, and, when reduced motion is on, draws once and never requests another frame.
- [ ] **Step 4: Run the same command.** Expected: PASS.
- [ ] **Step 5: Checkpoint.** Commit (`feat(designsystem): theme painter contract and host`) only if asked.

---

### Tasks 3 to 9: the seven painters

Each task is the same shape; each adds one file `core/designsystem/src/main/kotlin/com/kattappa/assistant/core/designsystem/theme/painters/<Name>Painter.kt` implementing `ThemePainter`, registers it in `painterFor`, and relies on `ThemePaintersTest` (Task 2) which already covers every theme. Shared drawing helpers (glow stroke, dashed ring, corner brackets, ruler strip, seeded random, dot grid) go in `painters/PainterKit.kt`, created in Task 3 and extended as needed. Colours are `KattappaColors` (cyan `#22E4FF`, teal `#0A8FA8`, text `#DFF8FF`, warning `#FFB020`) plus violet `#7A5CFF` where the sample uses it. Positions, ring radii, speeds and counts are taken from the matching sample (the core sits at 50% width and 47% height of the screen; scale every pixel value by `width / 390f`). State reaction, common to all seven: `Listening` and `Understanding` raise glow alpha and speed (×1.6); `Speaking` pulses the core with `level`; `Attention` tints the core's main ring `KattappaColors.warning`; `Idle` is the calm look. The Glitch K is NOT drawn by painters (Task 10 draws it over the core).

- [ ] **Task 3: `ReactorCorePainter`** (Home A, `index.html`): dot grid, ruler strip, scan beam, corner brackets, four counter-rotating rings with a pulsing disc, side equalisers driven by `level`, pulsing floor ellipses. Also creates `PainterKit.kt`.
- [ ] **Task 4: `HexRadarPainter`** (Home B, `index.html`): honeycomb field with seeded lit cells, radar sweep, hexagonal rotating core, tick dial, side ladders.
- [ ] **Task 5: `NeuralNetPainter`** (Home D, `more.html`): ~44 seeded drifting nodes, links under 120 px, pulses travelling to the centre.
- [ ] **Task 6: `HologramGlobePainter`** (Home E, `more.html`): wireframe globe whose meridians rotate (ellipse width follows `|cos|`), tilted orbit ring, tick ladders, horizon lines.
- [ ] **Task 7: `VoiceRingPainter`** (Home H, `round3.html`): 72 radial bars whose length follows `level` blended with the idle wave, inner and outer rings.
- [ ] **Task 8: `TelemetryPainter`** (Home I, `round3.html`): reticle with rotating brackets, side level bars, gauges, trace lines, mini equaliser.
- [ ] **Task 9: `DoubleHelixPainter`** (Home K, `round3.html`): rotating double helix with rungs, depth-scaled dots, badge circle behind the centre.

Steps for each of Tasks 3 to 9:
- [ ] **Step 1: Add the painter and register it** (`painterFor(HomeTheme.<X>)` returns it). The Task 2 smoke tests are the failing-first tests: before this step `painterFor(<X>)` returns the placeholder. Add one test to `ThemePaintersTest`, `<x>_isItsOwnPainter`, asserting `painterFor(<X>)::class` differs from the placeholder's and from every already-registered theme's class; run it first and watch it fail.
- [ ] **Step 2: Run** `./gradlew :core:designsystem:testDebugUnitTest --tests "*ThemePaintersTest*"`. Expected: PASS (all themes, states, sizes, animation check).
- [ ] **Step 3: Look at it.** Temporarily select the theme through the Settings picker once Task 13 exists; until then judge by running the smoke test and comparing a saved bitmap with the sample screenshot. Checkpoint; commit only if asked.

---

### Task 10: The Glitch K mark, app icon and text-free splash

**Files:**
- Create: `core/designsystem/src/main/kotlin/com/kattappa/assistant/core/designsystem/component/KMark.kt`
- Modify: `app/src/main/res/drawable/ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`, `feature/launcher/src/main/kotlin/com/kattappa/assistant/feature/launcher/SplashContent.kt`
- Test: `core/designsystem/src/test/kotlin/com/kattappa/assistant/core/designsystem/KMarkTest.kt`

**Interfaces:**
- Produces: `@Composable fun KMark(size: Dp, modifier: Modifier = Modifier, tint: Color? = null)` (null tint = full-colour: cyan slices, white middle slice, violet ghost); `SplashContent` keeps its signature `SplashContent(stepIndex: Int, steps: List<String>)` but draws no text (the K, a rotating ring, and a progress arc from `stepIndex / steps.size`).
- Geometry (100×100 box, from logo 9 in `round3.html`): K strokes `M32 20V80 M34 55L66 20 M44 48L68 80`, stroke width 10, in three horizontal slices — y 20–40 shifted −3, y 40–60 shifted +4 (white), y 60–80 shifted −2 — over a violet (`#7A5CFF`, alpha .75) ghost shifted (+4, +2).

- [ ] **Step 1: Write failing tests.** `KMarkTest` (Robolectric): drawing at 48 px and 512 px produces non-transparent pixels inside the box and none outside it; the tinted version uses only the tint colour (alpha aside). Lint is the test for the icon vectors (`./gradlew :app:lintDebug` must pass).
- [ ] **Step 2: Run to see failure.** Run: `./gradlew :core:designsystem:testDebugUnitTest --tests "*KMarkTest*"`. Expected: compile error.
- [ ] **Step 3: Implement** `KMark` as a Canvas drawing of the slices (clip each slice with `clipRect`), then express the same three slices plus ghost as vector paths in `ic_launcher_foreground.xml` (drawn inside the 66 dp safe zone, navy background unchanged) and a single-colour version in `ic_launcher_monochrome.xml`. Remove every `Text` from `SplashContent`.
- [ ] **Step 4: Run** the test again, then `./gradlew :app:lintDebug`. Expected: PASS, lint 0 errors.
- [ ] **Step 5: Checkpoint.** Install on the emulator and look at the launcher icon and the splash; commit only if asked.

---

### Task 11: Zen Dots headings and licence

**Files:**
- Create: `core/designsystem/src/main/res/font/zendots.ttf`, `core/designsystem/src/main/assets/licenses/OFL-ZenDots.txt`
- Modify: `core/designsystem/src/main/kotlin/com/kattappa/assistant/core/designsystem/theme/Type.kt`, `feature/settings/src/main/kotlin/com/kattappa/assistant/feature/settings/LicensesScreen.kt`
- Test: `core/designsystem/src/test/kotlin/com/kattappa/assistant/core/designsystem/TypeTest.kt`

**Interfaces:** Produces `val ZenDots: FontFamily` used by `displayLarge`, `displayMedium`, `headlineMedium` and `titleLarge` in `KattappaTypography` (body styles stay `Exo2`).

- [ ] **Step 1: Write the failing test.** `TypeTest`: `KattappaTypography.titleLarge.fontFamily` and `displayMedium.fontFamily` are `ZenDots`; `bodyLarge.fontFamily` is `Exo2`.
- [ ] **Step 2: Run to see failure.** Run: `./gradlew :core:designsystem:testDebugUnitTest --tests "*TypeTest*"`. Expected: compile error (`ZenDots` undefined).
- [ ] **Step 3: Implement.** Download `ZenDots-Regular.ttf` and `OFL.txt` from the Google Fonts repository (`ofl/zendots/`), save them at the paths above (the font as `zendots.ttf`), confirm the licence text names SIL OFL 1.1, record the font's SHA-256 in `docs/decisions.md`, add `ZenDots` in `Type.kt` and an entry in the licences list next to Orbitron's.
- [ ] **Step 4: Run the test, then `./gradlew :feature:settings:testDebugUnitTest`.** Expected: PASS.
- [ ] **Step 5: Checkpoint.** Commit only if asked.

---

### Task 12: The quiet Home, splash-free text, overlay and the Home role

**Files:**
- Modify: `feature/launcher/.../HomeUiState.kt`, `HomeHint.kt`, `HomeViewModel.kt`, `HomeScreen.kt`, `OverlayScreen.kt`, `OverlayViewModel.kt` (if it carries text state)
- Create: `feature/launcher/src/main/kotlin/com/kattappa/assistant/feature/launcher/Haptics.kt`, an Android implementation in `:integration` (`AndroidHaptics`), bound in `IntegrationModule`
- Test: update `HomeViewModelTest`, `HomeHintTest`, `HomeLayoutTest`, `OverlayViewModelTest`; add `HomeQuietTest`

**Interfaces:**
- Consumes: `ThemedBackground`, `HomeTheme`, `SettingsRepository.settings` (Task 1-2), `KMark` (Task 10), `CoreState`.
- Produces: `HomeUiState(coreState: CoreState, theme: HomeTheme, typing: Boolean, level: Float, attention: Boolean)` (headline, hint, status, statusWarning, userLine, replyLine, prompt removed); `interface Haptics { fun tick(); fun double() }`; `HomeViewModel` keeps `onCoreTap` out of the UI (the core is no longer a tap target) and exposes the owner's listening gesture as `onOwnerListen()` and the typing fallback as the same gesture when voice input is unavailable (`typing` opens instead).

Behaviour to implement (spec section 6):
- `HomeScreen` is `ThemedBackground` + `KMark` over the core + the typing bar (only while `typing`) + the existing gesture handling, unchanged; no other composable draws text. The listening gesture is the one in the owner's private notes (not written here). The old `HudBackground` floor ring no longer draws on Home.
- `attention` is true while the microphone permission is missing, the Home role is lost, or speech data / recogniser is missing (the old status warnings and `ConversationPrompt` values); the painter tints the core's main ring amber (`CoreState.Attention`).
- Prompts: microphone, contacts and calling permission prompts launch Android's own permission dialog straight away (existing `HomeEvent.Request…`); download, online-consent, voice-missing and recogniser-missing prompts add no UI on Home (they stay as the spoken line, and Task 13 lists them in Settings Status).
- Haptics: `tick()` when `CoreState` changes to `Listening` and when it changes to `Speaking`; `double()` when it changes to `Attention`.
- Overlay: `OverlayScreen` draws the chosen theme dimmed over a scrim, the `KMark`, and no text.

- [ ] **Step 1: Write failing tests.** `HomeQuietTest`: with the microphone missing `state.attention` is true and `state.coreState` is `Attention`-tinted via `attention`; with everything granted and `Idle` it is false; `HomeUiState` has no member of type `String` (reflect over `HomeUiState::class.java.declaredFields` and assert none is `String`); changing the stored theme updates `state.theme`; entering `Listening` calls `Haptics.tick()` once, entering `Attention` calls `double()` once (fake `Haptics`). Update the existing tests that read headline/hint/status/lines so they assert the new fields; delete `HomeHintTest` cases for removed strings and keep `promptActionLabel` only if Settings still uses it (move it to the settings module in Task 13).
- [ ] **Step 2: Run to see failure.** Run: `./gradlew :feature:launcher:testDebugUnitTest`. Expected: FAIL/compile errors.
- [ ] **Step 3: Implement** the trimmed state, view model changes, `Haptics` and `AndroidHaptics` (VibrationEffect predefined click and double click, guarded by `hasVibrator`), the quiet `HomeScreen`, and the text-free `OverlayScreen`.
- [ ] **Step 4: Run** `./gradlew :feature:launcher:testDebugUnitTest :integration:testDebugUnitTest :app:testDebugUnitTest`. Expected: PASS.
- [ ] **Step 5: Look at it on the emulator** (screenshots of Home with each theme once Task 13 exists; confirm via `uiautomator dump` that Home shows no text nodes). Checkpoint; commit only if asked.

---

### Task 13: Settings: Status section and Appearance picker

**Files:**
- Create: `feature/settings/src/main/kotlin/com/kattappa/assistant/feature/settings/StatusPanel.kt`, `AppearancePanel.kt`
- Modify: `SettingsScreen.kt`, `SettingsUiState.kt`, `SettingsViewModel.kt`
- Test: `feature/settings/src/test/kotlin/com/kattappa/assistant/feature/settings/SettingsStatusTest.kt`, extend `SettingsViewModelTest`

**Interfaces:**
- Consumes: `HomeTheme`, `SettingsRepository.setHomeTheme`, `painterFor`, `ThemedBackground`-style preview drawing.
- Produces: `enum class StatusItem { HomeApp, Microphone, SpeechData, OnlineConsent, Voices }`; `fun settingsStatus(isDefaultHome: Boolean, microphoneGranted: Boolean, speech: List<LanguageSpeech>, voicesMissing: Boolean): List<StatusItem>` (only the items that need attention); `SettingsUiState.homeTheme: HomeTheme`, `SettingsUiState.microphoneGranted: Boolean`; `SettingsViewModel.setHomeTheme(theme: HomeTheme)`.

- [ ] **Step 1: Write failing tests.** `SettingsStatusTest`: everything fine → empty list; not the Home app → `[HomeApp]`; microphone missing → `[Microphone]`; English speech data not installed and no online consent → contains `SpeechData`; several problems → each listed once in the enum's order. `SettingsViewModelTest`: `setHomeTheme(DoubleHelix)` persists and `state.homeTheme` follows; `microphoneGranted` reflects the status reader.
- [ ] **Step 2: Run to see failure.** Run: `./gradlew :feature:settings:testDebugUnitTest --tests "*SettingsStatusTest*" --tests "*SettingsViewModelTest*"`. Expected: compile errors.
- [ ] **Step 3: Implement.** `StatusPanel` at the very top of Settings (only when the list is non-empty): one row per item with its fix button (Home role request, microphone request, download speech data, allow online, install voices) reusing the actions that already exist. `AppearancePanel` ("Home theme"): the seven themes as selectable rows, each with a small live preview (a 96×170 `Canvas` running that theme's painter; only the selected row and rows currently on screen animate) and a radio mark; selecting calls `setHomeTheme`. Put the Appearance panel right after Status.
- [ ] **Step 4: Run** `./gradlew :feature:settings:testDebugUnitTest :feature:settings:lintDebug`. Expected: PASS, lint 0 errors.
- [ ] **Step 5: Look at it on the emulator.** Switch through all seven themes and confirm Home changes each time; screenshots into `docs/screenshots/phase6b/` (Settings and Home only: never the owner's shortcuts). Checkpoint; commit only if asked.

---

### Task 14: Notes, version and the whole-build check

**Files:**
- Create: `docs/phase6b-device-check.md`
- Modify: `CHANGELOG.md` (new `## [1.1.0] - <date>`), `gradle.properties` (`kattappa.versionName=1.1.0`), `docs/decisions.md` (rows: painter architecture, Zen Dots font with its SHA-256, text-free surfaces, status moved to Settings)

- [ ] **Step 1: Write the notes.** The device check lists, for the Nothing Phone (2a): each of the seven themes looks right and animates smoothly; Home shows no words in any state (microphone revoked, airplane mode, speech data missing); the core turns amber when something is missing and Settings Status lists it; the launcher icon is the Glitch K; battery use with a theme on for an hour; animations stop when KATTAPPA is in the background. It does not describe any owner-only gesture. CHANGELOG describes: seven Home themes, the new logo and heading font, no text on Home, Status in Settings.
- [ ] **Step 2: Run everything CI runs.** Run: `./gradlew testDebugUnitTest :core:common:test :domain:test lintDebug assembleDebug --console=plain`. Expected: BUILD SUCCESSFUL, lint 0 errors.
- [ ] **Step 3: Checkpoint.** `git status`; commit (`release: 1.1.0`) and tag/push only on the owner's instruction.
