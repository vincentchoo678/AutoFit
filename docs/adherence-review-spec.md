# Spec: adherence-review (weekly check-in: measure adherence, propose an easier routine within limits)

Save as `docs/adherence-review-spec.md`. Run with `/implement-spec docs/adherence-review-spec.md`.
Report to `docs/reports/adherence-review-report.md`.

**Status: APPROVED by the supervisor (confirmed by the owner, 21 Nov 2026). Not built yet.** Run order: after the FYP report is submitted (code freeze was 21 Nov), first spec of the post-report sprint after the API-key proxy. Cardio exists, so every cardio line below applies.

### 0a. Updates since this spec was written (21 Nov 2026; these override the sections below where they differ)
- **Schema:** the database is at **Room v15** (check-in v14, prescription-accuracy v15). This spec's table goes in **v16**, explicit `MIGRATION_15_16`, added to `AppDatabase.MIGRATIONS` and the `MigrationTest` chain.
- **RoutineSource:** today it is `AI, CUSTOM, UNKNOWN` in both `domain/routine/RoutineLibrary.kt` and `RoutineSourceDb`. Add `ADAPTED` to BOTH, with exhaustive mappers in `data/mapper/` (never `valueOf`). Check every `when` over `RoutineSource` (routine cards, labels, filters) still compiles exhaustively and shows ADAPTED sensibly (e.g. "Adapted").
- **Routine folders (v13):** the new "(lighter)" routine is saved in the SAME `folderId` as the routine it replaces.
- **Quick / non-routine workouts** = completed workouts with `routineId == null` (manual, quick and imported ones). They are ignored for adherence, as section 1 says.
- **Long break (long-break spec):** if the 7-day window has **0 completed routine sessions**, do NOT run a review and make NO AI call: record outcome `SKIPPED_NO_SESSIONS` (add it to the outcome values) and keep the interval. A week away is handled by the long-break load rule when the user returns; it is not an adherence problem with the routine's structure. The normal thresholds apply from 1 completed session upward.
- **Workout flex / plateau swaps:** an exercise replaced in a session via the swap sheet or the plateau "Swap" counts as **swapped**, not skipped (same rule as section 1). If the user accepted "Update routine" on Summary during the window, measure planned sets against the routine as it is NOW (no history of routine versions exists; note this as a limitation in the report).
- **Beginners (NEW / SOME):** their sets count as done when logged, with or without an effort tap. Nothing here uses RIR, so beginner and advanced users are measured the same way.
- **Check-in (v14) and readiness:** untouched. Adherence never reads or sends check-in answers or readiness rows (only deload sessions are detected from readiness, as section 1 says; send nothing from them to the AI).
- **Demo mode:** a review ignores demo state (demo only replaces readiness inputs). The debug buttons in section 7 sit next to the existing demo / debug controls.
- **Notifications:** follow the pattern in `presentation/workout/rest/RestNotifications.kt` (channel constants, lazy creation). New channel id `weekly_checkin`. `POST_NOTIFICATIONS` is already declared; reuse its existing lazy permission flow. `RECEIVE_BOOT_COMPLETED` and the boot receiver are new.
- **Model:** use `MODEL_ROUTINE_GENERATION` for the review call (do not add or change model strings). Same structured-output path and the same one-retry-without-enum on HTTP 400 "Schema is too complex" as routine generation.
- **CLAUDE.md:** after implementation, change "approved, not built yet" in rules 1(c), 3.1 and 3.8 to "built" (list this edit in the report).

## 0. Ground rules (repeat of CLAUDE.md, all apply; read rules 1 (AI job c), 3.1 and 3.8 carefully)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`. No test calls the network.
- Division of labour (do not blur): the PHONE computes adherence, decides if a revision is needed, computes the limits, validates the proposal (diff guardrail + structure checks + name guardrails) and saves only on user consent. The AI only proposes the revised structure. Weights, readiness and session autoregulation are untouched.
- `domain/` pure Kotlin; all thresholds in `AutoFitConstants.kt`. No new dependencies (scheduling with the platform `AlarmManager`; notifications with the existing channel setup).
- **Schema change to the NEXT version** (review records; check the current version first). Explicit migration; add it to `MigrationTest`.
- Never weaken or delete existing tests.
- Plan first: how a completed workout maps to a routine day (routineId + day name), how planned sets are known (routine JSON), how swaps / added exercises / quick workouts / deloads / cardio appear in logs, and the notification permission flow from rest-notification.

## 1. Measuring adherence (pure `computeAdherence`)
Window: the 7 days before the review. Input: active routine, completed workouts in the window with their sets, readiness rows (to know deload sessions).
- Expected sessions = `daysPerWeek`. Completed routine sessions = completed workouts with this `routineId` (quick workouts ignored). `sessionAdherence = min(1, completed / expected)`.
- Per completed session and per planned exercise: planned sets (× 0.7 rounded, min 1, on a deload session, since fewer sets were intended), done sets = logged sets. A planned exercise with 0 logged sets is **skipped**, unless an unplanned exercise of the same muscle group was logged in that session (counted as **swapped**, not skipped). Cardio: done if logged.
- `setCompletion = sum(done) / sum(planned)` over completed sessions.
- Per exercise over its last 3 planned occurrences (may reach back beyond 7 days, max 28 days): `timesSkipped`.
- Output `AdherenceSummary(sessionAdherence, setCompletion, perDay[], perExercise[])`.

## 2. When a review happens
- Due when: an active routine exists, it has been active for >= `REVIEW_MIN_ROUTINE_AGE_DAYS` (7), and >= `REVIEW_INTERVAL_DAYS` (7) since the last review for this routine. Checked when Today opens (no background AI call ever).
- **Needs revision** if `sessionAdherence < 0.75` OR `setCompletion < 0.80` OR any exercise has `timesSkipped >= 2` (constants). Otherwise the outcome is `NO_CHANGE` (no AI call) and Today shows "Nice week: <n> of <expected> sessions done." for that day.
- At most one AI call per review. Weeks with fewer than `REVIEW_MIN_EXPECTED` (2) expected sessions are skipped.

## 3. Limits (pure `revisionLimits(summary, routine)`) and the diff guardrail (pure `validateRevision`)
Limits handed to the AI and enforced locally:
- Exercise names: only those in the current routine (no new exercises, no substitutions).
- Days: equal, or one fewer (minimum 2), and one fewer only if `sessionAdherence <= 0.5`.
- Per kept strength exercise: sets equal or one fewer (min 1); rep range unchanged; target RIR equal or +0.5 (max 4).
- Removed exercises: at most `MAX_REMOVED_PER_DAY` (2) per day when the day count is unchanged; when one day is merged away, at most 2 × the CURRENT `daysPerWeek` in total.
- Weekly strength sets between `REVISION_MIN_FRACTION` (0.70) and `REVISION_MAX_FRACTION` (0.95) of the current total.
- Cardio: may be removed or shortened, never lengthened, effort never harder.
- Every muscle group present in the current routine stays present (>= 1 exercise).
- Plus all `ValidateRoutineStructureUseCase` hard rules (with day count = the revised count) and the name guardrails.
Any violation rejects the whole proposal (fail-closed) -> phone-only fallback (section 5).

## 4. The AI call
- New `data/ai/prompt/AdherencePrompt.kt` (`ADHERENCE_PROMPT_VERSION = 1`, pure builders). System prompt: role ("make the CURRENT routine easier to follow; never add anything; never weights"), the adherence-first philosophy, the limits as explicit rules, the preference order: remove the exercises the user keeps skipping first; then cut one set from exercises with low completion; merge days only if sessions are often missed; keep compound lifts over isolation; keep every muscle group.
- Payload (CLAUDE.md rule 1): profile metadata; the current routine (days, names, sets, rep range, RIR, cardio minutes/effort); the `AdherenceSummary` (no dates beyond "last 7 days", no weights, no per-set rows); the limits (numbers). Allowed names = the current routine's names only.
- Structured output: same schema as routine-prompt, enum = current routine names, plus a `changeSummary` array of short strings (max 5, each <= 80 chars) and `reason` (<= 140 chars) for the user.
- Validation order: parse -> structure checks -> name guardrails -> `validateRevision`. No repair retry (one call per review).

## 5. Phone-only fallback (offline, AI failure, or rejected proposal)
Pure `localRevision(routine, summary, limits)`: remove exercises with `timesSkipped >= 2` (max 2 per day, never the last exercise of a muscle group), then cut one set (min 1) from kept exercises with completion < 0.7, and shorten cardio by 25 % if skipped; days unchanged. It must pass `validateRevision` (test this for many generated cases). Labelled "Made on your phone".

## 6. Storage (next schema version)
Table `routine_reviews`: `id`, `routineId`, `createdAtMillis`, `windowStartMillis`, `summaryJson` (the AdherenceSummary), `outcome` TEXT (`NO_CHANGE`, `SKIPPED_NO_SESSIONS`, `PROPOSED`, `ACCEPTED`, `KEPT`, `FAILED`), `source` TEXT (`AI`, `LOCAL`, nullable), `proposalJson` (nullable routine JSON), `changeSummaryJson` (nullable), `promptVersion` (nullable). No foreign keys (history must survive routine deletion). Exhaustive mappers.
On "Use new": save the proposal as a NEW routine (`RoutineSource.ADAPTED`, new value; name "<old name> (lighter)", trimmed to 40) and make it active; outcome `ACCEPTED`. On "Keep current": outcome `KEPT`. Both start the next 7-day interval.

## 7. UI
- **Today card** (top, below the unfinished-workout card): states
  - Checking (spinner, "Reviewing your week...").
  - Proposal: InkCard "We made your routine easier to follow" / the user-facing `reason` (or a local one: "You completed 2 of 4 sessions and skipped Cable Fly 3 times.") / up to 3 change lines / buttons **Use new** (white pill), **Keep current**, `TextAction` "See all changes".
  - Nice week (NO_CHANGE): small AppCard, dismissible.
  - Failed (AI and fallback both impossible, rare): friendly message, retry later.
- **Changes screen:** per day, removed exercises struck through, set changes "4 -> 3 sets", cardio "20 -> 15 min", days merged shown as "Upper B merged into Upper A"; source label "Suggested by AI" / "Made on your phone"; same two buttons.
- **Notification:** an inexact alarm (`setAndAllowWhileIdle`) at 18:00 local on the day the next review is due posts "Your weekly check-in is ready" (channel "Weekly check-in", default importance). No AI, no network in the receiver. Re-armed on app start and on `BOOT_COMPLETED` (declare the receiver and permission). Tap opens Today, which runs the review. Settings switch "Weekly check-in reminders" (default on; respects the existing notification permission).
- History of reviews: Profile hub row "Weekly check-ins" listing past reviews (date, outcome, source) for transparency.
- **Debug only** (`BuildConfig.DEBUG`, in the existing debug card area): "Run weekly check-in now" (ignores the 7-day interval and routine age) and "Post check-in notification now", so the owner can test without waiting a week.

## 8. Tests (JVM unless noted)
- `computeAdherence`: full week; 2 of 4 sessions; skipped vs swapped; deload sets; quick workouts ignored; cardio skipped.
- Due / needs-revision decisions at each threshold boundary; routine younger than 7 days; NO_CHANGE makes no AI call.
- 0 completed routine sessions in the window -> `SKIPPED_NO_SESSIONS`, no AI call, interval restarts.
- `RoutineSource.ADAPTED` round-trips through the mapper; the lighter routine keeps the old `folderId`.
- `validateRevision`: each limit (pass and fail); merged days; muscle group kept; volume fraction bounds; new exercise rejected; RIR -0.5 rejected; longer cardio rejected.
- `localRevision` always passes `validateRevision` (table of generated cases) and respects "never the last exercise of a muscle group".
- AI flow with a fake client: valid proposal -> PROPOSED (AI); proposal adding an exercise -> rejected -> LOCAL fallback; network failure -> LOCAL fallback; payload contains no weights, dates beyond the window, custom names or RHR (pruning test).
- Accept / keep outcomes and the new routine's source and name; next review date.
- The new migration (instrumented) and the full chain.
- Alarm scheduling decision (pure: next due time at 18:00 local; past -> next day) and receiver text.

## 9. Verification and report
Build, unit and instrumented tests, real counts, do not commit. Report: thresholds and limits as implemented, the adherence prompt text, one example payload and AI proposal (from a fake), migration SQL, files, test counts.

## 10. Owner emulator checklist (do NOT uninstall)
Use the manual workout times from workout-refinements to create a past week quickly:
1. Active 4-day routine. Use the debug "Run weekly check-in now" button instead of waiting a week.
2. Log only 2 of 4 sessions last week and skip Cable Fly both times -> open Today -> "We made your routine easier" with Cable Fly removed and fewer sets; See all changes; Use new -> a "(lighter)" routine is active, the old one kept.
3. Airplane mode for the same situation -> proposal "Made on your phone".
4. A full week done -> "Nice week", no AI call.
5. Debug "Post check-in notification now" -> the notification appears; tapping it opens Today.
6. Profile -> Weekly check-ins lists the reviews.
