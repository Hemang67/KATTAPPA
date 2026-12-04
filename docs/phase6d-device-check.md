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

## Added in 1.1.2

| # | Step | Expected | Result |
|---|---|---|---|
| 10 | Give a command on Home | Your words, then the reply, appear in white under the ring. Nothing else is written | |
| 11 | Ask for today's briefing | The whole reply is there and scrolls if it is long | |
| 12 | Make it miss you after the wake word, then start it again by hand | It listens again and the listening screen stays open | |
| 13 | Say "Hey Kattappa" | It says "Yes boss, I'm listening." and shows it; after it finishes, your command is heard | |
| 14 | Count how often your first word of the command is lost because you spoke over the greeting | Ideally never when you wait for it | |
| 15 | Say "Hey Kattappa" ten times each from 1 m, 2 m and 3 m in a quiet room, then with the TV on | Count the wake-ups at each distance; note any false wake-ups over a day | |
| 16 | Give a command, then watch the screen | Your words and the answer appear, and a few seconds after the command is done they go away by themselves | |
| 17 | Open Settings | There is no Home app option and no lock-screen option | |
| 18 | The app list | It opens the new way you were told; the old way does nothing | |
| 19 | Settings, Wake word, **Keep listening with the screen off** | Off: no battery drain from the lock; On: as before. Compare the battery use over a night, with this on and with it off | |
| 20 | Settings, **Voice engine**: switch it on on Wi-Fi | A download of about 296 MB with a progress bar, then it switches on by itself. Say a command: your words appear as you speak | |
| 21 | Try the same ten commands with the voice engine off, then on, at the distance you really use | Count how many it gets right each way. If the own engine is worse, switch it off: nothing else changes | |
| 22 | Switch the voice engine on, then turn Wi-Fi and mobile data off and give a command | It still works (nothing is sent anywhere) | |

Row 1 now differs: after a command, Home also shows the last exchange.
