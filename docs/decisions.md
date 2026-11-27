# Implementation decisions

Decisions made while building, recorded so later phases (and reviewers) know why.

| Date | Decision | Why |
|---|---|---|
| 2026-11-26 | Gradle 9.8.1 wrapper, AGP 9.5.3, Kotlin 2.4.21 (AGP built-in Kotlin) | Latest stable at Phase 1 start; Gradle 9.8.1 was already cached locally |
| 2026-11-26 | `compileSdk` = API 37.2 (platform `android-37.2` installed); `targetSdk` stays 36 | Compose BOM 2026.11.01 requires compileSdk ≥ 37.1; compiling against newer APIs does not change runtime behaviour on the Android 16 phone |
| 2026-11-26 | Release key: PKCS12, RSA 4096, 30 years, alias `kattappa`, at `D:\Hemang\Keys\kattappa-release.jks`; password only in git-ignored `keystore.properties` | Design spec §8; fingerprint `f76e8492…0bf2` pinned in `gradle.properties` |
| 2026-11-26 | Release workflow passes `-Pkattappa.updateRepo=$GITHUB_REPOSITORY` and refuses to publish an APK whose certificate differs from the pinned fingerprint | Released apps update from the repo that built them; a wrong key can never reach phones |
| 2026-11-26 | Lint must stay at 0 errors; it already caught Android 12 crashes (Android 13-only PackageManager/Intent APIs) | minSdk is 31 |
| 2026-11-26 | Release key moved by the owner to `D:\Hemang\Docs\Mine\Keys\KATTAPPA\kattappa-release.jks`; same key (fingerprint `f76e8492…0bf2` re-verified) | `keystore.properties` updated to the new path |
| 2026-11-27 | `AssistantEngine.describe()` returns an `EngineReply` (text, optional prompt, optional listen-again), not a bare string | The outcome of a failed WhatsApp send must be able to ask "send an SMS instead?" and a refused call permission must raise a prompt |
| 2026-11-27 | Phone actions are executed by `ActionExecutor`; the spoken outcome is built only from its `ActionResult`; the controller never says "done" on its own | KATTAPPA must not claim something worked when the phone refused it |
| 2026-11-27 | A question is asked, and "remember that X means Y?" is put, BEFORE an app opens | Once another app is in the foreground KATTAPPA can no longer listen |
| 2026-11-27 | Open settings, change language and check updates go to the app (`actions` channel); everything else runs through the executor | Only the app owns its own screens, language setting and updater |
| 2026-11-27 | After a question the controller listens again once, capped at 4 chained listens; an interrupted or prompt-carrying reply never auto-listens | The microphone must never reopen on its own indefinitely |
| 2026-11-27 | When the name already resolved but a contact has several numbers, choosing the number does not offer to save an alias | There is nothing new to remember; only suggestions and clarifications offer an alias |
| 2026-11-27 | Non-Indian-mobile numbers are stripped to digits and a leading `+` before dialling | Spaces and brackets from contact cards must not reach the dialler |
| 2026-11-27 | `ActionExecutor` is temporarily bound to "Unavailable" in `AppModule` until Task 9/10 | Honest placeholder; the Echo engine only emits app-handled actions |
| 2026-11-27 | Leaving the screen stops listening and ordinary replies, but the spoken outcome of an executed action ("Opening WhatsApp") finishes in the background, and nothing is listened for until KATTAPPA is back | Launching an app backgrounds KATTAPPA before it can speak; cancelling on pause would silence every "Opening …" |
| 2026-11-27 | "Check for updates" by voice only starts the check (same as Settings → Updates) and says it is checking | The result needs the updater's network round-trip; Settings shows the real state |
| 2026-11-27 | Real `RuleAssistantEngine`, `AndroidActionExecutor`, `LauncherAppCatalog`, `AndroidContactDirectory`, `IcuTransliterator` are bound in Hilt; Echo engine stays only for tests | Task 10 |
| 2026-11-27 | Phase 4: every assistant feature (weather, calendar, notification reading, morning briefing, power-button assistant) is opt-in: off by default, no permission asked until its switch is turned on, and one `FeatureGate` (`switchOn && requirementMet`, both read on every call) guards every entry point | Owner's rule: "on based on toggle only if the user set it up; when off, do not" |
| 2026-11-27 | The assistant role needs a `VoiceInteractionService`; its XML also names an inert `KattappaRecognitionStub` (no intent filter, never selectable as a recogniser) because some Android versions require a recognition service in the description. NOT yet verified on Nothing OS: if KATTAPPA does not appear under "Default digital assistant app", the fallback is an `ACTION_ASSIST` activity | Spec risk table (Nothing OS may behave differently); `docs/phase4-device-check.md` has the check |
| 2026-11-27 | Holding the power button routes to Home only if the Power-button switch is on AND the role is held; with the role held but the switch off it does nothing visible, and Home re-checks the gate before reacting to the LISTEN action | The LISTEN action can reach the exported HomeActivity from anywhere |
| 2026-11-27 | The briefing job only posts "your briefing is ready"; the content is built when the owner opens or asks for it, and notification text is memory-only (last 50), cleared when the switch goes off | No briefing or notification content is ever stored |
