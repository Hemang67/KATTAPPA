# KATTAPPA Phase 1: Foundation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** an installable KATTAPPA launcher with the approved HUD look, honest stubs where later phases plug in, persistent settings, first-run setup, and a working, verified self-updater with its release pipeline.

**Architecture:**
- A multi-module Gradle project (AGP 9 with built-in Kotlin).
- Feature modules contain Compose screens and ViewModels. They depend on the `:core:*` modules, on `:domain` (pure Kotlin), on `:integration` (Android system access) and on `:updater`.
- `:app` wires everything together with Hilt and Navigation Compose.
- No speech yet. Typed commands go to a clearly labelled stub engine that Phase 3 replaces.

**Tech stack:**

| Component | Version |
|---|---|
| Gradle (wrapper) | 9.8.1 |
| AGP | 9.5.3 |
| Kotlin | 2.4.21 |
| KSP | 2.3.14 |
| Compose BOM | 2026.11.01 |
| activity-compose | 1.13.0 |
| lifecycle | 2.11.1 |
| navigation-compose | 2.10.2 |
| core-ktx | 1.19.1 |
| core-splashscreen | 1.2.0 |
| DataStore | 1.3.0 |
| WorkManager | 2.12.0 |
| Hilt | 2.60.1 |
| androidx.hilt | 1.4.0 |
| coroutines | 1.11.0 |
| kotlinx-serialization-json | 1.13.0 |
| OkHttp and mockwebserver3 | 5.5.1 |
| JUnit | 4.13.2 |
| Truth | 1.4.5 |
| Turbine | 1.2.1 |
| Robolectric | 4.18.1 |

**Spec:** `docs/superpowers/specs/2026-11-25-kattappa-design.md`. The roadmap is `docs/superpowers/plans/2026-11-26-kattappa-roadmap.md`.

## Global Constraints

- **App ID:** `applicationId = "com.kattappa.assistant"`. Debug builds use `applicationIdSuffix = ".debug"`. Kotlin packages start with `com.kattappa.assistant`.
- **SDK levels:** `minSdk = 31` and `targetSdk = 36`. `compileSdk = 37`, falling back to 36 only if the toolchain refuses; if that happens, record it in `docs/decisions.md`.
- **Versioning:** `versionName` comes from the `kattappa.versionName` property in `gradle.properties`, in X.Y.Z form. `versionCode = X*10000 + Y*100 + Z`. Phase 1 is `0.1.0`.
- **JVM target:** 17.
- **Forbidden permissions:** never declare QUERY_ALL_PACKAGES, SEND_SMS, READ_SMS, READ_CALL_LOG, SYSTEM_ALERT_WINDOW, ACCESS_BACKGROUND_LOCATION or any Accessibility service.
- **`android:allowBackup="false"`.**
- **No fake states:**
  - Every toggle and status shows real system state, read again on every `ON_RESUME`.
  - Stubs say they are stubs.
  - Nothing reports success it did not verify.
- **Language:** the UI chrome is in English. Language choices are shown as `English`, `हिंदी` and `ગુજરાતી`.
- **Palette:**

  | Name | Value |
  |---|---|
  | bgTop | `#03070D` |
  | bgBottom | `#071426` |
  | cyan | `#22E4FF` |
  | teal | `#0A8FA8` |
  | text | `#DFF8FF` |
  | muted | `#6FA9B8` |
  | warning | `#FFB020` |
- **Fonts:** Orbitron (headings) and Exo 2 (body), as OFL variable TTFs. Indic text falls back to the system Noto fonts.
- **No copyrighted characters:** no Marvel or other character imagery or names anywhere, including code, assets and strings.
- **Secrets:** never commit the keystore, its passwords, `keystore.properties` or `local.properties`. The keystore lives at `D:\Hemang\Keys\kattappa-release.jks`.
- **Logging:** release builds never log typed or spoken text, contact data or numbers.
- **Shell environment:** every Gradle and adb command runs with `ANDROID_USER_HOME=D:\.android`, `ANDROID_EMULATOR_HOME=D:\.android` and `ANDROID_AVD_HOME=D:\.android\avd`. The commands below assume a shell where these are exported.
- **The blueprint HTML stays out of git.** It is listed in `.gitignore` because it is 3 MB of reference images and audio. The spec refers to it by name.

## Review Focus

1. **GitHub returns an unusable release:**
   - the asset is missing or misnamed
   - the release is a draft or prerelease
   - the API answers HTTP 403 (rate-limited) or 404 (no releases yet)

   Each must give a clear `UpdateCheckResult`, never a crash or a false "update available". Tested in Task 7.
2. **A broken download:**
   - the download is interrupted or the APK is truncated
   - the `.sha256` file is in another valid format (uppercase, `hash  filename`, trailing newline)

   The first must reject and delete the temp file; the second must still verify. Tested in Tasks 7 and 8.
3. **A permission or role changes behind KATTAPPA's back** (for example, the microphone is revoked in system Settings, or another launcher is chosen as Home). Home's status line and Settings must update on return. Tested in Tasks 9 and 10.
4. **Pressing Home while inside KATTAPPA's Settings or setup** must land on the home screen. Back on the home screen must do nothing. Tested in Task 12.
5. **Typed input that is blank, whitespace-only or 500+ characters** must be ignored (blank) or handled without crashing, with subtitles capped at 2 lines. Tested in Tasks 5 and 9.

---

### Task 1: Project skeleton that builds

**Files:**
- Create:
  - `settings.gradle.kts`
  - `build.gradle.kts`
  - `gradle.properties`
  - `gradle/libs.versions.toml`
  - `gradle/wrapper/*`, `gradlew`, `gradlew.bat`
  - `.gitignore`
  - `local.properties` (git-ignored)
  - `app/build.gradle.kts`, `app/proguard-rules.pro`
  - `app/src/main/AndroidManifest.xml`
  - `app/src/main/kotlin/com/kattappa/assistant/HomeActivity.kt` (temporary: shows the text "KATTAPPA")
  - `docs/decisions.md`

**Interfaces:**
- Produces:
  - the version catalog aliases used by every later module: `libs.plugins.android.application`, `android.library`, `kotlin.jvm`, `kotlin.compose`, `kotlin.serialization`, `ksp`, `hilt`
  - Gradle properties `kattappa.versionName`, `kattappa.updateRepo` (empty), `kattappa.updateApiBase` (`https://api.github.com`) and `kattappa.releaseCertSha256` (empty until Task 13)

- [ ] **Step 1:** Generate the wrapper with the cached distribution: `~/.gradle/wrapper/dists/gradle-9.8.1-bin/*/gradle-9.8.1/bin/gradle wrapper --gradle-version 9.8.1 --distribution-type bin`, run in the project root after creating an empty `settings.gradle.kts`.
- [ ] **Step 2:** Write the catalog.
  - Root plugins are declared `apply false`, including `org.jetbrains.kotlin.android` at 2.4.21. That pins the Kotlin Gradle plugin version for AGP's built-in Kotlin; modules never apply `kotlin.android`.
  - Settings include only `:app` for now.
  - `repositoriesMode = FAIL_ON_PROJECT_REPOS`, with google() and mavenCentral().
- [ ] **Step 3:** In `app/build.gradle.kts`, add a top-level `fun versionCodeOf(name: String): Int`.
  - It accepts only `^\d+\.\d+\.\d+$` and fails the build with a message otherwise.
  - Use it for `defaultConfig.versionCode`. Set `versionName` from the property.
- [ ] **Step 4:** Write `.gitignore`: `local.properties`, `keystore.properties`, `*.jks`, `*.keystore`, `build/`, `.gradle/`, `.idea/`, `.kotlin/`, `*.apk`, `*.aab`, `captures/`, `KATTAPPA_AI_Complete_Blueprint.html`.
- [ ] **Step 5:** Run `./gradlew :app:assembleDebug`.
  - Expected: BUILD SUCCESSFUL.
  - Then run `"$ANDROID_HOME/build-tools/37.0.0/aapt2" dump badging app/build/outputs/apk/debug/app-debug.apk | head -1`. Expected: `package: name='com.kattappa.assistant.debug' versionCode='100' versionName='0.1.0'`.
- [ ] **Step 6:** Check the version guard: `./gradlew :app:assembleDebug -Pkattappa.versionName=1.2` must FAIL with the X.Y.Z message.
- [ ] **Step 7:** Run `git init -b main`, then commit everything (including `docs/`) with the message `chore: project skeleton`.

### Task 2: `:core:common`

**Files:**
- Create `core/common/build.gradle.kts` (Kotlin JVM module).
- Create under `core/common/src/main/kotlin/com/kattappa/assistant/core/common/`:
  - `AppLanguage.kt`
  - `MessagingApp.kt`
  - `DispatcherProvider.kt`
- Test: `core/common/src/test/kotlin/.../AppLanguageTest.kt` and `MessagingAppTest.kt`

**Interfaces:**
- Produces:
  - `enum class AppLanguage(val tag: String, val nativeName: String)`
    - `ENGLISH("en-IN","English")`, `HINDI("hi-IN","हिंदी")`, `GUJARATI("gu-IN","ગુજરાતી")`
    - `companion fun fromTag(tag: String?): AppLanguage`: case-insensitive; matches on the language prefix; falls back to `ENGLISH`
  - `enum class MessagingApp(val packageName: String?, val displayName: String)`
    - `WHATSAPP("com.whatsapp","WhatsApp")`, `WHATSAPP_BUSINESS("com.whatsapp.w4b","WhatsApp Business")`, `TELEGRAM("org.telegram.messenger","Telegram")`, `SMS(null,"SMS")`
    - `companion fun fromName(name: String?): MessagingApp`: falls back to `WHATSAPP`
  - `interface DispatcherProvider { val io; val default; val main }` plus `class DefaultDispatcherProvider`

- [ ] **Step 1:** Write the tests:
  - `fromTag("hi-IN") == HINDI`
  - `fromTag("GU") == GUJARATI`
  - `fromTag(null) == ENGLISH`
  - `fromTag("fr-FR") == ENGLISH`
  - `MessagingApp.fromName("TELEGRAM") == TELEGRAM`
  - `fromName("bogus") == WHATSAPP`
  - `SMS.packageName == null`
- [ ] **Step 2:** Run `./gradlew :core:common:test`. Expected: FAIL (unresolved references).
- [ ] **Step 3:** Implement. Add `include(":core:common")`.
- [ ] **Step 4:** Run `./gradlew :core:common:test`. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(common): languages, messaging apps, dispatchers`.

### Task 3: `:core:data` settings

**Files:**
- Create `core/data/build.gradle.kts` (Android library; Hilt; `datastore-preferences`).
- Create under `core/data/src/main/kotlin/com/kattappa/assistant/core/data/`:
  - `AssistantSettings.kt`
  - `SettingsRepository.kt`
  - `DataStoreSettingsRepository.kt`
  - `di/DataModule.kt`
- Test: `core/data/src/test/kotlin/.../DataStoreSettingsRepositoryTest.kt`

**Interfaces:**
- Consumes: `AppLanguage` and `MessagingApp` (Task 2).
- Produces:
  - `data class AssistantSettings(val language: AppLanguage = ENGLISH, val messagingApp: MessagingApp = WHATSAPP, val onboardingCompleted: Boolean = false, val updateAutoCheck: Boolean = true)`
  - `interface SettingsRepository`:
    - `val settings: Flow<AssistantSettings>`
    - `suspend fun setLanguage(l: AppLanguage)`
    - `suspend fun setMessagingApp(a: MessagingApp)`
    - `suspend fun setOnboardingCompleted(done: Boolean)`
    - `suspend fun setUpdateAutoCheck(on: Boolean)`
  - `DataStoreSettingsRepository(dataStore: DataStore<Preferences>)` implements it.
  - Hilt `@Singleton` binding. The file name is `settings.preferences_pb`.

- [ ] **Step 1:** Write the tests, using a `PreferenceDataStoreFactory` on a `TemporaryFolder`:
  - `defaults_whenEmpty`: the first emission equals `AssistantSettings()`
  - `setLanguage_persists`: write HINDI, create a new repository on the same file, its first emission has HINDI
  - `allFields_roundTrip`
  - `unknownStoredValues_fallBack`: write the raw preference `language="xx"` and expect ENGLISH
- [ ] **Step 2:** Run `./gradlew :core:data:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement. Store enums by `name`. Map unknown values through `fromName` / `fromTag`.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(data): persistent assistant settings`.

### Task 4: `:core:designsystem`, the HUD look

**Files:**
- Create `core/designsystem/build.gradle.kts` (Android library with Compose).
- Create `res/font/orbitron.ttf` and `res/font/exo2.ttf`, downloaded from `https://github.com/google/fonts/raw/main/ofl/orbitron/Orbitron%5Bwght%5D.ttf` and `.../ofl/exo2/Exo2%5Bwght%5D.ttf`, plus `src/main/assets/licenses/OFL-Orbitron.txt` and `OFL-Exo2.txt`.
- Create under `src/main/kotlin/com/kattappa/assistant/core/designsystem/`:
  - `theme/Color.kt`, `theme/Type.kt`, `theme/KattappaTheme.kt`
  - `motion/CoreMotion.kt`
  - `motion/ReducedMotion.kt`
  - `component/HudBackground.kt`
  - `component/KattappaCore.kt`
  - `component/Waveform.kt`
  - `component/HudPanel.kt`
  - `component/HudSegmented.kt`
  - `component/HudSwitch.kt`
  - `component/HudButton.kt`
  - `component/HudHeader.kt`
- Test:
  - `src/test/kotlin/.../CoreMotionTest.kt`
  - `src/test/kotlin/.../KattappaCoreTest.kt` (Robolectric with `createComposeRule`)

**Interfaces:**
- Produces:
  - `object KattappaColors` with the palette values from Global Constraints, plus `panelFill = cyan.copy(alpha = 0.06f)` and `panelStroke = cyan.copy(alpha = 0.45f)`
  - `@Composable fun KattappaTheme(content: @Composable () -> Unit)`: dark only; Material3 `darkColorScheme` mapped to the palette; Orbitron for display, headline and title styles; Exo 2 for body and label
  - `enum class CoreState { Idle, Listening, Understanding, AwaitingConfirmation, Speaking, Attention }`
  - `data class CoreMotion(val ringRotationMillis: Int, val glowAlpha: Float, val pulseScale: Float, val accent: Color)` and `fun coreMotionFor(state: CoreState, reducedMotion: Boolean): CoreMotion`
  - `@Composable fun KattappaCore(state: CoreState, level: Float, onTap: () -> Unit, onLongPress: () -> Unit, modifier: Modifier = Modifier)`
    - semantics: `contentDescription = "KATTAPPA core"` and `stateDescription = state.name`
  - `@Composable fun Waveform(level: Float, active: Boolean, mirrored: Boolean, modifier: Modifier = Modifier)`
  - `@Composable fun HudBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit)`
  - `@Composable fun HudPanel(title: String, subtitle: String?, icon: ImageVector?, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit = {})`
  - `@Composable fun <T> HudSegmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier)`
  - `@Composable fun HudSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier)`
  - `@Composable fun HudButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, warning: Boolean = false)`
  - `@Composable fun HudHeader(title: String, onBack: (() -> Unit)?)`
  - `@Composable fun rememberReducedMotion(): Boolean`: true when `Settings.Global.ANIMATOR_DURATION_SCALE == 0f`

- [ ] **Step 1:** Write `CoreMotionTest`:
  - Idle: `ringRotationMillis == 24000`, `glowAlpha == 0.55f`, `pulseScale == 1.0f`
  - Listening: `ringRotationMillis == 8000`, `glowAlpha == 0.9f`
  - Speaking: `pulseScale == 1.06f`
  - Attention: `accent == KattappaColors.warning`
  - With reduced motion, every state has `ringRotationMillis == 0` and `pulseScale == 1.0f`
- [ ] **Step 2:** Write `KattappaCoreTest`:
  - Clicking the node with content description "KATTAPPA core" calls `onTap` once.
  - `performTouchInput { longClick() }` calls `onLongPress` once.
  - `stateDescription` is "Listening" when the state is Listening.
- [ ] **Step 3:** Run `./gradlew :core:designsystem:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 4:** Implement.
  - **Core drawing** (one `Canvas`):
    - a soft radial glow
    - an outer segmented ring of 24 arcs, rotating at `ringRotationMillis`
    - a middle thin ring
    - an inner filled circle with a cyan stroke
    - a microphone glyph drawn as a vector path

    `level` (0..1) scales the glow.
  - **Waveform:** 18 bars, heights from a fixed seed shaped by `level`.
  - **Background:** a vertical gradient from bgTop to bgBottom, thin corner frame lines, and a floor ellipse ring near the bottom.
  - **Original artwork only.** Match the approved images' mood, not their pixels.
- [ ] **Step 5:** Run the same command. Expected: PASS.
- [ ] **Step 6:** Commit: `feat(designsystem): HUD theme, core and components`.

### Task 5: `:domain` assistant engine contract and labelled stub

**Files:**
- Create `domain/build.gradle.kts` (Kotlin JVM module).
- Create under `domain/src/main/kotlin/com/kattappa/assistant/domain/`:
  - `AssistantEngine.kt`
  - `EchoAssistantEngine.kt`
- Test: `domain/src/test/kotlin/.../EchoAssistantEngineTest.kt`

**Interfaces:**
- Consumes: `AppLanguage`.
- Produces:
  - `sealed interface AssistantAction { data object None; data object OpenSettings }`
  - `data class AssistantReply(val text: String, val action: AssistantAction = AssistantAction.None)`
  - `interface AssistantEngine { suspend fun handle(input: String, language: AppLanguage): AssistantReply? }`. It returns `null` for blank input.
  - `class EchoAssistantEngine : AssistantEngine`

- [ ] **Step 1:** Write the tests:
  - `handle("  ", ENGLISH) == null`
  - `handle("open settings", ENGLISH) == AssistantReply("Opening settings.", OpenSettings)`
  - The same reply for `"Settings"`, `"सेटिंग्स"` and `"સેટિંગ્સ"` (trimmed, case-insensitive)
  - `handle("call papa", ENGLISH)!!.text == "I heard: \"call papa\". Understanding commands arrives in phase 3."`
  - For a 600-character input, the echoed quote is cut to 120 characters plus `…`
- [ ] **Step 2:** Run `./gradlew :domain:test`. Expected: FAIL.
- [ ] **Step 3:** Implement using exactly those strings.
- [ ] **Step 4:** Run `./gradlew :domain:test`. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(domain): assistant engine contract with labelled stub`.

### Task 6: `:integration` system status

**Files:**
- Create `integration/build.gradle.kts` (Android library; Hilt).
- Create under `integration/src/main/kotlin/com/kattappa/assistant/integration/system/`:
  - `SystemStatus.kt`
  - `SystemStatusReader.kt`
  - `AndroidSystemStatusReader.kt`
  - `SystemIntents.kt`
  - `InstalledMessagingApps.kt`
- Create `integration/src/main/AndroidManifest.xml` with:
  - `<queries>` for the packages `com.whatsapp`, `com.whatsapp.w4b` and `org.telegram.messenger`
  - an `<intent>` query for MAIN/LAUNCHER
- Create `di/IntegrationModule.kt`.
- Test: `integration/src/test/kotlin/.../InstalledMessagingAppsTest.kt`

**Interfaces:**
- Consumes: `MessagingApp`.
- Produces:
  - `data class SystemStatus(val isDefaultHome: Boolean, val microphoneGranted: Boolean, val notificationsGranted: Boolean, val canInstallPackages: Boolean)`
  - `interface SystemStatusReader { fun read(): SystemStatus }`
    - The Android implementation uses `RoleManager.isRoleHeld(ROLE_HOME)`, `ContextCompat.checkSelfPermission` and `packageManager.canRequestPackageInstalls()`.
  - `object SystemIntents`:
    - `fun requestHomeRole(context): Intent`, using `RoleManager.createRequestRoleIntent(ROLE_HOME)`
    - `fun manageUnknownSources(context): Intent`, using `ACTION_MANAGE_UNKNOWN_APP_SOURCES` with `package:` URI
    - `fun appDetails(context): Intent`
    - `fun systemSettings(): Intent`
  - `fun availableMessagingApps(isInstalled: (String) -> Boolean): List<MessagingApp>`: in enum order; SMS is always included

- [ ] **Step 1:** Write the tests:
  - With only `com.whatsapp` installed → `[WHATSAPP, SMS]`
  - With nothing installed → `[SMS]`
  - With all installed → all four, in enum order
- [ ] **Step 2:** Run `./gradlew :integration:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement. The Hilt module provides `SystemStatusReader` and `isInstalled`, using `packageManager.getPackageInfo` and catching `NameNotFoundException`.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(integration): real system status and messaging-app availability`.

### Task 7: `:updater` core logic (checking GitHub)

**Files:**
- Create `updater/build.gradle.kts` (Android library; serialization; Hilt; OkHttp).
- Create under `updater/src/main/kotlin/com/kattappa/assistant/updater/`:
  - `UpdateConfig.kt`
  - `SemVer.kt`
  - `GitHubRelease.kt`
  - `ReleaseClient.kt`
  - `UpdateChecker.kt`
  - `Sha256.kt`
- Test:
  - `updater/src/test/kotlin/.../SemVerTest.kt`
  - `updater/src/test/kotlin/.../ReleaseClientTest.kt` (MockWebServer)
  - `updater/src/test/kotlin/.../UpdateCheckerTest.kt`
  - `updater/src/test/kotlin/.../Sha256Test.kt`

**Interfaces:**
- Produces:
  - `data class UpdateConfig(val repo: String, val apiBaseUrl: String, val currentVersionName: String, val currentVersionCode: Int, val pinnedCertSha256: String?)`. `isConfigured` is true when `repo` matches `^[\w.-]+/[\w.-]+$`.
  - `data class SemVer(val major: Int, val minor: Int, val patch: Int) : Comparable<SemVer>`:
    - `companion fun parse(s: String): SemVer?` accepts an optional leading `v`
    - `val versionCode = major*10000 + minor*100 + patch`
    - `override fun toString() = "$major.$minor.$patch"`
  - `@Serializable data class GitHubRelease(@SerialName("tag_name") val tagName: String, val name: String? = null, val body: String? = null, val draft: Boolean = false, val prerelease: Boolean = false, val assets: List<GitHubAsset> = emptyList())`
  - `@Serializable data class GitHubAsset(val name: String, @SerialName("browser_download_url") val url: String, val size: Long = 0)`
  - `sealed interface FetchResult { data class Found(val release: GitHubRelease, val etag: String?); data object NotModified; data object NoRelease; data class Failed(val reason: String) }`
  - `class ReleaseClient(http: OkHttpClient, config: UpdateConfig) { suspend fun fetchLatest(etag: String?): FetchResult }`
    - GET `{apiBaseUrl}/repos/{repo}/releases/latest`
    - headers: `Accept: application/vnd.github+json`, `User-Agent: KATTAPPA-Updater` and `If-None-Match` when there is an etag
    - status mapping: 200 → Found; 304 → NotModified; 404 → NoRelease; 403 or 429 → `Failed("GitHub rate limit reached. Try again later.")`; anything else → `Failed("GitHub returned HTTP <code>.")`; IOException → `Failed("No connection to GitHub.")`
    - unknown JSON keys are ignored
  - `data class UpdateInfo(val version: SemVer, val apkUrl: String, val sha256Url: String, val notes: String, val apkSizeBytes: Long)`
  - `sealed interface UpdateCheckResult { data object NotConfigured; data object UpToDate; data class Available(val info: UpdateInfo); data class Failed(val reason: String) }`
  - `class UpdateChecker(client: ReleaseClient, config: UpdateConfig, etagStore: EtagStore)` with `suspend fun check(): UpdateCheckResult`, and `interface EtagStore { suspend fun get(): String?; suspend fun put(etag: String?, cached: GitHubRelease?); suspend fun cachedRelease(): GitHubRelease? }`. NotModified reuses the cached release.
  - `object Sha256 { fun hex(file: File): String; fun parseChecksumFile(content: String): String? }`. `parseChecksumFile` takes the first 64-hex-character token in any case, lowercased; otherwise null.

- [ ] **Step 1:** Write `SemVerTest`:
  - `parse("v1.2.3") == SemVer(1,2,3)`
  - `parse("1.2") == null`
  - `parse("1.2.3-beta") == null`
  - `SemVer(1,10,0) > SemVer(1,9,9)`
  - `SemVer(1,2,3).versionCode == 10203`
- [ ] **Step 2:** Write `ReleaseClientTest`, one test per status mapping above. Also assert:
  - the request path is `/repos/owner/repo/releases/latest`
  - `If-None-Match` is sent when an etag is given
- [ ] **Step 3:** Write `UpdateCheckerTest`:

  | Case | Expected result |
  |---|---|
  | Not configured (`repo = ""`) | `NotConfigured`, with no request made |
  | Tag `v0.1.0` while current is 0.1.0 | `UpToDate` |
  | Tag `v0.2.0` with assets `kattappa-0.2.0.apk` and `kattappa-0.2.0.apk.sha256` | `Available` with matching URLs, notes and size |
  | Newer tag but the `.sha256` asset is missing | `Failed("Release v0.2.0 has no kattappa-0.2.0.apk / .sha256 assets.")` |
  | Tag `beta-7` (not semver) | `Failed("Latest release tag beta-7 is not a version number.")` |
  | `prerelease = true` or `draft = true` | `UpToDate` |
  | NoRelease | `UpToDate` |
  | NotModified with a cached v0.2.0 | `Available` |
- [ ] **Step 4:** Write `Sha256Test`:
  - `hex` of a file containing "abc" == `ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad`
  - `parseChecksumFile` accepts the uppercase form, the `"<hash>  kattappa-0.2.0.apk\n"` form and the bare-hash form
  - `parseChecksumFile` rejects `"nothing here"`, returning null
- [ ] **Step 5:** Run `./gradlew :updater:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 6:** Implement. Do the work on the `Dispatchers.IO` passed in through the constructor (default `Dispatchers.IO`).
- [ ] **Step 7:** Run the same command. Expected: PASS.
- [ ] **Step 8:** Commit: `feat(updater): GitHub release checking, semver and checksums`.

### Task 8: `:updater` Android parts (download, verify, install, schedule)

**Files:**
- Create under `updater/src/main/kotlin/com/kattappa/assistant/updater/`:
  - `ApkDownloader.kt`
  - `ApkVerifier.kt`
  - `ApkInfoReader.kt` (interface and Android implementation)
  - `PackageInstallerGateway.kt`
  - `InstallResultReceiver.kt`
  - `UpdateManager.kt`
  - `UpdateWorker.kt`
  - `UpdateNotifier.kt`
  - `DataStoreEtagStore.kt`
  - `di/UpdaterModule.kt`
- Create `updater/src/main/AndroidManifest.xml` with:
  - permissions `REQUEST_INSTALL_PACKAGES`, `UPDATE_PACKAGES_WITHOUT_USER_ACTION`, `INTERNET` and `POST_NOTIFICATIONS`
  - the receiver, `exported=false`
- Test:
  - `ApkVerifierTest.kt`
  - `ApkDownloaderTest.kt` (MockWebServer)
  - `UpdateManagerTest.kt` (fakes, Turbine)

**Interfaces:**
- Consumes: everything from Task 7.
- Produces:
  - `data class ApkInfo(val packageName: String, val versionCode: Long, val signerSha256: Set<String>)` and `fun interface ApkInfoReader { fun read(file: File): ApkInfo? }`
    - The Android implementation uses `getPackageArchiveInfo(path, PackageInfoFlags.of(GET_SIGNING_CERTIFICATES))` and lowercase-hex SHA-256 of each `apkContentsSigners` entry.
  - `data class InstalledApp(val packageName: String, val versionCode: Long, val signerSha256: Set<String>)`
  - `sealed interface VerifyResult { data object Ok; data object HashMismatch; data object Unreadable; data object WrongPackage; data object NotNewer; data object SignatureMismatch }`
  - `class ApkVerifier(reader: ApkInfoReader) { fun verify(apk: File, expectedSha256: String, installed: InstalledApp, pinnedCertSha256: String?): VerifyResult }`
    - checks run in this order: hash, readable, package, version, signer
    - the signer must intersect the installed signers AND contain the pinned digest when one is set
  - `sealed interface DownloadResult { data class Ok(val file: File); data class Failed(val reason: String) }` and `class ApkDownloader(http: OkHttpClient) { suspend fun download(url: String, dest: File, expectedSize: Long, onProgress: (Float) -> Unit): DownloadResult }`
    - downloads to `dest.tmp`, then renames
    - a size mismatch or IOException deletes the temp file and returns Failed
  - `sealed interface InstallOutcome { data object Success; data object NeedsUserAction; data class Failed(val reason: String) }` and `interface InstallerGateway { suspend fun install(apk: File): InstallOutcome }`
    - The Android implementation uses a `PackageInstaller` session in `MODE_FULL_INSTALL`, with `setRequireUserAction(USER_ACTION_NOT_REQUIRED)` and, on API 34+, `setRequestUpdateOwnership(true)`.
    - The result comes back through `InstallResultReceiver`, using a mutable PendingIntent.
    - `STATUS_PENDING_USER_ACTION` launches the confirm intent with `FLAG_ACTIVITY_NEW_TASK`.
  - `sealed interface UpdateUiState`, with these states: `NotConfigured`, `Idle(lastCheckedMillis: Long?)`, `Checking`, `UpToDate(lastCheckedMillis: Long)`, `Available(info)`, `Downloading(progress: Float)`, `Verifying`, `Installing`, `NeedsInstallPermission`, `Failed(reason: String)`
  - `class UpdateManager(checker, downloader, verifier, installer, installedApp: () -> InstalledApp, canInstall: () -> Boolean, cacheDir: File, config: UpdateConfig, clock: () -> Long)`
    - `val state: StateFlow<UpdateUiState>`
    - `suspend fun checkNow()`
    - `suspend fun downloadAndInstall()`
  - `UpdateWorker`, a `@HiltWorker` that runs `checkNow()` and posts a notification on `Available`. Schedule it with `fun scheduleDailyUpdateCheck(context)`, a periodic job every 24 h with a CONNECTED network constraint, unique name `"kattappa-update-check"`, policy KEEP.
  - `UpdateConfig` is provided by `:app` (Task 12).

- [ ] **Step 1:** Write `ApkVerifierTest`, one test per `VerifyResult`, using a fake `ApkInfoReader` and temp files with known contents. Include one case where the pinned digest is set and the signer matches the installed app but not the pin, which must give `SignatureMismatch`.
- [ ] **Step 2:** Write `ApkDownloaderTest`:
  - `ok_writesFile_reportsProgressTo1`
  - `truncatedBody_failsAndDeletesTmp`, where MockWebServer sets content-length 1000 and sends 10 bytes
  - `http500_fails`
- [ ] **Step 3:** Write `UpdateManagerTest`:
  - not configured → `NotConfigured`
  - check Available → state `Available`
  - `downloadAndInstall` without install permission → `NeedsInstallPermission`, and the downloader is never called
  - hash mismatch → `Failed("Downloaded file is corrupted. Nothing was installed.")`
  - signature mismatch → `Failed("Update is not signed by KATTAPPA's key. Nothing was installed.")`
  - happy path ends in `Installing`, and the fake installer received the file
- [ ] **Step 4:** Run `./gradlew :updater:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 5:** Implement. Notification channel id `updates`, name "App updates". The notification title is "KATTAPPA <version> is available", and tapping it opens Settings using the `kattappa://settings` deep link registered in Task 12.
- [ ] **Step 6:** Run the same command. Expected: PASS.
- [ ] **Step 7:** Commit: `feat(updater): download, verification, installer and daily check`.

### Task 9: `:feature:launcher`, Home and splash

**Files:**
- Create `feature/launcher/build.gradle.kts`.
- Create under `feature/launcher/src/main/kotlin/com/kattappa/assistant/feature/launcher/`:
  - `HomeUiState.kt`
  - `HomeHint.kt`
  - `HomeViewModel.kt`
  - `HomeScreen.kt`
  - `StartupInitializer.kt`
  - `SplashContent.kt`
- Test: `feature/launcher/src/test/kotlin/.../HomeViewModelTest.kt` and `HomeHintTest.kt`

**Interfaces:**
- Consumes:
  - `SettingsRepository`
  - `SystemStatusReader` and `SystemStatus`
  - `AssistantEngine`, `AssistantReply` and `AssistantAction`
  - `CoreState`, `KattappaCore`, `Waveform`, `HudBackground`
- Produces:
  - `data class Capabilities(val voiceInput: Boolean, val wakeWord: Boolean, val powerButton: Boolean)`. Phase 1 binds `Capabilities(false, false, false)` in `:app`.
  - `fun homeHint(c: Capabilities): String`:
    - wake word on → `Say "Hey Kattappa" or tap the core`
    - voice input on → `Tap the core or hold the power button` (the power-button part only if `powerButton`, otherwise `Tap the core to speak`)
    - otherwise → `Long-press the core to type a command`
  - `fun statusLine(s: SystemStatus): Pair<String, Boolean>` (text, isWarning). The first problem wins:
    - not default Home → `NOT SET AS HOME APP`
    - otherwise `READY TO ASSIST YOU` with isWarning false

    The microphone check is added in phase 2, when the microphone is used.
  - `data class HomeUiState(val coreState: CoreState, val hint: String, val status: String, val statusWarning: Boolean, val typing: Boolean, val userLine: String?, val replyLine: String?)`
  - `HomeViewModel`:
    - `val state: StateFlow<HomeUiState>`
    - `val events: Flow<HomeEvent>`, where `HomeEvent` is `OpenSettings | FixHomeRole`
    - `fun onResume()`: re-reads `SystemStatus`
    - `fun onCoreTap()`
    - `fun onCoreLongPress()`
    - `fun onTypedSubmit(text: String)`
    - `fun onTypingDismiss()`
  - `@Composable fun HomeRoute(onOpenSettings: () -> Unit, viewModel: HomeViewModel = hiltViewModel())`
  - `class StartupInitializer(settings, status)` with `val steps: List<String> = listOf("Loading settings", "Checking permissions")` and `suspend fun run(onStep: (Int) -> Unit)`. It completes once per process; a `@Singleton` flag means `alreadyDone` is true afterwards.

- [ ] **Step 1:** Write `HomeHintTest`, one test per branch above, with exact strings.
- [ ] **Step 2:** Write `HomeViewModelTest` (fakes, Turbine, `StandardTestDispatcher`):
  - `onCoreTap` with voice off sets `replyLine` to "Voice input arrives in phase 2. Long-press the core to type." and leaves `coreState` at `Idle`
  - `onCoreLongPress` sets `typing = true`
  - `onTypedSubmit("   ")` leaves the state unchanged and keeps `typing` true
  - `onTypedSubmit("settings")` emits `OpenSettings`, sets `userLine = "settings"` and `typing = false`
  - `onTypedSubmit("call papa")` sets `replyLine` to the stub text
  - `onResume` after the fake status flips `isDefaultHome` to false makes `status == "NOT SET AS HOME APP"` with `statusWarning == true`
  - a 600-character input → `userLine.length <= 123`
- [ ] **Step 3:** Run `./gradlew :feature:launcher:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 4:** Implement `HomeScreen`, matching the approved home image:
  - from top: "KATTAPPA" (Orbitron, cyan glow) and "YOUR PERSONAL AI ASSISTANT" (letter-spaced, muted)
  - `KattappaCore` centred, with a `Waveform` on each side
  - `hint` with a divider; the subtitles (`userLine`, `replyLine`, max 2 lines each, ellipsized)
  - `status` (warning colour when `statusWarning`)
  - floor ring from `HudBackground`

  Typing mode shows an `OutlinedTextField` docked above the IME, with the Send action and "Esc"/back to dismiss. Tapping the status line when it's a warning sends `FixHomeRole`. Use `LifecycleResumeEffect` → `onResume()`.
- [ ] **Step 5:** Implement `SplashContent(stepIndex, steps)`:
  - the K-core emblem (`KattappaCore` with a "K" glyph variant, or a separate `KEmblem` in this module)
  - "KATTAPPA", "YOUR PERSONAL AI ASSISTANT"
  - the current step's text and a progress bar at `(stepIndex+1)/steps.size`

  It is shown by `HomeRoute` until `StartupInitializer` finishes, but never for longer than 1500 ms.
- [ ] **Step 6:** Run the same command. Expected: PASS.
- [ ] **Step 7:** Commit: `feat(launcher): HUD home screen, honest hints, typed stub, splash`.

### Task 10: `:feature:settings`

**Files:**
- Create `feature/settings/build.gradle.kts`.
- Create under `feature/settings/src/main/kotlin/com/kattappa/assistant/feature/settings/`:
  - `SettingsUiState.kt`
  - `SettingsViewModel.kt`
  - `SettingsScreen.kt`
  - `LicensesScreen.kt`
- Test: `feature/settings/src/test/kotlin/.../SettingsViewModelTest.kt`

**Interfaces:**
- Consumes:
  - `SettingsRepository`
  - `SystemStatusReader`
  - `availableMessagingApps` and `isInstalled`
  - `UpdateManager` and `UpdateUiState`
  - `UpdateConfig`
  - the Hud components
- Produces:
  - `data class SettingsUiState(val language: AppLanguage, val messagingApp: MessagingApp, val messagingOptions: List<MessagingApp>, val isDefaultHome: Boolean, val versionName: String, val update: UpdateUiState, val autoCheck: Boolean)`
  - `SettingsViewModel`:
    - `fun onResume()`
    - `fun setLanguage(l: AppLanguage)`
    - `fun setMessagingApp(a: MessagingApp)`
    - `fun setAutoCheck(on: Boolean)`
    - `fun checkForUpdates()`
    - `fun installUpdate()`
  - `@Composable fun SettingsRoute(onBack: () -> Unit, onOpenLicenses: () -> Unit, viewModel: SettingsViewModel = hiltViewModel())`
- Panels, in order:
  - Language (HudSegmented)
  - Preferred Messaging App (only `messagingOptions`; if the saved app is no longer installed, show it with the "(not installed)" suffix)
  - Default Apps (Home: "KATTAPPA is your Home app" ✓ or "Set as Home app" `HudButton`)
  - Updates (version; auto-check switch; state text; "Check now" / "Install <version>" / "Allow installs" buttons by state)
  - About (version, licences link, "Weather data by Open-Meteo.com" is added in phase 4, not now)

- [ ] **Step 1:** Write the tests:
  - initial state reflects the fake repo and status
  - `setLanguage(GUJARATI)` persists through the fake repo
  - `onResume` after the fake status changes updates `isDefaultHome`
  - the saved `TELEGRAM` while only WhatsApp is installed is still listed in `messagingOptions`, and `availableMessagingApps` does not include it
  - expose `fun updateStatusText(u: UpdateUiState, formatTime: (Long) -> String): String` and test all ten states with these exact strings:

    | State | Text |
    |---|---|
    | NotConfigured | `Update source not configured` |
    | Idle(null) | `Not checked yet` |
    | Idle(t) | `Last checked ${formatTime(t)}` |
    | Checking | `Checking GitHub…` |
    | UpToDate(t) | `Up to date · checked ${formatTime(t)}` |
    | Available | `Version ${info.version} is available` |
    | Downloading(p) | `Downloading… ${(p*100).toInt()}%` |
    | Verifying | `Verifying download…` |
    | Installing | `Installing… confirm if Android asks` |
    | NeedsInstallPermission | `Allow KATTAPPA to install updates` |
    | Failed(r) | `r` |
- [ ] **Step 2:** Run `./gradlew :feature:settings:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement. `LicensesScreen` lists the OFL fonts (from assets) and the Apache-2.0 AndroidX, OkHttp and Kotlin libraries as static text.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(settings): HUD settings with real system state and updates`.

### Task 11: `:feature:onboarding`

**Files:**
- Create `feature/onboarding/build.gradle.kts`.
- Create under `feature/onboarding/src/main/kotlin/com/kattappa/assistant/feature/onboarding/`:
  - `OnboardingStep.kt`
  - `OnboardingViewModel.kt`
  - `OnboardingScreen.kt`
- Test: `feature/onboarding/src/test/kotlin/.../OnboardingViewModelTest.kt`

**Interfaces:**
- Consumes: `SettingsRepository`, `SystemStatusReader`, `SystemIntents`.
- Produces:
  - `enum class OnboardingStep { Language, Microphone, Notifications, HomeApp, Updates, Summary }`
  - `fun isSatisfied(step, status): Boolean`:
    - Microphone → `microphoneGranted`
    - Notifications → `notificationsGranted`
    - HomeApp → `isDefaultHome`
    - Updates → `canInstallPackages`
    - Language and Summary → false
  - `OnboardingViewModel`:
    - `val state: StateFlow<OnboardingUiState(step, satisfied: Boolean, language, summary: List<Pair<String, Boolean>>)>`
    - `fun onResume()`, `fun next()`, `fun skip()`, `fun back()`, `fun setLanguage(l)`
    - `fun finish()`: sets `onboardingCompleted = true`
  - `@Composable fun OnboardingRoute(onFinished: () -> Unit, viewModel: OnboardingViewModel = hiltViewModel())`
- Each step screen shows a title, a one-paragraph "Why", a Grant button and Skip. Grant buttons:
  - permission steps use `rememberLauncherForActivityResult(RequestPermission())`
  - HomeApp uses `SystemIntents.requestHomeRole`
  - Updates uses `manageUnknownSources`

  When `satisfied`, the screen shows "Done ✓" and Continue. The summary lists each item's real on/off status.

- [ ] **Step 1:** Write the tests:
  - the steps run in enum order
  - `skip` moves on without changing settings
  - `onResume` after the fake grants the microphone makes `satisfied` true
  - `finish` persists `onboardingCompleted`
  - `back` from Language stays on Language
  - the summary reflects the fake status
- [ ] **Step 2:** Run `./gradlew :feature:onboarding:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(onboarding): first-run setup reflecting real permissions`.

### Task 12: `:app` wiring, launcher behaviour and the device check

**Files:**
- Modify:
  - `app/build.gradle.kts`: Hilt, KSP, navigation, serialization, and `buildConfigField`s `UPDATE_REPO`, `UPDATE_API_BASE` and `UPDATE_CERT_SHA256` from the Gradle properties. Debug builds use the debug-cert digest computed at build time, or an empty string, which skips the pin.
  - `app/src/main/AndroidManifest.xml`
  - `HomeActivity.kt`
- Create under `app/src/main/kotlin/com/kattappa/assistant/`:
  - `KattappaApp.kt`
  - `KattappaNavHost.kt`
  - `NavigationPolicy.kt`
  - `di/AppModule.kt`
- Create `app/src/main/res/mipmap-anydpi/ic_launcher.xml` and `ic_launcher_round.xml`, plus `drawable/ic_launcher_foreground.xml`, `drawable/ic_launcher_monochrome.xml` and `values/colors.xml`. The icon is an original K inside a cyan ring on navy.
- Create `values/themes.xml`, with `Theme.Kattappa.Starting` built on core-splashscreen using the K icon and the navy background.
- Create `xml/network_security_config.xml`, in the debug source set only, allowing cleartext to `localhost` for the update end-to-end test.
- Test: `app/src/test/kotlin/com/kattappa/assistant/NavigationPolicyTest.kt`

**Interfaces:**
- Consumes everything above.
- Produces:
  - Routes: `@Serializable data object Onboarding`, `Home`, `Settings`, `Licenses`
  - `fun startDestination(onboardingCompleted: Boolean): Any`
  - `fun onHomeIntent(currentRoute: Any): HomeIntentAction`, where `HomeIntentAction` is `PopToHome | None`:
    - Settings and Licenses → PopToHome
    - Home → None
    - Onboarding → None (setup is not abandoned)
  - deep link `kattappa://settings`

**Manifest and behaviour:**
- **HomeActivity:**
  - intent filters MAIN + LAUNCHER, and MAIN + HOME + DEFAULT
  - `launchMode="singleTask"`, `clearTaskOnLaunch="true"`, `stateNotNeeded="true"`, `excludeFromRecents="true"`, `screenOrientation="portrait"`, `windowSoftInputMode="adjustResize"`, `theme="@style/Theme.Kattappa.Starting"`
  - `onNewIntent` with CATEGORY_HOME → `onHomeIntent`
  - `BackHandler` on the Home route consumes back
  - edge-to-edge drawing
- **Application:**
  - `KattappaApp` is `@HiltAndroidApp` and `Configuration.Provider` (`HiltWorkerFactory`)
  - removes WorkManager's default initializer from `InitializationProvider`
  - calls `scheduleDailyUpdateCheck` when the `updateAutoCheck` setting is true and `UpdateConfig.isConfigured`
- **Permissions declared:** `RECORD_AUDIO` and `POST_NOTIFICATIONS`, along with what `:updater` merges in. `allowBackup="false"`.

- [ ] **Step 1:** Write `NavigationPolicyTest` covering every branch of `startDestination` and `onHomeIntent`.
- [ ] **Step 2:** Run `./gradlew :app:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement. Add every module to `settings.gradle.kts`.
- [ ] **Step 4:** Run `./gradlew testDebugUnitTest lintDebug assembleDebug`. Expected: BUILD SUCCESSFUL, all tests pass, and lint reports no errors.
- [ ] **Step 5:** Check on the device, the phone (or emulator `test_device` if the phone isn't attached):
  1. `adb install -r app/build/outputs/apk/debug/app-debug.apk`
  2. Launch the app and complete onboarding: grant the microphone and notifications; set as Home, picking "KATTAPPA" in the system dialog.
  3. Press the device Home button. The KATTAPPA home screen shows with the core, and the status line reads `READY TO ASSIST YOU`.
  4. Long-press the core, type `settings` and submit. Settings opens.
  5. Change the language to ગુજરાતી, then press Home. Home shows.
  6. `adb shell am force-stop com.kattappa.assistant.debug`, reopen the app, open Settings. ગુજરાતી is still selected.
  7. Switch the default Home back to the stock launcher in system Settings, then return to KATTAPPA. The status shows `NOT SET AS HOME APP` in amber.
  8. Take a screenshot (`adb exec-out screencap -p > %TEMP%/home.png`) and compare it with the approved image's layout.

  Record the results in `docs/phase1-device-check.md`.
- [ ] **Step 6:** Commit: `feat(app): wire modules, launcher behaviour, navigation and icon`.

### Task 13: Signing, release pipeline, docs and the update end-to-end check

**Files:**
- Create:
  - `keystore.properties` (git-ignored) holding `storeFile`, `storePassword`, `keyAlias` and `keyPassword`
  - `.github/workflows/ci.yml`
  - `.github/workflows/release.yml`
  - `CHANGELOG.md`
  - `README.md`
  - `docs/release.md`
  - `tools/fake-github/server.py` (debug end-to-end helper)
- Modify:
  - `app/build.gradle.kts` (release `signingConfig`, which reads the `keystore.properties` file or the env vars `KATTAPPA_KEYSTORE_FILE`, `KATTAPPA_KEYSTORE_PASSWORD`, `KATTAPPA_KEY_ALIAS` and `KATTAPPA_KEY_PASSWORD`; `isMinifyEnabled = true` with the R8 rules the modules need)
  - `gradle.properties` (`kattappa.releaseCertSha256`)

**Interfaces:**
- Consumes: the version properties (Task 1) and the updater asset naming `kattappa-X.Y.Z.apk` / `.apk.sha256` (Task 7).
- Produces:
  - the release workflow contract: a `vX.Y.Z` tag → a release with those two assets
  - repository secrets `KATTAPPA_KEYSTORE_BASE64`, `KATTAPPA_KEYSTORE_PASSWORD`, `KATTAPPA_KEY_ALIAS` and `KATTAPPA_KEY_PASSWORD`

Steps:
- [ ] **Step 1:** Generate the keystore. Do this once, and check first that the file does not already exist.
  - `keytool -genkeypair -keystore D:/Hemang/Keys/kattappa-release.jks -alias kattappa -keyalg RSA -keysize 4096 -validity 10950 -dname "CN=KATTAPPA, O=Personal"`
  - The password is 32 random characters, generated with `python -c "import secrets;print(secrets.token_urlsafe(24))"`.
  - Write `keystore.properties`.
  - Put the SHA-256 certificate fingerprint (`keytool -list -v`), lowercase without colons, into `gradle.properties` as `kattappa.releaseCertSha256`.
- [ ] **Step 2:** Build the release and check its signature:
  - `./gradlew assembleRelease`
  - `"$ANDROID_HOME/build-tools/37.0.0/apksigner" verify --print-certs app/build/outputs/apk/release/app-release.apk`

  Expected: the SHA-256 digest matches `kattappa.releaseCertSha256`. Install it on the phone; it launches.
- [ ] **Step 3:** Write `ci.yml`:
  - on push and pull_request
  - `actions/checkout@v5`, `actions/setup-java@v5` (temurin 21), `gradle/actions/setup-gradle@v5`
  - `./gradlew testDebugUnitTest lintDebug assembleDebug`
- [ ] **Step 4:** Write `release.yml`:
  - on push tags `v*.*.*`, with `permissions: contents: write`
  - fail unless `${GITHUB_REF_NAME#v}` equals the `kattappa.versionName` in `gradle.properties`
  - decode `KATTAPPA_KEYSTORE_BASE64` to `$RUNNER_TEMP/release.jks`
  - `./gradlew testDebugUnitTest :core:common:test :domain:test assembleRelease`
  - copy the APK to `kattappa-X.Y.Z.apk`; `sha256sum kattappa-X.Y.Z.apk > kattappa-X.Y.Z.apk.sha256`
  - extract the `## [X.Y.Z]` section of `CHANGELOG.md` to notes
  - `gh release create vX.Y.Z kattappa-X.Y.Z.apk kattappa-X.Y.Z.apk.sha256 --title "KATTAPPA X.Y.Z" --notes-file notes.md`

  Check both files with `python -c "import yaml,sys;[yaml.safe_load(open(f)) for f in sys.argv[1:]]" .github/workflows/*.yml`.
- [ ] **Step 5:** Write `tools/fake-github/server.py` (Python standard library only). Arguments: `--port 8080 --repo owner/repo --apk <path> --version X.Y.Z`.
  - It serves `/repos/owner/repo/releases/latest` as JSON, with asset URLs pointing at itself.
  - It also serves `/download/kattappa-X.Y.Z.apk` and the `.sha256` file computed at start-up.
- [ ] **Step 6:** Run the update end-to-end check on the phone (debug builds, debug key):
  1. Build `-Pkattappa.versionName=0.1.0 -Pkattappa.updateRepo=test/kattappa -Pkattappa.updateApiBase=http://localhost:8080` and install it.
  2. Build `0.1.1` with the same flags and copy that APK aside.
  3. `adb reverse tcp:8080 tcp:8080`, then start the server with the 0.1.1 APK.
  4. In Settings, tap Check now → "0.1.1 available" → Install. The first time, allow installs from KATTAPPA and confirm the system prompt.
  5. The app restarts. Settings shows version 0.1.1.
  6. Then serve a tampered APK (one byte appended, with the sha256 of the original). Expected: `Failed("Downloaded file is corrupted. Nothing was installed.")` and the version is unchanged.

  Record the results in `docs/phase1-device-check.md`.
- [ ] **Step 7:** Write the docs.
  - `README.md`: what KATTAPPA is, phase status, build commands, and a warning to back up the keystore.
  - `docs/release.md`: bump the version → CHANGELOG → commit → `git tag vX.Y.Z` → push the tag; secrets setup with `gh secret set`; key backup.
  - `CHANGELOG.md`: `## [0.1.0]` listing what Phase 1 delivers.
- [ ] **Step 8:** Run `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 9:** Commit: `build: release signing, CI and release workflows, docs`. Confirm `git status` shows no `.jks`, `keystore.properties` or `local.properties`.
