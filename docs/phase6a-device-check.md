# Phase 6a device check

Status: **emulator checks done 2026-12-01 (Android 15); phone check pending.**

Phase 6a makes KATTAPPA selectable under "Default digital assistant app" (needed for the power button and the wake word) and gives "Only my voice" its own section in Settings.

## Emulator results (Android 15, google_apis)

| Check | Result |
|---|---|
| Role page before the change (`adb shell am start -a android.intent.action.MANAGE_DEFAULT_APP --es android.intent.extra.ROLE_NAME android.app.role.ASSISTANT`) | Google and None only: KATTAPPA missing |
| Same page after adding the invisible ASSIST entry | Google, **KATTAPPA**, None |
| `adb shell settings get secure voice_recognition_service` before and after KATTAPPA becomes the assistant | unchanged (Google text-to-speech recogniser) |
| Starting the entry activity with the Power-button switch off | nothing appears and nothing is left running |
| Settings with the wake word off | "Only my voice" shows a guide and **Set up the wake word**; pressing it starts the wake-word steps (screenshots in `docs/screenshots/phase6a/`) |

Note: on a debug build the package is `com.kattappa.assistant.debug`.

## Phone (Nothing Phone (2a)): to do

| # | Step | Expected | Result |
|---|---|---|---|
| 1 | Settings, Wake word (or Power-button assistant), the digital-assistant step | The list shows KATTAPPA next to the other assistants | |
| 2 | Choose KATTAPPA, switch **Power-button assistant** on, hold the power button | The listening overlay opens | |
| 3 | Switch Power-button assistant off, hold the power button | Nothing visible happens | |
| 4 | `adb shell settings get secure voice_recognition_service` before and after step 2 | Same value | |
| 5 | Settings, scroll to **Only my voice** with the wake word off | A guide plus **Set up the wake word** | |
| 6 | Wake word on, then **Only my voice** | Behaves as in 0.6.0: model download, 5 recordings, strictness, Re-enrol, Delete my voice | |
| 7 | Enrolled, then turn the wake word off | Only my voice still shows its controls (Delete my voice stays reachable) | |
