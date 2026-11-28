# Phase 5a Wake Word and Lock-Screen Overlay Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add an opt-in "Hey Kattappa" / "Kattappa" wake word that opens KATTAPPA's listening overlay from any app and from the lock screen, with safe locked-phone behaviour, an honest microphone arbiter and on-phone measurement tools.

**Architecture:** A pure-Kotlin pipeline in `:voice` (`AudioSource` → `KeywordDetector` → `WakeWordListener`) tested with fakes, wrapped by a microphone foreground service that is started only while the feature is enabled and KATTAPPA is visible. Detections open the overlay either directly (app visible) or through the `VoiceInteractionService` session. The Phase 4 `FeatureGate` guards every entry point; the model is downloaded on enable and verified by SHA-256.

**Tech Stack:** Kotlin, sherpa-onnx v2.0.3 (JNI + vendored Kotlin API), commons-compress (bzip2 extraction), AudioRecord, ForegroundService (microphone), VoiceInteractionService, Hilt, WorkManager (existing), Robolectric, Truth, coroutines-test.

**Spec:** `docs/superpowers/specs/2026-11-28-kattappa-phase5a-wake-word-design.md` (owner approved the two-step split), on top of the main design §6.1, §6.2, §6.8 and the Phase 4 design.

## Global Constraints

- The wake word is **off by default**: until its switch is on and every requirement is met there is no microphone capture, no foreground service, no notification, no model download and no permission request for it.
- A switch shows the real state: stored choice AND requirement (assistant role, microphone permission, notification permission on Android 13+, model present and verified).
- sherpa-onnx **v2.0.3**; native `libsherpa-onnx-jni.so` + `libonnxruntime.so` only; release builds ship `arm64-v8a` only, debug builds also `x86_64`. Kotlin API sources are vendored unchanged under package `com.k2fsa.sherpa.onnx` with their Apache-2.0 notice.
- Model (**amended in Task 3**: the "mobile" package crashes with sherpa-onnx 2.0.3): URL `https://github.com/k2-fsa/sherpa-onnx/releases/download/kws-models/sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01.tar.bz2`, size 17,626,723 bytes, SHA-256 `f170013b4716e41b62b9bfd809687c207cef798ef9bc6534d524e17af9b6561a`. Keep only `encoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx` (4,807,159 B), `decoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx` (277,985 B), `joiner-epoch-12-avg-2-chunk-16-left-64.int8.onnx` (163,380 B), `tokens.txt`, `bpe.model`. A file whose hash differs is deleted and reported as failed. The model is never bundled in the APK.
- Audio never touches disk or logs. Detection ring buffers are in memory only.
- The microphone service starts only while KATTAPPA is visible; it stops the moment the feature is disabled.
- minSdk 31 / targetSdk 36, version-checked APIs, lint 0 errors, 16 KB-aligned native libraries.
- Replies in English, Hindi and Gujarati (`Phrases`); new Hindi/Gujarati drafts go to `docs/phase5a-wording-review.md`.
- Tests: JUnit4, Truth, `runTest`, Robolectric `@Config(sdk = [35])`; `backgroundScope` work needs `runCurrent()`. Gradle flake: on `Could not get file mode`, `FileNotFoundException`, "Test process encountered an unexpected problem" or a file-lock error run `./gradlew --stop`, delete the affected `build` dir and retry; always check results from the XML result files, never from a quiet console. Run test, lint and `assembleRelease` as separate invocations.
- Commit messages end with `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>`. Stage explicit paths only (never `git add <module>` / `core`: tracked-adjacent `*/bin/*` build leftovers must stay out).

## Review Focus

1. **Microphone held while it should not be.** A conversation, a call (audio mode `IN_CALL`/`IN_COMMUNICATION`), or another app's recording: the wake word releases the microphone and resumes after. Tested in Tasks 5 and 6.
2. **Detection storm.** The same phrase heard repeatedly (TV, echo) must not open the overlay again and again: cooldown, and no new detection while a conversation is active. Task 5.
3. **Locked phone.** A detection over the lock screen, then "call Papa" / "open WhatsApp" / "read my messages": none may run; only the safe list runs. Task 2.
4. **Off means off.** Switching the wake word off, or losing the assistant role / microphone permission / model, stops the service, releases the microphone and removes the notification at once; nothing restarts it. Tasks 7 and 9.
5. **Corrupt or interrupted model download.** A wrong hash, a truncated file, a cancelled or failed download leaves no usable partial model and the switch stays off; a later retry works. Task 4.
6. **Service killed.** If Android kills the service it is restarted only when Home is shown again and only while enabled. Task 7.

---

## File Structure

| Area | Files (new unless marked) |
|---|---|
| `:core:data` | `AssistantSettings.kt`, `SettingsRepository.kt`, `DataStoreSettingsRepository.kt`, `InMemorySettingsRepository.kt`, `FeatureGateWiring.kt` (modify) |
| `:domain` | `feature/AssistantFeature.kt` (modify), `feature/WakeWord.kt` (`WakeWordSensitivity`, `WakeWordPause`), `engine/RuleAssistantEngine.kt` + `engine/LockPolicy.kt`, `Phrases.kt`, `conversation/ConversationController.kt` (modify) |
| `:voice` | `wakeword/KeywordDetector.kt`, `SherpaKeywordDetector.kt`, `WakeWordModelStore.kt`, `WakeWordListener.kt`, `AudioSource.kt`, `AndroidAudioSource.kt`, `MicArbiter.kt`, `WakeWordService.kt`, `WakeWordController.kt`; `com/k2fsa/sherpa/onnx/*.kt` (vendored); `src/main/jniLibs/**`; `NOTICE` |
| `:integration` | `assistant/AssistRouter.kt`, `KattappaAssistantServices.kt` (modify), `system/FeatureRequirementsReader.kt` (modify) |
| `:app` | `AssistantOverlayActivity.kt`, `briefing/BriefingSync.kt` → `FeatureSync.kt` (modify), `di/AppModule.kt`, manifest |
| `:feature:launcher` | `HomeViewModel.kt`, `HomeHint.kt`, `HomeScreen.kt` (modify) |
| `:feature:settings` | `WakeWordPanel.kt`, `WakeWordSetup.kt`, `SettingsViewModel.kt`, `SettingsUiState.kt`, `SettingsScreen.kt`, `WakeWordDiagnosticsScreen.kt` (modify/new) |
| Docs | `CHANGELOG.md`, `README.md`, `docs/phase5a-device-check.md`, `docs/phase5a-wording-review.md`, `docs/decisions.md`, `gradle.properties` |

---

### Task 1: The WakeWord feature, its settings, gate and live hints

**Files:** modify the `:core:data` files above, `domain/.../feature/AssistantFeature.kt`, `Phrases.kt`, `FeatureRequirementsReader.kt`, `HomeHint.kt`, `HomeViewModel.kt`, `AppModule.kt`; create `domain/.../feature/WakeWord.kt`. Tests: the existing repository contract test (`FeatureSettingsContract`), `FeatureGateWiringTest`, `PhrasesTest`/`ActionPhrasesTest`, `HomeViewModelTest`, `FeatureRequirementsReaderTest`.

**Interfaces:**
- Produces: `AssistantFeature.WakeWord`; `enum class WakeWordSensitivity { Low, Medium, High }` and `interface WakeWordPause { suspend fun pause(); fun resume(); companion object { val None: WakeWordPause } }` (None does nothing) in `com.kattappa.assistant.domain.feature`; `AssistantSettings` gains `wakeWordOn: Boolean = false`, `wakeWordPhrases: List<String> = listOf("HEY KATTAPPA", "KATTAPPA")`, `wakeWordSensitivity: String = "Medium"`; `SettingsRepository.setWakeWordPhrases(list: List<String>)` (blank/duplicate entries removed, at most 5, each at most 40 chars), `setWakeWordSensitivity(name: String)` (unknown name → `IllegalArgumentException`); `setFeatureOn("WakeWord", ...)` accepted; `Phrases.featureOff(WakeWord, l)`; `FeatureRequirementsReader.isMet(WakeWord)` = role held AND `RECORD_AUDIO` granted AND (SDK < 33 OR `POST_NOTIFICATIONS` granted) AND `WakeWordModel.isInstalled()` (constructor parameter `modelInstalled: () -> Boolean`); `Capabilities` stays but `HomeViewModel` overrides `wakeWord`/`powerButton` from `gate.isEnabled(WakeWord/PowerButton)` live.
- [ ] **Step 1: Write failing tests:** contract: `wakeWordDefaultsOff_withTheTwoPhrases_andMediumSensitivity`; `setWakeWordPhrases_trimsDropsBlanksAndDuplicates_capsAtFive`; `setWakeWordSensitivity_unknown_throws`; `setFeatureOn_wakeWord_isIndependent`; wiring: `wakeWordSwitchMapsToItsFeature`; phrases: `featureOff` for `WakeWord` in all languages; reader: wake word needs all four requirements (each flipped alone makes it false); `homeHint_followsTheGate`: wake word enabled → "Say “Hey Kattappa” or tap the core", power button enabled and not wake word → "Tap the core or hold the power button", neither → "Tap the core to speak"; `HomeViewModelTest.hintFollowsTheGate_liveWhenASwitchIsTurnedOn`.
- [ ] **Step 2:** Run `./gradlew :core:data:testDebugUnitTest :domain:test :feature:launcher:testDebugUnitTest :integration:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement. `homeHint` keeps its existing branches; the VM builds `Capabilities` per emission from the gate. In `AppModule` the base `Capabilities` has both false.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit `feat: wake-word feature, settings, gate and live home hint`.

---

### Task 2: Locked-phone policy in the engine

**Files:** create `domain/.../engine/LockPolicy.kt`; modify `RuleAssistantEngine.kt`. Test: `RuleAssistantEngineTest`, `LockPolicyTest`.

**Interfaces:**
- Consumes: `FeatureServices.lock` (`DeviceLock`).
- Produces: `object LockPolicy { fun allowedWhileLocked(c: Command): Boolean }` returning true only for `TimeNow`, `DateToday`, `Weather`, `Flashlight`, `Volume`, `SetAlarm`, `SetTimer`, `ChangeLanguage`, `CheckUpdates`, `Cancel`, `Unknown`, `Question` (it only offers a search, which itself needs unlock, see below); false for everything else (`OpenApp`, `OpenKattappaSettings`, `OpenSystemSettings`, `Call`, `CallNumber`, `CallAgain`, `Message`, `CalendarToday`, `Briefing`, `ReadNotifications`). In the engine, `fresh(u)` checks `features.lock.isLocked() && !LockPolicy.allowedWhileLocked(command)` before acting → `EngineReply(Phrases.needUnlock(l))` with no action and no pending question. Answers to an already pending question (yes/no/choice) are unaffected (the question could only have been asked in a permitted state), **except** that `OfferSearch` answered "yes" while locked says `needUnlock` (a web search opens an app). `Phrases.needUnlock` already exists.
- [ ] **Step 1: Write failing tests (engine, `features.lock.locked = true`):** `locked_callPapa_asksToUnlock_andDoesNothing` (no action, no pending: a following "yes" does not call); `locked_openWhatsApp_asksToUnlock`; `locked_message_asksToUnlock`; `locked_settings_asksToUnlock`; `locked_calendar_andNotifications_andBriefing_askToUnlock`; `locked_time_date_weather_work`; `locked_flashlight_volume_alarm_timer_work`; `locked_changeLanguage_cancel_work`; `locked_unknownCommand_saysNotUnderstood_notUnlock`; `locked_question_offersNoSearch_butAsksToUnlock`; `unlocked_everythingWorksAsBefore` (re-run a call and an open-app); `locked_hindiAndGujarati_askToUnlockInTheirLanguage`; `LockPolicyTest`: every `Command` subclass is classified (a test that enumerates `Command::class.sealedSubclasses` and fails if one is neither in the allow list nor the deny list, so a new command cannot be forgotten).
- [ ] **Step 2:** Run `./gradlew :domain:test`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit `feat(domain): only safe commands run while the phone is locked`.

---

### Task 3: sherpa-onnx integration and the keyword detector

**Files:** create `voice/src/main/kotlin/com/k2fsa/sherpa/onnx/*.kt` (vendored from tag v2.0.3: `KeywordSpotter.kt`, `OnlineStream.kt`, `FeatureConfig.kt`, `OnlineRecognizer.kt` and whatever they reference, `QnnConfig.kt`, `HomophoneReplacerConfig.kt`, `VersionInfo.kt`), `voice/NOTICE`, `voice/src/main/jniLibs/arm64-v8a/{libonnxruntime.so,libsherpa-onnx-jni.so}` and `voice/src/debug/jniLibs/x86_64/{…}`; `voice/.../wakeword/KeywordDetector.kt`, `SherpaKeywordDetector.kt`; modify `voice/build.gradle.kts` (`ndk { abiFilters }` handled in `:app`: release `arm64-v8a`, debug `arm64-v8a` + `x86_64`; `packaging.jniLibs` keep), `.gitattributes`/`.gitignore` so binaries are committed deliberately (or fetched by a `tools/fetch-sherpa.ps1` script verified by SHA-256: decide and record a Ruling; the libraries must not be silently re-downloaded at build time). Tests: `SherpaKeywordDetectorTest` (instrumented on the emulator, `voice/src/androidTest`), `KeywordDetectorFakeTest` (JVM).

**Interfaces:**
- Produces in `com.kattappa.assistant.voice.wakeword`: `interface KeywordDetector : AutoCloseable { fun accept(samples: FloatArray, sampleRate: Int): String? }` returns the detected phrase (as given in the keyword list) or null; `fun interface KeywordDetectorFactory { fun create(modelDir: File, phrases: List<String>, sensitivity: WakeWordSensitivity): Result<KeywordDetector> }` — `Result.failure` with a readable message when a phrase cannot be tokenised or the model files are missing; `class SherpaKeywordDetectorFactory : KeywordDetectorFactory`; thresholds: `Low` → threshold 0.35 boost 1.0, `Medium` → 0.25 / 1.5, `High` → 0.15 / 2.0 (starting values to be tuned on the phone).
- [ ] **Step 1: Write the failing tests:** JVM: a `FakeKeywordDetector` honours the interface (returns scripted phrases) — used by later tasks. Instrumented (run on the emulator with `./gradlew :voice:connectedDebugAndroidTest`): `detects_heyKattappa_inASynthesizedRecording` (a 16 kHz mono WAV of "Hey Kattappa" generated once with Windows speech synthesis and committed under `voice/src/androidTest/assets/`, with 0.5 s of silence either side, fed in 100 ms chunks, after the model files are copied from the downloaded tarball into the instrumentation cache by the test setup using the verified download of Task 4's `WakeWordModelStore` or a copy placed in `/data/local/tmp`; record how in a Ruling); `does_not_fire_onSilence`; `does_not_fire_onAnotherSentence` ("what is the weather today"); `rejects_aPhraseTheModelCannotTokenise` (for example a string of punctuation) → `Result.failure`.
- [ ] **Step 2:** Run the instrumented test. Expected: FAIL (classes missing).
- [ ] **Step 3:** Implement `SherpaKeywordDetectorFactory`: build `KeywordSpotterConfig` with `modelConfig.transducer` (encoder int8, decoder, joiner int8), `tokens`, `modelingUnit = "bpe"`, `bpeVocab = <dir>/bpe.model`, `numThreads = 1`, `keywordsThreshold`/`keywordsScore` from the sensitivity; keywords are the phrases (upper-cased) joined by newlines with the model's own text tokeniser; read samples as floats in [-1,1]; decode while ready; after a keyword result, `reset(stream)`.
- [ ] **Step 4:** Run the instrumented test on the emulator. Expected: PASS for the detection test (if the synthesised voice is not detected at the default threshold, tune the threshold for the *test only* and record the finding; real accuracy is a phone measurement), and `./gradlew :voice:testDebugUnitTest :app:assembleDebug` still passes. Confirm the 16 KB alignment of the shipped libraries (python ELF check from the plan notes) in a Ruling.
- [ ] **Step 5:** Commit `feat(voice): sherpa-onnx keyword detector (native libraries, vendored API)`.

---

### Task 4: The model store (download, verify, extract, delete)

**Files:** create `voice/.../wakeword/WakeWordModelStore.kt`, `voice/.../wakeword/ModelSpec.kt`; modify `voice/build.gradle.kts` (add `commons-compress`, `okhttp`, `kotlinx-coroutines`), `gradle/libs.versions.toml`. Tests: `WakeWordModelStoreTest` (JVM with MockWebServer and generated tar.bz2 fixtures).

**Interfaces:**
- Produces: `data class ModelSpec(val url: String, val sizeBytes: Long, val sha256: String, val keep: Set<String>)` and `object WakeWordModel { val spec: ModelSpec (the pinned values) }`; `sealed interface DownloadState { data object Idle; data class Downloading(val fraction: Float); data object Verifying; data object Installed; data class Failed(val reason: String) }`; `class WakeWordModelStore(dir: File, http: OkHttpClient, spec: ModelSpec = WakeWordModel.spec)` with `val state: StateFlow<DownloadState>`, `fun isInstalled(): Boolean` (all kept files exist with their recorded sizes), `fun modelDir(): File`, `suspend fun download()` (idempotent, one at a time), `fun cancel()`, `fun delete()`.
- Behaviour: download to `<dir>/download.tmp`; progress from content length; verify SHA-256 over the whole file **before** extracting; extract only `keep` entries (matched by file name, path-traversal safe) into `<dir>/model/`; write a small `installed.json` marker with the sizes only after everything succeeded; any failure or cancel deletes the temp file and any half-extracted files.
- [ ] **Step 1: Write failing tests:** `happyPath_downloadsVerifiesExtractsOnlyTheKeptFiles_andIsInstalled`; `wrongHash_isRejected_andNothingIsLeftBehind` (Review Focus 5); `truncatedDownload_failsCleanly` (server closes early); `serverError_failsWithAReadableReason`; `cancel_midDownload_leavesNoPartialModel_andALaterRetryWorks`; `extraFilesInTheArchive_areNotExtracted`; `pathTraversalEntry_isIgnored`; `isInstalled_isFalse_ifAKeptFileIsMissingOrTheWrongSize`; `delete_removesEverything`; `secondDownloadWhileOneRuns_doesNotStartAnother`; `progressFractionsIncrease_andEndAtInstalled`.
- [ ] **Step 2:** Run `./gradlew :voice:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement with `okhttp3`, `MessageDigest`, `BZip2CompressorInputStream` + `TarArchiveInputStream`; `Dispatchers.IO`.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit `feat(voice): verified, cancellable download of the wake-word model`.

---

### Task 5: The listener: audio pipeline, cooldown, microphone states

**Files:** create `voice/.../wakeword/AudioSource.kt`, `AndroidAudioSource.kt`, `WakeWordListener.kt`; fakes in `:core:testing` (`FakeAudioSource`, `FakeKeywordDetector`). Tests: `WakeWordListenerTest` (JVM), `AndroidAudioSourceTest` (Robolectric, limited).

**Interfaces:**
- Produces: `interface AudioSource : AutoCloseable { fun start(): Boolean; fun read(buffer: ShortArray): Int /* -1 when stopped or silenced */; val silenced: Boolean }`; `class AndroidAudioSource(context)` (`AudioRecord`, 16 kHz mono PCM16, `VOICE_RECOGNITION`, registers an `AudioRecordingCallback` to set `silenced`, returns false from `start()` without the permission); `class WakeWordListener(sourceFactory: () -> AudioSource, detectorFactory: KeywordDetectorFactory, modelDir: () -> File, phrases: () -> List<String>, sensitivity: () -> WakeWordSensitivity, callGuard: () -> Boolean /* true when a call is active */, clock: () -> Long, onDetected: (String) -> Unit)` with `suspend fun run()` (loops until cancelled), `fun pause()`, `fun resume()`, `val state: StateFlow<ListenerState>` (`Stopped, Listening, Paused(reason: PauseReason)`), `val stats: StateFlow<WakeWordStats>` (`detections: Int`, `lastDetectionMillis: Long?`). `enum class PauseReason { Conversation, Call, Silenced, NoPermission, NoModel, DetectorError }`.
- Behaviour: reads 100 ms chunks, converts to float, feeds the detector, applies a **3 s cooldown** after each detection and ignores detections while paused; releases the audio source (`close()`) whenever paused for any reason and re-acquires on resume; when `callGuard()` is true or the source is silenced it pauses and retries every 3 s; a `Result.failure` from the detector factory pauses with `DetectorError` and retries only when phrases/sensitivity change or on `resume()`; no audio is retained beyond the current chunk and the detector's own state.
- [ ] **Step 1: Write failing tests (fake audio, fake detector, test clock):** `detection_callsOnDetected_once_thenCooldownIgnoresTheNext3Seconds`; `afterTheCooldown_aSecondDetectionCounts`; `pause_releasesTheSource_andResumeAcquiresAgain` (Review Focus 1); `whileACallIsActive_itPauses_withReasonCall_andResumesWhenTheCallEnds`; `whenTheSourceIsSilenced_itPausesWithReasonSilenced_andRetries`; `noPermission_start_false_pausesWithReasonNoPermission_andDoesNotSpin`; `detectorFactoryFailure_pausesWithDetectorError_andRetriesOnlyOnResumeOrChange`; `phrasesChange_rebuildsTheDetector`; `sensitivityChange_rebuildsTheDetector`; `stats_countDetections_andRecordTheLastTime`; `cancelling_run_closesSourceAndDetector`; `noAudioIsKept_chunksAreNotAccumulated` (the fake source records every buffer reference; assert the listener never holds more than the current chunk: assert via a test detector that sees at most the chunk length per call); `detectionWhilePaused_isIgnored`.
- [ ] **Step 2:** Run `./gradlew :voice:testDebugUnitTest :core:testing:build`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit `feat(voice): wake-word listener with cooldown and microphone hand-off`.

---

### Task 6: The microphone arbiter and the conversation

**Files:** create `voice/.../wakeword/MicArbiter.kt`; modify `domain/.../conversation/ConversationController.kt`, `feature/launcher/.../HomeViewModel.kt`, `app/.../di/AppModule.kt`. Tests: `MicArbiterTest`, `ConversationControllerTest`.

**Interfaces:**
- Consumes: `WakeWordPause` (Task 1), `WakeWordListener` (Task 5).
- Produces: `class MicArbiter : WakeWordPause` holding a count of conversation holders and a reference to the current listener: `suspend fun pause()` (increments; pauses the listener with `Conversation`), `fun resume()` (decrements; when the count reaches 0 resumes the listener), `fun attach(listener: WakeWordListener?)`; `ConversationController(... , wakeWord: WakeWordPause = WakeWordPause.None)` calls `pause()` before it opens the recogniser in `listen()` and `resume()` in the `finally` of the turn (including cancel, error, `present`), so the microphone is handed back exactly once per turn however it ends.
- [ ] **Step 1: Write failing tests:** arbiter: `pauseThenResume_resumesTheListener`; `twoOverlappingPauses_resumeOnlyAfterBoth`; `resumeWithoutPause_isIgnored`; `attachWhilePaused_pausesTheNewListener`; controller (with a recording `WakeWordPause`): `aListeningTurn_pausesBeforeStt_andResumesAfter`; `aTurnThatIsCancelled_stillResumes`; `aTurnThatErrors_stillResumes`; `chainedQuestions_pauseOnce_resumeOnceAtTheEnd`; `aTypedTurn_doesNotTouchTheMicrophone` (no pause/resume); `presentedBriefing_doesNotPause`.
- [ ] **Step 2:** Run `./gradlew :voice:testDebugUnitTest :domain:test`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command plus `:feature:launcher:testDebugUnitTest`. Expected: PASS.
- [ ] **Step 5:** Commit `feat: one microphone owner at a time (wake word yields to conversations)`.

---

### Task 7: The foreground service and when it runs

**Files:** create `voice/.../wakeword/WakeWordService.kt`, `WakeWordController.kt`; modify `app/.../briefing/BriefingSync.kt` → rename `FeatureSync` (briefing + wake word), `app/.../KattappaApp.kt`, `app/.../di/AppModule.kt`, `voice/src/main/AndroidManifest.xml`, `app/src/main/AndroidManifest.xml`. Tests: `WakeWordControllerTest` (JVM), `FeatureSyncTest` (extend `BriefingSyncTest`), `WakeWordServiceTest` (Robolectric, foreground type and notification).

**Interfaces:**
- Produces: `interface WakeWordRunner { fun start(); fun stop(); val running: Boolean }` implemented by `WakeWordController(context)` (starts/stops `WakeWordService` with `startForegroundService`/`stopService`); `FeatureSync.sync(replace: Boolean, visible: Boolean)` additionally: if `gate.isEnabled(WakeWord)` **and** `visible` and not running → `runner.start()`; if not enabled → `runner.stop()` (visible or not). `WakeWordService`: `foregroundServiceType="microphone"`, persistent notification channel `wakeword` (low importance, ongoing) "KATTAPPA is listening for “Hey Kattappa”" (text localised) with a Stop action that turns the **switch off** (`settings.setFeatureOn("WakeWord", false)`); on start it re-checks the gate and stops itself if disabled; owns the `WakeWordListener` (from Task 5) wired to `MicArbiter.attach`; `onDetected` posts a `DetectionRouter` call (Task 8); `onDestroy` releases everything. Manifest: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `RECORD_AUDIO` (already), `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.
- [ ] **Step 1: Write failing tests:** controller/sync: `enabled_andVisible_startsTheService`; `enabled_butNotVisible_doesNotStartIt` (Review Focus 6: restart only when Home is shown); `alreadyRunning_isNotStartedTwice`; `switchedOff_stopsIt_whetherOrNotVisible`; `roleLost_stopsIt`; `permissionRevoked_stopsIt`; `modelDeleted_stopsIt` (Review Focus 4); `neverStarted_whileOff` (no calls to the runner at all); service (Robolectric): `startsInTheForeground_withMicrophoneType_andTheListeningNotification`; `itStopsItselfAtOnce_ifTheGateIsOff`; `stopAction_turnsTheSwitchOff_andStopsTheService`; `onDestroy_releasesTheListener`; app start with the switch off creates no channel and posts no notification.
- [ ] **Step 2:** Run `./gradlew :voice:testDebugUnitTest :app:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement. `HomeViewModel.onResume` calls `resync` with `visible = true`; the app-start sync passes `visible = false`; the `FeatureResync` seam gains the flag via a new `suspend fun resync(visible: Boolean)` (update callers/tests).
- [ ] **Step 4:** Run the same command, then `./gradlew lintDebug` for the manifest. Expected: PASS, 0 lint errors.
- [ ] **Step 5:** Commit `feat: wake-word foreground service, started only while enabled and visible`.

---

### Task 8: From a detection to the overlay

**Files:** create `app/.../AssistantOverlayActivity.kt`, `integration/.../assistant/DetectionRouter.kt`, `integration/.../assistant/SessionRegistry.kt`; modify `AssistRouter.kt`, `KattappaAssistantServices.kt`, `app/src/main/AndroidManifest.xml`, `app/.../HomeActivity.kt`, `feature/launcher/.../HomeLaunchRequests.kt`. Tests: `AssistRouterTest` (extend), `DetectionRouterTest`, `AssistantOverlayActivityTest` (Robolectric).

**Interfaces:**
- Produces: `enum class AssistTrigger { PowerButton, WakeWord }`; `AssistRouter.route(trigger: AssistTrigger): Intent?` — null unless the trigger's own feature is enabled; the intent targets `AssistantOverlayActivity` (action `ACTION_LISTEN`, flags `NEW_TASK | CLEAR_TOP`); `object SessionRegistry { var service: VoiceInteractionService? (weak) ; fun show(trigger): Boolean }` where `KattappaVoiceInteractionService` registers in `onReady` and unregisters in `onShutdown`, and `show` calls `service.showSession(Bundle("trigger"), 0)`; `class DetectionRouter(isAppVisible: () -> Boolean, requests: (HomeRequest) -> Unit, sessions: (AssistTrigger) -> Boolean)` with `fun onDetected()`: if visible → `requests(HomeRequest.Listen)`; else `sessions(WakeWord)`; `HomeViewModel` already re-checks the gate on `Listen`, which now accepts either `PowerButton` **or** `WakeWord` being enabled. `KattappaSession.onShow(args)` reads the trigger (default `PowerButton`) and asks `AssistRouter.route(trigger)`. `AssistantOverlayActivity`: `setShowWhenLocked(true)`, `setTurnScreenOn(true)`, `launchMode="singleTask"`, own task affinity, `excludeFromRecents`, transparent-style theme; hosts the Home core screen content with an overlay flag that removes the settings entry and the status line, starts listening on launch, finishes ~2 s after the conversation returns to idle, and on back.
- [ ] **Step 1: Write failing tests:** router: `wakeWordTrigger_needsTheWakeWordSwitch_notThePowerButtonOne`; `powerButtonTrigger_needsThePowerButtonSwitch`; `bothOff_routesNowhere`; `intentTargetsTheOverlay_withTheListenAction`; detection: `appVisible_goesStraightToHome`; `appInBackground_asksTheSession`; `noSessionAvailable_doesNothing_notACrash`; registry: `serviceRegistersOnReady_andUnregistersOnShutdown`; `showWithoutAService_returnsFalse`; overlay: `showsOverTheLockScreen_andTurnsTheScreenOn`; `finishesAfterIdle`; `listensOnLaunch`; Home: `listenRequest_withOnlyWakeWordEnabled_startsListening`; `listenRequest_withBothOff_doesNothing`.
- [ ] **Step 2:** Run `./gradlew :integration:testDebugUnitTest :app:testDebugUnitTest :feature:launcher:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement; wire `WakeWordService.onDetected` to `DetectionRouter.onDetected()`; track visibility with a process-wide `AppVisibility` (resumed-activity counter via `ActivityLifecycleCallbacks` in `KattappaApp`).
- [ ] **Step 4:** Run the same command, then `./gradlew lintDebug`. Expected: PASS, 0 lint errors.
- [ ] **Step 5:** Commit `feat: wake word and power button open a listening overlay, also over the lock screen`.

---

### Task 9: Settings: the Wake word panel and its guided setup

**Files:** create `feature/settings/.../WakeWordPanel.kt`, `WakeWordSetup.kt`; modify `SettingsViewModel.kt`, `SettingsUiState.kt`, `SettingsScreen.kt`, `AssistantFeaturesPanel.kt`. Tests: `WakeWordSetupTest` (pure), `AssistantFeaturesViewModelTest` additions.

**Interfaces:**
- Produces: `enum class WakeWordStep { Microphone, Notifications, AssistantRole, Model }` and `object WakeWordSetup { fun nextStep(micGranted: Boolean, notificationsGranted: Boolean, roleHeld: Boolean, modelInstalled: Boolean, sdk: Int): WakeWordStep? }` (notifications skipped below SDK 33; null when everything is met); `FeatureSetupEvent.RequestPermission(RECORD_AUDIO | POST_NOTIFICATIONS)`, `OpenDefaultAssistant`, `StartModelDownload` and `RequestBatteryExemption`; `SettingsUiState` gains `wakeWordPhrases`, `wakeWordSensitivity`, `modelState: DownloadState`; `SettingsViewModel` gains `WakeWordModelStore`-backed `startModelDownload()`, `cancelModelDownload()`, `deleteModel()`, `setWakeWordSensitivity(level)`, `addPhrase(text)`, `removePhrase(text)` (validated with `KeywordDetectorFactory` when the model is installed: an untokenisable phrase is rejected with a message), `onFeatureToggle(WakeWord, on)` runs the sequence: the next missing step's event, re-evaluated on every permission result / resume / download completion until none is missing, then `setFeatureOn("WakeWord", true)`; turning off stops everything immediately and (as a separate button) deleting the model.
- [ ] **Step 1: Write failing tests:** `nextStep` table: nothing granted → Microphone; mic only → Notifications (SDK 33+) / AssistantRole (SDK 32); mic+notifications → AssistantRole; plus role → Model; all → null; VM: `wakeWord_togglingOn_walksTheSteps_inOrder_andTurnsOnOnlyAtTheEnd`; `wakeWord_denyingMicrophone_staysOff_andClearsPending`; `wakeWord_modelDownloadFailure_staysOff_andShowsTheReason`; `wakeWord_cancelDownload_staysOff`; `wakeWord_turningOff_isImmediate_evenMidSetup`; `wakeWord_roleLostLater_switchReadsOff`; `addPhrase_rejectsBlankDuplicateAndSixth`; `addPhrase_untokenisable_isRejectedWithAMessage`; `sensitivity_isSaved`; `deletingTheModel_whileOn_turnsTheFeatureOffAtOnce`.
- [ ] **Step 2:** Run `./gradlew :feature:settings:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement the panel in the existing HUD style (switch, step instruction text, download progress bar with Cancel, sensitivity segmented control, phrases list with add/remove, "Delete model", a note that "Only my voice" arrives later and the wake word is not a security feature).
- [ ] **Step 4:** Run the same command plus `:app:testDebugUnitTest :app:compileDebugKotlin`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(settings): wake-word panel with guided setup, sensitivity and phrases`.

---

### Task 10: Diagnostics, version 0.5.0, docs, measurements

**Files:** create `feature/settings/.../WakeWordDiagnosticsScreen.kt` (debug-only, reached from the Developer panel), `docs/phase5a-device-check.md`, `docs/phase5a-wording-review.md`; modify `gradle.properties` (`kattappa.versionName=0.5.0`), `CHANGELOG.md`, `README.md` (status and licences: sherpa-onnx Apache-2.0, onnxruntime MIT, **the keyword model downloaded from upstream with its licence unstated**), the licences screen asset, `docs/decisions.md`. Tests: `DiagnosticsViewModelTest`.

- [ ] **Step 1:** Diagnostics screen shows service running, microphone state (`ListenerState`), detections since start, the last detection time, the model state, and a "Simulate detection" button; tests assert the view model mirrors `WakeWordListener.state/stats` and that the simulate button routes through `DetectionRouter` only when the feature is enabled. `docs/phase5a-device-check.md` lists: each setup step on the phone, detection from the home screen, inside another app, with the screen off and from the lock screen; "Hey Kattappa" vs "Kattappa" detection counts out of 20 tries each at each sensitivity; false triggers per hour with the TV on and with a conversation (count from diagnostics); battery per hour (`adb shell dumpsys batterystats`); microphone hand-off during a call and a recording app; switching off stops everything (`dumpsys activity services` shows no `WakeWordService`); locked-phone safe/unsafe commands; the power button over the lock screen (the Phase 4 deviation, now closed); APK size measured.
- [ ] **Step 2:** Regenerate the wording review for the new phrases (a throwaway generator test, deleted afterwards).
- [ ] **Step 3:** Run `./gradlew testDebugUnitTest :core:common:test :domain:test`, then `./gradlew lintDebug`, then `./gradlew assembleRelease` (separate invocations). Expected: all pass, lint 0 errors; verify the APK (`apksigner verify --print-certs`, versionCode 500, 16 KB alignment of `.so` files, sizes of the APK before/after for the report).
- [ ] **Step 4:** Emulator: with everything off nothing wake-word related exists (`dumpsys activity services`, `dumpsys notification`); turn the wake word on through Settings up to the model download (the emulator can complete the download over the network); run the instrumented detection test; screenshots into `docs/screenshots/phase5a/`; record in `docs/phase5a-device-check.md`.
- [ ] **Step 5:** Commit `build: version 0.5.0`; fast-forward `main` with `git fetch . phase-5a-wake-word:main` and request the final whole-branch review.
