# Implementation decisions

Decisions made while building, recorded so later phases (and reviewers) know why.

| Date | Decision | Why |
|---|---|---|
| 2026-11-26 | Gradle 9.8.1 wrapper, AGP 9.5.3, Kotlin 2.4.21 (AGP built-in Kotlin) | Latest stable at Phase 1 start; Gradle 9.8.1 was already cached locally |
| 2026-11-26 | `compileSdk` = API 37.2 (platform `android-37.2` installed); `targetSdk` stays 36 | Compose BOM 2026.11.01 requires compileSdk ≥ 37.1; compiling against newer APIs does not change runtime behaviour on the Android 16 phone |
