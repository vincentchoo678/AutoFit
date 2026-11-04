# Spec: resume-workout (never lose or leak an unfinished workout)

Save as `docs/resume-workout-spec.md`. Run with `/implement-spec docs/resume-workout-spec.md`.
Report to `docs/reports/resume-workout-report.md`. Run after `multi-routine` is committed (it uses `workout_logs.routineId`).

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`.
- `domain/` pure Kotlin; numbers in `AutoFitConstants.kt`. No schema change expected (version 7); if one is needed, STOP and ask. No new dependencies.
- Never weaken or delete existing tests.
- Plan first: list how an unfinished workout is represented (`completedAtMillis IS NULL`), every query that reads sets for progression or "Previous" (especially `getLastPerformanceForExercise`) and whether each filters on completed workouts, and how the Workout ViewModel builds a session today.

## 1. Problem
Sets are saved when ticked, but the session itself lives in memory. If the app is closed from recents or killed mid-workout, the workout stays unfinished forever: the user loses the session, and its sets can leak into progression (known gap: `getLastPerformanceForExercise` reads unfinished workouts).

## 2. Fix the leak at the source
Make every progression / "Previous" read use **completed workouts only** (`completedAtMillis IS NOT NULL`), excluding the session in progress. Check each caller; if any caller relied on in-progress rows (e.g. showing the current session's own ticked sets), it must read them from the session instead. Add a comment at the query: "Completed workouts only: an unfinished or abandoned session must never drive progression."

## 3. Detecting an unfinished workout
On app start (gate) and when Today opens: look for the newest workout with `completedAtMillis IS NULL`.
- None -> nothing.
- Started within `RESUME_MAX_AGE_HOURS` (12) -> Today shows a top card (above readiness): `InkCard` "Workout in progress" / "<day name>, started <18:05>, <n> sets logged" with white pill "Resume" and white `TextAction` "Discard".
- Older than 12 h -> `AppCard` "Unfinished workout from <Tuesday>" / "<n> sets logged" with "Save it" (marks it completed with `completedAtMillis` = time of its last logged set, then it shows in History and counts as a session: save its readiness assessment the same way Finish does, using a fresh assessment) and "Discard" (deletes it; sets cascade). With 0 sets logged, discard automatically, silently.
- Only one unfinished workout can exist: starting a new workout while one exists first shows "You have a workout in progress" (Resume / Discard and start new).

## 4. Resuming
- Rebuild the session: day name and `routineId` from the log; the planned exercises from that routine's day (if the routine or day no longer exists, use only the logged exercises); every logged set appears ticked with its saved values; remaining planned sets are unticked with fresh prescriptions (completed-only history, section 2). Logged exercises not in the plan (swapped or added before the interruption) are appended in the order they were logged. Quick workouts (`routineId` null) rebuild from logged exercises only.
- The elapsed clock continues from the original `startedAtMillis`. Rest timers start idle. Readiness: run a fresh assessment (as at any session start).
- Limitation to report: a swap made before the interruption is not remembered as a swap; the original planned exercise reappears unticked (it can be swiped away), and the swapped-in exercise appears as an extra exercise with its logged sets.

## 5. Tests (JVM, fakes)
1. Progression read ignores an unfinished workout that is newer than the last completed one.
2. Detection: none / recent (<12 h) / old (>12 h) / old with 0 sets (auto-discard).
3. "Save it" sets `completedAtMillis` to the last set's time and saves one readiness row.
4. Rebuild: plan of 3 exercises with 2 sets logged on exercise 1 -> exercise 1 has 2 ticked rows + remaining unticked; exercise 2-3 untouched; an extra logged exercise not in the plan is appended.
5. Rebuild when the routine was deleted -> only logged exercises.
6. Starting a new workout while one is unfinished -> blocked until resolved.

## 6. Verification and report
Build + unit tests, real results, do not commit. Report: callers changed in section 2, files, limitations, test counts.

## 7. Owner emulator checklist (do not uninstall)
1. Start a workout, tick 2 sets, swipe the app away from recents, reopen -> Today shows "Workout in progress" with 2 sets -> Resume -> same exercises, 2 ticked, clock continued.
2. Same, then Discard -> History unchanged; next session's "Previous" ignores the discarded sets.
3. While a workout is unfinished, try to start another -> the prompt appears.
4. Leave one unfinished and change the emulator clock forward 13 h (or test via unit tests only) -> "Unfinished workout from ..." with Save it / Discard.
5. Finish normally -> no card appears afterwards.
