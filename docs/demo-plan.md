# AutoFit supervisor demo plan (meeting 16 Nov 2026)

Length: about 8 minutes of demo, then questions. Device: emulator-5554 (Pixel_8, debug build, your real data).
The one idea to get across: **the AI plans the routine, the phone does every number.**

## 1. Tonight (after the rep-range-clamp fix is committed)
- [ ] All tests pass; `git status` clean.
- [ ] Settings -> Demo mode -> scenario preview: Bench no longer shows "x 1". Write the new values in section 3 below.
- [ ] **Record a 2-minute backup screen recording** (emulator ... -> Record screen): AI generation with the progress bar, and one swap.
      Campus Wi-Fi or the API can fail; then you play the video instead of waiting.
- [ ] Check the API spend limit ($8) still has room; one generation is about $0.04.
- [ ] Demo mode **Off**; no unfinished workout (the Today screen shows no resume card).
- [ ] Open on the laptop: this file, `docs/report/design-changes.md` (summary table), `docs/reports/ai-evaluation-results.md`.

## 2. Ten minutes before
Cold-boot the emulator if it is black (Device Manager -> Cold Boot Now keeps data). Open the app on Today. Wi-Fi on. Font big enough to read.

## 3. The script
| # | Time | Do | Say (in your own words) |
|---|---|---|---|
| 1 | 0:30 | Today screen | "AutoFit decides how hard I should train today. It reads my resting heart rate and how hard my last sets felt, then adjusts the weights. The AI only plans the routine." |
| 2 | 1:00 | Tap Readiness, show "Based on" | "Readiness is local maths: heart rate against my 7-day baseline, and the reps-in-reserve gap. Worst signal wins. No AI, works offline." |
| 3 | 1:30 | Settings -> Demo mode -> scenario preview table | "I can't make my heart rate go up on demand, so Demo mode feeds sample signals into the **real** maths. Same workout, four days: Green ___ kg, Yellow ___, Red ___, Deload ___. Nothing is saved to my history." |
| 4 | 2:00 | Demo **Green** -> Today -> start Upper A. Bench: green card, warm-ups, Plates. Log one set, rest timer starts | "Load and reps come from my last session and today's readiness. Weights snap to what my plates can actually make. The card explains why, so the user can trust it." |
| 5 | 0:45 | Swap on one exercise | "The phone picks up to 20 safe candidates: same muscle, equipment I own, not already in the workout. The AI just picks one. It never gives numbers, and it gets no personal data." |
| 6 | 0:30 | Back to Today -> resume card -> **Discard this workout?** -> Discard (do not finish). Demo **Off** | Don't finish it, or the demo set becomes real bench history. |
| 7 | 1:30 | Routines -> Generate with AI (progress bar ~15 s). Open the result | While it loads: "The request has my goal, level, equipment and a short summary of recent training, about 300 tokens. No heart rate, no names, no dates." Then: "Look: sets, rep range, RIR. **No weights.** The phone checks every exercise against the library and rejects anything invented. In my evaluation, 36 out of 36 routines passed on the first try, about 15 s and 4 cents each." **Don't make it the active routine.** |
| 8 | 0:30 | History -> one exercise -> progress chart | "462 workouts imported from Strong; progress uses an estimated one-rep max." |
| 9 | 0:30 | Airplane mode on -> start a workout -> log a set | "Everything except generation and new swaps works offline." Then airplane mode off and discard it from the Today resume card. |
| 10 | 0:30 | Back to Today | Close with the numbers: 1,156 unit + 115 instrumented tests, maths under 4 ms, release APK 2.5 MB. Then go to the meeting questions. |

## 4. If something goes wrong
- Generation fails or hangs over 30 s: "That's the network. The app shows a clear error and keeps the old routine." Play the backup video.
- Swap fails offline: that is the designed fallback ("Pick from a list instead"). Show it.
- Asked "Why not let the AI choose the weights?": the AI can't see your readiness (privacy), language models are unreliable at arithmetic,
  and the maths must work offline and be testable. The local rules are covered by unit tests; an AI's numbers could not be.
- Asked about the 15 Nov bug: "A heavy single fed the next prescription. I fixed it: when the last set is outside the planned rep range,
  the app re-estimates the weight from an estimated 1RM for the bottom of the range, with tests." (This counts as a strength: you found it and fixed it.)

## 5. Don't
- Don't finish or save any workout during the demo. Don't set the generated routine as active. Don't leave Demo mode on.
- Don't open Settings -> Debug in front of the supervisor except Demo mode.

## 6. Two-profile demo (fresh user + real user)
Two emulators: **emulator-5554 = real profile** (Strong history, never wipe); **second emulator = fresh install** (safe to wipe).

Setup (once):
1. Android Studio -> Device Manager -> + -> Pixel 8, API 35-37 -> name it `AutoFit_Fresh`. Start it.
2. `adb devices` -> note its serial (usually `emulator-5556`).
3. `.\gradlew.bat assembleDebug` (debug build: Demo mode exists only in debug).
4. `adb -s emulator-5556 install app\build\outputs\apk\debug\app-debug.apk`
5. Rehearse the fresh flow once, then reset it: `adb -s emulator-5556 shell pm clear com.autofit`
   (**always with `-s emulator-5556`**; never run pm clear without the serial.)
If the laptop struggles with two emulators, run the fresh one first, close it, then start emulator-5554.

Part A, fresh user (about 4 min, on emulator-5556):
| # | Do | Say |
|---|---|---|
| A1 | Profile setup: e.g. SOME experience, hypertrophy, 3 days, Gym | "A brand-new user: no history, no wearable." |
| A2 | Generate with AI -> open the routine | "The AI only had the profile. It still gives exercises, sets, rep ranges and RIR, never weights." |
| A3 | Readiness | "No heart rate, no effort yet: the app says it has no data and does not hold the user back." |
| A4 | Start day 1 -> bench shows "First time: enter a starting weight" | "The AI never guesses a first weight: a wrong guess could injure someone. The user picks it once." |
| A5 | Enter a weight, log all sets, tap Easy/Good/Hard, **Finish** (allowed here) | |
| A6 | Start the same day again -> the phone now prescribes the weight | "From session two, the phone's maths takes over from what they logged." Discard it. |

Part B, real user (on emulator-5554): sections 3 steps 1-10 as written.
Bridge line: "Same app, a user with 462 imported workouts: now readiness and history drive every number."
