# Spec: swap-fix (reliable exercise substitution)

Save as `docs/swap-fix-spec.md`. Run with `/implement-spec docs/swap-fix-spec.md`.
Run order: after `gestures-workout` is tested and committed. Report to `docs/reports/swap-fix-report.md`.

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Make the smallest change that delivers this spec; do not refactor unrelated files.
- Do NOT change the model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`. Never log or print the API key.
- `domain/` stays pure Kotlin (no android.*, androidx.*, Room, OkHttp, Health Connect imports).
- All new tunable numbers go in `domain/common/AutoFitConstants.kt`.
- No schema change is expected (database stays at version 5). If you find you need one, STOP and ask. Never use destructive migration.
- Never weaken or delete existing tests. All 113+ existing tests must still pass.
- Plan first: before editing, read the current swap code and list in your plan the actual names of the classes this spec refers to generically (swap use case, AI client interface, swap DTO, swap cache DAO/entity, failure-reason enum, exercise/equipment availability helper, workout ViewModel). Use the existing names; do not create duplicates of things that already exist.

## 1. Problem (why)
1. The swap prompt asks for "well-known standard gym exercise names" and sends no candidate list, so answers often fail master-list validation or need equipment the user does not own.
2. Cached swaps are returned without re-checking them against the user's CURRENT equipment or the current workout.
3. There is no swap bottom sheet (mockup 11) and no fallback when the AI is offline or fails.
4. Raw exception text reaches the UI (e.g. "Unable to resolve host ...").
5. The swap engine and validators have no unit tests.

## 2. Hybrid boundary for this feature (do not blur)
- LOCAL decides which exercises are acceptable (candidate list), validates the answer, caches it, and recomputes the prescription.
- CLOUD AI only CHOOSES one name from the candidate list and gives a one-line reason. It does no arithmetic, no load or set prescription.
- Token pruning is unchanged: the swap payload may contain profile metadata, the last two completed workouts compressed per exercise (only if the current swap request already sends them; do not add any history), the current exercise name, and the candidate names. The only new content is the candidate list. No other history read path may be added.

## 3. Domain: candidate selection (new, pure)

Add a pure function or small class in `domain/` (suggested name `SwapCandidateSelector`):

```kotlin
fun selectSwapCandidates(
    current: MasterExercise,               // use the existing domain model for a library exercise
    library: List<MasterExercise>,         // full master list
    availableEquipment: Set<Equipment>,    // from the user profile (Gym = everything)
    exercisesInWorkout: Set<String>,       // names currently in the session (including current)
): List<MasterExercise>
```

Rules, in order:
1. Same primary muscle group as `current` (use the existing muscle-group field; compare case-insensitively if it is a string). If the master exercise has no muscle-group field, STOP and ask.
2. Available with the user's equipment: reuse the EXISTING availability rule (an exercise is available iff all its required equipment is owned; bodyweight always owned). Do not write a second copy of that rule.
3. Exclude `current` and every name in `exercisesInWorkout` (case-insensitive).
4. Sort by name (case-insensitive) so results are deterministic and testable.
5. Cap at `AutoFitConstants.MAX_SWAP_CANDIDATES` (add it, value `20`).

An empty result is a valid outcome (thin muscle groups for no-equipment users), not an error.

## 4. Domain: swap use case (change the existing one)

Result type (sealed, in `domain/`; adapt the existing result type if one exists):

```kotlin
sealed interface SwapResult {
    data class Suggested(
        val exercise: MasterExercise,
        val reason: String?,              // null or blank allowed
        val source: SwapSource,           // CACHE or AI
        val candidates: List<MasterExercise>, // for "Pick from a list instead"
    ) : SwapResult
    data object NoCandidates : SwapResult
    data class Failed(
        val reason: AiFailureReason,
        val candidates: List<MasterExercise>, // never empty here; fallback list
    ) : SwapResult
}
enum class SwapSource { CACHE, AI }
```

Flow (order matters; comment the guardrail and cache points briefly, explaining WHY):
1. Build candidates (section 3). If empty, return `NoCandidates`. Do not touch the cache or the network.
2. CACHE FIRST: look up the cached swap for the current exercise (existing cache DAO, via the repository).
   - If a cached suggestion exists AND its name is in the CURRENT candidate list (case-insensitive), return `Suggested(source = CACHE)` with the canonical master-list name. No network call.
   - Otherwise (no row, or stale because equipment changed or the exercise is now in the workout) treat it as a cache miss. Do not delete the row; it is overwritten on the next successful AI answer.
3. Cache miss: call the AI with the candidate names (section 5).
4. Validate (FAIL-CLOSED): the returned name must be in the candidate list (case-insensitive). Since every candidate comes from the master list, this also covers master-list validation. If it is not in the list, return `Failed(HALLUCINATED_EXERCISE, candidates)`. Never auto-correct or fuzzy-match.
5. Malformed / truncated / unparsable output: `Failed(INVALID_RESPONSE, candidates)` (or the existing truncation reason if one exists). Never partially accept.
6. Network/HTTP failures: `Failed(<mapped reason>, candidates)` (section 6).
7. Only after step 4 passes: upsert the cache row (current exercise -> canonical suggested name), then return `Suggested(source = AI)`.

Always return the CANONICAL name/model from the master list, never the AI's spelling.

## 5. AI request and response

Prompt (in the data layer, where the current swap prompt is built). Replace the "well-known standard gym exercise names" wording. The prompt must say, in substance:
- Choose exactly ONE exercise to replace `<current exercise>` for this user.
- The answer MUST be copied exactly from the CANDIDATES list below. Do not invent, rename or combine names.
- Prefer a similar movement pattern to the current exercise.
- Do not give weights, sets, reps or any numbers.
- Return only JSON: `{"exercise": "<name from CANDIDATES>", "reason": "<one sentence, max 20 words>"}`
- Then the CANDIDATES list, one name per line.

Response DTO in `data/ai/dto/`: reuse the existing swap DTO if it already has a name field and a reason field (rename nothing that other code depends on). If it has no reason field, add `reason: String? = null` so a missing reason still parses. A missing or blank name field is `INVALID_RESPONSE`.

Keep the prompt builder a pure function (string in, string out) so it can be unit-tested on the JVM.

## 6. Friendly error messages

### 6a. Failure reasons (domain enum)
Make sure `AiFailureReason` can express at least the cases below. Add only the missing values, and update every exhaustive `when` that uses the enum:
`NETWORK` (no connection, unknown host, connection refused), `TIMEOUT`, `RATE_LIMITED` (HTTP 429), `AUTH` (HTTP 401/403), `SERVER` (HTTP 5xx, including overloaded 529), `INVALID_RESPONSE`, `TRUNCATED` (only if a max_tokens reason already exists or is needed; otherwise keep using `INVALID_RESPONSE`), `HALLUCINATED_EXERCISE`, `UNKNOWN`.

### 6b. Exception mapping (data layer)
Where the AI client catches exceptions, map them to the enum: `UnknownHostException`, `ConnectException`, `NoRouteToHostException` -> `NETWORK`; `SocketTimeoutException`, `InterruptedIOException` -> `TIMEOUT`; HTTP codes as in 6a; anything else -> `UNKNOWN`. Put the mapping in a small pure function (e.g. `mapAiException(t: Throwable): AiFailureReason` and `mapHttpStatus(code: Int): AiFailureReason`) so it can be unit-tested. The raw message may be logged with `Log.w` (without request headers or the key) but must never reach the UI.

### 6c. User messages (presentation layer only)
Add `presentation/common/AiErrorMessages.kt` with an exhaustive `when` from `AiFailureReason` to a user message. Do not put this wording in `domain/`. Messages:

| Reason | Message |
|---|---|
| NETWORK | You're offline or the AI can't be reached. Check your connection and try again. |
| TIMEOUT | The AI took too long to answer. Try again. |
| RATE_LIMITED | The AI service is busy right now. Wait a minute and try again. |
| AUTH | The AI service isn't set up correctly. Everything else in AutoFit still works offline. |
| SERVER | The AI service is having problems. Try again later. |
| INVALID_RESPONSE / TRUNCATED | The AI's answer couldn't be read. Try again. |
| HALLUCINATED_EXERCISE | The AI suggested an exercise that isn't in your library, so it was rejected for safety. |
| UNKNOWN | Something went wrong with the AI request. Try again. |

For swaps, the sheet adds a second line: "You can pick an alternative from the list instead."

Also use this mapper wherever routine generation currently shows a raw error message (replace only the message text; do NOT build the generation-failed screen, that belongs to the restyle).

## 7. Swap bottom sheet (presentation, mockup 11)

Opened from the existing swap button on an exercise in the Workout screen. Material 3 `ModalBottomSheet`. The sheet state lives in the Workout ViewModel's UiState (sealed), not in composable `remember` state.

Precondition: the swap button is enabled only when NO set of that exercise is ticked. If any set is ticked, disable it (tooltip or supporting text: "Untick this exercise's sets to swap it"). This stops logged performances being re-attributed to a different exercise.

States:
1. **Loading**: "Finding an alternative for <exercise>..." with a progress indicator; a "Pick from a list" text button is available immediately; Cancel closes the sheet and cancels the job.
2. **Suggestion**: header "Swap <current> for", suggested exercise name (large), its muscle group and required equipment, the reason (max 2 lines, hidden if blank), a small caption "Saved suggestion" when `source == CACHE`. Buttons: **Confirm** (primary), **Cancel**, and "Pick from a list instead".
3. **Failed**: the friendly message (6c) plus the second line, then the candidate list directly below.
4. **No candidates**: "No alternative for <exercise> matches your equipment. Add equipment in your profile to see more options." Single Close button. No AI call was made.
5. **Candidate list** (from 2 or 3): scrollable list of candidate names with equipment as supporting text. Tapping one selects it and shows the same Confirm/Cancel row.

Behaviour:
- Confirm (AI or manual pick) replaces the exercise IN THIS SESSION ONLY. The saved routine is not changed.
- The swapped-in exercise must NOT inherit the old exercise's target weight (CLAUDE.md rule 7): recompute its prescription from its own history via the existing overload path; if it has no history, the kg field is blank and the user enters a starting weight. Sets count, rest time and rep range: use the same defaults the gestures-workout "Add Exercises" flow uses for a new exercise (reuse that code, do not duplicate it).
- Manual picks from the list are NOT written to the swap cache (the cache holds validated AI suggestions only).
- Rotating the screen or minor recomposition must not trigger a second AI call (the job is owned by the ViewModel).

## 8. Unit tests (plain JVM, fake repositories; add to existing test folders)

Candidate selector:
1. Keeps only the same muscle group.
2. Excludes exercises whose required equipment is not all owned (Home profile); Gym profile includes everything.
3. Bodyweight exercises are always available.
4. Excludes the current exercise and names already in the workout, case-insensitively.
5. Sorted by name and capped at `MAX_SWAP_CANDIDATES`.
6. Returns empty when nothing qualifies.

Swap use case (fake cache repository, fake AI service that counts calls):
7. Empty candidates -> `NoCandidates`, zero cache reads are required, zero AI calls.
8. Valid cache hit -> `Suggested(CACHE)`, zero AI calls.
9. Cached exercise no longer available (equipment removed) -> AI is called.
10. Cached exercise already in the workout -> AI is called.
11. AI returns a candidate with different casing -> canonical name returned and cached.
12. AI returns a name not in the candidates (but in the master list) -> `Failed(HALLUCINATED_EXERCISE)`, nothing cached.
13. AI returns an unknown name -> `Failed(HALLUCINATED_EXERCISE)`, nothing cached.
14. AI malformed output -> `Failed(INVALID_RESPONSE)`, nothing cached.
15. AI network failure -> `Failed(NETWORK)` with a non-empty candidate list, nothing cached.

Prompt and mapping:
16. Prompt contains every candidate name and the current exercise, and does not contain names outside the candidate list from the library.
17. Response parsing: missing reason parses (reason null); missing/blank name -> `INVALID_RESPONSE`.
18. `mapAiException` / `mapHttpStatus`: UnknownHost -> NETWORK, SocketTimeout -> TIMEOUT, 429 -> RATE_LIMITED, 401 -> AUTH, 503/529 -> SERVER, other -> UNKNOWN.

If the AI client or prompt builder lives in a class that cannot be constructed on the JVM, extract the pure part into a function rather than skipping the test.

## 9. Verification (Claude Code)
- `.\gradlew.bat assembleDebug --console=plain`
- `.\gradlew.bat testDebugUnitTest --console=plain`
- Report the real results (test count before and after). Do not commit.

## 10. Report (`docs/reports/swap-fix-report.md`)
Include: files changed; the actual class names mapped to this spec's generic names; any `AiFailureReason` values added; the final prompt text; test counts; anything not done and why; any deviation from this spec and why.

## 11. Owner emulator checklist (do not uninstall the app)
1. Gym profile: swap a compound lift -> sheet shows a suggestion of the same muscle group; Confirm -> new exercise appears, kg is from its own history or blank.
2. Swap the same exercise again in a new workout -> "Saved suggestion" caption, no delay.
3. Switch the profile to Home with only dumbbells, start a workout, swap an exercise whose cached suggestion needs a barbell -> a fresh AI suggestion that only uses dumbbells/bodyweight.
4. Airplane mode, swap -> friendly offline message and the candidate list; picking from the list works.
5. A home user with no equipment swapping a back or biceps exercise -> "No alternative ... matches your equipment" if the library has nothing (expected; library is thin there).
6. Tick a set, check the swap button is disabled; untick, check it is enabled.
7. Finish the workout and confirm the summary shows the swapped-in exercise.
