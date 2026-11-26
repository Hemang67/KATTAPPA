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
