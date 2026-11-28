# Phase 5b design: "Only my voice", and the lock-screen wallpaper

Date: 2026-11-28. Second half of Phase 5 (5a, the wake word, is built and merged locally). Builds on `2026-11-25-kattappa-design.md` (§6.1, §6.8) and `2026-11-28-kattappa-phase5a-wake-word-design.md`. Where this document differs, this document wins.

## Intent

The owner's words: allow an option to turn on "Only my voice"; **off by default**. When it is on, KATTAPPA listens and acts when the owner says the wake phrase; **when it is off, anyone saying "Hey Kattappa" or "Kattappa" starts it** (exactly as 5a). The owner chose approach 1: the voice check applies to the wake word only.

Two independent parts, built in this order: **A. Only my voice**, then **B. the lock-screen wallpaper**.

## Goals

- An opt-in "Only my voice" switch inside the Wake word panel, off by default. Off means off: no speaker model downloaded, no audio window kept, no enrolment prompts, nothing stored.
- When on, a wake-word detection is accepted only if the audio just before it matches the owner's enrolled voice; otherwise it is ignored silently (no sound, no overlay, no notification).
- Guided enrolment (the owner says the wake phrase 5 times), Re-enrol, Delete, and a Low / Medium / High strictness.
- The enrolled voice print is stored encrypted and never leaves the phone.
- Honest statement in the UI that this is a convenience filter, not security (a recording can fool it, and it will sometimes reject the owner).
- Optional lock-screen wallpaper: a HUD artwork drawn in code at the phone's screen size and applied only when the owner presses a button, with a Remove button.

## Non-goals

- Checking who says the **command** after the wake word. Android's recogniser gives no audio, and it handles Hindi and Gujarati, so the command is taken from whoever speaks. (The owner agreed.)
- Checking the voice for tapping the core, the power button or typing (physical actions).
- Making the voice check a security feature, or any voice unlock.
- Supporting several enrolled people.
- Restoring the owner's previous lock-screen wallpaper (Android does not allow reading it back).

## Anti-goals (a failure even if it technically works)

- Any audio kept, written or logged while "Only my voice" is off; any audio written to disk at any time; keeping more than a few seconds in memory while it is on.
- The switch reading "on" when the model, the enrolment or the wake word is missing.
- The wake word becoming unreliable for the owner without the owner being able to see why or turn the check off (a rejected detection must be counted in diagnostics, and strictness and Delete must always work).
- Changing the lock-screen wallpaper without a button press, or hiding that Remove does not restore the old picture.
- Sending the voice print or any audio anywhere.

## Constraints

- Builds on 5a's pipeline: `AudioSource → KeywordDetector → WakeWordListener`, `MicArbiter`, `WakeWordService`, `FeatureGate`.
- The shipped sherpa-onnx native libraries (v2.0.3) already contain the speaker-embedding code (`SpeakerEmbeddingExtractor`, checked in the .so); only its two Kotlin API files must be vendored, under their original package, like the others.
- The speaker model is **downloaded on enable, never bundled**, with a pinned URL, size and SHA-256 verified before use, exactly like the wake-word model (reuse `WakeWordModelStore`'s mechanism).
- Candidate models (26–40 MB, from the sherpa-onnx speaker-embedding list): NVIDIA TitaNet-small (CC-BY-4.0, confirmed licence), 3D-Speaker CAM++/ERes2Net and WeSpeaker (licence statements not found). Prefer a confirmed licence; the licence and attribution go in the README and licences screen.
- Audio window: while the option is on, the listener keeps the last ~3 s of 16 kHz audio in an in-memory ring buffer that is never written anywhere; when it is off, today's rule holds (nothing beyond the current 100 ms chunk).
- minSdk 31, target 36, Nothing Phone (2a). `SET_WALLPAPER` is a normal install-time permission.
- Encryption: AES-GCM with a key in Android Keystore; the encrypted file lives in app-private storage.

## Approaches considered

1. **Verify at the wake word (chosen).** On a detection, embed the last ~2 s from the ring buffer, compare by cosine similarity with the enrolled print, accept or silently drop. Cheap (runs only on detections), private, and matches the owner's request.
2. **Also verify the command.** Would require recording the command ourselves and transcribing it with our own English-only model, dropping Android's recogniser and Hindi/Gujarati. Rejected.
3. **Verify continuously.** Embed every window. Far more battery for no extra benefit. Rejected.

For the wallpaper: draw the artwork in code (chosen: no image in the repo, always the right resolution and aspect ratio) versus shipping a PNG (rejected: fixed resolution, larger).

## Design: A. Only my voice

**Feature.** A modifier of the wake word, not a sixth top-level feature. Setting `onlyMyVoiceOn` (default false, the owner's stored preference) and strictness `Low | Medium | High` (default Medium). It follows the same rule as every 5a feature: it is **enabled** (the switch reads on, and the check runs) only when the stored switch is on AND the wake word is enabled AND the speaker model is installed AND a readable enrolment exists. The stored preference is kept when a part goes missing, so the switch simply reads off and comes back on by itself when the part returns (for example after re-enrolling); a line under the switch says what is missing. While it reads off the wake word accepts anyone, as with the switch off. A corrupt or undecryptable print counts as "not enrolled".

**Detection path.** `WakeWordListener` gets a `DetectionVerifier` (an interface; the default accepts everything, so off = today's behaviour exactly). While a verifier is active the listener also appends every chunk to a bounded ring buffer (~3 s). On a detection it calls `verifier.accept(lastTwoSeconds)`; reject → ignore (count `rejected` for diagnostics, do not start the cooldown, call nothing). Accept → as 5a. The verifier is created and closed with the detector; a change of strictness or enrolment rebuilds it. **Failure handling (my call):** if the verifier cannot be built (model will not load, print unreadable) the check is not enabled (the switch reads off with the reason, anyone is accepted), a visible configuration state rather than a silent one. If a single verification errors or takes longer than 1 s, **that detection is ignored** and counted as an error in diagnostics (the owner just says it again), so a slow or failing run never lets a stranger in. Verification runs off the audio read loop (the listener keeps reading while it runs); a detection that arrives while one is already being verified is ignored.

**Verifier.** `SherpaSpeakerVerifier` runs `SpeakerEmbeddingExtractor` on the window, L2-normalises the embedding and takes its cosine similarity with the stored print. Thresholds per strictness are starting values (Low 0.40 / Medium 0.55 / High 0.70 are placeholders) to be set from measurements on the phone; the check never blocks the audio thread for long (a detection's verification runs once, and a long run is dropped, not queued).

**Enrolment.** The owner says the **first phrase in their list** (by default "Hey Kattappa") five times. The model is text-independent, so the resulting print is of the voice and is used for detections of **any** phrase; changing the phrase list later does not invalidate it. A new in-memory recorder (the Teach recorder returns text, not audio, so this is new code following its pattern) makes five 3-second recordings while the wake word is paused (via `MicArbiter`). For each, the quietest-silence-trimmed ~2 s around the loudest part is embedded; recordings that are too quiet or too noisy are refused with a message and re-asked. The five embeddings are averaged and L2-normalised and stored encrypted. Audio is never saved; only the averaged embedding (a few hundred numbers) is.

**Storage.** `VoicePrint` (FloatArray) encrypted with AES-GCM (random 12-byte nonce, key in Android Keystore, no user auth required) in one file under `filesDir`. Corrupt or undecryptable file = "not enrolled" (and the switch reads off), never a crash. Delete removes the file.

**Setup walk** (same style as 5a): turning "Only my voice" on needs the wake word to be on (otherwise it asks for that first); then: speaker-model download (progress, cancel, verify) → enrolment (5 phrases) → on. Turning it off stops the audio window at once; "Delete my voice" removes the print and the switch.

**Settings UI** (inside the Wake word panel): the switch with a one-line honest note ("Only your voice starts it. It is not a lock: a recording can fool it, and it may sometimes miss you. Tapping always works."), strictness, Re-enrol, Delete my voice, model state/size, and a note when it is on but falling back to "anyone" and why.

**Diagnostics** (debug panel): accepted / rejected counts, last similarity score (a number only), enrolment present, verifier state.

## Design: B. Lock-screen wallpaper

A button "Set HUD lock-screen wallpaper" in Settings. It renders an original HUD artwork (K-core emblem, concentric rings, dark navy and electric cyan, no helmet or character art) to a bitmap at the phone's real screen size, off the main thread, and applies it with `WallpaperManager.setBitmap(bitmap, null, true, FLAG_LOCK)`. The clock stays the system's. "Remove" calls `clear(FLAG_LOCK)` and the screen says plainly that this returns the lock screen to the phone's default, not to the previous picture. Android cannot say whether the current lock picture is ours, so **both buttons are always shown** and nothing is remembered; Remove is the owner's explicit action, never automatic. If the system reports there is no separate lock wallpaper to clear or refuses either call, the screen says so in a sentence. Nothing is applied without a press; nothing happens at install or update. A failure (for example the system refuses) is reported in a sentence. `SET_WALLPAPER` is added to the manifest.

## Build order

1. Vendor the two speaker Kotlin API files; speaker-model spec, store reuse (parameterise `WakeWordModelStore` by spec/dir) and tests.
2. Model pick: download the candidates and run them on the emulator against the existing synthetic recordings (the two Windows voices, Zira and David, saying the phrases, plus the other-sentence recording; more TTS voices may be generated). Enrol from one voice's recordings; the same voice's other recordings must score above the Medium threshold and the other voice and the control sentence below it, with a clear gap. This only separates TTS voices, so it picks the model and a starting threshold, not the final numbers (those come from the owner's real voice on the phone). **Licence rule (settled):** only a model with a confirmed licence ships. If the confirmed-licence model separates voices clearly worse than an unconfirmed one, I stop and ask the owner rather than ship the unconfirmed one.
3. `VoicePrint` + encrypted storage + tests.
4. `SherpaSpeakerVerifier`, ring buffer and `DetectionVerifier` in the listener + tests with fakes.
5. Enrolment recorder, settings (`onlyMyVoiceOn`, strictness), gate/effective rule + tests.
6. Settings UI, setup walk, diagnostics, honest notes.
7. Wallpaper: renderer, apply/remove, button, tests.
8. Docs (README/licences incl. the speaker model licence, changelog, decisions, device check, wording), version 0.6.0, emulator checks, whole-branch review.

## Left to the builder

Exact thresholds per strictness (start from the measurements in step 2, finish on the phone), ring-buffer size within ~2–3 s, noise/quiet rejection numbers during enrolment, the artwork's exact look within the described style, layout of the new UI, and the speaker model among the candidates (subject to the licence rule above).

## Calls made without asking (check these)

- "Only my voice" lives inside the Wake word panel and needs the wake word on; with anything missing it falls back to "anyone", never to "nobody".
- A rejected detection is silent and does not start the 3 s cooldown.
- Strictness defaults to Medium; thresholds are placeholders until measured.
- The speaker model is downloaded on enable, not bundled.
- The wallpaper is drawn in code, applied only on a button press, and Remove resets to the phone default.
- Version 0.6.0.
- Failure handling: a verifier that cannot be built reads as "off" (anyone accepted, shown); one verification that errors or takes more than 1 s ignores that detection.
- Enrolment is on the first phrase in the list, and the print applies to every phrase.
- The stored "Only my voice" preference is kept when a part goes missing; the switch reads off and returns when the part returns.
- Wallpaper: both buttons always shown, nothing remembered.
- Model picking uses synthetic voices only (a licence-confirmed model or stop and ask); real accuracy is a phone measurement.
