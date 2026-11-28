# Phase 5b ("Only my voice" and the lock-screen wallpaper) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking. The owner chose **Native** execution (implement every task in this session, one whole-branch review at the end).

**Goal:** An opt-in "Only my voice" check on the wake word (off by default; enrol 5 times; encrypted print; Low/Medium/High), and an opt-in lock-screen wallpaper drawn in code.

**Architecture:** Builds on 5a. `WakeWordListener` gains an optional `DetectionVerifier` and a bounded in-memory ring buffer that exists only while a verifier is active; a detection is verified off the read loop with a 1 s limit (speaker embedding by sherpa-onnx `SpeakerEmbeddingExtractor`, cosine against an AES-GCM-encrypted print). The speaker model is downloaded on enable through the existing `WakeWordModelStore` mechanism. The wallpaper is a separate small feature (a code-drawn bitmap applied with `WallpaperManager` on a button press).

**Tech Stack:** Kotlin, Compose, Hilt, DataStore, sherpa-onnx v2.0.3 (native speaker code already in the shipped .so), Android Keystore, Robolectric, Truth, kotlinx-coroutines-test.

**Spec:** `docs/superpowers/specs/2026-11-28-kattappa-phase5b-only-my-voice-design.md` (read it; this plan only fixes names, files and tests).

## Global Constraints

- Branch `phase-5b-only-my-voice` from `main`; version `0.6.0` (`gradle.properties`, versionCode 600); minSdk 31, targetSdk 36.
- "Only my voice" and the wallpaper are **off / untouched by default**. Off means off: no speaker model, no ring buffer, no enrolment prompt, no stored print, no wallpaper change.
- Ring buffer ~3 s of 16 kHz mono audio, only while a verifier is active; the verified window is the last ~2 s; **no audio ever written to disk or logged**.
- Enrolment: the **first phrase in the list**, **5** recordings of **3 s**, averaged then L2-normalised; the print applies to every phrase.
- Strictness `Low | Medium | High`, default `Medium`; cosine thresholds start at **0.40 / 0.55 / 0.70** (placeholders until measured).
- A single verification that errors or takes **> 1 s** ignores that detection (counted as an error); a verifier that cannot be built reads as off (anyone accepted, reason shown). A rejected detection does not start the 3 s cooldown.
- Print storage: AES-GCM, random **12-byte** nonce, key in Android Keystore, one file in `filesDir`; unreadable file = not enrolled.
- Speaker model: pinned URL, size and SHA-256 verified before use; only a **confirmed-licence** model ships (else stop and ask the owner); licence + attribution in README and the licences screen.
- Wallpaper: `WallpaperManager.setBitmap(bitmap, null, true, FLAG_LOCK)` only on a button press; `Remove` = `clear(FLAG_LOCK)`; both buttons always shown; `SET_WALLPAPER` in the manifest.
- UI states plainly: not a lock; a recording can fool it; it may miss you; tapping always works.
- Never stage `*/bin/*`; commit with explicit paths; tests first; read test results from the XML (`sumres.py`-style), not the quiet console; end each task with a ledger line in `.superpowers/sdd/2026-11-28-kattappa-phase5b-only-my-voice/progress.md`.

## Review Focus

1. **A rejected, errored or too-slow verification, or a verification still running when the wake word is paused or stopped, must never call `onDetected`** (Task 4 tests).
2. **A corrupt, truncated or foreign-key print file** must read as "not enrolled", never crash (Task 3).
3. **Off means off:** with no verifier the listener allocates no ring buffer and behaves exactly like 5a; the switch off stores/keeps nothing (Tasks 4, 5).
4. **Enrolment on a quiet or noisy phone:** a recording that is too quiet or too clipped is refused and re-asked; Delete and Re-enrol work even when the model is missing (Task 5).
5. **Wallpaper on odd screens and refusals:** renderer at tiny and very tall sizes, and `clear`/`setBitmap` throwing or refusing give a sentence, not a crash (Task 7).

## File Structure

| Area | Files (new unless marked) |
|---|---|
| `:voice` vendored | `com/k2fsa/sherpa/onnx/SpeakerEmbeddingExtractor.kt` (v2.0.3 source, unmodified) |
| `:voice` model | `wakeword/WakeWordModelStore.kt` (modify: single-file specs), `speaker/SpeakerModel.kt` (spec, file name) |
| `:voice` print | `speaker/VoiceMatch.kt` (cosine, normalise, average, thresholds), `speaker/VoicePrintStore.kt` (`VoicePrint`, `PrintCipher`, `EncryptedVoicePrintStore`, `KeystoreAesGcmCipher`) |
| `:voice` check | `speaker/DetectionVerifier.kt` (interface, `VerifyResult`), `speaker/SherpaSpeakerVerifier.kt`, `speaker/AudioRing.kt`, `wakeword/WakeWordListener.kt` (modify) |
| `:voice` enrol | `speaker/VoiceEnroller.kt` (`EnrolRecorder`, `EnrolSample`), `speaker/OnlyMyVoice.kt` (`onlyMyVoiceEnabled`) |
| `:core:data` | `AssistantSettings.kt`, `SettingsRepository.kt`, `InMemory…`, `DataStore…`, contract test (modify) |
| `:app` | `wakeword/WakeWordService.kt` (modify: build verifier), `wallpaper/*` |
| `:feature:settings` | `WakeWordPanel.kt`, `SettingsViewModel.kt`, `SettingsUiState.kt`, `AssistantFeaturesPanel.kt`, `WallpaperPanel.kt`, `WakeWordDiagnosticsText.kt` (modify/new) |
| Docs | `CHANGELOG.md`, `README.md`, licences screen, `docs/decisions.md`, `docs/phase5b-device-check.md`, `docs/phase5b-wording-review.md` |

---

### Task 1: Vendor the speaker API; let the model store fetch a single file

**Files:** create `voice/src/main/kotlin/com/k2fsa/sherpa/onnx/SpeakerEmbeddingExtractor.kt`; modify `voice/NOTICE`, `voice/.../wakeword/WakeWordModelStore.kt`; test `voice/src/test/.../wakeword/WakeWordModelStoreTest.kt` (extend).

**Interfaces:**
- Produces: `data class ModelSpec(url, sizeBytes, sha256, keep: Set<String>, singleFile: String? = null)`: when `singleFile` is set the download is that one file (not a tar.bz2): it is size/SHA-256 verified, then moved to `<dir>/model/<singleFile>`; `keep == setOf(singleFile)`. Everything else about `WakeWordModelStore(dir, http, spec)` (state, cancel, delete, marker, `startDownload`) is unchanged. Vendored API: `SpeakerEmbeddingExtractorConfig(model: String, numThreads: Int, debug: Boolean, provider: String)`, `SpeakerEmbeddingExtractor(config)` with `createStream()`, `isReady(stream)`, `compute(stream): FloatArray`, `dim()`, `release()`, and `OnlineStream` (already vendored).

- [ ] **Step 1:** Write failing tests in `WakeWordModelStoreTest`: `singleFileSpec_isDownloadedVerifiedAndInstalledAsThatFile`, `singleFileSpec_wrongHash_installsNothing`, `singleFileSpec_truncated_installsNothing`, `singleFileSpec_cancel_leavesNothing`, and `tarSpec_stillWorks` (the 20 existing tests keep passing).
- [ ] **Step 2:** `./gradlew :voice:testDebugUnitTest` → the new tests FAIL.
- [ ] **Step 3:** Fetch `SpeakerEmbeddingExtractor.kt` from the sherpa-onnx `v2.0.3` tag (`kotlin-api/`) into the vendored folder unmodified (same package); add it to `voice/NOTICE`. Implement `singleFile` in `WakeWordModelStore.fetchAndInstall` (skip `extract()`, move the verified temp file).
- [ ] **Step 4:** Run the same command → PASS; `./gradlew :voice:compileDebugKotlin` compiles the vendored file.
- [ ] **Step 5:** Commit `feat(voice): vendor the speaker-embedding API; model store can fetch a single file`.

---

### Task 2: Pick and pin the speaker model (measurement)

**Files:** create `voice/src/main/kotlin/com/kattappa/assistant/voice/speaker/SpeakerModel.kt`; notes appended to the spec's ledger (`progress.md`) and `docs/decisions.md`.

**Interfaces:**
- Produces: `object SpeakerModel { val spec: ModelSpec; const val FILE: String; val defaultThresholds: Map<Strictness, Float> }` where `enum class Strictness { Low, Medium, High }` (in `voice/speaker/VoiceMatch.kt` file created here as a stub holding only the enum).

- [ ] **Step 1:** Download the candidates (NVIDIA TitaNet-small first, then 3D-Speaker CAM++, ERes2Net, WeSpeaker ResNet34) from the sherpa-onnx speaker-embedding release into a scratch folder; record each file's size and SHA-256 and **find and record each model's licence** (model card/upstream repo). Only a confirmed-licence model may ship.
- [ ] **Step 2:** With the Python `sherpa-onnx` package (as in 5a), embed the existing recordings in `voice/src/androidTest/assets/wakeword/` (Zira: `hey_katappa`, `katappa`; David: `david_hey_katappa`, `david_katappa`; control: `other_sentence`) plus more TTS voices if available. Enrol from one voice (average of its clips); score every other clip by cosine. Record the score table per model.
- [ ] **Step 3:** Choose per the spec's licence rule (if the confirmed-licence model separates clearly worse than an unconfirmed one: **stop and ask the owner**). Write `SpeakerModel` with the pinned URL, exact size, SHA-256, file name, and starting thresholds placed between the measured same-voice and other-voice scores (keep the 0.40/0.55/0.70 spread logic; note the numbers).
- [ ] **Step 4:** Test `SpeakerModelTest`: `specIsPinned` (https URL, sizeBytes > 0, 64-hex sha256, `keep == setOf(FILE)`, `singleFile == FILE`) and `thresholdsAreOrdered` (Low < Medium < High). Run → PASS.
- [ ] **Step 5:** Commit `feat(voice): pinned speaker model and starting thresholds` with the measurement table in the ledger.

---

### Task 3: Voice print maths and encrypted storage

**Files:** create `voice/.../speaker/VoiceMatch.kt` (extend the stub), `voice/.../speaker/VoicePrintStore.kt`; tests `VoiceMatchTest`, `VoicePrintStoreTest` (JVM).

**Interfaces:**
- Produces:
  - `object VoiceMatch { fun normalise(v: FloatArray): FloatArray; fun average(vs: List<FloatArray>): FloatArray /* mean then L2-normalised; empty list = IllegalArgumentException */; fun cosine(a: FloatArray, b: FloatArray): Float; fun threshold(s: Strictness): Float /* SpeakerModel.defaultThresholds */ }`
  - `class VoicePrint(val values: FloatArray)`
  - `interface PrintCipher { fun encrypt(plain: ByteArray): ByteArray /* nonce(12) + ciphertext+tag */; fun decrypt(blob: ByteArray): ByteArray? /* null on any failure */ }`
  - `class AesGcmCipher(keyProvider: () -> javax.crypto.SecretKey) : PrintCipher` (random 12-byte nonce each time) and `fun keystoreCipher(alias: String = "kattappa_voice_print"): PrintCipher` (Android Keystore AES-256, no user auth).
  - `interface VoicePrintStore { fun load(): VoicePrint?; fun save(p: VoicePrint); fun delete(); fun exists(): Boolean }` and `class EncryptedVoicePrintStore(file: File, cipher: PrintCipher) : VoicePrintStore`.

- [ ] **Step 1:** Write failing tests. `VoiceMatchTest`: `cosineOfIdenticalIs1`, `cosineOfOrthogonalIs0`, `cosineIsScaleInvariant`, `averageIsUnitLength`, `averageOfNothingThrows`, `zeroVectorNormalisesToZeroNotNaN`, `lengthMismatchCosineIs0`. `VoicePrintStoreTest` (software `AesGcmCipher`): `saveThenLoadRoundTrips`, `fileDoesNotContainThePlainFloats`, `twoSavesUseDifferentNonces`, `truncatedFileLoadsNull`, `flippedByteLoadsNull`, `fileFromAnotherKeyLoadsNull`, `emptyFileLoadsNull`, `missingFileLoadsNull`, `deleteRemovesTheFile_andExistsIsFalse`, `deleteWhenMissingIsFine`, `saveReplacesAtomicallyNeverLeavingHalfAFile`.
- [ ] **Step 2:** Run → FAIL.
- [ ] **Step 3:** Implement. Atomic save: write `file.tmp` then rename. `load()` returns null (never throws) for every failure.
- [ ] **Step 4:** Run → PASS. Robolectric `KeystoreCipherTest` is **not** possible (no Keystore on the JVM): cover `keystoreCipher` in an instrumented test `KeystoreCipherTest` (round trip on the emulator), run in Task 8.
- [ ] **Step 5:** Commit `feat(voice): voice print maths and AES-GCM encrypted storage`.

---

### Task 4: The verifier, the ring buffer, and the listener hook

**Files:** create `voice/.../speaker/AudioRing.kt`, `speaker/DetectionVerifier.kt`, `speaker/SherpaSpeakerVerifier.kt`; modify `voice/.../wakeword/WakeWordListener.kt`; tests `AudioRingTest`, `WakeWordListenerVerifierTest` (JVM), `SherpaSpeakerVerifierTest` (instrumented, Task 8).

**Interfaces:**
- Produces:
  - `class AudioRing(capacity: Int)`: `fun append(chunk: FloatArray)`; `fun last(n: Int): FloatArray` (oldest-first, shorter if fewer held); `fun clear()`. Never holds more than `capacity` samples.
  - `sealed interface VerifyResult { data class Accepted(val score: Float); data class Rejected(val score: Float); data object Error }`; `fun interface DetectionVerifier : AutoCloseable { suspend fun verify(audio: FloatArray): VerifyResult; override fun close() {} }`.
  - `class SherpaSpeakerVerifier(modelFile: File, print: VoicePrint, strictness: () -> Strictness) : DetectionVerifier` (embeds the window via `SpeakerEmbeddingExtractor`, `VoiceMatch.cosine` against the print, `>= threshold` accepts; any exception → `Error`); `companion fun create(modelFile, print, strictness): Result<SherpaSpeakerVerifier>`.
  - `WakeWordListener(... , verifier: () -> DetectionVerifier? = { null }, verifyTimeoutMillis: Long = 1_000, ringSamples: Int = 48_000, verifyWindowSamples: Int = 32_000)` and `WakeWordStats(detections, lastDetectionMillis, rejected: Int = 0, verifyErrors: Int = 0, lastScore: Float? = null)`.
- Behaviour (listener): with `verifier() == null` the listener is **exactly 5a** (no ring allocated, no coroutines added). With a verifier, every chunk is also appended to the ring; on a keyword hit it launches **one** verification of `ring.last(verifyWindowSamples)` off the read loop (a hit while one is running is ignored); `Accepted` → the existing `register(phrase)` path (cooldown, stats, `onDetected`); `Rejected` → `rejected++`, `lastScore`, no cooldown, no `onDetected`; `Error` or timeout → `verifyErrors++`, nothing else. A verification result arriving after `pause()`, `stop`, a rebuild, or a call/silenced pause is **dropped**. The verifier is built lazily with the detector and re-read when it changes (a changed instance rebuilds like phrases do); the ring is cleared on pause.

- [ ] **Step 1:** Write failing tests. `AudioRingTest`: `keepsOnlyTheLastCapacitySamples`, `lastNReturnsOldestFirst`, `lastMoreThanHeldReturnsWhatThereIs`, `clearEmpties`. `WakeWordListenerVerifierTest` (fake verifier with scripted results, fake detector, test clock): `noVerifier_behavesLikeBefore_andAllocatesNoRing` (a `ringAllocations` counter hook stays 0), `accepted_callsOnDetected_once_andStartsCooldown`, `rejected_neverCallsOnDetected_countsIt_andDoesNotStartCooldown` (a second hit 1 s later that is accepted fires), `error_isCounted_andIgnored`, `timeout_isCountedAsError_andIgnored` (verifier hangs 5 s; ignored at 1 s), `aHitWhileVerifying_isIgnored`, `resultAfterPause_isDropped`, `resultAfterCancel_isDropped`, `verifierReceivesTheLastWindowOfAudio` (assert the samples), `ringIsClearedOnPause`, `changingTheVerifier_rebuildsTheDetector`.
- [ ] **Step 2:** Run `./gradlew :voice:testDebugUnitTest` → FAIL.
- [ ] **Step 3:** Implement; use `withTimeoutOrNull` per verification and a `Mutex`/flag for "one at a time"; verification runs on `readContext`-independent dispatcher param `verifyContext: CoroutineContext = EmptyCoroutineContext`.
- [ ] **Step 4:** Run → PASS (all 5a listener tests still pass).
- [ ] **Step 5:** Commit `feat(voice): speaker verification of wake-word detections (off the read loop, 1 s limit, in-memory window)`.

---

### Task 5: Settings, the effective rule, and enrolment

**Files:** modify `core/data/.../AssistantSettings.kt`, `SettingsRepository.kt`, `InMemorySettingsRepository.kt`, `DataStoreSettingsRepository.kt`, contract test `FeatureSettingsContract.kt`; create `voice/.../speaker/OnlyMyVoice.kt`, `speaker/VoiceEnroller.kt`; tests `OnlyMyVoiceTest`, `VoiceEnrollerTest` (JVM).

**Interfaces:**
- Produces:
  - Settings: `onlyMyVoiceOn: Boolean = false`, `onlyMyVoiceStrictness: String = "Medium"` (validated `Low|Medium|High`); `suspend fun setOnlyMyVoiceOn(on: Boolean)`, `suspend fun setOnlyMyVoiceStrictness(name: String)` (unknown name throws `IllegalArgumentException`, like `setWakeWordSensitivity`).
  - `fun onlyMyVoiceEnabled(switchOn: Boolean, wakeWordEnabled: Boolean, modelInstalled: Boolean, enrolled: Boolean): Boolean` and `fun onlyMyVoiceMissing(switchOn, wakeWordEnabled, modelInstalled, enrolled): OnlyMyVoiceMissing?` where `enum class OnlyMyVoiceMissing { WakeWord, Model, Enrolment }` (first missing, in that order; null when none or when the switch is off).
  - `sealed interface EnrolSample { data class Good(val embedding: FloatArray); data object TooQuiet; data object TooLoud /* clipped */; data object NoMicrophone; data class Failed(val reason: String) }`; `interface VoiceEnroller { suspend fun recordOne(phrase: String): EnrolSample }` implemented by `SherpaVoiceEnroller(sourceFactory, extractorFactory, pause: WakeWordPause, modelPresent, readContext)` (3 s in memory via the same pattern as `PronunciationTrainer`; picks the ~2 s around the loudest part; RMS below `MIN_RMS` → `TooQuiet`, more than `MAX_CLIPPED_FRACTION` of samples at full scale → `TooLoud`; audio dropped after embedding; pauses the wake word and always resumes); `object Enrolment { const val ROUNDS = 5; fun build(samples: List<FloatArray>): VoicePrint }` (= `VoiceMatch.average`).

- [ ] **Step 1:** Write failing tests: contract tests (both repos) `onlyMyVoice_defaultsOff_andMedium`, `setOnlyMyVoiceOn_persists`, `strictness_isSaved_andUnknownThrows`; `OnlyMyVoiceTest`: `enabledOnlyWhenAllFourAreTrue` (all 16 combinations), `missingReportsTheFirstMissingInOrder`, `missingIsNullWhenTheSwitchIsOff`; `VoiceEnrollerTest` with fakes: `goodRecording_returnsAnEmbedding_andResumesTheWakeWord`, `quietRecording_isTooQuiet`, `clippedRecording_isTooLoud`, `noMicrophone`, `modelMissing_isFailed_withoutTouchingTheMicrophone`, `cancelled_resumesTheWakeWord`, `audioIsNotRetained` (the fake extractor sees one array; nothing else holds it), `buildAveragesFive`.
- [ ] **Step 2:** Run `./gradlew :core:data:testDebugUnitTest :voice:testDebugUnitTest` → FAIL.
- [ ] **Step 3:** Implement (DataStore keys `only_my_voice_on`, `only_my_voice_strictness`).
- [ ] **Step 4:** Run → PASS.
- [ ] **Step 5:** Commit `feat: Only my voice settings, the effective rule and the enrolment recorder`.

---

### Task 6: Wire it into the service, Settings and diagnostics

**Files:** modify `app/.../wakeword/WakeWordService.kt`, `app/.../di/AppModule.kt`, `voice/.../di/VoiceModule.kt`, `feature/settings/.../{SettingsViewModel,SettingsUiState,WakeWordPanel,AssistantFeaturesPanel,WakeWordDiagnosticsText}.kt`; tests `WakeWordServiceTest` (extend), `AssistantFeaturesViewModelTest` (extend), `WakeWordDiagnosticsTextTest` (extend).

**Interfaces:**
- Consumes: Tasks 1–5 (`SpeakerModel.spec` store as a second `WakeWordModelControl`, `VoicePrintStore`, `DetectionVerifier`, `VoiceEnroller`, `onlyMyVoiceEnabled`).
- Produces: in the service, `verifier = { if (enabled) current else null }` where `enabled` is re-evaluated from settings + `onlyMyVoiceEnabled(...)`; building fails → reported as `OnlyMyVoiceMissing`-style reason in diagnostics and the check is **not** enabled. `SettingsUiState` gains `onlyMyVoiceOn`, `onlyMyVoiceEnabled`, `onlyMyVoiceMissing: OnlyMyVoiceMissing?`, `onlyMyVoiceStrictness`, `speakerModelState: DownloadState`, `enrolled: Boolean`, `enrol: EnrolState?` (`round`, `message`, `done`), `rejectedCount`. `SettingsViewModel` gains `setOnlyMyVoice(on)`, `setOnlyMyVoiceStrictness(Strictness)`, `startEnrolment()`, `cancelEnrolment()`, `deleteMyVoice()`, `cancelSpeakerDownload()`. Setup walk when turning it on: wake word must be enabled (else message "Turn on the wake word first"), then speaker model (download, cancel, verify) → 5 enrolment rounds (each shows the result: good / too quiet / too loud, redo that round) → the stored switch is set on only when the gate reads enabled. Delete: removes the print, keeps the model, switch reads off (stored preference kept). Diagnostics lines add `Voice check: off | on | off (<reason>)`, `Accepted/rejected/errors since start`, `Last score: 0.xx`.

- [ ] **Step 1:** Write failing tests: service `verifierIsOnlyUsed_whenTheCheckIsEnabled` (off → the listener got `null`), `buildFailure_meansAnyoneIsAccepted_andIsReported`; VM `turningOn_withoutTheWakeWord_asksForItFirst`, `turningOn_walksModelThenFiveRounds_andTurnsOnOnlyAtTheEnd`, `quietRound_isRedone_notCounted`, `modelDownloadFailure_staysOff`, `cancelDuringEnrolment_keepsNothing`, `deleteMyVoice_removesThePrint_andTheSwitchReadsOff_butThePreferenceStays`, `deleteWorks_evenWithTheModelMissing`, `strictness_isSaved`, `lostModelOrPrint_makesTheSwitchReadOff_withTheReason`, `printReturning_switchesItBackOn`; diagnostics text tests for the three new lines.
- [ ] **Step 2:** Run `./gradlew :feature:settings:testDebugUnitTest :app:testDebugUnitTest` → FAIL.
- [ ] **Step 3:** Implement. Panel (inside the Wake word panel): switch, honest note (the exact sentence from the spec), strictness segmented control, Re-enrol, Delete my voice, model progress with Cancel, "on, but not checking: <reason>" line.
- [ ] **Step 4:** Run the same command plus `./gradlew lintDebug :app:assembleDebug` → PASS, 0 lint errors.
- [ ] **Step 5:** Commit `feat(settings): Only my voice (guided setup, enrolment, strictness, diagnostics)`.

---

### Task 7: Lock-screen wallpaper

**Files:** create `app/.../wallpaper/HudWallpaperRenderer.kt`, `app/.../wallpaper/WallpaperApplier.kt`, `feature/settings/.../WallpaperPanel.kt`; modify `app/src/main/AndroidManifest.xml` (`SET_WALLPAPER`), `SettingsViewModel`/`SettingsUiState`/`SettingsScreen`; tests `HudWallpaperRendererTest` (Robolectric), `WallpaperApplierTest` (Robolectric/fake), VM test.

**Interfaces:**
- Produces: `object HudWallpaperRenderer { fun render(width: Int, height: Int): Bitmap }` (dark navy `#050A12` background, concentric cyan rings and a K-core emblem centred slightly above the middle so the system clock stays clear; sizes clamped to 1..4096 each side; deterministic); `fun interface WallpaperService { suspend fun apply(): WallpaperResult; suspend fun remove(): WallpaperResult }` with `sealed interface WallpaperResult { data object Done; data class Failed(val reason: String) }`; `class AndroidWallpaperService(context, renderer, dispatcher)` (screen size from `WindowManager.currentWindowMetrics`; `WallpaperManager.setBitmap(bmp, null, true, FLAG_LOCK)`; `clear(FLAG_LOCK)`; `SecurityException`/`IOException`/`RuntimeException` → `Failed` with a plain sentence; bitmap recycled after use); `SettingsViewModel.applyWallpaper()` / `removeWallpaper()` and `SettingsUiState.wallpaperStatus: String?`.
- Panel text (verbatim): "Set HUD lock-screen wallpaper" / "Remove", note "Remove puts the lock screen back to the phone's default picture, not the one you had before."

- [ ] **Step 1:** Write failing tests: renderer `hasTheRequestedSize`, `clampsAbsurdSizes`, `isDeterministic` (same pixels twice), `backgroundIsNavyAtTheCorners`, `centreAreaHasCyan`; applier (fake `WallpaperManager` seam) `appliesOnlyTheLockScreenFlag`, `removeClearsOnlyTheLockScreen`, `securityExceptionIsReported`, `bitmapIsRecycled`; VM `nothingIsAppliedWithoutAPress` (no service call at construction/resume), `applyAndRemoveReportTheResult`.
- [ ] **Step 2:** Run → FAIL.
- [ ] **Step 3:** Implement (Canvas/Paint only; no image assets). Render off the main thread.
- [ ] **Step 4:** Run → PASS; `./gradlew lintDebug` 0 errors; emulator screenshot of the Settings panel and (if the emulator allows) the resulting lock screen into `docs/screenshots/phase5b/`.
- [ ] **Step 5:** Commit `feat: optional HUD lock-screen wallpaper (button press only)`.

---

### Task 8: Docs, version 0.6.0, measurements, review

**Files:** modify `gradle.properties` (`kattappa.versionName=0.6.0`), `CHANGELOG.md`, `README.md` (privacy: speaker model download; licences incl. the chosen speaker model's licence and attribution), licences screen list in `LicensesScreen.kt`, `docs/decisions.md`; create `docs/phase5b-device-check.md`, `docs/phase5b-wording-review.md`, instrumented tests `voice/src/androidTest/.../SherpaSpeakerVerifierTest.kt`, `KeystoreCipherTest.kt`.

- [ ] **Step 1:** Instrumented tests on the emulator (model pushed to the test app's own `files` folder as in 5a): `SherpaSpeakerVerifierTest` (enrol from one voice's clips; the same voice's other clips accepted, the other voice and the control sentence rejected at Medium; record the scores), `KeystoreCipherTest` (round trip, wrong alias fails closed). Run with `adb shell am instrument` if the Gradle run stalls (see 5a notes: `MSYS_NO_PATHCONV=1`, Windows paths for `adb push`, let the app create its own folder).
- [ ] **Step 2:** `docs/phase5b-device-check.md`: how to enrol, accept/reject counts with you vs another person vs the TV at each strictness, how it feels when you have a cold, battery with the check on vs off, wallpaper apply/remove on the Nothing Phone; what could not be checked here. `docs/phase5b-wording-review.md`: every new sentence (Settings text is English only; spoken/notification phrases in en/hi/gu if any were added).
- [ ] **Step 3:** Version, changelog, README, licences screen, decisions (including the measured model table and the thresholds).
- [ ] **Step 4:** Full verification: `./gradlew testDebugUnitTest :core:common:test :domain:test` (read the XML), then `./gradlew lintDebug`, then `./gradlew assembleRelease` separately; verify signature fingerprint `f76e8492…0bf2`, versionCode 600, 16 KB alignment, APK size delta. Emulator off-state checks (no ring/model/print files, no wallpaper change at install) and screenshots in `docs/screenshots/phase5b/`.
- [ ] **Step 5:** Fast-forward `main` (`git fetch . phase-5b-only-my-voice:main`), then the whole-branch review (code-reviewer agent over the branch diff; Review Focus above as its brief), fix pass test-first, final report with rulings and deferred minors. Commit `docs: phase 5b docs, version 0.6.0`.

---

## Self-review (done)

- **Spec coverage:** switch/off-by-default (T5, T6), effective rule and preference kept (T5, T6), detection path + failure handling + ring (T4), enrolment on first phrase and any-phrase print (T5, T6), encrypted storage (T3), model download/pin/licence/pick (T1, T2, T8), strictness (T3, T5, T6), honest UI text and diagnostics (T6), wallpaper incl. Remove/always-both-buttons/no memory (T7), docs/licences/version (T8). The spec's "rejected detection does not start cooldown" is a named test in T4.
- **Types:** `Strictness` defined in T2 and used in T3–T6; `VoicePrint`/`VoicePrintStore` T3 used T4–T6; `DetectionVerifier`/`VerifyResult` T4 used T6; `OnlyMyVoiceMissing` T5 used T6; `ModelSpec.singleFile` T1 used T2.
- **Proportion:** the plan is signatures, test names and values; no function bodies except where the spec fixes behaviour.
