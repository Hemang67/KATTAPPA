# Phase 1 device check

Status: **launcher flow checked on the emulator (Pixel 5 image, Android 15) on 2026-11-26; phone, release build and updater checks still pending.**
(The `test_device` emulator hung at boot on this PC on 2026-11-26: the VM used 16 s of CPU in 15 min.)

## Launcher (plan Task 12, step 5)

| # | Check | Expected | Result |
|---|---|---|---|
| 1 | `adb install -r app/build/outputs/apk/debug/app-debug.apk` | Success | Emulator: pass |
| 2 | Launch; complete setup (microphone, notifications, set as Home) | Each step shows "Done ✓" after granting | Emulator: pass after fix f3f1a4f (Home-role dialog closed instantly before it); first cold start 10.5 s (debug build, emulator) |
| 3 | Press Home | KATTAPPA home: core, `READY TO ASSIST YOU` | |
| 4 | Long-press core, type `settings`, send | Settings opens | |
| 5 | Language → ગુજરાતી, press Home | Home shows | |
| 6 | `adb shell am force-stop com.kattappa.assistant.debug`, reopen, Settings | ગુજરાતી still selected | |
| 7 | Choose the stock launcher as Home in system Settings, return to KATTAPPA | `NOT SET AS HOME APP` in amber | |
| 8 | Screenshot vs approved home image | Same layout and mood | |

## Release build (plan Task 13, step 2)

| # | Check | Expected | Result |
|---|---|---|---|
| 1 | `adb install app/build/outputs/apk/release/app-release.apk` (minified, release-signed) | Installs and launches; setup, Home and Settings work (R8 kept everything needed) | |

## Updater end to end (plan Task 13, step 6)

| # | Check | Expected | Result |
|---|---|---|---|
| 1 | Install 0.1.0 built against the fake GitHub (`adb reverse tcp:8080 tcp:8080`) | Installs | |
| 2 | Settings → Check now | "Version 0.1.1 is available" | |
| 3 | Install → allow installs → confirm | App restarts on 0.1.1 | |
| 4 | Serve a tampered APK | "Downloaded file is corrupted. Nothing was installed." | |

Emulator screenshots: `docs/screenshots/phase1/`. The owner also checked the app on the emulator.
