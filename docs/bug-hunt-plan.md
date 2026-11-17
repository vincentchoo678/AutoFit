# AutoFit bug-hunt plan (logic and data errors)

Version 1.0, 17 Nov 2026. Complements `docs/test-plan.md` (compatibility, robustness, accessibility, release): this plan hunts for
**wrong numbers, wrong decisions and lost or corrupted data**. Fill in Result (Pass / Fail / Note) and what you saw.

## 0. Rules and setup
- **Run everything on the second emulator (`AutoFit_Fresh`, e.g. emulator-5556), debug build.** It is safe to finish workouts, wipe
  and re-import there. emulator-5554 (real data) is read-only as always; never a `connected*` task; every adb command with `-s`.
- Reset between sections when a case says "fresh": `adb -s emulator-5556 shell pm clear com.autofit`.
- Test profile unless a case says otherwise: **CONSISTENT, hypertrophy, Gym, 3 days**. Readiness is forced with Settings -> Demo mode.
- Test routine "T1" (Build my own), one day: Barbell Bench Press 4 x 6-10 RIR 1.5; Dumbbell Curl 3 x 8-12 RIR 1.5; Pull-Up 3 x 5-8; one cardio item 10 min.
- When something fails: screenshot, `adb -s emulator-5556 logcat -d -b crash > docs\private\crash-<ID>.txt`, write the ID and the exact
  inputs in section 12. **Do not fix during the hunt**; triage at the end.
- Priority: **P1** = do before the 21 Nov freeze (about 2 h in total). **P2** = do if time (about 2 h). **P3** = record only.
- "Record" in Expected means the right answer is a design choice: write what the app does, then decide if it is acceptable.

## 1. Prescription maths (P1, the core of the system)
Log the "Last session" exactly, finish the workout, set the Demo scenario, start T1 again and read the prefilled weight x reps
(dumbbell curl avoids the barbell snap, so numbers can be checked by hand; rounding step 1.25 kg).
Rates for CONSISTENT: Green +2.5 % plus 0.5 % per RIR of surplus (max 4 %); Yellow +1 rep; Red -15 %; deload (2nd Red in a row) -20 % and reps x 0.7.

| ID | Last session (curl 8-12, RIR 1.5 unless said) | Scenario | Expected | Result | Note |
|---|---|---|---|---|---|
| P01 | 3 x 20 kg x 10, RIR 1.5 | Green | **Predicted bug (from reading the code):** 20 x 1.025 = 20.5 rounds back to **20 kg x 10**, while the card says "Up 2.5%". Below about 25 kg a CONSISTENT user never progresses on Green (curls, lateral raises). Confirm, then repeat with 24 kg and 25 kg (25 -> 26.25) | | |
| P02 | 3 x 40 kg x 10, RIR 1.5 | Green | 41.25 x 10 (41.0 rounds to 41.25) | | |
| P03 | 3 x 40 kg x 10, RIR 3.5 (2 surplus) | Green | 40 x 1.035 = 41.4 -> 41.25 x 10 | | |
| P04 | 3 x 40 x 10, RIR 1.5 | Yellow | 40 x 11, "add one rep" | | |
| P05 | 3 x 40 x 12 (top of range), RIR 1.5 | Yellow | 40 x 12, held (never 13) | | |
| P06 | 3 x 40 x 10, RIR 0 (target missed) | Yellow | 40 x 10 held | | |
| P07 | 3 x 40 x 10 | Red | 34 -> 33.75 x 10 | | |
| P08 | 3 x 40 x 10 | Deload | 32 -> 32.5 x 7 | | |
| P09 | 3 x 40 x 12 (top of range), RIR 1.5 | Green | Load up, reps stay 12? **Record**: double progression would normally reset reps toward the bottom of the range after adding load | | |
| P10 | Sets 40 x 10, 40 x 9, 40 x 7 (fatigue drop) | Green | **Record**: the rule uses the LAST logged set, so all sets may be prefilled x 7. Acceptable? | | |
| P11 | Sets 40 x 10, 40 x 10, then a back-off set 30 x 12 | Green | **Record**: likely prescribes from 30 kg (last set), i.e. a big drop from the working weight. Probable logic gap | | |
| P12 | Log sets out of order (tick set 3 first, then 1, 2) | Green | Same result as in-order logging | | |
| P13 | Bench 110 x 1 (range 6-10) | Green / Red / Deload | 87.5 x 6 / 75 x 6 / 70 x 4; card "Adjusted to the 6-10 rep range" | | |
| P14 | Curl 20 x 25 (above range, above the 15-rep e1RM limit) | Green | Re-based to 12 reps, a little heavier than 20; no crash | | |
| P15 | Curl 3 x 40 x 10, then edit routine T1: curl range becomes 12-15 | Green | Re-based to x 12 at a lower weight, card says adjusted | | |
| P16 | Pull-Up 3 x 6 (no added kg) | Green / Yellow / Red | Reps-based: 7 / record / fewer reps; weight field blank; never a kg prescription | | |
| P17 | Pull-Up 3 x 8 (top of range) | Green | Holds at 8 and suggests adding load | | |
| P18 | Pull-Up with +10 kg x 6 | Green | Weighted rule on the added kg (about +2.5 %) | | |
| P19 | Exercise never done before (add any new one) | any | "First time: enter a starting weight"; no number invented | | |
| P20 | Bench 100 x 8 with bar 20 kg and plates 20/10/5/2.5 only (Settings) | Green | A weight those plates can make (102.5 not possible -> 105 or 100; record), Plates sheet adds up to the shown weight | | |
| P21 | Same history, profile switched to NEW (beginner mode) | Green | No RIR anywhere; reps climb to the top, then load; Easy/Good/Hard shown | | |
| P22 | Profile RETURNING, 3 x 40 x 10 RIR on target | Green | +5 % -> 42 -> 42.5 x 10 | | |
| P23 | Cardio 10 min, effort Easy | Green / Red | About 11 min / shorter; never sets, reps or kg | | |
| P24 | Scenario preview table vs the real Workout screen, all four scenarios, all T1 exercises | | Identical numbers (known risk: the preview copies the wiring) | | |

## 2. Readiness and streaks (P1)
| ID | Steps | Expected | Result | Note |
|---|---|---|---|---|
| D01 | Fresh install, no Health Connect, no workouts: open Readiness | "No data" state; workouts not blocked; a beginner is not frozen | | |
| D02 | Demo Red, FINISH a workout; Demo Red again, start the next | Second session shows Deload (2 Reds in a row) | | |
| D03 | After D02: Demo Green, finish; then Demo Red | Back to a single Red (streak reset by the Green session) | | |
| D04 | Demo mode ON, finish a workout, Demo OFF, open readiness history / Today | Demo values were **not** saved as real readiness (check what D02 really stored: record whether demo sessions count toward the streak; they should not) | | |
| D05 | Demo OFF. Log all sets with RIR 0 against target 2 (missed by 2), finish; start the next workout | Readiness Red from the effort signal alone; reason text names effort, not heart rate | | |
| D06 | Log RIR exactly 1 below target | Yellow (boundary: gap of -1 is still Yellow) | | |
| D07 | Two workouts on the same day with different effort | Record which one decides readiness (known limitation: one row per day) | | |
| D08 | Health Connect seeder (debug): RHR +3 %, +3.1 %, +7 %, +7.1 % over baseline | Green, Yellow, Yellow, Red (boundaries 3 % and 7 %) | | |
| D09 | HC RHR says Green, effort says Red | Red (worst signal wins), both reasons listed | | |
| D10 | Banner and "(demo values)" labels | Visible on every screen while a scenario is on; gone when Off | | |

## 3. Workout session integrity (P1)
| ID | Steps | Expected | Result | Note |
|---|---|---|---|---|
| W01 | Start, log 2 sets, **Discard** from Today | Nothing in History; next prescription unchanged | | |
| W02 | Start, log 2 sets, leave it; start again after changing the emulator clock +13 h | Resume card gone (12 h limit); the stale session does not drive progression or appear as finished | | |
| W03 | Tap Finish twice quickly; rotate during the finish animation | Exactly one workout in History, one readiness row | | |
| W04 | Finish with **zero** sets logged | Blocked or discarded cleanly; no empty workout in History | | |
| W05 | Tick a set, untick it, finish | The unticked set is not saved, not in History, not a PR | | |
| W06 | Type weight 0, -5, 9999, 12,5 (comma), 12.555, empty, letters (paste); reps 0, 999, 2.5; RIR -1, 11, 1.25 | Each rejected or normalised; no crash; no absurd PR or chart spike; record what 9999 does to e1RM and the next prescription | | |
| W07 | Change the prefilled weight to much less (bench 50 instead of 87.5), finish; next session | Prescribes from what was really logged (50), not from the old target | | |
| W08 | Add an exercise mid-workout, log it, finish, choose "Keep original" | Logged in History; routine unchanged; next time the routine day is as before | | |
| W09 | Same but "Update routine" | Routine day now contains it with sensible sets/range | | |
| W10 | Remove an exercise that already has logged sets | Asks or keeps the sets consistently; History matches what was ticked; Undo only when nothing logged | | |
| W11 | Swap bench for another chest exercise, log, finish; next session of T1 | Routine still has bench (unless updated); the swapped exercise used ITS OWN history, not bench's weight | | |
| W12 | Rest timer: tick a set, background the app, wait past zero, return; tick another set while a timer runs | One timer, correct remaining time, one notification, no stacked timers | | |
| W13 | Start workout, kill the app (`am kill`), reopen, resume, finish | All ticked sets present once (no duplicates) | | |
| W14 | Warm-ups: tick warm-up sets, finish | Not in History volume, PRs, or the next prescription | | |
| W15 | Start a workout at 23:58, finish at 00:05 (set the emulator clock) | One workout, on one day, counted once in the week circles (known: manual time cannot cross midnight; record) | | |

## 4. Editing and deleting history (P1: silent corruption risk)
| ID | Steps | Expected | Result | Note |
|---|---|---|---|---|
| E01 | Finish a workout (curl 40 x 10). Edit it: change to 30 x 10. Start the next T1 | Prescription now based on 30 | | |
| E02 | Edit an OLDER workout (not the latest) to a huge weight | The next prescription still comes from the most recent session, not the edited old one (check: "last set" is picked by set timestamp; an edit must not make an old set the newest) | | |
| E03 | Edit: delete one set, add one set, change RIR | Set numbers stay 1..n; PRs and progress chart update; readiness history unchanged | | |
| E04 | Delete the latest workout | History, week circles, PRs, charts and the next prescription all fall back to the previous session | | |
| E05 | Delete the ONLY workout containing an exercise | That exercise returns to "First time"; no crash on its progress screen | | |
| E06 | A PR set gets edited down | "Recent PBs" on Today no longer shows it | | |

## 5. Routines, editor and library (P2)
| ID | Steps | Expected | Result | Note |
|---|---|---|---|---|
| U01 | Editor limits: 2 and 9 items in a day; sets 0 and 6; reps 2 and 31; range 8-9 (width 1) and 5-12 (width 7); low > high; RIR 4.5 and 0.25; name 41 chars, empty, emoji; 2 cardio items; a cardio-only day | Each blocked with a clear message; Save disabled or corrected; nothing invalid reaches the database | | |
| U02 | Same exercise twice in one day | Blocked, or both tracked without mixing their sets (record) | | |
| U03 | Delete the ACTIVE routine; delete the last routine | Today shows a sensible empty / "pick a routine" state; no crash; history kept | | |
| U04 | Edit the active routine while a workout of it is unfinished | The running workout is unaffected or clearly updated; no crash on resume | | |
| U05 | Duplicate a routine, edit the copy | Original untouched | | |
| U06 | Routine with 3 days: finish day A; check "Up next"; finish B, C | Up next cycles A -> B -> C -> A; skipping a day with "start another day" keeps the cycle sensible (record) | | |
| U07 | Change profile equipment from Gym to Home (no barbell) with a barbell routine active | Record: warned? exercises flagged? Swap offers only home candidates | | |
| U08 | Custom exercise: create, use, log, try to delete; rename to an existing library name | Delete blocked once it has sets; duplicate name blocked; never sent to the AI | | |
| U09 | Folders: delete a folder with routines inside; drag the active routine | Routines survive (moved out); active flag kept | | |
| U10 | Back from the editor with changes; rotate in the editor | "Discard changes?"; nothing lost on rotation | | |

## 6. AI features (P2; each generation costs about $0.04: budget 12 calls)
| ID | Steps | Expected | Result | Note |
|---|---|---|---|---|
| G01 | Generate: NEW + general fitness + Home, no equipment + 2 days | Only bodyweight exercises; 2 days; no technical barbell lifts; no RIR shown anywhere | | |
| G02 | Generate: CONSISTENT + strength + Gym + 6 days | 6 days; main lifts 3-6 reps; every item inside the hard rules of U01 | | |
| G03 | Generate with Home + dumbbells only | No exercise needing equipment the profile lacks (check every one) | | |
| G04 | Generated routine vs profile | Day count = profile days; pull sets >= push sets (or the reminder shows); at most one cardio per day | | |
| G05 | Tap Generate twice fast; rotate during generation | One request, one routine, one charge (check Export AI usage rows) | | |
| G06 | Generate, then "Make active?" -> No | Old routine still active; new one in the list | | |
| G07 | Airplane mode: Generate; Swap (uncached); Swap (cached) | Friendly errors for the first two with "Pick from a list instead" for swap; cached swap works; nothing half-saved | | |
| G08 | Swap an exercise with few alternatives (Home, no equipment, Core or Back) | Empty-candidates message, no AI call, no crash | | |
| G09 | Cache a swap on Gym, switch the profile to Home, swap the same exercise | Cached answer re-checked: not offered if its equipment is gone | | |
| G10 | Swap twice in a row on the same slot; swap back | Never suggests an exercise already in the workout; sets/range sensible each time | | |
| G11 | Privacy spot-check: Settings -> Debug -> Export AI usage and logcat during one generation and one swap | No heart rate, readiness, measurements, dates, day names, custom names or free text; no API key in logcat | | |
| G12 | After importing history with custom exercises, generate | Works; custom names not in the payload (known limitation) | | |

## 7. Import (P2, on the second emulator)
| ID | Steps | Expected | Result | Note |
|---|---|---|---|---|
| I01 | Import `strong_workouts.csv`; compare totals with the file | 462 workouts; set counts and one hand-checked workout match the CSV (date, exercises, kg, reps) | | |
| I02 | Import the same file again | All reported as duplicates; History count unchanged | | |
| I03 | Choose lb as the unit on a small copy of the file | Weights x 0.4536; choosing the wrong unit is recoverable via "remove batch" | | |
| I04 | Remove the import batch | History, PRs, charts and prescriptions return to the pre-import state; app-logged workouts untouched | | |
| I05 | Broken files: empty file, header only, a .txt or image, a CSV with a missing column, a quoted comma in a name, a blank weight, a truncated last line | Clear error or skipped rows with a count; never a crash or a partial import without notice | | |
| I06 | Review screen: "Create all as custom" vs "Skip all"; leave the screen halfway | Counts match; leaving imports nothing | | |
| I07 | After import, start T1 | Prescriptions come from the imported history (imported sets have no RIR: treated as on target, never Red); the rep-range re-base handles odd imported sets | | |
| I08 | Import while a workout is unfinished | Both survive | | |

## 8. History, progress and Today (P2)
| ID | Steps | Expected | Result | Note |
|---|---|---|---|---|
| H01 | Fresh install: open every tab and every chart | Friendly empty states; no crash, no "NaN", no blank chart axes | | |
| H02 | Exactly one workout: progress chart, ranges 1M to All and Custom | One point drawn sensibly; Custom with start after end is blocked | | |
| H03 | e1RM check by hand: 100 x 5 -> 116.7; 100 x 1 -> 100; 50 x 20 -> no e1RM (over 15 reps) | Values match; the 20-rep set never becomes a PR by e1RM | | |
| H04 | Week circles and workouts-per-week: workouts on Sunday 23:00 and Monday 01:00 | Counted in different weeks (week starts Monday) | | |
| H05 | Change the emulator time zone +8 h, then -8 h | No crash; record whether a workout moves to another day or week | | |
| H06 | Set the emulator clock BACK one day, log a workout, restore the clock | "Last session" still means the latest by time; no negative durations | | |
| H07 | Calendar: month with zero workouts, a day with two workouts | Both listed; detail opens the right one | | |
| H08 | Cardio in History | Minutes and effort only; excluded from volume, PRs, e1RM, "improver" | | |
| H09 | Body measurements: 0, negative, 999, comma decimal, two entries on one day, delete | Validated; chart sane; Today's Body card updates | | |

## 9. Settings and profile changes (P2)
| ID | Steps | Expected | Result | Note |
|---|---|---|---|---|
| S01 | Plates: remove all plates; bar heavier than the prescription (bar 20, target 15) | No crash; a sensible message or bar-only weight; never a negative plate count | | |
| S02 | Change the bar from 20 to 15 kg mid-workout | Plates sheet updates; logged sets unchanged | | |
| S03 | Warm-ups off / on; rest default changed mid-workout | Applied to the next set, not retroactively | | |
| S04 | "Show RIR (advanced)" as NEW, then switch to CONSISTENT and back | RIR visibility follows the rule each time; old workouts keep their data | | |
| S05 | Change goal or days in the profile with an active routine | Routine not silently changed; generation uses the new values | | |
| S06 | Theme switch during a workout; font scale 1.3 on the Workout screen | No state lost; the kg / reps / RIR fields still readable | | |
| S07 | Deny then grant notifications; revoke Health Connect mid-session | Degrades and recovers without a restart | | |

## 10. Exploratory sessions (P3, 15 minutes each, no script)
Write down anything odd, even if small.
1. **The impatient user:** tap everything twice, press Back at every step, rotate constantly through one full workout.
2. **The liar:** log impossible numbers for two weeks of fake sessions (use the clock), then read Today, PRs and charts for nonsense.
3. **The quitter:** start and abandon five workouts in different ways (Back, Home, kill, discard, clock jump), then check History and the next prescription.
4. **The tinkerer:** edit the active routine before, during and after a workout; rename, reorder, delete days.
5. **Day-one user:** fresh install, no reading of instructions: is anything confusing or a dead end? (Usability notes for the report.)

## 11. Triage (after the hunt)
| Severity | Meaning | Action before 21 Nov |
|---|---|---|
| S1 | Crash, data loss, or a prescription that could hurt someone (too heavy) | Fix, with a unit test that reproduces it |
| S2 | Wrong number or wrong decision without danger; data shown inconsistently | Fix if small; otherwise document as a limitation |
| S3 | Cosmetic, wording, rare edge | Limitation list (`PROJECT_STATE.md` section 8) |
Bring the filled section 12 to the chat: one spec per S1, grouped specs for S2. Every fix gets a regression test; then re-run the failed IDs
and section 6 of `docs/test-plan.md`. Copy a summary (cases run / passed / failed / fixed) into the report's testing chapter.

## 12. Findings log
| ID | What I did (exact inputs) | What happened | Expected | Severity | Evidence file |
|---|---|---|---|---|---|
| | | | | | |
