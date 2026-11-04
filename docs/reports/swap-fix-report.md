# Swap-fix report

## Name mapping (spec generic name -> actual)
- Swap use case: **new** `domain/swap/SuggestExerciseSwapUseCase` (replaces `data/ai/ExerciseSwapEngine`, deleted; it used the DAO and so could not be a pure domain use case with fakes).
- AI client interface: `AiClient` / `ClaudeAiClient` (model strings untouched). New domain port `SwapAiService`, adapter `data/ai/ClaudeSwapAiService`.
- Swap DTO: `AiSwapResponseDto` (kept; fields `substituteExerciseName`/`rationale` now `@SerialName("exercise")`/`@SerialName("reason")`), request `ExerciseSwapRequestPayload` (+ `candidateNames`).
- Cache: `ExerciseSwapCacheDao` / `ExerciseSwapCacheEntity`, behind new domain port `SwapCacheRepository` (`data/repository/SwapCacheRepositoryImpl`).
- Failure enum: `AiFailureReason`. Availability rule: existing `MasterExercise.isAvailableWith` (reused, not copied). Muscle group: `primaryMuscleGroup` (string, compared case-insensitively). ViewModel: `WorkoutViewModel`.
- Domain `SwapSource { CACHE, AI }` shares a name with the existing data enum `data.local.entity.SwapSource` (CLOUD_AI/MANUAL/SEED); the cache repo imports that one with an alias.

## Changes
- **Domain**: `SwapCandidateSelector.kt` (`selectSwapCandidates`), `SwapModels.kt` (`SwapResult`, `SwapSource`, `SwapChoice`, ports), `SuggestExerciseSwapUseCase`. `AutoFitConstants.MAX_SWAP_CANDIDATES = 20`.
- **Flow**: candidates -> empty = `NoCandidates` (no cache read, no AI) -> cache (ALL cached rows checked against TODAY's candidates; stale rows skipped, not deleted) -> AI -> fail-closed check against candidates (no fuzzy match) -> cache write only after validation -> canonical master name returned.
- **AiFailureReason added**: `TIMEOUT`, `RATE_LIMITED`, `AUTH`, `SERVER`. `TRUNCATED` NOT added: the existing max_tokens case already maps to `INVALID_RESPONSE`.
- **Data**: `AiErrorMapping.kt` (`mapAiException`, `mapHttpStatus`); `ClaudeAiClient` maps HTTP codes/exceptions, no longer puts raw exception text into `Failure.message` (class name only; raw text goes to `Log.w`, no headers/key); `callClaude` now takes a `parse` lambda; `SwapPrompt.kt` (`buildSwapPrompt`, `parseSwapResponse`); DAO query `incrementTimesUsedForPair`. `CloudAiRepository.getExerciseSwap` removed (swaps no longer go through it). `AutoFitApplication` exposes `suggestExerciseSwap`.
- **Presentation**: `common/AiErrorMessages.kt` (`AiFailureReason.userMessage()`, exhaustive `when`); `RoutineViewModel` now shows `reason.userMessage()` instead of the raw message. `SwapSheetState` (sealed, in `WorkoutUiState`), `SwapSheet` (ModalBottomSheet: Loading / Suggestion / Failed + list / CandidateList / NoCandidates). `WorkoutViewModel`: `onSwapRequested/Dismiss/PickFromList/Select/Confirm`, job owned by the ViewModel; old `swapExercise`/`swapError` removed. Menu item reads "Untick this exercise's sets to swap it" when any set is ticked (button disabled).
- **Confirm** replaces the exercise for the session only, rebuilt through the new shared `buildNewExerciseState` (also used by Add Exercises): `defaultRoutineExercise` defaults, own history/prescription, no inherited weight. Manual picks are never cached.
- No schema change (database stays at v5, `app/schemas` unchanged).

## Final prompt text (user message; `{...}` filled in)
```
Choose exactly ONE exercise to replace "{current}" ({muscle group}) for this user.
The answer MUST be copied exactly from the CANDIDATES list below. Do not invent, rename or combine names.
Prefer a similar movement pattern to the current exercise.
Do not give weights, sets, reps or any numbers.
Return only JSON: {"exercise": "<name from CANDIDATES>", "reason": "<one sentence, max 20 words>"}

CANDIDATES:
{one name per line}
```
System prompt: "You are AutoFit's exercise substitution engine. You only CHOOSE one exercise from a list the user message gives you. Respond with ONLY valid JSON, no markdown code fences, no prose."
Token pruning: payload is unchanged apart from the candidate names (no history sent for swaps, as before).

## Verify (real output)
- `assembleDebug`: BUILD SUCCESSFUL (no `e:` lines)
- `testDebugUnitTest`: BUILD SUCCESSFUL, 194 tests, 0 failures (before: 167; +27 = selector 8, use case 10, prompt/parsing/mapping 9). No existing test changed.

## Deviations / notes
- Spec 4 point 6/test 14 "malformed output": covered at two levels: `parseSwapResponse` returns `INVALID_RESPONSE` (parsing tests) and the use case passes a Failure through with candidates (use-case test uses a fake returning that Failure).
- Cache recency: a stale cached row can outrank a newer one by `timesUsed`; this is harmless because ALL cached rows are scanned for a currently valid one.
- The sheet's candidate list for the AI call and for "Pick from a list" is computed with the equipment loaded when the workout started (not re-read from the profile mid-session).
- `Failed.candidates` is non-empty by construction. The generation-failed screen was not built (restyle).

## Not verified (needs the emulator / real API; I did not run the app)
- Owner checklist items 1-7: sheet states and look, real AI answers staying inside the candidate list, "Saved suggestion", Home-profile re-ask, airplane-mode message + list, disabled button, summary showing the swapped exercise.
- `Log.w` / HTTP mapping against real responses (429/529) and real timeouts.
- Rotation not triggering a second AI call (job lives in the ViewModel; not exercised).
