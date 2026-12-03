# 1.1.1 device check

Status: **unit tests, the real native detector on the emulator (9 instrumented tests) and the full build are done 2026-12-03; phone check pending.** The microphone, the screen-off behaviour and false-trigger rate can only be judged on the Nothing Phone (2a).

What changed: the wake word listens more readily, a silent second listen after a missed command, the recogniser waits longer for the end of a sentence, a wake lock for listening with the screen off (with its missing permission), one look (the voice ring), and "Only my voice" and the double-tap lock removed.

## Phone (Nothing Phone (2a)): to do

| # | Step | Expected | Result |
|---|---|---|---|
| 1 | Update to 1.1.1; open KATTAPPA | Home shows the moving voice ring with the K in the middle, nothing else | |
| 2 | Settings | No Home or Lock screen theme pages. One **Lock screen** section; no "Only my voice" section | |
| 3 | Wake word on. In a quiet room, say "Hey Kattappa" ten times, a few seconds apart, at your normal speaking distance | Count how many times it answers. 1.1.0 needed two or three tries; now expect most on the first | |
| 4 | Say "Hey Kattappa" and wait for the buzz before the command, then "what time is it" | It answers the first time. If nothing is heard after you speak, it listens once more by itself before saying "I didn't catch that" | |
| 5 | Say a command with a short pause in it ("call ... Papa") | The pause does not cut the command off | |
| 6 | With TV or music playing and no one speaking, leave it for ten minutes | It does not wake. If it does, set Sensitivity to Low and note how often | |
| 7 | Screen off, phone locked on the table: say "Hey Kattappa" | The assistant opens over the lock screen. In Android's battery settings, KATTAPPA should not be restricted; note the battery use after a night | |
| 8 | Settings, Lock screen, **Set as animated lock screen**, confirm in Android's preview | The voice ring moves on the lock screen; the clock stays readable | |
| 9 | "Lock my phone" (Phone lock on) | The screen locks | |
