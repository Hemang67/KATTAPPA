# Phase 2 device check

Status: **emulator check done 2026-11-26 (Pixel 5 image, Android 15); phone check pending.**

## Emulator results

| Check | Result |
|---|---|
| Setup shows the new Offline speech and Voice steps (8 steps) | Pass — `docs/screenshots/phase2/02-setup-speech.png`, `03-setup-voice.png` |
| Setup summary includes "Offline speech (English)" with its real state | Pass — `04-setup-summary.png` |
| Home says TAP TO SPEAK / Tap the core to speak | Pass |
| Tapping the core without an offline pack gives an honest Download prompt (core turns amber) | Pass — `05-home-prompt.png` |
| Settings › Voice Response with no voice data says so and offers "Install voice data" | Pass — `09-settings-voice-response.png` |
| Settings › Speech & Privacy shows each language's real status, Download buttons and consent switches | Pass — `09-…`, `10-settings-speech-privacy.png` |
| Found and fixed on the emulator | Core was off-centre and the right waveform off-screen on phone-width screens (HomeLayoutTest); a language missing on-device showed "Not supported" even when online recognition could handle it (AndroidSpeechEngineTest) |

The emulator has no microphone audio or offline packs here, so real recognition and spoken replies are phone checks.

## On the Nothing Phone (2a)

| # | Check | Expected | Result |
|---|---|---|---|
| 1 | Setup › Offline speech for each language you use | Installed → "Works offline"; else Download or Allow online | |
| 2 | Tap the core, say "open WhatsApp" in English | Live transcript, then KATTAPPA says "I heard: …" aloud | |
| 3 | Same in Hindi ("व्हाट्सएप खोलो") and Gujarati ("વોટ્સએપ ખોલો") | Transcript in that script; reply spoken in that language | |
| 4 | Settings › Voice Response: try each voice with ▶ Preview, pick one, try depths | The chosen voice and depth are used for replies | |
| 5 | Gujarati with no offline pack: tap core | Online-consent prompt; after Allow, recognition works | |
| 6 | Tap the core while KATTAPPA is speaking | It stops and listens again | |
| 7 | Say nothing after tapping | "I didn't hear anything." once, back to idle | |
| 8 | Revoke microphone in Android settings, return, tap core | "MICROPHONE PERMISSION NEEDED"; tapping asks for permission | |
| 9 | Press Home / lock the screen while listening | Listening stops (microphone indicator goes off) | |
| 10 | Phrase test (Settings › Developer), 30 phrases per language | Record exact count and mean similarity per language below | |

| Language | Exact / 30 | Mean similarity |
|---|---|---|
| English | | |
| हिंदी | | |
| ગુજરાતી | | |
